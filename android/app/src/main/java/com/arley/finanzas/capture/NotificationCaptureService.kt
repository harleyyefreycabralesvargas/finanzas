package com.arley.finanzas.capture

import android.Manifest
import android.app.Notification
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.content.ContextCompat
import com.arley.finanzas.Graph
import com.arley.finanzas.data.TxSource
import kotlinx.coroutines.launch

/** Lee las notificaciones de las apps de bancos (y de mensajes, si no hay permiso de SMS). */
class NotificationCaptureService : NotificationListenerService() {

    /** Al (re)conectarse revisa los avisos que ya están en la barra, por si llegaron mientras la app no escuchaba. */
    override fun onListenerConnected() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        active.forEach { onNotificationPosted(it) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return

        val bankApp = Sources.bankForPackage(pkg)
        val smsApp = pkg in Sources.SMS_APPS
        // Apps que no son bancos pasan solo si una regla activa del usuario se fija en ese paquete.
        val ruleApp = bankApp == null && !smsApp && Graph.rules.appliesToSender(CustomRule.ORIGIN_NOTIFICATION, pkg)
        // Lector amplio: cualquier otra app (menos chats, redes, sistema y esta app) puede traer un "posible" movimiento.
        // Si el nivel es "solo bancos" se descarta más abajo (leer el ajuste es asíncrono).
        val broadApp = bankApp == null && !smsApp && !ruleApp && isBroadCandidate(pkg, n)
        if (bankApp == null && !smsApp && !ruleApp && !broadApp) return
        // Con permiso de SMS, SmsReceiver ya los captura (evita trabajo doble; igual hay deduplicación).
        if (smsApp && ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED) return

        val ex = n.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val big = ex.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val lines = ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n").orEmpty()
        val body = listOf(big, lines, text).firstOrNull { it.isNotBlank() } ?: return

        val hint = bankApp ?: Sources.bankForSender(title)
        val full = if (smsApp) body else listOf(title, body).filter { it.isNotBlank() }.joinToString(". ")
        val origin = if (smsApp) "SMS-APP:$title" else "APP:$pkg"
        val source = if (smsApp) TxSource.SMS else TxSource.NOTIFICATION
        val at = sbn.postTime.takeIf { it > 0 } ?: System.currentTimeMillis()

        val label = if (broadApp) appLabel(pkg) else if (smsApp) smsLabel(title, body) else null
        Graph.scope.launch {
            if (broadApp && Graph.repo.levelOf(Graph.prefs.alerts()) == BroadParser.Level.NORMAL) return@launch
            Graph.repo.capture(full, origin, hint, source, at, allowNoAmount = bankApp != null, sourceLabel = label)
        }
    }

    /** ¿Es una app de la que vale la pena mirar avisos de plata? No: chats, redes, correo, sistema ni llamadas/mensajes. */
    private fun isBroadCandidate(pkg: String, n: Notification): Boolean {
        if (pkg in BroadParser.SKIP_APPS) return false
        when (n.category) {
            Notification.CATEGORY_MESSAGE, Notification.CATEGORY_CALL, Notification.CATEGORY_TRANSPORT,
            Notification.CATEGORY_PROGRESS, Notification.CATEGORY_NAVIGATION, Notification.CATEGORY_ALARM,
            Notification.CATEGORY_EMAIL, Notification.CATEGORY_SOCIAL, Notification.CATEGORY_SERVICE,
            Notification.CATEGORY_SYSTEM, Notification.CATEGORY_STATUS -> return false
        }
        val system = runCatching { packageManager.getApplicationInfo(pkg, 0).flags and ApplicationInfo.FLAG_SYSTEM != 0 }.getOrDefault(false)
        return !system
    }

    private fun appLabel(pkg: String): String =
        runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }
            .getOrDefault(pkg).take(60)
}
