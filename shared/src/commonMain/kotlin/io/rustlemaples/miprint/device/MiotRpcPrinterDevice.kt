package io.rustlemaples.miprint.device

import io.rustlemaples.miprint.platform.currentTimeMillis
import io.rustlemaples.miprint.protocol.miot.HanntoRpcCodec
import io.rustlemaples.miprint.protocol.model.ActivePrintJob
import io.rustlemaples.miprint.protocol.model.CalibrationSession
import io.rustlemaples.miprint.protocol.model.ConsumableItem
import io.rustlemaples.miprint.protocol.model.DeviceDetails
import io.rustlemaples.miprint.protocol.model.DiscoveredPrinter
import io.rustlemaples.miprint.protocol.model.LogDirection
import io.rustlemaples.miprint.protocol.model.PrintJobSettings
import io.rustlemaples.miprint.protocol.model.PrinterStatusSnapshot
import io.rustlemaples.miprint.protocol.model.WifiDirectConfig
import io.rustlemaples.miprint.protocol.transport.HttpTransport

/**
 * Device driver for MIoT/HIoT-family Xiaomi printers (hannto.printer.rmy, hannto.printer.lager).
 * Uses real IPP/2.0 for local print job submission/cancellation and Hannto JSON-RPC payloads
 * verified from HiotMethodApi / MethodSpecApi for extended maintenance & laser controls.
 */
class MiotRpcPrinterDevice(
    override val info: DiscoveredPrinter,
    private val http: HttpTransport,
    private val logger: ProtocolLogger,
) : PrinterDevice {
    private val ippFallback = IppLedmPrinterDevice(info, http, logger)
    private var requestSeq = 1

    private fun localRpcUrl(): String = "http://${info.host}:8080/rpc"

    override suspend fun probeDevice(): Result<DeviceDetails> =
        ippFallback.probeDevice()

    override suspend fun fetchStatus(): Result<PrinterStatusSnapshot> {
        val rpc = postRpc(HanntoRpcCodec.buildGetPropsRequest(requestId = requestSeq++)).getOrNull()
        if (rpc != null) {
            val parsed = HanntoRpcCodec.parseStatusFromProps(rpc, currentTimeMillis()).getOrNull()
            if (parsed != null) return Result.success(parsed)
        }
        return ippFallback.fetchStatus()
    }

    override suspend fun fetchConsumables(): Result<List<ConsumableItem>> {
        val rpc = postRpc(HanntoRpcCodec.buildGetPropsRequest(requestId = requestSeq++)).getOrNull()
        if (rpc != null) {
            val parsed = HanntoRpcCodec.parseConsumablesFromProps(rpc).getOrNull()
            if (!parsed.isNullOrEmpty()) return Result.success(parsed)
        }
        return ippFallback.fetchConsumables()
    }

    override suspend fun fetchQuietMode(): Result<Boolean?> =
        fetchStatus().map { it.quietMode }

    override suspend fun setQuietMode(enabled: Boolean): Result<Boolean> =
        Result.failure(UnsupportedOperationException("该 MIoT 机型未开放本地 QuietPrintMode 接口"))

    override suspend fun setLowHumidityMode(enabled: Boolean): Result<Boolean> {
        val payload = HanntoRpcCodec.buildSetLowHumidityModeRequest(enabled, requestSeq++)
        logger.log("MIoT-RPC", LogDirection.OUT, "set_prop low-humidity-mode=$enabled", payload)
        return postRpc(payload).map { enabled }
    }

    override suspend fun validatePrintSettings(settings: PrintJobSettings, mimeType: String): Result<Unit> =
        ippFallback.validatePrintSettings(settings, mimeType)

    override suspend fun submitPrintJob(
        documentName: String,
        mimeType: String,
        payload: ByteArray,
        settings: PrintJobSettings,
        onUploadProgress: (Float) -> Unit,
    ): Result<ActivePrintJob> =
        ippFallback.submitPrintJob(documentName, mimeType, payload, settings, onUploadProgress)

    override suspend fun queryJobStatus(jobId: Int): Result<ActivePrintJob> =
        ippFallback.queryJobStatus(jobId)

    override suspend fun cancelPrintJob(jobId: Int): Result<Unit> =
        ippFallback.cancelPrintJob(jobId)

    override suspend fun startPrintHeadCleaning(): Result<String> {
        val payload = HanntoRpcCodec.buildStartMaintenanceRequest(requestId = requestSeq++)
        logger.log("MIoT-RPC", LogDirection.OUT, "start_maintenance", payload)
        return postRpc(payload).map { "已发送维护指令" }
    }

    override suspend fun startPrintHeadCalibration(): Result<CalibrationSession> {
        val payload = HanntoRpcCodec.buildStartAlignmentRequest(requestId = requestSeq++)
        logger.log("MIoT-RPC", LogDirection.OUT, "start_alignment", payload)
        postRpc(payload).getOrElse { return Result.failure(it) }
        return Result.success(
            CalibrationSession(
                sessionUrl = localRpcUrl(),
                jobState = "Processing",
                calibrationState = "Printing",
                readableStatus = "校准指令已发送",
                progress = 0.25f,
                isFinished = false,
                isError = false,
            ),
        )
    }

    override suspend fun pollCalibrationStatus(sessionUrl: String): Result<CalibrationSession> =
        Result.failure(UnsupportedOperationException("请在米家或设备面板查看校准进度"))

    override suspend fun fetchWifiDirectInfo(): Result<WifiDirectConfig> =
        Result.failure(UnsupportedOperationException("该 MIoT 机型不支持直连密码查询"))

    override suspend fun updateWifiDirectPassword(ssid: String, newPassword: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("该 MIoT 机型不支持直连密码修改"))

    private suspend fun postRpc(jsonBody: String): Result<String> {
        val resp = http.request(
            method = "POST",
            url = localRpcUrl(),
            contentType = "application/json; charset=utf-8",
            body = jsonBody.encodeToByteArray(),
            connectTimeoutMs = 3_000,
            readTimeoutMs = 8_000,
        ).getOrElse {
            return Result.failure(IllegalStateException("本地 MIoT RPC 不可达（云端型号需官方账号授权）"))
        }
        return if (resp.isSuccessful) {
            Result.success(resp.bodyAsUtf8())
        } else {
            Result.failure(IllegalStateException("RPC 返回 HTTP ${resp.code}"))
        }
    }
}
