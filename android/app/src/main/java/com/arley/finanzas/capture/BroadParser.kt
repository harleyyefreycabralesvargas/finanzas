package com.arley.finanzas.capture

/**
 * Lector "amplio": encuentra POSIBLES movimientos en avisos de cualquier origen (Uber, DiDi, Rappi, tiendas,
 * recargas, facturas...), no solo de bancos. Todo lo que encuentra va a "Por revisar" para que el usuario
 * lo registre u omita; nunca se registra solo. Funciones puras para poder probarlas.
 */
object BroadParser {

    /** Qué tan amplio buscar. NORMAL = solo bancos (lector estricto); AMPLIO = filtra publicidad; TODO = sin filtro de publicidad. */
    enum class Level { NORMAL, AMPLIO, TODO }

    /** Siempre fuera: códigos, claves y avisos que no son plata movida. */
    private val NEVER = listOf(
        "codigo de verificacion", "es tu codigo", "tu codigo es", "clave dinamica", "codigo de seguridad", "codigo otp",
        "no compartas", "contrasena", "token", "rechazad", "fallid", "no fue posible", "no se pudo", "declinad",
        "no te alcanzo", "no exitos", "cancelad"
    )

    /** Publicidad: se salta en AMPLIO. */
    private val ADS = listOf(
        "aplica tyc", "aplican tyc", "tyc", "t&c", "oferta", "descuento", "dcto", "dto", "promo", "llama ya", "pasate",
        "cambiate", "plan exclusivo", "participa", "cupon", "aprovecha", "compra aqui", "compralo", "solicitalo",
        "preaprobado", "pre-aprobado", "pre aprobado", "desembolsalo", "credito de bajo monto", "hasta el", "desde $",
        "hasta $", "gratis", "regalo", "sorteo", "ganador", "premio", "black friday", "cyber", "ultimos dias", "no esperes",
        "haz clic", "click aqui", "deja de recargar", "olvidate de recargar", "por tus recargas"
    )

    private val MONEY_WORDS = listOf(
        "pag", "compr", "transf", "recib", "envi", "retir", "abono", "consign", "cobr", "factur", "debit", "valor",
        "viaje", "pedido", "orden", "recarga", "activaste", "cuota", "total", "monto", "suscripcion", "renovacion",
        "cargo", "reembolso", "devolucion", "propina", "tarifa", "comprobante", "recibo"
    )

    private val INCOME_WORDS = listOf(
        "recibiste", "te envio", "te enviaron", "te llego", "te llegaron", "abono", "abonamos", "consignaron",
        "te pagaron", "te pago", "reembolso", "devolucion", "devolvimos", "cashback", "te transfirieron", "ingreso a tu"
    )

    private val MONEY = Regex("""(?:\$|cop\s?|COP\s?)\s?(\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?)|(\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{1,2})?)\s?(?:cop|pesos)\b""", RegexOption.IGNORE_CASE)
    /** Valor que va justo después de una palabra clave ("Total $12.300", "por valor de $100"). */
    private val KEYED = Regex("""(?:total|valor(?: de)?|monto|pagaste|pagado|cobro|cobramos|cargo|tarifa|precio|por)\s*:?\s*(?:de\s+)?(?:\$|cop)\s?(\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?)""", RegexOption.IGNORE_CASE)

    private fun has(n: String, words: List<String>) = words.any { w -> Regex("\\b${Regex.escape(w)}").containsMatchIn(n) }

    /** Valor del movimiento: el que sigue a "total/valor/pagaste..." y si no, el primero con $ o "pesos". */
    fun amount(text: String): Long? {
        KEYED.findAll(text).mapNotNull { Parser.parseAmount(it.groupValues[1]) }.firstOrNull { it > 0 }?.let { return it }
        return MONEY.findAll(text).mapNotNull { m -> Parser.parseAmount(m.groupValues[1].ifEmpty { m.groupValues[2] }) }.firstOrNull { it > 0 }
    }

    /**
     * @param sourceLabel nombre del origen para mostrar (app "Uber", remitente "DiDi", "Movistar"); se usa como comercio
     *        si el texto no trae uno mejor.
     * @param bankHint banco si se sabe (si no, "OTRO": el usuario elige al registrar).
     */
    fun parse(text: String, sourceLabel: String?, bankHint: String?, level: Level): Parsed? {
        if (level == Level.NORMAL) return null
        val clean = text.replace(Regex("\\s+"), " ").trim()
        if (clean.length < 8) return null
        val n = Parser.norm(clean)
        if (NEVER.any { n.contains(it) }) return null
        if (level == Level.AMPLIO && (ADS.any { n.contains(it) } || n.contains("%"))) return null
        if (!has(n, MONEY_WORDS)) return null
        val amount = amount(clean) ?: return null
        val type = if (has(n, INCOME_WORDS)) "INCOME" else "EXPENSE"
        val merchant = sourceLabel?.trim()?.takeIf { it.isNotEmpty() }?.take(60) ?: Parser.merchant(clean, type)
        val date = Parser.dateIn(clean) ?: EmailParser.spanishDate(clean)?.let { Parser.dateIn(it) }
        return Parsed(amount, type, bankHint ?: "OTRO", merchant, date)
    }

    /**
     * Apps cuyas notificaciones NO se leen nunca en modo amplio: chats, redes, correo (se lee aparte, filtrado)
     * y sistema. Así no se leen conversaciones privadas.
     */
    val SKIP_APPS = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.thunderdog.challegram", "com.facebook.orca",
        "com.facebook.katana", "com.facebook.lite", "com.instagram.android", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
        "com.twitter.android", "com.snapchat.android", "com.discord", "com.google.android.gm", "com.microsoft.office.outlook",
        "com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging", "com.miui.mms",
        "com.android.systemui", "android", "com.android.vending.billing", "com.google.android.youtube", "com.spotify.music",
        "com.google.android.apps.photos", "com.android.chrome", "com.google.android.dialer", "com.android.phone"
    )
}
