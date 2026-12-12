package com.geely.drivemem.feature.inspector

import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.i18n.LocalAppLanguage
import android.widget.Toast
import androidx.compose.foundation.background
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
import com.geely.drivemem.core.model.tx
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.vhal.VhalProperty

/** Car properties or installed packages (the latter finds the car's own CarPlay entry). */
private enum class InspectorTab { Properties, Packages }

@Composable
fun InspectorRoute(modifier: Modifier = Modifier) {
    var tab by rememberSaveable { mutableStateOf(InspectorTab.Properties) }
    val tabs: @Composable () -> Unit = {
        DaSegmented(
            options = InspectorTab.entries,
            selected = tab,
            label = { if (it == InspectorTab.Properties) tx("Car", "Thông số") else tx("Packages", "Gói ứng dụng") },
            onSelect = { tab = it },
        )
    }
    when (tab) {
        InspectorTab.Properties -> PropertiesRoute(tabs, modifier)
        InspectorTab.Packages -> PackagesRoute(tabs, modifier)
    }
}

@Composable
private fun PropertiesRoute(tabs: @Composable () -> Unit, modifier: Modifier = Modifier, viewModel: InspectorViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(uiState.notice) {
        val notice = uiState.notice ?: return@LaunchedEffect
        Toast.makeText(context, notice, Toast.LENGTH_LONG).show()
        viewModel.onAction(InspectorAction.NoticeShown)
    }
    InspectorScreen(uiState, viewModel::onAction, modifier, tabs)
}

@Composable
fun InspectorScreen(uiState: InspectorUiState, onAction: (InspectorAction) -> Unit, modifier: Modifier = Modifier, tabs: @Composable () -> Unit = {}) {
    val c = DaTheme.colors
    Column(modifier.fillMaxSize()) {
        DaScreenHeader("HAL Inspector", subtitle = uiState.summary) {
            tabs()
            DaButton(tr("Save report", "Lưu báo cáo"), { onAction(InspectorAction.Export) }, enabled = uiState.report?.connected == true)
            DaButton(tr("Mark", "Ghi mốc"), { onAction(InspectorAction.Mark) }, enabled = uiState.report?.connected == true && !uiState.loading)
            DaButton(if (uiState.loading) tr("Reading…", "Đang đọc…") else tr("Read again", "Đọc lại"), { onAction(InspectorAction.Scan) }, enabled = !uiState.loading)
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
                    Text(tr("Search id, name or value", "Tìm theo id, tên hoặc giá trị"), style = DaTheme.typography.body, color = c.textDim)
                }
                BasicTextField(
                    value = uiState.query,
                    onValueChange = { onAction(InspectorAction.Query(it)) },
                    singleLine = true,
                    textStyle = DaTheme.typography.body.copy(color = c.text),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(Modifier.width(DaTheme.spacing.sm))
            DaSegmented(
                options = InspectorFilter.entries,
                selected = uiState.filter,
                label = { it.label },
                onSelect = { onAction(InspectorAction.Filter(it)) },
            )
        }
        DaCard(Modifier.padding(top = DaBlockGap).fillMaxWidth().weight(1f), contentPadding = PaddingValues(0.dp)) {
            HeaderRow()
            val rows = uiState.visible
            if (rows.isEmpty()) {
                Text(
                    if (uiState.loading) tr("Reading…", "Đang đọc…") else tr("Nothing to show.", "Không có gì để hiển thị."),
                    style = DaTheme.typography.bodyDim,
                    color = c.textDim,
                    modifier = Modifier.padding(20.dp),
                )
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(rows, key = { "${it.id}/${it.areaId}" }) { PropertyRow(it) }
            }
        }
    }
}

private const val W_ID = 1.1f
private const val W_NAME = 2.2f
private const val W_AREA = 0.9f
private const val W_TYPE = 0.8f
private const val W_VALUE = 2.6f

@Composable
private fun HeaderRow() {
    val style = DaTheme.typography.caption
    val color = DaTheme.colors.textDim
    Row(Modifier.fillMaxWidth().background(DaTheme.colors.cardHigh).padding(horizontal = 20.dp, vertical = 10.dp)) {
        Text("ID", style = style, color = color, modifier = Modifier.weight(W_ID))
        Text("Name", style = style, color = color, modifier = Modifier.weight(W_NAME))
        Text("Area", style = style, color = color, modifier = Modifier.weight(W_AREA))
        Text("Type", style = style, color = color, modifier = Modifier.weight(W_TYPE))
        Text("Value", style = style, color = color, modifier = Modifier.weight(W_VALUE))
    }
}

@Composable
private fun PropertyRow(p: VhalProperty) {
    val c = DaTheme.colors
    val mono = DaTheme.typography.caption.copy(fontFamily = FontFamily.Monospace)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(W_ID)) {
            Text(p.hexId, style = mono, color = c.text)
            Text(p.group, style = DaTheme.typography.caption, color = if (p.group == "Vendor") c.purple else c.textDim)
        }
        Text(p.name ?: "—", style = DaTheme.typography.caption, color = if (p.name != null) c.text else c.textDim, modifier = Modifier.weight(W_NAME), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${p.areaType} ${p.areaId}", style = DaTheme.typography.caption, color = c.textDim, modifier = Modifier.weight(W_AREA), maxLines = 1)
        Text(p.type ?: "—", style = DaTheme.typography.caption, color = c.textDim, modifier = Modifier.weight(W_TYPE), maxLines = 1)
        Text(
            p.value ?: (p.error ?: tr("not readable", "không đọc được")),
            style = mono,
            color = if (p.value != null) c.accent else c.textDim,
            modifier = Modifier.weight(W_VALUE),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(c.stroke))
}
