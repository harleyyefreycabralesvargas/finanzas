package com.arley.finanzas.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.arley.finanzas.Graph
import com.arley.finanzas.capture.TxNotifier
import com.arley.finanzas.util.Fmt
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Corre cada hora; si el usuario activó el recordatorio y es su hora elegida, avisa de los pendientes.
 * (Una tarea horaria es más confiable en Xiaomi que una alarma exacta.)
 */
class ReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    companion object {
        private const val NAME = "pending-reminder"

        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.HOURS).build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }

    override suspend fun doWork(): Result {
        val a = Graph.prefs.alerts()
        if (!a.dailyReminder) return Result.success()
        val c = Calendar.getInstance(Fmt.TZ)
        if (c.get(Calendar.HOUR_OF_DAY) != a.reminderHour) return Result.success()
        val n = Graph.db.transactions().pending().size
        if (n > 0) TxNotifier.showReminder(applicationContext, n)
        return Result.success()
    }
}
