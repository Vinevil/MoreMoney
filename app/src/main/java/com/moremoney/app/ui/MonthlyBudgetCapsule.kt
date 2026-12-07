package com.moremoney.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.moremoney.app.domain.DailyBudgetState
import com.moremoney.app.ui.theme.BudgetThemeMarker
import com.moremoney.app.ui.theme.LocalHeroColors
import com.moremoney.app.ui.theme.LocalThemeStyle
import com.moremoney.app.ui.theme.budgetCapsuleColors

@Composable
internal fun MonthlyBudgetCapsule(
    label: String,
    cents: Long,
    fraction: Float,
    state: DailyBudgetState,
    onClick: () -> Unit,
) {
    val hero = LocalHeroColors.current
    val theme = LocalThemeStyle.current
    val hidden = LocalHideMoney.current
    val motion = LocalUiMotion.current
    val primary = MaterialTheme.colorScheme.primary
    val symbol = LocalCurrencySymbol.current
    val displayedCents = rememberAnimatedMoneyCents(cents, hidden)
    val amount = if (hidden) "****" else moneyLabel(displayedCents, symbol)
    val overDay = !hidden && state == DailyBudgetState.OVER_DAILY_PACE
    val overMonth = !hidden && state == DailyBudgetState.OVER_MONTHLY_BUDGET
    val targetProgress = if (overMonth) 1f else normalizedBudgetProgress(fraction)
    val warning = overDay || (!hidden && targetProgress >= .70f)
    val colors = remember(theme, hero, primary, overMonth, warning) {
        budgetCapsuleColors(theme, hero, primary, overMonth, warning)
    }
    val shape = RoundedCornerShape(14.dp)
    val interactions = remember { MutableInteractionSource() }
    val progressSemantics = if (hidden) Modifier else Modifier.semantics {
        progressBarRangeInfo = ProgressBarRangeInfo(targetProgress, 0f..1f)
    }
    Column(
        Modifier.fillMaxWidth().heightIn(min = 40.dp)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .pressScale(interactions, .97f)
            .clip(shape)
            .background(colors.container)
            .then(progressSemantics)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (overDay || overMonth) BudgetThemeMarker(colors.fill, modifier = Modifier.size(14.dp))
                BasicText(label, style = MaterialTheme.typography.labelMedium, color = { colors.text },
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
            BasicText(
                amount,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                color = { colors.text },
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!hidden) {
            val animatedProgress by animateFloatAsState(targetProgress, uiTween(motion, 200), label = "Monthly budget fill")
            Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                val corners = CornerRadius(size.height / 2f)
                drawRoundRect(colors.rail, cornerRadius = corners)
                val progress = if (motion) animatedProgress else targetProgress
                val width = budgetFillWidth(size.width, progress, size.height)
                if (width > 0f) {
                    val start = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
                    drawRoundRect(colors.fill, Offset(start, 0f), Size(width, size.height), corners)
                }
            }
        }
    }
}

internal fun budgetFillWidth(width: Float, fraction: Float, minimumWidth: Float): Float {
    val progress = normalizedBudgetProgress(fraction)
    return if (progress == 0f) 0f else (width * progress).coerceAtLeast(minimumWidth).coerceAtMost(width)
}
