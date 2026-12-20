package cz.radiocesty;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.location.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.util.*;

public class MainActivity extends Activity {
    final int BG=Color.rgb(8,17,31), CARD=Color.rgb(16,29,48), CARD2=Color.rgb(20,36,58), TEXT=Color.rgb(245,248,255), MUTED=Color.rgb(154,170,194), GREEN=Color.rgb(73,227,154);
    LinearLayout content; TextView title,location,temp,status; MediaPlayer player; boolean playing=false;

    TextView tv(String s,float z,int c){TextView t=new TextView(this);t.setText(s);t.setTextSize(z);t.setTextColor(c);return t;}
    GradientDrawableEx bg(int c){return new GradientDrawableEx(c,22);}
    @Override public void onCreate(Bundle b){super.onCreate(b);shell();home();locate();}
    void shell(){
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);
        LinearLayout head=new LinearLayout(this);head.setPadding(22,18,22,12);head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout ts=new LinearLayout(this);ts.setOrientation(LinearLayout.VERTICAL);
        title=tv("RADIO & CESTY",24,TEXT);ts.addView(title);ts.addView(tv("Ostrava • rádio • počasí • doprava",12,MUTED));
        head.addView(ts,new LinearLayout.LayoutParams(0,-2,1));head.addView(tv("●",20,GREEN));root.addView(head);
        ScrollView sv=new ScrollView(this);content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(18,4,18,90);sv.addView(content);root.addView(sv,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout nav=new LinearLayout(this);nav.setGravity(Gravity.CENTER);nav.setPadding(8,8,8,8);nav.setBackgroundColor(Color.rgb(10,21,36));
        nav.addView(nav("⌂\nDomů",v->home()),new LinearLayout.LayoutParams(0,64,1));nav.addView(nav("♫\nRádio",v->radio()),new LinearLayout.LayoutParams(0,64,1));nav.addView(nav("🚋\nDoprava",v->transport()),new LinearLayout.LayoutParams(0,64,1));nav.addView(nav("☁\nPočasí",v->weather()),new LinearLayout.LayoutParams(0,64,1));
        root.addView(nav);setContentView(root);
    }
    View nav(String s,View.OnClickListener l){TextView t=tv(s,12,TEXT);t.setGravity(Gravity.CENTER);t.setOnClickListener(l);return t;}
    void clear(String s){content.removeAllViews();title.setText(s);}
    LinearLayout card(String h,String b){LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setPadding(18,16,18,16);c.setBackground(bg(CARD));TextView a=tv(h,18,TEXT);a.setTypeface(null,1);TextView d=tv(b,14,MUTED);d.setPadding(0,7,0,0);c.addView(a);c.addView(d);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,7,0,7);c.setLayoutParams(p);return c;}
    Button act(String s,View.OnClickListener l){Button b=new Button(this);b.setText(s);b.setTextColor(TEXT);b.setTextSize(13);b.setAllCaps(false);b.setOnClickListener(l);b.setBackground(bg(CARD2));return b;}
    void home(){clear("RADIO & CESTY");LinearLayout a=card("📍 Aktuální poloha","Zjišťuji polohu telefonu…");location=(TextView)a.getChildAt(1);content.addView(a);LinearLayout w=card("☀ Počasí","Načítám aktuální počasí…");temp=(TextView)w.getChildAt(1);content.addView(w);LinearLayout r=card("♫ Radiožurnál","Český rozhlas online");status=tv("Připraveno",13,MUTED);r.addView(status);content.addView(r);content.addView(act("▶  Spustit / zastavit rádio",v->toggle()));content.addView(act("🚋  Ostrava – jízdní řády DPO",v->transport()));content.addView(act("🚆  Vlaky – ČD",v->web("https://www.cd.cz/spojeni-a-jizdenka/")));content.addView(act("🗺  Otevřít polohu v mapě",v->map()));}
    void radio(){clear("RÁDIO");content.addView(card("🎧 Radiožurnál","Živé vysílání Českého rozhlasu"));content.addView(act(playing?"■  Zastavit":"▶  Přehrát",v->toggle()));}
    void transport(){clear("DOPRAVA");content.addView(card("🚋 Ostrava MHD","Oficiální jízdní řády DPO – tramvaje, autobusy a trolejbusy."));content.addView(act("📋  Otevřít jízdní řády DPO",v->web("https://www.dpo.cz/jizdni-rady/dalsi-jr.html")));content.addView(card("🚆 Vlaky ČD","Vyhledání spojení a jízdní řády Českých drah."));content.addView(act("🔎  Vyhledat vlakové spojení",v->web("https://www.cd.cz/spojeni-a-jizdenka/")));}
    void weather(){clear("POČASÍ");content.addView(card("☁ Aktuálně","Používám GPS telefonu a službu Open-Meteo."));content.addView(act("↻  Obnovit počasí",v->locate()));}
    void toggle(){if(playing){try{player.stop();player.release();}catch(Exception e){}player=null;playing=false;radio();return;}try{player=new MediaPlayer();player.setAudioAttributes(new AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).setUsage(AudioAttributes.USAGE_MEDIA).build());player.setDataSource("https://rozhlas.stream/radiozurnal_aac_128.aac");player.setOnPreparedListener(m->{m.start();playing=true;radio();});player.setOnErrorListener((m,w,e)->{playing=false;Toast.makeText(this,"Stream se nepodařilo načíst.",Toast.LENGTH_LONG).show();return true;});player.prepareAsync();Toast.makeText(this,"Připojuji rádio…",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"Chyba rádia.",Toast.LENGTH_LONG).show();}}
    void locate(){if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},55);return;}LocationManager lm=(LocationManager)getSystemService(LOCATION_SERVICE);Location x=null;try{for(String p:new String[]{LocationManager.GPS_PROVIDER,LocationManager.NETWORK_PROVIDER}){Location q=lm.getLastKnownLocation(p);if(q!=null&&(x==null||q.getTime()>x.getTime()))x=q;}}catch(Exception e){}if(x!=null){double la=x.getLatitude(),lo=x.getLongitude();if(location!=null)location.setText(String.format(Locale.US,"%.5f, %.5f",la,lo));weatherFetch(la,lo);}else if(location!=null)location.setText("Poloha zatím není dostupná – zapni GPS.");}
    void weatherFetch(double la,double lo){new Thread(()->{try{URL u=new URL("https://api.open-meteo.com/v1/forecast?latitude="+la+"&longitude="+lo+"&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m&timezone=auto");HttpURLConnection c=(HttpURLConnection)u.openConnection();c.setConnectTimeout(7000);c.setReadTimeout(7000);BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream()));StringBuilder s=new StringBuilder();String z;while((z=r.readLine())!=null)s.append(z);JSONObject o=new JSONObject(s.toString()).getJSONObject("current");double t=o.getDouble("temperature_2m"),f=o.getDouble("apparent_temperature"),v=o.getDouble("wind_speed_10m");int code=o.getInt("weather_code");runOnUiThread(()->{if(temp!=null)temp.setText(String.format(Locale.US,"%.1f °C • pocitově %.1f °C\n%s • vítr %.0f km/h",t,f,desc(code),v));});}catch(Exception e){runOnUiThread(()->{if(temp!=null)temp.setText("Počasí se nepodařilo načíst.");});}}).start();}
    String desc(int c){if(c==0)return"Jasno";if(c<=3)return"Polojasno / oblačno";if(c<=48)return"Mlha";if(c<=67)return"Déšť";if(c<=77)return"Sníh";if(c<=82)return"Přeháňky";if(c>=95)return"Bouřka";return"Proměnlivé počasí";}
    void web(String u){WebView w=new WebView(this);WebSettings s=w.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);w.setWebViewClient(new WebViewClient());w.loadUrl(u);setContentView(w);}
    void map(){try{LocationManager lm=(LocationManager)getSystemService(LOCATION_SERVICE);Location x=lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);if(x==null)x=lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);if(x!=null){String q=x.getLatitude()+","+x.getLongitude();startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("geo:"+q+"?q="+q+"(Moje%20poloha)")));}else Toast.makeText(this,"Poloha není dostupná.",Toast.LENGTH_SHORT).show();}catch(Exception e){}}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==55)locate();}
    @Override protected void onDestroy(){if(player!=null){try{player.stop();}catch(Exception e){}player.release();}super.onDestroy();}
    static class GradientDrawableEx extends android.graphics.drawable.GradientDrawable{GradientDrawableEx(int c,int r){setColor(c);setCornerRadius(r);}}
}