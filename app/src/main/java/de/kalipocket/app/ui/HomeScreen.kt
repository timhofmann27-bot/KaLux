package de.kalipocket.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.kalipocket.app.AppViewModel
import de.kalipocket.app.Screen
import de.kalipocket.app.tools.ToolCategory
import de.kalipocket.app.ui.theme.KaliBlue
import de.kalipocket.app.ui.theme.KaliCyan
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class HomeApp(
    val label: String,
    val icon: ImageVector,
    val color: Color,
    val onClick: () -> Unit,
)

/** Startbildschirm im Handy-Stil: Uhr, App-Raster und Dock. */
@Composable
fun HomeScreen(vm: AppViewModel) {
    val apps = listOf(
        HomeApp("Terminal", Icons.Filled.Terminal, Color(0xFF2B2B2B), { vm.open(Screen.Terminal) }),
        HomeApp("Desktop", Icons.Filled.DesktopWindows, Color(0xFF0E7C86), { vm.open(Screen.Desktop) }),
        HomeApp("Tool-Hilfe", Icons.Filled.MenuBook, KaliBlue, { vm.openTools(null) }),
        HomeApp("Netzwerk", Icons.Filled.Wifi, Color(0xFF7B5CFF), { vm.openTools(ToolCategory.Network) }),
        HomeApp("Web", Icons.Filled.Language, Color(0xFFE8833A), { vm.openTools(ToolCategory.Web) }),
        HomeApp("Passwörter", Icons.Filled.Lock, Color(0xFFD64545), { vm.openTools(ToolCategory.Passwords) }),
        HomeApp("Pakete", Icons.Filled.Download, Color(0xFF1E9E6A), { vm.openTools(ToolCategory.Packages) }),
    )
    val dock = listOf(
        HomeApp("Terminal", Icons.Filled.Terminal, Color(0xFF2B2B2B), { vm.open(Screen.Terminal) }),
        HomeApp("Tools", Icons.Filled.Build, KaliBlue, { vm.openTools(null) }),
        HomeApp("Einstellungen", Icons.Filled.Settings, Color(0xFF4A5468), { vm.open(Screen.Settings) }),
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF0B1A3A), Color(0xFF0B0F19), Color(0xFF06130F)))
            )
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            StatusBar(vm.kaliInstalled)
            Clock()
            Spacer(Modifier.height(24.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                items(apps) { app -> AppIcon(app) }
            }
            Dock(dock)
        }
    }
}

@Composable
private fun StatusBar(installed: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("KaliPocket", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (installed) KaliCyan else Color.Gray))
        Spacer(Modifier.width(6.dp))
        Text(
            if (installed) "Kali bereit" else "Kali nicht installiert",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Clock() {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(10_000) } }
    Column(Modifier.fillMaxWidth().padding(top = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            SimpleDateFormat("HH:mm", Locale.GERMANY).format(now),
            fontSize = 64.sp, fontWeight = FontWeight.Light, color = Color.White,
        )
        Text(
            SimpleDateFormat("EEEE, d. MMMM", Locale.GERMANY).format(now),
            fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AppIcon(app: HomeApp) {
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = app.onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(58.dp).clip(RoundedCornerShape(18.dp))
                .background(app.color),
            contentAlignment = Alignment.Center,
        ) {
            Icon(app.icon, contentDescription = app.label, tint = Color.White, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(app.label, fontSize = 12.sp, color = Color.White, textAlign = TextAlign.Center, maxLines = 1)
    }
}

@Composable
private fun Dock(apps: List<HomeApp>) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 20.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        apps.forEach { app ->
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(app.color)
                    .clickable(onClick = app.onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(app.icon, contentDescription = app.label, tint = Color.White, modifier = Modifier.size(28.dp))
            }
        }
    }
}
