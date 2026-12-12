package com.geely.drivemem.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.geely.drivemem.core.designsystem.theme.DaTheme

/**
 * Home-style key number card used by the stats tabs: title, one big value, then up to
 * three label/value lines. Lines whose value is null are left out (no "—" rows).
 * [highlight] tints the card so the most useful number stands out.
 */
@Composable
fun DaKpiCard(
    title: String,
    value: AnnotatedString,
    lines: List<Pair<String, String?>>,
    modifier: Modifier = Modifier,
    valueColor: Color = DaTheme.colors.text,
    highlight: Boolean = false,
) {
    val c = DaTheme.colors
    DaCard(modifier, contentPadding = PaddingValues(0.dp)) {
        Column(
            Modifier.fillMaxSize()
                .then(if (highlight) Modifier.background(c.accentSoft) else Modifier)
                .padding(horizontal = 18.dp, vertical = 12.dp),
        ) {
            DaCardTitle(title)
            Text(
                value,
                style = DaTheme.typography.display.copy(fontSize = 36.sp, lineHeight = 42.sp),
                color = valueColor,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            lines.filter { it.second != null }.take(3).forEach { (l, v) ->
                Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                    Text(l, style = DaTheme.typography.caption, color = c.textDim, modifier = Modifier.weight(1f), maxLines = 1)
                    Text(v!!, style = DaTheme.typography.caption.copy(fontWeight = FontWeight.SemiBold), color = c.text, maxLines = 1)
                }
            }
        }
    }
}

/** "58.0 km" with the unit drawn small, like the Home cards. */
fun kpiValue(value: String, unit: String = ""): AnnotatedString = buildAnnotatedString {
    append(value)
    if (unit.isNotEmpty()) withStyle(SpanStyle(fontSize = 0.4.em, fontWeight = FontWeight.Medium)) { append(" $unit") }
}

/** Height of the KPI row on the full-width screen. */
val DaKpiRowHeight = 150.dp
