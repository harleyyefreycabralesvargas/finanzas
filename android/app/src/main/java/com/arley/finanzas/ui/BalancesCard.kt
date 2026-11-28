package com.arley.finanzas.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arley.finanzas.data.BankBalance
import com.arley.finanzas.data.Banks
import com.arley.finanzas.ui.theme.expenseColor
import com.arley.finanzas.ui.theme.incomeColor
import com.arley.finanzas.util.Fmt

internal fun signedMoney(v: Long): String = if (v < 0) "−" + Fmt.money(-v) else Fmt.money(v)

/** Verde si hay plata, rojo si está en negativo. */
@Composable
private fun amountColor(v: Long) = when {
    v > 0 -> incomeColor()
    v < 0 -> expenseColor()
    else -> MaterialTheme.colorScheme.onSurface
}

/**
 * Sección "Tus bancos" del Inicio, para el mes que se está viendo. Cada banco muestra la cuenta que lo explica:
 * queda = lo del mes anterior (en verde) + lo que entró − lo que salió. Solo cuenta lo registrado; la plata
 * se agrega a un banco con Registrar → Ingreso (una sola manera).
 */
@Composable
fun BalancesSection(balances: List<BankBalance>) {
    SectionCard("Tus bancos") {
        if (balances.isEmpty()) {
            Text(
                "Para empezar, registra la plata que tienes en cada banco: Registrar → Ingreso → elige el banco.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text("Total que queda", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val total = balances.sumOf { it.amount }
            Text(signedMoney(total), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = amountColor(total))
            Spacer(Modifier.height(4.dp))
            balances.forEach { b ->
                Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BankDot(b.bank)
                        Spacer(Modifier.width(10.dp))
                        Text(Banks.name(b.bank), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Queda", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(signedMoney(b.amount), fontSize = 19.sp, fontWeight = FontWeight.Bold, color = amountColor(b.amount))
                        }
                    }
                    // La cuenta: Del mes anterior + Entró − Salió = Queda.
                    val small = MaterialTheme.typography.bodySmall
                    val muted = MaterialTheme.colorScheme.onSurfaceVariant
                    if (b.carry != 0L) Row(Modifier.padding(start = 18.dp)) {
                        Text("Del mes anterior ", style = small, color = muted)
                        Text(
                            (if (b.carry >= 0) "+" else "−") + Fmt.money(kotlin.math.abs(b.carry)),
                            style = small, color = amountColor(b.carry), fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(Modifier.padding(start = 18.dp)) {
                        Text("Entró ", style = small, color = muted)
                        Text("+" + Fmt.money(b.inflow), style = small, color = incomeColor())
                        Text("  ·  ", style = small, color = muted)
                        Text("Salió ", style = small, color = muted)
                        Text("−" + Fmt.money(b.outflow), style = small, color = expenseColor())
                    }
                }
            }
        }
        Text(
            "Para meter plata a un banco usa Registrar → Ingreso. Lo que quede pasa al mes siguiente.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}
