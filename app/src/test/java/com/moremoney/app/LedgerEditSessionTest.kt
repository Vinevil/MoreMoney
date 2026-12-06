package com.moremoney.app

import com.moremoney.app.data.BookData
import com.moremoney.app.data.Ledger
import com.moremoney.app.ui.EditMode
import com.moremoney.app.ui.EntryEditor
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class LedgerEditSessionTest {
    private val book = BookData(Ledger(8, "本机"))

    @Test fun lockAndPickerCanRecreateEditorWithoutLosingOrPersistingDraft() {
        val session = LedgerEditSession()
        val discarded = mutableListOf<String>()
        session.open(book.ledger.id, EntryEditor())
        val before = session.draftFor(book, null) { discarded.add(it) }
        before.expression.value = "12+8"
        before.note.value = "晚餐"
        before.tags.value = listOf("周末", "带 空格")
        before.categoryId.value = 33
        before.date.value = LocalDate.of(2026, 10, 8)
        before.mode.value = EditMode.INCOME
        before.receipt = "first"
        val after = session.draftFor(book, null) { error("原草稿应保留") }
        assertSame(before, after)
        assertEquals("12+8", after.expression.value)
        assertEquals("晚餐", after.note.value)
        assertEquals(listOf("周末", "带 空格"), after.tags.value)
        assertEquals(33L, after.categoryId.value)
        assertEquals(LocalDate.of(2026, 10, 8), after.date.value)
        assertEquals(EditMode.INCOME, after.mode.value)
        assertEquals("first", after.receipt)
        assertTrue(discarded.isEmpty())
        assertNull(LedgerEditSession().editor)
        after.receipt = "second"
        session.close()
        assertEquals(listOf("first","second"), discarded)
        session.open(book.ledger.id, EntryEditor())
        assertEquals("", session.draftFor(book, null) {}.note.value)
    }
}
