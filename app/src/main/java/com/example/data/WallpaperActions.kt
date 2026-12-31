package com.example.data

import android.app.WallpaperManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private const val TAG = "WallpaperActions"

enum class WallpaperTarget(val label: String) {
    HOME("Home screen"),
    LOCK("Lock screen"),
    BOTH("Home & lock screen"),
}

object WallpaperActions {

    private fun decodeWallpaperBitmap(context: Context, item: WallpaperItem): Bitmap? {
        return when (val source = item.source) {
            is WallpaperSource.Bundled -> {
                BitmapFactory.decodeResource(context.resources, source.drawableRes)
            }
            is WallpaperSource.LocalFile -> {
                val file = WallpaperAiService.fileForName(context, source.fileName)
                if (file.exists()) {
                    BitmapFactory.decodeFile(file.absolutePath)
                } else {
                    null
                }
            }
        }
    }

    suspend fun applyWallpaper(
        context: Context,
        item: WallpaperItem,
        target: WallpaperTarget,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val bitmap = decodeWallpaperBitmap(context, item)
                ?: return@withContext Result.failure(IllegalStateException("Wallpaper image not found."))
            val manager = WallpaperManager.getInstance(context.applicationContext)
            val flags = when (target) {
                WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
                WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
                WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
            }
            manager.setBitmap(bitmap, null, true, flags)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to apply wallpaper", e)
            Result.failure(e)
        }
    }

    suspend fun saveToGallery(
        context: Context,
        item: WallpaperItem,
        resolution: ResolutionTier,
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val bitmap = decodeWallpaperBitmap(context, item)
                ?: return@withContext Result.failure(IllegalStateException("Wallpaper image not found."))
            val sanitizedTitle = item.title
                .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                .trim('_')
                .ifBlank { "lumora_wallpaper" }
            val displayName = "${sanitizedTitle}_${resolution.wireValue}_${System.currentTimeMillis()}.jpg"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val contentValues = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/Lumora Walls"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                    ?: return@withContext Result.failure(IllegalStateException("Could not create MediaStore entry."))

                resolver.openOutputStream(uri)?.use { stream ->
                    val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, 96, stream)
                    if (!ok) {
                        resolver.delete(uri, null, null)
                        return@withContext Result.failure(IllegalStateException("Failed to encode JPEG image."))
                    }
                } ?: run {
                    resolver.delete(uri, null, null)
                    return@withContext Result.failure(IllegalStateException("Failed to open output stream."))
                }

                contentValues.clear()
                contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
                Result.success("Saved to Pictures/Lumora Walls")
            } else {
                // Zero-permission fallback for API 24-28 into app-specific Pictures directory
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                    ?: File(context.filesDir, "saved_wallpapers")
                if (!dir.exists()) dir.mkdirs()
                val outFile = File(dir, displayName)
                FileOutputStream(outFile).use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 96, stream)
                }
                Result.success("Saved to Lumora Walls folder")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save wallpaper", e)
            Result.failure(e)
        }
    }
}
