package de.kalipocket.app.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import java.text.Collator
import java.util.Locale

/** Eine startbare Android-App. */
data class AndroidApp(val label: String, val packageName: String, val activity: String) {
    val component get() = ComponentName(packageName, activity)
}

/** Liest alle Apps, die im Android-Startbildschirm auftauchen, alphabetisch sortiert. */
fun loadAndroidApps(context: Context): List<AndroidApp> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val collator = Collator.getInstance(Locale.getDefault())
    return pm.queryIntentActivities(intent, 0)
        .asSequence()
        .filter { it.activityInfo.packageName != context.packageName }
        .map {
            AndroidApp(
                label = it.loadLabel(pm).toString().trim(),
                packageName = it.activityInfo.packageName,
                activity = it.activityInfo.name,
            )
        }
        .distinctBy { it.component }
        .sortedWith { a, b -> collator.compare(a.label, b.label) }
        .toList()
}

/**
 * Filtert nach [query]: Treffer am Wortanfang zuerst, dann Treffer irgendwo im Namen.
 * Groß- und Kleinschreibung und Akzente spielen keine Rolle.
 */
fun filterApps(apps: List<AndroidApp>, query: String): List<AndroidApp> {
    val q = normalize(query.trim())
    if (q.isEmpty()) return apps
    val starts = mutableListOf<AndroidApp>()
    val contains = mutableListOf<AndroidApp>()
    for (app in apps) {
        val name = normalize(app.label)
        when {
            name.startsWith(q) || name.split(' ').any { it.startsWith(q) } -> starts += app
            name.contains(q) -> contains += app
        }
    }
    return starts + contains
}

private fun normalize(s: String) =
    java.text.Normalizer.normalize(s.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")

fun launchApp(context: Context, app: AndroidApp): Boolean {
    val intent = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setComponent(app.component)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    return runCatching { context.startActivity(intent) }.isSuccess
}

fun openAppInfo(context: Context, app: AndroidApp) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}


/** Hält geladene App-Icons im Speicher, damit die Liste beim Scrollen flüssig bleibt. */
object AppIcons {
    private const val SIZE_PX = 144
    private val cache = android.util.LruCache<String, android.graphics.Bitmap>(400)

    fun cached(app: AndroidApp): android.graphics.Bitmap? = cache.get(app.component.flattenToString())

    /** Lädt das Icon. Langsam, daher nicht im Haupt-Thread aufrufen. */
    fun load(context: Context, app: AndroidApp): android.graphics.Bitmap? {
        cached(app)?.let { return it }
        val drawable = runCatching { context.packageManager.getActivityIcon(app.component) }.getOrNull() ?: return null
        val bitmap = runCatching {
            val bmp = android.graphics.Bitmap.createBitmap(SIZE_PX, SIZE_PX, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            drawable.setBounds(0, 0, SIZE_PX, SIZE_PX)
            drawable.draw(canvas)
            bmp
        }.getOrNull() ?: return null
        cache.put(app.component.flattenToString(), bitmap)
        return bitmap
    }
}

/** Liest eine einzelne App, z. B. eine angeheftete. Null, wenn sie nicht mehr installiert ist. */
fun loadAndroidApp(context: Context, component: ComponentName): AndroidApp? = runCatching {
    val pm = context.packageManager
    val info = pm.getActivityInfo(component, 0)
    AndroidApp(info.loadLabel(pm).toString().trim(), component.packageName, component.className)
}.getOrNull()
