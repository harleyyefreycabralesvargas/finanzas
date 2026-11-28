package com.arley.finanzas.capture

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import java.io.File
import java.time.OffsetDateTime

/**
 * Reporte (no es una prueba): pasa correos reales por el lector. Solo corre si FIN_MAILS apunta a un .jsonl
 * con {from, subject, date, body} por línea (sacado del correo del usuario; nunca se sube al repositorio).
 */
class RealMailsReport {
    @Test fun report() {
        val path = System.getenv("FIN_MAILS") ?: return
        val owner = Parser.ownerTokens("NOMBRE USUARIO APELLIDO")
        val out = StringBuilder()
        var ok = 0; var none = 0
        File(path).readLines().forEach { line ->
            val o = Json.parseToJsonElement(line).jsonObject
            val from = o["from"]!!.jsonPrimitive.content
            val subject = o["subject"]!!.jsonPrimitive.content
            val date = OffsetDateTime.parse(o["date"]!!.jsonPrimitive.content).toInstant().toEpochMilli()
            val body = o["body"]!!.jsonPrimitive.content
            val e = EmailParser.extract(EmailParser.Mail(from, subject, body, date))
            val p = e?.let { Parser.parse(it.text, it.bank, owner) }
            if (p != null) ok++ else none++
            out.append(if (p != null) "OK   " else "--   ").append(o["date"]!!.jsonPrimitive.content.take(16)).append(" | ").append(subject.take(45))
            if (p != null) out.append(" | ${p.type} ${p.amount} ${p.bank} ${p.merchant} @${p.occurredAt?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.of("America/Bogota")).toLocalDateTime() }}")
            else if (e != null) out.append(" | EXTRAJO PERO NO LEYÓ: ${e.text}")
            out.append('\n')
        }
        out.append("\nMovimientos: $ok · No movimiento: $none\n")
        File(System.getenv("FIN_MAILS_OUT") ?: "build/real-mails-report.txt").writeText(out.toString())
    }
}
