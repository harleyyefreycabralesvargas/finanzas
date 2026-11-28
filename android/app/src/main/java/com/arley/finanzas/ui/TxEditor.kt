package com.arley.finanzas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arley.finanzas.capture.Parser
import com.arley.finanzas.capture.Prediction
import com.arley.finanzas.capture.Predictor
import com.arley.finanzas.data.Banks
import com.arley.finanzas.data.CategoryEntity
import com.arley.finanzas.data.ConceptEntity
import com.arley.finanzas.data.Defaults
import com.arley.finanzas.data.TxEntity
import com.arley.finanzas.data.TxStatus
import com.arley.finanzas.data.TextUse
import com.arley.finanzas.data.TxType
import com.arley.finanzas.ui.theme.Transfer
import com.arley.finanzas.util.Fmt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

/**
 * Formulario de movimiento: monto, tipo, categoría + concepto (seleccionables), banco, comercio, nota y fecha.
 * Se usa en la ventana rápida de la notificación y dentro de la app.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TxEditor(
    tx: TxEntity,
    categories: List<CategoryEntity>,
    concepts: List<ConceptEntity>,
    isNew: Boolean,
    onSave: (TxEntity) -> Unit,
    onSkip: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onAddConcept: suspend (categoryId: String, name: String) -> ConceptEntity,
    onAddCategory: suspend (CategoryEntity) -> CategoryEntity,
    predict: suspend (TxEntity) -> List<Prediction>,
    notes: List<TextUse>,
    merchants: List<TextUse>,
    onSkipAlways: (() -> Unit)? = null
) {
    var draft by remember(tx.id) { mutableStateOf(tx) }
    var amountText by remember(tx.id) { mutableStateOf(if (tx.amount > 0) tx.amount.toString() else "") }
    var conceptText by remember(tx.id) { mutableStateOf(concepts.firstOrNull { it.id == tx.conceptId }?.name ?: "") }
    var conceptTouched by remember(tx.id) { mutableStateOf(false) }
    // Si los conceptos cargan después que el movimiento (ventana rápida en frío), rellenar el sugerido.
    LaunchedEffect(concepts) {
        if (!conceptTouched && conceptText.isEmpty()) concepts.firstOrNull { it.id == draft.conceptId }?.let { conceptText = it.name }
    }
    var confirmDelete by remember(tx.id) { mutableStateOf(false) }
    var preds by remember(tx.id) { mutableStateOf<List<Prediction>>(emptyList()) }
    var saving by remember { mutableStateOf(false) }
    var showNewCategory by remember { mutableStateOf(false) }
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    var showRaw by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val kindCats = categories.filter { it.kind == draft.type && !it.archived }
    val selCat = categories.firstOrNull { it.id == draft.categoryId }
    val catConcepts = concepts.filter { it.categoryId == draft.categoryId }
    val accent = amountColor(draft.type)

    Column(Modifier.fillMaxWidth()) {
        // Monto
        OutlinedTextField(
            value = amountText,
            onValueChange = { v -> amountText = moneyDigits(v) },
            visualTransformation = ThousandsTransformation,
            prefix = { Text("$ ", fontSize = 26.sp, color = accent) },
            textStyle = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, color = accent),
            placeholder = { Text("0", fontSize = 30.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        // Predicciones por llave/cuenta, comercio o valor
        val typedAmount = Fmt.parseInput(amountText) ?: 0L
        LaunchedEffect(draft.merchant, typedAmount, draft.bank) {
            delay(250)
            preds = predict(draft.copy(amount = typedAmount))
        }
        if (preds.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("✨ Sugerencias de tu historial", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            preds.forEach { p ->
                val c = categories.firstOrNull { it.id == p.categoryId } ?: return@forEach
                val k = concepts.firstOrNull { it.id == p.conceptId }
                val applied = draft.categoryId == p.categoryId && draft.conceptId == p.conceptId &&
                    Predictor.noteKey(draft.note) == Predictor.noteKey(p.note)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(if (applied) hexColor(c.color).copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer)
                        .clickable {
                            draft = draft.copy(type = p.type, categoryId = p.categoryId, conceptId = p.conceptId, note = p.note)
                            conceptText = k?.name ?: ""
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(c.icon, fontSize = 20.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            c.name + (k?.let { " › ${it.name}" } ?: "") + (p.note?.let { " · \"$it\"" } ?: ""),
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2
                        )
                        Text(p.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (applied) Text("✓", color = hexColor(c.color), fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        // Tipo
        val types = listOf(TxType.EXPENSE to "Gasto", TxType.INCOME to "Ingreso", TxType.TRANSFER to "Entre cuentas")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            types.forEachIndexed { i, (t, label) ->
                SegmentedButton(
                    selected = draft.type == t,
                    onClick = {
                        if (draft.type != t) {
                            val cat = when (t) {
                                TxType.TRANSFER -> Defaults.OWN_TRANSFER
                                else -> draft.categoryId?.takeIf { id -> categories.any { it.id == id && it.kind == t } }
                            }
                            draft = draft.copy(type = t, categoryId = cat, conceptId = null)
                            conceptText = ""
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(i, types.size)
                ) { Text(label, maxLines = 1) }
            }
        }
        Spacer(Modifier.height(14.dp))

        // Categorías
        Text("Categoría", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            kindCats.forEach { c ->
                Pill("${c.icon} ${c.name}", draft.categoryId == c.id, hexColor(c.color)) {
                    if (draft.categoryId != c.id) conceptText = ""
                    draft = draft.copy(categoryId = c.id, conceptId = if (draft.categoryId == c.id) draft.conceptId else null)
                }
            }
            Pill("＋ Nueva", false) { showNewCategory = true }
        }

        // Concepto: se escribe libre (con sugerencias) o se toca uno existente; si no existe se crea al guardar.
        if (selCat != null) {
            Spacer(Modifier.height(12.dp))
            AutoField(
                value = conceptText,
                onValueChange = { conceptText = it.take(60); conceptTouched = true },
                label = "Concepto (opcional)",
                placeholder = "Ej: Almuerzo de trabajo, Gasolina…",
                options = catConcepts.map { it.name }
            )
            if (catConcepts.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    catConcepts.take(12).forEach { k ->
                        val on = Parser.norm(conceptText.trim()) == Parser.norm(k.name)
                        Pill(k.name, on, hexColor(selCat.color)) { conceptText = if (on) "" else k.name }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("Banco / cuenta", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Banks.ALL.forEach { b ->
                Pill(b.name, draft.bank == b.code, if (b.code == "BANCOLOMBIA" || b.code == "LULO") Transfer else androidx.compose.ui.graphics.Color(b.color)) {
                    draft = draft.copy(bank = b.code)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        AutoField(
            value = draft.merchant.orEmpty(),
            onValueChange = { draft = draft.copy(merchant = it.take(120).ifEmpty { null }) },
            label = "Comercio / persona",
            options = merchants.map { it.text }
        )
        Spacer(Modifier.height(8.dp))
        AutoField(
            value = draft.note.orEmpty(),
            onValueChange = { draft = draft.copy(note = it.take(500).ifEmpty { null }) },
            label = "Nota",
            options = notes.sortedByDescending { it.categoryId == draft.categoryId }.map { it.text }
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("📅 " + Fmt.dateTime(draft.occurredAt), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { showDate = true }) { Text("Cambiar") }
        }
        if (draft.raw != null) {
            TextButton(onClick = { showRaw = !showRaw }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                Text(if (showRaw) "Ocultar mensaje original" else "Ver mensaje original")
            }
            if (showRaw) Text(com.arley.finanzas.capture.Possible.cleanRaw(draft.raw)!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (onSkipAlways != null && com.arley.finanzas.capture.Possible.isPossible(draft.raw)) {
            TextButton(onClick = onSkipAlways, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                Text("Omitir siempre este tipo", color = MaterialTheme.colorScheme.error)
            }
        }
        Spacer(Modifier.height(16.dp))
        val amount = Fmt.parseInput(amountText) ?: 0L
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            if (onSkip != null) OutlinedButton(onClick = onSkip, modifier = Modifier.weight(1f)) { Text("Omitir") }
            if (onDelete != null) OutlinedButton(onClick = { if (confirmDelete) onDelete() else confirmDelete = true }, modifier = Modifier.weight(1f)) {
                Text(if (confirmDelete) "¿Seguro?" else "Eliminar", color = MaterialTheme.colorScheme.error)
            }
            Button(
                enabled = amount > 0 && draft.categoryId != null && !saving,
                onClick = {
                    saving = true
                    scope.launch {
                        val name = conceptText.trim()
                        val conceptId = when {
                            name.isEmpty() || selCat == null -> null
                            else -> catConcepts.firstOrNull { Parser.norm(it.name) == Parser.norm(name) }?.id
                                ?: onAddConcept(selCat.id, name).id
                        }
                        onSave(draft.copy(amount = amount, conceptId = conceptId, status = TxStatus.CONFIRMED))
                    }
                },
                modifier = Modifier.weight(1.4f)
            ) { Text(if (isNew || tx.status == TxStatus.PENDING) "Registrar" else "Guardar") }
        }
        if (draft.categoryId == null) {
            Text(
                "Elige una categoría para registrar", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
        }
    }

    if (showNewCategory) {
        CategoryDialog(
            initial = null,
            kind = draft.type,
            onDismiss = { showNewCategory = false },
            onSave = { c ->
                scope.launch {
                    val saved = onAddCategory(c)
                    draft = draft.copy(categoryId = saved.id, conceptId = null)
                    conceptText = ""
                    showNewCategory = false
                }
            },
            onDelete = null
        )
    }

    if (showDate) {
        val utc = bogotaToUtcDate(draft.occurredAt)
        val st = rememberDatePickerState(initialSelectedDateMillis = utc)
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { draft = draft.copy(occurredAt = withDate(draft.occurredAt, it)) }
                    showDate = false
                    showTime = true
                }) { Text("Siguiente") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancelar") } }
        ) { DatePicker(state = st) }
    }
    if (showTime) {
        val c = Calendar.getInstance(Fmt.TZ).apply { timeInMillis = draft.occurredAt }
        val st = rememberTimePickerState(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), false)
        AlertDialog(
            onDismissRequest = { showTime = false },
            confirmButton = {
                TextButton(onClick = {
                    val cal = Calendar.getInstance(Fmt.TZ).apply {
                        timeInMillis = draft.occurredAt
                        set(Calendar.HOUR_OF_DAY, st.hour)
                        set(Calendar.MINUTE, st.minute)
                    }
                    draft = draft.copy(occurredAt = cal.timeInMillis)
                    showTime = false
                }) { Text("Listo") }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text("Cancelar") } },
            text = { TimePicker(state = st) }
        )
    }
}

/** El DatePicker trabaja con medianoche UTC; convertimos desde/hacia hora de Colombia. */
private fun bogotaToUtcDate(ms: Long): Long {
    val b = Calendar.getInstance(Fmt.TZ).apply { timeInMillis = ms }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(b.get(Calendar.YEAR), b.get(Calendar.MONTH), b.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

private fun withDate(original: Long, utcDate: Long): Long {
    val u = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcDate }
    return Calendar.getInstance(Fmt.TZ).apply {
        timeInMillis = original
        set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

/** Campo de texto libre con lista desplegable de sugerencias que se filtra al escribir. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    options: List<String>,
    placeholder: String? = null
) {
    var expanded by remember { mutableStateOf(false) }
    val filtered = remember(value, options) {
        val n = Parser.norm(value.trim())
        options.asSequence().distinct()
            .filter { (n.isEmpty() || Parser.norm(it).contains(n)) && Parser.norm(it) != n }
            .take(8).toList()
    }
    val show = expanded && filtered.isNotEmpty()
    ExposedDropdownMenuBox(expanded = show, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = value,
            onValueChange = { onValueChange(it); expanded = true },
            label = { Text(label) },
            placeholder = placeholder?.let { { Text(it) } },
            singleLine = true,
            trailingIcon = { if (options.isNotEmpty()) ExposedDropdownMenuDefaults.TrailingIcon(expanded = show) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable)
        )
        ExposedDropdownMenu(expanded = show, onDismissRequest = { expanded = false }) {
            filtered.forEach { o ->
                DropdownMenuItem(text = { Text(o, maxLines = 2) }, onClick = { onValueChange(o); expanded = false })
            }
        }
    }
}
