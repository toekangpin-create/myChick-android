package id.mychick.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * HMI memakai layanan GATT bergaya Nordic UART (NUS). Cocok dengan pustaka NimBLE di ESP32-S3.
 * Aplikasi menulis ke RX, HMI mengirim lewat notifikasi TX.
 */
object BleUuids {
    val SERVICE: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
    val RX: UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E")
    val TX: UUID = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E")
    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
}

data class BleDevice(val name: String, val address: String, val rssi: Int)

object BlePermissions {
    val required: List<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    fun granted(context: Context): Boolean = required.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
}

object BleScanner {
    /** Memindai perangkat BLE selama [timeoutMs]. Hanya perangkat yang punya nama yang ditampilkan. */
    @SuppressLint("MissingPermission")
    fun scan(context: Context, timeoutMs: Long = 10_000): Flow<BleDevice> = callbackFlow {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val scanner = manager.adapter?.bluetoothLeScanner
        if (scanner == null) {
            close()
            awaitClose { }
        } else {
            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    val name = result.scanRecord?.deviceName ?: result.device.name
                    if (name != null) {
                        trySend(BleDevice(name, result.device.address, result.rssi))
                    }
                }

                override fun onScanFailed(errorCode: Int) {
                    close(IllegalStateException("Pemindaian gagal (kode $errorCode)"))
                }
            }
            scanner.startScan(callback)
            val stopper = launch {
                delay(timeoutMs)
                close()
            }
            awaitClose {
                stopper.cancel()
                scanner.stopScan(callback)
            }
        }
    }
}
