package com.moremoney.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moremoney.app.data.BookData
import com.moremoney.app.data.Ledger
import com.moremoney.app.data.LedgerRepository
import com.moremoney.app.data.canManageFromManager
import com.moremoney.app.data.ledgerNameProblem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun ledgerDisplayNames(books: List<BookData>, nameFor: (Ledger) -> String): Map<Long, String> {
    val names = books.associate { it.ledger.id to nameFor(it.ledger) }
    val counts = names.values.groupingBy { it }.eachCount()
    return names.mapValues { (id, name) -> if (counts.getValue(name) == 1) name else "$name（#$id）" }
}

@Composable
internal fun ledgerSubtitle(book: BookData, includeCount: Boolean = true): String? = when {
    book.ledger.isDemo -> tr("演示沙盒", "Demo Sandbox")
    book.ledger.id == LedgerRepository.DEFAULT_LEDGER_ID -> tr("默认账本", "Default Ledger")
    includeCount -> entryCountLabel(book.entries.size)
    else -> null
}

@Composable
private fun entryCountLabel(count: Int): String =
    tr("$count 笔流水", if (count == 1) "1 entry" else "$count entries")

@Composable
internal fun ledgerNameError(name: String, books: List<BookData>, editingId: Long? = null): String? =
    ledgerNameProblem(name.trim(), books.asSequence().map { it.ledger }, editingId)?.let(LocalAppStrings.current::text)

private sealed class LedgerAction(val ledgerId: Long) {
    class Rename(id: Long) : LedgerAction(id)
    class Delete(id: Long) : LedgerAction(id)
}

@Composable
internal fun LedgerManager(
    books: List<BookData>,
    selectedId: Long,
    onClose: () -> Unit,
    onCurrency: (Ledger) -> Unit,
    onRename: suspend (Ledger, String) -> Unit,
    onDelete: suspend (Ledger) -> Unit
) {
    var pending by remember { mutableStateOf<LedgerAction?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val strings = LocalAppStrings.current
    val displayNames = remember(books, strings) { ledgerDisplayNames(books, strings::ledgerName) }

    LazySheet(tr("管理账本", "Manage Ledgers"), onDismiss = { if (!busy) onClose() }) {
        items(books, key = { it.ledger.id }) { book ->
            val ledger = book.ledger
            val displayName = displayNames.getValue(ledger.id)
            val description = listOfNotNull(
                ledgerSubtitle(book, includeCount = false),
                tr("当前账本", "Current Ledger").takeIf { selectedId == ledger.id },
                entryCountLabel(book.entries.size)
            ).joinToString(" · ")
            Column(
                Modifier.fillMaxWidth().heightIn(min = 56.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(displayName, style = MaterialTheme.typography.titleMedium)
                Muted(description)
                ActionRow(
                    Icons.Outlined.AccountBalanceWallet, tr("账本货币", "Ledger Currency"),
                    subtitle = ledgerCurrencyLabel(ledger.currencySymbol), enabled = !busy
                ) { onCurrency(ledger) }
                if (ledger.canManageFromManager) Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    SubtleOutlinedButton(
                        onClick = { pending = LedgerAction.Rename(ledger.id) },
                        enabled = !busy,
                        modifier = Modifier.semantics { contentDescription = strings.choose("重命名账本「$displayName」", "Rename ledger “$displayName”") }
                    ) { Text(tr("重命名", "Rename")) }
                    SubtleOutlinedButton(
                        onClick = { pending = LedgerAction.Delete(ledger.id) },
                        enabled = !busy,
                        modifier = Modifier.semantics { contentDescription = strings.choose("删除账本「$displayName」", "Delete ledger “$displayName”") }
                    ) { Text(tr("删除", "Delete"), color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        item {
            SubtleOutlinedButton(onClick = onClose, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(tr("完成", "Done"))
            }
        }
    }

    val action = pending ?: return
    val target = books.firstOrNull { it.ledger.id == action.ledgerId && it.ledger.canManageFromManager }
    if (target == null) {
        LaunchedEffect(action) { pending = null }
        return
    }
    var name by remember(action) { mutableStateOf(target.ledger.name) }
    var error by remember(action) { mutableStateOf("") }
    val trimmed = name.trim()
    val nameError = ledgerNameError(name, books, target.ledger.id)
    val displayName = displayNames.getValue(target.ledger.id)
    val dismiss = { if (!busy) pending = null }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(if (action is LedgerAction.Rename) tr("重命名账本", "Rename Ledger") else tr("删除账本？", "Delete Ledger?")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (action is LedgerAction.Rename) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; error = "" },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(tr("账本名称", "Ledger Name")) },
                        enabled = !busy,
                        singleLine = true,
                        isError = nameError != null,
                        supportingText = { Text(nameError ?: tr("原有流水和预算会保留。", "Existing entries and budgets will be kept.")) }
                    )
                } else {
                    Text(tr(
                        "「$displayName」及其中的全部 ${target.entries.size} 笔流水、账户和预算都会被删除。此操作无法撤销，其他账本的数据会保留。",
                        "This permanently deletes “$displayName” and all of its entries (${target.entries.size}), accounts, and budgets. Other ledgers will be kept."
                    ))
                }
                if (error.isNotEmpty()) Text(strings.text(error), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { SubtleOutlinedButton(onClick = dismiss, enabled = !busy) { Text(tr("取消", "Cancel")) } },
        confirmButton = {
            SubtleButton(
                enabled = !busy && (action is LedgerAction.Delete || (nameError == null && trimmed != target.ledger.name)),
                colors = if (action is LedgerAction.Delete) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    else ButtonDefaults.buttonColors(),
                onClick = {
                    if (!busy) {
                        busy = true
                        error = ""
                        scope.launch {
                            try {
                                when (action) {
                                    is LedgerAction.Rename -> onRename(target.ledger, trimmed)
                                    is LedgerAction.Delete -> onDelete(target.ledger)
                                }
                                pending = null
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                error = friendlyError(failure)
                            } finally {
                                busy = false
                            }
                        }
                    }
                }
            ) {
                Text(when (action) {
                    is LedgerAction.Rename -> if (busy) tr("正在保存…", "Saving…") else tr("保存", "Save")
                    is LedgerAction.Delete -> if (busy) tr("正在删除…", "Deleting…") else tr("确认删除", "Delete Ledger")
                })
            }
        }
    )
}
