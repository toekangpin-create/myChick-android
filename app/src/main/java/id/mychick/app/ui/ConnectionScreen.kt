package id.mychick.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.mychick.app.MainViewModel
import id.mychick.app.data.BlePermissions
import id.mychick.app.model.ConnectionConfig
import id.mychick.app.model.ConnectionKind

@Composable
fun ConnectionScreen(vm: MainViewModel) {
    val saved by vm.config.collectAsState()
    val scanResults by vm.scanResults.collectAsState()
    val scanning by vm.scanning.collectAsState()
    val context = LocalContext.current

    var kind by remember(saved) { mutableStateOf(saved.kind) }
    var wifiHost by remember(saved) { mutableStateOf(saved.wifiHost) }
    var wifiPort by remember(saved) { mutableStateOf(saved.wifiPort.toString()) }
    var mqttHost by remember(saved) { mutableStateOf(saved.mqttHost) }
    var mqttPort by remember(saved) { mutableStateOf(saved.mqttPort.toString()) }
    var mqttUser by remember(saved) { mutableStateOf(saved.mqttUser) }
    var mqttPass by remember(saved) { mutableStateOf(saved.mqttPassword) }
    var mqttTopic by remember(saved) { mutableStateOf(saved.mqttBaseTopic) }
    var mqttTls by remember(saved) { mutableStateOf(saved.mqttTls) }
    var mqttControl by remember(saved) { mutableStateOf(saved.mqttAllowControl) }
    var bleAddress by remember(saved) { mutableStateOf(saved.bleAddress) }
    var bleName by remember(saved) { mutableStateOf(saved.bleName) }
    var autoConnect by remember(saved) { mutableStateOf(saved.autoConnect) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.all { it }) vm.startScan()
    }

    fun build(): ConnectionConfig = ConnectionConfig(
        kind = kind,
        autoConnect = autoConnect,
        bleAddress = bleAddress,
        bleName = bleName,
        wifiHost = wifiHost.trim(),
        wifiPort = wifiPort.toIntOrNull() ?: 80,
        mqttHost = mqttHost.trim(),
        mqttPort = mqttPort.toIntOrNull() ?: 8883,
        mqttUser = mqttUser,
        mqttPassword = mqttPass,
        mqttBaseTopic = mqttTopic.trim(),
        mqttTls = mqttTls,
        mqttAllowControl = mqttControl
    )

    ScreenColumn {
        ScreenTitle("Koneksi", "Pilih cara aplikasi tersambung ke HMI")
        LinkBanner(vm)

        SectionCard("Jenis koneksi") {
            ChoiceRow(ConnectionKind.entries, kind, { it.label }) { kind = it }
            Hint(
                when (kind) {
                    ConnectionKind.DEMO -> "HMI tiruan di dalam aplikasi, untuk mencoba tanpa perangkat."
                    ConnectionKind.BLE -> "Langsung ke HMI lewat Bluetooth LE. Jangkauan sekitar 10 meter, jadi dekati HMI."
                    ConnectionKind.WIFI -> "Lewat jaringan Wi-Fi yang sama dengan HMI (WebSocket)."
                    ConnectionKind.MQTT -> "Lewat broker MQTT, bisa dari luar kandang."
                }
            )
        }

        when (kind) {
            ConnectionKind.DEMO -> Unit
            ConnectionKind.BLE -> SectionCard("Perangkat Bluetooth") {
                if (bleAddress.isNotBlank()) KeyValue("Dipilih", "$bleName ($bleAddress)")
                PrimaryButton(if (scanning) "Memindai…" else "Pindai perangkat", enabled = !scanning) {
                    if (BlePermissions.granted(context)) vm.startScan()
                    else permissionLauncher.launch(BlePermissions.required.toTypedArray())
                }
                for (d in scanResults) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { bleAddress = d.address; bleName = d.name; vm.stopScan() }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(d.name, fontWeight = FontWeight.Medium)
                        Hint("${d.rssi} dBm")
                    }
                }
                if (!scanning && scanResults.isEmpty()) Hint("Belum ada hasil. Pastikan Bluetooth aktif dan HMI menyala.")
            }
            ConnectionKind.WIFI -> SectionCard("Alamat HMI") {
                TextInput("Alamat IP atau nama host", wifiHost, { wifiHost = it })
                NumberField("Port", wifiPort, { wifiPort = it }, integer = true)
            }
            ConnectionKind.MQTT -> {
                SectionCard("Broker") {
                    TextInput("Alamat broker", mqttHost, { mqttHost = it })
                    NumberField("Port", mqttPort, { mqttPort = it }, integer = true)
                    TextInput("Pengguna", mqttUser, { mqttUser = it })
                    TextInput("Kata sandi", mqttPass, { mqttPass = it }, keyboardType = KeyboardType.Password)
                    TextInput("Topik dasar", mqttTopic, { mqttTopic = it })
                    SwitchRow("Pakai TLS", "Disarankan. Port umum 8883.", mqttTls) { mqttTls = it }
                }
                SectionCard("Keamanan") {
                    SwitchRow(
                        "Izinkan kontrol jarak jauh",
                        "Bila mati, lewat MQTT aplikasi hanya melihat data dan tidak bisa mengubah apa pun.",
                        mqttControl
                    ) { mqttControl = it }
                    Hint("Kata sandi broker tersimpan di perangkat ini tanpa enkripsi tambahan.", MC.Amber)
                }
            }
        }

        SectionCard {
            SwitchRow("Sambung otomatis", "Saat aplikasi dibuka", autoConnect) { autoConnect = it }
        }

        PrimaryButton("Simpan dan sambungkan") {
            vm.updateConfig(build())
            vm.connect()
        }
        TextButton(onClick = { vm.disconnect() }, modifier = Modifier.fillMaxWidth()) {
            Text("Putuskan")
        }
    }
}

@Composable
private fun SwitchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Hint(sub)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
