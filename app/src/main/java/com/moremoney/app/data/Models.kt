package com.moremoney.app.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Ignore
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class EntryType(val label: String) {
    EXPENSE("支出"), INCOME("收入"), TRANSFER("转账"), REFUND("退款/报销"), ADJUSTMENT("平账")
}

enum class AccountType(val label: String) {
    CASH("现金"), WECHAT("微信"), ALIPAY("支付宝"), DEBIT("储蓄卡"), CREDIT("信用账户"), PREPAID("预付卡")
}

enum class RecurrenceInterval(val label: String) {
    WEEKLY("每周"), MONTHLY("每月"), YEARLY("每年")
}

@Entity(tableName = "ledgers")
data class Ledger(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isDemo: Boolean = false,
    val icon: String = "",
    val themeAccent: String = "",
    val currencySymbol: String = "¥",
    val sortOrder: Int = 0
)

@Entity(
    tableName = "accounts",
    foreignKeys = [ForeignKey(Ledger::class, ["id"], ["ledgerId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["ledgerId", "name"], unique = true)]
)
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ledgerId: Long,
    val name: String,
    val type: AccountType,
    val initialBalanceCents: Long = 0,
    val creditLimitCents: Long = 0,
    val billingDay: Int? = null,
    val repaymentDay: Int? = null,
    val includeInNetWorth: Boolean = true,
    val icon: String = "",
    val colorHex: String = ""
)

data class InitialAccount(val name: String, val type: AccountType, val initialBalanceCents: Long = 0)

@Entity(
    tableName = "categories",
    foreignKeys = [
        ForeignKey(Ledger::class, ["id"], ["ledgerId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Category::class, ["id"], ["parentId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(Account::class, ["id"], ["defaultAccountId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("ledgerId"), Index("parentId"), Index("defaultAccountId")]
)
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ledgerId: Long,
    val name: String,
    val type: EntryType,
    val parentId: Long? = null,
    val icon: String = "",
    val colorHex: String = "",
    val sortOrder: Int = 0,
    val defaultAccountId: Long? = null
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(Ledger::class, ["id"], ["ledgerId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Account::class, ["id"], ["accountId"]),
        ForeignKey(Account::class, ["id"], ["targetAccountId"]),
        ForeignKey(Category::class, ["id"], ["categoryId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(Entry::class, ["id"], ["relatedTxId"], deferred = true)
    ],
    indices = [
        Index(value = ["ledgerId", "occurredAt"]),
        Index("accountId"), Index("targetAccountId"), Index("categoryId"), Index("relatedTxId"),
        Index(value = ["ledgerId", "importKey"], unique = true)
    ]
)
data class Entry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ledgerId: Long,
    val type: EntryType,
    val amountCents: Long,
    val accountId: Long,
    val occurredAt: Long = System.currentTimeMillis(),
    val categoryId: Long? = null,
    val targetAccountId: Long? = null,
    val relatedTxId: Long? = null,
    val note: String = "",
    val receiptFile: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val importKey: String? = null
) {
    val netExpenseCents: Long
        get() = when (type) {
            EntryType.EXPENSE -> amountCents
            EntryType.REFUND -> -amountCents
            else -> 0
        }

    val incomeCents: Long
        get() = if (type == EntryType.INCOME) amountCents else 0

    fun effectOn(account: Long): Long = when {
        account == targetAccountId && type == EntryType.TRANSFER -> amountCents
        account != accountId -> 0
        type == EntryType.EXPENSE || type == EntryType.TRANSFER -> -amountCents
        else -> amountCents
    }
}

@Entity(
    tableName = "tags",
    foreignKeys = [ForeignKey(Ledger::class, ["id"], ["ledgerId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["ledgerId", "name"], unique = true)]
)
data class Tag(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ledgerId: Long,
    val name: String
)

@Entity(
    tableName = "transaction_tag_cross_ref",
    primaryKeys = ["entryId", "tagId"],
    foreignKeys = [
        ForeignKey(Entry::class, ["id"], ["entryId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Tag::class, ["id"], ["tagId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Ledger::class, ["id"], ["ledgerId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("tagId"), Index("ledgerId")]
)
data class EntryTag(val entryId: Long, val tagId: Long, val ledgerId: Long = 0)

@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(Ledger::class, ["id"], ["ledgerId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Category::class, ["id"], ["categoryId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["ledgerId", "yearMonth", "categoryId"], unique = true), Index("categoryId")]
)
data class Budget(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ledgerId: Long,
    val yearMonth: String,
    val categoryId: Long? = null,
    val limitCents: Long
)

@Entity(
    tableName = "recurring_rules",
    foreignKeys = [
        ForeignKey(Ledger::class, ["id"], ["ledgerId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Account::class, ["id"], ["accountId"]),
        ForeignKey(Category::class, ["id"], ["categoryId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("ledgerId"), Index("accountId"), Index("categoryId")]
)
data class RecurringRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ledgerId: Long,
    val accountId: Long,
    val categoryId: Long? = null,
    val entryType: EntryType = EntryType.EXPENSE,
    val amountCents: Long,
    val note: String = "",
    val interval: RecurrenceInterval = RecurrenceInterval.MONTHLY,
    val nextDate: String,
    val dayOfMonth: Int,
    val isActive: Boolean = true,
    val remainingOccurrences: Int? = null
)

@Entity(
    tableName = "goals",
    foreignKeys = [ForeignKey(Ledger::class, ["id"], ["ledgerId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("ledgerId")]
)
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ledgerId: Long,
    val name: String,
    val targetCents: Long,
    val savedCents: Long = 0
)

data class BookData(
    @Embedded val ledger: Ledger,
    @Relation(parentColumn = "id", entityColumn = "ledgerId") val accounts: List<Account> = emptyList(),
    @Relation(parentColumn = "id", entityColumn = "ledgerId") val categories: List<Category> = emptyList(),
    @Relation(parentColumn = "id", entityColumn = "ledgerId") val entries: List<Entry> = emptyList(),
    @Relation(parentColumn = "id", entityColumn = "ledgerId") val budgets: List<Budget> = emptyList(),
    @Relation(parentColumn = "id", entityColumn = "ledgerId") val recurringRules: List<RecurringRule> = emptyList(),
    @Relation(parentColumn = "id", entityColumn = "ledgerId") val goals: List<Goal> = emptyList(),
    @Relation(parentColumn = "id", entityColumn = "ledgerId") val tags: List<Tag> = emptyList(),
    @Relation(parentColumn = "id", entityColumn = "ledgerId") val tagRefs: List<EntryTag> = emptyList()
) {
    @Ignore
    private val balances = lazy {
        val result = accounts.associate { it.id to it.initialBalanceCents }.toMutableMap()
        for (entry in entries) {
            result.computeIfPresent(entry.accountId) { id, balance ->
                Math.addExact(balance, entry.effectOn(id))
            }
            entry.targetAccountId?.let { accountId ->
                result.computeIfPresent(accountId) { id, balance ->
                    Math.addExact(balance, entry.effectOn(id))
                }
            }
        }
        result
    }

    @Ignore
    private val tagsByEntry = lazy {
        val names = tags.associate { it.id to it.name }
        tagRefs.groupBy({ it.entryId }, { names[it.tagId] }).mapValues { it.value.filterNotNull() }
    }

    fun balance(accountId: Long): Long = balances.value[accountId] ?: 0
    fun tagNames(entryId: Long): List<String> = tagsByEntry.value[entryId].orEmpty()
}

data class DeletedEntry(val entry: Entry, val tags: List<String>)

data class ImportWriteResult(val added: Int, val duplicates: Int, val skippedRefunds: Int)
