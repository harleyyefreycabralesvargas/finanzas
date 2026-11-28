package com.arley.finanzas.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arley.finanzas.capture.CustomRule
import com.arley.finanzas.capture.CustomRules
import com.arley.finanzas.capture.EmailParser
import com.arley.finanzas.capture.Parser
import com.arley.finanzas.capture.Sources
import com.arley.finanzas.data.Banks
import com.arley.finanzas.data.CategoryEntity
import com.arley.finanzas.data.ConceptEntity
import com.arley.finanzas.util.Fmt
import kotlinx.coroutines.launch
import java.util.UUID

private fun typeLabel(t: String) = when (t) {
    CustomRule.TYPE_INCOME -> "Ingreso"
    CustomRule.TYPE_TRANSFER -> "Entre cuentas"
    CustomRule.TYPE_IGNORE -> "Ignorar"
    else -> "Gasto"
}

private fun originLabel(o: String) = when (o) {
    CustomRule.ORIGIN_SMS -> "SMS"
    CustomRule.ORIGIN_NOTIFICATION -> "Notificación"
    CustomRule.ORIGIN_EMAIL -> "Correo"
    else -> "Todos"
}

private fun parsedTypeLabel(t: String) = when (t) {
    "INCOME" -> "Ingreso"
    "TRANSFER" -> "Entre mis cuentas"
    else -> "Gasto"
}

private fun summary(r: CustomRule): String = listOfNotNull(
    originLabel(r.origin),
    r.sender.takeIf { it.isNotBlank() }?.let { "de $it" },
    r.contains.takeIf { it.isNotBlank() }?.let { "contiene \"$it\"" },
    r.regex.takeIf { it.isNotBlank() }?.let { "regex" },
    typeLabel(r.type)
).joinToString(" · ")

/** Texto para el origen que espera [CustomRules.apply] según el tipo elegido. */
private fun originFor(kind: String, sender: String) = when (kind) {
    CustomRule.ORIGIN_NOTIFICATION -> "APP:$sender"
    CustomRule.ORIGIN_EMAIL -> "MAIL:$sender"
    else -> "SMS:$sender"
}

private fun describe(o: CustomRules.Outcome.Matched): String {
    val p = o.parsed
    return buildString {
        append("Coincide la regla «${o.rule.name}»\n")
        append("Tipo: ${parsedTypeLabel(p.type)}\n")
        append("Valor: ${Fmt.moneyRaw(p.amount)}\n")
        append("Banco: ${Banks.name(p.bank)}\n")
        append("Comercio o persona: ${p.merchant ?: "—"}\n")
        append("Fecha: ${p.occurredAt?.let { Fmt.dateTime(it) } ?: "la hora en que llegue el mensaje"}")
    }
}

/** Qué haría la app con este mensaje: reglas del usuario primero, luego el lector incluido. */
private fun testMessage(rules: List<CustomRule>, text: String, kind: String, sender: String, owner: String): String {
    val s = sender.trim()
    val bankHint = when (kind) {
        CustomRule.ORIGIN_NOTIFICATION -> Sources.bankForPackage(s)
        CustomRule.ORIGIN_EMAIL -> EmailParser.bankForSender(s)
        else -> Sources.bankForSender(s)
    }
    when (val o = CustomRules.apply(rules, text, originFor(kind, s), s, bankHint)) {
        is CustomRules.Outcome.Ignored -> return "Se ignora: la regla «${o.rule.name}» lo descarta."
        is CustomRules.Outcome.Matched -> return describe(o)
        CustomRules.Outcome.NoMatch -> {}
    }
    val parsed = if (kind == CustomRule.ORIGIN_EMAIL) {
        EmailParser.extract(EmailParser.Mail(s, "", text, System.currentTimeMillis()))
            ?.let { Parser.parse(it.text, it.bank, Parser.ownerTokens(owner)) }
    } else {
        Parser.parse(text, bankHint, Parser.ownerTokens(owner), allowNoAmount = false)
    } ?: return "No se reconoce como un movimiento (ninguna regla ni el lector incluido lo entienden)."
    return buildString {
        append("Lector incluido (sin regla)\n")
        append("Tipo: ${parsedTypeLabel(parsed.type)}\n")
        append("Valor: ${Fmt.moneyRaw(parsed.amount)}\n")
        append("Banco: ${Banks.name(parsed.bank)}\n")
        append("Comercio o persona: ${parsed.merchant ?: "—"}\n")
        append("Fecha: ${parsed.occurredAt?.let { Fmt.dateTime(it) } ?: "la hora en que llegue el mensaje"}")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulesScreen(
    vm: MainViewModel,
    rules: List<CustomRule>,
    categories: List<CategoryEntity>,
    concepts: List<ConceptEntity>,
    ownerName: String,
    onBack: () -> Unit,
    padding: PaddingValues
) {
    val ctx = LocalContext.current
    var editing by remember { mutableStateOf<CustomRule?>(null) }
    var deleting by remember { mutableStateOf<CustomRule?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportRules(ctx, uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importRules(ctx, uri)
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("← Volver") }
                Spacer(Modifier.width(4.dp))
                Text("Reglas de lectura", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
        }

        // ---------------- Cómo busca la app ----------------
        item {
            var open by remember { mutableStateOf(false) }
            SectionCard("Cómo busca la app los movimientos", trailing = {
                TextButton(onClick = { open = !open }) { Text(if (open) "Ocultar" else "Ver") }
            }) {
                Text(
                    "Tus reglas se aplican primero; si ninguna coincide, el lector incluido hace el resto.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (open) CustomRules.BUILT_IN_HELP.forEach { (title, body) ->
                    Spacer(Modifier.height(8.dp))
                    Text(title, fontWeight = FontWeight.SemiBold)
                    Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // ---------------- Probar un mensaje ----------------
        item { TesterCard(rules, ownerName) }

        // ---------------- Lista ----------------
        item {
            SectionCard("Tus reglas", trailing = {
                FilledTonalButton(onClick = { editing = CustomRule(id = UUID.randomUUID().toString(), name = "") }) { Text("Nueva regla") }
            }) {
                if (rules.isEmpty()) {
                    Text("Todavía no tienes reglas.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                rules.forEachIndexed { i, r ->
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = r.enabled, onCheckedChange = { vm.setRuleEnabled(r.id, it) })
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f).clickable { editing = r }.padding(vertical = 6.dp)) {
                            Text(r.name.ifBlank { "(sin nombre)" }, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                summary(r), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(onClick = { deleting = r }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { exportLauncher.launch("reglas-misfinanzas.json") }) { Text("Exportar archivo") }
                    OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }) { Text("Importar archivo") }
                }
            }
        }
    }

    deleting?.let { r ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("¿Eliminar la regla?") },
            text = { Text("Se borrará «${r.name.ifBlank { "(sin nombre)" }}». No se puede deshacer.") },
            confirmButton = { TextButton(onClick = { vm.deleteRule(r.id); deleting = null }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } }
        )
    }

    editing?.let { r ->
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val scope = rememberCoroutineScope()
        fun close() { scope.launch { sheet.hide() }.invokeOnCompletion { editing = null } }
        ModalBottomSheet(onDismissRequest = { editing = null }, sheetState = sheet) {
            RuleEditor(
                initial = r, categories = categories, concepts = concepts,
                onSave = { vm.saveRule(it); close() }, onCancel = { close() }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TesterCard(rules: List<CustomRule>, ownerName: String) {
    var text by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(CustomRule.ORIGIN_SMS) }
    var sender by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }
    SectionCard("Probar un mensaje") {
        Text(
            "Pega un mensaje de tu banco y mira qué haría la app con él.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            text, { text = it; result = null }, label = { Text("Texto del mensaje") },
            minLines = 3, maxLines = 8, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(CustomRule.ORIGIN_SMS, CustomRule.ORIGIN_NOTIFICATION, CustomRule.ORIGIN_EMAIL).forEach { k ->
                FilterChip(selected = kind == k, onClick = { kind = k; result = null }, label = { Text(originLabel(k)) })
            }
        }
        OutlinedTextField(
            sender, { sender = it; result = null },
            label = { Text("Remitente (opcional)") },
            supportingText = { Text("Número del SMS, paquete de la app o correo") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        FilledTonalButton(enabled = text.isNotBlank(), onClick = { result = testMessage(rules, text, kind, sender, ownerName) }) { Text("Probar") }
        result?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleEditor(
    initial: CustomRule,
    categories: List<CategoryEntity>,
    concepts: List<ConceptEntity>,
    onSave: (CustomRule) -> Unit,
    onCancel: () -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var origin by remember { mutableStateOf(initial.origin) }
    var sender by remember { mutableStateOf(initial.sender) }
    var contains by remember { mutableStateOf(initial.contains) }
    var regex by remember { mutableStateOf(initial.regex) }
    var type by remember { mutableStateOf(initial.type) }
    var bank by remember { mutableStateOf(initial.bank) }
    var categoryId by remember { mutableStateOf(initial.categoryId) }
    var conceptId by remember { mutableStateOf(initial.conceptId) }
    var sample by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    fun draft() = initial.copy(
        name = name.trim(), origin = origin, sender = sender.trim(), contains = contains.trim(), regex = regex.trim(),
        type = type, bank = bank, categoryId = categoryId.takeIf { type != CustomRule.TYPE_IGNORE },
        conceptId = conceptId.takeIf { type != CustomRule.TYPE_IGNORE && categoryId != null }
    )

    Column(
        Modifier.verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding()
            .padding(horizontal = 20.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(if (initial.name.isBlank()) "Nueva regla" else "Editar regla", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        Text("¿De dónde viene el mensaje?", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(CustomRule.ORIGIN_ALL, CustomRule.ORIGIN_SMS, CustomRule.ORIGIN_NOTIFICATION, CustomRule.ORIGIN_EMAIL).forEach { o ->
                FilterChip(selected = origin == o, onClick = { origin = o }, label = { Text(originLabel(o)) })
            }
        }
        OutlinedTextField(
            sender, { sender = it }, label = { Text("Remitente (opcional)") },
            supportingText = { Text("Parte del número del SMS, del paquete de la app o del correo. Vacío = cualquiera.") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            contains, { contains = it }, label = { Text("El mensaje contiene (opcional)") },
            supportingText = { Text("Sin importar mayúsculas ni tildes.") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            regex, { regex = it }, label = { Text("Expresión regular (opcional)") },
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
            supportingText = {
                Text(
                    "Grupos con nombre: (?<monto>…) valor · (?<quien>…) comercio o persona · (?<llave>…) llave o cuenta destino · (?<fecha>…) fecha. " +
                        "Sin «monto» se toma el primer valor del texto."
                )
            },
            minLines = 2, modifier = Modifier.fillMaxWidth()
        )

        Text("¿Qué es?", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(CustomRule.TYPE_EXPENSE, CustomRule.TYPE_INCOME, CustomRule.TYPE_TRANSFER, CustomRule.TYPE_IGNORE).forEach { t ->
                FilterChip(selected = type == t, onClick = { type = t }, label = { Text(typeLabel(t)) })
            }
        }

        if (type != CustomRule.TYPE_IGNORE) {
            Text("Banco", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = bank.isBlank(), onClick = { bank = "" }, label = { Text("Automático") })
                Banks.ALL.forEach { b -> FilterChip(selected = bank == b.code, onClick = { bank = b.code }, label = { Text(b.name) }) }
            }
            val cat = categories.firstOrNull { it.id == categoryId }
            val conceptList = concepts.filter { it.categoryId == categoryId }
            PickerButton("Categoría", cat?.let { "${it.icon} ${it.name}" } ?: "Automática", listOf<Pair<String?, String>>(null to "Automática") + categories.map { it.id to "${it.icon} ${it.name}" }) {
                categoryId = it; conceptId = null
            }
            if (categoryId != null) {
                PickerButton(
                    "Concepto", conceptList.firstOrNull { it.id == conceptId }?.name ?: "Ninguno",
                    listOf<Pair<String?, String>>(null to "Ninguno") + conceptList.map { it.id to it.name }
                ) { conceptId = it }
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        Text("Probar con este texto", style = MaterialTheme.typography.labelLarge)
        OutlinedTextField(sample, { sample = it }, label = { Text("Pega un mensaje de ejemplo") }, minLines = 2, maxLines = 6, modifier = Modifier.fillMaxWidth())
        if (sample.isNotBlank()) {
            val d = draft()
            val msg = CustomRules.validate(d) ?: when (val o = CustomRules.apply(
                listOf(d.copy(enabled = true)), sample, originFor(d.origin, d.sender), d.sender, null
            )) {
                is CustomRules.Outcome.Ignored -> "La regla coincide: el mensaje se ignoraría."
                is CustomRules.Outcome.Matched -> describe(o)
                CustomRules.Outcome.NoMatch -> "La regla NO coincide con este texto."
            }
            Text(msg, style = MaterialTheme.typography.bodyMedium)
        }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = {
                val d = draft()
                val e = CustomRules.validate(d)
                if (e != null) error = e else onSave(d)
            }) { Text("Guardar") }
            TextButton(onClick = onCancel) { Text("Cancelar") }
        }
    }
}

/** Botón que abre un menú para elegir una opción (id, texto). */
@Composable
private fun PickerButton(label: String, current: String, options: List<Pair<String?, String>>, onPick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(96.dp), style = MaterialTheme.typography.labelLarge)
        Column {
            OutlinedButton(onClick = { open = true }) { Text(current, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { (id, text) ->
                    DropdownMenuItem(text = { Text(text) }, onClick = { onPick(id); open = false })
                }
            }
        }
    }
}
