package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

private const val PHOTO_HELPER_TAG = "EquipmentPhotoHelper"

/**
 * Handles full-resolution FileProvider camera capture URIs, persistent app-internal equipment
 * photo storage, and memory-safe downscaled Bitmap decoding for Gemini AI data-plate vision.
 */
object EquipmentPhotoHelper {

    private fun equipmentPhotosDir(context: Context): File {
        val dir = File(context.filesDir, "photos/equipment")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    /**
     * Creates a persistent JPEG file inside `files/photos/equipment/` and returns its FileProvider
     * content URI for zero-permission `ActivityResultContracts.TakePicture()`.
     */
    fun createEquipmentPhotoCaptureUri(context: Context, prefix: String = "plate"): Pair<Uri, File> {
        val dir = equipmentPhotosDir(context)
        val file = File(dir, "eq_${prefix}_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return uri to file
    }

    /**
     * Copies a user-selected Photo Picker URI into persistent app-internal storage (resized safely
     * to <= 1600px) so visual equipment history thumbnails remain accessible after app restarts.
     */
    fun persistPickedPhotoToEquipmentDir(context: Context, sourceUri: Uri, prefix: String = "equip"): Uri? {
        return runCatching {
            val bitmap = decodeScaledBitmap(context, sourceUri, maxDimensionPx = 1600) ?: return null
            val dir = equipmentPhotosDir(context)
            val destFile = File(dir, "eq_${prefix}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(destFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
            }
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                destFile
            )
        }.onFailure { e ->
            Log.e(PHOTO_HELPER_TAG, "Failed to persist picked equipment photo", e)
        }.getOrNull()
    }

    /**
     * Memory-safe downscaled Bitmap decoder keeping data-plate text sharp (<= 1600px)
     * while staying well below the 20MB Gemini AI Logic inline payload limit.
     */
    fun decodeScaledBitmap(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int = 1600
    ): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            while (longest / sampleSize > maxDimensionPx) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }.onFailure { e ->
            Log.e(PHOTO_HELPER_TAG, "Failed to decode equipment bitmap from $uri", e)
        }.getOrNull()
    }
}
