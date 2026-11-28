package com.arley.finanzas

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.arley.finanzas.capture.Categorizer
import com.arley.finanzas.capture.Predictor
import com.arley.finanzas.data.AppDatabase
import com.arley.finanzas.data.Prefs
import com.arley.finanzas.data.Repository
import com.arley.finanzas.sync.ApiProvider
import com.arley.finanzas.sync.SyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** Contenedor manual de dependencias. */
object Graph {
    lateinit var app: Application
        internal set

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = true
        coerceInputValues = true
    }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val prefs: Prefs by lazy { Prefs(app) }
    val db: AppDatabase by lazy { AppDatabase.build(app) }
    val rules: com.arley.finanzas.data.RulesStore by lazy { com.arley.finanzas.data.RulesStore(app) }
    val mailCreds: com.arley.finanzas.mail.MailCredentials by lazy { com.arley.finanzas.mail.MailCredentials(app) }
    val mailState: com.arley.finanzas.mail.MailState by lazy { com.arley.finanzas.mail.MailState(app, mailCreds) }
    val repo: Repository by lazy { Repository(app, db, prefs, Categorizer(db.rules()), predictor, rules) }
    val api: ApiProvider by lazy { ApiProvider(prefs) }
    val predictor: Predictor by lazy { Predictor(db.transactions()) }
}

class App : Application() {
    companion object {
        const val CH_TX = "movimientos"
        const val CH_TX_QUIET = "movimientos_discretos"
    }

    override fun onCreate() {
        super.onCreate()
        Graph.app = this
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_TX, "Movimientos detectados", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Aviso emergente para registrar u omitir cada movimiento de tus bancos"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_TX_QUIET, "Movimientos (discreto)", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Aviso solo en la barra, sin aparecer encima de la pantalla"
            }
        )
        com.arley.finanzas.sync.ReminderWorker.schedule(this)
        Graph.scope.launch {
            Graph.repo.seedIfNeeded()
            // Tras cada actualización el lector puede reconocer mensajes que antes no entendía.
            val p = Graph.prefs
            if (p.get(Prefs.K.LAST_VERSION) != BuildConfig.VERSION_CODE.toLong()) {
                // v12: la sección de saldos se agrega UNA vez al inicio para quien ya tenía el Inicio guardado.
                if ((p.get(Prefs.K.LAST_VERSION) ?: 0L) < 12L) {
                    val u = p.ui()
                    if (com.arley.finanzas.data.HomeSections.BALANCES !in u.homeSections)
                        p.setUi(u.copy(homeSections = listOf(com.arley.finanzas.data.HomeSections.BALANCES) + u.homeSections))
                }
                // v21: la pestaña Frecuentes se agrega UNA vez después de Inicio para quien ya tenía el menú guardado.
                if ((p.get(Prefs.K.LAST_VERSION) ?: 0L) < 21L) {
                    val u = p.ui()
                    val t = com.arley.finanzas.data.Tabs
                    if (t.HABITS !in u.tabs) {
                        val i = u.tabs.indexOf(t.HOME)
                        p.setUi(u.copy(tabs = u.tabs.toMutableList().apply { add(if (i >= 0) i + 1 else 0, t.HABITS) }))
                    }
                }
                Graph.repo.reanalyzeIgnored(30)
                p.set(Prefs.K.LAST_VERSION, BuildConfig.VERSION_CODE.toLong())
            }
        }
        SyncWorker.schedulePeriodic(this)
        if (Graph.mailCreds.has() && Graph.mailState.auto) com.arley.finanzas.sync.MailWorker.schedulePeriodic(this)
    }
}
