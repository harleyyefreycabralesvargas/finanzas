package com.arley.finanzas.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CategoryEntity::class,
        ConceptEntity::class,
        TxEntity::class,
        MerchantRuleEntity::class,
        CaptureLogEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categories(): CategoryDao
    abstract fun concepts(): ConceptDao
    abstract fun transactions(): TxDao
    abstract fun rules(): RuleDao
    abstract fun captureLog(): CaptureLogDao

    companion object {
        fun build(ctx: Context): AppDatabase =
            Room.databaseBuilder(ctx, AppDatabase::class.java, "finanzas.db").build()
    }
}
