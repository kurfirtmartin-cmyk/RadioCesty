package cz.kj.messenger

import android.app.Activity
import android.os.Bundle
import android.widget.*

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val uin=findViewById<EditText>(R.id.uin)
        val pass=findViewById<EditText>(R.id.password)
        val status=findViewById<TextView>(R.id.status)
        findViewById<Button>(R.id.login).setOnClickListener {
            status.text=if(uin.text.isNullOrBlank()||pass.text.isNullOrBlank()) "⚠️ Vyplň UIN a heslo" else "🟢 Přihlášení připraveno"
        }
    }
}
