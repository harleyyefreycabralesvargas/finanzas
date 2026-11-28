package com.arley.finanzas.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arley.finanzas.capture.Parser
import com.arley.finanzas.data.Banks
import com.arley.finanzas.data.CategoryEntity
import com.arley.finanzas.data.ConceptEntity
import com.arley.finanzas.data.TxEntity
import com.arley.finanzas.data.TxStatus
import com.arley.finanzas.data.TxType
import com.arley.finanzas.util.Fmt

@Composable
fun MovementsScreen(
    vm: MainViewModel,
    month: Fmt.Month,
    txs: List<TxEntity>,
    cats: List<CategoryEntity>,
    concepts: List<ConceptEntity>,
    onOpenTx: (TxEntity) -> Unit,
    padding: PaddingValues
) {
    var type by rememberSaveable { mutableStateOf<String?>(null) }
    var bank by rememberSaveable { mutableStateOf<String?>(null) }
    var catId by rememberSaveable { mutableStateOf<String?>(null) }
    var q by rememberSaveable { mutableStateOf("") }
    val catById = remember(cats) { cats.associateBy { it.id } }
    val conById = remember(concepts) { concepts.associateBy { it.id } }

    val filtered = remember(txs, type, bank, catId, q, cats, concepts) {
        val nq = Parser.norm(q.trim())
        txs.filter { t ->
            (type == null || t.type == type) && (bank == null || t.bank == bank) && (catId == null || t.categoryId == catId) &&
                (nq.isEmpty() || Parser.norm(listOfNotNull(t.merchant, t.note, catById[t.categoryId]?.name, conById[t.conceptId]?.name).joinToString(" ")).contains(nq))
        }
    }
    // Igual que Inicio: los "por revisar" no suman hasta que se registran.
    val total = filtered.filter { it.type == TxType.EXPENSE && it.status == TxStatus.CONFIRMED }.sumOf { it.amount }
    val totalIn = filtered.filter { it.type == TxType.INCOME && it.status == TxStatus.CONFIRMED }.sumOf { it.amount }
    val groups = remember(filtered) { filtered.groupBy { Fmt.dayKey(it.occurredAt) }.toList() }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + 88.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { MonthHeader(month, vm::setMonth) }
        item {
            OutlinedTextField(
                value = q, onValueChange = { q = it }, singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                placeholder = { Text("Buscar comercio, nota, categoría…") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { Pill("Todos", type == null) { type = null } }
                item { Pill("Gastos", type == TxType.EXPENSE) { type = if (type == TxType.EXPENSE) null else TxType.EXPENSE } }
                item { Pill("Ingresos", type == TxType.INCOME) { type = if (type == TxType.INCOME) null else TxType.INCOME } }
                item { Pill("Entre cuentas", type == TxType.TRANSFER) { type = if (type == TxType.TRANSFER) null else TxType.TRANSFER } }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(Banks.ALL) { b -> Pill(b.name, bank == b.code, Color(b.color).takeIf { b.code != "BANCOLOMBIA" } ?: MaterialTheme.colorScheme.secondary) { bank = if (bank == b.code) null else b.code } }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(cats) { c -> Pill("${c.icon} ${c.name}", catId == c.id, hexColor(c.color)) { catId = if (catId == c.id) null else c.id } }
            }
        }
        item {
            Row(Modifier.padding(horizontal = 4.dp)) {
                Text("${filtered.size} movimientos", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("−${Fmt.money(total)}  +${Fmt.money(totalIn)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            }
        }
        if (filtered.isEmpty()) item { EmptyHint("No hay movimientos", "Cambia el mes o los filtros.") }
        groups.forEach { (_, list) ->
            item(key = "h" + list.first().occurredAt) {
                Spacer(Modifier.height(4.dp))
                Text(Fmt.dayHeader(list.first().occurredAt), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(list, key = { it.id }) { t -> TxRow(t, catById[t.categoryId], conById[t.conceptId]) { onOpenTx(t) } }
        }
    }
}
