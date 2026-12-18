package com.example.motivational.qoutes.database

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.example.motivational.qoutes.utils.UtilSharedPerefs
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

data class ImportState(val seedReady: Boolean, val mainReady: Boolean, val failed: Boolean)

object QuoteImport {
    private const val TAG = "QuoteImport"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false
    private val progress = MutableStateFlow(ImportState(false, false, false))
    val state: StateFlow<ImportState> = progress.asStateFlow()

    /**
     * Safe to call any number of times: one run per process. Called by the screens only (the start
     * screen, Home, the quote screen), never from Application.onCreate: a process without a screen can
     * be paused by Android in the middle of the import. After a failed run the next call tries again.
     */
    @Synchronized
    fun start(context: Context) {
        if (started) return
        started = true
        progress.value = progress.value.copy(failed = false)
        val app = context.applicationContext
        scope.launch {
            try {
                // Builds before 2.1.0 unpacked 22 MB here; a half-written copy may be left too. It goes
                // first: on a nearly full phone the space is needed for what follows.
                val legacy = File(app.filesDir, "quotes.json")
                if (legacy.exists() && !legacy.delete()) Log.e(TAG, "Could not remove the old quotes.json")
                val db = AppDatabase.getInstance(app)
                val mainReady = db.userDao().countMain(SEASON_CATEGORY) > 0
                progress.value = progress.value.copy(mainReady = mainReady)

                // The wishes are few and come first. A problem with them never stops the big import.
                try {
                    seedFromAssets(app, db)
                } catch (e: Exception) {
                    report("Seasonal seed failed", e)
                }
                progress.value = progress.value.copy(seedReady = true)
                if (!mainReady) {
                    ZipInputStream(app.assets.open("archive.zip").buffered()).use { zip ->
                        openQuotesEntry(zip)
                        importMain(db, zip)
                        progress.value = progress.value.copy(mainReady = true)
                    }
                }
            } catch (e: Exception) {
                report("Quote import failed", e)
                failAndAllowRetry()
            }
        }
    }

    // Both under start()'s lock: a screen that sees the failure and calls start() at once gets its retry.
    @Synchronized
    private fun failAndAllowRetry() {
        started = false
        progress.value = progress.value.copy(failed = true)
    }

    /** Logged, and sent to Crashlytics as a non-fatal problem so a failing import is seen. */
    private fun report(message: String, e: Exception) {
        Log.e(TAG, message, e)
        FirebaseCrashlytics.getInstance().recordException(e)
    }

    private suspend fun seedFromAssets(context: Context, db: AppDatabase) {
        val json = context.assets.open("newyear_2027.json").bufferedReader().use { it.readText() }
        val seed = try {
            SeasonSeed.parse(json)
        } catch (e: JsonParseException) {
            Log.e(TAG, "Invalid seasonal seed", e)
            return
        }
        if (applySeed(db, UtilSharedPerefs.getSeedVersion(context), seed)) {
            UtilSharedPerefs.setSeedVersion(context, seed.version)
        }
    }

    internal suspend fun applySeed(db: AppDatabase, storedVersion: Int, seed: SeedFile): Boolean {
        val problems = SeasonSeed.validate(seed)
        if (problems.isNotEmpty()) {
            Log.e(TAG, "Invalid seasonal seed: ${problems.joinToString()}")
            return false
        }
        db.withTransaction {
            val dao = db.userDao()
            val existing = dao.seasonIds().toSet()
            val plan = SeasonSeed.plan(existing, storedVersion, seed)
            dao.insertIgnore(plan.toInsert.map { it.toRow() })
            if (plan.refreshTexts) {
                val converter = CustomObjectConverter()
                for (item in seed.items.filter { it.id in existing }) {
                    val row = item.toRow()
                    dao.updateSeedText(row.id, row.Quote, row.Author, converter.fromArrayList(row.Tags), row.Popularity)
                }
            }
            for (id in existing - seed.items.map { it.id }.toSet()) {
                dao.deleteDroppedSeed(id)
            }
        }
        return true
    }

    internal suspend fun importMain(db: AppDatabase, stream: InputStream) {
        db.withTransaction {
            val dao = db.userDao()
            // The reminder runs in a second process of this app, which imports too. If it finished while
            // this one waited for the write lock, stop here: the rows carry no ids, so a second pass
            // would store every quote twice.
            if (dao.countMain(SEASON_CATEGORY) > 0) return@withTransaction
            for (batch in quoteBatches(stream)) dao.insertMainBatch(batch)
            check(dao.countMain(SEASON_CATEGORY) > 0) { "Archive contained no main quotes" }
        }
    }
}

/** Moves the archive to its one entry, quotes.json. */
internal fun openQuotesEntry(zip: ZipInputStream) {
    while (true) {
        val entry = zip.nextEntry ?: throw IOException("Missing quotes.json")
        if (entry.name == "quotes.json" && !entry.isDirectory) return
    }
}

// The caller owns the stream, including when a batch insert fails.
internal fun quoteBatches(stream: InputStream): Sequence<List<QuotModel>> = sequence {
    val reader = JsonReader(stream.bufferedReader())
    val gson = Gson()
    reader.beginArray()
    var batch = ArrayList<QuotModel>(500)
    while (reader.hasNext()) {
        check(reader.peek() == JsonToken.BEGIN_OBJECT) { "Expected a quote object" }
        batch.add(gson.fromJson<QuotModel>(reader, QuotModel::class.java))
        if (batch.size == 500) {
            yield(batch)
            batch = ArrayList(500)
        }
    }
    reader.endArray()
    check(reader.peek() == JsonToken.END_DOCUMENT) { "Unexpected data after quotes array" }
    if (batch.isNotEmpty()) yield(batch)
}
