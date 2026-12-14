package de.kalipocket.app.servers

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import de.kalipocket.app.KaliApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Was KaliPocket über SSH in Kali weiß. Wird beim Öffnen des Bildschirms neu gelesen. */
data class SshInfo(
    val clientInstalled: Boolean = true,
    /** Öffentlicher Teil des Standard-Schlüssels, null wenn es keinen gibt. */
    val publicKey: String? = null,
    val privateKeys: List<String> = emptyList(),
)

class ServersViewModel(app: Application) : AndroidViewModel(app) {
    private val rootfs = (app as KaliApp).env.rootfs
    private val store = ServerStore(app)

    var servers by mutableStateOf(store.load())
        private set
    var ssh by mutableStateOf(SshInfo())
        private set

    suspend fun refresh() {
        ssh = withContext(Dispatchers.IO) {
            SshInfo(SshKeys.sshInstalled(rootfs), SshKeys.publicKey(rootfs), SshKeys.privateKeys(rootfs))
        }
    }

    /** Speichert [server] neu oder ersetzt [replacing]. */
    fun save(server: Server, replacing: Server? = null) {
        if (!server.isValid) return
        val index = replacing?.let(servers::indexOf) ?: -1
        update(if (index >= 0) servers.toMutableList().also { it[index] = server } else servers + server)
    }

    fun remove(server: Server) = update(servers - server)

    private fun update(list: List<Server>) {
        servers = list
        store.save(list)
    }
}
