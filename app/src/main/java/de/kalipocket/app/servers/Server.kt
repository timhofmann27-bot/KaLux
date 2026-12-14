package de.kalipocket.app.servers

/**
 * Ein gespeicherter SSH-Server. Passwörter speichert die App nicht, danach fragt ssh selbst.
 *
 * Alle Felder landen später in einer Shell-Zeile. Darum lässt [isValid] nur Zeichen zu,
 * die in der Shell harmlos sind, und nichts, was ssh als Option lesen könnte.
 */
data class Server(
    val name: String,
    val user: String,
    val host: String,
    val port: Int = 22,
    /** Privater Schlüssel in Kali, z. B. /root/.ssh/id_ed25519. Leer = ssh wählt selbst. */
    val keyFile: String = "",
) {
    val isValid: Boolean
        get() = name.isNotBlank() && name.none { it.isISOControl() } &&
            user.matches(USER) && host.matches(HOST) && port in 1..65535 &&
            (keyFile.isEmpty() || isValidKeyPath(keyFile))

    /** Anzeige unter dem Namen, z. B. "root@100.64.0.5" oder "tim@pc, Port 2222". */
    val address: String get() = "$user@$host" + if (port == 22) "" else ", Port $port"

    /**
     * Baut den Verbindungsbefehl. [sshInstalled] false installiert vorher den SSH-Client.
     * ServerAliveInterval hält die Verbindung im Mobilfunk und über Tailscale offen.
     */
    fun sshCommand(sshInstalled: Boolean = true): String {
        require(isValid)
        val key = if (keyFile.isEmpty()) "" else " -i $keyFile"
        return ensureClient(sshInstalled) + "ssh -o ServerAliveInterval=30$key -p $port $user@$host"
    }

    /** Hinterlegt den öffentlichen Teil von [privateKey] auf dem Server. Danach geht es ohne Passwort. */
    fun copyIdCommand(privateKey: String, sshInstalled: Boolean = true): String {
        require(isValid && isValidKeyPath(privateKey))
        return ensureClient(sshInstalled) + "ssh-copy-id -i $privateKey.pub -p $port $user@$host"
    }

    companion object {
        private val USER = Regex("[A-Za-z0-9_][A-Za-z0-9._-]*")
        private val HOST = Regex("[A-Za-z0-9:][A-Za-z0-9.:-]*")
        private val KEY_PATH = Regex("(/|~/)[A-Za-z0-9._/-]+")

        /** Absoluter Pfad in Kali (oder mit ~/), nur harmlose Zeichen, kein "..". */
        fun isValidKeyPath(path: String): Boolean =
            path.matches(KEY_PATH) && path.split('/').none { it == ".." } && !path.endsWith("/")

        private fun ensureClient(installed: Boolean) =
            if (installed) "" else "apt update && apt install -y openssh-client && "
    }
}
