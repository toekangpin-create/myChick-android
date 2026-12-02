package id.mychick.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import id.mychick.app.data.BleDevice
import id.mychick.app.data.BleScanner
import id.mychick.app.data.HmiRepository
import id.mychick.app.model.ConnectionConfig
import id.mychick.app.model.Device
import id.mychick.app.model.GlobalMode
import id.mychick.app.model.TimeUnitSetting
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo: HmiRepository = (app as MyChickApplication).repository

    val config = repo.config
    val link = repo.link
    val state = repo.state
    val alarms = repo.alarms
    val production = repo.production
    val daily = repo.daily
    val strain = repo.strain

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _scanResults = MutableStateFlow<List<BleDevice>>(emptyList())
    val scanResults: StateFlow<List<BleDevice>> = _scanResults.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private var scanJob: Job? = null

    fun consumeMessage() {
        _message.value = null
    }

    private fun run(okText: String?, block: suspend () -> Boolean) {
        viewModelScope.launch {
            val ok = block()
            _message.value = when {
                ok -> okText
                !repo.canControl() -> "Kontrol jarak jauh via MQTT belum diizinkan di pengaturan koneksi"
                else -> "Tidak terkirim. Periksa koneksi ke HMI."
            }
        }
    }

    fun setGlobalMode(mode: GlobalMode) = run(null) { repo.setGlobalMode(mode) }
    fun setEnabled(d: Device, enabled: Boolean) = run(null) { repo.setEnabled(d, enabled) }

    fun setSetpoint(d: Device, tt: Double, on: Int, off: Int, unit: TimeUnitSetting) =
        run("Setelan dikirim ke HMI") { repo.setSetpoint(d, tt, on, off, unit) }

    fun setProduction(date: String, doc: Int, w0: Double) =
        run("Data produksi disimpan di HMI") { repo.setProduction(date, doc, w0) }

    fun setDaily(day: Int, w: Double, dead: Int, sold: Int, zak: Double) =
        run("Data hari ke-$day disimpan di HMI") { repo.setDaily(day, w, dead, sold, zak) }

    fun setCycle(auto: Boolean) = run(null) { repo.setCycle(auto) }
    fun setAutostart(sec: Int) = run("Jeda mulai otomatis dikirim") { repo.setAutostart(sec) }
    fun acknowledge(id: Int) = run(null) { repo.acknowledge(id) }
    fun refresh() = run(null) { repo.refresh() }

    fun updateConfig(c: ConnectionConfig) = repo.updateConfig(c)

    fun connect() {
        repo.connect()
    }

    fun disconnect() {
        repo.disconnect()
    }

    fun startScan() {
        scanJob?.cancel()
        _scanResults.value = emptyList()
        _scanning.value = true
        scanJob = viewModelScope.launch {
            BleScanner.scan(getApplication())
                .catch { e -> _message.value = e.message ?: "Pemindaian gagal" }
                .collect { found ->
                    val others = _scanResults.value.filter { it.address != found.address }
                    _scanResults.value = (others + found).sortedByDescending { it.rssi }
                }
            _scanning.value = false
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        _scanning.value = false
    }

    override fun onCleared() {
        scanJob?.cancel()
    }
}
