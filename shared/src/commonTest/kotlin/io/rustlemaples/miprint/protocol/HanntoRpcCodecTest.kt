package io.rustlemaples.miprint.protocol

import io.rustlemaples.miprint.protocol.miot.HanntoRpcCodec
import io.rustlemaples.miprint.protocol.model.PrinterRunState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HanntoRpcCodecTest {
    @Test
    fun buildRpcPayloadsUseVerifiedHanntoMethods() {
        val getProps = HanntoRpcCodec.buildGetPropsRequest()
        assertTrue("thing.service.get_prop" in getProps)
        assertTrue("opc-life" in getProps)
        assertTrue("toner-life" in getProps)

        val setLowHum = HanntoRpcCodec.buildSetLowHumidityModeRequest(true)
        assertTrue("thing.service.set_prop" in setLowHum)
        assertTrue("low-humidity-mode" in setLowHum)

        val maint = HanntoRpcCodec.buildStartMaintenanceRequest(1)
        assertTrue("thing.service.start_maintenance" in maint)
        assertTrue("maintenance_type" in maint)

        val align = HanntoRpcCodec.buildStartAlignmentRequest(2)
        assertTrue("thing.service.start_alignment" in align)
        assertTrue("alignment_type" in align)
    }

    @Test
    fun parseStatusAndConsumablesFromPropsResponse() {
        val raw = """
            {
              "result": {
                "printer-state": "idle",
                "printer-sub-state": "SILENT",
                "printer-state-alerts": ["PFS_PAPER_OUT"],
                "toner-life": 12,
                "opc-life": 79,
                "low-humidity-mode": "true"
              }
            }
        """.trimIndent()
        val status = HanntoRpcCodec.parseStatusFromProps(raw).getOrThrow()
        assertEquals(PrinterRunState.OUT_OF_PAPER, status.runState)
        assertEquals(true, status.quietMode)
        assertEquals(true, status.lowHumidityMode)

        val consumables = HanntoRpcCodec.parseConsumablesFromProps(raw).getOrThrow()
        assertEquals(2, consumables.size)
        assertEquals(12, consumables[0].levelPercent)
        assertTrue(consumables[0].isLow)
        assertEquals(79, consumables[1].levelPercent)
    }
}
