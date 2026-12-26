package com.mindcore.oss.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class CompressedImage(
    val base64: String,
    val mimeType: String = "image/jpeg"
)

/**
 * Loads a screenshot from disk without modifying the original file, scales it so its longest edge
 * is at most [MAX_EDGE_PX] (1280px), and encodes it as a JPEG (75-80% quality) Base64 string.
 */
object ImageCompressor {
    private const val MAX_EDGE_PX = 1280
    private const val JPEG_QUALITY = 78

    fun compressForUpload(filePath: String): CompressedImage? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, bounds)
        val rawWidth = bounds.outWidth
        val rawHeight = bounds.outHeight
        if (rawWidth <= 0 || rawHeight <= 0) return null

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(rawWidth, rawHeight, MAX_EDGE_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val sampled = BitmapFactory.decodeFile(filePath, decodeOptions) ?: return null

        var scaled: Bitmap? = null
        return try {
            val longest = max(sampled.width, sampled.height)
            val targetBitmap = if (longest > MAX_EDGE_PX) {
                val scale = MAX_EDGE_PX.toFloat() / longest.toFloat()
                val targetW = max(1, (sampled.width * scale).roundToInt())
                val targetH = max(1, (sampled.height * scale).roundToInt())
                Bitmap.createScaledBitmap(sampled, targetW, targetH, true).also { scaled = it }
            } else {
                sampled
            }

            val baos = ByteArrayOutputStream()
            val ok = targetBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, baos)
            if (!ok) return null

            val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            CompressedImage(base64 = encoded, mimeType = "image/jpeg")
        } finally {
            if (scaled != null && scaled !== sampled) {
                scaled?.recycle()
            }
            sampled.recycle()
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var inSampleSize = 1
        var longest = max(width, height)
        while (longest / 2 >= maxEdge) {
            inSampleSize *= 2
            longest /= 2
        }
        return inSampleSize
    }
}
