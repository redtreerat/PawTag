package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Persists user-selected photos from the zero-permission Android Photo Picker or Storage Access
 * Framework (OpenDocument) into app-internal storage.
 *
 * Reads the content URI in a single pass to a temporary file first so virtual/cloud/one-shot
 * picker streams never fail on a second open, then decodes with ImageDecoder (API 28+, preserving
 * EXIF orientation and supporting HEIC/AVIF/WebP/PNG/JPEG) with BitmapFactory and raw-copy fallbacks.
 */
class PhotoStorageManager(context: Context) {
    private val appContext = context.applicationContext
    private val photosDir = File(appContext.filesDir, "sona_photos").apply {
        if (!exists()) mkdirs()
    }
    private val contentResolver = appContext.contentResolver

    suspend fun importPhoto(uri: Uri, maxDimensionPx: Int = 1440): Result<String> =
        withContext(Dispatchers.IO) {
            var tempFile: File? = null
            runCatching {
                if (!photosDir.exists()) {
                    photosDir.mkdirs()
                }

                // Step 1: Copy URI bytes in a single pass to a seekable local temp file
                val staging = File(photosDir, "tmp_${UUID.randomUUID()}.bin")
                tempFile = staging
                val bytesCopied = openUriStream(uri)?.use { input ->
                    FileOutputStream(staging).use { output ->
                        input.copyTo(output)
                    }
                } ?: error("Unable to open the selected image.")

                if (bytesCopied <= 0L || !staging.exists() || staging.length() <= 0L) {
                    error("Selected image file was empty.")
                }

                // Step 2: Decode + scale + auto-orient into a local JPEG/PNG
                val decoded = decodeScaledBitmap(staging, maxDimensionPx)
                if (decoded != null) {
                    val usePng = decoded.hasAlpha()
                    val ext = if (usePng) "png" else "jpg"
                    val outFile = File(photosDir, "sona_${UUID.randomUUID()}.$ext")
                    FileOutputStream(outFile).use { fos ->
                        val ok = if (usePng) {
                            decoded.compress(Bitmap.CompressFormat.PNG, 100, fos)
                        } else {
                            decoded.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                        }
                        fos.flush()
                        if (!ok) error("Failed to save processed image.")
                    }
                    decoded.recycle()
                    staging.delete()
                    if (!outFile.exists() || outFile.length() <= 0L) {
                        error("Saved image file was empty.")
                    }
                    outFile.absolutePath
                } else {
                    // Fallback: keep original image bytes so Coil can still render formats BitmapFactory skips
                    val mime = runCatching { contentResolver.getType(uri) }.getOrNull()
                    val ext = MimeTypeMap.getSingleton()
                        .getExtensionFromMimeType(mime)
                        ?.takeIf { it.matches(Regex("^[a-zA-Z0-9]{2,5}$")) }
                        ?: "img"
                    val fallbackFile = File(photosDir, "sona_${UUID.randomUUID()}.$ext")
                    if (!staging.renameTo(fallbackFile)) {
                        staging.copyTo(fallbackFile, overwrite = true)
                        staging.delete()
                    }
                    fallbackFile.absolutePath
                }
            }.onFailure { error ->
                Log.e(TAG, "Failed to import photo from uri=$uri", error)
                tempFile?.let { file ->
                    if (file.exists()) file.delete()
                }
            }
        }

    private fun openUriStream(uri: Uri): InputStream? {
        runCatching { contentResolver.openInputStream(uri) }.getOrNull()?.let { return it }
        return runCatching {
            contentResolver.openAssetFileDescriptor(uri, "r")?.createInputStream()
        }.getOrNull()
    }

    private fun decodeScaledBitmap(file: File, maxDimensionPx: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val viaImageDecoder = runCatching {
                val source = ImageDecoder.createSource(file)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val srcW = info.size.width
                    val srcH = info.size.height
                    val largest = max(srcW, srcH)
                    if (largest > maxDimensionPx && srcW > 0 && srcH > 0) {
                        val ratio = maxDimensionPx.toFloat() / largest.toFloat()
                        val targetW = (srcW * ratio).roundToInt().coerceAtLeast(1)
                        val targetH = (srcH * ratio).roundToInt().coerceAtLeast(1)
                        decoder.setTargetSize(targetW, targetH)
                    }
                }
            }.onFailure {
                Log.w(TAG, "ImageDecoder failed, falling back to BitmapFactory: ${it.message}")
            }.getOrNull()

            if (viaImageDecoder != null) {
                return viaImageDecoder
            }
        }

        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return@runCatching null

            var sampleSize = 1
            val largest = max(srcW, srcH)
            while (largest / (sampleSize * 2) >= maxDimensionPx) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOptions)
                ?: return@runCatching null
            val scaled = scaleBitmapIfNeeded(decoded, maxDimensionPx)
            if (scaled !== decoded) decoded.recycle()
            scaled
        }.onFailure {
            Log.w(TAG, "BitmapFactory fallback failed: ${it.message}")
        }.getOrNull()
    }

    suspend fun deletePhotoFile(path: String) = withContext(Dispatchers.IO) {
        if (path.isBlank()) return@withContext
        runCatching {
            val file = File(path)
            if (file.exists() && file.parentFile?.canonicalPath == photosDir.canonicalPath) {
                file.delete()
            }
        }
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private companion object {
        const val TAG = "PhotoStorage"
    }
}
