package io.rustlemaples.miprint.device

import io.rustlemaples.miprint.platform.currentTimeMillis
import io.rustlemaples.miprint.protocol.ipp.IppCodec
import io.rustlemaples.miprint.protocol.ledm.LedmCodec
import io.rustlemaples.miprint.protocol.model.ActivePrintJob
import io.rustlemaples.miprint.protocol.model.CalibrationSession
import io.rustlemaples.miprint.protocol.model.ConsumableItem
import io.rustlemaples.miprint.protocol.model.DeviceDetails
import io.rustlemaples.miprint.protocol.model.DiscoveredPrinter
import io.rustlemaples.miprint.protocol.model.LogDirection
import io.rustlemaples.miprint.protocol.model.PrintJobPhase
import io.rustlemaples.miprint.protocol.model.PrintJobSettings
import io.rustlemaples.miprint.protocol.model.PrinterRunState
import io.rustlemaples.miprint.protocol.model.PrinterStatusSnapshot
import io.rustlemaples.miprint.protocol.model.WifiDirectConfig
import io.rustlemaples.miprint.protocol.transport.HttpResponseData
import io.rustlemaples.miprint.protocol.transport.HttpTransport

/**
 * Primary device driver for IPP/2.0 + HP LEDM printers (hannto.printer.ginger,
 * hannto.printer.lambic, and generic IPP printers).
 *
 * Uses short timeouts for probe/status calls, caches LEDM availability per session
 * so non-LEDM or port-80-closed printers never stall every poll cycle, and logs
 * concrete failure reasons (timeout / connection refused / HTTP status) to ProtocolLogger.
 */
class IppLedmPrinterDevice(
    override val info: DiscoveredPrinter,
    private val http: HttpTransport,
    private val logger: ProtocolLogger,
) : PrinterDevice {
    private var nextRequestId = 1

    /**
     * Session cache: null = unknown, true = reachable, false = timed out / refused / 404.
     * Reset on explicit probeDevice() so users can retry after waking the printer.
     */
    @Volatile
    private var ledmAvailable: Boolean? = null

    private var cachedIppAttrs: IppCodec.IppResponse? = null

    private fun nextId(): Int = nextRequestId++

    private fun ledmHttpUrl(path: String): String = info.ledmHttpUrl(path)
    private fun ledmHttpsUrl(path: String): String = info.ledmHttpsUrl(path)

    override suspend fun probeDevice(): Result<DeviceDetails> {
        ledmAvailable = null
        cachedIppAttrs = null

        val ippResult = queryIppPrinterAttributes(
            connectTimeoutMs = PROBE_CONNECT_TIMEOUT_MS,
            readTimeoutMs = PROBE_READ_TIMEOUT_MS,
        )
        val ippAttrs = ippResult.getOrNull()
        cachedIppAttrs = ippAttrs

        val ledmConfig = getLedm(LedmCodec.PATH_PRODUCT_CONFIG)
            ?.takeIf { it.isSuccessful }
            ?.let { LedmCodec.parseProductConfigDyn(it.bodyAsUtf8()) }

        if (ippAttrs == null && ledmConfig == null) {
            val reason = ippResult.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                ?: "设备暂未响应 IPP 或 LEDM 探测"
            logger.log(
                channel = "PROBE",
                direction = LogDirection.WARN,
                summary = "探测失败: $reason",
                detail = "ipp=${info.ippHttpUrl}, ledm=${ledmHttpUrl(LedmCodec.PATH_PRODUCT_CONFIG)}",
            )
            return Result.failure(IllegalStateException(reason))
        }

        val supportedQualities = ippAttrs?.let { IppCodec.parseSupportedQualities(it) }
            .orEmpty()
            .ifEmpty { info.model.supportedQualities }

        val details = DeviceDetails(
            modelName = ledmConfig?.makeAndModel?.ifBlank { null }
                ?: ippAttrs?.firstString("printer-make-and-model")
                ?: info.model.displayName,
            firmwareVersion = ledmConfig?.fwVersion?.ifBlank { null }
                ?: ippAttrs?.firstString("printer-firmware-string-version").orEmpty(),
            serialNumber = ledmConfig?.serialNumber.orEmpty(),
            productNumber = ledmConfig?.productNumber.orEmpty(),
            ipAddress = info.host,
            quietMode = ledmConfig?.quietPrintMode,
            supportedFormats = ippAttrs?.allStrings("document-format-supported").orEmpty(),
            supportedQualities = supportedQualities,
            adminUrl = ippAttrs?.firstString("printer-more-info").orEmpty()
                .ifBlank { "http://${info.urlHost}/" },
        )
        logger.log(
            channel = "PROBE",
            direction = LogDirection.INFO,
            summary = "已读取设备信息",
            detail = "model=${details.modelName}, fw=${details.firmwareVersion}, quiet=${details.quietMode}, ledm=$ledmAvailable, formats=${details.supportedFormats}",
        )
        return Result.success(details)
    }

    override suspend fun fetchStatus(): Result<PrinterStatusSnapshot> {
        val now = currentTimeMillis()
        val ledmStatus = if (ledmAvailable != false) {
            getLedm(LedmCodec.PATH_PRODUCT_STATUS)
                ?.takeIf { it.isSuccessful }
                ?.let { LedmCodec.parseProductStatusDyn(it.bodyAsUtf8(), now) }
        } else {
            null
        }

        val ippResp = queryIppPrinterAttributes(
            connectTimeoutMs = STATUS_CONNECT_TIMEOUT_MS,
            readTimeoutMs = STATUS_READ_TIMEOUT_MS,
        ).getOrNull()
        if (ippResp != null) {
            cachedIppAttrs = ippResp
        }
        val ippState = ippResp?.firstInt("printer-state")
        val ippReasons = ippResp?.allStrings("printer-state-reasons").orEmpty()

        if (ledmStatus == null && ippResp == null) {
            return Result.success(
                PrinterStatusSnapshot(
                    runState = PrinterRunState.OFFLINE,
                    stateMessage = "离线",
                    timestampMs = now,
                ),
            )
        }

        val snapshot = if (ledmStatus != null) {
            val mergedState = if (ledmStatus.runState == PrinterRunState.IDLE && ippState != null) {
                IppCodec.mapPrinterState(ippState, ippReasons)
            } else {
                ledmStatus.runState
            }
            ledmStatus.copy(
                runState = mergedState,
                stateMessage = if (ledmStatus.alerts.isNotEmpty()) ledmStatus.stateMessage else mergedState.label,
                timestampMs = now,
            )
        } else {
            val state = IppCodec.mapPrinterState(ippState, ippReasons)
            PrinterStatusSnapshot(
                runState = state,
                stateMessage = state.label,
                rawStateToken = "ipp:$ippState ${ippReasons.joinToString(",")}",
                timestampMs = now,
            )
        }
        return Result.success(snapshot)
    }

    override suspend fun fetchConsumables(): Result<List<ConsumableItem>> {
        // Primary: verified LEDM ConsumableConfigDyn.xml (skipped if LEDM already failed)
        if (ledmAvailable != false) {
            val ledmResp = getLedm(LedmCodec.PATH_CONSUMABLE_CONFIG)
            if (ledmResp != null && ledmResp.isSuccessful) {
                val parsed = LedmCodec.parseConsumableConfigDyn(ledmResp.bodyAsUtf8())
                if (parsed.isNotEmpty()) {
                    logger.log(
                        channel = "LEDM",
                        direction = LogDirection.IN,
                        summary = "读取耗材 ${parsed.size} 项",
                        detail = parsed.joinToString("; ") { "${it.label}=${it.levelPercent ?: -1}% (${it.stateLabel})" },
                    )
                    return Result.success(parsed)
                }
            }
        }

        // Fallback: RFC 8011 IPP marker-* attributes (reuse recent probe response if available)
        val ippAttrs = cachedIppAttrs
            ?: queryIppPrinterAttributes(
                connectTimeoutMs = STATUS_CONNECT_TIMEOUT_MS,
                readTimeoutMs = STATUS_READ_TIMEOUT_MS,
            ).getOrNull()
            ?: return Result.failure(IllegalStateException("无法获取耗材信息"))
        val names = ippAttrs.allStrings("marker-names")
        val levels = ippAttrs.allInts("marker-levels")
        val colors = ippAttrs.allStrings("marker-colors")
        val count = maxOf(names.size, levels.size)
        if (count == 0) {
            return Result.success(emptyList())
        }
        val items = (0 until count).map { idx ->
            val name = names.getOrNull(idx).orEmpty().ifBlank { "耗材 ${idx + 1}" }
            val rawLevel = levels.getOrNull(idx)
            val level = rawLevel?.takeIf { it in 0..100 }
            val colorRaw = colors.getOrNull(idx).orEmpty()
            val isEmpty = level == 0
            val isLow = level != null && level in 1..15
            ConsumableItem(
                id = "ipp_marker_$idx",
                label = name,
                colorKey = mapMarkerColorKey(name, colorRaw),
                levelPercent = level,
                stateLabel = when {
                    isEmpty -> "已耗尽，建议更换"
                    isLow -> "余量偏低，建议补充"
                    level != null -> "余量充足"
                    else -> "未知余量"
                },
                isLow = isLow,
                isEmpty = isEmpty,
            )
        }
        logger.log(
            channel = "IPP",
            direction = LogDirection.IN,
            summary = "通过 IPP 读取耗材 ${items.size} 项",
            detail = items.joinToString("; ") { "${it.label}=${it.levelPercent ?: -1}%" },
        )
        return Result.success(items)
    }

    override suspend fun fetchQuietMode(): Result<Boolean?> {
        if (ledmAvailable == false) {
            return Result.success(null)
        }
        val resp = http.request(
            method = "GET",
            url = ledmHttpUrl(LedmCodec.PATH_PRODUCT_CONFIG),
            connectTimeoutMs = LEDM_CONNECT_TIMEOUT_MS,
            readTimeoutMs = LEDM_READ_TIMEOUT_MS,
        ).getOrElse { return Result.failure(it) }
        if (!resp.isSuccessful) {
            if (resp.code == 404 || resp.code == 405) ledmAvailable = false
            return Result.success(null)
        }
        ledmAvailable = true
        val cfg = LedmCodec.parseProductConfigDyn(resp.bodyAsUtf8())
        return Result.success(cfg.quietPrintMode)
    }

    override suspend fun setQuietMode(enabled: Boolean): Result<Boolean> {
        val payload = LedmCodec.buildQuietModeXml(enabled)
        logger.log(
            channel = "LEDM",
            direction = LogDirection.OUT,
            summary = "PUT QuietPrintMode=${if (enabled) "enabled" else "disabled"}",
            detail = "${ledmHttpUrl(LedmCodec.PATH_PRODUCT_CONFIG)}\n$payload",
        )
        val resp = http.request(
            method = "PUT",
            url = ledmHttpUrl(LedmCodec.PATH_PRODUCT_CONFIG),
            contentType = "text/xml; charset=utf-8",
            body = payload.encodeToByteArray(),
            connectTimeoutMs = LEDM_CONNECT_TIMEOUT_MS,
            readTimeoutMs = LEDM_READ_TIMEOUT_MS * 2,
        ).getOrElse { error ->
            logger.log("LEDM", LogDirection.WARN, "安静模式设置失败", error.message.orEmpty())
            return Result.failure(error)
        }
        if (!resp.isSuccessful) {
            val err = IllegalStateException("设备拒绝安静模式修改 (HTTP ${resp.code})")
            logger.log("LEDM", LogDirection.WARN, "安静模式 HTTP ${resp.code}", resp.bodyAsUtf8().take(400))
            return Result.failure(err)
        }
        ledmAvailable = true
        // Read back actual device state to stay truthful.
        val confirmed = fetchQuietMode().getOrNull() ?: enabled
        logger.log("LEDM", LogDirection.IN, "安静模式已同步: $confirmed", "HTTP ${resp.code}")
        return Result.success(confirmed)
    }

    override suspend fun setLowHumidityMode(enabled: Boolean): Result<Boolean> =
        Result.failure(UnsupportedOperationException("当前 IPP/LEDM 机型不支持低湿防卷纸模式"))

    override suspend fun validatePrintSettings(settings: PrintJobSettings, mimeType: String): Result<Unit> {
        val body = IppCodec.buildValidateJob(
            printerUri = info.ippUri,
            mimeType = mimeType,
            settings = settings,
            requestId = nextId(),
        )
        logger.log(
            channel = "IPP",
            direction = LogDirection.OUT,
            summary = "Validate-Job quality=${settings.quality.ippValue} (${settings.quality.label})",
            detail = "media=${settings.paperSize.ippMedia}, color=${settings.colorMode.ippValue}, copies=${settings.copies}, mime=$mimeType",
        )
        val resp = postIpp(body, connectTimeoutMs = STATUS_CONNECT_TIMEOUT_MS, readTimeoutMs = STATUS_READ_TIMEOUT_MS)
            .getOrElse { return Result.failure(it) }
        return if (resp.isSuccess) {
            logger.log("IPP", LogDirection.IN, "Validate-Job ${resp.statusLabel()}", resp.attributes.toString().take(400))
            Result.success(Unit)
        } else {
            val msg = "设备不支持当前参数 (${resp.statusLabel()})"
            logger.log("IPP", LogDirection.WARN, msg, resp.attributes.toString().take(400))
            Result.failure(IllegalStateException(msg))
        }
    }

    override suspend fun submitPrintJob(
        documentName: String,
        mimeType: String,
        payload: ByteArray,
        settings: PrintJobSettings,
        onUploadProgress: (Float) -> Unit,
    ): Result<ActivePrintJob> {
        onUploadProgress(0.05f)
        val createBody = IppCodec.buildCreateJob(
            printerUri = info.ippUri,
            jobName = documentName,
            settings = settings,
            requestId = nextId(),
        )
        logger.log(
            channel = "IPP",
            direction = LogDirection.OUT,
            summary = "Create-Job $documentName",
            detail = "quality=${settings.quality.ippValue}, color=${settings.colorMode.ippValue}, media=${settings.paperSize.ippMedia}, copies=${settings.copies}",
        )
        val createResult = postIpp(
            createBody,
            connectTimeoutMs = PROBE_CONNECT_TIMEOUT_MS,
            readTimeoutMs = 10_000,
        )
        val createError = createResult.exceptionOrNull()
        if (createError != null && isHardNetworkFailure(createError)) {
            logger.log("IPP", LogDirection.WARN, "Create-Job 网络不可达，中止重试", createError.message.orEmpty())
            return Result.failure(createError)
        }

        val createResp = createResult.getOrNull()
        val createdJobId = createResp?.takeIf { it.isSuccess }?.firstInt("job-id")

        if (createdJobId != null) {
            logger.log("IPP", LogDirection.IN, "Create-Job成功 job-id=$createdJobId", createResp.statusLabel())
            onUploadProgress(0.20f)
            val sendBody = IppCodec.buildSendDocument(
                printerUri = info.ippUri,
                jobId = createdJobId,
                documentName = documentName,
                mimeType = mimeType,
                documentBytes = payload,
                requestId = nextId(),
            )
            val sendResp = postIpp(
                sendBody,
                connectTimeoutMs = PROBE_CONNECT_TIMEOUT_MS,
                readTimeoutMs = UPLOAD_READ_TIMEOUT_MS,
            ) { fraction ->
                onUploadProgress(0.20f + 0.75f * fraction)
            }.getOrElse { return Result.failure(it) }
            if (!sendResp.isSuccess) {
                return Result.failure(IllegalStateException("发送文档失败 (${sendResp.statusLabel()})"))
            }
            onUploadProgress(1f)
            logger.log("IPP", LogDirection.IN, "Send-Document完成 job-id=$createdJobId", sendResp.statusLabel())
            return Result.success(
                ActivePrintJob(
                    jobId = createdJobId,
                    documentName = documentName,
                    phase = PrintJobPhase.PROCESSING,
                    progress = 0.35f,
                    summary = "已提交至打印机",
                ),
            )
        }

        // Fallback: single-request Print-Job when server rejects Create-Job (e.g. operation not supported)
        logger.log("IPP", LogDirection.INFO, "回退至 Print-Job 单包发送", createResp?.statusLabel() ?: createError?.message.orEmpty())
        val printJobBody = IppCodec.buildPrintJob(
            printerUri = info.ippUri,
            jobName = documentName,
            mimeType = mimeType,
            documentBytes = payload,
            settings = settings,
            requestId = nextId(),
        )
        val printResp = postIpp(
            printJobBody,
            connectTimeoutMs = PROBE_CONNECT_TIMEOUT_MS,
            readTimeoutMs = UPLOAD_READ_TIMEOUT_MS,
        ) { fraction ->
            onUploadProgress(0.05f + 0.90f * fraction)
        }.getOrElse { return Result.failure(it) }
        if (!printResp.isSuccess) {
            return Result.failure(IllegalStateException("打印任务被拒绝 (${printResp.statusLabel()})"))
        }
        val jobId = printResp.firstInt("job-id") ?: 0
        onUploadProgress(1f)
        logger.log("IPP", LogDirection.IN, "Print-Job成功 job-id=$jobId", printResp.statusLabel())
        return Result.success(
            ActivePrintJob(
                jobId = jobId,
                documentName = documentName,
                phase = PrintJobPhase.PROCESSING,
                progress = 0.35f,
                summary = "已提交至打印机",
            ),
        )
    }

    override suspend fun queryJobStatus(jobId: Int): Result<ActivePrintJob> {
        if (jobId <= 0) {
            return Result.failure(IllegalArgumentException("无效的任务编号"))
        }
        val body = IppCodec.buildGetJobAttributes(info.ippUri, jobId, nextId())
        val resp = postIpp(body, connectTimeoutMs = STATUS_CONNECT_TIMEOUT_MS, readTimeoutMs = STATUS_READ_TIMEOUT_MS)
            .getOrElse { return Result.failure(it) }
        if (!resp.isSuccess) {
            return Result.failure(IllegalStateException("查询任务状态失败 (${resp.statusLabel()})"))
        }
        val stateCode = resp.firstInt("job-state")
        val completed = resp.firstInt("job-impressions-completed") ?: resp.firstInt("job-media-sheets-completed") ?: 0
        val phase = when (stateCode) {
            3, 4 -> PrintJobPhase.PENDING
            5 -> PrintJobPhase.PROCESSING
            6 -> PrintJobPhase.PAUSED
            7 -> PrintJobPhase.CANCELED
            8 -> PrintJobPhase.FAILED
            9 -> PrintJobPhase.COMPLETED
            else -> PrintJobPhase.PROCESSING
        }
        val progress = when (phase) {
            PrintJobPhase.PENDING -> 0.2f
            PrintJobPhase.PROCESSING -> (0.45f + (completed * 0.1f)).coerceAtMost(0.92f)
            PrintJobPhase.PAUSED -> 0.5f
            PrintJobPhase.COMPLETED -> 1f
            PrintJobPhase.CANCELED, PrintJobPhase.FAILED -> 0f
            PrintJobPhase.UPLOADING -> 0.1f
        }
        return Result.success(
            ActivePrintJob(
                jobId = jobId,
                documentName = "",
                phase = phase,
                progress = progress,
                completedPages = completed,
                summary = phase.label,
            ),
        )
    }

    override suspend fun cancelPrintJob(jobId: Int): Result<Unit> {
        val body = IppCodec.buildCancelJob(info.ippUri, jobId, nextId())
        logger.log("IPP", LogDirection.OUT, "Cancel-Job job-id=$jobId", info.ippUri)
        val resp = postIpp(body, connectTimeoutMs = STATUS_CONNECT_TIMEOUT_MS, readTimeoutMs = STATUS_READ_TIMEOUT_MS)
            .getOrElse { return Result.failure(it) }
        return if (resp.isSuccess) {
            logger.log("IPP", LogDirection.IN, "Cancel-Job完成 job-id=$jobId", resp.statusLabel())
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("取消任务失败 (${resp.statusLabel()})"))
        }
    }

    override suspend fun startPrintHeadCleaning(): Result<String> {
        val xml = LedmCodec.buildCleanPrintHeadXml()
        val url = ledmHttpUrl(LedmCodec.PATH_INTERNAL_PRINT)
        logger.log("LEDM", LogDirection.OUT, "POST 喷头清洗", "$url\n$xml")
        val resp = http.request(
            method = "POST",
            url = url,
            contentType = "text/xml; charset=utf-8",
            body = xml.encodeToByteArray(),
            connectTimeoutMs = PROBE_CONNECT_TIMEOUT_MS,
            readTimeoutMs = 10_000,
        ).getOrElse { return Result.failure(it) }
        if (!resp.isSuccessful) {
            return Result.failure(IllegalStateException("清洗指令未被接受 (HTTP ${resp.code})"))
        }
        logger.log("LEDM", LogDirection.IN, "喷头清洗已启动", "HTTP ${resp.code}")
        return Result.success("已发送喷头清洗指令，请等待打印机执行")
    }

    override suspend fun startPrintHeadCalibration(): Result<CalibrationSession> {
        val xml = LedmCodec.buildStartCalibrationXml()
        val url = ledmHttpUrl(LedmCodec.PATH_CALIBRATION_SESSION)
        logger.log("LEDM", LogDirection.OUT, "POST 启动喷头校准", "$url\n$xml")
        val resp = http.request(
            method = "POST",
            url = url,
            contentType = "text/xml; charset=utf-8",
            body = xml.encodeToByteArray(),
            connectTimeoutMs = PROBE_CONNECT_TIMEOUT_MS,
            readTimeoutMs = 10_000,
        ).getOrElse { return Result.failure(it) }
        if (!resp.isSuccessful) {
            return Result.failure(IllegalStateException("校准会话创建失败 (HTTP ${resp.code})"))
        }
        val locationHeader = resp.header("Location").orEmpty()
        val sessionUrl = when {
            locationHeader.startsWith("http://") || locationHeader.startsWith("https://") -> locationHeader
            locationHeader.startsWith("/") -> ledmHttpUrl(locationHeader)
            else -> url
        }
        val parsed = LedmCodec.parseCalibrationStatus(resp.bodyAsUtf8(), sessionUrl)
        logger.log("LEDM", LogDirection.IN, "校准会话已创建", "Location=$sessionUrl state=${parsed.calibrationState}")
        return Result.success(parsed)
    }

    override suspend fun pollCalibrationStatus(sessionUrl: String): Result<CalibrationSession> {
        val resp = http.request(
            method = "GET",
            url = sessionUrl,
            connectTimeoutMs = LEDM_CONNECT_TIMEOUT_MS,
            readTimeoutMs = LEDM_READ_TIMEOUT_MS,
        ).getOrElse { return Result.failure(it) }
        if (!resp.isSuccessful) {
            return Result.failure(IllegalStateException("无法获取校准进度 (HTTP ${resp.code})"))
        }
        val parsed = LedmCodec.parseCalibrationStatus(resp.bodyAsUtf8(), sessionUrl)
        logger.log("LEDM", LogDirection.IN, "校准进度: ${parsed.readableStatus}", "${parsed.jobState}/${parsed.calibrationState}")
        return Result.success(parsed)
    }

    override suspend fun fetchWifiDirectInfo(): Result<WifiDirectConfig> {
        val netAppsResp = http.request(
            method = "GET",
            url = ledmHttpUrl(LedmCodec.PATH_NET_APPS),
            connectTimeoutMs = LEDM_CONNECT_TIMEOUT_MS,
            readTimeoutMs = LEDM_READ_TIMEOUT_MS,
        ).getOrNull()
        val profileResp = http.request(
            method = "GET",
            url = ledmHttpsUrl(LedmCodec.PATH_WIFI_DIRECT_PROFILE),
            connectTimeoutMs = LEDM_CONNECT_TIMEOUT_MS,
            readTimeoutMs = LEDM_READ_TIMEOUT_MS,
        ).getOrNull()
        val combinedXml = buildString {
            netAppsResp?.takeIf { it.isSuccessful }?.let { append(it.bodyAsUtf8()) }
            profileResp?.takeIf { it.isSuccessful }?.let { append(it.bodyAsUtf8()) }
        }
        if (combinedXml.isBlank()) {
            return Result.failure(IllegalStateException("无法读取直连信息，请确认设备支持 LEDM"))
        }
        val config = LedmCodec.parseWifiDirectProfile(combinedXml)
        logger.log("LEDM", LogDirection.IN, "已读取 Wi-Fi Direct 配置", "ssid=${config.ssid}, enabled=${config.enabled}")
        return Result.success(config)
    }

    override suspend fun updateWifiDirectPassword(ssid: String, newPassword: String): Result<Unit> {
        val step1 = http.request(
            method = "PUT",
            url = ledmHttpsUrl(LedmCodec.PATH_NET_APPS),
            contentType = "text/xml; charset=utf-8",
            body = LedmCodec.buildEnableDirectPrintXml().encodeToByteArray(),
            connectTimeoutMs = PROBE_CONNECT_TIMEOUT_MS,
            readTimeoutMs = 10_000,
        ).getOrElse { return Result.failure(it) }
        if (!step1.isSuccessful) {
            return Result.failure(IllegalStateException("启用直连打印失败 (HTTP ${step1.code})"))
        }

        val step2 = http.request(
            method = "PUT",
            url = ledmHttpsUrl(LedmCodec.PATH_NET_APPS_SECURE),
            contentType = "text/xml; charset=utf-8",
            body = LedmCodec.buildNetAppsSecureXml().encodeToByteArray(),
            connectTimeoutMs = PROBE_CONNECT_TIMEOUT_MS,
            readTimeoutMs = 10_000,
        ).getOrElse { return Result.failure(it) }
        if (!step2.isSuccessful) {
            return Result.failure(IllegalStateException("配置直连安全策略失败 (HTTP ${step2.code})"))
        }

        val step3 = http.request(
            method = "PUT",
            url = ledmHttpsUrl(LedmCodec.PATH_WIFI_DIRECT_PROFILE),
            contentType = "text/xml; charset=utf-8",
            body = LedmCodec.buildWifiDirectProfileXml(ssid, newPassword).encodeToByteArray(),
            connectTimeoutMs = PROBE_CONNECT_TIMEOUT_MS,
            readTimeoutMs = 10_000,
        ).getOrElse { return Result.failure(it) }
        if (!step3.isSuccessful) {
            return Result.failure(IllegalStateException("更新直连密码失败 (HTTP ${step3.code})"))
        }
        logger.log("LEDM", LogDirection.OUT, "已更新 Wi-Fi Direct 密码", "ssid=$ssid")
        return Result.success(Unit)
    }

    private suspend fun getLedm(path: String): HttpResponseData? {
        val url = ledmHttpUrl(path)
        val result = http.request(
            method = "GET",
            url = url,
            connectTimeoutMs = LEDM_CONNECT_TIMEOUT_MS,
            readTimeoutMs = LEDM_READ_TIMEOUT_MS,
        )
        val resp = result.getOrNull()
        if (resp != null) {
            if (resp.isSuccessful) {
                ledmAvailable = true
            } else if (resp.code == 404 || resp.code == 405) {
                ledmAvailable = false
                logger.log("LEDM", LogDirection.INFO, "设备未提供 $path (HTTP ${resp.code})，本会话将跳过 LEDM 轮询", url)
            }
            return resp
        }
        val err = result.exceptionOrNull()
        ledmAvailable = false
        logger.log(
            channel = "LEDM",
            direction = LogDirection.INFO,
            summary = "LEDM 不可用，已切换纯 IPP 轮询",
            detail = "$url -> ${err?.message.orEmpty()}",
        )
        return null
    }

    private suspend fun queryIppPrinterAttributes(
        connectTimeoutMs: Int = STATUS_CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = STATUS_READ_TIMEOUT_MS,
    ): Result<IppCodec.IppResponse> {
        val body = IppCodec.buildGetPrinterAttributes(info.ippUri, nextId())
        return postIpp(body, connectTimeoutMs = connectTimeoutMs, readTimeoutMs = readTimeoutMs)
    }

    private suspend fun postIpp(
        body: ByteArray,
        connectTimeoutMs: Int = PROBE_CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = 10_000,
        onUploadProgress: ((Float) -> Unit)? = null,
    ): Result<IppCodec.IppResponse> {
        val resp = http.request(
            method = "POST",
            url = info.ippHttpUrl,
            contentType = "application/ipp",
            body = body,
            connectTimeoutMs = connectTimeoutMs,
            readTimeoutMs = readTimeoutMs,
            onUploadProgress = onUploadProgress,
        ).getOrElse { err ->
            logger.log(
                channel = "IPP",
                direction = LogDirection.WARN,
                summary = err.message?.takeIf { it.isNotBlank() } ?: "IPP 请求失败",
                detail = info.ippHttpUrl,
            )
            return Result.failure(err)
        }
        if (!resp.isSuccessful) {
            val msg = "IPP 请求返回 HTTP ${resp.code}"
            logger.log("IPP", LogDirection.WARN, msg, info.ippHttpUrl)
            return Result.failure(IllegalStateException(msg))
        }
        return IppCodec.parseResponse(resp.body)
    }

    private fun isHardNetworkFailure(error: Throwable): Boolean {
        val msg = error.message.orEmpty()
        return "超时" in msg ||
            "拒绝连接" in msg ||
            "无法路由" in msg ||
            "无法解析" in msg ||
            "timeout" in msg.lowercase() ||
            "refused" in msg.lowercase()
    }

    private fun mapMarkerColorKey(name: String, hexColor: String): String {
        val n = name.lowercase()
        val h = hexColor.lowercase()
        return when {
            "cyan" in n && "magenta" in n -> "cyanmagentayellow"
            "black" in n || "k" == n || "#000000" in h -> "black"
            "cyan" in n || "#00ffff" in h -> "cyan"
            "magenta" in n || "#ff00ff" in h -> "magenta"
            "yellow" in n || "#ffff00" in h -> "yellow"
            "drum" in n || "opc" in n -> "opc"
            else -> "black"
        }
    }

    companion object {
        const val PROBE_CONNECT_TIMEOUT_MS = 3_000
        const val PROBE_READ_TIMEOUT_MS = 6_000
        const val STATUS_CONNECT_TIMEOUT_MS = 2_500
        const val STATUS_READ_TIMEOUT_MS = 5_000
        const val LEDM_CONNECT_TIMEOUT_MS = 2_000
        const val LEDM_READ_TIMEOUT_MS = 3_500
        const val UPLOAD_READ_TIMEOUT_MS = 45_000
    }
}
