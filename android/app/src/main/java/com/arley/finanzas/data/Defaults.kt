package com.arley.finanzas.data

/** Mismos ids que server/lib/defaults.ts. updatedAt = 0 para que cualquier edición gane. */
object Defaults {
    val CATEGORIES: List<CategoryEntity> = listOf(
        c("c-mercado", "Mercado", "🛒", "#22C55E", TxType.EXPENSE),
        c("c-comida", "Comida y restaurantes", "🍔", "#F97316", TxType.EXPENSE),
        c("c-transporte", "Transporte", "🚗", "#3B82F6", TxType.EXPENSE),
        c("c-hogar", "Hogar y arriendo", "🏠", "#A855F7", TxType.EXPENSE),
        c("c-servicios", "Servicios públicos", "💡", "#EAB308", TxType.EXPENSE),
        c("c-celular", "Celular e internet", "📱", "#06B6D4", TxType.EXPENSE),
        c("c-salud", "Salud", "💊", "#EF4444", TxType.EXPENSE),
        c("c-entretenimiento", "Entretenimiento", "🎬", "#EC4899", TxType.EXPENSE),
        c("c-suscripciones", "Suscripciones", "🔁", "#8B5CF6", TxType.EXPENSE),
        c("c-personal", "Ropa y cuidado personal", "👕", "#14B8A6", TxType.EXPENSE),
        c("c-educacion", "Educación", "📚", "#0EA5E9", TxType.EXPENSE),
        c("c-deudas", "Deudas y créditos", "💳", "#DC2626", TxType.EXPENSE),
        c("c-familia", "Familia", "👪", "#F59E0B", TxType.EXPENSE),
        c("c-otros-gasto", "Otros gastos", "📦", "#94A3B8", TxType.EXPENSE),
        c("c-salario", "Salario", "💼", "#10B981", TxType.INCOME),
        c("c-ingreso-extra", "Ingresos extra", "💰", "#84CC16", TxType.INCOME),
        c("c-otros-ingreso", "Otros ingresos", "📥", "#64748B", TxType.INCOME),
        c("c-entre-cuentas", "Entre mis cuentas", "🔄", "#6366F1", TxType.TRANSFER)
    ).mapIndexed { i, e -> e.copy(sort = i) }

    const val OWN_TRANSFER = "c-entre-cuentas"
    const val OTHER_EXPENSE = "c-otros-gasto"
    const val OTHER_INCOME = "c-otros-ingreso"

    private fun c(id: String, name: String, icon: String, color: String, kind: String) =
        CategoryEntity(id = id, name = name, icon = icon, color = color, kind = kind, updatedAt = 0, dirty = false)

    /** Paleta para categorías nuevas. */
    val COLORS = listOf(
        "#22C55E", "#F97316", "#3B82F6", "#A855F7", "#EAB308", "#06B6D4", "#EF4444", "#EC4899",
        "#8B5CF6", "#14B8A6", "#0EA5E9", "#DC2626", "#F59E0B", "#84CC16", "#6366F1", "#94A3B8"
    )
    val ICONS = listOf(
        "🛒", "🍔", "☕", "🍺", "🚗", "🛵", "⛽", "🚌", "🏠", "💡", "📱", "💊", "🏥", "🎬", "🎮", "🎁",
        "👕", "💇", "📚", "💳", "👪", "🐶", "✈️", "🏋️", "💼", "💰", "📈", "🧾", "🔧", "⛪", "❤️", "📦"
    )
}

/** Bancos/billeteras soportados. */
data class Bank(val code: String, val name: String, val color: Long)

object Banks {
    val ALL = listOf(
        Bank("NEQUI", "Nequi", 0xFFDA0081),
        Bank("BANCOLOMBIA", "Bancolombia", 0xFFFDDA24),
        Bank("DAVIPLATA", "Daviplata", 0xFFE30613),
        Bank("DAVIVIENDA", "Davivienda", 0xFFB3001B),
        Bank("NU", "Nu", 0xFF820AD1),
        Bank("LULO", "Lulo Bank", 0xFFC8F31D),
        Bank("BOGOTA", "Banco de Bogotá", 0xFF3B82F6),
        Bank("EFECTIVO", "Efectivo", 0xFF22C55E),
        Bank("OTRO", "Otro", 0xFF94A3B8)
    )

    fun name(code: String): String = ALL.firstOrNull { it.code == code }?.name ?: code
    fun color(code: String): Long = ALL.firstOrNull { it.code == code }?.color ?: 0xFF94A3B8
}
