package com.naveenapps.expensemanager.automation

import com.naveenapps.expensemanager.core.banking.ParsedTransactionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringReader

class AdcbCsvParserTest {
    @Test
    fun parsesAdcbDebitCreditAndSalaryColumns() {
        val csv = """
            Account Number: 123456 AED,,,,,,
            "Opening Balance: 4,009.78 AED",,,,,,
            "Closing Balance: 6,047.60 AED",,,,,,
            Posting Date,Value Date,Reference No,Description,Debit Amount,Credit Amount,Balance
            25/06/2026 09:52:54,25/06/2026,1,SALARY,0,3000.13,12000.12
            25/06/2026 18:00:00,25/06/2026,2,PUR 25/06 TABBY Dubai 0000,171,0,11829.12
        """.trimIndent()
        val result = AdcbCsvParser.parse(StringReader(csv))
        assertEquals(2, result.rows.size)
        assertEquals(ParsedTransactionKind.INCOME, result.rows[0].kind)
        assertEquals(ParsedTransactionKind.EXPENSE, result.rows[1].kind)
        assertEquals("Salary", result.rows[0].suggestedCategory)
        assertTrue(result.rows[1].merchant.contains("TABBY"))
    }
}
