package com.example

import com.example.data.importer.PhoneUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PayamBanCoreTest {

    @Test
    fun `normalizePhone handles persian digits and missing leading zero`() {
        assertEquals("09123456789", PhoneUtils.normalizePhone("۰۹۱۲۳۴۵۶۷۸۹"))
        assertEquals("09123456789", PhoneUtils.normalizePhone("9123456789"))
        assertEquals("09123456789", PhoneUtils.normalizePhone("9.123456789E9"))
        assertEquals("+989123456789", PhoneUtils.normalizePhone("+98 912-345-6789"))
        assertNull(PhoneUtils.normalizePhone("12345"))
    }

    @Test
    fun `parseRawPhoneList extracts numbers and optional names without duplicates`() {
        val input = """
            09123456789, علی رضایی
            ۰۹۱۲۳۴۵۶۷۸۹
            سارا محمدی: 09198765432
            invalid_text
        """.trimIndent()

        val (valid, invalidCount) = PhoneUtils.parseRawPhoneList(input)
        assertEquals(2, valid.size)
        assertEquals(1, invalidCount)
        assertEquals("09123456789", valid[0].phoneNumber)
        assertEquals("علی رضایی", valid[0].contactName)
        assertEquals("09198765432", valid[1].phoneNumber)
        assertEquals("سارا محمدی", valid[1].contactName)
    }

    @Test
    fun `renderMessage substitutes name and fallback`() {
        val rendered = PhoneUtils.renderMessage("سلام {name} عزیز، شماره {phone}", "مریم", "09120001122")
        assertEquals("سلام مریم عزیز، شماره 09120001122", rendered)

        val fallback = PhoneUtils.renderMessage("سلام {name}", "", "09120001122")
        assertEquals("سلام دوست گرامی", fallback)
    }
}
