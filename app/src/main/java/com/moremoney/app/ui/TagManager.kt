package com.moremoney.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moremoney.app.data.*

@Composable
internal fun EntryTags(all: List<Tag>, selected: List<String>, input: String,
    onInput: (String) -> Unit, onSelect: (List<String>) -> Unit) {
    var error by remember { mutableStateOf("") }
    val strings = LocalAppStrings.current
    fun toggle(name: String) {
        if (name !in selected && selected.size >= 30) error = strings.choose("每笔账单最多可选 30 个标签", "Use up to 30 tags per entry")
        else {
            onSelect(if (name in selected) selected - name else selected + name)
            error = ""
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(input, { onInput(it.take(49)); error = "" }, Modifier.weight(1f),
            label = { Text(strings.choose("输入新标签名", "New Tag Name")) }, singleLine = true)
        SubtleTonalButton(enabled = input.isNotBlank(), onClick = {
            try {
                val name = validTagName(input)
                if (name !in selected && selected.size >= 30) { error = strings.choose("每笔账单最多可选 30 个标签", "Use up to 30 tags per entry") }
                else { onSelect((selected + name).distinct()); onInput(""); error = "" }
            } catch (e: IllegalArgumentException) { error = strings.text(friendlyError(e)) }
        }) { Text(strings.choose("添加", "Add")) }
    }
    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
    val choices = (selected + all.map { it.name }.sorted()).distinct()
    if (choices.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        choices.forEach { name ->
            SubtleFilterChip(name in selected, { toggle(name) }, label = { Text("#${strings.userName(name)}") })
        }
    }
}

@Composable
fun TagManager(book: BookData, repository: LedgerRepository, onDismiss: () -> Unit) {
    val strings = LocalAppStrings.current
    var edit by remember { mutableStateOf<Tag?>(null) }
    var remove by remember { mutableStateOf<Tag?>(null) }
    var clean by remember { mutableStateOf(false) }
    val usage = remember(book.tagRefs) { book.tagRefs.groupingBy { it.tagId }.eachCount() }
    val unused = book.tags.count { it.id !in usage }
    val ledger = book.ledger.id
    Sheet(strings.choose("标签管理", "Manage Tags"), onDismiss) {
        if (book.tags.isEmpty()) Muted(strings.choose("还没有标签。记一笔时点「# 标签」，输入名称后点「添加」。", "No tags yet. While adding an entry, tap # Tags, enter a name, and tap Add."))
        else {
            SubtleOutlinedButton(enabled = unused > 0, onClick = { clean = true }) { Text(strings.choose("清理未使用标签（$unused）", "Remove Unused Tags ($unused)")) }
            book.tags.sortedBy { it.name }.forEach { tag ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("#${strings.userName(tag.name)}", maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Muted(strings.choose("${usage[tag.id] ?: 0} 笔账单", "Entries: ${usage[tag.id] ?: 0}"))
                    }
                    SubtleTextButton(onClick = { edit = tag }) { Text(strings.choose("重命名", "Rename")) }
                    SubtleTextButton(onClick = { remove = tag }) { Text(strings.choose("删除", "Delete"), color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
    edit?.let { tag ->
        var name by remember(tag.id) { mutableStateOf(tag.name) }
        FormDialog(strings.choose("重命名标签", "Rename Tag"), { edit = null }, { repository.renameTag(ledger, tag.id, name) }) {
            OutlinedTextField(name, { name = it.take(49) }, label = { Text(strings.choose("标签名称", "Tag Name")) }, singleLine = true)
            Muted(strings.choose("使用该标签的账单会同步显示新名称。", "Existing entries using this tag will show its new name."))
        }
    }
    remove?.let { tag ->
        FormDialog(strings.choose("删除标签？", "Delete Tag?"), { remove = null }, { repository.deleteTag(ledger, tag.id) }) {
            val name = strings.userName(tag.name)
            Text(strings.choose("将从当前账本移除「$name」及其关联，原账单会保留。", "Remove “$name” and its links from this ledger. Entries will be kept."))
        }
    }
    if (clean) FormDialog(strings.choose("清理未使用标签？", "Remove Unused Tags?"), { clean = false }, { repository.deleteUnusedTags(ledger) }) {
        Text(strings.choose("当前账本有 $unused 个未关联账单的标签可以清理。在用的标签会保留。", "Remove $unused unused tags from this ledger. Tags linked to entries will be kept."))
    }
}
