package com.arley.finanzas.capture

import com.arley.finanzas.data.TxDao
import com.arley.finanzas.data.TxEntity
import com.arley.finanzas.data.TxType
import com.arley.finanzas.util.Fmt
import kotlin.math.abs

/** Una sugerencia completa: categoría + concepto + nota, con el motivo para mostrarlo. */
data class Prediction(
    val categoryId: String,
    val conceptId: String?,
    val note: String?,
    val type: String,
    val score: Int,
    val times: Int,
    val reason: String
)

/**
 * Predice cómo registrar un movimiento mirando el historial confirmado:
 * misma llave/cuenta de destino > mismo comercio/persona > mismo valor.
 */
class Predictor(private val txs: TxDao) {

    companion object {
        private val LLAVE = Regex("""llave\s+(@?[\w.\-]+)""", RegexOption.IGNORE_CASE)
        private val CUENTA = Regex("""(?:a la|a tu|a su)\s+(?:cuenta|cta)[^*#\d]{0,15}[*#]?\s*(\d{3,})""", RegexOption.IGNORE_CASE)

        /** Destino del dinero sacado del mensaje original: "LLAVE:@3000000005", "CTA:5678". */
        fun destination(raw: String?, merchant: String?): String? {
            val text = listOfNotNull(raw, merchant).joinToString(" ")
            LLAVE.find(text)?.let { return "LLAVE:" + it.groupValues[1].trimEnd('.').lowercase() }
            CUENTA.find(text)?.let { return "CTA:" + it.groupValues[1] }
            return null
        }

        fun noteKey(n: String?) = n?.trim()?.lowercase()?.replace(Regex("\\s+"), " ")?.takeIf { it.isNotEmpty() }
    }

    suspend fun predict(tx: TxEntity, limit: Int = 4): List<Prediction> {
        val history = txs.history(tx.id)
        if (history.isEmpty()) return emptyList()
        val dest = destination(tx.raw, tx.merchant)
        val mKey = Categorizer.key(tx.merchant)

        data class Acc(var score: Int, var times: Int, var reason: String, var reasonScore: Int, val sample: TxEntity)
        val acc = LinkedHashMap<Triple<String, String?, String?>, Acc>()

        history.forEachIndexed { i, p ->
            val cat = p.categoryId ?: return@forEachIndexed
            var s = 0
            var why = ""
            var whyScore = 0
            fun hit(points: Int, label: String) {
                s += points
                if (points > whyScore) { whyScore = points; why = label }
            }
            if (dest != null && dest == destination(p.raw, p.merchant)) hit(12, "misma llave/cuenta")
            if (mKey != null && mKey == Categorizer.key(p.merchant)) hit(8, "a ${p.merchant}")
            if (tx.amount > 0 && p.amount == tx.amount) hit(if (p.bank == tx.bank) 4 else 3, "mismo valor ${Fmt.money(p.amount)}")
            else if (tx.amount > 0 && abs(p.amount - tx.amount) <= tx.amount / 20) hit(1, "valor parecido")
            if (s == 0) return@forEachIndexed
            if (p.type == tx.type || (tx.type != TxType.INCOME && p.type == TxType.EXPENSE)) s += 1
            s += if (i < 50) 2 else if (i < 300) 1 else 0 // reciente pesa un poco más

            val k = Triple(cat, p.conceptId, noteKey(p.note))
            val a = acc.getOrPut(k) { Acc(0, 0, why, whyScore, p) }
            a.score += s
            a.times++
            if (whyScore > a.reasonScore) { a.reason = why; a.reasonScore = whyScore }
        }

        return acc.entries
            .sortedByDescending { it.value.score }
            .take(limit)
            .map { (k, a) ->
                Prediction(
                    categoryId = k.first, conceptId = k.second, note = a.sample.note?.trim(),
                    type = a.sample.type, score = a.score, times = a.times,
                    reason = (if (a.times > 1) "${a.times} veces · " else "") + a.reason
                )
            }
    }
}
