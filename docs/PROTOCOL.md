# Protokol myChick ↔ HMI

Satu objek JSON per pesan. Lewat BLE dan WebSocket/MQTT isinya sama.
Di BLE setiap pesan diakhiri `\n` (pesan dipecah sesuai MTU lalu disusun ulang per baris).

## Jalur
- **BLE**: Nordic UART Service. Service `6E400001-B5A3-F393-E0A9-E50E24DCCA9E`.
  App menulis ke RX `6E400002-…`, HMI mengirim notifikasi di TX `6E400003-…`. MTU diminta 247.
  ESP32-S3 hanya mendukung BLE (bukan Bluetooth classic). Jangkauan sekitar 10 m.
- **Wi-Fi**: WebSocket `ws://<host>:<port>/ws`. Tanpa TLS (jaringan lokal saja).
- **MQTT**: HMI publish ke `<base>/state`, app publish ke `<base>/cmd`. QoS 1. TLS opsional.
  Secara bawaan app tidak mengirim perintah lewat MQTT sampai "kontrol jarak jauh" diizinkan di pengaturan.

## HMI → app
| `t` | Isi |
|---|---|
| `state` | `run` bool, `gm` "SUHU"/"WAKTU"/"SMART", `age` hari, `target` °C, `temp`, `rh`, `nh3`, `tank` %, `intake` bool, `rtc` "HH:mm", `autostart` detik, `autocycle` bool, `nodes` [{`n`,`d`,`ok`}], `dev` [{`f` lantai, `c` blower/pad/heater/lamp, `i` nomor, `on`, `en` (ikut mode global), `tt`, `ton`, `toff`, `u` s/m/h, `fb` opsional}] |
| `alarms` | `list` [{`id`, `sev` crit/warn/info, `title`, `detail`, `time`, `active`, `dev` opsional "lantai.kategori.nomor"}] |
| `prod` | `date` "yyyy-MM-dd", `doc`, `w0` gram |
| `daily` | `list` [{`d` hari, `w` gram, `dead`, `sold`, `zak`, `water` liter opsional}] |
| `strain` | `name`, `rows` [[umur hari, bobot g, pakan g/ekor], …] |

Angka desimal yang bulat boleh dikirim sebagai bilangan bulat (misal `27` untuk 27,0).

## app → HMI
| `t` | Isi |
|---|---|
| `get` | `what`:"all". HMI membalas state, alarms, prod, daily, strain |
| `set_gmode` | `mode` SUHU/WAKTU/SMART |
| `set_en` | `f`,`c`,`i`,`en` |
| `set_sp` | `f`,`c`,`i`,`tt`,`ton`,`toff`,`u` |
| `set_prod` | `date`,`doc`,`w0` |
| `set_daily` | `d`,`w`,`dead`,`sold`,`zak` |
| `set_cycle` | `auto` bool |
| `set_autostart` | `sec` |
| `ack` | `id` alarm |

Setelah menerima perintah, HMI sebaiknya mengirim ulang pesan terkait (misal `state`) supaya app ikut berubah.
Mode **Demo** di app (`DemoHmi.kt`) adalah contoh implementasi sisi HMI.

## Rumus di app
- 1 zak = 50 kg.
- FCR = pakan ÷ (biomassa hidup + terjual).
- IP = (100 − deplesi %) × bobot kg ÷ (FCR × umur) × 100.
