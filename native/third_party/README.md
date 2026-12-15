# Fremdquellen für proot

Diese Ordner enthalten unveränderte Kopien der Quellpakete, die `native/build-proot.sh`
mit dem Android NDK übersetzt. Sie liegen im Repo, damit der Build ohne Netzwerk läuft
und der komplette Quellcode im Quell-Tarball für F-Droid enthalten ist.

| Ordner | Projekt | Version | Quelle | Lizenz |
| --- | --- | --- | --- | --- |
| `proot/` | Termux-proot | 5.1.107.105 | https://github.com/termux/proot/archive/refs/tags/v5.1.107.105.tar.gz | GPL-2.0-or-later (`COPYING`) |
| `talloc/` | Samba talloc | 2.5.0 | https://www.samba.org/ftp/talloc/talloc-2.5.0.tar.gz | LGPL-3.0-or-later (`LICENSE`) |
| `libandroid-shmem/` | Termux libandroid-shmem | 0.7 | https://github.com/termux/libandroid-shmem/archive/refs/tags/v0.7.tar.gz | BSD-2-Clause (`LICENSE`) |

Prüfsummen der Original-Tarballs (SHA-256):

- proot: `48430ffaf43d5454912119b621046230f67fba538e914fdb8d993a9e986a585d`
- talloc: `912afa237510ae542a7733998eb18a12bcda35ab6729c8e2ddb43e8d0ebab007`
- libandroid-shmem: `1e5ff8459bc0a8c229dd8a94b27d119987e09ef3414331c2b5ebfff20b98e867`

Der Build patcht die Kopien zur Laufzeit in einem Arbeitsordner unter `app/build/`; diese
Dateien hier bleiben unverändert. Beim Aktualisieren einer Version den Ordner durch den
entpackten Tarball ersetzen (oberste Ebene entfernen), `native/build-proot.sh` anpassen
und die Prüfsumme hier aktualisieren.
