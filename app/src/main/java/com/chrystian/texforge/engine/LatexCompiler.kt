package com.chrystian.texforge.engine

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.mutableStateOf
import androidx.webkit.WebViewAssetLoader
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

object LatexCompiler {
    val isEngineReady = mutableStateOf(false)
    val isCompiling = mutableStateOf(false)
    val lastLog = mutableStateOf("Initializing SwiftLaTeX WASM engine...")
    val hasError = mutableStateOf(false)

    private var webView: WebView? = null
    private var outputPdfFile: File? = null
    private var cachedFormatFile: File? = null
    private var onPdfReadyCallback: ((File) -> Unit)? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var timeoutRunnable: Runnable? = null

    private fun openFormatStream(context: Context): InputStream? {
        try {
            val assetStream = context.assets.open("swiftlatex/swiftlatexpdftex.fmt")
            if (assetStream.available() > 500_000) {
                return assetStream
            }
            assetStream.close()
        } catch (_: Exception) {
        }
        val fmt = cachedFormatFile
        if (fmt != null && fmt.exists() && fmt.length() > 500_000L) {
            return FileInputStream(fmt)
        }
        return null
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun init(context: Context) {
        if (webView != null) return
        val appContext = context.applicationContext
        outputPdfFile = File(appContext.cacheDir, "output.pdf")
        // Delete any old broken v1 format file
        File(appContext.filesDir, "swiftlatexpdftex.fmt").delete()
        cachedFormatFile = File(appContext.filesDir, "swiftlatexpdftex_v3.fmt")

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(appContext))
            .build()

        fun headersFor(name: String): Map<String, String> = mapOf(
            "Access-Control-Allow-Origin" to "*",
            "Access-Control-Allow-Methods" to "GET, POST, OPTIONS",
            "Access-Control-Allow-Headers" to "*",
            "Access-Control-Expose-Headers" to "fileid, pkid",
            "fileid" to name.replace("/", "_"),
            "pkid" to name.replace("/", "_")
        )

        fun interceptAsset(request: WebResourceRequest): WebResourceResponse? {
            val urlStr = request.url.toString()
            val fileName = request.url.lastPathSegment ?: ""

            if (fileName == "swiftlatexpdftex.fmt") {
                val stream = openFormatStream(appContext)
                if (stream != null) {
                    return WebResourceResponse("application/octet-stream", null, 200, "OK", headersFor(fileName), stream)
                }
            }

            if (fileName.isNotEmpty() && urlStr.contains("/assets/swiftlatex/") &&
                fileName != "compiler.html" && fileName != "PdfTeXEngine.js" &&
                fileName != "swiftlatexpdftex.js" && fileName != "swiftlatexpdftex.wasm"
            ) {
                val candidates = if (fileName.contains(".")) {
                    listOf(fileName)
                } else {
                    listOf(fileName, "$fileName.tfm", "$fileName.tex", "$fileName.sty", "$fileName.cls", "$fileName.cfg", "$fileName.def", "$fileName.fd", "$fileName.ltx")
                }
                for (candidate in candidates) {
                    try {
                        val stream = appContext.assets.open("texlive/$candidate")
                        return WebResourceResponse("application/octet-stream", null, 200, "OK", headersFor(candidate), stream)
                    } catch (_: Exception) {
                    }
                }
            }

            if (urlStr.startsWith("https://appassets.androidplatform.net/")) {
                val resp = assetLoader.shouldInterceptRequest(request.url)
                if (resp != null) {
                    if (urlStr.endsWith(".wasm")) {
                        resp.mimeType = "application/wasm"
                    }
                    resp.responseHeaders = (resp.responseHeaders ?: emptyMap()) + headersFor(fileName)
                }
                return resp
            }
            return null
        }

        try {
            ServiceWorkerController.getInstance().setServiceWorkerClient(object : ServiceWorkerClient() {
                override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? {
                    return interceptAsset(request)
                }
            })
        } catch (_: Throwable) {
        }

        webView = WebView(appContext).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = true
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            }

            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                    val line = "[${consoleMessage.messageLevel()}] ${consoleMessage.message()}"
                    mainHandler.post {
                        lastLog.value = "${lastLog.value}\n$line"
                    }
                    return true
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? {
                    return interceptAsset(request) ?: super.shouldInterceptRequest(view, request)
                }
            }

            addJavascriptInterface(object {
                @JavascriptInterface
                fun hasValidFormat(): Boolean {
                    val s = openFormatStream(appContext)
                    return if (s != null) { s.close(); true } else { false }
                }

                @JavascriptInterface
                fun clearCachedFormat() {
                    cachedFormatFile?.delete()
                }

                @JavascriptInterface
                fun saveGeneratedFormat(fmtBase64: String) {
                    try {
                        val bytes = Base64.decode(fmtBase64, Base64.DEFAULT)
                        if (bytes.size > 500_000) {
                            cachedFormatFile?.writeBytes(bytes)
                        }
                    } catch (e: Exception) {
                        onCompileError("Failed to save generated format: ${e.message}")
                    }
                }

                @JavascriptInterface
                fun onEngineReady() {
                    mainHandler.post {
                        isEngineReady.value = true
                        hasError.value = false
                        lastLog.value = "SwiftLaTeX WASM engine ready."
                    }
                }

                @JavascriptInterface
                fun onCompileSuccess(pdfBase64: String, log: String) {
                    cancelTimeout()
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
                    cancelTimeout()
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

    private fun cancelTimeout() {
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
    }

    fun compile(texSource: String, onSuccess: (File) -> Unit) {
        val view = webView
        if (view == null) {
            hasError.value = true
            lastLog.value = "Compiler WebView not initialized."
            return
        }

        isCompiling.value = true
        hasError.value = false
        onPdfReadyCallback = onSuccess

        cancelTimeout()
        timeoutRunnable = Runnable {
            if (isCompiling.value) {
                isCompiling.value = false
                hasError.value = true
                lastLog.value = "${lastLog.value}\n\n[TIMEOUT] Compilation timed out after 30s."
            }
        }
        mainHandler.postDelayed(timeoutRunnable!!, 30_000L)

        val encoded = Base64.encodeToString(texSource.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        view.evaluateJavascript("window.compileLatex('$encoded')") { ret ->
            if (ret == null) {
                cancelTimeout()
                isCompiling.value = false
                hasError.value = true
                lastLog.value = "JS bridge call returned null (compiler.html not loaded)."
            }
        }
    }
}
