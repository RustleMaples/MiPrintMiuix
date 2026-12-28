package io.rustlemaples.miprint.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.unit.dp
import io.rustlemaples.miprint.protocol.model.DiscoveredPrinter
import io.rustlemaples.miprint.protocol.model.PrintJobPhase
import io.rustlemaples.miprint.protocol.model.PrinterModel
import io.rustlemaples.miprint.protocol.model.PrinterRunState
import io.rustlemaples.miprint.ui.components.SmoothProgressBar
import io.rustlemaples.miprint.ui.components.StatusPill
import io.rustlemaples.miprint.viewmodel.MiPrintUiState
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Printer
import top.yukonga.miuix.kmp.icon.symbol.SearchDevice
import top.yukonga.miuix.kmp.icon.symbol.Wifi63Bars
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical

@Composable
fun DevicesScreen(
    state: MiPrintUiState,
    contentPadding: PaddingValues,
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
    var showManualDialog by remember { mutableStateOf(false) }

    val activeContent: @Composable () -> Unit = {
        ActivePrinterSection(
            state = state,
            onDisconnect = onDisconnect,
            onCancelJob = onCancelJob,
            onOpenPrintTab = onOpenPrintTab,
        )
    }

    val discoveryContent: @Composable () -> Unit = {
        DiscoveryControlsSection(
            state = state,
            onStartScan = onStartScan,
            onStopScan = onStopScan,
            onConnectWifiDirect = onConnectWifiDirect,
            onOpenManualDialog = { showManualDialog = true },
        )
    }

    if (isWideLayout) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .overScrollVertical(),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { activeContent() }
                item { discoveryContent() }
            }
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .overScrollVertical(),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { SmallTitle("发现的设备 (${state.discoveredPrinters.size})") }
                if (state.discoveredPrinters.isEmpty()) {
                    item { EmptyDiscoveryCard(isScanning = state.isScanning) }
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
                .overScrollVertical(),
            contentPadding = PaddingValues(
                top = contentPadding.calculateTopPadding() + 12.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp,
                start = 12.dp,
                end = 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { activeContent() }
            item { discoveryContent() }
            item { SmallTitle("发现的设备 (${state.discoveredPrinters.size})") }
            if (state.discoveredPrinters.isEmpty()) {
                item { EmptyDiscoveryCard(isScanning = state.isScanning) }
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

    ManualConnectDialog(
        show = showManualDialog,
        onDismiss = { showManualDialog = false },
        onConfirm = { host, port, model ->
            showManualDialog = false
            onConnectManualIp(host, port, model)
        },
    )
}

@Composable
private fun ActivePrinterSection(
    state: MiPrintUiState,
    onDisconnect: () -> Unit,
    onCancelJob: () -> Unit,
    onOpenPrintTab: () -> Unit,
) {
    val printer = state.connectedPrinter
    SmallTitle("当前设备")
    Card(
        modifier = Modifier.fillMaxWidth(),
        pressFeedbackType = if (printer != null) PressFeedbackType.Tilt else PressFeedbackType.None,
    ) {
        if (printer == null) {
            BasicComponent(
                title = "尚未连接打印机",
                summary = "扫描局域网 _ipp._tcp.、连接直连热点或手动输入 IP",
                startAction = {
                    Symbol(
                        symbol = MiuixIcons.Symbol.Printer,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 12.dp).size(24.dp),
                        weight = SymbolWeights.Regular,
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                },
                endActions = {
                    StatusPill(text = "离线")
                },
            )
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                BasicComponent(
                    title = printer.name,
                    summary = "${printer.model.displayName} · ${printer.host}",
                    startAction = {
                        Symbol(
                            symbol = MiuixIcons.Symbol.Printer,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 12.dp).size(24.dp),
                            weight = SymbolWeights.Medium,
                            tint = MiuixTheme.colorScheme.primary,
                        )
                    },
                    endActions = {
                        StatusPill(
                            text = if (state.isConnecting) "连接中" else state.status.runState.label,
                            emphasized = state.status.runState == PrinterRunState.IDLE ||
                                state.status.runState == PrinterRunState.PRINTING,
                        )
                    },
                )
                if (state.status.stateMessage.isNotBlank() && state.status.stateMessage != state.status.runState.label) {
                    Text(
                        text = state.status.stateMessage,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp),
                    )
                }

                val activeJob = state.activeJob
                if (activeJob != null) {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = activeJob.documentName.ifBlank { "当前任务" },
                                style = MiuixTheme.textStyles.body1,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                            StatusPill(
                                text = activeJob.phase.label,
                                emphasized = activeJob.phase == PrintJobPhase.PROCESSING || activeJob.phase == PrintJobPhase.UPLOADING,
                            )
                        }
                        SmoothProgressBar(progress = activeJob.progress)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (activeJob.totalPages > 0) {
                                    "${activeJob.completedPages}/${activeJob.totalPages} 页 · ${activeJob.summary}"
                                } else {
                                    activeJob.summary
                                },
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            if (activeJob.phase in setOf(PrintJobPhase.UPLOADING, PrintJobPhase.PENDING, PrintJobPhase.PROCESSING, PrintJobPhase.PAUSED)) {
                                TextButton(
                                    text = "取消",
                                    onClick = onCancelJob,
                                )
                            }
                        }
                    }
                }

                if (state.consumables.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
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
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = item.levelPercent?.let { "$it%" } ?: "—",
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                                SmoothProgressBar(
                                    progress = (item.levelPercent ?: 0) / 100f,
                                    height = 5.dp,
                                    foregroundColor = if (item.isLow || item.isEmpty) {
                                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    } else {
                                        MiuixTheme.colorScheme.primary
                                    },
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = onOpenPrintTab,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(
                            text = "去打印",
                            style = MiuixTheme.textStyles.button,
                            color = MiuixTheme.colorScheme.onPrimary,
                        )
                    }
                    Button(
                        onClick = onDisconnect,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "断开",
                            style = MiuixTheme.textStyles.button,
                            color = MiuixTheme.colorScheme.onSecondaryVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoveryControlsSection(
    state: MiPrintUiState,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnectWifiDirect: () -> Unit,
    onOpenManualDialog: () -> Unit,
) {
    SmallTitle("添加与连接")
    Card(modifier = Modifier.fillMaxWidth()) {
        ArrowPreference(
            title = if (state.isScanning) "停止局域网扫描" else "扫描局域网打印机",
            summary = if (state.isScanning) "正在检索 _ipp._tcp. 与 _ipps._tcp." else "通过 mDNS 自动发现小米与 IPP 打印机",
            startAction = {
                Symbol(
                    symbol = if (state.isScanning) MiuixIcons.Symbol.Close1 else MiuixIcons.Symbol.SearchDevice,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 12.dp).size(22.dp),
                    tint = MiuixTheme.colorScheme.primary,
                )
            },
            onClick = { if (state.isScanning) onStopScan() else onStartScan() },
        )
        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
        ArrowPreference(
            title = "Wi-Fi Direct 直连",
            summary = "连接打印机热点后一键访问 192.168.223.1",
            startAction = {
                Symbol(
                    symbol = MiuixIcons.Symbol.Wifi63Bars,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 12.dp).size(22.dp),
                    tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                )
            },
            onClick = onConnectWifiDirect,
        )
        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
        ArrowPreference(
            title = "手动添加 IP",
            summary = "输入局域网 IP、端口 (默认 631) 及机型协议",
            startAction = {
                Symbol(
                    symbol = MiuixIcons.Symbol.Add,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 12.dp).size(22.dp),
                    tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                )
            },
            onClick = onOpenManualDialog,
        )
    }
}

@Composable
private fun EmptyDiscoveryCard(isScanning: Boolean) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Symbol(
                symbol = MiuixIcons.Symbol.SearchDevice,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Text(
                text = if (isScanning) "正在寻找同局域网的打印机…" else "暂未发现设备",
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = "请确认手机与打印机处于同一 Wi-Fi，或使用手动 IP 添加。",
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
private fun ManualConnectDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (host: String, port: String, model: PrinterModel) -> Unit,
) {
    var host by remember { mutableStateOf("192.168.1.") }
    var port by remember { mutableStateOf("631") }
    val models = PrinterModel.entries
    var modelIndex by remember { mutableIntStateOf(0) }

    OverlayDialog(
        show = show,
        title = "手动添加打印机",
        summary = "支持小米喷墨/激光 IPP 设备与通用局域网打印机",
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
                label = "IPP 端口（默认 631）",
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Card(modifier = Modifier.fillMaxWidth()) {
                OverlayDropdownPreference(
                    items = models.map { it.displayName },
                    selectedIndex = modelIndex,
                    title = "机型协议",
                    onSelectedIndexChange = { modelIndex = it },
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "取消",
                        style = MiuixTheme.textStyles.button,
                        color = MiuixTheme.colorScheme.onSecondaryVariant,
                    )
                }
                Button(
                    onClick = { onConfirm(host, port, models[modelIndex]) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(
                        text = "连接",
                        style = MiuixTheme.textStyles.button,
                        color = MiuixTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}
