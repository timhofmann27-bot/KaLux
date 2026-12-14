package de.kalipocket.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.kalipocket.app.status.OpenPort
import de.kalipocket.app.status.StatusViewModel
import de.kalipocket.app.status.VpnKind
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Eine Zeile: VPN/Tailscale an oder aus, und wie viele Dienste lauschen.
 * Antippen klappt die Liste der offenen Ports auf.
 */
@Composable
fun SecurityStatusBar(modifier: Modifier = Modifier) {
    val vm: StatusViewModel = viewModel()
    var expanded by remember { mutableStateOf(false) }
    val good = MaterialTheme.colorScheme.secondary
    val warn = Color(0xFFFFB547)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    LaunchedEffect(Unit) { vm.autoScanLoop() }

    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { expanded = !expanded }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val vpn = vm.vpn
            Dot(if (vpn.kind == VpnKind.None) muted else good)
            Spacer(Modifier.width(6.dp))
            Text(
                when (vpn.kind) {
                    VpnKind.Tailscale -> "Tailscale an"
                    VpnKind.Other -> "VPN an"
                    VpnKind.None -> "Kein VPN"
                },
                fontSize = 12.sp, color = muted, maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            val ports = vm.ports
            when {
                vm.scanning -> CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp, color = muted)
                ports == null -> Unit
                else -> Dot(if (ports.exposed.isEmpty()) good else warn)
            }
            Spacer(Modifier.width(6.dp))
            Text(
                when {
                    vm.scanning -> "Prüfe Dienste …"
                    ports == null -> "Dienste prüfen"
                    ports.ports.isEmpty() -> "Keine Dienste offen"
                    ports.exposed.isEmpty() -> "${ports.ports.size} nur lokal"
                    else -> "${ports.exposed.size} im Netz erreichbar"
                },
                fontSize = 12.sp, color = muted, maxLines = 1,
            )
        }

        AnimatedVisibility(expanded) {
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val vpn = vm.vpn
                if (vpn.address != null) Text("VPN-Adresse: ${vpn.address}", fontSize = 12.sp, color = muted)
                if (vpn.kind != VpnKind.Tailscale && !vpn.tailscaleInstalled) {
                    Text("Tailscale ist nicht installiert.", fontSize = 12.sp, color = muted)
                }
                val ports = vm.ports
                if (ports != null) {
                    ports.ports.forEach { PortLine(it) }
                    Text(
                        "Geprüft um ${SimpleDateFormat("HH:mm", Locale.GERMANY).format(Date(ports.checkedAt))}" +
                            (if (ports.thorough) ", alle Ports" else ", häufige Ports") +
                            ". Zeigt alle Dienste auf dem Handy, auch von anderen Apps." +
                            (if (vm.autoPaused) " Automatik pausiert, solange im Terminal ein Programm läuft." else ""),
                        fontSize = 11.sp, color = muted,
                    )
                }
                Row {
                    TextButton(onClick = { vm.scan() }, enabled = !vm.scanning) { Text("Jetzt prüfen") }
                    TextButton(onClick = { vm.scan(thorough = true) }, enabled = !vm.scanning) { Text("Alle Ports (langsam)") }
                }
            }
        }
    }
}

@Composable
private fun PortLine(port: OpenPort) {
    val name = port.service?.let { " $it" }.orEmpty()
    val where = if (port.reachableVia.isEmpty()) "nur auf dem Handy" else "im Netz über " + port.reachableVia.joinToString()
    Text(
        "Port ${port.port}$name: $where",
        fontSize = 12.sp,
        color = if (port.reachableVia.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFFFFB547),
    )
}

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
}
