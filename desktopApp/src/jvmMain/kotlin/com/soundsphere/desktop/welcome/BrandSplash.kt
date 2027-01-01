package com.soundsphere.desktop.welcome

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.app_name
import com.metrolist.shared.generated.resources.soundsphere_mark
import com.metrolist.shared.generated.resources.splash_tagline
import com.metrolist.shared.ui.navigation.rememberNavigationMotion
import com.soundsphere.shared.mascot.Mascot
import com.soundsphere.shared.mascot.MascotMood
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Every new picture redraws the whole window, so this stays near 30 a second. */
private const val FRAME_PAUSE_MS = 25L

private val Night = Color(0xFF04101F)
private val PaleBlue = Color(0xFFB9D6E6)
private val Mint = Color(0xFF45E6D0)
private val Teal = Color(0xFF2FD3C9)
private val Blue = Color(0xFF1F6FE0)
private val Shimmer = listOf(Color(0xFF5FF0DC), Color(0xFF5AA2FF), Color.White, Color(0xFF5AA2FF), Color(0xFF5FF0DC))
private val LogoFont by lazy { FontFamily(Font("fonts/bbh_bartle_regular.ttf")) }

/** Seconds since it appeared, for movement that never ends. Stands still when motion is off. */
@Composable
private fun rememberBrandClock(moves: Boolean): FloatState {
    val clock = remember { mutableFloatStateOf(1f) }
    LaunchedEffect(moves) {
        if (!moves) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { clock.floatValue = 1f + (it - start) / 1e9f }
            delay(FRAME_PAUSE_MS)
        }
    }
    return clock
}

/** The animated welcome from the phone: rolling waves, music bars, the logo, the name and the dancing mascot. */
@Composable
fun BrandSplash(modifier: Modifier = Modifier) {
    val moves = rememberNavigationMotion().enabled
    val clock = rememberBrandClock(moves)
    Box(modifier.clipToBounds()) {
        Backdrop(clock)
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            FloatingLogo(clock)
            Spacer(Modifier.height(20.dp))
            ShimmeringName(clock)
            Spacer(Modifier.height(10.dp))
            Text(stringResource(Res.string.splash_tagline), color = PaleBlue, fontSize = 16.sp)
            Spacer(Modifier.height(36.dp))
            Mascot(MascotMood.DANCING, beat = { null }, modifier = Modifier.size(width = 96.dp, height = 112.dp), moves = moves)
        }
    }
}

@Composable
private fun Backdrop(clock: FloatState) {
    val wave = remember { Path() }
    Canvas(Modifier.fillMaxSize()) {
        val seconds = clock.floatValue
        drawRect(
            Brush.linearGradient(0f to Night, 0.55f to Color(0xFF062A4A), 1f to Color(0xFF05485A), end = Offset(size.width, size.height)),
        )
        drawWave(wave, 170.dp.toPx(), 18.dp.toPx(), 420.dp.toPx(), -seconds / 26, Blue.copy(alpha = 0.16f))
        drawWave(wave, 130.dp.toPx(), 14.dp.toPx(), 280.dp.toPx(), seconds / 16, Teal.copy(alpha = 0.13f))
        drawBars(seconds)
    }
}

/** Draws a wave [top] above the bottom edge. [travel] counts how many widths of the screen it has rolled. */
private fun DrawScope.drawWave(
    path: Path,
    top: Float,
    height: Float,
    length: Float,
    travel: Float,
    color: Color,
) {
    path.rewind()
    path.moveTo(0f, size.height)
    val step = length / 24
    var x = 0f
    while (x < size.width + step) {
        val angle = 2 * PI.toFloat() * (x + travel * 1200.dp.toPx()) / length
        path.lineTo(x, size.height - top + height * sin(angle))
        x += step
    }
    path.lineTo(x, size.height)
    path.close()
    drawPath(path, color)
}

private fun DrawScope.drawBars(seconds: Float) {
    val spacing = 15.dp.toPx()
    val width = 9.dp.toPx()
    val count = (size.width / spacing).toInt() + 1
    val brush = Brush.verticalGradient(listOf(Mint, Blue), size.height - 90.dp.toPx(), size.height)
    for (i in 0 until count) {
        // Uneven speeds and heights, so the bars never move as one.
        val tall = (38 + 26 * sin(i * 0.9f) + 20 * abs(sin(i * 2.3f))).dp.toPx()
        val level = 0.62f + 0.38f * sin(seconds * (3.6f + 2.2f * abs(sin(i * 5.1f))) + i * 1.7f)
        val height = tall * level
        drawRoundRect(
            brush = brush,
            topLeft = Offset(i * spacing + (spacing - width) / 2, size.height - height),
            size = Size(width, height + width),
            cornerRadius = CornerRadius(width / 2),
            alpha = 0.55f,
        )
    }
}

/** The logo, gently floating, with rings of sound spreading from it. */
@Composable
private fun FloatingLogo(clock: FloatState) {
    Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            for (i in 0..2) {
                val age = (clock.floatValue / 4.2f + i / 3f) % 1f
                drawCircle(Teal, radius = size.minDimension * (0.36f + 0.26f * age), alpha = 0.55f * (1 - age), style = Stroke(1.5.dp.toPx()))
            }
        }
        Image(
            painter = painterResource(Res.drawable.soundsphere_mark),
            contentDescription = null,
            modifier =
                Modifier.fillMaxSize().graphicsLayer {
                    val sway = sin(clock.floatValue * 1.26f)
                    translationY = -4.dp.toPx() * sway
                    rotationZ = 2 * sway
                },
        )
    }
}

/** The app's name with light running through it. */
@Composable
private fun ShimmeringName(clock: FloatState) {
    BasicText(
        text = stringResource(Res.string.app_name).uppercase(),
        style = TextStyle(color = Color.White, fontFamily = LogoFont, fontSize = 25.sp),
        maxLines = 1,
        modifier =
            Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val start = size.width * 1.4f * (clock.floatValue / 4f)
                    drawRect(
                        Brush.linearGradient(
                            Shimmer,
                            start = Offset(start, 0f),
                            end = Offset(start + size.width * 1.4f, 0f),
                            tileMode = TileMode.Repeated,
                        ),
                        blendMode = BlendMode.SrcIn,
                    )
                },
    )
}
