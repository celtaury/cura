package com.celtaury.cura.core

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 1.0.1: the photo-compression engine, lifted out of CompressScreen.kt so the
 * DECK can compress a card in place ("compress button on all deck mode — more
 * granular control"). Same pipeline, one implementation: decode → exact
 * downscale → EXIF-rotate → best-effort re-encode → restore EXIF & capture
 * date → save one copy into Pictures/Cura Compressed via MediaStore.
 * CompressScreen keeps its preview (compressPreview) on these same primitives,
 * so the preview never lies.
 *
 * The encoded bytes are measured once and the very same bytes are written to
 * the new row (the old code encoded twice, so the saved-size estimate could
 * drift from reality).
 */
internal const val COMPRESS_TAG = "CuraCompress"

/** EXIF tags copied from the original photo to the compressed JPEG.
 *  Orientation, pixel dimensions, and embedded thumbnails are intentionally
 *  omitted because the compressed bitmap is already rotated and resized. */
private val PRESERVED_EXIF_TAGS = arrayOf(
    // Capture date & timezone offsets
    ExifInterface.TAG_DATETIME,
    ExifInterface.TAG_DATETIME_ORIGINAL,
    ExifInterface.TAG_DATETIME_DIGITIZED,
    ExifInterface.TAG_SUBSEC_TIME,
    ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
    ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
    ExifInterface.TAG_OFFSET_TIME,
    ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
    ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
    // GPS / location
    ExifInterface.TAG_GPS_LATITUDE,
    ExifInterface.TAG_GPS_LATITUDE_REF,
    ExifInterface.TAG_GPS_LONGITUDE,
    ExifInterface.TAG_GPS_LONGITUDE_REF,
    ExifInterface.TAG_GPS_ALTITUDE,
    ExifInterface.TAG_GPS_ALTITUDE_REF,
    ExifInterface.TAG_GPS_TIMESTAMP,
    ExifInterface.TAG_GPS_DATESTAMP,
    ExifInterface.TAG_GPS_PROCESSING_METHOD,
    ExifInterface.TAG_GPS_SPEED,
    ExifInterface.TAG_GPS_SPEED_REF,
    ExifInterface.TAG_GPS_TRACK,
    ExifInterface.TAG_GPS_TRACK_REF,
    ExifInterface.TAG_GPS_IMG_DIRECTION,
    ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
    ExifInterface.TAG_GPS_DEST_BEARING,
    ExifInterface.TAG_GPS_DEST_BEARING_REF,
    ExifInterface.TAG_GPS_AREA_INFORMATION,
    ExifInterface.TAG_GPS_DOP,
    ExifInterface.TAG_GPS_H_POSITIONING_ERROR,
    // Camera, lens & shooting settings
    ExifInterface.TAG_MAKE,
    ExifInterface.TAG_MODEL,
    ExifInterface.TAG_SOFTWARE,
    ExifInterface.TAG_LENS_MAKE,
    ExifInterface.TAG_LENS_MODEL,
    ExifInterface.TAG_LENS_SPECIFICATION,
    ExifInterface.TAG_BODY_SERIAL_NUMBER,
    ExifInterface.TAG_LENS_SERIAL_NUMBER,
    ExifInterface.TAG_CAMERA_OWNER_NAME,
    ExifInterface.TAG_F_NUMBER,
    ExifInterface.TAG_APERTURE_VALUE,
    ExifInterface.TAG_EXPOSURE_TIME,
    ExifInterface.TAG_SHUTTER_SPEED_VALUE,
    ExifInterface.TAG_EXPOSURE_PROGRAM,
    ExifInterface.TAG_EXPOSURE_MODE,
    ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
    ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
    ExifInterface.TAG_ISO_SPEED,
    ExifInterface.TAG_RECOMMENDED_EXPOSURE_INDEX,
    ExifInterface.TAG_FOCAL_LENGTH,
    ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
    ExifInterface.TAG_FLASH,
    ExifInterface.TAG_WHITE_BALANCE,
    ExifInterface.TAG_LIGHT_SOURCE,
    ExifInterface.TAG_METERING_MODE,
    ExifInterface.TAG_SCENE_CAPTURE_TYPE,
    ExifInterface.TAG_SCENE_TYPE,
    ExifInterface.TAG_DIGITAL_ZOOM_RATIO,
    ExifInterface.TAG_CONTRAST,
    ExifInterface.TAG_SATURATION,
    ExifInterface.TAG_SHARPNESS,
    ExifInterface.TAG_GAIN_CONTROL,
    ExifInterface.TAG_SENSING_METHOD,
    ExifInterface.TAG_FILE_SOURCE,
    ExifInterface.TAG_CUSTOM_RENDERED,
    ExifInterface.TAG_SUBJECT_DISTANCE,
    ExifInterface.TAG_SUBJECT_DISTANCE_RANGE,
    ExifInterface.TAG_MAX_APERTURE_VALUE,
    ExifInterface.TAG_BRIGHTNESS_VALUE,
    // Descriptions, attribution & color space
    ExifInterface.TAG_IMAGE_DESCRIPTION,
    ExifInterface.TAG_USER_COMMENT,
    ExifInterface.TAG_ARTIST,
    ExifInterface.TAG_COPYRIGHT,
    ExifInterface.TAG_COLOR_SPACE,
    ExifInterface.TAG_GAMMA,
    ExifInterface.TAG_X_RESOLUTION,
    ExifInterface.TAG_Y_RESOLUTION,
    ExifInterface.TAG_RESOLUTION_UNIT
)

/** What one compression attempt ended up doing. "Already small" is only ever
 *  claimed when the pixels were readable and every quality step still failed
 *  to shrink the file — decode and save problems are Failed, never skipped. */
internal sealed interface CompressResult {
    /** Copy written to Pictures/Cura Compressed. savedBytes > 0. */
    data class Done(val savedBytes: Long, val newSize: Long, val qualityUsed: Int) : CompressResult

    /** Read fine, but even the fallback quality could not shrink it ≥5%. */
    data object AlreadySmall : CompressResult

    /** Could not read (stage=decode) or could not save (stage=insert/save). */
    data class Failed(val stage: String) : CompressResult
}

/** Decode → downscale → rotate → re-encode → copy EXIF & capture date →
 *  save one copy into Pictures/Cura Compressed via MediaStore. Never touches
 *  the original. */
internal fun compressImage(
    context: Context,
    item: MediaItem,
    quality: Int,
    maxEdge: Int
): CompressResult {
    val original = originalBytes(context, item)
    val sourceExif = readSourceExif(context, item.uri)
    val bitmap = decodeForCompress(context, item, maxEdge)
        ?: return CompressResult.Failed("decode")
    var tempFile: File? = null
    return try {
        val encoded = encodeBestEffort(bitmap, quality, original)
            ?: return CompressResult.AlreadySmall.also { bitmap.recycle() }
        val outWidth = bitmap.width
        val outHeight = bitmap.height
        bitmap.recycle()

        tempFile = writeJpegWithMetadata(
            context = context,
            item = item,
            jpegBytes = encoded.first,
            width = outWidth,
            height = outHeight,
            sourceExif = sourceExif
        )
        val finalSize = tempFile?.length() ?: encoded.first.size.toLong()
        val saved = original - finalSize
        if (original > 0L && saved <= 0L) {
            return CompressResult.AlreadySmall
        }

        val captureSec = Scanner.captureSecOf(item)
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "CURA_${item.displayName}.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Cura Compressed")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            if (captureSec > 0L) {
                put(MediaStore.Images.Media.DATE_TAKEN, captureSec * 1000L)
                put(MediaStore.MediaColumns.DATE_MODIFIED, captureSec)
            }
        }
        val newUri = resolver.insert(
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), values
        )
        if (newUri == null) {
            Log.w(COMPRESS_TAG, "MediaStore insert failed: ${item.displayName}")
            return CompressResult.Failed("insert")
        }

        val ok = try {
            val out = resolver.openOutputStream(newUri)
                ?: throw java.io.IOException("openOutputStream returned null")
            out.use { dst ->
                if (tempFile != null) {
                    tempFile.inputStream().use { src -> src.copyTo(dst) }
                } else {
                    dst.write(encoded.first)
                }
            }
            val commitValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
                if (captureSec > 0L) {
                    put(MediaStore.Images.Media.DATE_TAKEN, captureSec * 1000L)
                    put(MediaStore.MediaColumns.DATE_MODIFIED, captureSec)
                }
            }
            resolver.update(newUri, commitValues, null, null)
            true
        } catch (e: Exception) {
            Log.w(COMPRESS_TAG, "copy write failed: ${item.displayName}", e)
            runCatching { resolver.delete(newUri, null, null) } // drop the pending row
            false
        }
        if (!ok) return CompressResult.Failed("save")

        if (saved <= 0L) return CompressResult.AlreadySmall
        PhotoMind.invalidate()
        CompressResult.Done(saved, finalSize, encoded.second)
    } catch (e: Exception) {
        Log.w(COMPRESS_TAG, "compress failed: ${item.displayName}", e)
        if (!bitmap.isRecycled) bitmap.recycle()
        CompressResult.Failed("error")
    } finally {
        tempFile?.delete()
    }
}

/** Read EXIF from [uri], requesting unredacted GPS/location bytes when
 *  ACCESS_MEDIA_LOCATION is granted on Android 10+. */
private fun readSourceExif(context: Context, uri: Uri): ExifInterface? {
    val resolver = context.contentResolver
    val targetUri = if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_MEDIA_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    ) {
        runCatching { MediaStore.setRequireOriginal(uri) }.getOrDefault(uri)
    } else {
        uri
    }
    return runCatching {
        resolver.openInputStream(targetUri)?.use { ExifInterface(it) }
    }.getOrNull() ?: if (targetUri != uri) {
        runCatching {
            resolver.openInputStream(uri)?.use { ExifInterface(it) }
        }.getOrNull()
    } else {
        null
    }
}

/** Write [jpegBytes] to a temp file and stamp all preserved EXIF tags onto it
 *  (falling back to [Scanner.captureSecOf] when the source lacked EXIF dates). */
private fun writeJpegWithMetadata(
    context: Context,
    item: MediaItem,
    jpegBytes: ByteArray,
    width: Int,
    height: Int,
    sourceExif: ExifInterface?
): File? {
    val tempFile = runCatching {
        File.createTempFile("cura_comp_", ".jpg", context.cacheDir)
    }.getOrNull() ?: return null

    return try {
        tempFile.writeBytes(jpegBytes)
        val dstExif = ExifInterface(tempFile)
        if (sourceExif != null) {
            for (tag in PRESERVED_EXIF_TAGS) {
                val value = sourceExif.getAttribute(tag)
                if (!value.isNullOrEmpty()) {
                    dstExif.setAttribute(tag, value)
                }
            }
        }
        // Pixels are already rotated to upright in decodeForCompress().
        dstExif.setAttribute(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL.toString()
        )
        dstExif.setAttribute(ExifInterface.TAG_IMAGE_WIDTH, width.toString())
        dstExif.setAttribute(ExifInterface.TAG_IMAGE_LENGTH, height.toString())
        dstExif.setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, width.toString())
        dstExif.setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, height.toString())

        // If the original carried no EXIF capture time (e.g. PNG/WebP or
        // stripped JPEG), stamp the best known capture time so galleries still
        // place the compressed copy on the original day.
        if (dstExif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL).isNullOrBlank()) {
            val captureSec = Scanner.captureSecOf(item)
            if (captureSec > 0L) {
                val formatted = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
                    .format(Date(captureSec * 1000L))
                dstExif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, formatted)
                if (dstExif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED).isNullOrBlank()) {
                    dstExif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, formatted)
                }
                if (dstExif.getAttribute(ExifInterface.TAG_DATETIME).isNullOrBlank()) {
                    dstExif.setAttribute(ExifInterface.TAG_DATETIME, formatted)
                }
            }
        }

        dstExif.saveAttributes()
        tempFile
    } catch (e: Exception) {
        Log.w(COMPRESS_TAG, "EXIF copy failed for ${item.displayName}", e)
        tempFile
    }
}

/** Try the preset quality, then step down a notch or two before giving up.
 *  Returns encoded bytes + the quality that finally cleared the ≥5% bar, or
 *  null when even the fallback could not meaningfully shrink the photo. */
internal fun encodeBestEffort(bitmap: Bitmap, quality: Int, originalBytes: Long): Pair<ByteArray, Int>? {
    val ladder = linkedSetOf(quality, maxOf(40, quality - 20), maxOf(40, quality - 35))
    for (q in ladder) {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, q, baos)
        val bytes = baos.toByteArray()
        if (originalBytes <= 0L || bytes.size.toLong() < (originalBytes * 0.95).toLong()) {
            return bytes to q
        }
    }
    return null
}

/**
 * Decode a photo at ~maxEdge long edge with EXIF rotation applied.
 *
 * CRITICAL: with inJustDecodeBounds=true, BitmapFactory.decodeStream ALWAYS
 * returns null by design — it only fills in outWidth/outHeight. Because
 * `stream?.use { decode(...) }` evaluates to the LAMBDA's result, elvis- or
 * run-checking that chain (the original bug) made the null-check fire on
 * every single photo: decode failed 100% of the time and every image was
 * reported "already tiny" — later, honestly, "couldn't read". The stream-open
 * null-check below is therefore a plain `if (x == null)` on its own line,
 * and the decode call is a statement whose result is discarded (bounds) or
 * captured separately (full decode).
 */
internal fun decodeForCompress(
    context: android.content.Context,
    item: MediaItem,
    maxEdge: Int
): Bitmap? {
    return try {
        val resolver = context.contentResolver

        // ── bounds pass: decodeStream returns null ON PURPOSE here ──
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = resolver.openInputStream(item.uri)
        if (boundsStream == null) {
            Log.w(COMPRESS_TAG, "stream open failed: ${item.displayName}")
            return null
        }
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            Log.w(COMPRESS_TAG, "unreadable bounds ${bounds.outWidth}x${bounds.outHeight}: ${item.displayName}")
            return null
        }

        // Sample so the decoded long edge is below 2×maxEdge, then scale exactly.
        var sample = 1
        val srcEdge = maxOf(bounds.outWidth, bounds.outHeight)
        if (srcEdge > maxEdge) {
            while (srcEdge / (sample * 2) >= maxEdge) sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }

        // ── real decode pass: same discipline, result captured explicitly ──
        val imageStream = resolver.openInputStream(item.uri)
        if (imageStream == null) {
            Log.w(COMPRESS_TAG, "decode stream failed: ${item.displayName}")
            return null
        }
        val decoded = imageStream.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
        if (decoded == null) {
            Log.w(COMPRESS_TAG, "decode failed (corrupt or unsupported data): ${item.displayName}")
            return null
        }
        var current = decoded
        if (current.width <= 0 || current.height <= 0) {
            current.recycle()
            Log.w(COMPRESS_TAG, "decoded empty bitmap: ${item.displayName}")
            return null
        }

        val degrees = rotationDegrees(context, item.uri)
        if (degrees != 0f) {
            val m = Matrix().apply { postRotate(degrees) }
            val rotated = Bitmap.createBitmap(current, 0, 0, current.width, current.height, m, true)
            if (rotated != current) current.recycle()
            current = rotated
        }

        // Exact downscale to maxEdge — inSampleSize alone can leave the edge up
        // to 2× the target, which wastes most of the possible savings.
        val longEdge = maxOf(current.width, current.height)
        if (longEdge > maxEdge) {
            val scale = maxEdge.toFloat() / longEdge
            val scaled = Bitmap.createScaledBitmap(
                current,
                (current.width * scale).toInt().coerceAtLeast(1),
                (current.height * scale).toInt().coerceAtLeast(1),
                true
            )
            if (scaled != current) current.recycle()
            current = scaled
        }
        current
    } catch (e: Exception) {
        Log.w(COMPRESS_TAG, "decode failed: ${item.displayName}", e)
        null
    }
}

/** MediaStore size, with a statSize fallback when the row reports 0. */
internal fun originalBytes(context: android.content.Context, item: MediaItem): Long {
    if (item.sizeBytes > 0L) return item.sizeBytes
    return try {
        context.contentResolver.openFileDescriptor(item.uri, "r")?.use { it.statSize } ?: 0L
    } catch (_: Exception) {
        0L
    }
}

internal fun rotationDegrees(context: android.content.Context, uri: android.net.Uri): Float = try {
    val ex = context.contentResolver.openInputStream(uri)?.use {
        androidx.exifinterface.media.ExifInterface(it)
    } ?: return 0f
    when (ex.getAttributeInt(
        androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
        androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL
    )) {
        androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
} catch (_: Exception) {
    0f
}
