package com.arley.finanzas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arley.finanzas.data.Accents
import com.arley.finanzas.data.Banks
import com.arley.finanzas.data.HomeSections
import com.arley.finanzas.data.UiSettings
import com.arley.finanzas.data.CategoryEntity
import com.arley.finanzas.data.ConceptEntity
import com.arley.finanzas.data.TxEntity
import com.arley.finanzas.data.TxStatus
import com.arley.finanzas.data.TxType
import com.arley.finanzas.ui.theme.Warn
import com.arley.finanzas.ui.theme.expenseColor
import com.arley.finanzas.ui.theme.incomeColor
import com.arley.finanzas.util.Fmt

data class CatTotal(val cat: CategoryEntity?, val total: Long, val count: Int, val concepts: List<Pair<String, Long>>)

fun categoryTotals(txs: List<TxEntity>, cats: List<CategoryEntity>, concepts: List<ConceptEntity>, kind: String): List<CatTotal> {
    val byId = cats.associateBy { it.id }
    val conById = concepts.associateBy { it.id }
    val list = txs.filter { it.type == kind }.groupBy { it.categoryId }.map { (id, l) ->
        val cons = l.filter { it.conceptId != null }.groupBy { it.conceptId }
            .map { (cid, cl) -> (conById[cid]?.name ?: "—") to cl.sumOf { it.amount } }
            .sortedByDescending { it.second }
        CatTotal(byId[id], l.sumOf { it.amount }, l.size, cons)
    }.toMutableList()
    // Categorías con presupuesto aunque no tengan gastos.
    if (kind == TxType.EXPENSE) cats.filter { it.kind == kind && (it.budget ?: 0) > 0 && list.none { t -> t.cat?.id == it.id } }
        .forEach { list += CatTotal(it, 0, 0, emptyList()) }
    return list.sortedByDescending { it.total }
}

@Composable
fun HomeScreen(
    vm: MainViewModel,
    ui: UiSettings,
    month: Fmt.Month,
    txs: List<TxEntity>,
    cats: List<CategoryEntity>,
    concepts: List<ConceptEntity>,
    pendingCount: Int,
    setupMissing: Boolean,
    onOpenTx: (TxEntity) -> Unit,
    onGoReview: () -> Unit,
    onGoSetup: () -> Unit,
    onGoMovements: () -> Unit,
    onGoHabits: () -> Unit,
    padding: PaddingValues
) {
    val habits by vm.habits.collectAsState()
    // Aviso "⚡ ¿Ya pagaste…?": el hábito más probable está a ±45 min de su hora y sigue pendiente hoy.
    val habitNow = remember(habits) {
        val c = java.util.Calendar.getInstance(com.arley.finanzas.capture.Parser.BOGOTA)
        val minute = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)
        habits.firstOrNull()?.takeIf {
            it.pendingToday && c.get(java.util.Calendar.DAY_OF_WEEK) in it.weekdays && kotlin.math.abs(minute - it.minuteOfDay) <= 45
        }
    }
    val confirmed = remember(txs) { txs.filter { it.status == TxStatus.CONFIRMED } }
    val expense = confirmed.filter { it.type == TxType.EXPENSE }.sumOf { it.amount }
    // La plata de arranque (categoría "Inicio" / "Saldo inicial") suma en "Tus bancos" pero no es un ingreso del mes.
    val startCats = remember(cats) {
        cats.filter { com.arley.finanzas.capture.Parser.norm(it.name).trim() in setOf("inicio", "saldo inicial") }.map { it.id }.toSet()
    }
    val income = confirmed.filter { it.type == TxType.INCOME && it.categoryId !in startCats }.sumOf { it.amount }
    val carriedIn by vm.carriedIn.collectAsState()
    val startOfMonth = carriedIn + confirmed.filter { it.type == TxType.INCOME && it.categoryId in startCats }.sumOf { it.amount }
    val byCat = remember(confirmed, cats, concepts) { categoryTotals(confirmed, cats, concepts, TxType.EXPENSE) }
    val catById = remember(cats) { cats.associateBy { it.id } }
    val conById = remember(concepts) { concepts.associateBy { it.id } }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { MonthHeader(month, vm::setMonth) }

        if (setupMissing) item {
            Banner("⚠️ Falta activar la lectura de notificaciones/SMS", "Sin eso la app no puede detectar tus movimientos. Toca para configurarlo.", MaterialTheme.colorScheme.errorContainer, onGoSetup)
        }

        if (habitNow != null && com.arley.finanzas.data.Tabs.HABITS in ui.effectiveTabs()) item {
            val cat = catById[habitNow.categoryId]
            val name = habitName(habitNow, cat, conById[habitNow.conceptId]).lowercase()
            Banner("⚡ ¿Ya pagaste $name?", "Toca para registrarlo (${Fmt.moneyRaw(habitNow.amount)}).", MaterialTheme.colorScheme.primaryContainer, onGoHabits)
        }

        // Secciones en el orden que eligió el usuario (Ajustes > Personalizar interfaz).
        for (section in ui.homeSections.filter { it in HomeSections.ALL }.distinct()) when (section) {
            HomeSections.BALANCES -> item {
                val balances by vm.balances.collectAsState()
                BalancesSection(balances)
            }
            HomeSections.ALERTS -> {
                if (pendingCount > 0) item {
                    Banner("🔔 $pendingCount movimiento${if (pendingCount == 1) "" else "s"} por revisar", "Toca para registrarlos u omitirlos.", Warn.copy(alpha = 0.18f), onGoReview)
                }
            }
            HomeSections.SUMMARY -> {
                // Resumen
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            Modifier.background(androidx.compose.ui.graphics.lerp(Color(Accents.byId(ui.accent).light), Color.Black, 0.45f))
                                .padding(20.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Gastos del mes", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                Text(
                                    if (ui.hideAmounts) "🙈 Mostrar" else "👁 Ocultar",
                                    color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { vm.setUi(ui.copy(hideAmounts = !ui.hideAmounts)) }.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(Fmt.money(expense), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(14.dp))
                            Row {
                                Column(Modifier.weight(1f)) {
                                    Text("Inicio del mes", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium)
                                    Text(Fmt.signed(kotlin.math.abs(startOfMonth), startOfMonth >= 0), color = if (startOfMonth >= 0) Color(0xFFBBF7D0) else Color(0xFFFECDD3), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("Ingresos", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium)
                                    Text("+" + Fmt.money(income), color = Color(0xFFBBF7D0), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("Neto del mes", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium)
                                    val bal = income - expense
                                    Text(Fmt.signed(kotlin.math.abs(bal), bal >= 0), color = if (bal >= 0) Color(0xFFBBF7D0) else Color(0xFFFECDD3), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            val next = startOfMonth + income - expense
                            Text(
                                "Pasa al próximo mes: " + (if (next < 0) "−" else "") + Fmt.money(kotlin.math.abs(next)) + "  (inicio + neto)",
                                color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.labelLarge
                            )
                            val budget = cats.filter { it.kind == TxType.EXPENSE }.sumOf { it.budget ?: 0 }
                            if (budget > 0) {
                                Spacer(Modifier.height(14.dp))
                                Text("Presupuesto: ${Fmt.money(expense)} de ${Fmt.money(budget)}", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
                                Spacer(Modifier.height(5.dp))
                                BudgetBar(expense, budget, Color.White)
                            }
                        }
                    }
                }
            }
            HomeSections.CATEGORIES -> {
                // Por categoría
                item {
                    SectionCard("Gastos por categoría") {
                        if (byCat.isEmpty()) EmptyHint("Sin gastos registrados este mes", "Cuando registres movimientos aparecerán aquí.")
                        val max = byCat.maxOfOrNull { it.total }?.coerceAtLeast(1) ?: 1
                        byCat.forEach { ct ->
                            val color = ct.cat?.let { hexColor(it.color) } ?: Color.Gray
                            Column(Modifier.padding(vertical = 6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CategoryBadge(ct.cat?.icon ?: "❔", color, 34)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(ct.cat?.name ?: "Sin categoría", fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val pct = if (expense > 0) (ct.total * 100 / expense) else 0
                                        val b = ct.cat?.budget
                                        Text(
                                            if (b != null && b > 0) "$pct% · presupuesto ${Fmt.money(b)}" else "$pct% · ${ct.count} mov.",
                                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(Fmt.money(ct.total), fontWeight = FontWeight.SemiBold)
                                }
                                Spacer(Modifier.height(5.dp))
                                val b = ct.cat?.budget
                                if (b != null && b > 0) BudgetBar(ct.total, b, color) else Bar(ct.total.toFloat() / max, color)
                                if (ct.concepts.isNotEmpty()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        ct.concepts.joinToString("  ·  ") { "${it.first} ${Fmt.money(it.second)}" },
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
            HomeSections.RECENT -> {
                // Últimos
                item {
                    SectionCard("Últimos movimientos", trailing = {
                        Text("Ver todos", color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable(onClick = onGoMovements), style = MaterialTheme.typography.labelLarge)
                    }) {
                        if (txs.isEmpty()) EmptyHint("Aún no hay movimientos", "Usa el botón + para registrar uno a mano.")
                        txs.take(8).forEach { t -> TxRow(t, catById[t.categoryId], conById[t.conceptId]) { onOpenTx(t) } }
                    }
                }
            }
        }
    }
}

@Composable
fun Bar(frac: Float, color: Color) {
    Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        Box(Modifier.fillMaxWidth(frac.coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(color))
    }
}

@Composable
fun Banner(title: String, body: String, bg: Color, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(bg).clickable(onClick = onClick).padding(14.dp)
    ) {
        Text(title, fontWeight = FontWeight.SemiBold)
        Text(body, style = MaterialTheme.typography.bodySmall)
    }
}
