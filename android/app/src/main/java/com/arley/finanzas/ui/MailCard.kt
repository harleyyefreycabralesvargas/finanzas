package com.arley.finanzas.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arley.finanzas.util.Fmt

/** Ajustes > "Correo de bancos (Gmail)". */
@Composable
fun MailCard(vm: MainViewModel) {
    val ctx = LocalContext.current
    val st by vm.mail.collectAsStateWithLifecycle()
    val error by vm.mailError.collectAsStateWithLifecycle()
    val busy by vm.mailBusy.collectAsStateWithLifecycle()
    var confirmDisconnect by remember { mutableStateOf(false) }

    SectionCard("Correo de bancos (Gmail)") {
        Text(
            "Algunos bancos no siempre mandan SMS, pero sí correo. La app lee SOLO los correos de alertas de tus bancos, sin marcarlos como leídos, y todo queda en este teléfono.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        if (!st.connected) {
            var email by remember { mutableStateOf("") }
            var pass by remember { mutableStateOf("") }
            var show by remember { mutableStateOf(false) }
            OutlinedTextField(
                email, { email = it }, label = { Text("Correo") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                pass, { pass = it }, label = { Text("Contraseña de aplicación (16 letras)") }, singleLine = true,
                visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = { TextButton(onClick = { show = !show }) { Text(if (show) "Ocultar" else "Ver") } },
                modifier = Modifier.fillMaxWidth()
            )
            error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            st.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://myaccount.google.com/apppasswords")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }) { Text("¿Cómo la creo?") }
                Button(enabled = !busy && email.isNotBlank() && pass.isNotBlank(), onClick = { vm.connectMail(ctx, email, pass) }) {
                    Text(if (busy) "Conectando…" else "Conectar")
                }
            }
        } else {
            Text("✅ ${st.email}", fontWeight = FontWeight.Medium)
            val last = if (st.lastCheck > 0) "Última revisión: ${Fmt.ago(st.lastCheck)} · ${st.lastFound} encontrados" else "Aún no se ha revisado"
            Text(last, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            st.lastResult?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            st.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Revisar automáticamente (cada 15 min)", Modifier.weight(1f), fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(8.dp))
                Switch(checked = st.auto, onCheckedChange = { vm.setMailAuto(ctx, it) })
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(enabled = !st.running, onClick = { vm.mailCheckNow(ctx) }) {
                    Text(if (st.running) "Revisando…" else "Revisar ahora")
                }
                TextButton(onClick = { confirmDisconnect = true }) { Text("Desconectar", color = MaterialTheme.colorScheme.error) }
            }
            Spacer(Modifier.height(6.dp))
            Text("Traer correos anteriores:", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30 to "30 días", 90 to "90 días", 0 to "Todo").forEach { (d, label) ->
                    OutlinedButton(enabled = !st.running, onClick = { vm.mailHistory(ctx, d) }) { Text(label) }
                }
            }
        }
    }

    if (confirmDisconnect) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDisconnect = false },
            title = { Text("¿Desconectar el correo?") },
            text = { Text("Se borran la contraseña guardada y el seguimiento de correos. Los movimientos ya registrados se quedan.") },
            confirmButton = { TextButton(onClick = { confirmDisconnect = false; vm.disconnectMail(ctx) }) { Text("Desconectar", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDisconnect = false }) { Text("Cancelar") } }
        )
    }
}
