package id.mychick.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.mychick.app.MainViewModel
import id.mychick.app.logic.DefaultStrain
import id.mychick.app.logic.FeedCalc
import id.mychick.app.logic.Fmt
import id.mychick.app.logic.PerformanceCalc
import id.mychick.app.logic.SimInput
import id.mychick.app.logic.SimulationCalc
import java.time.LocalDate
import java.time.format.DateTimeParseException

@Composable
fun DataHubScreen(onOpen: (String) -> Unit) {
    ScreenColumn {
        ScreenTitle("Data ayam", "Produksi, harian, performa, dan hitungan")
        val items = listOf(
            Triple(Routes.PRODUCTION, "Data produksi", "Tanggal chick-in, jumlah DOC, bobot awal"),
            Triple(Routes.DAILY, "Data harian", "Bobot, kematian, penjualan, pakan (zak)"),
            Triple(Routes.PERFORMANCE, "Performa", "IP, FCR, feed intake, water intake"),
            Triple(Routes.FEED, "Kalkulator pakan", "Berdasarkan umur atau bobot, satuan zak"),
            Triple(Routes.SIMULATION, "Simulasi produksi", "Perkiraan biaya, pendapatan, dan laba")
        )
        for ((route, title, sub) in items) {
            SectionCard {
                Row(Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(route) }
                    .padding(vertical = 4.dp)) {
                    Column {
                        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Hint(sub)
                    }
                }
            }
        }
    }
}

@Composable
fun ProductionScreen(vm: MainViewModel) {
    val prod by vm.production.collectAsState()
    val p = prod
    var date by remember(p) { mutableStateOf(p?.chickInDate ?: LocalDate.now().toString()) }
    var doc by remember(p) { mutableStateOf(p?.doc?.toString() ?: "") }
    var w0 by remember(p) { mutableStateOf(p?.initialWeightG?.let { Fmt.num(it, 1) } ?: "42") }
    ScreenColumn {
        ScreenTitle("Data produksi", "Disimpan di memori HMI")
        SectionCard {
            TextInput("Tanggal chick-in (tahun-bulan-tanggal)", date, { date = it })
            NumberField("Jumlah DOC", doc, { doc = it }, suffix = "ekor", integer = true)
            NumberField("Bobot awal", w0, { w0 = it }, suffix = "gram")
        }
        val parsedDate = try {
            LocalDate.parse(date.trim())
        } catch (e: DateTimeParseException) {
            null
        }
        val docInt = doc.toIntOrNull()
        val weight = Fmt.parse(w0)
        val valid = parsedDate != null && docInt != null && docInt > 0 && weight != null && weight > 0
        if (!valid) Hint("Tulis tanggal seperti 2026-11-12, jumlah DOC, dan bobot awal.", MC.Amber)
        PrimaryButton("Simpan ke HMI", enabled = valid) {
            vm.setProduction(parsedDate.toString(), docInt!!, weight!!)
        }
    }
}

@Composable
fun DailyScreen(vm: MainViewModel) {
    val records by vm.daily.collectAsState()
    val state by vm.state.collectAsState()
    var day by remember { mutableStateOf("") }
    var weight by remember { mutableStateOf("") }
    var deaths by remember { mutableStateOf("0") }
    var sold by remember { mutableStateOf("0") }
    var zak by remember { mutableStateOf("") }
    val suggestedDay = state?.ageDays?.toString() ?: ""

    ScreenColumn {
        ScreenTitle("Data harian", "Catatan per hari, pakan dalam zak (1 zak = 50 kg)")
        SectionCard("Isi atau ubah satu hari") {
            NumberField("Hari ke", day, { day = it }, integer = true)
            if (day.isBlank() && suggestedDay.isNotBlank()) Hint("Umur di HMI: hari ke-$suggestedDay")
            NumberField("Bobot rata-rata", weight, { weight = it }, suffix = "gram")
            NumberField("Kematian", deaths, { deaths = it }, suffix = "ekor", integer = true)
            NumberField("Penjualan", sold, { sold = it }, suffix = "ekor", integer = true)
            NumberField("Pakan terpakai", zak, { zak = it }, suffix = "zak")
            val d = day.toIntOrNull()
            val w = Fmt.parse(weight)
            val dead = deaths.toIntOrNull()
            val s = sold.toIntOrNull()
            val z = Fmt.parse(zak)
            val valid = d != null && d > 0 && w != null && w > 0 && dead != null && dead >= 0 &&
                s != null && s >= 0 && z != null && z >= 0
            PrimaryButton("Simpan hari ini", enabled = valid) {
                vm.setDaily(d!!, w!!, dead!!, s!!, z!!)
            }
        }
        SectionCard("Riwayat") {
            if (records.isEmpty()) Hint("Belum ada catatan.")
            for (r in records.sortedByDescending { it.day }) {
                Row(Modifier
                    .fillMaxWidth()
                    .clickable {
                        day = r.day.toString()
                        weight = Fmt.num(r.avgWeightG, 0)
                        deaths = r.deaths.toString()
                        sold = r.sold.toString()
                        zak = Fmt.num(r.feedZak, 1)
                    },
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Hari ${r.day}", fontWeight = FontWeight.Medium)
                    Hint("${Fmt.num(r.avgWeightG)} g · mati ${r.deaths} · jual ${r.sold} · ${Fmt.num(r.feedZak, 1)} zak")
                }
            }
            if (records.isNotEmpty()) Hint("Ketuk satu baris untuk mengubahnya.")
        }
    }
}

@Composable
fun PerformanceScreen(vm: MainViewModel) {
    val prod by vm.production.collectAsState()
    val records by vm.daily.collectAsState()
    ScreenColumn {
        ScreenTitle("Performa", "Dihitung dari data produksi dan harian")
        val p = prod
        val r = if (p != null) PerformanceCalc.compute(p, records) else null
        if (r == null) {
            SectionCard { Hint("Isi data produksi dan minimal satu catatan harian dulu.") }
            return@ScreenColumn
        }
        StatRow(
            Triple("IP", Fmt.num(r.ip), MC.Green),
            Triple("FCR", Fmt.num(r.fcr, 2), MC.Ink)
        )
        StatRow(
            Triple("Deplesi", Fmt.num(r.depletionPct, 2) + " %", MC.Ink),
            Triple("Bobot", Fmt.num(r.avgWeightG) + " g", MC.Ink)
        )
        SectionCard("Rincian hari ke-${r.ageDays}") {
            KeyValue("Populasi hidup", Fmt.int(r.population) + " ekor")
            KeyValue("Total kematian", Fmt.int(r.deathsTotal) + " ekor")
            KeyValue("Total terjual", Fmt.int(r.soldTotal) + " ekor")
            KeyValue("Pertambahan bobot harian", Fmt.num(r.adgG, 1) + " g/hari")
            KeyValue("Feed intake hari ini", Fmt.num(r.feedIntakeGPerBird, 1) + " g/ekor")
            KeyValue("Water intake hari ini",
                r.waterIntakeMlPerBird?.let { Fmt.num(it, 0) + " ml/ekor" } ?: "tidak ada data")
            KeyValue("Rasio air : pakan", r.waterToFeedRatio?.let { Fmt.num(it, 2) } ?: "tidak ada data")
            KeyValue("Total pakan", Fmt.num(r.totalFeedZak, 1) + " zak (" + Fmt.num(r.totalFeedKg) + " kg)")
        }
        Hint("IP = (100 − deplesi %) × bobot kg ÷ (FCR × umur) × 100. FCR = pakan ÷ (bobot hidup + terjual).")
    }
}

@Composable
fun FeedCalcScreen(vm: MainViewModel) {
    val strain by vm.strain.collectAsState()
    val prod by vm.production.collectAsState()
    val records by vm.daily.collectAsState()
    val table = strain ?: DefaultStrain.table
    val p = prod
    val perf = if (p != null) PerformanceCalc.compute(p, records) else null
    val defaultPop = perf?.population ?: p?.doc ?: 0

    var byAge by remember { mutableStateOf(true) }
    var input by remember { mutableStateOf("") }
    var pop by remember(defaultPop) { mutableStateOf(if (defaultPop > 0) defaultPop.toString() else "") }

    ScreenColumn {
        ScreenTitle("Kalkulator pakan", "Standar strain: ${table.name}")
        if (strain == null) {
            Hint("Standar dari HMI belum diterima, memakai tabel contoh.", MC.Amber)
        }
        SectionCard {
            ChoiceRow(listOf(true, false), byAge, { if (it) "Berdasarkan umur" else "Berdasarkan bobot" }) {
                byAge = it
                input = ""
            }
            NumberField(if (byAge) "Umur" else "Bobot rata-rata", input, { input = it },
                suffix = if (byAge) "hari" else "gram")
            NumberField("Populasi", pop, { pop = it }, suffix = "ekor", integer = true)
        }
        val x = Fmt.parse(input)
        val n = pop.toIntOrNull()
        val est = if (x != null && n != null && n > 0) {
            if (byAge) FeedCalc.byAge(table.rows, x, n) else FeedCalc.byWeight(table.rows, x, n)
        } else null
        if (est == null) {
            Hint("Isi ${if (byAge) "umur" else "bobot"} dan populasi untuk melihat hasil.")
        } else {
            StatRow(
                Triple("Pakan per hari", Fmt.num(est.zak, 1) + " zak", MC.Green),
                Triple("Dibulatkan", est.zakRoundedUp.toString() + " zak", MC.Ink)
            )
            SectionCard("Rincian") {
                KeyValue("Per ekor", Fmt.num(est.gramsPerBird, 1) + " g")
                KeyValue("Total", Fmt.num(est.totalKg, 1) + " kg")
                KeyValue("Kebutuhan 7 hari ke depan", Fmt.num(est.zakNext7Days, 1) + " zak")
                if (!byAge) KeyValue("Setara umur", Fmt.num(est.equivalentAgeDays, 1) + " hari")
            }
        }
    }
}

@Composable
fun SimulationScreen() {
    var pop by remember { mutableStateOf("5000") }
    var age by remember { mutableStateOf("35") }
    var zak by remember { mutableStateOf("") }
    var birds by remember { mutableStateOf("") }
    var kg by remember { mutableStateOf("") }
    var doc by remember { mutableStateOf("") }
    var feed by remember { mutableStateOf("") }
    var ovk by remember { mutableStateOf("") }
    var meat by remember { mutableStateOf("") }

    ScreenColumn {
        ScreenTitle("Simulasi produksi", "Hasil dihitung langsung dari isian, tidak dikirim ke HMI")
        SectionCard("Populasi dan panen") {
            NumberField("Populasi awal", pop, { pop = it }, suffix = "ekor")
            NumberField("Umur panen", age, { age = it }, suffix = "hari")
            NumberField("Ayam dipanen", birds, { birds = it }, suffix = "ekor")
            NumberField("Total bobot panen", kg, { kg = it }, suffix = "kg")
            NumberField("Total pakan", zak, { zak = it }, suffix = "zak")
        }
        SectionCard("Harga") {
            NumberField("Harga DOC per ekor", doc, { doc = it }, suffix = "Rp")
            NumberField("Harga pakan per zak", feed, { feed = it }, suffix = "Rp")
            NumberField("OVK per ekor", ovk, { ovk = it }, suffix = "Rp")
            NumberField("Harga jual per kg", meat, { meat = it }, suffix = "Rp")
        }
        val v = listOf(pop, age, birds, kg, zak, doc, feed, ovk, meat).map { Fmt.parse(it) }
        val result = if (v.all { it != null }) {
            SimulationCalc.calculate(
                SimInput(v[0]!!, v[1]!!, v[4]!!, v[2]!!, v[3]!!, v[5]!!, v[6]!!, v[7]!!, v[8]!!)
            )
        } else null

        PrimaryButton("Kosongkan semua") {
            pop = ""; age = ""; zak = ""; birds = ""; kg = ""
            doc = ""; feed = ""; ovk = ""; meat = ""
        }
        if (result == null) {
            Hint("Lengkapi semua isian dengan angka yang masuk akal untuk melihat hasil.")
        } else {
            StatRow(
                Triple("Laba", Fmt.rupiah(result.profit), if (result.profit >= 0) MC.Green else MC.Red),
                Triple("IP", Fmt.num(result.ip), MC.Ink)
            )
            StatRow(
                Triple("FCR", Fmt.num(result.fcr, 2), MC.Ink),
                Triple("HPP per kg", Fmt.rupiah(result.costPerKg), MC.Ink)
            )
            SectionCard("Biaya dan pendapatan") {
                KeyValue("Biaya DOC", Fmt.rupiah(result.docCost))
                KeyValue("Biaya pakan", Fmt.rupiah(result.feedCost))
                KeyValue("Biaya OVK", Fmt.rupiah(result.ovkCost))
                KeyValue("Total biaya", Fmt.rupiah(result.totalCost))
                KeyValue("Pendapatan", Fmt.rupiah(result.revenue))
                KeyValue("Laba per ekor", Fmt.rupiah(result.profitPerBird))
                KeyValue("Laba per kg", Fmt.rupiah(result.profitPerKg))
            }
            SectionCard("Produksi") {
                KeyValue("Bobot rata-rata", Fmt.num(result.avgWeightKg, 2) + " kg")
                KeyValue("Mortalitas", Fmt.num(result.mortalityPct, 2) + " % (" + Fmt.num(result.deaths) + " ekor)")
            }
        }
    }
}
