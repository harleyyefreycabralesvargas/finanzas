package com.arley.finanzas.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

private val LEGAL_TABS = listOf(
    "Términos" to "legal/TERMINOS.md",
    "Privacidad" to "legal/PRIVACIDAD.md",
    "Licencia" to "legal/LICENCIA.md"
)

/** Pantalla "Términos, privacidad y licencia": 3 pestañas con los textos de assets/legal. */
@Composable
fun LegalScreen(onBack: () -> Unit, padding: PaddingValues) {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val lines = remember(tab) {
        runCatching { ctx.assets.open(LEGAL_TABS[tab].second).bufferedReader(Charsets.UTF_8).use { it.readText() } }
            .getOrDefault("No se pudo cargar el texto.")
            .lines()
    }
    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Volver") }
            Spacer(Modifier.width(4.dp))
            Text("Términos, privacidad y licencia", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        TabRow(selectedTabIndex = tab) {
            LEGAL_TABS.forEachIndexed { i, (title, _) ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(title) })
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = padding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(lines) { MdLine(it) }
        }
    }
}

/** Render mínimo de Markdown: #/##/### títulos, "- " viñetas, **negrita**, `código` y líneas en blanco como separación. */
@Composable
private fun MdLine(raw: String) {
    val line = raw.trimEnd()
    when {
        line.isBlank() -> Spacer(Modifier.height(4.dp))
        line.startsWith("### ") -> Text(inline(line.removePrefix("### ")), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
        line.startsWith("## ") -> Text(inline(line.removePrefix("## ")), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
        line.startsWith("# ") -> Text(inline(line.removePrefix("# ")), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        line.startsWith("- ") || line.startsWith("* ") -> Row {
            Text("•", Modifier.width(16.dp))
            Text(inline(line.drop(2)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
        else -> Text(inline(line), style = MaterialTheme.typography.bodyMedium)
    }
}

private fun inline(s: String): AnnotatedString = buildAnnotatedString {
    var rest = s.replace("`", "")
    while (rest.isNotEmpty()) {
        val i = rest.indexOf("**")
        val j = if (i >= 0) rest.indexOf("**", i + 2) else -1
        if (i < 0 || j < 0) { append(rest); break }
        append(rest.substring(0, i))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(rest.substring(i + 2, j)) }
        rest = rest.substring(j + 2)
    }
}
