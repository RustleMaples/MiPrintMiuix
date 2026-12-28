package io.rustlemaples.miprint.document

/**
 * Pure-Kotlin parsers for .xlsx, .pptx, and plain-text (.txt / .md / .csv) documents.
 */
object OfficeMiscParsers {
    fun parseXlsx(bytes: ByteArray, fallbackTitle: String = "表格"): Result<ParsedDocument> = runCatching {
        val entries = readZipEntries(bytes)
        val sharedStrings = entries["xl/sharedStrings.xml"]?.decodeToString()
            ?.let(::parseSharedStrings)
            .orEmpty()

        val sheetEntries = entries.entries
            .filter { it.key.matches(Regex("""xl/worksheets/sheet\d+\.xml""")) }
            .sortedBy { Regex("""\d+""").find(it.key)?.value?.toIntOrNull() ?: 0 }
        require(sheetEntries.isNotEmpty()) { "XLSX 文件中未找到工作表" }

        val blocks = mutableListOf<DocBlock>()
        sheetEntries.forEachIndexed { idx, (_, data) ->
            if (idx > 0) blocks += DocBlock.PageBreak
            blocks += DocBlock.Heading(level = 2, text = "工作表 ${idx + 1}")
            val rows = parseSheetRows(data.decodeToString(), sharedStrings)
            if (rows.isNotEmpty()) {
                blocks += DocBlock.Table(rows)
            }
        }
        ParsedDocument(title = fallbackTitle, formatLabel = "XLSX", blocks = blocks)
    }

    fun parsePptx(bytes: ByteArray, fallbackTitle: String = "演示文稿"): Result<ParsedDocument> = runCatching {
        val entries = readZipEntries(bytes)
        val slideEntries = entries.entries
            .filter { it.key.matches(Regex("""ppt/slides/slide\d+\.xml""")) }
            .sortedBy { Regex("""\d+""").find(it.key)?.value?.toIntOrNull() ?: 0 }
        require(slideEntries.isNotEmpty()) { "PPTX 文件中未找到幻灯片" }

        val blocks = mutableListOf<DocBlock>()
        val textRegex = Regex("""<a:t(?:\s[^>]*)?>([\s\S]*?)</a:t>""")
        slideEntries.forEachIndexed { idx, (_, data) ->
            if (idx > 0) blocks += DocBlock.PageBreak
            blocks += DocBlock.Heading(level = 2, text = "第 ${idx + 1} 页")
            val xml = data.decodeToString()
            for (p in xmlTagBlocks(xml, "p")) {
                val line = textRegex.findAll(p)
                    .joinToString("") { unescapeXmlEntities(it.groupValues[1]) }
                    .trim()
                if (line.isNotEmpty()) {
                    blocks += DocBlock.Paragraph(listOf(TextRun(line)))
                }
            }
        }
        ParsedDocument(title = fallbackTitle, formatLabel = "PPTX", blocks = blocks)
    }

    fun parsePlainText(
        bytes: ByteArray,
        fallbackTitle: String = "文本",
        formatLabel: String = "TXT",
    ): Result<ParsedDocument> = runCatching {
        val text = decodeTextAuto(bytes).replace("\r\n", "\n").replace("\r", "\n")
        val blocks = mutableListOf<DocBlock>()
        if (formatLabel == "CSV") {
            val rows = text.lines()
                .filter { it.isNotBlank() }
                .take(200)
                .map { line -> line.split(',').map { it.trim().removeSurrounding("\"") } }
            if (rows.isNotEmpty()) blocks += DocBlock.Table(rows)
        } else {
            for (line in text.lines()) {
                when {
                    line.startsWith("# ") -> blocks += DocBlock.Heading(1, line.removePrefix("# ").trim())
                    line.startsWith("## ") -> blocks += DocBlock.Heading(2, line.removePrefix("## ").trim())
                    line.startsWith("### ") -> blocks += DocBlock.Heading(3, line.removePrefix("### ").trim())
                    line.startsWith("- ") || line.startsWith("* ") -> blocks += DocBlock.Paragraph(
                        runs = listOf(TextRun(line.drop(2).trim())),
                        bulletPrefix = "• ",
                    )
                    line.isNotBlank() -> blocks += DocBlock.Paragraph(listOf(TextRun(line)))
                }
            }
        }
        ParsedDocument(title = fallbackTitle, formatLabel = formatLabel, blocks = blocks)
    }

    private fun parseSharedStrings(xml: String): List<String> {
        val tRegex = Regex("""<t(?:\s[^>]*)?>([\s\S]*?)</t>""")
        return xmlTagBlocks(xml, "si").map { si ->
            tRegex.findAll(si).joinToString("") { unescapeXmlEntities(it.groupValues[1]) }
        }
    }

    private fun parseSheetRows(xml: String, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val cellRegex = Regex("""<c(?:\s+([^>]*?))?(?:>([\s\S]*?)</c>|/>)""")
        val vRegex = Regex("""<v>([\s\S]*?)</v>""")
        val tInlineRegex = Regex("""<t(?:\s[^>]*)?>([\s\S]*?)</t>""")

        for (rowXml in xmlTagBlocks(xml, "row")) {
            val cells = mutableListOf<String>()
            for (cm in cellRegex.findAll(rowXml)) {
                val attrs = cm.groupValues[1]
                val body = cm.groupValues[2]
                val type = xmlAttrValue(attrs, "t").orEmpty()
                val rawVal = vRegex.find(body)?.groupValues?.get(1).orEmpty()
                val text = when (type) {
                    "s" -> rawVal.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                    "inlineStr" -> tInlineRegex.findAll(body)
                        .joinToString("") { unescapeXmlEntities(it.groupValues[1]) }
                    "b" -> if (rawVal == "1") "TRUE" else "FALSE"
                    else -> unescapeXmlEntities(rawVal)
                }
                cells += text.trim()
            }
            if (cells.any { it.isNotEmpty() }) {
                rows += cells.take(12)
            }
            if (rows.size >= 200) break
        }
        return rows
    }
}
