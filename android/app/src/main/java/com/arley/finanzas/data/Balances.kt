package com.arley.finanzas.data

import com.arley.finanzas.capture.Parser
import kotlinx.serialization.Serializable

/**
 * Saldo que el usuario escribió para un banco ("hoy tengo esto en Nequi") y cuándo.
 * Ningún banco manda el saldo en sus SMS/notificaciones/correos, así que se calcula desde este punto.
 */
@Serializable
data class BalanceAnchor(val amount: Long, val at: Long)

/**
 * Cuenta de un banco en un mes, que siempre suma: [amount] = [carry] + [inflow] − [outflow].
 * [carry] = lo que quedó de los meses anteriores (pasa en verde al mes siguiente).
 */
data class BankBalance(val bank: String, val carry: Long, val inflow: Long, val outflow: Long, val movements: Int) {
    val amount: Long get() = carry + inflow - outflow
}

object Balances {

    /**
     * Cuánto mueve el saldo del banco del movimiento: gasto resta, ingreso suma; en una transferencia entre
     * cuentas propias el sentido sale del texto original (sin texto, p. ej. manual, no se sabe y no mueve).
     * Solo cuenta lo REGISTRADO (confirmado): la plata se agrega a un banco con Registrar → Ingreso.
     */
    fun delta(tx: TxEntity): Long {
        if (tx.deleted || tx.status != TxStatus.CONFIRMED || tx.amount <= 0) return 0
        return when (tx.type) {
            TxType.EXPENSE -> -tx.amount
            TxType.INCOME -> tx.amount
            TxType.TRANSFER -> (tx.raw?.let { Parser.direction(it) } ?: 0) * tx.amount
            else -> 0
        }
    }

    /**
     * Bancos en el mes [from, to): lo que venía de antes de [from], lo que entró y lo que salió en el mes.
     * [txs] debe traer todo lo anterior a [to].
     */
    fun monthly(txs: List<TxEntity>, from: Long, to: Long): List<BankBalance> =
        txs.filter { it.occurredAt < to && delta(it) != 0L }.groupBy { it.bank }.map { (bank, l) ->
            val (before, month) = l.partition { it.occurredAt < from }
            val d = month.map(::delta)
            BankBalance(bank, before.sumOf(::delta), d.filter { it > 0 }.sum(), -d.filter { it < 0 }.sum(), month.size)
        }

    /** Lo que queda hoy en un banco: todo lo registrado. */
    fun total(txs: List<TxEntity>): Long = txs.sumOf(::delta)
}
