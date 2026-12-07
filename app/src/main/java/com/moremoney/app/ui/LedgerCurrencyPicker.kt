package com.moremoney.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.moremoney.app.domain.LedgerCurrency
import com.moremoney.app.domain.normalizeCurrencySymbol

@Composable
internal fun ledgerCurrencyLabel(symbol: String): String {
    val normalized = normalizeCurrencySymbol(symbol)
    val currency = LedgerCurrency.entries.firstOrNull { it.symbol == normalized } ?: return normalized
    return "${currency.name} · ${tr(currency.chineseName, currency.englishName)} (${currency.symbol})"
}

@Composable
internal fun LedgerCurrencyDialog(symbol: String, onClose: () -> Unit, onSave: suspend (String) -> Unit) {
    val current = normalizeCurrencySymbol(symbol)
    var selected by rememberSaveable(current) { mutableStateOf(current) }
    FormDialog(
        title = tr("账本货币", "Ledger Currency"),
        onClose = onClose,
        onSubmit = { onSave(selected) },
        submitEnabled = selected != current,
    ) {
        Muted(tr("只更改该账本显示的货币符号。金额保持原值，无联网汇率换算。",
            "Changes the displayed currency symbol for this ledger. Amounts stay the same. No online exchange rates are used."))
        Column(Modifier.selectableGroup()) {
            if (LedgerCurrency.entries.none { it.symbol == current }) {
                Muted(tr("当前符号 $current", "Current symbol $current"))
            }
            LedgerCurrency.entries.forEach { currency ->
                val active = currency.symbol == selected
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .selectable(active, role = Role.RadioButton) { selected = currency.symbol }
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RadioButton(selected = active, onClick = null)
                    Text(ledgerCurrencyLabel(currency.symbol))
                }
            }
        }
    }
}
