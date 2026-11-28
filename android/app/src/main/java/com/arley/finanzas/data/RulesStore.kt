package com.arley.finanzas.data

import android.content.Context
import com.arley.finanzas.capture.CustomRule
import com.arley.finanzas.capture.CustomRules
import com.arley.finanzas.capture.RulesFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Reglas de lectura del usuario, guardadas en `filesDir/reglas.json`.
 * La primera vez se siembran los ejemplos (desactivados) para que el usuario vea cómo se escriben.
 */
class RulesStore(ctx: Context) {
    private val file = File(ctx.applicationContext.filesDir, "reglas.json")
    private val lock = Any()
    private val _rules = MutableStateFlow<List<CustomRule>>(emptyList())
    val rules: StateFlow<List<CustomRule>> = _rules.asStateFlow()

    init {
        val loaded = runCatching { if (file.exists()) CustomRules.decode(file.readText()).rules else null }.getOrNull()
        if (loaded != null) {
            _rules.value = loaded
        } else {
            // Primera vez (o archivo dañado): ejemplos desactivados.
            _rules.value = CustomRules.EXAMPLES
            persist(CustomRules.EXAMPLES)
        }
    }

    private fun persist(list: List<CustomRule>) {
        runCatching {
            val tmp = File(file.parentFile, "reglas.json.tmp")
            tmp.writeText(CustomRules.encode(RulesFile(rules = list)))
            if (!tmp.renameTo(file)) { file.writeText(tmp.readText()); tmp.delete() }
        }
    }

    private fun update(block: (List<CustomRule>) -> List<CustomRule>) = synchronized(lock) {
        val next = block(_rules.value)
        _rules.value = next
        persist(next)
    }

    /** Crea o reemplaza (por id). */
    fun upsert(rule: CustomRule) = update { list ->
        if (list.any { it.id == rule.id }) list.map { if (it.id == rule.id) rule else it } else list + rule
    }

    fun delete(id: String) = update { list -> list.filterNot { it.id == id } }

    fun setEnabled(id: String, enabled: Boolean) = update { list -> list.map { if (it.id == id) it.copy(enabled = enabled) else it } }

    /** Fusiona por id: las del archivo reemplazan a las existentes con el mismo id y las nuevas se agregan. */
    fun merge(incoming: List<CustomRule>): Int {
        update { list ->
            val byId = incoming.associateBy { it.id }
            val kept = list.map { byId[it.id] ?: it }
            kept + incoming.filter { n -> list.none { it.id == n.id } }
        }
        return incoming.size
    }

    fun exportJson(): String = CustomRules.encode(RulesFile(rules = _rules.value))

    /** ¿Alguna regla activa se fija en este remitente/paquete para este tipo de origen? (deja pasar mensajes de remitentes no bancarios). */
    fun appliesToSender(originKind: String, sender: String): Boolean = _rules.value.any {
        it.enabled && it.sender.isNotBlank() &&
            (it.origin == CustomRule.ORIGIN_ALL || it.origin == originKind) &&
            sender.contains(it.sender.trim(), ignoreCase = true)
    }

    /** Remitentes (con @ o dominio) de reglas activas de correo, para ampliar la búsqueda IMAP. */
    fun emailSenders(): List<String> = _rules.value
        .filter { it.enabled && (it.origin == CustomRule.ORIGIN_EMAIL || it.origin == CustomRule.ORIGIN_ALL) }
        .map { it.sender.trim().lowercase() }
        .filter { it.contains('@') || it.contains('.') }
        .distinct()
}
