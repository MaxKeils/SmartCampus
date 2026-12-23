package ru.smartcampus.feature.schedule

import android.graphics.Canvas as BitmapCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path as BitmapPath
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

private const val Turn = PI * 2
private val glow = Color(0xFFB6F6CB)

// The 91 nested wave paths are fixed. Rasterize once off the UI thread, then only turn the layer.
private val orbit = lazy { renderOrbit() }

internal suspend fun prepareOrbit(): ImageBitmap = withContext(Dispatchers.Default) { orbit.value }

@Composable
internal fun Orbit(modifier: Modifier = Modifier, animate: Boolean = true) {
    // Return visits can draw the cached bitmap on the first frame.
    val image = if (orbit.isInitialized()) orbit.value else produceState<ImageBitmap?>(null) {
        value = prepareOrbit()
    }.value
    image?.let { bitmap ->
        // Wait for the reveal only if the dial was laid out behind the loader.
        // A return from another tab can animate the cached image immediately.
        val alreadyVisible = remember { animate }
        val rotating = animate && (alreadyVisible || produceState(false) {
            withFrameNanos { }
            value = true
        }.value)
        val angle = if (rotating) rememberInfiniteTransition(label = "Орбита").animateFloat(
            0f, 360f,
            infiniteRepeatable(tween(80_000, easing = LinearEasing)),
            label = "Поворот",
        ) else null
        Image(bitmap, contentDescription = null, modifier.graphicsLayer { rotationZ = angle?.value ?: 0f })
    }
}

private fun renderOrbit(): ImageBitmap {
    val result = createBitmap(800, 800)
    val canvas = BitmapCanvas(result).apply {
        scale(2f, 2f)
        translate(200f, 200f)
    }
    val brush = Paint(Paint.ANTI_ALIAS_FLAG)
    brush.shader = RadialGradient(
        0f, 0f, 195f, intArrayOf(0x009EF5B4, 0x2A9EF5B4, 0x009EF5B4),
        floatArrayOf(.5f, .715f, 1f), Shader.TileMode.CLAMP,
    )
    canvas.drawCircle(0f, 0f, 195f, brush)
    brush.shader = null
    brush.color = glow.toArgb()
    val random = Random(4562)
    repeat(1100) {
        val a = random.nextDouble() * Turn
        val r = 116 + random.nextDouble() * 72
        brush.alpha = random.nextInt(148)
        canvas.drawCircle((cos(a) * r).toFloat(), (sin(a) * r).toFloat(), random.nextFloat() * .84f, brush)
    }
    brush.xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    brush.shader = LinearGradient(
        -158f, 104f, 165f, -160f,
        intArrayOf(0xFF1BDBB8.toInt(), 0xFF59F5BC.toInt(), 0xFFC9FF86.toInt(), 0xFF88F1BC.toInt()),
        floatArrayOf(0f, .44f, .84f, 1f), Shader.TileMode.CLAMP,
    )
    brush.style = Paint.Style.STROKE
    brush.strokeWidth = .66f
    val wave = BitmapPath()
    for (n in 0..90) {
        val p = n / 90.0
        brush.alpha = ((.21 + sin(p * 11 + 1).pow(6) * .43) * 255).toInt()
        wave.rewind()
        for (i in 0 until 450) {
            val a = Turn * i / 450
            val r = 145 + cos(3 * a - .8 + p * 4.5) * 15 + sin(2 * a + p * 6) * 7 +
                sin(6 * a - 1.3 + p * 3) * 5 + (p - .5) * 14
            val x = (cos(a) * r).toFloat()
            val y = (sin(a) * r).toFloat()
            if (i == 0) wave.moveTo(x, y) else wave.lineTo(x, y)
        }
        wave.close()
        canvas.drawPath(wave, brush)
    }
    brush.xfermode = null
    brush.shader = null
    brush.style = Paint.Style.FILL
    canvas.withSave {
        repeat(120) { tick ->
            rotate(3f)
            val major = tick % 5 == 0
            brush.alpha = if (major) 216 else 137
            drawRect(-.6f, -118f, .6f, if (major) -111.8f else -115.4f, brush)
        }
    }
    brush.alpha = 255
    brush.setShadowLayer(10f, 0f, 0f, glow.toArgb())
    canvas.drawCircle((116 * cos(-.72)).toFloat(), (116 * sin(-.72)).toFloat(), 5f, brush)
    result.prepareToDraw()
    return result.asImageBitmap()
}

// Render the two non-convex paths into a transparent software canvas once.
// Affected GPU backends can otherwise paint their bounding rectangles.
private val sunSticker by lazy {
    val result = createBitmap(312, 312)
    val canvas = BitmapCanvas(result).apply { scale(3f, 3f) }
    val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 6f
        strokeJoin = Paint.Join.ROUND
    }
    val rays = BitmapPath().apply {
        repeat(28) { i ->
            val a = i * PI / 14
            val r = if (i % 2 == 0) 47f else 29f
            val x = 52f + cos(a).toFloat() * r
            val y = 52f + sin(a).toFloat() * r
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    canvas.drawPath(rays, brush)
    brush.style = Paint.Style.FILL
    brush.color = 0xFFFFAF60.toInt()
    canvas.drawPath(rays, brush)
    brush.style = Paint.Style.STROKE
    brush.color = 0xFF0C3029.toInt()
    brush.strokeWidth = 5f
    brush.strokeCap = Paint.Cap.ROUND
    canvas.drawLine(44f, 39f, 44f, 50f, brush)
    canvas.drawLine(60f, 39f, 60f, 50f, brush)
    brush.strokeWidth = 3.6f
    canvas.drawPath(BitmapPath().apply {
        moveTo(36f, 56f)
        cubicTo(40f, 76f, 65f, 76f, 68f, 56f)
    }, brush)
    result.prepareToDraw()
    result.asImageBitmap()
}

@Composable
internal fun SunSticker(modifier: Modifier = Modifier) {
    Image(sunSticker, contentDescription = null, modifier)
}
