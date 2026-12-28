package io.rustlemaples.miprint.platform

import androidx.compose.ui.graphics.ImageBitmap

data class PickedDocument(
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val pageCount: Int,
    val fileSizeBytes: Long,
    val payloadBytes: ByteArray,
    val sourceFormatLabel: String = if (mimeType.equals("application/pdf", true)) "PDF" else "图片",
    val previewBitmap: ImageBitmap? = null,
    val previewPages: List<ImageBitmap> = listOfNotNull(previewBitmap),
) {
    val isPdf: Boolean get() = mimeType.equals("application/pdf", ignoreCase = true)

    fun formattedSize(): String = when {
        fileSizeBytes >= 1024 * 1024 -> {
            val mb = fileSizeBytes / (1024.0 * 1024.0)
            val rounded = ((mb * 10).toInt()) / 10.0
            "${rounded} MB"
        }
        fileSizeBytes >= 1024 -> "${fileSizeBytes / 1024} KB"
        else -> "$fileSizeBytes B"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PickedDocument) return false
        return uriString == other.uriString &&
            displayName == other.displayName &&
            mimeType == other.mimeType &&
            pageCount == other.pageCount &&
            fileSizeBytes == other.fileSizeBytes &&
            sourceFormatLabel == other.sourceFormatLabel &&
            payloadBytes.contentEquals(other.payloadBytes)
    }

    override fun hashCode(): Int {
        var result = uriString.hashCode()
        result = 31 * result + displayName.hashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + pageCount
        result = 31 * result + fileSizeBytes.hashCode()
        result = 31 * result + sourceFormatLabel.hashCode()
        result = 31 * result + payloadBytes.contentHashCode()
        return result
    }
}
