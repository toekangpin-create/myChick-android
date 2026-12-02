package id.mychick.app.model

/** Jenis perangkat di kandang. [key] dipakai di protokol JSON. */
enum class DeviceCategory(val key: String, val label: String) {
    BLOWER("blower", "Blower"),
    PAD("pad", "Cooling pad"),
    HEATER("heater", "Heater"),
    LAMP("lamp", "Lampu");

    companion object {
        fun fromKey(key: String?): DeviceCategory =
            entries.firstOrNull { it.key == key } ?: BLOWER
    }
}

/** Mode global di HMI (tombol di layar Home). Berlaku untuk semua perangkat yang "ikut". */
enum class GlobalMode(val hint: String) {
    SUHU("Perangkat bekerja berdasarkan target suhu"),
    WAKTU("Perangkat bekerja berdasarkan waktu hidup dan padam"),
    SMART("Mode cerdas sesuai logika di HMI");

    companion object {
        fun parse(text: String?): GlobalMode =
            entries.firstOrNull { it.name.equals(text, ignoreCase = true) } ?: SUHU
    }
}

enum class TimeUnitSetting(val key: String, val label: String) {
    SECOND("s", "detik"),
    MINUTE("m", "menit"),
    HOUR("h", "jam");

    companion object {
        fun fromKey(key: String?): TimeUnitSetting =
            entries.firstOrNull { it.key == key } ?: SECOND
    }
}

/**
 * Satu perangkat (blower, cooling pad, heater, lampu) pada satu lantai.
 * [enabled] = perangkat ikut mode global (ON) atau tidak (OFF) di layar Kontrol HMI.
 * [on] = kontaktor sedang menyala. [feedbackOk] hanya untuk blower (float switch).
 */
data class Device(
    val floor: Int,
    val category: DeviceCategory,
    val index: Int,
    val on: Boolean,
    val enabled: Boolean,
    val targetTempC: Double,
    val onTime: Int,
    val offTime: Int,
    val unit: TimeUnitSetting,
    val feedbackOk: Boolean?
) {
    val name: String
        get() = if (category == DeviceCategory.BLOWER) "Blower $index" else category.label

    val key: String
        get() = "$floor.${category.key}.$index"
}

data class NodeStatus(val name: String, val detail: String, val ok: Boolean)

data class Sensors(val tempC: Double, val humidityPct: Double, val nh3Ppm: Double)

data class SystemState(
    val running: Boolean,
    val globalMode: GlobalMode,
    val ageDays: Int,
    val targetTempC: Double,
    val sensors: Sensors,
    val devices: List<Device>,
    val tankPercent: Int,
    val intakeFull: Boolean,
    val nodes: List<NodeStatus>,
    val rtcTime: String,
    val autostartSec: Int,
    val autoCycle: Boolean
)

enum class Severity { CRITICAL, WARNING, INFO }

data class AlarmItem(
    val id: Int,
    val severity: Severity,
    val title: String,
    val detail: String,
    val time: String,
    val active: Boolean,
    val deviceKey: String?
)

/** Data produksi periode berjalan. [chickInDate] berformat yyyy-MM-dd. */
data class ProductionData(val chickInDate: String, val doc: Int, val initialWeightG: Double)

/** Catatan harian. [waterLiters] diukur HMI (tandon), boleh kosong. */
data class DailyRecord(
    val day: Int,
    val avgWeightG: Double,
    val deaths: Int,
    val sold: Int,
    val feedZak: Double,
    val waterLiters: Double?
)

/** Satu baris tabel standar strain yang tersimpan di memori HMI. */
data class StrainRow(val ageDays: Int, val weightG: Double, val feedG: Double)

data class StrainTable(val name: String, val rows: List<StrainRow>)

enum class ConnectionKind(val label: String) {
    DEMO("Demo"),
    BLE("BLE"),
    WIFI("Wi-Fi"),
    MQTT("MQTT")
}

data class ConnectionConfig(
    val kind: ConnectionKind = ConnectionKind.DEMO,
    val autoConnect: Boolean = true,
    val bleAddress: String = "",
    val bleName: String = "",
    val wifiHost: String = "192.168.1.50",
    val wifiPort: Int = 80,
    val mqttHost: String = "",
    val mqttPort: Int = 8883,
    val mqttUser: String = "",
    val mqttPassword: String = "",
    val mqttBaseTopic: String = "mychick/kandang",
    val mqttTls: Boolean = true,
    val mqttAllowControl: Boolean = false
)
