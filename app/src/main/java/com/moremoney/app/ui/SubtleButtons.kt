package com.moremoney.app.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ChipColors
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape

@Composable
internal fun SubtleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    content: @Composable RowScope.() -> Unit,
) {
    val press = remember { MutableInteractionSource() }
    Button(onClick, modifier.pressScale(press, .96f), enabled = enabled, colors = colors,
        interactionSource = press, content = content)
}

@Composable
internal fun SubtleOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val press = remember { MutableInteractionSource() }
    OutlinedButton(onClick, modifier.pressScale(press, .96f), enabled = enabled,
        interactionSource = press, content = content)
}

@Composable
internal fun SubtleTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val press = remember { MutableInteractionSource() }
    FilledTonalButton(onClick, modifier.pressScale(press, .96f), enabled = enabled, contentPadding = contentPadding,
        interactionSource = press, content = content)
}

@Composable
internal fun SubtleTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val press = remember { MutableInteractionSource() }
    TextButton(onClick, modifier.pressScale(press, .96f), enabled = enabled,
        interactionSource = press, content = content)
}

@Composable
internal fun SubtleTonalIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = IconButtonDefaults.filledShape,
    content: @Composable () -> Unit,
) {
    val press = remember { MutableInteractionSource() }
    FilledTonalIconButton(onClick, modifier.pressScale(press, .94f), enabled = enabled, shape = shape,
        interactionSource = press, content = content)
}

@Composable
internal fun SubtleFilterChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit) {
    val press = remember { MutableInteractionSource() }
    FilterChip(selected, onClick, label, Modifier.pressScale(press, .96f), interactionSource = press)
}

@Composable
internal fun SubtleAssistChip(
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    shape: Shape,
    colors: ChipColors = AssistChipDefaults.assistChipColors(),
) {
    val press = remember { MutableInteractionSource() }
    AssistChip(onClick, label, Modifier.pressScale(press, .96f), shape = shape, colors = colors, interactionSource = press)
}

@Composable
internal fun SubtleMenuItem(text: @Composable () -> Unit, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    DropdownMenuItem(text, onClick, Modifier.pressScale(press, .98f), interactionSource = press)
}
