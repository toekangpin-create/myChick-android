package id.mychick.app.data

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream

/**
 * Transport BLE ke HMI lewat layanan NUS. Pesan JSON dipecah sesuai MTU saat menulis,
 * dan disusun ulang per baris ('\n') saat menerima notifikasi.
 */
@SuppressLint("MissingPermission")
class BleTransport(
    private val context: Context,
    private val address: String
) : HmiTransport {

    private val _status = MutableStateFlow<LinkStatus>(LinkStatus.Disconnected())
    override val status: StateFlow<LinkStatus> = _status.asStateFlow()

    private val _incoming = MutableSharedFlow<String>(extraBufferCapacity = 128)
    override val incoming: SharedFlow<String> = _incoming.asSharedFlow()

    private var gatt: BluetoothGatt? = null
    private var rxChar: BluetoothGattCharacteristic? = null
    private var txChar: BluetoothGattCharacteristic? = null
    private var deviceName: String = address

    @Volatile
    private var mtu = 23

    @Volatile
    private var pendingWrite: CompletableDeferred<Boolean>? = null
    private val writeMutex = Mutex()
    private val rxBuffer = ByteArrayOutputStream()

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, st: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && st == BluetoothGatt.GATT_SUCCESS) {
                g.discoverServices()
            } else {
                val error = if (st != BluetoothGatt.GATT_SUCCESS) "Koneksi BLE terputus (kode $st)" else null
                closeGatt(error)
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, st: Int) {
            val service = g.getService(BleUuids.SERVICE)
            val rx = service?.getCharacteristic(BleUuids.RX)
            val tx = service?.getCharacteristic(BleUuids.TX)
            if (st != BluetoothGatt.GATT_SUCCESS || rx == null || tx == null) {
                closeGatt("Layanan HMI tidak ditemukan di perangkat ini")
                return
            }
            rxChar = rx
            txChar = tx
            if (!g.requestMtu(247)) enableNotifications(g)
        }

        override fun onMtuChanged(g: BluetoothGatt, newMtu: Int, st: Int) {
            if (st == BluetoothGatt.GATT_SUCCESS) mtu = newMtu
            enableNotifications(g)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, st: Int) {
            if (st == BluetoothGatt.GATT_SUCCESS) {
                _status.value = LinkStatus.Connected(deviceName)
            } else {
                closeGatt("Gagal mengaktifkan notifikasi BLE")
            }
        }

        override fun onCharacteristicWrite(
            g: BluetoothGatt,
            c: BluetoothGattCharacteristic,
            st: Int
        ) {
            pendingWrite?.complete(st == BluetoothGatt.GATT_SUCCESS)
        }

        // Android 12 ke bawah
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            val bytes = c.value
            if (bytes != null) handleBytes(bytes)
        }

        // Android 13 ke atas
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            c: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleBytes(value)
        }
    }

    override fun connect() {
        _status.value = LinkStatus.Connecting
        try {
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
            val adapter = manager.adapter
            if (adapter == null || !adapter.isEnabled) {
                _status.value = LinkStatus.Disconnected("Bluetooth belum aktif")
                return
            }
            val device = adapter.getRemoteDevice(address)
            deviceName = device.name ?: address
            gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        } catch (e: SecurityException) {
            _status.value = LinkStatus.Disconnected("Izin Bluetooth belum diberikan")
        } catch (e: IllegalArgumentException) {
            _status.value = LinkStatus.Disconnected("Alamat perangkat tidak valid")
        }
    }

    override fun disconnect() {
        try {
            gatt?.disconnect()
        } catch (e: SecurityException) {
            // diabaikan: izin dicabut saat berjalan
        }
        closeGatt(null)
    }

    @Suppress("DEPRECATION")
    override suspend fun send(line: String): Boolean = writeMutex.withLock {
        val g = gatt ?: return@withLock false
        val rx = rxChar ?: return@withLock false
        val data = (line + "\n").toByteArray(Charsets.UTF_8)
        val chunkSize = (mtu - 3).coerceAtLeast(20)
        var offset = 0
        while (offset < data.size) {
            val end = minOf(offset + chunkSize, data.size)
            val done = CompletableDeferred<Boolean>()
            pendingWrite = done
            rx.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            rx.value = data.copyOfRange(offset, end)
            val started = try {
                g.writeCharacteristic(rx)
            } catch (e: SecurityException) {
                false
            }
            if (!started) return@withLock false
            val ok = withTimeoutOrNull(5000) { done.await() } ?: false
            if (!ok) return@withLock false
            offset = end
        }
        true
    }

    @Suppress("DEPRECATION")
    private fun enableNotifications(g: BluetoothGatt) {
        val tx = txChar
        val cccd = tx?.getDescriptor(BleUuids.CCCD)
        if (tx == null || cccd == null) {
            closeGatt("Karakteristik TX tidak ditemukan")
            return
        }
        g.setCharacteristicNotification(tx, true)
        cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        g.writeDescriptor(cccd)
    }

    private fun handleBytes(bytes: ByteArray) {
        synchronized(rxBuffer) {
            rxBuffer.write(bytes)
            val data = rxBuffer.toByteArray()
            var start = 0
            for (i in data.indices) {
                if (data[i] == NEWLINE) {
                    _incoming.tryEmit(String(data, start, i - start, Charsets.UTF_8))
                    start = i + 1
                }
            }
            rxBuffer.reset()
            if (start < data.size) rxBuffer.write(data, start, data.size - start)
        }
    }

    private fun closeGatt(error: String?) {
        try {
            gatt?.close()
        } catch (e: SecurityException) {
            // diabaikan
        }
        gatt = null
        rxChar = null
        txChar = null
        _status.value = LinkStatus.Disconnected(error)
    }

    private companion object {
        const val NEWLINE: Byte = 10
    }
}
