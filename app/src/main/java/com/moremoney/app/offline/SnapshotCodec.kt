package com.moremoney.app.offline

import com.moremoney.app.data.Account
import com.moremoney.app.data.AccountType
import com.moremoney.app.data.BookData
import com.moremoney.app.data.Budget
import com.moremoney.app.data.Category
import com.moremoney.app.data.Entry
import com.moremoney.app.data.EntryTag
import com.moremoney.app.data.EntryType
import com.moremoney.app.data.Goal
import com.moremoney.app.data.Ledger
import com.moremoney.app.data.RecurrenceInterval
import com.moremoney.app.data.RecurringRule
import com.moremoney.app.data.Tag
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

internal object SnapshotCodec {
    private const val version = 1
    private const val maxBooks = 256
    private const val maxRecords = 100_000
    private const val maxText = 32_768

    fun write(output: OutputStream, books: List<BookData>) = DataOutputStream(output).run {
        writeInt(version)
        records(books, maxBooks) { book ->
            with(book.ledger) {
                writeLong(id)
                string(name)
                writeBoolean(isDemo)
                string(icon)
                string(themeAccent)
                string(currencySymbol)
                writeInt(sortOrder)
            }
            records(book.accounts) { account ->
                writeLong(account.id)
                string(account.name)
                string(account.type.name)
                writeLong(account.initialBalanceCents)
                writeLong(account.creditLimitCents)
                optional(account.billingDay, ::writeInt)
                optional(account.repaymentDay, ::writeInt)
                writeBoolean(account.includeInNetWorth)
                string(account.icon)
                string(account.colorHex)
            }
            records(book.categories) { category ->
                writeLong(category.id)
                string(category.name)
                string(category.type.name)
                optional(category.parentId, ::writeLong)
                string(category.icon)
                string(category.colorHex)
                writeInt(category.sortOrder)
                optional(category.defaultAccountId, ::writeLong)
            }
            records(book.entries) { entry ->
                writeLong(entry.id)
                string(entry.type.name)
                writeLong(entry.amountCents)
                writeLong(entry.accountId)
                writeLong(entry.occurredAt)
                optional(entry.categoryId, ::writeLong)
                optional(entry.targetAccountId, ::writeLong)
                optional(entry.relatedTxId, ::writeLong)
                string(entry.note)
                optional(entry.receiptFile) { string(it) }
                writeLong(entry.createdAt)
                optional(entry.importKey) { string(it) }
            }
            records(book.budgets) { budget ->
                writeLong(budget.id)
                string(budget.yearMonth)
                optional(budget.categoryId, ::writeLong)
                writeLong(budget.limitCents)
            }
            records(book.recurringRules) { rule ->
                writeLong(rule.id)
                writeLong(rule.accountId)
                optional(rule.categoryId, ::writeLong)
                string(rule.entryType.name)
                writeLong(rule.amountCents)
                string(rule.note)
                string(rule.interval.name)
                string(rule.nextDate)
                writeInt(rule.dayOfMonth)
                writeBoolean(rule.isActive)
                optional(rule.remainingOccurrences, ::writeInt)
            }
            records(book.goals) { goal ->
                writeLong(goal.id)
                string(goal.name)
                writeLong(goal.targetCents)
                writeLong(goal.savedCents)
            }
            records(book.tags) { tag ->
                writeLong(tag.id)
                string(tag.name)
            }
            records(book.tagRefs) { ref ->
                writeLong(ref.entryId)
                writeLong(ref.tagId)
            }
        }
        flush()
    }

    fun read(input: InputStream): List<BookData> = DataInputStream(input).run {
        require(readInt() == version) { "备份账本格式版本不受支持" }
        val books = records(maxBooks) {
            val ledger = Ledger(
                id = readLong(), name = string(), isDemo = readBoolean(), icon = string(), themeAccent = string(),
                currencySymbol = string(), sortOrder = readInt(),
            )
            val ledgerId = ledger.id
            val accounts = records {
                Account(
                    id = readLong(), ledgerId = ledgerId, name = string(), type = AccountType.valueOf(string()),
                    initialBalanceCents = readLong(), creditLimitCents = readLong(), billingDay = optional(::readInt),
                    repaymentDay = optional(::readInt), includeInNetWorth = readBoolean(), icon = string(), colorHex = string(),
                )
            }
            val categories = records {
                Category(
                    id = readLong(), ledgerId = ledgerId, name = string(), type = EntryType.valueOf(string()),
                    parentId = optional(::readLong), icon = string(), colorHex = string(), sortOrder = readInt(),
                    defaultAccountId = optional(::readLong),
                )
            }
            val entries = records {
                Entry(
                    id = readLong(), ledgerId = ledgerId, type = EntryType.valueOf(string()), amountCents = readLong(),
                    accountId = readLong(), occurredAt = readLong(), categoryId = optional(::readLong),
                    targetAccountId = optional(::readLong), relatedTxId = optional(::readLong), note = string(),
                    receiptFile = optional { string() }, createdAt = readLong(), importKey = optional { string() },
                )
            }
            val budgets = records {
                Budget(id = readLong(), ledgerId = ledgerId, yearMonth = string(), categoryId = optional(::readLong),
                    limitCents = readLong())
            }
            val rules = records {
                RecurringRule(
                    id = readLong(), ledgerId = ledgerId, accountId = readLong(), categoryId = optional(::readLong),
                    entryType = EntryType.valueOf(string()), amountCents = readLong(), note = string(),
                    interval = RecurrenceInterval.valueOf(string()), nextDate = string(), dayOfMonth = readInt(),
                    isActive = readBoolean(), remainingOccurrences = optional(::readInt),
                )
            }
            val goals = records {
                Goal(id = readLong(), ledgerId = ledgerId, name = string(), targetCents = readLong(), savedCents = readLong())
            }
            val tags = records { Tag(id = readLong(), ledgerId = ledgerId, name = string()) }
            val refs = records { EntryTag(entryId = readLong(), tagId = readLong(), ledgerId = ledgerId) }
            BookData(ledger, accounts, categories, entries, budgets, rules, goals, tags, refs)
        }
        require(read() == -1) { "备份中的账本记录异常" }
        books
    }

    private fun DataOutputStream.string(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        require(bytes.size <= maxText) { "账本中有过长的文字字段" }
        writeInt(bytes.size)
        write(bytes)
    }

    private fun DataInputStream.string(): String {
        val size = readInt()
        require(size in 0..maxText) { "账本备份包含异常字段长度" }
        return ByteArray(size).also(::readFully).toString(Charsets.UTF_8)
    }

    private fun <T> DataOutputStream.optional(value: T?, writeValue: (T) -> Unit) {
        writeBoolean(value != null)
        if (value != null) writeValue(value)
    }

    private fun <T> DataInputStream.optional(readValue: () -> T): T? = if (readBoolean()) readValue() else null

    private fun <T> DataOutputStream.records(values: List<T>, maximum: Int = maxRecords, writeValue: (T) -> Unit) {
        require(values.size <= maximum) { "账本记录数超过备份限制" }
        writeInt(values.size)
        values.forEach(writeValue)
    }

    private fun <T> DataInputStream.records(maximum: Int = maxRecords, readValue: () -> T): List<T> {
        val count = readInt()
        require(count in 0..maximum) { "账本备份包含异常记录数" }
        return List(count) { readValue() }
    }
}
