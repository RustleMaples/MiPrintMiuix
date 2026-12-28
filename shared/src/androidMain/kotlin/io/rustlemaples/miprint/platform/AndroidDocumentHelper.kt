package io.rustlemaples.miprint.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Loads user-selected images or PDF documents via ContentResolver, generates preview bitmaps,
 * and prepares clean byte payloads suitable for IPP submission.
 */
class AndroidDocumentHelper(
    private val context: Context,
) {
    suspend fun loadDocument(uri: Uri): Result<PickedDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mimeRaw = resolver.getType(uri).orEmpty()
            val name = queryDisplayName(uri) ?: "print_document"
            val mimeType = when {
                mimeRaw.equals("application/pdf", true) || name.endsWith(".pdf", true) -> "application/pdf"
                mimeRaw.startsWith("image/", true) -> mimeRaw
                name.endsWith(".png", true) -> "image/png"
                else -> "image/jpeg"
            }

            val rawBytes = resolver.openInputStream(uri)?.use { input ->
                val baos = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read < 0) break
                    baos.write(buf, 0, read)
                }
                baos.toByteArray()
            } ?: error("无法读取所选文件")

            if (mimeType == "application/pdf") {
                val (pages, preview) = renderPdfPreview(uri)
                PickedDocument(
                    uriString = uri.toString(),
                    displayName = name,
                    mimeType = "application/pdf",
                    pageCount = pages.coerceAtLeast(1),
                    fileSizeBytes = rawBytes.size.toLong(),
                    payloadBytes = rawBytes,
                    previewBitmap = preview?.asImageBitmap(),
                )
            } else {
                val preview = decodeSampledBitmap(rawBytes, maxEdge = 1280)
                val normalizedMime = if (mimeType == "image/png") "image/png" else "image/jpeg"
                PickedDocument(
                    uriString = uri.toString(),
                    displayName = name,
                    mimeType = normalizedMime,
                    pageCount = 1,
                    fileSizeBytes = rawBytes.size.toLong(),
                    payloadBytes = rawBytes,
                    previewBitmap = preview?.asImageBitmap(),
                )
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && idx >= 0) cursor.getString(idx) else null
        }
    }.getOrNull()

    private fun renderPdfPreview(uri: Uri): Pair<Int, Bitmap?> = runCatching {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val count = renderer.pageCount
                if (count <= 0) return@use count to null
                renderer.openPage(0).use { page ->
                    val targetWidth = 960
                    val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1)
                    val targetHeight = (page.height * scale).toInt().coerceIn(200, 1800)
                    val bmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    canvas.drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    count to bmp
                }
            }
        } ?: (1 to null)
    }.getOrDefault(1 to null)

    private fun decodeSampledBitmap(bytes: ByteArray, maxEdge: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxEdge || bounds.outHeight / sample > maxEdge) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }.getOrNull()
}
