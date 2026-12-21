package com.salmix.neonhockey

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class GameState(
    val s1: Int = 0,
    val s2: Int = 0,
    val mode: String = "hockey",
    val ev: String = "",
    val seq: Int = 0
)

class GameWsClient(
    private val onStatus: (Boolean, String) -> Unit,
    private val onState: (GameState) -> Unit
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(10, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var ws: WebSocket? = null

    @Volatile
    var isConnected: Boolean = false
        private set

    fun connect(ip: String) {
        disconnect()
        val cleanIp = ip.trim()
        if (cleanIp.isEmpty()) {
            onStatus(false, "آی‌پی کامپیوتر خالی است")
            return
        }
        onStatus(false, "در حال اتصال به $cleanIp...")
        val req = Request.Builder().url("ws://$cleanIp:8081").build()
        ws = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                isConnected = true
                onStatus(true, "متصل به $cleanIp")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val obj = JSONObject(text)
                    val st = GameState(
                        s1 = obj.optInt("s1", 0),
                        s2 = obj.optInt("s2", 0),
                        mode = obj.optString("mode", "hockey"),
                        ev = obj.optString("ev", ""),
                        seq = obj.optInt("seq", 0)
                    )
                    onState(st)
                } catch (_: Exception) {
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isConnected = false
                onStatus(false, "قطع شد")
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isConnected = false
                onStatus(false, "خطا: ${t.message ?: "اتصال برقرار نشد"}")
            }
        })
    }

    fun send(msg: String) {
        if (isConnected) {
            ws?.send(msg)
        }
    }

    fun disconnect() {
        isConnected = false
        try {
            ws?.close(1000, "bye")
        } catch (_: Exception) {
        }
        ws = null
    }
}
