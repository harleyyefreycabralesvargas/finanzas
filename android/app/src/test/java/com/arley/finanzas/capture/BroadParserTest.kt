package com.arley.finanzas.capture

import com.arley.finanzas.capture.BroadParser.Level
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BroadParserTest {
    private fun p(t: String, label: String? = null, level: Level = Level.AMPLIO) = BroadParser.parse(t, label, null, level)

    @Test fun movistarRecharge() {
        val r = p("Activaste Prepago Movistar 3x1 PRO, \$22000 30 Dias 33GB+Apps(WS,FB,X,Waze,Nequi,Davip)+Min/SMS Ilim+100Min Inter.", "Movistar")!!
        assertEquals(22_000L, r.amount); assertEquals("EXPENSE", r.type); assertEquals("Movistar", r.merchant); assertEquals("OTRO", r.bank)
    }

    @Test fun rideReceipts() {
        val u = p("Gracias por viajar con Uber. Total \$12.300 Pagaste con Nequi el 14 de octubre de 2026 a las 7:10 p.m.", "Uber")!!
        assertEquals(12_300L, u.amount); assertEquals("Uber", u.merchant); assertNotNull(u.occurredAt)
        val d = p("Tu viaje DiDi Moto terminó. Tarifa: \$5.000. Método de pago: efectivo", "DiDi")!!
        assertEquals(5_000L, d.amount)
    }

    @Test fun purchasesAndPse() {
        assertEquals(100_000L, p("Tu pago por PSE fue aprobado el 2026/03/07 21:53:42 por valor de \$100,000.00 Banco de Bogota")!!.amount)
        assertEquals(334_609L, p("El pago de tu pedido en SHEIN ha sido confirmado. Valor final en COP \$ 334.609", "EBANX")!!.amount)
        assertEquals(9_900L, p("Google Play: recibo de tu pedido. Total: \$9.900 COP", "Google Play")!!.amount)
    }

    @Test fun incomeWords() {
        val r = p("Rappi: te devolvimos \$18.500 por tu pedido cancelado parcialmente. Reembolso a tu tarjeta.", "Rappi")
        // "cancelad" está en NEVER: un pedido cancelado no es plata movida… salvo que diga reembolso; aquí se descarta por seguridad.
        assertNull(r)
        val i = p("Mercado Pago: recibiste \$45.000 de JUAN PEREZ", "Mercado Pago")!!
        assertEquals("INCOME", i.type); assertEquals(45_000L, i.amount)
    }

    @Test fun adsSkippedInAmplioButKeptInTodo() {
        val ad = "Deja de Recargar, Te damos 50GB en Plan exclusivo por \$22,450 en tu primera factura + min ilimitados, llama ya 3000000006 Aplican TYC"
        assertNull(p(ad))
        assertNotNull(p(ad, level = Level.TODO))
        assertNull(p("Credito de Bajo monto Aprobado por \$3,800,000 del Banco de Bogota. Desembolsalo aqui"))
        assertNull(p("Cascos desde \$79.990. Compra aqui sin salir de casa"))
    }

    @Test fun neverCodesOrFailures() {
        assertNull(p("Tu codigo de verificacion es 123456 para pagar \$20.000", level = Level.TODO))
        assertNull(p("NEQUI: No te alcanzo para pagar 275.385,22 en aliexpress", level = Level.TODO))
        assertNull(p("Pago rechazado por \$8.985", level = Level.TODO))
    }

    @Test fun needsAmountAndMoneyWord() {
        assertNull(p("Tu viaje está por llegar. Tu conductor es Juan"))           // sin valor
        assertNull(p("Tienes 3.000 puntos acumulados", level = Level.TODO))       // sin $ ni palabra de plata
        assertNull(p("Total \$5.000", level = Level.NORMAL))                      // NORMAL = solo bancos
    }

    @Test fun keyedAmountWinsOverOtherNumbers() {
        assertEquals(32_000L, BroadParser.amount("Pedido #120.334 de 3 productos. Total pagado \$32.000"))
    }
}
