package com.geely.drivemem.feature.daily

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.designsystem.theme.Onest
import com.geely.drivemem.core.model.stats.HourlySpeed
import java.util.Locale

/** 24 stacked bars: km driven in each hour, split by speed band. */
@Composable
internal fun HourlySpeedChart(data: HourlySpeed?, colors: List<Color>, modifier: Modifier = Modifier) {
    val m = rememberTextMeasurer()
    val dim = DaTheme.colors.textDim
    val style = TextStyle(fontFamily = Onest, fontSize = 13.sp, color = dim)
    Canvas(modifier.fillMaxWidth().defaultMinSize(minHeight = 170.dp)) {
        val left = 36.dp.toPx()
        val bottom = size.height - 22.dp.toPx()
        val top = 8.dp.toPx()
        val max = data?.maxHourlyTotalKm ?: 0.0
        if (max <= 0.0) {
            val t = m.measure(com.geely.drivemem.core.model.tx("No trips recorded", "Không có chuyến nào"), style.copy(fontSize = 15.sp))
            drawText(t, topLeft = Offset((size.width - t.size.width) / 2f, (size.height - t.size.height) / 2f))
            return@Canvas
        }
        val scaleMax = max * 1.15
        for (i in 0..3) {
            val v = scaleMax * i / 3
            val y = bottom - ((bottom - top) * i / 3f)
            if (i > 0) drawLine(dim.copy(alpha = 0.18f), Offset(left, y), Offset(size.width, y), strokeWidth = 0.7.dp.toPx())
            val t = m.measure(String.format(Locale.US, if (scaleMax < 3) "%.1f" else "%.0f", v), style)
            drawText(t, topLeft = Offset(left - 6.dp.toPx() - t.size.width, y - t.size.height / 2f))
        }
        drawLine(dim.copy(alpha = 0.35f), Offset(left, bottom), Offset(size.width, bottom), strokeWidth = 1.dp.toPx())
        val slot = (size.width - left) / 24f
        val w = slot * 0.72f
        for (h in 0 until 24) {
            val x = left + slot * h + (slot - w) / 2f
            var y = bottom
            data!!.km[h].forEachIndexed { band, km ->
                val bh = (km / scaleMax * (bottom - top)).toFloat()
                if (bh > 0) {
                    y -= bh
                    drawRoundRect(colors[band], Offset(x, y), Size(w, bh), CornerRadius(2f))
                }
            }
            if (slot >= 28.dp.toPx() || h % 2 == 0) {
                val t = m.measure(String.format(Locale.US, "%02d", h), style)
                drawText(t, topLeft = Offset(x + w / 2f - t.size.width / 2f, size.height - t.size.height))
            }
        }
    }
}
