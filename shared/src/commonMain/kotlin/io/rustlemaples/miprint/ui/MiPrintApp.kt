package io.rustlemaples.miprint.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.rustlemaples.miprint.ui.components.DynamicRailInsets
import io.rustlemaples.miprint.ui.components.LocalBottomChromePadding
import io.rustlemaples.miprint.ui.components.LocalEnableGlassBlur
import io.rustlemaples.miprint.ui.components.LocalRailCenterObstructionStart
import io.rustlemaples.miprint.ui.components.LocalRailInsets
import io.rustlemaples.miprint.ui.components.LocalRailTitleAlpha
import io.rustlemaples.miprint.ui.components.rememberMiPrintBackdrop
import io.rustlemaples.miprint.ui.navigation.MainTab
import io.rustlemaples.miprint.ui.navigation.MiPrintRoute
import io.rustlemaples.miprint.ui.screens.CalibrationWizardScreen
import io.rustlemaples.miprint.ui.screens.DeviceSettingsScreen
import io.rustlemaples.miprint.ui.screens.DevicesScreen
import io.rustlemaples.miprint.ui.screens.PrintPreviewScreen
import io.rustlemaples.miprint.ui.screens.ProtocolDiagnosticsScreen
import io.rustlemaples.miprint.viewmodel.MiPrintUiState
import io.rustlemaples.miprint.viewmodel.MiPrintViewModel
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassNavigationRail
import top.yukonga.miuix.kmp.glass.GlassNavigationRailDefaults
import top.yukonga.miuix.kmp.glass.rememberGlassNavigationRailState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AppSettings
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Printer
import top.yukonga.miuix.kmp.nav.core.NavController
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.utils.springAnimateToPage

@Composable
fun MiPrintApp(
    viewModel: MiPrintViewModel,
    onPickImage: () -> Unit,
    onPickDocument: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val themeController = remember(state.colorSchemeMode) {
        ThemeController(colorSchemeMode = state.colorSchemeMode)
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    MiuixTheme(controller = themeController) {
        CompositionLocalProvider(LocalEnableGlassBlur provides state.enableGlassBlur) {
            val backStack = rememberNavBackStack<MiPrintRoute>(MiPrintRoute.Main)
            val navController = remember(backStack) { NavController(backStack) }

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
            ) {
                NavDisplay(
                    navController = navController,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    entry<MiPrintRoute.Main> {
                        MainLiquidShell(
                            state = state,
                            viewModel = viewModel,
                            onPickImage = onPickImage,
                            onPickDocument = onPickDocument,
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
    }
}

@Composable
private fun MainLiquidShell(
    state: MiPrintUiState,
    viewModel: MiPrintViewModel,
    onPickImage: () -> Unit,
    onPickDocument: () -> Unit,
    onOpenCalibration: () -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    val tabs = MainTab.entries
    val pagerState = rememberPagerState(initialPage = MainTab.DEVICES.ordinal) { tabs.size }
    val coroutineScope = rememberCoroutineScope()
    val railState = rememberGlassNavigationRailState(initialExpanded = true)
    val rootBackdrop = rememberMiPrintBackdrop(state.enableGlassBlur)

    val printerIcon = remember { MiuixIcons.Symbol.Printer.toImageVector(weight = SymbolWeights.Medium) }
    val documentIcon = remember { MiuixIcons.Symbol.Document.toImageVector(weight = SymbolWeights.Medium) }
    val settingsIcon = remember { MiuixIcons.Symbol.AppSettings.toImageVector(weight = SymbolWeights.Medium) }

    val navItems = remember(printerIcon, documentIcon, settingsIcon) {
        listOf(
            GlassNavigationItem(icon = printerIcon, label = MainTab.DEVICES.label),
            GlassNavigationItem(icon = documentIcon, label = MainTab.PRINT.label),
            GlassNavigationItem(icon = settingsIcon, label = MainTab.SETTINGS.label),
        )
    }

    LaunchedEffect(state.requestedTab) {
        val target = state.requestedTab ?: return@LaunchedEffect
        viewModel.consumeRequestedTab()
        pagerState.springAnimateToPage(target.ordinal)
    }

    val animateToTab: (Int) -> Unit = { idx ->
        coroutineScope.launch { pagerState.springAnimateToPage(idx) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 640.dp
        val isWideLayout = maxWidth >= 840.dp
        val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val bottomChromePadding = if (useRail) navBarInset + 16.dp else 88.dp + navBarInset

        val titleAlpha: () -> Float = remember(railState, useRail) {
            { if (useRail) railState.progress else 1f }
        }
        val centerObstructionStart: () -> Dp = remember(railState, useRail) {
            {
                if (useRail && !railState.expanded && railState.collapsedStart > 0.dp) {
                    railState.collapsedStart
                } else {
                    Dp.Unspecified
                }
            }
        }
        val railInsets = remember(railState, useRail) {
            if (useRail) {
                DynamicRailInsets { (GlassNavigationRailDefaults.Margin + GlassNavigationRailDefaults.ExpandedWidth) * railState.progress }
            } else {
                null
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (rootBackdrop != null) Modifier.layerBackdrop(rootBackdrop) else Modifier),
            ) {
                CompositionLocalProvider(
                    LocalRailTitleAlpha provides titleAlpha,
                    LocalRailCenterObstructionStart provides centerObstructionStart,
                    LocalRailInsets provides railInsets,
                    LocalBottomChromePadding provides bottomChromePadding,
                ) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        beyondViewportPageCount = 1,
                    ) { page ->
                        when (tabs[page]) {
                            MainTab.DEVICES -> DevicesScreen(
                                state = state,
                                isWideLayout = isWideLayout,
                                onStartScan = viewModel::startDiscovery,
                                onStopScan = viewModel::stopDiscovery,
                                onConnectPrinter = viewModel::connectPrinter,
                                onConnectManualIp = viewModel::connectManualIp,
                                onConnectWifiDirect = viewModel::connectWifiDirect,
                                onDisconnect = viewModel::disconnect,
                                onRetryConnect = viewModel::retryConnect,
                                onCancelJob = viewModel::cancelActivePrintJob,
                                onOpenPrintTab = { animateToTab(MainTab.PRINT.ordinal) },
                            )
                            MainTab.PRINT -> PrintPreviewScreen(
                                state = state,
                                isWideLayout = isWideLayout,
                                onPickImage = onPickImage,
                                onPickDocument = onPickDocument,
                                onSelectPreviewPage = viewModel::selectPreviewPage,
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
                                onColorSchemeModeChange = viewModel::setColorSchemeMode,
                                onEnableGlassBlurChange = viewModel::setEnableGlassBlur,
                            )
                        }
                    }
                }
            }

            if (useRail) {
                GlassNavigationRail(
                    items = navItems,
                    selectedIndex = pagerState.currentPage,
                    onSelect = animateToTab,
                    backdrop = rootBackdrop,
                    state = railState,
                )
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                ) {
                    GlassNavigationBar(
                        items = navItems,
                        selectedIndex = pagerState.currentPage,
                        onSelect = animateToTab,
                        backdrop = rootBackdrop,
                        modifier = Modifier.widthIn(max = 400.dp),
                    )
                }
            }
        }
    }
}
