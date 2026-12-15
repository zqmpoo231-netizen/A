package com.example.avatar

import android.annotation.SuppressLint
import android.graphics.Color
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.AvatarExpression
import com.example.data.AvatarPose
import java.io.File
import java.io.FileInputStream

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GlbStageWebView(
    glbFile: File?,
    pose: AvatarPose,
    expression: AvatarExpression,
    framing: String = "full",
    isSpeaking: Boolean,
    speechIntensity: Float = 0.85f,
    reduceMotion: Boolean = false,
    modifier: Modifier = Modifier,
    onStatusChanged: (status: String, message: String) -> Unit = { _, _ -> }
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(pageLoaded, glbFile?.absolutePath) {
        if (pageLoaded) {
            val jsArg = if (glbFile != null && glbFile.exists()) {
                "'https://appassets.androidplatform.net/glb/${Uri.encode(glbFile.name)}'"
            } else {
                "''"
            }
            webViewRef?.evaluateJavascript("window.loadGlb && window.loadGlb($jsArg);", null)
        }
    }

    LaunchedEffect(pageLoaded, framing) {
        if (pageLoaded) {
            val safeMode = if (framing == "half") "half" else "full"
            webViewRef?.evaluateJavascript(
                "window.setCameraFraming && window.setCameraFraming('$safeMode');",
                null
            )
        }
    }

    LaunchedEffect(pageLoaded, pose, isSpeaking) {
        if (pageLoaded) {
            val activePose = if (isSpeaking && pose == AvatarPose.IDLE) AvatarPose.TALK else pose
            webViewRef?.evaluateJavascript(
                "window.setPose && window.setPose('${activePose.jsName}');",
                null
            )
        }
    }

    LaunchedEffect(pageLoaded, expression) {
        if (pageLoaded) {
            webViewRef?.evaluateJavascript("window.setExpression && window.setExpression('${expression.jsName}');", null)
        }
    }

    LaunchedEffect(pageLoaded, reduceMotion) {
        if (pageLoaded) {
            webViewRef?.evaluateJavascript("window.setReduceMotion && window.setReduceMotion($reduceMotion);", null)
        }
    }

    LaunchedEffect(pageLoaded, isSpeaking, speechIntensity) {
        if (pageLoaded) {
            val amp = speechIntensity.coerceIn(0.25f, 1.0f)
            webViewRef?.evaluateJavascript(
                "window.setTalking && window.setTalking($isSpeaking, $amp);",
                null
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                setBackgroundColor(Color.parseColor("#0B091A"))
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    allowFileAccess = true
                    allowContentAccess = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                }
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onGlbStatus(status: String, message: String) {
                            post { onStatusChanged(status, message) }
                        }
                    },
                    "AndroidBridge"
                )
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                        if (consoleMessage?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                            post {
                                onStatusChanged("error", consoleMessage.message() ?: "3D Render Error")
                            }
                        }
                        return true
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val url = request?.url ?: return super.shouldInterceptRequest(view, request)
                        if (url.host == "appassets.androidplatform.net") {
                            val path = url.path ?: return null
                            val corsHeaders = mapOf(
                                "Access-Control-Allow-Origin" to "*",
                                "Cache-Control" to "no-store"
                            )
                            when {
                                path.startsWith("/glb/") -> {
                                    val fileName = Uri.decode(path.removePrefix("/glb/"))
                                    val targetFile = File(File(ctx.filesDir, "glb"), fileName)
                                    if (targetFile.exists()) {
                                        return WebResourceResponse(
                                            "model/gltf-binary",
                                            null,
                                            200,
                                            "OK",
                                            corsHeaders,
                                            FileInputStream(targetFile)
                                        )
                                    }
                                }

                                path.startsWith("/vendor/") -> {
                                    val assetPath = path.removePrefix("/")
                                    return runCatching {
                                        val stream = ctx.assets.open(assetPath)
                                        val mime = if (assetPath.endsWith(".js")) {
                                            "application/javascript"
                                        } else {
                                            "application/octet-stream"
                                        }
                                        WebResourceResponse(
                                            mime,
                                            "UTF-8",
                                            200,
                                            "OK",
                                            corsHeaders,
                                            stream
                                        )
                                    }.getOrNull()
                                }

                                path == "/glb_stage.html" -> {
                                    return runCatching {
                                        val stream = ctx.assets.open("glb_stage.html")
                                        WebResourceResponse(
                                            "text/html",
                                            "UTF-8",
                                            200,
                                            "OK",
                                            corsHeaders,
                                            stream
                                        )
                                    }.getOrNull()
                                }
                            }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        pageLoaded = true
                        view?.evaluateJavascript("window.forceResize && window.forceResize();", null)
                    }
                }
                loadUrl("https://appassets.androidplatform.net/glb_stage.html")
                webViewRef = this
            }
        }
    )
}
