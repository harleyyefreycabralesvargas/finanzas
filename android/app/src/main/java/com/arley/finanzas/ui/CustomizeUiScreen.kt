package com.arley.finanzas.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arley.finanzas.data.Accents
import com.arley.finanzas.data.HomeSections
import com.arley.finanzas.data.Tabs
import com.arley.finanzas.data.ThemeMode
import com.arley.finanzas.data.UiSettings

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomizeUiScreen(
    settings: UiSettings,
    onChange: (UiSettings) -> Unit,
    onBack: () -> Unit,
    padding: PaddingValues
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            TextButton(onClick = onBack) { Text("← Volver") }
            Text(
                "Personalizar interfaz",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        // 2. Tema
        item {
            SectionCard("Tema") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(
                        text = "Automático",
                        selected = settings.theme == ThemeMode.SYSTEM,
                        onClick = { onChange(settings.copy(theme = ThemeMode.SYSTEM)) }
                    )
                    Pill(
                        text = "Claro",
                        selected = settings.theme == ThemeMode.LIGHT,
                        onClick = { onChange(settings.copy(theme = ThemeMode.LIGHT)) }
                    )
                    Pill(
                        text = "Oscuro",
                        selected = settings.theme == ThemeMode.DARK,
                        onClick = { onChange(settings.copy(theme = ThemeMode.DARK)) }
                    )
                }
            }
        }

        // 3. Color principal
        item {
            SectionCard("Color principal") {
                run {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Accents.ALL.forEach { accent ->
                            val selected = settings.accent == accent.id
                            val color = Color(accent.light)
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(color)
                                        .border(
                                            width = if (selected) 3.dp else 0.dp,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                            shape = androidx.compose.foundation.shape.CircleShape
                                        )
                                        .clickable { onChange(settings.copy(accent = accent.id)) }
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    accent.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Menú de abajo (tabs)
        item {
            SectionCard("Menú de abajo") {
                Text(
                    "Activa, desactiva y ordena las pestañas. Ajustes siempre está.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                ReorderableList(
                    active = settings.effectiveTabs(),
                    all = Tabs.ALL,
                    label = Tabs::label,
                    isRequired = { it == Tabs.SETTINGS },
                    onNewActive = { newTabs ->
                        val startTab = if (settings.startTab in newTabs) settings.startTab else (newTabs.firstOrNull() ?: Tabs.HOME)
                        onChange(settings.copy(tabs = newTabs, startTab = startTab))
                    }
                )
            }
        }

        // 5. Pestaña al abrir
        item {
            SectionCard("Pestaña al abrir la app") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    settings.effectiveTabs().forEach { t ->
                        Pill(
                            text = Tabs.label(t),
                            selected = settings.effectiveStart() == t,
                            onClick = { onChange(settings.copy(startTab = t)) }
                        )
                    }
                }
            }
        }

        // 6. Pantalla de Inicio (home sections)
        item {
            SectionCard("Pantalla de Inicio") {
                Text(
                    "Activa, desactiva y ordena las secciones. Ninguna es obligatoria.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                ReorderableList(
                    active = settings.homeSections,
                    all = HomeSections.ALL,
                    label = HomeSections::label,
                    isRequired = { false },
                    onNewActive = { newSections -> onChange(settings.copy(homeSections = newSections)) }
                )
            }
        }

        // 7. Más opciones
        item {
            SectionCard("Más opciones") {
                SwitchRow(
                    text = "Mostrar nombres en el menú",
                    checked = settings.showTabLabels,
                    onCheckedChange = { onChange(settings.copy(showTabLabels = it)) }
                )
                Text(
                    "Oculta montos (modo privado): muestra ••• en vez de los valores. Útil si alguien ve tu pantalla.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SwitchRow(
                    text = "Ocultar montos (modo privado)",
                    checked = settings.hideAmounts,
                    onCheckedChange = { onChange(settings.copy(hideAmounts = it)) }
                )
                SwitchRow(
                    text = "Listas compactas",
                    checked = settings.compact,
                    onCheckedChange = { onChange(settings.copy(compact = it)) }
                )
                SwitchRow(
                    text = "Botón flotante Registrar",
                    checked = settings.showFab,
                    onCheckedChange = { onChange(settings.copy(showFab = it)) }
                )
            }
        }

        // 8. Restaurar
        item {
            TextButton(onClick = { onChange(UiSettings()) }) {
                Text("Restaurar valores por defecto")
            }
        }
    }
}

@Composable
private fun SwitchRow(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ReorderableList(
    active: List<String>,
    all: List<String>,
    label: (String) -> String,
    isRequired: (String) -> Boolean,
    onNewActive: (List<String>) -> Unit
) {
    val ordered = active.filter { it in all }.distinct()
    val missing = all.filter { it !in ordered }
    val displayList = ordered + missing

    displayList.forEach { item ->
        val isActive = item in active
        val indexInActive = active.indexOf(item)
        val canMoveUp = isActive && indexInActive > 0 && !isRequired(item)
        val canMoveDown = isActive && indexInActive < active.size - 1 && !isRequired(item) && indexInActive >= 0

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Checkbox(
                checked = isActive,
                onCheckedChange = { checked ->
                    if (checked && item !in active) {
                        val newActive = active.toMutableList()
                        val requiredInActive = newActive.filter { isRequired(it) }.firstOrNull()
                        if (requiredInActive != null && requiredInActive in newActive) {
                            val idx = newActive.indexOf(requiredInActive)
                            newActive.add(idx, item)
                        } else {
                            newActive += item
                        }
                        onNewActive(newActive)
                    } else if (!checked && isActive) {
                        val newActive = active.filter { it != item }
                        onNewActive(newActive)
                    }
                },
                enabled = !isRequired(item)
            )

            Text(
                label(item),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            IconButton(
                onClick = {
                    if (canMoveUp && indexInActive > 0) {
                        val newActive = active.toMutableList()
                        val i = newActive.indexOf(item)
                        val prev = newActive[i - 1]
                        newActive[i - 1] = item
                        newActive[i] = prev
                        onNewActive(newActive)
                    }
                },
                enabled = canMoveUp
            ) {
                Text("▲")
            }

            IconButton(
                onClick = {
                    if (canMoveDown && indexInActive >= 0 && indexInActive < active.size - 1) {
                        val newActive = active.toMutableList()
                        val i = newActive.indexOf(item)
                        val next = newActive[i + 1]
                        newActive[i + 1] = item
                        newActive[i] = next
                        onNewActive(newActive)
                    }
                },
                enabled = canMoveDown
            ) {
                Text("▼")
            }
        }
    }
}
