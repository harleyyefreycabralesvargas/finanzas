package com.arley.finanzas.capture

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Pasa un volcado real de SMS/avisos (TSV: remitente \t fecha \t texto) por el lector y escribe un reporte.
 * Solo corre si existe la variable de entorno FIN_MESSAGES (no forma parte de las pruebas normales).
 *   FIN_MESSAGES=ruta.tsv FIN_REPORT=salida.txt gradlew testDebugUnitTest --tests '*RealMessagesReport*'
 */
class RealMessagesReport {
    @Test fun report() {
        val path = System.getenv("FIN_MESSAGES")
        assumeTrue(path != null && File(path).exists())
        val owner = Parser.ownerTokens("NOMBRE USUARIO APELLIDO")
        val out = StringBuilder()
        File(path!!).readLines().forEach { line ->
            val parts = line.split('\t', limit = 3)
            if (parts.size < 3) return@forEach
            val (sender, _, text) = parts
            val isApp = sender.startsWith("APP:")
            val hint = if (isApp) Sources.bankForPackage(sender.removePrefix("APP:")) else Sources.bankForSender(sender)
            val allowNo = if (isApp) hint != null else Sources.isKnownBankSender(sender)
            val r = Parser.parse(text, hint, owner, allowNo)
            val res = r?.let { "${it.type} ${it.amount} ${it.bank} [${it.merchant ?: "-"}]" } ?: "IGNORADO"
            out.append(res.padEnd(60)).append(" | ").append(sender).append(" | ").append(text.take(170)).append('\n')
        }
        File(System.getenv("FIN_REPORT") ?: "report.txt").writeText(out.toString())
    }
}
