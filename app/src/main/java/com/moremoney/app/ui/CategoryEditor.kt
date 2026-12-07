package com.moremoney.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moremoney.app.data.*

@Composable
internal fun NewCategoryTile(modifier: Modifier, onClick: () -> Unit) {
    val strings = LocalAppStrings.current
    val tint = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(14.dp)
    Column(modifier.heightIn(min = 66.dp).clip(shape).semantics { contentDescription = strings.choose("+ 自定义", "+ Custom") }
        .drawBehind {
            val inset = 1.dp.toPx()
            drawRoundRect(color = tint, topLeft = Offset(inset, inset),
                size = Size(size.width - inset * 2, size.height - inset * 2), cornerRadius = CornerRadius(14.dp.toPx()),
                style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))))
        }.clickable(role = Role.Button, onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("+", color = tint, style = MaterialTheme.typography.titleLarge)
        Text(strings.choose("自定义", "Custom"), color = tint, style = MaterialTheme.typography.labelSmall)
    }
}

/** Shared by quick entry and the organizer, so automatic and manual colors always round-trip identically. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryEditor(
    item: Category,
    book: BookData,
    allowMove: Boolean,
    onClose: () -> Unit,
    onSave: suspend (Category) -> Unit,
) = key(item.ledgerId, item.id, item.type, item.parentId) {
    val strings = LocalAppStrings.current
    var name by remember { mutableStateOf(item.name) }
    var glyph by remember { mutableStateOf(item.glyph().ifBlank { "material:dining" }) }
    var useEmoji by remember { mutableStateOf(!glyph.startsWith("material:")) }
    var emoji by remember { mutableStateOf(glyph.takeIf { useEmoji }.orEmpty()) }
    var hex by remember { mutableStateOf(item.explicitColorHex().orEmpty()) }
    var advanced by remember { mutableStateOf(false) }
    var parent by remember { mutableStateOf(item.parentId) }
    var account by remember { mutableStateOf(item.defaultAccountId) }
    val hasChildren = book.categories.any { it.parentId == item.id }
    val parents = book.categories.filter { it.id != item.id && it.parentId == null && it.type == item.type }.associate { it.id to strings.categoryName(it) }
    val colors = MaterialTheme.colorScheme
    val selectedGlyph = if (useEmoji && emoji.isNotBlank()) emoji.trim() else glyph
    val preview = item.copy(name = name.trim(), icon = item.withGlyph(selectedGlyph), colorHex = hex.uppercase(), parentId = parent)
    FormDialog(
        title = when { item.id != 0L -> strings.choose("编辑分类", "Edit Category"); item.parentId != null -> strings.choose("新增子分类", "New Subcategory"); else -> strings.choose("新增自定义分类", "New Custom Category") },
        onClose = onClose,
        onSubmit = {
            require(hex.isEmpty() || Regex("#[0-9A-Fa-f]{6}").matches(hex)) { "颜色请输入 #RRGGBB" }
            val order = if (item.id == 0L) (book.categories.filter { it.type == item.type && it.parentId == parent }.maxOfOrNull { it.sortOrder } ?: -1) + 1
                else item.sortOrder
            onSave(preview.copy(defaultAccountId = account, sortOrder = order))
        }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CategoryMark(preview, size = 42.dp)
            OutlinedTextField(name, { name = it.take(25) }, Modifier.weight(1f), label = { Text(strings.choose("分类名称", "Category Name")) },
                placeholder = { Text(strings.choose("例如 宠物", "e.g. Pets")) }, singleLine = true)
        }
        if (allowMove && !hasChildren) OptionChip(parent, listOf(null) + parents.keys, { parents[it] ?: strings.choose("一级分类", "Top-level Category") }) { parent = it }
        else Muted(parents[parent]?.let { strings.choose("${item.type.label} · $it 的子分类", "${strings.text(item.type.label)} · Child of $it") } ?: strings.choose("${item.type.label} · 一级分类", "${strings.text(item.type.label)} · Top-level Category"))
        SectionTitle(strings.choose("选择图标", "Choose Icon"))
        categoryIcons.chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                row.forEach { option ->
                    val selected = !useEmoji && glyph == "material:${option.key}"
                    val shape = RoundedCornerShape(10.dp)
                    Surface(Modifier.weight(1f), shape = shape,
                        color = if (selected) colors.primaryContainer else colors.surfaceVariant,
                        border = if (selected) BorderStroke(1.dp, colors.primary) else null) {
                        Column(Modifier.clip(shape).selectable(selected, role = Role.RadioButton) {
                            glyph = "material:${option.key}"; useEmoji = false
                        }.heightIn(min = 48.dp).padding(2.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center) {
                            Icon(option.vector, null, Modifier.size(22.dp), tint = if (selected) colors.primary else colors.onSurfaceVariant)
                            Text(strings.text(option.label), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        SubtleFilterChip(useEmoji, { useEmoji = !useEmoji }, label = { Text(strings.choose("自定义 Emoji", "Custom Emoji")) })
        if (useEmoji) OutlinedTextField(emoji, { emoji = it.take(16) }, Modifier.fillMaxWidth(), label = { Text(strings.choose("输入 Emoji", "Enter Emoji")) }, singleLine = true)
        SectionTitle(strings.choose("分类配色", "Category Colors"))
        SubtleFilterChip(hex.isBlank(), { hex = "" }, label = { Text(strings.choose("✨ 随主题自动", "✨ Match Theme")) })
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            val labels = listOf(strings.choose("海蓝", "Ocean"), strings.choose("湖蓝", "Lake"), strings.choose("松绿", "Pine"), strings.choose("苔绿", "Moss"), strings.choose("琥珀", "Amber"), strings.choose("陶橙", "Terracotta"), strings.choose("玫红", "Rose"), strings.choose("兰紫", "Orchid"), strings.choose("靛蓝", "Indigo"), strings.choose("岩灰", "Slate"))
            customSwatches.forEachIndexed { index, code ->
                val swatch = hexColor(code)
                val selected = hex.equals(code, true)
                Box(Modifier.size(44.dp).clip(CircleShape).semantics { contentDescription = labels[index] }
                    .selectable(selected, role = Role.RadioButton) { hex = code }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(30.dp).background(swatch, CircleShape)
                        .border(if (selected) 2.dp else 1.dp, if (selected) colors.onSurface else colors.outline, CircleShape),
                        contentAlignment = Alignment.Center) {
                        if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp),
                            tint = if (swatch.luminance() < .18f) Color.White else Color.Black)
                    }
                }
            }
        }
        SubtleTextButton(onClick = { advanced = !advanced }) { Text(if (advanced) strings.choose("收起高级配色", "Hide Advanced Colors") else strings.choose("高级配色", "Advanced Colors")) }
        if (advanced) OutlinedTextField(hex, { hex = it.trim().take(7) }, label = { Text(strings.choose("颜色 #RRGGBB", "Color #RRGGBB")) }, singleLine = true)
        if (LocalTrackAccounts.current) {
            val accounts = book.accounts.associate { it.id to strings.userName(it.name) }
            OptionChip(account, listOf(null) + accounts.keys, { accounts[it] ?: strings.choose("沿用上次账户", "Use Last Account") }) { account = it }
        }
    }
}
