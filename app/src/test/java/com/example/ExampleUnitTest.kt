package com.example

import com.example.data.model.AccountingRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun `accounting parse and format preserve exact cents`() {
        assertEquals(1250L, AccountingRecord.parseYuanToCents("12.5"))
        assertEquals(1255L, AccountingRecord.parseYuanToCents("12.55"))
        assertEquals(100L, AccountingRecord.parseYuanToCents("1"))
        assertNull(AccountingRecord.parseYuanToCents("0"))
        assertNull(AccountingRecord.parseYuanToCents("-5"))
        assertNull(AccountingRecord.parseYuanToCents("abc"))

        assertEquals("12.50", AccountingRecord.formatCentsToYuan(1250L))
        assertEquals("0.05", AccountingRecord.formatCentsToYuan(5L))
        assertEquals("-123.45", AccountingRecord.formatCentsToYuan(-12345L))
    }
}
