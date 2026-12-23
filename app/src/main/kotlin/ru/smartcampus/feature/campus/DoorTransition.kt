package ru.smartcampus.feature.campus

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

/** Both pivots are in screen-local pixels. Only their shared position moves during the crossfade. */
internal class DoorTransition {
    private var outside by mutableStateOf(Rect.Zero)
    var viewerDoor by mutableStateOf(Offset.Unspecified)
    var hall by mutableStateOf(Offset.Unspecified)
    var mapHeight by mutableIntStateOf(0)
    var viewportHeight by mutableIntStateOf(0)

    var tracking by mutableStateOf(false)
        private set
    var preparing by mutableStateOf(false)
        private set
    var retained by mutableStateOf(false)
    private var progress by mutableFloatStateOf(0f)
    val ready by derivedStateOf { hall != Offset.Unspecified }
    val floorVisible by derivedStateOf { ready && progress > PREVIEW }

    fun pinPressed(pressed: Boolean) {
        if (!tracking) {
            preparing = pressed
            if (pressed) retained = false
        }
    }

    fun drag(zoom: Float) {
        tracking = true
        if (zoom > 1.15f) {
            preparing = true
            retained = false
        }
        // The exterior scale follows the fingers. Stop where the two layers start blending.
        progress = ((zoom - 1f) / ZOOM_GAIN).coerceIn(0f, PREVIEW)
    }

    fun release() {
        tracking = false
        preparing = false
    }

    fun hide() {
        release()
        retained = false
        progress = 0f
    }

    suspend fun settle(indoor: Boolean) {
        if (!indoor) {
            if (progress > 0f) {
                moveTo(0f, (310 * progress).roundToInt().coerceAtLeast(135))
            }
            return
        }

        // Load in parallel with the approach. A fast renderer can continue the same
        // movement, a slow one must supply its anchor before the floor starts fading in.
        if (progress < PREVIEW) {
            moveTo(PREVIEW, (170 * (1f - progress / PREVIEW)).roundToInt(), FastOutLinearInEasing)
        }
        val continuous = ready
        if (!continuous) snapshotFlow { ready }.first { it }
        moveTo(1f, 275, if (continuous) CONTINUE_EASING else FastOutSlowInEasing)
    }

    private suspend fun moveTo(target: Float, duration: Int, easing: Easing = FastOutSlowInEasing) {
        animate(progress, target, animationSpec = tween(duration, easing = easing)) { value, _ ->
            if (!tracking) progress = value
        }
    }

    // Observe a stationary parent of the exterior layer, never its animated bounds.
    val frame = Modifier.onGloballyPositioned {
        outside = Rect(it.positionInParent(), it.size.toSize())
    }

    private val door: Offset
        get() = if (viewerDoor != Offset.Unspecified) {
            Offset(outside.width * viewerDoor.x, outside.height * viewerDoor.y)
        } else {
            // city0.webp uses a square crop. The portico is at 49.2%, 58.6% of that original frame.
            val side = maxOf(outside.width, outside.height)
            Offset(outside.width / 2 - side * .008f, outside.height / 2 + side * .086f)
        }

    private val vestibule: Offset
        get() {
            // The remaining vertical space includes the actual toolbar height, also at large text sizes.
            val height = if (mapHeight > 0) mapHeight else viewportHeight
            return Offset(outside.width * hall.x, viewportHeight - height * (1f - hall.y))
        }

    private val displacement get() = vestibule - (outside.topLeft + door)

    private fun fraction(progress: Float) = ((progress - PREVIEW) / (1f - PREVIEW)).coerceIn(0f, 1f)

    val controls = Modifier.graphicsLayer { alpha = (1f - progress * 3f).coerceIn(0f, 1f) }

    val lessonPanel = Modifier.graphicsLayer {
        translationY = size.height * progress
        alpha = (1f - progress * 2).coerceIn(0f, 1f)
    }

    val exterior = Modifier.fillMaxSize().graphicsLayer {
        val p = progress
        alpha = 1f - ((p - .38f) * 2f).coerceIn(0f, 1f)
        if (alpha == 0f) return@graphicsLayer
        if (size.width > 0 && size.height > 0) transformOrigin = TransformOrigin(door.x / size.width, door.y / size.height)
        val movement = if (p > PREVIEW && ready) displacement * fraction(p) else Offset.Zero
        translationX = movement.x
        translationY = movement.y
        scaleX = 1f + p * ZOOM_GAIN
        scaleY = scaleX
    }

    val interior = Modifier.fillMaxSize().graphicsLayer {
        val p = progress
        // Keep the same render target when the crossfade reaches full opacity.
        // A covered WebView should never allocate the offscreen layer.
        compositingStrategy = if (floorVisible) CompositingStrategy.Offscreen else CompositingStrategy.Auto
        alpha = if (ready) ((p - PREVIEW) / .59f).coerceIn(0f, 1f) else 0f
        // During normal map interaction the camera can change without updating either layer.
        if (p > PREVIEW && p < 1f && ready && size.width > 0 && size.height > 0) {
            val remaining = 1f - fraction(p)
            val movement = displacement * -remaining
            val pivot = vestibule
            transformOrigin = TransformOrigin(pivot.x / size.width, pivot.y / size.height)
            scaleX = 1f - remaining * .34f
            scaleY = scaleX
            translationX = movement.x
            translationY = movement.y
        } else {
            scaleX = 1f
            scaleY = 1f
            translationX = 0f
            translationY = 0f
        }
    }

    private companion object {
        const val ZOOM_GAIN = 1.8f
        const val PREVIEW = .26f
        // Match the end speed of the 170 ms approach at the start of the 275 ms crossfade.
        val CONTINUE_EASING = CubicBezierEasing(.23f, .19f, .26f, 1f)
    }
}
