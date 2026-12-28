package io.rustlemaples.miprint.protocol.model

enum class ProtocolFamily(val label: String) {
    IPP_LEDM("IPP / LEDM"),
    MIOT_RPC("MIoT / HIoT RPC"),
}

enum class TransportType(val label: String) {
    MDNS_LAN("局域网 mDNS"),
    WIFI_DIRECT("Wi-Fi Direct"),
    MANUAL_IP("手动 IP"),
}

enum class PrintQuality(
    val ippValue: Int,
    val label: String,
    val description: String,
) {
    DRAFT(3, "草稿", "低精度快速输出，节省墨量"),
    NORMAL(4, "标准", "日常文档推荐档位"),
    HIGH(5, "高质量", "照片与精细排版，用墨量更高");

    companion object {
        fun fromIppValue(value: Int): PrintQuality =
            entries.firstOrNull { it.ippValue == value } ?: NORMAL
    }
}

enum class ColorMode(
    val hanntoCode: Int,
    val ippValue: String,
    val label: String,
) {
    COLOR(3, "color", "彩色"),
    MONOCHROME(5, "monochrome", "黑白"),
}

enum class PaperSize(
    val hanntoCode: Int,
    val ippMedia: String,
    val label: String,
    val widthMm: Int,
    val heightMm: Int,
) {
    A4(1007, "iso_a4_210x297mm", "A4 (210×297mm)", 210, 297),
    A5(1005, "iso_a5_148x210mm", "A5 (148×210mm)", 148, 210),
    A6(1004, "iso_a6_105x148mm", "A6 (105×148mm)", 105, 148),
    PHOTO_6(2004, "na_index-4x6_4x6in", "6寸照片 (4×6\")", 102, 152),
    PHOTO_7(2009, "na_5x7_5x7in", "7寸照片 (5×7\")", 127, 178),
    LETTER(2021, "na_letter_8.5x11in", "Letter (8.5×11\")", 216, 279),
    B5(3005, "jis_b5_182x257mm", "B5 (182×257mm)", 182, 257),
    B6(3004, "jis_b6_128x182mm", "B6 (128×182mm)", 128, 182),
}

enum class PageOrientation(
    val hanntoCode: Int,
    val ippValue: Int?,
    val label: String,
) {
    AUTO(-1, null, "自动"),
    PORTRAIT(0, 3, "竖向"),
    LANDSCAPE(90, 4, "横向"),
}

enum class PrintScale(
    val hanntoCode: Int,
    val label: String,
) {
    FIT(1, "适应页面"),
    FILL(2, "填充裁剪"),
    ACTUAL(3, "原始尺寸"),
}

enum class PrintDensity(
    val hanntoCode: Int,
    val label: String,
) {
    LOW(20, "淡"),
    NORMAL(50, "正常"),
    HIGH(80, "浓"),
}

/**
 * Verified model definitions extracted from com.mi.print v4.1.812 assets/pluginInfo_4.1.8.json.
 */
enum class PrinterModel(
    val modelId: String,
    val displayName: String,
    val productHint: String,
    val protocolFamily: ProtocolFamily,
    val supportsColor: Boolean,
    val supportedQualities: List<PrintQuality>,
    val supportedMediaSizes: List<PaperSize>,
    val supportsQuietMode: Boolean,
    val supportsCalibration: Boolean,
    val supportsCleaning: Boolean,
    val supportsLowHumidityMode: Boolean,
    val supportsWifiDirect: Boolean,
    val maxCopies: Int,
) {
    GINGER(
        modelId = "hannto.printer.ginger",
        displayName = "小米米家喷墨打印一体机",
        productHint = "Mi All-in-One Inkjet Printer",
        protocolFamily = ProtocolFamily.IPP_LEDM,
        supportsColor = true,
        supportedQualities = listOf(PrintQuality.DRAFT, PrintQuality.NORMAL, PrintQuality.HIGH),
        supportedMediaSizes = listOf(PaperSize.A4, PaperSize.PHOTO_6),
        supportsQuietMode = true,
        supportsCalibration = true,
        supportsCleaning = true,
        supportsLowHumidityMode = false,
        supportsWifiDirect = true,
        maxCopies = 99,
    ),
    LAMBIC(
        modelId = "hannto.printer.lambic",
        displayName = "小米激光打印机 K100",
        productHint = "Mi Laser Printer K100",
        protocolFamily = ProtocolFamily.IPP_LEDM,
        supportsColor = false,
        supportedQualities = listOf(PrintQuality.NORMAL, PrintQuality.HIGH),
        supportedMediaSizes = listOf(PaperSize.A4, PaperSize.A5, PaperSize.LETTER, PaperSize.B5),
        supportsQuietMode = true,
        supportsCalibration = false,
        supportsCleaning = false,
        supportsLowHumidityMode = false,
        supportsWifiDirect = true,
        maxCopies = 99,
    ),
    ROSEMARY(
        modelId = "hannto.printer.rmy",
        displayName = "小米米家连供喷墨打印一体机",
        productHint = "Rosemary Ink Tank",
        protocolFamily = ProtocolFamily.MIOT_RPC,
        supportsColor = true,
        supportedQualities = listOf(PrintQuality.DRAFT, PrintQuality.NORMAL),
        supportedMediaSizes = listOf(PaperSize.A4, PaperSize.A5, PaperSize.B5, PaperSize.PHOTO_6, PaperSize.PHOTO_7),
        supportsQuietMode = false,
        supportsCalibration = true,
        supportsCleaning = true,
        supportsLowHumidityMode = false,
        supportsWifiDirect = false,
        maxCopies = 99,
    ),
    LAGER(
        modelId = "hannto.printer.lager",
        displayName = "小米激光打印一体机 K200",
        productHint = "Mi Laser Printer K200",
        protocolFamily = ProtocolFamily.MIOT_RPC,
        supportsColor = false,
        supportedQualities = listOf(PrintQuality.DRAFT, PrintQuality.NORMAL, PrintQuality.HIGH),
        supportedMediaSizes = listOf(PaperSize.A4, PaperSize.A5, PaperSize.A6, PaperSize.B5, PaperSize.B6),
        supportsQuietMode = false,
        supportsCalibration = false,
        supportsCleaning = false,
        supportsLowHumidityMode = true,
        supportsWifiDirect = false,
        maxCopies = 99,
    ),
    GENERIC_IPP(
        modelId = "generic.ipp",
        displayName = "通用 IPP 打印机",
        productHint = "IPP Printer",
        protocolFamily = ProtocolFamily.IPP_LEDM,
        supportsColor = true,
        supportedQualities = listOf(PrintQuality.DRAFT, PrintQuality.NORMAL, PrintQuality.HIGH),
        supportedMediaSizes = listOf(PaperSize.A4, PaperSize.A5, PaperSize.LETTER, PaperSize.PHOTO_6, PaperSize.B5),
        supportsQuietMode = true,
        supportsCalibration = true,
        supportsCleaning = true,
        supportsLowHumidityMode = false,
        supportsWifiDirect = true,
        maxCopies = 99,
    );

    companion object {
        fun classify(serviceName: String, product: String = "", modelHint: String = ""): PrinterModel {
            val text = "$serviceName $product $modelHint".lowercase()
            return when {
                "ginger" in text || "all-in-one inkjet" in text || "喷墨打印一体机" in text -> GINGER
                "lambic" in text || "k100" in text || "laser printer k100" in text -> LAMBIC
                "rmy" in text || "rosemary" in text || "连供" in text -> ROSEMARY
                "lager" in text || "k200" in text || "laser printer k200" in text -> LAGER
                else -> GENERIC_IPP
            }
        }
    }
}

enum class PrinterRunState(val label: String) {
    IDLE("待机"),
    PRINTING("打印中"),
    PAUSED("暂停"),
    CALIBRATING("校准中"),
    CLEANING("清洗中"),
    OUT_OF_PAPER("缺纸"),
    PAPER_JAM("卡纸"),
    LOW_INK("余量偏低"),
    OUT_OF_INK("耗材耗尽"),
    COVER_OPEN("舱门未关"),
    OFFLINE("离线"),
    ERROR("异常"),
}

/**
 * Formats an IPv4 address, hostname, or IPv6 literal safely for HTTP/IPP URLs.
 * Bare IPv6 addresses (including link-local fe80::...%wlan0 from NsdManager) are bracketed.
 */
fun formatUrlHost(rawHost: String): String {
    val trimmed = rawHost.trim().removePrefix("[").removeSuffix("]")
    if (trimmed.isEmpty()) return trimmed
    return if (':' in trimmed) {
        val escaped = trimmed.replace("%", "%25")
        "[$escaped]"
    } else {
        trimmed
    }
}

data class DiscoveredPrinter(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 631,
    val resourcePath: String = "/ipp/print",
    val useTls: Boolean = false,
    val model: PrinterModel = PrinterModel.GENERIC_IPP,
    val transport: TransportType = TransportType.MDNS_LAN,
    val productDescription: String = "",
    val supportedFormats: List<String> = emptyList(),
    val supportsColorHint: Boolean? = null,
    val supportsDuplexHint: Boolean? = null,
    val uuid: String = "",
) {
    val urlHost: String
        get() = formatUrlHost(host)

    val ippUri: String
        get() {
            val scheme = if (useTls) "ipps" else "ipp"
            val path = if (resourcePath.startsWith('/')) resourcePath else "/$resourcePath"
            return "$scheme://$urlHost:$port$path"
        }

    val ippHttpUrl: String
        get() {
            val scheme = if (useTls) "https" else "http"
            val path = if (resourcePath.startsWith('/')) resourcePath else "/$resourcePath"
            return "$scheme://$urlHost:$port$path"
        }

    fun ledmHttpUrl(path: String): String {
        val normalized = if (path.startsWith('/')) path else "/$path"
        return "http://$urlHost$normalized"
    }

    fun ledmHttpsUrl(path: String): String {
        val normalized = if (path.startsWith('/')) path else "/$path"
        return "https://$urlHost$normalized"
    }
}

data class ConsumableItem(
    val id: String,
    val label: String,
    val colorKey: String,
    val levelPercent: Int?,
    val stateLabel: String,
    val isLow: Boolean = false,
    val isEmpty: Boolean = false,
    val brand: String = "",
    val isRefilled: Boolean = false,
)

data class PrinterAlert(
    val id: String,
    val category: String,
    val color: String,
    val readableSummary: String,
)

data class PrinterStatusSnapshot(
    val runState: PrinterRunState,
    val stateMessage: String,
    val alerts: List<PrinterAlert> = emptyList(),
    val rawStateToken: String = "",
    val quietMode: Boolean? = null,
    val lowHumidityMode: Boolean? = null,
    val timestampMs: Long = 0L,
)

data class PrintJobSettings(
    val copies: Int = 1,
    val paperSize: PaperSize = PaperSize.A4,
    val colorMode: ColorMode = ColorMode.COLOR,
    val quality: PrintQuality = PrintQuality.NORMAL,
    val orientation: PageOrientation = PageOrientation.AUTO,
    val scale: PrintScale = PrintScale.FIT,
    val density: PrintDensity = PrintDensity.NORMAL,
    val duplex: Boolean = false,
    val collate: Boolean = true,
    val reverseOrder: Boolean = false,
)

enum class PrintJobPhase(val label: String) {
    UPLOADING("正在传输"),
    PENDING("排队中"),
    PROCESSING("打印中"),
    PAUSED("已暂停"),
    COMPLETED("已完成"),
    CANCELED("已取消"),
    FAILED("失败"),
}

data class ActivePrintJob(
    val jobId: Int,
    val documentName: String,
    val phase: PrintJobPhase,
    val progress: Float,
    val completedPages: Int = 0,
    val totalPages: Int = 0,
    val summary: String = "",
)

data class CalibrationSession(
    val sessionUrl: String,
    val jobState: String,
    val calibrationState: String,
    val readableStatus: String,
    val progress: Float,
    val isFinished: Boolean,
    val isError: Boolean,
)

data class WifiDirectConfig(
    val ssid: String = "",
    val passphrase: String = "",
    val enabled: Boolean = false,
    val gatewayIp: String = "192.168.223.1",
)

data class DeviceDetails(
    val modelName: String = "",
    val manufacturer: String = "Xiaomi / Hannto",
    val firmwareVersion: String = "",
    val serialNumber: String = "",
    val productNumber: String = "",
    val ipAddress: String = "",
    val quietMode: Boolean? = null,
    val lowHumidityMode: Boolean? = null,
    val supportedFormats: List<String> = emptyList(),
    val supportedQualities: List<PrintQuality> = emptyList(),
    val adminUrl: String = "",
)

enum class LogDirection {
    OUT,
    IN,
    INFO,
    WARN,
}

data class ProtocolLogEntry(
    val id: Long,
    val timestampMs: Long,
    val channel: String,
    val direction: LogDirection,
    val summary: String,
    val detail: String = "",
)
