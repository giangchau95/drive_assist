package com.geely.drivemem.feature.inspector

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geely.drivemem.core.designsystem.component.DaBlockGap
import com.geely.drivemem.core.designsystem.component.DaButton
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.component.DaScreenHeader
import com.geely.drivemem.core.designsystem.component.DaSegmented
import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.tx
import com.geely.drivemem.core.model.vhal.InstalledActivity
import com.geely.drivemem.core.model.vhal.InstalledPackage

@Composable
fun PackagesRoute(tabs: @Composable () -> Unit, modifier: Modifier = Modifier, viewModel: PackagesViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(uiState.notice) {
        val notice = uiState.notice ?: return@LaunchedEffect
        Toast.makeText(context, notice, Toast.LENGTH_LONG).show()
        viewModel.onAction(PackagesAction.NoticeShown)
    }
    PackagesScreen(uiState, viewModel::onAction, tabs, modifier)
    uiState.code?.let { CodeSearchDialog(it, viewModel::onAction) }
}

@Composable
internal fun CodeSearchDialog(state: CodeSearchState, onAction: (PackagesAction) -> Unit) {
    val c = DaTheme.colors
    val mono = DaTheme.typography.caption.copy(fontFamily = FontFamily.Monospace)
    Dialog(onDismissRequest = { onAction(PackagesAction.CloseCodeSearch) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DaCard(Modifier.width(1500.dp).height(760.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Search in app code", "Tìm trong mã ứng dụng"), style = DaTheme.typography.title, color = c.text)
                    Text(
                        tr("Strings in the apps' dex code matching a pattern (regex). Read only.", "Các chuỗi trong mã dex của ứng dụng khớp mẫu (regex). Chỉ đọc."),
                        style = DaTheme.typography.caption,
                        color = c.textDim,
                    )
                }
                DaButton(tr("Close", "Đóng"), { onAction(PackagesAction.CloseCodeSearch) })
            }
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                CodeField(tr("Text", "Chuỗi"), state.pattern, { onAction(PackagesAction.CodePattern(it)) }, Modifier.weight(1.3f))
                Box(Modifier.width(DaTheme.spacing.sm))
                CodeField(tr("Packages", "Gói"), state.packageFilter, { onAction(PackagesAction.CodePackages(it)) }, Modifier.weight(1f))
                Box(Modifier.width(DaTheme.spacing.sm))
                DaSegmented(
                    options = listOf(true, false),
                    selected = state.allPackages,
                    label = { if (it) tx("All apps", "Tất cả gói") else tx("Projection", "Chiếu ĐT") },
                    onSelect = { onAction(PackagesAction.CodeScope(it)) },
                )
                Box(Modifier.width(DaTheme.spacing.sm))
                DaButton(if (state.running) tr("Searching…", "Đang tìm…") else tr("Search", "Tìm"), { onAction(PackagesAction.RunCodeSearch) }, enabled = !state.running)
            }
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CodeField(tr("Broadcast", "Broadcast"), state.broadcast, { onAction(PackagesAction.BroadcastText(it)) }, Modifier.weight(1f))
                Box(Modifier.width(DaTheme.spacing.sm))
                DaButton(tr("Send", "Gửi lệnh"), { onAction(PackagesAction.SendBroadcast) })
            }
            val results = state.results
            if (!results.isNullOrEmpty()) {
                Text(state.perPackage, style = mono, color = c.accent, modifier = Modifier.padding(top = 8.dp), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Text(
                when {
                    state.error != null -> state.error
                    state.running -> tr("Reading app code, can take a minute…", "Đang đọc mã ứng dụng, có thể mất một phút…")
                    results == null -> tr("Packages: regex on package name, ! in front leaves them out.", "Gói: regex theo tên gói, thêm ! ở đầu để loại các gói khớp.")
                    else -> tr("${results.size} strings found", "Tìm thấy ${results.size} chuỗi") + if (results.size >= 400) tr(" (first 400)", " (400 đầu tiên)") else ""
                },
                style = DaTheme.typography.caption,
                color = c.textDim,
                modifier = Modifier.padding(vertical = 10.dp),
            )
            LazyColumn(Modifier.fillMaxSize()) {
                items(results.orEmpty()) { (pkg, str) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(pkg, style = mono, color = c.textDim, modifier = Modifier.width(380.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(str, style = mono, color = c.text, modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.stroke))
                }
            }
        }
    }
}

@Composable
fun PackagesScreen(
    uiState: PackagesUiState,
    onAction: (PackagesAction) -> Unit,
    tabs: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val c = DaTheme.colors
    Column(modifier.fillMaxSize()) {
        DaScreenHeader("HAL Inspector", subtitle = uiState.summary) {
            tabs()
            DaButton(tr("Search code", "Tìm trong mã"), { onAction(PackagesAction.OpenCodeSearch) }, enabled = uiState.packages != null)
            DaButton(if (uiState.loading) tr("Reading…", "Đang đọc…") else tr("Read again", "Đọc lại"), { onAction(PackagesAction.Scan) }, enabled = !uiState.loading)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .weight(1f)
                    .height(DaTheme.spacing.touchTarget)
                    .clip(DaTheme.shapes.control)
                    .background(c.cardHigh)
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (uiState.query.isEmpty()) {
                    Text(tr("Search package, app or activity", "Tìm theo gói, tên app hoặc activity"), style = DaTheme.typography.body, color = c.textDim)
                }
                BasicTextField(
                    value = uiState.query,
                    onValueChange = { onAction(PackagesAction.Query(it)) },
                    singleLine = true,
                    textStyle = DaTheme.typography.body.copy(color = c.text),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(Modifier.width(DaTheme.spacing.sm))
            DaSegmented(
                options = PackageFilter.entries,
                selected = uiState.filter,
                label = { if (it == PackageFilter.Projection) tx("Projection", "Chiếu ĐT") else tx("All", "Tất cả") },
                onSelect = { onAction(PackagesAction.Filter(it)) },
            )
        }
        DaCard(Modifier.padding(top = DaBlockGap).fillMaxWidth().weight(1f), contentPadding = PaddingValues(0.dp)) {
            val rows = uiState.visible
            if (rows.isEmpty()) {
                Text(
                    if (uiState.loading) tr("Reading…", "Đang đọc…") else tr("Nothing to show. Try All.", "Không có gì. Thử chọn Tất cả."),
                    style = DaTheme.typography.bodyDim,
                    color = c.textDim,
                    modifier = Modifier.padding(20.dp),
                )
            }
            LazyColumn(Modifier.fillMaxSize()) {
                rows.forEach { p ->
                    val open = p.packageName in uiState.expanded
                    item(key = p.packageName) { PackageRow(p, open) { onAction(PackagesAction.Toggle(p.packageName)) } }
                    if (open) {
                        items(p.activities, key = { "${p.packageName}/${it.name}" }) { a ->
                            ActivityRow(a, { onAction(PackagesAction.Open(p.packageName, a)) }) { bounds -> onAction(PackagesAction.Open(p.packageName, a, bounds)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PackageRow(p: InstalledPackage, open: Boolean, onToggle: () -> Unit) {
    val c = DaTheme.colors
    val mono = DaTheme.typography.caption.copy(fontFamily = FontFamily.Monospace)
    Row(
        Modifier.fillMaxWidth().background(c.cardHigh).clickable(onClick = onToggle).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(if (open) "▾" else "▸", style = DaTheme.typography.body, color = c.textDim)
        Column(Modifier.weight(1f)) {
            Text(p.label, style = DaTheme.typography.body, color = if (p.projection) c.accent else c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(p.packageName, style = mono, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val tags = listOfNotNull(
            if (p.system) tr("system", "hệ thống") else tr("user", "người dùng"),
            if (!p.enabled) tr("disabled", "tắt") else null,
            p.versionName?.let { "v$it" },
            tr("${p.activities.size} activities", "${p.activities.size} activity"),
        )
        Text(tags.joinToString(" · "), style = DaTheme.typography.caption, color = c.textDim, maxLines = 1)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(c.stroke))
}

@Composable
private fun ActivityRow(a: InstalledActivity, onOpen: () -> Unit, onOpenInWindow: (IntArray) -> Unit) {
    val view = LocalView.current
    val c = DaTheme.colors
    val mono = DaTheme.typography.caption.copy(fontFamily = FontFamily.Monospace)
    Row(
        Modifier.fillMaxWidth().padding(start = 56.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(a.name, style = mono, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val main = a.mainCategories?.let { cats ->
                "MAIN [" + cats.joinToString(", ") { it.removePrefix("android.intent.category.") }.ifEmpty { "—" } + "]"
            }
            val info = listOfNotNull(
                a.label,
                main,
                if (a.exported) "exported" else tr("not exported", "không exported"),
                if (!a.enabled) tr("disabled", "tắt") else null,
                a.permission?.let { tr("needs ", "cần ") + it },
            )
            Text(
                info.joinToString(" · "),
                style = DaTheme.typography.caption,
                color = if (a.exported) c.good else c.textDim,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DaButton(tr("Try open", "Mở thử"), onOpen)
        // Same area as Drive Assist's own window, i.e. above the car's dock.
        DaButton(tr("Open in app area", "Mở trong khung"), {
            val r = android.graphics.Rect().also { view.getWindowVisibleDisplayFrame(it) }
            onOpenInWindow(intArrayOf(r.left, r.top, r.right, r.bottom))
        })
    }
    Box(Modifier.fillMaxWidth().padding(start = 56.dp).height(1.dp).background(c.stroke))
}

@Composable
private fun CodeField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier) {
    val c = DaTheme.colors
    Row(
        modifier.height(DaTheme.spacing.touchTarget).clip(DaTheme.shapes.control).background(c.cardHigh).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = DaTheme.typography.caption, color = c.textDim, modifier = Modifier.padding(end = 12.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = DaTheme.typography.body.copy(color = c.text, fontFamily = FontFamily.Monospace),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.weight(1f),
        )
    }
}
