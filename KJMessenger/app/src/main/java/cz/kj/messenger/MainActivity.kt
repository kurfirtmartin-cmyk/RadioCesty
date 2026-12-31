package cz.kj.messenger

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.content.Context
import android.content.SharedPreferences
import android.media.ToneGenerator
import android.media.AudioManager
import android.view.Gravity
import android.view.View
import android.widget.*
import java.util.Locale
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {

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
    private var currentMessages: LinearLayout? = null
    private var networkStatus: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("kj_messenger", Context.MODE_PRIVATE)
        showLogin()
    }

    private fun base(): LinearLayout {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(245, 250, 242))
        }
        setContentView(root)
        return root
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
            setPadding(12, 0, 12, 0)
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
        layoutParams = LinearLayout.LayoutParams(-1, height)
    }

    private fun showLogin() {
        val box = base()
        box.setPadding(0, 18, 0, 0)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(14, 8, 12, 8)
            setBackgroundColor(Color.rgb(196, 236, 178))
        }
        header.addView(text("✤", 34f, green, true), LinearLayout.LayoutParams(52, 52))
        header.addView(text("KJ Messenger", 24f, darkGreen, true), LinearLayout.LayoutParams(0, 52, 1f))
        header.addView(text("●", 20f, green, true), LinearLayout.LayoutParams(38, 52))
        box.addView(header)
        box.addView(line(2))

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 22, 20, 18)
        }
        content.addView(text("Přihlášení", 24f, darkGreen, true))
        content.addView(text("Přihlas se ke svému KJ Messenger účtu", 14f, Color.DKGRAY).apply {
            setPadding(0, 4, 0, 18)
        })

        val uin = EditText(this).apply {
            hint = "UIN nebo přezdívka"
            setSingleLine(true)
            textSize = 17f
            setTextColor(Color.rgb(25, 25, 25))
            setHintTextColor(Color.rgb(120, 120, 120))
            isFocusable = true
            isFocusableInTouchMode = true
            setPadding(14, 0, 14, 0)
        }
        val pass = EditText(this).apply {
            hint = "Heslo"
            setSingleLine(true)
            textSize = 17f
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setPadding(14, 0, 14, 0)
        }
        content.addView(uin, LinearLayout.LayoutParams(-1, 56).apply { bottomMargin = 10 })
        content.addView(pass, LinearLayout.LayoutParams(-1, 56))

        val login = button("🟢   PŘIHLÁSIT SE")
        content.addView(login, LinearLayout.LayoutParams(-1, 58).apply { topMargin = 14 })

        val register = button("✚   VYTVOŘIT NOVÝ ÚČET")
        content.addView(register, LinearLayout.LayoutParams(-1, 58).apply { topMargin = 10 })

        val demo = text("TEST ÚČET: UIN 10000001   •   HESLO 1234", 13f, darkGreen, true)
        demo.gravity = Gravity.CENTER
        demo.setPadding(4, 14, 4, 8)
        content.addView(demo, LinearLayout.LayoutParams(-1, 48))

        val status = text("", 14f, Color.rgb(170, 50, 40))
        status.gravity = Gravity.CENTER
        content.addView(status, LinearLayout.LayoutParams(-1, 55))

        content.addView(line(), LinearLayout.LayoutParams(-1, 1).apply { topMargin = 4 })
        content.addView(text("KJ Messenger • retro messenger ve stylu klasických ICQ klientů\nÚčet je v této testovací verzi uložen přímo v telefonu.", 12f, Color.GRAY).apply {
            setPadding(0, 12, 0, 0)
        })

        box.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))

        if (prefs.getString("uin", null) == null) {
            prefs.edit().putString("uin", "10000001").putString("name", "Test").putString("password", "1234").apply()
        }

        login.setOnClickListener {
            val name = uin.text.toString().trim()
            val pw = pass.text.toString()
            if (name.isBlank() || pw.isBlank()) {
                status.text = "Vyplň UIN / přezdívku a heslo."
                return@setOnClickListener
            }
            val savedUin = prefs.getString("uin", "10000001")
            val savedName = prefs.getString("name", "Test")
            val savedPw = prefs.getString("password", "1234")
            if ((name == savedUin || name.equals(savedName, true)) && pw == savedPw) {
                beep()
                showMessenger(savedName ?: name, savedUin ?: name)
            } else {
                status.text = "Nesprávné UIN / přezdívka nebo heslo."
            }
        }
        register.setOnClickListener { showRegistration() }
    }

    private fun showRegistration() {
        val box = base()
        box.setPadding(0, 18, 0, 0)
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16, 10, 12, 10)
            setBackgroundColor(Color.rgb(201, 239, 181))
        }
        header.addView(text("✤", 34f, green, true), LinearLayout.LayoutParams(52, 52))
        header.addView(text("Nový účet", 25f, darkGreen, true), LinearLayout.LayoutParams(0, -2, 1f))
        box.addView(header)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 24, 22, 10)
        }
        content.addView(text("Registrace", 24f, darkGreen, true))
        content.addView(text("Vytvoř si vlastní UIN jako za starých časů.", 14f, Color.GRAY).apply {
            setPadding(0, 4, 0, 20)
        })

        val name = EditText(this).apply { hint = "Přezdívka"; setSingleLine(true) }
        val pw = EditText(this).apply {
            hint = "Heslo"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val pw2 = EditText(this).apply {
            hint = "Heslo znovu"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        content.addView(name, LinearLayout.LayoutParams(-1, 54).apply { bottomMargin = 10 })
        content.addView(pw, LinearLayout.LayoutParams(-1, 54).apply { bottomMargin = 10 })
        content.addView(pw2, LinearLayout.LayoutParams(-1, 54))

        val create = button("✚  Zaregistrovat účet").apply {
            setTextColor(Color.WHITE)
            setBackgroundColor(green)
            textSize = 17f
        }
        content.addView(create, LinearLayout.LayoutParams(-1, 56).apply { topMargin = 18 })

        val back = button("← Zpět na přihlášení")
        content.addView(back, LinearLayout.LayoutParams(-1, 52))

        val result = text("", 14f, darkGreen)
        result.gravity = Gravity.CENTER
        content.addView(result, LinearLayout.LayoutParams(-1, 80))
        box.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))

        create.setOnClickListener {
            val n = name.text.toString().trim()
            val p = pw.text.toString()
            if (n.length < 3) { result.text = "Přezdívka musí mít alespoň 3 znaky."; return@setOnClickListener }
            if (p.length < 4) { result.text = "Heslo musí mít alespoň 4 znaky."; return@setOnClickListener }
            if (p != pw2.text.toString()) { result.text = "Hesla se neshodují."; return@setOnClickListener }
            val uin = (10000000 + Random.nextInt(89999999)).toString()
            prefs.edit().putString("uin", uin).putString("name", n).putString("password", p).apply()
            beep()
            result.text = "Účet vytvořen!\nTvoje UIN: $uin\n\nTeď se můžeš přihlásit."
        }
        back.setOnClickListener { showLogin() }
    }

    private fun showMessenger(name: String, uin: String) {
        network?.close()
        network = NetworkClient(
            onPresence = { contactUin, contactName, online ->
                if (online) onlineUins.add(contactUin) else onlineUins.remove(contactUin)
                if (contactUin == currentContactUin) {
                    networkStatus?.text = if (online) "Online" else "Offline"
                }
            },
            onChat = { fromUin, fromName, message ->
                if (fromUin != uin && fromUin == currentContactUin) {
                    currentMessages?.let { bubble(it, fromName, message, false) }
                }
            },
            onStatus = { status -> networkStatus?.text = status }
        )
        network?.connectPresence(uin, name)

        val box = base()
        box.setBackgroundColor(Color.rgb(222, 241, 252))

        val frame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(5, 5, 5, 5)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(236, 250, 232))
                setStroke(1, Color.rgb(93, 150, 84))
            }
        }
        box.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))

        val title = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(7, 0, 4, 0)
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(170, 231, 139), Color.rgb(78, 177, 69))
            ).apply { setStroke(1, Color.rgb(58, 135, 57)) }
        }
        title.addView(text("✤", 30f, Color.WHITE, true), LinearLayout.LayoutParams(38, 42))
        title.addView(text("ICQ Messenger", 18f, Color.WHITE, true), LinearLayout.LayoutParams(0, 42, 1f))
        title.addView(text("●", 13f, Color.WHITE, true), LinearLayout.LayoutParams(25, 42))
        title.addView(text("—", 15f, Color.WHITE, true), LinearLayout.LayoutParams(25, 42))
        title.addView(text("×", 17f, Color.WHITE, true), LinearLayout.LayoutParams(25, 42))
        frame.addView(title)

        val split = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(3, 3, 3, 3)
        }
        frame.addView(split, LinearLayout.LayoutParams(-1, 0, 1f))

        val contacts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(2, 2, 2, 2)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(247, 253, 245))
                setStroke(1, Color.rgb(154, 195, 139))
            }
        }
        val chat = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(2, 2, 2, 2)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.WHITE)
                setStroke(1, Color.rgb(154, 195, 139))
            }
        }
        split.addView(contacts, LinearLayout.LayoutParams(0, -1, 0.41f).apply { rightMargin = 3 })
        split.addView(chat, LinearLayout.LayoutParams(0, -1, 0.59f))

        val me = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(5, 2, 4, 2)
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(235, 250, 226), Color.rgb(213, 239, 201))
            ).apply { setStroke(1, Color.rgb(180, 214, 162)) }
        }
        me.addView(text("☺", 29f, Color.rgb(35, 155, 70), true), LinearLayout.LayoutParams(39, 43))
        val meText=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER_VERTICAL}
        meText.addView(text(name,15f,darkGreen,true))
        meText.addView(text("Online",9f,green))
        me.addView(meText,LinearLayout.LayoutParams(0,43,1f))
        me.addView(text("▾",14f,darkGreen,true),LinearLayout.LayoutParams(22,43))
        contacts.addView(me)

        val mainTabs=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        listOf("Main","Contacts").forEachIndexed{i,label->
            val t=text(label,12f,if(i==0)darkGreen else Color.GRAY,i==0)
            t.gravity=Gravity.CENTER
            t.background=android.graphics.drawable.GradientDrawable().apply{
                setColor(if(i==0)Color.rgb(225,246,216) else Color.rgb(245,249,243))
                setStroke(1,Color.rgb(190,211,179))
            }
            mainTabs.addView(t,LinearLayout.LayoutParams(0,29,1f))
        }
        contacts.addView(mainTabs)

        val quick=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER
            background=android.graphics.drawable.GradientDrawable().apply{
                setColor(Color.rgb(238,247,233)); setStroke(1,Color.rgb(196,214,187))
            }
        }
        val addContactButton = retroIcon("♟",19f)
        val favoritesButton = retroIcon("♥",19f)
        val alertsButton = retroIcon("♟",19f)
        val folderButton = retroIcon("□",19f)
        val settingsButton = retroIcon("⚙",19f)
        listOf(addContactButton, favoritesButton, alertsButton, folderButton, settingsButton).forEach {
            quick.addView(it, LinearLayout.LayoutParams(0,35,1f))
        }
        addContactButton.setOnClickListener { showAddContactDialog() }
        settingsButton.setOnClickListener { showSettingsDialog(name, uin) }
        contacts.addView(quick)

        val search=EditText(this).apply{
            hint="Search contacts"
            setSingleLine(true)
            textSize=12f
            setTextColor(Color.rgb(25,25,25))
            setHintTextColor(Color.GRAY)
            setPadding(7,0,7,0)
            background=android.graphics.drawable.GradientDrawable().apply{
                setColor(Color.WHITE); setStroke(1,Color.rgb(174,202,158))
            }
        }
        contacts.addView(search,LinearLayout.LayoutParams(-1,36).apply{topMargin=4;bottomMargin=4})

        val scrollList=ScrollView(this)
        val list=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        scrollList.addView(list)
        contacts.addView(scrollList,LinearLayout.LayoutParams(-1,0,1f))

        val group=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL
            setPadding(5,0,4,0)
            background=android.graphics.drawable.GradientDrawable().apply{
                setColor(Color.rgb(215,240,204)); setStroke(1,Color.rgb(181,211,165))
            }
        }
        group.addView(text("▾  General",12f,darkGreen,true),LinearLayout.LayoutParams(0,28,1f))
        group.addView(text("4",10f,Color.GRAY))
        list.addView(group)

        val contactItems = loadContacts()
        contactItems.forEach { item ->
            val contactName = item.optString("name")
            val contactUin = item.optString("uin")
            if (contactName.isNotBlank() && contactUin.isNotBlank()) {
                val online = onlineUins.contains(contactUin)
                addContactClassic(list, contactName, contactUin, if (online) "Online" else "Offline", online) {
                    renderChat(chat, contactName, contactUin)
                }
            }
        }

        val bottom=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER
            background=android.graphics.drawable.GradientDrawable().apply{
                setColor(Color.rgb(225,242,218)); setStroke(1,Color.rgb(190,211,179))
            }
        }
        listOf("☎","✉","▦").forEach{icon->bottom.addView(retroIcon(icon,20f),LinearLayout.LayoutParams(0,34,1f))}
        contacts.addView(bottom)

        val first = contactItems.firstOrNull()
        if (first != null) {
            renderChat(chat, first.optString("name"), first.optString("uin"))
        }

        networkStatus = text("Připojuji…", 9f, green)
        networkStatus?.gravity = Gravity.CENTER
        frame.addView(networkStatus, LinearLayout.LayoutParams(-1, 18))
    }

    private fun retroIcon(value: String, size: Float = 20f): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            gravity = Gravity.CENTER
            includeFontPadding = true
            setTextColor(Color.rgb(45, 115, 55))
            setPadding(1, 1, 1, 1)
        }

    private fun addContactClassic(parent: LinearLayout, name: String, uin: String, status: String, online: Boolean, click: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(5, 2, 4, 2)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(249, 253, 247))
                setStroke(1, Color.rgb(226, 235, 221))
            }
            setOnClickListener { click() }
        }
        row.addView(text("✤", 18f, if (online) green else Color.rgb(150, 150, 150), true), LinearLayout.LayoutParams(25, 42))
        row.addView(text("☺", 24f, Color.rgb(35, 35, 35), true), LinearLayout.LayoutParams(32, 42))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        col.addView(text(name, 14f, Color.rgb(30, 30, 30), true))
        col.addView(text(status, 10f, if (online) green else Color.GRAY))
        row.addView(col, LinearLayout.LayoutParams(0, 42, 1f))
        row.addView(text("›", 23f, Color.LTGRAY))
        parent.addView(row)
        parent.addView(line(1))
    }

    private fun renderChat(chat: LinearLayout, contact: String, contactUin: String) {
        chat.removeAllViews()
        currentContactName = contact
        currentContactUin = contactUin
        currentMessages = null
        network?.connectChat(prefs.getString("uin", "") ?: "", contactUin)

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 3, 7, 3)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(115, 193, 91))
                setStroke(1, Color.rgb(57, 132, 53))
            }
        }
        head.addView(text("☺", 30f, Color.rgb(255, 242, 80), true), LinearLayout.LayoutParams(43, 47))
        val hc = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        hc.addView(text(contact, 17f, Color.WHITE, true))
        hc.addView(text((if (onlineUins.contains(contactUin)) "Online" else "Offline") + "   •   UIN " + contactUin, 10f, Color.rgb(231, 255, 224)))
        head.addView(hc, LinearLayout.LayoutParams(0, 47, 1f))
        head.addView(text("—", 16f, Color.WHITE))
        head.addView(text("×", 17f, Color.WHITE, true), LinearLayout.LayoutParams(28, 47))
        chat.addView(head)

        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(2, 2, 2, 2)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(220, 244, 211))
                setStroke(1, Color.rgb(184, 211, 170))
            }
        }
        listOf(contact, "Gregory", "Beth", "Ami").forEachIndexed { i, label ->
            val t = TextView(this).apply {
                text = "✤ $label   ×"
                textSize = 10f
                gravity = Gravity.CENTER
                setTextColor(if (i == 0) darkGreen else Color.rgb(70, 105, 70))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(if (i == 0) Color.rgb(184, 231, 157) else Color.rgb(221, 244, 212))
                    setStroke(1, Color.rgb(154, 198, 139))
                    cornerRadius = 8f
                }
            }
            tabs.addView(t, LinearLayout.LayoutParams(0, 29, 1f).apply { leftMargin = 2; rightMargin = 2 })
        }
        chat.addView(tabs)

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(3, 2, 3, 2)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(238, 248, 234))
                setStroke(1, Color.rgb(203, 220, 195))
            }
        }
        listOf("▤", "✉", "☎", "◎", "▣", "⌕").forEach { icon ->
            toolbar.addView(retroIcon(icon, 19f), LinearLayout.LayoutParams(0, 32, 1f).apply {
                leftMargin = 2; rightMargin = 2
            })
        }
        toolbar.addView(retroIcon("⌃", 17f), LinearLayout.LayoutParams(30, 32))
        chat.addView(toolbar)

        val body = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        chat.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))

        val messageColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(3, 3, 3, 3)
        }
        body.addView(messageColumn, LinearLayout.LayoutParams(0, -1, 1f))

        val profile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            setPadding(4, 5, 4, 3)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(232, 249, 225))
                setStroke(1, Color.rgb(185, 214, 169))
            }
        }
        body.addView(profile, LinearLayout.LayoutParams(68, -1).apply { leftMargin = 2 })
        profile.addView(text("☺", 38f, Color.rgb(255, 235, 55), true).apply {
            gravity = Gravity.CENTER
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(247, 235, 75)); setStroke(1, Color.rgb(170, 170, 80))
            }
        }, LinearLayout.LayoutParams(52, 58).apply { bottomMargin = 3 })
        profile.addView(text("✤ $contact", 9f, darkGreen, true), LinearLayout.LayoutParams(-1, 28))
        profile.addView(text("Online", 8f, green, true), LinearLayout.LayoutParams(-1, 18))

        val notice = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 0, 4, 0)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(230, 245, 220)); setStroke(1, Color.rgb(187, 211, 170))
            }
        }
        notice.addView(text("⚠", 13f, Color.rgb(194, 154, 15), true), LinearLayout.LayoutParams(22, 24))
        notice.addView(text("You have 10 SMS left.", 8f, darkGreen, true), LinearLayout.LayoutParams(0, 24, 1f))
        notice.addView(text("Click to buy", 8f, Color.rgb(40, 110, 150), true), LinearLayout.LayoutParams(65, 24))
        messageColumn.addView(notice)

        val messages = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(5, 4, 5, 4)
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

        bubble(messages, contact, "Ahoj! Vítej v novém ICQ Messengeru 👋", false)
        bubble(messages, "Ty", "Ahoj, testuju nový vzhled.", true)
        bubble(messages, contact, "Psaní už funguje. Tohle je nové ICQ 6 rozložení.", false)

        val input = EditText(this).apply {
            hint = "Write a message..."
            setSingleLine(true)
            textSize = 14f
            setTextColor(Color.rgb(25, 25, 25))
            setHintTextColor(Color.rgb(125, 125, 125))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            isFocusable = true
            isFocusableInTouchMode = true
            isEnabled = true
            setPadding(7, 0, 7, 0)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.WHITE); setStroke(1, Color.rgb(155, 194, 132))
            }
        }
        messageColumn.addView(input, LinearLayout.LayoutParams(-1, 52).apply { topMargin = 3 })

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        listOf("T", "☺", "Z", "⋮").forEach { icon -> actions.addView(retroIcon(icon, 18f), LinearLayout.LayoutParams(32, 28)) }
        val send = button("Send").apply { textSize = 12f; setPadding(7,0,7,0) }
        actions.addView(View(this), LinearLayout.LayoutParams(0,28,1f))
        actions.addView(send, LinearLayout.LayoutParams(60,28))
        messageColumn.addView(actions)

        val smiles = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(3, 1, 3, 1)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(218,245,205)); setStroke(1,Color.rgb(168,205,147))
            }
        }
        listOf("☺","☻","☹","◉","◎","★","♥","☀","♣","♠","✦","✿").forEach { face ->
            smiles.addView(text(face, 17f, darkGreen, true).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(0, 31, 1f))
        }
        messageColumn.addView(smiles, LinearLayout.LayoutParams(-1, 34))

        send.setOnClickListener {
            val msg = input.text.toString().trim()
            if (msg.isNotEmpty()) {
                bubble(messages, "Ty", msg, true)
                network?.sendChat(prefs.getString("uin", "") ?: "", prefs.getString("name", "Ty") ?: "Ty", msg)
                input.text.clear()
                beep()
                scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
            }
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
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(22, 8, 22, 4) }
        val name = EditText(this).apply { hint = "Přezdívka"; setSingleLine(true) }
        val uin = EditText(this).apply { hint = "UIN druhého člověka"; setSingleLine(true); inputType = android.text.InputType.TYPE_CLASS_NUMBER }
        box.addView(name, LinearLayout.LayoutParams(-1, 52))
        box.addView(uin, LinearLayout.LayoutParams(-1, 52))
        AlertDialog.Builder(this).setTitle("Přidat kontakt").setView(box)
            .setPositiveButton("Přidat") { _, _ ->
                val n = name.text.toString().trim()
                val id = uin.text.toString().trim()
                if (n.length >= 2 && id.length >= 5) {
                    saveContact(n, id)
                    showMessenger(prefs.getString("name", "Test") ?: "Test", prefs.getString("uin", "10000001") ?: "10000001")
                }
            }
            .setNegativeButton("Zrušit", null).show()
    }

    private fun showSettingsDialog(name: String, uin: String) {
        val msg = "Přezdívka: $name\nUIN: $uin\n\nStav: " + (networkStatus?.text ?: "neznámý") +
            "\n\nChat funguje přes internet v reálném čase. Účet a heslo zůstávají uložené v tomto telefonu."
        AlertDialog.Builder(this).setTitle("ICQ Messenger – Nastavení").setMessage(msg)
            .setPositiveButton("Přidat kontakt") { _, _ -> showAddContactDialog() }
            .setNeutralButton("Odhlásit") { _, _ ->
                network?.close()
                showLogin()
            }
            .setNegativeButton("Zavřít", null).show()
    }

    override fun onDestroy() {
        network?.close()
        super.onDestroy()
    }

    private fun addContact(parent: LinearLayout, name: String, message: String, online: Boolean, click: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(10, 6, 10, 6)
            setBackgroundColor(Color.WHITE)
            setOnClickListener { click() }
        }
        row.addView(text(if (online) "🟢" else "🔴", 18f), LinearLayout.LayoutParams(28, 54))
        row.addView(text("🙂", 30f), LinearLayout.LayoutParams(44, 54))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        col.addView(text(name, 17f, Color.rgb(30, 30, 30), true))
        col.addView(text(message, 12f, Color.GRAY))
        row.addView(col, LinearLayout.LayoutParams(0, 54, 1f))
        row.addView(text("›", 30f, Color.LTGRAY))
        parent.addView(row)
        parent.addView(line())
    }

    private fun bubble(parent: LinearLayout, who: String, msg: String, mine: Boolean) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (mine) Gravity.END else Gravity.START
            setPadding(4, 3, 4, 3)
        }
        val b = TextView(this).apply {
            text = "$who\n$msg"
            textSize = 14f
            setTextColor(Color.DKGRAY)
            setPadding(14, 9, 14, 9)
            setBackgroundColor(if (mine) Color.rgb(215, 242, 197) else Color.WHITE)
        }
        row.addView(b, LinearLayout.LayoutParams(-2, -2))
        parent.addView(row)
    }

    private fun beep() {
        try {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70).startTone(ToneGenerator.TONE_PROP_BEEP, 100)
        } catch (_: Exception) {}
    }
}
