package com.moremoney.app.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.moremoney.app.data.BookData
import com.moremoney.app.data.Entry
import com.moremoney.app.data.EntryType

val LocalTrackAccounts = staticCompositionLocalOf { false }

fun BookData.defaultAccountId(): Long? =
    accounts.minWithOrNull(compareBy({ it.name !in setOf("日常账户", "默认账户") }, { it.id }))?.id

fun Entry.visibleInJournal(trackAccounts: Boolean): Boolean =
    trackAccounts || type != EntryType.TRANSFER && type != EntryType.ADJUSTMENT
