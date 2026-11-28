package com.arley.finanzas.mail

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest

/** Estado visible del correo (Ajustes). */
data class MailStatus(
    val connected: Boolean = false,
    val email: String = "",
    val auto: Boolean = true,
    val running: Boolean = false,
    /** Hora de la última revisión terminada bien (0 = nunca). */
    val lastCheck: Long = 0,
    /** Cuántos movimientos (nuevos + ya existentes) se encontraron en la última revisión. */
    val lastFound: Int = 0,
    /** Texto del último resultado, p. ej. "3 movimientos nuevos · 1 ya estaban". */
    val lastResult: String? = null,
    val error: String? = null,
    val authFailed: Boolean = false
)

/**
 * Estado no secreto del lector de correo (SharedPreferences `mail_state`): interruptor, última revisión,
 * resultado y los Message-ID ya procesados (tope [MAX_IDS], los más viejos se descartan).
 */
class MailState(ctx: Context, private val creds: MailCredentials) {
    private val sp: SharedPreferences = ctx.applicationContext.getSharedPreferences("mail_state", Context.MODE_PRIVATE)
    private val lock = Any()
    private val ids = LinkedHashSet<String>()

    private val _status = MutableStateFlow(MailStatus())
    val status: StateFlow<MailStatus> = _status.asStateFlow()

    init {
        sp.getString(K_IDS, null)?.split('\n')?.filter { it.isNotEmpty() }?.let { ids.addAll(it) }
        refresh()
    }

    fun refresh() {
        _status.value = MailStatus(
            connected = creds.has(),
            email = creds.email() ?: "",
            auto = sp.getBoolean(K_AUTO, true),
            running = _status.value.running,
            lastCheck = sp.getLong(K_LAST, 0),
            lastFound = sp.getInt(K_FOUND, 0),
            lastResult = sp.getString(K_RESULT, null),
            error = sp.getString(K_ERROR, null),
            authFailed = sp.getBoolean(K_AUTH_FAILED, false)
        )
    }

    var auto: Boolean
        get() = sp.getBoolean(K_AUTO, true)
        set(v) { sp.edit().putBoolean(K_AUTO, v).apply(); refresh() }

    val lastCheck: Long get() = sp.getLong(K_LAST, 0)

    fun setRunning(v: Boolean) { _status.value = _status.value.copy(running = v) }

    fun success(found: Int, result: String) {
        sp.edit().putLong(K_LAST, System.currentTimeMillis()).putInt(K_FOUND, found).putString(K_RESULT, result)
            .remove(K_ERROR).putBoolean(K_AUTH_FAILED, false).apply()
        refresh()
    }

    fun failure(message: String, authFailed: Boolean) {
        sp.edit().putString(K_ERROR, message).putBoolean(K_AUTH_FAILED, authFailed).apply()
        refresh()
    }

    /** Borra todo lo del correo (al desconectar). */
    fun reset() {
        synchronized(lock) { ids.clear() }
        sp.edit().clear().apply()
        _status.value = MailStatus()
        refresh()
    }

    // ---- Message-ID ya procesados (se guarda un resumen corto de cada uno) ----

    private fun key(id: String): String {
        val d = MessageDigest.getInstance("SHA-1").digest(id.toByteArray(Charsets.UTF_8))
        return d.take(8).joinToString("") { "%02x".format(it) }
    }

    fun isProcessed(id: String): Boolean = synchronized(lock) { ids.contains(key(id)) }

    fun markProcessed(id: String) = synchronized(lock) {
        val k = key(id)
        ids.remove(k)
        ids.add(k)
        while (ids.size > MAX_IDS) ids.remove(ids.first())
    }

    fun saveIds() {
        val joined = synchronized(lock) { ids.joinToString("\n") }
        sp.edit().putString(K_IDS, joined).apply()
    }

    companion object {
        const val MAX_IDS = 3000
        private const val K_AUTO = "auto"
        private const val K_LAST = "last_check"
        private const val K_FOUND = "last_found"
        private const val K_RESULT = "last_result"
        private const val K_ERROR = "error"
        private const val K_AUTH_FAILED = "auth_failed"
        private const val K_IDS = "ids"
    }
}
