package io.rustlemaples.miprint.protocol.ipp

import io.rustlemaples.miprint.protocol.model.PrintJobSettings
import io.rustlemaples.miprint.protocol.model.PrintQuality
import io.rustlemaples.miprint.protocol.model.PrinterRunState

/**
 * Pure Kotlin RFC 8010 / RFC 8011 IPP/2.0 binary encoder & decoder.
 * Operation IDs and tags match the protocol references verified from com.mi.print (com.hp.jipp.*).
 */
object IppCodec {
    const val VERSION_MAJOR: Int = 2
    const val VERSION_MINOR: Int = 0

    // Operation IDs (RFC 8011)
    const val OP_PRINT_JOB: Int = 0x0002
    const val OP_VALIDATE_JOB: Int = 0x0004
    const val OP_CREATE_JOB: Int = 0x0005
    const val OP_SEND_DOCUMENT: Int = 0x0006
    const val OP_CANCEL_JOB: Int = 0x0008
    const val OP_GET_JOB_ATTRIBUTES: Int = 0x0009
    const val OP_GET_PRINTER_ATTRIBUTES: Int = 0x000B

    // Delimiter tags
    const val TAG_OPERATION_ATTRIBUTES: Int = 0x01
    const val TAG_JOB_ATTRIBUTES: Int = 0x02
    const val TAG_END_OF_ATTRIBUTES: Int = 0x03
    const val TAG_PRINTER_ATTRIBUTES: Int = 0x04
    const val TAG_UNSUPPORTED_ATTRIBUTES: Int = 0x05

    // Value tags
    const val TAG_UNSUPPORTED: Int = 0x10
    const val TAG_UNKNOWN: Int = 0x12
    const val TAG_NO_VALUE: Int = 0x13
    const val TAG_INTEGER: Int = 0x21
    const val TAG_BOOLEAN: Int = 0x22
    const val TAG_ENUM: Int = 0x23
    const val TAG_OCTET_STRING: Int = 0x30
    const val TAG_DATE_TIME: Int = 0x31
    const val TAG_RESOLUTION: Int = 0x32
    const val TAG_RANGE_OF_INTEGER: Int = 0x33
    const val TAG_TEXT_WITH_LANG: Int = 0x35
    const val TAG_NAME_WITH_LANG: Int = 0x36
    const val TAG_TEXT_WITHOUT_LANG: Int = 0x41
    const val TAG_NAME_WITHOUT_LANG: Int = 0x42
    const val TAG_KEYWORD: Int = 0x44
    const val TAG_URI: Int = 0x45
    const val TAG_URI_SCHEME: Int = 0x46
    const val TAG_CHARSET: Int = 0x47
    const val TAG_NATURAL_LANGUAGE: Int = 0x48
    const val TAG_MIME_MEDIA_TYPE: Int = 0x49

    data class IppResponse(
        val versionMajor: Int,
        val versionMinor: Int,
        val statusCode: Int,
        val requestId: Int,
        val attributes: Map<String, List<Any>>,
    ) {
        val isSuccess: Boolean get() = statusCode in 0x0000..0x00FF

        fun statusLabel(): String = when (statusCode) {
            0x0000 -> "successful-ok"
            0x0001 -> "successful-ok-ignored-or-substituted-attributes"
            0x0002 -> "successful-ok-conflicting-attributes"
            0x0400 -> "client-error-bad-request"
            0x0404 -> "client-error-not-found"
            0x0406 -> "client-error-not-possible"
            0x040A -> "client-error-document-format-not-supported"
            0x040B -> "client-error-attributes-or-values-not-supported"
            0x0500 -> "server-error-internal-error"
            0x0501 -> "server-error-operation-not-supported"
            0x0507 -> "server-error-busy"
            else -> "ipp-status-0x${statusCode.toString(16)}"
        }

        fun firstString(name: String): String? =
            attributes[name]?.firstOrNull()?.toString()?.takeIf { it.isNotBlank() }

        fun allStrings(name: String): List<String> =
            attributes[name].orEmpty().map { it.toString() }

        fun firstInt(name: String): Int? =
            when (val v = attributes[name]?.firstOrNull()) {
                is Int -> v
                is String -> v.toIntOrNull()
                else -> null
            }

        fun allInts(name: String): List<Int> =
            attributes[name].orEmpty().mapNotNull {
                when (it) {
                    is Int -> it
                    is String -> it.toIntOrNull()
                    else -> null
                }
            }
    }

    private class BufferWriter {
        private var buf = ByteArray(512)
        private var size = 0

        private fun ensure(extra: Int) {
            if (size + extra <= buf.size) return
            var newCap = buf.size * 2
            while (newCap < size + extra) newCap *= 2
            buf = buf.copyOf(newCap)
        }

        fun writeByte(v: Int) {
            ensure(1)
            buf[size++] = (v and 0xFF).toByte()
        }

        fun writeShort(v: Int) {
            ensure(2)
            buf[size++] = ((v ushr 8) and 0xFF).toByte()
            buf[size++] = (v and 0xFF).toByte()
        }

        fun writeInt(v: Int) {
            ensure(4)
            buf[size++] = ((v ushr 24) and 0xFF).toByte()
            buf[size++] = ((v ushr 16) and 0xFF).toByte()
            buf[size++] = ((v ushr 8) and 0xFF).toByte()
            buf[size++] = (v and 0xFF).toByte()
        }

        fun writeBytes(bytes: ByteArray) {
            ensure(bytes.size)
            bytes.copyInto(buf, destinationOffset = size)
            size += bytes.size
        }

        fun writeStringAttr(tag: Int, name: String, value: String) {
            val nameBytes = name.encodeToByteArray()
            val valueBytes = value.encodeToByteArray()
            writeByte(tag)
            writeShort(nameBytes.size)
            writeBytes(nameBytes)
            writeShort(valueBytes.size)
            writeBytes(valueBytes)
        }

        fun writeAdditionalStringAttr(tag: Int, value: String) {
            val valueBytes = value.encodeToByteArray()
            writeByte(tag)
            writeShort(0)
            writeShort(valueBytes.size)
            writeBytes(valueBytes)
        }

        fun writeIntAttr(tag: Int, name: String, value: Int) {
            val nameBytes = name.encodeToByteArray()
            writeByte(tag)
            writeShort(nameBytes.size)
            writeBytes(nameBytes)
            writeShort(4)
            writeInt(value)
        }

        fun writeBoolAttr(name: String, value: Boolean) {
            val nameBytes = name.encodeToByteArray()
            writeByte(TAG_BOOLEAN)
            writeShort(nameBytes.size)
            writeBytes(nameBytes)
            writeShort(1)
            writeByte(if (value) 1 else 0)
        }

        fun toByteArray(): ByteArray = buf.copyOf(size)
    }

    private fun BufferWriter.writeHeader(operationId: Int, requestId: Int, printerUri: String) {
        writeByte(VERSION_MAJOR)
        writeByte(VERSION_MINOR)
        writeShort(operationId)
        writeInt(requestId)
        writeByte(TAG_OPERATION_ATTRIBUTES)
        writeStringAttr(TAG_CHARSET, "attributes-charset", "utf-8")
        writeStringAttr(TAG_NATURAL_LANGUAGE, "attributes-natural-language", "en-us")
        writeStringAttr(TAG_URI, "printer-uri", printerUri)
    }

    private fun BufferWriter.writeJobAttributes(settings: PrintJobSettings) {
        writeByte(TAG_JOB_ATTRIBUTES)
        writeIntAttr(TAG_INTEGER, "copies", settings.copies.coerceIn(1, 99))
        writeIntAttr(TAG_ENUM, "print-quality", settings.quality.ippValue)
        writeStringAttr(TAG_KEYWORD, "print-color-mode", settings.colorMode.ippValue)
        writeStringAttr(TAG_KEYWORD, "media", settings.paperSize.ippMedia)
        settings.orientation.ippValue?.let { orientation ->
            writeIntAttr(TAG_ENUM, "orientation-requested", orientation)
        }
        writeStringAttr(
            TAG_KEYWORD,
            "sides",
            if (settings.duplex) "two-sided-long-edge" else "one-sided",
        )
        writeStringAttr(
            TAG_KEYWORD,
            "multiple-document-handling",
            if (settings.collate) "separate-documents-collated-copies" else "separate-documents-uncollated-copies",
        )
        writeStringAttr(
            TAG_KEYWORD,
            "output-mode",
            if (settings.colorMode.ippValue == "color") "color" else "monochrome",
        )
    }

    fun buildGetPrinterAttributes(
        printerUri: String,
        requestId: Int = 1,
        requestedAttributes: List<String> = DEFAULT_PRINTER_ATTRS,
    ): ByteArray = BufferWriter().apply {
        writeHeader(OP_GET_PRINTER_ATTRIBUTES, requestId, printerUri)
        if (requestedAttributes.isNotEmpty()) {
            writeStringAttr(TAG_KEYWORD, "requested-attributes", requestedAttributes.first())
            requestedAttributes.drop(1).forEach { attr ->
                writeAdditionalStringAttr(TAG_KEYWORD, attr)
            }
        }
        writeByte(TAG_END_OF_ATTRIBUTES)
    }.toByteArray()

    fun buildValidateJob(
        printerUri: String,
        mimeType: String,
        settings: PrintJobSettings,
        requestId: Int = 2,
        userName: String = "MiPrintMiuix",
    ): ByteArray = BufferWriter().apply {
        writeHeader(OP_VALIDATE_JOB, requestId, printerUri)
        writeStringAttr(TAG_NAME_WITHOUT_LANG, "requesting-user-name", userName)
        writeStringAttr(TAG_MIME_MEDIA_TYPE, "document-format", mimeType)
        writeJobAttributes(settings)
        writeByte(TAG_END_OF_ATTRIBUTES)
    }.toByteArray()

    fun buildCreateJob(
        printerUri: String,
        jobName: String,
        settings: PrintJobSettings,
        requestId: Int = 3,
        userName: String = "MiPrintMiuix",
    ): ByteArray = BufferWriter().apply {
        writeHeader(OP_CREATE_JOB, requestId, printerUri)
        writeStringAttr(TAG_NAME_WITHOUT_LANG, "requesting-user-name", userName)
        writeStringAttr(TAG_NAME_WITHOUT_LANG, "job-name", jobName)
        writeJobAttributes(settings)
        writeByte(TAG_END_OF_ATTRIBUTES)
    }.toByteArray()

    fun buildSendDocument(
        printerUri: String,
        jobId: Int,
        documentName: String,
        mimeType: String,
        documentBytes: ByteArray,
        lastDocument: Boolean = true,
        requestId: Int = 4,
        userName: String = "MiPrintMiuix",
    ): ByteArray = BufferWriter().apply {
        writeHeader(OP_SEND_DOCUMENT, requestId, printerUri)
        writeIntAttr(TAG_INTEGER, "job-id", jobId)
        writeStringAttr(TAG_NAME_WITHOUT_LANG, "requesting-user-name", userName)
        writeStringAttr(TAG_NAME_WITHOUT_LANG, "document-name", documentName)
        writeStringAttr(TAG_MIME_MEDIA_TYPE, "document-format", mimeType)
        writeBoolAttr("last-document", lastDocument)
        writeByte(TAG_END_OF_ATTRIBUTES)
        writeBytes(documentBytes)
    }.toByteArray()

    fun buildPrintJob(
        printerUri: String,
        jobName: String,
        mimeType: String,
        documentBytes: ByteArray,
        settings: PrintJobSettings,
        requestId: Int = 5,
        userName: String = "MiPrintMiuix",
    ): ByteArray = BufferWriter().apply {
        writeHeader(OP_PRINT_JOB, requestId, printerUri)
        writeStringAttr(TAG_NAME_WITHOUT_LANG, "requesting-user-name", userName)
        writeStringAttr(TAG_NAME_WITHOUT_LANG, "job-name", jobName)
        writeStringAttr(TAG_MIME_MEDIA_TYPE, "document-format", mimeType)
        writeJobAttributes(settings)
        writeByte(TAG_END_OF_ATTRIBUTES)
        writeBytes(documentBytes)
    }.toByteArray()

    fun buildGetJobAttributes(
        printerUri: String,
        jobId: Int,
        requestId: Int = 6,
    ): ByteArray = BufferWriter().apply {
        writeHeader(OP_GET_JOB_ATTRIBUTES, requestId, printerUri)
        writeIntAttr(TAG_INTEGER, "job-id", jobId)
        writeStringAttr(TAG_KEYWORD, "requested-attributes", "job-id")
        writeAdditionalStringAttr(TAG_KEYWORD, "job-state")
        writeAdditionalStringAttr(TAG_KEYWORD, "job-state-reasons")
        writeAdditionalStringAttr(TAG_KEYWORD, "job-impressions-completed")
        writeAdditionalStringAttr(TAG_KEYWORD, "job-media-sheets-completed")
        writeByte(TAG_END_OF_ATTRIBUTES)
    }.toByteArray()

    fun buildCancelJob(
        printerUri: String,
        jobId: Int,
        requestId: Int = 7,
        userName: String = "MiPrintMiuix",
    ): ByteArray = BufferWriter().apply {
        writeHeader(OP_CANCEL_JOB, requestId, printerUri)
        writeIntAttr(TAG_INTEGER, "job-id", jobId)
        writeStringAttr(TAG_NAME_WITHOUT_LANG, "requesting-user-name", userName)
        writeByte(TAG_END_OF_ATTRIBUTES)
    }.toByteArray()

    fun parseResponse(data: ByteArray): Result<IppResponse> = runCatching {
        require(data.size >= 8) { "IPP 响应长度不足 (${data.size} bytes)" }
        val major = data[0].toInt() and 0xFF
        val minor = data[1].toInt() and 0xFF
        val statusCode = ((data[2].toInt() and 0xFF) shl 8) or (data[3].toInt() and 0xFF)
        val requestId = readInt(data, 4)
        var pos = 8
        val attrs = linkedMapOf<String, MutableList<Any>>()
        var lastAttrName: String? = null

        while (pos < data.size) {
            val tag = data[pos++].toInt() and 0xFF
            if (tag == TAG_END_OF_ATTRIBUTES) break
            if (tag in 0x00..0x0F) {
                lastAttrName = null
                continue
            }
            if (pos + 2 > data.size) break
            val nameLen = readShort(data, pos)
            pos += 2
            val name = if (nameLen > 0) {
                require(pos + nameLen <= data.size) { "IPP 属性名越界" }
                val s = data.decodeToString(pos, pos + nameLen)
                pos += nameLen
                lastAttrName = s
                s
            } else {
                lastAttrName
            }
            if (pos + 2 > data.size) break
            val valLen = readShort(data, pos)
            pos += 2
            require(pos + valLen <= data.size) { "IPP 属性值越界" }
            val value: Any? = when (tag) {
                TAG_INTEGER, TAG_ENUM -> if (valLen == 4) readInt(data, pos) else null
                TAG_BOOLEAN -> if (valLen >= 1) (data[pos].toInt() != 0) else false
                TAG_TEXT_WITHOUT_LANG,
                TAG_NAME_WITHOUT_LANG,
                TAG_KEYWORD,
                TAG_URI,
                TAG_URI_SCHEME,
                TAG_CHARSET,
                TAG_NATURAL_LANGUAGE,
                TAG_MIME_MEDIA_TYPE,
                TAG_OCTET_STRING,
                -> data.decodeToString(pos, pos + valLen)
                TAG_TEXT_WITH_LANG, TAG_NAME_WITH_LANG -> decodeStringWithLang(data, pos, valLen)
                TAG_RESOLUTION -> if (valLen == 9) "${readInt(data, pos)}x${readInt(data, pos + 4)}" else null
                TAG_RANGE_OF_INTEGER -> if (valLen == 8) "${readInt(data, pos)}..${readInt(data, pos + 4)}" else null
                TAG_UNSUPPORTED, TAG_UNKNOWN, TAG_NO_VALUE -> null
                else -> data.decodeToString(pos, pos + valLen)
            }
            pos += valLen
            if (name != null && value != null) {
                attrs.getOrPut(name) { mutableListOf() }.add(value)
            }
        }

        IppResponse(
            versionMajor = major,
            versionMinor = minor,
            statusCode = statusCode,
            requestId = requestId,
            attributes = attrs,
        )
    }

    fun mapPrinterState(ippState: Int?, reasons: List<String>): PrinterRunState {
        val joined = reasons.joinToString(" ").lowercase()
        return when {
            "media-jam" in joined || "paper-jam" in joined -> PrinterRunState.PAPER_JAM
            "media-empty" in joined || "media-needed" in joined -> PrinterRunState.OUT_OF_PAPER
            "door-open" in joined || "cover-open" in joined -> PrinterRunState.COVER_OPEN
            "toner-empty" in joined || "marker-supply-empty" in joined || "ink-empty" in joined -> PrinterRunState.OUT_OF_INK
            "toner-low" in joined || "marker-supply-low" in joined -> PrinterRunState.LOW_INK
            ippState == 4 -> PrinterRunState.PRINTING
            ippState == 5 -> PrinterRunState.PAUSED
            ippState == 3 -> PrinterRunState.IDLE
            else -> PrinterRunState.IDLE
        }
    }

    fun parseSupportedQualities(response: IppResponse): List<PrintQuality> =
        response.allInts("print-quality-supported")
            .mapNotNull { value -> PrintQuality.entries.firstOrNull { it.ippValue == value } }
            .distinct()

    private fun decodeStringWithLang(data: ByteArray, start: Int, len: Int): String? {
        if (len < 4) return null
        val langLen = readShort(data, start)
        val textLenOffset = start + 2 + langLen
        if (textLenOffset + 2 > start + len) return null
        val textLen = readShort(data, textLenOffset)
        val textStart = textLenOffset + 2
        if (textStart + textLen > start + len) return null
        return data.decodeToString(textStart, textStart + textLen)
    }

    private fun readShort(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)

    private fun readInt(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 24) or
            ((data[offset + 1].toInt() and 0xFF) shl 16) or
            ((data[offset + 2].toInt() and 0xFF) shl 8) or
            (data[offset + 3].toInt() and 0xFF)

    val DEFAULT_PRINTER_ATTRS = listOf(
        "printer-name",
        "printer-make-and-model",
        "printer-info",
        "printer-state",
        "printer-state-reasons",
        "printer-firmware-string-version",
        "document-format-supported",
        "print-quality-supported",
        "print-color-mode-supported",
        "media-supported",
        "marker-names",
        "marker-levels",
        "marker-colors",
        "marker-types",
        "printer-more-info",
    )
}
