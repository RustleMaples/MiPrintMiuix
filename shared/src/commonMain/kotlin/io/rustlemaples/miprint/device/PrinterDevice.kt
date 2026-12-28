package io.rustlemaples.miprint.device

import io.rustlemaples.miprint.protocol.model.ActivePrintJob
import io.rustlemaples.miprint.protocol.model.CalibrationSession
import io.rustlemaples.miprint.protocol.model.ConsumableItem
import io.rustlemaples.miprint.protocol.model.DeviceDetails
import io.rustlemaples.miprint.protocol.model.DiscoveredPrinter
import io.rustlemaples.miprint.protocol.model.LogDirection
import io.rustlemaples.miprint.protocol.model.PrintJobSettings
import io.rustlemaples.miprint.protocol.model.PrinterStatusSnapshot
import io.rustlemaples.miprint.protocol.model.WifiDirectConfig

fun interface ProtocolLogger {
    fun log(channel: String, direction: LogDirection, summary: String, detail: String)
}

interface PrinterDevice {
    val info: DiscoveredPrinter

    suspend fun probeDevice(): Result<DeviceDetails>
    suspend fun fetchStatus(): Result<PrinterStatusSnapshot>
    suspend fun fetchConsumables(): Result<List<ConsumableItem>>
    suspend fun fetchQuietMode(): Result<Boolean?>
    suspend fun setQuietMode(enabled: Boolean): Result<Boolean>
    suspend fun setLowHumidityMode(enabled: Boolean): Result<Boolean>
    suspend fun validatePrintSettings(settings: PrintJobSettings, mimeType: String): Result<Unit>
    suspend fun submitPrintJob(
        documentName: String,
        mimeType: String,
        payload: ByteArray,
        settings: PrintJobSettings,
        onUploadProgress: (Float) -> Unit,
    ): Result<ActivePrintJob>

    suspend fun queryJobStatus(jobId: Int): Result<ActivePrintJob>
    suspend fun cancelPrintJob(jobId: Int): Result<Unit>
    suspend fun startPrintHeadCleaning(): Result<String>
    suspend fun startPrintHeadCalibration(): Result<CalibrationSession>
    suspend fun pollCalibrationStatus(sessionUrl: String): Result<CalibrationSession>
    suspend fun fetchWifiDirectInfo(): Result<WifiDirectConfig>
    suspend fun updateWifiDirectPassword(ssid: String, newPassword: String): Result<Unit>
}
