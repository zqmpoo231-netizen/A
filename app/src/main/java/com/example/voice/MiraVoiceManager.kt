package com.example.voice

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.PlaybackParams
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.data.MiraVoiceFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

class MiraVoiceManager(private val context: Context) : SensorEventListener {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val proximitySensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var proximityEnabled = false
    private var manualEarpieceMode = false

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    private val _isEarpieceActive = MutableStateFlow(false)
    val isEarpieceActive: StateFlow<Boolean> = _isEarpieceActive.asStateFlow()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pcmTrack: AudioTrack? = null
    private var pcmJob: Job? = null
    private var ttsJob: Job? = null
    @Volatile
    private var activeFilter: MiraVoiceFilter = MiraVoiceFilter.CUTE_BUBBLY
    private val filterProcessor = VoiceFilterProcessor(24000, activeFilter)
    private var onFinalResultCallback: ((String) -> Unit)? = null
    private var onErrorCallback: ((String) -> Unit)? = null
    private var onSpeakDoneCallback: (() -> Unit)? = null
    private var onSpeakErrorCallback: ((String) -> Unit)? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                val bnLocale = Locale.forLanguageTag("bn-BD")
                val res = tts?.setLanguage(bnLocale)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale.US)
                }
                applyAudioRouting(_isEarpieceActive.value)
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
            }

            override fun onDone(utteranceId: String?) {
                _isSpeaking.value = false
                mainHandler.post {
                    val cb = onSpeakDoneCallback
                    onSpeakDoneCallback = null
                    cb?.invoke()
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _isSpeaking.value = false
                mainHandler.post {
                    val cb = onSpeakDoneCallback
                    onSpeakDoneCallback = null
                    cb?.invoke()
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                _isSpeaking.value = false
                mainHandler.post {
                    val cb = onSpeakDoneCallback
                    onSpeakDoneCallback = null
                    val errCb = onSpeakErrorCallback
                    onSpeakErrorCallback = null
                    errCb?.invoke("ডিভাইস ভয়েস প্লে করা যায়নি (Error $errorCode)")
                    cb?.invoke()
                }
            }
        })
    }

    fun setVoiceFilter(filter: MiraVoiceFilter) {
        activeFilter = filter
        filterProcessor.setFilter(filter)
        runCatching {
            pcmTrack?.let { track ->
                val params = track.playbackParams
                params.pitch = filter.pitch.coerceIn(0.85f, 1.30f)
                track.playbackParams = params
            }
        }
    }

    fun setEarpieceMode(enabled: Boolean) {
        manualEarpieceMode = enabled
        applyAudioRouting(enabled)
    }

    fun setProximityAutoSwitch(enabled: Boolean) {
        if (proximityEnabled == enabled) return
        proximityEnabled = enabled
        if (enabled && proximitySensor != null) {
            sensorManager.registerListener(this, proximitySensor, SensorManager.SENSOR_DELAY_NORMAL)
        } else {
            sensorManager.unregisterListener(this)
            applyAudioRouting(manualEarpieceMode)
        }
    }

    private fun applyAudioRouting(earpiece: Boolean) {
        _isEarpieceActive.value = earpiece
        runCatching {
            if (earpiece) {
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val earpieceDevice = audioManager.availableCommunicationDevices
                        .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                    if (earpieceDevice != null) {
                        audioManager.setCommunicationDevice(earpieceDevice)
                    }
                }
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false

                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    audioManager.clearCommunicationDevice()
                }
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = true
                audioManager.mode = AudioManager.MODE_NORMAL

                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!proximityEnabled || event?.sensor?.type != Sensor.TYPE_PROXIMITY) return
        val maxRange = proximitySensor?.maximumRange ?: 5f
        val isNearEar = event.values[0] < minOf(maxRange, 4f)
        val targetEarpiece = isNearEar || manualEarpieceMode
        if (_isEarpieceActive.value != targetEarpiece) {
            applyAudioRouting(targetEarpiece)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    fun speak(
        text: String,
        pitch: Float = 1.12f,
        speed: Float = 1.0f,
        languageTag: String = "bn-BD",
        onError: ((String) -> Unit)? = null,
        onDone: (() -> Unit)? = null
    ) {
        if (text.isBlank()) {
            onDone?.invoke()
            return
        }
        stopSpeaking()
        ttsJob = audioScope.launch {
            // Wait up to 1.5s if TextToSpeech engine just initialized
            var waited = 0
            while (!ttsReady && waited < 1500 && isActive) {
                delay(100)
                waited += 100
            }
            if (!ttsReady) {
                mainHandler.post {
                    onError?.invoke("ফোনের ভয়েস ইঞ্জিন প্রস্তুত নয়। ইন্টারনেট চালু করে বা সেটিংস থেকে Google TTS চেক করুন।")
                    onDone?.invoke()
                }
                return@launch
            }

            mainHandler.post {
                onSpeakDoneCallback = onDone
                onSpeakErrorCallback = onError
                applyAudioRouting(_isEarpieceActive.value)

                val isHindi = languageTag.startsWith("hi", ignoreCase = true) ||
                    text.any { it in '\u0900'..'\u097F' }
                val targetLocale = if (isHindi) Locale.forLanguageTag("hi-IN") else Locale.forLanguageTag("bn-BD")
                var langResult = tts?.setLanguage(targetLocale) ?: TextToSpeech.LANG_NOT_SUPPORTED
                if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    langResult = tts?.setLanguage(
                        if (isHindi) Locale.forLanguageTag("hi") else Locale.forLanguageTag("bn-IN")
                    ) ?: TextToSpeech.LANG_NOT_SUPPORTED
                }

                if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    onSpeakDoneCallback = null
                    onSpeakErrorCallback = null
                    _isSpeaking.value = false
                    onError?.invoke("ফোনে বাংলা/হিন্দি অফলাইন TTS ভয়েস নেই—অনলাইন ভয়েস প্রিভিউয়ের জন্য ইন্টারনেট ও API Key নিশ্চিত করুন।")
                    onDone?.invoke()
                    return@post
                }

                // Prefer a sweet female voice if available in device TTS voices
                runCatching {
                    val voices = tts?.voices
                    val femaleVoice = voices?.firstOrNull { v ->
                        v.locale.language == targetLocale.language &&
                            (v.name.contains("female", true) ||
                                v.name.contains("-f-", true) ||
                                v.name.contains("bn-bd-x-ban", true) ||
                                v.name.contains("hi-in-x-hia", true) ||
                                v.name.contains("sfg", true))
                    }
                    if (femaleVoice != null) tts?.voice = femaleVoice
                }

                val combinedPitch = (pitch * (activeFilter.pitch / 1.04f)).coerceIn(0.85f, 1.48f)
                tts?.setPitch(combinedPitch)
                tts?.setSpeechRate(speed.coerceIn(0.75f, 1.35f))

                val params = Bundle().apply {
                    val stream = if (_isEarpieceActive.value) {
                        AudioManager.STREAM_VOICE_CALL
                    } else {
                        AudioManager.STREAM_MUSIC
                    }
                    putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, stream)
                }

                _isSpeaking.value = true
                val speakResult = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, UUID.randomUUID().toString())
                if (speakResult == TextToSpeech.ERROR) {
                    onSpeakDoneCallback = null
                    onSpeakErrorCallback = null
                    _isSpeaking.value = false
                    onError?.invoke("ভয়েস প্লে করতে সমস্যা হয়েছে।")
                    onDone?.invoke()
                }
            }
        }
    }

    fun playPcm24k(
        pcmBytes: ByteArray,
        volume: Float = 0.9f,
        speed: Float = 1.0f,
        filter: MiraVoiceFilter = activeFilter,
        onDone: (() -> Unit)? = null
    ) {
        if (pcmBytes.isEmpty()) {
            onDone?.invoke()
            return
        }
        stopSpeaking()
        applyAudioRouting(_isEarpieceActive.value)
        _isSpeaking.value = true

        pcmJob = audioScope.launch {
            runCatching {
                val sampleRate = 24000
                filterProcessor.setFilter(filter)
                filterProcessor.resetState()
                val processedPcm = filterProcessor.processPcm16Copy(pcmBytes)
                val totalFrames = (processedPcm.size / 2).coerceAtLeast(1)

                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                val usage = if (_isEarpieceActive.value) {
                    AudioAttributes.USAGE_VOICE_COMMUNICATION
                } else {
                    AudioAttributes.USAGE_MEDIA
                }
                val streamType = if (_isEarpieceActive.value) {
                    AudioManager.STREAM_VOICE_CALL
                } else {
                    AudioManager.STREAM_MUSIC
                }
                val attrs = AudioAttributes.Builder()
                    .setUsage(usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setLegacyStreamType(streamType)
                    .build()
                val format = AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()

                val trackBufferBytes = maxOf(minBuf * 3, 32768)
                val track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(trackBufferBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                pcmTrack = track
                track.setVolume(volume.coerceIn(0.2f, 1.0f))

                val effectiveSpeed = speed.coerceIn(0.8f, 1.28f)
                runCatching {
                    val pp = PlaybackParams()
                        .setPitch(filter.pitch.coerceIn(0.85f, 1.30f))
                        .setSpeed(effectiveSpeed)
                    track.playbackParams = pp
                }

                track.play()

                var offset = 0
                val step = 4096
                while (offset < processedPcm.size && _isSpeaking.value && isActive) {
                    val count = minOf(step, processedPcm.size - offset)
                    val written = track.write(processedPcm, offset, count)
                    if (written <= 0) break
                    offset += written
                }

                // Wait for the entire audio buffer to drain through the speaker before stopping/releasing!
                val expectedDurationMs = ((totalFrames.toDouble() / sampleRate) * 1000.0 / effectiveSpeed).toLong()
                val startDrainAt = System.currentTimeMillis()
                val maxDrainWaitMs = expectedDurationMs + 1400L
                while (_isSpeaking.value && isActive) {
                    val playedFrames = runCatching { track.playbackHeadPosition }.getOrDefault(totalFrames)
                    val elapsed = System.currentTimeMillis() - startDrainAt
                    if (playedFrames >= totalFrames - 240 || elapsed >= maxDrainWaitMs) {
                        break
                    }
                    delay(45L)
                }
                if (_isSpeaking.value && isActive) {
                    delay(120L)
                }

                runCatching {
                    track.stop()
                    track.release()
                }
                if (pcmTrack === track) pcmTrack = null
            }
            _isSpeaking.value = false
            mainHandler.post { onDone?.invoke() }
        }
    }

    fun stopSpeaking() {
        onSpeakDoneCallback = null
        onSpeakErrorCallback = null
        ttsJob?.cancel()
        ttsJob = null
        pcmJob?.cancel()
        pcmJob = null
        runCatching {
            pcmTrack?.pause()
            pcmTrack?.flush()
            pcmTrack?.stop()
            pcmTrack?.release()
        }
        pcmTrack = null
        tts?.stop()
        _isSpeaking.value = false
    }

    fun startListening(
        languageTag: String = "bn-BD",
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("Speech recognition service is unavailable on this device.")
            return
        }
        stopSpeaking()
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { startListening(languageTag, onResult, onError) }
            return
        }
        applyAudioRouting(_isEarpieceActive.value)
        onFinalResultCallback = onResult
        onErrorCallback = onError

        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isListening.value = true
                    _partialText.value = ""
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    _micLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _micLevel.value = 0f
                }

                override fun onError(error: Int) {
                    _isListening.value = false
                    _micLevel.value = 0f
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "কিছু শোনা যায়নি, আবার বলো"
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "সময় শেষ হয়েছে, আবার মাইক চাপো"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "মাইক্রোফোন পারমিশন দেওয়া হয়নি"
                        else -> "ভয়েস রিকগনিশন এরর ($error)"
                    }
                    onErrorCallback?.invoke(msg)
                }

                override fun onResults(results: Bundle?) {
                    _isListening.value = false
                    _micLevel.value = 0f
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull()?.trim().orEmpty()
                    _partialText.value = ""
                    if (best.isNotBlank()) {
                        onFinalResultCallback?.invoke(best)
                    } else {
                        onErrorCallback?.invoke("কিছু শোনা যায়নি, আবার বলো")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val partial = matches?.firstOrNull().orEmpty()
                    if (partial.isNotBlank()) _partialText.value = partial
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 350L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 480L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 380L)
        }
        speechRecognizer?.startListening(intent)
    }

    fun stopListening() {
        _isListening.value = false
        _micLevel.value = 0f
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { runCatching { speechRecognizer?.stopListening() } }
        } else {
            runCatching { speechRecognizer?.stopListening() }
        }
    }

    fun release() {
        stopSpeaking()
        audioScope.cancel()
        sensorManager.unregisterListener(this)
        speechRecognizer?.destroy()
        speechRecognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            }
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = false
            audioManager.mode = AudioManager.MODE_NORMAL
        }
    }
}
