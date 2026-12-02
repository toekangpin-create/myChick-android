package id.mychick.app.data

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

sealed interface LinkStatus {
    data class Disconnected(val error: String? = null) : LinkStatus
    data object Connecting : LinkStatus
    data class Connected(val detail: String) : LinkStatus
}

/**
 * Jalur komunikasi ke HMI. Semua jalur membawa pesan JSON per baris yang sama.
 * Sekali pakai: setelah [disconnect] atau terputus, buat objek baru untuk menyambung lagi.
 *
 * [connect] harus langsung mengisi status Connecting (tanpa menunggu), supaya
 * pemanggil bisa menunggu status berubah ke Disconnected atau Connected.
 */
interface HmiTransport {
    val status: StateFlow<LinkStatus>

    /** Satu elemen = satu pesan JSON utuh (tanpa karakter newline). */
    val incoming: SharedFlow<String>

    fun connect()
    fun disconnect()
    suspend fun send(line: String): Boolean
}
