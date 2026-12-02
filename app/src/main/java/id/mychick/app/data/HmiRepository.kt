package id.mychick.app.data

import android.content.Context
import id.mychick.app.model.AlarmItem
import id.mychick.app.model.ConnectionConfig
import id.mychick.app.model.ConnectionKind
import id.mychick.app.model.DailyRecord
import id.mychick.app.model.Device
import id.mychick.app.model.GlobalMode
import id.mychick.app.model.ProductionData
import id.mychick.app.model.StrainTable
import id.mychick.app.model.SystemState
import id.mychick.app.model.TimeUnitSetting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Pusat data aplikasi. Menyambung ke HMI lewat transport yang dipilih, mengulang bila terputus
 * (jeda 4 detik), dan menyimpan pesan terakhir dari HMI sebagai StateFlow untuk UI.
 */
class HmiRepository(
    private val appContext: Context,
    private val settings: SettingsStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _config = MutableStateFlow(settings.load())
    val config: StateFlow<ConnectionConfig> = _config.asStateFlow()

    private val _link = MutableStateFlow<LinkStatus>(LinkStatus.Disconnected())
    val link: StateFlow<LinkStatus> = _link.asStateFlow()

    private val _state = MutableStateFlow<SystemState?>(null)
    val state: StateFlow<SystemState?> = _state.asStateFlow()

    private val _alarms = MutableStateFlow<List<AlarmItem>>(emptyList())
    val alarms: StateFlow<List<AlarmItem>> = _alarms.asStateFlow()

    private val _production = MutableStateFlow<ProductionData?>(null)
    val production: StateFlow<ProductionData?> = _production.asStateFlow()

    private val _daily = MutableStateFlow<List<DailyRecord>>(emptyList())
    val daily: StateFlow<List<DailyRecord>> = _daily.asStateFlow()

    private val _strain = MutableStateFlow<StrainTable?>(null)
    val strain: StateFlow<StrainTable?> = _strain.asStateFlow()

    private var transport: HmiTransport? = null
    private var loop: Job? = null

    /** Dipanggil saat aplikasi dibuka: menyambung otomatis bila diatur demikian. */
    fun start() {
        if (_config.value.autoConnect) connect()
    }

    fun updateConfig(config: ConnectionConfig) {
        settings.save(config)
        _config.value = config
    }

    fun connect() {
        loop?.cancel()
        loop = scope.launch {
            while (isActive) {
                val cfg = _config.value
                val t = createTransport(cfg)
                if (t == null) {
                    _link.value = LinkStatus.Disconnected("Pengaturan koneksi belum lengkap")
                    return@launch
                }
                transport = t
                val collector = launch {
                    t.incoming.collect { handleLine(it) }
                }
                val statusJob = launch {
                    t.status.collect { s ->
                        _link.value = s
                        if (s is LinkStatus.Connected) t.send(Protocol.getAll())
                    }
                }
                // connect() langsung mengubah status dari Disconnected, jadi first{} di bawah
                // hanya melihat Disconnected yang terjadi sesudahnya (gagal atau terputus)
                t.connect()
                val ended = t.status.first { it is LinkStatus.Disconnected }
                collector.cancel()
                statusJob.cancel()
                _link.value = ended
                t.disconnect()
                transport = null
                if (cfg.kind == ConnectionKind.DEMO) return@launch
                delay(RETRY_MS)
            }
        }
    }

    fun disconnect() {
        loop?.cancel()
        loop = null
        transport?.disconnect()
        transport = null
        _link.value = LinkStatus.Disconnected()
    }

    private fun createTransport(c: ConnectionConfig): HmiTransport? = when (c.kind) {
        ConnectionKind.DEMO -> DemoHmi()
        ConnectionKind.BLE ->
            if (c.bleAddress.isBlank()) null else BleTransport(appContext, c.bleAddress)
        ConnectionKind.WIFI ->
            if (c.wifiHost.isBlank()) null else WebSocketTransport(c.wifiHost.trim(), c.wifiPort)
        ConnectionKind.MQTT ->
            if (c.mqttHost.isBlank() || c.mqttBaseTopic.isBlank()) null else MqttTransport(c)
    }

    private fun handleLine(line: String) {
        when (val msg = Protocol.parse(line)) {
            is Protocol.Incoming.State -> _state.value = msg.state
            is Protocol.Incoming.Alarms -> _alarms.value = msg.list
            is Protocol.Incoming.Production -> _production.value = msg.data
            is Protocol.Incoming.Daily -> _daily.value = msg.list
            is Protocol.Incoming.Strain -> _strain.value = msg.table
            null -> Unit
        }
    }

    // ---------------------------------------------------------------- perintah

    /**
     * Mengirim perintah. Lewat MQTT, perintah ditolak kecuali "kontrol jarak jauh" diizinkan
     * di pengaturan, supaya broker publik tidak bisa dipakai menyalakan alat tanpa sengaja.
     * Hasil false berarti tidak terkirim.
     */
    private suspend fun command(line: String): Boolean {
        val cfg = _config.value
        if (cfg.kind == ConnectionKind.MQTT && !cfg.mqttAllowControl) return false
        return transport?.send(line) ?: false
    }

    fun canControl(): Boolean {
        val cfg = _config.value
        return !(cfg.kind == ConnectionKind.MQTT && !cfg.mqttAllowControl)
    }

    suspend fun refresh(): Boolean = transport?.send(Protocol.getAll()) ?: false
    suspend fun setGlobalMode(mode: GlobalMode) = command(Protocol.setGlobalMode(mode))
    suspend fun setEnabled(d: Device, enabled: Boolean) = command(Protocol.setEnabled(d, enabled))
    suspend fun setSetpoint(d: Device, tt: Double, on: Int, off: Int, unit: TimeUnitSetting) =
        command(Protocol.setSetpoint(d, tt, on, off, unit))

    suspend fun setProduction(date: String, doc: Int, w0: Double) =
        command(Protocol.setProduction(date, doc, w0))

    suspend fun setDaily(day: Int, w: Double, dead: Int, sold: Int, zak: Double) =
        command(Protocol.setDaily(day, w, dead, sold, zak))

    suspend fun setCycle(auto: Boolean) = command(Protocol.setCycle(auto))
    suspend fun setAutostart(sec: Int) = command(Protocol.setAutostart(sec))
    suspend fun acknowledge(id: Int) = command(Protocol.acknowledge(id))

    private companion object {
        const val RETRY_MS = 4000L
    }
}
