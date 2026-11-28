package com.arley.finanzas.data

import kotlinx.serialization.Serializable

/** Qué hacer con un movimiento detectado. */
object AlertMode {
    /** Aviso con botones para registrar u omitir. */
    const val ASK = "ASK"
    /** Registrar solo si la app ya conoce ese comercio/llave; si no, preguntar. */
    const val AUTO_KNOWN = "AUTO_KNOWN"
    /** Registrar siempre con la categoría sugerida (se puede cambiar después). */
    const val AUTO_ALL = "AUTO_ALL"
    /** Sin aviso: queda guardado en "Revisar". */
    const val SILENT = "SILENT"
}

/** Qué hacer con movimientos por debajo del monto mínimo. */
object BelowMin {
    const val SILENT = "SILENT"
    const val IGNORE = "IGNORE"
    const val AUTO = "AUTO"
}

/** Cómo le llegan las alertas al usuario. Se guarda como JSON en DataStore. */
@Serializable
data class AlertSettings(
    /** Bancos de los que se detectan movimientos. */
    val enabledBanks: Set<String> = setOf("NEQUI", "BANCOLOMBIA", "DAVIPLATA", "DAVIVIENDA", "NU", "LULO", "BOGOTA"),
    /** Avisar por tipo (si es false, el movimiento queda en "Revisar" sin aviso). */
    val notifyExpense: Boolean = true,
    val notifyIncome: Boolean = true,
    val notifyTransfer: Boolean = true,
    /** Ver [AlertMode]. */
    val mode: String = AlertMode.ASK,
    /** Si se registró solo, mostrar un aviso informativo "Registrado: …" con opción de cambiarlo. */
    val notifyAutoRegistered: Boolean = true,
    /** Montos menores a este valor (0 = sin mínimo) siguen [belowMinAction]. */
    val minAmount: Long = 0,
    /** Ver [BelowMin]. */
    val belowMinAction: String = BelowMin.SILENT,
    /** Horario silencioso: los avisos llegan sin sonido ni vibración. Minutos desde medianoche. */
    val quietEnabled: Boolean = false,
    val quietFrom: Int = 22 * 60,
    val quietTo: Int = 7 * 60,
    /** Aviso emergente (encima de la pantalla) o discreto (solo en la barra). */
    val popup: Boolean = true,
    /** En la pantalla bloqueada ocultar monto y comercio. */
    val hideOnLockScreen: Boolean = false,
    /** Botones del aviso. */
    val showConfirmButton: Boolean = true,
    val showPickButton: Boolean = true,
    val showSkipButton: Boolean = true,
    /** Incluir el mensaje original del banco al expandir el aviso. */
    val includeOriginal: Boolean = true,
    /** Recordatorio diario si hay movimientos por revisar. */
    val dailyReminder: Boolean = false,
    val reminderHour: Int = 20,
    /** Qué detectar: NORMAL (solo bancos) | AMPLIO (+ apps, tiendas, recibos; sin publicidad) | TODO. Ver BroadParser.Level. */
    val detectLevel: String = "AMPLIO"
)

object Tabs {
    const val HOME = "HOME"
    const val MOVES = "MOVES"
    const val REVIEW = "REVIEW"
    const val HABITS = "HABITS"
    const val CATEGORIES = "CATEGORIES"
    const val SETTINGS = "SETTINGS"
    val ALL = listOf(HOME, HABITS, MOVES, REVIEW, CATEGORIES, SETTINGS)

    fun label(t: String) = when (t) {
        HOME -> "Inicio"
        MOVES -> "Movimientos"
        REVIEW -> "Revisar"
        HABITS -> "Frecuentes"
        CATEGORIES -> "Categorías"
        else -> "Ajustes"
    }
}

object HomeSections {
    const val BALANCES = "BALANCES"
    const val SUMMARY = "SUMMARY"
    const val ALERTS = "ALERTS"
    const val CATEGORIES = "CATEGORIES"
    const val BANKS = "BANKS"
    const val RECENT = "RECENT"
    /** BANKS ("Por banco") se unió a BALANCES ("Tus bancos"); se ignora si quedó guardado. */
    val ALL = listOf(BALANCES, SUMMARY, ALERTS, CATEGORIES, RECENT)

    fun label(s: String) = when (s) {
        BALANCES -> "Tus bancos (saldo y movimientos)"
        SUMMARY -> "Resumen del mes"
        ALERTS -> "Avisos (por revisar / configuración)"
        CATEGORIES -> "Gastos por categoría"
        BANKS -> "Por banco"
        else -> "Últimos movimientos"
    }
}

object ThemeMode {
    const val SYSTEM = "SYSTEM"
    const val LIGHT = "LIGHT"
    const val DARK = "DARK"
}

/** Colores de acento disponibles: id -> (nombre, color claro, color oscuro). */
object Accents {
    data class Accent(val id: String, val name: String, val light: Long, val dark: Long)

    val ALL = listOf(
        Accent("EMERALD", "Esmeralda", 0xFF047857, 0xFF34D399),
        Accent("INDIGO", "Índigo", 0xFF4338CA, 0xFFA5B4FC),
        Accent("SKY", "Cielo", 0xFF0369A1, 0xFF7DD3FC),
        Accent("VIOLET", "Violeta", 0xFF6D28D9, 0xFFC4B5FD),
        Accent("ROSE", "Rosa", 0xFFBE123C, 0xFFFDA4AF),
        Accent("AMBER", "Ámbar", 0xFFB45309, 0xFFFCD34D),
        Accent("SLATE", "Grafito", 0xFF334155, 0xFFCBD5E1)
    )

    fun byId(id: String) = ALL.firstOrNull { it.id == id } ?: ALL.first()
}

/** Apariencia y menú. Se guarda como JSON en DataStore. */
@Serializable
data class UiSettings(
    /** Pestañas visibles en orden. "SETTINGS" siempre está (se agrega al final si falta). */
    val tabs: List<String> = Tabs.ALL,
    val startTab: String = Tabs.HOME,
    val showTabLabels: Boolean = true,
    /** Ver [ThemeMode]. */
    val theme: String = ThemeMode.SYSTEM,
    /** Ver [Accents]. */
    val accent: String = "EMERALD",
    /** Secciones del Inicio visibles en orden. */
    val homeSections: List<String> = HomeSections.ALL,
    /** Mostrar "•••" en vez de montos (tocar el ojo para verlos). */
    val hideAmounts: Boolean = false,
    /** Listas más apretadas. */
    val compact: Boolean = false,
    /** Botón flotante "Registrar". */
    val showFab: Boolean = true
) {
    /** Pestañas normalizadas: sin duplicados, solo conocidas, con Ajustes siempre presente. */
    fun effectiveTabs(): List<String> {
        val t = tabs.filter { it in Tabs.ALL }.distinct().toMutableList()
        if (Tabs.SETTINGS !in t) t += Tabs.SETTINGS
        return t
    }

    fun effectiveStart(): String = startTab.takeIf { it in effectiveTabs() } ?: effectiveTabs().first()
}
