using System.Net.Http;
using System.Net.Http.Headers;
using System.Text;
using System.Text.Json;

namespace ICQMessengerWindows;
public sealed class SupabaseClient{
 const string BaseUrl="https://zzqkqwrbrxfhpkqhuvjl.supabase.co";
 const string Key="sb_publishable_guzXR064AmDrIF1Qwlb3DA_SFHT02KB";
 readonly HttpClient http=new(); string token="";
 public async Task<IcqAccount> SignInAsync(string email,string password){
  using var req=new HttpRequestMessage(HttpMethod.Post,$"{BaseUrl}/auth/v1/token?grant_type=password");
  req.Headers.Add("apikey",Key);
  req.Content=new StringContent(JsonSerializer.Serialize(new{email,password}),Encoding.UTF8,"application/json");
  using var r=await http.SendAsync(req);
  var t=await r.Content.ReadAsStringAsync();if(!r.IsSuccessStatusCode)throw new Exception("Přihlášení selhalo: "+t);
  using var j=JsonDocument.Parse(t);var root=j.RootElement;token=root.GetProperty("access_token").GetString()??"";
  var uid=root.GetProperty("user").GetProperty("id").GetString()??"";
  var p=await GetAsync($"/rest/v1/profiles?select=user_id,uin,nickname,last_seen&user_id=eq.{uid}&limit=1");
  if(p.RootElement.GetArrayLength()==0)throw new Exception("Profil ICQ nebyl nalezen.");
  var x=p.RootElement[0];
  return new IcqAccount{UserId=uid,Uin=x.GetProperty("uin").ToString(),Nickname=x.GetProperty("nickname").GetString()??"ICQ User",AccessToken=token,RefreshToken=root.TryGetProperty("refresh_token",out var rt)?rt.GetString()??"":""};
 }
 public async Task<List<Contact>> LoadContactsAsync(IcqAccount a){
  var c=await GetAsync($"/rest/v1/contacts?select=contact_user_id&user_id=eq.{a.UserId}");
  var list=new List<Contact>();
  foreach(var x in c.RootElement.EnumerateArray()){
   var id=x.GetProperty("contact_user_id").GetString()??"";
   var p=await GetAsync($"/rest/v1/profiles?select=user_id,uin,nickname,last_seen&user_id=eq.{id}&limit=1");
   if(p.RootElement.GetArrayLength()>0){
    var q=p.RootElement[0];
    list.Add(new Contact(id,q.GetProperty("uin").ToString(),q.GetProperty("nickname").GetString()??"ICQ User",q.TryGetProperty("last_seen",out var ls)&&ls.ValueKind!=JsonValueKind.Null?"Online":"Offline"));
   }
  }
  return list;
 }
 public async Task AddContactAsync(IcqAccount a,string uin){
  var p=await GetAsync($"/rest/v1/profiles?select=user_id&uin=eq.{Uri.EscapeDataString(uin)}&limit=1");
  if(p.RootElement.GetArrayLength()==0)throw new Exception("UIN nebylo nalezeno.");
  var id=p.RootElement[0].GetProperty("user_id").GetString()??"";
  if(id==a.UserId)throw new Exception("Nemůžeš přidat sám sebe.");
  using var r=await SendAsync(HttpMethod.Post,"/rest/v1/contacts",JsonSerializer.Serialize(new{user_id=a.UserId,contact_user_id=id}));
  if(!r.IsSuccessStatusCode)throw new Exception("Kontakt se nepodařilo přidat: "+await r.Content.ReadAsStringAsync());
 }
 public async Task<List<MessageItem>> LoadMessagesAsync(IcqAccount a,string other,int limit=50,int offset=0){
  var p=await GetAsync($"/rest/v1/messages?select=id,sender_id,receiver_id,body,created_at&or=(and(sender_id.eq.{a.UserId},receiver_id.eq.{other}),and(sender_id.eq.{other},receiver_id.eq.{a.UserId}))&order=created_at.desc&limit={limit}&offset={offset}");
  var list=new List<MessageItem>();
  foreach(var x in p.RootElement.EnumerateArray()){
    DateTime.TryParse(x.GetProperty("created_at").GetString(),out var created);
    list.Add(new MessageItem(x.GetProperty("id").ToString(),x.GetProperty("sender_id").GetString()??"",x.GetProperty("body").GetString()??"",created));
  }
  list.Reverse();
  return list;
 }
 public async Task SendMessageAsync(IcqAccount a,string other,string text){
  using var r=await SendAsync(HttpMethod.Post,"/rest/v1/messages",JsonSerializer.Serialize(new{sender_id=a.UserId,receiver_id=other,body=text}));
  if(!r.IsSuccessStatusCode)throw new Exception("Zprávu se nepodařilo odeslat: "+await r.Content.ReadAsStringAsync());
 }
 public async Task<int> DeleteConversationAsync(IcqAccount a,string other){
  using var r=await SendAsync(HttpMethod.Post,"/rest/v1/rpc/delete_conversation",JsonSerializer.Serialize(new{p_other_user_id=other}));
  var body=await r.Content.ReadAsStringAsync();
  if(!r.IsSuccessStatusCode)throw new Exception("Konverzaci se nepodařilo smazat: "+body);
  return int.TryParse(body,out var n)?n:0;
 }
 public async Task UpdateLastSeenAsync(string userId,bool online){
  var json=online
    ? JsonSerializer.Serialize(new{last_seen=DateTime.UtcNow.ToString("O")})
    : JsonSerializer.Serialize(new{last_seen=(string?)null});
  using var r=await SendAsync(HttpMethod.Patch,$"/rest/v1/profiles?user_id=eq.{userId}",json);
  // Presence is best-effort: older database schemas may not expose last_seen for updates.
 }

 public string AccessToken => token;
 public void SignOut()=>token="";
 async Task<JsonDocument> GetAsync(string path){
  using var req=new HttpRequestMessage(HttpMethod.Get,BaseUrl+path);
  req.Headers.Authorization=new AuthenticationHeaderValue("Bearer",token);req.Headers.Add("apikey",Key);
  var r=await http.SendAsync(req);var t=await r.Content.ReadAsStringAsync();
  if(!r.IsSuccessStatusCode)throw new Exception(t);return JsonDocument.Parse(t);
 }
 async Task<HttpResponseMessage> SendAsync(HttpMethod method,string path,string json){
  var req=new HttpRequestMessage(method,BaseUrl+path);req.Headers.Authorization=new AuthenticationHeaderValue("Bearer",token);req.Headers.Add("apikey",Key);
  req.Content=new StringContent(json,Encoding.UTF8,"application/json");return await http.SendAsync(req);
 }
}