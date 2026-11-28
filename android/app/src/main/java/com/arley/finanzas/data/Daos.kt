package com.arley.finanzas.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Texto usado antes (nota o comercio) para autocompletar. */
data class TextUse(val text: String, val categoryId: String?, val uses: Int)

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE NOT deleted ORDER BY kind, sort, name")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE NOT deleted ORDER BY kind, sort, name")
    suspend fun all(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun get(id: String): CategoryEntity?

    @Query("SELECT COALESCE(MAX(sort), 0) FROM categories")
    suspend fun maxSort(): Int

    @Upsert
    suspend fun upsert(c: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(c: List<CategoryEntity>)

    @Query("SELECT * FROM categories WHERE dirty LIMIT 500")
    suspend fun dirty(): List<CategoryEntity>

    @Query("SELECT * FROM categories")
    suspend fun allIncludingDeleted(): List<CategoryEntity>

    @Query("UPDATE categories SET dirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markClean(id: String, updatedAt: Long)
}

@Dao
interface ConceptDao {
    @Query("SELECT * FROM concepts WHERE NOT deleted ORDER BY sort, name")
    fun observeAll(): Flow<List<ConceptEntity>>

    @Query("SELECT * FROM concepts WHERE id = :id")
    suspend fun get(id: String): ConceptEntity?

    @Upsert
    suspend fun upsert(c: ConceptEntity)

    @Query("SELECT * FROM concepts WHERE dirty LIMIT 1000")
    suspend fun dirty(): List<ConceptEntity>

    @Query("SELECT * FROM concepts")
    suspend fun allIncludingDeleted(): List<ConceptEntity>

    @Query("UPDATE concepts SET deleted = 1, dirty = 1, updatedAt = :t WHERE NOT deleted")
    suspend fun deleteAll(t: Long)

    @Query("UPDATE concepts SET dirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markClean(id: String, updatedAt: Long)
}

@Dao
interface TxDao {
    @Query(
        "SELECT * FROM transactions WHERE NOT deleted AND status = 'CONFIRMED' " +
            "AND occurredAt >= :from AND occurredAt < :to ORDER BY occurredAt DESC"
    )
    fun observeConfirmed(from: Long, to: Long): Flow<List<TxEntity>>

    @Query("SELECT * FROM transactions WHERE NOT deleted AND status = 'PENDING' ORDER BY occurredAt DESC")
    fun observePending(): Flow<List<TxEntity>>

    @Query("SELECT * FROM transactions WHERE NOT deleted AND status = 'PENDING' ORDER BY occurredAt DESC")
    suspend fun pending(): List<TxEntity>

    @Query(
        "SELECT * FROM transactions WHERE NOT deleted AND status != 'SKIPPED' " +
            "AND occurredAt >= :from AND occurredAt < :to ORDER BY occurredAt DESC"
    )
    fun observeRange(from: Long, to: Long): Flow<List<TxEntity>>

    /** Movimientos vigentes posteriores a [from] (para calcular saldos). */
    @Query("SELECT * FROM transactions WHERE NOT deleted AND occurredAt > :from")
    fun observeSince(from: Long): Flow<List<TxEntity>>

    @Query("SELECT * FROM transactions WHERE NOT deleted AND bank = :bank AND occurredAt > :from")
    suspend fun bankSince(bank: String, from: Long): List<TxEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun get(id: String): TxEntity?

    @Query("SELECT * FROM transactions WHERE id = :id")
    fun observe(id: String): Flow<TxEntity?>

    @Upsert
    suspend fun upsert(t: TxEntity)

    /** Candidatos a duplicado: mismo banco, tipo y monto en una ventana de tiempo. */
    @Query(
        "SELECT * FROM transactions WHERE NOT deleted AND bank = :bank AND amount = :amount " +
            "AND occurredAt BETWEEN :from AND :to"
    )
    suspend fun similar(bank: String, amount: Long, from: Long, to: Long): List<TxEntity>

    /** Cuántos movimientos (de cualquier banco y estado, no borrados) tienen ese monto en la ventana: duplicados del lector amplio. */
    @Query("SELECT COUNT(*) FROM transactions WHERE NOT deleted AND amount = :amount AND occurredAt BETWEEN :from AND :to")
    suspend fun countAmountBetween(amount: Long, from: Long, to: Long): Int

    /** Movimientos del mismo banco y tipo cerca en el tiempo (para unir avisos con y sin valor). */
    @Query(
        "SELECT * FROM transactions WHERE NOT deleted AND bank = :bank AND type = :type " +
            "AND occurredAt BETWEEN :from AND :to ORDER BY occurredAt DESC"
    )
    suspend fun nearby(bank: String, type: String, from: Long, to: Long): List<TxEntity>

    @Query("SELECT COUNT(*) FROM transactions WHERE raw = :raw AND occurredAt > :since")
    suspend fun countRaw(raw: String, since: Long): Int

    /** Contraparte de una transferencia entre mis cuentas: mismo monto, otro banco, tipo opuesto. */
    @Query(
        "SELECT * FROM transactions WHERE NOT deleted AND amount = :amount AND bank != :bank " +
            "AND type = :otherType AND occurredAt BETWEEN :from AND :to AND status != 'SKIPPED' LIMIT 1"
    )
    suspend fun counterpart(amount: Long, bank: String, otherType: String, from: Long, to: Long): TxEntity?

    @Query("SELECT * FROM transactions WHERE dirty LIMIT 500")
    suspend fun dirty(): List<TxEntity>

    @Query("SELECT * FROM transactions")
    suspend fun allIncludingDeleted(): List<TxEntity>

    /** Fecha del movimiento vigente más antiguo y cuántos borrados hay (para saber desde cuándo empezó el usuario). */
    @Query("SELECT MIN(occurredAt) FROM transactions WHERE NOT deleted")
    suspend fun oldestActive(): Long?

    @Query("SELECT COUNT(*) FROM transactions WHERE deleted")
    suspend fun deletedCount(): Int

    /** Borrado lógico de todo (se propaga a la nube en la próxima sincronización). */
    @Query("UPDATE transactions SET deleted = 1, dirty = 1, updatedAt = :t WHERE NOT deleted")
    suspend fun deleteAll(t: Long): Int

    @Query("SELECT COUNT(*) FROM transactions WHERE dirty")
    fun observeDirtyCount(): Flow<Int>

    @Query("UPDATE transactions SET dirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markClean(id: String, updatedAt: Long)

    @Query("SELECT * FROM transactions WHERE NOT deleted AND status = 'CONFIRMED' ORDER BY occurredAt")
    suspend fun allConfirmed(): List<TxEntity>

    /** Historial reciente para predecir categoría/concepto/nota. */
    @Query("SELECT * FROM transactions WHERE NOT deleted AND status = 'CONFIRMED' AND id != :exclude ORDER BY occurredAt DESC LIMIT 1500")
    suspend fun history(exclude: String): List<TxEntity>

    @Query(
        "SELECT note AS text, categoryId, COUNT(*) AS uses FROM transactions WHERE NOT deleted AND note IS NOT NULL " +
            "AND status = 'CONFIRMED' GROUP BY note ORDER BY MAX(occurredAt) DESC LIMIT 300"
    )
    fun observeNotes(): Flow<List<TextUse>>

    @Query(
        "SELECT merchant AS text, categoryId, COUNT(*) AS uses FROM transactions WHERE NOT deleted AND merchant IS NOT NULL " +
            "AND status = 'CONFIRMED' GROUP BY merchant ORDER BY MAX(occurredAt) DESC LIMIT 300"
    )
    fun observeMerchants(): Flow<List<TextUse>>
}

@Dao
interface RuleDao {
    @Query("SELECT * FROM merchant_rules WHERE `key` = :key")
    suspend fun get(key: String): MerchantRuleEntity?

    @Upsert
    suspend fun upsert(r: MerchantRuleEntity)

    @Query("SELECT * FROM merchant_rules")
    suspend fun all(): List<MerchantRuleEntity>

    @Query("DELETE FROM merchant_rules")
    suspend fun clear()
}

@Dao
interface CaptureLogDao {
    @Query("SELECT * FROM capture_log ORDER BY at DESC LIMIT 150")
    fun observeRecent(): Flow<List<CaptureLogEntity>>

    @Insert
    suspend fun insert(e: CaptureLogEntity): Long

    @Query("DELETE FROM capture_log WHERE id NOT IN (SELECT id FROM capture_log ORDER BY at DESC LIMIT 300)")
    suspend fun trim()

    @Query("SELECT * FROM capture_log WHERE result = 'IGNORED' AND at > :since ORDER BY at")
    suspend fun ignoredSince(since: Long): List<CaptureLogEntity>

    @Query("DELETE FROM capture_log WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM capture_log")
    suspend fun clear()
}
