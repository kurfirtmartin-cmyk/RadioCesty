package cz.radiocesty;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.location.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.text.*;
import java.util.*;

public class MainActivity extends Activity {
    final int BG=Color.rgb(7,10,14), CARD=Color.argb(220,18,23,29), TEXT=Color.rgb(247,249,250),
            MUTED=Color.rgb(158,169,180), ACC=Color.rgb(65,224,190), WHITE=Color.WHITE;
    LinearLayout root, content, nav;
    TextView title, clock, location, temp, detail;
    MediaPlayer player;
    boolean playing=false, webOpen=false;
    int station=0;
    double lat=49.83, lon=18.29;
    String current="DOMŮ";
    LocationManager lm; LocationListener listener;
    final String[] names={"KISS","BLANÍK","HEY rádio"};
    final String[] subs={"Nejlepší hity","Česká muzika","The Power Of Rock!"};
    final String[] urls={
        "https://icecast1.play.cz/kissdelta128.mp3",
        "https://playerservices.streamtheworld.com/api/livestream-redirect/RADIO_BLANIK_128.mp3",
        "http://icecast3.play.cz/hey-radio128.mp3"
    };

    TextView tv(String s,float z,int c){ TextView t=new TextView(this); t.setText(s); t.setTextSize(z); t.setTextColor(c); return t; }
    GradientDrawable bg(int color,float radius){ GradientDrawable g=new GradientDrawable(); g.setColor(color); g.setCornerRadius(radius); return g; }
    LinearLayout card(){
        LinearLayout x=new LinearLayout(this); x.setOrientation(LinearLayout.VERTICAL); x.setPadding(22,20,22,20);
        x.setBackground(bg(CARD,30)); LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.setMargins(0,8,0,8); x.setLayoutParams(p); return x;
    }
    Button action(String s, View.OnClickListener l){
        Button b=new Button(this); b.setText(s); b.setTextColor(TEXT); b.setTextSize(15); b.setAllCaps(false); b.setMinHeight(58);
        b.setBackground(bg(Color.argb(255,31,40,47),24)); b.setOnClickListener(l); return b;
    }
    TextView label(String s){ TextView t=tv(s,13,MUTED); t.setLetterSpacing(.04f); return t; }
    void addTitle(LinearLayout x,String h,String sub){
        TextView a=tv(h,25,TEXT); a.setTypeface(null,1); x.addView(a);
        TextView d=tv(sub,14,MUTED); d.setPadding(0,4,0,10); x.addView(d);
    }

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG);
        shell(); home(); startLocation(); tick();
    }

    void shell(){
        root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(bg(BG,0));
        LinearLayout head=new LinearLayout(this); head.setGravity(Gravity.CENTER_VERTICAL); head.setPadding(22,18,22,12);
        LinearLayout hs=new LinearLayout(this); hs.setOrientation(LinearLayout.VERTICAL);
        title=tv("DOMŮ",27,TEXT); title.setTypeface(null,1); hs.addView(title);
        clock=tv("00:00",12,ACC); hs.addView(clock);
        head.addView(hs,new LinearLayout.LayoutParams(0,-2,1));
        TextView brand=tv("KJ",20,ACC); brand.setTypeface(null,1); head.addView(brand);
        root.addView(head);

        nav=new LinearLayout(this); nav.setPadding(16,2,16,12); nav.setGravity(Gravity.CENTER_VERTICAL);
        String[] q={"Domů","Rádio","Doprava","Počasí","Palivo","Více"};
        View.OnClickListener[] ls={v->home(),v->radio(),v->transport(),v->weather(),v->fuel(),v->more()};
        for(int i=0;i<q.length;i++){
            TextView t=tv(q[i],16,TEXT); t.setGravity(Gravity.CENTER); t.setPadding(18,12,18,12);
            t.setBackground(bg(Color.argb(255,24,31,38),22)); t.setOnClickListener(ls[i]);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,58,1); p.setMargins(3,0,3,0); nav.addView(t,p);
        }
        root.addView(nav);

        ScrollView scroll=new ScrollView(this);
        content=new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL); content.setPadding(16,0,16,34);
        scroll.addView(content); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root); webOpen=false;
    }

    void clear(String s){ content.removeAllViews(); title.setText(s); current=s; }

    void home(){
        if(content==null) shell(); clear("DOMŮ");
        LinearLayout hero=card();
        TextView over=label("KJ NA CESTÁCH"); hero.addView(over);
        location=tv("Zjišťuji polohu…",20,TEXT); location.setTypeface(null,1); hero.addView(location);
        temp=tv("— °C",48,TEXT); temp.setTypeface(null,1); hero.addView(temp);
        detail=tv("Počasí se načítá…",14,MUTED); hero.addView(detail);
        Button go=action("NAVIGOVAT  →",v->transport()); go.setTextSize(17); hero.addView(go); content.addView(hero);

        LinearLayout route=card(); addTitle(route,"Moje cesta","Rychlý start bez ukládání míst");
        TextView from=tv("📍  Moje poloha",18,TEXT); route.addView(from);
        TextView to=tv("⌕  Zadej cíl v Mapách",18,MUTED); to.setPadding(0,8,0,12); route.addView(to);
        route.addView(action("Otevřít navigaci",v->searchMap("Ostrava"))); content.addView(route);

        radioMini(); transportMini(); todayCard();
    }

    void radioMini(){
        LinearLayout r=card(); addTitle(r,"RÁDIO","Velký přehrávač • hraje i při běžném používání aplikace");
        TextView n=tv(names[station],34,TEXT); n.setTypeface(null,1); r.addView(n);
        r.addView(tv(subs[station],15,MUTED));
        LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(0,14,0,0);
        Button play=action(playing?"❚❚  PAUZA":"▶  PŘEHRÁT",v->toggle()); play.setTextSize(18);
        row.addView(play,new LinearLayout.LayoutParams(0,66,2));
        Button next=action("DALŠÍ  ›",v->{station=(station+1)%3; radioMiniRefresh();}); next.setTextSize(14);
        LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(0,66,1); np.setMargins(8,0,0,0); row.addView(next,np);
        r.addView(row); content.addView(r);
    }
    void radioMiniRefresh(){ home(); }
    void radio(){
        clear("RÁDIO");
        LinearLayout p=card(); addTitle(p,"RÁDIO","Velký přehrávač");
        TextView n=tv(names[station],48,TEXT); n.setTypeface(null,1); p.addView(n);
        p.addView(tv(subs[station],16,MUTED));
        TextView state=tv(playing?"● HRAJE":"○ PŘIPRAVENO",14,playing?ACC:MUTED); state.setPadding(0,12,0,14); p.addView(state);
        Button play=action(playing?"❚❚  ZASTAVIT":"▶  PŘEHRÁT RÁDIO",v->toggle()); play.setTextSize(20); p.addView(play);
        content.addView(p);
        LinearLayout s=card(); addTitle(s,"STANICE","Vyber rádio");
        for(int i=0;i<3;i++){ final int x=i; Button b=action((i==station?"✓  ":"")+names[i]+"  •  "+subs[i],v->{station=x; if(playing) {stop(); toggle();} radio();}); s.addView(b); }
        content.addView(s);
    }

    void transportMini(){
        LinearLayout d=card(); addTitle(d,"DOPRAVA","Ostrava a cesta dál");
        d.addView(action("Živé odjezdy DPO",v->liveDpo()));
        d.addView(action("Mapa vozidel DPO",v->web("https://dashboard.dpo.cz/apps/vehicles")));
        d.addView(action("Spojení A → B",v->transport()));
        content.addView(d);
    }
    void transport(){
        clear("DOPRAVA");
        LinearLayout a=card(); addTitle(a,"DPO OSTRAVA","Živá data z oficiálního dashboardu");
        a.addView(action("Živé odjezdy",v->liveDpo()));
        a.addView(action("Mapa vozidel v reálném čase",v->web("https://dashboard.dpo.cz/apps/vehicles")));
        a.addView(action("Vyhledat spojení",v->web("https://dashboard.dpo.cz/apps/itinerary")));
        a.addView(action("DPO online",v->web("https://dashboard.dpo.cz/"))); content.addView(a);
        LinearLayout b=card(); addTitle(b,"VLAKY","České dráhy"); b.addView(action("Vyhledat spojení ČD",v->web("https://www.cd.cz/spojeni-a-jizdenka/"))); content.addView(b);
    }

    void fuel(){
        clear("PALIVO");
        LinearLayout h=card(); addTitle(h,"CENY PALIV","Pumpdroid přímo uvnitř KJ Na Cestách");
        TextView info=tv("Ceny a čerpací stanice se zobrazí přímo v aplikaci. Není potřeba přepínat do jiné aplikace.",15,TEXT);
        info.setPadding(0,0,0,12); h.addView(info);
        h.addView(action("⛽ OTEVŘÍT CENY PALIV",v->pumpdroid()));
        content.addView(h);
        LinearLayout note=card(); addTitle(note,"PROČ TAKTO","Bez vymyšleného API");
        note.addView(tv("Pumpdroid veřejně popisuje svou databázi cen, ale nenašel jsem veřejné API pro přímé napojení třetí aplikace. Proto V7 používá jeho webový panel vložený přímo do aplikace místo falešného nebo neověřeného API.",14,MUTED));
        content.addView(note);
    }

    void pumpdroid(){
        webOpen=true;
        WebView w=new WebView(this); w.setBackgroundColor(BG);
        WebSettings s=w.getSettings(); s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setDatabaseEnabled(true);
        s.setLoadWithOverviewMode(true); s.setUseWideViewPort(true);
        w.setWebChromeClient(new WebChromeClient(){
            @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb){ cb.invoke(origin,true,false); }
        });
        w.setWebViewClient(new WebViewClient());
        w.loadUrl("https://www.pumpdroid.com/");
        setContentView(w);
    }

    void weather(){
        clear("POČASÍ");
        LinearLayout p=card(); addTitle(p,"POČASÍ","Pozadí aplikace se přizpůsobí počasí");
        TextView where=tv("Moje GPS / výběr regionu",18,TEXT); p.addView(where);
        p.addView(action("Použít moji GPS polohu",v->{startLocation();weatherFetch(lat,lon,null);}));
        content.addView(p);
        LinearLayout rg=card(); addTitle(rg,"REGIONY","Rychlá změna");
        String[][] regs={{"Ostrava","49.8209","18.2625"},{"Vsetín","49.3387","17.9962"},{"Zlín","49.2265","17.6697"},{"Frýdek-Místek","49.6835","18.3478"},{"Nový Jičín","49.5944","18.0103"},{"Opava","49.9387","17.9026"},{"Těrlicko","49.7518","18.4828"}};
        for(String[] rr:regs){final String n=rr[0]; final double la=Double.parseDouble(rr[1]),lo=Double.parseDouble(rr[2]); rg.addView(action(n,v->{lat=la;lon=lo;where.setText(n);weatherFetch(lat,lon,null);}));}
        content.addView(rg);
        LinearLayout now=card(); addTitle(now,"AKTUÁLNĚ","Vybrané místo");
        temp=tv("— °C",48,TEXT); temp.setTypeface(null,1); now.addView(temp);
        detail=tv("Načítám…",15,MUTED); now.addView(detail); content.addView(now);
        LinearLayout hr=card(); addTitle(hr,"DALŠÍ HODINY","Teplota a déšť");
        hr.addView(tv("Načítám hodinovou předpověď…",14,MUTED)); content.addView(hr);
        weatherFetch(lat,lon,null);
    }

    void todayCard(){
        LinearLayout t=card(); addTitle(t,"DNES","Co je důležité na cestě");
        t.addView(tv("🌦  Počasí •  🚗 Doprava •  ⛽ Palivo •  📻 Rádio",15,TEXT));
        content.addView(t);
    }

    void more(){
        clear("VÍCE");
        LinearLayout a=card(); addTitle(a,"NA CESTĚ","Praktické nástroje");
        a.addView(action("Mapa",v->map())); a.addView(action("Čerpací stanice",v->fuel()));
        a.addView(action("Parkování",v->searchMap("parkování"))); a.addView(action("Autoservis",v->searchMap("autoservis")));
        content.addView(a);
        LinearLayout b=card(); addTitle(b,"KJ NA CESTÁCH","V7");
        b.addView(tv("Jedna aplikace pro rádio, počasí, DPO, cestu a palivo.",15,MUTED)); content.addView(b);
    }

    void toggle(){
        if(playing){stop();return;}
        try{
            player=new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).setUsage(AudioAttributes.USAGE_MEDIA).build());
            player.setDataSource(urls[station]);
            player.setOnPreparedListener(m->{m.start();playing=true;refreshPage();});
            player.setOnErrorListener((m,w,e)->{playing=false;Toast.makeText(this,"Stream se nepodařilo načíst.",Toast.LENGTH_LONG).show();return true;});
            player.prepareAsync();
        }catch(Exception e){Toast.makeText(this,"Chyba rádia.",Toast.LENGTH_LONG).show();}
    }
    void stop(){try{if(player!=null){player.stop();player.release();}}catch(Exception e){} player=null;playing=false;refreshPage();}
    void refreshPage(){if("RÁDIO".equals(current))radio(); else if("DOMŮ".equals(current))home();}

    void startLocation(){
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},55); return;
        }
        lm=(LocationManager)getSystemService(LOCATION_SERVICE);
        try{
            Location x=lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            if(x==null)x=lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if(x!=null)applyLocation(x);
            listener=new LocationListener(){public void onLocationChanged(Location l){applyLocation(l);}};
            lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER,10000,100,listener);
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER,10000,50,listener);
        }catch(Exception ignored){}
    }
    void applyLocation(Location x){
        lat=x.getLatitude(); lon=x.getLongitude();
        if(location!=null) location.setText(String.format(Locale.US,"Moje poloha  •  %.4f, %.4f",lat,lon));
        if(current.equals("DOMŮ")) weatherFetch(lat,lon,null);
    }

    void weatherFetch(double la,double lo,TextView unused){
        new Thread(()->{
            try{
                String u="https://api.open-meteo.com/v1/forecast?latitude="+la+"&longitude="+lo+
                    "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,relative_humidity_2m,surface_pressure"+
                    "&hourly=temperature_2m,precipitation_probability,weather_code&forecast_days=2&timezone=auto";
                HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection(); c.setConnectTimeout(8000); c.setReadTimeout(8000);
                BufferedReader br=new BufferedReader(new InputStreamReader(c.getInputStream())); StringBuilder sb=new StringBuilder(); String z;
                while((z=br.readLine())!=null)sb.append(z);
                JSONObject o=new JSONObject(sb.toString()), cur=o.getJSONObject("current"), hr=o.getJSONObject("hourly");
                double t=cur.getDouble("temperature_2m"), ap=cur.getDouble("apparent_temperature"), wind=cur.getDouble("wind_speed_10m");
                int hu=cur.getInt("relative_humidity_2m"), code=cur.getInt("weather_code");
                String d=desc(code)+"  •  pocit "+String.format(Locale.US,"%.1f °C\nVítr %.0f km/h  •  Vlhkost %d %%",ap,wind,hu);
                JSONArray times=hr.getJSONArray("time"), temps=hr.getJSONArray("temperature_2m"), rain=hr.getJSONArray("precipitation_probability");
                StringBuilder hs=new StringBuilder();
                int shown=0;
                for(int i=0;i<times.length()&&shown<10;i++){
                    String tm=times.getString(i);
                    if(tm.length()>=13){hs.append(tm.substring(11,16)).append("  ").append(String.format(Locale.US,"%.0f°",temps.getDouble(i))).append("  💧").append(rain.getInt(i)).append("%\n");shown++;}
                }
                runOnUiThread(()->{
                    if(temp!=null)temp.setText(String.format(Locale.US,"%.1f °C",t));
                    if(detail!=null)detail.setText(d);
                });
                setWeatherMood(code);
            }catch(Exception e){
                runOnUiThread(()->{if(detail!=null)detail.setText("Počasí se nepodařilo načíst.");});
            }
        }).start();
    }
    void setWeatherMood(int code){
        int c1,c2;
        if(code>=95){c1=Color.rgb(20,25,35);c2=Color.rgb(52,42,18);}
        else if(code>=51){c1=Color.rgb(18,28,34);c2=Color.rgb(20,48,54);}
        else if(code<=3){c1=Color.rgb(18,27,34);c2=Color.rgb(12,48,48);}
        else {c1=Color.rgb(15,21,28);c2=Color.rgb(25,34,40);}
        runOnUiThread(()->root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{c1,c2,BG})));
    }
    String desc(int c){if(c==0)return"Jasno";if(c<=3)return"Polojasno";if(c<=48)return"Mlha";if(c<=67)return"Déšť";if(c<=77)return"Sníh";if(c<=82)return"Přeháňky";if(c>=95)return"Bouřka";return"Proměnlivo";}

    void liveDpo(){web("https://dashboard.dpo.cz/apps/departures");}
    void web(String u){
        webOpen=true; WebView w=new WebView(this); w.setBackgroundColor(BG);
        WebSettings s=w.getSettings(); s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setLoadWithOverviewMode(true); s.setUseWideViewPort(true);
        w.setWebViewClient(new WebViewClient()); w.loadUrl(u); setContentView(w);
    }
    void map(){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("geo:"+lat+","+lon+"?q="+lat+","+lon)));}catch(Exception ignored){}}
    void searchMap(String q){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("geo:0,0?q="+Uri.encode(q))));}catch(Exception ignored){}}
    void tick(){new Handler().post(new Runnable(){public void run(){if(clock!=null)clock.setText(new SimpleDateFormat("HH:mm",Locale.getDefault()).format(new Date()));new Handler().postDelayed(this,30000);}});}

    @Override public void onBackPressed(){
        if(webOpen){shell();home();return;}
        if(!"DOMŮ".equals(current)){home();return;}
        super.onBackPressed();
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==55)startLocation();}
    @Override protected void onDestroy(){
        try{if(lm!=null&&listener!=null)lm.removeUpdates(listener);}catch(Exception ignored){}
        if(player!=null){try{player.stop();}catch(Exception ignored){}player.release();}
        super.onDestroy();
    }
}