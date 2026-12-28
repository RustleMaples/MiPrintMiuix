package io.rustlemaples.miprint.document

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DocumentParsersTest {
    @Test
    fun parseDocxExtractsHeadingStyledParagraphAndTable() {
        val docXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p>
                  <w:pPr><w:pStyle w:val="Heading1"/><w:jc w:val="center"/></w:pPr>
                  <w:r><w:t>打印测试报告</w:t></w:r>
                </w:p>
                <w:p>
                  <w:r><w:rPr><w:b/></w:rPr><w:t>正文第一段：</w:t></w:r>
                  <w:r><w:t>支持 DOCX 排版。</w:t></w:r>
                </w:p>
                <w:tbl>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>项目</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>状态</w:t></w:r></w:p></w:tc>
                  </w:tr>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>双面打印</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>已支持</w:t></w:r></w:p></w:tc>
                  </w:tr>
                </w:tbl>
              </w:body>
            </w:document>
        """.trimIndent()
        val zipBytes = createSimpleZip(mapOf("word/document.xml" to docXml.encodeToByteArray()))
        val parsed = DocxParser.parse(zipBytes, "report.docx").getOrThrow()
        assertEquals("DOCX", parsed.formatLabel)
        assertTrue(parsed.blocks.any { it is DocBlock.Heading && it.text == "打印测试报告" && it.align == TextAlignKind.CENTER })
        val para = parsed.blocks.filterIsInstance<DocBlock.Paragraph>().first()
        assertTrue(para.runs.first().bold)
        assertTrue("支持 DOCX 排版" in para.plainText)
        val table = parsed.blocks.filterIsInstance<DocBlock.Table>().first()
        assertEquals(2, table.rows.size)
        assertEquals("已支持", table.rows[1][1])
    }

    @Test
    fun parseLegacyDocHandlesRtfUnicodeAndHtml() {
        val rtf = """{\rtf1\ansi{\fonttbl{\f0 Arial;}}\u23567?\u31859?\u25171?\u21360?\par Hello RTF}"""
        val rtfParsed = LegacyDocParser.parse(rtf.encodeToByteArray(), "note.doc").getOrThrow()
        val joined = rtfParsed.blocks.filterIsInstance<DocBlock.Paragraph>().joinToString("\n") { it.plainText }
        assertTrue("小米打印" in joined)
        assertTrue("Hello RTF" in joined)

        val htmlDoc = "<html><body><h1>标题</h1><p>微信转发的 HTML-DOC 内容</p></body></html>"
        val htmlParsed = LegacyDocParser.parse(htmlDoc.encodeToByteArray(), "web.doc").getOrThrow()
        val htmlText = htmlParsed.blocks.filterIsInstance<DocBlock.Paragraph>().joinToString("\n") { it.plainText }
        assertTrue("标题" in htmlText)
        assertTrue("微信转发的 HTML-DOC 内容" in htmlText)
    }

    @Test
    fun parseLegacyDocExtractsBinaryOle2WordPieceTableCjk() {
        val ole2 = buildMinimalOle2Doc("小米打印 OLE2 测试文档")
        val parsed = LegacyDocParser.parse(ole2, "legacy.doc").getOrThrow()
        assertEquals("DOC", parsed.formatLabel)
        val text = parsed.blocks.filterIsInstance<DocBlock.Paragraph>().joinToString("") { it.plainText }
        assertTrue("小米打印 OLE2 测试文档" in text, "Extracted text was: '$text'")
    }

    @Test
    fun parseXlsxAndPptxAndMarkdownText() {
        val shared = """<sst><si><t>姓名</t></si><si><t>张三</t></si></sst>"""
        val sheet = """<worksheet><sheetData><row><c t="s"><v>0</v></c><c><v>98</v></c></row><row><c t="s"><v>1</v></c><c><v>100</v></c></row></sheetData></worksheet>"""
        val xlsx = createSimpleZip(
            mapOf(
                "xl/sharedStrings.xml" to shared.encodeToByteArray(),
                "xl/worksheets/sheet1.xml" to sheet.encodeToByteArray(),
            ),
        )
        val parsedXlsx = OfficeMiscParsers.parseXlsx(xlsx, "scores.xlsx").getOrThrow()
        val table = parsedXlsx.blocks.filterIsInstance<DocBlock.Table>().first()
        assertEquals("姓名", table.rows[0][0])
        assertEquals("100", table.rows[1][1])

        val slide1 = """<p:sld><a:p><a:r><a:t>第一张幻灯片</a:t></a:r></a:p></p:sld>"""
        val slide2 = """<p:sld><a:p><a:r><a:t>第二张幻灯片</a:t></a:r></a:p></p:sld>"""
        val pptx = createSimpleZip(
            mapOf(
                "ppt/slides/slide1.xml" to slide1.encodeToByteArray(),
                "ppt/slides/slide2.xml" to slide2.encodeToByteArray(),
            ),
        )
        val parsedPptx = OfficeMiscParsers.parsePptx(pptx, "deck.pptx").getOrThrow()
        assertTrue(parsedPptx.blocks.any { it == DocBlock.PageBreak })
        assertTrue(parsedPptx.blocks.filterIsInstance<DocBlock.Paragraph>().any { "第二张幻灯片" in it.plainText })

        val md = "# 标题\n- 要点一\n正文段落".encodeToByteArray()
        val parsedMd = OfficeMiscParsers.parsePlainText(md, "note.md", "MD").getOrThrow()
        assertTrue(parsedMd.blocks.any { it is DocBlock.Heading && it.text == "标题" })
        assertTrue(parsedMd.blocks.any { it is DocBlock.Paragraph && it.bulletPrefix == "• " })
    }

    /**
     * Builds a stored (uncompressed) valid ZIP archive in pure Kotlin for host tests.
     */
    private fun createSimpleZip(entries: Map<String, ByteArray>): ByteArray {
        val local = mutableListOf<Byte>()
        val central = mutableListOf<Byte>()
        fun MutableList<Byte>.u16(v: Int) { add((v and 0xFF).toByte()); add(((v ushr 8) and 0xFF).toByte()) }
        fun MutableList<Byte>.u32(v: Int) { u16(v); u16(v ushr 16) }

        for ((name, data) in entries) {
            val nameBytes = name.encodeToByteArray()
            val offset = local.size
            val crc = crc32(data)
            // Local file header
            local.u32(0x04034b50)
            local.u16(20); local.u16(0); local.u16(0)
            local.u16(0); local.u16(0)
            local.u32(crc); local.u32(data.size); local.u32(data.size)
            local.u16(nameBytes.size); local.u16(0)
            local.addAll(nameBytes.toList())
            local.addAll(data.toList())
            // Central directory entry
            central.u32(0x02014b50)
            central.u16(20); central.u16(20); central.u16(0); central.u16(0)
            central.u16(0); central.u16(0)
            central.u32(crc); central.u32(data.size); central.u32(data.size)
            central.u16(nameBytes.size); central.u16(0); central.u16(0)
            central.u16(0); central.u16(0); central.u32(0); central.u32(offset)
            central.addAll(nameBytes.toList())
        }
        val cdOffset = local.size
        local.addAll(central)
        local.u32(0x06054b50)
        local.u16(0); local.u16(0)
        local.u16(entries.size); local.u16(entries.size)
        local.u32(central.size); local.u32(cdOffset); local.u16(0)
        return local.toByteArray()
    }

    private fun crc32(data: ByteArray): Int {
        var crc = 0xFFFFFFFF.toInt()
        for (b in data) {
            crc = crc xor (b.toInt() and 0xFF)
            repeat(8) {
                crc = if ((crc and 1) != 0) (crc ushr 1) xor 0xEDB88320.toInt() else crc ushr 1
            }
        }
        return crc xor 0xFFFFFFFF.toInt()
    }

    /**
     * Constructs a minimal valid OLE2 CFBF v3 Word 97-2003 document containing a UTF-16LE CJK
     * Piece Table inside 0Table (large streams >= 4096 bytes to avoid MiniFAT complexity).
     */
    private fun buildMinimalOle2Doc(text: String): ByteArray {
        val sectorSize = 512
        fun putU16(buf: ByteArray, off: Int, v: Int) {
            buf[off] = (v and 0xFF).toByte()
            buf[off + 1] = ((v ushr 8) and 0xFF).toByte()
        }
        fun putU32(buf: ByteArray, off: Int, v: Int) {
            buf[off] = (v and 0xFF).toByte()
            buf[off + 1] = ((v ushr 8) and 0xFF).toByte()
            buf[off + 2] = ((v ushr 16) and 0xFF).toByte()
            buf[off + 3] = ((v ushr 24) and 0xFF).toByte()
        }
        fun putUtf16(buf: ByteArray, off: Int, s: String) {
            s.forEachIndexed { idx, ch -> putU16(buf, off + idx * 2, ch.code) }
        }

        val textOffsetInWordDoc = 0x0800
        val wordDoc = ByteArray(4096)
        putU16(wordDoc, 0x000A, 0x0000) // fWhichTblStm = 0 -> 0Table
        putU16(wordDoc, 0x0020, 0) // csw = 0
        putU16(wordDoc, 0x0022, 0) // cslw = 0
        putU16(wordDoc, 0x0024, 34) // cbRgFcLcb = 34
        val fcClxOff = 0x0026 + 33 * 8
        val clxLen = 1 + 4 + (8 + 8) // Pcdt(0x02) + lcb(16) + 2 CPs(8) + 1 PCD(8)
        putU32(wordDoc, fcClxOff, 0) // fcClx = 0
        putU32(wordDoc, fcClxOff + 4, clxLen) // lcbClx
        putUtf16(wordDoc, textOffsetInWordDoc, text)

        val tableStream = ByteArray(4096)
        tableStream[0] = 0x02 // clxt = Pcdt
        putU32(tableStream, 1, 16) // lcb = 4*(1+1) + 8*1
        putU32(tableStream, 5, 0) // CP[0] = 0
        putU32(tableStream, 9, text.length) // CP[1] = len
        putU32(tableStream, 15, textOffsetInWordDoc) // fc (bit 30 = 0 => UTF-16LE)

        // Sector layout: 0=FAT, 1=Dir, 2..9=WordDocument(8 secs), 10..17=0Table(8 secs)
        val totalSectors = 18
        val header = ByteArray(sectorSize)
        val magic = byteArrayOf(
            0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
            0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte(),
        )
        magic.copyInto(header, 0)
        putU16(header, 0x1C, 0xFFFE) // ByteOrder
        putU16(header, 0x1E, 9) // sectorShift = 512
        putU16(header, 0x20, 6) // miniSectorShift = 64
        putU32(header, 0x2C, 1) // numFatSectors = 1
        putU32(header, 0x30, 1) // firstDirSector = 1
        putU32(header, 0x38, 4096) // miniStreamCutoff
        putU32(header, 0x3C, -2) // firstMiniFat = ENDOFCHAIN
        putU32(header, 0x44, -2) // firstDifat = ENDOFCHAIN
        putU32(header, 0x4C, 0) // DIFAT[0] = sector 0
        for (i in 1 until 109) putU32(header, 0x4C + i * 4, -1)

        val fat = ByteArray(sectorSize)
        for (i in 0 until sectorSize / 4) putU32(fat, i * 4, -1)
        putU32(fat, 0, -3) // FATSECT
        putU32(fat, 1, -2) // Dir end
        for (s in 2 until 9) putU32(fat, s * 4, s + 1)
        putU32(fat, 9 * 4, -2)
        for (s in 10 until 17) putU32(fat, s * 4, s + 1)
        putU32(fat, 17 * 4, -2)

        val dir = ByteArray(sectorSize)
        fun writeDir(idx: Int, name: String, type: Int, startSec: Int, size: Int) {
            val base = idx * 128
            putUtf16(dir, base, name)
            putU16(dir, base + 0x40, (name.length + 1) * 2)
            dir[base + 0x42] = type.toByte()
            putU32(dir, base + 0x74, startSec)
            putU32(dir, base + 0x78, size)
        }
        writeDir(0, "Root Entry", 5, -2, 0)
        writeDir(1, "WordDocument", 2, 2, wordDoc.size)
        writeDir(2, "0Table", 2, 10, tableStream.size)

        val result = ByteArray((totalSectors + 1) * sectorSize)
        header.copyInto(result, 0)
        fat.copyInto(result, 1 * sectorSize)
        dir.copyInto(result, 2 * sectorSize)
        wordDoc.copyInto(result, 3 * sectorSize)
        tableStream.copyInto(result, 11 * sectorSize)
        return result
    }
}
