package com.moremoney.app.translation

import com.moremoney.app.data.BookData
import com.moremoney.app.data.Entry
import com.moremoney.app.data.LedgerRepository
import com.moremoney.app.ui.EffectiveLanguage
import com.moremoney.app.ui.visibleInJournal

internal data class TranslationPlan(val keys: List<TranslationKey>, val widgetKeys: Set<TranslationKey>)

// Give the recent journal a head start without making a long history block other books' names.
private const val RECENT_ENTRIES = 30
private val newestFirst = compareByDescending<Entry> { it.occurredAt }.thenByDescending { it.id }

internal fun buildTranslationPlan(
    books: List<BookData>, currentLedgerId: Long, language: EffectiveLanguage, trackAccounts: Boolean
): TranslationPlan {
    val openBook = books.firstOrNull { it.ledger.id == currentLedgerId }
    val otherBooks = books.filterNot { it.ledger.id == currentLedgerId }
    val recent = openBook?.entries.orEmpty().asSequence().filter { it.visibleInJournal(trackAccounts) }
        .sortedWith(newestFirst).take(RECENT_ENTRIES).toList()
    val recentIds = recent.mapTo(hashSetOf()) { it.id }

    val keys = linkedSetOf<TranslationKey>()
    fun addTier(values: Sequence<String>) {
        // Sort stably to retain name order and recency within each language in this tier.
        keys.addAll(values.flatMap { TranslationText.keys(it).asSequence() }.distinct()
            .sortedBy { it.target != language }.toList())
    }
    if (openBook != null) addTier(sequence {
        yield(openBook.ledger.name)
        yieldAll(recent.asSequence().map(Entry::note))
        yieldAll(openBook.otherNames())
    })
    addTier(otherBooks.asSequence().flatMap { sequenceOf(it.ledger.name) + it.otherNames() })
    addTier(books.asSequence().flatMap { book ->
        book.entries.asSequence().filterNot { book.ledger.id == currentLedgerId && it.id in recentIds }
    }.sortedWith(newestFirst).map(Entry::note))

    val daily = books.firstOrNull { it.ledger.id == LedgerRepository.DEFAULT_LEDGER_ID }
    val namesById = daily?.categories.orEmpty().associate { it.id to it.name }
    val widgetKeys = daily?.entries.orEmpty().asSequence().filter { it.visibleInJournal(trackAccounts) }
        .sortedWith(newestFirst).take(3).mapNotNull { namesById[it.categoryId] }
        .flatMap { TranslationText.keys(it).asSequence() }.toSet()
    return TranslationPlan(keys.toList(), widgetKeys)
}

private fun BookData.otherNames(): Sequence<String> = sequence {
    yieldAll(categories.asSequence().map { it.name })
    yieldAll(accounts.asSequence().map { it.name })
    yieldAll(tags.asSequence().map { it.name })
    yieldAll(goals.asSequence().map { it.name })
    yieldAll(recurringRules.asSequence().map { it.note })
}

/** A single batch never crosses a direction boundary, even when a priority tier ends. */
internal fun ArrayDeque<TranslationKey>.removeDirectionBatch(maxSize: Int): List<TranslationKey> {
    val direction = first().target
    return buildList(minOf(size, maxSize)) {
        while (size < maxSize && this@removeDirectionBatch.firstOrNull()?.target == direction) {
            add(this@removeDirectionBatch.removeFirst())
        }
    }
}
