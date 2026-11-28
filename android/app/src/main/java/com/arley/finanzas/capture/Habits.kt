package com.arley.finanzas.capture

import com.arley.finanzas.data.TxEntity
import com.arley.finanzas.data.TxStatus
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.min

/**
 * Hábitos de gasto: a partir de lo registrado aprende qué pagas seguido (almuerzo, moto, papa...), cuánto,
 * a qué hora y qué días, y propone lo que probablemente vas a pagar AHORA. Funciones puras.
 */
object Habits {

    /** Un gasto frecuente listo para registrar con un toque. */
    data class Habit(
        val key: String,
        val type: String,
        val amount: Long,
        val bank: String,
        val categoryId: String?,
        val conceptId: String?,
        val merchant: String?,
        val note: String?,
        /** Minuto del día típico (0..1439). */
        val minuteOfDay: Int,
        /** Días de la semana en que suele pasar (Calendar.MONDAY..SUNDAY). */
        val weekdays: Set<Int>,
        /** Veces registrado en la ventana analizada. */
        val count: Int,
        /** Veces registrado hoy. */
        val doneToday: Int,
        /** Veces por día que suele pasar los días que pasa (1 = una vez). */
        val perDay: Int,
        /** Qué tan probable es ahora (más alto = más arriba). */
        val score: Double
    ) {
        val pendingToday: Boolean get() = doneToday < perDay
    }

    private const val DAY = 86_400_000L

    /** Clave del hábito: el concepto si hay; si no, categoría + comercio. */
    private fun keyOf(t: TxEntity): String? = when {
        t.conceptId != null -> "c:${t.conceptId}"
        t.categoryId != null && !t.merchant.isNullOrBlank() -> "m:${t.categoryId}:${Parser.norm(t.merchant)}"
        else -> null
    }

    private fun <T> mode(xs: List<T>): T = xs.groupingBy { it }.eachCount().maxByOrNull { it.value }!!.key

    /**
     * @param history movimientos (se usan los registrados de los últimos [days] días).
     * @param now momento actual (ms).
     * @param minCount veces mínimas para considerarlo hábito.
     */
    fun suggest(history: List<TxEntity>, now: Long, days: Int = 60, minCount: Int = 3): List<Habit> {
        val tz = Parser.BOGOTA
        fun cal(ms: Long) = Calendar.getInstance(tz).apply { timeInMillis = ms }
        val nowCal = cal(now)
        val today = nowCal.get(Calendar.DAY_OF_WEEK)
        val nowMinute = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)
        val startOfToday = (cal(now).apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }).timeInMillis
        val from = now - days * DAY

        val recent = history.filter {
            !it.deleted && it.status == TxStatus.CONFIRMED && it.amount > 0 && it.type != "TRANSFER" &&
                it.occurredAt in from..now
        }
        return recent.groupBy { keyOf(it) }.filterKeys { it != null }.mapNotNull { (key, l) ->
            if (l.size < minCount) return@mapNotNull null
            val cals = l.map { cal(it.occurredAt) }
            val minutes = cals.map { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }.sorted()
            val typicalMinute = minutes[minutes.size / 2]
            val byWeekday = cals.groupingBy { it.get(Calendar.DAY_OF_WEEK) }.eachCount()
            val distinctDays = cals.map { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) }.toSet().size
            // Días "suyos": los que concentran al menos la mitad del promedio por día de la semana.
            val avg = l.size / 7.0
            val weekdays = byWeekday.filterValues { it >= avg * 0.5 && it >= 1 }.keys
            val perDay = maxOf(1, Math.round(l.size.toDouble() / distinctDays).toInt())
            val doneToday = l.count { it.occurredAt >= startOfToday }

            // Probabilidad ahora: qué tanto pasa este día de la semana × qué tan cerca estamos de su hora.
            val dayShare = (byWeekday[today] ?: 0).toDouble() / l.size          // 0..1
            val diff = abs(nowMinute - typicalMinute)
            val timeScore = 1.0 - min(diff, 360) / 360.0                          // 1 en su hora, 0 a 6 h o más
            val frequency = min(1.0, l.size / days.toDouble() * 2)                // los más seguidos pesan más
            // La hora solo cuenta si hoy es uno de sus días (la moto del miércoles no sale el jueves por ser las 7 a. m.).
            val itsDay = today in weekdays
            var score = dayShare * 3 + (if (itsDay) timeScore * 2 else 0.0) + frequency
            if (!itsDay) score -= 2
            if (doneToday >= perDay) score -= 6                                   // ya hecho hoy: al final

            val last = l.maxByOrNull { it.occurredAt }!!
            Habit(
                key = key!!, type = mode(l.map { it.type }), amount = mode(l.map { it.amount }), bank = mode(l.map { it.bank }),
                categoryId = mode(l.map { it.categoryId }), conceptId = last.conceptId, merchant = last.merchant,
                note = l.mapNotNull { it.note }.takeIf { it.isNotEmpty() }?.let { mode(it) },
                minuteOfDay = typicalMinute, weekdays = weekdays, count = l.size, doneToday = doneToday,
                perDay = perDay, score = score
            )
        }.sortedByDescending { it.score }
    }

    /** "L-V", "miércoles", "lun, mié, vie", "todos los días". */
    fun weekdaysLabel(days: Set<Int>): String {
        val names = mapOf(
            Calendar.MONDAY to "lun", Calendar.TUESDAY to "mar", Calendar.WEDNESDAY to "mié", Calendar.THURSDAY to "jue",
            Calendar.FRIDAY to "vie", Calendar.SATURDAY to "sáb", Calendar.SUNDAY to "dom"
        )
        val full = mapOf(
            Calendar.MONDAY to "lunes", Calendar.TUESDAY to "martes", Calendar.WEDNESDAY to "miércoles", Calendar.THURSDAY to "jueves",
            Calendar.FRIDAY to "viernes", Calendar.SATURDAY to "sábados", Calendar.SUNDAY to "domingos"
        )
        val weekdays = setOf(Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY)
        return when {
            days.size == 7 -> "todos los días"
            days == weekdays -> "L-V"
            days.size == 1 -> full[days.first()]!!
            else -> listOf(Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY)
                .filter { it in days }.joinToString(", ") { names[it]!! }
        }
    }
}
