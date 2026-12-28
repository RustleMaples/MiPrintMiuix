package io.rustlemaples.miprint.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.rustlemaples.miprint.protocol.model.DiscoveredPrinter
import io.rustlemaples.miprint.protocol.model.PrintJobPhase
import io.rustlemaples.miprint.protocol.model.PrinterModel
import io.rustlemaples.miprint.protocol.model.PrinterRunState
import io.rustlemaples.miprint.ui.components.BentoActionCard
import io.rustlemaples.miprint.ui.components.LocalBottomChromePadding
import io.rustlemaples.miprint.ui.components.LocalRailCenterObstructionStart
import io.rustlemaples.miprint.ui.components.LocalRailTitleAlpha
import io.rustlemaples.miprint.ui.components.SmoothProgressBar
import io.rustlemaples.miprint.ui.components.StatusPill
import io.rustlemaples.miprint.ui.components.miuixPageHorizontalInsets
import io.rustlemaples.miprint.ui.components.miuixPageTopBarInsets
import io.rustlemaples.miprint.ui.components.rememberMiPrintBackdrop
import io.rustlemaples.miprint.viewmodel.MiPrintUiState
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.PullToRefresh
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
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Printer
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.SearchDevice
import top.yukonga.miuix.kmp.icon.symbol.Wifi63Bars
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun DevicesScreen(
    state: MiPrintUiState,
    isWideLayout: Boolean,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnectPrinter: (DiscoveredPrinter) -> Unit,
    onConnectManualIp: (host: String, port: String, model: PrinterModel) -> Unit,
    onConnectWifiDirect: () -> Unit,
    onDisconnect: () -> Unit,
    onRetryConnect: () -> Unit,
    onCancelJob: () -> Unit,
    onOpenPrintTab: () -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberMiPrintBackdrop()
    val bottomChrome = LocalBottomChromePadding.current
    var showManualDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = "小米打印",
                subtitle = state.connectedPrinter?.let { "${it.name} · ${state.status.runState.label}" } ?: "下拉扫描局域网打印机",
                expandable = !isWideLayout,
                progressiveBlur = true,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                titleAlpha = LocalRailTitleAlpha.current,
                centerObstructionStart = LocalRailCenterObstructionStart.current(),
                contentModifier = Modifier.miuixPageTopBarInsets(),
                defaultWindowInsetsPadding = false,
                actions = {
                    GlassIconButton(
                        onClick = { if (state.isScanning) onStopScan() else onStartScan() },
                        backdrop = backdrop,
                    ) {
                        Symbol(
                            symbol = if (state.isScanning) MiuixIcons.Symbol.Close1 else MiuixIcons.Symbol.Refresh,
                            contentDescription = if (state.isScanning) "停止扫描" else "扫描设备",
                            modifier = Modifier.size(20.dp),
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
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
            PullToRefresh(
                isRefreshing = state.isScanning,
                onRefresh = onStartScan,
                topAppBarScrollBehavior = scrollBehavior,
                contentPadding = innerPadding,
                refreshTexts = listOf("下拉扫描打印机", "松开开始检索", "正在检索 _ipp._tcp.", "已更新列表"),
            ) {
                if (isWideLayout) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .scrollEndHaptic()
                                .overScrollVertical()
                                .nestedScroll(scrollBehavior.nestedScrollConnection),
                            overscrollEffect = null,
                            contentPadding = PaddingValues(top = 12.dp, bottom = bottomChrome + 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            item { HeroStatusCard(state, onDisconnect, onRetryConnect, onCancelJob, onOpenPrintTab) }
                            item { QuickConnectBentoRow(onConnectWifiDirect, { showManualDialog = true }) }
                        }
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .scrollEndHaptic()
                                .overScrollVertical()
                                .nestedScroll(scrollBehavior.nestedScrollConnection),
                            overscrollEffect = null,
                            contentPadding = PaddingValues(top = 12.dp, bottom = bottomChrome + 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            item { SmallTitle("局域网设备 (${state.discoveredPrinters.size})") }
                            if (state.discoveredPrinters.isEmpty()) {
                                item { EmptyDiscoveryCard(state.isScanning, onStartScan) }
                            } else {
                                items(state.discoveredPrinters, key = { it.id }) { printer ->
                                    DiscoveredPrinterCard(
                                        printer = printer,
                                        isConnected = state.connectedPrinter?.id == printer.id,
                                        onClick = { onConnectPrinter(printer) },
                                    )
                                }
                            }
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
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            Box(Modifier.padding(horizontal = 12.dp)) {
                                HeroStatusCard(state, onDisconnect, onRetryConnect, onCancelJob, onOpenPrintTab)
                            }
                        }
                        item {
                            Box(Modifier.padding(horizontal = 12.dp)) {
                                QuickConnectBentoRow(onConnectWifiDirect, { showManualDialog = true })
                            }
                        }
                        item { SmallTitle("局域网设备 (${state.discoveredPrinters.size})") }
                        if (state.discoveredPrinters.isEmpty()) {
                            item {
                                Box(Modifier.padding(horizontal = 12.dp)) {
                                    EmptyDiscoveryCard(state.isScanning, onStartScan)
                                }
                            }
                        } else {
                            items(state.discoveredPrinters, key = { it.id }) { printer ->
                                Box(Modifier.padding(horizontal = 12.dp)) {
                                    DiscoveredPrinterCard(
                                        printer = printer,
                                        isConnected = state.connectedPrinter?.id == printer.id,
                                        onClick = { onConnectPrinter(printer) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    ManualConnectGlassDialog(
        show = showManualDialog,
        backdrop = backdrop,
        onDismiss = { showManualDialog = false },
        onConfirm = { host, port, model ->
            showManualDialog = false
            onConnectManualIp(host, port, model)
        },
    )
}

/**
 * Hero StatusCard modeled after KernelSU's HomeMiuix "工作中" card:
 * - Static soft green container (dark #1A3825 / light #DFFAE4) when connected & online
 * - Calm neutral container when offline, timed out, or disconnected
 * - Oversized bottom-right watermark icon with gentle offset
 * - Top-left status heading + concise subtitle + compact protocol tag
 * - Bottom-left transport/protocol mode label
 */
@Composable
private fun HeroStatusCard(
    state: MiPrintUiState,
    onDisconnect: () -> Unit,
    onRetryConnect: () -> Unit,
    onCancelJob: () -> Unit,
    onOpenPrintTab: () -> Unit,
) {
    val printer = state.connectedPrinter
    val isDark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val isOnline = printer != null && !state.isConnecting && state.status.runState != PrinterRunState.OFFLINE
    val isOfflineConnected = printer != null && !state.isConnecting && state.status.runState == PrinterRunState.OFFLINE

    val cardColor = when {
        isOnline && isDark -> Color(0xFF1A3825)
        isOnline -> Color(0xFFDFFAE4)
        else -> MiuixTheme.colorScheme.surfaceContainer
    }
    val fgColor = if (isOnline) {
        if (isDark) Color(0xFFE6F6EA) else Color(0xFF14351E)
    } else {
        MiuixTheme.colorScheme.onSurface
    }
    val subColor = if (isOnline) {
        fgColor.copy(alpha = 0.78f)
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    val watermarkTint = if (isOnline) {
        Color(0xFF36D167).copy(alpha = if (isDark) 0.72f else 0.85f)
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.14f)
    }
    val tagBg = if (isOnline) {
        if (isDark) Color(0xFF315D3E) else Color(0xFFB8E8C5)
    } else {
        MiuixTheme.colorScheme.secondaryContainer
    }
    val tagFg = if (isOnline) {
        if (isDark) Color(0xFFB8E8C5) else Color(0xFF164A29)
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }

    val statusTitle = when {
        printer == null -> "未连接设备"
        state.isConnecting -> "正在连接"
        isOnline -> when (state.status.runState) {
            PrinterRunState.IDLE -> "工作中"
            else -> state.status.runState.label
        }
        else -> "离线"
    }
    val statusSubtitle = when {
        printer == null -> state.lastConnectedSummary?.let { "上次连接：$it" }
            ?: "下拉扫描局域网或通过直连添加"
        state.isConnecting -> "${printer.name} · 正在探测 ${printer.host}"
        isOnline -> "${printer.name} · ${printer.host}"
        else -> state.status.stateMessage.takeIf { it.isNotBlank() && it != "离线" }
            ?: "${printer.name} · 暂未响应 (${printer.host})"
    }
    val modeLabel = printer?.let { "${it.transport.label} · ${it.model.protocolFamily.label}" }
        ?: "IPP / LEDM · MIoT"

    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(color = cardColor, contentColor = fgColor),
        pressFeedbackType = PressFeedbackType.Tilt,
        showIndication = printer != null,
        onClick = when {
            isOnline -> onOpenPrintTab
            isOfflineConnected -> onRetryConnect
            else -> null
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 132.dp),
        ) {
            // KernelSU-style oversized bottom-right watermark icon
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = 27.dp, y = 31.dp),
                contentAlignment = Alignment.BottomEnd,
            ) {
                Symbol(
                    symbol = MiuixIcons.Symbol.Printer,
                    contentDescription = null,
                    modifier = Modifier.size(110.dp),
                    weight = SymbolWeights.Medium,
                    tint = watermarkTint,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Top-left status heading & compact tag (matches KernelSU StatusCard header)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = statusTitle,
                            style = MiuixTheme.textStyles.title2,
                            fontWeight = FontWeight.SemiBold,
                            color = fgColor,
                            maxLines = 1,
                        )
                        if (printer != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier.padding(top = 1.dp),
                            ) {
                                StatusPill(
                                    text = if (isOnline) "已连接" else if (state.isConnecting) "连接中" else "未响应",
                                    emphasized = false,
                                )
                            }
                        }
                    }
                    Text(
                        text = statusSubtitle,
                        style = MiuixTheme.textStyles.body2,
                        color = subColor,
                        maxLines = 2,
                    )
                }

                if (isOnline && state.consumables.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        state.consumables.take(2).forEach { item ->
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = item.label,
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = subColor,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = item.levelPercent?.let { "$it%" } ?: "—",
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = fgColor,
                                    )
                                }
                                SmoothProgressBar(
                                    progress = (item.levelPercent ?: 0) / 100f,
                                    height = 5.dp,
                                    foregroundColor = if (isOnline) Color(0xFF36D167) else fgColor,
                                    backgroundColor = fgColor.copy(alpha = 0.14f),
                                )
                            }
                        }
                    }
                }

                val activeJob = state.activeJob
                if (activeJob != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${activeJob.documentName.ifBlank { "打印任务" }} · ${activeJob.phase.label}",
                                style = MiuixTheme.textStyles.footnote1,
                                color = fgColor,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                            if (activeJob.phase in setOf(PrintJobPhase.UPLOADING, PrintJobPhase.PENDING, PrintJobPhase.PROCESSING, PrintJobPhase.PAUSED)) {
                                TextButton(text = "取消", onClick = onCancelJob)
                            }
                        }
                        SmoothProgressBar(
                            progress = activeJob.progress,
                            height = 6.dp,
                            foregroundColor = if (isOnline) Color(0xFF36D167) else fgColor,
                            backgroundColor = fgColor.copy(alpha = 0.14f),
                        )
                    }
                }

                // Bottom row: KernelSU-style mode label on bottom-left + calm compact actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = modeLabel,
                        style = MiuixTheme.textStyles.body2,
                        fontWeight = FontWeight.Medium,
                        color = if (isOnline) tagFg else subColor,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    if (printer != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isOfflineConnected) {
                                TextButton(
                                    text = "重连",
                                    onClick = onRetryConnect,
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                )
                            } else if (isOnline) {
                                TextButton(
                                    text = "打印",
                                    onClick = onOpenPrintTab,
                                    colors = ButtonDefaults.textButtonColors(color = tagBg, textColor = tagFg),
                                )
                            }
                            TextButton(
                                text = "断开",
                                onClick = onDisconnect,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickConnectBentoRow(
    onConnectWifiDirect: () -> Unit,
    onOpenManualDialog: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BentoActionCard(
            symbol = MiuixIcons.Symbol.Wifi63Bars,
            title = "Wi-Fi Direct",
            summary = "直连 192.168.223.1",
            modifier = Modifier.weight(1f),
            accent = true,
            onClick = onConnectWifiDirect,
        )
        BentoActionCard(
            symbol = MiuixIcons.Symbol.Add,
            title = "手动添加 IP",
            summary = "指定地址与机型协议",
            modifier = Modifier.weight(1f),
            onClick = onOpenManualDialog,
        )
    }
}

@Composable
private fun EmptyDiscoveryCard(
    isScanning: Boolean,
    onStartScan: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 20.dp, vertical = 28.dp),
        pressFeedbackType = PressFeedbackType.Tilt,
        onClick = onStartScan,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Symbol(
                symbol = MiuixIcons.Symbol.SearchDevice,
                contentDescription = null,
                modifier = Modifier.size(34.dp),
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Text(
                text = if (isScanning) "正在检索局域网打印机…" else "暂未发现设备",
                style = MiuixTheme.textStyles.headline1,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = "下拉页面或点击此处重新扫描 _ipp._tcp. 服务",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun DiscoveredPrinterCard(
    printer: DiscoveredPrinter,
    isConnected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        pressFeedbackType = PressFeedbackType.Tilt,
        showIndication = true,
        onClick = onClick,
    ) {
        BasicComponent(
            title = printer.name,
            summary = "${printer.model.displayName} · ${printer.host}:${printer.port}",
            startAction = {
                Symbol(
                    symbol = MiuixIcons.Symbol.Printer,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 12.dp).size(24.dp),
                    tint = if (isConnected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceSecondary,
                )
            },
            endActions = {
                StatusPill(
                    text = if (isConnected) "已连接" else printer.model.protocolFamily.label,
                    emphasized = isConnected,
                )
            },
        )
    }
}

@Composable
private fun ManualConnectGlassDialog(
    show: Boolean,
    backdrop: LayerBackdrop?,
    onDismiss: () -> Unit,
    onConfirm: (host: String, port: String, model: PrinterModel) -> Unit,
) {
    var host by remember { mutableStateOf("192.168.1.") }
    var port by remember { mutableStateOf("631") }
    val models = PrinterModel.entries
    var modelIndex by remember { mutableIntStateOf(0) }

    GlassDialog(
        show = show,
        backdrop = backdrop,
        title = "手动添加打印机",
        summary = "输入局域网 IP 地址及端口（默认 631）",
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TextField(
                value = host,
                onValueChange = { host = it },
                label = "IP 地址或主机名",
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            TextField(
                value = port,
                onValueChange = { port = it.filter { ch -> ch.isDigit() } },
                label = "IPP 端口",
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Card(modifier = Modifier.fillMaxWidth()) {
                GlassDropdownPreference(
                    items = models.map { it.displayName },
                    selectedIndex = modelIndex,
                    title = "机型协议",
                    backdrop = backdrop,
                    renderInRootScaffold = false,
                    onSelectedIndexChange = { modelIndex = it },
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassDialogButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    role = GlassDialogButtonRole.Normal,
                ) {
                    Text(
                        text = "取消",
                        style = MiuixTheme.textStyles.button,
                    )
                }
                GlassDialogButton(
                    onClick = { onConfirm(host, port, models[modelIndex]) },
                    modifier = Modifier.weight(1f),
                    role = GlassDialogButtonRole.Primary,
                ) {
                    Text(
                        text = "连接",
                        style = MiuixTheme.textStyles.button,
                    )
                }
            }
        }
    }
}
