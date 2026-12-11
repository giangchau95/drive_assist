package com.geely.drivemem.feature.charging

import com.geely.drivemem.core.model.ChargeSummary
import com.geely.drivemem.core.model.charging.ChargeCurve
import com.geely.drivemem.core.model.charging.ChargingOverview
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ChargingUiState(
    val periodDays: Int = 30,
    val overview: ChargingOverview? = null,
    val selectedId: Long = -1,
    val dialog: ChargingDialog? = null,
    val notice: String? = null,
) {
    val selected: ChargeSummary? get() = overview?.sessions?.firstOrNull { it.id == selectedId }
}

sealed interface ChargingDialog {
    data class Cost(val session: ChargeSummary, val lastDcPrice: Long) : ChargingDialog
    /** [curve] null while it loads. */
    data class Curve(val session: ChargeSummary, val curve: ChargeCurve?) : ChargingDialog
}

sealed interface ChargingAction {
    data object Refresh : ChargingAction
    data class SelectPeriod(val days: Int) : ChargingAction
    data class Select(val id: Long) : ChargingAction
    data class EditCost(val session: ChargeSummary) : ChargingAction
    data class ShowCurve(val session: ChargeSummary) : ChargingAction
    /** "× kWh": the typed value was a price per kWh; remembered as the last DC price. */
    data class RememberDcPrice(val vndPerKwh: Long) : ChargingAction
    data class SaveCost(val id: Long, val vnd: Long) : ChargingAction
    data object DismissDialog : ChargingAction
    data object NoticeShown : ChargingAction
}

/** Row texts (ChargeSession.Summary helpers). */
object ChargeLabels {
    fun title(s: ChargeSummary): String =
        SimpleDateFormat(com.geely.drivemem.core.model.tx("d MMM  HH:mm", "d/M  HH:mm"), Locale.US).format(Date(s.startWallMs)) + " → " +
            SimpleDateFormat("HH:mm", Locale.US).format(Date(s.endWallMs))

    fun duration(s: ChargeSummary): String {
        val sec = s.durationS
        return "${sec / 3600}:" + String.format(Locale.US, "%02d", (sec % 3600) / 60)
    }

    fun cost(s: ChargeSummary): String? = s.cost?.let { String.format(Locale.US, "%,.0f ₫", it) }

    fun costPerKwh(s: ChargeSummary): String? =
        if (s.cost == null || s.kwh <= 0) null else String.format(Locale.US, "%,.0f ₫/kWh", s.cost!! / s.kwh)

    fun vnd(value: Double): String = String.format(Locale.US, "%,.0f ₫", value)

    /** Digits only, at most 12 (ChargeCostDialog.valueFromText). */
    fun valueFromText(text: String): Long = text.filter(Char::isDigit).take(12).ifEmpty { "0" }.toLong()

    fun groupDigits(value: Long): String = String.format(Locale.US, "%,d", value)
}
