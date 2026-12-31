package cz.kj.messenger

import android.os.Handler
import android.os.Looper
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class NetworkClient(
    private val onPresence: (uin: String, name: String, online: Boolean) -> Unit,
    private val onChat: (fromUin: String, fromName: String, text: String) -> Unit,
    private val onStatus: (String) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private val http = OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).build()
    private var presenceSocket: WebSocket? = null
    private var chatSocket: WebSocket? = null

    fun connectPresence(uin: String, name: String) {
        closePresence()
        val alias = java.net.URLEncoder.encode("${uin}|${name}", "UTF-8")
        val url = "wss://itty.ws/c/kjm/v1/presence?as=${alias}&announce=true&list=true&echo=true"
        presenceSocket = open(url, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                main.post { onStatus("Online serveru") }
            }
            override fun onMessage(webSocket: WebSocket, text: String) { handlePresence(text) }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                main.post { onStatus("Server není dostupný") }
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                main.post { onStatus("Odpojeno") }
            }
        })
    }

    private fun handlePresence(raw: String) {
        try {
            val o = JSONObject(raw)
            when (o.optString("type")) {
                "join" -> {
                    val users = o.optJSONArray("users") ?: return
                    for (i in 0 until users.length()) {
                        val u = users.optJSONObject(i) ?: continue
                        val parts = u.optString("alias").split("|", limit = 2)
                        if (parts.size == 2 && parts[0].isNotBlank()) {
                            main.post { onPresence(parts[0], parts[1], true) }
                        }
                    }
                }
                "leave" -> {
                    val parts = o.optString("alias").split("|", limit = 2)
                    if (parts.size == 2 && parts[0].isNotBlank()) {
                        main.post { onPresence(parts[0], parts[1], false) }
                    }
                }
            }
        } catch (_: Exception) {}
    }

    fun connectChat(myUin: String, otherUin: String) {
        closeChat()
        val channel = chatChannel(myUin, otherUin)
        val alias = java.net.URLEncoder.encode(myUin, "UTF-8")
        val url = "wss://itty.ws/c/${channel}?as=${alias}&echo=true"
        chatSocket = open(url, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                main.post { onStatus("Chat online") }
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val o = JSONObject(text)
                    val msg = o.opt("message")
                    val payload = when (msg) {
                        is JSONObject -> msg
                        is String -> JSONObject(msg)
                        else -> null
                    } ?: return
                    if (payload.optString("type") == "chat") {
                        val from = payload.optString("uin")
                        val name = payload.optString("name", from)
                        val body = payload.optString("text")
                        if (from.isNotBlank() && body.isNotBlank()) {
                            main.post { onChat(from, name, body) }
                        }
                    }
                } catch (_: Exception) {}
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                main.post { onStatus("Chat se nepodařilo připojit") }
            }
        })
    }

    fun sendChat(fromUin: String, fromName: String, text: String) {
        val payload = JSONObject()
            .put("type", "chat")
            .put("uin", fromUin)
            .put("name", fromName)
            .put("text", text)
            .put("time", System.currentTimeMillis())
        chatSocket?.send(payload.toString())
    }

    fun closeChat() {
        chatSocket?.close(1000, "switch")
        chatSocket = null
    }

    fun closePresence() {
        presenceSocket?.close(1000, "close")
        presenceSocket = null
    }

    fun close() {
        closeChat()
        closePresence()
        http.dispatcher.executorService.shutdown()
    }

    private fun open(url: String, listener: WebSocketListener): WebSocket =
        http.newWebSocket(Request.Builder().url(url).build(), listener)

    private fun chatChannel(a: String, b: String): String {
        val sorted = listOf(a, b).sorted().joinToString(":")
        val digest = MessageDigest.getInstance("SHA-256").digest(sorted.toByteArray())
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "kjm/v1/chat/${hex}"
    }
}
