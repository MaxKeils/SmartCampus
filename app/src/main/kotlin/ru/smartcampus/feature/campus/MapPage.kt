package ru.smartcampus.feature.campus

import android.content.res.AssetManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.IOException

internal val mapOrigin = "https://appassets.androidplatform.net".toUri()
private const val POLICY = "default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; " +
    "img-src 'self' data:; font-src 'self'; base-uri 'none'; form-action 'none'"

/** Only packaged documents can be loaded as the top-level page. The HTTPS base keeps
 * relative assets and the message port on the same origin without a main-page request. */
internal enum class MapPage(private val file: String) {
    Floor("floor.html"), City("city.html");

    val url = "$mapOrigin/$file"

    suspend fun document(assets: AssetManager): String = withContext(Dispatchers.IO) {
        val template = assets.open("campus/$file").bufferedReader().use { it.readText() }
        // loadDataWithBaseURL supplies no response headers. Apply the same policy before
        // the first resource is requested, failing closed if the template has changed.
        if ("<head>" !in template) throw IOException("Missing map document head")
        template.replaceFirst("<head>", """<head><meta http-equiv="Content-Security-Policy" content="$POLICY">""")
    }
}

private val assetName = Regex("[a-z0-9.-]+")
private val assetTypes = mapOf(
    "css" to "text/css", "js" to "application/javascript", "woff2" to "font/woff2",
)

internal fun AssetManager.mapResource(request: WebResourceRequest): WebResourceResponse? {
    fun blocked() = WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(byteArrayOf()))
    if (request.method != "GET") return blocked()
    val url = request.url
    // Some providers intercept the data wrapper created by loadDataWithBaseURL itself.
    // Let WebView consume that document. All subresources still go through the allowlist.
    if (request.isForMainFrame) {
        return if (url.scheme == "data" && url.toString().startsWith("data:text/html")) null else blocked()
    }
    val name = url.lastPathSegment ?: return blocked()
    val mime = assetTypes[name.substringAfterLast('.')] ?: return blocked()
    if (!assetName.matches(name) || url.toString() != "$mapOrigin/$name") return blocked()
    val stream = try { open("campus/$name") } catch (_: IOException) { return blocked() }
    return WebResourceResponse(mime, "utf-8", 200, "OK", mapOf("Content-Security-Policy" to POLICY), stream)
}
