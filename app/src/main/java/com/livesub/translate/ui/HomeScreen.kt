package com.livesub.translate.ui

import android.app.StatusBarManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.livesub.translate.CaptionA11yService
import com.livesub.translate.HistoryEntry
import com.livesub.translate.LiveSubtitle
import com.livesub.translate.R
import com.livesub.translate.ServiceStatus
import com.livesub.translate.StartResult
import com.livesub.translate.TranslateTileService
import com.livesub.translate.settings.AppSettings
import com.livesub.translate.settings.Engine
import com.livesub.translate.settings.SubtitleAlign
import com.livesub.translate.settings.TargetLang

@Composable
fun HomeScreen(
    settings: AppSettings,
    status: ServiceStatus.State,
    history: List<HistoryEntry>,
    update: ((AppSettings) -> AppSettings) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenHistory: () -> Unit,
    live: LiveSubtitle? = null,
) {
    val context = LocalContext.current
    val ready = status.connected && settings.hasCredentials
    var showQuickSwitch by remember { mutableStateOf(false) }

    Scaffold(contentWindowInsets = WindowInsets(0)) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Header(onOpenHistory, onOpenSettings)

            HeroCard(
                settings = settings,
                status = status,
                ready = ready,
                // What's on the overlay right now; the last finished line otherwise.
                latest = live ?: history.lastOrNull()?.let { LiveSubtitle(it.source, it.translation) },
                update = update,
                onOpenQuickSwitch = { showQuickSwitch = true },
                onStart = {
                    when (CaptionA11yService.start()) {
                        StartResult.STARTED -> Unit
                        StartResult.NO_SERVICE -> {
                            context.toast(R.string.toast_need_a11y)
                            context.openAccessibilitySettings()
                        }
                        StartResult.NO_CREDENTIALS -> {
                            context.toast(R.string.toast_need_key)
                            onOpenSettings()
                        }
                    }
                },
                onStop = { CaptionA11yService.stop() },
            )

            AnimatedVisibility(
                visible = !ready,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Spacer(Modifier.height(4.dp))
                    SectionLabel(stringResource(R.string.setup_title))
                    SetupCard(settings, status, onOpenSettings)
                }
            }

            Spacer(Modifier.height(4.dp))
            SectionLabel(stringResource(R.string.home_recent)) {
                if (history.isNotEmpty()) {
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onOpenHistory)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.action_view_all),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward, null,
                            Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            RecentCard(history)

            Spacer(Modifier.height(4.dp))
            SectionLabel(stringResource(R.string.home_options))
            GroupCard {
                SwitchRow(
                    title = stringResource(R.string.label_auto_start),
                    subtitle = stringResource(R.string.label_auto_start_desc),
                    icon = Icons.Rounded.Bolt,
                    iconTint = AppTheme.extra.warn,
                    checked = settings.autoStart,
                    onChange = { v -> update { it.copy(autoStart = v) } },
                )
                RowDivider()
                SettingRow(
                    title = stringResource(R.string.tile_title),
                    subtitle = stringResource(R.string.tile_desc),
                    icon = Icons.Rounded.Dashboard,
                    iconTint = MaterialTheme.colorScheme.secondary,
                    onClick = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        { context.requestAddTile() }
                    } else null,
                ) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Text(
                            stringResource(R.string.action_add_tile),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                RowDivider()
                SettingRow(
                    title = stringResource(R.string.help_title),
                    subtitle = stringResource(R.string.home_help_desc),
                    icon = Icons.AutoMirrored.Rounded.HelpOutline,
                    iconTint = MaterialTheme.colorScheme.tertiary,
                    onClick = onOpenHelp,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight, null,
                        tint = MaterialTheme.colorScheme.outline,
                    )
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    Icons.Rounded.Shield, null,
                    Modifier
                        .size(13.dp)
                        .padding(top = 2.dp),
                    tint = MaterialTheme.colorScheme.outline,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.home_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }

    if (showQuickSwitch) {
        QuickSwitchSheet(
            settings = settings,
            update = update,
            onOpenSettings = {
                showQuickSwitch = false
                onOpenSettings()
            },
            onDismiss = { showQuickSwitch = false },
        )
    }
}

@Composable
private fun Header(onOpenHistory: () -> Unit, onOpenSettings: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF4F5FE8), Color(0xFF8B5CF6)))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Subtitles, null, Modifier.size(21.dp), tint = Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.home_eyebrow),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.primary,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TonalIconButton(Icons.Rounded.History, stringResource(R.string.history_title), onOpenHistory)
            TonalIconButton(Icons.Rounded.Settings, stringResource(R.string.settings_title), onOpenSettings)
        }
    }
}

@Composable
private fun HeroCard(
    settings: AppSettings,
    status: ServiceStatus.State,
    ready: Boolean,
    latest: LiveSubtitle?,
    update: ((AppSettings) -> AppSettings) -> Unit,
    onOpenQuickSwitch: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val extra = AppTheme.extra
    val running = status.running
    val shape = RoundedCornerShape(30.dp)
    val dotColor = when {
        running -> Color(0xFF6CF0B0)
        ready -> Color(0xFFA9B4FF)
        else -> Color(0xFFFFC46B)
    }
    val statusRes = when {
        running -> R.string.status_running
        ready -> R.string.status_stopped
        else -> R.string.status_setup_needed
    }

    Box(
        Modifier
            .fillMaxWidth()
            .shadow(28.dp, shape, ambientColor = extra.glowA.copy(alpha = 0.35f), spotColor = extra.glowA.copy(alpha = 0.35f))
            .clip(shape)
            .aurora(animate = running)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f))
                ),
                shape = shape,
            )
    ) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassPill {
                    PulseDot(running, dotColor)
                    Spacer(Modifier.width(8.dp))
                    AnimatedContent(statusRes, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "status") { res ->
                        Text(
                            stringResource(res),
                            style = MaterialTheme.typography.labelLarge,
                            color = extra.onHero,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                GlassPill(onClick = onOpenQuickSwitch) {
                    Text(
                        stringResource(R.string.status_route, engineName(settings.engine), settings.target.nativeName),
                        style = MaterialTheme.typography.labelMedium,
                        color = extra.onHero.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(3.dp))
                    Icon(
                        Icons.Rounded.ExpandMore, null,
                        Modifier.size(16.dp),
                        tint = extra.onHero.copy(alpha = 0.65f),
                    )
                }
            }

            SubtitleStage(running, latest, settings)

            AnimatedContent(running, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "cta") { on ->
                if (on) {
                    Button(
                        onClick = onStop,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.12f),
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(Icons.Rounded.Stop, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_stop), style = MaterialTheme.typography.titleMedium)
                    }
                } else {
                    Button(
                        onClick = onStart,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF14172F),
                        ),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(22.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_start), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }

            AnimatedVisibility(running) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HeroToggle(
                        icon = if (settings.overlayLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        label = stringResource(if (settings.overlayLocked) R.string.hero_locked else R.string.hero_unlocked),
                        active = settings.overlayLocked,
                        accent = Color(0xFFFFC46B),
                        modifier = Modifier.weight(1f),
                    ) { update { it.copy(overlayLocked = !it.overlayLocked) } }
                    HeroToggle(
                        icon = Icons.Rounded.Subtitles,
                        label = stringResource(R.string.hero_show_source),
                        active = settings.showSource,
                        accent = Color(0xFFA9B4FF),
                        modifier = Modifier.weight(1f),
                    ) { update { it.copy(showSource = !it.showSource) } }
                }
            }
        }
    }
}

@Composable
private fun GlassPill(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
    val color = Color.White.copy(alpha = 0.09f)
    if (onClick != null) {
        Surface(onClick = onClick, shape = CircleShape, color = color, border = border) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                content()
            }
        }
    } else {
        Surface(shape = CircleShape, color = color, border = border) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                content()
            }
        }
    }
}

/** A letterboxed "screen" previewing the latest subtitle, styled like the overlay itself. */
@Composable
private fun SubtitleStage(running: Boolean, latest: LiveSubtitle?, settings: AppSettings) {
    val onHero = AppTheme.extra.onHero
    val align = if (settings.subtitleAlign == SubtitleAlign.START) TextAlign.Start else TextAlign.Center
    val colAlign = if (settings.subtitleAlign == SubtitleAlign.START) Alignment.Start else Alignment.CenterHorizontally
    val subColor = Color(settings.subtitleColor.argb)
    val stageShape = RoundedCornerShape(20.dp)

    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 114.dp)
            .clip(stageShape)
            .background(Color.Black.copy(alpha = 0.30f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), stageShape)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = latest?.takeIf { running },
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "stage",
        ) { entry ->
            if (entry != null) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = colAlign) {
                    if (settings.showSource) {
                        Text(
                            entry.source,
                            style = MaterialTheme.typography.bodySmall,
                            color = onHero.copy(alpha = 0.58f),
                            textAlign = align,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    Text(
                        entry.translation,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            lineHeight = 28.sp,
                            fontWeight = if (settings.boldTranslation) FontWeight.Bold else FontWeight.SemiBold,
                        ),
                        color = subColor,
                        textAlign = align,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Rounded.Subtitles, null,
                        Modifier.size(26.dp),
                        tint = onHero.copy(alpha = 0.38f),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(if (running) R.string.stage_waiting else R.string.stage_idle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = onHero.copy(alpha = 0.64f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroToggle(
    icon: ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val contentColor = if (active) accent else Color.White.copy(alpha = 0.72f)
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = if (active) accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, if (active) accent.copy(alpha = 0.38f) else Color.White.copy(alpha = 0.10f)),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, null, Modifier.size(17.dp), tint = contentColor)
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (active) Color.White else contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun QuickSwitchSheet(
    settings: AppSettings,
    update: ((AppSettings) -> AppSettings) -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.sheet_quick_switch_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onOpenSettings) {
                    Text(stringResource(R.string.sheet_go_settings))
                    Spacer(Modifier.width(2.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(15.dp))
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.section_engine),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Engine.entries.forEach { engine ->
                    val selected = settings.engine == engine
                    val configured = settings.hasCredentialsFor(engine)
                    Surface(
                        onClick = { update { it.copy(engine = engine) } },
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                engineName(engine),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f),
                            )
                            StatusBadge(
                                text = stringResource(if (configured) R.string.badge_configured else R.string.badge_not_configured),
                                color = if (configured) AppTheme.extra.ok else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (selected) {
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.label_target_lang),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TargetLang.entries.forEach { lang ->
                        val selected = settings.target == lang
                        Surface(
                            onClick = { update { it.copy(target = lang) } },
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
                        ) {
                            Text(
                                lang.nativeName,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupCard(settings: AppSettings, status: ServiceStatus.State, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    GroupCard {
        SetupStep(
            done = status.connected,
            icon = Icons.Rounded.Accessibility,
            title = stringResource(R.string.setup_a11y_title),
            description = stringResource(if (status.connected) R.string.setup_a11y_done else R.string.setup_a11y_desc),
            actionLabel = stringResource(R.string.action_enable),
            onAction = { context.openAccessibilitySettings() },
        )
        if (!status.connected) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 52.dp, bottom = 10.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(AppTheme.extra.warn.copy(alpha = 0.09f))
                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 2.dp)
            ) {
                Text(
                    stringResource(R.string.setup_restricted_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                TextButton(onClick = { context.openAppDetails() }, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.action_app_info))
                }
            }
        }
        RowDivider()
        SetupStep(
            done = settings.hasCredentials,
            icon = Icons.Rounded.Key,
            title = stringResource(R.string.setup_engine_title),
            description = if (settings.hasCredentials) engineName(settings.engine)
            else stringResource(R.string.setup_engine_desc),
            actionLabel = stringResource(R.string.action_configure),
            onAction = onOpenSettings,
        )
    }
}

@Composable
private fun SetupStep(
    done: Boolean,
    icon: ImageVector,
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val extra = AppTheme.extra
    SettingRow(
        title = title,
        subtitle = description,
        icon = if (done) Icons.Rounded.CheckCircle else icon,
        iconTint = if (done) extra.ok else MaterialTheme.colorScheme.primary,
    ) {
        if (!done) {
            FilledTonalButton(onClick = onAction, colors = primaryTonal()) { Text(actionLabel) }
        }
    }
}

@Composable
private fun RecentCard(history: List<HistoryEntry>) {
    val context = LocalContext.current
    GroupCard(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp)) {
        if (history.isEmpty()) {
            Text(
                stringResource(R.string.home_recent_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 14.dp),
            )
        } else {
            history.takeLast(3).asReversed().forEachIndexed { i, entry ->
                if (i > 0) RowDivider(inset = 0.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable {
                            context.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText("captions", "${entry.source}\n${entry.translation}"))
                            Toast.makeText(context, R.string.toast_copied, Toast.LENGTH_SHORT).show()
                        }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            entry.translation,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            entry.source,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Icon(
                        Icons.Rounded.ContentCopy, null,
                        Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                    )
                }
            }
        }
    }
}

@Composable
fun engineName(engine: Engine): String = stringResource(
    when (engine) {
        Engine.BAIDU -> R.string.engine_baidu
        Engine.QWEN -> R.string.engine_qwen
        Engine.DEEPSEEK -> R.string.engine_deepseek
        Engine.CUSTOM -> R.string.engine_custom_short
    }
)

internal fun Context.toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_LONG).show()

internal fun Context.openAccessibilitySettings() =
    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

private fun Context.openAppDetails() = startActivity(
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
)

private fun Context.requestAddTile() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val sbm = getSystemService(StatusBarManager::class.java) ?: return
    sbm.requestAddTileService(
        ComponentName(this, TranslateTileService::class.java),
        getString(R.string.app_name),
        Icon.createWithResource(this, R.drawable.ic_tile),
        mainExecutor,
    ) { result ->
        if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) toast(R.string.toast_tile_exists)
    }
}
