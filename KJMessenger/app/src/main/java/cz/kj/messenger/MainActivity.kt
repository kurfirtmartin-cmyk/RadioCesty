package cz.kj.messenger

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.os.Build
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Notification
import android.media.AudioAttributes
import android.view.Gravity
import android.view.View
import android.widget.*
import java.util.Locale
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {
    // ICQ classic-style presence, contacts, notifications and chat polling

    private lateinit var prefs: SharedPreferences
    private lateinit var root: LinearLayout
    private val green = Color.rgb(55, 170, 72)
    private val darkGreen = Color.rgb(36, 119, 49)
    private val pale = Color.rgb(235, 250, 224)
    private val border = Color.rgb(161, 210, 135)
    private var network: NetworkClient? = null
    private val onlineUins = mutableSetOf<String>()
    private var currentContactUin = ""
    private var currentContactName = ""
    private var currentContactUserId = ""
    private lateinit var backend: SupabaseClient
    private val presenceHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var currentMessages: LinearLayout? = null
    private var networkStatus: TextView? = null
    private var activeChatToken = 0
    private val seenMessageIds = mutableSetOf<String>()
    private val seenIncomingCallIds = mutableSetOf<String>()
    private val incomingCallHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var incomingCallPolling = false
    private var notificationId = 7000
    private val notificationChannelId = "icq_messages_v3"
    private var myPresenceStatus = "Online"
    private val contactStatusViews = mutableMapOf<String, TextView>()
    private val contactFlowerViews = mutableMapOf<String, RetroIconView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(201, 239, 181)
        window.navigationBarColor = Color.rgb(245, 250, 242)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        prefs = getSharedPreferences("kj_messenger", Context.MODE_PRIVATE)
        backend = SupabaseClient(this)
        createNotificationChannel()
        if (prefs.getBoolean("remember_login", false) && prefs.getString("supabase_access_token", "").orEmpty().isNotBlank()) {
            backend.refreshCurrentAccount { ok, account, _ ->
                if (ok && account != null) {
                    playSound(R.raw.icq_online)
                    showMessenger(account.nickname, account.uin)
                } else {
                    showLogin()
                }
            }
        } else {
            showLogin()
        }
        requestNotificationPermission()
        handleAuthIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean("app_foreground", true).apply()
            startIncomingCallPolling()
        }
    }

    override fun onPause() {
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean("app_foreground", false).apply()
            stopIncomingCallPolling()
        }
        super.onPause()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent != null) {
            setIntent(intent)
            handleAuthIntent(intent)
        }
    }

    private fun handleAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme != "icqmessenger" || data.host != "auth" || data.path != "/callback") return
        backend.restoreFromEmailRedirect(data) { ok, message, account ->
            if (ok && account != null) {
                backend.refreshCurrentAccount { freshOk, freshAccount, freshMessage ->
                    if (freshOk && freshAccount != null) {
                        playSound(R.raw.icq_online)
                        showMessenger(freshAccount.nickname, freshAccount.uin)
                        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(this, freshMessage, Toast.LENGTH_LONG).show()
                    }
                }
            } else {
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun base(): LinearLayout {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(245, 250, 242))
        }
        setContentView(root)
        root.setOnApplyWindowInsetsListener { v, insets ->
            v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, insets.systemWindowInsetBottom)
            insets
        }
        root.requestApplyInsets()
        return root
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun presenceColor(status: String): Int = when (status) {
        "Online" -> green
        "Pryč" -> Color.rgb(215, 175, 30)
        "Nerušit" -> Color.rgb(205, 55, 55)
        "Neviditelný", "Offline" -> Color.GRAY
        else -> green
    }
    private fun presenceFlower(status: String): String = when (status) {
        "Online" -> "flower_online"
        "Pryč" -> "flower_away"
        "Nerušit" -> "flower_dnd"
        "Neviditelný", "Offline" -> "flower_offline"
        else -> "flower_online"
    }
    private fun favoriteKey(uin: String) = "favorite_$uin"
    private fun muteKey(uin: String) = "mute_$uin"
    private fun isFavorite(uin: String) = prefs.getBoolean(favoriteKey(uin), false)
    private fun isMuted(uin: String) = prefs.getBoolean(muteKey(uin), false)
    private fun avatarKey(uin: String) = "contact_avatar_$uin"

    private fun contactAvatarKind(uin: String): String =
        prefs.getString(avatarKey(uin), "avatar_icq").orEmpty().ifBlank { "avatar_icq" }

    private fun showAvatarPicker(uin: String, avatarView: RetroIconView) {
        val avatars = listOf(
            "avatar_icq" to "Klasická ICQ květina",
            "avatar_boy" to "Retro kluk",
            "avatar_girl" to "Retro holka",
            "avatar_devil" to "Čertík",
            "avatar_alien" to "Mimozemšťan",
            "avatar_robot" to "Robot",
            "avatar_dog" to "Pejsek",
            "smile" to "Žlutý smajlík"
        )
        val current = contactAvatarKind(uin)
        var selected = avatars.indexOfFirst { it.first == current }.coerceAtLeast(0)

        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(4))
        }
        val scroll = ScrollView(this).apply { addView(list) }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Vyber ICQ avatar")
            .setView(scroll)
            .setNegativeButton("Zrušit", null)
            .create()

        avatars.forEachIndexed { index, pair ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(5), dp(8), dp(5))
                isClickable = true
                isFocusable = true
            }
            val icon = retroIcon(pair.first, 34f)
            val label = text(pair.second, 15f, darkGreen, index == selected)
            val check = text(if (index == selected) "✓" else "", 18f, green, true).apply {
                gravity = Gravity.CENTER
            }
            row.addView(icon, LinearLayout.LayoutParams(dp(54), dp(54)))
            row.addView(label, LinearLayout.LayoutParams(0, dp(54), 1f))
            row.addView(check, LinearLayout.LayoutParams(dp(34), dp(54)))
            row.setOnClickListener {
                selected = index
                prefs.edit().putString(avatarKey(uin), pair.first).apply()
                avatarView.setKind(pair.first)
                dialog.dismiss()
            }
            list.addView(row, LinearLayout.LayoutParams(-1, dp(60)))
        }
        dialog.show()
    }

    private fun text(value: String, size: Float, color: Int = Color.DKGRAY, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun button(value: String): TextView =
        TextView(this).apply {
            text = value
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(darkGreen)
            setPadding(dp(12), 0, dp(12), 0)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(226, 245, 213))
                setStroke(2, border)
                cornerRadius = 8f
            }
            isClickable = true
            isFocusable = true
        }

    private fun line(height: Int = 1): View = View(this).apply {
        setBackgroundColor(border)
        layoutParams = LinearLayout.LayoutParams(-1, dp(height))
    }

    private fun showLogin() {
        val box = base()
        box.setPadding(0, dp(18), 0, 0)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(12), dp(8))
            setBackgroundColor(Color.rgb(196, 236, 178))
        }
        header.addView(retroIcon("flower", 28f), LinearLayout.LayoutParams(dp(52),dp(52)))
        header.addView(text("ICQ Messenger", 24f, darkGreen, true), LinearLayout.LayoutParams(0,dp(52), 1f))
        header.addView(text("●", 20f, green, true), LinearLayout.LayoutParams(dp(38),dp(52)))
        box.addView(header)
        box.addView(line(2))

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(18))
        }
        content.addView(text("Přihlášení", 24f, darkGreen, true))
        content.addView(text("Skutečný účet ICQ Messengeru", 14f, Color.DKGRAY).apply {
            setPadding(0, dp(4), 0, dp(18))
        })

        val email = EditText(this).apply {
            hint = "E-mail"
            setSingleLine(true)
            textSize = 17f
            setTextColor(Color.rgb(25, 25, 25))
            setHintTextColor(Color.rgb(120, 120, 120))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            setPadding(dp(14), 0, dp(14), 0)
        }
        val pass = EditText(this).apply {
            hint = "Heslo"
            setSingleLine(true)
            textSize = 17f
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setPadding(dp(14), 0, dp(14), 0)
        }
        content.addView(email, LinearLayout.LayoutParams(-1,dp(56)).apply { bottomMargin = dp(10) })
        content.addView(pass, LinearLayout.LayoutParams(-1,dp(56)))

        val remember = CheckBox(this).apply {
            text = "Zapamatovat přihlášení a příště přihlásit automaticky"
            textSize = 13f
            setTextColor(Color.rgb(65, 95, 65))
            isChecked = prefs.getBoolean("remember_login", false)
            setPadding(0, 0, 0, 0)
        }
        content.addView(remember, LinearLayout.LayoutParams(-1,dp(42)).apply { topMargin = dp(6) })

        val login = button("🟢   PŘIHLÁSIT SE")
        content.addView(login, LinearLayout.LayoutParams(-1,dp(58)).apply { topMargin = dp(4) })

        val register = button("✚   VYTVOŘIT NOVÝ ÚČET")
        content.addView(register, LinearLayout.LayoutParams(-1,dp(58)).apply { topMargin = dp(10) })

        val status = text("", 14f, Color.rgb(170, 50, 40))
        status.gravity = Gravity.CENTER
        content.addView(status, LinearLayout.LayoutParams(-1,dp(90)))

        content.addView(line(), LinearLayout.LayoutParams(-1,dp(1)).apply { topMargin = dp(4) })
        content.addView(text("Účet je uložený na serveru. Po registraci dostaneš vlastní UIN, který používáš pro přidávání kontaktů.", 12f, Color.GRAY).apply {
            setPadding(0, dp(12), 0, 0)
        })
        box.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))

        login.setOnClickListener {
            val e = email.text.toString().trim()
            val p = pass.text.toString()
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches() || p.isBlank()) {
                status.text = "Zadej platný e-mail a heslo."
                return@setOnClickListener
            }
            status.setTextColor(darkGreen)
            status.text = "Přihlašuji…"
            login.isEnabled = false
            backend.signIn(e, p) { ok, message, account ->
                login.isEnabled = true
                if (ok && account != null) {
                    prefs.edit().putBoolean("remember_login", remember.isChecked).apply()
                    backend.refreshCurrentAccount { freshOk, freshAccount, freshMessage ->
                        if (freshOk && freshAccount != null) {
                            playSound(R.raw.icq_online)
                            status.text = "Přihlášeno • UIN " + freshAccount.uin
                            showMessenger(freshAccount.nickname, freshAccount.uin)
                        } else {
                            status.setTextColor(Color.rgb(170, 50, 40))
                            status.text = freshMessage
                        }
                    }
                } else {
                    status.setTextColor(Color.rgb(170, 50, 40))
                    status.text = message
                }
            }
        }
        register.setOnClickListener { showRegistration() }

    }

    private fun showRegistration() {
        val box = base()
        box.setPadding(0, dp(18), 0, 0)
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(12), dp(10))
            setBackgroundColor(Color.rgb(201, 239, 181))
        }
        header.addView(retroIcon("flower", 28f), LinearLayout.LayoutParams(dp(52),dp(52)))
        header.addView(text("Nový účet ICQ", 25f, darkGreen, true), LinearLayout.LayoutParams(0, -2, 1f))
        box.addView(header)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(24), dp(22), dp(10))
        }
        content.addView(text("Registrace", 24f, darkGreen, true))
        content.addView(text("Účet bude uložený na internetu a dostane vlastní UIN.", 14f, Color.GRAY).apply {
            setPadding(0, dp(4), 0, dp(20))
        })

        val name = EditText(this).apply { hint = "Přezdívka"; setSingleLine(true); setTextColor(Color.rgb(25, 25, 25)); setHintTextColor(Color.rgb(120, 120, 120)) }
        val email = EditText(this).apply {
            hint = "E-mail"
            setSingleLine(true)
            setTextColor(Color.rgb(25, 25, 25))
            setHintTextColor(Color.rgb(120, 120, 120))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        }
        val pw = EditText(this).apply {
            hint = "Heslo"
            setSingleLine(true)
            setTextColor(Color.rgb(25, 25, 25))
            setHintTextColor(Color.rgb(120, 120, 120))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val pw2 = EditText(this).apply {
            hint = "Heslo znovu"
            setSingleLine(true)
            setTextColor(Color.rgb(25, 25, 25))
            setHintTextColor(Color.rgb(120, 120, 120))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        content.addView(name, LinearLayout.LayoutParams(-1,dp(54)).apply { bottomMargin = dp(10) })
        content.addView(email, LinearLayout.LayoutParams(-1,dp(54)).apply { bottomMargin = dp(10) })
        content.addView(pw, LinearLayout.LayoutParams(-1,dp(54)).apply { bottomMargin = dp(10) })
        content.addView(pw2, LinearLayout.LayoutParams(-1,dp(54)))

        val create = button("✚  ZAREGISTROVAT ÚČET").apply {
            setTextColor(Color.WHITE)
            setBackgroundColor(green)
            textSize = 17f
        }
        content.addView(create, LinearLayout.LayoutParams(-1,dp(56)).apply { topMargin = dp(18) })

        val back = button("← Zpět na přihlášení")
        content.addView(back, LinearLayout.LayoutParams(-1,dp(52)))

        val result = text("", 14f, darkGreen)
        result.gravity = Gravity.CENTER
        content.addView(result, LinearLayout.LayoutParams(-1,dp(100)))
        box.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))

        create.setOnClickListener {
            val n = name.text.toString().trim()
            val e = email.text.toString().trim()
            val p = pw.text.toString()
            if (n.length < 3) { result.text = "Přezdívka musí mít alespoň 3 znaky."; return@setOnClickListener }
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches()) { result.text = "Zadej platný e-mail."; return@setOnClickListener }
            if (p.length < 6) { result.text = "Heslo musí mít alespoň 6 znaků."; return@setOnClickListener }
            if (p != pw2.text.toString()) { result.text = "Hesla se neshodují."; return@setOnClickListener }
            create.isEnabled = false
            result.text = "Vytvářím účet…"
            backend.signUp(e, p, n) { ok, message, account ->
                create.isEnabled = true
                if (ok && account != null) {
                    beep()
                    result.text = "Účet vytvořen!\nTvoje UIN: " + account.uin + "\n\nMůžeš se přihlásit."
                    email.setText(e)
                } else {
                    result.text = message
                }
            }
        }
        back.setOnClickListener { showLogin() }
    }

    private fun isCompactLayout(): Boolean {
        return when (prefs.getString("layout_mode", "auto")) {
            "phone" -> true
            "wide" -> false
            else -> resources.configuration.screenWidthDp < 600
        }
    }

    private fun showMessenger(name: String, uin: String) {
        startBackgroundMessageService()
        val box = base()
        box.setBackgroundColor(Color.rgb(222, 241, 252))

        val frame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(5), dp(5), dp(5), dp(5))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(236, 250, 232))
                setStroke(1, Color.rgb(93, 150, 84))
            }
        }
        box.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))

        val title = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7), 0, dp(4), 0)
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(170, 231, 139), Color.rgb(78, 177, 69))
            ).apply { setStroke(1, Color.rgb(58, 135, 57)) }
        }
        title.addView(retroIcon("flower", 22f), LinearLayout.LayoutParams(dp(32),dp(36)))
        title.addView(text("ICQ Messenger", 16f, Color.WHITE, true), LinearLayout.LayoutParams(0,dp(36), 1f))
        val titleStatus = text("●", 11f, Color.WHITE, true)
        val titleMin = text("—", 14f, Color.WHITE, true)
        val titleClose = text("×", 17f, Color.WHITE, true)
        titleStatus.gravity = Gravity.CENTER
        titleMin.gravity = Gravity.CENTER
        titleClose.gravity = Gravity.CENTER
        titleStatus.isClickable = true
        titleMin.isClickable = true
        titleClose.isClickable = true
        titleStatus.setOnClickListener { showContactInfoDialog(name, uin) }
        titleMin.setOnClickListener { moveTaskToBack(true) }
        titleClose.setOnClickListener {
            network?.close()
            prefs.edit().putBoolean("remember_login", false).apply()
            backend.signOut()
            showLogin()
        }
        title.addView(titleStatus, LinearLayout.LayoutParams(dp(22),dp(36)))
        title.addView(titleMin, LinearLayout.LayoutParams(dp(22),dp(36)))
        title.addView(titleClose, LinearLayout.LayoutParams(dp(22),dp(36)))
        frame.addView(title)

        val compact = isCompactLayout()
        val split = LinearLayout(this).apply {
            orientation = if (compact) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        frame.addView(split, LinearLayout.LayoutParams(-1, 0, 1f))

        val contacts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(2))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(247, 253, 245))
                setStroke(1, Color.rgb(154, 195, 139))
            }
        }
        val chat = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(2))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.WHITE)
                setStroke(1, Color.rgb(154, 195, 139))
            }
        }
        if (compact) {
            split.addView(contacts, LinearLayout.LayoutParams(-1, dp(205)).apply { bottomMargin = dp(3) })
            split.addView(chat, LinearLayout.LayoutParams(-1, 0, 1f))
        } else {
            split.addView(contacts, LinearLayout.LayoutParams(0, -1, 0.19f).apply { rightMargin = dp(3) })
            split.addView(chat, LinearLayout.LayoutParams(0, -1, 0.81f))
        }

        val me = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(5), dp(1), dp(3), dp(1))
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(235, 250, 226), Color.rgb(213, 239, 201))
            ).apply { setStroke(1, Color.rgb(180, 214, 162)) }
        }
        // Všechno v jednom řádku: kytička | jméno | UIN | stav | šipka | funkční ikony.
        myPresenceStatus = prefs.getString("presence_status", "Online").orEmpty().ifBlank { "Online" }
        me.addView(retroIcon(presenceFlower(myPresenceStatus), 19f), LinearLayout.LayoutParams(dp(29),dp(31)))
        me.addView(text(name,13f,darkGreen,true), LinearLayout.LayoutParams(0,dp(31),1f))
        me.addView(text("UIN: $uin",8f,darkGreen,true), LinearLayout.LayoutParams(-2,dp(31)))
        val myStatusView = text(myPresenceStatus,8f, if (myPresenceStatus == "Offline") Color.GRAY else green,true).apply {
            gravity = Gravity.CENTER
            isClickable = true
            setPadding(dp(3), 0, dp(1), 0)
            contentDescription = "Změnit stav"
        }
        myStatusView.setOnClickListener { showPresenceMenu(myStatusView) }
        me.addView(myStatusView, LinearLayout.LayoutParams(-2,dp(31)).apply {
            leftMargin = dp(5)
        })
        val statusArrow = text("▾",11f,darkGreen,true).apply {
            gravity = Gravity.CENTER
            isClickable = true
            setOnClickListener { showPresenceMenu(myStatusView) }
        }
        me.addView(statusArrow,LinearLayout.LayoutParams(dp(17),dp(31)))

        // Ikony jsou přímo v hlavičce vedle avatara, takže nezabírají další řádek.
        val addContactButton = retroIconButton("add",16f) { showAddContactDialog() }
        val favoritesButton = retroIconButton("heart",16f) { showFavoritesDialog() }
        val alertsButton = retroIconButton("star",16f) { showNotificationSettingsDialog() }
        val folderButton = retroIconButton("folder",16f) { showGroupsDialog() }
        val settingsButton = retroIconButton("settings",16f) { showSettingsDialog(name, uin) }
        val gamesButton = text("🎮",16f,darkGreen,true).apply {
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            setOnClickListener { startActivity(Intent(this@MainActivity, SlideALamaActivity::class.java)) }
        }
        listOf(addContactButton, favoritesButton, alertsButton, folderButton, gamesButton, settingsButton).forEach {
            me.addView(it, LinearLayout.LayoutParams(dp(23),dp(31)))
        }
        contacts.addView(me)

        val search=EditText(this).apply{
            hint="Search contacts"
            setSingleLine(true)
            textSize=12f
            setTextColor(Color.rgb(25,25,25))
            setHintTextColor(Color.GRAY)
            setPadding(dp(7), 0, dp(7), 0)
            background=android.graphics.drawable.GradientDrawable().apply{
                setColor(Color.WHITE); setStroke(1,Color.rgb(174,202,158))
            }
        }
        contacts.addView(search,LinearLayout.LayoutParams(-1,dp(36)).apply{topMargin = dp(4);bottomMargin = dp(4)})

        val scrollList=ScrollView(this)
        val list=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        scrollList.addView(list)
        contacts.addView(scrollList,LinearLayout.LayoutParams(-1,0,1f))

        val group=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(5), 0, dp(4), 0)
            background=android.graphics.drawable.GradientDrawable().apply{
                setColor(Color.rgb(215,240,204)); setStroke(1,Color.rgb(181,211,165))
            }
        }
        group.addView(text("▾  General",12f,darkGreen,true),LinearLayout.LayoutParams(0,dp(28),1f))
        group.addView(text("4",10f,Color.GRAY))
        list.addView(group)

        val loading = text("Načítám kontakty…", 11f, Color.GRAY)
        list.addView(loading, LinearLayout.LayoutParams(-1,dp(36)))
        backend.loadContacts { ok, items, error ->
            if (!ok) {
                list.removeAllViews()
                list.addView(group)
                list.addView(text(error, 11f, Color.rgb(170, 50, 40)).apply { setPadding(dp(6), dp(8), dp(6), dp(8)) })
                return@loadContacts
            }
            list.removeAllViews()
            list.addView(group)
            if (items.isEmpty()) {
                list.addView(text("Zatím nemáš žádné kontakty.\\nPoužij + a zadej UIN.", 11f, Color.GRAY).apply { setPadding(dp(6), dp(10), dp(6), dp(10)) })
                return@loadContacts
            }
            enrichContactPresence(items, 0) { enriched ->
                val sortedItems = enriched.sortedWith(compareByDescending<JSONObject> {
                    val s = it.optString("presence_status")
                    s == "Online" || s == "Pryč" || s == "Nerušit"
                }.thenByDescending { isFavorite(it.optLong("uin").toString()) }
                    .thenBy { it.optString("nickname").lowercase(Locale.getDefault()) })

                val onlineItems = sortedItems.filter {
                    val s = it.optString("presence_status")
                    s == "Online" || s == "Pryč" || s == "Nerušit"
                }
                val offlineItems = sortedItems.filterNot { onlineItems.contains(it) }

                list.addView(text("🟢 Online / aktivní (" + onlineItems.size + ")", 10f, darkGreen, true).apply {
                    setPadding(dp(6), dp(6), dp(6), dp(3))
                })
                onlineItems.forEach { item ->
                    val contactName = item.optString("nickname")
                    val contactUin = item.optLong("uin").toString()
                    val status = item.optString("presence_status", "Online")
                    addContactClassic(list, contactName, contactUin, status, true) {
                        renderChat(chat, contactName, contactUin)
                    }
                }
                list.addView(text("⚪ Offline (" + offlineItems.size + ")", 10f, Color.GRAY, true).apply {
                    setPadding(dp(6), dp(7), dp(6), dp(3))
                })
                offlineItems.forEach { item ->
                    val contactName = item.optString("nickname")
                    val contactUin = item.optLong("uin").toString()
                    addContactClassic(list, contactName, contactUin, "Offline", false) {
                        renderChat(chat, contactName, contactUin)
                    }
                }
                val first = sortedItems.first()
                renderChat(chat, first.optString("nickname"), first.optLong("uin").toString())
            }
        }

        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
                val q = text?.toString()?.trim()?.lowercase(Locale.getDefault()) ?: ""
                for (i in 0 until list.childCount) {
                    val child = list.getChildAt(i)
                    if (child is LinearLayout && child.childCount >= 3) {
                        val label = (child.getChildAt(2) as? LinearLayout)?.getChildAt(0) as? TextView
                        val n = label?.text?.toString()?.lowercase(Locale.getDefault()) ?: ""
                        child.visibility = if (q.isEmpty() || n.contains(q)) View.VISIBLE else View.GONE
                    }
                }
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        val bottom=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER
            background=android.graphics.drawable.GradientDrawable().apply{
                setColor(Color.rgb(225,242,218)); setStroke(1,Color.rgb(190,211,179))
            }
        }
        bottom.addView(retroIconButton("phone",20f) {
            showContactInfoDialog(name, uin)
        }, LinearLayout.LayoutParams(0,dp(34),1f))
        bottom.addView(retroIconButton("mail",20f) {
            if (currentContactUin.isNotBlank()) renderChat(chat, currentContactName, currentContactUin)
        }, LinearLayout.LayoutParams(0,dp(34),1f))
        bottom.addView(retroIconButton("grid",20f) {
            showSettingsDialog(name, uin)
        }, LinearLayout.LayoutParams(0,dp(34),1f))
        if (!compact) contacts.addView(bottom)


        networkStatus = text("Připojeno k ICQ serveru", 9f, green)
        networkStatus?.gravity = Gravity.CENTER
        frame.addView(networkStatus, LinearLayout.LayoutParams(-1,dp(18)))
        presenceHandler.removeCallbacksAndMessages(null)
        val initialPresence = prefs.getString("presence_status", "Online").orEmpty()
        if (initialPresence == "Offline" || initialPresence == "Neviditelný") {
            backend.setOffline()
            backend.setPresenceStatus(initialPresence)
        } else {
            backend.setPresenceStatus(initialPresence)
            if (initialPresence == "Online" || initialPresence == "Pryč" || initialPresence == "Nerušit") backend.touchPresence()
        }
        presenceHandler.postDelayed(object : Runnable {
            override fun run() {
                refreshVisibleContactPresence()
                val ps = prefs.getString("presence_status", "Online")
                if (ps != "Offline" && ps != "Neviditelný") {
                    backend.touchPresence()
                }
                presenceHandler.postDelayed(this, 15000)
            }
        }, 15000)
    }

    private fun showPresenceMenu(statusView: TextView) {
        val options = arrayOf("Online", "Pryč", "Nerušit", "Neviditelný", "Offline")
        val current = options.indexOf(prefs.getString("presence_status", "Online")).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Můj stav")
            .setSingleChoiceItems(options, current) { dialog, which ->
                val selected = options[which]
                myPresenceStatus = selected
                prefs.edit().putString("presence_status", selected).apply()
                statusView.text = selected
                statusView.setTextColor(presenceColor(selected))
                if (selected == "Offline" || selected == "Neviditelný") {
                    backend.setOffline()
                } else {
                    backend.touchPresence()
                }
                backend.setPresenceStatus(selected)
                Toast.makeText(this, "Stav: $selected", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
            .setNegativeButton("Zrušit", null)
            .show()
    }

    private fun retroIcon(value: String, size: Float = 20f): View =
        RetroIconView(this, value, size)

    private fun retroIconButton(value: String, size: Float = 20f, action: () -> Unit): FrameLayout =
        FrameLayout(this).apply {
            isClickable = true
            isFocusable = true
            foreground = null
            setOnClickListener { action() }
            addView(RetroIconView(this@MainActivity, value, size),
                FrameLayout.LayoutParams(-1, -1).apply { gravity = Gravity.CENTER })
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
            }
        }

    private fun enrichContactPresence(items: List<JSONObject>, index: Int, done: (List<JSONObject>) -> Unit) {
        if (index >= items.size) {
            done(items)
            return
        }
        val item = items[index]
        val uid = item.optString("user_id")
        if (uid.isBlank()) {
            item.put("presence_status", "Offline")
            enrichContactPresence(items, index + 1, done)
            return
        }
        backend.loadPresenceStatus(uid) { serverStatus ->
            val fallbackOnline = try {
                java.time.Instant.parse(item.optString("last_seen")).isAfter(java.time.Instant.now().minusSeconds(120))
            } catch (_: Exception) { false }
            val effective = when (serverStatus) {
                "Online", "Pryč", "Nerušit" -> serverStatus
                else -> if (fallbackOnline) "Online" else "Offline"
            }
            // Neviditelný se u ostatních záměrně tváří jako Offline.
            item.put("presence_status", if (serverStatus == "Neviditelný") "Offline" else effective)
            enrichContactPresence(items, index + 1, done)
        }
    }

    private fun addContactClassic(parent: LinearLayout, name: String, uin: String, status: String, online: Boolean, click: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(5), dp(2), dp(4), dp(2))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(249, 253, 247))
                setStroke(1, Color.rgb(226, 235, 221))
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { click() }
        }
        val flower = retroIcon(presenceFlower(status), 16f) as RetroIconView
        contactFlowerViews[uin] = flower
        row.addView(flower, LinearLayout.LayoutParams(dp(25),dp(42)))
        row.addView(retroIcon("smile", 25f), LinearLayout.LayoutParams(dp(32),dp(42)))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        col.addView(text(name, 14f, Color.rgb(30, 30, 30), true))
        val statusView = text(status, 10f, if (online) presenceColor(status) else Color.GRAY)
        contactStatusViews[uin] = statusView
        col.addView(statusView)
        row.addView(col, LinearLayout.LayoutParams(0,dp(42), 1f))
        row.addView(text("›", 23f, Color.LTGRAY))
        parent.addView(row)
        parent.addView(line(1))
    }

    private fun refreshVisibleContactPresence() {
        if (contactStatusViews.isEmpty()) return
        val entries = contactStatusViews.keys.toList()
        for (uin in entries) {
            backend.findProfileByUin(uin) { ok, profile, _ ->
                if (!ok || profile == null) return@findProfileByUin
                val uid = profile.optString("user_id")
                if (uid.isBlank()) return@findProfileByUin
                backend.loadPresenceStatus(uid) { serverStatus ->
                    val fallbackOnline = try {
                        java.time.Instant.parse(profile.optString("last_seen")).isAfter(java.time.Instant.now().minusSeconds(120))
                    } catch (_: Exception) { false }
                    val effective = when (serverStatus) {
                        "Online", "Pryč", "Nerušit" -> serverStatus
                        "Neviditelný", "Offline" -> "Offline"
                        else -> if (fallbackOnline) "Online" else "Offline"
                    }
                    runOnUiThread {
                        contactStatusViews[uin]?.apply {
                            text = effective
                            setTextColor(presenceColor(effective))
                        }
                        contactFlowerViews[uin]?.setKind(presenceFlower(effective))
                    }
                }
            }
        }
    }

    private fun renderChat(chat: LinearLayout, contact: String, contactUin: String) {
        // Otevření kontaktu musí znovu zobrazit chat i po předchozím stisknutí mínusu/křížku.
        chat.visibility = View.VISIBLE
        val compact = isCompactLayout()
        activeChatToken++
        val chatToken = activeChatToken
        seenMessageIds.clear()
        chat.removeAllViews()
        currentContactName = contact
        currentContactUin = contactUin
        currentContactUserId = ""
        currentMessages = null
        lateinit var input: EditText
        lateinit var messages: LinearLayout

        var displayCleared = false

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(2), dp(3), dp(2))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(115, 193, 91))
                setStroke(1, Color.rgb(57, 132, 53))
            }
        }
        head.addView(retroIcon("smile", 25f), LinearLayout.LayoutParams(dp(35),dp(42)))
        val hc = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val statusText = if (onlineUins.contains(contactUin)) "Online" else "Offline"
        hc.addView(text(contact, 15f, Color.WHITE, true), LinearLayout.LayoutParams(0,dp(38),1f))
        hc.addView(text("$statusText • UIN $contactUin", 9f, Color.rgb(231, 255, 224), false), LinearLayout.LayoutParams(-2,dp(38)))
        head.addView(hc, LinearLayout.LayoutParams(0,dp(42),1f))

        val headVideo = text("📹", 15f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            setOnClickListener {
                if (currentContactUserId.isBlank()) {
                    Toast.makeText(this@MainActivity, "Kontakt ještě není načtený.", Toast.LENGTH_SHORT).show()
                } else {
                    val session = java.util.UUID.randomUUID().toString()
                    val myUin = prefs.getString("uin", "").orEmpty()
                    val otherUin = currentContactUin
                    val a = listOf(myUin, otherUin).sorted().joinToString("-")
                    val room = "ICQ-" + a + "-" + session.replace("-", "")
                    val body = "ICQ_CALL|jitsi|" + session + "|" + room
                    backend.sendMessage(currentContactUserId, body) { ok, _ ->
                        runOnUiThread {
                            if (!ok) {
                                Toast.makeText(this@MainActivity, "Pozvánku k videohovoru se nepodařilo odeslat.", Toast.LENGTH_LONG).show()
                            } else {
                                startActivity(Intent(this@MainActivity, VideoCallActivity::class.java).apply {
                                    putExtra("room", room)
                                    putExtra("other_name", currentContactName)
                                    putExtra("my_name", prefs.getString("name", "ICQ User").orEmpty())
                                })
                            }
                        }
                    }
                }
            }
        }
        head.addView(headVideo, LinearLayout.LayoutParams(dp(30),dp(42)))

        val headMin = text("—", 14f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            setOnClickListener { chat.visibility = View.GONE }
        }
        val headClose = text("×", 17f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            setOnClickListener {
                activeChatToken++
                currentContactUin = ""
                currentContactName = ""
                currentContactUserId = ""
                currentMessages = null
                chat.visibility = View.GONE
            }
        }
        head.addView(headMin, LinearLayout.LayoutParams(dp(28),dp(42)))
        head.addView(headClose, LinearLayout.LayoutParams(dp(28),dp(42)))
        chat.addView(head)

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(3), dp(2), dp(3), dp(2))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(238, 248, 234))
                setStroke(1, Color.rgb(203, 220, 195))
            }
        }
        val toolbarActions = listOf<() -> Unit>(
            { showAttachmentChooser() },
            { input.requestFocus(); (getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT) },
            { showContactInfoDialog(contact, contactUin) },
            { playSound(R.raw.icq_msgsent); Toast.makeText(this, "Zvuk zprávy", Toast.LENGTH_SHORT).show() },
            { displayCleared = true; messages.removeAllViews(); Toast.makeText(this, "Chat vyčištěn – staré zprávy se znovu nenačtou", Toast.LENGTH_SHORT).show() },
            { showChatSearchDialog(messages) }
        )
        listOf("document", "mail", "phone", "ring", "square", "search").forEachIndexed { index, icon ->
            toolbar.addView(retroIconButton(icon, 19f, toolbarActions[index]), LinearLayout.LayoutParams(0,dp(32),1f).apply {
                leftMargin = dp(2); rightMargin = dp(2)
            })
        }
        val collapse = retroIconButton("dot", 17f) {
            toolbar.visibility = if (toolbar.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        toolbar.addView(collapse, LinearLayout.LayoutParams(dp(30),dp(32)))
        chat.addView(toolbar)

        // Malý textový odkaz pro rychlé vyčištění právě otevřeného chatu.
        val clearChat = text("clear chat", 8f, Color.GRAY, false).apply {
            gravity = Gravity.CENTER_VERTICAL or Gravity.RIGHT
            setPadding(0, 0, dp(5), 0)
            isClickable = true
            isFocusable = true
            contentDescription = "Vymazat chat"
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Vymazat chat")
                    .setItems(arrayOf("Jen vyčistit zobrazení", "Smazat celou konverzaci")) { dialog, which ->
                        if (which == 0) {
                            displayCleared = true
                            messages.removeAllViews()
                            Toast.makeText(this@MainActivity, "Chat vyčištěn – historie zůstává uložená", Toast.LENGTH_SHORT).show()
                        } else {
                            if (currentContactUserId.isBlank()) {
                                Toast.makeText(this@MainActivity, "Kontakt ještě není načtený.", Toast.LENGTH_SHORT).show()
                                return@setItems
                            }
                            AlertDialog.Builder(this@MainActivity)
                                .setTitle("Smazat celou konverzaci?")
                                .setMessage("Tím se ze serveru smažou všechny zprávy mezi tebou a tímto kontaktem. Tuto akci nelze vrátit.")
                                .setNegativeButton("Zrušit", null)
                                .setPositiveButton("Smazat vše") { _, _ ->
                                    backend.deleteConversation(currentContactUserId) { ok, error ->
                                        runOnUiThread {
                                            if (ok) {
                                                displayCleared = true
                                                seenMessageIds.clear()
                                                messages.removeAllViews()
                                                Toast.makeText(this@MainActivity, "Celá konverzace byla smazána.", Toast.LENGTH_LONG).show()
                                            } else {
                                                Toast.makeText(this@MainActivity, error.ifBlank { "Konverzaci se nepodařilo smazat." }, Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    }
                                }
                                .show()
                        }
                        dialog.dismiss()
                    }
                    .setNegativeButton("Zrušit", null)
                    .show()
            }
        }
        chat.addView(clearChat, LinearLayout.LayoutParams(-1, dp(16)))

        val body = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        chat.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))

        val messageColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        body.addView(messageColumn, LinearLayout.LayoutParams(0, -1, 1f))

        val profile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp(5), dp(4), dp(3))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(232, 249, 225))
                setStroke(1, Color.rgb(185, 214, 169))
            }
        }
        if (compact) {
            // Telefon: chat zabere maximum místa a profilová žlutá ikona je úplně dole.
            body.orientation = LinearLayout.VERTICAL
            messageColumn.layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        } else {
            body.addView(profile, LinearLayout.LayoutParams(dp(78), -1).apply { leftMargin = dp(2) })
        }
        val profileIconSize = if (compact) 24f else 38f
        val profileBox = if (compact) dp(34) else dp(52)
        val profileHeight = if (compact) dp(34) else dp(58)
        val profileAvatar = RetroIconView(this, contactAvatarKind(contactUin), profileIconSize).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(247, 251, 244))
                setStroke(1, Color.rgb(170, 190, 160))
            }
            isClickable = true
            isFocusable = true
            contentDescription = "Změnit avatar kontaktu $contact"
            setOnClickListener { showAvatarPicker(contactUin, this) }
        }
        profile.addView(profileAvatar, LinearLayout.LayoutParams(profileBox, profileHeight).apply { bottomMargin = if (compact) 0 else dp(3) })
        profile.addView(text("✤ $contact", if (compact) 8f else 9f, darkGreen, true), LinearLayout.LayoutParams(-1,if (compact) dp(14) else dp(28)))
        profile.addView(text("Online", if (compact) 7f else 8f, green, true), LinearLayout.LayoutParams(-1,if (compact) dp(10) else dp(18)))
        if (compact) {
            body.addView(profile, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(2) })
        }
        profile.isClickable = true
        profile.isFocusable = true
        profile.setOnClickListener { showContactInfoDialog(contact, contactUin) }
        profile.contentDescription = "Profil kontaktu $contact"

        messages = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(5), dp(4), dp(5), dp(4))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(messages)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(249, 253, 248)); setStroke(1, Color.rgb(190, 215, 177))
            }
        }
        messageColumn.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        currentMessages = messages

        backend.findProfileByUin(contactUin) { found, profile, error ->
            if (!found || profile == null) {
                networkStatus?.text = error
                return@findProfileByUin
            }
            currentContactUserId = profile.optString("user_id")
            networkStatus?.text = if (profile.optString("last_seen").isNotBlank()) "Server připojen" else "Server připojen"
            backend.loadMessages(currentContactUserId) { ok, arr, msg ->
                if (!ok) {
                    networkStatus?.text = msg
                    return@loadMessages
                }
                if (!displayCleared) messages.removeAllViews()
                val myId = prefs.getString("supabase_user_id", "") ?: ""
                for (i in 0 until arr.length()) {
                    val m = arr.getJSONObject(i)
                    val id = m.optString("id")
                    if (id.isNotBlank()) seenMessageIds.add(id)
                    if (!displayCleared) {
                        val mine = m.optString("sender_id") == myId
                        bubble(messages, if (mine) "Ty" else contact, m.optString("body"), mine, m.optString("created_at"))
                    }
                }
                scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                startMessagePolling(messages, scroll, contact, chatToken)
            }
        }

        input = EditText(this).apply {
            hint = "Write a message..."
            setSingleLine(true)
            textSize = 16f
            setTextColor(Color.rgb(25, 25, 25))
            setHintTextColor(Color.rgb(125, 125, 125))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            isFocusable = true
            isFocusableInTouchMode = true
            isEnabled = true
            setPadding(dp(10), 0, dp(10), 0)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.WHITE); setStroke(1, Color.rgb(155, 194, 132))
            }
        }
        messageColumn.addView(input, LinearLayout.LayoutParams(-1,dp(46)).apply { topMargin = dp(3) })

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        actions.addView(retroIconButton("text", 18f) { input.append(" ") }, LinearLayout.LayoutParams(dp(32),dp(28)))
        actions.addView(retroIconButton("smile", 18f) { input.append(" :-) ") }, LinearLayout.LayoutParams(dp(32),dp(28)))
        actions.addView(retroIconButton("ring", 18f) { playSound(R.raw.icq_msgsent) }, LinearLayout.LayoutParams(dp(32),dp(28)))
        actions.addView(retroIconButton("dot", 18f) { showChatMenuDialog() }, LinearLayout.LayoutParams(dp(32),dp(28)))
        val send = button("Send").apply { textSize = 13f; setPadding(dp(5), 0, dp(5), 0) }
        actions.addView(View(this), LinearLayout.LayoutParams(0,dp(28),1f))
        actions.addView(send, LinearLayout.LayoutParams(dp(64),dp(30)))
        messageColumn.addView(actions)

        val smileScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = false
            setPadding(dp(2), dp(1), dp(2), dp(1))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(218,245,205))
                setStroke(1,Color.rgb(168,205,147))
            }
        }
        val smiles = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        smileScroll.addView(smiles, FrameLayout.LayoutParams(-2, dp(40)))
        ClassicEmoticons.items.forEach { item ->
            val cell = FrameLayout(this).apply {
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    val start = input.selectionStart.coerceAtLeast(0)
                    val end = input.selectionEnd.coerceAtLeast(0)
                    input.text.replace(minOf(start,end), maxOf(start,end), item.code)
                    input.setSelection(minOf(start,end) + item.code.length)
                }
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(Color.TRANSPARENT)
                }
                contentDescription = "Emotikon " + item.code
            }
            cell.addView(
                ClassicEmoticonView(this@MainActivity, item.kind, 15f),
                FrameLayout.LayoutParams(dp(22), dp(21)).apply { gravity = Gravity.CENTER }
            )
            smiles.addView(cell, LinearLayout.LayoutParams(dp(30), dp(34)))
        }
        messageColumn.addView(smileScroll, LinearLayout.LayoutParams(-1,dp(42)))

        fun doSendMessage() {
            val msg = input.text.toString().trim()
            if (msg.isEmpty() || !send.isEnabled) return
            if (currentContactUserId.isBlank()) {
                Toast.makeText(this, "Kontakt ještě není načtený.", Toast.LENGTH_SHORT).show()
                return
            }
            send.isEnabled = false
            backend.sendMessage(currentContactUserId, msg) { ok, error ->
                send.isEnabled = true
                if (ok) {
                    bubble(messages, "Ty", msg, true, Instant.now().toString())
                    input.text.clear()
                    beep()
                    scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                } else {
                    Toast.makeText(this, error, Toast.LENGTH_LONG).show()
                }
            }
        }
        send.setOnClickListener { doSendMessage() }
        input.setOnEditorActionListener { _, actionId, event ->
            val enter = event?.keyCode == android.view.KeyEvent.KEYCODE_ENTER &&
                event.action == android.view.KeyEvent.ACTION_DOWN
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND || enter) {
                doSendMessage()
                true
            } else false
        }
    }

    private fun loadContacts(): List<JSONObject> {
        val raw = prefs.getString("contacts", "") ?: ""
        if (raw.isBlank()) {
            val seed = JSONArray()
            seed.put(JSONObject().put("name", "Marie").put("uin", "10000002"))
            seed.put(JSONObject().put("name", "Irina").put("uin", "10000003"))
            prefs.edit().putString("contacts", seed.toString()).apply()
            return (0 until seed.length()).map { seed.getJSONObject(it) }
        }
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getJSONObject(it) }
        } catch (_: Exception) { emptyList() }
    }

    private fun saveContact(name: String, uin: String) {
        val arr = JSONArray()
        loadContacts().forEach { arr.put(it) }
        if ((0 until arr.length()).none { arr.getJSONObject(it).optString("uin") == uin }) {
            arr.put(JSONObject().put("name", name).put("uin", uin))
        }
        prefs.edit().putString("contacts", arr.toString()).apply()
    }

    private fun showAddContactDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(8), dp(22), dp(4)) }
        val uin = EditText(this).apply {
            hint = "UIN druhého člověka"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        box.addView(uin, LinearLayout.LayoutParams(-1,dp(52)))
        AlertDialog.Builder(this).setTitle("Přidat kontakt podle UIN").setView(box)
            .setPositiveButton("Hledat a přidat") { _, _ ->
                val id = uin.text.toString().trim()
                if (id.length < 5) {
                    Toast.makeText(this, "Zadej platné UIN.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                backend.findProfileByUin(id) { found, profile, error ->
                    if (!found || profile == null) {
                        Toast.makeText(this, error, Toast.LENGTH_LONG).show()
                        return@findProfileByUin
                    }
                    val otherId = profile.optString("user_id")
                    backend.addContact(otherId) { ok, message ->
                        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                        if (ok) showMessenger(prefs.getString("name", "ICQ User") ?: "ICQ User", prefs.getString("uin", "") ?: "")
                    }
                }
            }
            .setNegativeButton("Zrušit", null).show()
    }

    private fun showFavoritesDialog() {
        backend.loadContacts { ok, items, error ->
            if (!ok) {
                AlertDialog.Builder(this).setTitle("Oblíbené").setMessage(error).setPositiveButton("OK", null).show()
                return@loadContacts
            }
            val names = items.map { "★ " + it.optString("nickname") + "  •  " + it.optLong("uin") }.toTypedArray()
            AlertDialog.Builder(this).setTitle("Oblíbené kontakty")
                .setItems(if (names.isEmpty()) arrayOf("Zatím žádné kontakty") else names, null)
                .setPositiveButton("Zavřít", null).show()
        }
    }

    private fun showGroupsDialog() {
        AlertDialog.Builder(this).setTitle("Skupiny kontaktů")
            .setItems(arrayOf("General", "Oblíbené", "Práce", "Ostatní")) { _, which ->
                Toast.makeText(this, "Skupina: " + arrayOf("General", "Oblíbené", "Práce", "Ostatní")[which], Toast.LENGTH_SHORT).show()
            }.setNegativeButton("Zavřít", null).show()
    }

    private fun showNotificationSettingsDialog() {
        val enabled = Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val uin = currentContactUin
        val muted = isMuted(uin)
        AlertDialog.Builder(this).setTitle("Oznámení ICQ")
            .setMessage("Globální oznámení: " + if (enabled) "povolena" else "zakázána" +
                "\nKontakt " + if (uin.isBlank()) "" else uin + ": " + if (muted) "ztlumen" else "zvuk zapnutý")
            .setPositiveButton(if (muted) "Zapnout pro tento kontakt" else "Vypnout pro tento kontakt") { _, _ ->
                prefs.edit().putBoolean(muteKey(uin), !muted)
                    .putBoolean("mute_uid_" + currentContactUserId, !muted).apply()
                Toast.makeText(this, if (muted) "Oznámení pro kontakt zapnuto." else "Oznámení pro kontakt ztlumeno.", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Povolit") { _, _ -> requestNotificationPermission() }
            .setNegativeButton("Zavřít", null).show()
    }

    private fun showContactInfoDialog(name: String, uin: String) {
        AlertDialog.Builder(this).setTitle(name)
            .setMessage("UIN: $uin\n\nStav: " + (if (onlineUins.contains(uin)) "Online" else "Offline"))
            .setPositiveButton("Zavřít", null).show()
    }

    private fun showSmsInfoDialog() {
        AlertDialog.Builder(this).setTitle("SMS")
            .setMessage("Tato verze ICQ Messengeru pracuje s internetovými zprávami. SMS nákup není napojený na skutečnou platební službu.")
            .setPositiveButton("OK", null).show()
    }

    private fun showAttachmentChooser() {
        try {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "*/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }, 4101)
        } catch (_: Exception) {
            Toast.makeText(this, "Výběr souboru není v telefonu dostupný.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showChatSearchDialog(messages: LinearLayout) {
        val input = EditText(this).apply { hint = "Hledat ve zprávách"; setSingleLine(true) }
        AlertDialog.Builder(this).setTitle("Hledat ve zprávách").setView(input)
            .setPositiveButton("Hledat") { _, _ ->
                val q = input.text.toString().trim().lowercase(Locale.getDefault())
                var found = false
                for (i in 0 until messages.childCount) {
                    val v = messages.getChildAt(i)
                    val hit = q.isNotEmpty() && v.toString().lowercase(Locale.getDefault()).contains(q)
                    if (hit) found = true
                }
                Toast.makeText(this, if (found) "Zpráva nalezena." else "Nic nenalezeno.", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Zavřít", null).show()
    }

    private fun showChatMenuDialog() {
        AlertDialog.Builder(this).setTitle("ICQ")
            .setItems(arrayOf("Informace o kontaktu", "Přidat do oblíbených", "Vymazat chat", "Nastavení", "Odhlásit se")) { _, which ->
                when (which) {
                    0 -> showContactInfoDialog(currentContactName, currentContactUin)
                    1 -> {
                        val u = currentContactUin
                        val now = !isFavorite(u)
                        prefs.edit().putBoolean(favoriteKey(u), now).apply()
                        Toast.makeText(this, if (now) "★ Kontakt přidán do oblíbených." else "Kontakt odebrán z oblíbených.", Toast.LENGTH_SHORT).show()
                    }
                    2 -> currentMessages?.removeAllViews()
                    3 -> showSettingsDialog(prefs.getString("name", "ICQ User") ?: "ICQ User", prefs.getString("uin", "") ?: "")
                    4 -> {
                        prefs.edit().putBoolean("remember_login", false).apply()
                        backend.signOut()
                        showLogin()
                    }
                }
            }.setNegativeButton("Zavřít", null).show()
    }

    private fun showSettingsDialog(name: String, uin: String) {
        val email = prefs.getString("supabase_email", "") ?: ""
        val current = prefs.getString("layout_mode", "auto") ?: "auto"
        val labels = arrayOf("Automaticky podle displeje", "Klasický telefon", "Fold / tablet / PC")
        val checked = when (current) { "phone" -> 1; "wide" -> 2; else -> 0 }
        AlertDialog.Builder(this).setTitle("ICQ Messenger – Nastavení")
            .setMessage("Přezdívka: $name\nUIN: $uin\nE-mail: $email\n\nRozložení aplikace")
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                val mode = when (which) { 1 -> "phone"; 2 -> "wide"; else -> "auto" }
                prefs.edit().putString("layout_mode", mode).apply()
                dialog.dismiss()
                showMessenger(name, uin)
            }
            .setPositiveButton("Přidat kontakt") { _, _ -> showAddContactDialog() }
            .setNeutralButton("Odhlásit") { _, _ ->
                presenceHandler.removeCallbacksAndMessages(null)
                stopService(Intent(this, MessageNotificationService::class.java))
                backend.signOut()
                showLogin()
            }
            .setNegativeButton("Zavřít", null).show()
    }

    private fun startBackgroundMessageService() {
        try {
            val intent = Intent(this, MessageNotificationService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        presenceHandler.removeCallbacksAndMessages(null)
        backend.close()
        super.onDestroy()
    }

    private fun addContact(parent: LinearLayout, name: String, message: String, online: Boolean, click: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setBackgroundColor(Color.WHITE)
            setOnClickListener { click() }
        }
        row.addView(text(if (online) "🟢" else "🔴", 18f), LinearLayout.LayoutParams(dp(28),dp(54)))
        row.addView(text("🙂", 30f), LinearLayout.LayoutParams(dp(44),dp(54)))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        col.addView(text(name, 17f, Color.rgb(30, 30, 30), true))
        col.addView(text(message, 12f, Color.GRAY))
        row.addView(col, LinearLayout.LayoutParams(0,dp(54), 1f))
        row.addView(text("›", 30f, Color.LTGRAY))
        parent.addView(row)
        parent.addView(line())
    }

    private fun bubble(parent: LinearLayout, who: String, msg: String, mine: Boolean, createdAt: String = "") {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (mine) Gravity.END else Gravity.START
            setPadding(dp(4), dp(3), dp(4), dp(1))
        }
        val bubbleBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(3))
            setBackgroundColor(if (mine) Color.rgb(215, 242, 197) else Color.WHITE)
        }
        bubbleBox.addView(text(who, 11f, darkGreen, true), LinearLayout.LayoutParams(-2,dp(18)))
        addClassicMessageContent(bubbleBox, msg)

        val stamp = formatMessageTime(createdAt)
        if (stamp.isNotBlank()) {
            val time = text(stamp, 9f, Color.GRAY, false)
            time.gravity = if (mine) Gravity.END else Gravity.START
            time.setPadding(0, dp(2), 0, dp(1))
            bubbleBox.addView(time, LinearLayout.LayoutParams(-1, dp(15)))
        }

        row.addView(bubbleBox, LinearLayout.LayoutParams(-2, -2))
        parent.addView(row)
    }

    private fun formatMessageTime(createdAt: String): String {
        if (createdAt.isBlank()) return ""
        return try {
            DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
                .withZone(ZoneId.systemDefault())
                .format(Instant.parse(createdAt))
        } catch (_: Exception) {
            // Some backends can return fractional seconds without a trailing Z.
            try {
                DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
                    .withZone(ZoneId.systemDefault())
                    .format(Instant.parse(createdAt.substringBefore(".") + "Z"))
            } catch (_: Exception) {
                ""
            }
        }
    }

    private fun addClassicMessageContent(parent: LinearLayout, msg: String) {
        val line = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        var pos = 0
        while (pos < msg.length) {
            val item = ClassicEmoticons.findAt(msg, pos)
            if (item != null) {
                line.addView(
                    ClassicEmoticonView(this, item.kind, 27f),
                    LinearLayout.LayoutParams(dp(31), dp(31)).apply { leftMargin = dp(2); rightMargin = dp(2) }
                )
                pos += item.code.length
            } else {
                val next = ClassicEmoticons.items
                    .map { msg.indexOf(it.code, pos) }
                    .filter { it >= 0 }
                    .minOrNull() ?: msg.length
                if (next > pos) {
                    line.addView(text(msg.substring(pos, next), 16f, Color.DKGRAY))
                    pos = next
                } else {
                    pos++
                }
            }
        }
        if (msg.isEmpty()) {
            line.addView(text("", 14f, Color.DKGRAY))
        }
        parent.addView(line, LinearLayout.LayoutParams(-2,dp(34)))
    }

    private fun beep() {
        playSound(R.raw.icq_msgsent)
    }

    private fun playSound(resourceId: Int) {
        try {
            val player = MediaPlayer.create(this, resourceId)
            if (player != null) {
                player.setOnCompletionListener { it.release() }
                player.start()
            }
        } catch (_: Exception) {}
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val sound = android.net.Uri.parse(
            "${android.content.ContentResolver.SCHEME_ANDROID_RESOURCE}://$packageName/${R.raw.icq_message}"
        )
        val audio = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val channel = NotificationChannel(
            notificationChannelId,
            "ICQ zprávy",
            NotificationManager.IMPORTANCE_HIGH
        )
        channel.description = "Nové zprávy v ICQ Messengeru"
        channel.setSound(sound, audio)
        manager.createNotificationChannel(channel)
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 9021)
        }
    }

    private fun showMessageNotification(sender: String, body: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            this, notificationId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, notificationChannelId)
        } else {
            Notification.Builder(this)
        }
        builder.setSmallIcon(R.drawable.icq_flower)
            .setContentTitle("ICQ Messenger • $sender")
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setPriority(Notification.PRIORITY_HIGH)
        manager.notify(notificationId++, builder.build())
        playSound(R.raw.icq_message)
    }

    private fun startIncomingCallPolling() {
        if (incomingCallPolling || !::backend.isInitialized) return
        incomingCallPolling = true
        incomingCallHandler.post(incomingCallRunnable)
    }

    private fun stopIncomingCallPolling() {
        incomingCallPolling = false
        incomingCallHandler.removeCallbacks(incomingCallRunnable)
    }

    private val incomingCallRunnable: Runnable = object : Runnable {
        override fun run() {
            if (!incomingCallPolling || isFinishing) return
            backend.loadIncomingCalls { ok, arr, _ ->
                if (ok) {
                    for (i in 0 until arr.length()) {
                        val call = arr.getJSONObject(i)
                        val id = call.optString("id")
                        val senderId = call.optString("sender_id")
                        val body = call.optString("body")
                        if (id.isBlank() || senderId.isBlank() || !body.startsWith("ICQ_CALL|jitsi|")) continue
                        if (seenIncomingCallIds.contains(id)) continue
                        seenIncomingCallIds.add(id)
                        val parts = body.split("|", limit = 4)
                        if (parts.size != 4 || VideoCallActivity.active) continue
                        val room = parts[3]
                        backend.findProfileByUserId(senderId) { name ->
                            if (!incomingCallPolling || isFinishing || VideoCallActivity.active) return@findProfileByUserId
                            AlertDialog.Builder(this@MainActivity)
                                .setTitle("Příchozí videohovor")
                                .setMessage("$name ti volá.")
                                .setPositiveButton("Přijmout") { _, _ ->
                                    startActivity(Intent(this@MainActivity, VideoCallActivity::class.java).apply {
                                        putExtra("room", room)
                                        putExtra("other_name", name)
                                        putExtra("my_name", prefs.getString("name", "ICQ User").orEmpty())
                                    })
                                }
                                .setNegativeButton("Odmítnout", null)
                                .show()
                        }
                    }
                }
                if (incomingCallPolling) incomingCallHandler.postDelayed(incomingCallRunnable, 1500L)
            }
        }
    }

    private fun startMessagePolling(
        messages: LinearLayout,
        scroll: ScrollView,
        contact: String,
        token: Int
    ) {
        presenceHandler.post(object : Runnable {
            override fun run() {
                if (token != activeChatToken || isFinishing || currentContactUserId.isBlank()) return
                val otherId = currentContactUserId
                backend.loadMessages(otherId) { ok, arr, _ ->
                    if (!ok || token != activeChatToken) return@loadMessages
                    val myId = prefs.getString("supabase_user_id", "") ?: ""
                    var added = false
                    for (i in 0 until arr.length()) {
                        val m = arr.getJSONObject(i)
                        val id = m.optString("id")
                        if (id.isBlank() || seenMessageIds.contains(id)) continue
                        seenMessageIds.add(id)
                        val mine = m.optString("sender_id") == myId
                        val body = m.optString("body")
                        if (!mine && body.startsWith("ICQ_CALL|jitsi|")) {
                            val parts = body.split("|", limit = 4)
                            if (parts.size == 4 && !VideoCallActivity.active) {
                                val room = parts[3]
                                AlertDialog.Builder(this@MainActivity)
                                    .setTitle("Příchozí videohovor")
                                    .setMessage(contact + " ti volá.")
                                    .setPositiveButton("Přijmout") { _, _ ->
                                        startActivity(Intent(this@MainActivity, VideoCallActivity::class.java).apply {
                                            putExtra("room", room)
                                            putExtra("other_name", contact)
                                            putExtra("my_name", prefs.getString("name", "ICQ User").orEmpty())
                                        })
                                    }
                                    .setNegativeButton("Odmítnout", null)
                                    .show()
                            }
                            continue
                        }
                        if (body.startsWith("ICQ_CALL|")) continue
                        bubble(messages, if (mine) "Ty" else contact, body, mine)
                        if (!mine) {
                            added = true
                            if (prefs.getBoolean("app_foreground", true)) {
                                showMessageNotification(contact, m.optString("body"))
                            }
                        }
                    }
                    if (added) scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                }
                presenceHandler.postDelayed(this, 2500)
            }
        })
    }

private class RetroIconView(
    context: Context,
    private var kind: String,
    private val iconDp: Float
) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private fun d(v: Float): Float = v * resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h, d(iconDp)) * 0.34f
        paint.strokeWidth = d(1.5f)

        when (kind) {
            "flower", "flower_online", "flower_away", "flower_dnd", "flower_offline" -> {
                val statusColor = when (kind) {
                    "flower_away" -> Color.rgb(225, 180, 35)
                    "flower_dnd" -> Color.rgb(215, 55, 55)
                    "flower_offline" -> Color.GRAY
                    else -> Color.rgb(55, 195, 50)
                }
                val petalR = r * 0.48f
                val orbit = r * 0.63f
                for (i in 0 until 8) {
                    val a = Math.toRadians((i * 45 - 90).toDouble())
                    val px = cx + kotlin.math.cos(a).toFloat() * orbit
                    val py = cy + kotlin.math.sin(a).toFloat() * orbit
                    paint.style = Paint.Style.FILL
                    paint.color = statusColor
                    canvas.drawCircle(px, py, petalR, paint)
                    paint.style = Paint.Style.STROKE
                    paint.color = Color.BLACK
                    paint.strokeWidth = d(3.0f)
                    canvas.drawCircle(px, py, petalR, paint)
                }
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(255, 235, 20)
                canvas.drawCircle(cx, cy, r * 0.43f, paint)
                paint.style = Paint.Style.STROKE
                paint.color = Color.BLACK
                paint.strokeWidth = d(3.0f)
                canvas.drawCircle(cx, cy, r * 0.43f, paint)
            }
            "avatar_icq" -> {
                // Retro ICQ profilový avatar: zelená květina v malém rámečku.
                val petal = r * 0.43f
                val orbit = r * 0.58f
                for (i in 0 until 8) {
                    val a = Math.toRadians((i * 45 - 90).toDouble())
                    val px = cx + kotlin.math.cos(a).toFloat() * orbit
                    val py = cy + kotlin.math.sin(a).toFloat() * orbit
                    paint.style = Paint.Style.FILL
                    paint.color = Color.rgb(55, 190, 55)
                    canvas.drawCircle(px, py, petal, paint)
                    paint.style = Paint.Style.STROKE
                    paint.color = Color.rgb(20, 85, 25)
                    paint.strokeWidth = d(1.7f)
                    canvas.drawCircle(px, py, petal, paint)
                }
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(255, 232, 20)
                canvas.drawCircle(cx, cy, r * 0.38f, paint)
            }
            "avatar_boy", "avatar_girl" -> {
                // Jednoduché pixel-artové retro portréty ve stylu starých ICQ avatarů.
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(244, 202, 166)
                canvas.drawCircle(cx, cy + r * 0.08f, r * 0.78f, paint)
                paint.color = if (kind == "avatar_boy") Color.rgb(75, 65, 50) else Color.rgb(145, 55, 80)
                canvas.drawCircle(cx, cy - r * 0.38f, r * 0.72f, paint)
                if (kind == "avatar_girl") {
                    canvas.drawCircle(cx - r * 0.58f, cy + r * 0.05f, r * 0.28f, paint)
                    canvas.drawCircle(cx + r * 0.58f, cy + r * 0.05f, r * 0.28f, paint)
                }
                paint.color = Color.DKGRAY
                canvas.drawCircle(cx - r * 0.28f, cy - r * 0.02f, r * 0.08f, paint)
                canvas.drawCircle(cx + r * 0.28f, cy - r * 0.02f, r * 0.08f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = d(1.5f)
                canvas.drawArc(RectF(cx - r * 0.30f, cy + r * 0.05f, cx + r * 0.30f, cy + r * 0.38f), 15f, 150f, false, paint)
            }
            "avatar_devil" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(210, 45, 45)
                canvas.drawCircle(cx, cy, r * 0.86f, paint)
                val horns = android.graphics.Path()
                horns.moveTo(cx - r * 0.62f, cy - r * 0.38f)
                horns.lineTo(cx - r * 0.98f, cy - r * 1.02f)
                horns.lineTo(cx - r * 0.18f, cy - r * 0.62f)
                horns.close()
                canvas.drawPath(horns, paint)
                val horns2 = android.graphics.Path()
                horns2.moveTo(cx + r * 0.62f, cy - r * 0.38f)
                horns2.lineTo(cx + r * 0.98f, cy - r * 1.02f)
                horns2.lineTo(cx + r * 0.18f, cy - r * 0.62f)
                horns2.close()
                canvas.drawPath(horns2, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(cx - r * 0.28f, cy - r * 0.08f, r * 0.10f, paint)
                canvas.drawCircle(cx + r * 0.28f, cy - r * 0.08f, r * 0.10f, paint)
                paint.color = Color.BLACK
                canvas.drawCircle(cx - r * 0.28f, cy - r * 0.08f, r * 0.045f, paint)
                canvas.drawCircle(cx + r * 0.28f, cy - r * 0.08f, r * 0.045f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = d(2f)
                canvas.drawArc(RectF(cx-r*0.42f,cy+r*0.02f,cx+r*0.42f,cy+r*0.58f),20f,140f,false,paint)
            }
            "avatar_alien" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(105, 190, 105)
                canvas.drawOval(RectF(cx-r*0.78f,cy-r*0.95f,cx+r*0.78f,cy+r*0.88f),paint)
                paint.color = Color.BLACK
                canvas.drawOval(RectF(cx-r*0.42f,cy-r*0.28f,cx-r*0.05f,cy+r*0.12f),paint)
                canvas.drawOval(RectF(cx+r*0.05f,cy-r*0.28f,cx+r*0.42f,cy+r*0.12f),paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = d(1.6f)
                canvas.drawArc(RectF(cx-r*0.32f,cy+r*0.10f,cx+r*0.32f,cy+r*0.52f),20f,140f,false,paint)
            }
            "avatar_robot" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(150, 165, 170)
                canvas.drawRoundRect(RectF(cx-r*0.80f,cy-r*0.72f,cx+r*0.80f,cy+r*0.72f),d(4f),d(4f),paint)
                paint.color = Color.rgb(45, 55, 60)
                canvas.drawCircle(cx-r*0.28f,cy-r*0.12f,r*0.13f,paint)
                canvas.drawCircle(cx+r*0.28f,cy-r*0.12f,r*0.13f,paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = d(2f)
                canvas.drawLine(cx-r*0.34f,cy+r*0.32f,cx+r*0.34f,cy+r*0.32f,paint)
                canvas.drawLine(cx,cy-r*0.72f,cx,cy-r*1.02f,paint)
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(220,65,65)
                canvas.drawCircle(cx,cy-r*1.08f,r*0.10f,paint)
            }
            "avatar_dog" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(178, 125, 70)
                canvas.drawCircle(cx,cy,r*0.78f,paint)
                canvas.drawOval(RectF(cx-r*1.02f,cy-r*0.65f,cx-r*0.40f,cy+r*0.50f),paint)
                canvas.drawOval(RectF(cx+r*0.40f,cy-r*0.65f,cx+r*1.02f,cy+r*0.50f),paint)
                paint.color = Color.DKGRAY
                canvas.drawCircle(cx-r*0.28f,cy-r*0.08f,r*0.09f,paint)
                canvas.drawCircle(cx+r*0.28f,cy-r*0.08f,r*0.09f,paint)
                paint.color = Color.BLACK
                canvas.drawCircle(cx,cy+r*0.22f,r*0.14f,paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = d(1.5f)
                canvas.drawArc(RectF(cx-r*0.28f,cy+r*0.18f,cx+r*0.28f,cy+r*0.52f),20f,140f,false,paint)
            }
            "smile", "smile2", "sad" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(249, 225, 58)
                canvas.drawCircle(cx, cy, r * 1.05f, paint)
                paint.style = Paint.Style.STROKE
                paint.color = Color.rgb(130, 130, 55)
                canvas.drawCircle(cx, cy, r * 1.05f, paint)
                paint.style = Paint.Style.FILL
                paint.color = Color.DKGRAY
                canvas.drawCircle(cx - r * 0.35f, cy - r * 0.25f, r * 0.10f, paint)
                canvas.drawCircle(cx + r * 0.35f, cy - r * 0.25f, r * 0.10f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = d(1.8f)
                if (kind == "sad") {
                    canvas.drawArc(RectF(cx - r * 0.42f, cy + r * 0.05f, cx + r * 0.42f, cy + r * 0.58f), 200f, 140f, false, paint)
                } else {
                    canvas.drawArc(RectF(cx - r * 0.42f, cy - r * 0.02f, cx + r * 0.42f, cy + r * 0.48f), 20f, 140f, false, paint)
                }
            }
            "phone" -> {
                paint.color = Color.rgb(205, 45, 45)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = d(3.2f)
                val p = android.graphics.Path()
                p.moveTo(cx - r * 0.75f, cy - r * 0.55f)
                p.cubicTo(cx - r * 1.05f, cy - r * 0.05f, cx - r * 0.35f, cy + r * 0.72f, cx + r * 0.65f, cy + r * 0.70f)
                p.cubicTo(cx + r * 0.95f, cy + r * 0.60f, cx + r * 0.95f, cy + r * 0.25f, cx + r * 0.65f, cy + r * 0.12f)
                canvas.drawPath(p, paint)
            }
            "mail", "message" -> {
                paint.color = Color.rgb(55, 135, 65)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = d(2f)
                val rect = RectF(cx - r, cy - r * 0.62f, cx + r, cy + r * 0.62f)
                canvas.drawRect(rect, paint)
                canvas.drawLine(rect.left, rect.top, cx, cy + r * 0.15f, paint)
                canvas.drawLine(cx, cy + r * 0.15f, rect.right, rect.top, paint)
            }
            "search" -> {
                paint.color = Color.rgb(45, 120, 55)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = d(2.4f)
                canvas.drawCircle(cx - r * 0.18f, cy - r * 0.18f, r * 0.62f, paint)
                canvas.drawLine(cx + r * 0.28f, cy + r * 0.28f, cx + r * 0.82f, cy + r * 0.82f, paint)
            }
            "settings" -> {
                paint.color = Color.rgb(45, 120, 55)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = d(2.6f)
                canvas.drawCircle(cx, cy, r * 0.55f, paint)
                for (i in 0 until 8) {
                    val a = Math.toRadians((i * 45).toDouble())
                    canvas.drawLine(cx + kotlin.math.cos(a).toFloat() * r * 0.75f,
                        cy + kotlin.math.sin(a).toFloat() * r * 0.75f,
                        cx + kotlin.math.cos(a).toFloat() * r * 1.02f,
                        cy + kotlin.math.sin(a).toFloat() * r * 1.02f, paint)
                }
            }
            "heart" -> {
                paint.color = Color.rgb(225, 35, 65)
                paint.style = Paint.Style.FILL
                val p = android.graphics.Path()
                p.moveTo(cx, cy + r)
                p.cubicTo(cx - r * 1.5f, cy, cx - r * 0.8f, cy - r * 1.2f, cx, cy - r * 0.35f)
                p.cubicTo(cx + r * 0.8f, cy - r * 1.2f, cx + r * 1.5f, cy, cx, cy + r)
                canvas.drawPath(p, paint)
            }
            "star", "spark" -> {
                paint.color = if (kind == "star") Color.rgb(75, 135, 65) else Color.rgb(35, 130, 65)
                paint.style = Paint.Style.FILL
                val p = android.graphics.Path()
                for (i in 0 until 10) {
                    val a = Math.toRadians((-90 + i * 36).toDouble())
                    val rr = if (i % 2 == 0) r else r * 0.42f
                    val x = cx + kotlin.math.cos(a).toFloat() * rr
                    val y = cy + kotlin.math.sin(a).toFloat() * rr
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                canvas.drawPath(p, paint)
            }
            "sun" -> {
                paint.color = Color.rgb(246, 180, 35)
                paint.style = Paint.Style.FILL
                canvas.drawCircle(cx, cy, r * 0.55f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = d(2f)
                for (i in 0 until 8) {
                    val a = Math.toRadians((i * 45).toDouble())
                    canvas.drawLine(cx + kotlin.math.cos(a).toFloat() * r * 0.78f,
                        cy + kotlin.math.sin(a).toFloat() * r * 0.78f,
                        cx + kotlin.math.cos(a).toFloat() * r * 1.08f,
                        cy + kotlin.math.sin(a).toFloat() * r * 1.08f, paint)
                }
            }
            "club", "spade" -> {
                paint.color = Color.rgb(50, 105, 55)
                paint.style = Paint.Style.FILL
                if (kind == "club") {
                    canvas.drawCircle(cx, cy - r * 0.35f, r * 0.48f, paint)
                    canvas.drawCircle(cx - r * 0.48f, cy + r * 0.05f, r * 0.48f, paint)
                    canvas.drawCircle(cx + r * 0.48f, cy + r * 0.05f, r * 0.48f, paint)
                    canvas.drawRect(cx - r * 0.12f, cy, cx + r * 0.12f, cy + r * 0.92f, paint)
                } else {
                    val p = android.graphics.Path()
                    p.moveTo(cx, cy - r)
                    p.cubicTo(cx - r * 1.05f, cy - r * 0.15f, cx - r * 0.72f, cy + r * 0.50f, cx, cy + r * 0.12f)
                    p.cubicTo(cx + r * 0.72f, cy + r * 0.50f, cx + r * 1.05f, cy - r * 0.15f, cx, cy - r)
                    p.close()
                    canvas.drawPath(p, paint)
                    canvas.drawRect(cx - r * 0.12f, cy + r * 0.08f, cx + r * 0.12f, cy + r * 0.92f, paint)
                }
            }
            "folder" -> {
                paint.color = Color.rgb(225, 190, 65)
                paint.style = Paint.Style.FILL
                canvas.drawRoundRect(RectF(cx - r, cy - r * 0.45f, cx + r, cy + r * 0.75f), d(2f), d(2f), paint)
                canvas.drawRect(RectF(cx - r * 0.75f, cy - r * 0.70f, cx, cy - r * 0.28f), paint)
            }
            "add" -> {
                paint.color = Color.rgb(50, 130, 60)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = d(2.5f)
                canvas.drawCircle(cx, cy, r * 0.8f, paint)
                canvas.drawLine(cx - r * 0.45f, cy, cx + r * 0.45f, cy, paint)
                canvas.drawLine(cx, cy - r * 0.45f, cx, cy + r * 0.45f, paint)
            }
            "dot" -> {
                paint.color = Color.rgb(65, 145, 75)
                paint.style = Paint.Style.FILL
                canvas.drawCircle(cx, cy, r * 0.55f, paint)
            }
            "ring" -> {
                paint.color = Color.rgb(70, 140, 80)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = d(2f)
                canvas.drawCircle(cx, cy, r * 0.62f, paint)
            }
            "grid" -> {
                paint.color = Color.rgb(60, 125, 65)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = d(1.8f)
                canvas.drawRect(RectF(cx-r*0.7f,cy-r*0.7f,cx+r*0.7f,cy+r*0.7f),paint)
                canvas.drawLine(cx,cy-r*0.7f,cx,cy+r*0.7f,paint)
                canvas.drawLine(cx-r*0.7f,cy,cx+r*0.7f,cy,paint)
            }
            "document" -> {
                paint.color = Color.rgb(65, 125, 70)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = d(2f)
                canvas.drawRect(RectF(cx-r*0.72f,cy-r*0.9f,cx+r*0.72f,cy+r*0.9f),paint)
                canvas.drawLine(cx-r*0.42f,cy-r*0.25f,cx+r*0.42f,cy-r*0.25f,paint)
                canvas.drawLine(cx-r*0.42f,cy+r*0.15f,cx+r*0.42f,cy+r*0.15f,paint)
            }
            "call" -> {
                paint.color = Color.rgb(60, 130, 70)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = d(2.4f)
                canvas.drawCircle(cx, cy, r * 0.75f, paint)
                canvas.drawCircle(cx, cy, r * 0.22f, paint)
            }
            "square" -> {
                paint.color = Color.rgb(60, 125, 65)
                paint.style = Paint.Style.FILL
                canvas.drawRect(RectF(cx-r*0.55f,cy-r*0.55f,cx+r*0.55f,cy+r*0.55f),paint)
            }
            "text" -> {
                paint.color = Color.rgb(60, 125, 65)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = d(2f)
                canvas.drawLine(cx-r*0.75f,cy-r*0.55f,cx+r*0.75f,cy-r*0.55f,paint)
                canvas.drawLine(cx,cy-r*0.55f,cx,cy+r*0.65f,paint)
                canvas.drawLine(cx-r*0.35f,cy+r*0.65f,cx+r*0.35f,cy+r*0.65f,paint)
            }
            else -> {
                paint.color = Color.rgb(55, 125, 65)
                paint.style = Paint.Style.FILL
                canvas.drawCircle(cx, cy, r * 0.55f, paint)
            }
        }
    }

    fun setKind(newKind: String) {
        if (kind != newKind) { kind = newKind; invalidate() }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val wanted = d(iconDp * 1.8f).toInt().coerceAtLeast(d(24f).toInt())
        setMeasuredDimension(
            resolveSize(wanted, widthMeasureSpec),
            resolveSize(wanted, heightMeasureSpec)
        )
    }
}

}