package com.moremoney.app.ui

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabaseLockedException
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteFullException
import com.moremoney.app.data.MAX_LEDGER_NAME_LENGTH
import java.io.IOException
import java.time.DateTimeException

fun friendlyError(failure: Throwable): String {
    val causes = generateSequence(failure) { it.cause }.take(12).toList()
    val authoredMessage = failure.message?.takeIf {
        (failure is IllegalArgumentException || failure is IllegalStateException) && it in validationErrors
    }
    return when {
        causes.any { it is SQLiteFullException } -> "设备存储空间不足，请释放空间后重试"
        causes.any { it is SQLiteDatabaseLockedException } -> "账本正在处理其他操作，请稍后重试"
        causes.any { cause ->
            val detail = cause.message.orEmpty()
            detail.contains("SQLITE_CONSTRAINT_UNIQUE", ignoreCase = true) ||
                detail.startsWith("UNIQUE constraint failed", ignoreCase = true)
        } -> "名称已存在，请更换名称"
        causes.any { it is SQLiteConstraintException } -> "这项改动与现有账单有关，请检查后重试"
        causes.any { it is SQLiteException } -> "暂时无法读写账本，请稍后重试"
        causes.any { it is SecurityException } -> "系统未授予所需权限，请检查权限后重试"
        authoredMessage != null -> authoredMessage
        causes.any { it is IOException } -> "读取或写入文件失败，请检查文件和可用空间"
        causes.any { it is DateTimeException } -> "日期无效，请检查后重试"
        else -> "操作失败，请稍后重试"
    }
}

// Only app-authored validation text may cross the UI boundary.
private val validationErrors = mapOf(
    "请输入账本名称" to "Enter a ledger name.",
    "已存在同名账本" to "A ledger with this name already exists.",
    "账本名称最多 $MAX_LEDGER_NAME_LENGTH 个字符" to "Use $MAX_LEDGER_NAME_LENGTH characters or fewer for the ledger name.",
    "账本已有记录，请在资产页管理账户" to "This ledger already has entries. Manage its accounts under Assets.",
    "请输入账户名称" to "Enter an account name.",
    "初始余额超出范围" to "The opening balance is out of range.",
    "信用额度超出范围" to "The credit limit is out of range.",
    "账单日须为 1 至 31 日" to "Enter a statement day from 1 to 31.",
    "还款日须为 1 至 31 日" to "Enter a payment day from 1 to 31.",
    "分类列表已更新，请重新排序" to "The category list has changed. Try reordering it again.",
    "请输入分类名称" to "Enter a category name.",
    "预设分类无法删除" to "Built-in categories cannot be deleted.",
    "所选标签不存在" to "The selected tag no longer exists.",
    "标签名须为 1 至 48 个字符，不能含控制字符" to "Use 1 to 48 characters and omit control characters in the tag name.",
    "颜色请输入 #RRGGBB" to "Enter the color as #RRGGBB.",
    "请选择支出或收入分类" to "Choose an income or expense category.",
    "请选择同类型的一级分类" to "Choose a top-level category of the same type.",
    "已有子分类，无法改为二级分类" to "Move the subcategories before making this a subcategory.",
    "已有分类的收支类型无法更改" to "The income or expense type of an existing category cannot be changed.",
    "该支出已有退款，金额不能低于已退款总额" to "The expense amount must cover the total already refunded.",
    "金额超出范围或为零" to "The amount is zero or outside the allowed range.",
    "请输入大于零的金额" to "Enter an amount greater than zero.",
    "小票文件名无效" to "The receipt filename is invalid.",
    "只有转账可以指定转入账户" to "Choose a destination account for transfers only.",
    "只有退款可以关联原支出" to "Only refunds can be linked to an original expense.",
    "请选择对应收支类型的分类" to "Choose a category that matches the entry type.",
    "请选择转入账户" to "Choose the destination account.",
    "转出与转入账户需要不同" to "Choose different source and destination accounts.",
    "请选择退款所对应的支出" to "Choose the expense this refund applies to.",
    "退款须对应一笔支出" to "A refund must be linked to an expense.",
    "退款超过原支出剩余可退金额" to "The refund is greater than the refundable amount remaining.",
    "一笔最多 30 个标签，每个标签最多 48 字" to "Use up to 30 tags per entry and up to 48 characters per tag.",
    "请先删除关联的退款记录" to "Remove the linked refunds first.",
    "真实余额超出范围" to "The actual balance is out of range.",
    "月份无效" to "The month is invalid.",
    "请输入大于零的预算" to "Enter a budget greater than zero.",
    "信封预算须关联支出分类" to "Choose an expense category for the envelope budget.",
    "请输入心愿名称" to "Enter a name for the savings goal.",
    "心愿金额无效" to "The savings goal amount is invalid.",
    "所选心愿不存在" to "The selected savings goal no longer exists.",
    "周期规则须为支出或收入" to "Choose income or expense for the recurring rule.",
    "请输入大于零的周期金额" to "Enter a recurring amount greater than zero.",
    "周期日期无效" to "The recurring date is invalid.",
    "周期次数无效" to "The number of repeats is invalid.",
    "所选周期规则不存在" to "The selected recurring rule no longer exists.",
    "所选账本不存在" to "The selected ledger no longer exists.",
    "只能删除自己新建的个人账本" to "You can only delete personal ledgers you created.",
    "只能重命名自己新建的个人账本" to "You can only rename personal ledgers you created.",
    "所选账户不在当前账本" to "The selected account is not in this ledger.",
    "所选分类不在当前账本" to "The selected category is not in this ledger.",
    "所选流水不在当前账本" to "The selected entry is not in this ledger.",
    "请输入有效的初始余额" to "Enter a valid opening balance.",
    "请输入有效的信用额度" to "Enter a valid credit limit.",
    "请输入有效的实际余额" to "Enter a valid actual balance.",
    "请输入有效的预算" to "Enter a valid budget.",
    "请输入有效的目标金额" to "Enter a valid target amount.",
    "请输入有效的已存金额" to "Enter a valid saved amount.",
    "无法缩放小票图片" to "Could not resize the receipt image.",
    "无法保存小票图片" to "Could not save the receipt image.",
    "小票图片无法读取" to "Could not read the receipt image.",
    "请选择有效且不超过 4800 万像素的图片" to "Choose a valid image of 48 megapixels or less.",
    "单张小票不能超过 8 MB" to "Each receipt must be 8 MB or smaller.",
    "账单文件超过 16 MB" to "The statement file exceeds 16 MB.",
    "未找到交易时间、收支方向和金额列，请选择原始账单文件" to "Choose the original statement with transaction time, income or expense, and amount columns.",
    "账单的列数超过限制" to "The statement has too many columns.",
    "单次最多导入 30,000 行" to "Import up to 30,000 rows at a time.",
    "账单中有损坏的引号或分隔符" to "The statement contains invalid quotes or separators.",
    "账单中有过长的单元格" to "A cell in the statement is too long.",
    "账单中有未结束的引号" to "The statement contains an unclosed quote.",
    "账单中没有可识别的已完成收支记录" to "The statement contains no recognizable completed income or expense entries.",
    "请选择本账本的入账账户" to "Choose an account in this ledger.",
    "账本正在准备，请稍后再试" to "The ledger is still loading. Try again shortly.",
    "XLSX 的文件项超过限制" to "The XLSX archive contains too many files.",
    "XLSX 解压后超过 32 MB" to "The extracted XLSX data exceeds 32 MB.",
    "XLSX 含有重复的文件项" to "The XLSX archive contains duplicate files.",
    "未找到 XLSX 工作表" to "No XLSX worksheet was found.",
    "XLSX 包含无效的 XML 内容" to "The XLSX file contains invalid XML.",
    "XLSX 包含不支持的 XML 声明" to "The XLSX file contains an unsupported XML declaration.",
    "XLSX 包含过长的单元格" to "A cell in the XLSX file is too long.",
    "XLSX 中的文字过多" to "The XLSX file contains too much text.",
    "XLSX 的有效数据超过 128 列" to "The XLSX file has data in more than 128 columns.",
    "XLSX 中的有效单元格过多" to "The XLSX file contains too many nonempty cells.",
    "XLSX 的共享文本索引损坏" to "The XLSX shared text index is corrupted.",
    "XLSX 单元格地址无效" to "An XLSX cell address is invalid.",
    "加密备份超过 40 MB" to "The encrypted backup exceeds 40 MB.",
    "无法识别该 .mmbak 文件或备份版本" to "This .mmbak file or backup version is unsupported.",
    "备份口令错误或文件已损坏" to "The backup password is incorrect or the file is damaged.",
    "备份口令须为 8 至 128 个字符" to "Use 8 to 128 characters for the backup password.",
    "找不到当前范围的账本" to "No ledgers were found for the current backup scope.",
    "找不到演示沙盒账本" to "The Demo Sandbox ledger could not be found.",
    "请在个人账本中恢复个人备份" to "Switch to a personal ledger to restore a personal backup.",
    "请在演示沙盒中恢复沙盒备份" to "Switch to Demo Sandbox to restore a sandbox backup.",
    "演示沙盒备份格式异常" to "The Demo Sandbox backup format is invalid.",
    "备份未包含有效的个人账本" to "The backup contains no valid personal ledger.",
    "备份账本缺少账户" to "A ledger in the backup has no account.",
    "备份中的小票与账单记录不匹配" to "The receipts in the backup do not match the ledger entries.",
    "账本数据超过 16 MB" to "Ledger data exceeds 16 MB.",
    "小票数量超过备份限制" to "The backup has too many receipts.",
    "有账单的小票文件丢失，无法完整备份" to "Some receipt files are missing, so the backup cannot be completed.",
    "备份小票合计超过 40 MB" to "The receipts in the backup total more than 40 MB.",
    "小票超过 8 MB" to "A receipt exceeds 8 MB.",
    "备份中的小票文件名异常" to "A receipt filename in the backup is invalid.",
    "备份中包含无法识别的数据项" to "The backup contains an unrecognized item.",
    "备份中未找到账本数据" to "No ledger data was found in the backup.",
    "备份账本格式版本不受支持" to "The ledger format version in this backup is unsupported.",
    "备份账本名称不能为空" to "A ledger name in the backup is empty.",
    "备份中的标签无效" to "A tag in the backup is invalid.",
    "备份包含无效或重复的记录编号" to "The backup contains invalid or duplicate record IDs.",
    "备份中的账本记录异常" to "A ledger record in the backup is invalid.",
    "账本中有过长的文字字段" to "A text field in the ledger is too long.",
    "账本备份包含异常字段长度" to "A field in the ledger backup has an invalid length.",
    "账本记录数超过备份限制" to "This ledger has too many records for a backup.",
    "账本备份包含异常记录数" to "The ledger backup has an invalid record count.",
    "请选择系统文件选择器中的文件" to "Choose a file in the system file picker.",
    "请选择系统文件选择器中的保存位置" to "Choose where to save in the system file picker.",
)

internal val englishErrors = validationErrors + mapOf(
    "设备存储空间不足，请释放空间后重试" to "Free up device storage and try again.",
    "账本正在处理其他操作，请稍后重试" to "The ledger is busy. Try again shortly.",
    "名称已存在，请更换名称" to "This name is already in use. Choose another name.",
    "这项改动与现有账单有关，请检查后重试" to "This change affects existing entries. Check the details and try again.",
    "暂时无法读写账本，请稍后重试" to "Could not access the ledger. Try again shortly.",
    "系统未授予所需权限，请检查权限后重试" to "Check that the required system permission is granted and try again.",
    "读取或写入文件失败，请检查文件和可用空间" to "Check the file and available storage, then try again.",
    "日期无效，请检查后重试" to "Check the date and try again.",
    "操作失败，请稍后重试" to "Could not complete the action. Try again shortly.",
)
