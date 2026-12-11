package com.geely.drivemem.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.designsystem.theme.Onest
import kotlin.math.ceil

/**
 * Rounded bars with a value above each and an x label below (BarsView in the smali build).
 * The last bar (the period in progress) is drawn solid, the others faded. When bars get narrow,
 * value labels show only on the last bar and x labels are thinned out from the right.
 */
@Composable
fun DaBarChart(
    values: List<Double>,
    labels: List<String>,
    emptyText: String,
    modifier: Modifier = Modifier,
    height: Dp = 270.dp,
    barColor: Color = DaTheme.colors.accent,
    format: (Double) -> String = { "%.0f".format(it) },
    /** Bar drawn solid (and its labels strong); the others are faded. Defaults to the last one. */
    highlightIndex: Int = values.lastIndex,
    /** When set, tapping a bar reports its index. */
    onBarClick: ((Int) -> Unit)? = null,
    /** Show the value above every bar even when they are narrow. */
    alwaysShowValues: Boolean = false,
) {
    val measurer = rememberTextMeasurer()
    val dim = DaTheme.colors.textDim
    val strong = DaTheme.colors.text
    val labelStyle = TextStyle(fontFamily = Onest, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    val emptyStyle = TextStyle(fontFamily = Onest, fontSize = 17.sp, color = dim)
    val max = values.maxOrNull() ?: 0.0
    val summary = labels.zip(values).joinToString { (l, v) -> "$l ${format(v)}" }
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = if (max > 0) summary else emptyText }
            .then(
                if (onBarClick == null) {
                    Modifier
                } else {
                    Modifier.pointerInput(values.size) {
                        detectTapGestures { p ->
                            val i = (p.x / (size.width.toFloat() / maxOf(1, values.size))).toInt()
                            if (i in values.indices) onBarClick(i)
                        }
                    }
                },
            ),
    ) {
        if (values.isEmpty()) {
            val m = measurer.measure(emptyText, emptyStyle)
            drawText(m, topLeft = Offset((size.width - m.size.width) / 2f, (size.height - m.size.height) / 2f))
            return@Canvas
        }
        val labelPx = 15.sp.toPx()
        val bottom = size.height - (labelPx + 12.dp.toPx())
        val top = labelPx + 10.dp.toPx()
        val n = values.size
        val slot = size.width / n
        val barW = minOf(slot * 0.62f, 54.dp.toPx())
        val gridColor = dim.copy(alpha = 0.12f)
        for (i in 1..3) {
            val y = bottom - (bottom - top) * i / 3f
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }
        drawLine(dim.copy(alpha = 0.33f), Offset(0f, bottom), Offset(size.width, bottom), strokeWidth = 1.dp.toPx())
        // Nothing to draw yet: keep the axis and the x labels so the chart still reads as one.
        if (max <= 0.0 && emptyText.isNotEmpty()) {
            val m = measurer.measure(emptyText, emptyStyle)
            drawText(m, topLeft = Offset((size.width - m.size.width) / 2f, (top + bottom - m.size.height) / 2f))
        }
        val wide = slot >= 44.dp.toPx()
        val every = maxOf(1, ceil(44.dp.toPx() / slot).toInt())
        values.forEachIndexed { i, v ->
            val last = i == highlightIndex
            val cx = i * slot + slot / 2f
            var h = if (max > 0) (v / max).toFloat() * (bottom - top) else 0f
            if (v > 0 && h < 3.dp.toPx()) h = 3.dp.toPx()
            if (h <= 0f && last && onBarClick != null) {
                // Selected empty bar: a short marker on the axis so the selection stays visible.
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(cx - barW / 2f, bottom - 3.dp.toPx()),
                    size = Size(barW, 3.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
            }
            if (h > 0f) {
                drawRoundRect(
                    color = if (last) barColor else barColor.copy(alpha = 0.4f),
                    topLeft = Offset(cx - barW / 2f, bottom - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(9.dp.toPx()),
                )
            }
            val textColor = if (last) strong else dim
            if ((wide || last || alwaysShowValues) && v > 0) {
                val m = measurer.measure(format(v), labelStyle.copy(color = textColor))
                drawText(m, topLeft = Offset(cx - m.size.width / 2f, bottom - h - 6.dp.toPx() - m.size.height))
            }
            if (i < labels.size && (n - 1 - i) % every == 0) {
                val m = measurer.measure(labels[i], labelStyle.copy(color = textColor))
                drawText(m, topLeft = Offset(cx - m.size.width / 2f, size.height - m.size.height))
            }
        }
    }
}
