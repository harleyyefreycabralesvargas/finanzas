package com.arley.finanzas.capture

/** De dónde puede venir un movimiento: apps de bancos (notificaciones) y remitentes de SMS. */
object Sources {
    /** Paquete de app bancaria -> banco. */
    val BANK_APPS: Map<String, String> = mapOf(
        "com.nequi.MobileApp" to "NEQUI",
        "co.com.bancolombia.personas.superapp" to "BANCOLOMBIA",
        "com.todo1.mobile" to "BANCOLOMBIA",
        "com.bancolombia.bancolombiaapp" to "BANCOLOMBIA",
        "com.davivienda.daviplataapp" to "DAVIPLATA",
        "com.davivienda.daviviendaapp" to "DAVIVIENDA",
        "com.nu.production" to "NU",
        "com.bancodebogota.bancamovil" to "BOGOTA",
        "com.lulobank.app" to "LULO",
        "co.lulobank.app" to "LULO"
    )

    /** Apps de mensajes: sus notificaciones traen los SMS (respaldo si no hay permiso de SMS). */
    val SMS_APPS = setOf(
        "com.google.android.apps.messaging",
        "com.android.mms",
        "com.samsung.android.messaging",
        "com.miui.mms"
    )

    /** Códigos cortos conocidos de SMS bancarios en Colombia. */
    private val SMS_SENDERS: Map<String, String> = mapOf(
        "85540" to "BANCOLOMBIA", "87400" to "BANCOLOMBIA", "85784" to "BANCOLOMBIA", "891333" to "BANCOLOMBIA",
        "890806" to "NEQUI", "85954" to "NEQUI",
        "85264" to "BOGOTA",
        "85327" to "DAVIVIENDA", "85888" to "DAVIVIENDA", "85746" to "DAVIVIENDA", "891000" to "DAVIVIENDA",
        "85255" to "DAVIPLATA", "87718" to "DAVIPLATA",
        "892445" to "BANCOLOMBIA",
        "898115" to "NU"
    )

    /** Remitente que es con seguridad un banco (se aceptan sus avisos aunque no traigan valor). */
    fun isKnownBankSender(sender: String?): Boolean =
        sender != null && SMS_SENDERS.containsKey(sender.filter { it.isLetterOrDigit() })

    fun bankForSender(sender: String?): String? {
        if (sender == null) return null
        val s = sender.filter { it.isLetterOrDigit() }
        SMS_SENDERS[s]?.let { return it }
        val n = Parser.norm(sender)
        return Parser.bankFromText(n)
    }

    fun bankForPackage(pkg: String): String? =
        BANK_APPS[pkg] ?: when {
            pkg.contains("nequi", true) -> "NEQUI"
            pkg.contains("bancolombia", true) -> "BANCOLOMBIA"
            pkg.contains("daviplata", true) -> "DAVIPLATA"
            pkg.contains("davivienda", true) -> "DAVIVIENDA"
            pkg.contains("lulobank", true) -> "LULO"
            pkg.contains("bancodebogota", true) -> "BOGOTA"
            else -> null
        }
}
