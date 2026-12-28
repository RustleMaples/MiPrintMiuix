package io.rustlemaples.miprint.protocol.miot

import io.rustlemaples.miprint.protocol.model.ConsumableItem
import io.rustlemaples.miprint.protocol.model.PrintJobSettings
import io.rustlemaples.miprint.protocol.model.PrinterAlert
import io.rustlemaples.miprint.protocol.model.PrinterRunState
import io.rustlemaples.miprint.protocol.model.PrinterStatusSnapshot
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Hannto MIoT / HIoT JSON-RPC payload builder and response parser based on verified
 * com.mi.print v4.1.812 classes: HiotMethodApi (classes15.dex) and MethodSpecApi (classes2.dex).
 */
object HanntoRpcCodec {
    private val json = Json { ignoreUnknownKeys = true }

    const val METHOD_GET_PROP = "thing.service.get_prop"
    const val METHOD_SET_PROP = "thing.service.set_prop"
    const val METHOD_PRINT_JOB = "thing.service.print_job"
    const val METHOD_CANCEL_JOB = "thing.service.cancel_job"
    const val METHOD_GET_JOB_INFO = "thing.service.get_job_info"
    const val METHOD_START_MAINTENANCE = "thing.service.start_maintenance"
    const val METHOD_START_ALIGNMENT = "thing.service.start_alignment"
    const val METHOD_CONTINUE_ALIGNMENT = "thing.service.continue_alignment"
    const val METHOD_CANCEL_ALIGNMENT = "thing.service.cancel_alignment"
    const val METHOD_RESUME_PRINTER = "thing.service.resume_printer"

    val DEFAULT_PROPS = listOf(
        "printer-state",
        "printer-sub-state",
        "printer-state-alerts",
        "opc-life",
        "toner-life",
        "serial-number",
        "firmware-revision",
        "ip-address",
        "low-humidity-mode",
    )

    fun buildGetPropsRequest(props: List<String> = DEFAULT_PROPS, requestId: Int = 1): String =
        buildJsonObject {
            put("id", requestId)
            put("method", METHOD_GET_PROP)
            put("params", buildJsonObject {
                put("prop", buildJsonArray {
                    props.forEach { add(JsonPrimitive(it)) }
                })
            })
        }.toString()

    fun buildSetLowHumidityModeRequest(enabled: Boolean, requestId: Int = 2): String =
        buildJsonObject {
            put("id", requestId)
            put("method", METHOD_SET_PROP)
            put("params", buildJsonObject {
                put("prop", buildJsonObject {
                    put("low-humidity-mode", enabled)
                })
            })
        }.toString()

    fun buildPrintJobRequest(
        documentName: String,
        documentFormat: String,
        fileSize: Long,
        settings: PrintJobSettings,
        jobUrl: String = "",
        requestId: Int = 3,
    ): String = buildJsonObject {
        put("id", requestId)
        put("method", METHOD_PRINT_JOB)
        put("params", buildJsonObject {
            put("document_name", documentName)
            put("document_format", documentFormat)
            put("file_size", fileSize)
            put("job_url", jobUrl)
            put("print_quality", settings.quality.ippValue)
            put("print_color_mode", settings.colorMode.hanntoCode)
            put("media_size", settings.paperSize.hanntoCode)
            put("copies", settings.copies)
            put("orientation", settings.orientation.hanntoCode)
            put("scale", settings.scale.hanntoCode)
            put("density", settings.density.hanntoCode)
            put("collate", settings.collate)
            put("order", settings.reverseOrder)
        })
    }.toString()

    fun buildCancelJobRequest(jobId: Int, requestId: Int = 4): String =
        buildJsonObject {
            put("id", requestId)
            put("method", METHOD_CANCEL_JOB)
            put("params", buildJsonObject {
                put("job_id", jobId)
            })
        }.toString()

    fun buildGetJobInfoRequest(jobId: Int, requestId: Int = 5): String =
        buildJsonObject {
            put("id", requestId)
            put("method", METHOD_GET_JOB_INFO)
            put("params", buildJsonObject {
                put("job_id", jobId)
            })
        }.toString()

    fun buildStartMaintenanceRequest(maintenanceType: Int = 1, requestId: Int = 6): String =
        buildJsonObject {
            put("id", requestId)
            put("method", METHOD_START_MAINTENANCE)
            put("params", buildJsonObject {
                put("maintenance_type", maintenanceType)
            })
        }.toString()

    fun buildStartAlignmentRequest(alignmentType: Int = 1, requestId: Int = 7): String =
        buildJsonObject {
            put("id", requestId)
            put("method", METHOD_START_ALIGNMENT)
            put("params", buildJsonObject {
                put("alignment_type", alignmentType)
            })
        }.toString()

    fun parseStatusFromProps(rawJson: String, timestampMs: Long = 0L): Result<PrinterStatusSnapshot> = runCatching {
        val obj = extractResultObject(rawJson)
        val state = obj.stringValue("printer-state").orEmpty()
        val subState = obj.stringValue("printer-sub-state").orEmpty()
        val alertsList = when (val el = obj["printer-state-alerts"]) {
            is JsonArray -> el.mapNotNull { it.jsonPrimitive.contentOrNull }
            is JsonPrimitive -> el.contentOrNull?.takeIf { it.isNotBlank() }?.split(",")?.map { it.trim() }.orEmpty()
            else -> emptyList()
        }
        val alerts = alertsList.map { code ->
            PrinterAlert(
                id = code,
                category = "MIoT",
                color = "",
                readableSummary = readableAlert(code),
            )
        }
        val combined = "$state $subState ${alertsList.joinToString(" ")}".uppercase()
        val runState = when {
            "PFS_PAPER_JAM" in combined -> PrinterRunState.PAPER_JAM
            "PFS_PAPER_OUT" in combined || "PFS_NO_PICK" in combined -> PrinterRunState.OUT_OF_PAPER
            "NOZZLE_CLEANING" in combined -> PrinterRunState.CLEANING
            "ALIGNMENT" in combined -> PrinterRunState.CALIBRATING
            "PRINT" in combined || "RENDERING" in combined || "PROCESSING" in combined -> PrinterRunState.PRINTING
            "PAUSE" in combined -> PrinterRunState.PAUSED
            "ERROR" in combined -> PrinterRunState.ERROR
            else -> PrinterRunState.IDLE
        }
        val quietMode = "SILENT" in subState.uppercase()
        val lowHumidity = obj.stringValue("low-humidity-mode")?.let {
            it.equals("true", true) || it == "1" || it.equals("enabled", true)
        }
        PrinterStatusSnapshot(
            runState = runState,
            stateMessage = alerts.firstOrNull()?.readableSummary ?: runState.label,
            alerts = alerts,
            rawStateToken = listOf(state, subState).filter { it.isNotBlank() }.joinToString("/"),
            quietMode = quietMode.takeIf { subState.isNotBlank() },
            lowHumidityMode = lowHumidity,
            timestampMs = timestampMs,
        )
    }

    fun parseConsumablesFromProps(rawJson: String): Result<List<ConsumableItem>> = runCatching {
        val obj = extractResultObject(rawJson)
        val items = mutableListOf<ConsumableItem>()
        obj.intValue("toner-life")?.let { level ->
            val clamped = level.coerceIn(0, 100)
            items += ConsumableItem(
                id = "toner-life",
                label = "墨粉余量",
                colorKey = "black",
                levelPercent = clamped,
                stateLabel = when {
                    clamped == 0 -> "已耗尽，建议更换"
                    clamped <= 15 -> "余量偏低，建议补充"
                    else -> "余量充足"
                },
                isLow = clamped in 1..15,
                isEmpty = clamped == 0,
            )
        }
        obj.intValue("opc-life")?.let { level ->
            val clamped = level.coerceIn(0, 100)
            items += ConsumableItem(
                id = "opc-life",
                label = "硒鼓寿命 (OPC)",
                colorKey = "opc",
                levelPercent = clamped,
                stateLabel = when {
                    clamped == 0 -> "寿命已尽，建议更换"
                    clamped <= 15 -> "寿命偏低"
                    else -> "状态正常"
                },
                isLow = clamped in 1..15,
                isEmpty = clamped == 0,
            )
        }
        items
    }

    private fun extractResultObject(rawJson: String): JsonObject {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val result = root["result"]
        return when (result) {
            is JsonObject -> result
            else -> root
        }
    }

    private fun JsonObject.stringValue(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.intValue(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    fun readableAlert(code: String): String = when (code.uppercase()) {
        "PFS_PAPER_OUT" -> "缺纸"
        "PFS_PAPER_JAM",
        "PFS_PAPER_JAM_STAY_ON_FUSER",
        "PFS_PAPER_JAM_STAY_ON_EXIT_SENSOR",
        "PFS_PAPER_JAM_NO_REACH_EXIT_SENSOR",
        "PFS_PAPER_JAM_STAY_ON_REGIST_SENSOR",
        -> "卡纸"
        "PFS_NO_PICK", "PFS_NO_PICK_BYPASS" -> "取纸失败"
        "PFS_PAPER_SHORT" -> "纸张长度不足"
        "PFS_PAPER_MISMATCH" -> "纸张尺寸不匹配"
        else -> code
    }
}
