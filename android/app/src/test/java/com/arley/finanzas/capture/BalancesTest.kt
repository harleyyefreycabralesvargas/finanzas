package com.arley.finanzas.capture

import com.arley.finanzas.data.BalanceAnchor
import com.arley.finanzas.data.Balances
import com.arley.finanzas.data.TxEntity
import com.arley.finanzas.data.TxStatus
import com.arley.finanzas.data.TxType
import org.junit.Assert.assertEquals
import org.junit.Test

class BalancesTest {
    private var n = 0
    private fun tx(bank: String, amount: Long, type: String, at: Long, raw: String? = null, status: String = TxStatus.CONFIRMED, deleted: Boolean = false) =
        TxEntity(id = "t${n++}", amount = amount, type = type, bank = bank, occurredAt = at, status = status, source = "SMS", raw = raw, deleted = deleted, updatedAt = 0)

    @Test fun directionOfTransfers() {
        assertEquals(-1, Parser.direction("Bancolombia: NOMBRE, transferiste \$150,000.00 a la llave @nequihar3005 desde tu cuenta *5953 a NOMBRE USUARIO APELLIDO el 24/09/26"))
        assertEquals(1, Parser.direction("Nequi: Recibiste \$100000 de NOMBRE USUARIO APELLIDO desde Bancolombia el 30/09/2026 a las 10:03."))
        assertEquals(1, Parser.direction("Recargaste \$50.000 desde Bancolombia a tu Nequi"))
        assertEquals(1, Parser.direction("Envío. ANA GOMEZ te envió 1, ¡lo mejor!"))
        assertEquals(-1, Parser.direction("Tu plata llegó con éxito. Envío exitoso"))
        assertEquals(null, Parser.direction("Hola"))
    }

    @Test fun monthlyCarriesWhatWasLeft() {
        val oct = 1_000L; val nov = 2_000L; val dec = 3_000L
        val txs = listOf(
            tx("NEQUI", 150_000, TxType.INCOME, 900),                             // septiembre
            tx("NEQUI", 50_469, TxType.INCOME, 1_100),
            tx("NEQUI", 33_250, TxType.EXPENSE, 1_200),
            tx("NEQUI", 11_000, TxType.INCOME, 1_300, status = TxStatus.PENDING), // por revisar: no cuenta hasta registrarlo
            tx("NEQUI", 5_000, TxType.EXPENSE, 1_400, status = TxStatus.SKIPPED),
            tx("NEQUI", 7_000, TxType.EXPENSE, 1_500, deleted = true),
            tx("BANCOLOMBIA", 100_000, TxType.TRANSFER, 1_600, raw = "Bancolombia: NOMBRE, transferiste \$100,000.00 a la llave @nequihar3005"),
            tx("NEQUI", 100_000, TxType.TRANSFER, 1_601, raw = "Nequi: Recibiste \$100000 de NOMBRE APELLIDO desde Bancolombia"),
            tx("NEQUI", 20_000, TxType.EXPENSE, 2_500)                            // noviembre
        )
        val o = Balances.monthly(txs.filter { it.occurredAt < nov }, oct, nov).associateBy { it.bank }
        val n = o["NEQUI"]!!
        assertEquals(150_000L, n.carry); assertEquals(150_469L, n.inflow); assertEquals(33_250L, n.outflow)
        assertEquals(267_219L, n.amount)
        assertEquals(-100_000L, o["BANCOLOMBIA"]!!.amount)
        // Noviembre arranca con lo que quedó en octubre.
        val nv = Balances.monthly(txs, nov, dec).associateBy { it.bank }["NEQUI"]!!
        assertEquals(267_219L, nv.carry); assertEquals(0L, nv.inflow); assertEquals(20_000L, nv.outflow); assertEquals(247_219L, nv.amount)
        assertEquals(247_219L, Balances.total(txs.filter { it.bank == "NEQUI" }))
    }
}
