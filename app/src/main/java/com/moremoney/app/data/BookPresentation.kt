package com.moremoney.app.data

/** Make old snapshots display the same refund category as a newly written refund.
 * A missing or unrelated link never causes the archive to be modified on read. */
internal fun BookData.forDisplay(): BookData {
    val normalizedCategories = withCategoryOrigins(categories)
    if (entries.none { it.type == EntryType.REFUND }) return copy(categories = normalizedCategories)
    val originals = entries.asSequence().filter { it.ledgerId == ledger.id && it.type == EntryType.EXPENSE }.associateBy { it.id }
    return copy(categories = normalizedCategories, entries = entries.map { row ->
        val original = if (row.ledgerId == ledger.id && row.type == EntryType.REFUND) originals[row.relatedTxId] else null
        if (original != null && row.categoryId != original.categoryId) row.copy(categoryId = original.categoryId) else row
    })
}
