package com.arley.finanzas.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

class EmailParserTest {
    private val owner = Parser.ownerTokens("NOMBRE USUARIO APELLIDO")
    private val received = Calendar.getInstance(Parser.BOGOTA).apply { clear(); set(2026, 8, 16, 18, 6) }.timeInMillis

    private fun mail(from: String, body: String, subject: String = "") = EmailParser.Mail(from, subject, body, received)
    private fun run(from: String, body: String): Parsed? {
        val e = EmailParser.extract(mail(from, body)) ?: return null
        return Parser.parse(e.text, e.bank, owner)
    }
    private fun at(p: Parsed): String {
        val c = Calendar.getInstance(Parser.BOGOTA).apply { timeInMillis = p.occurredAt!! }
        return "%02d/%02d/%04d %02d:%02d".format(c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR), c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
    }

    @Test fun bancolombiaSameTextAsSms() {
        val body = "¡Listo! Todo salió bien con tus movimientos Bancolombia: NOMBRE, transferiste \$15,000.00 a la llave @3000000005 desde tu cuenta *5953 a MARIA PEREZ el 06/10/26 a las 13:32. Con Bre-b es de una y gratis. Dudas al 018000912345. Para que enviar plata siempre sea un éxito, estos consejos de seguridad: • Revisa que la llave"
        val e = EmailParser.extract(mail("alertasynotificaciones@an.notificacionesbancolombia.com", body))!!
        assertEquals("Bancolombia: NOMBRE, transferiste \$15,000.00 a la llave @3000000005 desde tu cuenta *5953 a MARIA PEREZ el 06/10/26 a las 13:32. Con Bre-b es de una y gratis. Dudas al 018000912345.", e.text)
        val p = Parser.parse(e.text, e.bank, owner)!!
        assertEquals(15_000L, p.amount); assertEquals("EXPENSE", p.type); assertEquals("MARIA PEREZ", p.merchant)
        assertEquals("06/10/2026 13:32", at(p))
    }

    @Test fun bancolombiaKeyChangeIsNotMovement() {
        assertNull(run("alertasynotificaciones@an.notificacionesbancolombia.com",
            "Bancolombia: Listo. Inscribiste tu Clave Dinamica por APP BANCOLOMBIA el 10/01/2026 a las 11:02. ¿No fuiste tu? Llamanos al 6045109095."))
    }

    @Test fun nequiSent() {
        val p = run("notificaciones@nequi.com.co", "¡Realizaste un envío por Bre-B y todo salió bien! ¡Hola, NOMBRE APELLIDO! Enviaste de manera exitosa 7.000 a la llave @3000000004 de EMILGE GUERRERO el 5 de octubre de 2026 a las 8:50 a.m. Revisa el detalle en los movimientos de tu app")!!
        assertEquals(7_000L, p.amount); assertEquals("EXPENSE", p.type); assertEquals("NEQUI", p.bank)
        assertEquals("EMILGE GUERRERO", p.merchant)
        assertEquals("05/10/2026 08:50", at(p))
    }

    @Test fun nequiSentPmAndLowercaseName() {
        val p = run("notificaciones@nequi.com.co", "Enviaste de manera exitosa 11.300 a la llave 0073946659 de punto farmaceuta el 8 de abril de 2026 a las 6:10 p.m. Revisa el detalle")!!
        assertEquals(11_300L, p.amount); assertEquals("PUNTO FARMACEUTA", p.merchant)
        assertEquals("08/04/2026 18:10", at(p))
        val q = run("notificaciones@nequi.com.co", "Enviaste de manera exitosa 15.000 a la llave @3000000005 de MARIA PEREZ el 3 de agosto de 2026 a la 1:28 p.m. Revisa")!!
        assertEquals("03/08/2026 13:28", at(q))
    }

    @Test fun nequiReceivedFromOwnAccountIsTransfer() {
        val p = run("notificaciones@nequi.com.co", "¡Recibiste plata por Bre-B! ¡Hola, NOMBRE USUARIO APELLIDO! Recibiste 100.000 de NOMBRE USUARIO APELLIDO el 30 de septiembre de 2026 a las 10:03 a.m, desde el banco Bancolombia. Revisa el detalle")!!
        assertEquals(100_000L, p.amount); assertEquals("TRANSFER", p.type)
        assertEquals("30/09/2026 10:03", at(p))
    }

    @Test fun nequiReceivedFromSomeoneElse() {
        val p = run("notificaciones@nequi.com.co", "Recibiste 400.000 de EMILY - APARICIO GOMEZ el 20 de mayo de 2026 a las 9:54 p.m, desde el banco BCS. Revisa el detalle")!!
        assertEquals(400_000L, p.amount); assertEquals("INCOME", p.type); assertEquals("EMILY APARICIO GOMEZ", p.merchant)
        assertEquals("20/05/2026 21:54", at(p))
    }

    @Test fun nequiPayment() {
        val p = run("somos@nequi.com.co", "¡Pago exitoso! Hiciste un pago en Colombia Telecomunicaciones S.A. E.S.P. (Movil) por \$20.000 Fecha: El 28 de septiembre de 2026 Hora: 7:52 a. m. CUS: 689558311 Puedes ingresar")!!
        assertEquals(20_000L, p.amount); assertEquals("EXPENSE", p.type)
        assertEquals("28/09/2026 07:52", at(p))
        val q = run("somos@nequi.com.co", "Hiciste un pago en Validda SAS por \$20.399 Fecha: El 30 de junio de 2026 Hora: 9:32 p. m. CUS: 436335843")!!
        assertEquals(20_399L, q.amount); assertEquals("Validda SAS", q.merchant); assertEquals("30/06/2026 21:32", at(q))
    }

    @Test fun nequiClaroBillUsesMailHour() {
        val p = run("somos@nequi.com.co", "Listo tu pago en Claro Pagaste con Nequi tu factura por \$35.000 Estado: Exitoso Comprobante de Pago Nombre: No aplica Cel: 3000000007 Fecha: 16/Sep/2026 Paquete: 12 GB Valor: \$35.000")!!
        assertEquals(35_000L, p.amount); assertEquals("Claro", p.merchant); assertEquals("16/09/2026 18:06", at(p))
    }

    @Test fun nequiRejectedAndMarketingIgnored() {
        assertNull(run("somos@nequi.com.co", "Lo sentimos. No hemos podido realizar el pago por PSE con Nequi Trataste de hacer un pago en Validda SAS por \$8.985 que no se pudo completar."))
        assertNull(run("somos@nequi.com.co", "¡Yuju ya tienes tu cuenta Nequi! ¡Hola, NOMBRE! Ya tienes Nequi"))
        assertNull(run("somos@nequi.com.co", "Hiciste un pago en NU Compañía de Financiamiento por \$0,01 Fecha: El 15 de septiembre de 2026 Hora: 12:10 p. m."))
        assertNull(run("nu@nu.com.co", "Tu tarjeta te espera. Compra 50.000"))
    }

    @Test fun bancoDeBogotaToPerson() {
        val p = run("NotificacionesBDB@bancodebogota.net", "A continuación encontrará el detalle de la TRANSFERENCIA que fue realizado a través de Banca Móvil Banco de Bogotá. • • • Número de Autorización: 97906009731713661840828965760123351 • Fecha y Hora: 2026-09-21 13:24:39 • Cuenta Origen de Fondos: NOMBRE USUARIO APELLIDO Cuenta de Ahorros No. 2465 • Cuenta Destino: Maria Perez • Monto: \$ 15.000,00 • Resultado: Exitoso • Costo de la transacción")!!
        assertEquals(15_000L, p.amount); assertEquals("BOGOTA", p.bank); assertEquals("EXPENSE", p.type)
        assertEquals("MARIA PEREZ", p.merchant); assertEquals("21/09/2026 13:24", at(p))
    }

    @Test fun bancoDeBogotaToKeyWithSpanishDate() {
        val p = run("notificacionesbdb@bancodebogota.net", "Número de Autorización: 32053567307834095630838308281740272 • Fecha y Hora: Septiembre 24 del 2026 - 1:28 p. m. • Cuenta Origen de Fondos: Cuenta Ahorros • Cuenta Destino: 3000000008 • Monto: 400000 • Resultado: exitosa • Costo de la transacción (Sin IVA): 0 • Canal: Banca Móvil •")!!
        assertEquals(400_000L, p.amount); assertEquals("Llave 3000000008", p.merchant); assertEquals("24/09/2026 13:28", at(p))
        val q = run("notificacionesbdb@bancodebogota.net", "Fecha y Hora: Marzo 8 del 2026 - 6:33 p. m. • Cuenta Origen de Fondos: Cuenta Ahorros • Cuenta Destino: @BBCVH152 • Monto: 25000 • Resultado: exitosa •")!!
        assertEquals("Llave @BBCVH152", q.merchant); assertEquals("08/03/2026 18:33", at(q))
        assertNull(run("notificacionesbdb@bancodebogota.net", "Fecha y Hora: Marzo 8 del 2026 - 6:33 p. m. • Cuenta Destino: 3000000008 • Monto: 25000 • Resultado: Rechazada •"))
    }

    @Test fun davivienda() {
        val p = run("banco_davivienda@davivienda.com", "Apreciado(a) NOMBRE USUARIO: Le informamos que se ha registrado el siguiente movimiento de su Cta de Ahorros terminada (o) en ****3879: Fecha:2025/06/29 Hora:5:03:32 Valor Transacción: \$99,164 Clase de Movimiento:Abono Transferencia recibida Bancomex, Lugar de Transacción:BTA PROCESOS ESP. BANCO DAVIVIENDA")!!
        assertEquals(99_164L, p.amount); assertEquals("INCOME", p.type); assertEquals("Bancomex", p.merchant)
        assertEquals("29/06/2025 05:03", at(p))
        assertNull(run("banco_davivienda@davivienda.com", "Le informamos que se ha registrado la siguiente novedad: Fecha:2025/06/28 Hora:12:36:27 Clase de Movimiento:Cambio de Clave Lugar de Transacción: SAN GIL"))
    }

    @Test fun htmlToText() {
        assertEquals("¡Hola! Recibiste 7.000 de JUAN", EmailParser.htmlToText("<html><head><style>p{}</style></head><body><p>&iexcl;Hola!</p><td>Recibiste&nbsp;7.000 de <b>JUAN</b></td></body></html>"))
    }

    // ---------------- Reglas personalizadas ----------------

    @Test fun customRuleWithNamedGroups() {
        val rule = CustomRule(id = "1", name = "Tienda", origin = CustomRule.ORIGIN_SMS, sender = "899",
            regex = """Compra por \$?(?<monto>[\d.,]+) en (?<quien>.+?) el (?<fecha>\d{2}/\d{2}/\d{4} \d{2}:\d{2})""",
            bank = "lulo", categoryId = "c-mercado")
        val out = CustomRules.apply(listOf(rule), "LULO: Compra por \$45.500 en EXITO CENTRO el 03/10/2026 19:20 aprobada", "SMS:89977", "89977", null)
        val m = out as CustomRules.Outcome.Matched
        assertEquals(45_500L, m.parsed.amount); assertEquals("EXITO CENTRO", m.parsed.merchant)
        assertEquals("LULO", m.parsed.bank); assertEquals("c-mercado", m.parsed.categoryId)
        assertEquals("03/10/2026 19:20", at(m.parsed))
        // Otro origen o remitente: no aplica.
        assertEquals(CustomRules.Outcome.NoMatch, CustomRules.apply(listOf(rule), "Compra por \$45.500 en EXITO el 03/10/2026 19:20", "APP:x", "x", null))
    }

    @Test fun customRuleIgnoreAndDisabled() {
        val ignore = CustomRule(id = "2", name = "Saldo", contains = "TU SALDO disponible", type = CustomRule.TYPE_IGNORE)
        assertEquals(true, CustomRules.apply(listOf(ignore), "Nequi: tu saldo disponible es 10.000", "SMS:1", "1", "NEQUI") is CustomRules.Outcome.Ignored)
        assertEquals(CustomRules.Outcome.NoMatch, CustomRules.apply(listOf(ignore.copy(enabled = false)), "tu saldo disponible es 10.000", "SMS:1", "1", "NEQUI"))
    }

    @Test fun customRuleWithoutMontoTakesFirstAmountAndLlave() {
        val r = CustomRule(id = "3", name = "x", regex = """llave (?<llave>@\w+)""", type = CustomRule.TYPE_EXPENSE)
        val m = CustomRules.apply(listOf(r), "Pago de \$12.000 a la llave @tienda1", "MAIL:a@b.co", "a@b.co", "NEQUI") as CustomRules.Outcome.Matched
        assertEquals(12_000L, m.parsed.amount); assertEquals("Llave @tienda1", m.parsed.merchant); assertEquals("NEQUI", m.parsed.bank)
    }

    @Test fun customRuleValidation() {
        assertEquals(null, CustomRules.validate(CustomRule(id = "1", name = "ok", regex = "(?<monto>\\d+)")))
        assertEquals(true, CustomRules.validate(CustomRule(id = "1", name = "mal", regex = "(?<monto>\\d+"))!!.startsWith("La expresión"))
        assertEquals(true, CustomRules.validate(CustomRule(id = "1", name = "", regex = "x")) != null)
        val f = CustomRules.decode(CustomRules.encode(RulesFile(rules = CustomRules.EXAMPLES)))
        assertEquals(CustomRules.EXAMPLES, f.rules)
    }
}
