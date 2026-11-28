package com.arley.finanzas.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

object Fmt {
    private val CO = Locale("es", "CO")
    val TZ: TimeZone = TimeZone.getTimeZone("America/Bogota")

    private val num = NumberFormat.getIntegerInstance(CO)

    /**
     * Modo privado de la interfaz (Ajustes > Personalizar interfaz > Ocultar montos).
     * Es estado de Compose: las pantallas que muestran montos se redibujan solas al cambiarlo.
     */
    var maskAmounts: Boolean by androidx.compose.runtime.mutableStateOf(false)

    /** Monto para mostrar en pantalla (respeta el modo privado). */
    fun money(v: Long): String = if (maskAmounts) "$ •••••" else moneyRaw(v)

    /** Monto real: avisos, exportaciones y campos de edición. */
    fun moneyRaw(v: Long): String = "$" + num.format(v)
    fun signed(v: Long, positive: Boolean): String = (if (positive) "+" else "−") + money(v)

    private fun fmt(p: String) = SimpleDateFormat(p, CO).apply { timeZone = TZ }

    fun time(ms: Long): String = fmt("h:mm a").format(Date(ms))
    fun dateTime(ms: Long): String = fmt("d MMM yyyy, h:mm a").format(Date(ms))
    fun shortDateTime(ms: Long): String = fmt("d MMM, h:mm a").format(Date(ms))
    fun dayHeader(ms: Long): String {
        val today = dayKey(System.currentTimeMillis())
        return when (dayKey(ms)) {
            today -> "Hoy"
            today - 1 -> "Ayer"
            else -> fmt("EEEE d 'de' MMMM").format(Date(ms)).replaceFirstChar { it.uppercase() }
        }
    }

    /** Días desde epoch en hora de Colombia. */
    fun dayKey(ms: Long): Long = Math.floorDiv(ms + TZ.getOffset(ms), 86_400_000L)

    fun ago(ms: Long): String {
        if (ms <= 0) return "nunca"
        val d = (System.currentTimeMillis() - ms) / 1000
        return when {
            d < 60 -> "hace un momento"
            d < 3600 -> "hace ${d / 60} min"
            d < 86400 -> "hace ${d / 3600} h"
            else -> "hace ${d / 86400} días"
        }
    }

    // ---------- Meses ----------

    data class Month(val year: Int, val month: Int) {
        fun start(): Long = Calendar.getInstance(TZ).apply { clear(); set(year, month - 1, 1, 0, 0, 0) }.timeInMillis
        fun end(): Long = shift(1).start()
        fun shift(d: Int): Month {
            val c = Calendar.getInstance(TZ).apply { clear(); set(year, month - 1 + d, 1) }
            return Month(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
        }
        fun label(): String {
            val names = listOf("Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto",
                "Septiembre", "Octubre", "Noviembre", "Diciembre")
            return "${names[month - 1]} $year"
        }
        fun days(): Int = Calendar.getInstance(TZ).apply { clear(); set(year, month - 1, 1) }.getActualMaximum(Calendar.DAY_OF_MONTH)

        companion object {
            fun current(): Month {
                val c = Calendar.getInstance(TZ)
                return Month(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
            }
        }
    }

    fun dayOfMonth(ms: Long): Int = Calendar.getInstance(TZ).apply { timeInMillis = ms }.get(Calendar.DAY_OF_MONTH)

    /** Lee "45.900" / "45900" / "45,900" escrito por el usuario. */
    fun parseInput(s: String): Long? = s.filter { it.isDigit() }.takeIf { it.isNotEmpty() }?.toLongOrNull()
}
