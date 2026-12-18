package com.example.motivational.qoutes.utils

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.annotation.MainThread
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import androidx.core.view.drawToBitmap
import com.example.motivational.qoutes.BuildConfig
import com.example.motivational.qoutes.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream

enum class ShareTarget(val packageName: String?, @StringRes val label: Int, val key: String) {
    MORE(null, R.string.share_more, "more"),
    INSTAGRAM("com.instagram.android", R.string.share_instagram, "instagram"),
    TIKTOK("com.zhiliaoapp.musically", R.string.share_tiktok, "tiktok"),
    FACEBOOK("com.facebook.katana", R.string.share_facebook, "facebook"),
    WHATSAPP("com.whatsapp", R.string.share_whatsapp, "whatsapp"),
    X("com.twitter.android", R.string.share_x, "x")
}

/** An app that was handed a picture may open it later (a draft, a queued message): keep it for a day. */
internal const val SHARED_KEEP_MILLIS = 24L * 60 * 60 * 1000

internal fun prepareShareDirectory(directory: File, now: Long = System.currentTimeMillis()) {
    if (!directory.mkdirs() && !directory.isDirectory) throw IOException("Cannot create $directory")
    val files = directory.listFiles() ?: throw IOException("Cannot list $directory")
    for (file in files) {
        val ours = file.isFile && file.name.startsWith("quote_") && file.name.endsWith(".jpg")
        val modified = file.lastModified()
        // Best effort: an unknown age (0) is kept, and an old file that will not go (Android may have
        // cleared it meanwhile) must not stop a new share.
        if (ours && modified > 0 && now - modified > SHARED_KEEP_MILLIS) file.delete()
    }
}

object ShareImage {
    private const val MIME_TYPE = "image/jpeg"
    private const val ALBUM = "Daily Quotes"
    private var lastShareMillis = 0L

    @MainThread
    fun capture(card: View): Bitmap {
        check(Looper.myLooper() == Looper.getMainLooper())
        return card.drawToBitmap()
    }

    /** Draws on [source] itself when it can: a second full-screen bitmap is a lot of memory on a tablet. */
    fun withMark(source: Bitmap, appName: String, density: Float): Bitmap {
        val copy = if (source.isMutable) source else checkNotNull(source.copy(Bitmap.Config.ARGB_8888, true))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = 217
            textSize = 12f * density
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            setShadowLayer(2f * density, 0f, density, Color.DKGRAY)
        }
        val baseline = copy.height - 20f * density - paint.descent()
        val centerX = copy.width / 2f
        val halfWidth = paint.measureText(appName) / 2f + 8f * density
        val metrics = paint.fontMetrics
        val top = baseline + metrics.ascent - 4f * density
        val bottom = baseline + metrics.descent + 4f * density
        val radius = (bottom - top) / 2f
        val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            alpha = 90
        }
        val canvas = Canvas(copy)
        canvas.drawRoundRect(centerX - halfWidth, top, centerX + halfWidth, bottom, radius, radius, pill)
        canvas.drawText(appName, centerX, baseline, paint)
        return copy
    }

    suspend fun write(context: Context, bitmap: Bitmap): Uri = withContext(Dispatchers.IO) {
        synchronized(this@ShareImage) {
            val directory = File(context.cacheDir, "shared")
            prepareShareDirectory(directory)
            lastShareMillis = maxOf(System.currentTimeMillis(), lastShareMillis + 1)
            val file = File(directory, "quote_$lastShareMillis.jpg")
            writeNewJpeg(file, bitmap)
            FileProvider.getUriForFile(context, BuildConfig.APPLICATION_ID + ".provider", file)
        }
    }

    fun send(activity: Activity, uri: Uri, caption: String, target: ShareTarget): Boolean {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            val destination = if (target.packageName == null) {
                Intent.createChooser(intent, activity.getString(target.label))
            } else {
                intent.setPackage(target.packageName)
            }
            activity.startActivity(destination)
            true
        } catch (e: ActivityNotFoundException) {
            val message = if (target.packageName == null) {
                activity.getString(R.string.share_failed)
            } else {
                activity.getString(R.string.share_app_missing, activity.getString(target.label))
            }
            Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
            false
        }
    }

    suspend fun saveToGallery(context: Context, bitmap: Bitmap, name: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    saveMediaStore(context, bitmap, name)
                } else {
                    savePicturesFile(context, bitmap, name)
                }
                true
            } catch (e: IOException) {
                Log.e("ShareImage", "Gallery write failed", e)
                false
            } catch (e: SecurityException) {
                Log.e("ShareImage", "Gallery access denied", e)
                false
            }
        }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveMediaStore(context: Context, bitmap: Bitmap, name: String) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, MIME_TYPE)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$ALBUM")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Cannot create gallery entry")
        var published = false
        try {
            val stream = resolver.openOutputStream(uri) ?: throw IOException("Cannot open $uri")
            stream.use { writeJpeg(bitmap, it) }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            published = resolver.update(uri, values, null, null) == 1
            if (!published) throw IOException("Cannot publish $uri")
        } finally {
            if (!published) resolver.delete(uri, null, null)
        }
    }

    private fun savePicturesFile(context: Context, bitmap: Bitmap, name: String) {
        val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val album = File(pictures, ALBUM)
        if (!album.mkdirs() && !album.isDirectory) throw IOException("Cannot create $album")
        val file = File(album, name)
        writeNewJpeg(file, bitmap)
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(MIME_TYPE), null)
    }

    private fun writeNewJpeg(file: File, bitmap: Bitmap) {
        if (!file.createNewFile()) throw IOException("File already exists: $file")
        var written = false
        try {
            file.outputStream().use { writeJpeg(bitmap, it) }
            written = true
        } finally {
            if (!written && !file.delete()) Log.e("ShareImage", "Cannot remove incomplete $file")
        }
    }

    private fun writeJpeg(bitmap: Bitmap, stream: OutputStream) {
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, stream)) throw IOException("JPEG encoding failed")
    }
}
