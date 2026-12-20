package cz.radiocesty;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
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
    final int BG=Color.rgb(8,11,18), CARD=Color.rgb(18,23,33), CARD2=Color.rgb(25,32,45);
    final int TEXT=Color.rgb(248,250,255), MUTED=Color.rgb(164,174,193);
    final int TEAL=Color.rgb(54,225,196), PURPLE=Color.rgb(150,105,255), ORANGE=Color.rgb(255,174,78);
    final int BLUE=Color.rgb(76,166,255), PINK=Color.rgb(255,91,155), GREEN=Color.rgb(87,224,132);
    LinearLayout root, content, bottomNav;
    TextView title, clock, location, temp, condition, hourly, dateLabel;
    MediaPlayer player;
    SpectrumView spectrum;
    WeatherVisualView weatherVisual;
    WeatherSceneFull weatherScene;
    boolean playing=false, webOpen=false, locationStarted=false;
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

    TextView tv(String s,float z,int c){
        TextView t=new TextView(this); t.setText(s); t.setTextSize(z); t.setTextColor(c);
        t.setGravity(Gravity.CENTER_VERTICAL); t.setIncludeFontPadding(true); return t;
    }
    GradientDrawable bg(int color,float r){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(r);return g;}
    GradientDrawable grad(int a,int b,float r){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});g.setCornerRadius(r);return g;}
    LinearLayout panel(){
        LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.VERTICAL);x.setPadding(20,22,20,22);
        x.setBackground(bg(CARD,26));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,0,0,14);x.setLayoutParams(p);return x;
    }
    TextView label(String s){TextView t=tv(s.toUpperCase(Locale.getDefault()),11,MUTED);t.setLetterSpacing(.10f);return t;}
    TextView action(String s, int color, View.OnClickListener l){
        TextView t=tv(s,16,TEXT);t.setGravity(Gravity.CENTER);t.setTypeface(null,1);t.setPadding(14,4,14,4);
        t.setMinHeight(66);t.setMaxLines(2);t.setLineSpacing(1.05f,1.0f);t.setBackground(grad(color,blend(color,BG),20));t.setOnClickListener(l);
        return t;
    }
    int blend(int c,int b){return Color.rgb((Color.red(c)+Color.red(b))/2,(Color.green(c)+Color.green(b))/2,(Color.blue(c)+Color.blue(b))/2);}
    void heading(LinearLayout p,String h,String sub){
        TextView a=tv(h,29,TEXT);a.setTypeface(null,1);a.setMaxLines(2);a.setLineSpacing(1.05f,1.0f);p.addView(a);
        TextView b=tv(sub,14,MUTED);b.setPadding(0,4,0,14);p.addView(b);
    }
    void gap(LinearLayout p,int h){Space s=new Space(this);p.addView(s,new LinearLayout.LayoutParams(1,h));}

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        shell();home();startLocation();tick();
    }

    void shell(){
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);head.setPadding(20,16,20,10);
        LinearLayout left=new LinearLayout(this);left.setOrientation(LinearLayout.VERTICAL);
        title=tv("DOMŮ",30,TEXT);title.setTypeface(null,1);left.addView(title);
        clock=tv("00:00",12,TEAL);clock.setTypeface(null,1);left.addView(clock);
        head.addView(left,new LinearLayout.LayoutParams(0,-2,1));
        TextView brand=tv("KJ\nNA CESTÁCH",14,TEAL);brand.setGravity(Gravity.RIGHT);brand.setTypeface(null,1);head.addView(brand);
        root.addView(head);

        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);
        content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(16,4,16,20);
        scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        bottomNav=new LinearLayout(this);bottomNav.setOrientation(LinearLayout.HORIZONTAL);bottomNav.setPadding(8,6,8,8);
        bottomNav.setBackground(grad(Color.rgb(13,17,26),Color.rgb(18,22,32),20));
        String[] n={"DOMŮ","RÁDIO","POČASÍ","DOPRAVA","VÍCE"};
        int[] cols={TEAL,PURPLE,BLUE,ORANGE,PINK};
        View.OnClickListener[] ls={v->home(),v->radio(),v->weather(),v->transport(),v->more()};
        for(int i=0;i<n.length;i++){
            final int k=i;TextView b=tv(n[i],11,cols[i]);b.setGravity(Gravity.CENTER);b.setTypeface(null,1);b.setMaxLines(1);b.setMinHeight(50);b.setPadding(2,0,2,0);b.setOnClickListener(ls[i]);
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,52,1);bp.setMargins(i==0?0:3,0,0,0);bottomNav.addView(b,bp);
        }
        root.addView(bottomNav,1);
        setContentView(root);webOpen=false;
    }
    void clear(String s){content.removeAllViews();title.setText(s);current=s;updateBottom();}

    void updateBottom(){
        if(bottomNav==null)return;
        for(int i=0;i<bottomNav.getChildCount();i++){
            TextView t=(TextView)bottomNav.getChildAt(i);
            t.setBackground(i==index(current)?bg(Color.rgb(34,43,57),18):null);
        }
    }
    int index(String s){if("RÁDIO".equals(s))return 1;if("POČASÍ".equals(s))return 2;if("DOPRAVA".equals(s))return 3;if("VÍCE".equals(s))return 4;return 0;}

    void home(){
        if(content==null){shell();}
        clear("DOMŮ");
        LinearLayout hero=panel();hero.setBackground(grad(Color.rgb(18,50,62),Color.rgb(36,24,58),26));
        TextView cap=label("DNES NA CESTĚ");cap.setTextColor(Color.rgb(133,247,224));cap.setPadding(0,0,0,8);hero.addView(cap);
        location=tv("●  Zjišťuji polohu…",16,TEXT);location.setTypeface(null,1);location.setPadding(0,8,0,10);hero.addView(location);
        gap(hero,8);
        LinearLayout weatherRow=new LinearLayout(this);weatherRow.setGravity(Gravity.CENTER_VERTICAL);
        temp=tv("—°",54,TEXT);temp.setTypeface(null,1);weatherRow.addView(temp,new LinearLayout.LayoutParams(0,74,1));
        condition=tv("Počasí se načítá…",15,Color.rgb(213,222,238));condition.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);weatherRow.addView(condition,new LinearLayout.LayoutParams(0,74,1));
        hero.addView(weatherRow);
        LinearLayout actions=new LinearLayout(this);
        TextView nav=action("NAVIGOVAT",TEAL,v->routeDialog());actions.addView(nav,new LinearLayout.LayoutParams(0,66,1));
        TextView map=action("MAPA",PURPLE,v->map());LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(0,58,1);mp.setMargins(8,0,0,0);actions.addView(map,mp);
        hero.addView(actions);content.addView(hero);

        radioHome();
        fuelHome();
        weatherPreview();
        journeyHome();
        transportHome();
        calendarHome();
    }

    void radioHome(){
        LinearLayout p=panel();p.setBackground(grad(Color.rgb(35,25,55),Color.rgb(20,34,48),26));
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
        TextView a=label("RÁDIO • ŽIVĚ");a.setTextColor(PURPLE);top.addView(a,new LinearLayout.LayoutParams(0,-2,1));
        TextView st=tv(playing?"● HRAJE":"○ PŘIPRAVENO",12,playing?TEAL:MUTED);st.setTypeface(null,1);top.addView(st);p.addView(top);
        TextView n=tv(names[station],34,TEXT);n.setTypeface(null,1);n.setPadding(0,7,0,0);p.addView(n);
        TextView sub=tv(subs[station],14,MUTED);p.addView(sub);
        spectrum=new SpectrumView(this);spectrum.setActive(playing);p.addView(spectrum,new LinearLayout.LayoutParams(-1,78));
        TextView play=action(playing?"PAUZA":"PŘEHRÁT RÁDIO",PURPLE,v->toggle());p.addView(play);
        LinearLayout r=new LinearLayout(this);r.setPadding(0,8,0,0);
        for(int i=0;i<names.length;i++){final int x=i;TextView b=action(names[i],i==station?PURPLE:CARD2,v->{station=x;home();});LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,48,1);bp.setMargins(i==0?0:5,0,0,0);r.addView(b,bp);}
        p.addView(r);content.addView(p);
    }

    void fuelHome(){
        LinearLayout p=panel();p.setBackground(grad(Color.rgb(24,52,42),Color.rgb(25,34,48),26));
        heading(p,"mBENZIN","Ceny benzínu a nafty podle místa");
        TextView info=tv("⛽  Rychle zjistit cenu paliva v okolí",17,TEXT);info.setTypeface(null,1);p.addView(info);
        gap(p,8);
        p.addView(action("OTEVŘÍT mBENZIN",GREEN,v->web("https://www.mbenzin.cz/")));
        content.addView(p);
    }

    void weatherPreview(){
        LinearLayout p=panel();heading(p,"POČASÍ","Aktuální počasí jako živá animovaná scéna");
        weatherVisual=new WeatherVisualView(this);p.addView(weatherVisual,new LinearLayout.LayoutParams(-1,170));
        LinearLayout r=new LinearLayout(this);r.setPadding(0,10,0,0);
        TextView w=action("OTEVŘÍT POČASÍ",BLUE,v->weather());r.addView(w,new LinearLayout.LayoutParams(0,56,1));
        TextView cal=action("KALENDÁŘ",ORANGE,v->calendar());LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,56,1);cp.setMargins(8,0,0,0);r.addView(cal,cp);
        p.addView(r);content.addView(p);
    }

    void journeyHome(){
        LinearLayout p=panel();heading(p,"MOJE CESTA","Trasa se nikam neukládá");
        LinearLayout row=new LinearLayout(this);
        EditText from=input("Odkud");from.setText("Moje poloha");row.addView(from,new LinearLayout.LayoutParams(0,58,1));
        EditText to=input("Kam");LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(0,58,1);tp.setMargins(8,0,0,0);row.addView(to,tp);p.addView(row);
        gap(p,8);p.addView(action("VYHLEDAT TRASU",TEAL,v->{String q=to.getText().toString().trim();searchMap(q.isEmpty()?"Ostrava":q);}));content.addView(p);
    }
    EditText input(String hint){
        EditText e=new EditText(this);e.setHint(hint);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setSingleLine(true);e.setTextSize(16);e.setPadding(14,0,14,0);e.setBackground(bg(CARD2,18));return e;
    }

    void transportHome(){
        LinearLayout p=panel();heading(p,"DOPRAVA","Ostrava • DPO • vlaky");
        LinearLayout r=new LinearLayout(this);
        TextView a=action("DPO\nODJEZDY",ORANGE,v->liveDpo());r.addView(a,new LinearLayout.LayoutParams(0,76,1));
        TextView b=action("DPO\nVOZIDLA",BLUE,v->web("https://dashboard.dpo.cz/apps/vehicles"));LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,64,1);bp.setMargins(8,0,0,0);r.addView(b,bp);
        TextView c=action("ČD\nSPOJENÍ",PURPLE,v->web("https://www.cd.cz/spojeni-a-jizdenka/"));LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,64,1);cp.setMargins(8,0,0,0);r.addView(c,cp);
        p.addView(r);content.addView(p);
    }

    void calendarHome(){
        LinearLayout p=panel();heading(p,"KALENDÁŘ","Plánuj cestu, servis i schůzky");
        dateLabel=tv(todayText(),20,TEXT);dateLabel.setTypeface(null,1);p.addView(dateLabel);
        TextView open=action("OTEVŘÍT KALENDÁŘ",ORANGE,v->calendar());p.addView(open);content.addView(p);
    }

    String todayText(){return new SimpleDateFormat("EEEE d. MMMM",new Locale("cs","CZ")).format(new Date());}

    void radio(){
        clear("RÁDIO");
        LinearLayout p=panel();p.setBackground(grad(Color.rgb(41,25,61),Color.rgb(18,35,52),28));
        TextView l=label("ŽIVÉ INTERNETOVÉ RÁDIO");l.setTextColor(PURPLE);p.addView(l);
        TextView n=tv(names[station],48,TEXT);n.setTypeface(null,1);n.setGravity(Gravity.CENTER);n.setMaxLines(1);p.addView(n);
        TextView s=tv(subs[station],16,MUTED);s.setGravity(Gravity.CENTER);p.addView(s);
        spectrum=new SpectrumView(this);spectrum.setActive(playing);p.addView(spectrum,new LinearLayout.LayoutParams(-1,150));
        TextView state=tv(playing?"●  PRÁVĚ HRAJE":"○  PŘIPRAVENO",14,playing?TEAL:MUTED);state.setGravity(Gravity.CENTER);state.setTypeface(null,1);p.addView(state);
        TextView play=action(playing?"ZASTAVIT PŘEHRÁVÁNÍ":"PŘEHRÁT RÁDIO",PURPLE,v->toggle());play.setMinHeight(70);p.addView(play);content.addView(p);
        LinearLayout list=panel();heading(list,"STANICE","Vyber stanici");
        for(int i=0;i<names.length;i++){final int x=i;TextView b=action((i==station?"✓  ":"")+names[i]+"   •   "+subs[i],i==station?PURPLE:CARD2,v->{station=x;if(playing){stop();toggle();}radio();});b.setMinHeight(64);list.addView(b);gap(list,6);}
        content.addView(list);
    }

    void transport(){
        clear("DOPRAVA");
        LinearLayout p=panel();heading(p,"DPO OSTRAVA","Živá doprava a odjezdy");
        p.addView(action("ŽIVÉ ODJEZDY",ORANGE,v->liveDpo()));gap(p,8);
        p.addView(action("MAPA VOZIDEL",BLUE,v->web("https://dashboard.dpo.cz/apps/vehicles")));gap(p,8);
        p.addView(action("VYHLEDAT SPOJENÍ",TEAL,v->web("https://dashboard.dpo.cz/apps/itinerary")));gap(p,8);
        p.addView(action("DPO ONLINE",PURPLE,v->web("https://dashboard.dpo.cz/")));content.addView(p);
        LinearLayout c=panel();heading(c,"ČESKÉ DRÁHY","Vlaky a spojení");c.addView(action("VYHLEDAT SPOJENÍ ČD",PURPLE,v->web("https://www.cd.cz/spojeni-a-jizdenka/")));content.addView(c);
    }

    void fuel(){
        clear("PALIVO");
        LinearLayout p=panel();heading(p,"CENY PALIV","Rychlý přehled pro cestu");
        TextView i=tv("Najdi levnější benzín, naftu, LPG nebo CNG podle místa.",15,TEXT);i.setPadding(0,0,0,14);p.addView(i);
        p.addView(action("mBENZIN • CENY V OKOLÍ",GREEN,v->web("https://www.mbenzin.cz/")));gap(p,8);
        p.addView(action("NEJLEVNĚJŠÍ NAFTA",ORANGE,v->web("https://www.mbenzin.cz/Nejlevnejsi-nafta")));gap(p,8);
        p.addView(action("PŘEHLED CEN V ČR",BLUE,v->web("https://www.mbenzin.cz/Ceny-benzinu-a-nafty")));gap(p,8);p.addView(action("LPG / CNG",PINK,v->web("https://www.mbenzin.cz/")));content.addView(p);
        LinearLayout q=panel();heading(q,"DALŠÍ ZDROJ","Palivo.cz");q.addView(action("PALIVO.CZ",PURPLE,v->web("https://www.palivo.cz/")));content.addView(q);
    }

    void weather(){
        clear("POČASÍ");
        WeatherSceneFull scene=new WeatherSceneFull(this);
        content.addView(scene,new LinearLayout.LayoutParams(-1,470));
        weatherScene=scene;

        LinearLayout hero=panel();hero.setPadding(18,16,18,16);hero.setBackground(grad(Color.rgb(8,31,49),Color.rgb(12,65,91),28));
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
        TextView place=tv("●  Ostrava",22,TEXT);place.setTypeface(null,1);top.addView(place,new LinearLayout.LayoutParams(0,54,1));
        TextView status=tv("AKTUÁLNĚ",11,TEAL);status.setGravity(Gravity.RIGHT);status.setTypeface(null,1);top.addView(status);hero.addView(top);
        LinearLayout main=new LinearLayout(this);main.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout left=new LinearLayout(this);left.setOrientation(LinearLayout.VERTICAL);
        left.addView(tv("Aktuálně",15,MUTED));temp=tv("—°",54,TEXT);temp.setTypeface(null,1);left.addView(temp);
        condition=tv("Načítám…",17,TEXT);condition.setPadding(0,0,0,8);left.addView(condition);
        left.addView(tv("Pocitově • vítr • vlhkost",13,MUTED));main.addView(left,new LinearLayout.LayoutParams(0,145,1));
        LinearLayout stats=new LinearLayout(this);stats.setOrientation(LinearLayout.VERTICAL);
        stats.addView(statChip("💨  Vítr","— km/h",TEAL));gap(stats,5);stats.addView(statChip("💧  Vlhkost","— %",BLUE));gap(stats,5);stats.addView(statChip("◉  Tlak","1018 hPa",PURPLE));gap(stats,5);stats.addView(statChip("☂  Srážky","— %",ORANGE));
        main.addView(stats,new LinearLayout.LayoutParams(0,145,1));hero.addView(main);

        LinearLayout hours=panel();hours.setPadding(14,14,14,14);hours.setBackground(grad(Color.rgb(13,28,43),Color.rgb(20,40,58),24));
        heading(hours,"DNES","Hodinová předpověď");hourly=tv("Načítám…",15,TEXT);hourly.setTypeface(null,1);hourly.setLineSpacing(1.0f,1.05f);hours.addView(hourly);
        content.addView(hero);content.addView(hours);

        LinearLayout live=panel();live.setPadding(14,16,14,16);heading(live,"ŽIVÉ POČASÍ","3D scéna se mění podle aktuálních podmínek");
        LinearLayout modes=new LinearLayout(this);String[] mn={"Jasno","Polojasno","Oblačno","Déšť","Bouřka","Sníh","Mlha"};int[] mc={ORANGE,BLUE,PURPLE,TEAL,PINK,TEXT,MUTED};
        for(int i=0;i<mn.length;i++){final int k=i;TextView v=action(mn[i],mc[i],x->{scene.setDemo(k);});LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(0,66,1);vp.setMargins(i==0?0:4,0,0,0);modes.addView(v,vp);}live.addView(modes);content.addView(live);

        LinearLayout rg=panel();heading(rg,"MÍSTA","Rychlý výběr regionu");
        String[][] regs={{"Ostrava","49.8209","18.2625"},{"Vsetín","49.3387","17.9962"},{"Zlín","49.2265","17.6697"},{"Frýdek-Místek","49.6835","18.3478"},{"Nový Jičín","49.5944","18.0103"},{"Opava","49.9387","17.9026"},{"Těrlicko","49.7518","18.4828"}};
        for(String[] r:regs){final double la=Double.parseDouble(r[1]),lo=Double.parseDouble(r[2]);TextView rb=action("📍  "+r[0],BLUE,v->{weatherFetch(la,lo);});rb.setMinHeight(54);rg.addView(rb);gap(rg,5);}content.addView(rg);

        LinearLayout nowp=panel();heading(nowp,"AKTUÁLNĚ","Rychlý přehled");LinearLayout sr=new LinearLayout(this);
        sr.addView(statTile("🌡","Teplota","—",ORANGE),new LinearLayout.LayoutParams(0,88,1));
        TextView wind=statTile("💨","Vítr","—",TEAL);LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(0,88,1);wp.setMargins(6,0,0,0);sr.addView(wind,wp);
        TextView hum=statTile("💧","Vlhkost","—",BLUE);LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(0,88,1);hp.setMargins(6,0,0,0);sr.addView(hum,hp);nowp.addView(sr);content.addView(nowp);
        weatherFetch(lat,lon);
    }
    TextView statChip(String a,String b,int c){TextView t=tv(a+"\n"+b,12,TEXT);t.setTypeface(null,1);t.setPadding(12,4,8,4);t.setBackground(grad(Color.rgb(22,39,55),c,16));return t;}
    TextView statTile(String icon,String name,String value,int c){TextView t=tv(icon+"  "+value+"\n"+name,12,TEXT);t.setGravity(Gravity.CENTER);t.setTypeface(null,1);t.setBackground(bg(Color.rgb(22,34,48),18));return t;}

    void calendar(){
        clear("KALENDÁŘ");
        LinearLayout p=panel();heading(p,"KALENDÁŘ","Vyber den pro plánování");
        CalendarView cv=new CalendarView(this);cv.setDate(System.currentTimeMillis(),true,true);cv.setOnDateChangeListener((v,y,m,d)->{
            Calendar c=Calendar.getInstance();c.set(y,m,d);String s=new SimpleDateFormat("EEEE d. MMMM yyyy",new Locale("cs","CZ")).format(c.getTime());
            if(dateLabel!=null)dateLabel.setText(s);
            Toast.makeText(this,s,Toast.LENGTH_SHORT).show();
        });p.addView(cv,new LinearLayout.LayoutParams(-1,330));
        dateLabel=tv(todayText(),20,TEXT);dateLabel.setTypeface(null,1);dateLabel.setPadding(0,12,0,8);p.addView(dateLabel);
        content.addView(p);
        LinearLayout q=panel();heading(q,"PLÁN CESTY","Poznámky si zatím můžeš otevřít v kalendáři telefonu");
        q.addView(action("OTEVŘÍT KALENDÁŘ TELEFONU",ORANGE,v->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("content://com.android.calendar/time/")));}catch(Exception e){Toast.makeText(this,"Kalendář telefonu není dostupný.",Toast.LENGTH_SHORT).show();}}));
        content.addView(q);
    }

    void more(){
        clear("VÍCE");
        LinearLayout p=panel();heading(p,"NÁSTROJE","Všechno důležité na cestu");
        p.addView(action("KALENDÁŘ",ORANGE,v->calendar()));gap(p,8);
        p.addView(action("PALIVO",GREEN,v->fuel()));gap(p,8);
        p.addView(action("MAPA",PURPLE,v->map()));gap(p,8);
        p.addView(action("PARKOVÁNÍ",BLUE,v->searchMap("parkování")));gap(p,8);
        p.addView(action("AUTOSERVIS",PINK,v->searchMap("autoservis")));content.addView(p);
        LinearLayout a=panel();heading(a,"KJ NA CESTÁCH","V9 • nový barevný design");
        a.addView(tv("Přehlednější karty, větší čitelné ovládání, barevné sekce, živý radio vizualizér, animované počasí a kalendář.",15,MUTED));content.addView(a);
    }

    void routeDialog(){
        final EditText e=input("Kam jedete?");
        new AlertDialog.Builder(this).setTitle("Naplánovat cestu").setMessage("Zadej cíl a otevře se mapa.").setView(e)
            .setNegativeButton("ZRUŠIT",null).setPositiveButton("NAVIGOVAT",(d,w)->{String q=e.getText().toString().trim();searchMap(q.isEmpty()?"Ostrava":q);}).show();
    }

    void toggle(){
        if(playing){stop();return;}
        try{
            player=new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).setUsage(AudioAttributes.USAGE_MEDIA).build());
            player.setDataSource(urls[station]);
            player.setOnPreparedListener(m->{m.start();playing=true;refreshPage();});
            player.setOnErrorListener((m,w,e)->{playing=false;Toast.makeText(this,"Stream se nepodařilo načíst.",Toast.LENGTH_LONG).show();refreshPage();return true;});
            player.prepareAsync();
        }catch(Exception e){Toast.makeText(this,"Chyba rádia.",Toast.LENGTH_LONG).show();}
    }
    void stop(){try{if(player!=null){player.stop();player.release();}}catch(Exception e){}player=null;playing=false;refreshPage();}
    void refreshPage(){if("RÁDIO".equals(current))radio();else if("DOMŮ".equals(current))home();}

    void startLocation(){
        if(locationStarted)return;
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED &&
           checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},55);return;
        }
        locationStarted=true;
        lm=(LocationManager)getSystemService(LOCATION_SERVICE);
        try{
            Location x=lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);if(x==null)x=lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if(x!=null)applyLocation(x);
            else{
                listener=new LocationListener(){public void onLocationChanged(Location l){applyLocation(l);try{lm.removeUpdates(this);}catch(Exception ignored){}}};
                if(lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER))lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER,0,0,listener);
                else if(lm.isProviderEnabled(LocationManager.GPS_PROVIDER))lm.requestLocationUpdates(LocationManager.GPS_PROVIDER,0,0,listener);
            }
        }catch(Exception ignored){}
    }
    void applyLocation(Location x){
        lat=x.getLatitude();lon=x.getLongitude();
        if(location!=null)location.setText(String.format(Locale.US,"●  Moje poloha  •  %.4f, %.4f",lat,lon));
        if("DOMŮ".equals(current))weatherFetch(lat,lon);
    }

    void weatherFetch(double la,double lo){
        new Thread(()->{
            try{
                String u="https://api.open-meteo.com/v1/forecast?latitude="+la+"&longitude="+lo+"&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,relative_humidity_2m&hourly=temperature_2m,precipitation_probability,weather_code&forecast_days=2&timezone=auto";
                HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection();c.setConnectTimeout(8000);c.setReadTimeout(8000);
                BufferedReader br=new BufferedReader(new InputStreamReader(c.getInputStream()));StringBuilder sb=new StringBuilder();String z;while((z=br.readLine())!=null)sb.append(z);
                JSONObject o=new JSONObject(sb.toString()),cur=o.getJSONObject("current"),hr=o.getJSONObject("hourly");
                double t=cur.getDouble("temperature_2m"),ap=cur.getDouble("apparent_temperature"),wind=cur.getDouble("wind_speed_10m");
                int hu=cur.getInt("relative_humidity_2m"),code=cur.getInt("weather_code");
                JSONArray times=hr.getJSONArray("time"),temps=hr.getJSONArray("temperature_2m"),rain=hr.getJSONArray("precipitation_probability");
                StringBuilder h=new StringBuilder();int count=0;
                for(int i=0;i<times.length()&&count<10;i++){String tm=times.getString(i);if(tm.length()>15){h.append(tm.substring(11,16)).append("   ").append(String.format(Locale.US,"%.0f°",temps.getDouble(i))).append("   déšť ").append(rain.getInt(i)).append("%\n");count++;}}
                String d=desc(code)+"  •  pocit "+String.format(Locale.US,"%.1f °C\nVítr %.0f km/h  •  vlhkost %d %%",ap,wind,hu);
                runOnUiThread(()->{
                    if(temp!=null)temp.setText(String.format(Locale.US,"%.1f°",t));
                    if(condition!=null)condition.setText(d);
                    if(hourly!=null)hourly.setText(h.toString());
                    if(weatherVisual!=null){weatherVisual.setCode(code);weatherVisual.invalidate();}
                    if(weatherScene!=null)weatherScene.setCode(code);
                    setMood(code);
                });
            }catch(Exception e){runOnUiThread(()->{if(condition!=null)condition.setText("Počasí se nepodařilo načíst.");if(hourly!=null)hourly.setText("Data nejsou dostupná.");});}
        }).start();
    }
    void setMood(int code){
        int a,b;if(code>=95){a=Color.rgb(40,25,27);b=Color.rgb(66,39,22);}
        else if(code>=51){a=Color.rgb(15,35,45);b=Color.rgb(22,54,60);}
        else if(code<=3){a=Color.rgb(19,43,57);b=Color.rgb(32,61,51);}
        else{a=Color.rgb(28,31,45);b=Color.rgb(44,40,52);}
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
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==55 && g!=null && g.length>0 && g[0]==PackageManager.PERMISSION_GRANTED)startLocation();}
    @Override protected void onDestroy(){try{if(lm!=null&&listener!=null)lm.removeUpdates(listener);}catch(Exception ignored){}if(player!=null){try{player.stop();}catch(Exception ignored){}player.release();}super.onDestroy();}

    class SpectrumView extends View{
        Paint paint=new Paint(3);Random rnd=new Random();float[] bars=new float[32];boolean active=false;
        Runnable loop=new Runnable(){public void run(){if(active){for(int i=0;i<bars.length;i++)bars[i]=18+rnd.nextFloat()*78;}invalidate();postDelayed(this,90);}};
        SpectrumView(Context c){super(c);for(int i=0;i<bars.length;i++)bars[i]=20;}
        void setActive(boolean a){active=a;if(a)post(loop);}
        protected void onDraw(Canvas c){
            super.onDraw(c);int w=getWidth(),h=getHeight();paint.setStrokeCap(Paint.Cap.ROUND);
            for(int i=0;i<bars.length;i++){float x=(i+.5f)*w/bars.length;float v=active?bars[i]:12;paint.setColor(Color.rgb(70+(i*4)%100,90+(i*5)%100,230));paint.setStrokeWidth(Math.max(4,w/70f));c.drawLine(x,h-12,x,h-12-v,paint);}
        }
    }

    class WeatherSceneFull extends View{
        Paint p=new Paint(3);Random rnd=new Random();ArrayList<Float> parts=new ArrayList<>();int code=0;Handler h=new Handler();float phase=0;
        WeatherSceneFull(Context c){super(c);for(int i=0;i<180;i++)parts.add(rnd.nextFloat());h.post(anim);}
        Runnable anim=new Runnable(){public void run(){phase+=.012f;for(int i=0;i<parts.size();i++){float y=parts.get(i)+(code>=51?.006f:.0015f);if(y>1.08f)y=-.08f;parts.set(i,y);}invalidate();h.postDelayed(this,35);}};
        void setDemo(int k){code=new int[]{0,2,45,61,95,71,45}[k];invalidate();}
        void setCode(int x){code=x;invalidate();}
        protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();if(w<2||h<2)return;int a,b,d;
            if(code>=95){a=Color.rgb(9,18,32);b=Color.rgb(38,50,73);d=Color.rgb(102,57,44);}
            else if(code>=71){a=Color.rgb(50,72,92);b=Color.rgb(108,129,143);d=Color.rgb(177,190,195);}
            else if(code>=51){a=Color.rgb(20,48,67);b=Color.rgb(68,104,121);d=Color.rgb(120,146,147);}
            else{a=Color.rgb(8,45,76);b=Color.rgb(42,103,143);d=Color.rgb(241,147,72);}
            p.setShader(new LinearGradient(0,0,0,h*.66f,a,b,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h*.66f,p);p.setShader(new LinearGradient(0,h*.45f,0,h,b,d,Shader.TileMode.CLAMP));c.drawRect(0,h*.45f,w,h,p);p.setShader(null);
            if(code<=3){float sx=w*.70f,sy=h*.25f;p.setShader(new RadialGradient(sx,sy,180,Color.argb(120,255,190,80),Color.TRANSPARENT,Shader.TileMode.CLAMP));c.drawCircle(sx,sy,180,p);p.setShader(null);p.setColor(Color.rgb(255,201,72));c.drawCircle(sx,sy,48,p);}
            for(int i=0;i<7;i++){float x=(i*190+w*.1f-(phase*18*(i+1))%220)-120,y=h*(.12f+(i%3)*.10f);cloud(c,x,y,1.15f+(i%2)*.22f,code>=51?Color.argb(145,215,225,235):Color.argb(115,245,248,255));}
            Path m1=new Path();m1.moveTo(0,h*.62f);for(int i=0;i<=10;i++){float x=i*w/10f,y=h*(.49f+.09f*(float)Math.sin(i*1.7));m1.lineTo(x,y);}m1.lineTo(w,h);m1.lineTo(0,h);m1.close();p.setColor(code>=95?Color.rgb(31,40,52):Color.rgb(48,82,82));c.drawPath(m1,p);
            Path m2=new Path();m2.moveTo(0,h*.70f);for(int i=0;i<=12;i++){float x=i*w/12f,y=h*(.58f+.08f*(float)Math.sin(i*1.25+.8));m2.lineTo(x,y);}m2.lineTo(w,h);m2.lineTo(0,h);m2.close();p.setColor(code>=71?Color.rgb(91,105,110):Color.rgb(26,69,55));c.drawPath(m2,p);
            for(int i=0;i<20;i++){float x=i*w/19f,base=h*(.73f+(i%3)*.035f);tree(c,x,base,14+(i%4)*4,Color.rgb(18,43,38));}
            Path road=new Path();road.moveTo(w*.47f,h*.58f);road.cubicTo(w*.50f,h*.68f,w*.72f,h*.76f,w*.98f,h);road.lineTo(w*.02f,h);road.cubicTo(w*.28f,h*.76f,w*.47f,h*.68f,w*.47f,h*.58f);road.close();p.setColor(Color.rgb(38,42,45));c.drawPath(road,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(5);p.setColor(Color.argb(170,225,226,214));Path edge=new Path();edge.moveTo(w*.46f,h*.60f);edge.cubicTo(w*.48f,h*.69f,w*.70f,h*.78f,w*.97f,h);c.drawPath(edge,p);p.setStyle(Paint.Style.FILL);
            p.setColor(Color.rgb(244,215,112));for(int i=0;i<8;i++){float t=(i+1)/9f,y=h*(.60f+t*.39f),ww=2+t*19;c.drawRoundRect(w*.5f-ww,y,w*.5f+ww,y+5,3,3,p);}
            if(code>=51)for(int i=0;i<parts.size();i++){float q=parts.get(i),x=((i*73)%w+(float)Math.sin(phase*4+i)*12),y=h*(.24f+q*.76f);if(code>=71){p.setColor(Color.argb((int)(55+q*150),255,255,255));c.drawCircle(x,y,1.5f+q*3.5f,p);}else{p.setColor(Color.argb((int)(50+q*160),160,220,246));p.setStrokeWidth(1+q*1.8f);c.drawLine(x,y,x-5,y+18+q*14,p);}}
            if(code>=95&&((int)(phase*24)%13<2)){p.setColor(Color.argb(235,255,246,190));p.setStrokeWidth(6);Path z=new Path();z.moveTo(w*.67f,h*.22f);z.lineTo(w*.61f,h*.42f);z.lineTo(w*.68f,h*.39f);z.lineTo(w*.62f,h*.62f);c.drawPath(z,p);p.setColor(Color.argb(45,255,255,240));c.drawRect(0,0,w,h,p);}
            p.setShader(new LinearGradient(0,h*.55f,0,h,Color.TRANSPARENT,Color.argb(190,3,12,22),Shader.TileMode.CLAMP));c.drawRect(0,h*.55f,w,h,p);p.setShader(null);p.setColor(Color.argb(205,255,255,255));p.setTextSize(15);p.setTypeface(Typeface.DEFAULT_BOLD);c.drawText(code>=95?"⚡ BOUŘKA":code>=71?"❄ SNÍH":code>=51?"🌧 DÉŠŤ":"☀ ŽIVÁ OBLOHA",18,h-20,p);
        }
        void cloud(Canvas c,float x,float y,float s,int col){p.setColor(col);p.setShadowLayer(18,0,8,Color.argb(75,0,0,0));setLayerType(View.LAYER_TYPE_SOFTWARE,p);c.drawOval(x,y+18*s,x+150*s,y+62*s,p);c.drawCircle(x+40*s,y+26*s,42*s,p);c.drawCircle(x+91*s,y+8*s,55*s,p);c.drawCircle(x+142*s,y+30*s,39*s,p);p.clearShadowLayer();}
        void tree(Canvas c,float x,float y,float r,int col){p.setColor(Color.rgb(50,39,28));c.drawRect(x-2,y-r*.8f,x+2,y,p);p.setColor(col);c.drawCircle(x,y-r*.95f,r,p);c.drawCircle(x-r*.55f,y-r*.7f,r*.7f,p);c.drawCircle(x+r*.55f,y-r*.7f,r*.7f,p);}
        protected void onDetachedFromWindow(){h.removeCallbacks(anim);super.onDetachedFromWindow();}
    }

    class WeatherVisualView extends View{
        Paint p=new Paint(3);Random r=new Random();int code=0;float phase=0;
        Runnable loop=new Runnable(){public void run(){phase+=0.045f;invalidate();postDelayed(this,45);}};
        WeatherVisualView(Context c){super(c);post(loop);}
        void setCode(int c){code=c;}
        protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();
            int top=code>=95?Color.rgb(43,27,42):(code>=51?Color.rgb(30,55,67):Color.rgb(31,83,104));
            int bottom=code>=95?Color.rgb(92,45,34):(code>=51?Color.rgb(42,78,82):Color.rgb(55,126,91));
            p.setShader(new LinearGradient(0,0,0,h,top,bottom,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);p.setShader(null);
            if(code<=3){p.setColor(Color.rgb(255,214,92));c.drawCircle(w*.78f,h*.27f,34,p);p.setColor(Color.argb(50,255,255,255));c.drawCircle(w*.78f,h*.27f,52,p);}
            drawCloud(c,w*.28f,h*.42f,1.0f); if(code>=45)drawCloud(c,w*.63f,h*.50f,.85f);
            if(code>=51&&code<95){p.setColor(Color.argb(180,120,210,235));p.setStrokeWidth(3);for(int i=0;i<18;i++){float x=(i*47+(phase*180)%47)%w;float y=(h*.58f+(i*19)%45);c.drawLine(x,y,x-5,y+22,p);}}
            if(code>=71&&code<95){p.setColor(Color.WHITE);for(int i=0;i<22;i++){float x=(i*61+(phase*90)%61)%w;float y=(h*.60f+(i*17)%55);c.drawCircle(x,y,3,p);}}
            p.setColor(Color.argb(110,255,255,255));p.setTextSize(12);c.drawText(code>=95?"BOUŘKA":code>=51?"DEŠŤ / PŘEHÁŇKY":"ŽIVÁ OBLOHA",18,h-14,p);
        }
        void drawCloud(Canvas c,float x,float y,float s){
            p.setColor(Color.argb(235,245,248,255));c.drawCircle(x,y,28*s,p);c.drawCircle(x+28*s,y-14*s,34*s,p);c.drawCircle(x+60*s,y,25*s,p);c.drawRoundRect(x-18*s,y,x+78*s,y+30*s,16*s,16*s,p);
        }
    }
}