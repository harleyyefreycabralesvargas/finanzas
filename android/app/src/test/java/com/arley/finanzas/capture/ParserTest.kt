package com.arley.finanzas.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ParserTest {
    private val owner = Parser.ownerTokens("NOMBRE USUARIO APELLIDO")
    private fun p(t: String, hint: String? = null) = Parser.parse(t, hint, owner)

    @Test fun amounts() {
        assertEquals(2_000_000L, Parser.parseAmount("2,000,000.00"))
        assertEquals(69_002L, Parser.parseAmount("69.002,48"))
        assertEquals(20_000L, Parser.parseAmount("20.000"))
        assertEquals(15_000L, Parser.parseAmount("15,000.00"))
        assertEquals(1_250L, Parser.parseAmount("1,250"))
        assertEquals(46L, Parser.parseAmount("45,50"))
        assertEquals(15000L, Parser.parseAmount("15000"))
    }

    @Test fun bancolombiaTransfer() {
        val r = p("Bancolombia: NOMBRE, transferiste \$15,000.00 a la llave @3000000005 desde tu cuenta *5953 a MARIA PEREZ el 28/09/26 a las 13:32. Con Bre-b es de una y gratis. Dudas al 018000912345.")!!
        assertEquals(15_000L, r.amount)
        assertEquals("EXPENSE", r.type)
        assertEquals("BANCOLOMBIA", r.bank)
        assertEquals("MARIA PEREZ", r.merchant)
        assertNotNull(r.occurredAt)
    }

    @Test fun bancolombiaToOwnNequi() {
        val r = p("Bancolombia: NOMBRE, transferiste \$150,000.00 a la llave @nequihar3005 desde tu cuenta *5953 a NOMBRE USUARIO APELLIDO el 24/09/26 a las 17:39. Con Bre-b es de una y gratis.")!!
        assertEquals("TRANSFER", r.type)
        assertEquals(150_000L, r.amount)
    }

    @Test fun bancolombiaQr() {
        val r = p("Bancolombia: NOMBRE USUARIO APELLIDO pagaste \$2,000,000.00 por codigo QR desde tu cuenta *5953 a la llave 0035400571 el 02/10/2026 a las 16:56. Con codigo QR es facil y de una. Dudas al 018000912345.")!!
        assertEquals("EXPENSE", r.type)
        assertEquals(2_000_000L, r.amount)
        assertEquals("Llave 0035400571", r.merchant)
    }

    @Test fun nequiSms() {
        val r = p("NEQUI: Pagaste 69.002,48 en ANTHROPIC* CLAUDE SUB")!!
        assertEquals("NEQUI", r.bank)
        assertEquals("EXPENSE", r.type)
        assertEquals(69_002L, r.amount)
        assertEquals("ANTHROPIC* CLAUDE SUB", r.merchant)
    }

    @Test fun bogotaOwnTransfer() {
        val r = p("Transferencia por Banca Movil \$2,000,000.00 de Cta Aho #2465 de BBOGOTA a Cta Cte #2335 de BBOGOTA.Para bloquear su cta comuniquese con la servilinea")!!
        assertEquals("BOGOTA", r.bank)
        assertEquals("TRANSFER", r.type)
    }

    @Test fun income() {
        val r = p("Recibiste \$50.000 de JUAN PEREZ", "NEQUI")!!
        assertEquals("INCOME", r.type)
        assertEquals(50_000L, r.amount)
        assertEquals("JUAN PEREZ", r.merchant)
        val b = p("Bancolombia: Recibiste una transferencia por \$200,000.00 de MARIA LOPEZ en tu cuenta *5953 el 01/10/26 a las 09:10.")!!
        assertEquals("INCOME", b.type)
        assertEquals(200_000L, b.amount)
        assertEquals("MARIA LOPEZ", b.merchant)
    }

    @Test fun purchaseNotification() {
        val r = p("Compraste \$45.900 en EXITO CALLE 80 con tu tarjeta *1234", "BANCOLOMBIA")!!
        assertEquals("EXPENSE", r.type)
        assertEquals(45_900L, r.amount)
        assertEquals("EXITO CALLE 80", r.merchant)
    }

    @Test fun rejectsAdsAndCodes() {
        assertNull(p("¡Deja de recargar! Te damos 45GB en Plan exclusivo por \$33,675 con el 25% de dto + min ilimitados, llama ya 3000000006 Aplica TYC"))
        assertNull(p("Activaste Prepago Movistar 3X1 PRO, \$20.000 20Dias 30GB +Apps(WS,FB,Nequi)+Min/SMS Ilim. Compra mas aqui: movis.co/akm1dms"))
        assertNull(p("Nu: 548860 es tu código de verificación."))
        assertNull(p("No compartas este codigo con nadie, ni con asesores Banco de Bogota. Codigo 897447"))
        assertNull(p("No cambies de numero, cambia de operador! CLARO te da 50Gb por 38,320 durante 5 meses"))
    }

    @Test fun destinationKey() {
        assertEquals("LLAVE:0035400571", Predictor.destination("pagaste $2,000,000.00 por codigo QR desde tu cuenta *5953 a la llave 0035400571 el 02/10/2026", null))
        assertEquals("LLAVE:@3000000005", Predictor.destination("transferiste $15,000.00 a la llave @3000000005 desde tu cuenta *5953", "SANDY"))
        assertNull(Predictor.destination("NEQUI: Pagaste 69.002,48 en ANTHROPIC", "ANTHROPIC"))
    }

    @Test fun nequiPushWithoutAmount() {
        val t = "Tu plata llegó con éxito 💜. Envío exitoso, la plata ya está en el Nequi destino.✈ Recuerda que no se puede cancelar. Avísale a tu amigo que ya le llegó. ✨"
        assertNull(Parser.parse(t, "NEQUI", owner))
        val r = Parser.parse(t, "NEQUI", owner, allowNoAmount = true)!!
        assertEquals(0L, r.amount)
        assertEquals("EXPENSE", r.type)
        assertEquals("NEQUI", r.bank)
    }

    @Test fun realFormatsRound2() {
        val nequiEnvio = Parser.parse("Envío de plata exitoso. Te contamos que el envío de plata por \$7.000 fue exitoso. Puedes revisar en tus movimientos el detalle del envío.", "NEQUI", owner, true)!!
        assertEquals(7_000L, nequiEnvio.amount)
        assertEquals("EXPENSE", nequiEnvio.type)
        assertNull(nequiEnvio.merchant)

        val recibido = Parser.parse("Envío. ANA GOMEZ te envió \$50.000, ¡lo mejor!", "NEQUI", owner, true)!!
        assertEquals("INCOME", recibido.type)
        assertEquals(50_000L, recibido.amount)
        assertEquals("ANA GOMEZ", recibido.merchant)

        val pse = p("Tu pago por PSE fue aprobado el 2026/03/28 17:25:10 por valor de \$200,000.00 Banco de Bogota, si no realizaste esta compra comunicate a la servilinea.", "BOGOTA")!!
        assertEquals(200_000L, pse.amount)
        assertEquals("EXPENSE", pse.type)

        val davi = p("DAVIVIENDA Abono Transferencia recibida Bancomex, \$99,164, Cta de Ahorros *3879,Hora 05:03,Lugar BTA PROCESOS ESP..")!!
        assertEquals("INCOME", davi.type)
        assertEquals(99_164L, davi.amount)
        assertEquals("Bancomex", davi.merchant)

        val sinValor = Parser.parse("Nequi: Hola, acabas de realizar un pago a traves de tu app Nequi. Ya puedes verlo en tus Movimientos en la app.", "NEQUI", owner, true)!!
        assertEquals(0L, sinValor.amount)
        assertNull(sinValor.merchant)
    }

    @Test fun rejectsNonMovements() {
        assertNull(p("NEQUI: No te alcanzo para pagar 275.385,22 en aliexpress"))
        assertNull(p("Bancolombia: \$1.159.970 suman tus gastos en 3 meses,Nombre. Cuidalos por un buen puntaje."))
        assertNull(p("Bancolombia: Nombre, \$999.100 sumarian tus gastos en 2026. Conocelos en App Mi Bancolombia"))
        assertNull(Parser.parse("[DiDi]Valor pendiente de pago: Un arrendador solicito el pago del arrendamiento que realizaste el 06 de mar..", null, owner, true))
        assertNull(Parser.parse("¡Aún estás a tiempo, Nombre Usuario!. Quedan pocas misiones y poco tiempo. Acelera tu camino y aprovecha la experiencia completa de Nu.", "NU", owner, true))
        assertNull(p("Banco de Bogota 04/04/2026 NOMBRE se ha asignado llave Celular 3000000009 a tu cuenta terminada en 2465,ahora podras recibir transferencias de forma inmediata.", "BOGOTA"))
    }
}
