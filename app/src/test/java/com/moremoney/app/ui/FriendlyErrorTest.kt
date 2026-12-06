package com.moremoney.app.ui

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendlyErrorTest {
    @Test
    fun translatesAllowlistedMessagesWithoutLeakingPrivateDetails() {
        val english = AppStrings(EffectiveLanguage.EN)
        val chinese = AppStrings(EffectiveLanguage.ZH)
        val duplicate = friendlyError(IllegalArgumentException("已存在同名账本"))
        assertEquals("已存在同名账本", chinese.text(duplicate))
        assertEquals("A ledger with this name already exists.", english.text(duplicate))
        val unsafe = friendlyError(IOException("/data/user/0/com.moremoney.app/private.mmbak"))
        assertEquals("Check the file and available storage, then try again.", english.text(unsafe))
        val han = Regex("\\p{IsHan}")
        assertTrue(englishErrors.values.all { it.isNotBlank() && !han.containsMatchIn(it) })
    }

    @Test
    fun mapsNestedUniqueConstraintWithoutLeakingSchema() {
        val sqlError = RuntimeException("UNIQUE constraint failed: accounts.ledgerId, accounts.name")
        assertEquals("名称已存在，请更换名称", friendlyError(IllegalStateException("Storage failure", sqlError)))
    }

    @Test
    fun preservesOnlyExplicitAppValidationMessages() {
        assertEquals("请输入账户名称", friendlyError(IllegalArgumentException("请输入账户名称")))
        assertEquals("备份口令错误或文件已损坏", friendlyError(IllegalArgumentException("备份口令错误或文件已损坏")))
        assertEquals("操作失败，请稍后重试", friendlyError(IllegalArgumentException("请打开 content://财务资料/私有账本")))
        assertEquals("操作失败，请稍后重试", friendlyError(IllegalStateException("no such column: ledgers.secret")))
    }

    @Test
    fun hidesProviderLocationAndPrivateFilesystemPaths() {
        assertEquals(
            "系统未授予所需权限，请检查权限后重试",
            friendlyError(IllegalStateException("Provider failed", SecurityException("content://provider/backup")))
        )
        assertEquals(
            "读取或写入文件失败，请检查文件和可用空间",
            friendlyError(IOException("/data/user/0/com.moremoney.app/private.mmbak"))
        )
    }
}
