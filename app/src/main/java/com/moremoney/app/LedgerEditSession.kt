package com.moremoney.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.moremoney.app.data.BookData
import com.moremoney.app.ui.EntryDraft
import com.moremoney.app.ui.EntryEditor

/** Deliberately has no SavedStateHandle. Process death discards private, unsaved edits. */
internal class LedgerEditSession : ViewModel() {
    val selections = PickerMemory()
    var editor by mutableStateOf<EntryEditor?>(null)
        private set
    var ledgerId: Long? = null
        private set
    private var draft: EntryDraft? = null

    fun open(bookId: Long, request: EntryEditor) {
        if (editor != null) return
        ledgerId = bookId
        editor = request
    }

    fun draftFor(book: BookData, lastAccount: Long?, discard: (String) -> Unit): EntryDraft {
        require(book.ledger.id == ledgerId)
        return draft ?: EntryDraft(checkNotNull(editor), book, lastAccount, discard).also { draft = it }
    }

    fun close() {
        draft?.receipt = null
        draft = null
        editor = null
        ledgerId = null
    }

    override fun onCleared() = close()
}
