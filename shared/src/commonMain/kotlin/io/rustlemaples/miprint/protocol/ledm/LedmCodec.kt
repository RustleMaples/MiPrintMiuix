package io.rustlemaples.miprint.protocol.ledm

import io.rustlemaples.miprint.protocol.model.CalibrationSession
import io.rustlemaples.miprint.protocol.model.ConsumableItem
import io.rustlemaples.miprint.protocol.model.PrinterAlert
import io.rustlemaples.miprint.protocol.model.PrinterRunState
import io.rustlemaples.miprint.protocol.model.PrinterStatusSnapshot
import io.rustlemaples.miprint.protocol.model.WifiDirectConfig

/**
 * HP LEDM HTTP/HTTPS XML codec matching the exact namespaces and payloads extracted from
 * com.mi.print v4.1.812 (HpInterfaceUtils, HpXmlParserUtils, OptimizationToolSelectActivity,
 * CalibratePrintHeadUtil, and HpDeviceXmlParserUtils).
 */
object LedmCodec {
    const val PATH_PRODUCT_CONFIG = "/DevMgmt/ProductConfigDyn.xml"
    const val PATH_PRODUCT_STATUS = "/DevMgmt/ProductStatusDyn.xml"
    const val PATH_CONSUMABLE_CONFIG = "/DevMgmt/ConsumableConfigDyn.xml"
    const val PATH_INTERNAL_PRINT = "/DevMgmt/InternalPrintDyn.xml"
    const val PATH_MEDIA_HANDLING = "/DevMgmt/MediaHandlingDyn.xml"
    const val PATH_PRODUCT_USAGE = "/DevMgmt/ProductUsageDyn.xml"
    const val PATH_CALIBRATION_SESSION = "/Calibration/Session"
    const val PATH_NET_APPS = "/DevMgmt/NetAppsDyn.xml"
    const val PATH_NET_APPS_SECURE = "/DevMgmt/NetAppsSecureDyn.xml"
    const val PATH_WIFI_DIRECT_PROFILE = "/IoMgmt/Adapters/Wifi1/Profiles/Active"

    data class ProductConfig(
        val fwVersion: String = "",
        val serialNumber: String = "",
        val productNumber: String = "",
        val makeAndModel: String = "",
        val quietPrintMode: Boolean? = null,
    )

    fun buildQuietModeXml(enabled: Boolean): String {
        val state = if (enabled) "enabled" else "disabled"
        return buildString {
            append("""<prdcfgdyn2:ProductConfigDyn """)
            append("""xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" """)
            append("""xmlns:dd="http://www.hp.com/schemas/imaging/con/dictionaries/1.0/" """)
            append("""xmlns:prdcfgdyn2="http://www.hp.com/schemas/imaging/con/ledm/productconfigdyn/2009/03/16" """)
            append("""xmlns:prdcfgdyn="http://www.hp.com/schemas/imaging/con/ledm/productconfigdyn/2007/11/05">""")
            append("""<prdcfgdyn2:ProductSettings>""")
            append("""<dd:QuietPrintMode>""").append(state).append("""</dd:QuietPrintMode>""")
            append("""</prdcfgdyn2:ProductSettings>""")
            append("""</prdcfgdyn2:ProductConfigDyn>""")
        }
    }

    fun buildCleanPrintHeadXml(): String =
        """<ipdyn:InternalPrintDyn xmlns:ipdyn="http://www.hp.com/schemas/imaging/con/ledm/internalprintdyn/2008/03/21" """ +
            """xmlns:dd="http://www.hp.com/schemas/imaging/con/dictionaries/1.0/" """ +
            """xmlns:dd3="http://www.hp.com/schemas/imaging/con/dictionaries/2009/04/06" """ +
            """xmlns:fw="http://www.hp.com/schemas/imaging/con/firewall/2011/01/05">""" +
            """<ipdyn:JobType>cleaningPage</ipdyn:JobType></ipdyn:InternalPrintDyn>"""

    fun buildStartCalibrationXml(): String =
        """<cal:CalibrationState xmlns:cal="http://www.hp.com/schemas/imaging/con/cnx/markingagentcalibration/2009/04/08" """ +
            """xmlns:dd="http://www.hp.com/schemas/imaging/con/dictionaries/1.0/" """ +
            """xmlns:dd3="http://www.hp.com/schemas/imaging/con/dictionaries/2009/04/06" """ +
            """xmlns:fw="http://www.hp.com/schemas/imaging/con/firewall/2011/01/05">Printing</cal:CalibrationState>"""

    fun buildEnableDirectPrintXml(): String =
        """<nadyn:NetAppsDyn xmlns:dd="http://www.hp.com/schemas/imaging/con/dictionaries/1.0/" """ +
            """xmlns:dd3="http://www.hp.com/schemas/imaging/con/dictionaries/2009/04/06" """ +
            """xmlns:nadyn="http://www.hp.com/schemas/imaging/con/ledm/netappdyn/2009/06/24" """ +
            """xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">""" +
            """<nadyn:DirectPrint>enabled</nadyn:DirectPrint></nadyn:NetAppsDyn>"""

    fun buildNetAppsSecureXml(): String =
        """<nasdyn:NetAppsSecureDyn xmlns:dd="http://www.hp.com/schemas/imaging/con/dictionaries/1.0/" """ +
            """xmlns:nasdyn="http://www.hp.com/schemas/imaging/con/ledm/netappsecdyn/2012/11/15" """ +
            """xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">""" +
            """<nasdyn:WirelessDirectConfig>""" +
            """<nasdyn:ShowPassPhrase>true</nasdyn:ShowPassPhrase>""" +
            """<nasdyn:HideSSID>false</nasdyn:HideSSID>""" +
            """<nasdyn:DisableSSIDBroadcast>false</nasdyn:DisableSSIDBroadcast>""" +
            """<nasdyn:ConnectionMethod>manual</nasdyn:ConnectionMethod>""" +
            """</nasdyn:WirelessDirectConfig></nasdyn:NetAppsSecureDyn>"""

    fun buildWifiDirectProfileXml(ssid: String, passphrase: String): String {
        val safeSsid = escapeXml(ssid)
        val safePass = escapeXml(passphrase)
        return """<?xml version="1.0" encoding="UTF-8"?>""" +
            """<io:Profile xmlns:io="http://www.hp.com/schemas/imaging/con/ledm/iomgmt/2008/11/30" """ +
            """xmlns:dd="http://www.hp.com/schemas/imaging/con/dictionaries/1.0/" """ +
            """xmlns:wifi="http://www.hp.com/schemas/imaging/con/wifi/2009/06/26" """ +
            """xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">""" +
            """<io:AdapterProfile><io:AccessPointProfile>""" +
            """<wifi:SSID>$safeSsid</wifi:SSID>""" +
            """<wifi:EncryptionType>WPA2</wifi:EncryptionType>""" +
            """<io:KeyInfo><io:WpaPassPhraseInfo>""" +
            """<wifi:PassPhrase>$safePass</wifi:PassPhrase>""" +
            """</io:WpaPassPhraseInfo></io:KeyInfo>""" +
            """</io:AccessPointProfile></io:AdapterProfile></io:Profile>"""
    }

    fun parseProductConfigDyn(xml: String): ProductConfig {
        val quietRaw = extractFirstTagValue(xml, "QuietPrintMode")
        val quietMode = when (quietRaw?.lowercase()) {
            "enabled", "true", "on" -> true
            "disabled", "false", "off" -> false
            else -> null
        }
        return ProductConfig(
            fwVersion = extractFirstTagValue(xml, "Revision")
                ?: extractFirstTagValue(xml, "Version")
                ?: extractFirstTagValue(xml, "fwVersion")
                ?: "",
            serialNumber = extractFirstTagValue(xml, "SerialNumber")
                ?: extractFirstTagValue(xml, "serialNum")
                ?: "",
            productNumber = extractFirstTagValue(xml, "ProductNumber")
                ?: extractFirstTagValue(xml, "productNumber")
                ?: "",
            makeAndModel = extractFirstTagValue(xml, "MakeAndModel") ?: "",
            quietPrintMode = quietMode,
        )
    }

    fun parseProductStatusDyn(xml: String, timestampMs: Long = 0L): PrinterStatusSnapshot {
        val alertBlocks = extractBlocks(xml, "Alert")
        val alerts = alertBlocks.mapNotNull { block ->
            val alertId = extractFirstTagValue(block, "ProductStatusAlertID") ?: return@mapNotNull null
            val category = extractFirstTagValue(block, "StatusCategory") ?: ""
            val color = extractFirstTagValue(block, "AlertDetailsMarkerColor") ?: ""
            PrinterAlert(
                id = alertId,
                category = category,
                color = color,
                readableSummary = readableAlert(alertId, color),
            )
        }
        val statusCategories = extractAllTagValues(xml, "StatusCategory")
        val combinedTokens = (alerts.map { it.id } + statusCategories).map { it.lowercase() }
        val runState = when {
            combinedTokens.any { "paperjam" in it || "jam" in it } -> PrinterRunState.PAPER_JAM
            combinedTokens.any { "trayempty" in it || "outofpaper" in it || "paperout" in it } -> PrinterRunState.OUT_OF_PAPER
            combinedTokens.any { "closedoor" in it || "coveropen" in it || "dooropen" in it } -> PrinterRunState.COVER_OPEN
            combinedTokens.any { "calibrat" in it } -> PrinterRunState.CALIBRATING
            combinedTokens.any { "clean" in it } -> PrinterRunState.CLEANING
            combinedTokens.any { "cartridgemissing" in it || "inkempty" in it || "tonerempty" in it } -> PrinterRunState.OUT_OF_INK
            combinedTokens.any { "cartridgeverylow" in it || "cartridgelow" in it || "inklow" in it } -> PrinterRunState.LOW_INK
            combinedTokens.any { "processing" in it || "copying" in it || "printing" in it } -> PrinterRunState.PRINTING
            combinedTokens.any { "printererror" in it || "error" in it } -> PrinterRunState.ERROR
            combinedTokens.any { "initializing" in it || "inksysteminitializing" in it } -> PrinterRunState.PAUSED
            else -> PrinterRunState.IDLE
        }
        val message = alerts.firstOrNull()?.readableSummary ?: runState.label
        return PrinterStatusSnapshot(
            runState = runState,
            stateMessage = message,
            alerts = alerts,
            rawStateToken = alerts.firstOrNull()?.id ?: statusCategories.firstOrNull().orEmpty(),
            timestampMs = timestampMs,
        )
    }

    fun parseConsumableConfigDyn(xml: String): List<ConsumableItem> {
        val blocks = extractBlocks(xml, "ConsumableInfo")
        return blocks.mapIndexedNotNull { index, block ->
            val labelCode = extractFirstTagValue(block, "ConsumableLabelCode")
                ?: extractFirstTagValue(block, "ConsumableStation")
                ?: return@mapIndexedNotNull null
            val id = extractFirstTagValue(block, "ConsumableID")
                ?: extractFirstTagValue(block, "ConsumableUniqueID")
                ?: "${labelCode}_$index"
            val level = extractFirstTagValue(block, "ConsumablePercentageLevelRemaining")
                ?.toIntOrNull()
                ?.coerceIn(0, 100)
            val state = extractFirstTagValue(block, "ConsumableState").orEmpty()
            val brand = extractFirstTagValue(block, "Brand").orEmpty()
            val refilled = extractFirstTagValue(block, "IsRefilled").equals("true", ignoreCase = true)
            val displayLabel = when {
                labelCode.equals("CyanMagentaYellow", ignoreCase = true) ||
                    labelCode.equals("CMY", ignoreCase = true) -> "彩色墨盒 (CMY)"
                labelCode.equals("Black", ignoreCase = true) || labelCode.equals("K", ignoreCase = true) -> "黑色墨盒 (K)"
                labelCode.equals("Cyan", ignoreCase = true) -> "青色 (C)"
                labelCode.equals("Magenta", ignoreCase = true) -> "品红 (M)"
                labelCode.equals("Yellow", ignoreCase = true) -> "黄色 (Y)"
                "opc" in labelCode.lowercase() -> "硒鼓组件 (OPC)"
                "toner" in labelCode.lowercase() -> "墨粉盒"
                else -> labelCode
            }
            val lowerState = state.lowercase()
            val isEmpty = "missing" in lowerState || "empty" in lowerState || level == 0
            val isLow = !isEmpty && ("low" in lowerState || (level != null && level <= 15))
            val stateLabel = when {
                "missing" in lowerState -> "未安装"
                "unknown" in lowerState && level == null -> "未检测到余量"
                isEmpty -> "已耗尽，建议更换"
                isLow -> "余量偏低，建议补充"
                level != null -> "余量充足"
                else -> "状态正常"
            }
            ConsumableItem(
                id = id,
                label = displayLabel,
                colorKey = labelCode.lowercase(),
                levelPercent = level,
                stateLabel = stateLabel,
                isLow = isLow,
                isEmpty = isEmpty,
                brand = brand,
                isRefilled = refilled,
            )
        }
    }

    fun parseCalibrationStatus(xml: String, sessionUrl: String): CalibrationSession {
        val jobState = extractFirstTagValue(xml, "JobState").orEmpty()
        val calState = extractFirstTagValue(xml, "CalibrationState").orEmpty()
        val normalized = "$calState $jobState".lowercase()
        val (readable, progress, finished, error) = when {
            "processingerror" in normalized || "scanerror" in normalized ->
                CalibrationMeta("校准异常，请检查纸张位置", 0f, true, true)
            "canceled" in normalized ->
                CalibrationMeta("校准已取消", 0f, true, false)
            "calibrationvalid" in normalized || "completed" in normalized ->
                CalibrationMeta("校准已完成", 1f, true, false)
            "scanning" in normalized ->
                CalibrationMeta("正在扫描校准页", 0.72f, false, false)
            "scanrequested" in normalized || "paramsrequested" in normalized ->
                CalibrationMeta("请将打印出的校准页放入扫描台", 0.50f, false, false)
            "printing" in normalized || "processing" in normalized ->
                CalibrationMeta("正在打印校准测试页", 0.28f, false, false)
            "calibrationrequired" in normalized ->
                CalibrationMeta("待开始校准", 0.05f, false, false)
            else ->
                CalibrationMeta(calState.ifBlank { jobState.ifBlank { "正在同步状态" } }, 0.15f, false, false)
        }
        return CalibrationSession(
            sessionUrl = sessionUrl,
            jobState = jobState,
            calibrationState = calState,
            readableStatus = readable,
            progress = progress,
            isFinished = finished,
            isError = error,
        )
    }

    fun parseWifiDirectProfile(xml: String): WifiDirectConfig {
        val ssid = extractFirstTagValue(xml, "SSID").orEmpty()
        val pass = extractFirstTagValue(xml, "PassPhrase").orEmpty()
        val directPrint = extractFirstTagValue(xml, "DirectPrint")
        return WifiDirectConfig(
            ssid = unescapeXml(ssid),
            passphrase = unescapeXml(pass),
            enabled = directPrint.equals("enabled", ignoreCase = true) || ssid.isNotBlank(),
        )
    }

    fun readableAlert(alertId: String, color: String = ""): String {
        val id = alertId.lowercase()
        val colorLabel = when (color.lowercase()) {
            "black" -> "黑色"
            "cyanmagentayellow", "cmy" -> "彩色"
            else -> ""
        }
        return when {
            "trayempty" in id || "paperout" in id -> "缺纸"
            "jam" in id -> "卡纸"
            "closedoor" in id || "coveropen" in id -> "舱门未关闭"
            "cartridgemissing" in id -> if (colorLabel.isNotBlank()) "${colorLabel}墨盒未安装" else "墨盒未安装"
            "cartridgeverylow" in id -> if (colorLabel.isNotBlank()) "${colorLabel}墨量严重不足" else "墨量严重不足"
            "cartridgelow" in id -> if (colorLabel.isNotBlank()) "${colorLabel}墨量偏低" else "墨量偏低"
            "nonhpsupply" in id || "incompatible" in id -> "检测到非原装耗材"
            "cartridgerefilled" in id -> "检测到已加注墨盒"
            "calibrating" in id -> "正在校准"
            "inksysteminitializing" in id || "initializing" in id -> "正在初始化"
            "processing" in id -> "打印中"
            "ready" in id -> "待机"
            "printererror" in id -> "设备异常"
            else -> alertId
        }
    }

    fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    private fun unescapeXml(input: String): String = input
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")

    private fun extractFirstTagValue(xml: String, localName: String): String? {
        val pattern = Regex("<(?:[A-Za-z0-9_\\-]+:)?$localName(?:\\s[^>]*)?>([\\s\\S]*?)</(?:[A-Za-z0-9_\\-]+:)?$localName>")
        return pattern.find(xml)?.groupValues?.get(1)?.trim()
    }

    private fun extractAllTagValues(xml: String, localName: String): List<String> {
        val pattern = Regex("<(?:[A-Za-z0-9_\\-]+:)?$localName(?:\\s[^>]*)?>([\\s\\S]*?)</(?:[A-Za-z0-9_\\-]+:)?$localName>")
        return pattern.findAll(xml).map { it.groupValues[1].trim() }.toList()
    }

    private fun extractBlocks(xml: String, localName: String): List<String> {
        val pattern = Regex("<(?:[A-Za-z0-9_\\-]+:)?$localName(?:\\s[^>]*)?>([\\s\\S]*?)</(?:[A-Za-z0-9_\\-]+:)?$localName>")
        return pattern.findAll(xml).map { it.groupValues[1] }.toList()
    }

    private data class CalibrationMeta(
        val readable: String,
        val progress: Float,
        val finished: Boolean,
        val error: Boolean,
    )
}
