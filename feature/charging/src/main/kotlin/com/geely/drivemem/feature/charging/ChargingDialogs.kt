package com.geely.drivemem.feature.charging

import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.i18n.LocalAppLanguage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.geely.drivemem.core.designsystem.component.DaButton
import com.geely.drivemem.core.designsystem.component.DaButtonStyle
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.ChargeSummary
import java.util.Locale
import kotlin.math.roundToLong

@Composable
internal fun ChargingDialogs(uiState: ChargingUiState, onAction: (ChargingAction) -> Unit) {
    val dismiss = { onAction(ChargingAction.DismissDialog) }
    when (val d = uiState.dialog) {
        null -> Unit
        is ChargingDialog.Cost -> ChargeCostDialog(
            session = d.session,
            lastDcPrice = d.lastDcPrice,
            onRememberDcPrice = { onAction(ChargingAction.RememberDcPrice(it)) },
            onSave = { onAction(ChargingAction.SaveCost(d.session.id, it)) },
            onDismiss = dismiss,
        )
        is ChargingDialog.Curve -> ChargeCurveDialog(d, dismiss)
    }
}

/** Total cost of one session; "× kWh" turns a price per kWh into the total (ChargeCostDialog). */
@Composable
fun ChargeCostDialog(
    session: ChargeSummary,
    lastDcPrice: Long,
    onRememberDcPrice: (Long) -> Unit,
    onSave: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    fun formatted(v: Long) = ChargeLabels.groupDigits(v).let { TextFieldValue(it, TextRange(0, it.length)) }
    var field by remember { mutableStateOf(formatted(session.cost?.roundToLong() ?: 0L)) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun value() = ChargeLabels.valueFromText(field.text)
    fun setTotal(v: Long) {
        val s = ChargeLabels.groupDigits(v)
        field = TextFieldValue(s, TextRange(s.length))
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DaCard(Modifier.width(820.dp)) {
            Text(tr("Charge Cost", "Chi phí sạc"), style = DaTheme.typography.title, color = DaTheme.colors.text)
            val range = if (session.socStart < 0 || session.socEnd < 0) "" else "${session.socStart}% ➔ ${session.socEnd}%"
            Text(
                String.format(Locale.US, "+%.1f kWh  •  %s", session.kwh, range),
                style = DaTheme.typography.bodyDim,
                color = DaTheme.colors.textDim,
                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
            )
            OutlinedTextField(
                value = field,
                onValueChange = { v ->
                    val s = ChargeLabels.groupDigits(ChargeLabels.valueFromText(v.text))
                    field = TextFieldValue(s, TextRange(s.length))
                },
                placeholder = { Text(tr("Total cost in VND (e.g. 150,000)", "Tổng tiền (VND, vd. 150,000)")) },
                singleLine = true,
                textStyle = DaTheme.typography.title.copy(color = DaTheme.colors.text),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = DaTheme.colors.accent,
                    unfocusedBorderColor = DaTheme.colors.stroke,
                    cursorColor = DaTheme.colors.accent,
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                DaButton(tr("Cancel", "Huỷ"), onDismiss)
                DaButton("× kWh", {
                    val perKwh = value()
                    onRememberDcPrice(perKwh)
                    setTotal((perKwh * session.kwh).roundToLong())
                })
                if (lastDcPrice > 0) {
                    DaButton(tr("Last price: ", "Giá trước: ") + "${ChargeLabels.groupDigits(lastDcPrice)}/kWh", {
                        setTotal((lastDcPrice * session.kwh).roundToLong())
                    })
                }
                DaButton(tr("Save", "Lưu"), { onSave(value()) }, style = DaButtonStyle.Primary)
            }
        }
    }
}

@Composable
private fun ChargeCurveDialog(d: ChargingDialog.Curve, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DaCard(Modifier.width(1000.dp)) {
            Text(tr("Charging power over time", "Công suất sạc theo thời gian"), style = DaTheme.typography.title, color = DaTheme.colors.text)
            val curve = d.curve
            when {
                curve == null -> Text("…", style = DaTheme.typography.body, color = DaTheme.colors.textDim, modifier = Modifier.padding(vertical = 36.dp))
                curve.powerKw.isEmpty() -> Text(
                    tr("Samples are no longer available for this session.", "Không còn dữ liệu mẫu cho phiên sạc này."),
                    style = DaTheme.typography.bodyDim,
                    color = DaTheme.colors.textDim,
                    modifier = Modifier.padding(vertical = 36.dp),
                )
                else -> {
                    ChargeCurveChart(curve, d.session.isDcfc, Modifier.padding(top = 12.dp))
                    if (curve.batteryTempC.isEmpty()) {
                        Text(
                            tr("No battery-temperature data for this session — the OBD2 dongle wasn't connected.", "Không có nhiệt độ pin cho phiên này (chưa cắm OBD2)."),
                            style = DaTheme.typography.caption,
                            color = DaTheme.colors.textDim,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End) {
                DaButton(tr("Close", "Đóng"), onDismiss, style = DaButtonStyle.Primary)
            }
        }
    }
}
