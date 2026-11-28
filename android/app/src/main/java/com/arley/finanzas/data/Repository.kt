package com.arley.finanzas.data

import android.content.Context
import com.arley.finanzas.Graph
import com.arley.finanzas.capture.BroadParser
import com.arley.finanzas.capture.Categorizer
import com.arley.finanzas.capture.CustomRules
import com.arley.finanzas.capture.EmailParser
import com.arley.finanzas.capture.Parsed
import com.arley.finanzas.capture.Parser
import com.arley.finanzas.capture.Possible
import com.arley.finanzas.capture.Predictor
import com.arley.finanzas.capture.TxNotifier
import com.arley.finanzas.sync.SyncWorker
import java.util.UUID

class Repository(
    private val ctx: Context,
    private val db: AppDatabase,
    private val prefs: Prefs,
    private val categorizer: Categorizer,
    private val predictor: Predictor,
    private val rulesStore: RulesStore
) {
    private val txs get() = db.transactions()
    private val cats get() = db.categories()
    private val concepts get() = db.concepts()

    private fun now() = System.currentTimeMillis()
    private fun changed() = SyncWorker.enqueue(ctx)

    suspend fun seedIfNeeded() {
        if (prefs.get(Prefs.K.SEEDED) == true) return
        cats.insertIgnore(Defaults.CATEGORIES)
        prefs.set(Prefs.K.SEEDED, true)
    }

    // ---------------------------------------------------------------- Captura

    enum class CaptureResult { CREATED, DUPLICATE, IGNORED }

    /**
     * Procesa el texto de una notificación/SMS bancario.
     * @param useTextDate true al importar SMS viejos (la fecha del mensaje manda); false en vivo (manda [eventTime]).
     */
    suspend fun capture(
        text: String,
        origin: String,
        bankHint: String?,
        source: String,
        eventTime: Long,
        notify: Boolean = true,
        useTextDate: Boolean = false,
        allowNoAmount: Boolean = false,
        applyRules: Boolean = true,
        sourceLabel: String? = null
    ): CaptureResult {
        val log = db.captureLog()
        val alerts = prefs.alerts()
        val level = levelOf(alerts)
        // Origen que no es de un banco: no se anotan en el diagnóstico los que no se reconocen (ruido y privacidad).
        val bankish = bankHint != null || Parser.bankFromText(Parser.norm(text)) != null
        // Reglas del usuario (Ajustes > Reglas de lectura): se aplican ANTES del lector incluido.
        var fromRule: Parsed? = null
        if (applyRules) {
            when (val o = applyRules(text, origin, bankHint)) {
                is CustomRules.Outcome.Ignored -> {
                    if (bankish) {
                        log.insert(CaptureLogEntity(at = eventTime, origin = origin, text = text.take(1000), result = "RULE_IGNORED"))
                        log.trim()
                    }
                    return CaptureResult.IGNORED
                }
                is CustomRules.Outcome.Matched -> fromRule = o.parsed
                CustomRules.Outcome.NoMatch -> {}
            }
        }
        val strict = fromRule ?: Parser.parse(text, bankHint, Parser.ownerTokens(prefs.ownerName()), allowNoAmount)
        // Lector amplio: lo que el estricto no reconoce y "habla de plata" va a Por revisar como POSIBLE (nunca se registra solo).
        val broad = if (strict == null && level != BroadParser.Level.NORMAL)
            BroadParser.parse(text, sourceLabel, bankHint ?: Parser.bankFromText(Parser.norm(text)), level) else null
        val parsed = strict ?: broad
        val possible = strict == null && broad != null
        if (parsed == null) {
            if (bankish) {
                log.insert(CaptureLogEntity(at = eventTime, origin = origin, text = text.take(1000), result = "IGNORED"))
                log.trim()
            }
            return CaptureResult.IGNORED
        }
        val okResult = if (possible) "POSSIBLE" else "OK"
        val storedRaw = if (possible) Possible.wrap(origin, sourceLabel ?: parsed.merchant ?: origin.substringAfter(':'), text.take(2000)) else text.take(2000)
        if (parsed.bank !in alerts.enabledBanks && parsed.bank != "EFECTIVO" && parsed.bank != "OTRO") {
            log.insert(CaptureLogEntity(at = eventTime, origin = origin, text = text.take(1000), result = "BANK_OFF"))
            log.trim()
            return CaptureResult.IGNORED
        }

        val at = if (useTextDate) parsed.occurredAt ?: eventTime else eventTime

        // Duplicados: mismo texto reciente, o mismo banco+monto+tipo en ±15 min (SMS + notificación de la app).
        val window = 15 * 60_000L
        // Un mismo envío puede llegar en dos avisos (uno con valor y otro sin valor): se unen en uno solo.
        val near = txs.nearby(parsed.bank, parsed.type, at - 3 * 60_000L, at + 3 * 60_000L)
        if (parsed.amount > 0 && !possible) {
            near.firstOrNull { it.amount == 0L && it.status == TxStatus.PENDING }?.let { z ->
                var merged = z.copy(
                    amount = parsed.amount,
                    merchant = z.merchant ?: parsed.merchant,
                    raw = (text + "\n\n" + (z.raw ?: "")).take(2000),
                    updatedAt = now(),
                    dirty = true
                )
                predictor.predict(merged, 1).firstOrNull()?.takeIf { it.score >= 6 }?.let { p ->
                    merged = merged.copy(categoryId = p.categoryId, conceptId = p.conceptId, note = merged.note ?: p.note)
                }
                txs.upsert(merged)
                log.insert(CaptureLogEntity(at = eventTime, origin = origin, text = text.take(1000), result = okResult, txId = z.id))
                log.trim()
                if (notify && wantsAlert(alerts, merged)) TxNotifier.show(ctx, merged)
                changed()
                return CaptureResult.CREATED
            }
        }
        // Sin monto el texto es siempre igual: es duplicado si ya hay algo de ese banco/tipo en ±3 min.
        val dup = if (parsed.amount == 0L) {
            near.isNotEmpty() || txs.countRaw(storedRaw, at - 2 * 60_000L) > 0
        } else {
            txs.countRaw(storedRaw, at - 2 * 86_400_000L) > 0 ||
                txs.similar(parsed.bank, parsed.amount, at - window, at + window).any {
                    it.type == parsed.type || it.type == TxType.TRANSFER || parsed.type == TxType.TRANSFER
                }
        }
        // Lector amplio: duplicado si ya hay CUALQUIER movimiento (de cualquier banco) con ese valor en ±30 min
        // (p. ej. el cobro de Uber llega por Nequi y por el correo de Uber).
        val dupBroad = possible && parsed.amount > 0 &&
            txs.countAmountBetween(parsed.amount, at - 30 * 60_000L, at + 30 * 60_000L) > 0
        if (dup || dupBroad) {
            log.insert(CaptureLogEntity(at = eventTime, origin = origin, text = text.take(1000), result = "DUPLICATE"))
            log.trim()
            return CaptureResult.DUPLICATE
        }

        var type = parsed.type
        var counterpart: TxEntity? = null
        if (!possible && type != TxType.TRANSFER && parsed.amount > 0) {
            val other = if (type == TxType.EXPENSE) TxType.INCOME else TxType.EXPENSE
            counterpart = txs.counterpart(parsed.amount, parsed.bank, other, at - 30 * 60_000L, at + 30 * 60_000L)
            if (counterpart != null) type = TxType.TRANSFER
        }

        val sug = categorizer.suggest(parsed.merchant, type)
        val t = now()
        var tx = TxEntity(
            id = UUID.randomUUID().toString(),
            amount = parsed.amount,
            type = type,
            bank = parsed.bank,
            categoryId = sug.categoryId,
            conceptId = sug.conceptId,
            merchant = parsed.merchant,
            occurredAt = at,
            status = TxStatus.PENDING,
            source = source,
            raw = storedRaw,
            updatedAt = t,
            dirty = true
        )
        // Lo que ya registraste antes (misma llave/cuenta, mismo comercio o mismo valor) manda sobre las palabras clave.
        var learned = sug.learned
        val ruleFixes = parsed.categoryId != null
        if (ruleFixes) {
            // La categoría/concepto fijados por una regla mandan sobre el categorizador y el predictor.
            tx = tx.copy(categoryId = parsed.categoryId, conceptId = parsed.conceptId)
            learned = true
        } else if (counterpart == null && tx.amount > 0) {
            predictor.predict(tx, 1).firstOrNull()?.takeIf { it.score >= 6 }?.let { p ->
                if ((p.type == TxType.INCOME) == (tx.type == TxType.INCOME)) {
                    tx = tx.copy(type = p.type, categoryId = p.categoryId, conceptId = p.conceptId, note = p.note)
                    learned = learned || p.score >= 12
                }
            }
        }
        // Reglas del usuario (Ajustes > Personalizar alertas).
        val belowMin = alerts.minAmount > 0 && tx.amount in 1 until alerts.minAmount
        if (belowMin && alerts.belowMinAction == BelowMin.IGNORE) {
            log.insert(CaptureLogEntity(at = eventTime, origin = origin, text = text.take(1000), result = "BELOW_MIN"))
            log.trim()
            return CaptureResult.IGNORED
        }
        val canAuto = tx.amount > 0 && tx.categoryId != null
        val auto = !possible && canAuto && (
            (counterpart != null && counterpart.status == TxStatus.CONFIRMED) || when {
                belowMin -> alerts.belowMinAction == BelowMin.AUTO
                alerts.mode == AlertMode.AUTO_ALL -> true
                alerts.mode == AlertMode.AUTO_KNOWN -> learned
                else -> false
            })
        if (auto) tx = tx.copy(status = TxStatus.CONFIRMED)
        txs.upsert(tx)
        counterpart?.let {
            val ct = it.copy(type = TxType.TRANSFER, categoryId = Defaults.OWN_TRANSFER, conceptId = null, updatedAt = t, dirty = true)
            txs.upsert(ct)
            if (it.status == TxStatus.PENDING && notify && wantsAlert(alerts, ct)) TxNotifier.show(ctx, ct)
        }
        log.insert(CaptureLogEntity(at = eventTime, origin = origin, text = text.take(1000), result = okResult, txId = tx.id))
        log.trim()
        val silentBelowMin = belowMin && alerts.belowMinAction == BelowMin.SILENT
        if (notify && !silentBelowMin && wantsAlert(alerts, tx)) {
            if (tx.status == TxStatus.PENDING) TxNotifier.show(ctx, tx)
            else if (alerts.notifyAutoRegistered) TxNotifier.showRegistered(ctx, tx)
        }
        changed()
        return CaptureResult.CREATED
    }

    /** Aplica las reglas del usuario a un mensaje. [origin]: "SMS:…", "APP:…", "SMS-APP:…" o "MAIL:…". */
    private fun applyRules(text: String, origin: String, bankHint: String?): CustomRules.Outcome {
        val rules = rulesStore.rules.value
        if (rules.isEmpty()) return CustomRules.Outcome.NoMatch
        // Los SMS que llegan por la notificación de la app de mensajes también cuentan como SMS.
        val ruleOrigin = if (origin.startsWith("SMS-APP:")) "SMS:" + origin.removePrefix("SMS-APP:") else origin
        return CustomRules.apply(rules, text, ruleOrigin, ruleOrigin.substringAfter(':', ""), bankHint)
    }

    /** ¿Hay una regla activa que se fije en este remitente/paquete (para dejar pasar mensajes que no son de un banco conocido)? */
    fun ruleWantsSender(originKind: String, sender: String): Boolean = rulesStore.appliesToSender(originKind, sender)

    /**
     * Procesa un correo de alertas (Gmail). 1) reglas del usuario sobre asunto + cuerpo; 2) el lector de correos de bancos;
     * 3) nada: se ignora (se anota en el diagnóstico solo si el remitente es de un banco conocido o de una regla).
     * Si el movimiento ya llegó por SMS o notificación, el detector de duplicados lo reconoce.
     */
    /**
     * Desde cuándo empezó el usuario a llevar sus cuentas: lo automático no trae movimientos anteriores.
     * La fecha de "Empezar de cero"; en instalaciones que lo usaron antes de guardarse esa fecha, el movimiento vigente más antiguo.
     */
    /** Saldo calculado del banco, o null si no tiene punto de partida. */
    /** Lo que queda en un banco con todo lo registrado (para el aviso de cada movimiento). */
    suspend fun balanceOf(bank: String): Long = Balances.total(txs.bankSince(bank, 0L))

    suspend fun startedAt(): Long? =
        prefs.get(Prefs.K.RESET_AT) ?: if (txs.deletedCount() > 0) txs.oldestActive() else null

    suspend fun captureEmail(mail: EmailParser.Mail, notify: Boolean): CaptureResult {
        val from = mail.from.trim().lowercase()
        val origin = "MAIL:$from"
        val bank = EmailParser.bankForSender(from)
        val ruleText = (mail.subject + " " + mail.body).trim()
        // 1) Reglas del usuario.
        if (applyRules(ruleText, origin, bank) !is CustomRules.Outcome.NoMatch) {
            return capture(ruleText, origin, bank, TxSource.EMAIL, mail.receivedAt, notify, useTextDate = true)
        }
        // 2) Lector de correos de bancos.
        EmailParser.extract(mail)?.let { ex ->
            return capture(ex.text, origin, ex.bank, TxSource.EMAIL, mail.receivedAt, notify, useTextDate = true, applyRules = false)
        }
        // 3) Lector amplio: correos que no son de un banco pero hablan de plata (recibos, facturas, viajes...).
        val level = levelOf(prefs.alerts())
        if (bank == null && level != BroadParser.Level.NORMAL) {
            val addr = from.lowercase()
            val ad = level == BroadParser.Level.AMPLIO && ADS_SENDERS.any { addr.contains(it) }
            if (!ad) {
                val label = mail.fromName.trim().ifEmpty { addr.substringAfter('@').substringBeforeLast('.').substringAfterLast('.').replaceFirstChar { it.uppercase() } }
                val text = (mail.subject + " " + mail.body).replace(Regex("\\s+"), " ").trim().take(3000)
                return capture(text, origin, null, TxSource.EMAIL, mail.receivedAt, notify, useTextDate = true, applyRules = false, sourceLabel = label)
            }
        }
        // 4) Nada.
        if (bank != null || ruleWantsSender(CustomRules.originKind(origin), from)) {
            val log = db.captureLog()
            log.insert(CaptureLogEntity(at = mail.receivedAt, origin = origin, text = ruleText.take(1000), result = "IGNORED"))
            log.trim()
        }
        return CaptureResult.IGNORED
    }

    private val ADS_SENDERS = listOf("market", "news", "promo", "mercadeo", "marketing", "offers")

    fun levelOf(a: AlertSettings): BroadParser.Level =
        runCatching { BroadParser.Level.valueOf(a.detectLevel) }.getOrDefault(BroadParser.Level.AMPLIO)

    /**
     * "Omitir siempre este tipo": omite el movimiento POSIBLE y crea una regla IGNORAR (remitente + frase del texto).
     * Devuelve el nombre del origen para el aviso, o null si no era un posible (solo se omitió).
     */
    suspend fun skipAlways(id: String): String? {
        val tx = txs.get(id) ?: return null
        val info = Possible.parse(tx.raw)
        skip(id)
        if (info == null) return null
        Possible.skipRule(info)?.let { rulesStore.upsert(it) }
        return info.label
    }

    /** Omite en bloque los pendientes anteriores a [before]. */
    suspend fun skipPendingBefore(before: Long): Int {
        val list = txs.pending().filter { it.occurredAt < before }
        for (t in list) skip(t.id)
        return list.size
    }

    /** ¿El usuario quiere aviso para este movimiento? (modo y tipo; el horario silencioso solo quita el sonido). */
    private fun wantsAlert(a: AlertSettings, tx: TxEntity): Boolean {
        if (a.mode == AlertMode.SILENT) return false
        return when (tx.type) {
            TxType.INCOME -> a.notifyIncome
            TxType.TRANSFER -> a.notifyTransfer
            else -> a.notifyExpense
        }
    }

    /**
     * Vuelve a pasar por el lector los mensajes marcados "No reconocido" (tras mejorar el lector).
     * Los que ahora se reconocen quedan en "Por revisar". Devuelve cuántos se recuperaron.
     */
    suspend fun reanalyzeIgnored(days: Int = 30): Int {
        val log = db.captureLog()
        var recovered = 0
        for (e in log.ignoredSince(now() - days * 86_400_000L)) {
            val (hint, allowNo, source) = when {
                e.origin.startsWith("APP:") -> {
                    val b = com.arley.finanzas.capture.Sources.bankForPackage(e.origin.removePrefix("APP:"))
                    Triple(b, b != null, TxSource.NOTIFICATION)
                }
                e.origin.startsWith("MAIL:") -> Triple(EmailParser.bankForSender(e.origin.removePrefix("MAIL:")), false, TxSource.EMAIL)
                e.origin.startsWith("SMS:") -> {
                    val s = e.origin.removePrefix("SMS:")
                    Triple(com.arley.finanzas.capture.Sources.bankForSender(s), com.arley.finanzas.capture.Sources.isKnownBankSender(s), TxSource.SMS)
                }
                else -> Triple(com.arley.finanzas.capture.Sources.bankForSender(e.origin.substringAfter(':')), false, TxSource.SMS)
            }
            if (Parser.parse(e.text, hint, Parser.ownerTokens(prefs.ownerName()), allowNo) == null &&
                applyRules(e.text, e.origin, hint) is CustomRules.Outcome.NoMatch) continue
            log.delete(e.id)
            if (capture(e.text, e.origin, hint, source, e.at, notify = false, allowNoAmount = allowNo) == CaptureResult.CREATED) recovered++
        }
        return recovered
    }

    /**
     * Empezar de cero: borra todos los movimientos (también en la nube) y el diagnóstico.
     * Si [keepLearned] es false también borra conceptos, categorías propias y lo aprendido.
     */
    suspend fun resetAll(keepLearned: Boolean): Int {
        val t = now()
        val n = txs.deleteAll(t)
        prefs.set(Prefs.K.RESET_AT, t)
        db.captureLog().clear()
        if (!keepLearned) {
            db.rules().clear()
            concepts.deleteAll(t)
            val defaults = Defaults.CATEGORIES.associateBy { it.id }
            for (c in cats.all()) {
                val d = defaults[c.id]
                if (d == null) cats.upsert(c.copy(deleted = true, updatedAt = t, dirty = true))
                else cats.upsert(d.copy(updatedAt = t, dirty = true))
            }
            // Las por defecto que se hubieran borrado vuelven.
            for (d in Defaults.CATEGORIES) if (cats.get(d.id)?.deleted != false) cats.upsert(d.copy(updatedAt = t, dirty = true))
        }
        androidx.core.app.NotificationManagerCompat.from(ctx).cancelAll()
        changed()
        return n
    }

    // ---------------------------------------------------------------- Movimientos

    suspend fun confirm(id: String, categoryId: String?, conceptId: String?, type: String? = null, note: String? = null) {
        val tx = txs.get(id) ?: return
        val cat = categoryId?.let { cats.get(it) }
        val newType = type ?: cat?.kind ?: tx.type
        save(
            tx.copy(
                status = TxStatus.CONFIRMED,
                categoryId = categoryId,
                conceptId = conceptId,
                type = newType,
                note = note ?: tx.note
            )
        )
    }

    suspend fun skip(id: String) {
        val tx = txs.get(id) ?: return
        txs.upsert(tx.copy(status = TxStatus.SKIPPED, updatedAt = now(), dirty = true))
        TxNotifier.cancel(ctx, id)
        changed()
    }

    /** Guarda (crea o edita). Si queda confirmado, aprende comercio → categoría/concepto. */
    suspend fun save(tx: TxEntity) {
        txs.upsert(tx.copy(updatedAt = now(), dirty = true))
        if (tx.status == TxStatus.CONFIRMED && tx.categoryId != null && tx.type != TxType.TRANSFER) {
            Categorizer.key(tx.merchant)?.let {
                db.rules().upsert(MerchantRuleEntity(it, tx.categoryId, tx.conceptId, now()))
            }
        }
        if (tx.status != TxStatus.PENDING) TxNotifier.cancel(ctx, tx.id)
        changed()
    }

    suspend fun delete(id: String) {
        val tx = txs.get(id) ?: return
        txs.upsert(tx.copy(deleted = true, updatedAt = now(), dirty = true))
        TxNotifier.cancel(ctx, id)
        changed()
    }

    /** Registra todos los pendientes con la categoría sugerida. */
    suspend fun confirmAllPending(): Int {
        val list = txs.pending().filter { it.amount > 0 && it.categoryId != null && !Possible.isPossible(it.raw) }
        for (t in list) save(t.copy(status = TxStatus.CONFIRMED))
        return list.size
    }

    fun newManual(type: String = TxType.EXPENSE): TxEntity = TxEntity(
        id = UUID.randomUUID().toString(),
        amount = 0,
        type = type,
        bank = "EFECTIVO",
        categoryId = null,
        occurredAt = now(),
        status = TxStatus.CONFIRMED,
        source = TxSource.MANUAL,
        updatedAt = now()
    )

    /**
     * Gasto que llega de otra app HC (HC Escáner: QR de pago, recibo o factura). Queda PENDIENTE para que el
     * usuario lo confirme en la ventana rápida. Si el aviso del banco por ese mismo valor ya llegó (±15 min),
     * se reutiliza ese movimiento; y si el aviso llega después, el detector de duplicados de [capture] lo une.
     */
    /** Devuelve el id y si es nuevo (false = ya existía por el aviso del banco). */
    suspend fun registerExternal(amount: Long, merchant: String?, bank: String, note: String?, origin: String, at: Long): Pair<String, Boolean> {
        val window = 15 * 60_000L
        txs.similar(bank, amount, at - window, at + window).firstOrNull { it.type != TxType.INCOME }?.let { existing ->
            if (existing.merchant.isNullOrBlank() && merchant != null) {
                txs.upsert(existing.copy(merchant = merchant, updatedAt = now(), dirty = true))
                changed()
            }
            return existing.id to false
        }
        val sug = categorizer.suggest(merchant, TxType.EXPENSE)
        var tx = TxEntity(
            id = UUID.randomUUID().toString(),
            amount = amount,
            type = TxType.EXPENSE,
            bank = bank,
            categoryId = sug.categoryId,
            conceptId = sug.conceptId,
            merchant = merchant,
            note = note,
            occurredAt = at,
            status = TxStatus.PENDING,
            source = TxSource.MANUAL,
            raw = origin,
            updatedAt = now(),
            dirty = true
        )
        predictor.predict(tx, 1).firstOrNull()?.takeIf { it.score >= 6 && it.type != TxType.INCOME }?.let { p ->
            tx = tx.copy(type = p.type, categoryId = p.categoryId, conceptId = p.conceptId, note = tx.note ?: p.note)
        }
        txs.upsert(tx)
        changed()
        return tx.id to true
    }

    // ---------------------------------------------------------------- Categorías y conceptos

    suspend fun saveCategory(c: CategoryEntity) {
        val sort = if (cats.get(c.id) == null) cats.maxSort() + 1 else c.sort
        cats.upsert(c.copy(sort = sort, updatedAt = now(), dirty = true))
        changed()
    }

    suspend fun deleteCategory(id: String) {
        val c = cats.get(id) ?: return
        cats.upsert(c.copy(deleted = true, updatedAt = now(), dirty = true))
        changed()
    }

    suspend fun saveConcept(categoryId: String, name: String, id: String? = null): ConceptEntity {
        val existing = id?.let { concepts.get(it) }
        val c = (existing ?: ConceptEntity(id = UUID.randomUUID().toString(), categoryId = categoryId, name = name))
            .copy(name = name.trim(), categoryId = categoryId, updatedAt = now(), dirty = true)
        concepts.upsert(c)
        changed()
        return c
    }

    suspend fun deleteConcept(id: String) {
        val c = concepts.get(id) ?: return
        concepts.upsert(c.copy(deleted = true, updatedAt = now(), dirty = true))
        changed()
    }
}
