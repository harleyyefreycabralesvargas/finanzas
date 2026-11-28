package com.arley.finanzas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arley.finanzas.data.Banks
import com.arley.finanzas.data.CategoryEntity
import com.arley.finanzas.data.ConceptEntity
import com.arley.finanzas.data.TxEntity
import com.arley.finanzas.data.TxStatus
import com.arley.finanzas.data.TxType
import com.arley.finanzas.ui.theme.Transfer
import com.arley.finanzas.ui.theme.Warn
import com.arley.finanzas.ui.theme.expenseColor
import com.arley.finanzas.ui.theme.incomeColor
import com.arley.finanzas.util.Fmt

/** Listas compactas (Ajustes > Personalizar interfaz). */
val LocalCompact = androidx.compose.runtime.staticCompositionLocalOf { false }

fun hexColor(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Gray)

@Composable
fun SectionCard(title: String? = null, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            if (title != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    trailing?.invoke()
                }
                Spacer(Modifier.height(10.dp))
            }
            content()
        }
    }
}

@Composable
fun MonthHeader(month: Fmt.Month, onChange: (Fmt.Month) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        IconButton(onClick = { onChange(month.shift(-1)) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Mes anterior") }
        Text(month.label(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(170.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        IconButton(onClick = { onChange(month.shift(1)) }, enabled = month != Fmt.Month.current()) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Mes siguiente")
        }
    }
}

@Composable
fun CategoryBadge(icon: String, color: Color, size: Int = 40) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center
    ) { Text(icon, fontSize = (size * 0.48).sp) }
}

@Composable
fun BankDot(code: String) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(Banks.color(code))))
}

@Composable
fun amountColor(type: String): Color = when (type) {
    TxType.INCOME -> incomeColor()
    TxType.TRANSFER -> Transfer
    else -> expenseColor()
}

/** Lo importante primero: qué fue la compra (nota o concepto); si no hay, a quién / la categoría. */
fun txTitle(tx: TxEntity, cat: CategoryEntity?, concept: ConceptEntity?): String =
    tx.note?.trim()?.takeIf { it.isNotEmpty() } ?: concept?.name ?: tx.merchant ?: cat?.name ?: "Movimiento"

/** Detalle secundario: comercio/persona (si no es el título), categoría › concepto, banco y hora. */
fun txSubtitle(tx: TxEntity, cat: CategoryEntity?, concept: ConceptEntity?, withTime: Boolean = true): String {
    val title = txTitle(tx, cat, concept)
    return listOfNotNull(
        tx.merchant?.takeIf { it != title },
        cat?.name?.let { n -> concept?.takeIf { it.name != title }?.let { "$n › ${it.name}" } ?: n }?.takeIf { it != title },
        Banks.name(tx.bank),
        if (withTime) Fmt.time(tx.occurredAt) else null
    ).joinToString(" · ")
}

fun amountText(tx: TxEntity): String = when (tx.type) {
    TxType.INCOME -> "+" + Fmt.money(tx.amount)
    TxType.TRANSFER -> "⇄ " + Fmt.money(tx.amount)
    else -> "−" + Fmt.money(tx.amount)
}

@Composable
fun TxRow(tx: TxEntity, cat: CategoryEntity?, concept: ConceptEntity?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick)
            .padding(vertical = if (LocalCompact.current) 3.dp else 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryBadge(cat?.icon ?: "❔", cat?.let { hexColor(it.color) } ?: Color.Gray, if (LocalCompact.current) 30 else 40)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                txTitle(tx, cat, concept).replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                BankDot(tx.bank)
                Spacer(Modifier.width(5.dp))
                Text(txSubtitle(tx, cat, concept), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(amountText(tx), color = amountColor(tx.type), fontWeight = FontWeight.SemiBold)
            if (tx.status == TxStatus.PENDING) {
                Text("Por revisar", style = MaterialTheme.typography.labelSmall, color = Warn)
            }
        }
    }
}

@Composable
fun BudgetBar(spent: Long, budget: Long?, color: Color) {
    if (budget == null || budget <= 0) return
    val frac = (spent.toFloat() / budget).coerceAtLeast(0f)
    val over = frac > 1f
    LinearProgressIndicator(
        progress = { frac.coerceAtMost(1f) },
        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
        color = if (over) MaterialTheme.colorScheme.error else if (frac > 0.85f) Warn else color,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        strokeCap = StrokeCap.Round,
        gapSize = 0.dp,
        drawStopIndicator = {}
    )
}

@Composable
fun Pill(text: String, selected: Boolean, color: Color = MaterialTheme.colorScheme.primary, onClick: () -> Unit) {
    val bg = if (selected) color.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer
    val border = if (selected) color else Color.Transparent
    Text(
        text,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.5.dp, border, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) color else MaterialTheme.colorScheme.onSurface,
        maxLines = 1
    )
}

@Composable
fun EmptyHint(title: String, body: String? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        if (body != null) {
            Spacer(Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}
