package com.geely.drivemem.feature.apps

import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.i18n.LocalAppLanguage
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geely.drivemem.core.designsystem.component.DaButton
import com.geely.drivemem.core.designsystem.component.DaButtonStyle
import com.geely.drivemem.core.designsystem.component.DaBlockGap
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.component.DaScreenHeader
import com.geely.drivemem.core.designsystem.component.DaDialog
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.apps.CatalogApp

@Composable
fun AppsRoute(modifier: Modifier = Modifier, viewModel: AppsViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back from an installed app or the installer: installed versions may have changed.
    LifecycleResumeEffect(Unit) {
        viewModel.onAction(AppsAction.Resume)
        onPauseOrDispose { }
    }
    val context = LocalContext.current
    LaunchedEffect(uiState.notice) {
        val notice = uiState.notice ?: return@LaunchedEffect
        Toast.makeText(context, notice, Toast.LENGTH_LONG).show()
        viewModel.onAction(AppsAction.NoticeShown)
    }
    AppsScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        loadIcon = { viewModel.icon(it)?.asImageBitmap() },
        modifier = modifier,
    )
}

/** Cards per row, as AppsView.columns(): (screen width - 220 dp) / 300 dp, 1 to 4. */
internal fun columnsFor(screenWidthDp: Int): Int = ((screenWidthDp - 220) / 300).coerceIn(1, 4)

@Composable
fun AppsScreen(
    uiState: AppsUiState,
    onAction: (AppsAction) -> Unit,
    loadIcon: suspend (CatalogApp) -> ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val columns = columnsFor(LocalConfiguration.current.screenWidthDp)
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        DaScreenHeader(tr("Apps", "Ứng dụng"), subtitle = uiState.hint) {
            IconSquare(R.drawable.ic_refresh, tr("Refresh", "Làm mới"), DaTheme.colors.text, size = 62, enabled = !uiState.loading) {
                onAction(AppsAction.Refresh)
            }
        }
        uiState.cards.chunked(columns).forEach { row ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(bottom = DaBlockGap),
                horizontalArrangement = Arrangement.spacedBy(DaBlockGap),
            ) {
                row.forEach { card ->
                    AppCardView(card, onAction, loadIcon, Modifier.weight(1f).fillMaxHeight())
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    uiState.confirmUninstall?.let { card ->
        DaDialog(
            title = tr("Uninstall ${card.app.name}?", "Gỡ ${card.app.name}?"),
            message = tr("The app and its data will be removed from the car.", "Ứng dụng và dữ liệu của nó sẽ bị xoá khỏi xe."),
            onDismiss = { onAction(AppsAction.DismissUninstall) },
        ) {
            DaButton(tr("Cancel", "Huỷ"), { onAction(AppsAction.DismissUninstall) })
            DaButton(tr("Uninstall", "Gỡ"), { onAction(AppsAction.ConfirmUninstall) }, style = DaButtonStyle.Danger)
        }
    }
    if (uiState.helperPrompt) {
        DaDialog(
            title = tr("Update ModeHelper?", "Cập nhật ModeHelper?"),
            message = tr(
                "The Apps tab needs a newer ModeHelper, the background service that installs apps. " +
                    "It takes a few seconds. Update now?",
                "Mục Ứng dụng cần ModeHelper mới hơn, dịch vụ chạy nền dùng để cài ứng dụng. " +
                    "Chỉ mất vài giây. Cập nhật ngay?",
            ),
            onDismiss = { onAction(AppsAction.HelperLater) },
        ) {
            DaButton(tr("Later", "Để sau"), { onAction(AppsAction.HelperLater) })
            DaButton(tr("Update", "Cập nhật"), { onAction(AppsAction.HelperUpdate) }, style = DaButtonStyle.Primary)
        }
    }
}

@Composable
private fun AppCardView(
    card: AppCard,
    onAction: (AppsAction) -> Unit,
    loadIcon: suspend (CatalogApp) -> ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val colors = DaTheme.colors
    DaCard(modifier.defaultMinSize(minHeight = 230.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp)) {
        Box(Modifier.fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.CenterEnd) {
            BadgePill(card.badge)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(card, loadIcon)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(
                    card.app.name,
                    style = DaTheme.typography.headline,
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (card.versionLine.isNotEmpty()) {
                    Text(
                        card.versionLine,
                        style = DaTheme.typography.caption,
                        color = colors.textDim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (card.app.description.isNotEmpty()) {
            Text(
                card.app.description,
                style = DaTheme.typography.caption,
                color = colors.textDim,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        card.progressLine?.let { line ->
            Text(
                line,
                style = DaTheme.typography.caption,
                color = colors.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
            )
            val progress = card.progress
            val barModifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = barModifier,
                    color = colors.accent,
                    trackColor = colors.cardHigh,
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
            } else {
                LinearProgressIndicator(
                    modifier = barModifier,
                    color = colors.accent,
                    trackColor = colors.cardHigh,
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                )
            }
        }
        card.noteLine?.takeIf { it.isNotEmpty() }?.let { note ->
            Text(
                note,
                style = DaTheme.typography.caption,
                color = if (card.failed) colors.warn else colors.textDim,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        CardButtons(card, onAction, Modifier.padding(top = 14.dp))
    }
}

@Composable
private fun CardButtons(card: AppCard, onAction: (AppsAction) -> Unit, modifier: Modifier = Modifier) {
    val pkg = card.app.pkg
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        when {
            card.working -> CardButton(tr("Working…", "Đang xử lý…"), primary = false, enabled = false, modifier = Modifier.weight(1f)) {}
            card.isInstalled -> {
                if (card.hasUpdate) {
                    CardButton(tr("Update", "Cập nhật"), primary = true, modifier = Modifier.weight(1f)) { onAction(AppsAction.Install(pkg)) }
                }
                CardButton(tr("Open", "Mở"), primary = !card.hasUpdate, modifier = Modifier.weight(1f)) { onAction(AppsAction.Open(pkg)) }
                IconSquare(R.drawable.ic_trash, tr("Uninstall", "Gỡ"), DaTheme.colors.danger, size = 52) {
                    onAction(AppsAction.RequestUninstall(pkg))
                }
            }
            card.app.hasApk -> CardButton(tr("Install", "Cài đặt"), primary = true, modifier = Modifier.weight(1f)) { onAction(AppsAction.Install(pkg)) }
        }
    }
}

@Composable
private fun CardButton(
    text: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = DaTheme.colors
    Box(
        modifier
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (primary) colors.accent else colors.cardHigh)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.6f)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = DaTheme.typography.label, color = if (primary) colors.onAccent else colors.text, maxLines = 1)
    }
}

@Composable
private fun IconSquare(
    icon: Int,
    description: String,
    tint: androidx.compose.ui.graphics.Color,
    size: Int,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(DaTheme.colors.cardHigh)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.45f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = description, tint = tint, modifier = Modifier.size((size * 0.55f).dp))
    }
}

@Composable
private fun BadgePill(badge: AppCard.Badge) {
    val colors = DaTheme.colors
    val color = when (badge) {
        AppCard.Badge.Update -> colors.warn
        AppCard.Badge.Installed -> colors.good
        else -> colors.textDim
    }
    Text(
        badge.text,
        style = DaTheme.typography.caption,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

@Composable
private fun AppIcon(card: AppCard, loadIcon: suspend (CatalogApp) -> ImageBitmap?) {
    // Keyed on the installed version so a fresh install swaps in the real launcher icon.
    val bitmap by produceState<ImageBitmap?>(null, card.app.pkg, card.installed?.versionCode) {
        value = loadIcon(card.app)
    }
    val shape = RoundedCornerShape(14.dp)
    val current = bitmap
    if (current != null) {
        Image(current, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(64.dp).clip(shape))
    } else {
        Box(Modifier.size(64.dp).clip(shape).background(DaTheme.colors.cardHigh), contentAlignment = Alignment.Center) {
            Text(
                card.app.name.take(1).uppercase(),
                style = DaTheme.typography.headline,
                color = DaTheme.colors.textDim,
            )
        }
    }
}
