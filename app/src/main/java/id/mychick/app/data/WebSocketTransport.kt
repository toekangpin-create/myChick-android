package id.mychick.app.data

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

/** Transport Wi-Fi: WebSocket ke HMI di jaringan lokal, alamat ws://host:port/ws. */
class WebSocketTransport(
    private val host: String,
    private val port: Int
) : HmiTransport {

    private val _status = MutableStateFlow<LinkStatus>(LinkStatus.Disconnected())
    override val status: StateFlow<LinkStatus> = _status.asStateFlow()

    private val _incoming = MutableSharedFlow<String>(extraBufferCapacity = 128)
    override val incoming: SharedFlow<String> = _incoming.asSharedFlow()

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private var socket: WebSocket? = null

    override fun connect() {
        _status.value = LinkStatus.Connecting
        val request = try {
            Request.Builder().url("ws://$host:$port/ws").build()
        } catch (e: IllegalArgumentException) {
            _status.value = LinkStatus.Disconnected("Alamat HMI tidak valid")
            return
        }
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _status.value = LinkStatus.Connected("$host:$port")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                for (line in text.split('\n')) {
                    if (line.isNotBlank()) _incoming.tryEmit(line)
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _status.value = LinkStatus.Disconnected()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _status.value = LinkStatus.Disconnected(t.message ?: "Gagal terhubung ke HMI")
            }
        })
    }

    override fun disconnect() {
        socket?.close(1000, null)
        socket = null
        _status.value = LinkStatus.Disconnected()
        client.dispatcher.executorService.shutdown()
    }

    override suspend fun send(line: String): Boolean = socket?.send(line) ?: false
}
