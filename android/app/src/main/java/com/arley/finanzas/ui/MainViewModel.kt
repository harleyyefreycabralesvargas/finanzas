package com.arley.finanzas.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arley.finanzas.Graph
import com.arley.finanzas.capture.BroadParser
import com.arley.finanzas.capture.Habits
import com.arley.finanzas.capture.SmsImporter
import com.arley.finanzas.data.Banks
import com.arley.finanzas.data.CategoryEntity
import com.arley.finanzas.data.ConceptEntity
import com.arley.finanzas.data.Prefs
import com.arley.finanzas.data.TxEntity
import com.arley.finanzas.data.TxStatus
import com.arley.finanzas.data.TxType
import com.arley.finanzas.sync.ApiError
import com.arley.finanzas.sync.ApiProvider
import com.arley.finanzas.sync.LoginRequest
import com.arley.finanzas.sync.SyncWorker
import com.arley.finanzas.util.Fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class MainViewModel : ViewModel() {
    private val db = Graph.db
    private val repo = Graph.repo
    private val prefs = Graph.prefs

    private fun <T> kotlinx.coroutines.flow.Flow<T>.state(init: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), init)

    private val _month = MutableStateFlow(Fmt.Month.current())
    val month: StateFlow<Fmt.Month> = _month.asStateFlow()
    fun setMonth(m: Fmt.Month) { _month.value = m }

    /** Si la app quedó abierta y cambió el mes, pasa al mes nuevo (solo si estabas viendo el mes en curso). */
    private var lastCurrent = Fmt.Month.current()
    fun onResumeCheckMonth() {
        val now = Fmt.Month.current()
        if (now != lastCurrent) {
            if (_month.value == lastCurrent) _month.value = now
            lastCurrent = now
        }
    }

    val categories = db.categories().observeAll().state(emptyList())
    val concepts = db.concepts().observeAll().state(emptyList())
    val pending = db.transactions().observePending().state(emptyList())
    val settings = prefs.settings.state(null)
    val dirtyCount = db.transactions().observeDirtyCount().state(0)
    val captureLog = db.captureLog().observeRecent().state(emptyList())
    val alerts = prefs.alerts.state(com.arley.finanzas.data.AlertSettings())
    /** null hasta que DataStore responda: así la pestaña inicial y el modo privado salen bien desde el primer frame. */
    val ui: StateFlow<com.arley.finanzas.data.UiSettings?> = prefs.ui.state(null)
    val notes = db.transactions().observeNotes().state(emptyList())
    val merchants = db.transactions().observeMerchants().state(emptyList())
    /** Bancos del mes que se está viendo: lo del mes anterior + lo que entró − lo que salió. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val balances: StateFlow<List<com.arley.finanzas.data.BankBalance>> =
        _month.flatMapLatest { m ->
            db.transactions().observeRange(0L, m.end()).map { txs ->
                com.arley.finanzas.data.Balances.monthly(txs, m.start(), m.end())
                    .sortedBy { b -> com.arley.finanzas.data.Banks.ALL.indexOfFirst { it.code == b.bank }.let { i -> if (i < 0) 99 else i } }
            }
        }.state(emptyList())

    suspend fun predict(tx: TxEntity) = Graph.predictor.predict(tx)

    @OptIn(ExperimentalCoroutinesApi::class)
    val monthTx: StateFlow<List<TxEntity>> =
        _month.flatMapLatest { m -> db.transactions().observeRange(m.start(), m.end()) }.state(emptyList())

    /**
     * Lo que pasa de los meses anteriores al mes que se está viendo: ingresos − gastos registrados antes de él
     * (= inicio del mes anterior + su neto). Las transferencias entre cuentas propias no cambian el total.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val carriedIn: StateFlow<Long> =
        _month.flatMapLatest { m -> db.transactions().observeRange(0L, m.start()) }
            .map { l ->
                l.filter { it.status == com.arley.finanzas.data.TxStatus.CONFIRMED }.sumOf {
                    when (it.type) {
                        com.arley.finanzas.data.TxType.INCOME -> it.amount
                        com.arley.finanzas.data.TxType.EXPENSE -> -it.amount
                        else -> 0L
                    }
                }
            }.state(0L)

    // Mensajes cortos para Snackbar
    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()
    fun toastShown() { _toast.value = null }
    private fun toast(s: String) { _toast.value = s }

    // ---------------- Movimientos ----------------

    fun save(tx: TxEntity) = viewModelScope.launch { repo.save(tx) }
    fun delete(id: String) = viewModelScope.launch { repo.delete(id); toast("Movimiento eliminado") }
    fun skip(id: String) = viewModelScope.launch { repo.skip(id) }
    fun confirm(tx: TxEntity) = viewModelScope.launch { repo.confirm(tx.id, tx.categoryId, tx.conceptId) }
    fun confirmAll() = viewModelScope.launch {
        val n = repo.confirmAllPending()
        toast(if (n == 1) "1 movimiento registrado" else "$n movimientos registrados")
    }
    fun newManual(): TxEntity = repo.newManual()

    /** "Omitir siempre este tipo": omite el posible y crea la regla IGNORAR. */
    fun skipAlways(id: String) = Graph.scope.launch {
        val label = repo.skipAlways(id)
        toast(if (label != null) "Ya no te mostraré avisos así de $label. Puedes cambiarlo en Reglas de lectura." else "Movimiento omitido")
    }

    /** Omite en bloque los pendientes anteriores al mes actual. */
    fun skipPendingBeforeThisMonth() = viewModelScope.launch {
        val n = repo.skipPendingBefore(Fmt.Month.current().start())
        toast(if (n == 1) "1 movimiento omitido" else "$n movimientos omitidos")
    }

    // ---------------- Frecuentes ----------------

    private val habitsTick = MutableStateFlow(System.currentTimeMillis())
    /** Vuelve a calcular los frecuentes (al abrir la pestaña y cada minuto mientras está visible). */
    fun tickHabits() { habitsTick.value = System.currentTimeMillis() }

    @OptIn(ExperimentalCoroutinesApi::class)
    val habits: StateFlow<List<Habits.Habit>> = habitsTick.flatMapLatest { now ->
        db.transactions().observeRange(now - 61 * 86_400_000L, now + 86_400_000L).map { Habits.suggest(it, now) }
    }.state(emptyList())

    /** Mensaje con "Deshacer": (texto, id del movimiento registrado). */
    private val _undo = MutableStateFlow<Pair<String, String>?>(null)
    val undo: StateFlow<Pair<String, String>?> = _undo.asStateFlow()
    fun undoShown() { _undo.value = null }
    fun undoRegister(id: String) = viewModelScope.launch { repo.delete(id) }

    /** Registra el hábito con un toque: movimiento CONFIRMED con los datos habituales y la hora actual. */
    fun registerHabit(h: Habits.Habit, name: String) = viewModelScope.launch {
        val now = System.currentTimeMillis()
        val tx = TxEntity(
            id = UUID.randomUUID().toString(), amount = h.amount, type = h.type, bank = h.bank,
            categoryId = h.categoryId, conceptId = h.conceptId, merchant = h.merchant, note = h.note,
            occurredAt = now, status = TxStatus.CONFIRMED, source = com.arley.finanzas.data.TxSource.MANUAL,
            updatedAt = now, dirty = true
        )
        repo.save(tx)
        habitsTick.value = now
        _undo.value = "Registrado: $name ${Fmt.moneyRaw(h.amount)}" to tx.id
    }

    /** Movimiento prellenado con el hábito, para abrirlo en el editor normal (Editar). */
    fun habitDraft(h: Habits.Habit): TxEntity {
        val now = System.currentTimeMillis()
        return TxEntity(
            id = UUID.randomUUID().toString(), amount = h.amount, type = h.type, bank = h.bank,
            categoryId = h.categoryId, conceptId = h.conceptId, merchant = h.merchant, note = h.note,
            occurredAt = now, status = TxStatus.CONFIRMED, source = com.arley.finanzas.data.TxSource.MANUAL, updatedAt = now
        )
    }

    // ---------------- Categorías / conceptos ----------------

    fun saveCategory(c: CategoryEntity) = viewModelScope.launch { repo.saveCategory(c) }
    fun deleteCategory(id: String) = viewModelScope.launch { repo.deleteCategory(id) }
    suspend fun addConcept(categoryId: String, name: String): ConceptEntity = repo.saveConcept(categoryId, name)
    fun renameConcept(c: ConceptEntity, name: String) = viewModelScope.launch { repo.saveConcept(c.categoryId, name, c.id) }
    fun deleteConcept(id: String) = viewModelScope.launch { repo.deleteConcept(id) }
    /** Guarda la categoría tal como se configuró en el diálogo (nombre, ícono, color y presupuesto). */
    suspend fun addCategory(c: CategoryEntity): CategoryEntity {
        val full = c.copy(id = c.id.ifBlank { UUID.randomUUID().toString() }, name = c.name.trim())
        repo.saveCategory(full)
        return full
    }

    // ---------------- Ajustes ----------------

    fun setOwnerName(n: String) = viewModelScope.launch { prefs.set(Prefs.K.OWNER_NAME, n.trim()) }
    fun setAutoConfirm(v: Boolean) = viewModelScope.launch { prefs.set(Prefs.K.AUTO_CONFIRM, v) }
    fun setOnboardingDone() = viewModelScope.launch { prefs.set(Prefs.K.ONBOARDING_DONE, true) }

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun login(url: String, password: String) = viewModelScope.launch {
        _busy.value = true
        try {
            val base = ApiProvider.normalizeUrl(url)
            val r = Graph.api.call(base) { it.login(LoginRequest(password, "${Build.MANUFACTURER} ${Build.MODEL}")) }
            prefs.saveLogin(base, r.token)
            // Subir todo lo local la primera vez.
            markAllDirty()
            SyncWorker.runSync()
            toast("Conectado a la nube ✔")
        } catch (e: ApiError) {
            toast(e.message)
        } catch (e: Exception) {
            toast(e.message ?: "Error al conectar")
        } finally {
            _busy.value = false
        }
    }

    private suspend fun markAllDirty() = withContext(Dispatchers.IO) {
        db.openHelper.writableDatabase.apply {
            execSQL("UPDATE transactions SET dirty = 1")
            execSQL("UPDATE categories SET dirty = 1 WHERE updatedAt > 0")
            execSQL("UPDATE concepts SET dirty = 1")
        }
    }

    fun logout() = viewModelScope.launch { prefs.logout(null); toast("Desconectado de la nube") }

    fun syncNow() = viewModelScope.launch {
        _busy.value = true
        try {
            SyncWorker.runSync()
            toast("Sincronizado ✔")
        } catch (e: ApiError) {
            prefs.set(Prefs.K.SYNC_ERROR, e.message)
            if (e.isAuthFailure) prefs.logout(e.message)
            toast(e.message)
        } catch (e: Exception) {
            toast(e.message ?: "Error de sincronización")
        } finally {
            _busy.value = false
        }
    }

    // ---------------- Correo de bancos (Gmail) ----------------

    val mail: StateFlow<com.arley.finanzas.mail.MailStatus> get() = Graph.mailState.status
    private val _mailError = MutableStateFlow<String?>(null)
    val mailError: StateFlow<String?> = _mailError.asStateFlow()
    private val _mailBusy = MutableStateFlow(false)
    val mailBusy: StateFlow<Boolean> = _mailBusy.asStateFlow()

    fun connectMail(ctx: Context, email: String, password: String) = viewModelScope.launch {
        _mailBusy.value = true
        _mailError.value = null
        try {
            val e = email.trim()
            if (!e.contains('@')) { _mailError.value = "Escribe tu correo completo (ej. nombre@gmail.com)."; return@launch }
            val err = com.arley.finanzas.mail.MailReader.testLogin(e, password)
            if (err != null) { _mailError.value = err; return@launch }
            withContext(Dispatchers.IO) {
                Graph.mailState.reset()
                Graph.mailCreds.save(e, password)
                Graph.mailState.auto = true
            }
            Graph.mailState.refresh()
            com.arley.finanzas.sync.MailWorker.schedulePeriodic(ctx.applicationContext)
            com.arley.finanzas.sync.MailWorker.checkRecent(ctx.applicationContext, 3)
            toast("Correo conectado. Revisando los últimos 3 días…")
        } finally {
            _mailBusy.value = false
        }
    }

    fun disconnectMail(ctx: Context) = viewModelScope.launch {
        com.arley.finanzas.sync.MailWorker.cancelAll(ctx.applicationContext)
        withContext(Dispatchers.IO) {
            Graph.mailCreds.clear()
            Graph.mailState.reset()
        }
        _mailError.value = null
        toast("Correo desconectado")
    }

    fun setMailAuto(ctx: Context, v: Boolean) {
        Graph.mailState.auto = v
        if (v) com.arley.finanzas.sync.MailWorker.schedulePeriodic(ctx.applicationContext)
        else com.arley.finanzas.sync.MailWorker.cancelAll(ctx.applicationContext)
    }

    fun mailCheckNow(ctx: Context) = com.arley.finanzas.sync.MailWorker.checkNow(ctx.applicationContext)
    fun mailHistory(ctx: Context, days: Int) = com.arley.finanzas.sync.MailWorker.fetchHistory(ctx.applicationContext, days)

    // ---------------- Reglas de lectura ----------------

    val rules: StateFlow<List<com.arley.finanzas.capture.CustomRule>> get() = Graph.rules.rules

    fun saveRule(r: com.arley.finanzas.capture.CustomRule) = Graph.rules.upsert(r)
    fun deleteRule(id: String) = Graph.rules.delete(id)
    fun setRuleEnabled(id: String, v: Boolean) = Graph.rules.setEnabled(id, v)

    fun exportRules(ctx: Context, uri: android.net.Uri) = viewModelScope.launch {
        try {
            withContext(Dispatchers.IO) {
                ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(Graph.rules.exportJson().toByteArray(Charsets.UTF_8)) }
            }
            toast("Reglas exportadas")
        } catch (e: Exception) {
            toast("No se pudo guardar el archivo: ${e.message ?: "error"}")
        }
    }

    fun importRules(ctx: Context, uri: android.net.Uri) = viewModelScope.launch {
        try {
            val text = withContext(Dispatchers.IO) {
                ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            }
            val file = com.arley.finanzas.capture.CustomRules.decode(text)
            val valid = file.rules.filter { com.arley.finanzas.capture.CustomRules.validate(it) == null }
            val bad = file.rules.size - valid.size
            Graph.rules.merge(valid)
            toast("Reglas importadas: ${valid.size}" + if (bad > 0) " ($bad con errores se omitieron)" else "")
        } catch (e: Exception) {
            toast("El archivo no es un archivo de reglas válido (${e.message?.lineSequence()?.firstOrNull()?.take(80) ?: "JSON inválido"})")
        }
    }

    // ---------------- Personalización ----------------

    fun setAlerts(a: com.arley.finanzas.data.AlertSettings) = viewModelScope.launch { prefs.setAlerts(a) }
    fun setUi(u: com.arley.finanzas.data.UiSettings) = viewModelScope.launch { prefs.setUi(u) }
    fun testAlert() = viewModelScope.launch { com.arley.finanzas.capture.TxNotifier.showTest(Graph.app) }

    /** Ajustes del sistema del canal de avisos (sonido, vibración, LED). */
    fun openSoundSettings(ctx: Context, popup: Boolean) {
        val ch = if (popup) com.arley.finanzas.App.CH_TX else com.arley.finanzas.App.CH_TX_QUIET
        val i = Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, ch)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(i) }
    }

    // ---------------- Empezar de cero / respaldo ----------------

    fun resetAll(keepLearned: Boolean) = viewModelScope.launch {
        val n = withContext(Dispatchers.IO) { repo.resetAll(keepLearned) }
        toast("Listo: $n movimientos borrados. Empiezas de cero ✨")
    }

    fun exportBackup(ctx: Context) = viewModelScope.launch {
        _busy.value = true
        try {
            val json = withContext(Dispatchers.IO) { com.arley.finanzas.data.Backup.export() }
            val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            val dir = File(ctx.cacheDir, "export").apply { mkdirs() }
            val f = File(dir, "mis-finanzas-respaldo-$day.json")
            withContext(Dispatchers.IO) { f.writeText(json) }
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
            val send = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ctx.startActivity(Intent.createChooser(send, "Guardar respaldo").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } finally {
            _busy.value = false
        }
    }

    fun importBackup(ctx: Context, uri: android.net.Uri, withSettings: Boolean) = viewModelScope.launch {
        _busy.value = true
        try {
            val json = withContext(Dispatchers.IO) {
                ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            }
            val r = withContext(Dispatchers.IO) { com.arley.finanzas.data.Backup.import(json, withSettings) }
            toast("Respaldo cargado: ${r.transactions} movimientos, ${r.categories} categorías, ${r.concepts} conceptos")
        } catch (e: Exception) {
            toast("No se pudo leer el respaldo: ${e.message ?: "archivo inválido"}")
        } finally {
            _busy.value = false
        }
    }

    fun reanalyze() = viewModelScope.launch {
        _busy.value = true
        val n = withContext(Dispatchers.IO) { repo.reanalyzeIgnored(90) }
        toast(if (n > 0) "$n movimientos recuperados → mira \"Revisar\"" else "No hubo nada nuevo que recuperar")
        _busy.value = false
    }

    /** "Revisar el año": SMS y correo desde el 1 de enero, nivel actual, sin avisos. */
    fun reviewYear(ctx: Context) = viewModelScope.launch {
        if (repo.levelOf(prefs.alerts()) == BroadParser.Level.NORMAL) {
            toast("Primero elige \"Amplio\" o \"Todo\" en Alertas → Qué detectar")
            return@launch
        }
        val since = java.util.Calendar.getInstance(Fmt.TZ).apply { clear(); set(Fmt.Month.current().year, 0, 1, 0, 0, 0) }.timeInMillis
        val app = ctx.applicationContext
        _busy.value = true
        try {
            var smsNote = ""
            try {
                val (found, created) = withContext(Dispatchers.IO) { SmsImporter.import(app, 0, since) }
                smsNote = "SMS: $found · por revisar: $created"
            } catch (e: SecurityException) {
                smsNote = "Sin permiso de SMS"
            }
            val mailNote = if (Graph.mailCreds.has()) {
                com.arley.finanzas.sync.MailWorker.fetchSince(app, since); " · Correo: revisando en segundo plano"
            } else ""
            toast(smsNote + mailNote + " → mira \"Revisar\"")
        } finally {
            _busy.value = false
        }
    }

    fun importSms(ctx: Context, days: Int) = viewModelScope.launch {
        _busy.value = true
        try {
            val (found, created) = withContext(Dispatchers.IO) { SmsImporter.import(ctx.applicationContext, days) }
            toast("SMS bancarios: $found · nuevos por revisar: $created")
        } catch (e: SecurityException) {
            toast("Falta el permiso para leer SMS")
        } finally {
            _busy.value = false
        }
    }

    /** CSV (separado por ;) de todos los movimientos confirmados, para abrir en Excel. */
    fun exportCsv(ctx: Context) = viewModelScope.launch {
        val cats = categories.value.associateBy { it.id }
        val cons = concepts.value.associateBy { it.id }
        val rows = db.transactions().allConfirmed()
        val sb = StringBuilder("﻿Fecha;Tipo;Monto;Banco;Categoría;Concepto;Comercio;Nota;Origen\n")
        fun q(s: String?) = "\"" + (s ?: "").replace("\"", "\"\"") + "\""
        for (t in rows) {
            val type = when (t.type) { TxType.INCOME -> "Ingreso"; TxType.TRANSFER -> "Entre mis cuentas"; else -> "Gasto" }
            sb.append(listOf(
                q(Fmt.dateTime(t.occurredAt)), q(type), t.amount.toString(), q(Banks.name(t.bank)),
                q(cats[t.categoryId]?.name), q(cons[t.conceptId]?.name), q(t.merchant), q(t.note), q(sourceLabel(t.source))
            ).joinToString(";")).append('\n')
        }
        val dir = File(ctx.cacheDir, "export").apply { mkdirs() }
        val f = File(dir, "mis-finanzas.csv")
        withContext(Dispatchers.IO) { f.writeText(sb.toString()) }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
        val send = Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Exportar movimientos").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun sourceLabel(src: String) = when (src) {
        com.arley.finanzas.data.TxSource.EMAIL -> "Correo"
        com.arley.finanzas.data.TxSource.SMS -> "SMS"
        com.arley.finanzas.data.TxSource.NOTIFICATION -> "Notificación"
        com.arley.finanzas.data.TxSource.WEB -> "Web"
        else -> "Manual"
    }

    fun isConfirmed(t: TxEntity) = t.status == TxStatus.CONFIRMED
}
