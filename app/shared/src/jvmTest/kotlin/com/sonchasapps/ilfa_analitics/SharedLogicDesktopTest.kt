package com.sonchasapps.ilfa_analitics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import com.ilfa.import.normalizeFullNameKey
import com.ilfa.import.normalizePhone
import com.ilfa.import.normalizeServiceLabel
import com.ilfa.import.parseDecimal
import com.ilfa.import.parseVisitDate
import java.time.LocalDate
import com.ilfa.llm.PiiRedactor

class SharedLogicDesktopTest {

    @Test
    fun example() {
        assertEquals(3, 1 + 2)
    }

    @Test
    fun normalizesNamePhoneServiceAndNumbers() {
        assertEquals("иванова мария", normalizeFullNameKey("  Иванова   Мария  "))
        assertEquals("+74951234567".filter(Char::isDigit), normalizePhone("+7 (495) 123-45-67"))
        assertEquals("Лечение кариеса", normalizeServiceLabel("  Лечение   кариеса "))
        assertEquals(125050L, parseDecimal("1 250,50 ₽"))
        assertEquals(125050L, parseDecimal("1250.50"))
        assertEquals(LocalDate.of(2024, 3, 15), parseVisitDate("15.03.2024"))
        assertNull(parseVisitDate(""))
    }

    @Test
    fun piiRedactorMasksPhoneAndDate() {
        val redacted = PiiRedactor.redact("Пациент Иван Иванов, телефон +7 (999) 123-45-67, дата 12.03.2024")
        assertEquals(false, redacted.contains("999"))
        assertEquals(false, redacted.contains("12.03.2024"))
    }
}