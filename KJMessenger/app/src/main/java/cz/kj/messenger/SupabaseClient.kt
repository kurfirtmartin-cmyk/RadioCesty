package cz.kj.messenger

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.net.Uri
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class IcqAccount(
    val userId: String,
    val uin: String,
    val nickname: String,
    val accessToken: String,
    val refreshToken: String,
    val email: String
)

class SupabaseClient(context: Context) {
    companion object {
        const val BASE_URL = "https://zzqkqwrbrxfhpkqhuvjl.supabase.co"
        val PUBLISHABLE_KEY = listOf(115,98,95,112,117,98,108,105,115,104,97,98,108,101,95,103,117,122,88,82,48,54,52,65,109,68,114,73,70,49,81,119,108,98,51,68,65,95,83,70,72,84,48,50,75,66).map{it.toChar()}.joinToString("")
    }

    private val prefs = context.getSharedPreferences("kj_messenger", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()

    fun signUp(email: String, password: String, nickname: String, callback: (Boolean, String, IcqAccount?) -> Unit) {
        val body = JSONObject().put("email", email).put("password", password).put("data", JSONObject().put("nickname", nickname)).put("options", JSONObject().put("email_redirect_to", "icqmessenger://auth/callback"))
        authRequest("signup", body) { ok, json, error ->
            if (!ok) { callback(false, error, null); return@authRequest }
            val session=json.optJSONObject("session"); val user=json.optJSONObject("user")
            if (session==null || user==null || session.optString("access_token").isBlank()) { callback(true,"Účet je vytvořený. Pokud je zapnuté potvrzení e-mailu, potvrď e-mail a potom se přihlas.",null); return@authRequest }
            val account=accountFrom(user,session,email)
            if(account==null) callback(false,"Supabase nevrátil platný účet.",null) else { saveSession(account); loadOwnProfile(account){ message -> val uin=prefs.getString("uin","") ?: ""; val name=prefs.getString("name",account.nickname) ?: account.nickname; callback(true,message,account.copy(uin=uin,nickname=name)) } }
        }
    }

    fun restoreFromEmailRedirect(uri: Uri, callback: (Boolean, String, IcqAccount?) -> Unit) {
        val fragment = uri.fragment.orEmpty()
        fun value(name: String): String {
            return fragment.split("&").mapNotNull { part ->
                val i = part.indexOf("=")
                if (i > 0 && part.substring(0, i) == name) Uri.decode(part.substring(i + 1)) else null
            }.firstOrNull().orEmpty()
        }
        val access = value("access_token")
        val refresh = value("refresh_token")
        if (access.isBlank()) {
            callback(false, "Potvrzení e-mailu proběhlo, ale Supabase neposlal přihlašovací relaci.", null)
            return
        }
        val req = Request.Builder().url("$BASE_URL/auth/v1/user").get().headers(baseHeaders(access)).build()
        http.newCall(req).enqueue(object: Callback {
            override fun onFailure(c: Call, e: java.io.IOException) {
                main.post { callback(false, e.message ?: "Síťová chyba.", null) }
            }
            override fun onResponse(c: Call, r: Response) {
                val t = r.body?.string().orEmpty()
                val code = r.code
                r.close()
                val user = try { JSONObject(t) } catch (_: Exception) { JSONObject() }
                if (code !in 200..299 || user.optString("id").isBlank()) {
                    main.post { callback(false, "Nepodařilo se načíst účet po potvrzení e-mailu.", null) }
                    return
                }
                val email = user.optString("email")
                val account = accountFrom(user, JSONObject().put("access_token", access).put("refresh_token", refresh), email)
                if (account == null) {
                    main.post { callback(false, "Server nevrátil platný účet.", null) }
                    return
                }
                saveSession(account)
                loadOwnProfile(account) { message ->
                    val saved = accountFrom(user, JSONObject().put("access_token", access).put("refresh_token", refresh), email)
                    if (saved == null) callback(false, message, null) else {
                        val uin = prefs.getString("uin", "") ?: ""
                        val name = prefs.getString("name", "ICQ User") ?: "ICQ User"
                        callback(true, "E-mail potvrzen. UIN: $uin", saved.copy(uin = uin, nickname = name))
                    }
                }
            }
        })
    }

    fun signIn(email:String,password:String,callback:(Boolean,String,IcqAccount?)->Unit){
        authRequest("token?grant_type=password",JSONObject().put("email",email).put("password",password)){ok,json,error->
            if(!ok){callback(false,error,null);return@authRequest}
            val user=json.optJSONObject("user");val access=json.optString("access_token");val refresh=json.optString("refresh_token")
            if(user==null||access.isBlank()){callback(false,"Přihlášení nevrátilo platnou relaci.",null);return@authRequest}
            val account=accountFrom(user,JSONObject().put("access_token",access).put("refresh_token",refresh),email)
            if(account==null)callback(false,"Neplatná odpověď serveru.",null) else {saveSession(account);loadOwnProfile(account){message -> val uin=prefs.getString("uin","") ?: ""; val name=prefs.getString("name",account.nickname) ?: account.nickname; callback(true,message,account.copy(uin=uin,nickname=name))}}
        }
    }

    fun refreshCurrentAccount(callback:(Boolean,IcqAccount?,String)->Unit){
        val uid=prefs.getString("supabase_user_id","") ?: ""
        val access=prefs.getString("supabase_access_token","") ?: ""
        val email=prefs.getString("supabase_email","") ?: ""
        if(uid.isBlank() || access.isBlank()){
            callback(false,null,"Nejsi přihlášený.")
            return
        }
        getProfile(uid,access){ok,p,error->
            if(!ok || p==null){
                callback(false,null,error.ifBlank{"Profil účtu nebyl nalezen."})
                return@getProfile
            }
            val uin=p.opt("uin")?.toString()?.trim().orEmpty()
            val nickname=p.optString("nickname",prefs.getString("name","ICQ User") ?: "ICQ User")
            if(uin.isBlank() || uin=="0"){
                callback(false,null,"Účet existuje, ale nemá UIN.")
                return@getProfile
            }
            val freshAccess=prefs.getString("supabase_access_token",access) ?: access
            val account=IcqAccount(uid,uin,nickname,freshAccess,prefs.getString("supabase_refresh_token","") ?: "",email)
            saveSession(account)
            callback(true,account,"")
        }
    }

    fun signOut(){
        val access=prefs.getString("supabase_access_token","")?: ""
        if(access.isNotBlank()) http.newCall(Request.Builder().url("$BASE_URL/auth/v1/logout").delete().headers(baseHeaders(access)).build()).enqueue(object:Callback{override fun onFailure(c:Call,e:java.io.IOException){};override fun onResponse(c:Call,r:Response){r.close()}})
        prefs.edit().remove("supabase_user_id").remove("supabase_access_token").remove("supabase_refresh_token").remove("supabase_email").remove("uin").remove("name").remove("password").apply()
    }

    fun findProfileByUin(uin:String,callback:(Boolean,JSONObject?,String)->Unit){
        val url="$BASE_URL/rest/v1/profiles".toHttpUrl().newBuilder().addQueryParameter("select","user_id,uin,nickname,last_seen").addQueryParameter("uin","eq.$uin").addQueryParameter("limit","1").build()
        getJson(url.toString(),currentAccess()){ok,json,error->val a=if(ok)json as? JSONArray else null;callback(ok,if(a!=null&&a.length()>0)a.getJSONObject(0)else null,if(ok&&a!=null&&a.length()==0)"UIN nebylo nalezeno." else error)}
    }

    fun addContact(contactUserId:String,callback:(Boolean,String)->Unit){
        val access=currentAccess()
        if(access.isBlank()){callback(false,"Nejsi přihlášený.");return}
        // Vždy vezmeme skutečné ID z aktuálního Supabase JWT, ne starou hodnotu z telefonu.
        val req=Request.Builder().url("$BASE_URL/auth/v1/user").get().headers(baseHeaders(access)).build()
        http.newCall(req).enqueue(object:Callback{
            override fun onFailure(c:Call,e:java.io.IOException){main.post{callback(false,e.message?:"Síťová chyba.")}}
            override fun onResponse(c:Call,r:Response){
                val t=r.body?.string().orEmpty(); val code=r.code; r.close()
                val j=try{JSONObject(t)}catch(_:Exception){JSONObject()}
                val me=j.optString("id")
                main.post{
                    if(code !in 200..299 || me.isBlank()){callback(false,"Nepodařilo se ověřit přihlášený účet.");return@post}
                    prefs.edit().putString("supabase_user_id",me).apply()
                    if(me==contactUserId){callback(false,"Nemůžeš přidat sám sebe.");return@post}

                    // Kontakt už může být uložený. Nezkoušej ho vložit znovu,
                    // protože contacts má primární klíč (user_id, contact_user_id).
                    val existingUrl="$BASE_URL/rest/v1/contacts".toHttpUrl().newBuilder()
                        .addQueryParameter("select","contact_user_id")
                        .addQueryParameter("user_id","eq.$me")
                        .addQueryParameter("contact_user_id","eq.$contactUserId")
                        .addQueryParameter("limit","1")
                        .build()
                    getJson(existingUrl.toString(),access){foundOk,json,_->
                        if(foundOk && json is JSONArray && json.length()>0){
                            main.post{callback(true,"Kontakt už je přidaný.")}
                        }else{
                            postJson("$BASE_URL/rest/v1/contacts",
                                JSONObject().put("user_id",me).put("contact_user_id",contactUserId),
                                access){ok,_,e->callback(ok,if(ok)"Kontakt přidán." else e)}
                        }
                    }
                }
            }
        })
    }

    fun loadContacts(callback:(Boolean,List<JSONObject>,String)->Unit){
        val me=prefs.getString("supabase_user_id","")?: "";if(me.isBlank()){callback(false,emptyList(),"Nejsi přihlášený.");return}
        val url="$BASE_URL/rest/v1/contacts".toHttpUrl().newBuilder().addQueryParameter("select","contact_user_id").addQueryParameter("user_id","eq.$me").build()
        getJson(url.toString(),currentAccess()){ok,json,e->if(!ok){callback(false,emptyList(),e);return@getJson};val a=json as? JSONArray?:JSONArray();val ids=(0 until a.length()).map{a.getJSONObject(it).optString("contact_user_id")};loadProfiles(ids,0,mutableListOf(),callback)}
    }
    private fun loadProfiles(ids:List<String>,i:Int,out:MutableList<JSONObject>,callback:(Boolean,List<JSONObject>,String)->Unit){if(i>=ids.size){callback(true,out,"");return};val url="$BASE_URL/rest/v1/profiles".toHttpUrl().newBuilder().addQueryParameter("select","user_id,uin,nickname,last_seen").addQueryParameter("user_id","eq.${ids[i]}").addQueryParameter("limit","1").build();getJson(url.toString(),currentAccess()){ok,json,e->if(!ok){callback(false,out,e);return@getJson};val a=json as? JSONArray;if(a!=null&&a.length()>0)out.add(a.getJSONObject(0));loadProfiles(ids,i+1,out,callback)}}

    fun loadMessages(otherUserId:String,callback:(Boolean,JSONArray,String)->Unit){
        val me=prefs.getString("supabase_user_id","")?: "";if(me.isBlank()){callback(false,JSONArray(),"Nejsi přihlášený.");return}
        val f="and(sender_id.eq.$me,receiver_id.eq.$otherUserId),and(sender_id.eq.$otherUserId,receiver_id.eq.$me)"
        val url="$BASE_URL/rest/v1/messages".toHttpUrl().newBuilder().addQueryParameter("select","id,sender_id,receiver_id,body,created_at").addQueryParameter("or","($f)").addQueryParameter("order","created_at.asc").addQueryParameter("limit","200").build()
        getJson(url.toString(),currentAccess()){ok,json,e->callback(ok,if(json is JSONArray)json else JSONArray(),e)}
    }
    fun findOnlineOpponent(callback:(Boolean,String,String,String)->Unit){
        val me=prefs.getString("supabase_user_id","").orEmpty()
        if(me.isBlank()){callback(false,"","","Nejsi přihlášený.");return}
        val cutoff=java.time.Instant.now().minusSeconds(120).toString()
        val url="$BASE_URL/rest/v1/profiles".toHttpUrl().newBuilder()
            .addQueryParameter("select","user_id,nickname,uin,last_seen")
            .addQueryParameter("user_id","neq.$me")
            .addQueryParameter("last_seen","gte.$cutoff")
            .addQueryParameter("order","last_seen.desc")
            .addQueryParameter("limit","10")
            .build()
        getJson(url.toString(),currentAccess()){ok,json,error->
            if(!ok){callback(false,"","",error);return@getJson}
            val a=json as? JSONArray
            if(a==null || a.length()==0){callback(false,"","","Žádný online hráč") ;return@getJson}
            val p=a.getJSONObject(0)
            callback(true,p.optString("user_id"),p.optString("nickname").ifBlank{p.optString("uin")},"")
        }
    }

    fun loadIncomingCalls(callback:(Boolean,JSONArray,String)->Unit){
        val me=prefs.getString("supabase_user_id","") ?: ""
        if(me.isBlank()){callback(false,JSONArray(),"Nejsi přihlášený.");return}
        val url="$BASE_URL/rest/v1/messages".toHttpUrl().newBuilder()
            .addQueryParameter("select","id,sender_id,receiver_id,body,created_at")
            .addQueryParameter("receiver_id","eq.$me")
            .addQueryParameter("body","like.ICQ_CALL|jitsi|*")
            .addQueryParameter("order","created_at.desc")
            .addQueryParameter("limit","20")
            .build()
        getJson(url.toString(),currentAccess()){ok,json,e->
            callback(ok,if(json is JSONArray)json else JSONArray(),e)
        }
    }

    fun findProfileByUserId(userId:String,callback:(String)->Unit){
        if(userId.isBlank()){callback("ICQ kontakt");return}
        val url="$BASE_URL/rest/v1/profiles".toHttpUrl().newBuilder()
            .addQueryParameter("select","nickname,uin")
            .addQueryParameter("user_id","eq.$userId")
            .addQueryParameter("limit","1")
            .build()
        getJson(url.toString(),currentAccess()){ok,json,_->
            val a=json as? JSONArray
            val p=if(ok && a!=null && a.length()>0) a.getJSONObject(0) else null
            val name=p?.optString("nickname").orEmpty().ifBlank { p?.optString("uin").orEmpty() }
            callback(name.ifBlank { "ICQ kontakt" })
        }
    }

    fun sendMessage(otherUserId:String,bodyText:String,callback:(Boolean,String)->Unit){val me=prefs.getString("supabase_user_id","")?: "";if(me.isBlank()){callback(false,"Nejsi přihlášený.");return};postJson("$BASE_URL/rest/v1/messages",JSONObject().put("sender_id",me).put("receiver_id",otherUserId).put("body",bodyText),currentAccess()){ok,_,e->callback(ok,if(ok)"" else e)}}

    fun deleteConversation(otherUserId:String, callback:(Boolean,String)->Unit){
        val me=prefs.getString("supabase_user_id","") ?: ""
        if(me.isBlank()){callback(false,"Nejsi přihlášený.");return}
        if(otherUserId.isBlank()){callback(false,"Kontakt není platný.");return}

        // BUILD 164: mazání přes SECURITY DEFINER RPC.
        // Tím obejdeme problém, kdy RLS dovolí DELETE, ale PostgREST stále
        // nevidí všechny řádky kvůli SELECT/DELETE policy kombinaci.
        val url="$BASE_URL/rest/v1/rpc/delete_conversation"
        val body=JSONObject().put("p_other_user_id",otherUserId)
        val req=Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .headers(baseHeaders(currentAccess()))
            .addHeader("Prefer","return=representation")
            .build()

        http.newCall(req).enqueue(object:Callback{
            override fun onFailure(c:Call,e:java.io.IOException){
                main.post{callback(false,e.message?:"Síťová chyba.")}
            }
            override fun onResponse(c:Call,r:Response){
                val t=r.body?.string().orEmpty()
                val code=r.code
                r.close()
                if(code==401 && prefs.getString("supabase_refresh_token","").orEmpty().isNotBlank()){
                    refreshAccessToken { ok,newAccess,error ->
                        if(ok && newAccess.isNotBlank()){
                            deleteConversation(otherUserId,callback)
                        }else{
                            callback(false,error.ifBlank{"Relace vypršela. Přihlas se prosím znovu."})
                        }
                    }
                    return
                }
                val success=code in 200..299
                val error=if(success) "" else {
                    try {
                        JSONObject(t).optString("message").ifBlank { "Server vrátil chybu $code." }
                    } catch(_:Exception) { "Server vrátil chybu $code." }
                }
                main.post{callback(success,error)}
            }
        })
    }

    // BUILD 161: optional richer ICQ presence. If the SQL migration has not been applied,
    // the request simply fails and the app continues using last_seen.
    fun setPresenceStatus(status:String, callback:((Boolean)->Unit)?=null){
        val me=prefs.getString("supabase_user_id","")?: ""
        if(me.isBlank()){ callback?.invoke(false); return }
        patchJson("$BASE_URL/rest/v1/profiles?user_id=eq.$me",
            JSONObject().put("presence_status",status)
                .put("online_since",if(status == "Online") java.time.Instant.now().toString() else JSONObject.NULL),
            currentAccess()){ok,_,_->callback?.invoke(ok)}
    }

    fun loadPresenceStatus(userId:String, callback:(String)->Unit){
        val url="$BASE_URL/rest/v1/profiles".toHttpUrl().newBuilder()
            .addQueryParameter("select","presence_status,status_message,online_since")
            .addQueryParameter("user_id","eq.$userId").addQueryParameter("limit","1").build()
        getJson(url.toString(),currentAccess()){ok,json,_->
            val a=json as? JSONArray
            val p=if(ok && a!=null && a.length()>0) a.getJSONObject(0) else null
            callback(p?.optString("presence_status").orEmpty())
        }
    }

    fun touchPresence(callback:((Boolean)->Unit)?=null){val me=prefs.getString("supabase_user_id","")?: "";if(me.isBlank()){callback?.invoke(false);return};patchJson("$BASE_URL/rest/v1/profiles?user_id=eq.$me",JSONObject().put("last_seen",java.time.Instant.now().toString()),currentAccess()){ok,_,_->callback?.invoke(ok)}}
    fun setOffline(callback:((Boolean)->Unit)?=null){val me=prefs.getString("supabase_user_id","")?: "";if(me.isBlank()){callback?.invoke(false);return};patchJson("$BASE_URL/rest/v1/profiles?user_id=eq.$me",JSONObject().put("last_seen",java.time.Instant.now().minusSeconds(3600).toString()),currentAccess()){ok,_,_->callback?.invoke(ok)}}
    fun close(){http.dispatcher.executorService.shutdown()}

    private fun loadOwnProfile(account:IcqAccount,callback:(String)->Unit){
        getProfile(account.userId,account.accessToken){ok,p,e->
            if(!ok){callback(e);return@getProfile}
            if(p==null){
                val body=JSONObject().put("user_id",account.userId).put("nickname",account.nickname)
                postJson("$BASE_URL/rest/v1/profiles",body,account.accessToken){created,_,err->
                    if(!created){callback("Profil se nepodařilo vytvořit: $err");return@postJson}
                    getProfile(account.userId,account.accessToken){ok2,p2,e2->
                        if(!ok2||p2==null){callback(e2.ifBlank{"Profil nebyl nalezen."});return@getProfile}
                        finalizeOwnProfile(account,p2,callback)
                    }
                }
                return@getProfile
            }
            finalizeOwnProfile(account,p,callback)
        }
    }

    private fun finalizeOwnProfile(account:IcqAccount,p:JSONObject,callback:(String)->Unit){
        val raw=p.opt("uin")
        val existing=when(raw){
            null,JSONObject.NULL->""
            else->raw.toString().trim()
        }
        val nickname=p.optString("nickname",account.nickname)
        if(existing.isNotBlank() && existing != "0"){
            val a=account.copy(uin=existing,nickname=nickname)
            saveSession(a)
            main.post{callback("Účet připravený. UIN: $existing")}
            return
        }
        assignNewUin(account,nickname,0,callback)
    }

    private fun assignNewUin(account:IcqAccount,nickname:String,attempt:Int,callback:(String)->Unit){
        if(attempt>=10){callback("Nepodařilo se přidělit UIN. Zkus to prosím znovu.");return}
        val candidate=(10000001L + ((System.currentTimeMillis()/37L + attempt*7919L) % 89999999L)).toString()
        findProfileByUin(candidate){ok,found,error->
            if(!ok){callback("Nepodařilo se ověřit UIN: $error");return@findProfileByUin}
            val foundId=found?.optString("user_id").orEmpty()
            if(foundId.isNotBlank() && foundId!=account.userId){
                assignNewUin(account,nickname,attempt+1,callback)
                return@findProfileByUin
            }
            patchJson("$BASE_URL/rest/v1/profiles?user_id=eq.${account.userId}",JSONObject().put("uin",candidate),account.accessToken){updated,_,err->
                if(!updated){assignNewUin(account,nickname,attempt+1,callback);return@patchJson}
                val a=account.copy(uin=candidate,nickname=nickname)
                saveSession(a)
                main.post{callback("Účet připravený. UIN: $candidate")}
            }
        }
    }
    private fun getProfile(uid:String,access:String,callback:(Boolean,JSONObject?,String)->Unit){val url="$BASE_URL/rest/v1/profiles".toHttpUrl().newBuilder().addQueryParameter("select","user_id,uin,nickname,last_seen").addQueryParameter("user_id","eq.$uid").addQueryParameter("limit","1").build();getJson(url.toString(),access){ok,j,e->val a=j as? JSONArray;callback(ok,if(a!=null&&a.length()>0)a.getJSONObject(0)else null,e)}}
    private fun accountFrom(user:JSONObject,session:JSONObject,email:String):IcqAccount?{val id=user.optString("id");val access=session.optString("access_token");if(id.isBlank()||access.isBlank())return null;return IcqAccount(id,"",user.optJSONObject("user_metadata")?.optString("nickname","ICQ User")?:"ICQ User",access,session.optString("refresh_token"),email)}
    private fun saveSession(a:IcqAccount){prefs.edit().putString("supabase_user_id",a.userId).putString("supabase_access_token",a.accessToken).putString("supabase_refresh_token",a.refreshToken).putString("supabase_email",a.email).putString("uin",a.uin).putString("name",a.nickname).apply()}
    private fun refreshAccessToken(callback:(Boolean,String,String)->Unit){
        val refresh=prefs.getString("supabase_refresh_token","").orEmpty()
        if(refresh.isBlank()){ callback(false,"","Relace vypršela a není k dispozici obnovovací token."); return }
        authRequest("token?grant_type=refresh_token",JSONObject().put("refresh_token",refresh)){ok,json,error->
            if(!ok){ callback(false,"",error.ifBlank{"Relace vypršela. Přihlas se prosím znovu."}); return@authRequest }
            val user=json.optJSONObject("user")
            val access=json.optString("access_token")
            val newRefresh=json.optString("refresh_token",refresh)
            if(user==null || access.isBlank()){ callback(false,"","Supabase nevrátil nový přístupový token."); return@authRequest }
            val email=user.optString("email",prefs.getString("supabase_email","").orEmpty())
            val account=IcqAccount(user.optString("id",prefs.getString("supabase_user_id","").orEmpty()),prefs.getString("uin","").orEmpty(),prefs.getString("name","ICQ User") ?: "ICQ User",access,newRefresh,email)
            saveSession(account)
            callback(true,access,"")
        }
    }

    private fun currentAccess()=prefs.getString("supabase_access_token","")?: ""
    private fun baseHeaders(access:String)=Headers.Builder().add("apikey",PUBLISHABLE_KEY).add("Authorization","Bearer $access").add("Content-Type","application/json").add("Accept","application/json").build()
    private fun authRequest(path:String,body:JSONObject,callback:(Boolean,JSONObject,String)->Unit){val req=Request.Builder().url("$BASE_URL/auth/v1/$path").post(body.toString().toRequestBody("application/json".toMediaType())).headers(Headers.Builder().add("apikey",PUBLISHABLE_KEY).add("Content-Type","application/json").add("Accept","application/json").build()).build();http.newCall(req).enqueue(object:Callback{override fun onFailure(c:Call,e:java.io.IOException) { main.post { callback(false,JSONObject(),e.message?:"Síťová chyba.") } };override fun onResponse(c:Call,r:Response){val t=r.body?.string().orEmpty();val code=r.code;r.close();val j=try{JSONObject(t)}catch(_:Exception){JSONObject()};main.post{if(code in 200..299)callback(true,j,"")else callback(false,j,j.optString("msg",j.optString("message","Server vrátil chybu $code.")))}}})}
    private fun getJson(url:String,access:String,retry:Boolean=true,callback:(Boolean,Any,String)->Unit){
        http.newCall(Request.Builder().url(url).get().headers(baseHeaders(access)).build()).enqueue(object:Callback{
            override fun onFailure(c:Call,e:java.io.IOException){ main.post{callback(false,JSONArray(),e.message?:"Síťová chyba.")} }
            override fun onResponse(c:Call,r:Response){
                val t=r.body?.string().orEmpty(); val code=r.code; r.close()
                if(code==401 && retry && prefs.getString("supabase_refresh_token","").orEmpty().isNotBlank()){
                    refreshAccessToken { ok,newAccess,error ->
                        if(ok && newAccess.isNotBlank()) getJson(url,newAccess,false,callback)
                        else callback(false,JSONArray(),error.ifBlank{"Relace vypršela. Přihlas se prosím znovu."})
                    }; return
                }
                val j:Any=try{if(t.trim().startsWith("["))JSONArray(t)else JSONObject(t)}catch(_:Exception){JSONArray()}
                main.post{callback(code in 200..299,j,if(code in 200..299)"" else (j as? JSONObject)?.optString("message","Server vrátil chybu $code.")?:"Server vrátil chybu $code.")}
            }
        })
    }
    private fun postJson(url:String,body:JSONObject,access:String,retry:Boolean=true,callback:(Boolean,JSONObject,String)->Unit){
        http.newCall(Request.Builder().url(url).post(body.toString().toRequestBody("application/json".toMediaType())).headers(baseHeaders(access)).addHeader("Prefer","return=representation").build()).enqueue(object:Callback{
            override fun onFailure(c:Call,e:java.io.IOException){ main.post{callback(false,JSONObject(),e.message?:"Síťová chyba.")} }
            override fun onResponse(c:Call,r:Response){
                val t=r.body?.string().orEmpty(); val code=r.code; r.close()
                if(code==401 && retry && prefs.getString("supabase_refresh_token","").orEmpty().isNotBlank()){
                    refreshAccessToken { ok,newAccess,error ->
                        if(ok && newAccess.isNotBlank()) postJson(url,body,newAccess,false,callback)
                        else callback(false,JSONObject(),error.ifBlank{"Relace vypršela. Přihlas se prosím znovu."})
                    }; return
                }
                val j=try{if(t.trim().startsWith("["))JSONObject().put("data",JSONArray(t))else JSONObject(t)}catch(_:Exception){JSONObject()}
                main.post{callback(code in 200..299,j,if(code in 200..299)"" else j.optString("message","Server vrátil chybu $code."))}
            }
        })
    }
    private fun patchJson(url:String,body:JSONObject,access:String,retry:Boolean=true,callback:(Boolean,JSONObject,String)->Unit){
        http.newCall(Request.Builder().url(url).patch(body.toString().toRequestBody("application/json".toMediaType())).headers(baseHeaders(access)).addHeader("Prefer","return=minimal").build()).enqueue(object:Callback{
            override fun onFailure(c:Call,e:java.io.IOException){ main.post{callback(false,JSONObject(),e.message?:"Síťová chyba.")} }
            override fun onResponse(c:Call,r:Response){
                val code=r.code; r.close()
                if(code==401 && retry && prefs.getString("supabase_refresh_token","").orEmpty().isNotBlank()){
                    refreshAccessToken { ok,newAccess,error ->
                        if(ok && newAccess.isNotBlank()) patchJson(url,body,newAccess,false,callback)
                        else callback(false,JSONObject(),error.ifBlank{"Relace vypršela. Přihlas se prosím znovu."})
                    }; return
                }
                main.post{callback(code in 200..299,JSONObject(),if(code in 200..299)"" else "Server vrátil chybu $code.")}
            }
        })
    }
}
