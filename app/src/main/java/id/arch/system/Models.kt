package id.arch.system

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Server(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val host: String,
    val port: Int = 22,
    val user: String,
    val password: String = "",
    val privateKey: String = "",
    val webPorts: String = "3000,8080,9000",
    val smbShare: String = "",
    val smbUser: String = "",
    val smbPass: String = ""
)

class ServerStore(ctx: Context) {
    private val prefs = EncryptedSharedPreferences.create(
        ctx, "arch_secure",
        MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun load(): List<Server> {
        val arr = JSONArray(prefs.getString("servers", "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Server(o.getString("id"), o.getString("name"), o.getString("host"), o.getInt("port"),
                o.getString("user"), o.optString("password"), o.optString("key"),
                o.optString("web", "3000,8080,9000"), o.optString("smbShare"),
                o.optString("smbUser"), o.optString("smbPass"))
        }
    }

    fun save(list: List<Server>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name).put("host", it.host)
                .put("port", it.port).put("user", it.user).put("password", it.password)
                .put("key", it.privateKey).put("web", it.webPorts).put("smbShare", it.smbShare)
                .put("smbUser", it.smbUser).put("smbPass", it.smbPass))
        }
        prefs.edit().putString("servers", arr.toString()).apply()
    }
}

object HostKeys {
    private lateinit var prefs: SharedPreferences
    fun init(ctx: Context) { prefs = ctx.getSharedPreferences("hostkeys", Context.MODE_PRIVATE) }
    private fun k(host: String, port: Int) = "$host:$port"

    fun verify(host: String, port: Int, fingerprint: String) {
        val old = prefs.getString(k(host, port), null)
        if (old == null) prefs.edit().putString(k(host, port), fingerprint).apply()
        else if (old != fingerprint) throw SecurityException(
            "HOST KEY BERUBAH untuk $host! Koneksi dibatalkan. Jika server memang diinstal ulang, tekan tombol 🔑 di kartu server untuk reset.")
    }

    fun forget(host: String, port: Int) { prefs.edit().remove(k(host, port)).apply() }
}
