package io.rustlemaples.miprint.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.rustlemaples.miprint.document.DocBlock
import io.rustlemaples.miprint.document.DocxParser
import io.rustlemaples.miprint.document.LegacyDocParser
import io.rustlemaples.miprint.document.OfficeMiscParsers
import io.rustlemaples.miprint.document.ParsedDocument
import io.rustlemaples.miprint.document.TextAlignKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Full offline document loader & A4 PDF renderer.
 * Supports PDF, images (single or multi-image share), DOCX, DOC (OLE2 Word 97-2003 / RTF / HTML-doc / misnamed DOCX),
 * XLSX, PPTX, TXT, MD, CSV, and RTF — including WeChat FileProvider application/octet-stream URIs.
 */
class AndroidDocumentHelper(
    private val context: Context,
) {
    suspend fun loadDocument(uri: Uri): Result<PickedDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mimeRaw = resolver.getType(uri).orEmpty().lowercase()
            val name = queryDisplayName(uri) ?: guessNameFromUri(uri)
            val ext = name.substringAfterLast('.', "").lowercase()
            val rawBytes = readAllBytes(uri)
            require(rawBytes.isNotEmpty()) { "文件内容为空" }

            val kind = detectKind(mimeRaw, ext, rawBytes)
            when (kind) {
                DocKind.PDF -> {
                    val pages = renderPdfPreviewsFromBytes(rawBytes, maxPages = 20)
                    PickedDocument(
                        uriString = uri.toString(),
                        displayName = name,
                        mimeType = "application/pdf",
                        pageCount = pages.totalPages.coerceAtLeast(1),
                        fileSizeBytes = rawBytes.size.toLong(),
                        payloadBytes = rawBytes,
                        sourceFormatLabel = "PDF",
                        previewBitmap = pages.bitmaps.firstOrNull(),
                        previewPages = pages.bitmaps,
                    )
                }
                DocKind.IMAGE -> {
                    val preview = decodeSampledBitmap(rawBytes, maxEdge = 1280)?.asImageBitmap()
                    val normalizedMime = if (ext == "png" || mimeRaw == "image/png") "image/png" else "image/jpeg"
                    PickedDocument(
                        uriString = uri.toString(),
                        displayName = name,
                        mimeType = normalizedMime,
                        pageCount = 1,
                        fileSizeBytes = rawBytes.size.toLong(),
                        payloadBytes = rawBytes,
                        sourceFormatLabel = "图片",
                        previewBitmap = preview,
                        previewPages = listOfNotNull(preview),
                    )
                }
                DocKind.DOCX -> renderParsedToPicked(uri, name, DocxParser.parse(rawBytes, name).getOrThrow())
                DocKind.DOC -> renderParsedToPicked(uri, name, LegacyDocParser.parse(rawBytes, name).getOrThrow())
                DocKind.XLSX -> renderParsedToPicked(uri, name, OfficeMiscParsers.parseXlsx(rawBytes, name).getOrThrow())
                DocKind.PPTX -> renderParsedToPicked(uri, name, OfficeMiscParsers.parsePptx(rawBytes, name).getOrThrow())
                DocKind.TXT -> {
                    val label = when (ext) {
                        "md" -> "MD"
                        "csv" -> "CSV"
                        "rtf" -> "RTF"
                        else -> "TXT"
                    }
                    val parsed = if (label == "RTF") {
                        LegacyDocParser.parse(rawBytes, name).getOrThrow()
                    } else {
                        OfficeMiscParsers.parsePlainText(rawBytes, name, label).getOrThrow()
                    }
                    renderParsedToPicked(uri, name, parsed)
                }
            }
        }
    }

    suspend fun loadMultipleImages(uris: List<Uri>): Result<PickedDocument> = withContext(Dispatchers.IO) {
        runCatching {
            require(uris.isNotEmpty()) { "未选择图片" }
            if (uris.size == 1) return@runCatching loadDocument(uris.first()).getOrThrow()

            val pdf = PdfDocument()
            val pageW = 595
            val pageH = 842
            val margin = 24f
            var added = 0
            try {
                uris.forEachIndexed { idx, uri ->
                    val raw = runCatching { readAllBytes(uri) }.getOrNull() ?: return@forEachIndexed
                    val bmp = decodeSampledBitmap(raw, maxEdge = 1600) ?: return@forEachIndexed
                    val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create())
                    val canvas = page.canvas
                    canvas.drawColor(Color.WHITE)
                    val availW = pageW - margin * 2
                    val availH = pageH - margin * 2
                    val scale = minOf(availW / bmp.width.coerceAtLeast(1), availH / bmp.height.coerceAtLeast(1))
                    val dstW = bmp.width * scale
                    val dstH = bmp.height * scale
                    val left = (pageW - dstW) / 2f
                    val top = (pageH - dstH) / 2f
                    canvas.drawBitmap(bmp, null, RectF(left, top, left + dstW, top + dstH), Paint(Paint.FILTER_BITMAP_FLAG))
                    pdf.finishPage(page)
                    bmp.recycle()
                    added++
                }
                require(added > 0) { "未能解码所选图片" }
                val baos = ByteArrayOutputStream()
                pdf.writeTo(baos)
                val pdfBytes = baos.toByteArray()
                val previews = renderPdfPreviewsFromBytes(pdfBytes, maxPages = 20)
                val displayName = "多图合并 ($added 张).pdf"
                PickedDocument(
                    uriString = uris.first().toString(),
                    displayName = displayName,
                    mimeType = "application/pdf",
                    pageCount = previews.totalPages.coerceAtLeast(added),
                    fileSizeBytes = pdfBytes.size.toLong(),
                    payloadBytes = pdfBytes,
                    sourceFormatLabel = "多图",
                    previewBitmap = previews.bitmaps.firstOrNull(),
                    previewPages = previews.bitmaps,
                )
            } finally {
                pdf.close()
            }
        }
    }

    private fun renderParsedToPicked(
        uri: Uri,
        displayName: String,
        parsed: ParsedDocument,
    ): PickedDocument {
        val pdfBytes = renderDocumentToPdf(parsed)
        val previews = renderPdfPreviewsFromBytes(pdfBytes, maxPages = 20)
        val baseName = displayName.substringBeforeLast('.')
        return PickedDocument(
            uriString = uri.toString(),
            displayName = if (displayName.endsWith(".pdf", true)) displayName else "$baseName.pdf",
            mimeType = "application/pdf",
            pageCount = previews.totalPages.coerceAtLeast(1),
            fileSizeBytes = pdfBytes.size.toLong(),
            payloadBytes = pdfBytes,
            sourceFormatLabel = parsed.formatLabel,
            previewBitmap = previews.bitmaps.firstOrNull(),
            previewPages = previews.bitmaps,
        )
    }

    private fun renderDocumentToPdf(doc: ParsedDocument): ByteArray {
        val pdf = PdfDocument()
        val pageW = 595 // A4 @ 72pt
        val pageH = 842
        val marginH = 44f
        val marginTop = 48f
        val marginBottom = 48f
        val contentW = (pageW - marginH * 2).toInt()
        val maxY = pageH - marginBottom

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1F23")
            textSize = 11f
            typeface = Typeface.DEFAULT
        }
        val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111318")
            typeface = Typeface.DEFAULT_BOLD
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D0D5DD")
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
        }
        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F2F4F7")
            style = Paint.Style.FILL
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8A9099")
            textSize = 8.5f
            textAlign = Paint.Align.CENTER
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var canvas = page.canvas
        canvas.drawColor(Color.WHITE)
        var y = marginTop

        fun finishAndNextPage() {
            canvas.drawText("第 $pageNum 页", pageW / 2f, pageH - 22f, footerPaint)
            pdf.finishPage(page)
            pageNum++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
            canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            y = marginTop
        }

        try {
            if (doc.blocks.isEmpty()) {
                val layout = StaticLayout.Builder.obtain(
                    "（此文档未包含可渲染的文本内容）",
                    0,
                    "（此文档未包含可渲染的文本内容）".length,
                    bodyPaint,
                    contentW,
                ).build()
                canvas.save()
                canvas.translate(marginH, y)
                layout.draw(canvas)
                canvas.restore()
            }

            for (block in doc.blocks) {
                when (block) {
                    DocBlock.PageBreak -> {
                        if (y > marginTop + 4f) finishAndNextPage()
                    }
                    is DocBlock.Heading -> {
                        headingPaint.textSize = when (block.level) {
                            1 -> 18f
                            2 -> 14.5f
                            else -> 12.5f
                        }
                        val align = toLayoutAlign(block.align)
                        val layout = StaticLayout.Builder
                            .obtain(block.text, 0, block.text.length, headingPaint, contentW)
                            .setAlignment(align)
                            .setLineSpacing(2f, 1.15f)
                            .build()
                        val needed = layout.height + 10f
                        if (y + needed > maxY && y > marginTop + 4f) finishAndNextPage()
                        y += 6f
                        canvas.save()
                        canvas.translate(marginH, y)
                        layout.draw(canvas)
                        canvas.restore()
                        y += layout.height + 8f
                    }
                    is DocBlock.Paragraph -> {
                        val ssb = SpannableStringBuilder()
                        if (!block.bulletPrefix.isNullOrEmpty()) ssb.append(block.bulletPrefix)
                        for (run in block.runs) {
                            val start = ssb.length
                            ssb.append(run.text)
                            val end = ssb.length
                            if (end > start) {
                                val style = when {
                                    run.bold && run.italic -> Typeface.BOLD_ITALIC
                                    run.bold -> Typeface.BOLD
                                    run.italic -> Typeface.ITALIC
                                    else -> Typeface.NORMAL
                                }
                                if (style != Typeface.NORMAL) {
                                    ssb.setSpan(StyleSpan(style), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                                }
                                if (run.underline) {
                                    ssb.setSpan(UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                                }
                            }
                        }
                        val layout = StaticLayout.Builder
                            .obtain(ssb, 0, ssb.length, bodyPaint, contentW)
                            .setAlignment(toLayoutAlign(block.align))
                            .setLineSpacing(2.5f, 1.25f)
                            .build()
                        if (y + layout.height <= maxY) {
                            canvas.save()
                            canvas.translate(marginH, y)
                            layout.draw(canvas)
                            canvas.restore()
                            y += layout.height + 6f
                        } else {
                            // Draw line-by-line across page boundaries for very long paragraphs
                            for (line in 0 until layout.lineCount) {
                                val lineStart = layout.getLineStart(line)
                                val lineEnd = layout.getLineEnd(line)
                                val lineH = (layout.getLineBottom(line) - layout.getLineTop(line)).toFloat()
                                if (y + lineH > maxY && y > marginTop + 4f) finishAndNextPage()
                                val sub = ssb.subSequence(lineStart, lineEnd)
                                val lineLayout = StaticLayout.Builder
                                    .obtain(sub, 0, sub.length, bodyPaint, contentW)
                                    .setAlignment(toLayoutAlign(block.align))
                                    .build()
                                canvas.save()
                                canvas.translate(marginH, y)
                                lineLayout.draw(canvas)
                                canvas.restore()
                                y += lineLayout.height.toFloat()
                            }
                            y += 6f
                        }
                    }
                    is DocBlock.Table -> {
                        val cols = block.rows.maxOfOrNull { it.size }?.coerceIn(1, 12) ?: continue
                        val colW = contentW.toFloat() / cols
                        val cellPaint = TextPaint(bodyPaint).apply { textSize = 9.5f }
                        val cellPad = 5f
                        y += 4f
                        block.rows.forEachIndexed { rIdx, row ->
                            val layouts = (0 until cols).map { cIdx ->
                                val txt = row.getOrNull(cIdx).orEmpty()
                                StaticLayout.Builder
                                    .obtain(txt, 0, txt.length, cellPaint, (colW - cellPad * 2).toInt().coerceAtLeast(16))
                                    .setLineSpacing(1f, 1.1f)
                                    .build()
                            }
                            val rowH = (layouts.maxOfOrNull { it.height } ?: 12) + cellPad * 2
                            if (y + rowH > maxY && y > marginTop + 4f) finishAndNextPage()
                            if (rIdx == 0) {
                                canvas.drawRect(marginH, y, marginH + contentW, y + rowH, headerBgPaint)
                            }
                            for (cIdx in 0 until cols) {
                                val x = marginH + cIdx * colW
                                canvas.drawRect(x, y, x + colW, y + rowH, borderPaint)
                                canvas.save()
                                canvas.translate(x + cellPad, y + cellPad)
                                layouts[cIdx].draw(canvas)
                                canvas.restore()
                            }
                            y += rowH
                        }
                        y += 8f
                    }
                    is DocBlock.ImageBlock -> {
                        val bmp = decodeSampledBitmap(block.bytes, maxEdge = 1000) ?: continue
                        val maxImgH = (maxY - marginTop) * 0.65f
                        val scale = minOf(contentW.toFloat() / bmp.width.coerceAtLeast(1), maxImgH / bmp.height.coerceAtLeast(1), 1f)
                        val drawW = bmp.width * scale
                        val drawH = bmp.height * scale
                        if (y + drawH > maxY && y > marginTop + 4f) finishAndNextPage()
                        val left = marginH + (contentW - drawW) / 2f
                        canvas.drawBitmap(bmp, null, RectF(left, y, left + drawW, y + drawH), Paint(Paint.FILTER_BITMAP_FLAG))
                        bmp.recycle()
                        y += drawH + 8f
                    }
                }
            }

            canvas.drawText("第 $pageNum 页", pageW / 2f, pageH - 22f, footerPaint)
            pdf.finishPage(page)
            val baos = ByteArrayOutputStream()
            pdf.writeTo(baos)
            return baos.toByteArray()
        } finally {
            pdf.close()
        }
    }

    private fun renderPdfPreviewsFromBytes(pdfBytes: ByteArray, maxPages: Int): PdfPreviewSet {
        val tempFile = File.createTempFile("miprint_preview_", ".pdf", context.cacheDir)
        return try {
            tempFile.writeBytes(pdfBytes)
            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val total = renderer.pageCount
                    val count = minOf(total, maxPages)
                    val list = ArrayList<ImageBitmap>(count)
                    for (i in 0 until count) {
                        renderer.openPage(i).use { page ->
                            val targetW = 900
                            val scale = targetW.toFloat() / page.width.coerceAtLeast(1)
                            val targetH = (page.height * scale).toInt().coerceIn(220, 1500)
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            val canvas = Canvas(bmp)
                            canvas.drawColor(Color.WHITE)
                            page.render(bmp, Rect(0, 0, targetW, targetH), null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            list += bmp.asImageBitmap()
                        }
                    }
                    PdfPreviewSet(total, list)
                }
            }
        } catch (_: Throwable) {
            PdfPreviewSet(1, emptyList())
        } finally {
            tempFile.delete()
        }
    }

    private fun readAllBytes(uri: Uri): ByteArray =
        context.contentResolver.openInputStream(uri)?.use { input ->
            val baos = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                baos.write(buf, 0, read)
            }
            baos.toByteArray()
        } ?: error("无法读取所选文件，请检查授权")

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && idx >= 0) cursor.getString(idx) else null
        }
    }.getOrNull()

    private fun guessNameFromUri(uri: Uri): String =
        uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "print_document"

    private fun decodeSampledBitmap(bytes: ByteArray, maxEdge: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxEdge || bounds.outHeight / sample > maxEdge) {
            sample *= 2
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    private fun toLayoutAlign(align: TextAlignKind): Layout.Alignment = when (align) {
        TextAlignKind.CENTER -> Layout.Alignment.ALIGN_CENTER
        TextAlignKind.END -> Layout.Alignment.ALIGN_OPPOSITE
        TextAlignKind.START -> Layout.Alignment.ALIGN_NORMAL
    }

    private fun detectKind(mime: String, ext: String, bytes: ByteArray): DocKind {
        // 1. Magic bytes override unreliable MIME types (e.g., WeChat application/octet-stream)
        if (bytes.size >= 4 && bytes[0] == '%'.code.toByte() && bytes[1] == 'P'.code.toByte() &&
            bytes[2] == 'D'.code.toByte() && bytes[3] == 'F'.code.toByte()
        ) return DocKind.PDF
        if (bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
            return DocKind.IMAGE
        }
        if (bytes.size >= 4 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        ) return DocKind.IMAGE
        if (bytes.size >= 8 && bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte()
        ) return DocKind.DOC

        // 2. Extension & MIME check
        return when {
            ext == "pdf" || mime == "application/pdf" -> DocKind.PDF
            ext == "docx" || "wordprocessingml" in mime -> DocKind.DOCX
            ext == "doc" || ext == "rtf" || mime == "application/msword" || "rtf" in mime -> DocKind.DOC
            ext == "xlsx" || "spreadsheetml" in mime -> DocKind.XLSX
            ext == "pptx" || "presentationml" in mime -> DocKind.PPTX
            ext in setOf("txt", "md", "csv", "log") || mime.startsWith("text/") -> DocKind.TXT
            mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "bmp") -> DocKind.IMAGE
            bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() -> DocKind.DOCX
            else -> DocKind.TXT
        }
    }

    private enum class DocKind { PDF, IMAGE, DOCX, DOC, XLSX, PPTX, TXT }

    private data class PdfPreviewSet(
        val totalPages: Int,
        val bitmaps: List<ImageBitmap>,
    )
}
