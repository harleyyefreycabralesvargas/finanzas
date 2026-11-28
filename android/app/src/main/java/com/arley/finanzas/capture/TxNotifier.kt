package com.arley.finanzas.capture

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.arley.finanzas.App
import com.arley.finanzas.Graph
import com.arley.finanzas.R
import com.arley.finanzas.data.AlertSettings
import com.arley.finanzas.data.Banks
import com.arley.finanzas.data.TxEntity
import com.arley.finanzas.data.TxType
import com.arley.finanzas.ui.QuickPickActivity
import com.arley.finanzas.util.Fmt
import kotlinx.coroutines.launch

/** Notificación "¿Registrar este movimiento?" con botones Registrar / Elegir / Omitir. */
object TxNotifier {
    private const val ACTION_CONFIRM = "com.arley.finanzas.CONFIRM"
    private const val ACTION_SKIP = "com.arley.finanzas.SKIP"
    const val EXTRA_TX = "tx"
    private const val EXTRA_CAT = "cat"
    private const val EXTRA_CONCEPT = "concept"

    private fun nid(txId: String) = txId.hashCode()

    suspend fun show(ctx: Context, tx: TxEntity) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val cat = tx.categoryId?.let { Graph.db.categories().get(it) }
        val concept = tx.conceptId?.let { Graph.db.concepts().get(it) }

        val kind = when (tx.type) {
            TxType.INCOME -> "💵 Ingreso"
            TxType.TRANSFER -> "🔄 Entre tus cuentas"
            else -> "💸 Gasto"
        }
        val what = tx.note?.trim()?.takeIf { it.isNotEmpty() } ?: concept?.name ?: tx.merchant
        val noAmount = tx.amount == 0L
        val possible = Possible.parse(tx.raw)
        val title = if (possible != null) (if (tx.type == TxType.INCOME) "¿Esto fue un ingreso?" else "¿Esto fue un gasto?")
        else if (noAmount) "$kind en ${Banks.name(tx.bank)} · falta el valor" else "$kind ${Fmt.moneyRaw(tx.amount)}" + (what?.let { " · ${it.replaceFirstChar { c -> c.uppercase() }}" } ?: " · ${Banks.name(tx.bank)}")
        val catLabel = cat?.let { c ->
            "${c.icon} ${c.name}" + (concept?.let { " › ${it.name}" } ?: "") + (tx.note?.let { " · \"$it\"" } ?: "")
        }
        val text = if (possible != null) listOfNotNull(
            "🔎 Posible · ${possible.label}" + (if (noAmount) "" else " · ${Fmt.moneyRaw(tx.amount)}"),
            catLabel?.let { "Sugerido: $it" }
        ).joinToString(" — ") else listOfNotNull(
            listOfNotNull(tx.merchant?.takeIf { it != what }, Banks.name(tx.bank)).joinToString(" · "),
            catLabel?.let { "Sugerido: $it" }
        ).joinToString(" — ")
            .ifBlank { "Toca para elegir categoría" }

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pick = PendingIntent.getActivity(
            ctx, nid(tx.id),
            Intent(ctx, QuickPickActivity::class.java)
                .putExtra(EXTRA_TX, tx.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK),
            flags
        )
        val confirm = PendingIntent.getBroadcast(
            ctx, nid(tx.id) + 1,
            Intent(ctx, ActionReceiver::class.java).setAction(ACTION_CONFIRM)
                .putExtra(EXTRA_TX, tx.id).putExtra(EXTRA_CAT, tx.categoryId).putExtra(EXTRA_CONCEPT, tx.conceptId),
            flags
        )
        val skip = PendingIntent.getBroadcast(
            ctx, nid(tx.id) + 2,
            Intent(ctx, ActionReceiver::class.java).setAction(ACTION_SKIP).putExtra(EXTRA_TX, tx.id),
            flags
        )

        val a = Graph.prefs.alerts()
        val balLine = balanceLine(tx)
        val b = base(ctx, a, title, text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text + (balLine?.let { "\n$it" } ?: "") + (tx.raw?.takeIf { a.includeOriginal }?.let { "\n\n$it" } ?: "")))
            .setContentIntent(pick)
            .setAutoCancel(false)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setWhen(tx.occurredAt)
            .setShowWhen(true)
            .setGroup("tx")
        if (a.showConfirmButton && cat != null && !noAmount) b.addAction(0, "✅ ${cat.name.take(18)}", confirm)
        if (a.showPickButton || noAmount) b.addAction(0, if (noAmount) "✏️ Poner valor" else "📂 Elegir", pick)
        if (a.showSkipButton) b.addAction(0, "Omitir", skip)

        NotificationManagerCompat.from(ctx).notify(nid(tx.id), b.build())
    }

    /** "Queda en Bancolombia: $485.000" (lo registrado en ese banco). Solo va en el texto expandido. */
    private suspend fun balanceLine(tx: TxEntity): String? {
        val bal = runCatching { Graph.repo.balanceOf(tx.bank) }.getOrNull() ?: return null
        return "Queda en ${Banks.name(tx.bank)}: ${if (bal < 0) "−" else ""}${Fmt.moneyRaw(kotlin.math.abs(bal))}"
    }

    /** Base común: canal (emergente/discreto), silencio por horario y privacidad en pantalla bloqueada. */
    private fun base(ctx: Context, a: AlertSettings, title: String, text: String, forceQuiet: Boolean = false): NotificationCompat.Builder {
        val popup = a.popup && !forceQuiet
        val b = NotificationCompat.Builder(ctx, if (popup) App.CH_TX else App.CH_TX_QUIET)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF059669.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(if (popup) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
        if (inQuietHours(a)) b.setSilent(true)
        if (a.hideOnLockScreen) {
            b.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            b.setPublicVersion(
                NotificationCompat.Builder(ctx, if (popup) App.CH_TX else App.CH_TX_QUIET)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle("Nuevo movimiento detectado")
                    .setContentText("Desbloquea para verlo")
                    .build()
            )
        } else {
            b.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        }
        return b
    }

    fun inQuietHours(a: AlertSettings, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!a.quietEnabled) return false
        val c = java.util.Calendar.getInstance(Fmt.TZ).apply { timeInMillis = nowMs }
        val m = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)
        return if (a.quietFrom <= a.quietTo) m in a.quietFrom until a.quietTo else m >= a.quietFrom || m < a.quietTo
    }

    /** Aviso informativo cuando un movimiento se registró solo (con opción de cambiarlo). */
    suspend fun showRegistered(ctx: Context, tx: TxEntity) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val a = Graph.prefs.alerts()
        val cat = tx.categoryId?.let { Graph.db.categories().get(it) }
        val what = tx.note?.trim()?.takeIf { it.isNotEmpty() } ?: tx.merchant ?: cat?.name ?: Banks.name(tx.bank)
        val edit = PendingIntent.getActivity(
            ctx, nid(tx.id),
            Intent(ctx, QuickPickActivity::class.java).putExtra(EXTRA_TX, tx.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val regText = (cat?.let { "${it.icon} ${it.name} · " } ?: "") + Banks.name(tx.bank)
        val b = base(ctx, a, "✅ Registrado ${Fmt.moneyRaw(tx.amount)} · $what", regText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(regText + (balanceLine(tx)?.let { "\n$it" } ?: "")))
            .setContentIntent(edit)
            .setAutoCancel(true)
            .addAction(0, "✏️ Cambiar", edit)
            .setGroup("tx")
        NotificationManagerCompat.from(ctx).notify(nid(tx.id), b.build())
    }

    /** Aviso de ejemplo para probar cómo se ve con la configuración actual. */
    suspend fun showTest(ctx: Context) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val a = Graph.prefs.alerts()
        val b = base(ctx, a, "💸 Gasto \$15.000 · Almuerzo (prueba)", "Bancolombia — Sugerido: 🍔 Comida y restaurantes")
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                "Bancolombia — Sugerido: 🍔 Comida y restaurantes" +
                    (if (a.includeOriginal) "\n\nBancolombia: transferiste \$15,000.00 a MARIA PEREZ (mensaje de ejemplo)" else "")
            ))
            .setAutoCancel(true)
        if (a.showConfirmButton) b.addAction(0, "✅ Comida", null)
        if (a.showPickButton) b.addAction(0, "📂 Elegir", null)
        if (a.showSkipButton) b.addAction(0, "Omitir", null)
        NotificationManagerCompat.from(ctx).notify(TEST_ID, b.build())
    }

    /** Recordatorio diario de pendientes. */
    suspend fun showReminder(ctx: Context, count: Int) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val a = Graph.prefs.alerts()
        val open = PendingIntent.getActivity(
            ctx, REMINDER_ID,
            Intent(ctx, com.arley.finanzas.ui.MainActivity::class.java).putExtra("tab", "REVIEW")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val b = base(ctx, a, "🔔 Tienes $count movimiento${if (count == 1) "" else "s"} por revisar", "Tócalo para registrarlos u omitirlos.")
            .setContentIntent(open)
            .setAutoCancel(true)
        NotificationManagerCompat.from(ctx).notify(REMINDER_ID, b.build())
    }

    private const val TEST_ID = 4242
    private const val REMINDER_ID = 4243

    fun cancel(ctx: Context, txId: String) {
        NotificationManagerCompat.from(ctx).cancel(nid(txId))
    }

    class ActionReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val id = intent.getStringExtra(EXTRA_TX) ?: return
            cancel(context, id)
            val pending = goAsync()
            Graph.scope.launch {
                try {
                    when (intent.action) {
                        ACTION_CONFIRM -> Graph.repo.confirm(
                            id, intent.getStringExtra(EXTRA_CAT), intent.getStringExtra(EXTRA_CONCEPT)
                        )
                        ACTION_SKIP -> Graph.repo.skip(id)
                    }
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
