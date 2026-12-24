package io.github.onear233.misans.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.onear233.misans.data.ModuleEnvironment
import io.github.onear233.misans.data.WeightConfig
import io.github.onear233.misans.data.WeightPreset
import io.github.onear233.misans.data.WeightSlot
import io.github.onear233.misans.util.VariableFontPreviewCache
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MiSansScreen(viewModel: MiSansViewModel) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var showRebootDialog by remember { mutableStateOf(false) }

    val previewCache = remember(state.environment.previewFontFile) {
        VariableFontPreviewCache(state.environment.previewFontFile)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> {
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = if (event.offerReboot) "立即重启" else null,
                        duration = if (event.offerReboot) SnackbarDuration.Long else SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed && event.offerReboot) {
                        showRebootDialog = true
                    }
                }
            }
        }
    }

    if (showRebootDialog) {
        RebootConfirmDialog(
            hasUnsavedChanges = state.hasUnsavedChanges,
            onDismiss = { showRebootDialog = false },
            onRebootOnly = {
                showRebootDialog = false
                viewModel.rebootDevice()
            },
            onSaveAndReboot = {
                showRebootDialog = false
                viewModel.saveConfig(rebootAfterSave = true)
            },
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text(
                            text = "MiSans 字重调节",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.resetToDefault() }) {
                        Icon(
                            imageVector = Icons.Rounded.Restore,
                            contentDescription = "恢复默认字重",
                        )
                    }
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "刷新模块状态",
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            BottomActionBar(
                rootGranted = state.environment.rootGranted,
                isSaving = state.isSaving,
                hasUnsavedChanges = state.hasUnsavedChanges,
                rebootRequired = state.rebootRequired,
                onSave = { viewModel.saveConfig(rebootAfterSave = false) },
                onReboot = { showRebootDialog = true },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (state.isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                )
            }

            val coreSlots = remember { WeightSlot.entries.filter { it.isCore } }
            val advancedSlots = remember { WeightSlot.entries.filterNot { it.isCore } }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "status") {
                    ModuleStatusCard(
                        env = state.environment,
                        rebootRequired = state.rebootRequired,
                        hasUnsavedChanges = state.hasUnsavedChanges,
                        onRetry = { viewModel.refresh() },
                    )
                }

                item(key = "preview") {
                    LivePreviewCard(
                        config = state.draftConfig,
                        previewCache = previewCache,
                    )
                }

                item(key = "presets") {
                    PresetAndOffsetCard(
                        activePreset = state.activePreset,
                        globalOffset = state.globalOffset,
                        onSelectPreset = { viewModel.selectPreset(it) },
                        onOffsetChange = { viewModel.updateGlobalOffset(it) },
                    )
                }

                item(key = "core_header") {
                    SectionHeader(
                        icon = Icons.Rounded.Tune,
                        title = "核心字重精调",
                        subtitle = "覆盖绝大多数系统正文、标题、按钮与粗体",
                    )
                }

                items(items = coreSlots, key = { it.key }) { slot ->
                    WeightSliderCard(
                        slot = slot,
                        value = state.draftConfig.get(slot),
                        previewCache = previewCache,
                        onValueChange = { viewModel.updateSlot(slot, it) },
                        onStep = { delta -> viewModel.stepSlot(slot, delta) },
                    )
                }

                item(key = "advanced_toggle") {
                    Surface(
                        onClick = { viewModel.toggleShowAllWeights() },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "完整 9 档字重（高级）",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "展开调整 W100 / W200 / W600 / W800 / W900",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = if (state.showAllWeights) {
                                    Icons.Rounded.ExpandLess
                                } else {
                                    Icons.Rounded.ExpandMore
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                item(key = "advanced_list") {
                    AnimatedVisibility(
                        visible = state.showAllWeights,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            advancedSlots.forEach { slot ->
                                WeightSliderCard(
                                    slot = slot,
                                    value = state.draftConfig.get(slot),
                                    previewCache = previewCache,
                                    onValueChange = { viewModel.updateSlot(slot, it) },
                                    onStep = { delta -> viewModel.stepSlot(slot, delta) },
                                )
                            }
                        }
                    }
                }

                item(key = "footer_note") {
                    Text(
                        text = "配置写入 /data/adb/misans_weight.conf（模块更新后自动保留）与模块目录 weight.conf；重启时由 post-fs-data.sh 自动重新修补 font_fallback.xml 与 fonts.xml。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ModuleStatusCard(
    env: ModuleEnvironment,
    rebootRequired: Boolean,
    hasUnsavedChanges: Boolean,
    onRetry: () -> Unit,
) {
    val isHealthy = env.rootGranted && env.moduleInstalled && !env.moduleDisabled
    val containerColor = when {
        !env.rootGranted -> MaterialTheme.colorScheme.errorContainer
        !env.moduleInstalled || env.moduleDisabled -> MaterialTheme.colorScheme.tertiaryContainer
        rebootRequired -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = when {
        !env.rootGranted -> MaterialTheme.colorScheme.onErrorContainer
        !env.moduleInstalled || env.moduleDisabled -> MaterialTheme.colorScheme.onTertiaryContainer
        rebootRequired -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = if (isHealthy) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    val headline = when {
                        !env.rootGranted -> "等待 Root 授权"
                        !env.moduleInstalled -> "未检测到 misans_los24 模块"
                        env.moduleDisabled -> "MiSans 模块当前已禁用"
                        rebootRequired -> "新配置已写入 · 重启后生效"
                        hasUnsavedChanges -> "有未保存的字重改动"
                        else -> "模块运行正常"
                    }
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val detail = when {
                        !env.rootGranted -> env.errorMessage ?: "请在 APatch Manager 中授予本应用 Root 权限"
                        !env.moduleInstalled -> "请先在 APatch 中刷入 MiSans-LOS24-APatch 模块，仍可提前预览或预写配置"
                        else -> buildString {
                            append(env.rootFramework)
                            if (env.moduleVersion.isNotBlank()) {
                                append(" · 模块 ")
                                append(env.moduleVersion)
                            }
                            append("\n")
                            append(env.configSource)
                        }
                    }
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.85f),
                    )
                }
            }

            if (!env.rootGranted) {
                FilledTonalButton(onClick = onRetry) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("重新检测 Root 权限")
                }
            }
        }
    }
}

@Composable
private fun LivePreviewCard(
    config: WeightConfig,
    previewCache: VariableFontPreviewCache,
) {
    ElevatedCard(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FormatSize,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "实时字重预览",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (previewCache.isAvailable) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ) {
                    Text(
                        text = if (previewCache.isAvailable) "MiSansVF 实时渲染" else "系统字体占位预览",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (previewCache.isAvailable) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Text(
                text = "LineageOS 24 · 粗体标题 Bold (${config.w700})",
                fontFamily = previewCache.fontFamilyForWeight(config.w700),
                fontSize = 20.sp,
                lineHeight = 28.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Text(
                text = "系统设置与按钮标题 Medium (${config.w500})",
                fontFamily = previewCache.fontFamilyForWeight(config.w500),
                fontSize = 16.sp,
                lineHeight = 23.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Text(
                text = "默认正文 Regular (${config.w400})：微风拂过山谷，简体中文与 English 0123456789 混排清晰均衡，适合长时间阅读。",
                fontFamily = previewCache.fontFamilyForWeight(config.w400),
                fontSize = 15.sp,
                lineHeight = 23.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
            )

            Text(
                text = "次要说明文字 Light (${config.w300}) · Android 17 / APatch 0.14.0",
                fontFamily = previewCache.fontFamilyForWeight(config.w300),
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetAndOffsetCard(
    activePreset: WeightPreset?,
    globalOffset: Int,
    onSelectPreset: (WeightPreset) -> Unit,
    onOffsetChange: (Int) -> Unit,
) {
    OutlinedCard(
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "快捷预设",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WeightPreset.entries.forEach { preset ->
                    val selected = activePreset == preset
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPreset(preset) },
                        label = { Text("${preset.title} · ${preset.description}") },
                        leadingIcon = if (selected) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "全局联动微调",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "同步加粗或减细全部 9 档字重",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    val sign = if (globalOffset > 0) "+" else ""
                    Text(
                        text = "$sign$globalOffset",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            Slider(
                value = globalOffset.toFloat(),
                onValueChange = { onOffsetChange((it / 5f).roundToInt() * 5) },
                valueRange = -80f..80f,
                steps = 31,
            )
        }
    }
}

@Composable
private fun SectionHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(top = 4.dp, start = 4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WeightSliderCard(
    slot: WeightSlot,
    value: Int,
    previewCache: VariableFontPreviewCache,
    onValueChange: (Int) -> Unit,
    onStep: (Int) -> Unit,
) {
    val instanceName = remember(value) { WeightConfig.nearestInstanceName(value) }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = slot.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = previewCache.fontFamilyForWeight(value),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = slot.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "$value · $instanceName",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilledTonalIconButton(
                    onClick = { onStep(-5) },
                    enabled = value > WeightConfig.MIN_WGHT,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "减细 5",
                        modifier = Modifier.size(18.dp),
                    )
                }

                Slider(
                    value = value.toFloat(),
                    onValueChange = { onValueChange((it / 5f).roundToInt() * 5) },
                    valueRange = WeightConfig.MIN_WGHT.toFloat()..WeightConfig.MAX_WGHT.toFloat(),
                    modifier = Modifier.weight(1f),
                )

                FilledTonalIconButton(
                    onClick = { onStep(5) },
                    enabled = value < WeightConfig.MAX_WGHT,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "加粗 5",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomActionBar(
    rootGranted: Boolean,
    isSaving: Boolean,
    hasUnsavedChanges: Boolean,
    rebootRequired: Boolean,
    onSave: () -> Unit,
    onReboot: () -> Unit,
) {
    Surface(
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = onReboot,
                enabled = rootGranted && !isSaving,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(if (rebootRequired) "立即重启" else "重启生效")
            }

            Button(
                onClick = onSave,
                enabled = rootGranted && !isSaving,
                modifier = Modifier
                    .weight(1.25f)
                    .height(48.dp),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("保存中…")
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Save,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (hasUnsavedChanges) "保存配置" else "写入配置")
                }
            }
        }
    }
}

@Composable
private fun RebootConfirmDialog(
    hasUnsavedChanges: Boolean,
    onDismiss: () -> Unit,
    onRebootOnly: () -> Unit,
    onSaveAndReboot: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.RestartAlt,
                contentDescription = null,
            )
        },
        title = { Text("重启设备以应用字重？") },
        text = {
            Text(
                if (hasUnsavedChanges) {
                    "检测到当前有尚未保存的字重调整。你可以直接保存新配置并立即重启，或按已保存的配置重启。"
                } else {
                    "重启后模块将在 post-fs-data 阶段自动重新修补 font_fallback.xml 与 fonts.xml，并应用新字重。"
                },
            )
        },
        confirmButton = {
            if (hasUnsavedChanges) {
                Button(onClick = onSaveAndReboot) {
                    Text("保存并重启")
                }
            } else {
                Button(onClick = onRebootOnly) {
                    Text("立即重启")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDismiss) {
                    Text("取消")
                }
                if (hasUnsavedChanges) {
                    TextButton(onClick = onRebootOnly) {
                        Text("仅重启")
                    }
                }
            }
        },
    )
}
