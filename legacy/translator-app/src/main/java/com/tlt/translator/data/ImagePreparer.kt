package com.tlt.translator.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.os.Build
import android.util.Base64
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import com.tlt.translator.api.PreparedImage
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ImagePreparationException(message: String) : Exception(message)

/**
 * Reads a selected page and turns it into Gemini-ready inline data.
 *
 * JPEG, PNG, WEBP, HEIC and HEIF images within the inline request budget are
 * sent as-is (preserving full text detail and EXIF orientation). GIF, BMP,
 * AVIF, unknown formats and very large images are decoded and re-encoded as
 * high-quality JPEG so the API can always consume them.
 */
class ImagePreparer(private val resolver: ContentResolver) {

    suspend fun prepare(page: PageImage): PreparedImage = withContext(Dispatchers.IO) {
        try {
            val bytes = readBytes(page)
            if (bytes.isEmpty()) {
                throw ImagePreparationException("The file is empty: ${page.name}")
            }

            val resolvedMime = ImageMime.resolve(page.mimeType, page.name, bytes)
            if (resolvedMime != null &&
                resolvedMime in ImageMime.DIRECT_UPLOAD_MIMES &&
                bytes.size <= MAX_INLINE_BYTES
            ) {
                PreparedImage(
                    mimeType = resolvedMime,
                    base64Data = Base64.encodeToString(bytes, Base64.NO_WRAP),
                )
            } else {
                convertToJpeg(bytes, resolvedMime, page.name)
            }
        } catch (error: ImagePreparationException) {
            throw error
        } catch (error: OutOfMemoryError) {
            throw ImagePreparationException("The image is too large to prepare: ${page.name}")
        } catch (error: IOException) {
            throw ImagePreparationException("Could not read the file: ${page.name}")
        } catch (error: SecurityException) {
            throw ImagePreparationException("No permission to read this file: ${page.name}")
        }
    }

    private fun readBytes(page: PageImage): ByteArray {
        val stream = resolver.openInputStream(page.uri)
            ?: throw ImagePreparationException("Could not open the file: ${page.name}")
        return stream.use { readWithCap(it) }
    }

    private fun readWithCap(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > MAX_INPUT_BYTES) {
                throw ImagePreparationException("The image is too large (max 64 MB).")
            }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun convertToJpeg(bytes: ByteArray, resolvedMime: String?, pageName: String): PreparedImage {
        val decoded = decodeBitmap(bytes)
            ?: throw ImagePreparationException("Could not decode this image: $pageName")

        var scaled: Bitmap? = null
        var flattened: Bitmap? = null
        try {
            val scaledBitmap = scaleDownForUpload(decoded)
            scaled = scaledBitmap
            val flattenedBitmap = if (scaledBitmap.hasAlpha() && resolvedMime != ImageMime.JPEG) {
                flattenOnWhite(scaledBitmap)
            } else {
                scaledBitmap
            }
            flattened = flattenedBitmap

            val output = ByteArrayOutputStream()
            val compressed = flattenedBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
            if (!compressed) {
                throw ImagePreparationException("Could not convert this image: $pageName")
            }

            return PreparedImage(
                mimeType = ImageMime.JPEG,
                base64Data = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP),
            )
        } finally {
            if (flattened != null && flattened !== scaled) flattened.recycle()
            if (scaled != null && scaled !== decoded) scaled.recycle()
            decoded.recycle()
        }
    }

    private fun decodeBitmap(bytes: ByteArray): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val viaImageDecoder = runCatching { decodeWithImageDecoder(bytes) }.getOrNull()
            if (viaImageDecoder != null) return viaImageDecoder
        }
        return decodeWithBitmapFactory(bytes)
    }

    private fun decodeWithImageDecoder(bytes: ByteArray): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val sample = calculateInSampleSize(info.size.width, info.size.height)
            if (sample > 1) {
                // ImageDecoder rounds the sample size down to a power of two.
                decoder.setTargetSampleSize(sample)
            }
        }
    }

    private fun decodeWithBitmapFactory(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun calculateInSampleSize(width: Int, height: Int): Int {
        if (width <= 0 || height <= 0) return 1
        var sample = 1
        while (sample < 32) {
            val sampledWidth = (width / sample).coerceAtLeast(1)
            val sampledHeight = (height / sample).coerceAtLeast(1)
            if (sampledWidth.toLong() * sampledHeight.toLong() <= MAX_DECODE_PIXELS) break
            sample *= 2
        }
        return sample
    }

    private fun scaleDownForUpload(bitmap: Bitmap): Bitmap {
        val pixels = bitmap.width.toLong() * bitmap.height.toLong()
        if (pixels <= MAX_UPLOAD_PIXELS) return bitmap
        val scale = sqrt(MAX_UPLOAD_PIXELS.toDouble() / pixels.toDouble())
        val targetWidth = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val targetHeight = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        if (targetWidth == bitmap.width && targetHeight == bitmap.height) return bitmap
        return bitmap.scale(targetWidth, targetHeight, filter = true)
    }

    private fun flattenOnWhite(bitmap: Bitmap): Bitmap {
        val opaque = createBitmap(bitmap.width, bitmap.height)
        val canvas = Canvas(opaque)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(bitmap, 0f, 0f, null)
        return opaque
    }

    companion object {
        /** Raw-byte threshold that keeps the base64 request comfortably under the inline limit. */
        const val MAX_INLINE_BYTES: Long = 10L * 1024L * 1024L
        private const val MAX_INPUT_BYTES: Long = 64L * 1024L * 1024L
        private const val MAX_DECODE_PIXELS: Long = 16_000_000L
        private const val MAX_UPLOAD_PIXELS: Long = 12_000_000L
        private const val JPEG_QUALITY = 88
    }
}
