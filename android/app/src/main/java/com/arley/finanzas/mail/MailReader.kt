package com.arley.finanzas.mail

import com.arley.finanzas.capture.EmailParser
import com.sun.mail.imap.IMAPFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Date
import java.util.Properties
import javax.mail.AuthenticationFailedException
import javax.mail.FetchProfile
import javax.mail.Folder
import javax.mail.Message
import javax.mail.MessagingException
import javax.mail.Multipart
import javax.mail.Part
import javax.mail.Session
import javax.mail.Store
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeMessage
import javax.mail.search.ComparisonTerm
import javax.mail.search.FromStringTerm
import javax.mail.search.OrTerm
import javax.mail.search.ReceivedDateTerm
import javax.mail.search.BodyTerm
import javax.mail.search.SearchTerm
import javax.mail.search.SubjectTerm
import javax.mail.search.AndTerm

/** Error de correo con mensaje listo para mostrar (en español). Nunca incluye la contraseña. */
class MailException(message: String, val authFailed: Boolean = false) : Exception(message)

/**
 * Lector IMAP de Gmail (solo lectura). Abre la carpeta en modo READ_ONLY: nunca marca como leído, mueve ni borra.
 */
object MailReader {
    private const val HOST = "imap.gmail.com"
    private const val PORT = 993
    private const val MAX_TEXT = 200_000
    private const val BATCH = 25
    private val RECEIPT_WORDS = listOf("pago", "pagaste", "compra", "recibo", "factura", "pedido", "viaje", "total", "transferencia", "cobro", "comprobante")

    private fun session(): Session {
        val p = Properties()
        p["mail.store.protocol"] = "imaps"
        p["mail.imaps.host"] = HOST
        p["mail.imaps.port"] = PORT.toString()
        p["mail.imaps.ssl.enable"] = "true"
        p["mail.imaps.connectiontimeout"] = "15000"
        p["mail.imaps.timeout"] = "30000"
        p["mail.imaps.writetimeout"] = "30000"
        p["mail.imaps.peek"] = "true"
        return Session.getInstance(p)
    }

    private fun connect(email: String, password: String): Store {
        val store = session().getStore("imaps")
        try {
            store.connect(HOST, PORT, email.trim(), password.filter { !it.isWhitespace() })
        } catch (e: Exception) {
            runCatching { store.close() }
            throw friendly(e)
        }
        return store
    }

    /** Traduce excepciones técnicas a un mensaje claro. No incluye datos sensibles. */
    internal fun friendly(e: Throwable): MailException {
        if (e is MailException) return e
        var t: Throwable? = e
        while (t != null) {
            when (t) {
                is AuthenticationFailedException -> return MailException(
                    "Contraseña incorrecta o revocada: vuelve a conectar", authFailed = true
                )
                is UnknownHostException, is ConnectException ->
                    return MailException("Sin internet o Gmail no responde. Se reintentará.")
                is SocketTimeoutException -> return MailException("Gmail tardó demasiado en responder. Se reintentará.")
            }
            t = t.cause
        }
        val msg = (e.message ?: "").lowercase()
        return when {
            "imap" in msg && ("disabled" in msg || "not enabled" in msg || "habilit" in msg) ->
                MailException("IMAP está desactivado en Gmail: actívalo en Gmail → Configuración → Reenvío y correo POP/IMAP.")
            "application-specific password" in msg || "web login required" in msg || "invalid credentials" in msg || "authenticationfailed" in msg ->
                MailException("Contraseña incorrecta o revocada: vuelve a conectar", authFailed = true)
            e is javax.mail.NoSuchProviderException -> MailException("No se pudo iniciar el lector de correo.")
            e is MessagingException -> MailException("No se pudo leer el correo (${e.javaClass.simpleName}). Se reintentará.")
            else -> MailException("Error al revisar el correo (${e.javaClass.simpleName}).")
        }
    }

    /** Conecta y cierra. Devuelve null si todo está bien, o el error en español. */
    suspend fun testLogin(email: String, password: String): String? = withContext(Dispatchers.IO) {
        try {
            val s = connect(email, password)
            runCatching { s.close() }
            null
        } catch (e: MailException) {
            e.message
        } catch (e: Exception) {
            friendly(e).message
        }
    }

    data class Fetched(val id: String, val mail: EmailParser.Mail)

    /** Carpeta "Todos" de Gmail (atributo \All, el nombre cambia con el idioma); si no existe, INBOX. */
    private fun openFolder(store: Store): Folder {
        var all: Folder? = null
        try {
            for (f in store.defaultFolder.list("*")) {
                val attrs = (f as? IMAPFolder)?.attributes ?: continue
                if (attrs.any { it.equals("\\All", ignoreCase = true) }) { all = f; break }
            }
        } catch (_: Exception) { /* se usa INBOX */ }
        val folder = all ?: store.getFolder("INBOX")
        folder.open(Folder.READ_ONLY)
        return folder
    }

    /**
     * Busca correos de los bancos (y de [extraSenders]) recibidos desde [since] (null = todo) y entrega los que
     * [isProcessed] no conoce. Los más recientes primero. [onMail] se llama por cada correo nuevo.
     */
    suspend fun fetch(
        creds: MailCredentials.Creds,
        since: Long?,
        extraSenders: List<String>,
        isProcessed: (String) -> Boolean,
        broad: Boolean = false,
        onMail: suspend (Fetched) -> Unit
    ) = withContext(Dispatchers.IO) {
        val store = connect(creds.email, creds.password)
        try {
            val folder = openFolder(store)
            try {
                val senders = (EmailParser.SENDERS.keys + extraSenders).distinct()
                // Lector amplio: además de los remitentes, correos con términos de recibo en el asunto o el cuerpo.
                val fromTerms: Array<SearchTerm> = (senders.map { FromStringTerm(it) as SearchTerm } +
                    (if (broad) RECEIPT_WORDS.flatMap { w -> listOf<SearchTerm>(SubjectTerm(w), BodyTerm(w)) } else emptyList())).toTypedArray()
                var term: SearchTerm = if (fromTerms.size == 1) fromTerms[0] else OrTerm(fromTerms)
                if (since != null) term = AndTerm(term, ReceivedDateTerm(ComparisonTerm.GE, Date(since)))
                val found = try { folder.search(term) } catch (e: Exception) { throw friendly(e) }
                // Los más recientes primero.
                val msgs = found.reversed()
                for (chunk in msgs.chunked(BATCH)) {
                    val arr = chunk.toTypedArray()
                    val fp = FetchProfile().apply { add(FetchProfile.Item.ENVELOPE) }
                    try { folder.fetch(arr, fp) } catch (_: Exception) { }
                    for (m in arr) {
                        val id = try { idOf(m) } catch (_: Exception) { continue }
                        if (isProcessed(id)) continue
                        val mail = try { toMail(m) } catch (_: Exception) { continue } ?: continue
                        onMail(Fetched(id, mail))
                    }
                }
            } finally {
                runCatching { folder.close(false) }
            }
        } catch (e: Exception) {
            throw friendly(e)
        } finally {
            runCatching { store.close() }
        }
    }

    private fun idOf(m: Message): String {
        val raw = (m as? MimeMessage)?.messageID
        if (!raw.isNullOrBlank()) return raw
        // Sin Message-ID: se arma uno con remitente + fecha + asunto.
        return "x:" + (m.from?.firstOrNull()?.toString() ?: "") + (m.receivedDate?.time ?: m.sentDate?.time ?: 0L) + (m.subject ?: "")
    }

    private fun toMail(m: Message): EmailParser.Mail? {
        val from = (m.from?.firstOrNull() as? InternetAddress)?.address?.trim()?.lowercase()
            ?: m.from?.firstOrNull()?.toString()?.lowercase() ?: return null
        val fromName = ((m.from?.firstOrNull() as? InternetAddress)?.personal ?: "").trim()
        val at = (m.receivedDate ?: m.sentDate)?.time ?: System.currentTimeMillis()
        val html = StringBuilder()
        val plain = StringBuilder()
        collect(m, html, plain)
        val body = if (html.isNotBlank()) EmailParser.htmlToText(html.toString()) else plain.toString().replace(Regex("\\s+"), " ").trim()
        return EmailParser.Mail(from, (m.subject ?: "").trim(), body.take(MAX_TEXT), at, fromName)
    }

    private fun collect(p: Part, html: StringBuilder, plain: StringBuilder) {
        if (html.length >= MAX_TEXT && plain.length >= MAX_TEXT) return
        try {
            if (Part.ATTACHMENT.equals(p.disposition, ignoreCase = true)) return
            when {
                p.isMimeType("text/html") -> html.append(textOf(p))
                p.isMimeType("text/plain") -> plain.append(textOf(p)).append('\n')
                p.isMimeType("multipart/*") -> {
                    val mp = p.content as? Multipart ?: return
                    for (i in 0 until mp.count) collect(mp.getBodyPart(i), html, plain)
                }
            }
        } catch (_: Exception) { }
    }

    private fun textOf(p: Part): String = when (val c = p.content) {
        is String -> c.take(MAX_TEXT)
        is InputStream -> c.use { st -> st.readBytes().let { b -> String(b, 0, minOf(b.size, MAX_TEXT), Charsets.UTF_8) } }
        else -> ""
    }
}
