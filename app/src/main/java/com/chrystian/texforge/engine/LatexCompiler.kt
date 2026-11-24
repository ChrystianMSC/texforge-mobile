package com.chrystian.texforge.engine

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.mutableStateOf
import androidx.webkit.WebViewAssetLoader
import java.io.File

object LatexCompiler {
    val isEngineReady = mutableStateOf(false)
    val isCompiling = mutableStateOf(false)
    val lastLog = mutableStateOf("Ready to compile.")
    val hasError = mutableStateOf(false)

    private var webView: WebView? = null
    private var outputPdfFile: File? = null
    private var onPdfReadyCallback: ((File) -> Unit)? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    @SuppressLint("SetJavaScriptEnabled")
    fun init(context: Context) {
        if (webView != null) return
        val appContext = context.applicationContext
        outputPdfFile = File(appContext.cacheDir, "output.pdf")

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(appContext))
            .build()

        webView = WebView(appContext).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = true
                cacheMode = WebSettings.LOAD_DEFAULT
            }

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? {
                    return assetLoader.shouldInterceptRequest(request.url)
                }
            }

            addJavascriptInterface(object {
                @JavascriptInterface
                fun onEngineReady() {
                    mainHandler.post {
                        isEngineReady.value = true
                        lastLog.value = "SwiftLaTeX WASM engine ready."
                    }
                }

                @JavascriptInterface
                fun onCompileSuccess(pdfBase64: String, log: String) {
                    try {
                        val bytes = Base64.decode(pdfBase64, Base64.DEFAULT)
                        val target = outputPdfFile ?: return
                        target.writeBytes(bytes)
                        mainHandler.post {
                            isCompiling.value = false
                            hasError.value = false
                            lastLog.value = log
                            onPdfReadyCallback?.invoke(target)
                        }
                    } catch (e: Exception) {
                        onCompileError("Failed to write PDF: ${e.message}")
                    }
                }

                @JavascriptInterface
                fun onCompileError(log: String) {
                    mainHandler.post {
                        isCompiling.value = false
                        hasError.value = true
                        lastLog.value = log
                    }
                }
            }, "TexBridge")

            loadUrl("https://appassets.androidplatform.net/assets/swiftlatex/compiler.html")
        }
    }

    fun compile(texSource: String, onSuccess: (File) -> Unit) {
        val view = webView ?: return
        isCompiling.value = true
        hasError.value = false
        onPdfReadyCallback = onSuccess

        val encoded = Base64.encodeToString(texSource.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        view.evaluateJavascript("window.compileLatex('$encoded')", null)
    }
}
