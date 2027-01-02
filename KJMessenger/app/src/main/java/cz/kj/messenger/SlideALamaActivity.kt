package cz.kj.messenger

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.*
import org.json.JSONArray
import kotlin.random.Random

// Isolated game layer; ICQ Build 164 remains the application base.\nclass SlideALamaActivity : Activity() {
    private lateinit var backend: SupabaseClient
    private lateinit var boardView: LinearLayout
    private lateinit var info: TextView
    private var opponentId = ""
    private var opponentName = "ICQ hráč"
    private var gameId = ""
    private var online = false
    private var myTurn = true
    private var myScore = 0
    private var otherScore = 0
    private var myLamas = 10
    private var otherLamas = 10
    private var board = Array(5) { IntArray(5) { Random.nextInt(6) } }
    private var lastSeen = ""
    private val handler = Handler(Looper.getMainLooper())
    private var polling = false
    private val colors = intArrayOf(
        Color.rgb(70,170,80), Color.rgb(245,205,50), Color.rgb(70,130,210),
        Color.rgb(220,75,75), Color.rgb(155,90,190), Color.rgb(235,135,45)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        backend = SupabaseClient(this)
        opponentId = intent.getStringExtra("opponent_id").orEmpty()
        opponentName = intent.getStringExtra("opponent_name").orEmpty().ifBlank { "ICQ hráč" }
        gameId = intent.getStringExtra("game_id").orEmpty()
        if (gameId.isBlank()) gameId = "lama-" + System.currentTimeMillis()
        online = opponentId.isNotBlank()
        buildUi()
        if (online) {
            myTurn = intent.getBooleanExtra("my_turn", true)
            sendState()
            startPolling()
        }
    }

    override fun onDestroy() {
        polling = false
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8,8,8,8)
            setBackgroundColor(Color.rgb(220,240,252))
        }
        setContentView(root)
        root.addView(TextView(this).apply {
            text = "SLIDE-A-LAMA"
            textSize = 23f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(8,12,8,12)
            setBackgroundColor(Color.rgb(35,115,185))
        }, LinearLayout.LayoutParams(-1,-2))
        info = TextView(this).apply {
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(20,70,110))
            setPadding(4,8,4,8)
        }
        root.addView(info)
        boardView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(5,5,5,5)
            setBackgroundColor(Color.WHITE)
        }
        root.addView(boardView, LinearLayout.LayoutParams(-1,0,1f))
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(row1)
        addButton(row1,"VLEVO") { move(0) }
        addButton(row1,"ZLEVA") { move(1) }
        addButton(row1,"ZPRAVA") { move(2) }
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(row2)
        addButton(row2,"NOVÁ HRA") { resetGame() }
        addButton(row2,"PRAVIDLA") { showRules() }
        addButton(row2,"KONEC") { finish() }
        render()
    }

    private fun addButton(parent: LinearLayout, label: String, action: () -> Unit) {
        val b = Button(this).apply { text = label; textSize = 12f; setOnClickListener { action() } }
        parent.addView(b, LinearLayout.LayoutParams(0,52,1f).apply { setMargins(2,2,2,2) })
    }

    private fun render() {
        boardView.removeAllViews()
        for (r in 0 until 5) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (c in 0 until 5) {
                val v = TextView(this).apply {
                    text = "●"
                    textSize = 28f
                    gravity = Gravity.CENTER
                    setTextColor(colors[board[r][c]])
                    setBackgroundColor(Color.WHITE)
                }
                row.addView(v, LinearLayout.LayoutParams(0,0,1f).apply { setMargins(3,3,3,3) })
            }
            boardView.addView(row, LinearLayout.LayoutParams(-1,0,1f))
        }
        val mode = if (online) "ONLINE • " + opponentName else "PROTI POČÍTAČI"
        val turn = if (myTurn) "Jsi na tahu" else "Čekám na soupeře"
        info.text = mode + " | " + turn + "\nTy: " + myScore + " bodů / " + myLamas +
            " lam     Soupeř: " + otherScore + " / " + otherLamas
    }

    private fun move(direction: Int) {
        if (online && !myTurn) {
            Toast.makeText(this,"Teď hraje soupeř.",Toast.LENGTH_SHORT).show()
            return
        }
        val lane = Random.nextInt(5)
        val tile = Random.nextInt(6)
        when(direction) {
            0 -> { for(r in 4 downTo 1) board[r][lane]=board[r-1][lane]; board[0][lane]=tile }
            1 -> { for(c in 4 downTo 1) board[lane][c]=board[lane][c-1]; board[lane][0]=tile }
            else -> { for(c in 0 until 4) board[lane][c]=board[lane][c+1]; board[lane][4]=tile }
        }
        val cleared = clearMatches()
        myScore += cleared * 10
        if(cleared > 0) myLamas = (myLamas - 1).coerceAtLeast(0)
        if(myLamas == 0) { render(); sendState(); showWinner(); return }
        myTurn = !online
        render()
        if(online) sendState() else botMove()
    }

    private fun botMove() {
        handler.postDelayed({
            val d=Random.nextInt(3); val lane=Random.nextInt(5); val tile=Random.nextInt(6)
            when(d) {
                0 -> { for(r in 4 downTo 1) board[r][lane]=board[r-1][lane]; board[0][lane]=tile }
                1 -> { for(c in 4 downTo 1) board[lane][c]=board[lane][c-1]; board[lane][0]=tile }
                else -> { for(c in 0 until 4) board[lane][c]=board[lane][c+1]; board[lane][4]=tile }
            }
            val cleared=clearMatches()
            otherScore += cleared*10
            if(cleared>0) otherLamas=(otherLamas-1).coerceAtLeast(0)
            myTurn=true
            render()
            if(otherLamas==0) showWinner()
        },600)
    }

    private fun clearMatches(): Int {
        val rm=Array(5){BooleanArray(5)}
        for(r in 0 until 5) for(c in 0 until 3)
            if(board[r][c]==board[r][c+1] && board[r][c]==board[r][c+2])
                for(k in c..c+2) rm[r][k]=true
        for(c in 0 until 5) for(r in 0 until 3)
            if(board[r][c]==board[r+1][c] && board[r][c]==board[r+2][c])
                for(k in r..r+2) rm[k][c]=true
        var n=0
        for(r in 0 until 5) for(c in 0 until 5) if(rm[r][c]) { board[r][c]=Random.nextInt(6); n++ }
        return n
    }

    private fun resetGame() {
        board=Array(5){IntArray(5){Random.nextInt(6)}}
        myScore=0; otherScore=0; myLamas=10; otherLamas=10; myTurn=true
        render()
        if(online) sendState()
    }

    private fun encodeBoard(): String = board.joinToString("/") { it.joinToString(",") }

    private fun decodeBoard(s:String) {
        val rows=s.split("/")
        if(rows.size!=5) return
        board=Array(5){r ->
            val cells=rows[r].split(",")
            IntArray(5){c -> cells.getOrNull(c)?.toIntOrNull()?.coerceIn(0,5) ?: 0}
        }
    }

    private fun sendState() {
        if(!online || opponentId.isBlank()) return
        val body="ICQ_GAME|SLAMA|STATE|" + gameId + "|" + (if(myTurn) "1" else "0") + "|" +
            myScore + "|" + otherScore + "|" + myLamas + "|" + otherLamas + "|" + encodeBoard()
        backend.sendMessage(opponentId,body){_,_->}
    }

    private fun startPolling() {
        polling=true
        val task=object:Runnable {
            override fun run() {
                if(!polling) return
                backend.loadMessages(opponentId){ok,msgs,_ -> if(ok) processMessages(msgs)}
                handler.postDelayed(this,1400)
            }
        }
        handler.post(task)
    }

    private fun processMessages(messages:JSONArray) {
        for(i in 0 until messages.length()) {
            val m=messages.optJSONObject(i) ?: continue
            val id=m.optString("id")
            if(id.isBlank() || id==lastSeen) continue
            lastSeen=id
            if(m.optString("sender_id")!=opponentId) continue
            val body=m.optString("body")
            val prefix="ICQ_GAME|SLAMA|STATE|" + gameId + "|"
            if(body.startsWith(prefix)) {
                val p=body.split("|",limit=10)
                if(p.size==10) {
                    myTurn=p[4]!="1"
                    otherScore=p[5].toIntOrNull() ?: otherScore
                    myScore=p[6].toIntOrNull() ?: myScore
                    otherLamas=p[7].toIntOrNull() ?: otherLamas
                    myLamas=p[8].toIntOrNull() ?: myLamas
                    decodeBoard(p[9])
                    runOnUiThread { render() }
                }
            }
        }
    }

    private fun showWinner() {
        val title=when {
            myLamas==0 && otherLamas>0 -> "Vyhrál jsi!"
            otherLamas==0 && myLamas>0 -> "Vyhrál soupeř."
            myScore>=otherScore -> "Vyhrál jsi na body!"
            else -> "Vyhrál soupeř na body."
        }
        AlertDialog.Builder(this).setTitle("Slide-a-Lama").setMessage(title).setPositiveButton("OK",null).show()
    }

    private fun showRules() {
        AlertDialog.Builder(this).setTitle("Slide-a-Lama")
            .setMessage("Pole má 5 × 5. V tahu vložíš barevný kámen zleva, zprava nebo shora. Tři stejné vedle sebe se odstraní a získáš body. Každé odstranění odebere jednu lamu. Kdo přijde o všechny lamy, prohrává.")
            .setPositiveButton("HRÁT",null).show()
    }
}
