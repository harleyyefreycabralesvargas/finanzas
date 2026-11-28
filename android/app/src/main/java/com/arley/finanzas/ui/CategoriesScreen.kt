package com.arley.finanzas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arley.finanzas.data.CategoryEntity
import com.arley.finanzas.data.ConceptEntity
import com.arley.finanzas.data.Defaults
import com.arley.finanzas.data.TxEntity
import com.arley.finanzas.data.TxStatus
import com.arley.finanzas.data.TxType
import com.arley.finanzas.util.Fmt
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoriesScreen(
    vm: MainViewModel,
    monthTx: List<TxEntity>,
    cats: List<CategoryEntity>,
    concepts: List<ConceptEntity>,
    padding: PaddingValues,
    newCategoryRequest: Int
) {
    var kind by rememberSaveable { mutableStateOf(TxType.EXPENSE) }
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var creating by remember(newCategoryRequest) { mutableStateOf(newCategoryRequest > 0) }
    var conceptFor by remember { mutableStateOf<CategoryEntity?>(null) }
    var editConcept by remember { mutableStateOf<ConceptEntity?>(null) }
    val scope = rememberCoroutineScope()

    val spent = remember(monthTx) {
        monthTx.filter { it.status == TxStatus.CONFIRMED }.groupBy { it.categoryId }.mapValues { (_, l) -> l.sumOf { it.amount } }
    }
    val list = cats.filter { it.kind == kind }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Categorías y conceptos", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "Toca una categoría para editarla o ponerle presupuesto mensual. Los conceptos te dejan detallar más (ej: Comida › Almuerzo). Montos del mes elegido en Inicio.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            val kinds = listOf(TxType.EXPENSE to "Gastos", TxType.INCOME to "Ingresos", TxType.TRANSFER to "Entre cuentas")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                kinds.forEachIndexed { i, (k, l) ->
                    SegmentedButton(selected = kind == k, onClick = { kind = k }, shape = SegmentedButtonDefaults.itemShape(i, kinds.size)) { Text(l) }
                }
            }
        }
        items(list, key = { it.id }) { c ->
            val color = hexColor(c.color)
            val s = spent[c.id] ?: 0
            SectionCard {
                Row(Modifier.fillMaxWidth().clickable { editing = c }, verticalAlignment = Alignment.CenterVertically) {
                    CategoryBadge(c.icon, color)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, fontWeight = FontWeight.SemiBold)
                        val b = c.budget
                        Text(
                            if (b != null && b > 0) "${Fmt.money(s)} de ${Fmt.money(b)}" else if (s > 0) Fmt.money(s) + " este mes" else "Sin movimientos este mes",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("Editar", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                }
                if ((c.budget ?: 0) > 0) {
                    Spacer(Modifier.height(8.dp))
                    BudgetBar(s, c.budget, color)
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    concepts.filter { it.categoryId == c.id }.forEach { k ->
                        Pill(k.name, false, color) { editConcept = k }
                    }
                    Pill("＋ Concepto", false) { conceptFor = c }
                }
            }
        }
        item {
            TextButton(onClick = { creating = true }, modifier = Modifier.fillMaxWidth()) { Text("＋ Nueva categoría") }
        }
    }

    if (creating || editing != null) {
        CategoryDialog(
            initial = editing,
            kind = editing?.kind ?: kind,
            onDismiss = { creating = false; editing = null },
            onSave = { vm.saveCategory(it); creating = false; editing = null },
            onDelete = editing?.takeIf { it.id != Defaults.OWN_TRANSFER }?.let { e -> { vm.deleteCategory(e.id); editing = null } }
        )
    }

    conceptFor?.let { c ->
        NameDialog("Nuevo concepto en ${c.icon} ${c.name}", "", "Ej: Almuerzo, Domicilio, Gasolina", onDismiss = { conceptFor = null }) { name ->
            scope.launch { vm.addConcept(c.id, name) }
            conceptFor = null
        }
    }
    editConcept?.let { k ->
        NameDialog("Editar concepto", k.name, null, onDismiss = { editConcept = null }, onDelete = { vm.deleteConcept(k.id); editConcept = null }) { name ->
            vm.renameConcept(k, name)
            editConcept = null
        }
    }
}

@Composable
fun NameDialog(title: String, initial: String, hint: String?, onDismiss: () -> Unit, onDelete: (() -> Unit)? = null, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(name, { name = it.take(60) }, singleLine = true, placeholder = { hint?.let { Text(it) } }, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name.trim()) }) { Text("Guardar") } },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancelar") }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryDialog(
    initial: CategoryEntity?,
    kind: String,
    onDismiss: () -> Unit,
    onSave: (CategoryEntity) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var icon by remember { mutableStateOf(initial?.icon ?: "📦") }
    var color by remember { mutableStateOf(initial?.color ?: Defaults.COLORS.random()) }
    var budget by remember { mutableStateOf(initial?.budget?.takeIf { it > 0 }?.toString() ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nueva categoría" else "Editar categoría") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it.take(60) }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (kind == TxType.EXPENSE) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        budget,
                        { v -> budget = moneyDigits(v) },
                        visualTransformation = ThousandsTransformation,
                        label = { Text("Presupuesto mensual (opcional)") }, prefix = { Text("$ ") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text("Ícono", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Defaults.ICONS.forEach { e ->
                        Box(
                            Modifier.size(38.dp).clip(CircleShape)
                                .background(if (e == icon) hexColor(color).copy(alpha = 0.25f) else Color.Transparent)
                                .clickable { icon = e },
                            contentAlignment = Alignment.Center
                        ) { Text(e, fontSize = 20.sp) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Color", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Defaults.COLORS.forEach { c ->
                        Box(
                            Modifier.size(30.dp).clip(CircleShape).background(hexColor(c))
                                .border(3.dp, if (c == color) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                                .clickable { color = c }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                val base = initial ?: CategoryEntity(id = UUID.randomUUID().toString(), name = "", icon = icon, color = color, kind = kind)
                onSave(base.copy(name = name.trim(), icon = icon, color = color, budget = Fmt.parseInput(budget)?.takeIf { it > 0 }))
            }) { Text("Guardar") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = { if (confirmDelete) onDelete() else confirmDelete = true }) {
                    Text(if (confirmDelete) "¿Seguro?" else "Eliminar", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text("Cancelar") }
            }
        }
    )
}
