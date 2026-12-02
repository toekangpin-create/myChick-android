package id.mychick.app.data

import id.mychick.app.model.ConnectionConfig
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttCallback
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttException
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import java.util.UUID

/**
 * Transport MQTT lewat broker. HMI mengirim semua pesan ke "<base>/state",
 * aplikasi mengirim perintah ke "<base>/cmd".
 */
class MqttTransport(private val config: ConnectionConfig) : HmiTransport {

    private val _status = MutableStateFlow<LinkStatus>(LinkStatus.Disconnected())
    override val status: StateFlow<LinkStatus> = _status.asStateFlow()

    private val _incoming = MutableSharedFlow<String>(extraBufferCapacity = 128)
    override val incoming: SharedFlow<String> = _incoming.asSharedFlow()

    private var client: MqttAsyncClient? = null

    private val baseTopic: String
        get() = config.mqttBaseTopic.trim().trimEnd('/')
    private val stateTopic: String
        get() = "$baseTopic/state"
    private val commandTopic: String
        get() = "$baseTopic/cmd"

    override fun connect() {
        _status.value = LinkStatus.Connecting
        try {
            val scheme = if (config.mqttTls) "ssl" else "tcp"
            val uri = "$scheme://${config.mqttHost}:${config.mqttPort}"
            val clientId = "mychick-" + UUID.randomUUID().toString().take(8)
            val c = MqttAsyncClient(uri, clientId, MemoryPersistence())
            c.setCallback(object : MqttCallback {
                override fun connectionLost(cause: Throwable?) {
                    _status.value = LinkStatus.Disconnected(cause?.message ?: "Koneksi MQTT terputus")
                }

                override fun messageArrived(topic: String?, message: MqttMessage?) {
                    val text = message?.payload?.toString(Charsets.UTF_8) ?: return
                    for (line in text.split('\n')) {
                        if (line.isNotBlank()) _incoming.tryEmit(line)
                    }
                }

                override fun deliveryComplete(token: IMqttDeliveryToken?) {}
            })

            val options = MqttConnectOptions().apply {
                isCleanSession = true
                connectionTimeout = 10
                keepAliveInterval = 30
                if (config.mqttUser.isNotBlank()) {
                    userName = config.mqttUser
                    password = config.mqttPassword.toCharArray()
                }
            }
            client = c
            c.connect(options, null, object : IMqttActionListener {
                override fun onSuccess(asyncActionToken: IMqttToken?) {
                    subscribe(c)
                }

                override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                    _status.value = LinkStatus.Disconnected(exception?.message ?: "Gagal terhubung ke broker")
                }
            })
        } catch (e: MqttException) {
            _status.value = LinkStatus.Disconnected(e.message ?: "Gagal memulai MQTT")
        } catch (e: IllegalArgumentException) {
            _status.value = LinkStatus.Disconnected("Alamat broker tidak valid")
        }
    }

    private fun subscribe(c: MqttAsyncClient) {
        try {
            c.subscribe(stateTopic, 1, null, object : IMqttActionListener {
                override fun onSuccess(asyncActionToken: IMqttToken?) {
                    _status.value = LinkStatus.Connected(config.mqttHost)
                }

                override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                    _status.value = LinkStatus.Disconnected(exception?.message ?: "Gagal berlangganan topik")
                }
            })
        } catch (e: MqttException) {
            _status.value = LinkStatus.Disconnected(e.message ?: "Gagal berlangganan topik")
        }
    }

    override fun disconnect() {
        try {
            client?.disconnect()
            client?.close()
        } catch (e: MqttException) {
            // diabaikan: koneksi sudah tertutup
        }
        client = null
        _status.value = LinkStatus.Disconnected()
    }

    override suspend fun send(line: String): Boolean {
        val c = client ?: return false
        if (!c.isConnected) return false
        return try {
            val message = MqttMessage(line.toByteArray(Charsets.UTF_8))
            message.qos = 1
            c.publish(commandTopic, message)
            true
        } catch (e: MqttException) {
            false
        }
    }
}
