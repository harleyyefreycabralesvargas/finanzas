package com.arley.finanzas.capture

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Reglas de lectura que el usuario agrega a mano (Ajustes > Reglas de lectura), guardadas en un archivo
 * local `reglas.json` que se puede exportar, editar y volver a cargar. Se aplican ANTES del lector incluido.
 *
 * La expresión regular puede usar grupos con nombre:
 *  - (?<monto>...)  valor del movimiento (obligatorio salvo en reglas de tipo IGNORAR)
 *  - (?<quien>...)  comercio o persona
 *  - (?<llave>...)  llave/cuenta destino (para que la app aprenda a quién le pagas)
 *  - (?<fecha>...)  fecha "dd/mm/aaaa hh:mm" o "5 de octubre de 2026 a las 8:50 p.m."
 * Sin grupo "monto" se toma el primer valor que aparezca en el texto.
 */
@Serializable
data class CustomRule(
    val id: String,
    @SerialName("nombre") val name: String,
    @SerialName("activa") val enabled: Boolean = true,
    /** TODOS | SMS | NOTIFICACION | CORREO */
    @SerialName("origen") val origin: String = ORIGIN_ALL,
    /** Parte del remitente: número del SMS, paquete de la app o dirección de correo. Vacío = cualquiera. */
    @SerialName("remitente") val sender: String = "",
    /** Texto que debe contener el mensaje (sin importar tildes ni mayúsculas). Vacío = no se exige. */
    @SerialName("contiene") val contains: String = "",
    @SerialName("regex") val regex: String = "",
    /** GASTO | INGRESO | ENTRE_CUENTAS | IGNORAR */
    @SerialName("tipo") val type: String = TYPE_EXPENSE,
    /** NEQUI, BANCOLOMBIA, ... o vacío = el del remitente (OTRO si no se sabe). */
    @SerialName("banco") val bank: String = "",
    @SerialName("categoria") val categoryId: String? = null,
    @SerialName("concepto") val conceptId: String? = null
) {
    companion object {
        const val ORIGIN_ALL = "TODOS"
        const val ORIGIN_SMS = "SMS"
        const val ORIGIN_NOTIFICATION = "NOTIFICACION"
        const val ORIGIN_EMAIL = "CORREO"
        const val TYPE_EXPENSE = "GASTO"
        const val TYPE_INCOME = "INGRESO"
        const val TYPE_TRANSFER = "ENTRE_CUENTAS"
        const val TYPE_IGNORE = "IGNORAR"
    }
}

@Serializable
data class RulesFile(
    @SerialName("version") val version: Int = 1,
    @SerialName("reglas") val rules: List<CustomRule> = emptyList()
)

object CustomRules {

    val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    fun decode(text: String): RulesFile = json.decodeFromString(RulesFile.serializer(), text)
    fun encode(file: RulesFile): String = json.encodeToString(RulesFile.serializer(), file)

    /** Qué pasó al aplicar las reglas a un mensaje. */
    sealed interface Outcome {
        /** Ninguna regla aplica: sigue el lector incluido. */
        data object NoMatch : Outcome
        /** Una regla IGNORAR coincidió: el mensaje no es un movimiento. */
        data class Ignored(val rule: CustomRule) : Outcome
        data class Matched(val rule: CustomRule, val parsed: Parsed) : Outcome
    }

    /** Origen del mensaje a partir del "origin" de la bitácora ("SMS:85540", "APP:com.nequi...", "MAIL:x@y.com"). */
    fun originKind(origin: String): String = when {
        origin.startsWith("SMS:") -> CustomRule.ORIGIN_SMS
        origin.startsWith("APP:") -> CustomRule.ORIGIN_NOTIFICATION
        origin.startsWith("MAIL:") -> CustomRule.ORIGIN_EMAIL
        else -> CustomRule.ORIGIN_ALL
    }

    /** Valida una regla. Devuelve el error en español o null si está bien. */
    fun validate(r: CustomRule): String? {
        if (r.name.isBlank()) return "Ponle un nombre a la regla."
        if (r.regex.isBlank() && r.contains.isBlank() && r.sender.isBlank()) return "Escribe al menos el texto que debe contener, el remitente o una expresión regular."
        if (r.regex.isNotBlank()) {
            try { Regex(r.regex, RegexOption.IGNORE_CASE) } catch (e: Exception) {
                return "La expresión regular no es válida: ${e.message?.lineSequence()?.firstOrNull()}"
            }
        }
        return null
    }

    private fun matchesFilters(r: CustomRule, text: String, origin: String, sender: String): Boolean {
        if (!r.enabled) return false
        if (r.origin != CustomRule.ORIGIN_ALL && r.origin != originKind(origin)) return false
        if (r.sender.isNotBlank() && !sender.contains(r.sender.trim(), ignoreCase = true)) return false
        if (r.contains.isNotBlank() && !Parser.norm(text).contains(Parser.norm(r.contains.trim()))) return false
        return true
    }

    private fun group(m: MatchResult, name: String): String? =
        try { m.groups[name]?.value?.trim()?.takeIf { it.isNotEmpty() } } catch (_: IllegalArgumentException) { null }

    private val MONEY = Regex("""\$?\s?(\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?)""")

    /**
     * Aplica las reglas en orden; gana la primera que coincide.
     * @param sender número del SMS, paquete de la app o correo del remitente.
     * @param bankHint banco conocido por el remitente (si la regla no fija uno).
     */
    fun apply(rules: List<CustomRule>, text: String, origin: String, sender: String, bankHint: String?): Outcome {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        for (r in rules) {
            if (!matchesFilters(r, clean, origin, sender)) continue
            val m = if (r.regex.isNotBlank()) {
                val re = try { Regex(r.regex, RegexOption.IGNORE_CASE) } catch (_: Exception) { continue }
                re.find(clean) ?: continue
            } else null
            if (r.type == CustomRule.TYPE_IGNORE) return Outcome.Ignored(r)

            val amount = (m?.let { group(it, "monto") } ?: MONEY.find(clean)?.groupValues?.get(1))
                ?.let { Parser.parseAmount(it.replace("$", "").trim()) } ?: continue
            val llave = m?.let { group(it, "llave") }
            val who = m?.let { group(it, "quien") } ?: llave?.let { "Llave $it" }
            val date = m?.let { group(it, "fecha") }?.let { f -> Parser.dateIn(f) ?: EmailParser.spanishDate(f)?.let { Parser.dateIn(it) } }
            val type = when (r.type) {
                CustomRule.TYPE_INCOME -> "INCOME"
                CustomRule.TYPE_TRANSFER -> "TRANSFER"
                else -> "EXPENSE"
            }
            val bank = r.bank.trim().uppercase().ifEmpty { bankHint ?: "OTRO" }
            return Outcome.Matched(r, Parsed(amount, type, bank, who?.take(60), date, r.categoryId, r.conceptId))
        }
        return Outcome.NoMatch
    }

    /** Ejemplos que se cargan la primera vez para que el usuario vea cómo se escriben. Vienen desactivados. */
    val EXAMPLES = listOf(
        CustomRule(
            id = "ejemplo-recibido",
            name = "Ejemplo: \"Recibiste 50.000 de PEPITO\"",
            enabled = false,
            regex = """Recibiste \$?(?<monto>[\d.,]+) de (?<quien>[A-ZÁÉÍÓÚÑ ]+)""",
            type = CustomRule.TYPE_INCOME
        ),
        CustomRule(
            id = "ejemplo-ignorar",
            name = "Ejemplo: ignorar avisos de \"saldo disponible\"",
            enabled = false,
            contains = "tu saldo disponible es",
            type = CustomRule.TYPE_IGNORE
        )
    )

    /** Cómo busca la app los movimientos (se muestra en la pantalla de reglas). */
    val BUILT_IN_HELP: List<Pair<String, String>> = listOf(
        "Bancos que reconoce" to "Nequi, Bancolombia, Daviplata, Davivienda, Nu, Lulo Bank y Banco de Bogotá (por el remitente del SMS, la app que notifica o el correo).",
        "Gasto" to "Palabras como pagaste, compraste, transferiste, enviaste, retiraste, compra, débito, pago exitoso, envío exitoso…",
        "Ingreso" to "Palabras como recibiste, te envió, te llegó, abono, consignación, transferencia recibida, nómina, reembolso…",
        "Valor" to "El primer valor después de esa palabra: \$15,000.00 · 69.002,48 · \$ 15.000 · 7.000.",
        "Comercio o persona" to "Lo que va después de \"en …\" (compras) o el NOMBRE EN MAYÚSCULAS después de \"a …\" / \"de …\"; si no hay, la llave (@alias o número).",
        "Fecha" to "\"el 28/09/26 a las 13:32\", \"2026-09-21 13:24\", \"5 de octubre de 2026 a las 8:50 p.m.\"; si no trae, la hora en que llegó.",
        "Se ignoran" to "Códigos de verificación, publicidad (oferta, descuento, preaprobado…), pagos rechazados o fallidos, extractos, cambios de clave.",
        "Entre tus cuentas" to "Si el nombre del destino coincide con tu nombre (Ajustes > Tu nombre) o si sale de una cuenta y entra a otra tuya por el mismo valor en 30 minutos.",
        "Correos" to EmailParser.SENDERS.keys.joinToString(" · ")
    )
}
