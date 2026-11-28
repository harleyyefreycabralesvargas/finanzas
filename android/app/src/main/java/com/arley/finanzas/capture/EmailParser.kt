package com.arley.finanzas.capture

import java.util.Calendar

/**
 * Lector de correos de alertas bancarias. Funciones puras (sin Android) para poder probarlas.
 *
 * Cada banco escribe sus correos distinto; aquí se saca la frase del movimiento y se reescribe en una
 * forma corta que [Parser] ya entiende ("Nequi: Enviaste $7000 a EMILGE GUERRERO a la llave @312... el 05/10/2026 a las 08:50.").
 * Bancolombia manda en el correo exactamente el mismo texto del SMS, así que se usa tal cual
 * (y el detector de duplicados lo reconoce si también llegó por SMS).
 *
 * Formatos reales vistos (2025-2026):
 *  - Bancolombia  alertasynotificaciones@an.notificacionesbancolombia.com  "Bancolombia: NOMBRE, transferiste $15,000.00 a la llave ..."
 *  - Nequi        notificaciones@nequi.com.co  "Enviaste de manera exitosa 7.000 a la llave @3000000004 de EMILGE GUERRERO el 5 de octubre de 2026 a las 8:50 a.m."
 *                                              "Recibiste 100.000 de NOMBRE ... el 30 de septiembre de 2026 a las 10:03 a.m, desde el banco Bancolombia."
 *  - Nequi        somos@nequi.com.co           "Hiciste un pago en Validda SAS por $20.399 Fecha: El 30 de junio de 2026 Hora: 9:32 p. m."
 *                                              "Listo tu pago en Claro Pagaste con Nequi tu factura por $35.000 ... Fecha: 16/Sep/2026"
 *  - Banco de Bogotá notificacionesbdb@bancodebogota.net  "Fecha y Hora: 2026-09-21 13:24:39 • Cuenta Destino: Maria Perez • Monto: $ 15.000,00 • Resultado: Exitoso"
 *  - Davivienda   banco_davivienda@davivienda.com  "Fecha:2025/06/29 Hora:5:03:32 Valor Transacción: $99,164 Clase de Movimiento:Abono Transferencia recibida Bancomex,"
 */
object EmailParser {

    data class Mail(val from: String, val subject: String, val body: String, val receivedAt: Long, val fromName: String = "")

    /** [text]: mensaje listo para [Parser.parse]; [bank]: banco del remitente. */
    data class Extracted(val text: String, val bank: String)

    /** Remitentes de alertas de movimientos (no publicidad ni extractos). */
    val SENDERS: Map<String, String> = linkedMapOf(
        "alertasynotificaciones@an.notificacionesbancolombia.com" to "BANCOLOMBIA",
        "alertasynotificaciones@notificacionesbancolombia.com" to "BANCOLOMBIA",
        "notificaciones@nequi.com.co" to "NEQUI",
        "somos@nequi.com.co" to "NEQUI",
        "notificacionesbdb@bancodebogota.net" to "BOGOTA",
        "banco_davivienda@davivienda.com" to "DAVIVIENDA"
    )

    fun bankForSender(from: String): String? = SENDERS[from.trim().lowercase()]

    // ---------- HTML a texto ----------

    private val ENTITIES = mapOf(
        "&nbsp;" to " ", "&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&#39;" to "'", "&apos;" to "'",
        "&aacute;" to "á", "&eacute;" to "é", "&iacute;" to "í", "&oacute;" to "ó", "&uacute;" to "ú", "&ntilde;" to "ñ",
        "&Aacute;" to "Á", "&Eacute;" to "É", "&Iacute;" to "Í", "&Oacute;" to "Ó", "&Uacute;" to "Ú", "&Ntilde;" to "Ñ",
        "&iexcl;" to "¡", "&iquest;" to "¿", "&bull;" to "•", "&uuml;" to "ü"
    )

    fun htmlToText(html: String): String {
        var s = html.replace(Regex("(?is)<(style|script|head)[^>]*>.*?</\\1>"), " ")
        s = s.replace(Regex("<[^>]+>"), " ")
        for ((k, v) in ENTITIES) s = s.replace(k, v)
        s = s.replace(Regex("&#(\\d+);")) { m -> m.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it)) } ?: " " }
        s = s.replace(Regex("&#x([0-9a-fA-F]+);")) { m -> m.groupValues[1].toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: " " }
        return clean(s)
    }

    private fun clean(s: String) = s.replace(Regex("[\\s\\u00a0\\u200b\\u00ad]+"), " ").trim()

    // ---------- Fechas en español ----------

    private val MONTHS = mapOf(
        "ene" to 1, "feb" to 2, "mar" to 3, "abr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "ago" to 8, "sep" to 9, "set" to 9, "oct" to 10, "nov" to 11, "dic" to 12
    )

    fun month(name: String): Int? = MONTHS[Parser.norm(name).take(3)]

    /** 12 h -> 24 h. [ampm] es lo que viene después de la hora ("a.m", "p. m.", "pm"...). */
    fun hour24(h: Int, ampm: String?): Int {
        val a = ampm?.let { Parser.norm(it).replace(Regex("[^ap]"), "").firstOrNull() }
        return when (a) {
            'p' -> if (h % 12 == 0) 12 else h % 12 + 12
            'a' -> h % 12
            else -> h
        }
    }

    /** "dd/MM/yyyy a las HH:mm": el formato que [Parser.dateIn] lee. */
    fun fmt(d: Int, mo: Int, y: Int, h: Int, mi: Int) = "%02d/%02d/%04d a las %02d:%02d".format(d, mo, y, h, mi)

    private fun fmtReceived(receivedAt: Long): String {
        val c = Calendar.getInstance(Parser.BOGOTA).apply { timeInMillis = receivedAt }
        return fmt(c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR), c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
    }

    private const val AMPM = """\s*([ap]\.?\s?m\.?)?"""

    /** "5 de octubre de 2026 a las 8:50 a.m." / "El 28 de septiembre de 2026 Hora: 7:52 a. m." */
    private val DATE_LONG = Regex("""(\d{1,2}) de ([a-záéíóú]+) del? (\d{4})\D{0,14}?(\d{1,2}):(\d{2})(?::\d{2})?$AMPM""", RegexOption.IGNORE_CASE)
    /** "Septiembre 24 del 2026 - 1:28 p. m." */
    private val DATE_MDY = Regex("""([a-záéíóú]+) (\d{1,2}) del? (\d{4})\D{0,8}?(\d{1,2}):(\d{2})(?::\d{2})?$AMPM""", RegexOption.IGNORE_CASE)
    /** "2026-09-21 13:24:39" / "2025/06/29 Hora:5:03:32" */
    private val DATE_ISO = Regex("""(20\d{2})[-/](\d{1,2})[-/](\d{1,2})\D{0,8}?(\d{1,2}):(\d{2})(?::\d{2})?$AMPM""")
    /** "16/Sep/2026" (sin hora) */
    private val DATE_DMON = Regex("""(\d{1,2})/([a-z]{3,4})/(\d{4})""", RegexOption.IGNORE_CASE)

    /** Busca una fecha en español y la devuelve como "dd/MM/yyyy a las HH:mm" (null si no hay). */
    fun spanishDate(s: String): String? {
        DATE_LONG.find(s)?.let { m ->
            val mo = month(m.groupValues[2]) ?: return@let
            return fmt(m.groupValues[1].toInt(), mo, m.groupValues[3].toInt(), hour24(m.groupValues[4].toInt(), m.groupValues[6]), m.groupValues[5].toInt())
        }
        DATE_MDY.find(s)?.let { m ->
            val mo = month(m.groupValues[1]) ?: return@let
            return fmt(m.groupValues[2].toInt(), mo, m.groupValues[3].toInt(), hour24(m.groupValues[4].toInt(), m.groupValues[6]), m.groupValues[5].toInt())
        }
        DATE_ISO.find(s)?.let { m ->
            return fmt(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt(), hour24(m.groupValues[4].toInt(), m.groupValues[6]), m.groupValues[5].toInt())
        }
        return null
    }

    // ---------- Formatos por banco ----------

    /** Igual al SMS completo (hasta "Dudas al 018000912345."), así el duplicado se reconoce por texto; si no, hasta la hora. */
    private val BANCOLOMBIA_FULL = Regex("""Bancolombia:.{10,400}?018000912345\.?""")
    private val BANCOLOMBIA = Regex("""Bancolombia:.{10,400}?\d{1,2}:\d{2}\.""")
    private val NEQUI_SENT = Regex("""Enviaste de manera exitosa \$?\s?([\d.,]+) a la llave (\S+) de (.+?) el (\d{1,2} de .{0,40}?[ap]\.?\s?m\.?)""", RegexOption.IGNORE_CASE)
    private val NEQUI_RECEIVED = Regex("""Recibiste \$?\s?([\d.,]+) de (.+?) el (\d{1,2} de .{0,40}?[ap]\.?\s?m\.?),?(?: desde el banco ([^.]{2,30}))?""", RegexOption.IGNORE_CASE)
    private val NEQUI_PAYMENT = Regex("""Hiciste un pago en (.+?) por \$?\s?([\d.,]+) Fecha: (.{0,60}?[ap]\.?\s?m\.?)""", RegexOption.IGNORE_CASE)
    private val NEQUI_BILL = Regex("""Listo tu pago en (.+?) Pagaste con Nequi tu factura por \$?\s?([\d.,]+)""", RegexOption.IGNORE_CASE)
    private val BDB_FIELD = { name: String -> Regex("""$name:\s*(.+?)\s*(?:•|$)""", RegexOption.IGNORE_CASE) }
    private val DAVI_VALUE = Regex("""Valor Transacci[oó]n:\s*\$?\s?([\d.,]+)\s*Clase de Movimiento:\s*(.+?)\s*(?:,\s*)?Lugar""", RegexOption.IGNORE_CASE)

    private fun amountText(raw: String): String? = Parser.parseAmount(raw)?.takeIf { it > 0 }?.let { "$$it" }

    /** Llave/cuenta (dígitos o @alias) vs nombre de persona/comercio. */
    private fun isKey(s: String) = s.startsWith("@") || s.replace(" ", "").all { it.isDigit() }

    /**
     * Devuelve el movimiento que describe el correo, o null si no es un movimiento (publicidad, extracto,
     * pago rechazado, cambio de clave...). Remitentes desconocidos: null (los maneja una regla personalizada).
     */
    fun extract(m: Mail): Extracted? {
        val bank = bankForSender(m.from) ?: return null
        val body = clean(m.body)
        val text = when (bank) {
            "BANCOLOMBIA" -> (BANCOLOMBIA_FULL.find(body) ?: BANCOLOMBIA.find(body))?.value?.trim()
            "NEQUI" -> nequi(body, m.receivedAt)
            "BOGOTA" -> bogota(body)
            "DAVIVIENDA" -> davivienda(body)
            else -> null
        } ?: return null
        return Extracted(text, bank)
    }

    private fun nequi(body: String, receivedAt: Long): String? {
        NEQUI_SENT.find(body)?.let { r ->
            val amt = amountText(r.groupValues[1]) ?: return null
            val date = spanishDate(r.groupValues[4]) ?: return null
            return "Nequi: Enviaste $amt a ${r.groupValues[3].trim().uppercase()} a la llave ${r.groupValues[2].trimEnd('.')} el $date."
        }
        NEQUI_RECEIVED.find(body)?.let { r ->
            val amt = amountText(r.groupValues[1]) ?: return null
            val date = spanishDate(r.groupValues[3]) ?: return null
            val from = r.groupValues[4].trim().takeIf { it.isNotEmpty() }?.let { " desde $it" } ?: ""
            return "Nequi: Recibiste $amt de ${r.groupValues[2].trim().replace(" - ", " ").uppercase()}$from el $date."
        }
        NEQUI_PAYMENT.find(body)?.let { r ->
            val amt = amountText(r.groupValues[2]) ?: return null
            val date = spanishDate(r.groupValues[3]) ?: fmtReceived(receivedAt)
            return "Nequi: Pagaste $amt en ${r.groupValues[1].trim()} el $date."
        }
        NEQUI_BILL.find(body)?.let { r ->
            val amt = amountText(r.groupValues[2]) ?: return null
            val d = DATE_DMON.find(body)
            val mo = d?.let { month(it.groupValues[2]) }
            val date = if (d != null && mo != null) {
                // Este correo no trae hora: se usa la del correo si es el mismo día.
                val c = Calendar.getInstance(Parser.BOGOTA).apply { timeInMillis = receivedAt }
                val same = c.get(Calendar.DAY_OF_MONTH) == d.groupValues[1].toInt() && c.get(Calendar.MONTH) + 1 == mo
                fmt(d.groupValues[1].toInt(), mo, d.groupValues[3].toInt(), if (same) c.get(Calendar.HOUR_OF_DAY) else 12, if (same) c.get(Calendar.MINUTE) else 0)
            } else fmtReceived(receivedAt)
            return "Nequi: Pagaste $amt en ${r.groupValues[1].trim()} el $date."
        }
        return null
    }

    private fun bogota(body: String): String? {
        val result = BDB_FIELD("Resultado").find(body)?.groupValues?.get(1) ?: return null
        if (!Parser.norm(result).startsWith("exitos")) return null
        val amt = BDB_FIELD("Monto").find(body)?.groupValues?.get(1)?.let { amountText(it.replace("$", "").trim()) } ?: return null
        val date = BDB_FIELD("Fecha y Hora").find(body)?.groupValues?.get(1)?.let { spanishDate(it) } ?: return null
        val dest = BDB_FIELD("Cuenta Destino").find(body)?.groupValues?.get(1)?.trim().orEmpty()
        val to = when {
            dest.isEmpty() -> ""
            isKey(dest) -> " a la llave ${dest.replace(" ", "")}"
            else -> " a ${dest.uppercase()}"
        }
        return "Banco de Bogota: Transferiste $amt$to el $date."
    }

    private fun davivienda(body: String): String? {
        val v = DAVI_VALUE.find(body) ?: return null
        val amt = amountText(v.groupValues[1]) ?: return null
        val date = spanishDate(body) ?: return null
        val kind = v.groupValues[2].trim().trimEnd(',', '.')
        return "Davivienda: $kind, $amt el $date."
    }
}
