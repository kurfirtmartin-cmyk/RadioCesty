package cz.kj.messenger

import android.app.Activity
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

class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var root: LinearLayout
    private val green = Color.rgb(55, 170, 72)
    private val darkGreen = Color.rgb(36, 119, 49)
    private val pale = Color.rgb(235, 250, 224)
    private val border = Color.rgb(161, 210, 135)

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
        val box = base()
        box.setBackgroundColor(Color.rgb(226, 246, 221))

        // ICQ 6 inspired two-pane desktop layout: narrow contact list + large conversation pane.
        val split = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(8, 8, 8, 8)
        }
        box.addView(split, LinearLayout.LayoutParams(-1, 0, 1f))

        val contacts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(241, 252, 236))
            setPadding(5, 5, 5, 5)
        }
        split.addView(contacts, LinearLayout.LayoutParams(0, -1, 0.39f))

        val chat = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(5, 5, 5, 5)
        }
        split.addView(chat, LinearLayout.LayoutParams(0, -1, 0.61f))

        // LEFT: classic ICQ contact window
        val title = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 3, 5, 3)
            setBackgroundColor(Color.rgb(191, 235, 174))
        }
        title.addView(text("✤", 30f, green, true), LinearLayout.LayoutParams(42, 44))
        val tc = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tc.addView(text("KJ Messenger", 19f, darkGreen, true))
        tc.addView(text("Main  |  Contacts  |  ⚙", 11f, darkGreen))
        title.addView(tc, LinearLayout.LayoutParams(0, 44, 1f))
        contacts.addView(title)

        val profile = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(7, 7, 5, 7)
        }
        profile.addView(text("🙂", 34f), LinearLayout.LayoutParams(45, 46))
        val pc = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pc.addView(text(name, 16f, Color.DKGRAY, true))
        pc.addView(text("🟢 Online  ▾", 12f, green))
        profile.addView(pc, LinearLayout.LayoutParams(0, 46, 1f))
        contacts.addView(profile)
        contacts.addView(line())

        val quick = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        listOf("👤", "💗", "🔔", "📁").forEach { icon ->
            quick.addView(text(icon, 21f).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, 39, 1f))
        }
        contacts.addView(quick)
        contacts.addView(line())

        val search = EditText(this).apply {
            hint = "Click to search"
            setSingleLine(true)
            textSize = 14f
            setPadding(8, 0, 8, 0)
        }
        contacts.addView(search, LinearLayout.LayoutParams(-1, 43).apply { topMargin = 4; bottomMargin = 4 })

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contacts.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))

        val group = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(5, 3, 5, 3)
            setBackgroundColor(Color.rgb(211, 241, 196))
        }
        group.addView(text("▾ General", 14f, darkGreen, true), LinearLayout.LayoutParams(0, 30, 1f))
        group.addView(text("3/4", 11f, Color.GRAY).apply { gravity = Gravity.CENTER_VERTICAL })
        list.addView(group)

        addContactClassic(list, "Irina", "Online", true) { renderChat(chat, "Irina") }
        addContactClassic(list, "Marie", "Online", true) { renderChat(chat, "Marie") }
        addContactClassic(list, "Tom", "Offline", false) { renderChat(chat, "Tom") }
        addContactClassic(list, "Karel", "Offline", false) { renderChat(chat, "Karel") }

        val bottomTools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(211, 241, 196))
        }
        bottomTools.addView(text("☎", 22f).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, 42, 1f))
        bottomTools.addView(text("✉", 22f).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, 42, 1f))
        bottomTools.addView(text("⌨", 22f).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, 42, 1f))
        contacts.addView(bottomTools)

        // RIGHT: classic ICQ 6 conversation window
        renderChat(chat, "Irina")
    }

    private fun addContactClassic(parent: LinearLayout, name: String, status: String, online: Boolean, click: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 3, 3, 3)
            setBackgroundColor(Color.rgb(238, 250, 232))
            setOnClickListener { click() }
        }
        row.addView(text(if (online) "✤" else "✤", 20f, if (online) green else Color.rgb(190, 90, 90)), LinearLayout.LayoutParams(27, 44))
        row.addView(text("🙂", 25f), LinearLayout.LayoutParams(33, 44))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        col.addView(text(name, 15f, Color.DKGRAY, true))
        col.addView(text(status, 10f, if (online) green else Color.GRAY))
        row.addView(col, LinearLayout.LayoutParams(0, 44, 1f))
        parent.addView(row)
        parent.addView(line())
    }

    private fun renderChat(chat: LinearLayout, contact: String) {
        chat.removeAllViews()

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 3, 6, 3)
            setBackgroundColor(Color.rgb(191, 235, 174))
        }
        head.addView(text("🙂", 31f), LinearLayout.LayoutParams(43, 48))
        val hc = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        hc.addView(text(contact, 18f, darkGreen, true))
        hc.addView(text("🟢 Online", 11f, green))
        head.addView(hc, LinearLayout.LayoutParams(0, 48, 1f))
        head.addView(text("▾", 18f, darkGreen))
        chat.addView(head)

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(5, 2, 5, 2)
            setBackgroundColor(Color.rgb(231, 248, 224))
        }
        listOf("📨", "📎", "☎", "👥", "✉", "😊").forEach { icon ->
            toolbar.addView(text(icon, 20f).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, 38, 1f))
        }
        chat.addView(toolbar)
        chat.addView(line())

        val messages = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 12, 12, 12)
        }
        val scroll = ScrollView(this).apply { addView(messages) }
        chat.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        bubble(messages, contact, "Ahoj! Vítej v KJ Messengeru 👋", false)
        bubble(messages, "Ty", "Ahoj, testuju nového messengera.", true)
        bubble(messages, contact, "Tohle rozložení už připomíná staré ICQ.", false)

        val input = EditText(this).apply {
            hint = "Napiš zprávu…"
            setSingleLine(true)
            textSize = 15f
            setTextColor(Color.rgb(25, 25, 25))
            setHintTextColor(Color.rgb(125, 125, 125))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            isFocusable = true
            isFocusableInTouchMode = true
            isEnabled = true
            setPadding(10, 0, 10, 0)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.WHITE)
                setStroke(1, border)
                cornerRadius = 4f
            }
        }
        val send = button("Odeslat")
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(5, 4, 5, 4)
            setBackgroundColor(Color.rgb(229, 247, 222))
        }
        inputRow.addView(input, LinearLayout.LayoutParams(0, 51, 1f))
        inputRow.addView(send, LinearLayout.LayoutParams(90, 51))
        chat.addView(inputRow)

        send.setOnClickListener {
            val msg = input.text.toString().trim()
            if (msg.isNotEmpty()) {
                bubble(messages, "Ty", msg, true)
                input.text.clear()
                beep()
                scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
            }
        }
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
