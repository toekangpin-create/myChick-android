package id.mychick.app.data

import id.mychick.app.logic.DefaultStrain
import id.mychick.app.logic.DemoData
import id.mychick.app.model.AlarmItem
import id.mychick.app.model.DailyRecord
import id.mychick.app.model.Device
import id.mychick.app.model.DeviceCategory
import id.mychick.app.model.GlobalMode
import id.mychick.app.model.ProductionData
import id.mychick.app.model.Severity
import id.mychick.app.model.TimeUnitSetting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.random.Random

/**
 * HMI tiruan untuk mencoba aplikasi tanpa perangkat. Berbicara dengan protokol JSON yang sama
 * seperti HMI sungguhan, jadi bisa dipakai sebagai contoh implementasi di sisi firmware.
 */
class DemoHmi : HmiTransport {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()

    private val _status = MutableStateFlow<LinkStatus>(LinkStatus.Disconnected())
    override val status: StateFlow<LinkStatus> = _status.asStateFlow()

    private val _incoming = MutableSharedFlow<String>(extraBufferCapacity = 256)
    override val incoming: SharedFlow<String> = _incoming.asSharedFlow()

    private var tempC = 28.4
    private var humidity = 68.0
    private var nh3 = 12.0
    private var globalMode = GlobalMode.SUHU
    private var autostartSec = 120
    private var autoCycle = true
    private var production = ProductionData(
        chickInDate = LocalDate.now().minusDays(17).toString(),
        doc = DemoData.DOC,
        initialWeightG = DemoData.INITIAL_WEIGHT_G
    )
    private val daily: MutableList<DailyRecord> = DemoData.records().toMutableList()
    private val devices: MutableList<Device> = buildDevices().toMutableList()
    private val alarms: MutableList<AlarmItem> = mutableListOf(
        AlarmItem(
            1, Severity.CRITICAL, "Feedback blower tidak aktif",
            "Lantai 2 · Blower 3. Kontaktor dimatikan karena feedback belum aktif setelah kontaktor menyala.",
            "10.42", true, "2.blower.3"
        ),
        AlarmItem(
            2, Severity.WARNING, "Suhu di atas target",
            "28,4 °C di titik 30 m, target 27 °C untuk umur 18 hari.",
            "10.15", true, null
        ),
        AlarmItem(
            3, Severity.INFO, "Listrik PLN padam, genset aktif",
            "Selesai 03.20 · PLN kembali menyala", "03.20", false, null
        )
    )
    private var ticker: Job? = null

    override fun connect() {
        _status.value = LinkStatus.Connecting
        _status.value = LinkStatus.Connected("Mode demo")
        ticker = scope.launch {
            while (isActive) {
                delay(3000)
                synchronized(lock) {
                    tempC = (tempC + (Random.nextDouble() - 0.5) * 0.3).coerceIn(26.0, 30.0)
                    humidity = (humidity + (Random.nextDouble() - 0.5)).coerceIn(55.0, 80.0)
                    nh3 = (nh3 + (Random.nextDouble() - 0.5) * 0.6).coerceIn(5.0, 25.0)
                    emit(stateJson())
                }
            }
        }
    }

    override fun disconnect() {
        ticker?.cancel()
        scope.cancel()
        _status.value = LinkStatus.Disconnected()
    }

    override suspend fun send(line: String): Boolean {
        synchronized(lock) { handle(line) }
        return true
    }

    // ---------------------------------------------------------------- perintah dari aplikasi

    private fun handle(line: String) {
        val o = try {
            JSONObject(line)
        } catch (e: JSONException) {
            return
        }
        when (o.optString("t")) {
            "get" -> {
                emit(stateJson())
                emit(alarmsJson())
                emit(productionJson())
                emit(dailyJson())
                emit(strainJson())
            }
            "set_gmode" -> {
                globalMode = GlobalMode.parse(o.optString("mode"))
                emit(stateJson())
            }
            "set_en" -> {
                updateDevice(o) { it.copy(enabled = o.optBoolean("en", true)) }
                emit(stateJson())
            }
            "set_sp" -> {
                updateDevice(o) {
                    it.copy(
                        targetTempC = o.optDouble("tt", it.targetTempC),
                        onTime = o.optInt("ton", it.onTime),
                        offTime = o.optInt("toff", it.offTime),
                        unit = TimeUnitSetting.fromKey(o.optString("u"))
                    )
                }
                emit(stateJson())
            }
            "set_prod" -> {
                production = ProductionData(
                    o.optString("date", production.chickInDate),
                    o.optInt("doc", production.doc),
                    o.optDouble("w0", production.initialWeightG)
                )
                emit(productionJson())
            }
            "set_daily" -> {
                val day = o.optInt("d")
                val zak = o.optDouble("zak", 0.0)
                val record = DailyRecord(
                    day = day,
                    avgWeightG = o.optDouble("w", 0.0),
                    deaths = o.optInt("dead"),
                    sold = o.optInt("sold"),
                    feedZak = zak,
                    waterLiters = zak * 50.0 * 2.03
                )
                val idx = daily.indexOfFirst { it.day == day }
                if (idx >= 0) daily[idx] = record else daily.add(record)
                emit(dailyJson())
            }
            "set_cycle" -> {
                autoCycle = o.optBoolean("auto", true)
                emit(stateJson())
            }
            "set_autostart" -> {
                autostartSec = o.optInt("sec", autostartSec)
                emit(stateJson())
            }
            "ack" -> {
                val id = o.optInt("id")
                for (i in alarms.indices) {
                    if (alarms[i].id == id) alarms[i] = alarms[i].copy(active = false)
                }
                emit(alarmsJson())
            }
        }
    }

    private fun updateDevice(o: JSONObject, change: (Device) -> Device) {
        val floor = o.optInt("f")
        val category = DeviceCategory.fromKey(o.optString("c"))
        val index = o.optInt("i")
        for (k in devices.indices) {
            val d = devices[k]
            if (d.floor == floor && d.category == category && d.index == index) {
                devices[k] = change(d)
            }
        }
    }

    // ---------------------------------------------------------------- pesan ke aplikasi

    private fun emit(json: String) {
        _incoming.tryEmit(json)
    }

    private fun stateJson(): String {
        val o = JSONObject()
        o.put("t", "state")
        o.put("run", true)
        o.put("gm", globalMode.name)
        o.put("age", 18)
        o.put("target", 27.0)
        o.put("temp", Math.round(tempC * 10) / 10.0)
        o.put("rh", Math.round(humidity))
        o.put("nh3", Math.round(nh3))
        o.put("tank", 72)
        o.put("intake", true)
        o.put("rtc", LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))
        o.put("autostart", autostartSec)
        o.put("autocycle", autoCycle)

        val nodes = JSONArray()
        nodes.put(node("Sensor suhu, RH, dan NH3", "Titik 30 m", true))
        nodes.put(node("Feedback blower", "Ujung 60 m", true))
        nodes.put(node("RTC DS3231", "Jam HMI", true))
        o.put("nodes", nodes)

        val dev = JSONArray()
        for (d in devices) {
            val item = JSONObject()
            item.put("f", d.floor)
            item.put("c", d.category.key)
            item.put("i", d.index)
            item.put("on", d.on)
            item.put("en", d.enabled)
            item.put("tt", d.targetTempC)
            item.put("ton", d.onTime)
            item.put("toff", d.offTime)
            item.put("u", d.unit.key)
            if (d.feedbackOk != null) item.put("fb", d.feedbackOk)
            dev.put(item)
        }
        o.put("dev", dev)
        return o.toString()
    }

    private fun node(name: String, detail: String, ok: Boolean): JSONObject {
        val n = JSONObject()
        n.put("n", name)
        n.put("d", detail)
        n.put("ok", ok)
        return n
    }

    private fun alarmsJson(): String {
        val list = JSONArray()
        for (a in alarms) {
            val item = JSONObject()
            item.put("id", a.id)
            item.put(
                "sev",
                when (a.severity) {
                    Severity.CRITICAL -> "crit"
                    Severity.WARNING -> "warn"
                    Severity.INFO -> "info"
                }
            )
            item.put("title", a.title)
            item.put("detail", a.detail)
            item.put("time", a.time)
            item.put("active", a.active)
            if (a.deviceKey != null) item.put("dev", a.deviceKey)
            list.put(item)
        }
        val o = JSONObject()
        o.put("t", "alarms")
        o.put("list", list)
        return o.toString()
    }

    private fun productionJson(): String {
        val o = JSONObject()
        o.put("t", "prod")
        o.put("date", production.chickInDate)
        o.put("doc", production.doc)
        o.put("w0", production.initialWeightG)
        return o.toString()
    }

    private fun dailyJson(): String {
        val list = JSONArray()
        for (r in daily.sortedBy { it.day }) {
            val item = JSONObject()
            item.put("d", r.day)
            item.put("w", r.avgWeightG)
            item.put("dead", r.deaths)
            item.put("sold", r.sold)
            item.put("zak", r.feedZak)
            if (r.waterLiters != null) item.put("water", r.waterLiters)
            list.put(item)
        }
        val o = JSONObject()
        o.put("t", "daily")
        o.put("list", list)
        return o.toString()
    }

    private fun strainJson(): String {
        val rows = JSONArray()
        for (r in DefaultStrain.table.rows) {
            val row = JSONArray()
            row.put(r.ageDays)
            row.put(r.weightG)
            row.put(r.feedG)
            rows.put(row)
        }
        val o = JSONObject()
        o.put("t", "strain")
        o.put("name", "Standar HMI (contoh demo)")
        o.put("rows", rows)
        return o.toString()
    }

    private fun buildDevices(): List<Device> {
        val list = mutableListOf<Device>()
        for (floor in 1..2) {
            for (i in 1..3) {
                val faulty = floor == 2 && i == 3
                list.add(device(floor, DeviceCategory.BLOWER, i, on = !faulty, feedbackOk = !faulty))
            }
            list.add(device(floor, DeviceCategory.PAD, 1, on = true, feedbackOk = null))
            list.add(device(floor, DeviceCategory.HEATER, 1, on = false, feedbackOk = null))
            list.add(device(floor, DeviceCategory.LAMP, 1, on = true, feedbackOk = null))
        }
        return list
    }

    private fun device(
        floor: Int,
        category: DeviceCategory,
        index: Int,
        on: Boolean,
        feedbackOk: Boolean?
    ) = Device(
        floor = floor, category = category, index = index, on = on, enabled = true,
        targetTempC = 27.0, onTime = 30, offTime = 60, unit = TimeUnitSetting.SECOND,
        feedbackOk = feedbackOk
    )
}
