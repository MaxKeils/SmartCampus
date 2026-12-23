package ru.smartcampus.ui

import android.content.res.AssetManager
import android.graphics.ImageDecoder
import android.util.LruCache
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

internal val LocalCampusImages = staticCompositionLocalOf<CampusImages> { error("Missing PineTheme") }

// The entrance card uses the original 2× subsample. Full-screen previews use their exact pixel width.
internal data class CampusImage(val id: Int, val width: Int? = null)

/** Scoped to the UI, shared across tabs. Leave room for a full 1720 px view and the entrance. */
internal class CampusImages {
    private val cache = object : LruCache<CampusImage, ImageBitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: CampusImage, value: ImageBitmap) = value.asAndroidBitmap().allocationByteCount
    }
    private val decoding = Mutex()

    operator fun get(key: CampusImage): ImageBitmap? = cache.get(key)

    suspend fun load(assets: AssetManager, key: CampusImage): ImageBitmap? = withContext(Dispatchers.IO) {
        decoding.withLock {
            cache.get(key)?.let { return@withLock it }
            try {
                val source = ImageDecoder.createSource(assets, "campus/city${key.id}.webp")
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    if (key.width == null) decoder.setTargetSampleSize(2)
                    else decoder.setTargetSize(key.width, key.width)
                }.asImageBitmap().also { cache.put(key, it) }
            } catch (_: IOException) {
                null
            }
        }
    }
}

@Composable
internal fun rememberCampusImage(id: Int, width: Int? = null, onError: () -> Unit): ImageBitmap? {
    val images = LocalCampusImages.current
    val assets = LocalContext.current.assets
    val reportFailure by rememberUpdatedState(onError)
    val request = remember(id, width) { CampusImage(id, width) }
    // Keep the last view on screen during a cold change of preset or viewport size.
    val cached = remember(images, request) { images[request] }
    var picture by remember(images) { mutableStateOf(cached) }
    LaunchedEffect(images, assets, request) {
        picture = cached ?: images.load(assets, request)
        if (picture == null) reportFailure()
    }
    return cached ?: picture
}
