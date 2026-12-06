package com.moremoney.app.offline

import org.junit.Assert.assertEquals
import org.junit.Test

class InternalTransfersTest {
    @Test fun ownWalletTransfersAreSkippedButInterestAndExternalIncomeAreKept() {
        val statement = StatementParser.parse(
            """
            微信支付账单明细
            交易时间,交易类型,交易对方,商品,收/支,金额(元),支付方式,当前状态,交易单号,商户单号,备注
            2026-12-06 08:01:00,理财,零钱通,零钱通－转入,支出,100.00,零钱,支付成功,a,,
            2026-12-06 08:02:00,卡间互转,银行,,收入,20.00,储蓄卡,支付成功,b,,
            2026-12-06 08:03:00,理财收益,零钱通,零钱通收益,收入,0.25,零钱,已存入,c,,
            2026-12-06 08:04:00,转账,客户,报酬,收入,200.00,零钱,已收款,d,,
            """.trimIndent().byteInputStream()
        )
        assertEquals(2, statement.skipped)
        assertEquals(listOf(25L, 20_000L), statement.rows.map { it.amountCents })
    }
}
