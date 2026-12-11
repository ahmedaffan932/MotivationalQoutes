package com.example.motivational.qoutes.data

import android.content.Context
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.util.Log
import java.io.File

/**
 * Up to 2.0.2 the whole library, favourites included, lived in one Room file that was unpacked on
 * the phone. This reads the favourites out of it once and then removes about 45 MB of old files.
 */
internal object LegacyFavourites {
    const val DB_NAME = "my_app_database"
    private const val JSON_NAME = "quotes.json"

    data class Row(val text: String, val author: String, val work: String, val category: String)

    fun exists(context: Context): Boolean = context.getDatabasePath(DB_NAME).exists()

    /** Null when the old file could not be read; it is then left alone for the next launch. */
    fun read(context: Context): List<Row>? = try {
        SQLiteDatabase.openDatabase(
            context.getDatabasePath(DB_NAME).path, null, SQLiteDatabase.OPEN_READWRITE,
            // Android's default handler deletes a file it cannot read. Keep it and try again later.
            DatabaseErrorHandler { }
        ).use { db ->
            if (!hasTable(db)) return emptyList()
            db.rawQuery("SELECT Quote, Author, Category FROM quots WHERE isFav = 1 ORDER BY id", null)
                .use { cursor ->
                    buildList {
                        while (cursor.moveToNext()) {
                            val credit = cursor.getString(1).orEmpty()
                            add(
                                Row(
                                    text = cursor.getString(0).orEmpty().trim(),
                                    // "Author,  Work": two spaces separate them in the old data.
                                    author = credit.substringBefore(",  ").trim(' ', ','),
                                    work = credit.substringAfter(",  ", "").trim(),
                                    category = cursor.getString(2).orEmpty().trim().lowercase(),
                                )
                            )
                        }
                    }.filter { it.text.isNotEmpty() }
                }
        }
    } catch (e: SQLiteException) {
        Log.e("LegacyFavourites", "Could not read the old library", e)
        null
    }

    fun cleanUp(context: Context) {
        context.deleteDatabase(DB_NAME)
        File(context.filesDir, JSON_NAME).delete()
    }

    private fun hasTable(db: SQLiteDatabase): Boolean =
        db.rawQuery("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'quots'", null)
            .use { it.moveToFirst() }
}
