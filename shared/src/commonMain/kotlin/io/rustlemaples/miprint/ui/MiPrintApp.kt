package io.rustlemaples.miprint.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import io.rustlemaples.miprint.ui.navigation.MainTab
import io.rustlemaples.miprint.ui.navigation.MiPrintRoute
import io.rustlemaples.miprint.ui.screens.CalibrationWizardScreen
import io.rustlemaples.miprint.ui.screens.DeviceSettingsScreen
import io.rustlemaples.miprint.ui.screens.DevicesScreen
import io.rustlemaples.miprint.ui.screens.PrintPreviewScreen
import io.rustlemaples.miprint.ui.screens.ProtocolDiagnosticsScreen
import io.rustlemaples.miprint.viewmodel.MiPrintViewModel
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.NavigationRail
import top.yukonga.miuix.kmp.basic.NavigationRailItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberNavigationRailState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Printer
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.nav.core.NavController
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

@Composable
fun MiPrintApp(
    viewModel: MiPrintViewModel,
    onPickImage: () -> Unit,
    onPickPdf: () -> Unit,
) {
    val colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    MiuixTheme(colors = colors) {
        val backStack = rememberNavBackStack<MiPrintRoute>(MiPrintRoute.Main)
        val navController = remember(backStack) { NavController(backStack) }

        NavDisplay(
            navController = navController,
            modifier = Modifier.fillMaxSize(),
        ) {
            entry<MiPrintRoute.Main> {
                MainShell(
                    state = state,
                    snackbarHostState = snackbarHostState,
                    viewModel = viewModel,
                    onPickImage = onPickImage,
                    onPickPdf = onPickPdf,
                    onOpenCalibration = { navController.push(MiPrintRoute.CalibrationWizard) },
                    onOpenDiagnostics = { navController.push(MiPrintRoute.ProtocolDiagnostics) },
                )
            }
            entry<MiPrintRoute.CalibrationWizard> {
                CalibrationWizardScreen(
                    state = state,
                    onBack = { navController.pop() },
                    onStartCalibration = viewModel::startCalibration,
                    onRefreshStatus = viewModel::refreshCalibrationState,
                    onDismissSession = viewModel::dismissCalibration,
                )
            }
            entry<MiPrintRoute.ProtocolDiagnostics> {
                ProtocolDiagnosticsScreen(
                    state = state,
                    onBack = { navController.pop() },
                    onClearLogs = viewModel::clearProtocolLogs,
                )
            }
        }
    }
}

@Composable
private fun MainShell(
    state: io.rustlemaples.miprint.viewmodel.MiPrintUiState,
    snackbarHostState: SnackbarHostState,
    viewModel: MiPrintViewModel,
    onPickImage: () -> Unit,
    onPickPdf: () -> Unit,
    onOpenCalibration: () -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.DEVICES) }
    val scrollBehavior = MiuixScrollBehavior()
    val railState = rememberNavigationRailState()

    val printerIcon = remember { MiuixIcons.Symbol.Printer.toImageVector(weight = SymbolWeights.Medium) }
    val printIcon = remember { MiuixIcons.Symbol.Document.toImageVector(weight = SymbolWeights.Medium) }
    val settingsIcon = remember { MiuixIcons.Symbol.Settings.toImageVector(weight = SymbolWeights.Medium) }

    val subtitleText = state.connectedPrinter?.let { "${it.name} · ${state.status.runState.label}" } ?: "未连接打印机"

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 640.dp
        val isWideLayout = maxWidth >= 840.dp

        val screenBody: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit = { innerPadding ->
            when (selectedTab) {
                MainTab.DEVICES -> DevicesScreen(
                    state = state,
                    contentPadding = innerPadding,
                    isWideLayout = isWideLayout,
                    onStartScan = viewModel::startDiscovery,
                    onStopScan = viewModel::stopDiscovery,
                    onConnectPrinter = viewModel::connectPrinter,
                    onConnectManualIp = viewModel::connectManualIp,
                    onConnectWifiDirect = viewModel::connectWifiDirect,
                    onDisconnect = viewModel::disconnect,
                    onCancelJob = viewModel::cancelActivePrintJob,
                    onOpenPrintTab = { selectedTab = MainTab.PRINT },
                )
                MainTab.PRINT -> PrintPreviewScreen(
                    state = state,
                    contentPadding = innerPadding,
                    isWideLayout = isWideLayout,
                    onPickImage = onPickImage,
                    onPickPdf = onPickPdf,
                    onQualityChange = viewModel::updatePrintQuality,
                    onCopiesChange = viewModel::updateCopies,
                    onPaperSizeChange = viewModel::updatePaperSize,
                    onColorModeChange = viewModel::updateColorMode,
                    onOrientationChange = viewModel::updateOrientation,
                    onScaleChange = viewModel::updateScale,
                    onDensityChange = viewModel::updateDensity,
                    onDuplexChange = viewModel::updateDuplex,
                    onCollateChange = viewModel::updateCollate,
                    onReverseOrderChange = viewModel::updateReverseOrder,
                    onSubmitPrint = viewModel::startPrintJob,
                    onCancelJob = viewModel::cancelActivePrintJob,
                )
                MainTab.SETTINGS -> DeviceSettingsScreen(
                    state = state,
                    contentPadding = innerPadding,
                    isWideLayout = isWideLayout,
                    onToggleQuietMode = viewModel::toggleQuietMode,
                    onDefaultQualityChange = viewModel::updatePrintQuality,
                    onToggleLowHumidityMode = viewModel::toggleLowHumidityMode,
                    onRefreshConsumables = viewModel::refreshConsumables,
                    onRefreshDeviceDetails = viewModel::refreshDeviceDetails,
                    onConfirmCleanHead = viewModel::triggerPrintHeadCleaning,
                    onOpenCalibrationWizard = onOpenCalibration,
                    onLoadWifiDirectInfo = viewModel::loadWifiDirectInfo,
                    onUpdateWifiDirectPassword = viewModel::updateWifiDirectPassword,
                    onOpenDiagnostics = onOpenDiagnostics,
                )
            }
        }

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(state = railState) {
                    NavigationRailItem(
                        selected = selectedTab == MainTab.DEVICES,
                        onClick = { selectedTab = MainTab.DEVICES },
                        icon = printerIcon,
                        label = MainTab.DEVICES.label,
                    )
                    NavigationRailItem(
                        selected = selectedTab == MainTab.PRINT,
                        onClick = { selectedTab = MainTab.PRINT },
                        icon = printIcon,
                        label = MainTab.PRINT.label,
                    )
                    NavigationRailItem(
                        selected = selectedTab == MainTab.SETTINGS,
                        onClick = { selectedTab = MainTab.SETTINGS },
                        icon = settingsIcon,
                        label = MainTab.SETTINGS.label,
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    Scaffold(
                        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                        topBar = {
                            TopAppBar(
                                title = selectedTab.title,
                                subtitle = subtitleText,
                                scrollBehavior = scrollBehavior,
                                actions = {
                                    TopBarRefreshAction(
                                        selectedTab = selectedTab,
                                        isConnected = state.connectedPrinter != null,
                                        onStartScan = viewModel::startDiscovery,
                                        onRefreshSettings = {
                                            viewModel.refreshDeviceDetails()
                                            viewModel.refreshConsumables()
                                        },
                                    )
                                },
                            )
                        },
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        content = screenBody,
                    )
                }
            }
        } else {
            Scaffold(
                modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                topBar = {
                    TopAppBar(
                        title = selectedTab.title,
                        subtitle = subtitleText,
                        scrollBehavior = scrollBehavior,
                        actions = {
                            TopBarRefreshAction(
                                selectedTab = selectedTab,
                                isConnected = state.connectedPrinter != null,
                                onStartScan = viewModel::startDiscovery,
                                onRefreshSettings = {
                                    viewModel.refreshDeviceDetails()
                                    viewModel.refreshConsumables()
                                },
                            )
                        },
                    )
                },
                bottomBar = {
                    NavigationBar {
                        NavigationBarItem(
                            selected = selectedTab == MainTab.DEVICES,
                            onClick = { selectedTab = MainTab.DEVICES },
                            icon = printerIcon,
                            label = MainTab.DEVICES.label,
                        )
                        NavigationBarItem(
                            selected = selectedTab == MainTab.PRINT,
                            onClick = { selectedTab = MainTab.PRINT },
                            icon = printIcon,
                            label = MainTab.PRINT.label,
                        )
                        NavigationBarItem(
                            selected = selectedTab == MainTab.SETTINGS,
                            onClick = { selectedTab = MainTab.SETTINGS },
                            icon = settingsIcon,
                            label = MainTab.SETTINGS.label,
                        )
                    }
                },
                snackbarHost = { SnackbarHost(snackbarHostState) },
                content = screenBody,
            )
        }
    }
}

@Composable
private fun TopBarRefreshAction(
    selectedTab: MainTab,
    isConnected: Boolean,
    onStartScan: () -> Unit,
    onRefreshSettings: () -> Unit,
) {
    when (selectedTab) {
        MainTab.DEVICES -> IconButton(onClick = onStartScan) {
            Symbol(
                symbol = MiuixIcons.Symbol.Refresh,
                contentDescription = "刷新扫描",
                modifier = Modifier.size(22.dp),
                tint = MiuixTheme.colorScheme.onSurface,
            )
        }
        MainTab.SETTINGS -> if (isConnected) {
            IconButton(onClick = onRefreshSettings) {
                Symbol(
                    symbol = MiuixIcons.Symbol.Refresh,
                    contentDescription = "刷新设备",
                    modifier = Modifier.size(22.dp),
                    tint = MiuixTheme.colorScheme.onSurface,
                )
            }
        }
        MainTab.PRINT -> Unit
    }
}
