package com.arley.finanzas.capture

import com.arley.finanzas.ui.Thousands
import com.arley.finanzas.ui.moneyDigits
import org.junit.Assert.assertEquals
import org.junit.Test

class ThousandsTest {
    @Test fun format() {
        assertEquals("", Thousands.format(""))
        assertEquals("15", Thousands.format("15"))
        assertEquals("1.500", Thousands.format("1500"))
        assertEquals("15.000", Thousands.format("15000"))
        assertEquals("1.234.567", Thousands.format("1234567"))
    }

    @Test fun cursorAlFinalQuedaAlFinal() {
        // Al escribir al final, el cursor siempre queda al final del texto con puntos (el bug reportado).
        for (s in listOf("1", "15", "150", "1500", "15000", "150000", "1500000")) {
            val m = Thousands.mapping(s.length)
            assertEquals(s, Thousands.format(s).length, m.originalToTransformed(s.length))
        }
    }

    @Test fun cursorEnElMedio() {
        // "1234567" -> "1.234.567": cursor después del "4" (o=4) va después de "1.234" (t=5).
        val m = Thousands.mapping(7)
        assertEquals(0, m.originalToTransformed(0))
        assertEquals(1, m.originalToTransformed(1))
        assertEquals(5, m.originalToTransformed(4))
        assertEquals(4, m.transformedToOriginal(5))
        // Ida y vuelta para todas las posiciones.
        for (o in 0..7) assertEquals(o, m.transformedToOriginal(m.originalToTransformed(o)))
    }

    @Test fun digitos() {
        assertEquals("15000", moneyDigits("15.000"))
        assertEquals("15000", moneyDigits("0015000"))
        assertEquals("", moneyDigits("abc"))
    }
}
