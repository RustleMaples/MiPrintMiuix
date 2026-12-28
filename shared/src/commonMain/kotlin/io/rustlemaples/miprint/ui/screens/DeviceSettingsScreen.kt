package io.rustlemaples.miprint.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import io.rustlemaples.miprint.protocol.model.PrintQuality
import io.rustlemaples.miprint.protocol.model.PrinterModel
import io.rustlemaples.miprint.ui.components.ConsumableLevelRow
import io.rustlemaples.miprint.ui.components.LocalBottomChromePadding
import io.rustlemaples.miprint.ui.components.LocalRailCenterObstructionStart
import io.rustlemaples.miprint.ui.components.LocalRailTitleAlpha
import io.rustlemaples.miprint.ui.components.StatusPill
import io.rustlemaples.miprint.ui.components.miuixPageHorizontalInsets
import io.rustlemaples.miprint.ui.components.miuixPageTopBarInsets
import io.rustlemaples.miprint.ui.components.rememberMiPrintBackdrop
import io.rustlemaples.miprint.ui.navigation.MiPrintRoute
import io.rustlemaples.miprint.viewmodel.MiPrintUiState
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Key
import top.yukonga.miuix.kmp.icon.symbol.QuietMode
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.icon.symbol.Tune
import top.yukonga.miuix.kmp.icon.symbol.UsageHelp
import top.yukonga.miuix.kmp.nav.transition.NavTransitionCorners
import top.yukonga.miuix.kmp.nav.transition.navTransitionSource
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private val COLOR_MODE_ENTRIES = listOf(
    "跟随系统" to ColorSchemeMode.System,
    "浅色模式" to ColorSchemeMode.Light,
    "深色模式" to ColorSchemeMode.Dark,
    "莫奈取色（跟随系统）" to ColorSchemeMode.MonetSystem,
)

@Composable
fun DeviceSettingsScreen(
    state: MiPrintUiState,
    isWideLayout: Boolean,
    onToggleQuietMode: (Boolean) -> Unit,
    onDefaultQualityChange: (PrintQuality) -> Unit,
    onToggleLowHumidityMode: (Boolean) -> Unit,
    onRefreshConsumables: () -> Unit,
    onRefreshDeviceDetails: () -> Unit,
    onConfirmCleanHead: () -> Unit,
    onOpenCalibrationWizard: () -> Unit,
    onLoadWifiDirectInfo: () -> Unit,
    onUpdateWifiDirectPassword: (ssid: String, password: String) -> Unit,
    onOpenDiagnostics: () -> Unit,
    onColorSchemeModeChange: (ColorSchemeMode) -> Unit,
    onEnableGlassBlurChange: (Boolean) -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberMiPrintBackdrop()
    val bottomChrome = LocalBottomChromePadding.current
    var showCleanDialog by remember { mutableStateOf(false) }
    var showWifiDirectDialog by remember { mutableStateOf(false) }

    val model = state.connectedPrinter?.model ?: PrinterModel.GENERIC_IPP
    val connected = state.connectedPrinter != null

    val consumablesAndAdvanced: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallTitle("耗材余量")
            Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                if (state.consumables.isEmpty()) {
                    BasicComponent(
                        title = if (connected) "暂未检测到耗材数据" else "未连接设备",
                        summary = if (connected) "点击刷新读取 LEDM 或 IPP 余量" else "连接打印机后自动读取墨盒 / 硒鼓状态",
                        endActions = {
                            if (connected) {
                                TextButton(
                                    text = if (state.isRefreshingConsumables) "刷新中" else "刷新",
                                    onClick = onRefreshConsumables,
                                )
                            } else {
                                StatusPill(text = "离线")
                            }
                        },
                    )
                } else {
                    state.consumables.forEach { item ->
                        ConsumableLevelRow(
                            label = item.label,
                            levelPercent = item.levelPercent,
                            stateLabel = item.stateLabel,
                            colorKey = item.colorKey,
                            isLowOrEmpty = item.isLow || item.isEmpty,
                        )
                    }
                    ArrowPreference(
                        title = if (state.isRefreshingConsumables) "正在刷新耗材…" else "刷新耗材状态",
                        startAction = {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Refresh,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 12.dp).size(20.dp),
                                tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                            )
                        },
                        enabled = connected && !state.isRefreshingConsumables,
                        onClick = onRefreshConsumables,
                    )
                }
            }

            SmallTitle("进阶打印控制")
            Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                SwitchPreference(
                    checked = state.quietMode,
                    onCheckedChange = onToggleQuietMode,
                    title = "安静模式",
                    summary = if (state.quietModeSupported) {
                        "降低打印噪声（LEDM QuietPrintMode）"
                    } else {
                        "当前机型暂未开放本地 QuietPrintMode"
                    },
                    startAction = {
                        Symbol(
                            symbol = MiuixIcons.Symbol.QuietMode,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 12.dp).size(22.dp),
                            tint = MiuixTheme.colorScheme.primary,
                        )
                    },
                    enabled = connected && state.quietModeSupported && !state.isUpdatingQuietMode,
                )
                val qualityOptions = model.supportedQualities
                GlassDropdownPreference(
                    items = qualityOptions.map { it.label },
                    selectedIndex = qualityOptions.indexOf(state.printSettings.quality).coerceAtLeast(0),
                    title = "默认打印质量",
                    summary = "同步 IPP print-quality 档位并校验",
                    backdrop = backdrop,
                    onSelectedIndexChange = { idx -> qualityOptions.getOrNull(idx)?.let(onDefaultQualityChange) },
                )
                if (model.supportsLowHumidityMode) {
                    SwitchPreference(
                        checked = state.lowHumidityMode,
                        onCheckedChange = onToggleLowHumidityMode,
                        title = "低湿防卷纸模式",
                        summary = "MIoT 属性 low-humidity-mode",
                        enabled = connected && !state.isUpdatingLowHumidity,
                    )
                }
            }

            SmallTitle("外观与显示")
            Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                val colorIdx = COLOR_MODE_ENTRIES.indexOfFirst { it.second == state.colorSchemeMode }.coerceAtLeast(0)
                GlassDropdownPreference(
                    items = COLOR_MODE_ENTRIES.map { it.first },
                    selectedIndex = colorIdx,
                    title = "色彩主题",
                    backdrop = backdrop,
                    onSelectedIndexChange = { idx ->
                        COLOR_MODE_ENTRIES.getOrNull(idx)?.second?.let(onColorSchemeModeChange)
                    },
                )
                SwitchPreference(
                    checked = state.enableGlassBlur,
                    onCheckedChange = onEnableGlassBlurChange,
                    title = "液态玻璃模糊效果",
                    summary = "Android 13+ 启用实时渐进式模糊顶栏与导航栏",
                )
            }
        }
    }

    val maintenanceAndDevice: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallTitle("质量优化与维护")
            Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                ArrowPreference(
                    title = "喷头校准",
                    summary = state.calibrationSession?.readableStatus ?: "启动校准会话并轮询进度 (/Calibration/Session)",
                    modifier = Modifier.navTransitionSource(
                        MiPrintRoute.CalibrationWizard,
                        containerColor = MiuixTheme.colorScheme.surfaceContainer,
                        corners = NavTransitionCorners(CardDefaults.CornerRadius, CardDefaults.CornerRadius, 0.dp, 0.dp),
                        sourceKey = "calibration",
                    ),
                    startAction = {
                        Symbol(
                            symbol = MiuixIcons.Symbol.Tune,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 12.dp).size(22.dp),
                            tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    },
                    enabled = connected,
                    onClick = onOpenCalibrationWizard,
                )
                ArrowPreference(
                    title = if (state.isCleaningHead) "正在发送清洗指令…" else "清洗打印头",
                    summary = "触发 cleaningPage 维护作业（InternalPrintDyn.xml）",
                    startAction = {
                        Symbol(
                            symbol = MiuixIcons.Symbol.Refresh,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 12.dp).size(22.dp),
                            tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    },
                    enabled = connected && !state.isCleaningHead,
                    onClick = { showCleanDialog = true },
                )
            }

            SmallTitle("设备与网络信息")
            Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                val details = state.deviceDetails
                BasicComponent(
                    title = "设备型号",
                    summary = details.modelName.ifBlank { state.connectedPrinter?.model?.displayName ?: "—" },
                    endActions = {
                        StatusPill(text = state.connectedPrinter?.model?.modelId ?: "未连接")
                    },
                )
                BasicComponent(
                    title = "固件版本",
                    summary = details.firmwareVersion.ifBlank { "—" },
                )
                BasicComponent(
                    title = "序列号",
                    summary = details.serialNumber.ifBlank { "—" },
                )
                BasicComponent(
                    title = "IP 地址与通道",
                    summary = state.connectedPrinter?.let { "${it.host}:${it.port} (${it.transport.label})" } ?: "—",
                )
                ArrowPreference(
                    title = "Wi-Fi Direct 设置",
                    summary = state.wifiDirectConfig.ssid.ifBlank { "查看或修改直连热点密码" },
                    startAction = {
                        Symbol(
                            symbol = MiuixIcons.Symbol.Key,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 12.dp).size(22.dp),
                            tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    },
                    enabled = connected && model.supportsWifiDirect,
                    onClick = {
                        onLoadWifiDirectInfo()
                        showWifiDirectDialog = true
                    },
                )
                ArrowPreference(
                    title = "刷新设备信息",
                    startAction = {
                        Symbol(
                            symbol = MiuixIcons.Symbol.Info,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 12.dp).size(22.dp),
                            tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    },
                    enabled = connected,
                    onClick = onRefreshDeviceDetails,
                )
            }

            SmallTitle("快捷分享与诊断")
            Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                BasicComponent(
                    title = "微信 / 系统分享直连",
                    summary = "已注册 Direct Share 快捷方式；在微信中选择「用其他应用打开」或「分享 → 小米打印」即可直接排版打印 DOC/DOCX/PDF/图片",
                    startAction = {
                        Symbol(
                            symbol = MiuixIcons.Symbol.Share,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 12.dp).size(22.dp),
                            tint = MiuixTheme.colorScheme.primary,
                        )
                    },
                )
                ArrowPreference(
                    title = "协议交互日志",
                    summary = "已记录 ${state.protocolLogs.size} 条 IPP / LEDM / MIoT 报文",
                    modifier = Modifier.navTransitionSource(
                        MiPrintRoute.ProtocolDiagnostics,
                        containerColor = MiuixTheme.colorScheme.surfaceContainer,
                        corners = NavTransitionCorners(0.dp, 0.dp, CardDefaults.CornerRadius, CardDefaults.CornerRadius),
                        sourceKey = "diagnostics",
                    ),
                    startAction = {
                        Symbol(
                            symbol = MiuixIcons.Symbol.UsageHelp,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 12.dp).size(22.dp),
                            tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    },
                    onClick = onOpenDiagnostics,
                )
            }
        }
    }

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = "设备与维护",
                subtitle = state.connectedPrinter?.name ?: "未连接打印机",
                expandable = !isWideLayout,
                progressiveBlur = true,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                titleAlpha = LocalRailTitleAlpha.current,
                centerObstructionStart = LocalRailCenterObstructionStart.current(),
                contentModifier = Modifier.miuixPageTopBarInsets(),
                defaultWindowInsetsPadding = false,
                actions = {
                    if (connected) {
                        GlassIconButton(
                            onClick = {
                                onRefreshDeviceDetails()
                                onRefreshConsumables()
                            },
                            backdrop = backdrop,
                        ) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Refresh,
                                contentDescription = "刷新",
                                modifier = Modifier.size(20.dp),
                                tint = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    }
                },
            )
        },
        popupHost = {},
        contentWindowInsets = miuixPageHorizontalInsets(),
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
        ) {
            if (isWideLayout) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .scrollEndHaptic()
                            .overScrollVertical()
                            .nestedScroll(scrollBehavior.nestedScrollConnection),
                        overscrollEffect = null,
                        contentPadding = PaddingValues(top = 12.dp, bottom = bottomChrome + 16.dp),
                    ) {
                        item { consumablesAndAdvanced() }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .scrollEndHaptic()
                            .overScrollVertical()
                            .nestedScroll(scrollBehavior.nestedScrollConnection),
                        overscrollEffect = null,
                        contentPadding = PaddingValues(top = 12.dp, bottom = bottomChrome + 16.dp),
                    ) {
                        item { maintenanceAndDevice() }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .scrollEndHaptic()
                        .overScrollVertical()
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    overscrollEffect = null,
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding() + 12.dp,
                        bottom = bottomChrome + 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item { consumablesAndAdvanced() }
                    item { maintenanceAndDevice() }
                }
            }
        }
    }

    GlassDialog(
        show = showCleanDialog,
        backdrop = backdrop,
        title = "确认清洗打印头？",
        summary = "清洗过程会消耗少量墨水并打印清洁测试页。",
        onDismissRequest = { showCleanDialog = false },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassDialogButton(
                onClick = { showCleanDialog = false },
                modifier = Modifier.weight(1f),
                role = GlassDialogButtonRole.Normal,
            ) {
                Text(text = "取消", style = MiuixTheme.textStyles.button)
            }
            GlassDialogButton(
                onClick = {
                    showCleanDialog = false
                    onConfirmCleanHead()
                },
                modifier = Modifier.weight(1f),
                role = GlassDialogButtonRole.Primary,
            ) {
                Text(text = "开始清洗", style = MiuixTheme.textStyles.button)
            }
        }
    }

    WifiDirectGlassDialog(
        show = showWifiDirectDialog,
        backdrop = backdrop,
        ssidInitial = state.wifiDirectConfig.ssid,
        passwordInitial = state.wifiDirectConfig.passphrase,
        isLoading = state.isLoadingWifiDirect,
        isSaving = state.isUpdatingWifiPassword,
        onDismiss = { showWifiDirectDialog = false },
        onSave = { ssid, pass ->
            onUpdateWifiDirectPassword(ssid, pass)
            showWifiDirectDialog = false
        },
    )
}

@Composable
private fun WifiDirectGlassDialog(
    show: Boolean,
    backdrop: LayerBackdrop?,
    ssidInitial: String,
    passwordInitial: String,
    isLoading: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (ssid: String, password: String) -> Unit,
) {
    var ssid by remember { mutableStateOf(ssidInitial) }
    var password by remember { mutableStateOf(passwordInitial) }

    LaunchedEffect(ssidInitial, passwordInitial) {
        if (ssidInitial.isNotBlank()) ssid = ssidInitial
        if (passwordInitial.isNotBlank()) password = passwordInitial
    }

    GlassDialog(
        show = show,
        backdrop = backdrop,
        title = "Wi-Fi Direct 设置",
        summary = if (isLoading) "正在读取直连热点信息…" else "密码需为 8–63 位字母或数字",
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TextField(
                value = ssid,
                onValueChange = { ssid = it },
                label = "直连名称 (SSID)",
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            TextField(
                value = password,
                onValueChange = { password = it },
                label = "连接密码",
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassDialogButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    role = GlassDialogButtonRole.Normal,
                ) {
                    Text(text = "关闭", style = MiuixTheme.textStyles.button)
                }
                GlassDialogButton(
                    onClick = { onSave(ssid, password) },
                    enabled = !isSaving,
                    modifier = Modifier.weight(1f),
                    role = GlassDialogButtonRole.Primary,
                ) {
                    Text(text = if (isSaving) "保存中…" else "保存密码", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }
}
