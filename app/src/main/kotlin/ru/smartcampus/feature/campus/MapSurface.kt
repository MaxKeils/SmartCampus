package ru.smartcampus.feature.campus

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.AssetManager
import android.graphics.Color
import android.view.View
import android.view.ViewGroup.LayoutParams
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebMessage
import android.webkit.WebMessagePort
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewOutcomeReceiver
import androidx.webkit.WebViewStartUpConfig
import androidx.webkit.WebViewStartUpResult
import androidx.webkit.WebViewStartupException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.Executor

/** Process-wide provider startup only. Each map owns its own Activity-bound WebView. */
internal object MapEngine : WebViewOutcomeReceiver<WebViewStartUpResult, WebViewStartupException> {
    var available by mutableStateOf<Boolean?>(null)
        private set

    // Only the first renderer has to start Chromium's separate process.
    var needsFirstView = true
        private set
    val entranceDelayMillis: Long get() = if (needsFirstView) 250L else 725L

    fun createView(context: Context) = WebView(context).also { needsFirstView = false }

    fun prepare(context: Context) {
        available = null
        // The provider class loader may fail before WebKit can notify its callback.
        // The text directions and the rest of the app must still be usable.
        val background = Dispatchers.IO.asExecutor()
        val executor = Executor { task -> background.execute { guardProvider { task.run() } } }
        guardProvider {
            val config = WebViewStartUpConfig.Builder(executor)
                .setShouldRunUiThreadStartUpTasks(true)
                .build()
            WebViewCompat.startUpWebView(context.applicationContext, config, this)
        }
    }

    private inline fun guardProvider(start: () -> Unit) {
        try {
            start()
        } catch (_: RuntimeException) {
            available = false
        }
    }

    override fun onResult(result: WebViewStartUpResult) { available = true }
    override fun onError(error: WebViewStartupException) { available = false }
}

private fun WebView.viewport() = JSONObject()
    .put("width", width / resources.displayMetrics.density)
    .put("height", height / resources.displayMetrics.density)

/** One port per renderer. No Android object is exposed to the JavaScript environment. */
internal class MapChannel {
    var port: WebMessagePort? = null
        private set

    fun attach(view: WebView, init: JSONObject, receive: (String, JSONObject) -> Unit) {
        val (local, remote) = view.createWebMessageChannel()
        port = local
        local.setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
            override fun onMessage(source: WebMessagePort, message: WebMessage) {
                if (port !== local) return
                val raw = message.data?.takeIf { it.length <= 4096 } ?: return
                val event = runCatching { JSONObject(raw) }.getOrNull() ?: return
                receive(event.optString("type"), event.optJSONObject("value") ?: JSONObject())
            }
        })
        view.postWebMessage(WebMessage(init.put("viewport", view.viewport()).toString(), arrayOf(remote)), mapOrigin)
    }

    fun send(type: String, value: Any? = null) {
        port?.postMessage(WebMessage(JSONObject().put("type", type).put("value", value).toString()))
    }

    fun close() {
        port?.close()
        port = null
    }
}

private class MapClient(
    private val page: MapPage,
    private val assets: AssetManager,
    private val loaded: (WebView) -> Unit,
    private val failed: () -> Unit,
) : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
        assets.mapResource(request)

    override fun onPageFinished(view: WebView, url: String) {
        if (url == page.url) loaded(view)
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        failed()
        return true
    }
}

// Detach callbacks to Compose before destroy(). A late renderer exit has no live map to recover.
private object ReleasedMapClient : WebViewClient() {
    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail) = true
}

@SuppressLint("SetJavaScriptEnabled") // Only the bundled floor SVG and Three.js scene execute in this view.
@Composable
internal fun MapSurface(
    page: MapPage,
    channel: MapChannel,
    options: JSONObject,
    ready: Boolean,
    onError: () -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    receive: (String, JSONObject) -> Unit,
) {
    val callback by rememberUpdatedState(receive)
    val fail by rememberUpdatedState(onError)
    val assets = LocalContext.current.applicationContext.assets
    val source by produceState<String?>(null, page, channel) {
        try {
            value = page.document(assets)
        } catch (_: IOException) {
            fail()
        }
    }
    LaunchedEffect(ready) {
        if (!ready) {
            delay(10_000)
            fail()
        }
    }
    DisposableEffect(channel) { onDispose { channel.close() } }
    when (MapEngine.available) {
        null -> return
        false -> {
            LaunchedEffect(channel) { fail() }
            return
        }
        true -> Unit
    }
    val document = source ?: return
    AndroidView(
        modifier = modifier,
        factory = { context ->
            MapEngine.createView(context).apply {
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                addOnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
                    if (r - l != oldR - oldL || b - t != oldB - oldT) {
                        channel.send("viewport", viewport())
                    }
                }
                settings.apply {
                    allowFileAccess = false
                    allowContentAccess = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    javaScriptEnabled = true
                    textZoom = 100
                    // Only the single, window-sized plan behind the entrance needs its tiles early.
                    offscreenPreRaster = options.optBoolean("zoomOut")
                }
                setBackgroundColor(Color.TRANSPARENT)
                webViewClient = MapClient(
                    page, assets,
                    loaded = { view ->
                        if (channel.port == null) {
                            channel.attach(view, options) { type, value ->
                                if (type == "error") fail() else callback(type, value)
                            }
                        }
                    },
                    failed = { fail() },
                )
                loadDataWithBaseURL(page.url, document, "text/html", null, page.url)
            }
        },
        update = { view ->
            view.importantForAccessibility = if (interactive) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            view.isFocusableInTouchMode = interactive
            view.isFocusable = interactive
            if (!interactive && view.hasFocus()) view.clearFocus()
        },
        onRelease = { webView ->
            webView.webViewClient = ReleasedMapClient
            webView.destroy()
        },
    )
}
