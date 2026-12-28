package io.rustlemaples.miprint.document

/**
 * Pure-Kotlin legacy .doc parser supporting all real-world formats saved with a .doc extension:
 * 1. Misnamed OOXML (.docx) files (PK 03 04) -> delegates to DocxParser
 * 2. RTF files ({\rtf...) -> handles \uN Unicode (CJK), \'xx hex bytes, \par, \line, \tab
 * 3. HTML/XML saved as .doc -> extracts clean headings, paragraphs, and table cells
 * 4. Binary OLE2 CFBF Word 97-2003 (.doc) -> reads FAT/DIFAT/MiniFAT, WordDocument + 0Table/1Table,
 *    and decodes FIB Piece Table (Clx -> Pcdt -> PlcPcd) for both CP1252 and UTF-16LE CJK runs.
 */
object LegacyDocParser {
    private val OLE2_MAGIC = byteArrayOf(
        0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
        0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte(),
    )

    fun parse(bytes: ByteArray, fallbackTitle: String = "文档"): Result<ParsedDocument> = runCatching {
        require(bytes.isNotEmpty()) { "文档内容为空" }

        // 1. Misnamed DOCX (ZIP magic PK\x03\x04)
        if (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()
        ) {
            return DocxParser.parse(bytes, fallbackTitle)
        }

        // 2. RTF saved as .doc / .rtf
        val head = bytes.copyOfRange(0, minOf(64, bytes.size)).decodeToString().trimStart()
        if (head.startsWith("{\\rtf", ignoreCase = true)) {
            return@runCatching parseRtf(decodeTextAuto(bytes), fallbackTitle)
        }

        // 3. HTML saved as .doc
        val headLower = head.lowercase()
        if (headLower.startsWith("<html") || headLower.startsWith("<!doctype html") ||
            headLower.startsWith("<?xml") || "<body" in headLower
        ) {
            return@runCatching parseHtmlDoc(decodeTextAuto(bytes), fallbackTitle)
        }

        // 4. Genuine OLE2 Compound File Binary Format (Word 97-2003 .doc)
        if (bytes.size >= 512 && OLE2_MAGIC.indices.all { bytes[it] == OLE2_MAGIC[it] }) {
            val extracted = extractOle2WordText(bytes)
            if (extracted.isNotBlank()) {
                return@runCatching textToParsedDocument(extracted, fallbackTitle, "DOC")
            }
        }

        // Fallback: try plain text auto-decode
        val plain = decodeTextAuto(bytes).replace("\u0000", "").trim()
        require(plain.isNotBlank()) { "暂无法识别此 DOC 文件格式，请尝试另存为 DOCX 或 PDF" }
        textToParsedDocument(plain, fallbackTitle, "DOC")
    }

    internal fun parseRtf(rtf: String, title: String): ParsedDocument {
        val skipGroups = setOf(
            "fonttbl", "colortbl", "stylesheet", "info", "pict", "object",
            "header", "footer", "headerl", "headerr", "footerl", "footerr",
            "pntext", "listtable", "listoverridetable", "revtbl", "rsidtbl", "theme",
        )
        val out = StringBuilder()
        var i = 0
        var depth = 0
        var skipDepth = Int.MAX_VALUE
        var ucSkipCount = 1
        var pendingSkip = 0
        val hexBytes = mutableListOf<Byte>()

        fun flushHex() {
            if (hexBytes.isNotEmpty()) {
                out.append(decodeTextAuto(hexBytes.toByteArray()))
                hexBytes.clear()
            }
        }

        while (i < rtf.length) {
            val ch = rtf[i]
            when (ch) {
                '{' -> {
                    flushHex()
                    depth++
                    i++
                    if (skipDepth == Int.MAX_VALUE && i < rtf.length && rtf[i] == '\\') {
                        val ctrlStart = i + 1
                        var j = ctrlStart
                        if (j < rtf.length && rtf[j] == '*') {
                            skipDepth = depth
                            i = j + 1
                            continue
                        }
                        while (j < rtf.length && rtf[j].isLetter()) j++
                        val word = rtf.substring(ctrlStart, j)
                        if (word in skipGroups) {
                            skipDepth = depth
                        }
                    }
                }
                '}' -> {
                    flushHex()
                    if (depth == skipDepth) skipDepth = Int.MAX_VALUE
                    depth = (depth - 1).coerceAtLeast(0)
                    i++
                }
                '\\' -> {
                    i++
                    if (i >= rtf.length) break
                    val next = rtf[i]
                    if (next == '\'' && i + 2 < rtf.length) {
                        val hex = rtf.substring(i + 1, i + 3).toIntOrNull(16)
                        i += 3
                        if (pendingSkip > 0) {
                            pendingSkip--
                        } else if (depth < skipDepth && hex != null) {
                            hexBytes += hex.toByte()
                        }
                    } else if (next == '\\' || next == '{' || next == '}') {
                        flushHex()
                        if (depth < skipDepth) out.append(next)
                        i++
                    } else if (next == '~') {
                        flushHex()
                        if (depth < skipDepth) out.append(' ')
                        i++
                    } else if (next == '-') {
                        i++
                    } else {
                        flushHex()
                        val wordStart = i
                        while (i < rtf.length && rtf[i].isLetter()) i++
                        val word = rtf.substring(wordStart, i)
                        val numStart = i
                        if (i < rtf.length && (rtf[i] == '-' || rtf[i].isDigit())) {
                            i++
                            while (i < rtf.length && rtf[i].isDigit()) i++
                        }
                        val param = rtf.substring(numStart, i).toIntOrNull()
                        if (i < rtf.length && rtf[i] == ' ') i++
                        if (depth < skipDepth) {
                            when (word) {
                                "par", "line", "row" -> out.append('\n')
                                "tab", "cell" -> out.append('\t')
                                "page" -> out.append("\n\u000C\n")
                                "uc" -> if (param != null) ucSkipCount = param.coerceAtLeast(0)
                                "u" -> if (param != null) {
                                    val cp = if (param < 0) param + 65536 else param
                                    out.append(codePointToString(cp))
                                    pendingSkip = ucSkipCount
                                }
                            }
                        }
                    }
                }
                '\r', '\n' -> i++
                else -> {
                    flushHex()
                    if (pendingSkip > 0) {
                        pendingSkip--
                    } else if (depth < skipDepth) {
                        out.append(ch)
                    }
                    i++
                }
            }
        }
        flushHex()
        return textToParsedDocument(out.toString(), title, "RTF/DOC")
    }

    internal fun parseHtmlDoc(html: String, title: String): ParsedDocument {
        val cleaned = html
            .replace(Regex("""<script[\s\S]*?</script>""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""<style[\s\S]*?</style>""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</(p|div|h[1-6]|tr|li)>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</(td|th)>""", RegexOption.IGNORE_CASE), "\t")
            .replace(Regex("""<[^>]+>"""), "")
        return textToParsedDocument(unescapeXmlEntities(cleaned), title, "HTML/DOC")
    }

    internal fun extractOle2WordText(bytes: ByteArray): String {
        val cfbf = Ole2Reader(bytes)
        val wordDoc = cfbf.readStream("WordDocument") ?: return ""
        if (wordDoc.size < 0x01AA) return ""

        val flags = u16(wordDoc, 0x000A)
        val usesTable1 = (flags and 0x0200) != 0
        val tableName = if (usesTable1) "1Table" else "0Table"
        val tableStream = cfbf.readStream(tableName)
            ?: cfbf.readStream(if (usesTable1) "0Table" else "1Table")

        // FIB fcClx / lcbClx offsets (Word 97-2003, fibRgFcLcb97)
        val csw = u16(wordDoc, 0x0020)
        val fibRgWEnd = 0x0022 + csw * 2
        val cslw = if (fibRgWEnd + 2 <= wordDoc.size) u16(wordDoc, fibRgWEnd) else 0
        val fibRgLwEnd = fibRgWEnd + 2 + cslw * 4
        val cbRgFcLcb = if (fibRgLwEnd + 2 <= wordDoc.size) u16(wordDoc, fibRgLwEnd) else 0
        val fcLcbStart = fibRgLwEnd + 2

        val fcClxOffset = fcLcbStart + 33 * 8
        val (fcClx, lcbClx) = if (cbRgFcLcb > 33 && fcClxOffset + 8 <= wordDoc.size) {
            u32(wordDoc, fcClxOffset) to u32(wordDoc, fcClxOffset + 4)
        } else {
            u32(wordDoc, 0x01A2) to u32(wordDoc, 0x01A6)
        }

        if (tableStream != null && fcClx >= 0 && lcbClx > 0 && fcClx + lcbClx <= tableStream.size) {
            val fromPieces = decodePieceTable(wordDoc, tableStream, fcClx, lcbClx)
            if (fromPieces.isNotBlank()) {
                return cleanWordControlChars(fromPieces)
            }
        }

        // Fallback: try fibBase fcMin..fcMac directly
        val fcMin = u32(wordDoc, 0x0018)
        val fcMac = u32(wordDoc, 0x001C)
        if (fcMin in 0 until wordDoc.size && fcMac > fcMin && fcMac <= wordDoc.size) {
            val slice = wordDoc.copyOfRange(fcMin, fcMac)
            val txt = cleanWordControlChars(decodeTextAuto(slice))
            if (txt.isNotBlank()) return txt
        }
        return ""
    }

    private fun decodePieceTable(
        wordDoc: ByteArray,
        tableStream: ByteArray,
        fcClx: Int,
        lcbClx: Int,
    ): String {
        var pos = fcClx
        val end = fcClx + lcbClx
        // Skip optional Prc blocks (clxt == 0x01)
        while (pos < end && tableStream[pos].toInt() == 0x01) {
            if (pos + 3 > end) return ""
            val cbGrpprl = u16(tableStream, pos + 1)
            pos += 3 + cbGrpprl
        }
        // Expect Pcdt marker (clxt == 0x02)
        if (pos + 5 > end || tableStream[pos].toInt() != 0x02) return ""
        val lcb = u32(tableStream, pos + 1)
        pos += 5
        if (lcb < 12 || pos + lcb > tableStream.size) return ""
        // PlcPcd: (n+1) uint32 CPs followed by n 8-byte PCDs => lcb = 4*(n+1) + 8*n = 12*n + 4
        val pieceCount = (lcb - 4) / 12
        if (pieceCount <= 0) return ""

        val cps = IntArray(pieceCount + 1) { idx -> u32(tableStream, pos + idx * 4) }
        val pcdBase = pos + (pieceCount + 1) * 4
        val sb = StringBuilder()

        for (i in 0 until pieceCount) {
            val charCount = cps[i + 1] - cps[i]
            if (charCount <= 0) continue
            val fcRaw = u32Long(tableStream, pcdBase + i * 8 + 2)
            val compressed = (fcRaw and 0x40000000L) != 0L
            val fcMasked = (fcRaw and 0x3FFFFFFFL).toInt()
            if (compressed) {
                val start = fcMasked / 2
                val stop = (start + charCount).coerceAtMost(wordDoc.size)
                if (start in 0 until stop) {
                    val chunk = wordDoc.copyOfRange(start, stop)
                    sb.append(decodeCp1252(chunk))
                }
            } else {
                val byteLen = charCount * 2
                val start = fcMasked
                val stop = (start + byteLen).coerceAtMost(wordDoc.size)
                if (start in 0 until stop) {
                    var p = start
                    while (p + 1 < stop) {
                        val lo = wordDoc[p].toInt() and 0xFF
                        val hi = wordDoc[p + 1].toInt() and 0xFF
                        sb.append(((hi shl 8) or lo).toChar())
                        p += 2
                    }
                }
            }
        }
        return sb.toString()
    }

    private fun decodeCp1252(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            val ch = when (v) {
                0x80 -> '\u20AC'
                0x82 -> '\u201A'
                0x84 -> '\u201E'
                0x85 -> '\u2026'
                0x91 -> '\u2018'
                0x92 -> '\u2019'
                0x93 -> '\u201C'
                0x94 -> '\u201D'
                0x95 -> '\u2022'
                0x96 -> '\u2013'
                0x97 -> '\u2014'
                else -> v.toChar()
            }
            sb.append(ch)
        }
        return sb.toString()
    }

    private fun cleanWordControlChars(raw: String): String {
        val sb = StringBuilder(raw.length)
        var inFieldCode = false
        for (ch in raw) {
            when (ch.code) {
                0x0013 -> inFieldCode = true // field begin
                0x0014 -> inFieldCode = false // field separator
                0x0015 -> inFieldCode = false // field end
                0x000D, 0x000B -> if (!inFieldCode) sb.append('\n')
                0x000C -> if (!inFieldCode) sb.append("\n\u000C\n")
                0x0007 -> if (!inFieldCode) sb.append('\t') // table cell/row marker
                0x0009 -> if (!inFieldCode) sb.append('\t')
                0x0008, 0x0001 -> Unit // inline picture/drawn obj markers
                else -> if (!inFieldCode && (ch >= ' ' || ch == '\n')) sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun textToParsedDocument(text: String, title: String, label: String): ParsedDocument {
        val blocks = mutableListOf<DocBlock>()
        val normalized = text.replace("\r\n", "\n").replace("\r", "\n")
        for (lineRaw in normalized.split('\n')) {
            if ('\u000C' in lineRaw) {
                val parts = lineRaw.split('\u000C')
                parts.forEachIndexed { idx, part ->
                    val trimmed = part.trim()
                    if (trimmed.isNotEmpty()) {
                        blocks += DocBlock.Paragraph(listOf(TextRun(trimmed)))
                    }
                    if (idx < parts.lastIndex) blocks += DocBlock.PageBreak
                }
                continue
            }
            val line = lineRaw.trimEnd()
            if (line.isBlank()) continue
            blocks += DocBlock.Paragraph(listOf(TextRun(line)))
        }
        return ParsedDocument(title = title, formatLabel = label, blocks = blocks)
    }

    /**
     * Minimal OLE2 Compound File Binary Format reader (CFBF v3/v4).
     */
    private class Ole2Reader(private val data: ByteArray) {
        private val sectorShift = u16(data, 0x1E)
        private val sectorSize = 1 shl sectorShift
        private val miniSectorShift = u16(data, 0x20)
        private val miniSectorSize = 1 shl miniSectorShift
        private val firstDirSector = u32(data, 0x30)
        private val miniStreamCutoff = u32(data, 0x38)
        private val firstMiniFatSector = u32(data, 0x3C)
        private val numMiniFatSectors = u32(data, 0x40)
        private val firstDifatSector = u32(data, 0x44)
        private val numDifatSectors = u32(data, 0x48)

        private val fat: IntArray
        private val miniFat: IntArray
        private val dirEntries: List<DirEntry>
        private val rootMiniStream: ByteArray

        init {
            val fatSectors = mutableListOf<Int>()
            for (i in 0 until 109) {
                val s = u32(data, 0x4C + i * 4)
                if (s >= 0 && s != END_OF_CHAIN && s != FREE_SECT) fatSectors += s
            }
            var difatSec = firstDifatSector
            var difatRem = numDifatSectors
            val entriesPerSec = (sectorSize / 4) - 1
            while (difatRem > 0 && difatSec >= 0 && difatSec != END_OF_CHAIN) {
                val off = sectorOffset(difatSec)
                if (off + sectorSize > data.size) break
                for (i in 0 until entriesPerSec) {
                    val s = u32(data, off + i * 4)
                    if (s >= 0 && s != END_OF_CHAIN && s != FREE_SECT) fatSectors += s
                }
                difatSec = u32(data, off + entriesPerSec * 4)
                difatRem--
            }

            val fatList = ArrayList<Int>(fatSectors.size * (sectorSize / 4))
            for (sec in fatSectors) {
                val off = sectorOffset(sec)
                if (off + sectorSize > data.size) continue
                for (j in 0 until sectorSize step 4) {
                    fatList += u32(data, off + j)
                }
            }
            fat = fatList.toIntArray()

            val miniFatBytes = readChain(firstMiniFatSector, numMiniFatSectors.toLong() * sectorSize)
            miniFat = IntArray(miniFatBytes.size / 4) { idx -> u32(miniFatBytes, idx * 4) }

            val dirBytes = readChain(firstDirSector, Long.MAX_VALUE)
            val parsedDirs = mutableListOf<DirEntry>()
            var dOff = 0
            while (dOff + 128 <= dirBytes.size) {
                val nameLen = u16(dirBytes, dOff + 0x40)
                val objType = dirBytes[dOff + 0x42].toInt() and 0xFF
                val startSec = u32(dirBytes, dOff + 0x74)
                val streamSize = u32Long(dirBytes, dOff + 0x78) and 0xFFFFFFFFL
                if (objType != 0 && nameLen in 2..64) {
                    val sb = StringBuilder()
                    var p = dOff
                    val nameEnd = dOff + nameLen - 2
                    while (p + 1 < nameEnd) {
                        val c = u16(dirBytes, p).toChar()
                        if (c != '\u0000') sb.append(c)
                        p += 2
                    }
                    parsedDirs += DirEntry(sb.toString(), objType, startSec, streamSize)
                }
                dOff += 128
            }
            dirEntries = parsedDirs
            val root = dirEntries.firstOrNull { it.type == 5 }
            rootMiniStream = if (root != null && root.startSector >= 0 && root.size > 0) {
                readChain(root.startSector, root.size)
            } else {
                ByteArray(0)
            }
        }

        fun readStream(name: String): ByteArray? {
            val entry = dirEntries.firstOrNull { it.type == 2 && it.name.equals(name, ignoreCase = true) }
                ?: return null
            if (entry.size <= 0L) return ByteArray(0)
            return if (entry.size < miniStreamCutoff && rootMiniStream.isNotEmpty()) {
                readMiniChain(entry.startSector, entry.size.toInt())
            } else {
                readChain(entry.startSector, entry.size)
            }
        }

        private fun sectorOffset(sector: Int): Int = (sector + 1) * sectorSize

        private fun readChain(start: Int, maxLen: Long): ByteArray {
            if (start < 0 || start == END_OF_CHAIN) return ByteArray(0)
            val chunks = mutableListOf<ByteArray>()
            var total = 0L
            var sec = start
            var steps = 0
            while (sec >= 0 && sec != END_OF_CHAIN && sec != FREE_SECT && total < maxLen && steps < 200_000) {
                val off = sectorOffset(sec)
                if (off < 0 || off >= data.size) break
                val take = minOf(sectorSize.toLong(), (data.size - off).toLong(), maxLen - total).toInt()
                chunks += data.copyOfRange(off, off + take)
                total += take
                sec = if (sec < fat.size) fat[sec] else END_OF_CHAIN
                steps++
            }
            return joinChunks(chunks, total.toInt())
        }

        private fun readMiniChain(start: Int, length: Int): ByteArray {
            val chunks = mutableListOf<ByteArray>()
            var total = 0
            var sec = start
            var steps = 0
            while (sec >= 0 && sec != END_OF_CHAIN && total < length && steps < 200_000) {
                val off = sec * miniSectorSize
                if (off < 0 || off >= rootMiniStream.size) break
                val take = minOf(miniSectorSize, rootMiniStream.size - off, length - total)
                chunks += rootMiniStream.copyOfRange(off, off + take)
                total += take
                sec = if (sec < miniFat.size) miniFat[sec] else END_OF_CHAIN
                steps++
            }
            return joinChunks(chunks, total)
        }

        private fun joinChunks(chunks: List<ByteArray>, total: Int): ByteArray {
            val result = ByteArray(total)
            var p = 0
            for (c in chunks) {
                c.copyInto(result, p)
                p += c.size
            }
            return result
        }

        private data class DirEntry(
            val name: String,
            val type: Int,
            val startSector: Int,
            val size: Long,
        )

        companion object {
            const val END_OF_CHAIN = -2 // 0xFFFFFFFE
            const val FREE_SECT = -1 // 0xFFFFFFFF
        }
    }

    private fun u16(buf: ByteArray, off: Int): Int =
        (buf[off].toInt() and 0xFF) or ((buf[off + 1].toInt() and 0xFF) shl 8)

    private fun u32(buf: ByteArray, off: Int): Int =
        (buf[off].toInt() and 0xFF) or
            ((buf[off + 1].toInt() and 0xFF) shl 8) or
            ((buf[off + 2].toInt() and 0xFF) shl 16) or
            ((buf[off + 3].toInt() and 0xFF) shl 24)

    private fun u32Long(buf: ByteArray, off: Int): Long =
        u32(buf, off).toLong() and 0xFFFFFFFFL
}
