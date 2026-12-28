package io.rustlemaples.miprint.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
                            item { HeroStatusCard(state, onDisconnect, onCancelJob, onOpenPrintTab) }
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
                                HeroStatusCard(state, onDisconnect, onCancelJob, onOpenPrintTab)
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

@Composable
private fun HeroStatusCard(
    state: MiPrintUiState,
    onDisconnect: () -> Unit,
    onCancelJob: () -> Unit,
    onOpenPrintTab: () -> Unit,
) {
    val printer = state.connectedPrinter
    val cardColor = if (printer != null) {
        MiuixTheme.colorScheme.primaryContainer
    } else {
        MiuixTheme.colorScheme.surfaceContainer
    }
    val fgColor = if (printer != null) {
        MiuixTheme.colorScheme.onPrimaryContainer
    } else {
        MiuixTheme.colorScheme.onSurface
    }
    val subColor = if (printer != null) {
        MiuixTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(color = cardColor, contentColor = fgColor),
        pressFeedbackType = PressFeedbackType.Tilt,
        showIndication = printer != null,
        onClick = if (printer != null) onOpenPrintTab else null,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Subtle bottom-right watermark icon inspired by KernelSU's HomeMiuix Hero Card
            Symbol(
                symbol = MiuixIcons.Symbol.Printer,
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 22.dp, y = 26.dp)
                    .size(112.dp),
                weight = SymbolWeights.Light,
                tint = fgColor.copy(alpha = 0.08f),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = if (printer != null) {
                                if (state.isConnecting) "正在连接" else state.status.runState.label
                            } else {
                                "未连接设备"
                            },
                            style = MiuixTheme.textStyles.title2,
                            color = fgColor,
                            maxLines = 1,
                        )
                        Text(
                            text = printer?.let { "${it.name} · ${it.host}" }
                                ?: state.lastConnectedSummary?.let { "上次连接：$it" }
                                ?: "支持小米喷墨/激光及通用 IPP 打印机",
                            style = MiuixTheme.textStyles.footnote1,
                            color = subColor,
                            maxLines = 2,
                        )
                    }
                    StatusPill(
                        text = printer?.model?.protocolFamily?.label ?: "离线",
                        emphasized = printer != null && state.status.runState != PrinterRunState.OFFLINE,
                    )
                }

                if (printer != null && state.consumables.isNotEmpty()) {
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
                                    foregroundColor = fgColor,
                                    backgroundColor = fgColor.copy(alpha = 0.16f),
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
                            foregroundColor = fgColor,
                            backgroundColor = fgColor.copy(alpha = 0.16f),
                        )
                    }
                }

                if (printer != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TextButton(
                            text = "打开打印页",
                            onClick = onOpenPrintTab,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                        )
                        TextButton(
                            text = "断开",
                            onClick = onDisconnect,
                            modifier = Modifier.weight(1f),
                        )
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
