package com.arley.finanzas.sync

import android.content.Context
import androidx.room.withTransaction
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.arley.finanzas.Graph
import com.arley.finanzas.data.Prefs
import com.arley.finanzas.data.TxSource
import java.util.concurrent.TimeUnit

/** Sube cambios locales y baja los de la nube (panel web). Ver CONTRATO-API.md. */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    companion object {
        private const val ONE = "sync-now"
        private const val PERIODIC = "sync-periodic"

        private val NET = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun enqueue(ctx: Context) {
            val req = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(NET)
                .setInitialDelay(3, TimeUnit.SECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(ctx).enqueueUniqueWork(ONE, ExistingWorkPolicy.REPLACE, req)
        }

        fun schedulePeriodic(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS).setConstraints(NET).build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        /** Ejecuta una sincronización completa. Lanza ApiError si falla. */
        suspend fun runSync() {
            val prefs = Graph.prefs
            if (prefs.token() == null) return
            val db = Graph.db
            val cats = db.categories()
            val cons = db.concepts()
            val txs = db.transactions()

            var rounds = 0
            while (rounds++ < 20) {
                val dc = cats.dirty()
                val dn = cons.dirty()
                val dt = txs.dirty()
                val since = prefs.get(Prefs.K.LAST_REV) ?: 0L
                val resp = Graph.api.call { api ->
                    api.sync(SyncRequest(since, dc.map { it.toDto() }, dn.map { it.toDto() }, dt.map { it.toSyncDto() }))
                }
                db.withTransaction {
                    dc.forEach { cats.markClean(it.id, it.updatedAt) }
                    dn.forEach { cons.markClean(it.id, it.updatedAt) }
                    dt.forEach { txs.markClean(it.id, it.updatedAt) }
                    // Aplica lo del servidor si es igual o más nuevo y no hay un cambio local pendiente más nuevo.
                    for (c in resp.categories) {
                        val local = cats.get(c.id)
                        if (local == null || (!local.dirty && local.updatedAt <= c.updatedAt) || local.updatedAt < c.updatedAt) {
                            cats.upsert(c.toEntity())
                        }
                    }
                    for (c in resp.concepts) {
                        val local = cons.get(c.id)
                        if (local == null || (!local.dirty && local.updatedAt <= c.updatedAt) || local.updatedAt < c.updatedAt) {
                            cons.upsert(c.toEntity())
                        }
                    }
                    for (t in resp.transactions) {
                        val local = txs.get(t.id)
                        if (local == null || (!local.dirty && local.updatedAt <= t.updatedAt) || local.updatedAt < t.updatedAt) {
                            val e = t.toEntity()
                            // El servidor guarda los correos como NOTIFICATION: aquí se conserva "Correo".
                            txs.upsert(if (local?.source == TxSource.EMAIL && e.source == TxSource.NOTIFICATION) e.copy(source = TxSource.EMAIL) else e)
                        }
                    }
                }
                prefs.set(Prefs.K.LAST_REV, resp.rev)
                val moreLocal = dt.size >= 500 || dc.size >= 500 || dn.size >= 1000
                if (!resp.more && !moreLocal) break
            }
            prefs.set(Prefs.K.LAST_SYNC, System.currentTimeMillis())
            prefs.remove(Prefs.K.SYNC_ERROR)
        }
    }

    override suspend fun doWork(): Result = try {
        runSync()
        Result.success()
    } catch (e: ApiError) {
        Graph.prefs.set(Prefs.K.SYNC_ERROR, e.message)
        when {
            e.isAuthFailure -> {
                Graph.prefs.logout(e.message)
                Result.failure()
            }
            runAttemptCount < 5 -> Result.retry()
            else -> Result.failure()
        }
    } catch (e: Exception) {
        Graph.prefs.set(Prefs.K.SYNC_ERROR, e.message ?: "Error de sincronización")
        if (runAttemptCount < 5) Result.retry() else Result.failure()
    }
}
