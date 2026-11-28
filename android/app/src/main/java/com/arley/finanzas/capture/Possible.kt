package com.arley.finanzas.capture

import java.util.UUID

/**
 * Movimientos "POSIBLES": detectados por el lector amplio ([BroadParser]) en avisos que no son de un banco.
 * No hay columna propia en la base (no se toca el esquema ni el servidor): la marca va como primera línea de `raw`:
 * `@@POSIBLE|<origen>|<nombre>@@` y se quita al mostrar el mensaje original.
 */
object Possible {
    data class Info(val origin: String, val label: String, val text: String)

    private val HEADER = Regex("""^@@POSIBLE\|([^|\n]*)\|([^@\n]*)@@\n?""")

    fun wrap(origin: String, label: String, text: String): String =
        "@@POSIBLE|${origin.replace('|', '/').replace('\n', ' ')}|${label.replace('|', '/').replace('@', ' ').replace('\n', ' ')}@@\n$text"

    /** null si [raw] no es de un movimiento posible. */
    fun parse(raw: String?): Info? {
        if (raw == null) return null
        val m = HEADER.find(raw) ?: return null
        return Info(m.groupValues[1], m.groupValues[2], raw.substring(m.range.last + 1))
    }

    fun isPossible(raw: String?): Boolean = raw != null && raw.startsWith("@@POSIBLE|")

    /** Mensaje original sin la marca. */
    fun cleanRaw(raw: String?): String? = parse(raw)?.text ?: raw

    /** Nombre legible del origen de un SMS por su texto ("Movistar", "Uber"...), o null. */
    fun labelFromText(text: String): String? {
        val n = Parser.norm(text)
        val names = listOf(
            "movistar" to "Movistar", "claro" to "Claro", "tigo" to "Tigo", "wom" to "WOM", "etb" to "ETB",
            "uber" to "Uber", "didi" to "DiDi", "rappi" to "Rappi", "cabify" to "Cabify", "indriver" to "inDrive",
            "mercado libre" to "Mercado Libre", "amazon" to "Amazon", "netflix" to "Netflix", "spotify" to "Spotify",
            "exito" to "Éxito", "d1" to "D1", "ara" to "Ara", "falabella" to "Falabella", "epm" to "EPM", "codensa" to "Enel",
            "enel" to "Enel", "vanti" to "Vanti", "acueducto" to "Acueducto", "efecty" to "Efecty", "baloto" to "Baloto",
            "sured" to "Su Red", "gane" to "Gane", "pse" to "PSE", "rappipay" to "RappiPay"
        )
        return names.firstOrNull { (k, _) -> Regex("\\b${Regex.escape(k)}\\b").containsMatchIn(n) }?.second
    }

    /** Frase distintiva del texto: 2 a 4 palabras seguidas, sin números ni signos. */
    fun distinctivePhrase(text: String): String {
        val n = Parser.norm(text).replace(Regex("\\s+"), " ")
        val phrases = Regex("[a-z]{3,}(?: [a-z]{3,}){1,3}").findAll(n).map { it.value }.toList()
        phrases.maxByOrNull { it.length }?.let { return it }
        return Regex("[a-z]{4,}").findAll(n).map { it.value }.maxByOrNull { it.length } ?: ""
    }

    /** Regla IGNORAR para "Omitir siempre este tipo". Null si no hay origen o frase con qué filtrar. */
    fun skipRule(info: Info): CustomRule? {
        val origin = info.origin
        val (kind, sender) = when {
            origin.startsWith("APP:") -> CustomRule.ORIGIN_NOTIFICATION to origin.removePrefix("APP:")
            origin.startsWith("SMS-APP:") -> CustomRule.ORIGIN_SMS to origin.removePrefix("SMS-APP:")
            origin.startsWith("SMS:") -> CustomRule.ORIGIN_SMS to origin.removePrefix("SMS:")
            origin.startsWith("MAIL:") -> CustomRule.ORIGIN_EMAIL to origin.removePrefix("MAIL:")
            else -> return null
        }
        val phrase = distinctivePhrase(info.text)
        if (sender.isBlank() && phrase.isBlank()) return null
        return CustomRule(
            id = "omitir-" + UUID.randomUUID().toString().take(8),
            name = "Ignorar: ${info.label}",
            enabled = true,
            origin = kind,
            sender = sender,
            contains = phrase,
            type = CustomRule.TYPE_IGNORE
        )
    }
}
