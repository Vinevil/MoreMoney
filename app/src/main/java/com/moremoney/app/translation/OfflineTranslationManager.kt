package com.moremoney.app.translation

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import com.moremoney.app.data.BookData
import com.moremoney.app.platform.PlatformWidgets
import com.moremoney.app.platform.platformLanguageDependencies
import com.moremoney.app.ui.EffectiveLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext

internal data class TranslationProgress(val completed: Int, val total: Int)

internal data class TranslationStorageUsage(val modelBytes: Long = 0L, val cacheBytes: Long = 0L)

private sealed interface QueueRequest {
    data class Plan(val generation: Long, val value: TranslationPlan) : QueueRequest
    data class Clear(val clearTranslations: Boolean, val finished: CompletableDeferred<Boolean>) : QueueRequest
}

@Singleton
class OfflineTranslationManager @Inject constructor(@ApplicationContext private val context: Context) {
    private val cache = TranslationCache(context)
    private val modelsRoot by lazy { context.noBackupFilesDir.resolve("nmt") }
    private val ready = CompletableDeferred<Unit>()
    private val planLock = Any()
    private var generation = 0L
    private val plans = Channel<QueueRequest.Plan>(Channel.CONFLATED)
    private val clearRequests = Channel<QueueRequest.Clear>(Channel.UNLIMITED)
    private val mutableSnapshot = MutableStateFlow(TranslationSnapshot())
    private val mutableProgress = MutableStateFlow<TranslationProgress?>(null)
    private val mutableStorage = MutableStateFlow(TranslationStorageUsage())
    internal val snapshots = mutableSnapshot.asStateFlow()
    internal val progress = mutableProgress.asStateFlow()
    internal val storage = mutableStorage.asStateFlow()

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch { processQueue() }
    }

    internal suspend fun currentSnapshot(): TranslationSnapshot {
        ready.await()
        return snapshots.value
    }

    /** The repository emits the complete original dataset for saves, imports, restores, and deletions. */
    internal suspend fun updateBooks(
        books: List<BookData>, currentLedgerId: Long, language: EffectiveLanguage, trackAccounts: Boolean
    ) {
        if (books.isEmpty()) return
        val currentGeneration = synchronized(planLock) { ++generation }
        val plan = withContext(Dispatchers.Default) {
            buildTranslationPlan(books, currentLedgerId, language, trackAccounts)
        }
        synchronized<Unit>(planLock) {
            if (generation == currentGeneration) plans.trySend(QueueRequest.Plan(currentGeneration, plan))
        }
    }

    internal suspend fun clearStorage(clearTranslations: Boolean): Boolean {
        val finished = CompletableDeferred<Boolean>()
        synchronized(planLock) {
            // Discard pre-cleanup plans while preserving a language switch requested after this one.
            generation++
            clearRequests.trySend(QueueRequest.Clear(clearTranslations, finished)).getOrThrow()
        }
        return finished.await()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun awaitRequest(hasOpenModel: Boolean): QueueRequest? = select {
        clearRequests.onReceive { it }
        plans.onReceive { it }
        if (hasOpenModel) onTimeout(60_000L) { null }
    }

    private suspend fun processQueue() {
        val results = onDisk { cache.load() } ?: mutableMapOf()
        val failed = mutableSetOf<TranslationKey>()
        val unavailableForPlan = mutableSetOf<EffectiveLanguage>()
        var engine: MarianEngine? = null
        var engineLanguage: EffectiveLanguage? = null
        var dirtyWidgets = false
        mutableSnapshot.value = TranslationSnapshot(results.toMap())
        ready.complete(Unit)
        updateStorage(scanModels = true)

        suspend fun closeModel(): Boolean {
            val active = engine ?: return true
            engine = null
            engineLanguage = null
            return inference { active.close() } != null
        }

        suspend fun discardOld(plan: Set<TranslationKey>) {
            val removed = results.keys.filter { it !in plan }
            failed.retainAll(plan)
            if (removed.isEmpty()) return
            onDisk { cache.write(emptyMap(), removed) }
            removed.forEach(results::remove)
            mutableSnapshot.value = TranslationSnapshot(results.toMap())
            dirtyWidgets = true
            updateStorage()
        }

        try {
            var pending = ArrayDeque<TranslationKey>()
            var widgetKeys = emptySet<TranslationKey>()
            var total = 0
            while (true) {
                var request: QueueRequest? = clearRequests.tryReceive().getOrNull() ?: plans.tryReceive().getOrNull()
                if (request == null && pending.isEmpty()) {
                    mutableProgress.value = null
                    if (dirtyWidgets) {
                        dirtyWidgets = false
                        refreshWidgets()
                    }
                    request = awaitRequest(engine != null)
                    if (request == null) {
                        closeModel()
                        continue
                    }
                }
                when (request) {
                    is QueueRequest.Clear -> {
                        pending.clear()
                        unavailableForPlan.clear()
                        failed.clear()
                        mutableProgress.value = null
                        val modelsRemoved = closeModel() && onDisk { MarianModelFiles.clear(modelsRoot) } == true
                        val cacheRemoved = if (request.clearTranslations) {
                            val cleared = onDisk { cache.clear() } == true
                            results.clear()
                            mutableSnapshot.value = TranslationSnapshot()
                            dirtyWidgets = true
                            cleared
                        } else true
                        updateStorage(scanModels = true)
                        request.finished.complete(modelsRemoved && cacheRemoved)
                        continue
                    }
                    is QueueRequest.Plan -> {
                        if (synchronized(planLock) { request.generation != generation }) continue
                        val plan = request.value
                        discardOld(plan.keys.toHashSet())
                        unavailableForPlan.clear()
                        pending = ArrayDeque(plan.keys.filter { it !in results && it !in failed })
                        widgetKeys = plan.widgetKeys
                        total = pending.size
                    }
                    null -> Unit
                }
                if (pending.isEmpty()) continue
                mutableProgress.value = TranslationProgress(total - pending.size, total)
                val work = pending.removeDirectionBatch(if (pending.size == total) 1 else 4)
                val target = work.first().target
                if (target in unavailableForPlan) continue
                if (target != engineLanguage) {
                    closeModel()
                    engine = retryTransientInference { inference { openModel(target) } }
                    if (engine != null) engineLanguage = target
                    updateStorage(scanModels = true)
                }
                val session = engine
                if (session == null) {
                    // A later plan can try opening this direction again; avoid an open for each entry.
                    unavailableForPlan += target
                    continue
                }

                val batch = mutableMapOf<TranslationKey, String>()
                for (key in work) {
                    val translation = retryTransientInference { inference { TranslationText.translate(key, session::translate) } }
                        ?: continue
                    if (translation.isBlank() || translation == key.source) failed += key
                    else batch[key] = translation
                }
                if (batch.isNotEmpty()) {
                    onDisk { cache.write(batch) }
                    results.putAll(batch)
                    mutableSnapshot.value = TranslationSnapshot(results.toMap())
                    updateStorage()
                    dirtyWidgets = true
                    if (batch.keys.any { it in widgetKeys }) {
                        dirtyWidgets = false
                        refreshWidgets()
                    }
                }
            }
        } finally {
            closeModel()
        }
    }

    private suspend fun openModel(target: EffectiveLanguage): MarianEngine {
        val direction = if (target == EffectiveLanguage.EN) "zh_en" else "en_zh"
        val files = withContext(Dispatchers.IO) {
            MarianModelFiles.materialize({ name -> context.assets.open("nmt/$direction/$name") },
                modelsRoot.resolve(direction))
        }
        return MarianEngine.open(files)
    }

    private suspend fun updateStorage(scanModels: Boolean = false) {
        val previous = mutableStorage.value
        val modelBytes = if (scanModels) onDisk { MarianModelFiles.sizeBytes(modelsRoot) } else null
        val cacheBytes = onDisk { cache.sizeBytes() } ?: previous.cacheBytes
        mutableStorage.value = TranslationStorageUsage(modelBytes ?: previous.modelBytes, cacheBytes)
    }

    private suspend fun refreshWidgets() {
        inference {
            val dependencies = context.platformLanguageDependencies()
            PlatformWidgets.refreshFrom(context, dependencies.repository(), dependencies.preferences())
        }
    }

    private suspend fun <T> onDisk(operation: () -> T): T? = withContext(Dispatchers.IO) {
        try { operation() } catch (_: SQLiteException) { null }
        catch (_: IOException) { null }
        catch (_: SecurityException) { null }
    }

    private suspend fun <T> inference(operation: suspend () -> T): T? = try {
        operation()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    } catch (_: LinkageError) {
        null
    }
}

internal suspend fun <T> retryTransientInference(operation: suspend () -> T?): T? {
    suspend fun attempt(): T? = try { operation() } catch (_: OutOfMemoryError) { null }

    attempt()?.let { return it }
    delay(250L)
    attempt()?.let { return it }
    delay(500L)
    return attempt()
}

private class TranslationCache(private val context: Context) : SQLiteOpenHelper(context, NAME, null, 1) {
    private fun files(): List<File> {
        val database = context.getDatabasePath(NAME)
        return listOf(database, File("$database-wal"), File("$database-shm"), File("$database-journal"))
    }

    fun sizeBytes(): Long = files().sumOf(File::length)

    fun clear(): Boolean {
        close()
        context.deleteDatabase(NAME)
        return files().none(File::exists)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE translations (
            lang TEXT NOT NULL, source TEXT NOT NULL, translated TEXT NOT NULL, updatedAt INTEGER NOT NULL,
            PRIMARY KEY (lang, source)
        ) WITHOUT ROWID""".trimIndent())
    }

    // This database holds derived text only. A future incompatible cache version can rebuild it.
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE translations")
        onCreate(db)
    }

    fun load(): MutableMap<TranslationKey, String> {
        val result = mutableMapOf<TranslationKey, String>()
        readableDatabase.rawQuery("SELECT lang, source, translated FROM translations", null).use { rows ->
            while (rows.moveToNext()) {
                val lang = EffectiveLanguage.entries.firstOrNull { it.name == rows.getString(0) } ?: continue
                result[TranslationKey(lang, rows.getString(1))] = rows.getString(2)
            }
        }
        return result
    }

    fun write(batch: Map<TranslationKey, String>, removed: List<TranslationKey> = emptyList()) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (batch.isNotEmpty()) db.compileStatement("INSERT OR REPLACE INTO translations VALUES (?, ?, ?, ?)").use { insert ->
                val now = System.currentTimeMillis()
                for ((key, text) in batch) {
                    insert.bindString(1, key.target.name)
                    insert.bindString(2, key.source)
                    insert.bindString(3, text)
                    insert.bindLong(4, now)
                    insert.executeInsert()
                }
            }
            if (removed.isNotEmpty()) db.compileStatement("DELETE FROM translations WHERE lang = ? AND source = ?").use { delete ->
                for (key in removed) {
                    delete.bindString(1, key.target.name)
                    delete.bindString(2, key.source)
                    delete.executeUpdateDelete()
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    companion object { private const val NAME = "translation_cache.db" }
}
