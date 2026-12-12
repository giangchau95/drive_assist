package com.geely.drivemem.feature.dashboard

import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.i18n.LocalAppLanguage
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.geely.drivemem.core.designsystem.component.DaButton
import com.geely.drivemem.core.designsystem.component.DaButtonStyle
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.component.DaCardTitle
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.dashboard.LiveCar
import com.geely.drivemem.core.model.home.LauncherApp
import com.geely.drivemem.core.model.home.VolumeState
import java.util.Locale

/**
 * Battery colour that changes smoothly with level, as the person asked:
 * 50..100% light green -> deep green, 20..50% light green -> light yellow, below 20% deep yellow.
 */
internal fun batteryColor(soc: Int?): Color {
    if (soc == null) return Color(0xFF8A93A3)
    val s = soc.coerceIn(0, 100)
    return when {
        s >= 50 -> lerp(BatLightGreen, BatDeepGreen, (s - 50) / 50f)
        s >= 20 -> lerp(BatLightYellow, BatLightGreen, (s - 20) / 30f)
        else -> BatDeepYellow
    }
}

private val BatDeepGreen = Color(0xFF16A34A)
private val BatLightGreen = Color(0xFF86EFAC)
private val BatLightYellow = Color(0xFFFDE68A)
private val BatDeepYellow = Color(0xFFEAB308)

/** Active gear colour: P red, R yellow, N the accent (as before), D green. */
@Composable
internal fun gearColor(g: String): Pair<Color, Color> {
    val c = DaTheme.colors
    return when (g) {
        "P" -> Color(0xFFEF4444) to Color.White
        "R" -> Color(0xFFEAB308) to Color(0xFF1A1A1A)
        "D" -> Color(0xFF22C55E) to Color.White
        else -> c.accent to c.onAccent
    }
}

/**
 * Drive and battery in one card (GeelyOS-like): the EX2 photo in the middle, gears and speed on
 * the left, battery level, range and odometer on the right; battery bar and state tiles below.
 */
@Composable
internal fun DriveBatteryCard(live: LiveCar, modifier: Modifier) {
    val c = DaTheme.colors
    val soc = live.socPct
    val color by animateColorAsState(batteryColor(soc), label = "soc-color")
    val fraction by animateFloatAsState(((soc ?: 0) / 100f).coerceIn(0f, 1f), label = "soc")
    DaCard(modifier, contentPadding = PaddingValues(horizontal = 22.dp, vertical = 18.dp)) {
        CardTitle(tr("Drive & Battery", "Lái xe & Pin"))
        Row(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            // Left: gear selector, then speed.
            Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Row(
                        Modifier.clip(DaTheme.shapes.control).background(c.tile)
                            .border(DaTheme.shapes.strokeWidth, c.stroke, DaTheme.shapes.control).padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf("P", "R", "N", "D").forEach { g ->
                            val on = live.gear == g
                            val (activeBg, activeFg) = gearColor(g)
                            val bg by animateColorAsState(if (on) activeBg else Color.Transparent, label = "gear-$g")
                            Box(Modifier.size(46.dp).clip(DaTheme.shapes.control).background(bg), contentAlignment = Alignment.Center) {
                                Text(g, style = DaTheme.typography.headline.copy(fontWeight = FontWeight.Bold), color = if (on) activeFg else c.textDim)
                            }
                        }
                    }
                    Text(DashboardText.gearName(live.gear, LocalAppLanguage.current), style = DaTheme.typography.caption, color = c.textDim, modifier = Modifier.padding(top = 4.dp))
                }
                // Speed: the km/h unit names it, no caption (keeps the column short).
                BigValue(DashboardText.whole(live.speedKmh), "km/h", size = 64)
            }
            // Middle: the car.
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(R.drawable.ex2_front),
                contentDescription = "Geely EX2",
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 16.dp),
            )
            // Right: odometer on top, range, battery level at the bottom next to the bar.
            Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.SpaceBetween) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(live.odometerKm?.let { String.format(Locale.US, "%,.0f km", it) } ?: "—", style = DaTheme.typography.label, color = c.text, maxLines = 1)
                    Text(tr("Odometer", "ODO"), style = DaTheme.typography.caption, color = c.textDim)
                }
                Column(horizontalAlignment = Alignment.End) {
                    BigValue(live.rangeKm?.let { String.format(Locale.US, "%.0f", it) } ?: "—", "km", size = 44)
                    Text(tr("Range", "Quãng đường còn"), style = DaTheme.typography.caption, color = c.textDim)
                }
                Box(Modifier.clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.18f)).padding(horizontal = 14.dp, vertical = 4.dp)) {
                    Text(DashboardText.socPercent(live.socExact, soc, LocalAppLanguage.current), style = DaTheme.typography.headline.copy(fontWeight = FontWeight.Bold), color = color)
                }
            }
        }
        // Battery bar, then state tiles.
        Box(
            Modifier.padding(top = 10.dp).fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(c.tile),
        ) {
            Box(
                Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(RoundedCornerShape(7.dp))
                    .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.6f), color))),
            )
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FactTile(tr("State", "Trạng thái"), DashboardText.chargeState(live, LocalAppLanguage.current), Modifier.weight(1f), if (live.charging == true) c.good else c.text)
            FactTile(tr("A/C", "Điều hoà"), when (live.acOn) { true -> tr("On", "Bật"); false -> tr("Off", "Tắt"); null -> "—" }, Modifier.weight(0.6f))
        }
    }
}

/** Media volume with a slider and -/+ buttons; changes the head unit's real volume. */
@Composable
internal fun VolumeCard(volume: VolumeState, onAction: (DashboardAction) -> Unit, modifier: Modifier) {
    val c = DaTheme.colors
    // While dragging, show the finger's value; otherwise the system's.
    var dragging by remember { mutableStateOf<Float?>(null) }
    val max = volume.max.coerceAtLeast(1)
    val shown = dragging ?: volume.level.toFloat()
    // Small card at the end of the stats row: level in the title, slider, then -/+.
    DaCard(modifier, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)) {
        CardTitle(tr("Volume", "Âm lượng"))
        Spacer(Modifier.weight(1f))
        Text(
            if (volume.available) "${Math.round(shown * 100f / max)}%" else "—",
            style = DaTheme.typography.display.copy(fontSize = 56.sp, lineHeight = 62.sp),
            color = c.text,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        // Wide card: − slider + on one line; narrow: slider above the two keys.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val wide = maxWidth > 480.dp
            val slider: @Composable (Modifier) -> Unit = { m ->
                Slider(
                    value = shown,
                    onValueChange = {
                        dragging = it
                        // Only whole steps reach the car; the view model drops repeats.
                        onAction(DashboardAction.SetVolume(Math.round(it)))
                    },
                    // On release the thumb settles on the step that was sent (shown until the car confirms).
                    onValueChangeFinished = { dragging = null },
                    valueRange = 0f..max.toFloat(),
                    enabled = volume.available,
                    colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = c.tile),
                    modifier = m,
                )
            }
            if (wide) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    StepButton("−", volume.available, Modifier.width(96.dp)) { onAction(DashboardAction.StepVolume(-1)) }
                    slider(Modifier.weight(1f))
                    StepButton("+", volume.available, Modifier.width(96.dp)) { onAction(DashboardAction.StepVolume(1)) }
                }
            } else {
                Column {
                    slider(Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StepButton("−", volume.available, Modifier.weight(1f)) { onAction(DashboardAction.StepVolume(-1)) }
                        StepButton("+", volume.available, Modifier.weight(1f)) { onAction(DashboardAction.StepVolume(1)) }
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            if (volume.available) tr("Level ${Math.round(shown)} of ${volume.max}", "Mức ${Math.round(shown)}/${volume.max}") else tr("Not available", "Không khả dụng"),
            style = DaTheme.typography.caption,
            color = c.textDim,
        )
    }
}

/** Square −/+ key: same tile and border at rest and pressed (only the ripple shows the press). */
@Composable
private fun StepButton(label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = DaTheme.colors
    Box(
        modifier
            .height(DaTheme.spacing.touchTarget)
            .clip(DaTheme.shapes.control)
            .background(c.tile)
            .border(DaTheme.shapes.strokeWidth, c.stroke, DaTheme.shapes.control)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = DaTheme.typography.title, color = if (enabled) c.text else c.textDim)
    }
}

/** Pinned apps; tap to open, the last tile adds or removes apps. */
@Composable
internal fun AppsCard(apps: List<LauncherApp>, onAction: (DashboardAction) -> Unit, modifier: Modifier) {
    val c = DaTheme.colors
    DaCard(modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 10.dp)) {
        DaCardTitle(tr("Apps", "Ứng dụng")) {
            Text(
                tr("All apps", "Tất cả"),
                style = DaTheme.typography.label,
                color = c.cool,
                modifier = Modifier.clip(DaTheme.shapes.control).clickable(role = Role.Button) { onAction(DashboardAction.OpenAllApps) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            Text(
                if (apps.isEmpty()) "" else tr("Edit", "Sửa"),
                style = DaTheme.typography.label,
                color = c.cool,
                modifier = Modifier.clip(DaTheme.shapes.control).clickable(role = Role.Button) { onAction(DashboardAction.OpenAppPicker) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        // 56 dp icons: at x1.0 on the car's 890 dp window the card is ~200 dp tall, so names still fit.
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            apps.take(MAX_TILES - 1).forEach { app ->
                AppTile(app.label, { onAction(DashboardAction.LaunchApp(app.packageName)) }, Modifier.weight(1f)) { AppIcon(app) }
            }
            AppTile(if (apps.isEmpty()) tr("Add apps", "Thêm ứng dụng") else tr("Add", "Thêm"), { onAction(DashboardAction.OpenAppPicker) }, Modifier.weight(1f)) {
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).border(1.5.dp, c.stroke, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    Text("+", style = DaTheme.typography.title, color = c.cool)
                }
            }
            repeat((MAX_TILES - 1 - apps.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private const val MAX_TILES = 10

@Composable
private fun AppTile(label: String, onClick: () -> Unit, modifier: Modifier, icon: @Composable () -> Unit) {
    Column(
        modifier.clip(DaTheme.shapes.control).clickable(role = Role.Button, onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        icon()
        Text(
            label,
            style = DaTheme.typography.caption,
            color = DaTheme.colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp),
        )
    }
}

/** The app's own launcher icon; a letter tile when it can't be loaded (tests, removed apps). */
@Composable
private fun AppIcon(app: LauncherApp, size: Int = 56) {
    val context = LocalContext.current
    // Decoded off the main thread: a picker full of icons must not stall the UI.
    val bitmap: ImageBitmap? by androidx.compose.runtime.produceState<ImageBitmap?>(IconCache[app.packageName], app.packageName) {
        if (value != null) return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { loadIcon(context, app.packageName, size) }
    }
    val icon = bitmap
    if (icon != null) {
        Image(icon, contentDescription = null, modifier = Modifier.size(size.dp))
    } else {
        val c = DaTheme.colors
        Box(Modifier.size(size.dp).clip(RoundedCornerShape(14.dp)).background(c.accentSoft), contentAlignment = Alignment.Center) {
            Text(app.label.take(1).uppercase(), style = DaTheme.typography.title, color = c.text)
        }
    }
}

/** Pick apps to pin: tap to add or remove, in the order tapped. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppPicker(apps: List<LauncherApp>, pinned: Set<String>, onAction: (DashboardAction) -> Unit, launches: Boolean = false) {
    val c = DaTheme.colors
    val close = { onAction(DashboardAction.CloseAppPicker) }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DaCard(Modifier.width(1300.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (launches) {
                        Text(tr("All apps", "Tất cả ứng dụng"), style = DaTheme.typography.title, color = c.text)
                        Text(tr("${apps.size} apps. Tap one to open it.", "${apps.size} ứng dụng. Chạm để mở."), style = DaTheme.typography.caption, color = c.textDim)
                    } else {
                        Text(tr("Pin apps to Home", "Ghim ứng dụng ra Trang chủ"), style = DaTheme.typography.title, color = c.text)
                        Text(tr("Tap an app to add or remove it. ${pinned.size} pinned, up to ${MAX_TILES - 1} show on Home.", "Chạm vào ứng dụng để thêm hoặc bỏ. Đã ghim ${pinned.size}, Trang chủ hiện tối đa ${MAX_TILES - 1}."), style = DaTheme.typography.caption, color = c.textDim)
                    }
                }
                DaButton(if (launches) tr("Close", "Đóng") else tr("Done", "Xong"), close, style = DaButtonStyle.Primary)
            }
            Spacer(Modifier.height(16.dp))
            if (apps.isEmpty()) {
                Text(tr("No apps found.", "Không tìm thấy ứng dụng."), style = DaTheme.typography.body, color = c.textDim)
            }
            FlowRow(
                Modifier.heightIn(max = 640.dp).verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // CarPlay is always on the card, so the pin picker leaves it out.
                apps.filter { launches || it.packageName != com.geely.drivemem.core.model.home.ProjectionApps.CARPLAY_PACKAGE }.forEach { app ->
                    val on = !launches && app.packageName in pinned
                    Column(
                        Modifier
                            .width(140.dp)
                            .clip(DaTheme.shapes.control)
                            .background(if (on) c.accentSoft else c.tile)
                            .border(if (on) 1.5.dp else DaTheme.shapes.strokeWidth, if (on) c.accent else c.stroke, DaTheme.shapes.control)
                            .clickable(role = if (launches) Role.Button else Role.Checkbox) {
                                if (launches) {
                                    onAction(DashboardAction.CloseAppPicker)
                                    onAction(DashboardAction.LaunchApp(app.packageName))
                                } else {
                                    onAction(DashboardAction.TogglePin(app.packageName))
                                }
                            }
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AppIcon(app, 48)
                        Text(
                            app.label,
                            style = DaTheme.typography.caption,
                            color = c.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 8.dp, start = 6.dp, end = 6.dp),
                        )
                        if (app.projection) {
                            Text(
                                tr("Phone link", "Kết nối ĐT"),
                                style = DaTheme.typography.caption.copy(fontSize = 13.sp, lineHeight = 16.sp),
                                color = c.cool,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

private object IconCache {
    private val map = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()
    operator fun get(pkg: String): ImageBitmap? = map[pkg]
    operator fun set(pkg: String, bmp: ImageBitmap) {
        map[pkg] = bmp
    }
}

private fun loadIcon(context: android.content.Context, pkg: String, size: Int): ImageBitmap? = runCatching {
    val d = context.packageManager.getApplicationIcon(pkg)
    // Fixed pixel size: icons are small and the cache is shared by the card and the picker.
    val px = (size * 2).coerceAtLeast(1)
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    d.setBounds(0, 0, px, px)
    d.draw(AndroidCanvas(bmp))
    bmp.asImageBitmap().also { IconCache[pkg] = it }
}.getOrNull()
