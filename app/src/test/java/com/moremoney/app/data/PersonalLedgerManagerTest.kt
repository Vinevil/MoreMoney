package com.moremoney.app.data

import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PersonalLedgerManagerTest {
    @Test fun managerProtectsSystemLedgersByIdentityEvenIfNamesMatch() {
        assertFalse(Ledger(1, "改名的默认账本").canManageFromManager)
        assertFalse(Ledger(-1, "演示沙盒", isDemo = true).canManageFromManager)
        assertFalse(Ledger(20, "演示副本", isDemo = true).canManageFromManager)
        assertTrue(Ledger(2, "日常账本").canManageFromManager)
    }

    @Test fun ledgerNameTrimsOuterSpaceAndEnforcesCreationLength() {
        assertEquals("旅行 2026", validLedgerName("　旅行 2026  "))
        assertEquals("旅".repeat(24), validLedgerName("旅".repeat(24)))
        for (invalid in listOf("", " \t　", "旅".repeat(25))) {
            assertThrows(IllegalArgumentException::class.java) { validLedgerName(invalid) }
        }
    }

    @Test fun creationRejectsNamesUsedByAnyLedgerAfterTrimming() {
        val ledgers = listOf(Ledger(1, "日常账本"), Ledger(2, "旅行"), Ledger(-1, "演示沙盒", isDemo = true))
        for (name in listOf("　日常账本 ", "旅行", " 演示沙盒 ")) {
            val error = assertThrows(IllegalArgumentException::class.java) { validLedgerName(name, ledgers) }
            assertEquals("已存在同名账本", error.message)
        }
        assertEquals("出游", validLedgerName(" 出游 ", ledgers))
    }

    @Test fun renameExcludesItsOwnIdAndRejectsConflictsWithAnyOtherLedger() {
        val ledgers = listOf(Ledger(1, "日常账本"), Ledger(2, "旅行"), Ledger(3, "　装修　"))
        assertEquals("旅行", validLedgerName(" 旅行 ", ledgers, editingId = 2))
        for (name in listOf(" 日常账本 ", "装修")) {
            val error = assertThrows(IllegalArgumentException::class.java) {
                validLedgerName(name, ledgers, editingId = 2)
            }
            assertEquals("已存在同名账本", error.message)
        }
        assertEquals("出游", validLedgerName(" 出游 ", ledgers, editingId = 2))
    }

    @Test fun v1RenameChangesOnlyNamePreservingTransactionsBudgetsAndOtherLedgers() = withV1Database { db, tables ->
        for (id in listOf(-1, 1, 2, 3)) seed(db, id, demo = id == -1)
        val before = tables.associateWith { db.snapshot(it) }
        val newName = "夏日的'旅行'"
        assertEquals(1, db.renameLedger(2, newName))
        for (table in tables) {
            val expected = before.getValue(table).map { row ->
                if (table == "ledgers" && row["id"] == "2") row + ("name" to newName) else row
            }
            assertEquals("Unexpected changes in $table", expected, db.snapshot(table))
        }
        db.createStatement().use { assertFalse(it.executeQuery("PRAGMA foreign_key_check").next()) }
    }

    @Test fun v1RenameRejectsDefaultDemoAndMissingIdsWithoutChanges() = withV1Database { db, tables ->
        for (id in listOf(-1, 1, 2, 8)) seed(db, id, demo = id == -1 || id == 8)
        val before = tables.associateWith { db.snapshot(it) }
        for (id in listOf(-1, 1, 8, 99)) assertEquals(0, db.renameLedger(id, "新名称"))
        assertEquals(before, tables.associateWith { db.snapshot(it) })
    }

    private fun Connection.renameLedger(id: Int, name: String): Int = prepareStatement(RENAME_USER_LEDGER).use {
        it.setString(1, name)
        it.setInt(2, id)
        it.executeUpdate()
    }

    @Test fun v1CurrencyEditsDefaultPersonalAndDemoBooksWithoutChangingAmounts() = withV1Database { db, tables ->
        for (id in listOf(-1, 1, 2, 3)) seed(db, id, demo = id == -1)
        val before = tables.associateWith { db.snapshot(it) }
        val edits = mapOf("-1" to "HK$", "1" to "$", "2" to "€")
        for ((id, currency) in edits) assertEquals(1, db.updateCurrency(id.toInt(), currency))
        assertEquals(0, db.updateCurrency(99, "£"))

        val expectedLedgers = before.getValue("ledgers").map { ledger ->
            edits[ledger["id"].orEmpty()]?.let { currency -> ledger + ("currencySymbol" to currency) } ?: ledger
        }
        assertEquals(expectedLedgers, db.snapshot("ledgers"))
        for (table in tables - "ledgers") assertEquals(table, before.getValue(table), db.snapshot(table))
        db.createStatement().use { assertFalse(it.executeQuery("PRAGMA foreign_key_check").next()) }
    }

    private fun Connection.updateCurrency(id: Int, symbol: String): Int = prepareStatement(UPDATE_LEDGER_CURRENCY).use {
        it.setString(1, symbol)
        it.setInt(2, id)
        it.executeUpdate()
    }

    @Test fun v1CascadeCleansOnlySelectedLedgerAndPreservesSharedReceipt() = withV1Database { db, tables ->
        seed(db, -1, true)
        seed(db, 1, false)
        seed(db, 2, false)
        seed(db, 3, false)
        fun survivors(table: String) = db.snapshot(table, if (table == "ledgers") "id != 2" else "ledgerId != 2")
        val survivorsBefore = tables.associateWith(::survivors)

        val receipts = db.prepareStatement(EXCLUSIVE_LEDGER_RECEIPTS).use { query ->
            query.setLong(1, 2L)
            query.executeQuery().use { rows -> buildList { while (rows.next()) add(rows.getString(1)) } }
        }
        assertEquals(listOf("receipt-2"), receipts)
        assertEquals(1, db.deleteLedger(2))
        assertEquals(0, db.deleteLedger(2))
        for (table in tables) {
            val ledgerColumn = if (table == "ledgers") "id" else "ledgerId"
            assertEquals("$table still contains deleted records", 0, db.countRows(table, "$ledgerColumn = 2"))
            assertEquals("Other books changed in $table", survivorsBefore.getValue(table), survivors(table))
        }
        db.createStatement().use { assertFalse(it.executeQuery("PRAGMA foreign_key_check").next()) }
    }

    @Test fun deleteStatementRejectsDefaultDemoAndMissingIds() = withV1Database { db, _ ->
        seed(db, -1, true)
        seed(db, 1, false)
        seed(db, 8, true)
        for (id in listOf(-1, 1, 8, 99)) assertEquals(0, db.deleteLedger(id))
        assertEquals(3, db.countRows("ledgers", "1"))
    }

    private fun Connection.deleteLedger(id: Int): Int = prepareStatement(DELETE_USER_LEDGER).use {
        it.setInt(1, id)
        it.executeUpdate()
    }

    private fun Connection.countRows(table: String, condition: String): Int = createStatement().use { s ->
        s.executeQuery("SELECT COUNT(*) FROM `$table` WHERE $condition").use { rows ->
            check(rows.next())
            rows.getInt(1)
        }
    }

    private fun Connection.snapshot(table: String, condition: String = "1"): List<Map<String, String?>> {
        return createStatement().use { statement ->
            statement.executeQuery("SELECT * FROM `$table` WHERE $condition ORDER BY rowid").use { rows ->
                val columns = (1..rows.metaData.columnCount).map { rows.metaData.getColumnName(it) }
                buildList { while (rows.next()) add(columns.associateWith { rows.getString(it) }) }
            }
        }
    }

    private fun withV1Database(test: (Connection, List<String>) -> Unit) {
        val schema = JSONObject(File("schemas/com.moremoney.app.data.LedgerDatabase/1.json").readText())
            .getJSONObject("database")
        val entities = schema.getJSONArray("entities")
        Class.forName("org.sqlite.JDBC")
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            val tables = (0 until entities.length()).map { index ->
                val entity = entities.getJSONObject(index)
                val table = entity.getString("tableName")
                db.createStatement().use { statement ->
                    fun create(item: JSONObject) {
                        statement.execute(item.getString("createSql").replace("${'$'}{TABLE_NAME}", table))
                    }
                    create(entity)
                    entity.optJSONArray("indices")?.let { indices ->
                        for (i in 0 until indices.length()) create(indices.getJSONObject(i))
                    }
                }
                table
            }
            db.createStatement().use { it.execute("PRAGMA foreign_keys = ON") }
            test(db, tables)
        }
    }

    private fun seed(db: Connection, ledger: Int, demo: Boolean) {
        val id = (ledger + 2) * 100
        val refund = id + 1
        db.createStatement().use { s ->
            // Match names across books; only identities should determine the scope.
            s.execute("INSERT INTO ledgers VALUES ($ledger,'日常账本',${if (demo) 1 else 0},'','','¥',0)")
            s.execute("INSERT INTO accounts VALUES ($id,$ledger,'账户','CASH',0,0,NULL,NULL,1,'','')")
            s.execute("INSERT INTO categories VALUES ($id,$ledger,'餐饮','EXPENSE',NULL,'','',0,$id)")
            s.execute("INSERT INTO transactions VALUES ($id,$ledger,'EXPENSE',1300,$id,1,$id,NULL,NULL,'','receipt-$ledger',1,NULL)")
            s.execute("INSERT INTO transactions VALUES ($refund,$ledger,'REFUND',100,$id,2,$id,NULL,$id,'','shared',2,NULL)")
            s.execute("INSERT INTO tags VALUES ($id,$ledger,'共同名称')")
            s.execute("INSERT INTO transaction_tag_cross_ref VALUES ($id,$id,$ledger)")
            s.execute("INSERT INTO budgets VALUES ($id,$ledger,'2026-12',$id,5000)")
            s.execute("INSERT INTO recurring_rules VALUES ($id,$ledger,$id,$id,'EXPENSE',100,'','MONTHLY','2026-12-01',1,1,NULL)")
            s.execute("INSERT INTO goals VALUES ($id,$ledger,'心愿',9000,100)")
        }
    }
}
