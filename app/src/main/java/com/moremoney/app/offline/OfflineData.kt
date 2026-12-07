package com.moremoney.app.offline

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.moremoney.app.data.BookData
import com.moremoney.app.data.Category
import com.moremoney.app.data.Entry
import com.moremoney.app.data.EntryType
import com.moremoney.app.data.LedgerRepository
import com.moremoney.app.domain.Money
import com.moremoney.app.domain.normalizeCurrencySymbol
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

class ImportPreview internal constructor(internal val statement: Statement) {
    val transactions: Int get() = statement.rows.size
    val skipped: Int get() = statement.skipped
}

data class ImportReport(val added: Int, val duplicates: Int, val skipped: Int)

@Singleton
class OfflineData @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: LedgerRepository,
) {
    private val receiptName = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
    private val receipts get() = File(context.noBackupFilesDir, "receipts")
    private val archiveFiles = Mutex()
    private val receiptMaintenance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val draftReceipts = mutableSetOf<String>()
    private val retainedReceipts = mutableMapOf<String, Int>()

    fun receiptFile(name: String): File? = name.takeIf(receiptName::matches)?.let { File(receipts, it) }
        ?.takeIf(File::isFile)

    suspend fun storeReceipt(uri: Uri): String {
        var staged: String? = null
        try {
            return archiveFiles.withLock {
                withContext(Dispatchers.IO) {
                    context.openInput(uri).use { input ->
                        saveReceipt(input, preserveJpegQuality = false).name.also {
                            staged = it
                            draftReceipts.add(it)
                        }
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            staged?.let(::abandonReceipt)
            throw cancelled
        }
    }

    // A provider can return an existing document; only remove a confirmed empty placeholder.
    fun discardEmptyBackupDocument(uri: Uri) {
        receiptMaintenance.launch {
            val resolver = context.contentResolver
            runCatching {
                val size = resolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use {
                    if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
                } ?: resolver.openFileDescriptor(uri, "r")?.use { it.statSize }
                if (size == 0L) android.provider.DocumentsContract.deleteDocument(resolver, uri)
            }
        }
    }

    fun abandonReceipt(name: String) {
        receiptMaintenance.launch {
            try { discardReceipt(name) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* A later receipt maintenance pass can retry. */ }
        }
    }

    suspend fun commitReceipt(name: String?) {
        if (name != null) archiveFiles.withLock { draftReceipts.remove(name) }
    }

    suspend fun discardReceipt(name: String) = archiveFiles.withLock {
        draftReceipts.remove(name)
        discardUnreferencedReceipt(name)
    }

    private suspend fun discardUnreferencedReceipt(name: String) {
        if (!receiptIsInUse(name) && !repository.hasReceiptReference(name)) {
            withContext(Dispatchers.IO) { receiptFile(name)?.delete() }
        }
    }

    suspend fun deletePersonalLedger(ledgerId: Long) = archiveFiles.withLock {
        // Once the confirmed transaction starts, finish cleaning up even if the UI locks.
        withContext(Dispatchers.IO + NonCancellable) {
            val exclusiveReceipts = repository.deletePersonalLedger(ledgerId)
            exclusiveReceipts.filterNot(::receiptIsInUse).forEach { receiptFile(it)?.delete() }
        }
    }

    suspend fun <T> withRetainedReceipt(name: String?, block: suspend () -> T): T {
        if (name == null) return block()
        archiveFiles.withLock { retainedReceipts[name] = retainedReceipts.getOrDefault(name, 0) + 1 }
        try {
            return block()
        } finally {
            withContext(NonCancellable) {
                archiveFiles.withLock {
                    val remaining = retainedReceipts.getValue(name) - 1
                    if (remaining == 0) {
                        retainedReceipts.remove(name)
                        discardUnreferencedReceipt(name)
                    } else retainedReceipts[name] = remaining
                }
            }
        }
    }

    suspend fun pruneOrphanReceipts() = archiveFiles.withLock {
        val referenced = repository.books.first().referencedReceipts()
        val cutoff = System.currentTimeMillis() - Duration.ofDays(1).toMillis()
        withContext(Dispatchers.IO) {
            context.cacheDir.listFiles()?.forEach { file ->
                if (privatePrefixes.any { file.name.startsWith(it) }) file.delete()
            }
            receipts.listFiles()?.forEach { file ->
                if (receiptName.matches(file.name) && file.name !in referenced && !receiptIsInUse(file.name) &&
                    file.lastModified() in 1L until cutoff
                ) file.delete()
            }
        }
    }

    suspend fun loadReceipt(name: String, maxDimension: Int = 1440): Bitmap? = withContext(Dispatchers.IO) {
        val file = receiptFile(name) ?: return@withContext null
        require(maxDimension in 256..2048)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth < 1 || bounds.outHeight < 1) return@withContext null
        val longSide = maxOf(bounds.outWidth, bounds.outHeight)
        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply {
            inSampleSize = ReceiptImage.sampleSize(longSide, maxDimension)
        })
    }

    suspend fun readStatement(uri: Uri): ImportPreview = withContext(Dispatchers.IO) {
        val statement = context.openInput(uri).use(StatementParser::parse)
        require(statement.rows.isNotEmpty() || statement.skipped > 0) { "账单中没有可识别的已完成收支记录" }
        ImportPreview(statement)
    }

    suspend fun importStatement(ledgerId: Long, accountId: Long, preview: ImportPreview): ImportReport =
        withContext(Dispatchers.IO) {
            val book = repository.exportBook(ledgerId)
            require(book.accounts.any { it.id == accountId }) { "请选择本账本的入账账户" }
            val zone = ZoneId.systemDefault()
            var skipped = preview.skipped
            val candidates = mutableListOf<Entry>()
            val refunds = mutableListOf<Pair<Entry, String>>()
            for (row in preview.statement.rows) {
                ensureActive()
                if (row.amountCents > Money.MAX_CENTS) {
                    skipped++
                    continue
                }
                val type = when (row.direction) {
                    StatementDirection.EXPENSE -> EntryType.EXPENSE
                    StatementDirection.INCOME -> EntryType.INCOME
                    StatementDirection.REFUND -> EntryType.REFUND
                }
                val draft = Entry(
                    ledgerId = ledgerId, type = type, amountCents = row.amountCents, accountId = accountId,
                    occurredAt = row.date.atZone(zone).toInstant().toEpochMilli(),
                    categoryId = category(type, row.categoryHint, book.categories), note = row.note, importKey = row.key,
                )
                when {
                    type != EntryType.REFUND -> candidates.add(draft)
                    row.originalKey != null -> refunds.add(draft to row.originalKey)
                    else -> skipped++
                }
            }
            val result = repository.importEntries(ledgerId, candidates, refunds)
            ImportReport(result.added, result.duplicates, skipped + result.skippedRefunds)
        }

    suspend fun exportCsv(ledgerId: Long, uri: Uri) = withContext(Dispatchers.IO) {
        val book = repository.exportBook(ledgerId)
        val categories = book.categories.associate { it.id to it.name }
        val accounts = book.accounts.associate { it.id to it.name }
        val formatter = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss", Locale.ROOT).withZone(ZoneId.systemDefault())
        context.openOutput(uri).bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(ledgerCsvHeader(book.ledger.currencySymbol))
            book.entries.sortedByDescending(Entry::occurredAt).forEach { entry ->
                ensureActive()
                val fields = listOf(
                    formatter.format(Instant.ofEpochMilli(entry.occurredAt)),
                    entry.type.label,
                    Money.format(entry.amountCents),
                    categories[entry.categoryId].orEmpty(),
                    accounts[entry.accountId].orEmpty(),
                    accounts[entry.targetAccountId].orEmpty(),
                    entry.note,
                    book.tagNames(entry.id).joinToString(" ") { "#$it" },
                )
                writer.append(fields.mapIndexed { index, field -> csvCell(field, index != 2) }.joinToString(","))
                writer.append("\r\n")
            }
        }
    }

    suspend fun backup(ledgerId: Long, sandbox: Boolean, uri: Uri, passphrase: CharArray) = archiveFiles.withLock {
        writeBackup(ledgerId, sandbox, uri, passphrase)
    }

    private suspend fun writeBackup(ledgerId: Long, sandbox: Boolean, uri: Uri, passphrase: CharArray) = withContext(Dispatchers.IO) {
        val books = if (sandbox) listOf(repository.exportBook(ledgerId)) else repository.exportPersonalBooks()
        require(books.isNotEmpty() && books.all { it.ledger.isDemo == sandbox }) { "找不到当前范围的账本" }
        val temp = File.createTempFile(backupPrefix, ".enc", context.cacheDir)
        try {
            temp.outputStream().buffered().use { output ->
                BackupCrypto.encrypt(output, passphrase) { payload -> writeArchive(payload, books) }
            }
            ensureActive()
            context.openOutput(uri).use { destination -> temp.inputStream().use { it.copyTo(destination) } }
        } finally {
            temp.delete()
        }
    }

    suspend fun restore(ledgerId: Long, sandbox: Boolean, uri: Uri, passphrase: CharArray) = archiveFiles.withLock {
        restoreBackup(ledgerId, sandbox, uri, passphrase)
    }

    private suspend fun restoreBackup(ledgerId: Long, sandbox: Boolean, uri: Uri, passphrase: CharArray) = withContext(Dispatchers.IO) {
        if (sandbox) require(repository.exportBook(ledgerId).ledger.isDemo) { "找不到演示沙盒账本" }
        val oldNames = receipts.list()?.filter(receiptName::matches).orEmpty()
        val decoded = File.createTempFile(restorePrefix, ".zip", context.cacheDir)
        val staged = mutableMapOf<String, String>()
        var committed = false
        try {
            context.openInput(uri).use { input -> BackupCrypto.decrypt(input.buffered(), passphrase, decoded) { ensureActive() } }
            val snapshots = decoded.inputStream().buffered().use { input -> readArchive(input, staged) { ensureActive() } }
            require(snapshots.isNotEmpty() && snapshots.all { it.ledger.isDemo == sandbox }) {
                if (sandbox) "请在个人账本中恢复个人备份" else "请在演示沙盒中恢复沙盒备份"
            }
            require(!sandbox || snapshots.size == 1) { "演示沙盒备份格式异常" }
            val required = snapshots.referencedReceipts()
            require(staged.keys == required) { "备份中的小票与账单记录不匹配" }
            val remapped = snapshots.map { book ->
                book.copy(entries = book.entries.map { it.copy(receiptFile = it.receiptFile?.let(staged::getValue)) })
            }
            ensureActive()
            withContext(NonCancellable) {
                if (sandbox) repository.restoreBook(ledgerId, remapped.single())
                else repository.restorePersonalBooks(remapped)
                committed = true
                val referenced = repository.books.first().referencedReceipts()
                oldNames.filterNot { it in referenced || receiptIsInUse(it) }.forEach { receiptFile(it)?.delete() }
            }
        } finally {
            decoded.delete()
            if (!committed) staged.values.forEach { receiptFile(it)?.delete() }
        }
    }

    private fun writeArchive(output: OutputStream, books: List<BookData>) {
        var expanded = 0L
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry(snapshotName))
            val bounded = BoundedOutput(zip, snapshotBytes, "账本数据超过 16 MB")
            SnapshotCodec.write(bounded, books)
            zip.closeEntry()
            val names = books.referencedReceipts()
            require(names.size <= maxArchiveReceipts) { "小票数量超过备份限制" }
            for (name in names) {
                val file = receiptFile(name) ?: throw IllegalArgumentException("有账单的小票文件丢失，无法完整备份")
                // Older installations may still have original files. Export clean copies
                // without changing the stored ledger or repeatedly recompressing JPEGs.
                val clean = File.createTempFile(receiptTempPrefix, ".jpg", context.cacheDir)
                try {
                    ReceiptImage.write(file, clean, preserveJpegQuality = true)
                    expanded += clean.length()
                    require(expanded <= allReceiptBytes) { "备份小票合计超过 40 MB" }
                    zip.putNextEntry(ZipEntry("$receiptPrefix$name"))
                    clean.inputStream().use { it.copyTo(BoundedOutput(zip, receiptBytes, "小票超过 8 MB")) }
                    zip.closeEntry()
                } finally {
                    clean.delete()
                }
            }
        }
    }

    private fun readArchive(archive: InputStream, staged: MutableMap<String, String>, checkCancelled: () -> Unit): List<BookData> {
        var snapshot: List<BookData>? = null
        var expanded = 0L
        ZipInputStream(archive).use { zip ->
            while (true) {
                checkCancelled()
                val entry = zip.nextEntry ?: break
                when {
                    entry.name == snapshotName && snapshot == null -> {
                        snapshot = SnapshotCodec.read(BoundedInput(zip, snapshotBytes, "账本数据超过 16 MB"))
                    }
                    entry.name.startsWith(receiptPrefix) -> {
                        val name = entry.name.removePrefix(receiptPrefix)
                        require(receiptName.matches(name) && name !in staged && staged.size < maxArchiveReceipts) {
                            "备份中的小票文件名异常"
                        }
                        val stored = saveReceipt(zip, preserveJpegQuality = true)
                        staged[name] = stored.name
                        expanded += stored.sourceBytes
                        require(expanded <= allReceiptBytes) { "备份小票合计超过 40 MB" }
                    }
                    else -> throw IllegalArgumentException("备份中包含无法识别的数据项")
                }
                zip.closeEntry()
            }
        }
        return requireNotNull(snapshot) { "备份中未找到账本数据" }
    }

    private data class SavedReceipt(val name: String, val sourceBytes: Long)

    private fun saveReceipt(input: InputStream, preserveJpegQuality: Boolean): SavedReceipt {
        check(receipts.isDirectory || receipts.mkdirs()) { "无法创建小票存储目录" }
        val source = File.createTempFile(receiptTempPrefix, ".source", context.cacheDir)
        val name = UUID.randomUUID().toString()
        val file = File(receipts, name)
        var saved = false
        try {
            source.outputStream().use { output -> input.copyTo(BoundedOutput(output, receiptBytes, "单张小票不能超过 8 MB")) }
            ReceiptImage.write(source, file, preserveJpegQuality)
            require(file.length() <= receiptBytes) { "单张小票不能超过 8 MB" }
            saved = true
            return SavedReceipt(name, source.length())
        } finally {
            source.delete()
            if (!saved) file.delete()
        }
    }

    private fun receiptIsInUse(name: String): Boolean = name in draftReceipts || name in retainedReceipts

    private fun Context.openInput(uri: Uri): InputStream {
        require(uri.scheme == "content") { "请选择系统文件选择器中的文件" }
        return contentResolver.openInputStream(uri) ?: throw IOException("无法读取选中的文件")
    }

    private fun Context.openOutput(uri: Uri): OutputStream {
        require(uri.scheme == "content") { "请选择系统文件选择器中的保存位置" }
        return contentResolver.openOutputStream(uri, "wt") ?: throw IOException("无法写入选中的文件")
    }

    private fun List<BookData>.referencedReceipts(): Set<String> = flatMap { book ->
        book.entries.mapNotNull(Entry::receiptFile)
    }.toSet()

    companion object {
        private const val snapshotName = "book.bin"
        private const val receiptPrefix = "receipts/"
        private const val maxArchiveReceipts = 1000
        private const val snapshotBytes = 16 * 1024 * 1024
        private const val receiptBytes = 8 * 1024 * 1024
        private const val allReceiptBytes = 40L * 1024 * 1024
        private const val receiptTempPrefix = "moremoney-receipt-"
        private const val restorePrefix = "moremoney-restore-"
        private const val backupPrefix = "moremoney-backup-"
        private val privatePrefixes = listOf(receiptTempPrefix, restorePrefix, backupPrefix)
    }
}

internal fun ledgerCsvHeader(currencySymbol: String): String {
    val amount = "金额(${normalizeCurrencySymbol(currencySymbol)})"
    val cell = if (amount.any { it == ',' || it == '"' || it == '\r' || it == '\n' }) csvCell(amount, protectFormula = false) else amount
    return "\uFEFF日期,类型,$cell,分类,账户,转入账户,备注,标签\r\n"
}

private fun csvCell(value: String, protectFormula: Boolean): String {
    val text = if (protectFormula && value.trimStart().firstOrNull() in listOf('=', '+', '-', '@', '＝', '＋', '－', '＠')) {
        "'$value"
    } else value
    return "\"${text.replace("\"", "\"\"")}\""
}

private val expenseHints = listOf(
    listOf("餐饮", "外卖", "饭", "饮品", "咖啡", "美团", "饿了么") to listOf("餐饮", "饮食"),
    listOf("地铁", "公交", "出行", "打车", "滴滴", "停车") to listOf("交通", "出行"),
    listOf("蔬菜", "菜场", "生鲜", "水果") to listOf("生鲜", "买菜"),
    listOf("房租", "物业", "水电", "燃气", "缴费") to listOf("居住", "水电"),
    listOf("医药", "医疗", "医院", "药店") to listOf("医疗", "健康"),
    listOf("电影", "娱乐", "演出") to listOf("娱乐", "休闲"),
    listOf("教育", "学习", "培训", "书店") to listOf("教育", "学习"),
    listOf("购物", "百货", "商超", "超市", "淘宝", "京东") to listOf("购物", "消费"),
)

private val incomeHints = listOf(
    listOf("工资", "薪资", "薪水") to listOf("工资", "薪水"),
    listOf("奖金", "补贴") to listOf("奖金", "补贴"),
    listOf("利息", "理财", "收益") to listOf("理财", "利息"),
    listOf("兼职", "副业") to listOf("兼职", "副业"),
)

private fun category(type: EntryType, hint: String, categories: List<Category>): Long? {
    val all = categories.filter { it.type == type }
    if (all.isEmpty()) return null
    val direct = all.filter { it.name.length >= 2 }.maxByOrNull { if (hint.contains(it.name)) it.name.length else 0 }
    if (direct != null && hint.contains(direct.name)) return direct.id
    val rules = if (type == EntryType.INCOME) incomeHints else expenseHints
    for ((sources, labels) in rules) {
        if (sources.any(hint::contains)) {
            all.firstOrNull { item -> labels.any(item.name::contains) }?.let { return it.id }
        }
    }
    return all.firstOrNull { "其他" in it.name }?.id
}
