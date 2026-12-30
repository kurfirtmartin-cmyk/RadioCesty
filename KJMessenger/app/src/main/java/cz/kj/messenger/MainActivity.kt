package cz.kj.messenger

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.max

class MainActivity : Activity() {
    private val green = Color.rgb(32, 132, 57)
    private val darkGreen = Color.rgb(12, 88, 34)
    private val pale = Color.rgb(226, 246, 229)
    private val border = Color.rgb(112, 145, 118)
    private val prefs by lazy { getSharedPreferences("icq", Context.MODE_PRIVATE) }
    private var currentContact = "Irina"
    private var chatBox: LinearLayout? = null
    private var input: EditText? = null
    private val contacts = linkedMapOf(
        "Irina" to "Ahoj! To je moje první zpráva přes ICQ Messenger.",
        "Marie" to "Jsi online?",
        "Tom" to "Čau, večer můžeme pokecat.",
        "Karel" to "Nazdar!"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showLogin()
    }

    private fun bg(color: Int, radius: Float = 0f, stroke: Int? = null) =
        GradientDrawable().apply {
            setColor(color)
            if (radius > 0) cornerRadius = radius
            stroke?.let { setStroke(1, it) }
        }

    private fun tv(text: String, size: Float, color: Int = Color.BLACK, bold: Boolean = false) =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(8, 4, 8, 4)
        }

    private fun editField(hintText: String, numeric: Boolean = false) = EditText(this).apply {
        hint = hintText
        inputType = if (numeric) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT
        setSingleLine(true)
        setTextColor(Color.BLACK)
        setHintTextColor(Color.GRAY)
        setTextSize(16f)
        alpha = 1f
        setBackgroundColor(Color.WHITE)
        isFocusable = true
        isFocusableInTouchMode = true
        isClickable = true
        isEnabled = true
    }

    private fun button(text: String) = Button(this).apply {
        this.text = text
        textSize = 12f
        isAllCaps = false
        minHeight = 34
        minimumHeight = 34
        setPadding(8, 0, 8, 0)
        background = bg(Color.rgb(241, 249, 242), 4f, border)
    }

    private fun showLogin() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 20, 24, 20)
            background = bg(Color.rgb(214, 239, 218))
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 18, 20, 20)
            background = bg(Color.WHITE, 8f, border)
        }
        card.addView(ImageView(this).apply {
            setImageResource(R.drawable.icq_flower)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
        }, LinearLayout.LayoutParams(-1, 105))
        card.addView(tv("ICQ Messenger", 27f, darkGreen, true), LinearLayout.LayoutParams(-1, -2).apply { gravity = Gravity.CENTER })
        card.addView(tv("Internet Communicator • retro klient", 12f, Color.DKGRAY), LinearLayout.LayoutParams(-1, -2).apply { gravity = Gravity.CENTER })
        val uin = EditText(this).apply {
            hint = "UIN"
            inputType = InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            setTextColor(Color.BLACK)
            setHintTextColor(Color.GRAY)
            setTextSize(16f)
            alpha = 1f
            setBackgroundColor(Color.WHITE)
            setTextSize(16f)
            alpha = 1f
            setBackgroundColor(Color.WHITE)
        }
        val pass = editField("Heslo").apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        card.addView(uin, LinearLayout.LayoutParams(-1, 48).apply { topMargin = 18 })
        card.addView(pass, LinearLayout.LayoutParams(-1, 48).apply { topMargin = 6 })
        val login = button("PŘIHLÁSIT SE").apply {
            setTextColor(Color.WHITE)
            background = bg(green, 4f)
        }
        card.addView(login, LinearLayout.LayoutParams(-1, 44).apply { topMargin = 12 })
        val register = button("VYTVOŘIT NOVÝ ÚČET")
        card.addView(register, LinearLayout.LayoutParams(-1, 40).apply { topMargin = 5 })
        card.addView(tv("Test účet: 10000001 / 1234", 11f, Color.GRAY).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = 12 })
        root.addView(card, LinearLayout.LayoutParams(max(360, resources.displayMetrics.widthPixels - 40).coerceAtMost(560), -2))
        setContentView(root)
        uin.isFocusableInTouchMode = true
        pass.isFocusableInTouchMode = true
        uin.setOnClickListener { uin.requestFocus(); (getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(uin, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT) }
        pass.setOnClickListener { pass.requestFocus(); (getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(pass, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT) }

        login.setOnClickListener {
            val u = uin.text.toString().trim()
            val p = pass.text.toString()
            if ((u == "10000001" && p == "1234") ||
                (u == prefs.getString("uin", "") && p == prefs.getString("pass", ""))) {
                prefs.edit().putBoolean("logged", true).apply()
                play(R.raw.icq_online)
                showMessenger()
            } else Toast.makeText(this, "Nesprávný UIN nebo heslo", Toast.LENGTH_SHORT).show()
        }
        register.setOnClickListener { showRegistration() }
    }

    private fun showRegistration() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 22, 24, 22)
            background = bg(Color.WHITE)
        }
        box.addView(tv("✤  NOVÝ ICQ ÚČET", 23f, darkGreen, true))
        val name = EditText(this).apply { hint = "Přezdívka"; setSingleLine(true)
            setTextColor(Color.BLACK)
            setHintTextColor(Color.GRAY)
        }
        val pass = EditText(this).apply {
            hint = "Heslo"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
            setTextColor(Color.BLACK)
            setHintTextColor(Color.GRAY)
        }
        val pass2 = EditText(this).apply {
            hint = "Heslo znovu"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
            setTextColor(Color.BLACK)
            setHintTextColor(Color.GRAY)
        }
        box.addView(name, LinearLayout.LayoutParams(-1, 52).apply { topMargin = 16 })
        box.addView(pass, LinearLayout.LayoutParams(-1, 52).apply { topMargin = 6 })
        box.addView(pass2, LinearLayout.LayoutParams(-1, 52).apply { topMargin = 6 })
        val uin = "" + (10000000 + Random().nextInt(89999999))
        box.addView(tv("Tvůj nový UIN: $uin", 16f, green, true), LinearLayout.LayoutParams(-1, -2).apply { topMargin = 16 })
        val create = button("VYTVOŘIT ÚČET").apply { background = bg(green, 4f); setTextColor(Color.WHITE) }
        box.addView(create, LinearLayout.LayoutParams(-1, 46).apply { topMargin = 12 })
        val back = button("Zpět")
        box.addView(back, LinearLayout.LayoutParams(-1, 40).apply { topMargin = 5 })
        val root = FrameLayout(this).apply {
            background = bg(Color.rgb(214, 239, 218))
            setPadding(20, 20, 20, 20)
        }
        root.addView(box, FrameLayout.LayoutParams(-1, -2).apply {
            gravity = Gravity.CENTER
            leftMargin = 20
            rightMargin = 20
        })
        setContentView(root)
        create.setOnClickListener {
            if (name.text.isNullOrBlank() || pass.text.isNullOrBlank() || pass.text.toString() != pass2.text.toString()) {
                Toast.makeText(this, "Vyplň údaje a zkontroluj hesla", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            prefs.edit().putString("uin", uin).putString("pass", pass.text.toString())
                .putString("name", name.text.toString()).apply()
            Toast.makeText(this, "Účet vytvořen. UIN: $uin", Toast.LENGTH_LONG).show()
            showLogin()
        }
        back.setOnClickListener { showLogin() }
    }

    private fun showMessenger() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(pale)
        }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg(Color.rgb(235, 248, 237))
            setPadding(7, 7, 7, 7)
        }
        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg(Color.WHITE)
            setPadding(8, 7, 8, 7)
        }
        val totalW = resources.displayMetrics.widthPixels
        val compact = totalW < (700 * resources.displayMetrics.density)
        if (!compact) {
            val leftW = if (totalW >= 900) 300 else 265
            root.addView(left, LinearLayout.LayoutParams(leftW, -1))
            root.addView(right, LinearLayout.LayoutParams(0, -1, 1f))
        }

        val title = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = bg(green, 3f)
            setPadding(6, 3, 6, 3)
        }
        title.addView(ImageView(this).apply {
            setImageResource(R.drawable.icq_flower)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
        }, LinearLayout.LayoutParams(38, 38))
        title.addView(tv("ICQ Messenger", 16f, Color.WHITE, true), LinearLayout.LayoutParams(0, 42, 1f))
        title.addView(tv("−  □  ×", 15f, Color.WHITE), LinearLayout.LayoutParams(-2, 42))
        left.addView(title)

        val tabs = LinearLayout(this).apply {
            background = bg(Color.rgb(220, 240, 223), 2f)
            setPadding(2, 2, 2, 2)
        }
        tabs.addView(button("Main").apply {
            background = bg(Color.WHITE, 2f)
            setTextColor(darkGreen)
        }, LinearLayout.LayoutParams(0, 34, 1f))
        tabs.addView(button("Contacts").apply { background = bg(Color.rgb(220, 240, 223), 2f) },
            LinearLayout.LayoutParams(0, 34, 1f))
        tabs.addView(button("⚙").apply { background = bg(Color.rgb(220, 240, 223), 2f) },
            LinearLayout.LayoutParams(46, 34))
        left.addView(tabs, LinearLayout.LayoutParams(-1, 38).apply { topMargin = 5 })

        val profile = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = bg(Color.WHITE, 3f, border)
            setPadding(6, 4, 6, 4)
        }
        profile.addView(tv("🙂", 28f), LinearLayout.LayoutParams(40, 45))
        val ptxt = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        ptxt.addView(tv(prefs.getString("name", "Karel") ?: "Karel", 14f, darkGreen, true))
        ptxt.addView(tv("● Online", 11f, green))
        profile.addView(ptxt, LinearLayout.LayoutParams(0, 45, 1f))
        profile.addView(tv("✎", 18f, darkGreen))
        left.addView(profile, LinearLayout.LayoutParams(-1, 53).apply { topMargin = 6 })

        val quick = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            background = bg(Color.rgb(219, 239, 222), 2f)
        }
        listOf("👤", "💗", "🔔", "📁").forEach { q ->
            quick.addView(tv(q, 20f, darkGreen), LinearLayout.LayoutParams(0, 39, 1f))
        }
        left.addView(quick, LinearLayout.LayoutParams(-1, 41).apply { topMargin = 5 })

        val search = EditText(this).apply {
            hint = "Hledat kontakt"
            textSize = 12f
            setSingleLine(true)
            setPadding(8, 0, 8, 0)
            setTextColor(Color.BLACK)
            setHintTextColor(Color.GRAY)
            background = bg(Color.WHITE, 2f, border)
        }
        left.addView(search, LinearLayout.LayoutParams(-1, 38).apply { topMargin = 6 })
        left.addView(tv("▾  General", 12f, darkGreen, true), LinearLayout.LayoutParams(-1, 30).apply { topMargin = 5 })

        val contactList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contacts.keys.forEach { addContactRow(contactList, it) }
        left.addView(ScrollView(this).apply { addView(contactList) }, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottom = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            background = bg(Color.rgb(219, 239, 222), 2f)
        }
        listOf("☎", "✉", "⌨", "♟").forEach { bottom.addView(tv(it, 21f, darkGreen), LinearLayout.LayoutParams(0, 40, 1f)) }
        left.addView(bottom, LinearLayout.LayoutParams(-1, 42).apply { topMargin = 5 })

        val chatHead = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = bg(green, 3f)
            setPadding(7, 3, 7, 3)
        }
        chatHead.addView(tv("●", 17f, Color.WHITE), LinearLayout.LayoutParams(25, 38))
        val htxt = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        htxt.addView(tv(currentContact, 16f, Color.WHITE, true))
        htxt.addView(tv("Online", 10f, Color.WHITE))
        chatHead.addView(htxt, LinearLayout.LayoutParams(0, 38, 1f))
        chatHead.addView(tv("📨  📎  ☎  👥  ✉  ☺", 17f, Color.WHITE))
        right.addView(chatHead)

        val toolbar = LinearLayout(this).apply {
            background = bg(Color.rgb(228, 242, 230), 2f)
            gravity = Gravity.CENTER_VERTICAL
        }
        listOf("Soubor", "Profil", "Historie", "Nastavení").forEach { toolbar.addView(tv(it, 10f, darkGreen), LinearLayout.LayoutParams(0, 30, 1f)) }
        right.addView(toolbar, LinearLayout.LayoutParams(-1, 32).apply { topMargin = 4 })

        chatBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8, 10, 8, 10)
        }
        val chatScroll = ScrollView(this).apply {
            addView(chatBox)
            background = bg(Color.rgb(250, 253, 250))
        }
        right.addView(chatScroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = 4 })

        val compose = LinearLayout(this).apply {
            background = bg(Color.rgb(224, 240, 226), 2f)
            setPadding(5, 5, 5, 5)
        }
        input = EditText(this).apply {
            hint = "Napište zprávu…"
            textSize = 13f
            setSingleLine(false)
            maxLines = 3
            setTextColor(Color.BLACK)
            setHintTextColor(Color.GRAY)
            isFocusableInTouchMode = true
            background = bg(Color.WHITE, 3f, border)
        }
        compose.addView(input, LinearLayout.LayoutParams(0, 48, 1f))
        val send = button("Odeslat").apply {
            background = bg(green, 3f)
            setTextColor(Color.WHITE)
        }
        compose.addView(send, LinearLayout.LayoutParams(88, 48).apply { leftMargin = 5 })
        right.addView(compose, LinearLayout.LayoutParams(-1, 58).apply { topMargin = 5 })

        setContentView(root)
        input?.isFocusableInTouchMode = true
        input?.setOnClickListener { input?.requestFocus(); (getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT) }
        renderChat()
        send.setOnClickListener { sendMessage() }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { filterContacts(contactList, s.toString()) }
            override fun afterTextChanged(e: android.text.Editable?) {}
        })
    }

    private fun addContactRow(parent: LinearLayout, name: String) {
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = bg(Color.WHITE, 2f, border)
            setPadding(5, 3, 5, 3)
        }
        row.addView(tv("●", 13f, if (name == "Tom") Color.GRAY else green), LinearLayout.LayoutParams(22, 39))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(tv(name, 13f, Color.DKGRAY, true))
        col.addView(tv(if (name == "Tom") "Offline" else "Online", 10f, if (name == "Tom") Color.GRAY else green))
        row.addView(col, LinearLayout.LayoutParams(0, 39, 1f))
        row.addView(tv("›", 18f, Color.GRAY))
        row.setOnClickListener {
            currentContact = name
            if (resources.displayMetrics.widthPixels < (700 * resources.displayMetrics.density)) showChatCompact() else showMessenger()
        }
        parent.addView(row, LinearLayout.LayoutParams(-1, 45).apply { topMargin = 3 })
    }

    private fun showChatCompact() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg(pale)
            setPadding(8, 8, 8, 8)
        }
        val head = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = bg(green, 3f)
            setPadding(6, 3, 6, 3)
        }
        val back = button("‹ Zpět").apply {
            background = bg(Color.rgb(241, 249, 242), 3f, border)
            setTextColor(darkGreen)
        }
        head.addView(back, LinearLayout.LayoutParams(78, 40))
        head.addView(tv("●  $currentContact", 16f, Color.WHITE, true),
            LinearLayout.LayoutParams(0, 40, 1f))
        head.addView(tv("Online", 10f, Color.WHITE))
        root.addView(head)

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8, 10, 8, 10)
        }
        val scroll = ScrollView(this).apply {
            background = bg(Color.rgb(250, 253, 250))
            addView(box)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = 5 })

        val compose = LinearLayout(this).apply {
            background = bg(Color.rgb(224, 240, 226), 2f)
            setPadding(5, 5, 5, 5)
        }
        val msg = EditText(this).apply {
            hint = "Napište zprávu…"
            textSize = 13f
            setSingleLine(false)
            maxLines = 3
            setTextColor(Color.BLACK)
            setHintTextColor(Color.GRAY)
            isFocusableInTouchMode = true
            background = bg(Color.WHITE, 3f, border)
        }
        compose.addView(msg, LinearLayout.LayoutParams(0, 52, 1f))
        val send = button("Odeslat").apply {
            background = bg(green, 3f)
            setTextColor(Color.WHITE)
        }
        compose.addView(send, LinearLayout.LayoutParams(88, 52).apply { leftMargin = 5 })
        root.addView(compose, LinearLayout.LayoutParams(-1, 62).apply { topMargin = 5 })
        setContentView(root)

        back.setOnClickListener { showMessenger() }
        msg.setOnClickListener {
            msg.requestFocus()
            (getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                .showSoftInput(msg, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        }
        addBubbleTo(box, currentContact, contacts[currentContact] ?: "Ahoj!", false, "14:20")
        addBubbleTo(box, "Já", "Ahoj, vidím tě online. 👍", true, "14:21")
        addBubbleTo(box, currentContact, "Super, funguje to jako staré ICQ!", false, "14:22")
        send.setOnClickListener {
            val t = msg.text.toString().trim()
            if (t.isEmpty()) return@setOnClickListener
            addBubbleTo(box, "Já", t, true, SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()))
            msg.setText("")
            play(R.raw.icq_msgsent)
        }
    }

    private fun addBubbleTo(box: LinearLayout, who: String, message: String, mine: Boolean, time: String) {
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (mine) Gravity.END else Gravity.START
            setPadding(5, 3, 5, 3)
        }
        outer.addView(tv("$who  $time", 10f, Color.GRAY))
        val b = tv(message, 13f, if (mine) Color.WHITE else Color.DKGRAY).apply {
            background = bg(if (mine) green else Color.rgb(232, 241, 234), 5f, if (mine) null else border)
            setPadding(10, 7, 10, 7)
        }
        outer.addView(b, LinearLayout.LayoutParams(-2, -2))
        box.addView(outer)
    }

    private fun filterContacts(parent: LinearLayout, q: String) {
        parent.removeAllViews()
        contacts.keys.filter { it.contains(q, true) }.forEach { addContactRow(parent, it) }
    }

    private fun renderChat() {
        val box = chatBox ?: return
        box.removeAllViews()
        addBubble(currentContact, contacts[currentContact] ?: "Ahoj!", false, "14:20")
        addBubble("Já", "Ahoj, vidím tě online. 👍", true, "14:21")
        addBubble(currentContact, "Super, funguje to jako staré ICQ!", false, "14:22")
    }

    private fun addBubble(who: String, message: String, mine: Boolean, time: String) {
        val box = chatBox ?: return
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (mine) Gravity.END else Gravity.START
            setPadding(5, 3, 5, 3)
        }
        outer.addView(tv("$who  $time", 10f, Color.GRAY))
        val b = tv(message, 13f, if (mine) Color.WHITE else Color.DKGRAY).apply {
            background = bg(if (mine) green else Color.rgb(232, 241, 234), 5f, if (mine) null else border)
            setPadding(10, 7, 10, 7)
        }
        outer.addView(b, LinearLayout.LayoutParams(-2, -2))
        box.addView(outer)
    }

    private fun sendMessage() {
        val text = input?.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return
        addBubble("Já", text, true, SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()))
        input?.setText("")
        play(R.raw.icq_msgsent)
        window.decorView.postDelayed({
            addBubble(currentContact, "Doručeno ✓", false, SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()))
            play(R.raw.icq_message)
        }, 700)
    }

    private fun play(resId: Int) {
        try {
            val mp = MediaPlayer.create(this, resId) ?: return
            mp.setOnCompletionListener { it.release() }
            mp.start()
        } catch (_: Exception) {}
    }
}

// ICQ Messenger build trigger: rebuild for normal-phone compatibility.
