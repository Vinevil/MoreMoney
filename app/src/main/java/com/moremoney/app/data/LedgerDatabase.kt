package com.moremoney.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Database(
    entities = [
        Ledger::class, Account::class, Category::class, Entry::class, Tag::class, EntryTag::class,
        Budget::class, RecurringRule::class, Goal::class
    ],
    version = 1,
    exportSchema = true
)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao
}

private const val USER_LEDGER_FILTER =
    "id = :ledgerId AND id > ${LedgerRepository.DEFAULT_LEDGER_ID} AND isDemo = 0"
internal const val DELETE_USER_LEDGER = "DELETE FROM ledgers WHERE $USER_LEDGER_FILTER"
internal const val RENAME_USER_LEDGER = "UPDATE ledgers SET name = :name WHERE $USER_LEDGER_FILTER"
internal const val UPDATE_LEDGER_CURRENCY = "UPDATE ledgers SET currencySymbol = :symbol WHERE id = :ledgerId"

internal const val EXCLUSIVE_LEDGER_RECEIPTS = """
    SELECT receiptFile FROM transactions WHERE ledgerId = :ledgerId AND receiptFile IS NOT NULL
    EXCEPT
    SELECT receiptFile FROM transactions WHERE ledgerId != :ledgerId AND receiptFile IS NOT NULL
"""

@Dao
interface LedgerDao {
    @Transaction
    @Query("SELECT * FROM ledgers ORDER BY isDemo, sortOrder, id")
    fun observeBooks(): Flow<List<BookData>>

    @Transaction
    @Query("SELECT * FROM ledgers WHERE id = :ledgerId")
    suspend fun readBook(ledgerId: Long): BookData?

    @Transaction
    @Query("SELECT * FROM ledgers WHERE isDemo = 0 ORDER BY CASE WHEN id = 1 THEN 0 ELSE 1 END, sortOrder, id")
    suspend fun readPersonalBooks(): List<BookData>

    @Query("SELECT * FROM ledgers WHERE id = :id")
    suspend fun ledger(id: Long): Ledger?

    @Query("SELECT * FROM ledgers")
    suspend fun ledgers(): List<Ledger>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun account(id: Long): Account?

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun category(id: Long): Category?

    @Query("SELECT * FROM categories WHERE ledgerId = :ledgerId")
    suspend fun ledgerCategories(ledgerId: Long): List<Category>

    @Query("SELECT COUNT(*) FROM categories WHERE parentId = :id")
    suspend fun childCount(id: Long): Int

    @Query("SELECT * FROM categories WHERE ledgerId = :ledgerId AND type = :type AND parentId IS :parentId")
    suspend fun siblings(ledgerId: Long, type: EntryType, parentId: Long?): List<Category>

    @Query("UPDATE categories SET sortOrder = :position WHERE id = :id")
    suspend fun updateCategoryPosition(id: Long, position: Int)

    @Query("DELETE FROM categories WHERE ledgerId = :ledgerId AND id = :id")
    suspend fun deleteCategory(ledgerId: Long, id: Long)

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun entry(id: Long): Entry?

    @Query("SELECT * FROM transactions WHERE relatedTxId = :id AND type = 'REFUND'")
    suspend fun refunds(id: Long): List<Entry>

    @Query("SELECT EXISTS(SELECT 1 FROM transactions WHERE ledgerId = :ledgerId AND importKey = :key)")
    suspend fun hasImport(ledgerId: Long, key: String): Boolean

    @Query("SELECT * FROM transactions WHERE ledgerId = :ledgerId AND importKey = :key")
    suspend fun importedEntry(ledgerId: Long, key: String): Entry?

    @Query("SELECT tags.name FROM tags INNER JOIN transaction_tag_cross_ref ON tags.id = tagId WHERE entryId = :id")
    suspend fun tagNames(id: Long): List<String>

    @Query("SELECT id FROM tags WHERE ledgerId = :ledgerId AND name = :name")
    suspend fun tagId(ledgerId: Long, name: String): Long?

    @Query("UPDATE tags SET name = :name WHERE ledgerId = :ledgerId AND id = :id")
    suspend fun renameTag(ledgerId: Long, id: Long, name: String): Int

    @Query("DELETE FROM tags WHERE ledgerId = :ledgerId AND id = :id")
    suspend fun deleteTag(ledgerId: Long, id: Long)

    @Query("DELETE FROM tags WHERE ledgerId = :ledgerId AND NOT EXISTS (SELECT 1 FROM transaction_tag_cross_ref WHERE tagId = tags.id)")
    suspend fun deleteUnusedTags(ledgerId: Long)

    @Query("SELECT id FROM budgets WHERE ledgerId = :ledgerId AND yearMonth = :yearMonth AND categoryId IS :categoryId")
    suspend fun budgetId(ledgerId: Long, yearMonth: String, categoryId: Long?): Long?

    @Query("SELECT * FROM recurring_rules WHERE id = :id")
    suspend fun rule(id: Long): RecurringRule?

    @Query("SELECT * FROM recurring_rules WHERE isActive = 1 AND nextDate <= :date AND (:includeDemo OR ledgerId != :demoId) ORDER BY id")
    suspend fun dueRules(date: String, includeDemo: Boolean, demoId: Long): List<RecurringRule>

    @Query("SELECT * FROM goals WHERE id = :id")
    suspend fun goal(id: Long): Goal?

    @Insert suspend fun insertLedger(ledger: Ledger): Long
    @Update suspend fun updateLedger(ledger: Ledger)
    @Insert suspend fun insertAccount(account: Account): Long
    @Update suspend fun updateAccount(account: Account)
    @Insert suspend fun insertCategory(category: Category): Long
    @Update suspend fun updateCategory(category: Category)
    @Insert suspend fun insertEntry(entry: Entry): Long
    @Update suspend fun updateEntry(entry: Entry)
    @Insert suspend fun insertTag(tag: Tag): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertTagRef(ref: EntryTag)
    @Insert suspend fun insertBudget(budget: Budget): Long
    @Update suspend fun updateBudget(budget: Budget)
    @Insert suspend fun insertRule(rule: RecurringRule): Long
    @Update suspend fun updateRule(rule: RecurringRule)
    @Insert suspend fun insertGoal(goal: Goal): Long
    @Update suspend fun updateGoal(goal: Goal)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteEntry(id: Long)

    @Query("DELETE FROM transaction_tag_cross_ref WHERE entryId = :entryId")
    suspend fun deleteTagRefs(entryId: Long)

    @Query("DELETE FROM budgets WHERE ledgerId = :ledgerId AND id = :id")
    suspend fun deleteBudget(ledgerId: Long, id: Long)

    @Query("DELETE FROM recurring_rules WHERE ledgerId = :ledgerId AND id = :id")
    suspend fun deleteRule(ledgerId: Long, id: Long)

    @Query("DELETE FROM goals WHERE ledgerId = :ledgerId AND id = :id")
    suspend fun deleteGoal(ledgerId: Long, id: Long)

    @Query("DELETE FROM ledgers WHERE id = :id")
    suspend fun deleteLedger(id: Long)

    @Query(DELETE_USER_LEDGER)
    suspend fun deleteUserCreatedLedger(ledgerId: Long): Int

    @Query(RENAME_USER_LEDGER)
    suspend fun renameUserCreatedLedger(ledgerId: Long, name: String): Int

    @Query(UPDATE_LEDGER_CURRENCY)
    suspend fun updateLedgerCurrency(ledgerId: Long, symbol: String): Int

    @Query(EXCLUSIVE_LEDGER_RECEIPTS)
    suspend fun receiptsExclusiveToLedger(ledgerId: Long): List<String>

    @Query("SELECT EXISTS(SELECT 1 FROM transactions WHERE receiptFile = :name)")
    suspend fun hasReceiptReference(name: String): Boolean

    @Query("DELETE FROM accounts WHERE ledgerId = :ledgerId")
    suspend fun deleteAccounts(ledgerId: Long)

    @Query("DELETE FROM ledgers WHERE isDemo = 0")
    suspend fun deletePersonalLedgers()
}

@Module
@InstallIn(SingletonComponent::class)
object LedgerDatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): LedgerDatabase =
        Room.databaseBuilder(context, LedgerDatabase::class.java, "moremoney.db").build()
}
