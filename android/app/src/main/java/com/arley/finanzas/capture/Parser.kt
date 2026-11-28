package com.arley.finanzas.capture

import java.text.Normalizer
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToLong

/** Resultado de leer un SMS/notificación bancaria. [type]: EXPENSE | INCOME | TRANSFER. */
data class Parsed(
    val amount: Long,
    val type: String,
    val bank: String,
    val merchant: String?,
    /** Fecha leída del propio mensaje ("el 28/09/26 a las 13:32"), si la trae. */
    val occurredAt: Long?,
    /** Categoría/concepto fijados por una regla personalizada del usuario (null = sugerir como siempre). */
    val categoryId: String? = null,
    val conceptId: String? = null
)

/**
 * Lector de mensajes de bancos colombianos. Funciones puras (sin Android) para poder probarlas.
 * Formatos reales vistos:
 *  - "Bancolombia: NOMBRE, transferiste $15,000.00 a la llave @320... desde tu cuenta *5953 a MARIA PEREZ el 28/09/26 a las 13:32."
 *  - "NEQUI: Pagaste 69.002,48 en ANTHROPIC* CLAUDE SUB"
 *  - "Transferencia por Banca Movil $2,000,000.00 de Cta Aho #2465 de BBOGOTA a Cta Cte #2335 de BBOGOTA."
 */
object Parser {

    val BOGOTA: TimeZone = TimeZone.getTimeZone("America/Bogota")

    fun norm(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

    // ---------- Filtros ----------

    private val OTP = listOf(
        "no compartas", "codigo de verificacion", "es tu codigo", "clave dinamica", "codigo de seguridad",
        "tu clave", "codigo otp", "codigo de acceso", "token"
    )
    private val ADS = listOf(
        "aplica tyc", "aplican tyc", "aplica t&c", "te damos", "apuesta", "oferta", "pidelo", "llama ya",
        "hazlo ya", "obten hasta", "preaprobado", "pre-aprobado", "pre aprobado", "solicitalo", "aprovecha",
        "participa", "cupo disponible de hasta", "hasta $", "descuento", "promo", "gana hasta",
        "recibe tu plata", "pasate a", "sondeo", "encuesta", "descargala"
    )

    /** Mensajes de bancos que NO son un movimiento (fallidos, informes, trámites). */
    private val NOT_MOVEMENT = listOf(
        "no te alcanzo", "rechazad", "fallid", "no fue posible", "no se pudo", "declinad", "no exitos",
        "suman tus gastos", "sumarian tus gastos", "puntaje", "inscribio", "inscribiste", "se ha asignado",
        "asignado llave", "exonerada", "solicitud de credito", "clave virtual", "ha ingresado", "cambio de clave",
        "pendiente de pago", "solicito el pago", "apertura de cuenta", "nuevo dispositivo", "bienvenido", "actualiza tus datos", "recuerda pagar", "proximo pago"
    )

    // ---------- Tipo de movimiento ----------

    private val INCOME = listOf(
        "recibiste", "te envio", "te enviaron", "te llego", "te llegaron", "te transfirio", "te transfirieron",
        "te consigno", "te consignaron", "abono", "abonaron", "consignacion a tu", "consignaron", "transferencia recibida",
        "recibio una transferencia", "recibiste una transferencia", "deposito", "ingreso a tu", "reembolso", "devolucion",
        "pago de nomina", "nomina", "te pagaron", "te pago", "cashback", "te llego plata", "te llego dinero",
        "recibiste plata", "llego plata a tu"
    )
    private val EXPENSE = listOf(
        "pagaste", "compraste", "compra", "transferiste", "enviaste", "pasaste", "retiraste", "retiro", "pago de",
        "pago por", "pago a", "pago en", "debito", "debitamos", "se debito", "cargo", "avance", "realizaste",
        "transferencia", "transfer", "recargaste", "envio de dinero", "giro", "envio exitoso", "tu plata llego",
        "pago exitoso", "compra exitosa", "retiro exitoso", "envio de plata", "el envio", "envio por",
        "realizar un pago", "acabas de realizar", "tu pago por", "pago pse", "pagaste con"
    )

    /** Verbos inequívocos: solo con ellos se acepta un aviso SIN monto (el usuario lo completa). */
    private val STRONG = listOf(
        "pagaste", "compraste", "transferiste", "enviaste", "retiraste", "recibiste", "te envio", "te enviaron",
        "te llego", "envio exitoso", "envio de plata", "tu plata llego", "acabas de realizar", "realizaste",
        "pago exitoso", "compra exitosa", "transferencia recibida", "abono"
    )

    // ---------- Montos ----------

    private val MONEY_SIGN = Regex("""(?:\$|cop|COP)\s?(\d[\d.,]*\d|\d)""")
    private val MONEY_PLAIN = Regex("""(?<![\d*#@/:])(\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{1,2})?|\d+[.,]\d{2})(?![\d/:])""")

    /** "2,000,000.00" | "69.002,48" | "$20.000" | "15000" -> pesos redondeados. */
    fun parseAmount(raw: String): Long? {
        val s = raw.trim().trim('.', ',')
        if (s.isEmpty()) return null
        val lastDot = s.lastIndexOf('.')
        val lastComma = s.lastIndexOf(',')
        val normalized = when {
            lastDot >= 0 && lastComma >= 0 -> {
                val dec = if (lastDot > lastComma) '.' else ','
                val th = if (dec == '.') ',' else '.'
                s.replace(th.toString(), "").replace(dec, '.')
            }
            lastDot >= 0 || lastComma >= 0 -> {
                val sep = if (lastDot >= 0) '.' else ','
                val count = s.count { it == sep }
                val after = s.length - s.lastIndexOf(sep) - 1
                if (count == 1 && after in 1..2) s.replace(sep, '.') else s.replace(sep.toString(), "")
            }
            else -> s
        }
        val v = normalized.toDoubleOrNull() ?: return null
        if (v <= 0 || v > 1e12) return null
        return v.roundToLong()
    }

    private fun findAmount(text: String, from: Int): Long? {
        MONEY_SIGN.find(text, from)?.let { m -> parseAmount(m.groupValues[1])?.let { return it } }
        MONEY_PLAIN.find(text, from)?.let { m -> parseAmount(m.groupValues[1])?.let { return it } }
        if (from > 0) return findAmount(text, 0)
        return null
    }

    // ---------- Banco ----------

    /** Detecta el banco por el texto. Exige que el nombre esté al principio para no confundir publicidad. */
    fun bankFromText(n: String): String? {
        val head = n.take(40)
        return when {
            head.contains("bancolombia") -> "BANCOLOMBIA"
            head.contains("nequi") -> "NEQUI"
            head.contains("daviplata") -> "DAVIPLATA"
            head.contains("davivienda") -> "DAVIVIENDA"
            head.contains("banco de bogota") || n.contains("bbogota") -> "BOGOTA"
            head.startsWith("nu:") || head.startsWith("nu ") || head.contains("nubank") || head.contains("nu colombia") -> "NU"
            head.contains("lulo") -> "LULO"
            else -> null
        }
    }

    // ---------- Comercio / persona ----------

    private val STOP = Regex(
        """\s+(?:el\s+\d|a\s+las\s|con\s|desde\s|por\s|en\s+tu\s|de\s+tu\s|tu\s+cuenta|cuenta\s|fecha|hora\s|ref\b|referencia)|[,;]|\.\s|\.$|\s+\d{1,2}[:/]\d{2}""",
        RegexOption.IGNORE_CASE
    )

    private fun cut(s: String): String? {
        val m = STOP.find(s)
        val r = (if (m != null) s.substring(0, m.range.first) else s).trim().trim('.', '-', ':').trim()
        return r.takeIf { it.length >= 2 }?.take(60)
    }

    /** Nombres en MAYÚSCULAS tras " a " (destinatario), descartando "a la llave", "a tu cuenta"... */
    private val UPPER_AFTER_A = Regex("""\sa\s+([A-ZÁÉÍÓÚÑ][A-ZÁÉÍÓÚÑ0-9*&'.\- ]{2,})""")
    private val UPPER_AFTER_DE = Regex("""\sde\s+([A-ZÁÉÍÓÚÑ][A-ZÁÉÍÓÚÑ0-9*&'.\- ]{2,})""")
    private val AFTER_EN = Regex("""\sen\s+(?!tus?\s|sus?\s|el\s|la\s|los\s|las\s|menos\s)([^\s].{1,80})""", RegexOption.IGNORE_CASE)
    /** "ANA GOMEZ te envió" -> ANA GOMEZ (palabras con mayúscula inicial antes de "te envi"). */
    private val NAME_BEFORE_SENT = Regex("""([A-ZÁÉÍÓÚÑ][\wÁÉÍÓÚÑáéíóúñ]+(?:\s+[A-ZÁÉÍÓÚÑ][\wÁÉÍÓÚÑáéíóúñ]+){0,4})\s+te\s+envi""")
    /** "Transferencia recibida Bancomex, $99,164" -> Bancomex */
    private val RECEIVED_FROM = Regex("""recibida\s+(?:de\s+)?([A-ZÁÉÍÓÚÑ][\w ÁÉÍÓÚÑáéíóúñ.&]{1,40}?)\s*[,.]""")
    private val LLAVE = Regex("""llave\s+(@?[\w.\-]+)""", RegexOption.IGNORE_CASE)

    fun merchant(text: String, type: String): String? {
        val candidates = mutableListOf<String?>()
        if (type == "INCOME") {
            candidates += NAME_BEFORE_SENT.findAll(text).map { it.groupValues[1].trim().take(60) }
                .filter { !Regex("^(Envio|Envío|Hola|Nequi)$", RegexOption.IGNORE_CASE).matches(it) }
            candidates += RECEIVED_FROM.findAll(text).map { cut(it.groupValues[1]) }
            candidates += UPPER_AFTER_DE.findAll(text).map { cut(it.groupValues[1]) }
        } else {
            candidates += AFTER_EN.findAll(text).map { cut(it.groupValues[1]) }
            candidates += UPPER_AFTER_A.findAll(text).map { cut(it.groupValues[1]) }
        }
        val bad = Regex("^(CTA|CUENTA|LA LLAVE|TU|SU|BBOGOTA|NEQUI|BANCOLOMBIA)\\b", RegexOption.IGNORE_CASE)
        candidates.filterNotNull().firstOrNull { !bad.containsMatchIn(it) && it.any(Char::isLetter) }?.let { return it }
        LLAVE.find(text)?.let { return "Llave ${it.groupValues[1].trimEnd('.')}" }
        return null
    }

    // ---------- Fecha dentro del texto ----------

    private val DATE_YMD = Regex("""(20\d{2})[/-](\d{1,2})[/-](\d{1,2})(?:\D{1,12}?(\d{1,2}):(\d{2}))?""")
    private val DATE = Regex("""(\d{1,2})/(\d{1,2})/(\d{2,4})(?:\D{1,12}?(\d{1,2}):(\d{2}))?""")

    fun dateIn(text: String): Long? {
        val ymd = DATE_YMD.find(text)
        val m = ymd ?: DATE.find(text) ?: return null
        val d = m.groupValues[if (ymd != null) 3 else 1].toInt()
        val mo = m.groupValues[2].toInt()
        var y = m.groupValues[if (ymd != null) 1 else 3].toInt()
        if (y < 100) y += 2000
        if (d !in 1..31 || mo !in 1..12 || y !in 2000..2100) return null
        val h = m.groupValues[4].toIntOrNull() ?: 12
        val mi = m.groupValues[5].toIntOrNull() ?: 0
        return Calendar.getInstance(BOGOTA).apply {
            clear()
            set(y, mo - 1, d, h, mi, 0)
        }.timeInMillis
    }

    // ---------- Principal ----------

    /**
     * @param bankHint banco conocido por la app/remitente que generó el mensaje (null = deducirlo del texto).
     * @param ownerTokens palabras del nombre del titular, para reconocer transferencias a sus propias cuentas.
     * @param allowNoAmount true para avisos de apps bancarias que no traen el valor (ej. Nequi "Envío exitoso"):
     *        se devuelve monto 0 y el usuario lo completa.
     */
    fun parse(rawText: String, bankHint: String?, ownerTokens: Set<String> = emptySet(), allowNoAmount: Boolean = false): Parsed? {
        val text = rawText.replace(Regex("\\s+"), " ").trim()
        if (text.length < 8) return null
        val n = norm(text)

        if (OTP.any { n.contains(it) }) return null
        if (ADS.any { n.contains(it) }) return null
        if (NOT_MOVEMENT.any { n.contains(it) }) return null

        val bank = bankHint ?: bankFromText(n) ?: return null

        // Tipo: primero ingresos ("recibiste una transferencia" contiene "transferencia").
        val inc = INCOME.mapNotNull { k -> Regex("\\b${Regex.escape(k)}").find(n)?.range?.first }.minOrNull()
        val exp = EXPENSE.mapNotNull { k -> Regex("\\b${Regex.escape(k)}").find(n)?.range?.first }.minOrNull()
        var type = when {
            inc != null && (exp == null || inc <= exp || n.contains("recibiste")) -> "INCOME"
            exp != null -> "EXPENSE"
            else -> return null
        }
        val verbAt = (if (type == "INCOME") inc else exp) ?: 0

        // Recarga de Nequi desde otro banco = dinero que entra a Nequi (entre mis cuentas).
        var own = false
        if (n.contains("recargaste") && Regex("desde (tu )?(bancolombia|davivienda|banco|cuenta|pse)").containsMatchIn(n)) {
            type = "INCOME"
            own = true
        }

        val amount = findAmount(text, verbAt)
            ?: if (allowNoAmount && STRONG.any { Regex("\\b${Regex.escape(it)}").containsMatchIn(n) }) 0L else return null

        val merchant = merchant(text, type)

        // Transferencia entre cuentas propias.
        if (Regex("""de cta .{0,40} a cta """).containsMatchIn(n)) own = true
        if (merchant != null && ownerTokens.size >= 2) {
            val mt = norm(merchant).split(Regex("[^a-z]+")).filter { it.length > 2 }.toSet()
            if (mt.count { it in ownerTokens } >= 2) own = true
        }
        if (own) type = "TRANSFER"

        return Parsed(amount, type, bank, merchant, dateIn(text))
    }

    /**
     * Sentido del dinero según el texto original: +1 entra a la cuenta, -1 sale, null si no se sabe.
     * Sirve para las transferencias entre cuentas propias (el tipo TRANSFER no dice de qué lado está este banco).
     */
    fun direction(rawText: String): Int? {
        // Si se unieron dos avisos del mismo movimiento, manda el primero.
        val n = norm(rawText.substringBefore("\n\n"))
        val inc = INCOME.mapNotNull { k -> Regex("\\b${Regex.escape(k)}").find(n)?.range?.first }.minOrNull()
        val exp = EXPENSE.mapNotNull { k -> Regex("\\b${Regex.escape(k)}").find(n)?.range?.first }.minOrNull()
        if (n.contains("recargaste") && Regex("desde (tu )?(bancolombia|davivienda|banco|cuenta|pse)").containsMatchIn(n)) return 1
        return when {
            inc != null && (exp == null || inc <= exp || n.contains("recibiste")) -> 1
            exp != null -> -1
            else -> null
        }
    }

    fun ownerTokens(name: String): Set<String> =
        norm(name).split(Regex("[^a-z]+")).filter { it.length > 2 }.toSet()
}
