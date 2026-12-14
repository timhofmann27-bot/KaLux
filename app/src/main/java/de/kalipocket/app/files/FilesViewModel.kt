package de.kalipocket.app.files

import android.Manifest
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Environment
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.kalipocket.app.KaliApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Was nach „Kopieren“ oder „Verschieben“ auf das Einfügen wartet. */
data class Clip(val items: List<Place>, val move: Boolean)

/** Geöffnete Textdatei im eingebauten Editor. */
class TextDoc(val place: Place, val original: String) {
    var text by mutableStateOf(original)
    val changed: Boolean get() = text != original
}

/**
 * Zustand des Dateimanagers. Lebt so lange wie die App, damit man beim
 * Zurückkehren im selben Ordner landet.
 */
class FilesViewModel(app: Application) : AndroidViewModel(app) {
    private val kali = app as KaliApp
    val fs = FileSystem(kali.env.rootfs, Environment.getExternalStorageDirectory())

    var place by mutableStateOf(HOME)
        private set
    var entries by mutableStateOf<List<Entry>>(emptyList())
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var showHidden by mutableStateOf(false)
        private set

    /** Ausgewählte Einträge (lange drücken). */
    val selection = mutableStateListOf<Place>()
    var clip by mutableStateOf<Clip?>(null)
        private set
    /** Fortschritt einer laufenden Aktion, null wenn nichts läuft. */
    var busy by mutableStateOf<String?>(null)
        private set
    /** Kurze Rückmeldung für einen Toast. */
    var message by mutableStateOf<String?>(null)
    var doc by mutableStateOf<TextDoc?>(null)
        private set

    private val history = ArrayDeque<Place>()

    fun hasPhoneAccess(context: Context = getApplication()): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED

    /** Öffnet einen Ordner. [remember] = false beim Zurückgehen. */
    fun go(target: Place, remember: Boolean = true) {
        if (remember && target != place) history.addLast(place)
        selection.clear()
        place = target
        refresh()
    }

    /** Wechselt den Speicherort und vergisst den bisherigen Weg. */
    fun switchTo(target: Place) {
        history.clear()
        go(target, remember = false)
    }

    /** Einen Schritt zurück. false, wenn es keinen gibt. */
    fun back(): Boolean {
        when {
            doc != null -> doc = null
            selection.isNotEmpty() -> selection.clear()
            history.isNotEmpty() -> go(history.removeLast(), remember = false)
            else -> return false
        }
        return true
    }

    fun refresh() {
        val target = place
        loading = true
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { fs.list(target, showHidden) } }
            if (target != place) return@launch
            loading = false
            entries = result.getOrDefault(emptyList())
            error = result.exceptionOrNull()?.let {
                if (target.volume == Volume.Phone && !hasPhoneAccess()) "Kein Zugriff auf den Handy-Speicher"
                else it.message ?: "Ordner lässt sich nicht lesen"
            }
            selection.retainAll { sel -> entries.any { it.place == sel } }
        }
    }

    fun toggleHidden() {
        showHidden = !showHidden
        refresh()
    }

    fun toggleSelect(entry: Entry) {
        if (!selection.remove(entry.place)) selection.add(entry.place)
    }

    fun selectAll() {
        selection.clear()
        selection.addAll(entries.map { it.place })
    }

    fun pick(move: Boolean) {
        clip = Clip(selection.toList(), move)
        selection.clear()
        message = "Ziel-Ordner öffnen und „Hier einfügen“ tippen"
    }

    fun cancelClip() { clip = null }

    fun paste() {
        val c = clip ?: return
        val dest = place
        clip = null
        run(if (c.move) "Verschiebe …" else "Kopiere …") { progress ->
            val r = if (c.move) fs.move(c.items, dest, progress) else fs.copy(c.items, dest, progress)
            summary(r, if (c.move) "verschoben" else "kopiert")
        }
    }

    fun delete(items: List<Place>) {
        selection.clear()
        run("Lösche …") {
            val r = fs.delete(items)
            summary(r, "gelöscht")
        }
    }

    fun rename(item: Place, name: String) {
        selection.clear()
        run("Benenne um …") { fs.rename(item, name.trim()); null }
    }

    fun mkdir(name: String) = run("Lege Ordner an …") { fs.mkdir(place, name.trim()); null }

    fun newFile(name: String) {
        val dir = place
        run("Lege Datei an …") {
            val created = fs.createFile(dir, name.trim())
            withContext(Dispatchers.Main) { doc = TextDoc(created, "") }
            null
        }
    }

    /** Öffnet einen Eintrag: Ordner betreten, Text im Editor, alles andere in einer Android-App. */
    fun open(entry: Entry, context: Context) {
        if (entry.broken) { message = "Das Ziel dieser Verknüpfung fehlt"; return }
        if (entry.isDir) { go(entry.place); return }
        val mime = mimeOf(entry.name)
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                if (mime != null && !mime.startsWith("text/") && mime !in TEXT_MIMES) null
                else if (!fs.looksLikeText(entry.place)) null
                else fs.readText(entry.place, MAX_EDIT_BYTES)
                    ?: return@withContext TOO_BIG
            }
            when {
                text === TOO_BIG -> openWith(entry.place, context, mime ?: "text/plain")
                text != null -> doc = TextDoc(entry.place, text)
                else -> openWith(entry.place, context, mime ?: "*/*")
            }
        }
    }

    /** Übergibt die Datei an eine andere App („Öffnen mit“). */
    fun openWith(item: Place, context: Context, mime: String = mimeOf(item.name) ?: "*/*") {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uriOf(item, context), mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        startChooser(context, intent, "Öffnen mit")
    }

    fun share(items: List<Place>, context: Context) {
        val files = items.filter { !fs.isDirectory(it) }
        if (files.isEmpty()) { message = "Ordner lassen sich nicht teilen"; return }
        val uris = ArrayList(files.map { uriOf(it, context) })
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0]).setType(mimeOf(files[0].name) ?: "*/*")
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris).setType("*/*")
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startChooser(context, intent, "Teilen")
    }

    /** Speichert die offene Datei. Mit [close] wird der Editor danach geschlossen. */
    fun saveDoc(close: Boolean = false) {
        val d = doc ?: return
        val text = d.text
        run("Speichere …") {
            fs.writeText(d.place, text)
            withContext(Dispatchers.Main) {
                if (doc === d) doc = if (close) null else TextDoc(d.place, text)
            }
            "Gespeichert"
        }
    }

    fun closeDoc() { doc = null }

    /** Befehl, der im Terminal in [dir] wechselt. */
    fun cdCommand(dir: Place) = "cd " + FileSystem.shellQuote(dir.kaliPath)

    /** Befehl, der [file] im Terminal mit nano öffnet. */
    fun editCommand(file: Place) = "nano " + FileSystem.shellQuote(file.kaliPath)

    private fun run(label: String, block: suspend (progress: (String) -> Unit) -> String?) {
        if (busy != null) return
        busy = label
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { block { p -> busy = "$label $p" } }
            }
            busy = null
            message = result.getOrElse { it.message ?: "Fehler" }
            refresh()
        }
    }

    private fun summary(r: OpResult, verb: String): String {
        val total = r.done + r.failed
        return buildString {
            append(if (r.failed == 0) "$total ${if (total == 1) "Eintrag" else "Einträge"} $verb" else "${r.done} von $total $verb, ${r.failed} ging nicht")
            if (r.skipped > 0) append(" (${r.skipped} übersprungen)")
        }
    }

    private fun uriOf(item: Place, context: Context) =
        FileProvider.getUriForFile(context, context.packageName + ".files", fs.hostOf(item))

    private fun startChooser(context: Context, intent: Intent, title: String) {
        try {
            context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            message = "Keine App gefunden, die das öffnen kann"
        } catch (e: IllegalArgumentException) {
            message = "Diese Datei lässt sich nicht weitergeben"
        }
    }

    companion object {
        val HOME = Place(Volume.Kali, "/root")
        val PHONE = Place(Volume.Phone, "/")
        val DOWNLOADS = Place(Volume.Phone, "/Download")
        const val MAX_EDIT_BYTES = 512 * 1024
        private const val TOO_BIG = "\u0000too-big"
        private val TEXT_MIMES = setOf(
            "application/json", "application/xml", "application/javascript", "application/x-sh",
            "application/x-shellscript", "application/x-python", "application/yaml", "application/toml",
        )

        fun mimeOf(name: String): String? {
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext.isEmpty()) return null
            return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        }
    }
}
