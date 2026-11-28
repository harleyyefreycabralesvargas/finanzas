package com.arley.finanzas.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withLock
import com.arley.finanzas.Graph
import com.arley.finanzas.data.Repository
import com.arley.finanzas.mail.MailException
import com.arley.finanzas.mail.MailReader
import java.util.concurrent.TimeUnit

/** Resultado de una revisión del correo. */
data class MailSummary(val created: Int, val existing: Int) {
    val found get() = created + existing
    fun text(): String {
        val n = if (created == 1) "1 movimiento nuevo" else "$created movimientos nuevos"
        return "$n · $existing ya estaban"
    }
}

object MailSync {
    private const val DAY = 86_400_000L
    private val lock = kotlinx.coroutines.sync.Mutex()

    /**
     * Revisa el correo desde [since] (null = todo). Solo avisa ([notify]) de correos recibidos en las últimas 24 h;
     * lo más viejo entra sin aviso a "Por revisar". Guarda el resultado o el error en [com.arley.finanzas.mail.MailState].
     */
    suspend fun run(since: Long?, notify: Boolean): MailSummary = lock.withLock {
        val state = Graph.mailState
        val creds = Graph.mailCreds.get() ?: throw MailException("No hay un correo conectado.")
        state.setRunning(true)
        var created = 0
        var existing = 0
        try {
            val now = System.currentTimeMillis()
            // Los ya revisados en una vuelta anterior cuentan como "ya estaban" (si no, la 2.ª revisión seguida dice 0).
            val broad = Graph.repo.levelOf(Graph.prefs.alerts()) != com.arley.finanzas.capture.BroadParser.Level.NORMAL
            MailReader.fetch(creds, since, Graph.rules.emailSenders(), { id -> state.isProcessed(id).also { if (it) existing++ } }, broad) { f ->
                // IMAP filtra por día: lo anterior a la hora pedida se salta (sin marcarlo, por si luego se piden los anteriores).
                if (since != null && f.mail.receivedAt < since) return@fetch
                val alert = notify && f.mail.receivedAt >= now - DAY
                when (Graph.repo.captureEmail(f.mail, alert)) {
                    Repository.CaptureResult.CREATED -> created++
                    Repository.CaptureResult.DUPLICATE -> existing++
                    Repository.CaptureResult.IGNORED -> {}
                }
                state.markProcessed(f.id)
            }
            val s = MailSummary(created, existing)
            state.success(s.found, s.text())
            s
        } catch (e: MailException) {
            state.failure(e.message ?: "Error al revisar el correo", e.authFailed)
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val m = MailReader.friendly(e)
            state.failure(m.message ?: "Error al revisar el correo", m.authFailed)
            throw m
        } finally {
            state.saveIds()
            state.setRunning(false)
        }
    }

    /** Desde cuándo buscar en la revisión normal: última revisión menos 2 días (o 3 días atrás si es la primera). */
    fun normalSince(): Long {
        val last = Graph.mailState.lastCheck
        val now = System.currentTimeMillis()
        return if (last > 0) last - 2 * DAY else now - 3 * DAY
    }
}

/** Revisa el correo de bancos: periódico (cada 15 min) o único ("Revisar ahora", "Traer anteriores"). */
class MailWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val mode = inputData.getString(KEY_MODE) ?: MODE_PERIODIC
        if (!Graph.mailCreds.has()) return Result.success()
        if (mode == MODE_PERIODIC && !Graph.mailState.auto) return Result.success()
        val since: Long? = when (mode) {
            MODE_HISTORY -> inputData.getInt(KEY_DAYS, 0).takeIf { it > 0 }?.let { System.currentTimeMillis() - it * 86_400_000L }
            MODE_SINCE -> inputData.getLong(KEY_SINCE, 0L).takeIf { it > 0 }
            MODE_RECENT -> System.currentTimeMillis() - inputData.getInt(KEY_DAYS, 3) * 86_400_000L
            else -> MailSync.normalSince()
        }.let { s ->
            // Lo automático nunca trae lo anterior a "Empezar de cero" ("Traer correos anteriores" sí, si el usuario lo pide).
            val start = if (mode == MODE_HISTORY || mode == MODE_SINCE) null else Graph.repo.startedAt()
            if (s != null && start != null) maxOf(s, start) else s
        }
        return try {
            MailSync.run(since, notify = mode == MODE_PERIODIC)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: MailException) {
            // El error ya quedó guardado y se ve en Ajustes. El periódico lo vuelve a intentar solo.
            Result.success()
        } catch (e: Exception) {
            Result.success()
        }
    }

    companion object {
        private const val PERIODIC = "mail-check"
        private const val ONE = "mail-now"
        private const val KEY_MODE = "mode"
        private const val KEY_DAYS = "days"
        private const val MODE_PERIODIC = "periodic"
        private const val MODE_NOW = "now"
        private const val MODE_RECENT = "recent"
        private const val MODE_HISTORY = "history"
        private const val MODE_SINCE = "since"
        private const val KEY_SINCE = "since"

        private val NET = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedulePeriodic(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<MailWorker>(15, TimeUnit.MINUTES)
                .setConstraints(NET)
                .setInputData(Data.Builder().putString(KEY_MODE, MODE_PERIODIC).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, req)
        }

        fun cancelAll(ctx: Context) {
            val wm = WorkManager.getInstance(ctx)
            wm.cancelUniqueWork(PERIODIC)
            wm.cancelUniqueWork(ONE)
        }

        private fun enqueueOne(ctx: Context, data: Data) {
            Graph.mailState.setRunning(true)
            val req = OneTimeWorkRequestBuilder<MailWorker>().setInputData(data).build()
            WorkManager.getInstance(ctx).enqueueUniqueWork(ONE, ExistingWorkPolicy.REPLACE, req)
        }

        /** "Revisar ahora": desde la última revisión menos 2 días, sin avisos. */
        fun checkNow(ctx: Context) = enqueueOne(ctx, Data.Builder().putString(KEY_MODE, MODE_NOW).build())

        /** Tras conectar: últimos [days] días, sin avisos. */
        fun checkRecent(ctx: Context, days: Int = 3) =
            enqueueOne(ctx, Data.Builder().putString(KEY_MODE, MODE_RECENT).putInt(KEY_DAYS, days).build())

        /** "Revisar el año": desde una fecha exacta, búsqueda amplia, sin avisos. */
        fun fetchSince(ctx: Context, sinceMs: Long) =
            enqueueOne(ctx, Data.Builder().putString(KEY_MODE, MODE_SINCE).putLong(KEY_SINCE, sinceMs).build())

        /** "Traer correos anteriores": [days] días (0 = todo), sin avisos. */
        fun fetchHistory(ctx: Context, days: Int) =
            enqueueOne(ctx, Data.Builder().putString(KEY_MODE, MODE_HISTORY).putInt(KEY_DAYS, days).build())
    }
}
