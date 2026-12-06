package com.moremoney.app.platform

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.glance.GlanceComposable
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.moremoney.app.AppLanguage
import com.moremoney.app.AppPreferences
import com.moremoney.app.AppSettings
import com.moremoney.app.R
import com.moremoney.app.data.BookData
import com.moremoney.app.data.Entry
import com.moremoney.app.data.EntryType
import com.moremoney.app.data.LedgerRepository
import com.moremoney.app.domain.LedgerMath
import com.moremoney.app.ui.AppStrings
import com.moremoney.app.ui.resolveLanguage
import com.moremoney.app.ui.visibleInJournal
import java.io.IOException
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class WidgetEntry(val label: String, val signedCents: Long, val type: EntryType)

data class WidgetSnapshot(
    val suppressFinancialData: Boolean = true,
    val todayEntryCount: Int = 0,
    val remainingTodayCents: Long? = null,
    val recent: List<WidgetEntry> = emptyList(),
    val redAsIncome: Boolean = false,
)

private val Context.widgetDataStore by preferencesDataStore("launcher_widget")

object PlatformWidgets {
    private val date = longPreferencesKey("snapshot_day")
    private val count = intPreferencesKey("today_entry_count")
    private val remaining = longPreferencesKey("today_budget_cents")
    private val labels = (1..3).map { stringPreferencesKey("entry_label_$it") }
    private val amounts = (1..3).map { longPreferencesKey("entry_amount_$it") }
    private val types = (1..3).map { stringPreferencesKey("entry_type_$it") }
    private val redAsIncomeKey = booleanPreferencesKey("red_as_income")
    private val refreshLock = Mutex()
    internal val compact = CompactLedgerWidget()
    internal val wide = WideLedgerWidget()

    suspend fun refreshFrom(context: Context, repository: LedgerRepository, preferences: AppPreferences) {
        refreshLock.withLock {
            if (preferences.settings.first().hidesWidgetFigures()) {
                refresh(context, WidgetSnapshot())
                return@withLock
            }
            val book = repository.books.first().firstOrNull {
                !it.ledger.isDemo && it.ledger.id == LedgerRepository.DEFAULT_LEDGER_ID
            }
            val settings = preferences.settings.first()
            if (book == null || settings.hidesWidgetFigures()) {
                refresh(context, WidgetSnapshot())
            } else {
                val strings = AppStrings(resolveLanguage(settings.language, context.resources.configuration.locales[0]))
                refresh(context, book.widgetSnapshot(settings.trackAccounts, settings.redAsIncome, strings))
            }
        }
    }

    private fun AppSettings.hidesWidgetFigures(): Boolean = !onboarded || !widgetFigures || hidden || locked

    internal fun BookData.widgetSnapshot(trackAccounts: Boolean, redAsIncome: Boolean, strings: AppStrings): WidgetSnapshot {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val thisMonth = YearMonth.from(today)
        val journal = entries.filter { it.visibleInJournal(trackAccounts) }
        val dates = journal.associateWith { Instant.ofEpochMilli(it.occurredAt).atZone(zone).toLocalDate() }
        val monthBudget = budgets.firstOrNull { it.categoryId == null && it.yearMonth == thisMonth.toString() }
        val allowance = monthBudget?.let { budget ->
            val monthExpense = journal.filter { YearMonth.from(dates.getValue(it)) == thisMonth }.sumOf { it.netExpenseCents }
            LedgerMath.dailyAllowance(budget.limitCents, monthExpense, today.lengthOfMonth() - today.dayOfMonth + 1)
        }
        val recent = journal.sortedWith(compareByDescending<Entry> { it.occurredAt }.thenByDescending { it.id })
            .take(3).map { entry ->
                val amount = if (entry.type == EntryType.EXPENSE) -entry.amountCents else entry.amountCents
                val category = categories.firstOrNull { it.id == entry.categoryId }?.let(strings::categoryName)
                WidgetEntry(category?.takeIf { it.isNotBlank() } ?: strings.text(entry.type.label), amount, entry.type)
            }
        return WidgetSnapshot(
            suppressFinancialData = false,
            todayEntryCount = dates.values.count { it == today },
            remainingTodayCents = allowance,
            recent = recent,
            redAsIncome = redAsIncome,
        )
    }

    private suspend fun refresh(context: Context, snapshot: WidgetSnapshot) {
        context.widgetDataStore.edit { prefs ->
            prefs.clear()
            if (!snapshot.suppressFinancialData) {
                prefs[date] = LocalDate.now().toEpochDay()
                prefs[count] = snapshot.todayEntryCount
                prefs[redAsIncomeKey] = snapshot.redAsIncome
                snapshot.remainingTodayCents?.let { prefs[remaining] = it }
                snapshot.recent.take(labels.size).forEachIndexed { index, entry ->
                    prefs[labels[index]] = entry.label.take(24)
                    prefs[amounts[index]] = entry.signedCents
                    prefs[types[index]] = entry.type.name
                }
            }
        }
        invalidate(context)
    }

    private suspend fun invalidate(context: Context) {
        compact.updateAll(context)
        wide.updateAll(context)
    }

    internal fun observe(context: Context) = context.widgetDataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs ->
            val recordedDay = prefs[date] ?: return@map WidgetSnapshot()
            val current = recordedDay == LocalDate.now().toEpochDay()
            WidgetSnapshot(
                suppressFinancialData = false,
                todayEntryCount = if (current) prefs[count] ?: 0 else 0,
                remainingTodayCents = if (current) prefs[remaining] else null,
                redAsIncome = prefs[redAsIncomeKey] ?: false,
                recent = labels.indices.mapNotNull { index ->
                    val label = prefs[labels[index]] ?: return@mapNotNull null
                    // v0.2 snapshots used type labels until the first v0.3 refresh.
                    val type = EntryType.entries.firstOrNull { it.name == prefs[types[index]] || it.label == label && prefs[types[index]] == null }
                        ?: return@mapNotNull null
                    prefs[amounts[index]]?.let { WidgetEntry(label, it, type) }
                },
            )
        }
        .distinctUntilChanged()
}

class CompactLedgerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PlatformWidgets.compact
}

class WideLedgerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PlatformWidgets.wide
}

internal class CompactLedgerWidget : LedgerWidget(wide = false)

internal class WideLedgerWidget : LedgerWidget(wide = true)

internal abstract class LedgerWidget(private val wide: Boolean) : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshots = PlatformWidgets.observe(context)
        val initial = snapshots.first()
        val languages = context.platformLanguageDependencies().preferences().settings
            .map { it.language }
            .catch { error -> if (error is IOException) emit(AppLanguage.SYSTEM) else throw error }
            .distinctUntilChanged()
        val initialLanguage = languages.first()
        provideContent {
            val snapshot by snapshots.collectAsState(initial)
            val language by languages.collectAsState(initialLanguage)
            val stringsContext = remember(context, language) { context.localizedPlatformContext(language) }
            LedgerWidgetContent(stringsContext, snapshot, wide)
        }
    }
}

@Composable
@GlanceComposable
private fun LedgerWidgetContent(context: Context, snapshot: WidgetSnapshot, wide: Boolean) {
    val text = ColorProvider(R.color.platform_widget_text)
    val detail = ColorProvider(R.color.platform_widget_detail)
    val titleStyle = TextStyle(color = text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    val bodyStyle = TextStyle(color = detail, fontSize = 12.sp)
    val amountStyle = TextStyle(color = text, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
    Row(
        modifier = GlanceModifier.fillMaxSize()
            .appWidgetBackground()
            .background(ImageProvider(R.drawable.platform_widget_card))
            .cornerRadius(R.dimen.platform_widget_corner)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = GlanceModifier.defaultWeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(context.getString(R.string.platform_widget_title), style = titleStyle, maxLines = 1)
            when {
                snapshot.suppressFinancialData ->
                    Text(context.getString(R.string.platform_widget_private), style = bodyStyle, maxLines = 1)
                wide -> {
                    Text(context.getString(R.string.platform_widget_budget), style = bodyStyle, maxLines = 1)
                    val budget = snapshot.remainingTodayCents?.let(::yuan)
                        ?: context.getString(R.string.platform_widget_budget_empty)
                    Text(budget, style = amountStyle, maxLines = 1)
                }
                else ->
                    Text(
                        context.getString(R.string.platform_widget_today, snapshot.todayEntryCount),
                        style = bodyStyle,
                        maxLines = 1,
                    )
            }
            Spacer(GlanceModifier.height(6.dp))
            Column(
                modifier = GlanceModifier
                    .background(ImageProvider(R.drawable.platform_widget_button))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .clickable(actionStartActivity(QuickAddTileService.intent(context))),
            ) {
                Text(
                    context.getString(R.string.platform_widget_add),
                    style = TextStyle(
                        color = ColorProvider(R.color.platform_widget_on_button),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }
        }
        if (wide && !snapshot.suppressFinancialData) {
            Spacer(GlanceModifier.width(12.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(context.getString(R.string.platform_widget_recent), style = titleStyle, maxLines = 1)
                if (snapshot.recent.isEmpty()) {
                    Text(context.getString(R.string.platform_widget_recent_empty), style = bodyStyle, maxLines = 1)
                }
                snapshot.recent.forEach { entry ->
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.label, modifier = GlanceModifier.defaultWeight(), style = bodyStyle, maxLines = 1)
                        val color = when (entry.type) {
                            EntryType.INCOME -> if (snapshot.redAsIncome) R.color.widget_red else R.color.widget_green
                            EntryType.EXPENSE -> if (snapshot.redAsIncome) R.color.widget_green else R.color.widget_red
                            else -> R.color.widget_transfer
                        }
                        Text(entry.amountLabel(), style = TextStyle(color = ColorProvider(color), fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace), maxLines = 1)
                    }
                }
            }
        }
    }
}

internal fun WidgetEntry.amountLabel(): String = (if (type in setOf(EntryType.INCOME, EntryType.REFUND, EntryType.ADJUSTMENT) &&
    signedCents > 0) "+" else "") + yuan(signedCents)

private fun yuan(cents: Long): String {
    val value = BigDecimal.valueOf(cents, 2)
    return if (cents < 0) "−¥${value.abs().toPlainString()}" else "¥${value.toPlainString()}"
}
