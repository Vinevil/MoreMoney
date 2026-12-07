package com.moremoney.app.translation

import com.moremoney.app.data.BookData
import com.moremoney.app.data.Category
import com.moremoney.app.data.Entry
import com.moremoney.app.data.EntryType
import com.moremoney.app.data.Ledger
import com.moremoney.app.data.LedgerRepository
import com.moremoney.app.ui.EffectiveLanguage
import com.moremoney.app.ui.EffectiveLanguage.EN
import com.moremoney.app.ui.EffectiveLanguage.ZH
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationPlanTest {
    @Test fun prioritizesTheOpenLedgerAndGroupsAlternatingNotesIntoModelRuns() {
        val current = Ledger(12, "当前家庭账册")
        val other = Ledger(13, "外地旅行账册")
        val books = listOf(
            BookData(other, entries = listOf(
                entry(other, 101, "Last train reservation"), entry(other, 102, "异地新预订"),
                entry(other, 103, "Beach hotel deposit"), entry(other, 104, "异地酒店押金"),
            )),
            BookData(current, entries = listOf(
                entry(current, 1, "Bus ticket change"), entry(current, 2, "亲子门票"),
                entry(current, 3, "Family outing costs"), entry(current, 4, "家庭餐饮支出"),
            )),
        )

        val plan = buildTranslationPlan(books, current.id, EN, trackAccounts = false)
        assertEquals(listOf(
            "当前家庭账册", "家庭餐饮支出", "亲子门票", "Family outing costs", "Bus ticket change",
            "外地旅行账册", "异地酒店押金", "异地新预订", "Beach hotel deposit", "Last train reservation",
        ), plan.keys.map(TranslationKey::source))

        val remaining = ArrayDeque(plan.keys)
        val batches = buildList {
            add(remaining.removeDirectionBatch(1))
            while (remaining.isNotEmpty()) add(remaining.removeDirectionBatch(4))
        }
        assertTrue(batches.all { batch -> batch.map(TranslationKey::target).distinct().size == 1 })
        val runs = buildList<EffectiveLanguage> {
            batches.forEach { batch ->
                val target = batch.first().target
                if (lastOrNull() != target) add(target)
            }
        }
        assertEquals(listOf(EN, ZH, EN, ZH), runs)
        assertEquals("Family outing costs", buildTranslationPlan(books, current.id, ZH, false).keys.first().source)
    }

    @Test fun olderOrHiddenOpenEntriesWaitUntilAfterOtherNamesAndRemainSearchable() {
        val open = Ledger(2, "家庭聚会账册")
        val other = Ledger(3, "出差备用账册")
        val posted = (1L..31L).map { entry(open, it, "家庭活动记账 $it") }
        val hidden = entry(open, 32, "账户内部调整").copy(type = EntryType.ADJUSTMENT)
        val keys = buildTranslationPlan(listOf(BookData(open, entries = posted + hidden), BookData(other)), open.id, EN, false)
            .keys.map(TranslationKey::source)

        assertEquals(listOf(open.name, "家庭活动记账 31"), keys.take(2))
        assertEquals(listOf(other.name, hidden.note, posted.first().note), keys.takeLast(3))
    }

    @Test fun widgetKeysStillUseTheThreeNewestVisibleEntriesFromTheDefaultLedger() {
        val daily = Ledger(LedgerRepository.DEFAULT_LEDGER_ID, "日常账本")
        val categories = listOf("亲子游园活动", "Evening band practice", "宠物用品购置", " older event ", "账户内部划转")
            .mapIndexed { index, name -> Category(index.toLong() + 1, daily.id, name, EntryType.EXPENSE) }
        val entries = categories.mapIndexed { index, category ->
            val dateOrder = listOf(4L, 3L, 2L, 1L, 5L)[index]
            entry(daily, dateOrder, "活动流水序号 $dateOrder").copy(
                categoryId = category.id, type = if (dateOrder == 5L) EntryType.TRANSFER else EntryType.EXPENSE,
            )
        }
        val plan = buildTranslationPlan(listOf(BookData(daily, entries = entries, categories = categories)), daily.id, EN, false)
        assertEquals(setOf(
            TranslationKey(EN, categories[0].name), TranslationKey(ZH, categories[1].name), TranslationKey(EN, categories[2].name),
        ), plan.widgetKeys)
    }

    private fun entry(ledger: Ledger, id: Long, note: String): Entry =
        Entry(id, ledger.id, EntryType.EXPENSE, amountCents = 100, accountId = 1, occurredAt = id, note = note)
}
