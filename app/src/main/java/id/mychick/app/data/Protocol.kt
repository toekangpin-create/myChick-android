package id.mychick.app.data

import id.mychick.app.model.AlarmItem
import id.mychick.app.model.DailyRecord
import id.mychick.app.model.Device
import id.mychick.app.model.DeviceCategory
import id.mychick.app.model.GlobalMode
import id.mychick.app.model.NodeStatus
import id.mychick.app.model.ProductionData
import id.mychick.app.model.Sensors
import id.mychick.app.model.Severity
import id.mychick.app.model.StrainRow
import id.mychick.app.model.StrainTable
import id.mychick.app.model.SystemState
import id.mychick.app.model.TimeUnitSetting
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Protokol JSON antara aplikasi dan HMI. Satu objek JSON per baris (diakhiri '\n').
 * Format lengkap ada di docs/PROTOCOL.md. Protokol yang sama dipakai di BLE, WebSocket, dan MQTT.
 */
object Protocol {

    sealed interface Incoming {
        data class State(val state: SystemState) : Incoming
        data class Alarms(val list: List<AlarmItem>) : Incoming
        data class Production(val data: ProductionData) : Incoming
        data class Daily(val list: List<DailyRecord>) : Incoming
        data class Strain(val table: StrainTable) : Incoming
    }

    // ---------------------------------------------------------------- HMI -> aplikasi

    fun parse(line: String): Incoming? {
        val text = line.trim()
        if (text.isEmpty()) return null
        return try {
            val o = JSONObject(text)
            when (o.optString("t")) {
                "state" -> Incoming.State(parseState(o))
                "alarms" -> Incoming.Alarms(parseAlarms(o.optJSONArray("list")))
                "prod" -> Incoming.Production(
                    ProductionData(o.optString("date"), o.optInt("doc"), o.optDouble("w0", 0.0))
                )
                "daily" -> Incoming.Daily(parseDaily(o.optJSONArray("list")))
                "strain" -> Incoming.Strain(parseStrain(o))
                else -> null
            }
        } catch (e: JSONException) {
            null
        }
    }

    private fun parseState(o: JSONObject): SystemState {
        val devices = o.optJSONArray("dev").objects().map { d ->
            Device(
                floor = d.optInt("f", 1),
                category = DeviceCategory.fromKey(d.optString("c")),
                index = d.optInt("i", 1),
                on = d.optBoolean("on"),
                enabled = d.optBoolean("en", true),
                targetTempC = d.optDouble("tt", 27.0),
                onTime = d.optInt("ton", 30),
                offTime = d.optInt("toff", 60),
                unit = TimeUnitSetting.fromKey(d.optString("u")),
                feedbackOk = if (d.has("fb")) d.optBoolean("fb") else null
            )
        }
        val nodes = o.optJSONArray("nodes").objects().map { n ->
            NodeStatus(n.optString("n"), n.optString("d"), n.optBoolean("ok"))
        }
        return SystemState(
            running = o.optBoolean("run"),
            globalMode = GlobalMode.parse(o.optString("gm")),
            ageDays = o.optInt("age"),
            targetTempC = o.optDouble("target", 0.0),
            sensors = Sensors(
                tempC = o.optDouble("temp", 0.0),
                humidityPct = o.optDouble("rh", 0.0),
                nh3Ppm = o.optDouble("nh3", 0.0)
            ),
            devices = devices,
            tankPercent = o.optInt("tank"),
            intakeFull = o.optBoolean("intake"),
            nodes = nodes,
            rtcTime = o.optString("rtc"),
            autostartSec = o.optInt("autostart", 120),
            autoCycle = o.optBoolean("autocycle", true)
        )
    }

    private fun parseAlarms(array: JSONArray?): List<AlarmItem> =
        array.objects().map { a ->
            AlarmItem(
                id = a.optInt("id"),
                severity = when (a.optString("sev")) {
                    "crit" -> Severity.CRITICAL
                    "warn" -> Severity.WARNING
                    else -> Severity.INFO
                },
                title = a.optString("title"),
                detail = a.optString("detail"),
                time = a.optString("time"),
                active = a.optBoolean("active", true),
                deviceKey = if (a.has("dev")) a.optString("dev") else null
            )
        }

    private fun parseDaily(array: JSONArray?): List<DailyRecord> =
        array.objects().map { r ->
            DailyRecord(
                day = r.optInt("d"),
                avgWeightG = r.optDouble("w", 0.0),
                deaths = r.optInt("dead"),
                sold = r.optInt("sold"),
                feedZak = r.optDouble("zak", 0.0),
                waterLiters = if (r.has("water")) r.optDouble("water") else null
            )
        }

    private fun parseStrain(o: JSONObject): StrainTable {
        val rows = ArrayList<StrainRow>()
        val array = o.optJSONArray("rows")
        if (array != null) {
            for (i in 0 until array.length()) {
                val row = array.optJSONArray(i) ?: continue
                rows.add(StrainRow(row.optInt(0), row.optDouble(1, 0.0), row.optDouble(2, 0.0)))
            }
        }
        return StrainTable(o.optString("name", "Standar HMI"), rows)
    }

    private fun JSONArray?.objects(): List<JSONObject> {
        if (this == null) return emptyList()
        val out = ArrayList<JSONObject>(length())
        for (i in 0 until length()) {
            val item = optJSONObject(i)
            if (item != null) out.add(item)
        }
        return out
    }

    // ---------------------------------------------------------------- aplikasi -> HMI

    fun getAll(): String = build("t" to "get", "what" to "all")

    fun setGlobalMode(mode: GlobalMode): String =
        build("t" to "set_gmode", "mode" to mode.name)

    fun setEnabled(device: Device, enabled: Boolean): String =
        build(
            "t" to "set_en", "f" to device.floor, "c" to device.category.key,
            "i" to device.index, "en" to enabled
        )

    fun setSetpoint(
        device: Device,
        targetTempC: Double,
        onTime: Int,
        offTime: Int,
        unit: TimeUnitSetting
    ): String =
        build(
            "t" to "set_sp", "f" to device.floor, "c" to device.category.key,
            "i" to device.index, "tt" to targetTempC, "ton" to onTime,
            "toff" to offTime, "u" to unit.key
        )

    fun setProduction(date: String, doc: Int, initialWeightG: Double): String =
        build("t" to "set_prod", "date" to date, "doc" to doc, "w0" to initialWeightG)

    fun setDaily(day: Int, weightG: Double, deaths: Int, sold: Int, feedZak: Double): String =
        build(
            "t" to "set_daily", "d" to day, "w" to weightG,
            "dead" to deaths, "sold" to sold, "zak" to feedZak
        )

    fun setCycle(auto: Boolean): String = build("t" to "set_cycle", "auto" to auto)

    fun setAutostart(seconds: Int): String = build("t" to "set_autostart", "sec" to seconds)

    fun acknowledge(alarmId: Int): String = build("t" to "ack", "id" to alarmId)

    private fun build(vararg pairs: Pair<String, Any?>): String {
        val o = JSONObject()
        for ((key, value) in pairs) o.put(key, value)
        return o.toString()
    }
}
