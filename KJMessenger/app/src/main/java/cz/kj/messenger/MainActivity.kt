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

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(201, 239, 181))
        }
        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(10, 6, 8, 2)
        }
        titleRow.addView(text("✤", 32f, green, true), LinearLayout.LayoutParams(48, 48))
        titleRow.addView(text("KJ Messenger", 22f, darkGreen, true), LinearLayout.LayoutParams(0, 48, 1f))
        val menu = button("⋮").apply { textSize = 26f; setTextColor(darkGreen) }
        titleRow.addView(menu, LinearLayout.LayoutParams(48, 48))
        top.addView(titleRow)
        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(10, 0, 10, 0)
        }
        tabs.addView(text("Hlavní", 14f, darkGreen, true).apply { gravity = Gravity.CENTER; setPadding(14, 8, 14, 8) }, LinearLayout.LayoutParams(0, 40, 1f))
        tabs.addView(text("Kontakty", 14f, darkGreen, true).apply { gravity = Gravity.CENTER; setPadding(14, 8, 14, 8) }, LinearLayout.LayoutParams(0, 40, 1f))
        top.addView(tabs)
        box.addView(top)

        val profile = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(12, 9, 12, 9)
            setBackgroundColor(pale)
        }
        profile.addView(text("🙂", 38f), LinearLayout.LayoutParams(54, 54))
        val pcol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pcol.addView(text(name, 18f, Color.rgb(35, 35, 35), true))
        pcol.addView(text("🟢 Online  •  UIN $uin", 13f, green))
        profile.addView(pcol, LinearLayout.LayoutParams(0, -2, 1f))
        box.addView(profile)
        box.addView(line())

        val search = EditText(this).apply {
            hint = "🔎  Hledat kontakt"
            setSingleLine(true)
            setPadding(14, 0, 14, 0)
        }
        box.addView(search, LinearLayout.LayoutParams(-1, 50).apply { setMargins(10, 8, 10, 8) })
        box.addView(line())

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))

        val group = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(12, 7, 12, 7)
            setBackgroundColor(Color.rgb(224, 245, 211))
        }
        group.addView(text("▼  Obecné", 14f, darkGreen, true), LinearLayout.LayoutParams(0, 34, 1f))
        group.addView(text("3/4", 13f, Color.GRAY), LinearLayout.LayoutParams(-2, 34))
        list.addView(group)

        addContact(list, "Irina", "Ahoj! Jsi tu?", true) { showChat("Irina") }
        addContact(list, "Marie", "Jsem online", true) { showChat("Marie") }
        addContact(list, "Tom", "Pryč", false) { showChat("Tom") }
        addContact(list, "Karel", "Nerušit", false) { showChat("Karel") }

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(6, 5, 6, 5)
            setBackgroundColor(Color.rgb(210, 239, 195))
        }
        val add = button("👤  Přidat")
        val chat = button("💬  Zprávy")
        val logout = button("⏻  Odhlásit")
        bottom.addView(add, LinearLayout.LayoutParams(0, 52, 1f))
        bottom.addView(chat, LinearLayout.LayoutParams(0, 52, 1f))
        bottom.addView(logout, LinearLayout.LayoutParams(0, 52, 1f))
        box.addView(bottom)
        logout.setOnClickListener { showLogin() }
        add.setOnClickListener { Toast.makeText(this, "Vyhledávání UIN bude v další verzi. Pro test klikni na kontakt.", Toast.LENGTH_SHORT).show() }
        chat.setOnClickListener { showChat("Irina") }
        menu.setOnClickListener { Toast.makeText(this, "Profil • Nastavení • O aplikaci", Toast.LENGTH_SHORT).show() }

        search.setOnEditorActionListener { _, _, _ -> true }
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

    private fun showChat(contact: String) {
        val box = base()
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 6, 8, 6)
            setBackgroundColor(Color.rgb(201, 239, 181))
        }
        val back = button("‹").apply { textSize = 30f; setTextColor(darkGreen) }
        head.addView(back, LinearLayout.LayoutParams(48, 50))
        head.addView(text("🙂", 30f), LinearLayout.LayoutParams(45, 50))
        val hc = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        hc.addView(text(contact, 18f, darkGreen, true))
        hc.addView(text("🟢 Online", 12f, green))
        head.addView(hc, LinearLayout.LayoutParams(0, 50, 1f))
        box.addView(head)

        val messages = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 12, 12, 12)
        }
        box.addView(ScrollView(this).apply { addView(messages) }, LinearLayout.LayoutParams(-1, 0, 1f))

        bubble(messages, contact, "Ahoj! Vítej v KJ Messengeru 👋", false)
        bubble(messages, "Ty", "Ahoj, testuju nového messengera.", true)
        bubble(messages, contact, "Funguje to! Tohle je testovací chat.", false)

        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(6, 5, 6, 5)
            setBackgroundColor(Color.rgb(225, 243, 214))
        }
        val input = EditText(this).apply { hint = "Napiš zprávu…"; setSingleLine(true) }
        val send = button("➤").apply { textSize = 22f; setTextColor(green) }
        inputRow.addView(input, LinearLayout.LayoutParams(0, 54, 1f))
        inputRow.addView(send, LinearLayout.LayoutParams(56, 54))
        box.addView(inputRow)
        back.setOnClickListener { showMessenger(prefs.getString("name","Já") ?: "Já", prefs.getString("uin","") ?: "") }
        send.setOnClickListener {
            val msg = input.text.toString().trim()
            if (msg.isNotEmpty()) {
                bubble(messages, "Ty", msg, true)
                input.text.clear()
                beep()
            }
        }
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
