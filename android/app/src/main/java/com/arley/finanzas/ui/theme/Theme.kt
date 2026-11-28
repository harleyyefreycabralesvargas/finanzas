package com.arley.finanzas.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.arley.finanzas.data.Accents
import com.arley.finanzas.data.ThemeMode

val Income = Color(0xFF16A34A)
val IncomeDark = Color(0xFF4ADE80)
val Expense = Color(0xFFE11D48)
val ExpenseDark = Color(0xFFFB7185)
val Transfer = Color(0xFF6366F1)
val Warn = Color(0xFFF59E0B)

private val Light = lightColorScheme(
    primary = Color(0xFF047857),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF022C22),
    secondary = Color(0xFF4F46E5),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E7FF),
    onSecondaryContainer = Color(0xFF1E1B4B),
    tertiary = Color(0xFFDB2777),
    background = Color(0xFFF3FAF6),
    onBackground = Color(0xFF0B1A14),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0B1A14),
    surfaceVariant = Color(0xFFE3F0EA),
    onSurfaceVariant = Color(0xFF41534B),
    surfaceContainer = Color(0xFFEDF6F1),
    surfaceContainerHigh = Color(0xFFE5F1EB),
    surfaceContainerLow = Color(0xFFF7FCF9),
    outline = Color(0xFF8BA399),
    outlineVariant = Color(0xFFCFE0D8),
    error = Color(0xFFDC2626),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

private val Dark = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF003824),
    primaryContainer = Color(0xFF065F46),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = Color(0xFFA5B4FC),
    onSecondary = Color(0xFF1E1B4B),
    secondaryContainer = Color(0xFF3730A3),
    onSecondaryContainer = Color(0xFFE0E7FF),
    tertiary = Color(0xFFF9A8D4),
    background = Color(0xFF0D1512),
    onBackground = Color(0xFFE1EEE8),
    surface = Color(0xFF131D19),
    onSurface = Color(0xFFE1EEE8),
    surfaceVariant = Color(0xFF22322B),
    onSurfaceVariant = Color(0xFFB5C9C0),
    surfaceContainer = Color(0xFF18231F),
    surfaceContainerHigh = Color(0xFF1E2A25),
    surfaceContainerLow = Color(0xFF111A16),
    outline = Color(0xFF6A8178),
    outlineVariant = Color(0xFF2C3D36),
    error = Color(0xFFF87171),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2)
)

@Composable
fun FinanzasTheme(
    themeMode: String = ThemeMode.SYSTEM,
    accentId: String = "EMERALD",
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        else -> isSystemInDarkTheme()
    }
    val accent = Accents.byId(accentId)
    val base = if (dark) Dark else Light
    // El acento reemplaza el color principal (esmeralda por defecto).
    val scheme = if (accent.id == "EMERALD") base else {
        val c = Color(if (dark) accent.dark else accent.light)
        base.copy(
            primary = c,
            onPrimary = if (dark) Color(0xFF0B0F14) else Color.White,
            primaryContainer = c.copy(alpha = if (dark) 0.35f else 0.16f).compositeOver(base.surface),
            onPrimaryContainer = if (dark) Color.White else Color(0xFF0B0F14)
        )
    }
    MaterialTheme(
        colorScheme = scheme,
        shapes = Shapes(
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp)
        ),
        content = content
    )
}

@Composable
fun incomeColor() = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) IncomeDark else Income

@Composable
fun expenseColor() = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) ExpenseDark else Expense
