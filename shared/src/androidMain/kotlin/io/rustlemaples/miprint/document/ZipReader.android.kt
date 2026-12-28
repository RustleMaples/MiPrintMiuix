package io.rustlemaples.miprint.document

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream

actual fun readZipEntries(bytes: ByteArray): Map<String, ByteArray> {
    val entries = linkedMapOf<String, ByteArray>()
    ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
            if (!entry.isDirectory) {
                val baos = ByteArrayOutputStream()
                val buf = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val read = zis.read(buf)
                    if (read < 0) break
                    total += read
                    if (total > 32 * 1024 * 1024) break // guard zip bombs
                    baos.write(buf, 0, read)
                }
                entries[entry.name.replace('\\', '/')] = baos.toByteArray()
            }
            zis.closeEntry()
            entry = zis.nextEntry
        }
    }
    return entries
}

actual fun decodeTextAuto(bytes: ByteArray): String {
    if (bytes.isEmpty()) return ""
    // Check BOM first
    if (bytes.size >= 3 && (bytes[0].toInt() and 0xFF) == 0xEF &&
        (bytes[1].toInt() and 0xFF) == 0xBB && (bytes[2].toInt() and 0xFF) == 0xBF
    ) {
        return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    }
    if (bytes.size >= 2 && (bytes[0].toInt() and 0xFF) == 0xFF && (bytes[1].toInt() and 0xFF) == 0xFE) {
        return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
    }
    if (bytes.size >= 2 && (bytes[0].toInt() and 0xFF) == 0xFE && (bytes[1].toInt() and 0xFF) == 0xFF) {
        return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
    }
    // Strict UTF-8 check; fall back to GB18030 for legacy Chinese TXT/CSV/RTF
    val utf8 = runCatching {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    }.getOrNull()
    if (utf8 != null) return utf8
    return runCatching {
        String(bytes, Charset.forName("GB18030"))
    }.getOrElse {
        String(bytes, Charsets.UTF_8)
    }
}
