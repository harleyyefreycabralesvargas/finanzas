package com.arley.finanzas.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.arley.finanzas.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "finanzas")

data class Settings(
    val serverUrl: String,
    val loggedIn: Boolean,
    val lastSync: Long,
    val syncError: String?,
    val ownerName: String,
    val autoConfirm: Boolean,
    val onboardingDone: Boolean
)

class Prefs(ctx: Context) {
    private val ds = ctx.applicationContext.dataStore

    object K {
        val SERVER_URL = stringPreferencesKey("server_url")
        val TOKEN_ENC = stringPreferencesKey("token_enc")
        val LAST_REV = longPreferencesKey("last_rev")
        val LAST_SYNC = longPreferencesKey("last_sync")
        val SYNC_ERROR = stringPreferencesKey("sync_error")
        val OWNER_NAME = stringPreferencesKey("owner_name")
        val AUTO_CONFIRM = booleanPreferencesKey("auto_confirm")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val SEEDED = booleanPreferencesKey("seeded")
        val LAST_VERSION = longPreferencesKey("last_version")
        val ALERTS_JSON = stringPreferencesKey("alerts_json")
        val UI_JSON = stringPreferencesKey("ui_json")
        /** Saldo de partida por banco (mapa banco -> BalanceAnchor, JSON). */
        val BALANCES_JSON = stringPreferencesKey("balances_json")
        /** Cuándo se usó "Empezar de cero": lo automático (correo) no trae nada anterior. */
        val RESET_AT = longPreferencesKey("reset_at")
    }

    // ---------------- Personalización ----------------

    private fun decodeAlerts(p: Preferences): AlertSettings =
        p[K.ALERTS_JSON]?.let { runCatching { com.arley.finanzas.Graph.json.decodeFromString(AlertSettings.serializer(), it) }.getOrNull() }
            // Migración: el antiguo interruptor "registrar automáticamente lo conocido".
            ?: AlertSettings(mode = if (p[K.AUTO_CONFIRM] == true) AlertMode.AUTO_KNOWN else AlertMode.ASK)

    private fun decodeUi(p: Preferences): UiSettings =
        p[K.UI_JSON]?.let { runCatching { com.arley.finanzas.Graph.json.decodeFromString(UiSettings.serializer(), it) }.getOrNull() }
            ?: UiSettings()

    val alerts: Flow<AlertSettings> get() = ds.data.map { decodeAlerts(it) }.distinctUntilChanged()
    val ui: Flow<UiSettings> get() = ds.data.map { decodeUi(it) }.distinctUntilChanged()

    suspend fun alerts(): AlertSettings = decodeAlerts(ds.data.first())
    suspend fun ui(): UiSettings = decodeUi(ds.data.first())

    suspend fun setAlerts(a: AlertSettings) =
        set(K.ALERTS_JSON, com.arley.finanzas.Graph.json.encodeToString(AlertSettings.serializer(), a))

    suspend fun setUi(u: UiSettings) =
        set(K.UI_JSON, com.arley.finanzas.Graph.json.encodeToString(UiSettings.serializer(), u))

    // ---------------- Saldos (punto de partida por banco) ----------------

    private val balancesSerializer = kotlinx.serialization.builtins.MapSerializer(
        kotlinx.serialization.serializer<String>(), BalanceAnchor.serializer()
    )

    private fun decodeBalances(p: Preferences): Map<String, BalanceAnchor> =
        p[K.BALANCES_JSON]?.let { runCatching { com.arley.finanzas.Graph.json.decodeFromString(balancesSerializer, it) }.getOrNull() }
            ?: emptyMap()

    val balances: Flow<Map<String, BalanceAnchor>> get() = ds.data.map { decodeBalances(it) }.distinctUntilChanged()

    suspend fun balances(): Map<String, BalanceAnchor> = decodeBalances(ds.data.first())

    suspend fun replaceBalances(m: Map<String, BalanceAnchor>) {
        if (m.isEmpty()) remove(K.BALANCES_JSON)
        else set(K.BALANCES_JSON, com.arley.finanzas.Graph.json.encodeToString(balancesSerializer, m))
    }

    suspend fun setBalance(bank: String, amount: Long) =
        replaceBalances(balances() + (bank to BalanceAnchor(amount, System.currentTimeMillis())))

    suspend fun removeBalance(bank: String) = replaceBalances(balances() - bank)

    @Volatile private var tokenCache: String? = null
    @Volatile private var tokenLoaded = false

    val settings: Flow<Settings>
        get() = ds.data.map { p ->
            Settings(
                serverUrl = p[K.SERVER_URL]?.takeIf { it.isNotBlank() } ?: BuildConfig.SERVER_URL,
                loggedIn = p[K.TOKEN_ENC] != null,
                lastSync = p[K.LAST_SYNC] ?: 0L,
                syncError = p[K.SYNC_ERROR],
                ownerName = p[K.OWNER_NAME] ?: "",
                autoConfirm = p[K.AUTO_CONFIRM] ?: false,
                onboardingDone = p[K.ONBOARDING_DONE] ?: false
            )
        }.distinctUntilChanged()

    suspend fun <T> get(key: Preferences.Key<T>): T? = ds.data.first()[key]

    suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        ds.edit { it[key] = value }
    }

    suspend fun remove(vararg keys: Preferences.Key<*>) {
        ds.edit { p -> keys.forEach { p.remove(it) } }
    }

    suspend fun serverUrl(): String = get(K.SERVER_URL)?.takeIf { it.isNotBlank() } ?: BuildConfig.SERVER_URL

    suspend fun token(): String? {
        if (tokenLoaded) return tokenCache
        val t = get(K.TOKEN_ENC)?.let { TokenCrypto.decrypt(it) }
        tokenCache = t
        tokenLoaded = true
        return t
    }

    suspend fun saveLogin(serverUrl: String, token: String) {
        val enc = TokenCrypto.encrypt(token)
        ds.edit {
            it[K.SERVER_URL] = serverUrl
            it[K.TOKEN_ENC] = enc
            it[K.LAST_REV] = 0L
            it.remove(K.SYNC_ERROR)
        }
        tokenCache = token
        tokenLoaded = true
    }

    suspend fun logout(reason: String?) {
        ds.edit {
            it.remove(K.TOKEN_ENC)
            if (reason != null) it[K.SYNC_ERROR] = reason else it.remove(K.SYNC_ERROR)
        }
        tokenCache = null
        tokenLoaded = true
    }

    suspend fun ownerName(): String = get(K.OWNER_NAME) ?: ""
    suspend fun autoConfirm(): Boolean = get(K.AUTO_CONFIRM) ?: false
}
