# Hexdeck

Android-App, die Kali Linux ohne Root (proot) in einer eigenen Handy-Oberfläche startet.

> Hexdeck ist ein inoffizielles Projekt und steht in keiner Verbindung zu OffSec.
> Kali Linux™ ist eine Marke von OffSec. Hexdeck lädt das öffentliche Kali-Rootfs herunter und startet es.

**Stand: Meilenstein 1 bis 5:** Handy-Startbildschirm im Vollbild, Kali-Installer, Terminal mit Tabs, Tool-Hilfe mit Karten, Vordergrund-Dienst und Akku-Assistent.

## In Android Studio bauen

1. Android Studio (Ladybug oder neuer) installieren.
2. `File → Open` und diesen Projektordner wählen.
3. Gradle-Sync abwarten. Fehlendes SDK (API 35) installiert Android Studio auf Nachfrage.
4. Handy per USB verbinden (Entwickleroptionen → USB-Debugging an; bei Xiaomi zusätzlich
   **„Über USB installieren“** aktivieren).
5. Oben das Gerät wählen und auf **Run ▶** klicken.

Beim ersten Build lädt Gradle automatisch **proot**, **libtalloc** und **libandroid-shmem** (aarch64) aus dem
Termux-Paketarchiv nach `app/src/main/jniLibs/arm64-v8a/`.

### proot manuell einfügen (falls der automatische Download scheitert)

Von https://packages.termux.dev/apt/termux-main/pool/main/ die `.deb`-Dateien für
`proot`, `libtalloc` und `libandroid-shmem` (aarch64) laden, entpacken (z. B. mit 7-Zip: `.deb` → `data.tar.xz`) und so ablegen:

| Datei im Paket | Ablegen als |
|---|---|
| `.../usr/bin/proot` | `app/src/main/jniLibs/arm64-v8a/libproot.so` |
| `.../usr/libexec/proot/loader` | `app/src/main/jniLibs/arm64-v8a/libproot-loader.so` |
| `.../usr/libexec/proot/loader32` | `app/src/main/jniLibs/arm64-v8a/libproot-loader32.so` |
| `.../usr/lib/libtalloc.so.2` | `app/src/main/jniLibs/arm64-v8a/libtalloc.so` |
| `.../usr/lib/libandroid-shmem.so` | `app/src/main/jniLibs/arm64-v8a/libandroid-shmem.so` |

## Testen (Meilenstein 2)

1. App öffnen → **Kali installieren** (ca. 150 MB über WLAN, Entpacken dauert einige Minuten).
2. **Terminal** öffnen → `cat /etc/os-release` sollte *Kali GNU/Linux Rolling* zeigen.
3. `apt update` testen, danach z. B. `apt install -y nmap` und `nmap --version`.

## Pakete

**Pakete** zeigt vorne drei fertige Sammlungen: gängigste Tools, Standardpaket und alles.
Darunter führt **Erweiterte Einstellungen** zu apt und den einzelnen Tools.
So ist die App grundsätzlich aufgebaut: vorne das Standardvorgehen, alles Weitere unter „Erweitert“.

## Desktop für grafische Programme (Meilenstein 6)

1. **Desktop** öffnen → **Einrichten** installiert Grafikserver und Fensterverwaltung im Terminal.
2. Zurück zum **Desktop** → **Desktop starten** → Programm aus der Liste antippen.
3. Weitere Programme kommen per apt dazu, z. B. `apt install -y firefox-esr`, und stehen danach in der Liste.
4. OpenCode und OpenClaw lassen sich beim Einrichten anhaken oder später in der Programmliste installieren (über npm).
   OpenClaw passt die App dabei an Android an, weil dem Kernel `/proc/self/ns/pid` fehlt und es sich sonst selbst aussperrt.
   Das Symbol von OpenClaw startet auch dessen Hintergrunddienst (Gateway), falls er nicht läuft.
   Beide starten in einem Terminalfenster.

Das Finger- oder Maussymbol in der oberen Leiste wechselt den Touch-Modus, die Wahl bleibt gespeichert:

- **Touch:** Tippen = Klick an der Stelle, Wischen = scrollen.
- **Trackpad:** Wischen = Mauszeiger bewegen, Tippen = Klick an der Zeigerstelle, doppelt tippen = Klick und Tastatur öffnen, zwei Finger = scrollen.

In beiden Modi: lange drücken = Rechtsklick, lange drücken und ziehen = ziehen mit gedrückter linker Taste.
**FENSTER** wechselt zwischen offenen Programmen. Das Vollbild verlässt die Zurück-Geste.
Grafische Programme aus dem Terminal erscheinen ebenfalls auf dem Desktop, solange er läuft.

## Sicherheit

- **Sicherheitsknopf** (Schild): Nach einer Rückfrage beendet er alle Terminals, den Desktop und alle Prozesse in Kali,
  verschließt den Tresor, löscht den Befehlsverlauf (bash, zsh, Python, Metasploit und weitere) und leert die Zwischenablage.
- **Statusleiste:** zeigt, ob Tailscale oder ein anderes VPN an ist, und auf Tipp, welche Ports auf dem Handy lauschen und ob sie
  über WLAN, Mobilfunk oder Tailscale erreichbar sind. Android verbietet Apps seit Version 10 das Lesen von `/proc/net`
  (darum zeigen `ss` und `netstat` in Kali nichts). Die App klopft deshalb kurz an die Ports an.
  Standard: alle 30 Sekunden, solange die Leiste sichtbar ist (einstellbar in den Einstellungen, auch „Nur auf Tipp“).
  Die Probe kann einen Listener beenden, der nur eine Verbindung annimmt (z. B. `nc -l`). Deshalb pausiert die Automatik,
  solange in einem Terminal ein Programm im Vordergrund läuft.
- **Tresor:** ein verschlüsselter Ordner `/root/Tresor`, der sich nur mit einer PIN (mindestens 6 Ziffern) öffnet.
  Verschlüsselt mit Google Tink (HPKE mit X25519 und Streaming-AES-256-GCM). Der private Schlüssel ist mit der PIN (PBKDF2)
  und zusätzlich mit einem Schlüssel im Android-Schlüsselspeicher geschützt, eine kopierte Tresor-Datei lässt sich also
  außerhalb des Handys nicht durch Probieren knacken. Nach 5 falschen PINs wachsen die Wartezeiten bis 1 Stunde.
  Verschließen braucht keine PIN: Der Tresor schließt sich nach 10 Minuten im Hintergrund, beim Sicherheitsknopf und nach
  jedem Neustart der App. Der verschlüsselte Inhalt liegt außerhalb von Kali und übersteht eine Neuinstallation.
  PIN vergessen heißt: Inhalt verloren.

## Technische Hinweise

- **Desktop:** Xvnc und Openbox laufen in Kali, die App zeigt das Bild mit einem eigenen kleinen VNC-Client.
  Die Verbindung ist ein Unix-Socket im App-Speicher, es ist kein Netzwerk-Port offen.
  Ausgaben und Fehler der Programme stehen in `/tmp/kalipocket-desktop.log`.
- **Firefox** läuft ohne seine Sandbox, weil sie sich nicht mit proot verträgt (Tabs stürzen sonst ab).
  Nicht zum normalen Surfen oder für Logins benutzen. Eine Hardware-Beschleunigung gibt es nicht.

- **targetSdk 28** ist Absicht: Ab 29 dürfen Apps keine Programme aus ihrem Speicher
  ausführen, und proot braucht das. Termux macht es genauso. Die App kommt deshalb nicht in den
  Play Store, als APK funktioniert sie.
- Nur **arm64** (Xiaomi 14 Ultra und alle aktuellen Handys).
- Ohne Root gehen keine WLAN-Monitor-Mode- oder Injection-Angriffe. nmap nur mit `-sT` (kein SYN-Scan).

## Meilensteine

1. ✅ Grundgerüst, Vollbild, Handy-Startbildschirm
2. ✅ Kali-Installer (proot, Rootfs minimal arm64)
3. ✅ Echtes Terminal (Tastatur-Zusatzleiste, Farben, Tabs, interaktive Programme)
4. ✅ Tool-Hilfe mit Karten, Beispielen und „Ins Terminal“-Knopf
5. ✅ Stabilität: Vordergrund-Dienst und HyperOS-Akku-Assistent
6. ⏳ Grafische Programme (X11) im Vollbild: im Emulator getestet, Test auf dem Handy steht aus

Nur in eigenen oder ausdrücklich freigegebenen Umgebungen einsetzen.
