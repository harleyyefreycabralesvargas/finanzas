package com.arley.finanzas.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arley.finanzas.capture.Habits
import com.arley.finanzas.data.Banks
import com.arley.finanzas.data.CategoryEntity
import com.arley.finanzas.data.ConceptEntity
import com.arley.finanzas.data.TxEntity
import com.arley.finanzas.util.Fmt
import kotlinx.coroutines.delay

/** Nombre del hábito: el concepto, si no el comercio, si no la categoría. */
internal fun habitName(h: Habits.Habit, cat: CategoryEntity?, con: ConceptEntity?): String =
    (con?.name ?: h.merchant?.takeIf { it.isNotBlank() } ?: cat?.name ?: "Gasto").replaceFirstChar { it.uppercase() }

/** "~1:30 p. m." */
internal fun habitTime(minuteOfDay: Int): String {
    val h = minuteOfDay / 60
    val m = minuteOfDay % 60
    return "~%d:%02d %s".format(((h + 11) % 12) + 1, m, if (h < 12) "a. m." else "p. m.")
}

/** Cuándo sube un hábito a "Ahora probablemente". */
internal const val HABIT_NOW_SCORE = 3.0

@Composable
fun HabitsScreen(
    vm: MainViewModel,
    habits: List<Habits.Habit>,
    cats: List<CategoryEntity>,
    concepts: List<ConceptEntity>,
    onEdit: (TxEntity) -> Unit,
    padding: PaddingValues
) {
    val catById = remember(cats) { cats.associateBy { it.id } }
    val conById = remember(concepts) { concepts.associateBy { it.id } }
    // Recalcula al abrir y cada minuto mientras la pestaña está visible.
    LaunchedEffect(Unit) {
        vm.tickHabits()
        while (true) { delay(60_000); vm.tickHabits() }
    }
    val nowIdx = if (habits.firstOrNull()?.let { it.pendingToday && it.score >= HABIT_NOW_SCORE } == true) 0 else -1

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Tus gastos frecuentes", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "Lo que sueles pagar a esta hora y este día",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (habits.isEmpty()) item {
            EmptyHint(
                "Aún no hay frecuentes",
                "Cuando registres el mismo gasto 3 veces o más (almuerzo, transporte...), aparecerá aquí para registrarlo con un toque."
            )
        }
        items(habits.withIndex().toList(), key = { it.value.key }) { (i, h) ->
            val cat = catById[h.categoryId]
            val con = conById[h.conceptId]
            val name = habitName(h, cat, con)
            val done = !h.pendingToday
            val highlight = i == nowIdx
            Column(Modifier.alpha(if (done) 0.55f else 1f)) {
                if (highlight) Text(
                    "⚡ Ahora probablemente:", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                )
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryBadge(cat?.icon ?: "❔", cat?.let { hexColor(it.color) } ?: Color.Gray)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(cat?.name, con?.name?.takeIf { it != cat?.name }).joinToString(" › ").ifBlank { "Sin categoría" },
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        Fmt.moneyRaw(h.amount), fontSize = 30.sp, fontWeight = FontWeight.Bold,
                        color = amountColor(h.type)
                    )
                    Text(
                        "${Banks.name(h.bank)} · ${habitTime(h.minuteOfDay)} · ${Habits.weekdaysLabel(h.weekdays)}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (done) Text(
                        "✓ Ya registrado hoy", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = { vm.registerHabit(h, name) },
                            modifier = Modifier.weight(1f).height(52.dp)
                        ) { Text("Registrar", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = { onEdit(vm.habitDraft(h)) },
                            modifier = Modifier.height(52.dp)
                        ) { Text("Editar") }
                    }
                }
            }
        }
    }
}
