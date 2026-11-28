package com.arley.finanzas.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.arley.finanzas.Graph
import com.arley.finanzas.capture.TxNotifier
import com.arley.finanzas.data.Banks
import kotlinx.coroutines.launch

/**
 * Puerta de entrada del ecosistema HC: otra app (HC Escáner) manda un gasto con
 * action = com.arley.finanzas.action.REGISTRAR y extras monto/comercio/banco/nota/origen/fecha.
 * Nunca se registra solo: se crea PENDIENTE y se abre la ventana rápida para que el usuario elija
 * categoría y confirme (u omita, y entonces se borra). Contrato en escaner/ECOSISTEMA.md.
 */
class RegistrarExternoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val i = intent
        val monto = i.getLongExtra("monto", 0L)
        if (i.action != ACTION || monto !in 1..10_000_000_000L) { finish(); return }
        val comercio = i.getStringExtra("comercio")?.let(::limpiar)?.take(80)?.ifBlank { null }
        val banco = i.getStringExtra("banco")?.takeIf { b -> Banks.ALL.any { it.code == b } } ?: "OTRO"
        val nota = i.getStringExtra("nota")?.let(::limpiar)?.take(200)?.ifBlank { null }
        val origen = (i.getStringExtra("origen")?.let(::limpiar)?.take(60)?.ifBlank { null } ?: "Otra app")
        val ahora = System.currentTimeMillis()
        // Fecha del recibo/QR si viene y es razonable (no futura, no más de 1 año atrás).
        val fecha = i.getLongExtra("fecha", ahora).takeIf { it in (ahora - 365L * 86_400_000L)..(ahora + 60_000L) } ?: ahora

        lifecycleScope.launch {
            val r = runCatching { Graph.repo.registerExternal(monto, comercio, banco, nota, origen, fecha) }.getOrNull()
            if (r == null) {
                Toast.makeText(this@RegistrarExternoActivity, "No se pudo crear el movimiento", Toast.LENGTH_LONG).show()
            } else {
                startActivity(
                    Intent(this@RegistrarExternoActivity, QuickPickActivity::class.java)
                        .putExtra(TxNotifier.EXTRA_TX, r.first)
                        .putExtra(QuickPickActivity.EXTRA_EXTERNO, r.second)
                )
            }
            finish()
        }
    }

    private fun limpiar(s: String) = s.filter { it >= ' ' }.trim()

    companion object {
        const val ACTION = "com.arley.finanzas.action.REGISTRAR"
    }
}
