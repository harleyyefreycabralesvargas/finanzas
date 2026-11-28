package com.arley.finanzas.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arley.finanzas.Graph
import com.arley.finanzas.capture.TxNotifier
import com.arley.finanzas.data.Banks
import com.arley.finanzas.data.TxStatus
import com.arley.finanzas.ui.theme.FinanzasTheme
import com.arley.finanzas.util.Fmt
import kotlinx.coroutines.launch

/** Ventana flotante que abre la notificación: elegir categoría/concepto y registrar u omitir. */
class QuickPickActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    companion object {
        /** Viene de otra app HC: "Omitir" lo borra (no era un aviso real del banco). */
        const val EXTRA_EXTERNO = "externo"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(TxNotifier.EXTRA_TX)
        if (id == null) { finish(); return }
        val externo = intent.getBooleanExtra(EXTRA_EXTERNO, false)
        setContent {
            val ui = vm.ui.collectAsStateWithLifecycle().value ?: com.arley.finanzas.data.UiSettings()
            androidx.compose.runtime.LaunchedEffect(ui.hideAmounts) { Fmt.maskAmounts = ui.hideAmounts }
            FinanzasTheme(ui.theme, ui.accent) { QuickPick(vm, id, externo) { finish() } }
        }
    }
}

@Composable
private fun QuickPick(vm: MainViewModel, id: String, externo: Boolean, close: () -> Unit) {
    val txFlow = remember(id) { Graph.db.transactions().observe(id) }
    val tx by txFlow.collectAsState(initial = null)
    val cats by vm.categories.collectAsStateWithLifecycle()
    val concepts by vm.concepts.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val merchants by vm.merchants.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val maxH = LocalConfiguration.current.screenHeightDp.dp * 0.88f

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
            .clickable(remember { MutableInteractionSource() }, null, onClick = close),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().heightIn(max = maxH)
                .clickable(remember { MutableInteractionSource() }, null) { }
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(20.dp).navigationBarsPadding().imePadding()
            ) {
                val t = tx
                if (t == null || t.deleted) {
                    Text("Este movimiento ya no existe.", style = MaterialTheme.typography.bodyLarge)
                    return@Column
                }
                Text(
                    if (t.status == TxStatus.PENDING) "¿Registrar este movimiento?" else "Editar movimiento",
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold
                )
                Text(
                    "${Banks.name(t.bank)} · ${Fmt.dateTime(t.occurredAt)}" + (t.merchant?.let { " · $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                TxEditor(
                    tx = t, categories = cats, concepts = concepts, isNew = false,
                    onSave = { vm.save(it); close() },
                    onSkip = if (t.status == TxStatus.PENDING) ({
                        if (externo) Graph.scope.launch { Graph.repo.delete(t.id) } else vm.skip(t.id)
                        close()
                    }) else null,
                    onDelete = null,
                    onAddConcept = vm::addConcept,
                    onAddCategory = vm::addCategory,
                    predict = vm::predict,
                    notes = notes,
                    merchants = merchants,
                    onSkipAlways = if (t.status == TxStatus.PENDING && !externo) ({
                        val label = com.arley.finanzas.capture.Possible.parse(t.raw)?.label
                        vm.skipAlways(t.id)
                        if (label != null) android.widget.Toast.makeText(
                            ctx, "Ya no te mostraré avisos así de $label. Puedes cambiarlo en Reglas de lectura.", android.widget.Toast.LENGTH_LONG
                        ).show()
                        close()
                    }) else null
                )
            }
        }
    }
}
