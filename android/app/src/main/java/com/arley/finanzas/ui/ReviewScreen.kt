package com.arley.finanzas.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arley.finanzas.capture.Possible
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.TextButton
import com.arley.finanzas.data.Banks
import com.arley.finanzas.data.CategoryEntity
import com.arley.finanzas.data.ConceptEntity
import com.arley.finanzas.data.TxEntity
import com.arley.finanzas.util.Fmt

@Composable
fun ReviewScreen(
    vm: MainViewModel,
    pending: List<TxEntity>,
    cats: List<CategoryEntity>,
    concepts: List<ConceptEntity>,
    onOpenTx: (TxEntity) -> Unit,
    padding: PaddingValues
) {
    val catById = remember(cats) { cats.associateBy { it.id } }
    val conById = remember(concepts) { concepts.associateBy { it.id } }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Por revisar", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "Movimientos detectados en tus bancos. Regístralos con una categoría u omítelos si no quieres contarlos.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        val ready = pending.count { it.amount > 0 && it.categoryId != null && !Possible.isPossible(it.raw) }
        if (ready > 1) item {
            FilledTonalButton(onClick = vm::confirmAll, modifier = Modifier.fillMaxWidth()) {
                Text("Registrar $ready con la categoría sugerida" + if (ready < pending.size) " (${pending.size - ready} por mirar uno a uno)" else "")
            }
        }
        val monthStart = Fmt.Month.current().start()
        val older = pending.count { it.occurredAt < monthStart }
        if (older > 20) item {
            var confirm by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Omitir todos los de antes de ${Fmt.Month.current().label().lowercase()} ($older)")
            }
            if (confirm) androidx.compose.material3.AlertDialog(
                onDismissRequest = { confirm = false },
                title = { Text("¿Omitir $older movimientos?") },
                text = { Text("Se omiten los pendientes anteriores a este mes. No se borran: quedan como omitidos.") },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { confirm = false; vm.skipPendingBeforeThisMonth() }) { Text("Omitir todos") } },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { confirm = false }) { Text("Cancelar") } }
            )
        }
        if (pending.isEmpty()) item { EmptyHint("¡Todo al día! 🎉", "No hay movimientos pendientes.") }
        items(pending, key = { it.id }) { t ->
            val cat = catById[t.categoryId]
            val con = conById[t.conceptId]
            val possible = Possible.parse(t.raw)
            SectionCard {
                if (possible != null) Text(
                    "🔎 Posible · ${possible.label}", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryBadge(cat?.icon ?: "❔", cat?.let { hexColor(it.color) } ?: Color.Gray)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(txTitle(t, cat, con).replaceFirstChar { it.uppercase() }, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(txSubtitle(t, cat, con, withTime = false) + " · " + Fmt.dateTime(t.occurredAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(amountText(t), color = amountColor(t.type), fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Sugerido: " + (cat?.let { "${it.icon} ${it.name}" + (con?.let { k -> " › ${k.name}" } ?: "") } ?: "—"),
                    style = MaterialTheme.typography.bodyMedium
                )
                Possible.cleanRaw(t.raw)?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.skip(t.id) }, modifier = Modifier.weight(1f)) { Text("Omitir") }
                    OutlinedButton(onClick = { onOpenTx(t) }, modifier = Modifier.weight(1f)) { Text("Elegir…") }
                    Button(onClick = { vm.confirm(t) }, enabled = cat != null && t.amount > 0, modifier = Modifier.weight(1.2f)) { Text("Registrar") }
                }
                if (possible != null) TextButton(onClick = { vm.skipAlways(t.id) }, contentPadding = PaddingValues(0.dp)) {
                    Text("Omitir siempre este tipo", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
