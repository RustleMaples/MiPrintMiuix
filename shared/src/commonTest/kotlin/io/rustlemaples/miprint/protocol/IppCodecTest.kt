package io.rustlemaples.miprint.protocol

import io.rustlemaples.miprint.protocol.ipp.IppCodec
import io.rustlemaples.miprint.protocol.model.ColorMode
import io.rustlemaples.miprint.protocol.model.PageOrientation
import io.rustlemaples.miprint.protocol.model.PaperSize
import io.rustlemaples.miprint.protocol.model.PrintJobSettings
import io.rustlemaples.miprint.protocol.model.PrintQuality
import io.rustlemaples.miprint.protocol.model.PrinterRunState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IppCodecTest {
    @Test
    fun encodeGetPrinterAttributesHeaderAndRequestedAttrs() {
        val bytes = IppCodec.buildGetPrinterAttributes(
            printerUri = "ipp://192.168.1.50:631/ipp/print",
            requestId = 42,
        )
        assertEquals(2, bytes[0].toInt() and 0xFF)
        assertEquals(0, bytes[1].toInt() and 0xFF)
        val opId = ((bytes[2].toInt() and 0xFF) shl 8) or (bytes[3].toInt() and 0xFF)
        assertEquals(IppCodec.OP_GET_PRINTER_ATTRIBUTES, opId)
        val reqId = ((bytes[4].toInt() and 0xFF) shl 24) or
            ((bytes[5].toInt() and 0xFF) shl 16) or
            ((bytes[6].toInt() and 0xFF) shl 8) or
            (bytes[7].toInt() and 0xFF)
        assertEquals(42, reqId)
        assertEquals(IppCodec.TAG_END_OF_ATTRIBUTES, bytes.last().toInt() and 0xFF)
    }

    @Test
    fun encodeCreateJobIncludesPrintQualityAndMedia() {
        val settings = PrintJobSettings(
            copies = 3,
            paperSize = PaperSize.PHOTO_6,
            colorMode = ColorMode.COLOR,
            quality = PrintQuality.HIGH,
            orientation = PageOrientation.LANDSCAPE,
            duplex = true,
        )
        val bytes = IppCodec.buildCreateJob(
            printerUri = "ipp://192.168.223.1:631/ipp/print",
            jobName = "photo.jpg",
            settings = settings,
            requestId = 9,
        )
        val text = bytes.decodeToString()
        assertTrue("print-quality" in text)
        assertTrue("na_index-4x6_4x6in" in text)
        assertTrue("two-sided-long-edge" in text)
        assertTrue("orientation-requested" in text)
    }

    @Test
    fun decodeResponseWithJobIdAndMultiValuedMarkers() {
        val responseBytes = buildMockIppResponse()
        val parsed = IppCodec.parseResponse(responseBytes).getOrThrow()
        assertTrue(parsed.isSuccess)
        assertEquals(77, parsed.firstInt("job-id"))
        assertEquals(listOf("Black", "CyanMagentaYellow"), parsed.allStrings("marker-names"))
        assertEquals(listOf(85, 42), parsed.allInts("marker-levels"))
        assertEquals(
            PrinterRunState.OUT_OF_PAPER,
            IppCodec.mapPrinterState(parsed.firstInt("printer-state"), listOf("media-empty-error")),
        )
    }

    private fun buildMockIppResponse(): ByteArray {
        val out = mutableListOf<Byte>()
        fun b(v: Int) = out.add((v and 0xFF).toByte())
        fun s(v: Int) { b(v ushr 8); b(v) }
        fun i(v: Int) { b(v ushr 24); b(v ushr 16); b(v ushr 8); b(v) }
        fun str(t: String) = t.encodeToByteArray().forEach { out.add(it) }
        fun intAttr(tag: Int, name: String, value: Int) {
            b(tag); s(name.length); str(name); s(4); i(value)
        }
        fun strAttr(tag: Int, name: String, value: String) {
            b(tag); s(name.length); str(name); s(value.length); str(value)
        }
        fun addStr(tag: Int, value: String) {
            b(tag); s(0); s(value.length); str(value)
        }

        b(2); b(0); s(0x0000); i(1)
        b(IppCodec.TAG_PRINTER_ATTRIBUTES)
        intAttr(IppCodec.TAG_INTEGER, "job-id", 77)
        intAttr(IppCodec.TAG_ENUM, "printer-state", 3)
        strAttr(IppCodec.TAG_NAME_WITHOUT_LANG, "marker-names", "Black")
        addStr(IppCodec.TAG_NAME_WITHOUT_LANG, "CyanMagentaYellow")
        intAttr(IppCodec.TAG_INTEGER, "marker-levels", 85)
        b(IppCodec.TAG_INTEGER); s(0); s(4); i(42)
        b(IppCodec.TAG_END_OF_ATTRIBUTES)
        return out.toByteArray()
    }
}
