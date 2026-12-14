package com.example.avatar

import android.annotation.SuppressLint
import android.graphics.Color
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
fun VrmStageWebView(
    vrmFile: File?,
    pose: AvatarPose,
    expression: AvatarExpression,
    isSpeaking: Boolean,
    speechIntensity: Float = 0.85f,
    modifier: Modifier = Modifier,
    onStatusChanged: (status: String, message: String) -> Unit = { _, _ -> }
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(pageLoaded, vrmFile?.absolutePath) {
        if (pageLoaded) {
            val jsArg = if (vrmFile != null && vrmFile.exists()) {
                "'https://appassets.androidplatform.net/vrm/${vrmFile.name}'"
            } else {
                "''"
            }
            webViewRef?.evaluateJavascript("window.loadVrm && window.loadVrm($jsArg);", null)
        }
    }

    LaunchedEffect(pageLoaded, pose) {
        if (pageLoaded) {
            webViewRef?.evaluateJavascript("window.setPose && window.setPose('${pose.jsName}');", null)
        }
    }

    LaunchedEffect(pageLoaded, expression) {
        if (pageLoaded) {
            webViewRef?.evaluateJavascript("window.setExpression && window.setExpression('${expression.jsName}');", null)
        }
    }

    LaunchedEffect(pageLoaded, isSpeaking, speechIntensity) {
        if (pageLoaded) {
            val activePose = if (isSpeaking && pose == AvatarPose.IDLE) AvatarPose.TALK else pose
            val amp = speechIntensity.coerceIn(0.25f, 1.0f)
            webViewRef?.evaluateJavascript(
                "window.setTalking && window.setTalking($isSpeaking, $amp); window.setPose && window.setPose('${activePose.jsName}');",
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
                setBackgroundColor(Color.TRANSPARENT)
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
                        fun onVrmStatus(status: String, message: String) {
                            post { onStatusChanged(status, message) }
                        }
                    },
                    "AndroidBridge"
                )
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val url = request?.url ?: return super.shouldInterceptRequest(view, request)
                        if (url.host == "appassets.androidplatform.net") {
                            val path = url.path ?: return null
                            if (path.startsWith("/vrm/")) {
                                val fileName = path.removePrefix("/vrm/")
                                val targetFile = File(File(ctx.filesDir, "vrm"), fileName)
                                if (targetFile.exists()) {
                                    return WebResourceResponse(
                                        "application/octet-stream",
                                        null,
                                        200,
                                        "OK",
                                        mapOf(
                                            "Access-Control-Allow-Origin" to "*",
                                            "Cache-Control" to "no-store"
                                        ),
                                        FileInputStream(targetFile)
                                    )
                                }
                            } else if (path == "/vrm_stage.html") {
                                val stream = ctx.assets.open("vrm_stage.html")
                                return WebResourceResponse("text/html", "UTF-8", stream)
                            }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        pageLoaded = true
                    }
                }
                loadUrl("https://appassets.androidplatform.net/vrm_stage.html")
                webViewRef = this
            }
        }
    )
}
