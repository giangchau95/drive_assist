package com.geely.drivemem.feature.trends

import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.i18n.LocalAppLanguage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.geely.drivemem.core.designsystem.component.DaButton
import com.geely.drivemem.core.designsystem.component.DaButtonStyle
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.component.DaDialog
import com.geely.drivemem.core.designsystem.format.DaFormat
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.trends.FullChargeStatus
import com.geely.drivemem.core.model.trends.MonthSummary
import java.util.Locale
import kotlin.math.abs

/** "Monthly summary" (MonthlySummary.show): shown on the first resume of a month, or from the Trends tab. */
@Composable
fun MonthSummaryDialog(summary: MonthSummary, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DaCard(Modifier.width(640.dp)) {
            Text(tr("Monthly summary", "Tổng kết tháng"), style = DaTheme.typography.title, color = DaTheme.colors.text)
            Text(summary.name, style = DaTheme.typography.headline, color = DaTheme.colors.accent)
            val text = MonthSummaryText.of(summary)
            SummaryRow(tr("Distance driven", "Quãng đường đã đi"), text.distance, text.distanceSub)
            SummaryRow(tr("Charging cost", "Chi phí sạc"), text.cost, text.costSub)
            SummaryRow(tr("Charging sessions", "Số lần sạc"), text.sessions, text.sessionsSub)
            Spacer(Modifier.height(22.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                DaButton(tr("Close", "Đóng"), onClose, style = DaButtonStyle.Primary)
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, sub: String) {
    Text(label, style = DaTheme.typography.bodyDim, color = DaTheme.colors.textDim, modifier = Modifier.padding(top = 12.dp))
    Text(value, style = DaTheme.typography.title, color = DaTheme.colors.text)
    if (sub.isNotBlank()) Text(sub.trim(), style = DaTheme.typography.caption, color = DaTheme.colors.textDim)
}

data class MonthSummaryText(
    val distance: String,
    val distanceSub: String,
    val cost: String,
    val costSub: String,
    val sessions: String,
    val sessionsSub: String,
) {
    companion object {
        fun of(s: MonthSummary): MonthSummaryText {
            val perKm = if (s.cost > 0 && s.km >= 1.0) String.format(Locale.US, "%,.0f đ/km", s.cost / s.km) else ""
            val costSub = if (s.cost <= 0) {
                com.geely.drivemem.core.model.tx("Enter DC prices in Charging history to complete this", "Nhập giá sạc DC trong Lịch sử sạc để hoàn thiện")
            } else {
                perKm + if (s.hasPrev) change(s.cost, s.prevCost) else ""
            }
            return MonthSummaryText(
                distance = DaFormat.kmGrouped(s.km),
                distanceSub = if (s.hasPrev) change(s.km, s.prevKm) else "",
                cost = if (s.cost > 0) DaFormat.vnd(s.cost) else "—",
                costSub = costSub,
                sessions = String.format(Locale.US, "%d  ·  %.0f kWh", s.charges, s.kwhCharged),
                sessionsSub = when {
                    s.fullCharges == 1 -> com.geely.drivemem.core.model.tx("1 full charge to 100%", "1 lần sạc đầy 100%")
                    s.fullCharges > 1 -> com.geely.drivemem.core.model.tx("${s.fullCharges} full charges to 100%", "${s.fullCharges} lần sạc đầy 100%")
                    else -> com.geely.drivemem.core.model.tx("No charge to 100% this month", "Tháng này chưa sạc đầy 100%")
                },
            )
        }

        fun change(cur: Double, prev: Double): String {
            if (prev <= 0) return ""
            val pct = (cur - prev) / prev * 100.0
            if (abs(pct) < 0.5) return com.geely.drivemem.core.model.tx("  (same as the month before)", "  (bằng tháng trước)")
            return String.format(Locale.US, com.geely.drivemem.core.model.tx("  (%s%.0f%% vs the month before)", "  (%s%.0f%% so với tháng trước)"), if (pct > 0) "▲ " else "▼ ", abs(pct))
        }
    }
}

/** "Time for a full charge" (FullChargeReminder), shown on resume while parked. */
@Composable
fun FullChargeReminderDialog(status: FullChargeStatus, onRemindTomorrow: () -> Unit, onOk: () -> Unit) {
    val first = if (status.lastFullMs > 0) {
        tr(
            "${status.daysSince} days since the last 100% charge (${FullChargeText.dateText(status.lastFullMs)}).",
            "Đã ${status.daysSince} ngày từ lần sạc đầy 100% gần nhất (${FullChargeText.dateText(status.lastFullMs)}).",
        )
    } else {
        tr("No 100% charge recorded in the last ${status.daysSince} days.", "Chưa sạc đầy 100% trong ${status.daysSince} ngày qua.")
    }
    DaDialog(
        title = tr("Time for a full charge", "Đến lúc sạc đầy"),
        message = first + tr(
            "\n\nAn LFP battery should be charged to 100% at least once or twice a month. It lets the " +
                "battery system recalibrate, so the percentage and range stay accurate. Charge to 100% the next time you plug in.",
            "\n\nPin LFP nên được sạc đầy 100% ít nhất một hai lần mỗi tháng để hệ thống pin tự hiệu chỉnh, " +
                "giúp phần trăm pin và quãng đường chính xác. Hãy sạc đầy 100% ở lần cắm sạc tới.",
        ),
        onDismiss = onOk,
    ) {
        DaButton(tr("Remind me tomorrow", "Nhắc lại ngày mai"), onRemindTomorrow)
        DaButton("OK", onOk, style = DaButtonStyle.Primary)
    }
}

