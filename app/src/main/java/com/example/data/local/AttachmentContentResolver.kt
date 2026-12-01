package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.core.future.MessageAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Permission-free ContentResolver reader for Android Photo Picker (PickVisualMedia)
 * and Storage Access Framework (OpenDocument) attachments.
 */
class AttachmentContentResolver(
    private val context: Context
) {
    private val contentResolver = context.applicationContext.contentResolver

    suspend fun resolveImage(uri: Uri): MessageAttachment.Image? = withContext(Dispatchers.IO) {
        runCatching {
            val mimeType = contentResolver.getType(uri)?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
            val bytes = contentResolver.openInputStream(uri)?.use { stream ->
                val decoded = BitmapFactory.decodeStream(stream)
                if (decoded != null) {
                    val scaled = scaleBitmapDown(decoded, MAX_IMAGE_DIMENSION)
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    if (scaled !== decoded) decoded.recycle()
                    scaled.recycle()
                    out.toByteArray()
                } else {
                    null
                }
            } ?: return@runCatching null

            if (bytes.size > MAX_INLINE_IMAGE_BYTES) return@runCatching null
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            MessageAttachment.Image(
                uriString = uri.toString(),
                mimeType = if (mimeType == "image/png") "image/jpeg" else mimeType,
                base64Data = encoded
            )
        }.getOrNull()
    }

    suspend fun resolveDocument(uri: Uri): MessageAttachment.FileDocument? = withContext(Dispatchers.IO) {
        runCatching {
            val mimeType = contentResolver.getType(uri) ?: "text/plain"
            val displayName = queryDisplayName(uri) ?: uri.lastPathSegment ?: "document.txt"
            val rawSnippet = contentResolver.openInputStream(uri)?.use { stream ->
                val buffer = ByteArray(MAX_DOC_PREVIEW_BYTES)
                val read = stream.read(buffer)
                if (read > 0) String(buffer, 0, read, Charsets.UTF_8) else ""
            }.orEmpty()

            val cleanedText = rawSnippet
                .replace("\u0000", "")
                .trim()
                .take(MAX_DOC_CHARS)

            MessageAttachment.FileDocument(
                uriString = uri.toString(),
                displayName = displayName,
                mimeType = mimeType,
                textPreview = cleanedText.ifBlank { "[Attached file: $displayName ($mimeType)]" }
            )
        }.getOrNull()
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun scaleBitmapDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDim && height <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(width, height).toFloat()
        val newW = (width * ratio).toInt().coerceAtLeast(1)
        val newH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    companion object {
        private const val MAX_IMAGE_DIMENSION = 1024
        private const val MAX_INLINE_IMAGE_BYTES = 2_500_000
        private const val MAX_DOC_PREVIEW_BYTES = 24_000
        private const val MAX_DOC_CHARS = 8_000
    }
}
