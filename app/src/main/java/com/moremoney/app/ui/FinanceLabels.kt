package com.moremoney.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.moremoney.app.data.EntryType
import com.moremoney.app.ui.theme.LocalFinanceColors

/** Net expenses can turn into net refunds. Apply the same sign and colour on every statistics surface. */
@Composable
internal fun FlowMoney(cents: Long, isIncome: Boolean, modifier: Modifier = Modifier,
                      withLabel: Boolean = false, style: TextStyle = MaterialTheme.typography.bodyMedium) {
    val colors = LocalFinanceColors.current
    val refund = !isIncome && cents < 0
    val color = when { isIncome -> colors.income; refund -> colors.transfer; else -> colors.expense }
    val label = if (!withLabel) "" else when { isIncome -> tr("收 ", "In "); refund -> tr("净退 ", "Net refund "); else -> tr("支 ", "Out ") }
    val signed = if (isIncome) cents else -cents
    MoneyText(signed, modifier, color, style, prefix = label + if (signed > 0) "+" else "")
}

@Composable
internal fun KindBadge(text: String, color: Color) {
    Surface(shape = CircleShape, color = color.copy(alpha = .12f)) {
        Text(text, Modifier.padding(horizontal = 6.dp, vertical = 2.dp), color = color,
            style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
internal fun SpecialEntryBadge(type: EntryType) {
    val label = when (type) {
        EntryType.REFUND -> tr("退款", "Refund")
        EntryType.TRANSFER -> tr("转账", "Transfer")
        EntryType.ADJUSTMENT -> tr("平账", "Adjustment")
        else -> return
    }
    KindBadge(label, LocalFinanceColors.current.transfer)
}
