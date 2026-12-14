# KaliPocket

Android-App, die Kali Linux ohne Root (proot) in einer eigenen Handy-Oberfläche startet.

**Stand: Meilenstein 1 bis 5:** Handy-Startbildschirm im Vollbild, Kali-Installer, Terminal mit Tabs, Tool-Hilfe mit Karten, Vordergrund-Dienst und Akku-Assistent.

## In Android Studio bauen

1. Android Studio (Ladybug oder neuer) installieren.
2. `File → Open` und diesen Ordner `KaliPocket` wählen.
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

## Technische Hinweise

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
6. ⏳ Grafische Programme (X11) im Vollbild

Nur in eigenen oder ausdrücklich freigegebenen Umgebungen einsetzen.
