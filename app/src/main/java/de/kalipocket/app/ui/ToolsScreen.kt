package de.kalipocket.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.kalipocket.app.AppViewModel
import de.kalipocket.app.tools.Tool
import de.kalipocket.app.tools.ToolCatalog
import de.kalipocket.app.tools.ToolCategory
import de.kalipocket.app.tools.ToolExample

/** Tool-Hilfe: Karten mit Erklärung, Installation und Beispielen fürs Terminal. */
@Composable
fun ToolsScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.refreshPackages() }
    var openTool by rememberSaveable { mutableStateOf<String?>(null) }
    val category = vm.toolCategory
    val tools = ToolCatalog.tools.filter { category == null || it.category == category }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        Row(Modifier.fillMaxWidth().padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
            Text("Tool-Hilfe", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(category == null, { vm.toolCategory = null }, { Text("Alle") })
            ToolCategory.entries.forEach { c ->
                FilterChip(category == c, { vm.toolCategory = c }, { Text(c.label) })
            }
        }
        if (category != ToolCategory.Packages) {
            OutlinedTextField(
                value = vm.toolTarget,
                onValueChange = { vm.toolTarget = it },
                label = { Text("Ziel (IP-Adresse oder Domain)") },
                supportingText = { Text("Nur eigene oder ausdrücklich freigegebene Ziele testen.") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(tools, key = { it.name }) { tool ->
                ToolCard(
                    tool = tool,
                    installed = vm.packages?.containsAll(tool.packages),
                    expanded = openTool == tool.name,
                    target = vm.toolTarget,
                    onToggle = { openTool = if (openTool == tool.name) null else tool.name },
                    onInstall = { vm.runInTerminal(tool.installCommand, execute = true) },
                    onExample = { vm.runInTerminal(it, execute = false) },
                )
            }
        }
    }
}

/** [installed] ist null, solange der Paketstatus noch gelesen wird. */
@Composable
private fun ToolCard(
    tool: Tool,
    installed: Boolean?,
    expanded: Boolean,
    target: String,
    onToggle: () -> Unit,
    onInstall: () -> Unit,
    onExample: (String) -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tool.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (installed != null) {
                    Text(
                        if (installed) "✓ installiert" else "nicht installiert",
                        fontSize = 12.sp,
                        color = if (installed) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(tool.summary, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (expanded) {
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                tool.note?.let { Text("Hinweis: $it", fontSize = 13.sp) }
                if (installed == false) {
                    Button(onClick = onInstall, modifier = Modifier.fillMaxWidth()) { Text("Installieren") }
                }
                tool.examples.forEach { Example(it, target, onExample) }
            }
        }
    }
}

@Composable
private fun Example(example: ToolExample, target: String, onSend: (String) -> Unit) {
    val command = example.commandFor(target)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.background)
            .padding(start = 12.dp, top = 10.dp, end = 4.dp),
    ) {
        Text(example.title, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(command, fontSize = 13.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.secondary)
        TextButton(onClick = { onSend(command) }, modifier = Modifier.align(Alignment.End)) { Text("Ins Terminal") }
    }
}
