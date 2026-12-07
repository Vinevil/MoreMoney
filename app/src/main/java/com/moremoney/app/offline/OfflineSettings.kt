package com.moremoney.app.offline

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.moremoney.app.LedgerPickerRequest
import com.moremoney.app.LocalLedgerPickers
import com.moremoney.app.PickerPurpose
import com.moremoney.app.data.Account
import com.moremoney.app.ui.SubtleTonalButton
import com.moremoney.app.ui.SubtleButton
import com.moremoney.app.ui.SubtleOutlinedButton
import com.moremoney.app.ui.SubtleMenuItem
import com.moremoney.app.ui.SubtleTonalIconButton
import com.moremoney.app.ui.ActionDivider
import com.moremoney.app.ui.ActionRow
import com.moremoney.app.ui.InfoCard
import com.moremoney.app.ui.friendlyError
import com.moremoney.app.ui.LocalAppStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate

private enum class FileDialog { IMPORT, BACKUP, RESTORE, CSV, HELP }

@Composable
fun OfflineSettings(
    offline: OfflineData,
    ledgerId: Long,
    sandbox: Boolean,
    accounts: List<Account>,
    trackAccounts: Boolean,
    defaultAccountId: Long?,
    modifier: Modifier = Modifier,
    onChanged: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val pickers = LocalLedgerPickers.current
    var dialog by remember(ledgerId) { mutableStateOf<FileDialog?>(null) }
    var message by remember(ledgerId) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var preview by remember(ledgerId) { mutableStateOf<ImportPreview?>(null) }
    var backupDocument by remember(ledgerId) { mutableStateOf<Uri?>(null) }

    val strings = LocalAppStrings.current
    fun operation(block: suspend () -> String?) {
        busy = true
        scope.launch {
            try {
                message = block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                message = strings.text(friendlyError(failure))
            } finally {
                busy = false
            }
        }
    }

    suspend fun importTo(account: Long, statement: ImportPreview): String {
        val report = offline.importStatement(ledgerId, account, statement)
        if (report.added > 0) onChanged()
        val summary = strings.choose("已入账 ${report.added} 笔，重复 ${report.duplicates} 笔，跳过 ${report.skipped} 笔。", "Added: ${report.added}. Duplicates: ${report.duplicates}. Skipped: ${report.skipped}.")
        return if (trackAccounts) summary else
            strings.choose("$summary\n已自动跳过零钱通转入/转出、卡间互转等不计收支的流水。", "$summary\nTransfers between your own accounts were skipped.")
    }

    fun launchPicker(purpose: PickerPurpose, filename: String = "") {
        try {
            pickers.launch(LedgerPickerRequest(purpose, ledgerId), filename)
        } catch (failure: RuntimeException) {
            message = strings.text(friendlyError(failure))
        }
    }

    val selection = pickers.result
    LaunchedEffect(selection, ledgerId) {
        if (selection == null || selection.request.ledgerId != ledgerId ||
            selection.request.purpose == PickerPurpose.RECEIPT ||
            (selection.request.purpose !in listOf(PickerPurpose.BACKUP, PickerPurpose.RESTORE) && !pickers.consume(selection))
        ) return@LaunchedEffect
        when (selection.request.purpose) {
            PickerPurpose.STATEMENT -> operation {
                val statement = offline.readStatement(selection.uri)
                if (trackAccounts) {
                    preview = statement
                    dialog = FileDialog.IMPORT
                    null
                } else importTo(requireNotNull(defaultAccountId) { "账本正在准备，请稍后再试" }, statement)
            }
            PickerPurpose.RESTORE, PickerPurpose.BACKUP -> {
                backupDocument = selection.uri
                dialog = if (selection.request.purpose == PickerPurpose.RESTORE) FileDialog.RESTORE else FileDialog.BACKUP
            }
            PickerPurpose.CSV -> operation {
                offline.exportCsv(ledgerId, selection.uri)
                strings.choose("CSV 已保存。", "CSV saved.")
            }
            PickerPurpose.RECEIPT -> Unit
        }
    }

    InfoCard(modifier) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(strings.choose("离线数据迁移", "Offline Data"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                SubtleTonalIconButton(onClick = { dialog = FileDialog.HELP }) {
                    Icon(Icons.AutoMirrored.Rounded.HelpOutline, strings.choose("导入和备份帮助", "Import and Backup Help"))
                }
            }
            if (sandbox) Text(strings.choose("演示沙盒 · 文件操作仅处理演示数据", "Demo Sandbox · File operations apply to demo data"), style = MaterialTheme.typography.bodySmall)
            ActionRow(Icons.Rounded.FileDownload, strings.choose("导入微信或支付宝账单", "Import WeChat Pay or Alipay"), "CSV / XLSX", enabled = !busy && accounts.isNotEmpty()) {
                launchPicker(PickerPurpose.STATEMENT)
            }
            if (accounts.isEmpty()) Text(
                if (trackAccounts) strings.choose("先添加一个账户，再导入账单。", "Add an account before importing statements.") else strings.choose("账本正在准备。", "The ledger is loading."),
                style = MaterialTheme.typography.bodySmall
            )
            ActionDivider()
            ActionRow(Icons.Rounded.Save, strings.choose("创建加密备份", "Create Encrypted Backup"), "AES-256-GCM · .mmbak", enabled = !busy) {
                launchPicker(PickerPurpose.BACKUP, "MoreMoney_${if (sandbox) "demo_" else ""}${LocalDate.now()}.mmbak")
            }
            ActionDivider()
            ActionRow(Icons.Rounded.Restore, strings.choose("恢复加密备份", "Restore Encrypted Backup"), ".mmbak", enabled = !busy) { launchPicker(PickerPurpose.RESTORE) }
            ActionDivider()
            ActionRow(Icons.Rounded.FileUpload, strings.choose("导出当前账本", "Export Current Ledger"), "CSV", enabled = !busy) { dialog = FileDialog.CSV }
            if (busy) Text(strings.choose("正在处理本地文件…", "Processing Local File…"), style = MaterialTheme.typography.bodySmall)
    }

    when (dialog) {
        FileDialog.IMPORT -> preview?.let { statement ->
            ImportDialog(statement, accounts, { dialog = null }) { account ->
                dialog = null
                preview = null
                operation { importTo(account, statement) }
            }
        }
        FileDialog.BACKUP -> backupDocument?.let { uri ->
            PasswordDialog(
                title = strings.choose("创建 AES-256 加密备份", "Create AES-256 Backup"),
                description = if (sandbox) strings.choose("备份演示账本和小票。请记住口令，恢复时需要使用。", "Back up the demo ledger and receipts. Keep the password for restoring them.")
                else strings.choose("备份所有个人账本和小票。请记住口令，恢复时需要使用。", "Back up all personal ledgers and receipts. Keep the password for restoring them."),
                action = strings.choose("保存加密备份", "Save Encrypted Backup"), confirmPassword = true,
                onDismiss = {
                    selection?.let(pickers::consume)
                    dialog = null
                    backupDocument = null
                    offline.discardEmptyBackupDocument(uri)
                },
            ) { password ->
                selection?.let(pickers::consume)
                dialog = null
                backupDocument = null
                operation {
                    try {
                        offline.backup(ledgerId, sandbox, uri, password)
                        strings.choose("加密备份已保存。", "Encrypted backup saved.")
                    } finally { password.fill('\u0000') }
                }
            }
        }
        FileDialog.RESTORE -> backupDocument?.let { uri ->
            PasswordDialog(
                title = strings.choose("恢复加密备份", "Restore Encrypted Backup"),
                description = if (sandbox) strings.choose("恢复会覆盖当前演示账本及其流水。", "Restoring replaces the demo ledger and its entries.")
                else strings.choose("恢复会覆盖所有个人账本及其流水。请输入创建备份时的口令。", "Restoring replaces all personal ledgers and their entries. Enter the original backup password."),
                action = strings.choose("确认覆盖并恢复", "Replace and Restore"),
                confirmPassword = false,
                onDismiss = { selection?.let(pickers::consume); dialog = null; backupDocument = null },
            ) { password ->
                selection?.let(pickers::consume)
                dialog = null
                backupDocument = null
                operation {
                    try {
                        offline.restore(ledgerId, sandbox, uri, password)
                        onChanged()
                        strings.choose("备份已恢复。", "Backup restored.")
                    } finally {
                        password.fill('\u0000')
                    }
                }
            }
        }
        FileDialog.CSV -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(strings.choose("导出 CSV 流水", "Export Entries as CSV")) },
            text = { Text(strings.choose("CSV 会以明文保存当前账本的流水表。完整迁移账本和小票时，请使用加密备份。", "CSV exports this ledger's entries in plain text. Use an encrypted backup to move complete ledgers and receipts.")) },
            confirmButton = { SubtleButton(onClick = {
                dialog = null
                launchPicker(PickerPurpose.CSV, "MoreMoney_${LocalDate.now()}.csv")
            }) { Text(strings.choose("选择保存位置", "Choose Save Location")) } },
            dismissButton = { SubtleOutlinedButton(onClick = { dialog = null }) { Text(strings.choose("取消", "Cancel")) } },
        )
        FileDialog.HELP -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(strings.choose("导入与备份帮助", "Import and Backup Help")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.choose("微信打开「我 → 服务 → 钱包 → 账单 → 常见问题 → 下载账单」。支付宝打开「我的 → 账单」，选择开具交易流水证明或下载账单。将导出的 CSV 或 XLSX 保存在手机上。", "In WeChat, open Me → Services → Wallet → Bills → FAQ → Download Bills. In Alipay, open Me → Bills and request or download your statement. Save the CSV or XLSX to your phone."))
                    Text(strings.choose("回到有余记账，选择文件。极简模式会自动入账，资产模式可选入账账户。重复记录、未完成交易、账户互转和找不到原单的退款会跳过。", "Choose the file in MoreMoney. Cash Flow imports automatically. In Assets, choose a destination account. Duplicates, incomplete transactions, transfers, and refunds without matching expenses are skipped."))
                    Text(strings.choose("例如换手机时，先在旧手机创建 .mmbak，再通过系统文件选择器在新手机打开，并输入原口令。恢复会覆盖同类型的账本。", "To move to a new phone, create an .mmbak file on the old phone. Open it with the new phone's file picker and enter the original password. Restoring replaces ledgers of the corresponding type."))
                }
            },
            confirmButton = { SubtleButton(onClick = { dialog = null }) { Text(strings.choose("关闭", "Close")) } },
        )
        null -> Unit
    }

    message?.let { text ->
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(text) },
            confirmButton = { SubtleButton(onClick = { message = null }) { Text(strings.choose("知道了", "Got It")) } },
        )
    }
}

@Composable
private fun ImportDialog(preview: ImportPreview, accounts: List<Account>, onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    var selectedId by remember { mutableStateOf(accounts.firstOrNull()?.id) }
    val selected = accounts.firstOrNull { it.id == selectedId }
    val strings = LocalAppStrings.current
    var expanded by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.choose("选择账单入账账户", "Choose Import Account")) },
        text = {
            Column {
                Text(strings.choose("识别到 ${preview.transactions} 笔待处理记录，已跳过 ${preview.skipped} 行。", "Ready to import: ${preview.transactions}. Skipped rows: ${preview.skipped}."))
                SubtleTonalButton(onClick = { expanded = true }) {
                    Text(selected?.let { strings.userName(it.name) } ?: strings.choose("选择账户", "Select Account"))
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    accounts.forEach { account ->
                        SubtleMenuItem(text = { Text(strings.userName(account.name)) }, onClick = {
                            selectedId = account.id
                            expanded = false
                        })
                    }
                }
            }
        },
        confirmButton = { SubtleButton(enabled = selected != null, onClick = { selected?.let { onConfirm(it.id) } }) { Text(strings.choose("导入", "Import")) } },
        dismissButton = { SubtleOutlinedButton(onClick = onDismiss) { Text(strings.choose("取消", "Cancel")) } },
    )
}

@Composable
private fun PasswordDialog(
    title: String,
    description: String,
    action: String,
    confirmPassword: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (CharArray) -> Unit,
) {
    val strings = LocalAppStrings.current
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    val options = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(description)
                OutlinedTextField(
                    value = password, onValueChange = { if (it.length <= 128) password = it },
                    label = { Text(strings.choose("备份口令（至少 8 字符）", "Backup Password (at Least 8 Characters)")) }, singleLine = true,
                    keyboardOptions = options, visualTransformation = PasswordVisualTransformation(),
                )
                if (confirmPassword) OutlinedTextField(
                    value = confirmation, onValueChange = { if (it.length <= 128) confirmation = it },
                    label = { Text(strings.choose("确认备份口令", "Confirm Backup Password")) }, singleLine = true,
                    keyboardOptions = options, visualTransformation = PasswordVisualTransformation(),
                    isError = confirmation.isNotEmpty() && confirmation != password,
                )
            }
        },
        confirmButton = {
            SubtleButton(enabled = password.length >= 8 && (!confirmPassword || password == confirmation), onClick = {
                val entered = password.toCharArray()
                password = ""
                confirmation = ""
                onConfirm(entered)
            }) { Text(action) }
        },
        dismissButton = { SubtleOutlinedButton(onClick = onDismiss) { Text(strings.choose("取消", "Cancel")) } },
    )
}
