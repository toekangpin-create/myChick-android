package id.mychick.app.data

import android.content.Context
import id.mychick.app.model.ConnectionConfig
import id.mychick.app.model.ConnectionKind

/**
 * Menyimpan pengaturan koneksi di SharedPreferences biasa.
 * Catatan: kata sandi MQTT ikut tersimpan di sini tanpa enkripsi tambahan.
 */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("mychick_settings", Context.MODE_PRIVATE)

    fun load(): ConnectionConfig {
        val d = ConnectionConfig()
        val kind = try {
            ConnectionKind.valueOf(prefs.getString("kind", d.kind.name) ?: d.kind.name)
        } catch (e: IllegalArgumentException) {
            d.kind
        }
        return ConnectionConfig(
            kind = kind,
            autoConnect = prefs.getBoolean("autoConnect", d.autoConnect),
            bleAddress = prefs.getString("bleAddress", d.bleAddress) ?: d.bleAddress,
            bleName = prefs.getString("bleName", d.bleName) ?: d.bleName,
            wifiHost = prefs.getString("wifiHost", d.wifiHost) ?: d.wifiHost,
            wifiPort = prefs.getInt("wifiPort", d.wifiPort),
            mqttHost = prefs.getString("mqttHost", d.mqttHost) ?: d.mqttHost,
            mqttPort = prefs.getInt("mqttPort", d.mqttPort),
            mqttUser = prefs.getString("mqttUser", d.mqttUser) ?: d.mqttUser,
            mqttPassword = prefs.getString("mqttPassword", d.mqttPassword) ?: d.mqttPassword,
            mqttBaseTopic = prefs.getString("mqttBaseTopic", d.mqttBaseTopic) ?: d.mqttBaseTopic,
            mqttTls = prefs.getBoolean("mqttTls", d.mqttTls),
            mqttAllowControl = prefs.getBoolean("mqttAllowControl", d.mqttAllowControl)
        )
    }

    fun save(c: ConnectionConfig) {
        prefs.edit()
            .putString("kind", c.kind.name)
            .putBoolean("autoConnect", c.autoConnect)
            .putString("bleAddress", c.bleAddress)
            .putString("bleName", c.bleName)
            .putString("wifiHost", c.wifiHost)
            .putInt("wifiPort", c.wifiPort)
            .putString("mqttHost", c.mqttHost)
            .putInt("mqttPort", c.mqttPort)
            .putString("mqttUser", c.mqttUser)
            .putString("mqttPassword", c.mqttPassword)
            .putString("mqttBaseTopic", c.mqttBaseTopic)
            .putBoolean("mqttTls", c.mqttTls)
            .putBoolean("mqttAllowControl", c.mqttAllowControl)
            .apply()
    }
}
