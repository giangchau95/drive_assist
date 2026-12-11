package com.geely.drivemem.ui.demo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.geely.drivemem.core.common.DemoMode
import com.geely.drivemem.core.designsystem.component.DaButton
import com.geely.drivemem.core.designsystem.component.DaButtonStyle
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.component.DaSegmented
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.engine.car.PropIds
import com.geely.drivemem.core.engine.demo.DemoCarPropertySource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class DemoViewModel @Inject constructor(val car: DemoCarPropertySource) : ViewModel()

private data class CarView(val gear: Int, val speed: Float, val soc: Float, val charge: DemoCarPropertySource.ChargeMode, val ac: Boolean, val odo: Float)

private fun DemoCarPropertySource.view() = CarView(gear, speed, soc, chargeMode, acOn, odometer)

/** Preview builds only: a "DEMO" pill that opens controls for the simulated car. */
@Composable
fun BoxScope.DemoOverlay(viewModel: DemoViewModel = hiltViewModel()) {
    val car = viewModel.car
    var open by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf(car.view()) }
    var seeding by remember { mutableStateOf(DemoMode.seeding) }
    LaunchedEffect(Unit) {
        while (DemoMode.seeding) {
            delay(1000)
        }
        seeding = false
    }
    LaunchedEffect(open) {
        // The panel's numbers move while driving or charging; refresh only while it is open.
        while (open) {
            view = car.view()
            delay(1000)
        }
    }
    val c = DaTheme.colors
    Box(
        Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 4.dp, bottom = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(c.warn)
            .clickable(role = Role.Button) { open = true }
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Text(
            if (seeding) "DEMO · preparing history…" else "DEMO",
            style = DaTheme.typography.caption.copy(fontWeight = FontWeight.Bold),
            color = androidx.compose.ui.graphics.Color.Black,
        )
    }
    if (open) {
        Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            DaCard(Modifier.width(900.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Simulated car", style = DaTheme.typography.title, color = c.text)
                        Text(
                            "Preview build only. The app reads these values like the real car's. Charging runs 20x faster.",
                            style = DaTheme.typography.caption,
                            color = c.textDim,
                        )
                    }
                    DaButton("Done", { open = false }, style = DaButtonStyle.Primary)
                }
                Spacer(Modifier.height(18.dp))
                Label("Gear")
                val gears = listOf(PropIds.GEAR_PARK, DemoCarPropertySource.GEAR_R, DemoCarPropertySource.GEAR_N, DemoCarPropertySource.GEAR_D)
                DaSegmented(
                    options = gears,
                    selected = view.gear,
                    label = { when (it) { PropIds.GEAR_PARK -> "P"; DemoCarPropertySource.GEAR_R -> "R"; DemoCarPropertySource.GEAR_N -> "N"; else -> "D" } },
                    onSelect = { car.setGear(it); view = car.view() },
                )
                Label("Speed: ${String.format(Locale.US, "%.0f", view.speed)} km/h" + if (view.gear == PropIds.GEAR_PARK) " (shift out of P to drive)" else "")
                DemoSlider(view.speed, 0f..120f, enabled = view.gear != PropIds.GEAR_PARK && view.gear != DemoCarPropertySource.GEAR_N) {
                    car.setSpeed(it); view = car.view()
                }
                Label("Battery: ${String.format(Locale.US, "%.0f", view.soc)}% · odometer ${String.format(Locale.US, "%,.1f", view.odo)} km")
                DemoSlider(view.soc, 0f..100f) { car.setSoc(it); view = car.view() }
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Column {
                        Label("Charger")
                        DaSegmented(
                            options = DemoCarPropertySource.ChargeMode.entries,
                            selected = view.charge,
                            label = { when (it) { DemoCarPropertySource.ChargeMode.Off -> "Unplugged"; DemoCarPropertySource.ChargeMode.Ac -> "AC 7 kW"; DemoCarPropertySource.ChargeMode.Dc -> "DC 60 kW" } },
                            onSelect = { car.setCharging(it); view = car.view() },
                        )
                    }
                    Column {
                        Label("A/C")
                        DaSegmented(
                            options = listOf(true, false),
                            selected = view.ac,
                            label = { if (it) "On" else "Off" },
                            onSelect = { car.setAc(it); view = car.view() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = DaTheme.typography.label, color = DaTheme.colors.text, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
}

@Composable
private fun DemoSlider(value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean = true, onChange: (Float) -> Unit) {
    val c = DaTheme.colors
    Slider(
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = onChange,
        valueRange = range,
        enabled = enabled,
        colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = c.tile),
    )
}
