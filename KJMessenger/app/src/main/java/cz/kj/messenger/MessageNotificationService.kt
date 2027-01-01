package cz.kj.messenger

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.content.pm.ServiceInfo
import android.graphics.Color
import okhttp3.*
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class MessageNotificationService : Service() {\n\n    // BUILD 161: notification preferences are read from the service SharedPreferences.

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var backend: SupabaseClient
    private val seen = ConcurrentHashMap.newKeySet<String>()
    private var primed = false
    private var realtimeSocket: WebSocket? = null
    private var realtimeConnected = false
    private var realtimeRetryMs = 2000L
    private var heartbeatRef = 100
    private val realtimeHandler = Handler(Looper.getMainLooper())
    private val realtimeClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val poller = object : Runnable {
        override fun run() {
            pollMessages()
        }
    }

    override fun onCreate() {
        super.onCreate()
        backend = SupabaseClient(this)
        createMessageChannel()
        loadSeen()
        createServiceChannel()
        startAsForeground()
        connectRealtime()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        handler.removeCallbacks(poller)
        handler.post(poller)
        return START_STICKY
    }

    private fun startAsForeground() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            this, 9900, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        )
        val notification = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, "icq_background")
                .setSmallIcon(R.drawable.icq_flower)
                .setContentTitle("ICQ Messenger")
                .setContentText("Připojeno – kontroluji nové zprávy")
                .setOngoing(true)
                .setContentIntent(pending)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setPriority(Notification.PRIORITY_LOW)
                .build()
        } else {
            Notification.Builder(this)
                .setSmallIcon(R.drawable.icq_flower)
                .setContentTitle("ICQ Messenger")
                .setContentText("Připojeno – kontroluji nové zprávy")
                .setOngoing(true)
                .setContentIntent(pending)
                .setPriority(Notification.PRIORITY_LOW)
                .build()
        }

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(9900, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING)
        } else {
            startForeground(9900, notification)
        }
    }

    private fun createServiceChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel("icq_background") == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    "icq_background",
                    "ICQ – připojení na pozadí",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Udržuje ICQ Messenger připojený pro nové zprávy."
                }
            )
        }
    }

    private fun pollMessages() {
        val access = getSharedPreferences("kj_messenger", Context.MODE_PRIVATE)
            .getString("supabase_access_token", "") ?: ""
        if (access.isBlank()) {
            handler.postDelayed(poller, 30000)
            return
        }

        backend.loadContacts { ok, contacts, _ ->
            if (!ok) {
                handler.postDelayed(poller, 30000)
                return@loadContacts
            }

            var pending = contacts.size
            if (pending == 0) {
                handler.postDelayed(poller, 5000)
                return@loadContacts
            }

            contacts.forEach { contact ->
                val uid = contact.optString("user_id")
                val name = contact.optString("nickname", "ICQ")
                if (uid.isBlank()) {
                    if (--pending == 0) handler.postDelayed(poller, 5000)
                    return@forEach
                }

                backend.loadMessages(uid) { loaded, messages, _ ->
                    if (loaded) {
                        for (i in 0 until messages.length()) {
                            val m = messages.optJSONObject(i) ?: continue
                            val id = m.optString("id")
                            if (id.isBlank() || m.optString("sender_id") == getSharedPreferences("kj_messenger", Context.MODE_PRIVATE).getString("supabase_user_id", "")) continue

                            if (!primed) {
                                seen.add(id)
                            } else if (seen.add(id)) {
                                saveSeen()
                                val contactUin = contact.optString("uin", "")
                                val muted = getSharedPreferences("kj_messenger", Context.MODE_PRIVATE).getBoolean("mute_" + contactUin, false)
                                if (!muted && !getSharedPreferences("kj_messenger", Context.MODE_PRIVATE).getBoolean("app_foreground", false)) {
                                    showMessageNotification(name, m.optString("body"))
                                }
                            }
                        }
                    }

                    pending--
                    if (pending <= 0) {
                        primed = true
                        saveSeen()
                        handler.postDelayed(poller, 5000)
                    }
                }
            }
        }
    }

    private fun connectRealtime() {
        val prefs = getSharedPreferences("kj_messenger", Context.MODE_PRIVATE)
        val access = prefs.getString("supabase_access_token", "") ?: ""
        val me = prefs.getString("supabase_user_id", "") ?: ""
        if (access.isBlank() || me.isBlank()) {
            realtimeHandler.postDelayed({ connectRealtime() }, 5000)
            return
        }

        realtimeSocket?.close(1000, "reconnect")
        realtimeSocket = null
        realtimeConnected = false

        val realtimeUrl = SupabaseClient.BASE_URL + "/realtime/v1/websocket?apikey=" +
            SupabaseClient.PUBLISHABLE_KEY + "&vsn=1.0.0"
        val request = Request.Builder().url(realtimeUrl).build()
        realtimeSocket = realtimeClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                realtimeConnected = true
                realtimeRetryMs = 2000L
                val payload = JSONObject()
                    .put("config", JSONObject()
                        .put("broadcast", JSONObject().put("self", false))
                        .put("presence", JSONObject().put("key", ""))
                        .put("postgres_changes", org.json.JSONArray()
                            .put(JSONObject()
                                .put("event", "INSERT")
                                .put("schema", "public")
                                .put("table", "messages")
                                .put("filter", "receiver_id=eq.$me"))))
                    .put("access_token", access)

                val join = JSONObject()
                    .put("topic", "realtime:icq_messages_$me")
                    .put("event", "phx_join")
                    .put("payload", payload)
                    .put("ref", "1")
                webSocket.send(join.toString())
                scheduleRealtimeHeartbeat()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val root = JSONObject(text)
                    if (root.optString("event") == "postgres_changes") {
                        val data = root.optJSONObject("payload")
                            ?.optJSONObject("data")
                        val record = data?.optJSONObject("record") ?: return
                        handleRealtimeMessage(record)
                    }
                } catch (_: Exception) {
                    // Polling remains as a fallback if a realtime payload is malformed.
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                realtimeConnected = false
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                realtimeConnected = false
                scheduleRealtimeReconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                realtimeConnected = false
                scheduleRealtimeReconnect()
            }
        })
    }

    private fun handleRealtimeMessage(record: JSONObject) {
        val prefs = getSharedPreferences("kj_messenger", Context.MODE_PRIVATE)
        val me = prefs.getString("supabase_user_id", "") ?: ""
        val id = record.optString("id")
        val senderId = record.optString("sender_id")
        if (id.isBlank() || senderId.isBlank() || senderId == me) return
        if (!seen.add(id)) return

        saveSeen()
        val name = prefs.getString("name_for_$senderId", "")?.takeIf { it.isNotBlank() } ?: "ICQ"
        val muted = prefs.getBoolean("mute_uid_" + senderId, false)
        if (!muted && !prefs.getBoolean("app_foreground", false)) {
            showMessageNotification(name, record.optString("body"))
        }
    }

    private fun scheduleRealtimeHeartbeat() {
        realtimeHandler.removeCallbacksAndMessages(null)
        realtimeHandler.postDelayed(object : Runnable {
            override fun run() {
                val socket = realtimeSocket
                if (!realtimeConnected || socket == null) return
                heartbeatRef++
                socket.send(JSONObject()
                    .put("topic", "phoenix")
                    .put("event", "heartbeat")
                    .put("payload", JSONObject())
                    .put("ref", heartbeatRef.toString())
                    .toString())
                realtimeHandler.postDelayed(this, 25000)
            }
        }, 25000)
    }

    private fun scheduleRealtimeReconnect() {
        realtimeHandler.removeCallbacksAndMessages(null)
        val delay = realtimeRetryMs.coerceAtMost(30000L)
        realtimeRetryMs = (realtimeRetryMs * 2).coerceAtMost(30000L)
        realtimeHandler.postDelayed({ connectRealtime() }, delay)
    }

    private fun createMessageChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel("icq_messages_v3") == null) {
            val sound = android.net.Uri.parse(
                "\${android.content.ContentResolver.SCHEME_ANDROID_RESOURCE}://$packageName/${R.raw.icq_message}"
            )
            val audio = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            manager.createNotificationChannel(
                NotificationChannel("icq_messages_v3", "ICQ zprávy", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Nové zprávy v ICQ Messengeru"
                    setSound(sound, audio)
                }
            )
        }
    }

    private fun showMessageNotification(sender: String, body: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val prefs = getSharedPreferences("kj_messenger", Context.MODE_PRIVATE)
        val id = prefs.getInt("background_notification_id", 8000)
        prefs.edit().putInt("background_notification_id", if (id >= 8999) 8000 else id + 1).apply()

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            this, id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        )

        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, "icq_messages_v3")
        } else {
            Notification.Builder(this)
                .setSound(null, null)
        }

        builder.setSmallIcon(R.drawable.icq_flower)
            .setContentTitle("ICQ Messenger • $sender")
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setPriority(Notification.PRIORITY_HIGH)

        manager.notify(id, builder.build())
    }

    private fun loadSeen() {
        val raw = getSharedPreferences("kj_messenger", Context.MODE_PRIVATE)
            .getString("background_seen_ids", "") ?: ""
        if (raw.isNotBlank()) raw.split("|").filter { it.isNotBlank() }.forEach { seen.add(it) }
    }

    private fun saveSeen() {
        val ids = seen.toList().takeLast(400)
        getSharedPreferences("kj_messenger", Context.MODE_PRIVATE)
            .edit().putString("background_seen_ids", ids.joinToString("|")).apply()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        realtimeHandler.removeCallbacksAndMessages(null)
        realtimeSocket?.close(1000, "service stopped")
        realtimeSocket = null
        realtimeClient.dispatcher.executorService.shutdown()
        backend.close()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
