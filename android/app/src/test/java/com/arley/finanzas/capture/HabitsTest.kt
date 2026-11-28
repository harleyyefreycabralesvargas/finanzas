package com.arley.finanzas.capture

import com.arley.finanzas.data.TxEntity
import com.arley.finanzas.data.TxStatus
import com.arley.finanzas.data.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class HabitsTest {
    private var n = 0
    private fun at(y: Int, m: Int, d: Int, h: Int, mi: Int) =
        Calendar.getInstance(Parser.BOGOTA).apply { clear(); set(y, m - 1, d, h, mi) }.timeInMillis
    private fun tx(amount: Long, ms: Long, concept: String, bank: String = "NEQUI", status: String = TxStatus.CONFIRMED) =
        TxEntity(id = "t${n++}", amount = amount, type = TxType.EXPENSE, bank = bank, categoryId = "c-comida", conceptId = concept,
            occurredAt = ms, status = status, source = "SMS", updatedAt = 0)

    /** Septiembre-octubre 2026: almuerzo L-V 1:30 p. m.; moto solo los miércoles (pico y placa) 7:30 a. m. */
    private fun history(): List<TxEntity> {
        val l = mutableListOf<TxEntity>()
        val c = Calendar.getInstance(Parser.BOGOTA).apply { clear(); set(2026, 8, 1) }
        while (c.get(Calendar.MONTH) < 9 || c.get(Calendar.DAY_OF_MONTH) < 14) {
            val y = c.get(Calendar.YEAR); val m = c.get(Calendar.MONTH) + 1; val d = c.get(Calendar.DAY_OF_MONTH)
            val dow = c.get(Calendar.DAY_OF_WEEK)
            if (dow in Calendar.MONDAY..Calendar.FRIDAY) l += tx(15_000, at(y, m, d, 13, 25 + (d % 10)), "almuerzo", "BANCOLOMBIA")
            if (dow == Calendar.WEDNESDAY) l += tx(5_000, at(y, m, d, 7, 30), "moto")
            c.add(Calendar.DAY_OF_MONTH, 1)
        }
        return l
    }

    @Test fun lunchTopAtNoonOnWeekday() {
        // Miércoles 14 de octubre de 2026, 1:10 p. m.
        val now = at(2026, 10, 14, 13, 10)
        val s = Habits.suggest(history(), now)
        val lunch = s.first()
        assertEquals("c:almuerzo", lunch.key)
        assertEquals(15_000L, lunch.amount); assertEquals("BANCOLOMBIA", lunch.bank)
        assertEquals("L-V", Habits.weekdaysLabel(lunch.weekdays))
        assertTrue(lunch.minuteOfDay in 13 * 60 + 25..13 * 60 + 35)
        assertTrue(lunch.pendingToday)
    }

    @Test fun motoOnlyWednesdays() {
        val wedMorning = at(2026, 10, 14, 7, 20)
        val moto = Habits.suggest(history(), wedMorning).first()
        assertEquals("c:moto", moto.key); assertEquals("miércoles", Habits.weekdaysLabel(moto.weekdays))
        // Un jueves por la mañana la moto no va primero.
        val thuMorning = at(2026, 10, 15, 7, 20)
        assertFalse(Habits.suggest(history(), thuMorning).first().key == "c:moto")
    }

    @Test fun doneTodayGoesToBottom() {
        val now = at(2026, 10, 14, 13, 50)
        val h = history() + tx(15_000, at(2026, 10, 14, 13, 40), "almuerzo", "BANCOLOMBIA")
        val s = Habits.suggest(h, now)
        val lunch = s.first { it.key == "c:almuerzo" }
        assertFalse(lunch.pendingToday)
        assertEquals("c:almuerzo", s.last().key)
    }

    @Test fun ignoresPendingAndFewOccurrences() {
        val now = at(2026, 10, 14, 13, 10)
        val few = listOf(tx(9_000, at(2026, 10, 1, 9, 0), "uno"), tx(9_000, at(2026, 10, 2, 9, 0), "uno"))
        val pending = (1..5).map { tx(7_000, at(2026, 10, it, 9, 0), "pend", status = TxStatus.PENDING) }
        assertTrue(Habits.suggest(few + pending, now).isEmpty())
    }
}
