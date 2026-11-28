package com.arley.finanzas.data

import androidx.room.withTransaction
import com.arley.finanzas.Graph
import com.arley.finanzas.sync.CategoryDto
import com.arley.finanzas.sync.ConceptDto
import com.arley.finanzas.sync.TxDto
import com.arley.finanzas.sync.toDto
import com.arley.finanzas.sync.toEntity
import kotlinx.serialization.Serializable

@Serializable
data class RuleDto(val key: String, val categoryId: String, val conceptId: String? = null, val updatedAt: Long = 0)

/**
 * Copia de seguridad completa (ver FORMATO-RESPALDO.md). La misma estructura la usa la app web,
 * así que un respaldo se puede pasar de Android a iPhone/PC y al revés.
 */
@Serializable
data class BackupFile(
    val app: String = "mis-finanzas",
    val version: Int = 1,
    val exportedAt: Long = 0,
    val categories: List<CategoryDto> = emptyList(),
    val concepts: List<ConceptDto> = emptyList(),
    val transactions: List<TxDto> = emptyList(),
    val rules: List<RuleDto> = emptyList(),
    val ownerName: String? = null,
    val alerts: AlertSettings? = null,
    val ui: UiSettings? = null,
    /** Saldo de partida por banco (opcional; solo viaja junto con los ajustes). */
    val balances: Map<String, BalanceAnchor>? = null
)

data class ImportResult(val categories: Int, val concepts: Int, val transactions: Int)

object Backup {

    suspend fun export(): String {
        val db = Graph.db
        val p = Graph.prefs
        val file = BackupFile(
            exportedAt = System.currentTimeMillis(),
            categories = db.categories().allIncludingDeleted().map { it.toDto() },
            concepts = db.concepts().allIncludingDeleted().map { it.toDto() },
            transactions = db.transactions().allIncludingDeleted().map { it.toDto() },
            rules = db.rules().all().map { RuleDto(it.key, it.categoryId, it.conceptId, it.updatedAt) },
            ownerName = p.ownerName().ifBlank { null },
            alerts = p.alerts(),
            ui = p.ui(),
            balances = p.balances().takeIf { it.isNotEmpty() }
        )
        return Graph.json.encodeToString(BackupFile.serializer(), file)
    }

    /**
     * Une el respaldo con lo que hay: gana la versión más reciente de cada elemento (por updatedAt).
     * Lo importado queda marcado para subir a la nube si hay sesión.
     */
    suspend fun import(json: String, withSettings: Boolean): ImportResult {
        val f = Graph.json.decodeFromString(BackupFile.serializer(), json)
        require(f.app == "mis-finanzas") { "Este archivo no es un respaldo de Mis Finanzas" }
        val db = Graph.db
        var nc = 0
        var nk = 0
        var nt = 0
        db.withTransaction {
            for (c in f.categories) {
                val local = db.categories().get(c.id)
                if (local == null || local.updatedAt < c.updatedAt) { db.categories().upsert(c.toEntity().copy(dirty = true)); nc++ }
            }
            for (c in f.concepts) {
                val local = db.concepts().get(c.id)
                if (local == null || local.updatedAt < c.updatedAt) { db.concepts().upsert(c.toEntity().copy(dirty = true)); nk++ }
            }
            for (t in f.transactions) {
                val local = db.transactions().get(t.id)
                if (local == null || local.updatedAt < t.updatedAt) { db.transactions().upsert(t.toEntity().copy(dirty = true)); nt++ }
            }
            for (r in f.rules) {
                val local = db.rules().get(r.key)
                if (local == null || local.updatedAt < r.updatedAt) db.rules().upsert(MerchantRuleEntity(r.key, r.categoryId, r.conceptId, r.updatedAt))
            }
        }
        if (withSettings) {
            f.alerts?.let { Graph.prefs.setAlerts(it) }
            f.ui?.let { Graph.prefs.setUi(it) }
            f.balances?.let { Graph.prefs.replaceBalances(Graph.prefs.balances() + it) }
            f.ownerName?.let { Graph.prefs.set(Prefs.K.OWNER_NAME, it) }
        }
        com.arley.finanzas.sync.SyncWorker.enqueue(Graph.app)
        return ImportResult(nc, nk, nt)
    }
}
