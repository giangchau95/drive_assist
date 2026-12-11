package com.geely.drivemem.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.weather.WeatherCondition
import kotlin.math.cos
import kotlin.math.sin

/** Weather glyph drawn in code so it follows the palette (no bitmap icon set to keep in sync). */
@Composable
fun DaWeatherIcon(condition: WeatherCondition, modifier: Modifier = Modifier, size: Dp = 40.dp, isDay: Boolean = true) {
    val sun = DaTheme.colors.heat
    val cloud = DaTheme.colors.textDim
    val water = DaTheme.colors.accent
    val bolt = DaTheme.colors.warn
    val moon = DaTheme.colors.text
    Canvas(modifier.size(size).semantics { contentDescription = condition.label }) {
        val w = this.size.width
        when (condition) {
            WeatherCondition.Clear -> if (isDay) sun(sun, Offset(w * 0.5f, w * 0.5f), w * 0.2f) else moon(moon)
            WeatherCondition.PartlyCloudy -> {
                if (isDay) sun(sun, Offset(w * 0.36f, w * 0.36f), w * 0.15f) else moon(moon, scale = 0.7f, dx = -0.12f)
                cloud(cloud, dy = 0.1f)
            }
            WeatherCondition.Cloudy, WeatherCondition.Unknown -> cloud(cloud)
            WeatherCondition.Fog -> {
                cloud(cloud, dy = -0.1f)
                for (i in 0..1) {
                    val y = w * (0.78f + i * 0.1f)
                    drawLine(cloud, Offset(w * 0.2f, y), Offset(w * 0.8f, y), w * 0.05f, StrokeCap.Round)
                }
            }
            WeatherCondition.Drizzle, WeatherCondition.Rain, WeatherCondition.HeavyRain -> {
                cloud(cloud, dy = -0.12f)
                val drops = if (condition == WeatherCondition.Drizzle) 2 else 3
                val len = if (condition == WeatherCondition.HeavyRain) 0.2f else 0.12f
                for (i in 0 until drops) {
                    val x = w * (0.35f + i * 0.15f)
                    drawLine(water, Offset(x, w * 0.7f), Offset(x - w * 0.05f, w * (0.7f + len)), w * 0.055f, StrokeCap.Round)
                }
            }
            WeatherCondition.Thunderstorm -> {
                cloud(cloud, dy = -0.12f)
                val p = Path().apply {
                    moveTo(w * 0.55f, w * 0.6f)
                    lineTo(w * 0.42f, w * 0.8f)
                    lineTo(w * 0.53f, w * 0.8f)
                    lineTo(w * 0.45f, w * 0.97f)
                    lineTo(w * 0.66f, w * 0.74f)
                    lineTo(w * 0.55f, w * 0.74f)
                    close()
                }
                drawPath(p, bolt)
            }
            WeatherCondition.Snow -> {
                cloud(cloud, dy = -0.12f)
                for (i in 0..2) drawCircle(water, w * 0.04f, Offset(w * (0.35f + i * 0.15f), w * (0.78f + (i % 2) * 0.1f)))
            }
        }
    }
}

private fun DrawScope.sun(color: Color, c: Offset, r: Float) {
    drawCircle(color, r, c)
    for (i in 0 until 8) {
        val a = Math.toRadians(i * 45.0)
        val from = Offset(c.x + (r * 1.45f) * cos(a).toFloat(), c.y + (r * 1.45f) * sin(a).toFloat())
        val to = Offset(c.x + (r * 1.95f) * cos(a).toFloat(), c.y + (r * 1.95f) * sin(a).toFloat())
        drawLine(color, from, to, r * 0.28f, StrokeCap.Round)
    }
}

private fun DrawScope.moon(color: Color, scale: Float = 1f, dx: Float = 0f) {
    val w = size.width
    val r = w * 0.26f * scale
    val c = Offset(w * (0.5f + dx), w * (0.45f + dx))
    val path = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(c, r))
    }
    val cut = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(Offset(c.x + r * 0.55f, c.y - r * 0.35f), r))
    }
    drawPath(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, path, cut), color)
}

private fun DrawScope.cloud(color: Color, dy: Float = 0f) {
    val w = size.width
    val y = w * (0.58f + dy)
    drawCircle(color, w * 0.17f, Offset(w * 0.38f, y))
    drawCircle(color, w * 0.22f, Offset(w * 0.56f, y - w * 0.08f))
    drawRoundRect(
        color,
        topLeft = Offset(w * 0.2f, y),
        size = Size(w * 0.62f, w * 0.17f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.085f),
    )
    drawCircle(color, w * 0.14f, Offset(w * 0.72f, y + w * 0.03f))
}

