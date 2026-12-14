package de.kalipocket.app.launcher

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings

/**
 * Optionaler Startbildschirm-Modus.
 *
 * Der HOME-Eintrag hängt an einem eigenen activity-alias, der ab Werk aus ist.
 * Solange er aus ist, bietet Android KaliPocket gar nicht als Startbildschirm an.
 * Ausschalten bringt automatisch den bisherigen Startbildschirm zurück.
 */
object LauncherMode {
    private const val ALIAS = "de.kalipocket.app.HomeAlias"

    private fun alias(context: Context) = ComponentName(context.packageName, ALIAS)

    /** Ist der HOME-Eintrag eingeschaltet? */
    fun isEnabled(context: Context): Boolean =
        context.packageManager.getComponentEnabledSetting(alias(context)) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    /** Ist KaliPocket gerade der Standard-Startbildschirm? */
    fun isDefaultHome(context: Context): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
        return info?.activityInfo?.packageName == context.packageName
    }

    /** Schaltet den HOME-Eintrag ein und fragt Android, KaliPocket als Standard zu setzen. */
    fun enable(context: Context) {
        setAlias(context, true)
        chooseDefault(context)
    }

    /** Schaltet den HOME-Eintrag ab. Android nimmt dann wieder den Xiaomi-Startbildschirm. */
    fun disable(context: Context) = setAlias(context, false)

    /** Öffnet die Auswahl des Standard-Startbildschirms. */
    fun chooseDefault(context: Context) {
        val intents = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roles = context.getSystemService(RoleManager::class.java)
                if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME) &&
                    !roles.isRoleHeld(RoleManager.ROLE_HOME)
                ) add(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))
            }
            add(Intent(Settings.ACTION_HOME_SETTINGS))
            add(Intent(Settings.ACTION_SETTINGS))
        }
        for (intent in intents) {
            val i = intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(i) }.isSuccess) return
        }
    }

    private fun setAlias(context: Context, on: Boolean) {
        context.packageManager.setComponentEnabledSetting(
            alias(context),
            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
            PackageManager.DONT_KILL_APP,
        )
    }
}
