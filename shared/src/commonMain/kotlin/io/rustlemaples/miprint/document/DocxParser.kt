package io.rustlemaples.miprint.document

/**
 * Pure-Kotlin OOXML (.docx) parser extracting headings, styled runs (bold/italic/underline),
 * alignment, bulleted items, tables, page breaks, and embedded images from word/document.xml.
 */
object DocxParser {
    private val BODY_ELEMENT_REGEX = Regex("""<(w:tbl|w:p)(?:\s[^>]*)?>([\s\S]*?)</\1>""")
    private val RUN_REGEX = Regex("""<w:r(?:\s[^>]*)?>([\s\S]*?)</w:r>""")
    private val TEXT_REGEX = Regex("""<w:t(?:\s[^>]*)?>([\s\S]*?)</w:t>""")
    private val REL_REGEX = Regex("""<Relationship\s+([^>]*)/?>""")
    private val BLIP_REGEX = Regex("""r:(?:embed|link)\s*=\s*"([^"]+)"""")
    private val P_STYLE_REGEX = Regex("""<w:pStyle\s+[^>]*w:val="([^"]+)"""")
    private val JC_REGEX = Regex("""<w:jc\s+[^>]*w:val="([^"]+)"""")
    private val BR_PAGE_REGEX = Regex("""<w:br\s+[^>]*w:type="page"""")

    fun parse(bytes: ByteArray, fallbackTitle: String = "文档"): Result<ParsedDocument> = runCatching {
        val entries = readZipEntries(bytes)
        val docXml = entries["word/document.xml"]?.decodeToString()
            ?: error("DOCX 文件缺少 word/document.xml")
        val relsXml = entries["word/_rels/document.xml.rels"]?.decodeToString().orEmpty()
        val imageMap = parseImageRelationships(relsXml, entries)

        val bodyXml = Regex("""<w:body(?:\s[^>]*)?>([\s\S]*?)</w:body>""")
            .find(docXml)?.groupValues?.get(1) ?: docXml

        val blocks = mutableListOf<DocBlock>()
        for (match in BODY_ELEMENT_REGEX.findAll(bodyXml)) {
            val tag = match.groupValues[1]
            val inner = match.groupValues[2]
            if (tag == "w:tbl") {
                val rows = parseTableRows(inner)
                if (rows.isNotEmpty()) {
                    blocks += DocBlock.Table(rows)
                }
            } else {
                parseParagraphBlocks(inner, imageMap, blocks)
            }
        }

        ParsedDocument(
            title = fallbackTitle,
            formatLabel = "DOCX",
            blocks = blocks,
        )
    }

    private fun parseImageRelationships(
        relsXml: String,
        entries: Map<String, ByteArray>,
    ): Map<String, ByteArray> {
        if (relsXml.isBlank()) return emptyMap()
        val result = linkedMapOf<String, ByteArray>()
        for (m in REL_REGEX.findAll(relsXml)) {
            val attrs = m.groupValues[1]
            val id = xmlAttrValue(attrs, "Id") ?: continue
            val target = xmlAttrValue(attrs, "Target") ?: continue
            val type = xmlAttrValue(attrs, "Type").orEmpty()
            if ("image" !in type.lowercase() && !target.startsWith("media/")) continue
            val normalized = when {
                target.startsWith("/") -> target.trimStart('/')
                target.startsWith("word/") -> target
                else -> "word/${target.removePrefix("./")}"
            }
            entries[normalized]?.let { result[id] = it }
        }
        return result
    }

    private fun parseParagraphBlocks(
        pXml: String,
        imageMap: Map<String, ByteArray>,
        out: MutableList<DocBlock>,
    ) {
        val pPr = Regex("""<w:pPr(?:\s[^>]*)?>([\s\S]*?)</w:pPr>""").find(pXml)?.groupValues?.get(1).orEmpty()
        val styleVal = P_STYLE_REGEX.find(pPr)?.groupValues?.get(1).orEmpty()
        val align = when (JC_REGEX.find(pPr)?.groupValues?.get(1)?.lowercase()) {
            "center" -> TextAlignKind.CENTER
            "right", "end" -> TextAlignKind.END
            else -> TextAlignKind.START
        }
        val isBullet = "<w:numPr" in pPr
        val hasPageBreakBefore = "<w:pageBreakBefore" in pPr
        if (hasPageBreakBefore && out.isNotEmpty() && out.last() != DocBlock.PageBreak) {
            out += DocBlock.PageBreak
        }

        val runs = mutableListOf<TextRun>()
        var pendingPageBreak = false

        for (rm in RUN_REGEX.findAll(pXml)) {
            val rXml = rm.groupValues[1]
            if (BR_PAGE_REGEX.containsMatchIn(rXml)) {
                pendingPageBreak = true
            }
            // Embedded image inside run
            val blipId = BLIP_REGEX.find(rXml)?.groupValues?.get(1)
            if (blipId != null) {
                val imgBytes = imageMap[blipId]
                if (imgBytes != null) {
                    flushParagraph(runs, styleVal, align, isBullet, out)
                    out += DocBlock.ImageBlock(imgBytes)
                }
            }
            val rPr = Regex("""<w:rPr(?:\s[^>]*)?>([\s\S]*?)</w:rPr>""").find(rXml)?.groupValues?.get(1).orEmpty()
            val bold = hasToggleProp(rPr, "b")
            val italic = hasToggleProp(rPr, "i")
            val underline = Regex("""<w:u(?:\s[^>]*)?/?>""").find(rPr)?.let { u ->
                !u.value.contains("""w:val="none"""")
            } ?: false

            val sb = StringBuilder()
            // Preserve tabs and line breaks inside runs
            val tokenRegex = Regex("""<w:t(?:\s[^>]*)?>([\s\S]*?)</w:t>|<w:tab\s*/>|<w:br\s*/>""")
            for (tm in tokenRegex.findAll(rXml)) {
                val raw = tm.value
                when {
                    raw.startsWith("<w:tab") -> sb.append("    ")
                    raw.startsWith("<w:br") -> sb.append("\n")
                    else -> sb.append(unescapeXmlEntities(tm.groupValues[1]))
                }
            }
            if (sb.isEmpty()) {
                for (tm in TEXT_REGEX.findAll(rXml)) {
                    sb.append(unescapeXmlEntities(tm.groupValues[1]))
                }
            }
            if (sb.isNotEmpty()) {
                runs += TextRun(sb.toString(), bold = bold, italic = italic, underline = underline)
            }
        }

        flushParagraph(runs, styleVal, align, isBullet, out)
        if (pendingPageBreak) {
            out += DocBlock.PageBreak
        }
    }

    private fun flushParagraph(
        runs: MutableList<TextRun>,
        styleVal: String,
        align: TextAlignKind,
        isBullet: Boolean,
        out: MutableList<DocBlock>,
    ) {
        if (runs.isEmpty()) return
        val fullText = runs.joinToString("") { it.text }.trim()
        if (fullText.isEmpty()) {
            runs.clear()
            return
        }
        val headingLevel = parseHeadingLevel(styleVal)
        if (headingLevel != null) {
            out += DocBlock.Heading(level = headingLevel, text = fullText, align = align)
        } else {
            out += DocBlock.Paragraph(
                runs = runs.toList(),
                align = align,
                bulletPrefix = if (isBullet) "• " else null,
            )
        }
        runs.clear()
    }

    private fun parseHeadingLevel(styleVal: String): Int? {
        val lower = styleVal.lowercase()
        return when {
            lower == "title" -> 1
            lower == "subtitle" -> 2
            lower.startsWith("heading") -> lower.removePrefix("heading").trim().toIntOrNull()?.coerceIn(1, 3) ?: 1
            else -> Regex("""^h([1-3])$""").find(lower)?.groupValues?.get(1)?.toIntOrNull()
        }
    }

    private fun hasToggleProp(rPr: String, tag: String): Boolean {
        val match = Regex("""<w:$tag(?:\s+w:val="([^"]*)")?\s*/>""").find(rPr) ?: return false
        val value = match.groupValues[1].lowercase()
        return value.isEmpty() || value == "true" || value == "1" || value == "on"
    }

    private fun parseTableRows(tblXml: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        for (trMatch in Regex("""<w:tr(?:\s[^>]*)?>([\s\S]*?)</w:tr>""").findAll(tblXml)) {
            val cells = mutableListOf<String>()
            for (tcMatch in Regex("""<w:tc(?:\s[^>]*)?>([\s\S]*?)</w:tc>""").findAll(trMatch.groupValues[1])) {
                val cellTexts = mutableListOf<String>()
                for (pMatch in Regex("""<w:p(?:\s[^>]*)?>([\s\S]*?)</w:p>""").findAll(tcMatch.groupValues[1])) {
                    val text = TEXT_REGEX.findAll(pMatch.groupValues[1])
                        .joinToString("") { unescapeXmlEntities(it.groupValues[1]) }
                        .trim()
                    if (text.isNotEmpty()) cellTexts += text
                }
                cells += cellTexts.joinToString("\n")
            }
            if (cells.any { it.isNotBlank() }) {
                rows += cells
            }
        }
        return rows
    }
}
