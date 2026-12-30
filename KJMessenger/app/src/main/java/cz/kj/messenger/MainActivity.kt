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
        box.setBackgroundColor(Color.rgb(214, 239, 204))

        // ICQ 6 desktop-inspired layout: framed contact list on the left,
        // large conversation window on the right, with a compact retro toolbar.
        val frame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(6, 6, 6, 6)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(238, 250, 233))
                setStroke(1, Color.rgb(117, 170, 99))
            }
        }
        box.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 3, 8, 3)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(111, 190, 86))
                setStroke(1, Color.rgb(52, 126, 48))
            }
        }
        top.addView(text("✤", 31f, Color.WHITE, true), LinearLayout.LayoutParams(43, 45))
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(text("ICQ Messenger", 18f, Color.WHITE, true))
        brand.addView(text("Main  •  Contacts  •  Help", 10f, Color.rgb(232, 255, 224)))
        top.addView(brand, LinearLayout.LayoutParams(0, 45, 1f))
        top.addView(text("●", 16f, Color.WHITE, true), LinearLayout.LayoutParams(28, 45))
        top.addView(text("—", 16f, Color.WHITE), LinearLayout.LayoutParams(28, 45))
        top.addView(text("×", 18f, Color.WHITE, true), LinearLayout.LayoutParams(28, 45))
        frame.addView(top)

        val split = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(5, 5, 5, 5)
        }
        frame.addView(split, LinearLayout.LayoutParams(-1, 0, 1f))

        val contacts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(247, 252, 244))
                setStroke(1, Color.rgb(157, 194, 139))
            }
            setPadding(4, 4, 4, 4)
        }
        val chat = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.WHITE)
                setStroke(1, Color.rgb(157, 194, 139))
            }
            setPadding(4, 4, 4, 4)
        }
        split.addView(contacts, LinearLayout.LayoutParams(0, -1, 0.40f).apply { rightMargin = 4 })
        split.addView(chat, LinearLayout.LayoutParams(0, -1, 0.60f))

        // Left pane
        val me = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(6, 5, 6, 5)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(224, 245, 215))
                setStroke(1, Color.rgb(181, 216, 160))
            }
        }
        me.addView(text("🙂", 30f), LinearLayout.LayoutParams(42, 44))
        val meText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        meText.addView(text(name, 15f, darkGreen, true))
        meText.addView(text("🟢 Online", 11f, green))
        me.addView(meText, LinearLayout.LayoutParams(0, 44, 1f))
        me.addView(text("▾", 17f, darkGreen))
        contacts.addView(me)

        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        listOf("Main", "Contacts").forEachIndexed { i, label ->
            val t = text(label, 12f, if (i == 0) darkGreen else Color.GRAY, i == 0)
            t.gravity = Gravity.CENTER
            t.background = android.graphics.drawable.GradientDrawable().apply {
                setColor(if (i == 0) Color.rgb(229, 247, 220) else Color.rgb(242, 248, 239))
                setStroke(1, Color.rgb(190, 211, 179))
            }
            tabs.addView(t, LinearLayout.LayoutParams(0, 34, 1f).apply { rightMargin = 2 })
        }
        contacts.addView(tabs, LinearLayout.LayoutParams(-1, 34).apply { topMargin = 4; bottomMargin = 4 })

        val quick = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(237, 247, 232))
                setStroke(1, Color.rgb(202, 220, 193))
            }
        }
        listOf("👤", "💗", "🔔", "📁", "⚙").forEach { icon ->
            quick.addView(text(icon, 19f).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, 36, 1f))
        }
        contacts.addView(quick)

        val search = EditText(this).apply {
            hint = "Search contacts"
            setSingleLine(true)
            textSize = 13f
            setTextColor(Color.rgb(30, 30, 30))
            setHintTextColor(Color.GRAY)
            setPadding(8, 0, 8, 0)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.WHITE)
                setStroke(1, Color.rgb(174, 202, 158))
                cornerRadius = 3f
            }
        }
        contacts.addView(search, LinearLayout.LayoutParams(-1, 40).apply { topMargin = 5; bottomMargin = 5 })

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contacts.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))

        val group = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(6, 0, 5, 0)
            gravity = Gravity.CENTER_VERTICAL
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(213, 239, 201))
                setStroke(1, Color.rgb(184, 214, 170))
            }
        }
        group.addView(text("▾  General", 13f, darkGreen, true), LinearLayout.LayoutParams(0, 30, 1f))
        group.addView(text("4", 11f, Color.GRAY))
        list.addView(group)

        addContactClassic(list, "Irina", "Online", true) { renderChat(chat, "Irina") }
        addContactClassic(list, "Marie", "Online", true) { renderChat(chat, "Marie") }
        addContactClassic(list, "Tom", "Offline", false) { renderChat(chat, "Tom") }
        addContactClassic(list, "Karel", "Offline", false) { renderChat(chat, "Karel") }

        val leftBottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(226, 242, 219))
                setStroke(1, Color.rgb(190, 211, 179))
            }
        }
        listOf("☎", "✉", "⌨").forEach { icon ->
            leftBottom.addView(text(icon, 20f).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, 38, 1f))
        }
        contacts.addView(leftBottom)

        // Right pane
        renderChat(chat, "Irina")
    }

    private fun addContactClassic(parent: LinearLayout, name: String, status: String, online: Boolean, click: () -> Unit) {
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
        row.addView(text("🙂", 24f), LinearLayout.LayoutParams(32, 42))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        col.addView(text(name, 14f, Color.rgb(30, 30, 30), true))
        col.addView(text(status, 10f, if (online) green else Color.GRAY))
        row.addView(col, LinearLayout.LayoutParams(0, 42, 1f))
        row.addView(text("›", 23f, Color.LTGRAY))
        parent.addView(row)
        parent.addView(line(1))
    }

    private fun renderChat(chat: LinearLayout, contact: String) {
        chat.removeAllViews()

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 3, 7, 3)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(115, 193, 91))
                setStroke(1, Color.rgb(57, 132, 53))
            }
        }
        head.addView(text("🙂", 30f), LinearLayout.LayoutParams(43, 47))
        val hc = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        hc.addView(text(contact, 17f, Color.WHITE, true))
        hc.addView(text("🟢 Online   •   UIN 10000002", 10f, Color.rgb(231, 255, 224)))
        head.addView(hc, LinearLayout.LayoutParams(0, 47, 1f))
        head.addView(text("—", 16f, Color.WHITE))
        head.addView(text("×", 17f, Color.WHITE, true), LinearLayout.LayoutParams(28, 47))
        chat.addView(head)

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(238, 248, 234))
                setStroke(1, Color.rgb(203, 220, 195))
            }
        }
        listOf("📨", "📎", "☎", "👥", "✉", "😊").forEach { icon ->
            toolbar.addView(text(icon, 19f).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, 35, 1f))
        }
        chat.addView(toolbar)

        val messages = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 10, 10, 10)
        }
        val scroll = ScrollView(this).apply { addView(messages) }
        chat.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        bubble(messages, contact, "Ahoj! Vítej v novém ICQ Messengeru 👋", false)
        bubble(messages, "Ty", "Ahoj, testuju nový vzhled.", true)
        bubble(messages, contact, "Psaní už funguje. Tohle je nové ICQ 6 rozložení.", false)

        val input = EditText(this).apply {
            hint = "Write a message..."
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
                setStroke(1, Color.rgb(145, 190, 125))
                cornerRadius = 3f
            }
        }
        val send = button("Send").apply { textSize = 14f }
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 4, 4, 4)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(233, 246, 228))
                setStroke(1, Color.rgb(196, 216, 186))
            }
        }
        inputRow.addView(input, LinearLayout.LayoutParams(0, 48, 1f))
        inputRow.addView(send, LinearLayout.LayoutParams(76, 48).apply { leftMargin = 4 })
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
