package cz.radiocesty;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Paint;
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
    final int BG=Color.rgb(9,12,16), PANEL=Color.rgb(20,25,31), PANEL2=Color.rgb(27,34,41);
    final int TEXT=Color.rgb(248,250,252), MUTED=Color.rgb(158,170,182), ACC=Color.rgb(66,221,188), ORANGE=Color.rgb(255,171,74);
    LinearLayout root, content, navGrid;
    TextView title, clock, location, temp, condition, hourly;
    MediaPlayer player;
    WeatherVisualView weatherVisual;
    boolean playing=false, webOpen=false;
    int station=0;
    double lat=49.8209, lon=18.2625;
    String current="DOMŮ";
    LocationManager lm; LocationListener listener;
    final String[] names={"KISS","BLANÍK","HEY rádio","FRESH","EVROPA 2"};
    final String[] subs={"Nejlepší hity","Česká muzika","The Power Of Rock!","POP • DANCE • ELECTRO","Hudba • Zábava • Hity"};
    final String[] urls={
        "https://icecast1.play.cz/kissdelta128.mp3",
        "https://playerservices.streamtheworld.com/api/livestream-redirect/RADIO_BLANIK_128.mp3",
        "http://icecast3.play.cz/hey-radio128.mp3",
        "https://icecast.beatzone.cz/radio/8000/128.mp3",
        "https://ice.actve.net/fm-evropa2-128"
    };

    TextView tv(String s,float z,int c){TextView t=new TextView(this);t.setText(s);t.setTextSize(z);t.setTextColor(c);t.setIncludeFontPadding(true);return t;}
    GradientDrawable box(int color,float r){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(r);return g;}
    LinearLayout panel(){LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.VERTICAL);x.setPadding(22,20,22,20);x.setBackground(box(PANEL,28));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,0,0,14);x.setLayoutParams(p);return x;}
    TextView small(String s){TextView t=tv(s,12,MUTED);t.setLetterSpacing(.08f);return t;}
    Button btn(String s,View.OnClickListener l){Button b=new Button(this);b.setText(s);b.setTextColor(TEXT);b.setTextSize(15);b.setAllCaps(false);b.setGravity(Gravity.CENTER);b.setMinHeight(62);b.setPadding(12,6,12,6);b.setBackground(box(PANEL2,20));b.setOnClickListener(l);return b;}
    void heading(LinearLayout x,String h,String sub){TextView a=tv(h,25,TEXT);a.setTypeface(null,1);a.setMaxLines(2);x.addView(a);TextView b=tv(sub,14,MUTED);b.setPadding(0,5,0,16);x.addView(b);}

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        shell();home();startLocation();tick();
    }

    void shell(){
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);head.setPadding(20,18,20,12);
        LinearLayout left=new LinearLayout(this);left.setOrientation(LinearLayout.VERTICAL);
        title=tv("DOMŮ",29,TEXT);title.setTypeface(null,1);left.addView(title);
        clock=tv("00:00",12,ACC);left.addView(clock);
        head.addView(left,new LinearLayout.LayoutParams(0,-2,1));
        TextView kj=tv("KJ\nNA CESTÁCH",14,ACC);kj.setGravity(Gravity.RIGHT);kj.setTypeface(null,1);head.addView(kj);
        root.addView(head);

        navGrid=new LinearLayout(this);navGrid.setOrientation(LinearLayout.VERTICAL);navGrid.setPadding(14,2,14,12);
        String[][] q={{"⌂","DOMŮ"},{"◉","RÁDIO"},{"↔","DOPRAVA"},{"☁","POČASÍ"},{"⛽","PALIVO"},{"⋯","VÍCE"}};
        View.OnClickListener[] ls={v->home(),v->radio(),v->transport(),v->weather(),v->fuel(),v->more()};
        for(int row=0;row<3;row++){
            LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER);
            for(int col=0;col<2;col++){int i=row*2+col;LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setGravity(Gravity.CENTER);
                TextView ic=tv(q[i][0],23,ACC);ic.setGravity(Gravity.CENTER);c.addView(ic);
                TextView tx=tv(q[i][1],13,TEXT);tx.setGravity(Gravity.CENTER);c.addView(tx);
                c.setPadding(4,8,4,8);c.setBackground(box(PANEL,20));c.setOnClickListener(ls[i]);
                LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,70,1);cp.setMargins(4,4,4,4);r.addView(c,cp);}
            navGrid.addView(r,new LinearLayout.LayoutParams(-1,78));
        }
        root.addView(navGrid);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(16,0,16,36);
        scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);webOpen=false;
    }
    void clear(String s){content.removeAllViews();title.setText(s);current=s;}

    void home(){
        if(content==null)shell();clear("DOMŮ");
        LinearLayout hero=panel();
        TextView cap=small("AKTUÁLNÍ CESTOVNÍ PANEL");hero.addView(cap);
        location=tv("📍  Zjišťuji polohu…",17,TEXT);location.setTypeface(null,1);location.setPadding(0,8,0,4);hero.addView(location);
        temp=tv("—°",54,TEXT);temp.setTypeface(null,1);hero.addView(temp);
        condition=tv("Počasí se načítá…",15,MUTED);hero.addView(condition);
        LinearLayout rr=new LinearLayout(this);rr.setPadding(0,16,0,0);
        Button nav=btn("🧭  NAVIGOVAT",v->routeDialog());rr.addView(nav,new LinearLayout.LayoutParams(0,64,1));
        Button map=btn("MAPA",v->map());LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(0,64,1);mp.setMargins(8,0,0,0);rr.addView(map,mp);
        hero.addView(rr);content.addView(hero);

        radioHome();
        travelHome();
        transportHome();
        weatherHome();
    }

    void radioHome(){
        LinearLayout p=panel();heading(p,"RÁDIO","Velký přehrávač • vybraná stanice");
        TextView n=tv(names[station],38,TEXT);n.setTypeface(null,1);n.setMaxLines(1);p.addView(n);
        TextView sub=tv(subs[station],15,MUTED);sub.setPadding(0,2,0,10);p.addView(sub);
        Button play=btn(playing?"❚❚  PAUZA":"▶  PŘEHRÁT",v->toggle());play.setTextSize(19);p.addView(play);
        LinearLayout r=new LinearLayout(this);r.setPadding(0,8,0,0);
        for(int i=0;i<names.length;i++){final int x=i;Button b=btn(names[i],v->{station=x;radioHomeRefresh();});LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,52,1);bp.setMargins(i==0?0:4,0,0,0);r.addView(b,bp);}
        p.addView(r);content.addView(p);
    }
    void radioHomeRefresh(){home();}

    void travelHome(){
        LinearLayout p=panel();heading(p,"MOJE CESTA","Start a cíl se nikam neukládají");
        LinearLayout row=new LinearLayout(this);
        EditText from=new EditText(this);from.setHint("Odkud");from.setText("Moje poloha");from.setTextColor(TEXT);from.setHintTextColor(MUTED);from.setSingleLine(true);from.setTextSize(16);from.setPadding(14,0,14,0);from.setBackground(box(PANEL2,18));
        row.addView(from,new LinearLayout.LayoutParams(0,58,1));
        EditText to=new EditText(this);to.setHint("Kam");to.setTextColor(TEXT);to.setHintTextColor(MUTED);to.setSingleLine(true);to.setTextSize(16);to.setPadding(14,0,14,0);to.setBackground(box(PANEL2,18));
        LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(0,58,1);tp.setMargins(8,0,0,0);row.addView(to,tp);p.addView(row);
        Button go=btn("VYHLEDAT TRASU",v->{String q=to.getText().toString().trim();if(q.isEmpty())q="Ostrava";searchMap(q);});go.setPadding(8,8,8,8);p.addView(go);content.addView(p);
    }

    void transportHome(){
        LinearLayout p=panel();heading(p,"DOPRAVA","Ostrava + vlaky");
        LinearLayout r=new LinearLayout(this);
        Button a=btn("DPO\nODJEZDY",v->liveDpo());r.addView(a,new LinearLayout.LayoutParams(0,68,1));
        Button b=btn("DPO\nVOZIDLA",v->web("https://dashboard.dpo.cz/apps/vehicles"));LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,68,1);bp.setMargins(8,0,0,0);r.addView(b,bp);
        Button c=btn("ČD\nSPOJENÍ",v->web("https://www.cd.cz/spojeni-a-jizdenka/"));LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,68,1);cp.setMargins(8,0,0,0);r.addView(c,cp);
        p.addView(r);content.addView(p);
    }

    void weatherHome(){
        LinearLayout p=panel();heading(p,"POČASÍ","GPS + regiony + hodinová předpověď");
        Button w=btn("OTEVŘÍT POČASÍ",v->weather());p.addView(w);content.addView(p);
    }

    void radio(){
        clear("RÁDIO");
        LinearLayout p=panel();heading(p,"RÁDIO","Přehrávač navržený jako hlavní obrazovka");
        TextView icon=tv("◉",54,ACC);icon.setGravity(Gravity.CENTER);p.addView(icon);p.addView(new SpectrumView(this));
        TextView n=tv(names[station],50,TEXT);n.setTypeface(null,1);n.setGravity(Gravity.CENTER);n.setMaxLines(1);p.addView(n);
        TextView s=tv(subs[station],16,MUTED);s.setGravity(Gravity.CENTER);p.addView(s);
        TextView state=tv(playing?"●  HRAJE":"○  PŘIPRAVENO",14,playing?ACC:MUTED);state.setGravity(Gravity.CENTER);state.setPadding(0,12,0,14);p.addView(state);
        Button play=btn(playing?"❚❚  ZASTAVIT":"▶  PŘEHRÁT RÁDIO",v->toggle());play.setTextSize(20);play.setMinHeight(72);p.addView(play);content.addView(p);
        LinearLayout list=panel();heading(list,"STANICE","Klepni pro změnu");
        for(int i=0;i<names.length;i++){final int x=i;Button b=btn((i==station?"✓  ":"")+names[i]+"   "+subs[i],v->{station=x;if(playing){stop();toggle();}radio();});b.setMinHeight(64);list.addView(b);}
        content.addView(list);
    }

    void transport(){
        clear("DOPRAVA");
        LinearLayout p=panel();heading(p,"DPO OSTRAVA","Živá doprava");
        p.addView(btn("🚌  ŽIVÉ ODJEZDY",v->liveDpo()));
        p.addView(btn("🗺  MAPA VOZIDEL",v->web("https://dashboard.dpo.cz/apps/vehicles")));
        p.addView(btn("↔  VYHLEDAT SPOJENÍ",v->web("https://dashboard.dpo.cz/apps/itinerary")));
        p.addView(btn("DPO ONLINE",v->web("https://dashboard.dpo.cz/")));content.addView(p);
        LinearLayout c=panel();heading(c,"ČESKÉ DRÁHY","Vlaky a spojení");c.addView(btn("🚆  VYHLEDAT SPOJENÍ ČD",v->web("https://www.cd.cz/spojeni-a-jizdenka/")));content.addView(c);
    }

    void fuel(){
        clear("PALIVO");
        LinearLayout p=panel();heading(p,"CENY PALIV","Benzín • nafta • LPG • CNG");
        TextView info=tv("Vyzkoušíme mBenzin.cz — přehled benzínu, nafty, LPG a CNG a vyhledávání podle místa. Ceny se zobrazí přímo uvnitř KJ Na Cestách.",15,TEXT);info.setPadding(0,0,0,14);p.addView(info);
        p.addView(btn("⛽  BENZÍN — mBENZIN",v->fuelWeb("https://www.mbenzin.cz/Ceny-benzinu-a-nafty")));p.addView(btn("🛢  NAFTA — NEJLEVNĚJŠÍ",v->fuelWeb("https://www.mbenzin.cz/Nejlevnejsi-nafta")));p.addView(btn("🔥  LPG / CNG — CENY",v->fuelWeb("https://www.mbenzin.cz/")));
        p.addView(btn("🇨🇿  PŘEHLED CEN V ČR",v->fuelWeb("https://www.mbenzin.cz/Ceny-benzinu-a-nafty")));
        content.addView(p);
        LinearLayout p2=panel();heading(p2,"DALŠÍ MOŽNOST","Palivo.cz");
        p2.addView(btn("PALIVO.CZ — HISTORIE A REGIONY",v->fuelWeb("https://www.palivo.cz/")));content.addView(p2);
    }

    void fuelWeb(String url){web(url);}

    void weather(){
        clear("POČASÍ");
        LinearLayout p=panel();heading(p,"POČASÍ","Aktuální poloha nebo konkrétní region");
        p.addView(btn("📍  POUŽÍT GPS",v->{startLocation();weatherFetch(lat,lon);}));
        content.addView(p);
        LinearLayout rg=panel();heading(rg,"REGIONY","Moravskoslezsko a okolí");
        String[][] regs={{"Ostrava","49.8209","18.2625"},{"Vsetín","49.3387","17.9962"},{"Zlín","49.2265","17.6697"},{"Frýdek-Místek","49.6835","18.3478"},{"Nový Jičín","49.5944","18.0103"},{"Opava","49.9387","17.9026"},{"Těrlicko","49.7518","18.4828"}};
        for(String[] r:regs){final String n=r[0];final double la=Double.parseDouble(r[1]),lo=Double.parseDouble(r[2]);rg.addView(btn(n,v->weatherFetch(la,lo)));}content.addView(rg);
        LinearLayout now=panel();heading(now,"AKTUÁLNĚ","Vybrané místo");weatherVisual=new WeatherVisualView(this);now.addView(weatherVisual,new LinearLayout.LayoutParams(-1,150));
        temp=tv("—°",52,TEXT);temp.setTypeface(null,1);now.addView(temp);
        condition=tv("Načítám…",16,MUTED);now.addView(condition);content.addView(now);
        LinearLayout hp=panel();heading(hp,"DALŠÍ HODINY","Teplota • déšť");hourly=tv("Načítám hodinová data…",15,TEXT);hourly.setTypeface(null,1);hp.addView(hourly);content.addView(hp);
        weatherFetch(lat,lon);
    }

    void more(){
        clear("VÍCE");
        LinearLayout p=panel();heading(p,"NA CESTĚ","Rychlé nástroje");
        p.addView(btn("🗺  MAPA",v->map()));
        p.addView(btn("⛽  PALIVO",v->fuel()));
        p.addView(btn("🅿  PARKOVÁNÍ",v->searchMap("parkování")));p.addView(btn("📅  KALENDÁŘ",v->calendar()));
        p.addView(btn("🔧  AUTOSERVIS",v->searchMap("autoservis")));
        content.addView(p);
        LinearLayout a=panel();heading(a,"KJ NA CESTÁCH","V8 • nový vzhled");
        a.addView(tv("Přepracované rozložení, větší ovládací prvky, čisté řádkování a bez stísněné horní lišty.",15,MUTED));content.addView(a);
    }

    void routeDialog(){
        final EditText e=new EditText(this);e.setHint("Kam jedete?");e.setSingleLine(true);
        new AlertDialog.Builder(this).setTitle("Naplánovat cestu").setMessage("Zadej cíl a otevře se navigace.").setView(e)
            .setNegativeButton("Zrušit",null).setPositiveButton("NAVIGOVAT",(d,w)->{String q=e.getText().toString().trim();if(q.isEmpty())q="Ostrava";searchMap(q);}).show();
    }


    void calendar(){
        clear("KALENDÁŘ");
        LinearLayout p=panel();heading(p,"KALENDÁŘ","Plánování cesty přímo v aplikaci");
        CalendarView cv=new CalendarView(this);p.addView(cv,new LinearLayout.LayoutParams(-1,300));
        p.addView(btn("📱  OTEVŘÍT KALENDÁŘ TELEFONU",v->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("content://com.android.calendar/time")));}catch(Exception e){startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR));}}));
        content.addView(p);
    }

    class SpectrumView extends View{
        Paint p=new Paint(1); Random rnd=new Random(); float[] bars=new float[28]; Handler h=new Handler();
        SpectrumView(Context c){super(c);setMinimumHeight(72);for(int i=0;i<bars.length;i++)bars[i]=12+rnd.nextInt(45);h.post(anim);}
        Runnable anim=new Runnable(){public void run(){for(int i=0;i<bars.length;i++)bars[i]=10+rnd.nextInt(55);invalidate();h.postDelayed(this,140);}};
        protected void onDraw(android.graphics.Canvas c){super.onDraw(c);p.setColor(ACC);float w=getWidth()/(float)bars.length;for(int i=0;i<bars.length;i++){float x=i*w+2;float bh=bars[i];c.drawRoundRect(x,getHeight()-bh,x+w-4,getHeight()-2,5,5,p);}}
        protected void onDetachedFromWindow(){h.removeCallbacks(anim);super.onDetachedFromWindow();}
    }


    class WeatherVisualView extends View{
        Paint p=new Paint(1); Random rnd=new Random(); ArrayList<Float> drops=new ArrayList<>(); int code=0; Handler h=new Handler();
        WeatherVisualView(Context c){super(c);for(int i=0;i<35;i++)drops.add((float)rnd.nextInt(160));h.post(anim);}
        void setCode(int x){code=x;invalidate();}
        Runnable anim=new Runnable(){public void run(){for(int i=0;i<drops.size();i++){float y=drops.get(i)+6;if(y>getHeight())y=0;drops.set(i,y);}invalidate();h.postDelayed(this,70);}};
        protected void onDraw(android.graphics.Canvas c){super.onDraw(c);int w=getWidth(),hh=getHeight();p.setStyle(Paint.Style.FILL);
            if(code>=95){p.setColor(Color.rgb(45,38,28));c.drawRect(0,0,w,hh,p);p.setColor(ORANGE);c.drawCircle(w/2,45,22,p);}
            else if(code>=51){p.setColor(Color.rgb(20,43,48));c.drawRect(0,0,w,hh,p);p.setColor(Color.rgb(110,185,210));p.setStrokeWidth(3);for(float y:drops)c.drawLine(20+(int)(y*7)%Math.max(1,w-20),y,20+(int)(y*7)%Math.max(1,w-20),y+13,p);}
            else if(code<=3){p.setColor(Color.rgb(26,52,55));c.drawRect(0,0,w,hh,p);p.setColor(Color.rgb(255,191,74));c.drawCircle(w-65,48,25,p);}
            else {p.setColor(Color.rgb(31,37,43));c.drawRect(0,0,w,hh,p);p.setColor(Color.rgb(180,190,198));c.drawCircle(w/2,55,28,p);p.setColor(Color.rgb(135,145,155));c.drawCircle(w/2-28,62,20,p);c.drawCircle(w/2+28,62,20,p);}
        }
        protected void onDetachedFromWindow(){h.removeCallbacks(anim);super.onDetachedFromWindow();}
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
    void stop(){try{if(player!=null){player.stop();player.release();}}catch(Exception e){}player=null;playing=false;refreshPage();}
    void refreshPage(){if("RÁDIO".equals(current))radio();else if("DOMŮ".equals(current))home();}

    void startLocation(){
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},55);return;}
        lm=(LocationManager)getSystemService(LOCATION_SERVICE);
        try{
            Location x=lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);if(x==null)x=lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);if(x!=null)applyLocation(x);
            listener=new LocationListener(){public void onLocationChanged(Location l){applyLocation(l);}};
            lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER,10000,100,listener);lm.requestLocationUpdates(LocationManager.GPS_PROVIDER,10000,50,listener);
        }catch(Exception ignored){}
    }
    void applyLocation(Location x){lat=x.getLatitude();lon=x.getLongitude();if(location!=null)location.setText(String.format(Locale.US,"📍  Moje poloha  •  %.4f, %.4f",lat,lon));if("DOMŮ".equals(current))weatherFetch(lat,lon);}

    void weatherFetch(double la,double lo){
        new Thread(()->{
            try{
                String u="https://api.open-meteo.com/v1/forecast?latitude="+la+"&longitude="+lo+"&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,relative_humidity_2m&hourly=temperature_2m,precipitation_probability,weather_code&forecast_days=2&timezone=auto";
                HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection();c.setConnectTimeout(8000);c.setReadTimeout(8000);
                BufferedReader br=new BufferedReader(new InputStreamReader(c.getInputStream()));StringBuilder sb=new StringBuilder();String z;while((z=br.readLine())!=null)sb.append(z);
                JSONObject o=new JSONObject(sb.toString()),cur=o.getJSONObject("current"),hr=o.getJSONObject("hourly");
                double t=cur.getDouble("temperature_2m"),ap=cur.getDouble("apparent_temperature"),wind=cur.getDouble("wind_speed_10m");int hu=cur.getInt("relative_humidity_2m"),code=cur.getInt("weather_code");
                JSONArray times=hr.getJSONArray("time"),temps=hr.getJSONArray("temperature_2m"),rain=hr.getJSONArray("precipitation_probability");
                StringBuilder h=new StringBuilder();int count=0;for(int i=0;i<times.length()&&count<12;i++){String tm=times.getString(i);if(tm.length()>15){h.append(tm.substring(11,16)).append("   ").append(String.format(Locale.US,"%.0f°",temps.getDouble(i))).append("   déšť ").append(rain.getInt(i)).append("%\n");count++;}}
                String d=desc(code)+"  •  pocit "+String.format(Locale.US,"%.1f °C\nVítr %.0f km/h  •  vlhkost %d %%",ap,wind,hu);
                runOnUiThread(()->{if(temp!=null)temp.setText(String.format(Locale.US,"%.1f°",t));if(condition!=null)condition.setText(d);if(hourly!=null)hourly.setText(h.toString());if(weatherVisual!=null)weatherVisual.setCode(code);setMood(code);});
            }catch(Exception e){runOnUiThread(()->{if(condition!=null)condition.setText("Počasí se nepodařilo načíst.");if(hourly!=null)hourly.setText("Data nejsou dostupná.");});}
        }).start();
    }
    void setMood(int code){
        int a,b;if(code>=95){a=Color.rgb(31,26,20);b=Color.rgb(49,38,21);}else if(code>=51){a=Color.rgb(16,28,34);b=Color.rgb(17,48,53);}else if(code<=3){a=Color.rgb(16,30,35);b=Color.rgb(18,50,48);}else{a=Color.rgb(18,23,29);b=Color.rgb(31,36,41);}
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b,BG}));
    }
    String desc(int c){if(c==0)return"Jasno";if(c<=3)return"Polojasno";if(c<=48)return"Mlha";if(c<=67)return"Déšť";if(c<=77)return"Sníh";if(c<=82)return"Přeháňky";if(c>=95)return"Bouřka";return"Proměnlivo";}

    void liveDpo(){web("https://dashboard.dpo.cz/apps/departures");}
    void web(String url){
        webOpen=true;WebView w=new WebView(this);w.setBackgroundColor(BG);
        WebSettings s=w.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setDatabaseEnabled(true);s.setLoadWithOverviewMode(true);s.setUseWideViewPort(true);
        w.setWebChromeClient(new WebChromeClient(){@Override public void onGeolocationPermissionsShowPrompt(String origin,GeolocationPermissions.Callback cb){cb.invoke(origin,true,false);}});
        w.setWebViewClient(new WebViewClient());w.loadUrl(url);setContentView(w);
    }
    void map(){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("geo:"+lat+","+lon+"?q="+lat+","+lon)));}catch(Exception ignored){}}
    void searchMap(String q){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("geo:0,0?q="+Uri.encode(q))));}catch(Exception ignored){}}
    void tick(){new Handler().post(new Runnable(){public void run(){if(clock!=null)clock.setText(new SimpleDateFormat("HH:mm",Locale.getDefault()).format(new Date()));new Handler().postDelayed(this,30000);}});}

    @Override public void onBackPressed(){if(webOpen){shell();home();return;}if(!"DOMŮ".equals(current)){home();return;}super.onBackPressed();}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==55)startLocation();}
    @Override protected void onDestroy(){try{if(lm!=null&&listener!=null)lm.removeUpdates(listener);}catch(Exception ignored){}if(player!=null){try{player.stop();}catch(Exception ignored){}player.release();}super.onDestroy();}
}