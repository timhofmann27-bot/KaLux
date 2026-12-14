package de.kalipocket.app.servers

import java.io.File

/** SSH-Schlüssel im Kali-Ordner /root/.ssh. Liest direkt aus dem Rootfs, ohne Kali zu starten. */
object SshKeys {
    /** Standard-Schlüssel, den KaliPocket anlegt und ssh von selbst benutzt. */
    const val DEFAULT = "/root/.ssh/id_ed25519"

    /** Erzeugt [DEFAULT]. ssh-keygen fragt im Terminal nach einer Passphrase (Enter = keine). */
    const val GENERATE_COMMAND =
        "mkdir -p /root/.ssh && chmod 700 /root/.ssh && ssh-keygen -t ed25519 -C kalipocket -f $DEFAULT"

    fun sshInstalled(rootfs: File): Boolean = File(rootfs, "usr/bin/ssh").exists()

    fun hasDefaultKey(rootfs: File): Boolean = inRootfs(rootfs, "$DEFAULT.pub").isFile

    /** Öffentlicher Teil von [privateKey], zum Kopieren auf einen Server. null, wenn es ihn nicht gibt. */
    fun publicKey(rootfs: File, privateKey: String = DEFAULT): String? =
        runCatching { inRootfs(rootfs, "$privateKey.pub").readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() }

    /** Private Schlüssel in /root/.ssh, erkannt an der passenden .pub-Datei daneben. */
    fun privateKeys(rootfs: File): List<String> =
        inRootfs(rootfs, "/root/.ssh").listFiles().orEmpty()
            .filter { it.isFile && it.name.endsWith(".pub") && File(it.parentFile, it.name.removeSuffix(".pub")).isFile }
            .map { "/root/.ssh/" + it.name.removeSuffix(".pub") }
            .filter(Server::isValidKeyPath)
            .sorted()

    private fun inRootfs(rootfs: File, path: String) =
        File(rootfs, if (path.startsWith("~/")) "root/" + path.removePrefix("~/") else path.removePrefix("/"))
}
