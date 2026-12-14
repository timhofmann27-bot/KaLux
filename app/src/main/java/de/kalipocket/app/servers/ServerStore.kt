package de.kalipocket.app.servers

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Speichert die Serverliste im privaten App-Speicher. Passwörter kommen hier nie hinein. */
class ServerStore(context: Context) {
    private val prefs = context.getSharedPreferences("servers", Context.MODE_PRIVATE)

    fun load(): List<Server> = runCatching {
        val array = JSONArray(prefs.getString(KEY, "[]"))
        List(array.length()) { i ->
            array.getJSONObject(i).run {
                Server(getString("name"), getString("user"), getString("host"), optInt("port", 22), optString("key", ""))
            }
        }.filter { it.isValid }
    }.getOrDefault(emptyList())

    fun save(servers: List<Server>) {
        val array = JSONArray()
        servers.forEach {
            array.put(
                JSONObject().put("name", it.name).put("user", it.user).put("host", it.host)
                    .put("port", it.port).put("key", it.keyFile)
            )
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    private companion object {
        const val KEY = "list"
    }
}
