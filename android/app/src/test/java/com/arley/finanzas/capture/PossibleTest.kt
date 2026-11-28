package com.arley.finanzas.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PossibleTest {
    @Test fun wrapAndParse() {
        val raw = Possible.wrap("APP:com.ubercab", "Uber", "Gracias por viajar con Uber. Total \$12.300")
        assertTrue(Possible.isPossible(raw))
        val i = Possible.parse(raw)!!
        assertEquals("APP:com.ubercab", i.origin); assertEquals("Uber", i.label)
        assertEquals("Gracias por viajar con Uber. Total \$12.300", i.text)
        assertEquals(i.text, Possible.cleanRaw(raw))
        assertNull(Possible.parse("Nequi: pagaste 5.000")); assertFalse(Possible.isPossible(null))
    }

    @Test fun skipRuleUsesSenderAndPhrase() {
        val r = Possible.skipRule(Possible.Info("APP:com.ubercab", "Uber", "Gracias por viajar con Uber. Total \$12.300"))!!
        assertEquals(CustomRule.TYPE_IGNORE, r.type); assertEquals(CustomRule.ORIGIN_NOTIFICATION, r.origin)
        assertEquals("com.ubercab", r.sender); assertEquals("Ignorar: Uber", r.name)
        assertEquals("gracias por viajar con", r.contains)
        assertNull(CustomRules.validate(r))
        val m = Possible.skipRule(Possible.Info("MAIL:recibos@uber.com", "Uber", "Tu recibo de Uber 14 oct"))!!
        assertEquals(CustomRule.ORIGIN_EMAIL, m.origin); assertEquals("recibos@uber.com", m.sender)
        assertNotNull(Possible.skipRule(Possible.Info("SMS:85540", "Movistar", "Activaste plan 22000")))
    }

    @Test fun smsLabels() {
        assertEquals("Movistar", Possible.labelFromText("Activaste Prepago Movistar 3x1 \$22000"))
        assertEquals("DiDi", Possible.labelFromText("Tu viaje DiDi Moto terminó"))
        assertNull(Possible.labelFromText("hola amigo"))
    }
}
