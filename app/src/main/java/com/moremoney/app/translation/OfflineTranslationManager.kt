package com.moremoney.app.translation

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import com.moremoney.app.data.BookData
import com.moremoney.app.data.Entry
import com.moremoney.app.data.LedgerRepository
import com.moremoney.app.platform.PlatformWidgets
import com.moremoney.app.platform.platformLanguageDependencies
import com.moremoney.app.ui.EffectiveLanguage
import com.moremoney.app.ui.visibleInJournal
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal data class TranslationProgress(val completed: Int, val total: Int)

private data class TranslationPlan(val keys: Set<TranslationKey>, val widgetKeys: Set<TranslationKey>)

@Singleton
class OfflineTranslationManager @Inject constructor(@ApplicationContext private val context: Context) {
    private val cache = TranslationCache(context)
    private val ready = CompletableDeferred<Unit>()
    private val plans = Channel<TranslationPlan>(Channel.CONFLATED)
    private val mutableSnapshot = MutableStateFlow(TranslationSnapshot())
    private val mutableProgress = MutableStateFlow<TranslationProgress?>(null)
    internal val snapshots = mutableSnapshot.asStateFlow()
    internal val progress = mutableProgress.asStateFlow()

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
        val plan = withContext(Dispatchers.Default) {
            val openBook = books.firstOrNull { it.ledger.id == currentLedgerId }
            fun key(source: String): TranslationKey? = TranslationText.opposite(source)?.let { TranslationText.key(source, it) }
            val names = buildSet {
                for (book in books) {
                    key(book.ledger.name)?.let(::add)
                    book.categories.mapNotNullTo(this) { key(it.name) }
                    book.accounts.mapNotNullTo(this) { key(it.name) }
                    book.tags.mapNotNullTo(this) { key(it.name) }
                    book.goals.mapNotNullTo(this) { key(it.name) }
                    book.recurringRules.mapNotNullTo(this) { key(it.note) }
                }
            }
            val keys = buildSet {
                openBook?.let { key(it.ledger.name) }?.let(::add)
                addAll(names.sortedBy { it.target != language })
                books.asSequence().flatMap { it.entries.asSequence() }
                    .sortedByDescending { it.occurredAt }.mapNotNullTo(this) { key(it.note) }
            }
            val daily = books.firstOrNull { it.ledger.id == LedgerRepository.DEFAULT_LEDGER_ID }
            val widgetKeys = if (daily == null) emptySet() else {
                val namesById = daily.categories.associate { it.id to it.name }
                daily.entries.asSequence().filter { it.visibleInJournal(trackAccounts) }
                    .sortedWith(compareByDescending<Entry> { it.occurredAt }.thenByDescending { it.id }).take(3)
                    .mapNotNull { entry -> namesById[entry.categoryId]?.let(::key) }.toSet()
            }
            TranslationPlan(keys, widgetKeys)
        }
        plans.send(plan)
    }

    private suspend fun processQueue() {
        val results = onDisk { cache.load() } ?: mutableMapOf()
        val failed = mutableSetOf<TranslationKey>()
        val unavailable = mutableSetOf<EffectiveLanguage>()
        var engine: MarianEngine? = null
        var engineLanguage: EffectiveLanguage? = null
        var dirtyWidgets = false
        mutableSnapshot.value = TranslationSnapshot(results.toMap())
        ready.complete(Unit)

        fun replacePlan(plan: Set<TranslationKey>): ArrayDeque<TranslationKey> {
            return ArrayDeque(plan.filter { it !in results && it !in failed && it.target !in unavailable })
        }

        suspend fun discardOld(plan: Set<TranslationKey>) {
            val removed = results.keys.filter { it !in plan }
            failed.retainAll(plan)
            if (removed.isEmpty()) return
            onDisk { cache.write(emptyMap(), removed) }
            removed.forEach(results::remove)
            mutableSnapshot.value = TranslationSnapshot(results.toMap())
            dirtyWidgets = true
        }

        try {
            var pending = ArrayDeque<TranslationKey>()
            var widgetKeys = emptySet<TranslationKey>()
            var total = 0
            while (true) {
                var nextPlan = plans.tryReceive().getOrNull()
                if (nextPlan == null && pending.isEmpty()) {
                    mutableProgress.value = null
                    if (dirtyWidgets) {
                        dirtyWidgets = false
                        refreshWidgets()
                    }
                    if (engine != null) {
                        nextPlan = withTimeoutOrNull(60_000L) { plans.receive() }
                        if (nextPlan == null) {
                            engine.close()
                            engine = null
                            engineLanguage = null
                        }
                    }
                    if (nextPlan == null) nextPlan = plans.receive()
                }
                if (nextPlan != null) {
                    discardOld(nextPlan.keys)
                    pending = replacePlan(nextPlan.keys)
                    widgetKeys = nextPlan.widgetKeys
                    total = pending.size
                }
                if (pending.isEmpty()) continue
                mutableProgress.value = TranslationProgress(total - pending.size, total)
                val batch = mutableMapOf<TranslationKey, String>()
                val batchSize = if (pending.size == total) 1 else minOf(pending.size, 4)
                repeat(batchSize) {
                    val key = pending.removeFirst()
                    if (key.target in unavailable) return@repeat
                    val session = if (key.target == engineLanguage) engine else {
                        engine?.close()
                        engine = null
                        engineLanguage = null
                        val opened = inference { openModel(key.target) }
                        if (opened == null) unavailable += key.target else engineLanguage = key.target
                        engine = opened
                        opened
                    }
                    if (session != null) {
                        val translation = inference { session.translate(key.source) }
                        if (translation.isNullOrBlank() || translation == key.source) failed += key
                        else batch[key] = translation
                    }
                }
                if (batch.isNotEmpty()) {
                    onDisk { cache.write(batch) }
                    results.putAll(batch)
                    mutableSnapshot.value = TranslationSnapshot(results.toMap())
                    dirtyWidgets = true
                    if (batch.keys.any { it in widgetKeys }) {
                        dirtyWidgets = false
                        refreshWidgets()
                    }
                }
            }
        } finally {
            engine?.close()
        }
    }

    private suspend fun openModel(target: EffectiveLanguage): MarianEngine {
        val direction = if (target == EffectiveLanguage.EN) "zh_en" else "en_zh"
        val files = withContext(Dispatchers.IO) {
            MarianModelFiles.materialize({ name -> context.assets.open("nmt/$direction/$name") },
                context.noBackupFilesDir.resolve("nmt/$direction"))
        }
        return MarianEngine.open(files)
    }

    private suspend fun refreshWidgets() {
        inference {
            val dependencies = context.platformLanguageDependencies()
            PlatformWidgets.refreshFrom(context, dependencies.repository(), dependencies.preferences())
        }
    }

    private suspend fun <T> onDisk(operation: () -> T): T? = withContext(Dispatchers.IO) {
        try { operation() } catch (_: SQLiteException) { null }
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

private class TranslationCache(context: Context) : SQLiteOpenHelper(context, "translation_cache.db", null, 1) {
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
}
