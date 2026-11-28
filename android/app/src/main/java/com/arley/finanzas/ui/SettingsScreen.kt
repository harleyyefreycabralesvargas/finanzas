package com.arley.finanzas.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.arley.finanzas.data.CaptureLogEntity
import com.arley.finanzas.data.Settings
import com.arley.finanzas.ui.theme.incomeColor
import com.arley.finanzas.util.Fmt
import com.arley.finanzas.util.HyperOs

object Perms {
    fun listenerEnabled(ctx: Context) = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    fun granted(ctx: Context, p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    fun smsOk(ctx: Context) = granted(ctx, Manifest.permission.RECEIVE_SMS) && granted(ctx, Manifest.permission.READ_SMS)
    fun notifOk(ctx: Context) = granted(ctx, Manifest.permission.POST_NOTIFICATIONS)
}

@Composable
fun SettingsScreen(
    vm: MainViewModel,
    settings: Settings?,
    busy: Boolean,
    dirty: Int,
    log: List<CaptureLogEntity>,
    padding: PaddingValues,
    onCustomizeAlerts: () -> Unit,
    onCustomizeUi: () -> Unit,
    onCustomizeRules: () -> Unit,
    onOpenLegal: () -> Unit
) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }

    val listener = remember(tick) { Perms.listenerEnabled(ctx) }
    val sms = remember(tick) { Perms.smsOk(ctx) }
    val notif = remember(tick) { Perms.notifOk(ctx) }
    val battery = remember(tick) { HyperOs.isIgnoringBatteryOptimizations(ctx) }

    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    var importWithSettings by remember { mutableStateOf(false) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importBackup(ctx, uri, importWithSettings)
    }
    var confirmReset by remember { mutableStateOf(false) }
    // La versión pública (para compartir) no trae servidor: la nube solo aparece si está configurada.
    val cloudAvailable = com.arley.finanzas.BuildConfig.SERVER_URL.isNotBlank() || settings?.loggedIn == true

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("Ajustes", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }

        item {
            SectionCard("Personalizar") {
                NavRow("🎬", "Ver video tutorial", "2 minutos: cómo configurar alertas, colores, registrar y respaldar") {
                    ctx.startActivity(Intent(ctx, TutorialActivity::class.java))
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                NavRow("🔔", "Alertas", "Cuándo y cómo te avisa: bancos, montos, horario silencioso, botones…", onCustomizeAlerts)
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                NavRow("🎨", "Interfaz y menú", "Tema, color, pestañas, pantalla de inicio, modo privado…", onCustomizeUi)
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                NavRow("📐", "Reglas de lectura", "Enseña a la app a leer mensajes de tus bancos o de otros remitentes", onCustomizeRules)
            }
        }

        // ---------------- Captura ----------------
        item {
            SectionCard("Detección automática") {
                Text(
                    "La app lee las notificaciones de Nequi, Bancolombia, Daviplata, Davivienda, Nu, Banco de Bogotá y Lulo, y los SMS de los bancos. Nada sale del teléfono excepto a tu propia nube.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                PermRow("Leer notificaciones de bancos", listener) {
                    ctx.startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                PermRow("Leer SMS de bancos", sms) {
                    smsLauncher.launch(arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS))
                }
                PermRow("Mostrar avisos para registrar", notif) { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                PermRow("Sin restricción de batería", battery) { HyperOs.requestIgnoreBatteryOptimizations(ctx) }
                if (HyperOs.isXiaomi) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "En Xiaomi/POCO activa también \"Inicio automático\" y batería \"Sin restricciones\" para que no se cierre la detección.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { HyperOs.openAutostart(ctx) }) { Text("Inicio automático") }
                        TextButton(onClick = { HyperOs.openBatterySaver(ctx) }) { Text("Ahorro de batería") }
                    }
                }
                if (!listener || !sms) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Si Android dice \"Ajuste restringido\": abre Información de la app → menú ⋮ (arriba a la derecha) → \"Permitir ajustes restringidos\", y vuelve a intentarlo.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { HyperOs.openAppDetails(ctx) }) { Text("Abrir información de la app") }
                }
            }
        }

        item { MailCard(vm) }

        item {
            SectionCard("Importar SMS anteriores") {
                Text(
                    "Busca SMS de tus bancos ya recibidos y los deja en \"Por revisar\" para que los registres.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30 to "30 días", 90 to "90 días", 3650 to "Todo").forEach { (d, label) ->
                        OutlinedButton(enabled = sms && !busy, onClick = { vm.importSms(ctx, d) }) { Text(label) }
                    }
                }
            }
        }

        item {
            var askYear by remember { mutableStateOf(false) }
            SectionCard("Detección") {
                Text(
                    "Busca avisos del año (SMS y correo) que hablen de plata y los deja en \"Por revisar\", sin avisos.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(enabled = !busy, onClick = { askYear = true }) { Text("Buscar posibles movimientos desde el 1 de enero") }
            }
            if (askYear) androidx.compose.material3.AlertDialog(
                onDismissRequest = { askYear = false },
                title = { Text("¿Revisar todo el año?") },
                text = {
                    Text(
                        "Esto puede traer muchos movimientos viejos a Por revisar. Lo que registres de antes de tu inicio cambia el " +
                            "\"Inicio del mes\" y los saldos. Puedes omitirlos en bloque."
                    )
                },
                confirmButton = { TextButton(onClick = { askYear = false; vm.reviewYear(ctx) }) { Text("Buscar") } },
                dismissButton = { TextButton(onClick = { askYear = false }) { Text("Cancelar") } }
            )
        }

        item {
            SectionCard("Preferencias") {
                var name by remember(settings?.ownerName) { mutableStateOf(settings?.ownerName ?: "") }
                OutlinedTextField(
                    name, { name = it },
                    label = { Text("Tu nombre completo (como sale en el banco)") },
                    supportingText = { Text("Sirve para reconocer transferencias entre tus propias cuentas.") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                if (name.trim() != (settings?.ownerName ?: "")) {
                    TextButton(onClick = { vm.setOwnerName(name) }) { Text("Guardar nombre") }
                }
            }
        }

        // ---------------- Nube ----------------
        if (cloudAvailable) item {
            SectionCard("Nube personal") {
                if (settings?.loggedIn == true) {
                    Text("✅ Conectado a ${settings.serverUrl.removePrefix("https://")}", fontWeight = FontWeight.Medium)
                    Text(
                        "Última sincronización: ${Fmt.ago(settings.lastSync)}" + if (dirty > 0) " · $dirty cambios por subir" else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    settings.syncError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(enabled = !busy, onClick = vm::syncNow) { Text(if (busy) "Sincronizando…" else "Sincronizar ahora") }
                        TextButton(onClick = vm::logout) { Text("Desconectar") }
                    }
                } else {
                    var url by remember(settings?.serverUrl) { mutableStateOf(settings?.serverUrl ?: "") }
                    var pw by remember { mutableStateOf("") }
                    Text(
                        "Respaldo en tu servidor (Vercel) con panel web y reporte mensual a tu correo. La app funciona igual sin conexión.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    settings?.syncError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(url, { url = it }, label = { Text("Dirección del servidor") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        pw, { pw = it }, label = { Text("Contraseña") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(enabled = !busy && url.isNotBlank() && pw.isNotBlank(), onClick = { vm.login(url, pw) }) {
                        Text(if (busy) "Conectando…" else "Conectar")
                    }
                }
            }
        }

        item {
            SectionCard("Respaldo y exportar") {
                Text(
                    "Tus datos viven en este teléfono" + (if (settings?.loggedIn == true) " y en tu nube" else "") +
                        ". Guarda un respaldo de vez en cuando (por ejemplo en Drive) para no perder nada si cambias de celular. " +
                        "El respaldo también sirve para pasar tus datos a la app web (iPhone/PC).",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(enabled = !busy, onClick = { vm.exportBackup(ctx) }) { Text("Guardar respaldo") }
                    OutlinedButton(enabled = !busy, onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }) { Text("Cargar respaldo") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(checked = importWithSettings, onCheckedChange = { importWithSettings = it })
                    Text("Al cargar, traer también alertas e interfaz", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(onClick = { vm.exportCsv(ctx) }) { Text("Exportar movimientos a Excel (CSV)") }
            }
        }

        item {
            SectionCard("Empezar de cero") {
                Text(
                    "Borra todos los movimientos" + (if (settings?.loggedIn == true) " (también en tu nube)" else "") +
                        " para arrancar limpio. Te recomendamos guardar un respaldo antes.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { confirmReset = true }) { Text("Empezar de cero…", color = MaterialTheme.colorScheme.error) }
            }
        }

        // ---------------- Diagnóstico ----------------
        item {
            var open by remember { mutableStateOf(false) }
            SectionCard("Diagnóstico de mensajes", trailing = {
                TextButton(onClick = { open = !open }) { Text(if (open) "Ocultar" else "Ver (${log.size})") }
            }) {
                Text(
                    "Últimos mensajes de bancos que vio la app y qué hizo con ellos. Si alguno no se detectó bien, compártelo para ajustar el lector.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(enabled = !busy, onClick = vm::reanalyze) { Text("Volver a analizar los no reconocidos") }
                if (open) log.forEach { e ->
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    var expanded by remember(e.id) { mutableStateOf(false) }
                    Column(Modifier.clickable { expanded = !expanded }) {
                        Row {
                            val (label, color) = when (e.result) {
                                "OK" -> "Detectado" to incomeColor()
                                "DUPLICATE" -> "Duplicado" to MaterialTheme.colorScheme.onSurfaceVariant
                                "BANK_OFF" -> "Banco desactivado" to MaterialTheme.colorScheme.onSurfaceVariant
                                "BELOW_MIN" -> "Bajo el monto mínimo" to MaterialTheme.colorScheme.onSurfaceVariant
                                "RULE_IGNORED" -> "Ignorado por tu regla" to MaterialTheme.colorScheme.onSurfaceVariant
                                "POSSIBLE" -> "Posible movimiento" to MaterialTheme.colorScheme.primary
                                else -> "No reconocido" to MaterialTheme.colorScheme.error
                            }
                            Text(label, color = color, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            Text(Fmt.dateTime(e.at), style = MaterialTheme.typography.labelSmall)
                        }
                        Text(originLabel(e.origin), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(e.text, style = MaterialTheme.typography.bodySmall, maxLines = if (expanded) 20 else 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        item {
            NavRow("📄", "Términos, privacidad y licencia", "Cómo se usan y protegen tus datos", onOpenLegal)
        }
        item {
            Text("Mis Finanzas · v" + com.arley.finanzas.BuildConfig.VERSION_NAME, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(8.dp))
        }
    }

    if (confirmReset) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("¿Empezar de cero?") },
            text = {
                Text(
                    "Se borran todos tus movimientos" + (if (settings?.loggedIn == true) ", también en la nube" else "") +
                        ". No se puede deshacer (salvo que tengas un respaldo).\n\n" +
                        "• Conservar lo aprendido: mantiene categorías, conceptos y las sugerencias de comercios.\n" +
                        "• Borrar todo: deja la app como recién instalada."
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmReset = false; vm.resetAll(keepLearned = true) }) { Text("Conservar lo aprendido") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { confirmReset = false; vm.resetAll(keepLearned = false) }) {
                        Text("Borrar todo", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { confirmReset = false }) { Text("Cancelar") }
                }
            }
        )
    }
}

/** Etiqueta legible del origen guardado en el diagnóstico ("MAIL:x@y.com" -> "Correo · x@y.com"). */
private fun originLabel(origin: String): String = when {
    origin.startsWith("MAIL:") -> "Correo · " + origin.removePrefix("MAIL:")
    else -> origin
}

@Composable
private fun NavRow(icon: String, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(icon, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PermRow(label: String, ok: Boolean, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (ok) "✅" else "⚠️")
        Spacer(Modifier.width(10.dp))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        if (!ok) TextButton(onClick = onFix) { Text("Activar") }
    }
}
