package com.arley.finanzas.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.arley.finanzas.Graph
import com.arley.finanzas.data.TxSource
import kotlinx.coroutines.launch

/** Recibe SMS entrantes y procesa los de bancos. */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (parts.isEmpty()) return
        val sender = parts[0].displayOriginatingAddress ?: parts[0].originatingAddress
        val body = parts.joinToString("") { it.displayMessageBody ?: it.messageBody ?: "" }
        val at = parts[0].timestampMillis.takeIf { it > 0 } ?: System.currentTimeMillis()
        val pending = goAsync()
        Graph.scope.launch {
            try {
                Graph.repo.capture(
                    body, "SMS:$sender", Sources.bankForSender(sender), TxSource.SMS, at,
                    allowNoAmount = Sources.isKnownBankSender(sender),
                    sourceLabel = smsLabel(sender, body)
                )
            } finally {
                pending.finish()
            }
        }
    }
}

/** Nombre para mostrar de un remitente que no es banco: el que se deduce del texto (Movistar, Uber...) o el remitente. */
internal fun smsLabel(sender: String?, body: String): String? =
    if (Sources.bankForSender(sender) != null) null else Possible.labelFromText(body) ?: sender?.trim()?.takeIf { it.isNotEmpty() }

/** Importa SMS bancarios ya recibidos (para arrancar con historial). Quedan en "Por revisar" sin avisos. */
object SmsImporter {
    suspend fun import(ctx: Context, days: Int, sinceMs: Long? = null): Pair<Int, Int> {
        val since = sinceMs ?: (System.currentTimeMillis() - days * 86_400_000L)
        var found = 0
        var created = 0
        ctx.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            "${Telephony.Sms.DATE} >= ?",
            arrayOf(since.toString()),
            "${Telephony.Sms.DATE} ASC"
        )?.use { c ->
            while (c.moveToNext()) {
                val addr = c.getString(0)
                val body = c.getString(1) ?: continue
                val date = c.getLong(2)
                val r = Graph.repo.capture(
                    body, "SMS:$addr", Sources.bankForSender(addr), TxSource.SMS, date,
                    notify = false, useTextDate = false, allowNoAmount = Sources.isKnownBankSender(addr),
                    sourceLabel = smsLabel(addr, body)
                )
                if (r != com.arley.finanzas.data.Repository.CaptureResult.IGNORED) found++
                if (r == com.arley.finanzas.data.Repository.CaptureResult.CREATED) created++
            }
        }
        return found to created
    }
}
