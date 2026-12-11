package com.example.motivational.qoutes.share

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.motivational.qoutes.R
import java.io.File
import java.io.IOException
import kotlin.math.max

/** Where finished cards go: a private cache for sharing, or the gallery when the user taps Save. */
object CardFiles {
    private const val QUALITY = 92
    private const val KEEP_MS = 24 * 60 * 60 * 1000L
    private const val MAX_PHOTO_PX = 2048

    /** Only this folder is visible to other apps (share_paths.xml). */
    fun forSharing(context: Context, card: Bitmap, name: String): Uri {
        val file = File(folder(context), "$name.jpg")
        file.outputStream().use { card.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
        return FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
    }

    private fun folder(context: Context): File {
        val folder = File(context.cacheDir, "share").apply { mkdirs() }
        val old = System.currentTimeMillis() - KEEP_MS
        folder.listFiles()?.filter { it.lastModified() < old }?.forEach { it.delete() }
        return folder
    }

    /** An empty place in the same folder for a film, and the address other apps get. */
    fun videoForSharing(context: Context, name: String): Pair<File, Uri> {
        val file = File(folder(context), "$name.mp4")
        return file to FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
    }

    @Throws(IOException::class)
    fun saveVideoToGallery(context: Context, film: File, name: String) {
        val album = context.getString(R.string.app_name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.mp4")
                put(MediaStore.MediaColumns.MIME_TYPE, CardVideo.MIME)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$album")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("MediaStore refused the video")
            try {
                val stream = resolver.openOutputStream(uri) ?: throw IOException("No stream for $uri")
                stream.use { out -> film.inputStream().use { it.copyTo(out) } }
                resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            } catch (e: IOException) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val movies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
            val file = File(File(movies, album).apply { mkdirs() }, "${name}_${System.currentTimeMillis()}.mp4")
            film.copyTo(file, overwrite = true)
            MediaScannerConnection.scanFile(context, arrayOf(file.path), arrayOf(CardVideo.MIME), null)
        }
    }

    /** True when the gallery needs the old storage permission first (Android 9 and lower). */
    val needsStoragePermission: Boolean get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    @Throws(IOException::class)
    fun saveToGallery(context: Context, card: Bitmap, name: String) {
        val album = context.getString(R.string.app_name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.jpg")
                put(MediaStore.MediaColumns.MIME_TYPE, ShareIntents.MIME)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$album")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("MediaStore refused the image")
            try {
                val stream = resolver.openOutputStream(uri) ?: throw IOException("No stream for $uri")
                stream.use { card.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
                resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            } catch (e: IOException) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val file = File(File(pictures, album).apply { mkdirs() }, "${name}_${System.currentTimeMillis()}.jpg")
            file.outputStream().use { card.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
            MediaScannerConnection.scanFile(context, arrayOf(file.path), arrayOf(ShareIntents.MIME), null)
        }
    }

    /** A photo the user picked, small enough to draw. Android 8 ignores the camera's rotation flag. */
    @Throws(IOException::class)
    fun decodePhoto(context: Context, photo: Uri): Bitmap {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, photo)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = max(info.size.width, info.size.height)
                if (longest > MAX_PHOTO_PX) {
                    val scale = MAX_PHOTO_PX.toFloat() / longest
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1)
                    )
                }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(photo).use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply { inSampleSize = 1 }
        while (max(bounds.outWidth, bounds.outHeight) / options.inSampleSize > MAX_PHOTO_PX) {
            options.inSampleSize *= 2
        }
        return resolver.openInputStream(photo).use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("Not an image: $photo")
    }
}
