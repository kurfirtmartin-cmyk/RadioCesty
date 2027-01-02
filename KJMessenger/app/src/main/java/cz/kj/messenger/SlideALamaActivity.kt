package cz.kj.messenger

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.*
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.*
import android.widget.*
import kotlin.math.min
import kotlin.random.Random

class SlideALamaActivity : Activity() {
    private lateinit var backend: SupabaseClient
    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var boardView: LamaBoardView
    private lateinit var scoreView: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var opponentId = ""
    private var opponentName = ""
    private var gameId = ""
    private var online = false
    private var host = false
    private var waiting = false
    private var polling = false
    private var finished = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        prefs = getSharedPreferences("kj_messenger", Context.MODE_PRIVATE)
        backend = SupabaseClient(this)
        showMenu()
    }

    private fun showMenu() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 12, 12, 12)
            setBackgroundColor(Color.rgb(245, 222, 164))
        }
        root.addView(label("SLIDE-A-LAMA", 30f, Color.rgb(175, 45, 25), true))
        root.addView(label("ICQ Games • 1 vs 1", 16f, Color.rgb(65, 75, 110), false))
        val onlineBtn = button("🎮  HRÁT ONLINE")
        val localBtn = button("🦙  HRÁT PROTI HRÁČI NA TELEFONU")
        val rulesBtn = button("❓  PRAVIDLA")
        root.addView(onlineBtn, LinearLayout.LayoutParams(-1, 58).apply { topMargin=18; bottomMargin=10 })
        root.addView(localBtn, LinearLayout.LayoutParams(-1, 58).apply { bottomMargin=10 })
        root.addView(rulesBtn, LinearLayout.LayoutParams(-1, 52))
        val status = label("Online hra hledá náhodného hráče ICQ, který je právě online.", 14f, Color.DKGRAY, false)
        status.gravity = Gravity.CENTER
        status.setPadding(10, 25, 10, 10)
        root.addView(status, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        onlineBtn.setOnClickListener { findOpponent(status) }
        localBtn.setOnClickListener {
            online=false; host=true; waiting=false
            opponentName="Druhý hráč"
            gameId="local-" + System.currentTimeMillis()
            startGame()
        }
        rulesBtn.setOnClickListener {
            AlertDialog.Builder(this).setTitle("Pravidla")
                .setMessage("Hrací pole je 5×5. Kámen přidáš shora, zleva nebo zprava. Spoj 3 nebo více stejných symbolů vodorovně nebo svisle. Za body získáváš lamy. Každých 60 bodů rozdílu převede jednu z 10 lam na stranu vedoucího hráče. Kdo získá všech 10, vyhrává. Tah má 10 sekund.")
                .setPositiveButton("OK", null).show()
        }
    }

    private fun findOpponent(status: TextView) {
        if (prefs.getString("supabase_user_id","").orEmpty().isBlank()) {
            status.text="Nejdřív se přihlas do ICQ Messengeru."
            return
        }
        status.text="Hledám soupeře online…"
        backend.findOnlineOpponent { ok, id, name, _ ->
            if (!ok || id.isBlank()) {
                status.text="Žádný soupeř není právě dostupný."
                return@findOnlineOpponent
            }
            opponentId=id
            opponentName=name.ifBlank { "ICQ hráč" }
            gameId="lama-" + System.currentTimeMillis() + "-" + Random.nextInt(1000,9999)
            host=true
            online=true
            val invite="ICQ_GAME|SLAMA|INVITE|" + gameId + "|" + prefs.getString("uin","") + "|" + prefs.getString("name","ICQ User")
            backend.sendMessage(opponentId,invite) { sent,_ ->
                if (!sent) { status.text="Pozvánku se nepodařilo odeslat."; return@sendMessage }
                waiting=true
                status.text="Pozvánka odeslána hráči " + opponentName + ". Čekám…"
                waitForAccept(status)
            }
        }
    }

    private fun waitForAccept(status: TextView) {
        handler.post(object: Runnable {
            override fun run() {
                if (!waiting) return
                backend.loadMessages(opponentId) { ok,arr,_ ->
                    if (ok) for (i in 0 until arr.length()) {
                        val b=arr.getJSONObject(i).optString("body")
                        if (b.startsWith("ICQ_GAME|SLAMA|ACCEPT|" + gameId + "|")) {
                            waiting=false
                            startGame()
                            return@loadMessages
                        }
                    }
                    if (waiting) handler.postDelayed(this,1200)
                }
            }
        })
    }

    private fun startGame() {
        finished=false
        val root=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(20,120,190))
        }
        val head=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
            setPadding(8,4,8,4)
            setBackgroundColor(Color.rgb(30,75,145))
        }
        head.addView(label(prefs.getString("name","Kkajus").orEmpty(),16f,Color.WHITE,true),LinearLayout.LayoutParams(0,48,1f))
        scoreView=label("0 : 0",18f,Color.YELLOW,true)
        scoreView.gravity=Gravity.CENTER
        head.addView(scoreView,LinearLayout.LayoutParams(100,48))
        val opp=label(opponentName.ifBlank{"Druhý hráč"},16f,Color.WHITE,true)
        opp.gravity=Gravity.RIGHT
        head.addView(opp,LinearLayout.LayoutParams(0,48,1f))
        root.addView(head)
        boardView=LamaBoardView(this)
        root.addView(boardView,LinearLayout.LayoutParams(-1,0,1f))
        val bottom=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER;padding(6)}
        val menu=button("← MENU")
        val turn=label("Tvůj tah: 10 s",15f,Color.WHITE,true)
        turn.gravity=Gravity.CENTER
        bottom.addView(menu,LinearLayout.LayoutParams(120,52))
        bottom.addView(turn,LinearLayout.LayoutParams(0,52,1f))
        root.addView(bottom)
        setContentView(root)
        menu.setOnClickListener{stopPolling();showMenu()}
        boardView.onState={s->
            scoreView.text=s.myScore.toString()+" : "+s.otherScore.toString()
            turn.text=if(s.gameOver)"KONEC HRY" else if(s.myTurn)"Tvůj tah: "+s.seconds+" s" else "Tah soupeře…"
        }
        boardView.onMove={s->
            if(online && opponentId.isNotBlank()) backend.sendMessage(opponentId,"ICQ_GAME|SLAMA|STATE|"+gameId+"|"+s.encode()){_,_->}
        }
        boardView.onFinish={winner->
            finished=true; stopPolling()
            val msg=if(winner==1)"VYHRÁL JSI! 🦙" else if(winner==2)opponentName+" vyhrává." else "REMÍZA"
            AlertDialog.Builder(this).setTitle("Slide-a-Lama").setMessage(msg).setPositiveButton("OK"){_,_->showMenu()}.show()
        }
        if(online){
            startPolling()
            if(host) boardView.startHost() else boardView.waitingForHost()
        } else boardView.startLocal()
    }

    private fun startPolling() {
        polling=true
        handler.post(object:Runnable{
            override fun run(){
                if(!polling || finished) return
                backend.loadMessages(opponentId){ok,arr,_->
                    if(ok) for(i in arr.length()-1 downTo 0){
                        val b=arr.getJSONObject(i).optString("body")
                        val prefix="ICQ_GAME|SLAMA|STATE|"+gameId+"|"
                        if(b.startsWith(prefix)){boardView.applyRemote(b.substring(prefix.length));break}
                    }
                }
                if(polling)handler.postDelayed(this,800)
            }
        })
    }

    private fun stopPolling(){polling=false;handler.removeCallbacksAndMessages(null)}
    override fun onDestroy(){stopPolling();backend.close();super.onDestroy()}

    private fun label(t:String,size:Float,color:Int,bold:Boolean)=TextView(this).apply{ text=t;textSize=size;setTextColor(color);if(bold)typeface=Typeface.DEFAULT_BOLD }
    private fun button(t:String)=label(t,16f,Color.rgb(65,55,25),true).apply{
        gravity=Gravity.CENTER;isClickable=true;isFocusable=true
        setBackgroundColor(Color.rgb(248,224,153))
    }

    private inner class LamaBoardView(context:Context):View(context){
        data class State(val myScore:Int,val otherScore:Int,val myLamas:Int,val otherLamas:Int,val current:Int,val next:Int,val myTurn:Boolean,val seconds:Int,val gameOver:Boolean,val board:Array<IntArray>){
            fun encode():String{
                return myScore.toString()+"#"+otherScore+"#"+myLamas+"#"+otherLamas+"#"+current+"#"+next+"#"+(if(myTurn)1 else 0)+"#"+seconds+"#"+board.joinToString("/") { it.joinToString(",") }
            }
        }
        private val a=Array(5){IntArray(5){Random.nextInt(6)}}
        private var current=Random.nextInt(6)
        private var next=Random.nextInt(6)
        private var myScore=0
        private var otherScore=0
        private var myLamas=5
        private var otherLamas=5
        private var myTurn=false
        private var seconds=10
        private var started=false
        private val timer=Handler(Looper.getMainLooper())
        var onState:((State)->Unit)?=null
        var onMove:((State)->Unit)?=null
        var onFinish:((Int)->Unit)?=null

        fun startHost(){reset();myTurn=true;started=true;publish();timerStart()}
        fun startLocal(){reset();myTurn=true;started=true;publish();timerStart()}
        fun waitingForHost(){started=false;myTurn=false;invalidate()}
        private fun reset(){for(r in 0..4)for(c in 0..4)a[r][c]=Random.nextInt(6);current=Random.nextInt(6);next=Random.nextInt(6);myScore=0;otherScore=0;myLamas=5;otherLamas=5;seconds=10}
        private fun state()=State(myScore,otherScore,myLamas,otherLamas,current,next,myTurn,seconds,finished,a.map{it.clone()}.toTypedArray())
        private fun publish(){onState?.invoke(state());if(online)onMove?.invoke(state());invalidate()}

        private fun timerStart(){
            timer.removeCallbacksAndMessages(null)
            timer.post(object:Runnable{
                override fun run(){
                    if(!started||!myTurn||finished)return
                    seconds--;onState?.invoke(state())
                    if(seconds<=0){doMove(0,Random.nextInt(5));return}
                    timer.postDelayed(this,1000)
                }
            })
        }

        private fun matches():Int{
            val rm=HashSet<String>()
            for(r in 0..4){
                var c=0
                while(c<5){
                    val v=a[r][c];var e=c+1
                    while(e<5&&a[r][e]==v)e++
                    if(e-c>=3)for(x in c until e)rm.add(r.toString()+","+x)
                    c=e
                }
            }
            for(c in 0..4){
                var r=0
                while(r<5){
                    val v=a[r][c];var e=r+1
                    while(e<5&&a[e][c]==v)e++
                    if(e-r>=3)for(y in r until e)rm.add(y.toString()+","+c)
                    r=e
                }
            }
            if(rm.isEmpty())return 0
            var points=0
            for(k in rm){
                val q=k.split(",");val r=q[0].toInt();val c=q[1].toInt()
                points+=when(a[r][c]){0->40;1->30;2->20;3->10;4->20;else->50};a[r][c]=-1
            }
            gravity()
            return points
        }
        private fun gravity(){
            for(c in 0..4){
                var w=4
                for(r in 4 downTo 0)if(a[r][c]>=0){val v=a[r][c];a[r][c]=-1;a[w][c]=v;w--}
                while(w>=0){a[w][c]=-1;w--}
            }
        }
        private fun move(dir:Int,index:Int){
            if(dir==0){for(r in 4 downTo 1)a[r][index]=a[r-1][index];a[0][index]=current}
            else if(dir==1){for(c in 4 downTo 1)a[index][c]=a[index][c-1];a[index][0]=current}
            else{for(c in 0..3)a[index][c]=a[index][c+1];a[index][4]=current}
            val p=matches();myScore+=p
            val gained=(myScore-otherScore)/60
            if(gained>0){myLamas=(5+gained).coerceAtMost(10);otherLamas=(10-myLamas).coerceAtLeast(0)}
            if(myLamas>=10||otherLamas<=0){finished=true;publish();onFinish?.invoke(1);return}
            current=next;next=Random.nextInt(6);myTurn=false;seconds=10;publish()
            if(!online)handler.postDelayed({botTurn()},450)
        }
        fun doMove(dir:Int,index:Int){if(started&&myTurn&&!finished){timer.removeCallbacksAndMessages(null);move(dir,index)}}
        private fun botTurn(){
            if(finished)return
            myTurn=true
            val sm=myScore;myScore=otherScore;otherScore=sm
            val sl=myLamas;myLamas=otherLamas;otherLamas=sl
            move(Random.nextInt(3),Random.nextInt(5))
            val sm2=myScore;myScore=otherScore;otherScore=sm2
            val sl2=myLamas;myLamas=otherLamas;otherLamas=sl2
            if(!finished){myTurn=true;seconds=10;onState?.invoke(state());timerStart()}
        }
        fun applyRemote(s:String){
            try{
                val p=s.split("#");if(p.size<9)return
                myScore=p[1].toInt();otherScore=p[0].toInt();myLamas=p[3].toInt();otherLamas=p[2].toInt();current=p[5].toInt();next=p[4].toInt();myTurn=p[6]=="0";seconds=p[7].toInt()
                val rows=p[8].split("/")
                for(r in 0..4){val cells=rows[r].split(",");for(c in 0..4)a[r][c]=cells[c].toInt()}
                started=true;if(myTurn)timerStart()else timer.removeCallbacksAndMessages(null);onState?.invoke(state());invalidate()
            }catch(_:Exception){}
        }
        override fun onTouchEvent(e:MotionEvent):Boolean{
            if(e.action!=MotionEvent.ACTION_UP||!started||!myTurn||finished)return true
            val size=min(width-24,height-170);val cell=size/5f;val left=(width-size)/2f;val top=70f
            if(e.x<left||e.x>left+size||e.y<top||e.y>top+size)return true
            val c=((e.x-left)/cell).toInt().coerceIn(0,4);val r=((e.y-top)/cell).toInt().coerceIn(0,4)
            if(e.y<top+cell*.9f)doMove(0,c) else if(e.x<left+cell*.9f)doMove(1,r) else if(e.x>left+size-cell*.9f)doMove(2,r) else doMove(0,c)
            return true
        }
        override fun onDraw(c:Canvas){
            c.drawColor(Color.rgb(18,123,194))
            val size=min(width-24,height-170);val cell=size/5f;val left=(width-size)/2f;val top=70f
            val fp=Paint(1);fp.color=Color.rgb(235,193,72);c.drawRoundRect(RectF(left-10,top-10,left+size+10,top+size+10),12f,12f,fp)
            for(r in 0..4)for(col in 0..4){
                val x=left+col*cell;val y=top+r*cell;fp.color=Color.rgb(250,244,215);c.drawRect(x+1,y+1,x+cell-1,y+cell-1,fp);drawTile(c,x+cell/2,y+cell/2,cell*.34f,a[r][col])
            }
            val tx=Paint(1);tx.color=Color.WHITE;tx.textSize=18f;tx.textAlign=Paint.Align.CENTER;tx.typeface=Typeface.DEFAULT_BOLD
            c.drawText(if(started)"SLIDE-A-LAMA" else "ČEKÁM NA SOUPEŘE…",width/2f,32f,tx)
            if(started&&myTurn){tx.textSize=13f;tx.typeface=Typeface.DEFAULT;c.drawText("Klepni shora / zleva / zprava",width/2f,top+size+30,tx)}
            drawLamas(c,top+size+55)
        }
        private fun drawLamas(c:Canvas,y:Float){
            val p=Paint(1);val sp=width/11f
            for(i in 0..9){val x=sp*(i+1);p.color=if(i<myLamas)Color.rgb(235,65,110)else Color.rgb(55,105,220);c.drawOval(RectF(x-13,y-10,x+13,y+15),p);p.color=Color.rgb(244,205,150);c.drawOval(RectF(x-18,y-28,x+18,y+4),p);p.color=Color.BLACK;c.drawCircle(x-7,y-13,2f,p);c.drawCircle(x+7,y-13,2f,p)}
        }
        private fun drawTile(c:Canvas,x:Float,y:Float,r:Float,v:Int){
            if(v<0)return
            val p=Paint(1)
            when(v){
                0->{p.color=Color.rgb(82,102,210);c.drawOval(RectF(x-r,y-r*.7f,x+r,y+r*.7f),p)}
                1->{p.color=Color.rgb(139,195,55);val q=Path();q.moveTo(x,y-r);q.quadTo(x+r,y,x+r*.2f,y+r);q.quadTo(x-r,y+r*.7f,x-r*.4f,y-r*.2f);q.close();c.drawPath(q,p)}
                2->{p.color=Color.rgb(250,185,35);c.drawOval(RectF(x-r*.55f,y-r,x+r*.55f,y+r),p)}
                3->{p.color=Color.rgb(235,170,45);c.drawCircle(x,y,r*.75f,p);p.color=Color.rgb(190,130,25);c.drawRect(x-r*.7f,y,x+r*.7f,y+r*.65f,p)}
                4->{p.color=Color.rgb(210,45,55);c.drawCircle(x-r*.35f,y,r*.42f,p);c.drawCircle(x+r*.35f,y,r*.42f,p)}
                else->{p.color=Color.rgb(45,95,155);c.drawRoundRect(RectF(x-r,y-r*.55f,x+r,y+r*.55f),5f,5f,p);p.color=Color.WHITE;p.textSize=r*.55f;p.textAlign=Paint.Align.CENTER;p.typeface=Typeface.DEFAULT_BOLD;c.drawText("BAR",x,y+r*.18f,p)}
            }
        }
    }

    private fun LinearLayout.padding(v:Int){setPadding(v,v,v,v)}
}
