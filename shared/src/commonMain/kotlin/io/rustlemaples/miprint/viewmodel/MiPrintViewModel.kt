package io.rustlemaples.miprint.viewmodel

import io.rustlemaples.miprint.device.PrinterDevice
import io.rustlemaples.miprint.device.PrinterDeviceFactory
import io.rustlemaples.miprint.device.ProtocolLogger
import io.rustlemaples.miprint.platform.PickedDocument
import io.rustlemaples.miprint.platform.currentTimeMillis
import io.rustlemaples.miprint.protocol.model.ActivePrintJob
import io.rustlemaples.miprint.protocol.model.CalibrationSession
import io.rustlemaples.miprint.protocol.model.ColorMode
import io.rustlemaples.miprint.protocol.model.ConsumableItem
import io.rustlemaples.miprint.protocol.model.DeviceDetails
import io.rustlemaples.miprint.protocol.model.DiscoveredPrinter
import io.rustlemaples.miprint.protocol.model.LogDirection
import io.rustlemaples.miprint.protocol.model.PageOrientation
import io.rustlemaples.miprint.protocol.model.PaperSize
import io.rustlemaples.miprint.protocol.model.PrintDensity
import io.rustlemaples.miprint.protocol.model.PrintJobPhase
import io.rustlemaples.miprint.protocol.model.PrintJobSettings
import io.rustlemaples.miprint.protocol.model.PrintQuality
import io.rustlemaples.miprint.protocol.model.PrintScale
import io.rustlemaples.miprint.protocol.model.PrinterModel
import io.rustlemaples.miprint.protocol.model.PrinterRunState
import io.rustlemaples.miprint.protocol.model.PrinterStatusSnapshot
import io.rustlemaples.miprint.protocol.model.ProtocolLogEntry
import io.rustlemaples.miprint.protocol.model.TransportType
import io.rustlemaples.miprint.protocol.model.WifiDirectConfig
import io.rustlemaples.miprint.protocol.transport.HttpTransport
import io.rustlemaples.miprint.ui.navigation.MainTab
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.ColorSchemeMode

data class MiPrintUiState(
    val isScanning: Boolean = false,
    val discoveredPrinters: List<DiscoveredPrinter> = emptyList(),
    val connectedPrinter: DiscoveredPrinter? = null,
    val isConnecting: Boolean = false,
    val lastConnectedSummary: String? = null,
    val status: PrinterStatusSnapshot = PrinterStatusSnapshot(
        runState = PrinterRunState.OFFLINE,
        stateMessage = "未连接",
    ),
    val deviceDetails: DeviceDetails = DeviceDetails(),
    val consumables: List<ConsumableItem> = emptyList(),
    val isRefreshingConsumables: Boolean = false,
    val quietMode: Boolean = false,
    val isUpdatingQuietMode: Boolean = false,
    val quietModeSupported: Boolean = true,
    val lowHumidityMode: Boolean = false,
    val isUpdatingLowHumidity: Boolean = false,
    val selectedDocument: PickedDocument? = null,
    val documentLoading: Boolean = false,
    val previewPageIndex: Int = 0,
    val printSettings: PrintJobSettings = PrintJobSettings(),
    val activeJob: ActivePrintJob? = null,
    val isSubmittingJob: Boolean = false,
    val isCleaningHead: Boolean = false,
    val calibrationSession: CalibrationSession? = null,
    val isStartingCalibration: Boolean = false,
    val wifiDirectConfig: WifiDirectConfig = WifiDirectConfig(),
    val isLoadingWifiDirect: Boolean = false,
    val isUpdatingWifiPassword: Boolean = false,
    val colorSchemeMode: ColorSchemeMode = ColorSchemeMode.System,
    val enableGlassBlur: Boolean = true,
    val requestedTab: MainTab? = null,
    val lastNotice: String? = null,
    val protocolLogs: List<ProtocolLogEntry> = emptyList(),
)

/**
 * Single StateFlow source of truth driving all Miuix screens.
 * Zero protocol or socket work ever runs inside Composables.
 */
class MiPrintViewModel(
    private val httpTransport: HttpTransport,
    private val startDiscoveryAction: (onUpdated: (List<DiscoveredPrinter>) -> Unit, onError: (String) -> Unit) -> Unit,
    private val stopDiscoveryAction: () -> Unit,
    private val onPrinterConnectedCallback: ((DiscoveredPrinter) -> Unit)? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(MiPrintUiState())
    val uiState: StateFlow<MiPrintUiState> = _uiState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private var activeDevice: PrinterDevice? = null
    private var connectJob: Job? = null
    private var pollingJob: Job? = null
    private var logSequence = 1L

    private val logger = ProtocolLogger { channel, direction, summary, detail ->
        val entry = ProtocolLogEntry(
            id = logSequence++,
            timestampMs = currentTimeMillis(),
            channel = channel,
            direction = direction,
            summary = summary,
            detail = detail,
        )
        _uiState.update { state ->
            state.copy(protocolLogs = (listOf(entry) + state.protocolLogs).take(120))
        }
    }

    fun setColorSchemeMode(mode: ColorSchemeMode) {
        _uiState.update { it.copy(colorSchemeMode = mode) }
    }

    fun setEnableGlassBlur(enabled: Boolean) {
        _uiState.update { it.copy(enableGlassBlur = enabled) }
    }

    fun setLastConnectedSummary(summary: String?) {
        _uiState.update { it.copy(lastConnectedSummary = summary) }
    }

    fun consumeRequestedTab() {
        _uiState.update { it.copy(requestedTab = null) }
    }

    fun selectPreviewPage(index: Int) {
        val doc = _uiState.value.selectedDocument ?: return
        val maxIdx = (doc.previewPages.size - 1).coerceAtLeast(0)
        _uiState.update { it.copy(previewPageIndex = index.coerceIn(0, maxIdx)) }
    }

    fun onDocumentLoading(loading: Boolean) {
        _uiState.update { it.copy(documentLoading = loading) }
    }

    fun onDocumentLoadFailed(reason: String) {
        _uiState.update { it.copy(documentLoading = false) }
        logger.log("DOC", LogDirection.WARN, "文档解析失败", reason)
        emitNotice(reason)
    }

    fun onExternalDocumentImported(document: PickedDocument) {
        _uiState.update {
            it.copy(
                selectedDocument = document,
                documentLoading = false,
                previewPageIndex = 0,
                requestedTab = MainTab.PRINT,
            )
        }
        logger.log(
            "SHARE",
            LogDirection.INFO,
            "已接收 ${document.displayName} (${document.sourceFormatLabel})",
            "mime=${document.mimeType}, pages=${document.pageCount}, size=${document.fileSizeBytes}",
        )
        emitNotice("已导入 ${document.displayName}（${document.pageCount} 页）")
    }

    fun startDiscovery() {
        _uiState.update { it.copy(isScanning = true, lastNotice = null) }
        logger.log("mDNS", LogDirection.INFO, "开始扫描局域网打印机", "_ipp._tcp. / _ipps._tcp.")
        startDiscoveryAction(
            { printers ->
                _uiState.update { it.copy(discoveredPrinters = printers) }
            },
            { error ->
                _uiState.update { it.copy(isScanning = false, lastNotice = error) }
                logger.log("mDNS", LogDirection.WARN, "扫描失败", error)
                emitNotice(error)
            },
        )
    }

    fun stopDiscovery() {
        stopDiscoveryAction()
        _uiState.update { it.copy(isScanning = false) }
    }

    fun connectPrinter(printer: DiscoveredPrinter, switchToPrint: Boolean = false) {
        stopDiscovery()
        connectJob?.cancel()
        pollingJob?.cancel()

        val device = PrinterDeviceFactory.create(printer, httpTransport, logger)
        activeDevice = device

        val normalizedQuality = if (printer.model.supportedQualities.contains(_uiState.value.printSettings.quality)) {
            _uiState.value.printSettings.quality
        } else {
            PrintQuality.NORMAL
        }
        val normalizedPaper = if (printer.model.supportedMediaSizes.contains(_uiState.value.printSettings.paperSize)) {
            _uiState.value.printSettings.paperSize
        } else {
            printer.model.supportedMediaSizes.firstOrNull() ?: PaperSize.A4
        }
        val normalizedColor = if (printer.model.supportsColor) _uiState.value.printSettings.colorMode else ColorMode.MONOCHROME

        _uiState.update {
            it.copy(
                connectedPrinter = printer,
                isConnecting = true,
                quietModeSupported = printer.model.supportsQuietMode,
                printSettings = it.printSettings.copy(
                    quality = normalizedQuality,
                    paperSize = normalizedPaper,
                    colorMode = normalizedColor,
                ),
                requestedTab = if (switchToPrint) MainTab.PRINT else it.requestedTab,
                lastNotice = null,
            )
        }

        onPrinterConnectedCallback?.invoke(printer)

        connectJob = scope.launch {
            val probeResult = device.probeDevice()
            val details = probeResult.getOrNull()

            if (details == null) {
                // Short-circuit immediately instead of chaining 3 more sequential timeout calls.
                val reason = probeResult.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                    ?: "离线，无法访问设备"
                _uiState.update { state ->
                    state.copy(
                        isConnecting = false,
                        lastConnectedSummary = "${printer.name} (${printer.host})",
                        deviceDetails = DeviceDetails(
                            modelName = printer.model.displayName,
                            ipAddress = printer.host,
                            supportedFormats = printer.supportedFormats,
                            supportedQualities = printer.model.supportedQualities,
                        ),
                        status = PrinterStatusSnapshot(
                            runState = PrinterRunState.OFFLINE,
                            stateMessage = reason,
                            timestampMs = currentTimeMillis(),
                        ),
                        consumables = emptyList(),
                        lastNotice = reason,
                    )
                }
                emitNotice(reason)
                startPollingLoop(device, startOffline = true)
                return@launch
            }

            // Reuse quietMode from probeDevice() instead of re-fetching ProductConfigDyn.xml.
            val status = device.fetchStatus().getOrNull()
            val consumables = device.fetchConsumables().getOrDefault(emptyList())
            val quiet = details.quietMode ?: status?.quietMode

            _uiState.update { state ->
                state.copy(
                    isConnecting = false,
                    lastConnectedSummary = "${printer.name} (${printer.host})",
                    deviceDetails = details,
                    status = status ?: PrinterStatusSnapshot(
                        runState = PrinterRunState.IDLE,
                        stateMessage = PrinterRunState.IDLE.label,
                        quietMode = quiet,
                        timestampMs = currentTimeMillis(),
                    ),
                    consumables = consumables,
                    quietMode = quiet ?: state.quietMode,
                    lastNotice = "已连接 ${printer.name}",
                )
            }
            emitNotice("已连接 ${printer.name}")
            startPollingLoop(device, startOffline = false)
        }
    }

    fun retryConnect() {
        val printer = _uiState.value.connectedPrinter ?: return
        connectPrinter(printer)
    }

    fun connectManualIp(host: String, portText: String, model: PrinterModel) {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty()) {
            emitNotice("请输入打印机 IP 地址")
            return
        }
        val port = portText.trim().toIntOrNull()?.takeIf { it in 1..65535 } ?: 631
        val printer = DiscoveredPrinter(
            id = "manual_$cleanHost:$port",
            name = model.displayName,
            host = cleanHost,
            port = port,
            resourcePath = "/ipp/print",
            model = model,
            transport = TransportType.MANUAL_IP,
            productDescription = "$cleanHost:$port",
        )
        connectPrinter(printer)
    }

    fun connectWifiDirect() {
        val printer = DiscoveredPrinter(
            id = "wifi_direct_192.168.223.1",
            name = "小米打印 Wi-Fi Direct",
            host = "192.168.223.1",
            port = 631,
            resourcePath = "/ipp/print",
            model = PrinterModel.GINGER,
            transport = TransportType.WIFI_DIRECT,
            productDescription = "192.168.223.1",
        )
        connectPrinter(printer)
    }

    fun disconnect() {
        connectJob?.cancel()
        connectJob = null
        pollingJob?.cancel()
        pollingJob = null
        activeDevice = null
        _uiState.update {
            it.copy(
                connectedPrinter = null,
                isConnecting = false,
                status = PrinterStatusSnapshot(PrinterRunState.OFFLINE, "未连接"),
                consumables = emptyList(),
                deviceDetails = DeviceDetails(),
                activeJob = null,
                calibrationSession = null,
            )
        }
        emitNotice("已断开连接")
    }

    fun onDocumentPicked(document: PickedDocument) {
        _uiState.update {
            it.copy(
                selectedDocument = document,
                documentLoading = false,
                previewPageIndex = 0,
            )
        }
        logger.log(
            "DOC",
            LogDirection.INFO,
            "已选择 ${document.displayName} (${document.sourceFormatLabel})",
            "mime=${document.mimeType}, pages=${document.pageCount}, size=${document.fileSizeBytes}",
        )
    }

    fun updatePrintQuality(quality: PrintQuality) {
        val updated = _uiState.value.printSettings.copy(quality = quality)
        _uiState.update { it.copy(printSettings = updated) }
        val device = activeDevice ?: return
        val mime = _uiState.value.selectedDocument?.mimeType ?: "application/pdf"
        scope.launch {
            device.validatePrintSettings(updated, mime)
                .onSuccess { emitNotice("打印质量已设为「${quality.label}」") }
                .onFailure { emitNotice("已切换至「${quality.label}」，待打印时应用") }
        }
    }

    fun updateCopies(copies: Int) {
        val max = _uiState.value.connectedPrinter?.model?.maxCopies ?: 99
        _uiState.update { it.copy(printSettings = it.printSettings.copy(copies = copies.coerceIn(1, max))) }
    }

    fun updatePaperSize(size: PaperSize) {
        _uiState.update { it.copy(printSettings = it.printSettings.copy(paperSize = size)) }
    }

    fun updateColorMode(mode: ColorMode) {
        _uiState.update { it.copy(printSettings = it.printSettings.copy(colorMode = mode)) }
    }

    fun updateOrientation(orientation: PageOrientation) {
        _uiState.update { it.copy(printSettings = it.printSettings.copy(orientation = orientation)) }
    }

    fun updateScale(scale: PrintScale) {
        _uiState.update { it.copy(printSettings = it.printSettings.copy(scale = scale)) }
    }

    fun updateDensity(density: PrintDensity) {
        _uiState.update { it.copy(printSettings = it.printSettings.copy(density = density)) }
    }

    fun updateDuplex(enabled: Boolean) {
        _uiState.update { it.copy(printSettings = it.printSettings.copy(duplex = enabled)) }
    }

    fun updateCollate(enabled: Boolean) {
        _uiState.update { it.copy(printSettings = it.printSettings.copy(collate = enabled)) }
    }

    fun updateReverseOrder(enabled: Boolean) {
        _uiState.update { it.copy(printSettings = it.printSettings.copy(reverseOrder = enabled)) }
    }

    fun startPrintJob() {
        val device = activeDevice ?: run {
            emitNotice("请先连接打印机")
            return
        }
        val doc = _uiState.value.selectedDocument ?: run {
            emitNotice("请先选择图片或文档")
            return
        }
        if (_uiState.value.isSubmittingJob) return

        val settings = _uiState.value.printSettings
        _uiState.update {
            it.copy(
                isSubmittingJob = true,
                activeJob = ActivePrintJob(
                    jobId = 0,
                    documentName = doc.displayName,
                    phase = PrintJobPhase.UPLOADING,
                    progress = 0.04f,
                    totalPages = doc.pageCount * settings.copies,
                    summary = "准备传输",
                ),
            )
        }

        scope.launch {
            val result = device.submitPrintJob(
                documentName = doc.displayName,
                mimeType = doc.mimeType,
                payload = doc.payloadBytes,
                settings = settings,
                onUploadProgress = { fraction ->
                    _uiState.update { state ->
                        val job = state.activeJob ?: return@update state
                        state.copy(activeJob = job.copy(phase = PrintJobPhase.UPLOADING, progress = fraction.coerceIn(0f, 0.98f)))
                    }
                },
            )
            result.onSuccess { job ->
                _uiState.update {
                    it.copy(
                        isSubmittingJob = false,
                        activeJob = job.copy(totalPages = doc.pageCount * settings.copies),
                    )
                }
                emitNotice("任务已发送")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSubmittingJob = false,
                        activeJob = ActivePrintJob(
                            jobId = 0,
                            documentName = doc.displayName,
                            phase = PrintJobPhase.FAILED,
                            progress = 0f,
                            summary = err.message ?: "失败",
                        ),
                    )
                }
                emitNotice(err.message ?: "发送失败")
            }
        }
    }

    fun cancelActivePrintJob() {
        val device = activeDevice ?: return
        val job = _uiState.value.activeJob ?: return
        if (job.jobId <= 0) {
            _uiState.update { it.copy(activeJob = job.copy(phase = PrintJobPhase.CANCELED, progress = 0f, summary = "已取消")) }
            return
        }
        scope.launch {
            device.cancelPrintJob(job.jobId)
                .onSuccess {
                    _uiState.update {
                        it.copy(activeJob = job.copy(phase = PrintJobPhase.CANCELED, progress = 0f, summary = "已取消"))
                    }
                    emitNotice("已取消当前任务")
                }
                .onFailure { err ->
                    emitNotice(err.message ?: "取消失败")
                }
        }
    }

    fun toggleQuietMode(enabled: Boolean) {
        val device = activeDevice ?: run {
            emitNotice("请先连接打印机")
            return
        }
        if (_uiState.value.isUpdatingQuietMode) return
        val previous = _uiState.value.quietMode
        _uiState.update { it.copy(quietMode = enabled, isUpdatingQuietMode = true) }
        scope.launch {
            device.setQuietMode(enabled)
                .onSuccess { confirmed ->
                    _uiState.update { it.copy(quietMode = confirmed, isUpdatingQuietMode = false) }
                    emitNotice(if (confirmed) "安静模式已开启" else "安静模式已关闭")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(quietMode = previous, isUpdatingQuietMode = false) }
                    emitNotice(err.message ?: "安静模式切换失败")
                }
        }
    }

    fun toggleLowHumidityMode(enabled: Boolean) {
        val device = activeDevice ?: run {
            emitNotice("请先连接打印机")
            return
        }
        if (_uiState.value.isUpdatingLowHumidity) return
        val previous = _uiState.value.lowHumidityMode
        _uiState.update { it.copy(lowHumidityMode = enabled, isUpdatingLowHumidity = true) }
        scope.launch {
            device.setLowHumidityMode(enabled)
                .onSuccess { confirmed ->
                    _uiState.update { it.copy(lowHumidityMode = confirmed, isUpdatingLowHumidity = false) }
                    emitNotice(if (confirmed) "低湿模式已开启" else "低湿模式已关闭")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(lowHumidityMode = previous, isUpdatingLowHumidity = false) }
                    emitNotice(err.message ?: "低湿模式切换失败")
                }
        }
    }

    fun triggerPrintHeadCleaning() {
        val device = activeDevice ?: run {
            emitNotice("请先连接打印机")
            return
        }
        if (_uiState.value.isCleaningHead) return
        _uiState.update { it.copy(isCleaningHead = true) }
        scope.launch {
            device.startPrintHeadCleaning()
                .onSuccess { msg ->
                    _uiState.update { it.copy(isCleaningHead = false) }
                    emitNotice(msg)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isCleaningHead = false) }
                    emitNotice(err.message ?: "清洗失败")
                }
        }
    }

    fun startCalibration() {
        val device = activeDevice ?: run {
            emitNotice("请先连接打印机")
            return
        }
        if (_uiState.value.isStartingCalibration) return
        _uiState.update { it.copy(isStartingCalibration = true) }
        scope.launch {
            device.startPrintHeadCalibration()
                .onSuccess { session ->
                    _uiState.update { it.copy(isStartingCalibration = false, calibrationSession = session) }
                    emitNotice(session.readableStatus)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isStartingCalibration = false) }
                    emitNotice(err.message ?: "校准启动失败")
                }
        }
    }

    fun refreshCalibrationState() {
        val device = activeDevice ?: return
        val session = _uiState.value.calibrationSession ?: return
        scope.launch {
            device.pollCalibrationStatus(session.sessionUrl)
                .onSuccess { updated ->
                    _uiState.update { it.copy(calibrationSession = updated) }
                }
                .onFailure { err ->
                    emitNotice(err.message ?: "无法刷新校准状态")
                }
        }
    }

    fun dismissCalibration() {
        _uiState.update { it.copy(calibrationSession = null) }
    }

    fun refreshConsumables() {
        val device = activeDevice ?: return
        if (_uiState.value.isRefreshingConsumables) return
        _uiState.update { it.copy(isRefreshingConsumables = true) }
        scope.launch {
            device.fetchConsumables()
                .onSuccess { items ->
                    _uiState.update { it.copy(consumables = items, isRefreshingConsumables = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isRefreshingConsumables = false) }
                    emitNotice(err.message ?: "耗材刷新失败")
                }
        }
    }

    fun refreshDeviceDetails() {
        val device = activeDevice ?: return
        scope.launch {
            device.probeDevice()
                .onSuccess { details ->
                    _uiState.update { state ->
                        state.copy(
                            deviceDetails = details,
                            quietMode = details.quietMode ?: state.quietMode,
                        )
                    }
                    emitNotice("已刷新设备信息")
                }
                .onFailure { err ->
                    emitNotice(err.message ?: "刷新失败")
                }
        }
    }

    fun loadWifiDirectInfo() {
        val device = activeDevice ?: run {
            emitNotice("请先连接打印机")
            return
        }
        _uiState.update { it.copy(isLoadingWifiDirect = true) }
        scope.launch {
            device.fetchWifiDirectInfo()
                .onSuccess { cfg ->
                    _uiState.update { it.copy(wifiDirectConfig = cfg, isLoadingWifiDirect = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoadingWifiDirect = false) }
                    emitNotice(err.message ?: "无法读取直连信息")
                }
        }
    }

    fun updateWifiDirectPassword(ssid: String, newPassword: String) {
        val device = activeDevice ?: run {
            emitNotice("请先连接打印机")
            return
        }
        val pass = newPassword.trim()
        if (pass.length !in 8..63 || !pass.all { it.isLetterOrDigit() }) {
            emitNotice("直连密码需为 8–63 位字母或数字")
            return
        }
        _uiState.update { it.copy(isUpdatingWifiPassword = true) }
        scope.launch {
            device.updateWifiDirectPassword(ssid.trim(), pass)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isUpdatingWifiPassword = false,
                            wifiDirectConfig = it.wifiDirectConfig.copy(ssid = ssid.trim(), passphrase = pass, enabled = true),
                        )
                    }
                    emitNotice("直连密码已更新")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isUpdatingWifiPassword = false) }
                    emitNotice(err.message ?: "密码修改失败")
                }
        }
    }

    fun clearProtocolLogs() {
        _uiState.update { it.copy(protocolLogs = emptyList()) }
    }

    private fun startPollingLoop(device: PrinterDevice, startOffline: Boolean = false) {
        pollingJob?.cancel()
        pollingJob = scope.launch {
            var offlineStreak = if (startOffline) 1 else 0
            while (isActive) {
                val intervalMs = when {
                    offlineStreak == 0 -> 4_500L
                    offlineStreak == 1 -> 10_000L
                    offlineStreak == 2 -> 20_000L
                    else -> 30_000L
                }
                delay(intervalMs)
                val status = device.fetchStatus().getOrNull()
                if (status != null) {
                    val isOffline = status.runState == PrinterRunState.OFFLINE
                    offlineStreak = if (isOffline) (offlineStreak + 1).coerceAtMost(4) else 0
                    _uiState.update { state ->
                        // Keep previous specific failure message if still offline
                        val merged = if (isOffline && state.status.runState == PrinterRunState.OFFLINE && state.status.stateMessage != "离线") {
                            status.copy(stateMessage = state.status.stateMessage)
                        } else {
                            status
                        }
                        state.copy(
                            status = merged,
                            quietMode = status.quietMode ?: state.quietMode,
                            lowHumidityMode = status.lowHumidityMode ?: state.lowHumidityMode,
                        )
                    }
                } else {
                    offlineStreak = (offlineStreak + 1).coerceAtMost(4)
                }
                if (offlineStreak > 0) continue

                val job = _uiState.value.activeJob
                if (job != null && job.jobId > 0 && job.phase in setOf(PrintJobPhase.PENDING, PrintJobPhase.PROCESSING, PrintJobPhase.PAUSED)) {
                    device.queryJobStatus(job.jobId).onSuccess { updated ->
                        _uiState.update { state ->
                            state.copy(
                                activeJob = updated.copy(
                                    documentName = job.documentName,
                                    totalPages = job.totalPages,
                                ),
                            )
                        }
                    }
                }
                val calibration = _uiState.value.calibrationSession
                if (calibration != null && !calibration.isFinished) {
                    device.pollCalibrationStatus(calibration.sessionUrl).onSuccess { updated ->
                        _uiState.update { it.copy(calibrationSession = updated) }
                    }
                }
            }
        }
    }

    private fun emitNotice(message: String) {
        _uiState.update { it.copy(lastNotice = message) }
        _snackbarEvents.tryEmit(message)
    }

    fun dispose() {
        stopDiscovery()
        connectJob?.cancel()
        pollingJob?.cancel()
        scope.cancel()
    }
}
