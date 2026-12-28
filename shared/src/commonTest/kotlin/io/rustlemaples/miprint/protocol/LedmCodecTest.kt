package io.rustlemaples.miprint.protocol

import io.rustlemaples.miprint.protocol.ledm.LedmCodec
import io.rustlemaples.miprint.protocol.model.PrinterRunState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LedmCodecTest {
    @Test
    fun buildQuietModeUsesVerifiedQuietPrintModeTag() {
        val enabledXml = LedmCodec.buildQuietModeXml(true)
        assertTrue("<dd:QuietPrintMode>enabled</dd:QuietPrintMode>" in enabledXml)
        assertFalse("MUTE_MODE" in enabledXml)

        val disabledXml = LedmCodec.buildQuietModeXml(false)
        assertTrue("<dd:QuietPrintMode>disabled</dd:QuietPrintMode>" in disabledXml)
    }

    @Test
    fun parseProductConfigDynExtractsFirmwareSerialAndQuietMode() {
        val sample = """
            <prdcfgdyn2:ProductConfigDyn>
              <prdcfgdyn:ProductInformation>
                <dd:MakeAndModel>Mi All-in-One Inkjet Printer</dd:MakeAndModel>
                <dd:SerialNumber>CN12345678</dd:SerialNumber>
                <dd:ProductNumber>G100</dd:ProductNumber>
                <dd:Version><dd:Revision>V1.2.3</dd:Revision></dd:Version>
              </prdcfgdyn:ProductInformation>
              <prdcfgdyn2:ProductSettings>
                <dd:QuietPrintMode>enabled</dd:QuietPrintMode>
              </prdcfgdyn2:ProductSettings>
            </prdcfgdyn2:ProductConfigDyn>
        """.trimIndent()
        val parsed = LedmCodec.parseProductConfigDyn(sample)
        assertEquals("Mi All-in-One Inkjet Printer", parsed.makeAndModel)
        assertEquals("CN12345678", parsed.serialNumber)
        assertEquals("V1.2.3", parsed.fwVersion)
        assertEquals(true, parsed.quietPrintMode)
    }

    @Test
    fun parseConsumableConfigDynHandlesBlackAndCmy() {
        val sample = """
            <ccdyn:ConsumableConfigDyn>
              <ccdyn:ConsumableInfo>
                <dd:ConsumableID>1</dd:ConsumableID>
                <dd:ConsumableLabelCode>Black</dd:ConsumableLabelCode>
                <dd:ConsumablePercentageLevelRemaining>68</dd:ConsumablePercentageLevelRemaining>
                <dd:ConsumableState>ok</dd:ConsumableState>
                <dd:Brand>HP</dd:Brand>
              </ccdyn:ConsumableInfo>
              <ccdyn:ConsumableInfo>
                <dd:ConsumableID>2</dd:ConsumableID>
                <dd:ConsumableLabelCode>CyanMagentaYellow</dd:ConsumableLabelCode>
                <dd:ConsumablePercentageLevelRemaining>10</dd:ConsumablePercentageLevelRemaining>
                <dd:ConsumableState>low</dd:ConsumableState>
                <dd:IsRefilled>true</dd:IsRefilled>
              </ccdyn:ConsumableInfo>
            </ccdyn:ConsumableConfigDyn>
        """.trimIndent()
        val items = LedmCodec.parseConsumableConfigDyn(sample)
        assertEquals(2, items.size)
        assertEquals(68, items[0].levelPercent)
        assertFalse(items[0].isLow)
        assertEquals(10, items[1].levelPercent)
        assertTrue(items[1].isLow)
        assertTrue(items[1].isRefilled)
    }

    @Test
    fun parseProductStatusDynAndCalibrationStatus() {
        val statusXml = """
            <psdyn:ProductStatusDyn>
              <psdyn:Status><pscat:StatusCategory>trayEmpty</pscat:StatusCategory></psdyn:Status>
              <psdyn:AlertTable>
                <psdyn:Alert>
                  <pscat:StatusCategory>trayEmpty</pscat:StatusCategory>
                  <psdyn:ProductStatusAlertID>trayEmptyOrOpen</psdyn:ProductStatusAlertID>
                  <psdyn:AlertDetailsMarkerColor>Black</psdyn:AlertDetailsMarkerColor>
                </psdyn:Alert>
              </psdyn:AlertTable>
            </psdyn:ProductStatusDyn>
        """.trimIndent()
        val status = LedmCodec.parseProductStatusDyn(statusXml)
        assertEquals(PrinterRunState.OUT_OF_PAPER, status.runState)
        assertEquals("缺纸", status.stateMessage)

        val calXml = "<cal:Calibration><cal:JobState>Processing</cal:JobState><cal:CalibrationState>ScanRequested</cal:CalibrationState></cal:Calibration>"
        val cal = LedmCodec.parseCalibrationStatus(calXml, "http://192.168.1.50/Calibration/Session/1")
        assertEquals(0.5f, cal.progress)
        assertFalse(cal.isFinished)
    }

    @Test
    fun wifiDirectProfileEscapesSpecialChars() {
        val xml = LedmCodec.buildWifiDirectProfileXml("DIRECT-A&B", "Pass<123>4")
        assertTrue("DIRECT-A&amp;B" in xml)
        assertTrue("Pass&lt;123&gt;4" in xml)
    }
}
