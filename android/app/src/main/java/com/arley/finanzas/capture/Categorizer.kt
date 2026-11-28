package com.arley.finanzas.capture

import com.arley.finanzas.data.Defaults
import com.arley.finanzas.data.RuleDao
import com.arley.finanzas.data.TxType

data class Suggestion(val categoryId: String, val conceptId: String?, val learned: Boolean)

/** Sugiere categoría: primero lo aprendido del usuario, luego palabras clave de comercios colombianos. */
class Categorizer(private val rules: RuleDao) {

    companion object {
        /** Clave estable de comercio: letras/dígitos en mayúscula, primeras 3 palabras. "EXITO CALLE 80" -> "EXITO CALLE 80". */
        fun key(merchant: String?): String? {
            if (merchant.isNullOrBlank()) return null
            val words = Parser.norm(merchant).uppercase()
                .replace(Regex("[^A-Z0-9@ ]"), " ")
                .split(' ').filter { it.isNotBlank() }
            return words.take(3).joinToString(" ").takeIf { it.length >= 2 }
        }

        private val KEYWORDS: List<Pair<String, List<String>>> = listOf(
            "c-mercado" to listOf("exito", "carulla", "jumbo", "olimpica", " d1 ", "tiendas d1", " ara ", "isimo", "makro",
                "pricesmart", "surtimax", "super", "mercado", "tiendas", "fruver", "colsubsidio", "zapatoca", "merkepaisa"),
            "c-comida" to listOf("rappi", "ifood", "didi food", "mcdonald", "burger", "kfc", "frisby", "crepes", "corral",
                "juan valdez", "tostao", "starbucks", "domino", "papa john", "pizza", "restaurante", "rest ", "panaderia",
                "cafe", "subway", "wok", "presto", "sandwich", "helado", "oxxo"),
            "c-transporte" to listOf("uber", "didi", "cabify", "indriver", "beat", "picap", "terpel", "primax", "esso",
                "texaco", "biomax", "mobil", "gasolina", "eds ", "parqueadero", "peaje", "transmilenio", "tullave",
                "metro de medellin", "civica", "sitp", "soat", "taxi"),
            "c-servicios" to listOf("epm", "enel", "codensa", "vanti", "gas natural", "acueducto", "aguas", "air-e",
                "afinia", "celsia", "essa", "emcali", "triple a", "energia", "servicios publicos"),
            "c-celular" to listOf("claro", "movistar", "tigo", "wom", "etb", "virgin", "une ", "internet", "recarga"),
            "c-suscripciones" to listOf("netflix", "spotify", "disney", "hbo", "max ", "prime video", "amazon prime",
                "youtube", "apple.com", "icloud", "google", "anthropic", "claude", "openai", "chatgpt", "microsoft",
                "xbox", "playstation", "steam", "crunchyroll", "paramount", "deezer", "canva", "adobe"),
            "c-salud" to listOf("farmatodo", "cruz verde", "drogueria", "farmacia", "pasteur", "locatel", "eps",
                "clinica", "hospital", "laboratorio", "colsanitas", "sura", "odontolog", "medic"),
            "c-entretenimiento" to listOf("cine", "cinemark", "cinecolombia", "procinal", "tuboleta", "eticket",
                "bar ", "discoteca", "wplay", "rushbet", "betplay", "juego"),
            "c-personal" to listOf("falabella", "zara", "h&m", "koaj", "arturo calle", "studio f", "adidas", "nike",
                "tennis", "peluqueria", "barberia", "spa", "flamingo", "pat primo", "totto"),
            "c-educacion" to listOf("universidad", "colegio", "platzi", "udemy", "coursera", "libreria", "panamericana",
                "icetex", "matricula"),
            "c-deudas" to listOf("tarjeta de credito", "pago tc", "credito", "cuota", "prestamo", "addi", "sistecredito"),
            "c-hogar" to listOf("arriendo", "administracion", "homecenter", "easy", "ikea", "tugo", "jamar", "ferreteria")
        )
    }

    suspend fun suggest(merchant: String?, type: String): Suggestion {
        when (type) {
            TxType.TRANSFER -> return Suggestion(Defaults.OWN_TRANSFER, null, false)
        }
        key(merchant)?.let { k -> rules.get(k)?.let { return Suggestion(it.categoryId, it.conceptId, true) } }
        if (type == TxType.INCOME) return Suggestion(Defaults.OTHER_INCOME, null, false)
        val m = " " + Parser.norm(merchant ?: "") + " "
        for ((cat, words) in KEYWORDS) if (words.any { m.contains(it) }) return Suggestion(cat, null, false)
        return Suggestion(Defaults.OTHER_EXPENSE, null, false)
    }
}
