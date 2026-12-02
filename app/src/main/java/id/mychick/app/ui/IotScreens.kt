package id.mychick.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.mychick.app.MainViewModel
import id.mychick.app.data.LinkStatus
import id.mychick.app.logic.CycleTable
import id.mychick.app.logic.Fmt
import id.mychick.app.model.AlarmItem
import id.mychick.app.model.Device
import id.mychick.app.model.DeviceCategory
import id.mychick.app.model.GlobalMode
import id.mychick.app.model.Severity
import id.mychick.app.model.TimeUnitSetting

@Composable
fun LinkBanner(vm: MainViewModel) {
    val link by vm.link.collectAsState()
    val (text, fg, bg) = when (val l = link) {
        is LinkStatus.Connected -> Triple("Terhubung · ${l.detail}", MC.Green, MC.GreenSoft)
        LinkStatus.Connecting -> Triple("Menghubungkan ke HMI…", MC.Amber, MC.AmberSoft)
        is LinkStatus.Disconnected ->
            Triple(l.error ?: "Belum terhubung ke HMI", MC.Red, MC.RedSoft)
    }
    Pill(text, fg, bg)
}

@Composable
fun HomeScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val alarms by vm.alarms.collectAsState()
    ScreenColumn {
        ScreenTitle("Beranda", "Kondisi kandang saat ini")
        LinkBanner(vm)
        val s = state
        if (s == null) {
            SectionCard { Hint("Belum ada data dari HMI. Buka tab Alarm lalu menu Koneksi untuk menyambung, atau pakai mode Demo.") }
            return@ScreenColumn
        }
        StatRow(
            Triple("Suhu", Fmt.num(s.sensors.tempC, 1) + " °C",
                if (s.sensors.tempC > s.targetTempC + 1) MC.Red else MC.Ink),
            Triple("Target", Fmt.num(s.targetTempC, 1) + " °C", MC.Ink)
        )
        StatRow(
            Triple("RH", Fmt.num(s.sensors.humidityPct) + " %", MC.Ink),
            Triple("NH3", Fmt.num(s.sensors.nh3Ppm) + " ppm", MC.Ink),
            Triple("Umur", s.ageDays.toString() + " hari", MC.Ink)
        )

        SectionCard("Mode global") {
            ChoiceRow(GlobalMode.entries, s.globalMode, { it.name }) { vm.setGlobalMode(it) }
            Hint(s.globalMode.hint)
            Hint("Perangkat yang \"ikut\" di tab Kontrol mengikuti mode ini.")
        }

        val active = alarms.count { it.active }
        SectionCard("Ringkasan") {
            KeyValue("Alarm aktif", active.toString(), if (active > 0) MC.Red else MC.Green)
            KeyValue("Tandon air", "${s.tankPercent} %")
            KeyValue("Air masuk", if (s.intakeFull) "Penuh" else "Mengisi")
            KeyValue("Jam HMI", s.rtcTime)
        }

        for (floor in s.devices.map { it.floor }.distinct().sorted()) {
            SectionCard("Lantai $floor") {
                for (d in s.devices.filter { it.floor == floor }) {
                    DeviceRow(d)
                }
            }
        }

        SectionCard("Node dan sensor") {
            for (n in s.nodes) {
                KeyValue(n.name + " · " + n.detail, if (n.ok) "OK" else "Bermasalah",
                    if (n.ok) MC.Green else MC.Red)
            }
        }
    }
}

@Composable
private fun DeviceRow(d: Device) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Text(d.name, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!d.enabled) Pill("tidak ikut", MC.Muted, MC.Surface)
            if (d.feedbackOk == false) Pill("feedback", MC.Red, MC.RedSoft)
            if (d.on) Pill("ON", MC.Green, MC.GreenSoft) else Pill("OFF", MC.Muted, MC.Surface)
        }
    }
}

@Composable
fun ControlScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    ScreenColumn {
        ScreenTitle("Kontrol", "Atur perangkat per lantai")
        val s = state
        if (s == null) {
            SectionCard { Hint("Belum ada data dari HMI.") }
            return@ScreenColumn
        }
        var floor by remember { mutableStateOf(1) }
        var category by remember { mutableStateOf(DeviceCategory.BLOWER) }
        var deviceIndex by remember { mutableStateOf(1) }

        val floors = s.devices.map { it.floor }.distinct().sorted()
        val categories = s.devices.filter { it.floor == floor }.map { it.category }.distinct()
        val cat = if (category in categories) category else categories.firstOrNull() ?: category
        val inCategory = s.devices.filter { it.floor == floor && it.category == cat }
        val device = inCategory.firstOrNull { it.index == deviceIndex } ?: inCategory.firstOrNull()

        SectionCard("Pilih perangkat") {
            Text("Lantai", fontSize = 12.sp, color = MC.Muted)
            ChoiceRow(floors, floor, { "Lantai $it" }) { floor = it }
            Text("Kategori", fontSize = 12.sp, color = MC.Muted)
            ChoiceRow(categories, cat, { it.label }) { category = it; deviceIndex = 1 }
            if (inCategory.size > 1) {
                Text("Perangkat", fontSize = 12.sp, color = MC.Muted)
                ChoiceRow(inCategory, device, { it.name }) { deviceIndex = it.index }
            }
        }

        if (device == null) {
            SectionCard { Hint("Tidak ada perangkat di pilihan ini.") }
            return@ScreenColumn
        }
        DeviceEditor(vm, device, s.globalMode)
    }
}

@Composable
private fun DeviceEditor(vm: MainViewModel, device: Device, mode: GlobalMode) {
    // state diulang dari awal tiap perangkat atau data HMI berganti
    var target by remember(device.key, device.targetTempC) { mutableStateOf(Fmt.num(device.targetTempC, 1)) }
    var onTime by remember(device.key, device.onTime) { mutableStateOf(device.onTime.toString()) }
    var offTime by remember(device.key, device.offTime) { mutableStateOf(device.offTime.toString()) }
    var unit by remember(device.key, device.unit) { mutableStateOf(device.unit) }

    SectionCard(device.name + " · Lantai ${device.floor}") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Ikut mode global", fontWeight = FontWeight.Medium)
                Hint(if (device.enabled) "Mengikuti mode ${mode.name}" else "Tidak dijalankan oleh mode global")
            }
            Switch(checked = device.enabled, onCheckedChange = { vm.setEnabled(device, it) })
        }
        KeyValue("Kondisi sekarang", if (device.on) "ON" else "OFF",
            if (device.on) MC.Green else MC.Muted)
        if (device.feedbackOk == false) {
            Hint("Feedback blower tidak aktif. Periksa kontaktor dan float switch.", MC.Red)
        }
    }

    if (mode != GlobalMode.WAKTU) {
        SectionCard("Setelan suhu") {
            NumberField("Target suhu", target, { target = it }, suffix = "°C")
        }
    }
    if (mode != GlobalMode.SUHU) {
        SectionCard("Setelan waktu") {
            NumberField("Waktu hidup", onTime, { onTime = it }, integer = true)
            NumberField("Waktu padam", offTime, { offTime = it }, integer = true)
            ChoiceRow(TimeUnitSetting.entries, unit, { it.label }) { unit = it }
        }
    }

    val tt = Fmt.parse(target)
    val on = onTime.toIntOrNull()
    val off = offTime.toIntOrNull()
    val valid = tt != null && tt in 15.0..40.0 && on != null && on > 0 && off != null && off > 0
    if (!valid) Hint("Isi target suhu 15 sampai 40 °C dan waktu lebih dari 0.", MC.Amber)
    PrimaryButton("Kirim ke HMI", enabled = valid) {
        vm.setSetpoint(device, tt!!, on!!, off!!, unit)
    }
}

@Composable
fun CycleScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    ScreenColumn {
        ScreenTitle("Siklus", "Target suhu menurut umur ayam")
        val s = state
        SectionCard("Tabel target suhu") {
            for (row in CycleTable.rows) {
                val current = s != null && CycleTable.rowFor(s.ageDays) == row
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Hari " + row.dayLabel, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                        color = if (current) MC.Green else MC.Ink)
                    Text(row.tempLabel, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                        color = if (current) MC.Green else MC.Ink)
                }
            }
            if (s != null) Hint("Umur sekarang ${s.ageDays} hari.")
        }
        if (s != null) {
            var sec by remember(s.autostartSec) { mutableStateOf(s.autostartSec.toString()) }
            SectionCard("Otomatis") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Siklus otomatis", fontWeight = FontWeight.Medium)
                        Hint("Target suhu mengikuti umur ayam")
                    }
                    Switch(checked = s.autoCycle, onCheckedChange = { vm.setCycle(it) })
                }
                NumberField("Jeda mulai otomatis setelah listrik menyala", sec, { sec = it },
                    suffix = "detik", integer = true)
                val v = sec.toIntOrNull()
                PrimaryButton("Kirim jeda", enabled = v != null && v in 0..3600) { vm.setAutostart(v!!) }
            }
        }
    }
}

@Composable
fun AlarmScreen(vm: MainViewModel, onOpenConnection: () -> Unit) {
    val alarms by vm.alarms.collectAsState()
    ScreenColumn {
        ScreenTitle("Alarm", "Peringatan dari HMI")
        LinkBanner(vm)
        TextButton(onClick = onOpenConnection) { Text("Pengaturan koneksi") }
        if (alarms.isEmpty()) {
            SectionCard { Hint("Tidak ada alarm.") }
        }
        for (a in alarms.sortedWith(compareByDescending<AlarmItem> { it.active }.thenBy { it.severity })) {
            AlarmCard(a) { vm.acknowledge(a.id) }
        }
    }
}

@Composable
private fun AlarmCard(a: AlarmItem, onAck: () -> Unit) {
    val (fg, bg, label) = when (a.severity) {
        Severity.CRITICAL -> Triple(MC.Red, MC.RedSoft, "Kritis")
        Severity.WARNING -> Triple(MC.Amber, MC.AmberSoft, "Peringatan")
        Severity.INFO -> Triple(MC.Blue, MC.BlueSoft, "Info")
    }
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Pill(label, fg, bg)
            Text(a.time, color = MC.Muted, fontSize = 12.sp)
        }
        Text(a.title, fontWeight = FontWeight.SemiBold)
        Hint(a.detail)
        if (a.active) {
            TextButton(onClick = onAck) { Text("Tandai sudah dilihat") }
        } else {
            Hint("Selesai")
        }
    }
}
