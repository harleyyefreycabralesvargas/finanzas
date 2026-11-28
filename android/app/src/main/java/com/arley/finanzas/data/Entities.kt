package com.arley.finanzas.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object TxType {
    const val EXPENSE = "EXPENSE"
    const val INCOME = "INCOME"
    const val TRANSFER = "TRANSFER"
}

object TxStatus {
    const val PENDING = "PENDING"
    const val CONFIRMED = "CONFIRMED"
    const val SKIPPED = "SKIPPED"
}

object TxSource {
    const val NOTIFICATION = "NOTIFICATION"
    const val SMS = "SMS"
    const val EMAIL = "EMAIL"
    const val MANUAL = "MANUAL"
    const val WEB = "WEB"
}

/** `dirty` = cambio local aún no subido a la nube. */
@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val icon: String,
    val color: String,
    val kind: String,
    val budget: Long? = null,
    val sort: Int = 0,
    val archived: Boolean = false,
    val deleted: Boolean = false,
    val updatedAt: Long = 0,
    val dirty: Boolean = false
)

@Entity(tableName = "concepts", indices = [Index("categoryId")])
data class ConceptEntity(
    @PrimaryKey val id: String,
    val categoryId: String,
    val name: String,
    val sort: Int = 0,
    val deleted: Boolean = false,
    val updatedAt: Long = 0,
    val dirty: Boolean = false
)

@Entity(
    tableName = "transactions",
    indices = [Index("occurredAt"), Index("status"), Index("dirty")]
)
data class TxEntity(
    @PrimaryKey val id: String,
    val amount: Long,
    val type: String,
    val bank: String,
    val categoryId: String? = null,
    val conceptId: String? = null,
    val merchant: String? = null,
    val note: String? = null,
    val occurredAt: Long,
    val status: String,
    val source: String,
    val raw: String? = null,
    val deleted: Boolean = false,
    val updatedAt: Long,
    val dirty: Boolean = true
)

/** Lo aprendido: "este comercio va en esta categoría/concepto". Solo local. */
@Entity(tableName = "merchant_rules")
data class MerchantRuleEntity(
    @PrimaryKey val key: String,
    val categoryId: String,
    val conceptId: String?,
    val updatedAt: Long
)

/** Registro de diagnóstico de lo que llegó de bancos/SMS y qué se hizo con ello. */
@Entity(tableName = "capture_log", indices = [Index("at")])
data class CaptureLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val origin: String,
    val text: String,
    val result: String,
    val txId: String? = null
)
