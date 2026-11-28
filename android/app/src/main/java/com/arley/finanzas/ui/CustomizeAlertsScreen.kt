package com.arley.finanzas.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.arley.finanzas.data.AlertMode
import com.arley.finanzas.data.AlertSettings
import com.arley.finanzas.data.Banks
import com.arley.finanzas.data.BelowMin
import com.arley.finanzas.util.Fmt

/** Ajustes de alertas. Cada cambio se guarda al instante, no hay botón "Guardar". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomizeAlertsScreen(
    settings: AlertSettings,
    onChange: (AlertSettings) -> Unit,
    onOpenSoundSettings: () -> Unit,
    onTestAlert: () -> Unit,
    onBack: () -> Unit,
    padding: PaddingValues
) {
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
                Text("Personalizar alertas", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
        }

        // ---------------- Modo ----------------
        item {
            SectionCard("¿Qué hacer cuando llega un movimiento?") {
                RadioRow(
                    "Preguntarme", "Te llega un aviso para registrarlo u omitirlo.",
                    settings.mode == AlertMode.ASK
                ) { onChange(settings.copy(mode = AlertMode.ASK)) }

                RadioRow(
                    "Registrar solo lo conocido", "Si ya registraste antes ese comercio o llave, se guarda solo.",
                    settings.mode == AlertMode.AUTO_KNOWN
                ) { onChange(settings.copy(mode = AlertMode.AUTO_KNOWN)) }

                RadioRow(
                    "Registrar todo automáticamente", "Se guarda con la categoría sugerida; puedes cambiarla después.",
                    settings.mode == AlertMode.AUTO_ALL
                ) { onChange(settings.copy(mode = AlertMode.AUTO_ALL)) }

                RadioRow(
                    "Sin avisos", "Se guarda en Revisar y tú lo revisas cuando quieras.",
                    settings.mode == AlertMode.SILENT
                ) { onChange(settings.copy(mode = AlertMode.SILENT)) }

                if (settings.mode == AlertMode.AUTO_KNOWN || settings.mode == AlertMode.AUTO_ALL) {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    SwitchRow("Avisarme cuando se registre solo", settings.notifyAutoRegistered) {
                        onChange(settings.copy(notifyAutoRegistered = it))
                    }
                }
            }
        }

        // ---------------- Qué detectar ----------------
        item {
            SectionCard("Qué detectar") {
                RadioRow(
                    "Solo bancos", "Como antes: solo avisos de tus bancos.",
                    settings.detectLevel == "NORMAL"
                ) { onChange(settings.copy(detectLevel = "NORMAL")) }
                RadioRow(
                    "Amplio (recomendado)", "También Uber, DiDi, Rappi, tiendas, recargas y facturas. Filtra la publicidad.",
                    settings.detectLevel == "AMPLIO"
                ) { onChange(settings.copy(detectLevel = "AMPLIO")) }
                RadioRow(
                    "Todo", "Cualquier aviso con un valor, incluso publicidad. Tú omites lo que sobre.",
                    settings.detectLevel == "TODO"
                ) { onChange(settings.copy(detectLevel = "TODO")) }
                if (settings.detectLevel != "NORMAL") {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Lo que no es de un banco siempre queda en \"Por revisar\" como \"Posible\": nunca se registra solo.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // ---------------- Bancos ----------------
        item {
            SectionCard("Bancos") {
                Text(
                    "Elige de qué bancos detectar movimientos.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Banks.ALL.filter { it.code != "EFECTIVO" && it.code != "OTRO" }.forEach { bank ->
                        val on = bank.code in settings.enabledBanks
                        Pill(bank.name, on) {
                            val next = if (on) settings.enabledBanks - bank.code else settings.enabledBanks + bank.code
                            onChange(settings.copy(enabledBanks = next))
                        }
                    }
                }
            }
        }

        // ---------------- Tipos ----------------
        item {
            SectionCard("Avisar por tipo") {
                SwitchRow("Gastos", settings.notifyExpense) { onChange(settings.copy(notifyExpense = it)) }
                SwitchRow("Ingresos", settings.notifyIncome) { onChange(settings.copy(notifyIncome = it)) }
                SwitchRow("Entre mis cuentas", settings.notifyTransfer) { onChange(settings.copy(notifyTransfer = it)) }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Si apagas uno, esos movimientos quedan en Revisar sin aviso.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ---------------- Monto mínimo ----------------
        item {
            // Sin clave: si se reiniciara con cada guardado, al escribir rápido se perderían dígitos.
            var amountText by remember {
                mutableStateOf(if (settings.minAmount > 0) settings.minAmount.toString() else "")
            }
            SectionCard("Monto mínimo") {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { v ->
                        amountText = moneyDigits(v)
                        onChange(settings.copy(minAmount = Fmt.parseInput(amountText) ?: 0L))
                    },
                    label = { Text("Monto mínimo") },
                    prefix = { Text("$ ") },
                    visualTransformation = ThousandsTransformation,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "0 = sin mínimo.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (settings.minAmount > 0) {
                    Spacer(Modifier.height(10.dp))
                    Text("Y los que están por debajo del mínimo:", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Pill("Guardar sin aviso", settings.belowMinAction == BelowMin.SILENT) {
                            onChange(settings.copy(belowMinAction = BelowMin.SILENT))
                        }
                        Pill("Registrar solo", settings.belowMinAction == BelowMin.AUTO) {
                            onChange(settings.copy(belowMinAction = BelowMin.AUTO))
                        }
                        Pill("Ignorar", settings.belowMinAction == BelowMin.IGNORE) {
                            onChange(settings.copy(belowMinAction = BelowMin.IGNORE))
                        }
                    }
                }
            }
        }

        // ---------------- Horario silencioso ----------------
        item {
            var editing by remember { mutableStateOf(-1) }
            SectionCard("Horario silencioso") {
                SwitchRow("Avisos sin sonido en la noche", settings.quietEnabled) {
                    onChange(settings.copy(quietEnabled = it))
                }
                if (settings.quietEnabled) {
                    Spacer(Modifier.height(4.dp))
                    TimeRow("Desde", hourLabel(settings.quietFrom)) { editing = 0 }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    TimeRow("Hasta", hourLabel(settings.quietTo)) { editing = 1 }
                }
            }
            val target = editing
            if (target >= 0) {
                TimePickerDialog(
                    initialMinutes = if (target == 0) settings.quietFrom else settings.quietTo,
                    onConfirm = { m ->
                        onChange(if (target == 0) settings.copy(quietFrom = m) else settings.copy(quietTo = m))
                        editing = -1
                    },
                    onDismiss = { editing = -1 }
                )
            }
        }

        // ---------------- Estilo del aviso ----------------
        item {
            SectionCard("Estilo del aviso") {
                SwitchRow("Aviso emergente (aparece arriba de la pantalla)", settings.popup) {
                    onChange(settings.copy(popup = it))
                }
                SwitchRow("Ocultar monto en pantalla bloqueada", settings.hideOnLockScreen) {
                    onChange(settings.copy(hideOnLockScreen = it))
                }
                SwitchRow("Mostrar el mensaje original del banco", settings.includeOriginal) {
                    onChange(settings.copy(includeOriginal = it))
                }

                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                Text("Botones del aviso", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                SwitchRow("✅ Registrar con la sugerencia", settings.showConfirmButton) {
                    onChange(settings.copy(showConfirmButton = it))
                }
                SwitchRow("📂 Elegir categoría", settings.showPickButton) {
                    onChange(settings.copy(showPickButton = it))
                }
                SwitchRow("⏭ Omitir", settings.showSkipButton) {
                    onChange(settings.copy(showSkipButton = it))
                }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenSoundSettings) { Text("Sonido y vibración…") }
                    OutlinedButton(onClick = onTestAlert) { Text("Enviar aviso de prueba") }
                }
            }
        }

        // ---------------- Recordatorio ----------------
        item {
            SectionCard("Recordatorio") {
                SwitchRow("Recordarme cada día si hay movimientos por revisar", settings.dailyReminder) {
                    onChange(settings.copy(dailyReminder = it))
                }
                if (settings.dailyReminder) {
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(8, 12, 18, 20, 22).forEach { h ->
                            Pill(hourLabel(h * 60, withMinutes = false), settings.reminderHour == h) {
                                onChange(settings.copy(reminderHour = h))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontWeight = FontWeight.Medium)
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun RadioRow(title: String, body: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onSelect)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TimeRow(label: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontWeight = FontWeight.Medium)
        Text(value, style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = onClick) { Text("Cambiar") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(initialMinutes: Int, onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    val st = rememberTimePickerState((initialMinutes / 60).coerceIn(0, 23), (initialMinutes % 60).coerceIn(0, 59), false)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onConfirm(st.hour * 60 + st.minute) }) { Text("Listo") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        text = { TimePicker(state = st) }
    )
}

/** Minutos desde medianoche -> "10:00 p. m." (o "10 p. m." si [withMinutes] es false). */
private fun hourLabel(minutes: Int, withMinutes: Boolean = true): String {
    val h24 = ((minutes / 60) % 24 + 24) % 24
    val h12 = if (h24 % 12 == 0) 12 else h24 % 12
    val ampm = if (h24 < 12) "a. m." else "p. m."
    val mm = minutes % 60
    return if (withMinutes) "$h12:${if (mm < 10) "0$mm" else "$mm"} $ampm" else "$h12 $ampm"
}
