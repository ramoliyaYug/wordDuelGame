package yug.ramoliya.wordduelgame

import okhttp3.*
import okio.ByteString

class WebSocketManager {

    private val client = OkHttpClient()
    private var ws: WebSocket? = null

    fun connect(url: String, onMessage: (String) -> Unit) {
        val request = Request.Builder().url(url).build()

        ws = client.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                onMessage(text)
            }
        })
    }

    fun send(json: String) {
        ws?.send(json)
    }
}