# myChick (Android)

Aplikasi pendamping HMI kandang closed house (ESP32-S3). Kotlin + Jetpack Compose.
Memantau dan mengatur perangkat (mode global SUHU/WAKTU/SMART, blower, pad, heater, lampu),
mengelola data produksi dan harian, performa (IP, FCR, feed/water intake), kalkulator pakan, dan simulasi produksi.
Koneksi: Demo, BLE, Wi-Fi (WebSocket), atau MQTT. Protokol ada di `docs/PROTOCOL.md`.

## Cara membangun APK
**Android Studio**: File → Open folder ini → tunggu sinkronisasi Gradle → Build → Build APK(s).
Hasil: `app/build/outputs/apk/debug/app-debug.apk`.

**GitHub Actions**: unggah folder ini ke repositori GitHub. Workflow `.github/workflows/build-apk.yml`
menjalankan tes dan membangun APK; unduh dari tab Actions → Artifacts.

Perlu JDK 17. Android minimal 8.0 (API 26).

## Mencoba tanpa HMI
Buka aplikasi → tab Alarm → Pengaturan koneksi → pilih Demo → Simpan dan sambungkan.

## Catatan
- Kode ini belum pernah dikompilasi oleh pembuatnya; hanya logika murni (`logic/`) yang sudah dikompilasi dan diuji.
  Bila build gagal, salin pesan errornya untuk diperbaiki.
- Kata sandi MQTT disimpan di SharedPreferences biasa.
- Font memakai bawaan sistem.
"# myChick-android" 
"# myChick-android" 
