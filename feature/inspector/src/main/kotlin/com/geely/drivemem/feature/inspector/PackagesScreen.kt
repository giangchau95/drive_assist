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
                            ActivityRow(a) { onAction(PackagesAction.Open(p.packageName, a)) }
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
private fun ActivityRow(a: InstalledActivity, onOpen: () -> Unit) {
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
    }
    Box(Modifier.fillMaxWidth().padding(start = 56.dp).height(1.dp).background(c.stroke))
}
