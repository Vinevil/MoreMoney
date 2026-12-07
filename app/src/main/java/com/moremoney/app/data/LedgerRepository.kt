package com.moremoney.app.data

import androidx.room.withTransaction
import com.moremoney.app.domain.DEFAULT_CURRENCY_SYMBOL
import com.moremoney.app.domain.LedgerMath
import com.moremoney.app.domain.Money
import com.moremoney.app.domain.normalizeCurrencySymbol
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

const val MAX_LEDGER_NAME_LENGTH = 24

internal fun validLedgerName(
    input: String,
    existing: List<Ledger> = emptyList(),
    editingId: Long? = null
): String {
    val normalized = input.trim()
    ledgerNameProblem(normalized, existing.asSequence(), editingId)?.let { throw IllegalArgumentException(it) }
    return normalized
}

internal fun ledgerNameProblem(normalized: String, existing: Sequence<Ledger>, editingId: Long?): String? = when {
    normalized.isEmpty() -> "请输入账本名称"
    normalized.length > MAX_LEDGER_NAME_LENGTH -> "账本名称最多 $MAX_LEDGER_NAME_LENGTH 个字符"
    existing.any { it.id != editingId && it.name.trim() == normalized } -> "已存在同名账本"
    else -> null
}

val Ledger.canManageFromManager: Boolean
    get() = !isDemo && id > LedgerRepository.DEFAULT_LEDGER_ID

@Singleton
class LedgerRepository @Inject constructor(private val database: LedgerDatabase) {
    private val dao = database.ledgerDao()
    val books = dao.observeBooks().distinctUntilChanged().map { books ->
        books.map(BookData::forDisplay)
    }

    suspend fun initialize() = database.withTransaction {
        if (dao.ledger(DEFAULT_LEDGER_ID) == null) {
            createWithDefaults(Ledger(DEFAULT_LEDGER_ID, "日常账本"), listOf(defaultAccount))
        }
    }

    suspend fun createLedger(
        name: String,
        trackAccounts: Boolean = false,
        currencySymbol: String = DEFAULT_CURRENCY_SYMBOL
    ): Long = database.withTransaction {
        val uniqueName = validLedgerName(name, dao.ledgers())
        createWithDefaults(
            Ledger(name = uniqueName, currencySymbol = normalizeCurrencySymbol(currencySymbol)),
            if (trackAccounts) standardAccounts else listOf(defaultAccount)
        )
    }

    suspend fun updateLedgerCurrency(ledgerId: Long, symbol: String) {
        require(dao.updateLedgerCurrency(ledgerId, normalizeCurrencySymbol(symbol)) == 1) { "所选账本不存在" }
    }

    suspend fun renamePersonalLedger(ledgerId: Long, name: String) = database.withTransaction {
        require(requireLedger(ledgerId).canManageFromManager) { "只能重命名自己新建的个人账本" }
        val uniqueName = validLedgerName(name, dao.ledgers(), editingId = ledgerId)
        require(dao.renameUserCreatedLedger(ledgerId, uniqueName) == 1) { "所选账本不存在" }
    }

    /** The v1 ledger foreign keys cascade to all records owned by this ledger. */
    internal suspend fun deletePersonalLedger(ledgerId: Long): List<String> = database.withTransaction {
        require(requireLedger(ledgerId).canManageFromManager) { "只能删除自己新建的个人账本" }
        val receipts = dao.receiptsExclusiveToLedger(ledgerId)
        check(dao.deleteUserCreatedLedger(ledgerId) == 1) { "所选账本不存在" }
        receipts
    }

    internal suspend fun hasReceiptReference(name: String) = dao.hasReceiptReference(name)

    private suspend fun createWithDefaults(ledger: Ledger, initialAccounts: List<InitialAccount> = standardAccounts): Long {
        val id = dao.insertLedger(ledger)
        initialAccounts.forEach { account ->
            dao.insertAccount(Account(ledgerId = id, name = account.name, type = account.type))
        }
        seedCategories(dao, id)
        return id
    }

    suspend fun configureInitialAccounts(accounts: List<InitialAccount>) = database.withTransaction {
        val book = requireBook(DEFAULT_LEDGER_ID)
        val expected = if (book.accounts.size == 1) listOf(defaultAccount) else standardAccounts
        val pristine = book.accounts.size == expected.size && book.accounts.sortedBy { it.id }.zip(expected).all { (account, seed) ->
            account == Account(id = account.id, ledgerId = book.ledger.id, name = seed.name, type = seed.type)
        }
        if (!pristine || book.entries.isNotEmpty() || book.recurringRules.isNotEmpty()) return@withTransaction
        val selected = accounts.ifEmpty { listOf(defaultAccount) }
        dao.deleteAccounts(book.ledger.id)
        for (account in selected) {
            writeAccount(
                Account(
                    ledgerId = book.ledger.id, name = account.name, type = account.type,
                    initialBalanceCents = account.initialBalanceCents
                )
            )
        }
        linkCategoryPresets(dao, requireBook(book.ledger.id))
    }

    suspend fun ensureBookAccount(ledgerId: Long) = database.withTransaction {
        if (requireBook(ledgerId).accounts.isEmpty()) {
            dao.insertAccount(Account(ledgerId = ledgerId, name = defaultAccount.name, type = defaultAccount.type))
        }
    }

    suspend fun saveAccount(account: Account): Long = database.withTransaction { writeAccount(account) }

    private suspend fun writeAccount(account: Account): Long {
        requireLedger(account.ledgerId)
        require(account.name.isNotBlank()) { "请输入账户名称" }
        require(account.initialBalanceCents in -Money.MAX_CENTS..Money.MAX_CENTS) { "初始余额超出范围" }
        require(account.creditLimitCents in 0..Money.MAX_CENTS) { "信用额度超出范围" }
        require(account.billingDay == null || account.billingDay in 1..31) { "账单日须为 1 至 31 日" }
        require(account.repaymentDay == null || account.repaymentDay in 1..31) { "还款日须为 1 至 31 日" }
        val normalized = account.copy(name = account.name.trim())
        if (normalized.id == 0L) return dao.insertAccount(normalized)
        requireAccount(normalized.ledgerId, normalized.id)
        dao.updateAccount(normalized)
        return normalized.id
    }

    suspend fun saveCategory(category: Category): Long = database.withTransaction { writeCategory(category) }

    suspend fun deleteCustomCategory(ledgerId: Long, id: Long) = database.withTransaction {
        val category = requireNotNull(withCategoryOrigins(dao.ledgerCategories(ledgerId)).find { it.id == id }) { "所选分类不在当前账本" }
        require(category.presetAppearance() == null) { "预设分类无法删除" }
        dao.deleteCategory(ledgerId, id)
    }

    suspend fun renameTag(ledgerId: Long, id: Long, input: String) = database.withTransaction {
        val name = validTagName(input)
        require(dao.renameTag(ledgerId, id, name) == 1) { "所选标签不存在" }
    }

    suspend fun deleteTag(ledgerId: Long, id: Long) = dao.deleteTag(ledgerId, id)
    suspend fun deleteUnusedTags(ledgerId: Long) = dao.deleteUnusedTags(ledgerId)

    suspend fun reorderCategories(ledgerId: Long, ids: List<Long>) {
        if (ids.isEmpty()) return
        database.withTransaction {
            val first = requireCategory(ledgerId, ids.first())
            val siblings = dao.siblings(ledgerId, first.type, first.parentId)
            require(ids.size == siblings.size && ids.toSet() == siblings.map(Category::id).toSet()) {
                "分类列表已更新，请重新排序"
            }
            ids.forEachIndexed { index, id -> dao.updateCategoryPosition(id, index) }
        }
    }

    private suspend fun writeCategory(category: Category): Long {
        requireLedger(category.ledgerId)
        require(category.name.isNotBlank()) { "请输入分类名称" }
        require(category.type in setOf(EntryType.EXPENSE, EntryType.INCOME)) { "请选择支出或收入分类" }
        category.parentId?.let { id ->
            val parent = requireCategory(category.ledgerId, id)
            require(parent.type == category.type && parent.parentId == null && id != category.id) {
                "请选择同类型的一级分类"
            }
            require(category.id == 0L || dao.childCount(category.id) == 0) { "已有子分类，无法改为二级分类" }
        }
        category.defaultAccountId?.let { requireAccount(category.ledgerId, it) }
        val normalized = category.copy(name = category.name.trim())
        if (normalized.id == 0L) return dao.insertCategory(normalized)
        val current = requireCategory(normalized.ledgerId, normalized.id)
        require(current.type == normalized.type) { "已有分类的收支类型无法更改" }
        dao.updateCategory(normalized)
        return normalized.id
    }

    suspend fun saveEntry(entry: Entry, tags: List<String>? = null): Long = database.withTransaction {
        if (entry.id == 0L) {
            return@withTransaction insertEntry(entry, tags.orEmpty())
        }
        val current = requireEntry(entry.ledgerId, entry.id)
        val normalized = validateEntry(entry.copy(createdAt = current.createdAt, importKey = current.importKey))
        val refunds = dao.refunds(current.id)
        require(
            refunds.isEmpty() || normalized.type == EntryType.EXPENSE &&
                LedgerMath.availableRefund(normalized.amountCents, refunds.map(Entry::amountCents)) >= 0
        ) { "该支出已有退款，金额不能低于已退款总额" }
        dao.updateEntry(normalized)
        if (normalized.categoryId != current.categoryId) {
            refunds.forEach { dao.updateEntry(it.copy(categoryId = normalized.categoryId)) }
        }
        tags?.let { replaceTags(normalized, it) }
        normalized.id
    }

    private suspend fun insertEntry(entry: Entry, tags: List<String> = emptyList()): Long {
        val normalized = validateEntry(entry)
        val id = dao.insertEntry(normalized)
        if (tags.isNotEmpty()) replaceTags(normalized.copy(id = id), tags)
        return id
    }

    private suspend fun validateEntry(entry: Entry): Entry {
        requireAccount(entry.ledgerId, entry.accountId)
        require(entry.amountCents != 0L && entry.amountCents in -Money.MAX_CENTS..Money.MAX_CENTS) {
            "金额超出范围或为零"
        }
        require(entry.type == EntryType.ADJUSTMENT || entry.amountCents > 0) { "请输入大于零的金额" }
        require(entry.receiptFile == null || receiptName.matches(entry.receiptFile)) { "小票文件名无效" }
        if (entry.type != EntryType.TRANSFER) {
            require(entry.targetAccountId == null) { "只有转账可以指定转入账户" }
        }
        if (entry.type != EntryType.REFUND) {
            require(entry.relatedTxId == null) { "只有退款可以关联原支出" }
        }
        return when (entry.type) {
            EntryType.EXPENSE, EntryType.INCOME -> {
                entry.categoryId?.let { id ->
                    val category = requireCategory(entry.ledgerId, id)
                    require(category.type == entry.type) { "请选择对应收支类型的分类" }
                }
                entry
            }
            EntryType.ADJUSTMENT -> entry.copy(categoryId = null)
            EntryType.TRANSFER -> {
                val target = requireNotNull(entry.targetAccountId) { "请选择转入账户" }
                require(target != entry.accountId) { "转出与转入账户需要不同" }
                requireAccount(entry.ledgerId, target)
                entry.copy(categoryId = null)
            }
            EntryType.REFUND -> {
                val originalId = requireNotNull(entry.relatedTxId) { "请选择退款所对应的支出" }
                val original = requireEntry(entry.ledgerId, originalId)
                require(original.id != entry.id && original.type == EntryType.EXPENSE) { "退款须对应一笔支出" }
                val refunded = dao.refunds(original.id).filter { it.id != entry.id }
                require(entry.amountCents <= LedgerMath.availableRefund(original.amountCents, refunded.map(Entry::amountCents))) {
                    "退款超过原支出剩余可退金额"
                }
                entry.copy(categoryId = original.categoryId)
            }
        }
    }

    private suspend fun replaceTags(entry: Entry, tags: List<String>) {
        // The editor passes individual chip names. Preserve complete legacy labels on edit/undo.
        val normalized = tags.filter(String::isNotBlank).distinct()
        require(normalized.size <= 30 && normalized.all { it.length <= 48 }) { "一笔最多 30 个标签，每个标签最多 48 字" }
        dao.deleteTagRefs(entry.id)
        for (name in normalized) {
            val tagId = dao.tagId(entry.ledgerId, name) ?: dao.insertTag(Tag(ledgerId = entry.ledgerId, name = name))
            dao.insertTagRef(EntryTag(entry.id, tagId, entry.ledgerId))
        }
    }

    suspend fun deleteEntry(ledgerId: Long, entryId: Long): DeletedEntry = database.withTransaction {
        val entry = requireEntry(ledgerId, entryId)
        require(dao.refunds(entry.id).isEmpty()) { "请先删除关联的退款记录" }
        val saved = DeletedEntry(entry, dao.tagNames(entry.id))
        dao.deleteEntry(entry.id)
        saved
    }

    suspend fun undoDelete(deleted: DeletedEntry) = database.withTransaction {
        insertEntry(deleted.entry, deleted.tags)
        Unit
    }

    suspend fun reconcile(ledgerId: Long, accountId: Long, actualBalanceCents: Long): Long? =
        database.withTransaction {
            require(actualBalanceCents in -Money.MAX_CENTS..Money.MAX_CENTS) { "真实余额超出范围" }
            requireAccount(ledgerId, accountId)
            val delta = LedgerMath.balanceDelta(actualBalanceCents, requireBook(ledgerId).balance(accountId))
            if (delta == 0L) null else insertEntry(
                Entry(
                    ledgerId = ledgerId, type = EntryType.ADJUSTMENT, amountCents = delta,
                    accountId = accountId, note = "余额平账"
                )
            )
        }

    suspend fun putBudget(budget: Budget) = database.withTransaction {
        writeBudget(budget)
    }

    private suspend fun writeBudget(budget: Budget) {
        requireLedger(budget.ledgerId)
        require(YearMonth.parse(budget.yearMonth).toString() == budget.yearMonth) { "月份无效" }
        require(budget.limitCents in 1..Money.MAX_CENTS) { "请输入大于零的预算" }
        budget.categoryId?.let { id ->
            require(requireCategory(budget.ledgerId, id).type == EntryType.EXPENSE) { "信封预算须关联支出分类" }
        }
        val existing = dao.budgetId(budget.ledgerId, budget.yearMonth, budget.categoryId)
        if (existing == null) dao.insertBudget(budget.copy(id = 0))
        else dao.updateBudget(budget.copy(id = existing))
    }

    suspend fun deleteBudget(ledgerId: Long, budgetId: Long) = database.withTransaction {
        dao.deleteBudget(ledgerId, budgetId)
    }

    suspend fun saveGoal(goal: Goal): Long = database.withTransaction { writeGoal(goal) }

    private suspend fun writeGoal(goal: Goal): Long {
        requireLedger(goal.ledgerId)
        require(goal.name.isNotBlank()) { "请输入心愿名称" }
        require(goal.targetCents in 1..Money.MAX_CENTS && goal.savedCents in 0..Money.MAX_CENTS) { "心愿金额无效" }
        val normalized = goal.copy(name = goal.name.trim())
        if (normalized.id == 0L) return dao.insertGoal(normalized)
        require(dao.goal(normalized.id)?.ledgerId == normalized.ledgerId) { "所选心愿不存在" }
        dao.updateGoal(normalized)
        return normalized.id
    }

    suspend fun deleteGoal(ledgerId: Long, goalId: Long) = database.withTransaction {
        dao.deleteGoal(ledgerId, goalId)
    }

    suspend fun saveRecurringRule(rule: RecurringRule): Long = database.withTransaction { writeRule(rule) }

    private suspend fun writeRule(rule: RecurringRule): Long {
        requireAccount(rule.ledgerId, rule.accountId)
        require(rule.entryType in setOf(EntryType.EXPENSE, EntryType.INCOME)) { "周期规则须为支出或收入" }
        require(rule.amountCents in 1..Money.MAX_CENTS) { "请输入大于零的周期金额" }
        require(rule.dayOfMonth in 1..31 && LocalDate.parse(rule.nextDate).year in 1900..9998) { "周期日期无效" }
        require(rule.remainingOccurrences == null || rule.remainingOccurrences > 0 || !rule.isActive && rule.remainingOccurrences == 0) {
            "周期次数无效"
        }
        rule.categoryId?.let { id ->
            require(requireCategory(rule.ledgerId, id).type == rule.entryType) { "请选择对应收支类型的分类" }
        }
        if (rule.id == 0L) return dao.insertRule(rule)
        require(dao.rule(rule.id)?.ledgerId == rule.ledgerId) { "所选周期规则不存在" }
        dao.updateRule(rule)
        return rule.id
    }

    suspend fun deleteRecurringRule(ledgerId: Long, ruleId: Long) = database.withTransaction {
        dao.deleteRule(ledgerId, ruleId)
    }

    suspend fun processRecurring(today: LocalDate = LocalDate.now(), includeDemo: Boolean = true): Int = database.withTransaction {
        val zone = ZoneId.systemDefault()
        var count = 0
        for (rule in dao.dueRules(today.toString(), includeDemo, DEMO_LEDGER_ID)) {
            var date = LocalDate.parse(rule.nextDate)
            var remaining = rule.remainingOccurrences
            while (date <= today && remaining != 0) {
                insertEntry(
                    Entry(
                        ledgerId = rule.ledgerId, type = rule.entryType, amountCents = rule.amountCents,
                        accountId = rule.accountId, categoryId = rule.categoryId,
                        occurredAt = date.atStartOfDay(zone).toInstant().toEpochMilli(), note = rule.note
                    )
                )
                count++
                date = recurringDate(date, rule.interval, rule.dayOfMonth)
                remaining = remaining?.minus(1)
            }
            dao.updateRule(rule.copy(nextDate = date.toString(), remainingOccurrences = remaining, isActive = remaining != 0))
        }
        count
    }

    suspend fun seedDemo(reset: Boolean = false): Long = database.withTransaction {
        if (dao.ledger(DEMO_LEDGER_ID) != null && !reset) return@withTransaction DEMO_LEDGER_ID
        dao.deleteLedger(DEMO_LEDGER_ID)
        val id = createWithDefaults(Ledger(DEMO_LEDGER_ID, "演示沙盒", isDemo = true, icon = "◇"))
        val book = requireBook(id)
        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()
        val expenseCategories = book.categories.filter { it.type == EntryType.EXPENSE && it.parentId == null }
        val income = book.categories.first { it.type == EntryType.INCOME }
        val sampleAmounts = listOf(1450L, 400, 5500, 12800, 3600, 915, 1200, 4200, 2700, 6100, 7700, 2350, 580, 4400)
        sampleAmounts.forEachIndexed { index, amount ->
            val category = expenseCategories[index % expenseCategories.size]
            val day = today.minusDays(index * 2L)
            insertEntry(
                Entry(
                    ledgerId = id, type = EntryType.EXPENSE, amountCents = amount,
                    accountId = book.accounts[index % book.accounts.size].id, categoryId = category.id,
                    occurredAt = day.atTime(8 + index % 12, 15).atZone(zone).toInstant().toEpochMilli(),
                    note = when (index) { 0 -> "生煎包和豆浆"; 1 -> "地铁通勤"; else -> category.name }
                ),
                listOf(if (index % 3 == 0) "日常" else "示例")
            )
        }
        insertEntry(
            Entry(
                ledgerId = id, type = EntryType.INCOME, amountCents = 680_000,
                accountId = book.accounts.first { it.type == AccountType.DEBIT }.id, categoryId = income.id,
                occurredAt = today.minusDays(29).atTime(9, 0).atZone(zone).toInstant().toEpochMilli(), note = "示例工资"
            )
        )
        writeBudget(Budget(ledgerId = id, yearMonth = YearMonth.from(today).toString(), limitCents = 350_000))
        writeGoal(Goal(ledgerId = id, name = "周末旅行", targetCents = 120_000, savedCents = 38_000))
        id
    }

    suspend fun clearDemo() = database.withTransaction {
        dao.deleteLedger(DEMO_LEDGER_ID)
    }

    suspend fun exportBook(ledgerId: Long): BookData = requireBook(ledgerId)

    suspend fun exportPersonalBooks(): List<BookData> = dao.readPersonalBooks()

    suspend fun importEntries(ledgerId: Long, entries: List<Entry>): Int =
        importEntries(ledgerId, entries, emptyList()).added

    suspend fun importEntries(
        ledgerId: Long,
        entries: List<Entry>,
        refunds: List<Pair<Entry, String>>
    ): ImportWriteResult = database.withTransaction {
        requireLedger(ledgerId)
        var added = 0
        var duplicates = 0
        var skippedRefunds = 0
        for (entry in entries) {
            val key = requireNotNull(entry.importKey?.takeIf(String::isNotBlank)) { "导入流水缺少去重标识" }
            if (dao.hasImport(ledgerId, key)) {
                duplicates++
                continue
            }
            insertEntry(entry.copy(id = 0, ledgerId = ledgerId))
            added++
        }
        for ((refund, originalKey) in refunds) {
            val key = requireNotNull(refund.importKey?.takeIf(String::isNotBlank)) { "导入退款缺少去重标识" }
            if (dao.hasImport(ledgerId, key)) {
                duplicates++
                continue
            }
            val original = dao.importedEntry(ledgerId, originalKey)
            val validated = original?.takeIf { it.type == EntryType.EXPENSE }?.let {
                try {
                    validateEntry(refund.copy(id = 0, ledgerId = ledgerId, type = EntryType.REFUND, relatedTxId = it.id))
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
            if (validated == null) {
                skippedRefunds++
                continue
            }
            dao.insertEntry(validated)
            added++
        }
        ImportWriteResult(added, duplicates, skippedRefunds)
    }

    suspend fun restoreBook(targetLedgerId: Long, snapshot: BookData) = database.withTransaction {
        val target = requireLedger(targetLedgerId)
        dao.deleteLedger(target.id)
        restoreContents(target.copy(currencySymbol = snapshot.ledger.currencySymbol), snapshot)
    }

    suspend fun restorePersonalBooks(snapshots: List<BookData>) = database.withTransaction {
        require(snapshots.isNotEmpty() && snapshots.none { it.ledger.isDemo }) { "备份未包含有效的个人账本" }
        dao.deletePersonalLedgers()
        snapshots.forEachIndexed { index, snapshot ->
            val id = if (index == 0) DEFAULT_LEDGER_ID else 0
            restoreContents(snapshot.ledger.copy(id = id, isDemo = false), snapshot)
        }
    }

    private suspend fun restoreContents(ledger: Ledger, snapshot: BookData) {
        require(ledger.name.isNotBlank()) { "备份账本名称不能为空" }
        val ledgerId = dao.insertLedger(ledger)
        val accounts = mutableMapOf<Long, Long>()
        val categories = mutableMapOf<Long, Long>()
        val entries = mutableMapOf<Long, Long>()
        val tags = mutableMapOf<Long, Long>()

        require(snapshot.accounts.isNotEmpty()) { "备份账本缺少账户" }
        requireUniqueIds(snapshot.accounts.map(Account::id))
        requireUniqueIds(snapshot.categories.map(Category::id))
        requireUniqueIds(snapshot.entries.map(Entry::id))
        requireUniqueIds(snapshot.tags.map(Tag::id))
        for (account in snapshot.accounts) {
            accounts[account.id] = writeAccount(account.copy(id = 0, ledgerId = ledgerId))
        }
        for (category in withCategoryOrigins(snapshot.categories).sortedBy { it.parentId != null }) {
            categories[category.id] = writeCategory(
                category.copy(
                    id = 0, ledgerId = ledgerId, parentId = categories.remap(category.parentId),
                    defaultAccountId = accounts.remap(category.defaultAccountId)
                )
            )
        }
        for (entry in snapshot.entries.sortedBy { it.type == EntryType.REFUND }) {
            entries[entry.id] = insertEntry(
                entry.copy(
                    id = 0, ledgerId = ledgerId, accountId = accounts.getValue(entry.accountId),
                    categoryId = categories.remap(entry.categoryId), targetAccountId = accounts.remap(entry.targetAccountId),
                    relatedTxId = entries.remap(entry.relatedTxId)
                )
            )
        }
        for (tag in snapshot.tags) {
            require(tag.name.isNotBlank() && tag.name.length <= 48) { "备份中的标签无效" }
            tags[tag.id] = dao.insertTag(tag.copy(id = 0, ledgerId = ledgerId))
        }
        for (ref in snapshot.tagRefs) {
            dao.insertTagRef(EntryTag(entries.getValue(ref.entryId), tags.getValue(ref.tagId), ledgerId))
        }
        for (budget in snapshot.budgets) {
            writeBudget(budget.copy(id = 0, ledgerId = ledgerId, categoryId = categories.remap(budget.categoryId)))
        }
        for (rule in snapshot.recurringRules) {
            writeRule(
                rule.copy(
                    id = 0, ledgerId = ledgerId, accountId = accounts.getValue(rule.accountId),
                    categoryId = categories.remap(rule.categoryId)
                )
            )
        }
        for (goal in snapshot.goals) writeGoal(goal.copy(id = 0, ledgerId = ledgerId))
    }

    private fun requireUniqueIds(ids: List<Long>) {
        require(ids.all { it > 0 } && ids.toSet().size == ids.size) { "备份包含无效或重复的记录编号" }
    }

    private fun Map<Long, Long>.remap(id: Long?): Long? = id?.let { getValue(it) }

    private suspend fun requireLedger(id: Long): Ledger =
        requireNotNull(dao.ledger(id)) { "所选账本不存在" }

    private suspend fun requireBook(id: Long): BookData =
        requireNotNull(dao.readBook(id)) { "所选账本不存在" }

    private suspend fun requireAccount(ledgerId: Long, id: Long): Account =
        requireNotNull(dao.account(id)?.takeIf { it.ledgerId == ledgerId }) { "所选账户不在当前账本" }

    private suspend fun requireCategory(ledgerId: Long, id: Long): Category =
        requireNotNull(dao.category(id)?.takeIf { it.ledgerId == ledgerId }) { "所选分类不在当前账本" }

    private suspend fun requireEntry(ledgerId: Long, id: Long): Entry =
        requireNotNull(dao.entry(id)?.takeIf { it.ledgerId == ledgerId }) { "所选流水不在当前账本" }

    companion object {
        const val DEFAULT_LEDGER_ID = 1L
        const val DEMO_LEDGER_ID = -1L
        private val defaultAccount = InitialAccount("日常账户", AccountType.CASH)
        val standardAccounts = listOf(
            InitialAccount("微信零钱", AccountType.WECHAT), InitialAccount("支付宝", AccountType.ALIPAY),
            InitialAccount("银行卡", AccountType.DEBIT), InitialAccount("现金", AccountType.CASH)
        )
        private val receiptName = Regex("[A-Za-z0-9_-]{1,100}(?:\\.[A-Za-z0-9]{1,10})?")
    }
}

internal fun recurringDate(date: LocalDate, interval: RecurrenceInterval, dayOfMonth: Int): LocalDate {
    if (interval == RecurrenceInterval.WEEKLY) return date.plusWeeks(1)
    val month = YearMonth.from(date)
    val next = if (interval == RecurrenceInterval.MONTHLY) month.plusMonths(1) else month.plusYears(1)
    return next.atDay(minOf(dayOfMonth, next.lengthOfMonth()))
}
