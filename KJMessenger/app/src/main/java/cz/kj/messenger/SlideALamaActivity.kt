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
import okhttp3.*
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.math.min
import kotlin.random.Random

data class LamaStateV2(
    val scoreA:Int,val scoreB:Int,val lamasA:Int,val lamasB:Int,
    val current:Int,val next:Int,val turnA:Boolean,val seconds:Int,
    val board:Array<IntArray>
){
    fun encode():String =
        listOf(scoreA,scoreB,lamasA,lamasB,current,next,if(turnA)1 else 0,seconds)
            .joinToString("#")+"#"+board.joinToString("/") { it.joinToString(",") }
    companion object {
        fun decode(s:String):LamaStateV2? = try {
            val p=s.split("#"); if(p.size<9) return null
            val rows=p[8].split("/"); if(rows.size!=5) return null
            val b=Array(5){r->rows[r].split(",").map{it.toInt()}.toIntArray()}
            if(b.any{it.size!=5}) return null
            LamaStateV2(p[0].toInt(),p[1].toInt(),p[2].toInt(),p[3].toInt(),p[4].toInt(),p[5].toInt(),p[6]=="1",p[7].toInt(),b)
        } catch(_:Exception){ null }
    }
}

class SlideALamaActivity : Activity() {
    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var socket: LamaRealtimeSocket
    private lateinit var board: LamaBoard
    private lateinit var status: TextView
    private lateinit var score: TextView
    private val handler=Handler(Looper.getMainLooper())
    private var room=""
    private var uid=""
    private var myName=""
    private var opponentName=""
    private var online=false
    private var host=false
    private var searching=false
    private var finished=false

    override fun onCreate(b:Bundle?){
        super.onCreate(b)
        prefs=getSharedPreferences("kj_messenger",Context.MODE_PRIVATE)
        uid=prefs.getString("supabase_user_id","").orEmpty()
        myName=prefs.getString("name","ICQ User").orEmpty()
        socket=LamaRealtimeSocket(SupabaseClient.BASE_URL,SupabaseClient.PUBLISHABLE_KEY)
        showMenu()
    }

    private fun showMenu(){
        searching=false; finished=false; socket.close()
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(18,18,18,18);setBackgroundColor(Color.rgb(20,105,175))}
        root.addView(tv("SLIDE-A-LAMA",30f,Color.WHITE,true))
        root.addView(tv("ICQ GAMES  •  1 vs 1",15f,Color.rgb(255,230,110),true))
        val onlineBtn=btn("🎮  HRÁT ONLINE")
        val localBtn=btn("🦙  HRÁT PROTI POČÍTAČI")
        val rules=btn("❓  PRAVIDLA")
        root.addView(onlineBtn,lp(-1,58,18,10))
        root.addView(localBtn,lp(-1,58,0,10))
        root.addView(rules,lp(-1,52,0,0))
        status=tv("Online hra používá samostatný realtime kanál. Tvoje běžné ICQ zprávy se nemění.",14f,Color.WHITE,false)
        status.gravity=Gravity.CENTER
        status.setPadding(8,25,8,8)
        root.addView(status,LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root)
        onlineBtn.setOnClickListener{startMatchmaking()}
        localBtn.setOnClickListener{online=false;host=true;opponentName="Počítač";startGame()}
        rules.setOnClickListener{
            AlertDialog.Builder(this).setTitle("Slide-a-Lama")
                .setMessage("Hraje se na poli 5×5. Kámen se zasouvá shora, zleva nebo zprava. Spoj 3 nebo více stejných kamenů vodorovně nebo svisle. Každý tah má 10 sekund. V online hře tahy řídí host a druhý hráč je okamžitě dostává přes realtime server.")
                .setPositiveButton("OK",null).show()
        }
    }

    private fun startMatchmaking(){
        if(uid.isBlank()){status.text="Nejdřív se přihlas do ICQ.";return}
        searching=true; online=true
        status.text="🔎 Hledám druhého hráče…"
        socket.connectLobby(uid,
            onReady={socket.broadcast("seek",JSONObject().put("uid",uid).put("name",myName).put("nonce",Random.nextLong().toString()))},
            onEvent={event,data->
                if(!searching) return@connectLobby
                if(event=="match"){
                    val a=data.optString("a"); val b=data.optString("b")
                    if((a==uid||b==uid)&&room.isBlank()){
                        room=data.optString("room"); opponentName=if(a==uid)b else a
                        host=false; searching=false
                        socket.joinRoom(room,onReady={startGame()},onEvent={e,d->handleRoomEvent(e,d)},onError={e->status.text="Online server: $e"})
                    }
                    return@connectLobby
                }
                if(event!="seek") return@connectLobby
                val otherUid=data.optString("uid")
                if(otherUid.isBlank()||otherUid==uid) return@connectLobby
                if(uid<otherUid){
                    host=true
                    room="slama-"+stableRoom(uid,otherUid)
                    opponentName=data.optString("name").ifBlank{"ICQ hráč"}
                    socket.broadcast("match",JSONObject().put("a",uid).put("b",otherUid).put("room",room))
                    searching=false
                    socket.joinRoom(room,onReady={startGame()},onEvent={e,d->handleRoomEvent(e,d)},onError={e->status.text="Online server: $e"})
                }
            },
            onError={e->searching=false;status.text="Online server: $e"}
        )
        handler.postDelayed({
            if(searching){
                status.text="⏳ Čekám na soupeře…"
            }
        },1200)
    }

    private fun stableRoom(a:String,b:String)=listOf(a,b).sorted().joinToString("-").replace(Regex("[^A-Za-z0-9_-]"),"").take(100)

    private fun handleRoomEvent(event:String,data:JSONObject){
        if(event=="match"){
            val a=data.optString("a"); val b=data.optString("b")
            if((a==uid||b==uid)&&room.isBlank()){
                room=data.optString("room")
                opponentName=if(a==uid)b else a
                host=(uid==minOf(a,b))
                searching=false
                socket.joinRoom(room,onReady={startGame()},onEvent={e,d->handleRoomEvent(e,d)},onError={e->status.text="Online server: $e"})
            }
        } else if(event=="hello"){
            if(host) socket.broadcast("state",JSONObject().put("state",board.snapshot().encode()))
        } else if(event=="move" && host && !finished){
            val dir=data.optInt("dir",-1); val index=data.optInt("index",-1)
            board.remoteMove(dir,index)
        } else if(event=="state" && !host){
            val s=LamaStateV2.decode(data.optString("state"))
            if(s!=null) board.apply(s)
        } else if(event=="quit"){
            if(!finished) AlertDialog.Builder(this).setTitle("Soupeř odešel").setMessage("Druhý hráč ukončil hru.").setPositiveButton("OK"){_,_->showMenu()}.show()
        }
    }

    private fun startGame(){
        finished=false
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackgroundColor(Color.rgb(18,116,188))}
        val head=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(8,4,8,4);setBackgroundColor(Color.rgb(25,70,140))}
        head.addView(tv(myName,15f,Color.WHITE,true),LinearLayout.LayoutParams(0,44,1f))
        score=tv("0 : 0",18f,Color.YELLOW,true);score.gravity=Gravity.CENTER
        head.addView(score,LinearLayout.LayoutParams(90,44))
        val op=tv(opponentName.ifBlank{"Soupeř"},15f,Color.WHITE,true);op.gravity=Gravity.RIGHT
        head.addView(op,LinearLayout.LayoutParams(0,44,1f))
        root.addView(head)
        board=LamaBoard(this)
        root.addView(board,LinearLayout.LayoutParams(-1,0,1f))
        val bottom=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(6,4,6,6)}
        val menu=btn("← MENU");status=tv(if(host)"Tvůj tah: 10 s" else "Čekám na hosta…",14f,Color.WHITE,true);status.gravity=Gravity.CENTER
        bottom.addView(menu,LinearLayout.LayoutParams(115,50));bottom.addView(status,LinearLayout.LayoutParams(0,50,1f))
        root.addView(bottom)
        setContentView(root)
        menu.setOnClickListener{quitAndMenu()}
        board.onState={s->score.text=if(host)"${s.scoreA} : ${s.scoreB}" else "${s.scoreB} : ${s.scoreA}";status.text=when{board.gameOver->"KONEC HRY";(!host&&s.turnA)->"Tah soupeře…";(!host&&!s.turnA)->"Tvůj tah: ${s.seconds} s";host&&s.turnA->"Tvůj tah: ${s.seconds} s";else->"Tah soupeře…" }}
        board.onFinish={winner->
            finished=true
            val msg=if((host&&winner==1)||(!host&&winner==2))"VYHRÁL JSI! 🦙" else "VYHRÁL SOUPEŘ."
            AlertDialog.Builder(this).setTitle("Slide-a-Lama").setMessage(msg).setPositiveButton("OK"){_,_->showMenu()}.show()
        }
        board.onMove={s->if(online&&host&&room.isNotBlank())socket.broadcast("state",JSONObject().put("state",s.encode()))}
        if(online){
            if(!host) socket.broadcast("hello",JSONObject().put("uid",uid))
            board.start(host)
        } else board.start(true)
    }

    private fun quitAndMenu(){if(online&&room.isNotBlank())socket.broadcast("quit",JSONObject());showMenu()}

    private fun lp(w:Int,h:Int,top:Int,bottom:Int)=LinearLayout.LayoutParams(w,h).apply{topMargin=top;bottomMargin=bottom}
    private fun tv(t:String,s:Float,c:Int,b:Boolean)=TextView(this).apply{text=t;textSize=s;setTextColor(c);if(b)typeface=Typeface.DEFAULT_BOLD}
    private fun btn(t:String)=tv(t,16f,Color.rgb(55,45,20),true).apply{gravity=Gravity.CENTER;isClickable=true;isFocusable=true;backgroundColor(Color.rgb(248,222,145))}
    private fun TextView.backgroundColor(c:Int){setBackgroundColor(c)}

    override fun onDestroy(){try{if(online&&room.isNotBlank()&&!finished)socket.broadcast("quit",JSONObject())}catch(_:Exception){};socket.close();handler.removeCallbacksAndMessages(null);super.onDestroy()}

    private inner class LamaBoard(context:Context):View(context){
        private val a=Array(5){IntArray(5){Random.nextInt(6)}}
        private var current=Random.nextInt(6);private var next=Random.nextInt(6)
        private var scoreA=0;private var scoreB=0;private var lamasA=5;private var lamasB=5
        private var turnA=true;private var seconds=10;private var started=false
        var onState:((LamaStateV2)->Unit)?=null;var onMove:((LamaStateV2)->Unit)?=null;var onFinish:((Int)->Unit)?=null
        val gameOver get()=finished
        private val timer=Handler(Looper.getMainLooper())

        fun start(asHost:Boolean){reset();turnA=true;started=asHost;seconds=10;publish();if(asHost)timerStart()}
        private fun reset(){for(r in 0..4)for(c in 0..4)a[r][c]=Random.nextInt(6);current=Random.nextInt(6);next=Random.nextInt(6);scoreA=0;scoreB=0;lamasA=5;lamasB=5;turnA=true;seconds=10}
        fun snapshot()=LamaStateV2(scoreA,scoreB,lamasA,lamasB,current,next,turnA,seconds,a.map{it.clone()}.toTypedArray())
        private fun publish(){onState?.invoke(snapshot());invalidate()}
        private fun timerStart(){timer.removeCallbacksAndMessages(null);timer.post(object:Runnable{override fun run(){if(!started||!turnA||finished)return;seconds--;publish();if(seconds<=0){move(Random.nextInt(3),Random.nextInt(5));return};timer.postDelayed(this,1000)}})}
        private fun points():Int{
            val rm=HashSet<String>()
            for(r in 0..4){var c=0;while(c<5){val v=a[r][c];var e=c+1;while(e<5&&a[r][e]==v)e++;if(v>=0&&e-c>=3)for(x in c until e)rm.add("$r,$x");c=e}}
            for(c in 0..4){var r=0;while(r<5){val v=a[r][c];var e=r+1;while(e<5&&a[e][c]==v)e++;if(v>=0&&e-r>=3)for(y in r until e)rm.add("$y,$c");r=e}}
            var p=0;for(k in rm){val q=k.split(",");val r=q[0].toInt();val c=q[1].toInt();p+=10;a[r][c]=-1};gravity();return p
        }
        private fun gravity(){for(c in 0..4){var w=4;for(r in 4 downTo 0)if(a[r][c]>=0){val v=a[r][c];a[r][c]=-1;a[w][c]=v;w--};while(w>=0){a[w][c]=Random.nextInt(6);w--}}}
        private fun move(dir:Int,index:Int){
            if(!started||!turnA||finished)return
            timer.removeCallbacksAndMessages(null)
            if(dir==0){for(r in 4 downTo 1)a[r][index]=a[r-1][index];a[0][index]=current}
            else if(dir==1){for(c in 4 downTo 1)a[index][c]=a[index][c-1];a[index][0]=current}
            else{for(c in 0..3)a[index][c]=a[index][c+1];a[index][4]=current}
            val p=points();scoreA+=p
            val lead=(scoreA-scoreB)/60
            lamasA=(5+lead).coerceIn(0,10);lamasB=(10-lamasA).coerceIn(0,10)
            if(lamasA>=10||lamasB<=0){finished=true;publish();onFinish?.invoke(1);return}
            current=next;next=Random.nextInt(6);turnA=false;seconds=10;publish()
            if(!online)handler.postDelayed({botMove()},500)
        }
        fun remoteMove(dir:Int,index:Int){if(!turnA&&!finished){turnA=true;move(dir,index)}}
        private fun botMove(){if(finished)return;turnA=true;val oldA=scoreA;val oldB=scoreB;scoreA=oldB;scoreB=oldA;val la=lamasA;lamasA=lamasB;lamasB=la;move(Random.nextInt(3),Random.nextInt(5));val sa=scoreA;scoreA=scoreB;scoreB=sa;val lb=lamasA;lamasA=lamasB;lamasB=lb;if(!finished){turnA=true;seconds=10;publish();timerStart()}}
        fun apply(s:LamaStateV2){for(r in 0..4)for(c in 0..4)a[r][c]=s.board[r][c];scoreA=s.scoreA;scoreB=s.scoreB;lamasA=s.lamasA;lamasB=s.lamasB;current=s.current;next=s.next;turnA=s.turnA;seconds=s.seconds;started=true;if(turnA)timerStart()else timer.removeCallbacksAndMessages(null);publish()}
        override fun onTouchEvent(e:MotionEvent):Boolean{
            if(e.action!=MotionEvent.ACTION_UP||!started||finished)return true
            val size=min(width-24,height-170);val cell=size/5f;val left=(width-size)/2f;val top=70f
            if(e.x<left||e.x>left+size||e.y<top||e.y>top+size)return true
            val c=((e.x-left)/cell).toInt().coerceIn(0,4);val r=((e.y-top)/cell).toInt().coerceIn(0,4)
            if(!online){move(0,c);return true}
            if(host&&turnA){move(if(e.x<left+cell*.8f)1 else if(e.x>left+size-cell*.8f)2 else 0,if(e.y<top+cell*.8f)c else r);return true}
            if(!host&&!turnA)socket.broadcast("move",JSONObject().put("dir",if(e.x<left+cell*.8f)1 else if(e.x>left+size-cell*.8f)2 else 0).put("index",if(e.y<top+cell*.8f)c else r))
            return true
        }
        override fun onDraw(c:Canvas){
            c.drawColor(Color.rgb(18,123,194));val size=min(width-24,height-170);val cell=size/5f;val left=(width-size)/2f;val top=70f
            val p=Paint(1);p.color=Color.rgb(235,193,72);c.drawRoundRect(RectF(left-10,top-10,left+size+10,top+size+10),12f,12f,p)
            for(r in 0..4)for(col in 0..4){val x=left+col*cell;val y=top+r*cell;p.color=Color.rgb(250,244,215);c.drawRect(x+1,y+1,x+cell-1,y+cell-1,p);tile(c,x+cell/2,y+cell/2,cell*.34f,a[r][col])}
            p.color=Color.WHITE;p.textSize=18f;p.textAlign=Paint.Align.CENTER;p.typeface=Typeface.DEFAULT_BOLD;c.drawText("SLIDE-A-LAMA",width/2f,32f,p)
            p.textSize=13f;p.typeface=Typeface.DEFAULT;c.drawText(if(started)"Vkládej kámen shora / zleva / zprava" else "ČEKÁM NA HRU…",width/2f,top+size+30,p)
            lamas(c,top+size+55)
        }
        private fun lamas(c:Canvas,y:Float){val p=Paint(1);val sp=width/11f;for(i in 0..9){val x=sp*(i+1);p.color=if(i<lamasA)Color.rgb(235,65,110)else Color.rgb(55,105,220);c.drawOval(RectF(x-13,y-10,x+13,y+15),p);p.color=Color.rgb(244,205,150);c.drawOval(RectF(x-18,y-28,x+18,y+4),p);p.color=Color.BLACK;c.drawCircle(x-7,y-13,2f,p);c.drawCircle(x+7,y-13,2f,p)}}
        private fun tile(c:Canvas,x:Float,y:Float,r:Float,v:Int){if(v<0)return;val p=Paint(1);p.color=when(v){0->Color.rgb(82,102,210);1->Color.rgb(139,195,55);2->Color.rgb(250,185,35);3->Color.rgb(235,170,45);4->Color.rgb(210,45,55);else->Color.rgb(45,95,155)};c.drawCircle(x,y,r,p)}
    }

    private class LamaRealtimeSocket(private val base:String,private val key:String){
        private val client=OkHttpClient.Builder().build()
        private var ws:WebSocket?=null
        private var ref=0
        private var topic=""
        private var listener:((String,JSONObject)->Unit)?=null
        private var ready:(()->Unit)?=null
        private var error:((String)->Unit)?=null

        fun connectLobby(uid:String,onReady:()->Unit,onEvent:(String,JSONObject)->Unit,onError:(String)->Unit){
            listener=onEvent; topic="realtime:slama-lobby"; open(topic,onReady,onError)
        }
        fun joinRoom(room:String,onReady:()->Unit,onEvent:(String,JSONObject)->Unit,onError:(String)->Unit){
            listener=onEvent; topic="realtime:$room"; open(topic,onReady,onError)
        }
        private fun open(t:String,onReady:()->Unit,onError:(String)->Unit){
            ws?.close(1000,null)
            ready=onReady; error=onError
            val u="$base/realtime/v1/websocket?apikey="+URLEncoder.encode(key,"UTF-8")+"&vsn=1.0.0"
            ws=client.newWebSocket(Request.Builder().url(u).build(),object:WebSocketListener(){
                override fun onOpen(w:WebSocket,r:Response){join(w,t)}
                override fun onMessage(w:WebSocket,text:String){
                    try{
                        val j=JSONObject(text)
                        when(j.optString("event")){
                            "phx_reply" -> if(j.optJSONObject("payload")?.optString("status")=="ok") ready?.invoke()
                            "broadcast" -> {
                                val p=j.optJSONObject("payload")?:JSONObject()
                                listener?.invoke(p.optString("event"),p.optJSONObject("payload")?:JSONObject())
                            }
                        }
                    }catch(_:Exception){}
                }
                override fun onFailure(w:WebSocket,e:java.io.IOException,r:Response?){error?.invoke(e.message?:"WebSocket chyba")}
            })
        }
        private fun join(w:WebSocket,t:String){
            ref++
            w.send(JSONObject()
                .put("topic",t)
                .put("event","phx_join")
                .put("payload",JSONObject()
                    .put("config",JSONObject()
                        .put("broadcast",JSONObject().put("ack",false).put("self",false))
                        .put("presence",JSONObject().put("enabled",false))
                        .put("private",false)))
                .put("ref",ref.toString())
                .put("join_ref",ref.toString())
                .toString())
        }
        fun broadcast(event:String,payload:JSONObject){
            ref++
            ws?.send(JSONObject().put("topic",topic).put("event","broadcast")
                .put("payload",JSONObject().put("event",event).put("payload",payload))
                .put("ref",ref.toString()).put("join_ref",ref.toString()).toString())
        }
        fun close(){ws?.close(1000,null);ws=null}
    }package cz.kj.messenger

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.*
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.*
import android.widget.*
import okhttp3.*
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.math.min
import kotlin.random.Random

data class LamaStateV2(
    val scoreA:Int,val scoreB:Int,val lamasA:Int,val lamasB:Int,
    val current:Int,val next:Int,val turnA:Boolean,val seconds:Int,
    val board:Array<IntArray>
){
    fun encode():String =
        listOf(scoreA,scoreB,lamasA,lamasB,current,next,if(turnA)1 else 0,seconds)
            .joinToString("#")+"#"+board.joinToString("/") { it.joinToString(",") }
    companion object {
        fun decode(s:String):LamaStateV2? = try {
            val p=s.split("#"); if(p.size<9) return null
            val rows=p[8].split("/"); if(rows.size!=5) return null
            val b=Array(5){r->rows[r].split(",").map{it.toInt()}.toIntArray()}
            if(b.any{it.size!=5}) return null
            LamaStateV2(p[0].toInt(),p[1].toInt(),p[2].toInt(),p[3].toInt(),p[4].toInt(),p[5].toInt(),p[6]=="1",p[7].toInt(),b)
        } catch(_:Exception){ null }
    }
}

class SlideALamaActivity : Activity() {
    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var socket: LamaRealtimeSocket
    private lateinit var board: LamaBoard
    private lateinit var status: TextView
    private lateinit var score: TextView
    private val handler=Handler(Looper.getMainLooper())
    private var room=""
    private var uid=""
    private var myName=""
    private var opponentName=""
    private var online=false
    private var host=false
    private var searching=false
    private var finished=false

    override fun onCreate(b:Bundle?){
        super.onCreate(b)
        prefs=getSharedPreferences("kj_messenger",Context.MODE_PRIVATE)
        uid=prefs.getString("supabase_user_id","").orEmpty()
        myName=prefs.getString("name","ICQ User").orEmpty()
        socket=LamaRealtimeSocket(SupabaseClient.BASE_URL,SupabaseClient.PUBLISHABLE_KEY)
        showMenu()
    }

    private fun showMenu(){
        searching=false; finished=false; socket.close()
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(18,18,18,18);setBackgroundColor(Color.rgb(20,105,175))}
        root.addView(tv("SLIDE-A-LAMA",30f,Color.WHITE,true))
        root.addView(tv("ICQ GAMES  •  1 vs 1",15f,Color.rgb(255,230,110),true))
        val onlineBtn=btn("🎮  HRÁT ONLINE")
        val localBtn=btn("🦙  HRÁT PROTI POČÍTAČI")
        val rules=btn("❓  PRAVIDLA")
        root.addView(onlineBtn,lp(-1,58,18,10))
        root.addView(localBtn,lp(-1,58,0,10))
        root.addView(rules,lp(-1,52,0,0))
        status=tv("Online hra používá samostatný realtime kanál. Tvoje běžné ICQ zprávy se nemění.",14f,Color.WHITE,false)
        status.gravity=Gravity.CENTER
        status.setPadding(8,25,8,8)
        root.addView(status,LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root)
        onlineBtn.setOnClickListener{startMatchmaking()}
        localBtn.setOnClickListener{online=false;host=true;opponentName="Počítač";startGame()}
        rules.setOnClickListener{
            AlertDialog.Builder(this).setTitle("Slide-a-Lama")
                .setMessage("Hraje se na poli 5×5. Kámen se zasouvá shora, zleva nebo zprava. Spoj 3 nebo více stejných kamenů vodorovně nebo svisle. Každý tah má 10 sekund. V online hře tahy řídí host a druhý hráč je okamžitě dostává přes realtime server.")
                .setPositiveButton("OK",null).show()
        }
    }

    private fun startMatchmaking(){
        if(uid.isBlank()){status.text="Nejdřív se přihlas do ICQ.";return}
        searching=true; online=true
        status.text="🔎 Hledám druhého hráče…"
        socket.connectLobby(uid,
            onReady={socket.broadcast("seek",JSONObject().put("uid",uid).put("name",myName).put("nonce",Random.nextLong().toString()))},
            onEvent={event,data->
                if(!searching) return@connectLobby
                if(event=="match"){
                    val a=data.optString("a"); val b=data.optString("b")
                    if((a==uid||b==uid)&&room.isBlank()){
                        room=data.optString("room"); opponentName=if(a==uid)b else a
                        host=false; searching=false
                        socket.joinRoom(room,onReady={startGame()},onEvent={e,d->handleRoomEvent(e,d)},onError={e->status.text="Online server: $e"})
                    }
                    return@connectLobby
                }
                if(event!="seek") return@connectLobby
                val otherUid=data.optString("uid")
                if(otherUid.isBlank()||otherUid==uid) return@connectLobby
                if(uid<otherUid){
                    host=true
                    room="slama-"+stableRoom(uid,otherUid)
                    opponentName=data.optString("name").ifBlank{"ICQ hráč"}
                    socket.broadcast("match",JSONObject().put("a",uid).put("b",otherUid).put("room",room))
                    searching=false
                    socket.joinRoom(room,onReady={startGame()},onEvent={e,d->handleRoomEvent(e,d)},onError={e->status.text="Online server: $e"})
                }
            },
            onError={e->searching=false;status.text="Online server: $e"}
        )
        handler.postDelayed({
            if(searching){
                status.text="⏳ Čekám na soupeře…"
            }
        },1200)
    }

    private fun stableRoom(a:String,b:String)=listOf(a,b).sorted().joinToString("-").replace(Regex("[^A-Za-z0-9_-]"),"").take(100)

    private fun handleRoomEvent(event:String,data:JSONObject){
        if(event=="match"){
            val a=data.optString("a"); val b=data.optString("b")
            if((a==uid||b==uid)&&room.isBlank()){
                room=data.optString("room")
                opponentName=if(a==uid)b else a
                host=(uid==minOf(a,b))
                searching=false
                socket.joinRoom(room,onReady={startGame()},onEvent={e,d->handleRoomEvent(e,d)},onError={e->status.text="Online server: $e"})
            }
        } else if(event=="hello"){
            if(host) socket.broadcast("state",JSONObject().put("state",board.snapshot().encode()))
        } else if(event=="move" && host && !finished){
            val dir=data.optInt("dir",-1); val index=data.optInt("index",-1)
            board.remoteMove(dir,index)
        } else if(event=="state" && !host){
            val s=LamaStateV2.decode(data.optString("state"))
            if(s!=null) board.apply(s)
        } else if(event=="quit"){
            if(!finished) AlertDialog.Builder(this).setTitle("Soupeř odešel").setMessage("Druhý hráč ukončil hru.").setPositiveButton("OK"){_,_->showMenu()}.show()
        }
    }

    private fun startGame(){
        finished=false
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackgroundColor(Color.rgb(18,116,188))}
        val head=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(8,4,8,4);setBackgroundColor(Color.rgb(25,70,140))}
        head.addView(tv(myName,15f,Color.WHITE,true),LinearLayout.LayoutParams(0,44,1f))
        score=tv("0 : 0",18f,Color.YELLOW,true);score.gravity=Gravity.CENTER
        head.addView(score,LinearLayout.LayoutParams(90,44))
        val op=tv(opponentName.ifBlank{"Soupeř"},15f,Color.WHITE,true);op.gravity=Gravity.RIGHT
        head.addView(op,LinearLayout.LayoutParams(0,44,1f))
        root.addView(head)
        board=LamaBoard(this)
        root.addView(board,LinearLayout.LayoutParams(-1,0,1f))
        val bottom=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(6,4,6,6)}
        val menu=btn("← MENU");status=tv(if(host)"Tvůj tah: 10 s" else "Čekám na hosta…",14f,Color.WHITE,true);status.gravity=Gravity.CENTER
        bottom.addView(menu,LinearLayout.LayoutParams(115,50));bottom.addView(status,LinearLayout.LayoutParams(0,50,1f))
        root.addView(bottom)
        setContentView(root)
        menu.setOnClickListener{quitAndMenu()}
        board.onState={s->score.text=if(host)"${s.scoreA} : ${s.scoreB}" else "${s.scoreB} : ${s.scoreA}";status.text=when{board.gameOver->"KONEC HRY";(!host&&s.turnA)->"Tah soupeře…";(!host&&!s.turnA)->"Tvůj tah: ${s.seconds} s";host&&s.turnA->"Tvůj tah: ${s.seconds} s";else->"Tah soupeře…" }}
        board.onFinish={winner->
            finished=true
            val msg=if((host&&winner==1)||(!host&&winner==2))"VYHRÁL JSI! 🦙" else "VYHRÁL SOUPEŘ."
            AlertDialog.Builder(this).setTitle("Slide-a-Lama").setMessage(msg).setPositiveButton("OK"){_,_->showMenu()}.show()
        }
        board.onMove={s->if(online&&host&&room.isNotBlank())socket.broadcast("state",JSONObject().put("state",s.encode()))}
        if(online){
            if(!host) socket.broadcast("hello",JSONObject().put("uid",uid))
            board.start(host)
        } else board.start(true)
    }

    private fun quitAndMenu(){if(online&&room.isNotBlank())socket.broadcast("quit",JSONObject());showMenu()}

    private fun lp(w:Int,h:Int,top:Int,bottom:Int)=LinearLayout.LayoutParams(w,h).apply{topMargin=top;bottomMargin=bottom}
    private fun tv(t:String,s:Float,c:Int,b:Boolean)=TextView(this).apply{text=t;textSize=s;setTextColor(c);if(b)typeface=Typeface.DEFAULT_BOLD}
    private fun btn(t:String)=tv(t,16f,Color.rgb(55,45,20),true).apply{gravity=Gravity.CENTER;isClickable=true;isFocusable=true;backgroundColor(Color.rgb(248,222,145))}
    private fun TextView.backgroundColor(c:Int){setBackgroundColor(c)}

    override fun onDestroy(){try{if(online&&room.isNotBlank()&&!finished)socket.broadcast("quit",JSONObject())}catch(_:Exception){};socket.close();handler.removeCallbacksAndMessages(null);super.onDestroy()}

    private inner class LamaBoard(context:Context):View(context){
        private val a=Array(5){IntArray(5){Random.nextInt(6)}}
        private var current=Random.nextInt(6);private var next=Random.nextInt(6)
        private var scoreA=0;private var scoreB=0;private var lamasA=5;private var lamasB=5
        private var turnA=true;private var seconds=10;private var started=false
        var onState:((LamaStateV2)->Unit)?=null;var onMove:((LamaStateV2)->Unit)?=null;var onFinish:((Int)->Unit)?=null
        val gameOver get()=finished
        private val timer=Handler(Looper.getMainLooper())

        fun start(asHost:Boolean){reset();turnA=true;started=asHost;seconds=10;publish();if(asHost)timerStart()}
        private fun reset(){for(r in 0..4)for(c in 0..4)a[r][c]=Random.nextInt(6);current=Random.nextInt(6);next=Random.nextInt(6);scoreA=0;scoreB=0;lamasA=5;lamasB=5;turnA=true;seconds=10}
        fun snapshot()=LamaStateV2(scoreA,scoreB,lamasA,lamasB,current,next,turnA,seconds,a.map{it.clone()}.toTypedArray())
        private fun publish(){onState?.invoke(snapshot());invalidate()}
        private fun timerStart(){timer.removeCallbacksAndMessages(null);timer.post(object:Runnable{override fun run(){if(!started||!turnA||finished)return;seconds--;publish();if(seconds<=0){move(Random.nextInt(3),Random.nextInt(5));return};timer.postDelayed(this,1000)}})}
        private fun points():Int{
            val rm=HashSet<String>()
            for(r in 0..4){var c=0;while(c<5){val v=a[r][c];var e=c+1;while(e<5&&a[r][e]==v)e++;if(v>=0&&e-c>=3)for(x in c until e)rm.add("$r,$x");c=e}}
            for(c in 0..4){var r=0;while(r<5){val v=a[r][c];var e=r+1;while(e<5&&a[e][c]==v)e++;if(v>=0&&e-r>=3)for(y in r until e)rm.add("$y,$c");r=e}}
            var p=0;for(k in rm){val q=k.split(",");val r=q[0].toInt();val c=q[1].toInt();p+=10;a[r][c]=-1};gravity();return p
        }
        private fun gravity(){for(c in 0..4){var w=4;for(r in 4 downTo 0)if(a[r][c]>=0){val v=a[r][c];a[r][c]=-1;a[w][c]=v;w--};while(w>=0){a[w][c]=Random.nextInt(6);w--}}}
        private fun move(dir:Int,index:Int){
            if(!started||!turnA||finished)return
            timer.removeCallbacksAndMessages(null)
            if(dir==0){for(r in 4 downTo 1)a[r][index]=a[r-1][index];a[0][index]=current}
            else if(dir==1){for(c in 4 downTo 1)a[index][c]=a[index][c-1];a[index][0]=current}
            else{for(c in 0..3)a[index][c]=a[index][c+1];a[index][4]=current}
            val p=points();scoreA+=p
            val lead=(scoreA-scoreB)/60
            lamasA=(5+lead).coerceIn(0,10);lamasB=(10-lamasA).coerceIn(0,10)
            if(lamasA>=10||lamasB<=0){finished=true;publish();onFinish?.invoke(1);return}
            current=next;next=Random.nextInt(6);turnA=false;seconds=10;publish()
            if(!online)handler.postDelayed({botMove()},500)
        }
        fun remoteMove(dir:Int,index:Int){if(!turnA&&!finished){turnA=true;move(dir,index)}}
        private fun botMove(){if(finished)return;turnA=true;val oldA=scoreA;val oldB=scoreB;scoreA=oldB;scoreB=oldA;val la=lamasA;lamasA=lamasB;lamasB=la;move(Random.nextInt(3),Random.nextInt(5));val sa=scoreA;scoreA=scoreB;scoreB=sa;val lb=lamasA;lamasA=lamasB;lamasB=lb;if(!finished){turnA=true;seconds=10;publish();timerStart()}}
        fun apply(s:LamaStateV2){for(r in 0..4)for(c in 0..4)a[r][c]=s.board[r][c];scoreA=s.scoreA;scoreB=s.scoreB;lamasA=s.lamasA;lamasB=s.lamasB;current=s.current;next=s.next;turnA=s.turnA;seconds=s.seconds;started=true;if(turnA)timerStart()else timer.removeCallbacksAndMessages(null);publish()}
        override fun onTouchEvent(e:MotionEvent):Boolean{
            if(e.action!=MotionEvent.ACTION_UP||!started||finished)return true
            val size=min(width-24,height-170);val cell=size/5f;val left=(width-size)/2f;val top=70f
            if(e.x<left||e.x>left+size||e.y<top||e.y>top+size)return true
            val c=((e.x-left)/cell).toInt().coerceIn(0,4);val r=((e.y-top)/cell).toInt().coerceIn(0,4)
            if(!online){move(0,c);return true}
            if(host&&turnA){move(if(e.x<left+cell*.8f)1 else if(e.x>left+size-cell*.8f)2 else 0,if(e.y<top+cell*.8f)c else r);return true}
            if(!host&&!turnA)socket.broadcast("move",JSONObject().put("dir",if(e.x<left+cell*.8f)1 else if(e.x>left+size-cell*.8f)2 else 0).put("index",if(e.y<top+cell*.8f)c else r))
            return true
        }
        override fun onDraw(c:Canvas){
            c.drawColor(Color.rgb(18,123,194));val size=min(width-24,height-170);val cell=size/5f;val left=(width-size)/2f;val top=70f
            val p=Paint(1);p.color=Color.rgb(235,193,72);c.drawRoundRect(RectF(left-10,top-10,left+size+10,top+size+10),12f,12f,p)
            for(r in 0..4)for(col in 0..4){val x=left+col*cell;val y=top+r*cell;p.color=Color.rgb(250,244,215);c.drawRect(x+1,y+1,x+cell-1,y+cell-1,p);tile(c,x+cell/2,y+cell/2,cell*.34f,a[r][col])}
            p.color=Color.WHITE;p.textSize=18f;p.textAlign=Paint.Align.CENTER;p.typeface=Typeface.DEFAULT_BOLD;c.drawText("SLIDE-A-LAMA",width/2f,32f,p)
            p.textSize=13f;p.typeface=Typeface.DEFAULT;c.drawText(if(started)"Vkládej kámen shora / zleva / zprava" else "ČEKÁM NA HRU…",width/2f,top+size+30,p)
            lamas(c,top+size+55)
        }
        private fun lamas(c:Canvas,y:Float){val p=Paint(1);val sp=width/11f;for(i in 0..9){val x=sp*(i+1);p.color=if(i<lamasA)Color.rgb(235,65,110)else Color.rgb(55,105,220);c.drawOval(RectF(x-13,y-10,x+13,y+15),p);p.color=Color.rgb(244,205,150);c.drawOval(RectF(x-18,y-28,x+18,y+4),p);p.color=Color.BLACK;c.drawCircle(x-7,y-13,2f,p);c.drawCircle(x+7,y-13,2f,p)}}
        private fun tile(c:Canvas,x:Float,y:Float,r:Float,v:Int){if(v<0)return;val p=Paint(1);p.color=when(v){0->Color.rgb(82,102,210);1->Color.rgb(139,195,55);2->Color.rgb(250,185,35);3->Color.rgb(235,170,45);4->Color.rgb(210,45,55);else->Color.rgb(45,95,155)};c.drawCircle(x,y,r,p)}
    }

    private class LamaRealtimeSocket(private val base:String,private val key:String){
        private val client=OkHttpClient()
        private var ws:WebSocket?=null
        private var ref=0
        private var topic=""
        private var listener:((String,JSONObject)->Unit)?=null
        fun connectLobby(uid:String,onReady:()->Unit,onEvent:(String,JSONObject)->Unit,onError:(String)->Unit){
            listener=onEvent; topic="realtime:slama-lobby"
            open(topic,onReady,onError)
        }
        fun joinRoom(room:String,onEvent:(String,JSONObject)->Unit){
            listener=onEvent;topic="realtime:$room";open(topic,{},{})
        }
        private fun open(t:String,onReady:()->Unit,onError:(String)->Unit){
            ws?.close(1000,null)
            val u="$base/realtime/v1/websocket?apikey="+URLEncoder.encode(key,"UTF-8")+"&vsn=1.0.0"
            ws=client.newWebSocket(Request.Builder().url(u).build(),object:WebSocketListener(){
                override fun onOpen(w:WebSocket,r:Response){join(w,t);onReady()}
                override fun onMessage(w:WebSocket,text:String){try{val j=JSONObject(text);when(j.optString("event")){"broadcast"->{val p=j.optJSONObject("payload")?:JSONObject();listener?.invoke(p.optString("event"),p.optJSONObject("payload")?:JSONObject())}}" }catch(_:Exception){}}
                override fun onFailure(w:WebSocket,e:java.io.IOException,r:Response?){onError(e.message?:"WebSocket chyba")}
            })
        }
        private fun join(w:WebSocket,t:String){ref++;w.send(JSONObject().put("topic",t).put("event","phx_join").put("payload",JSONObject().put("config",JSONObject().put("broadcast",JSONObject().put("ack",false).put("self",false)).put("presence",JSONObject().put("enabled",false)).put("private",false)).put("ref",ref.toString()).put("join_ref",ref.toString()).toString())}
        fun broadcast(event:String,payload:JSONObject){ref++;ws?.send(JSONObject().put("topic",topic).put("event","broadcast").put("payload",JSONObject().put("event",event).put("payload",payload)).put("ref",ref.toString()).put("join_ref",ref.toString()).toString())}
        fun close(){ws?.close(1000,null);ws=null}
    }
}
