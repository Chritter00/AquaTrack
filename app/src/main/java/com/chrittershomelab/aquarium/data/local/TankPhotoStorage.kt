package com.chrittershomelab.aquarium.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class TankPhotoTransform(
    val panX: Float = 0f,
    val panY: Float = 0f,
    val zoom: Float = 1f,
    val rotationDeg: Float = 0f
)

data class TankPhotoEditDraft(
    val photoFileName: String? = null,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val zoom: Float = 1f,
    val rotationDeg: Float = 0f,
    val photoUpdatedAt: Long = 0L,
    /** Key of staged source/display files inside tank_photos (null if unchanged). */
    val pendingSourceKey: String? = null,
    val pendingDisplayKey: String? = null,
    val removed: Boolean = false
)

enum class TankPhotoAspectOption(
    val label: String,
    val aspectRatio: Float
) {
    LANDSCAPE_16_9("16:9", 16f / 9f),
    LANDSCAPE_4_3("4:3", 4f / 3f),
    PORTRAIT_3_4("3:4", 3f / 4f);

    val isPortrait: Boolean
        get() = aspectRatio < 1f

    companion object {
        fun closestTo(aspectRatio: Float?): TankPhotoAspectOption {
            if (aspectRatio == null || !aspectRatio.isFinite() || aspectRatio <= 0f) {
                return LANDSCAPE_16_9
            }
            return entries.minByOrNull { abs(it.aspectRatio - aspectRatio) } ?: LANDSCAPE_16_9
        }
    }
}

/**
 * Pure geometry helper shared between the live Compose preview and the JPEG baker
 * so the saved display image matches the crop editor accurately at any angle or zoom.
 *
 * Transform order (viewport coordinates):
 *   1. Translate to viewport center (cropW/2, cropH/2)
 *   2. Rotate by rotationDeg
 *   3. Translate in image-local space by (panXLocal, panYLocal)
 *   4. Scale by effectiveScale = minCoverScale * zoom
 *   5. Draw source bitmap centered at origin
 *
 * Normalized pan values (panX, panY in [-1, 1]) express fraction of the exact
 * maximum allowed local offset so the image always covers the crop frame cleanly
 * with zero empty corners, even when the user rotates or changes zoom.
 */
object TankPhotoTransformMath {
    const val CROP_ASPECT_RATIO = 16f / 9f
    const val PORTRAIT_CROP_ASPECT_RATIO = 3f / 4f
    const val PORTRAIT_THRESHOLD = 0.95f
    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 5f
    const val MIN_STRAIGHTEN_DEG = -15f
    const val MAX_STRAIGHTEN_DEG = 15f
    const val STRAIGHTEN_SNAP_THRESHOLD_DEG = 0.35f

    /** Returns true when an image's width/height ratio represents a portrait (taller-than-wide) photo. */
    fun isPortraitAspect(aspectRatio: Float?): Boolean {
        return aspectRatio != null && aspectRatio.isFinite() && aspectRatio > 0f && aspectRatio < PORTRAIT_THRESHOLD
    }

    /** Picks a sensible default crop aspect ratio for a newly imported tank photo. */
    fun defaultAspectForImage(imageAspectRatio: Float?): Float {
        return if (isPortraitAspect(imageAspectRatio)) PORTRAIT_CROP_ASPECT_RATIO else CROP_ASPECT_RATIO
    }

    /** Bounding extents of the crop box expressed in the image's rotated local frame. */
    fun requiredImageExtents(
        cropWidth: Float,
        cropHeight: Float,
        rotationDeg: Float
    ): Pair<Float, Float> {
        val rad = Math.toRadians(rotationDeg.toDouble())
        val c = abs(cos(rad)).toFloat()
        val s = abs(sin(rad)).toFloat()
        val reqW = cropWidth * c + cropHeight * s
        val reqH = cropWidth * s + cropHeight * c
        return reqW to reqH
    }

    /** Minimum scale factor ensuring the rotated image completely covers the crop box. */
    fun minCoverScale(
        imageWidth: Float,
        imageHeight: Float,
        cropWidth: Float,
        cropHeight: Float,
        rotationDeg: Float
    ): Float {
        if (imageWidth <= 0f || imageHeight <= 0f || cropWidth <= 0f || cropHeight <= 0f) return 1f
        val (reqW, reqH) = requiredImageExtents(cropWidth, cropHeight, rotationDeg)
        return max(reqW / imageWidth, reqH / imageHeight)
    }

    /** Maximum allowed image-local pan offsets (px) at the given zoom and rotation. */
    fun maxLocalPan(
        imageWidth: Float,
        imageHeight: Float,
        cropWidth: Float,
        cropHeight: Float,
        rotationDeg: Float,
        zoom: Float
    ): Pair<Float, Float> {
        val clampedZoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val (reqW, reqH) = requiredImageExtents(cropWidth, cropHeight, rotationDeg)
        val scale = minCoverScale(imageWidth, imageHeight, cropWidth, cropHeight, rotationDeg) * clampedZoom
        val maxX = max(0f, (scale * imageWidth - reqW) / 2f)
        val maxY = max(0f, (scale * imageHeight - reqH) / 2f)
        return maxX to maxY
    }

    /** Builds the Android [Matrix] matching the exact preview coordinate convention. */
    fun buildDrawMatrix(
        imageWidth: Float,
        imageHeight: Float,
        cropWidth: Float,
        cropHeight: Float,
        transform: TankPhotoTransform
    ): Matrix {
        val clampedZoom = transform.zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val clampedPanX = transform.panX.coerceIn(-1f, 1f)
        val clampedPanY = transform.panY.coerceIn(-1f, 1f)
        val scale = minCoverScale(imageWidth, imageHeight, cropWidth, cropHeight, transform.rotationDeg) * clampedZoom
        val (maxX, maxY) = maxLocalPan(imageWidth, imageHeight, cropWidth, cropHeight, transform.rotationDeg, clampedZoom)
        val panXLocal = clampedPanX * maxX
        val panYLocal = clampedPanY * maxY

        return Matrix().apply {
            // 5. Center source image at origin
            postTranslate(-imageWidth / 2f, -imageHeight / 2f)
            // 4. Scale to cover * zoom
            postScale(scale, scale)
            // 3. Apply image-local pan
            postTranslate(panXLocal, panYLocal)
            // 2. Rotate around center
            postRotate(transform.rotationDeg)
            // 1. Place at viewport center
            postTranslate(cropWidth / 2f, cropHeight / 2f)
        }
    }

    /**
     * Applies a screen-space drag delta `(dragX, dragY)` to normalized pan coordinates,
     * rotating the delta into the image's local frame and clamping to [-1, 1].
     */
    fun applyScreenDrag(
        currentPanX: Float,
        currentPanY: Float,
        dragX: Float,
        dragY: Float,
        imageWidth: Float,
        imageHeight: Float,
        cropWidth: Float,
        cropHeight: Float,
        rotationDeg: Float,
        zoom: Float
    ): Pair<Float, Float> {
        val (maxX, maxY) = maxLocalPan(imageWidth, imageHeight, cropWidth, cropHeight, rotationDeg, zoom)
        val rad = Math.toRadians((-rotationDeg).toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val localDx = dragX * c - dragY * s
        val localDy = dragX * s + dragY * c

        val newPanX = if (maxX > 0.5f) {
            ((currentPanX.coerceIn(-1f, 1f) * maxX) + localDx) / maxX
        } else {
            0f
        }
        val newPanY = if (maxY > 0.5f) {
            ((currentPanY.coerceIn(-1f, 1f) * maxY) + localDy) / maxY
        } else {
            0f
        }
        return newPanX.coerceIn(-1f, 1f) to newPanY.coerceIn(-1f, 1f)
    }

    /** Normalizes any angle to (-180, 180]. */
    fun normalizeDegrees(deg: Float): Float {
        var d = deg % 360f
        if (d > 180f) d -= 360f
        if (d <= -180f) d += 360f
        return d
    }

    /** Splits a stored total rotation into a 90°-step base angle and a straighten offset in [-15, 15]. */
    fun decomposeRotation(totalDeg: Float): Pair<Int, Float> {
        val normalized = normalizeDegrees(totalDeg)
        val steps = (normalized / 90f).roundToInt()
        val base = ((steps * 90) % 360 + 360) % 360
        val remainder = normalizeDegrees(normalized - base)
            .coerceIn(MIN_STRAIGHTEN_DEG, MAX_STRAIGHTEN_DEG)
        return base to remainder
    }

    fun formatLightHours(hours: Float): String {
        val clamped = hours.coerceIn(0f, 24f)
        val rounded = (clamped * 10f).roundToInt() / 10f
        return if (abs(rounded - rounded.roundToInt()) < 0.05f) {
            "${rounded.roundToInt()}h"
        } else {
            String.format(Locale.US, "%.1fh", rounded)
        }
    }

    fun formatTempLabel(
        tempF: Double?,
        temperatureUnit: com.chrittershomelab.aquarium.domain.TemperatureUnit =
            com.chrittershomelab.aquarium.domain.TemperatureUnit.FAHRENHEIT
    ): String {
        return if (tempF == null || !tempF.isFinite()) {
            "--"
        } else {
            String.format(Locale.US, "%.1f%s", temperatureUnit.toDisplayValue(tempF), temperatureUnit.shortLabel)
        }
    }
}

/**
 * Manages persistent tank photos under `filesDir/tank_photos/`.
 *
 * Files are stored as:
 * - `<tankId>_source.jpg`: EXIF-normalized upright image used by the Adjust / Straighten editor.
 * - `<tankId>_display.jpg`: Baked 16:9 cropped JPEG (max width 1600px) rendered on Home & Edit screens.
 */
object TankPhotoStorage {
    private const val DIR_NAME = "tank_photos"
    private const val MAX_SOURCE_DIMENSION = 2400
    private const val MAX_DISPLAY_WIDTH = 1600
    private const val SOURCE_JPEG_QUALITY = 92
    private const val DISPLAY_JPEG_QUALITY = 90

    fun photosDir(context: Context): File {
        return File(context.applicationContext.filesDir, DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
    }

    fun sourceFileName(key: String): String = "${key}_source.jpg"
    fun displayFileName(key: String): String = "${key}_display.jpg"

    fun sourceFile(context: Context, key: String): File =
        File(photosDir(context), sourceFileName(key))

    fun displayFile(context: Context, key: String): File =
        File(photosDir(context), displayFileName(key))

    fun resolveDisplayFile(context: Context, photoFileName: String?): File? {
        if (photoFileName.isNullOrBlank()) return null
        val file = File(photosDir(context), photoFileName)
        return file.takeIf { it.exists() && it.length() > 0L }
    }

    fun resolveSourceFile(context: Context, tankId: Long, pendingSourceKey: String? = null): File? {
        if (!pendingSourceKey.isNullOrBlank()) {
            val staged = sourceFile(context, pendingSourceKey)
            if (staged.exists() && staged.length() > 0L) return staged
        }
        if (tankId > 0L) {
            val saved = sourceFile(context, tankId.toString())
            if (saved.exists() && saved.length() > 0L) return saved
        }
        return null
    }

    /**
     * Copies and EXIF-normalizes a picked image URI into `filesDir/tank_photos/<key>_source.jpg`.
     * Returns the saved file on success, or null if decoding fails.
     */
    suspend fun importSourcePhoto(
        context: Context,
        sourceUri: Uri,
        key: String
    ): File? = importNormalizedSourceToFile(context, sourceUri, sourceFile(context, key))

    /**
     * Copies and EXIF-normalizes a picked image URI into [destination].
     * Returns the saved file on success, or null if decoding fails.
     */
    suspend fun importNormalizedSourceToFile(
        context: Context,
        sourceUri: Uri,
        destination: File
    ): File? = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val parent = destination.parentFile?.apply { if (!exists()) mkdirs() } ?: photosDir(appContext)
        val tempRaw = File(parent, "${destination.nameWithoutExtension}_${System.currentTimeMillis()}_raw.tmp")
        try {
            val input = appContext.contentResolver.openInputStream(sourceUri) ?: return@withContext null
            input.use { stream ->
                FileOutputStream(tempRaw).use { out ->
                    stream.copyTo(out)
                }
            }
            if (!tempRaw.exists() || tempRaw.length() <= 0L) return@withContext null

            val orientation = runCatching {
                ExifInterface(tempRaw.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val decoded = decodeSampledBitmap(tempRaw, MAX_SOURCE_DIMENSION) ?: return@withContext null
            val upright = try {
                applyExifOrientation(decoded, orientation)
            } catch (_: Throwable) {
                decoded
            }

            val savedOk = saveJpeg(upright, destination, SOURCE_JPEG_QUALITY)
            if (upright !== decoded) {
                upright.recycle()
            }
            decoded.recycle()
            if (savedOk) destination else null
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { if (tempRaw.exists()) tempRaw.delete() }
        }
    }

    /**
     * Bakes the given source file + transform into `<outputKey>_display.jpg`
     * using the provided crop [aspectRatio] (defaults to 16:9 landscape).
     */
    suspend fun bakeDisplayPhoto(
        context: Context,
        sourceFile: File,
        outputKey: String,
        transform: TankPhotoTransform,
        aspectRatio: Float = TankPhotoTransformMath.CROP_ASPECT_RATIO
    ): File? = bakeCroppedPhotoToFile(
        sourceFile = sourceFile,
        destination = displayFile(context, outputKey),
        transform = transform,
        aspectRatio = aspectRatio,
        maxDimension = MAX_DISPLAY_WIDTH,
        minDimension = 960,
        quality = DISPLAY_JPEG_QUALITY
    )

    /**
     * Reads only the image bounds (no pixel allocation) and returns width / height,
     * or null if the file does not exist or cannot be decoded.
     */
    fun readImageAspectRatio(file: File?): Float? {
        if (file == null || !file.exists() || file.length() <= 0L) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                bounds.outWidth.toFloat() / bounds.outHeight.toFloat()
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Renders and exports a cropped, zoomed, straightened, and rotated JPEG bitmap
     * matching the live preview geometry to [destination].
     */
    suspend fun bakeCroppedPhotoToFile(
        sourceFile: File,
        destination: File,
        transform: TankPhotoTransform,
        aspectRatio: Float = TankPhotoTransformMath.CROP_ASPECT_RATIO,
        maxDimension: Int = MAX_DISPLAY_WIDTH,
        minDimension: Int = 512,
        quality: Int = DISPLAY_JPEG_QUALITY
    ): File? = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return@withContext null
        val sourceBitmap = decodeSampledBitmap(sourceFile, MAX_SOURCE_DIMENSION) ?: return@withContext null
        var outputBitmap: Bitmap? = null
        try {
            val safeAspect = aspectRatio.coerceAtLeast(0.1f)
            val baseWidth = min(maxDimension, max(minDimension, max(sourceBitmap.width, sourceBitmap.height)))
            val outWidth = if (safeAspect >= 1f) baseWidth else (baseWidth * safeAspect).roundToInt().coerceAtLeast(1)
            val outHeight = (outWidth / safeAspect).roundToInt().coerceAtLeast(1)
            val result = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
            outputBitmap = result

            val canvas = Canvas(result)
            canvas.drawColor(Color.rgb(7, 21, 26)) // OceanAbyss fallback (never visible when clamped)
            val matrix = TankPhotoTransformMath.buildDrawMatrix(
                imageWidth = sourceBitmap.width.toFloat(),
                imageHeight = sourceBitmap.height.toFloat(),
                cropWidth = outWidth.toFloat(),
                cropHeight = outHeight.toFloat(),
                transform = transform
            )
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(sourceBitmap, matrix, paint)

            if (saveJpeg(result, destination, quality)) destination else null
        } catch (_: Throwable) {
            null
        } finally {
            outputBitmap?.recycle()
            sourceBitmap.recycle()
        }
    }

    /**
     * Commits staged edit files to the permanent `<tankId>_source.jpg` and `<tankId>_display.jpg`
     * files when the user taps Save in Edit Aquarium. Returns the final `photoFileName` (or null).
     */
    suspend fun commitPendingEdit(
        context: Context,
        tankId: Long,
        draft: TankPhotoEditDraft
    ): String? = withContext(Dispatchers.IO) {
        val dir = photosDir(context)
        val permanentKey = tankId.toString()
        val permSource = File(dir, sourceFileName(permanentKey))
        val permDisplay = File(dir, displayFileName(permanentKey))

        if (draft.removed) {
            deleteQuietly(permSource)
            deleteQuietly(permDisplay)
            discardPendingEdit(context, draft)
            return@withContext null
        }

        // Promote new source file if one was picked
        if (!draft.pendingSourceKey.isNullOrBlank()) {
            val stagedSource = File(dir, sourceFileName(draft.pendingSourceKey))
            if (stagedSource.exists() && stagedSource.length() > 0L) {
                replaceFile(stagedSource, permSource)
            }
        }

        // Promote baked display file if one was generated
        if (!draft.pendingDisplayKey.isNullOrBlank()) {
            val stagedDisplay = File(dir, displayFileName(draft.pendingDisplayKey))
            if (stagedDisplay.exists() && stagedDisplay.length() > 0L) {
                replaceFile(stagedDisplay, permDisplay)
            }
        }

        // Clean up any leftover staged files
        discardPendingEdit(context, draft)

        if (permDisplay.exists() && permDisplay.length() > 0L) {
            permDisplay.name
        } else {
            null
        }
    }

    /** Deletes temporary staging files created during a cancelled editor session. */
    suspend fun discardPendingEdit(
        context: Context,
        draft: TankPhotoEditDraft
    ) = withContext(Dispatchers.IO) {
        val dir = photosDir(context)
        draft.pendingSourceKey?.let { key ->
            deleteQuietly(File(dir, sourceFileName(key)))
        }
        draft.pendingDisplayKey?.let { key ->
            deleteQuietly(File(dir, displayFileName(key)))
        }
    }

    /** Deletes both source and display files for a tank (used on tank deletion). */
    suspend fun deletePhotosForTank(context: Context, tankId: Long) = withContext(Dispatchers.IO) {
        if (tankId <= 0L) return@withContext
        val key = tankId.toString()
        deleteQuietly(sourceFile(context, key))
        deleteQuietly(displayFile(context, key))
    }

    fun decodePreviewBitmap(file: File, maxDimension: Int = 1400): Bitmap? {
        return decodeSampledBitmap(file, maxDimension)
    }

    private fun decodeSampledBitmap(file: File, maxDimension: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val longest = max(bounds.outWidth, bounds.outHeight)
            while (longest / sampleSize > maxDimension * 1.5f) {
                sampleSize *= 2
            }

            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, options)
        } catch (_: Throwable) {
            null
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun saveJpeg(bitmap: Bitmap, destination: File, quality: Int): Boolean {
        return try {
            destination.parentFile?.mkdirs()
            val temp = File(destination.parentFile, "${destination.name}.tmp")
            FileOutputStream(temp).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            replaceFile(temp, destination)
            destination.exists() && destination.length() > 0L
        } catch (_: Throwable) {
            false
        }
    }

    private fun replaceFile(source: File, target: File) {
        if (target.exists()) target.delete()
        if (!source.renameTo(target)) {
            source.copyTo(target, overwrite = true)
            source.delete()
        }
    }

    private fun deleteQuietly(file: File) {
        runCatching {
            if (file.exists()) file.delete()
        }
    }
}
