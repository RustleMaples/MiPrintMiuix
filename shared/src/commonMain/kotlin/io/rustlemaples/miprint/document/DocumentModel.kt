package io.rustlemaples.miprint.document

enum class TextAlignKind {
    START,
    CENTER,
    END,
}

data class TextRun(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
)

sealed interface DocBlock {
    data class Heading(
        val level: Int,
        val text: String,
        val align: TextAlignKind = TextAlignKind.START,
    ) : DocBlock

    data class Paragraph(
        val runs: List<TextRun>,
        val align: TextAlignKind = TextAlignKind.START,
        val bulletPrefix: String? = null,
    ) : DocBlock {
        val plainText: String get() = runs.joinToString("") { it.text }
    }

    data class Table(
        val rows: List<List<String>>,
    ) : DocBlock

    data class ImageBlock(
        val bytes: ByteArray,
        val caption: String = "",
    ) : DocBlock {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is ImageBlock) return false
            return bytes.contentEquals(other.bytes) && caption == other.caption
        }

        override fun hashCode(): Int = 31 * bytes.contentHashCode() + caption.hashCode()
    }

    data object PageBreak : DocBlock
}

data class ParsedDocument(
    val title: String,
    val formatLabel: String,
    val blocks: List<DocBlock>,
) {
    val isEmpty: Boolean get() = blocks.isEmpty()
}

internal fun unescapeXmlEntities(input: String): String {
    if ('&' !in input) return input
    val sb = StringBuilder(input.length)
    var i = 0
    while (i < input.length) {
        if (input[i] == '&') {
            val semi = input.indexOf(';', i + 1)
            if (semi in (i + 2)..(i + 12)) {
                val entity = input.substring(i + 1, semi)
                val replacement = when {
                    entity == "amp" -> "&"
                    entity == "lt" -> "<"
                    entity == "gt" -> ">"
                    entity == "quot" -> "\""
                    entity == "apos" -> "'"
                    entity == "nbsp" -> " "
                    entity.startsWith("#x") || entity.startsWith("#X") ->
                        entity.substring(2).toIntOrNull(16)?.let { codePointToString(it) }
                    entity.startsWith("#") ->
                        entity.substring(1).toIntOrNull(10)?.let { codePointToString(it) }
                    else -> null
                }
                if (replacement != null) {
                    sb.append(replacement)
                    i = semi + 1
                    continue
                }
            }
        }
        sb.append(input[i])
        i++
    }
    return sb.toString()
}

internal fun codePointToString(cp: Int): String = when {
    cp in 0..0xFFFF -> cp.toChar().toString()
    cp in 0x10000..0x10FFFF -> {
        val u = cp - 0x10000
        val hi = (0xD800 + (u ushr 10)).toChar()
        val lo = (0xDC00 + (u and 0x3FF)).toChar()
        "$hi$lo"
    }
    else -> ""
}

internal fun xmlTagBlocks(xml: String, localName: String): List<String> {
    val regex = Regex("<(?:[A-Za-z0-9_\\-]+:)?$localName(?:\\s[^>]*)?>([\\s\\S]*?)</(?:[A-Za-z0-9_\\-]+:)?$localName>")
    return regex.findAll(xml).map { it.groupValues[1] }.toList()
}

internal fun xmlAttrValue(tagHeader: String, attrName: String): String? {
    val regex = Regex("""(?:[A-Za-z0-9_\-]+:)?$attrName\s*=\s*"([^"]*)"""")
    return regex.find(tagHeader)?.groupValues?.get(1)
}
