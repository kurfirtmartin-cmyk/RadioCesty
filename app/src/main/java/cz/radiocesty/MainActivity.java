package cz.radiocesty;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Drawable;
import android.location.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.text.*;
import java.util.*;

public class MainActivity extends Activity {
    int BG=Color.rgb(8,11,18), CARD=Color.rgb(18,23,33), CARD2=Color.rgb(25,32,45);
    final int TEXT=Color.rgb(248,250,255), MUTED=Color.rgb(164,174,193);
    final int TEAL=Color.rgb(54,225,196), PURPLE=Color.rgb(150,105,255), ORANGE=Color.rgb(255,174,78);
    final int BLUE=Color.rgb(76,166,255), PINK=Color.rgb(255,91,155), GREEN=Color.rgb(87,224,132);
    LinearLayout root, content, bottomNav;
    TextView title, clock, location, temp, condition, hourly, dateLabel, weatherMiniTemp, weatherMiniCondition;
    Bitmap backgroundBitmap;
    static final int REQ_BACKGROUND=909;
    static final int REQ_VOICE=910;
    EditText pendingVoiceTarget;
    MediaPlayer player; android.media.audiofx.Visualizer visualizer;
    SpectrumView spectrum;
    WeatherVisualView weatherVisual;
    WeatherSceneFull weatherScene;
    boolean playing=false, webOpen=false, locationStarted=false;
    int theme=0;
    int selectedCar=2;
    int playToken=0;
    int station=0;
    double lat=49.8209, lon=18.2625;
    String current="DOMŮ";
    LocationManager lm; LocationListener listener;
    LocationListener driveListener;
    boolean driveActive=false;
    long driveStartMs=0;
    double driveDistanceM=0;
    float driveMaxKmh=0;
    float driveLastKmh=0;
    double driveAltitude=0;
    float driveAccuracy=0;
    float driveBearing=0;
    Location driveLastLocation;
    SpeechRecognizer speechRecognizer;
    TextToSpeech tts;
    boolean ttsReady=false;
    TextView voiceTop, statusStrip;
    boolean voiceAnimating=false;
    final Handler voiceHandler=new Handler(Looper.getMainLooper());
    int satGps=0,satGlonass=0,satGalileo=0,satBeidou=0,satQzss=0,satOther=0;
    GnssStatus.Callback gnssCallback;
    long lastWeatherFetchMs=0;
    double lastWeatherLat=999,lastWeatherLon=999;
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
        LinearLayout x=new LinearLayout(this);
        x.setOrientation(LinearLayout.VERTICAL);
        x.setPadding(dp(themePanelPadding()),dp(themePanelPadding()),dp(themePanelPadding()),dp(themePanelPadding()));
        GradientDrawable g;
        if(theme==0){
            g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.argb(220,28,48,62),Color.argb(175,9,25,38)});
            g.setCornerRadius(dp(22)); g.setStroke(dp(1),Color.argb(175,66,224,242));
        }else if(theme==1){
            g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(42,9,61),Color.rgb(11,4,21)});
            g.setCornerRadius(dp(19)); g.setStroke(dp(1),Color.rgb(202,35,241));
        }else if(theme==2){
            g=bg(Color.rgb(13,16,19),7); g.setStroke(dp(1),Color.rgb(53,59,66));
        }else if(theme==3){
            g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(57,40,25),Color.rgb(29,21,14)});
            g.setCornerRadius(dp(16)); g.setStroke(dp(1),Color.rgb(124,88,48));
        }else{
            g=bg(Color.rgb(5,6,8),3); g.setStroke(dp(1),Color.rgb(93,30,38));
        }
        x.setBackground(g);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(0,0,0,dp(theme==4?10:14));
        x.setLayoutParams(lp);
        return x;
    }
    int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    TextView label(String s){TextView t=tv(s.toUpperCase(Locale.getDefault()),11,MUTED);t.setLetterSpacing(.10f);return t;}
    TextView action(String s,int color,View.OnClickListener l){
        String clean=s.replace("🅿 ","").replace("📍 ","").replace("⛽ ","").replace("📹 ","")
            .replace("🏔 ","").replace("🚨 ","").replace("🔧 ","").replace("☕ ","")
            .replace("🧭 ","").replace("🗺 ","").replace("⏸ ","").replace("▶ ","")
            .replace("📅 ","").replace("🚗 ","").replace("🏥 ","").replace("🏨 ","").trim();
        int textColor=theme==1?Color.rgb(250,246,255):theme==3?Color.rgb(255,244,225):TEXT;
        TextView t=tv(clean,theme==4?13:14,textColor);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setTypeface(android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD));
        t.setPadding(dp(16),0,dp(14),0);
        t.setMinHeight(dp(58));
        t.setMaxLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setCompoundDrawablePadding(dp(12));
        int icon=android.R.drawable.ic_menu_info_details;
        String u=clean.toUpperCase(Locale.getDefault());
        if(u.contains("PARK"))icon=android.R.drawable.ic_menu_mylocation;
        else if(u.contains("KOLEM")||u.contains("NAVIG"))icon=android.R.drawable.ic_menu_compass;
        else if(u.contains("PALIVO")||u.contains("BENZ"))icon=android.R.drawable.ic_menu_manage;
        else if(u.contains("KAMERA"))icon=android.R.drawable.ic_menu_camera;
        else if(u.contains("VÝLET"))icon=android.R.drawable.ic_menu_mapmode;
        else if(u.contains("POMOC")||u.contains("112"))icon=android.R.drawable.ic_menu_call;
        else if(u.contains("SERVIS"))icon=android.R.drawable.ic_menu_manage;
        else if(u.contains("ODPOČ")||u.contains("KÁVA"))icon=android.R.drawable.ic_menu_agenda;
        else if(u.contains("RÁDIO")||u.contains("PŘEHR")||u.contains("PAUZA"))icon=android.R.drawable.ic_media_play;
        else if(u.contains("MAPA"))icon=android.R.drawable.ic_menu_mapmode;
        else if(u.contains("KALEND"))icon=android.R.drawable.ic_menu_my_calendar;
        t.setCompoundDrawablesWithIntrinsicBounds(icon,0,0,0);
        t.setMinHeight(dp(themeActionHeight()));
        t.setBackground(themeActionDrawable(color));
        t.setOnClickListener(l);
        return t;
    }
    int blend(int c,int b){return Color.rgb((Color.red(c)+Color.red(b))/2,(Color.green(c)+Color.green(b))/2,(Color.blue(c)+Color.blue(b))/2);}
    void heading(LinearLayout p,String h,String sub){
        int tc=theme==1?Color.rgb(255,250,255):theme==3?Color.rgb(255,241,218):TEXT;
        int mc=theme==1?Color.rgb(190,150,235):theme==3?Color.rgb(201,170,125):MUTED;
        TextView a=tv(h,themeHeadingSize(),tc);a.setTypeface(null,1);a.setLetterSpacing(theme==1?.02f:theme==4?.005f:.01f);a.setMaxLines(2);a.setLineSpacing(1.05f,1.0f);p.addView(a);
        TextView b=tv(sub,themeSubSize(),mc);b.setLetterSpacing(.005f);b.setPadding(0,4,0,14);p.addView(b);
    }
    void gap(LinearLayout p,int h){Space s=new Space(this);p.addView(s,new LinearLayout.LayoutParams(1,h));}

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(true);
        shell();
        theme=getSharedPreferences("kj",0).getInt("theme",0);
        loadSavedBackground();
        applyTheme();
        home();
        tts=new TextToSpeech(this,status->{ if(status==TextToSpeech.SUCCESS){ ttsReady=true; try{tts.setLanguage(new Locale("cs","CZ"));}catch(Exception ignored){} } });
        // Load saved/last-known GPS first, then fetch weather.
        startLocation();
        weatherFetch(lat,lon);
        tick();
    }

    int themeNavText(int c){
        if(theme==0)return c;
        if(theme==1)return c;
        if(theme==2)return Color.rgb(205,211,219);
        if(theme==3)return Color.rgb(238,210,171);
        return Color.rgb(225,229,234);
    }
    GradientDrawable themeNavDrawable(int c){
        if(theme==0){
            GradientDrawable g=bg(Color.argb(32,255,255,255),99);
            g.setStroke(1,Color.argb(90,Color.red(c),Color.green(c),Color.blue(c))); return g;
        }
        if(theme==1){
            GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.argb(70,120,70,190),Color.argb(35,45,20,80)});
            g.setCornerRadius(dp(99));g.setStroke(1,Color.argb(150,Color.red(c),Color.green(c),Color.blue(c)));return g;
        }
        if(theme==2){
            GradientDrawable g=bg(Color.rgb(20,23,27),99);g.setStroke(1,Color.rgb(55,60,67));return g;
        }
        if(theme==3){
            GradientDrawable g=bg(Color.rgb(47,35,24),99);g.setStroke(1,Color.rgb(126,91,51));return g;
        }
        GradientDrawable g=bg(Color.rgb(10,12,14),3);g.setStroke(1,Color.rgb(62,66,72));return g;
    }

    int themeCard(){
        if(theme==0)return Color.rgb(25,34,43);
        if(theme==1)return Color.rgb(17,10,29);
        if(theme==2)return Color.rgb(16,19,22);
        if(theme==3)return Color.rgb(48,34,21);
        return Color.rgb(5,7,9);
    }
    int themeBg(){
        if(theme==0)return Color.rgb(6,16,24);
        if(theme==1)return Color.rgb(7,3,14);
        if(theme==2)return Color.rgb(7,9,11);
        if(theme==3)return Color.rgb(24,16,10);
        return Color.rgb(0,1,2);
    }
    int themeRadius(){return theme==0?22:theme==1?18:theme==2?7:theme==3?16:3;}
    int themePanelPadding(){return theme==0?20:(theme==1?19:(theme==2?15:(theme==3?18:12)));}
    int themeActionHeight(){return theme==0?60:(theme==1?58:(theme==2?52:(theme==3?58:48)));}
    float themeHeadingSize(){return theme==0?27:(theme==1?28:(theme==2?23:(theme==3?26:22)));}
    float themeSubSize(){return 14;}
    int themeActionRadius(){return theme==0?16:(theme==1?13:(theme==2?5:(theme==3?12:2)));}

    GradientDrawable themeWindowGradient(int variant,int radius){
        int[][] palettes;
        if(theme==0){ // GLASS — frosted cyan/blue glass
            palettes=new int[][]{{18,52,68},{23,35,58},{17,58,66},{38,28,69},{20,65,57},{18,47,70},{48,33,78},{24,69,62},{20,55,69},{48,30,82},{16,66,86},{23,51,70},{12,31,46},{16,38,53}};
        }else if(theme==1){ // NEON — black base + purple/magenta/cyan glow
            palettes=new int[][]{{73,18,119},{116,14,92},{40,20,104},{105,18,129},{18,76,105},{83,16,120},{139,18,116},{16,91,105},{101,20,129},{142,16,122},{20,69,118},{55,22,101},{63,12,74},{74,15,93}};
        }else if(theme==2){ // STEALTH — industrial graphite
            palettes=new int[][]{{19,23,27},{25,28,32},{16,20,24},{29,31,34},{21,27,25},{24,26,30},{34,35,38},{25,30,28},{28,31,32},{34,31,36},{20,32,40},{27,30,34},{14,17,20},{18,21,24}};
        }else if(theme==3){ // ROAD TRIP — warm road-trip dashboard
            palettes=new int[][]{{82,52,28},{72,44,27},{58,47,29},{78,50,27},{48,72,48},{67,49,28},{92,56,30},{49,77,52},{69,61,37},{87,53,28},{41,72,67},{54,59,46},{54,37,23},{49,37,25}};
        }else{ // BLACK EDITION — black, white, red accent
            palettes=new int[][]{{9,10,12},{12,13,16},{7,9,11},{15,15,18},{10,16,15},{12,13,16},{20,19,21},{11,16,16},{14,16,17},{18,16,19},{8,18,22},{13,15,18},{5,6,8},{7,8,10}};
        }
        int v=Math.max(0,Math.min(variant,palettes.length-1));
        int[] a=palettes[v];
        int[] b;
        if(theme==0)b=new int[]{25,19,58};
        else if(theme==1)b=new int[]{24,4,50};
        else if(theme==2)b=new int[]{7,9,11};
        else if(theme==3)b=new int[]{48,31,17};
        else b=new int[]{2,3,5};
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{Color.rgb(a[0],a[1],a[2]),Color.rgb(b[0],b[1],b[2])});
        g.setCornerRadius(dp(radius));
        int stroke;
        if(theme==0) stroke=Color.argb(150,55,235,255);
        else if(theme==1) stroke=(variant%3==0)?Color.rgb(224,40,255):(variant%3==1?Color.rgb(255,32,145):Color.rgb(35,226,255));
        else if(theme==2) stroke=Color.rgb(66,72,80);
        else if(theme==3) stroke=Color.rgb(150,104,57);
        else stroke=(variant%4==0)?Color.rgb(178,35,48):Color.rgb(67,71,77);
        g.setStroke(dp(theme==1?1:1),stroke);
        return g;
    }

    GradientDrawable themePanelDrawable(){
        GradientDrawable g;
        if(theme==0){
            g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.argb(190,33,49,63),Color.argb(150,8,25,38)});
            g.setCornerRadius(dp(22)); g.setStroke(dp(1),Color.argb(160,70,230,245));
        }else if(theme==1){
            g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(34,8,50),Color.rgb(9,4,18)});
            g.setCornerRadius(dp(18)); g.setStroke(dp(1),Color.rgb(208,38,245));
        }else if(theme==2){
            g=bg(Color.rgb(13,16,19),7); g.setStroke(dp(1),Color.rgb(57,63,70));
        }else if(theme==3){
            g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(56,40,25),Color.rgb(28,20,13)});
            g.setCornerRadius(dp(16)); g.setStroke(dp(1),Color.rgb(133,94,50));
        }else{
            g=bg(Color.rgb(4,5,7),3); g.setStroke(dp(1),Color.rgb(92,30,38));
        }
        return g;
    }

    GradientDrawable themeActionDrawable(int color){
        GradientDrawable g;
        int fill;
        if(theme==0) fill=Color.rgb(31,47,60);
        else if(theme==1) fill=Color.rgb(27,11,39);
        else if(theme==2) fill=Color.rgb(23,27,31);
        else if(theme==3) fill=Color.rgb(48,36,24);
        else fill=Color.rgb(10,11,13);
        g=bg(fill,themeActionRadius());
        int stroke;
        if(theme==0) stroke=blend(color,Color.rgb(40,70,80));
        else if(theme==1) stroke=(Color.red(color)>180)?Color.rgb(255,38,170):Color.rgb(132,48,255);
        else if(theme==2) stroke=Color.rgb(70,77,85);
        else if(theme==3) stroke=blend(color,Color.rgb(90,65,40));
        else stroke=Color.red(color)>150?Color.rgb(155,35,45):Color.rgb(65,68,73);
        g.setStroke(dp(1),stroke);
        return g;
    }

    void applyTheme(){
        if(root!=null){
            if(backgroundBitmap!=null)root.setBackground(new BackgroundDrawable(backgroundBitmap));
            else root.setBackgroundColor(themeBg());
        }
        getWindow().setStatusBarColor(themeBg());
        getWindow().setNavigationBarColor(themeBg());
        if(bottomNav!=null)bottomNav.setBackground(themePanelDrawable());
    }
    void saveTheme(){getSharedPreferences("kj",0).edit().putInt("theme",theme).apply();applyTheme();}

    void chooseBackground(){
        try{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(i,REQ_BACKGROUND);
        }catch(Exception e){
            Toast.makeText(this,"Výběr obrázku není na tomto zařízení dostupný.",Toast.LENGTH_SHORT).show();
        }
    }

    void loadSavedBackground(){
        String u=getSharedPreferences("kj",0).getString("backgroundUri","");
        if(u.isEmpty())return;
        try{
            Uri uri=Uri.parse(u);
            Bitmap b=decodeBackground(uri);
            if(b!=null)backgroundBitmap=b;
        }catch(Exception ignored){}
    }

    Bitmap decodeBackground(Uri uri){
        try{
            BitmapFactory.Options o=new BitmapFactory.Options();
            o.inJustDecodeBounds=true;
            InputStream a=getContentResolver().openInputStream(uri);
            BitmapFactory.decodeStream(a,null,o);
            if(a!=null)a.close();
            int max=1920;
            int sample=1;
            while(o.outWidth/sample>max || o.outHeight/sample>max)sample*=2;
            BitmapFactory.Options d=new BitmapFactory.Options();
            d.inSampleSize=Math.max(1,sample);
            d.inPreferredConfig=Bitmap.Config.RGB_565;
            InputStream b=getContentResolver().openInputStream(uri);
            Bitmap out=BitmapFactory.decodeStream(b,null,d);
            if(b!=null)b.close();
            return out;
        }catch(Exception e){return null;}
    }    

    void themeMenu(){
        clear("VZHLED");
        LinearLayout p=panel(); heading(p,"VZHLED APLIKACE","Barvy, pozadí a rozložení hlavní palubní desky");
        String[] n={"🧊 GLASS","🌈 NEON COLOR","🌙 STEALTH DARK","🚗 ROAD TRIP","⚫ BLACK EDITION"};
        for(int i=0;i<n.length;i++){final int k=i;TextView b=action((theme==i?"✓  ":"")+n[i],new int[]{TEAL,PURPLE,BLUE,ORANGE,PINK}[i],v->{theme=k;saveTheme();themeMenu();});b.setMinHeight(66);p.addView(b);gap(p,9);}
        TextView bgBtn=action("🖼  ZMĚNIT POZADÍ",TEAL,v->chooseBackground());
        bgBtn.setMinHeight(70);p.addView(bgBtn);gap(p,8);
        TextView resetBg=action("↩  PŮVODNÍ POZADÍ",BLUE,v->{backgroundBitmap=null;getSharedPreferences("kj",0).edit().remove("backgroundUri").apply();applyTheme();themeMenu();});
        resetBg.setMinHeight(62);p.addView(resetBg);gap(p,8);
        TextView layoutBtn=action("↕  UPRAVIT ROZLOŽENÍ PANELŮ",PURPLE,v->{
            home();
            ((ReorderLayout)content).setEditMode(true);
        });
        layoutBtn.setMinHeight(70);p.addView(layoutBtn);gap(p,8);
        TextView doneLayout=action("✓  HOTOVO S ÚPRAVAMI",TEAL,v->{((ReorderLayout)content).setEditMode(false);});
        doneLayout.setMinHeight(58);p.addView(doneLayout);gap(p,8);
        TextView resetLayout=action("⟳  OBNOVIT PŮVODNÍ POŘADÍ",ORANGE,v->{getSharedPreferences("kj",0).edit().remove("homeOrder").apply();home();});
        resetLayout.setMinHeight(62);p.addView(resetLayout);gap(p,8);
        TextView restorePanels=action("＋  OBNOVIT SKRYTÉ PANELY",BLUE,v->{((ReorderLayout)content).restoreAllPanels();});
        restorePanels.setMinHeight(58);p.addView(restorePanels);
        TextView info=tv("Pozadí se ořízne přes celou obrazovku. V režimu úprav podrž panel pro přesun, tlačítkem SKRÝT ho schováš a později ho můžeš obnovit.",13,MUTED);info.setPadding(0,12,0,0);p.addView(info);content.addView(p);
    }
    void cameras(){
        clear("KAMERY");
        LinearLayout p=panel(); heading(p,"DOPRAVNÍ KAMERY","OVANET • živé kamery a dopravní situace");
        p.addView(action("📹  OTEVŘÍT KAMERY OVANET",BLUE,v->browser("https://kamery.ovanet.cz/")));
        TextView info=tv("Otevře oficiální kamerový portál OVANET.",13,MUTED);info.setPadding(0,10,0,0);p.addView(info);
        content.addView(p);
    }
    void aroundMe(){
        clear("KOLEM MĚ");
        LinearLayout p=panel(); heading(p,"CO JE KOLEM MĚ","Rychlé hledání podle aktuální polohy");
        String[] n={"⛽ BENZÍNKA","🅿 PARKOVÁNÍ","🍔 RESTAURACE","☕ KÁVA","🚻 VEŘEJNÉ WC","🔧 AUTOSERVIS","🏨 UBYTOVÁNÍ","🏥 NEMOCNICE"};
        String[] q={"čerpací stanice","parkoviště","restaurace","kavárna","veřejné WC","autoservis","hotel","nemocnice"};
        int[] co={GREEN,BLUE,PINK,ORANGE,PURPLE,TEAL,ORANGE,PINK};
        for(int i=0;i<n.length;i++){final String z=q[i];TextView b=action(n[i],co[i],v->searchMap(z));LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,72,1);if(i%2==1)bp.setMargins(7,0,0,0);if(i%2==0){if(i>0)gap(p,7);LinearLayout row=new LinearLayout(this);row.addView(b,bp); if(i+1<n.length){final int j=i+1;TextView b2=action(n[j],co[j],v->searchMap(q[j]));LinearLayout.LayoutParams bp2=new LinearLayout.LayoutParams(0,66,1);bp2.setMargins(7,0,0,0);row.addView(b2,bp2);p.addView(row);}}}
        content.addView(p);
    }
    void shell(){
        root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(5,8,13));

        LinearLayout head=new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(18),dp(10),dp(18),dp(6));

        LinearLayout top=new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout left=new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        title=tv("DOMŮ",28,TEXT);
        title.setTypeface(android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD));
        clock=tv("00:00",12,TEAL);
        left.addView(title);
        left.addView(clock);
        top.addView(left,new LinearLayout.LayoutParams(0,-2,1));

        TextView brand=tv("KJ  •  NA CESTÁCH",12,Color.WHITE);
        brand.setGravity(Gravity.CENTER);
        brand.setTypeface(android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD));
        brand.setLetterSpacing(.08f);
        brand.setPadding(dp(14),0,dp(14),0);
        GradientDrawable brandBg=new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            new int[]{Color.argb(55,54,225,196),Color.argb(35,124,92,255)}
        );
        brandBg.setCornerRadius(dp(16));
        brandBg.setStroke(dp(1),Color.argb(55,255,255,255));
        brand.setBackground(brandBg);
        top.addView(brand,new LinearLayout.LayoutParams(-2,dp(42)));
        head.addView(top);

        HorizontalScrollView navScroll=new HorizontalScrollView(this);
        navScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout nav=new LinearLayout(this);
        nav.setPadding(0,dp(8),0,dp(4));
        String[] n={"DOMŮ","RÁDIO","POČASÍ","DOPRAVA","VÍCE"};
        int[] cols={TEAL,PURPLE,BLUE,ORANGE,PINK};
        View.OnClickListener[] ls={v->home(),v->radio(),v->weather(),v->transport(),v->more()};
        for(int i=0;i<n.length;i++){
            TextView b=tv(n[i],theme==4?13:15,themeNavText(cols[i]));
            b.setGravity(Gravity.CENTER);
            b.setTypeface(android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD));
            b.setPadding(dp(theme==4?16:22),0,dp(theme==4?16:22),0);
            b.setMinHeight(dp(theme==4?48:54));
            b.setBackground(themeNavDrawable(cols[i]));
            b.setOnClickListener(ls[i]);
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-2,dp(54));
            if(i>0)bp.setMargins(dp(8),0,0,0);
            nav.addView(b,bp);
        }

        // Compact floating voice assistant button in the top navigation.
        voiceTop=tv("🎙",theme==4?40:44,Color.WHITE);
        voiceTop.setGravity(Gravity.CENTER);
        voiceTop.setTypeface(android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD));
        voiceTop.setContentDescription("Hlasový asistent");
        voiceTop.setBackground(themeNavDrawable(PURPLE));
        voiceTop.setOnClickListener(v->voiceAssistant());
        LinearLayout.LayoutParams voiceLp=new LinearLayout.LayoutParams(dp(108),dp(108));
        voiceLp.setMargins(dp(10),0,0,0);
        nav.addView(voiceTop,voiceLp);

        navScroll.addView(nav);
        head.addView(navScroll);

        statusStrip=tv("🛰 GPS • — satelitů   |   🌡 — °C   |   ○ RÁDIO",10,MUTED);
        statusStrip.setGravity(Gravity.CENTER);
        statusStrip.setTypeface(android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD));
        statusStrip.setPadding(dp(8),0,dp(8),0);
        statusStrip.setBackground(themeActionDrawable(TEAL));
        head.addView(statusStrip,new LinearLayout.LayoutParams(-1,dp(30)));

        root.addView(head);

        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        content=new ReorderLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14),dp(2),dp(14),dp(28));
        scroll.addView(content);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        bottomNav=null;
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=30){
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars());
                head.setPadding(dp(18),bars.top+dp(8),dp(18),dp(6));
                content.setPadding(dp(14),dp(2),dp(14),bars.bottom+dp(28));
            }
            return insets;
        });
        setContentView(root);
        root.requestApplyInsets();
        webOpen=false;
    }
    void updateStatusStrip(){
        if(statusStrip==null)return;
        String wt=getSharedPreferences("kj",0).getString("weather_temp","— °C");
        String st=playing?"● "+names[Math.max(0,Math.min(station,names.length-1))]:"○ RÁDIO";
        statusStrip.setText("🛰 GPS • "+(satGps+satGlonass+satGalileo+satBeidou)+" satelitů   |   🌡 "+wt+"   |   "+st);
    }

    void speakVoice(String text){
        if(!ttsReady||tts==null)return;
        try{tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"KJ");}catch(Exception ignored){}
    }

    void startVoiceAnimation(){
        voiceAnimating=true;
        if(voiceTop!=null){
            voiceTop.setText("🔴");
            voiceTop.setScaleX(1.0f);voiceTop.setScaleY(1.0f);
            voiceTop.setAlpha(1f);
            voiceHandler.post(new Runnable(){public void run(){
                if(!voiceAnimating||voiceTop==null)return;
                voiceTop.animate().scaleX(1.12f).scaleY(1.12f).alpha(.72f).setDuration(360).withEndAction(()->{
                    if(!voiceAnimating||voiceTop==null)return;
                    voiceTop.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(360).withEndAction(()->{
                        if(voiceAnimating)voiceHandler.post(this);
                    }).start();
                }).start();
            }});
        }
    }

    void stopVoiceAnimation(){
        voiceAnimating=false;
        voiceHandler.removeCallbacksAndMessages(null);
        if(voiceTop!=null){voiceTop.animate().cancel();voiceTop.setScaleX(1f);voiceTop.setScaleY(1f);voiceTop.setAlpha(1f);voiceTop.setText("🎙");}
    }

    void clear(String s){content.removeAllViews();title.setText(s);current=s;updateBottom();updateStatusStrip();}

    void updateBottom(){
        if(bottomNav==null)return;
        for(int i=0;i<bottomNav.getChildCount();i++){
            TextView t=(TextView)bottomNav.getChildAt(i);
            boolean active=i==index(current);
            t.setBackground(active?themeActionDrawable(new int[]{TEAL,PURPLE,BLUE,ORANGE,PINK}[i]):null);
            t.setTextColor(active?TEXT:new int[]{TEAL,PURPLE,BLUE,ORANGE,PINK}[i]);
        }
    }

    int index(String s){if("RÁDIO".equals(s))return 1;if("POČASÍ".equals(s))return 2;if("DOPRAVA".equals(s))return 3;if("VÍCE".equals(s))return 4;return 0;}

    void home(){
        if(content==null){shell();}
        clear("DOMŮ");

        LinearLayout hero=new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(0,0,0,dp(18));
        GradientDrawable hb=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{Color.rgb(12,26,38),Color.rgb(32,18,48)});
        hb.setCornerRadius(dp(28));
        hero.setBackground(hb);

        weatherScene=new WeatherSceneFull(this);
        hero.addView(weatherScene,new LinearLayout.LayoutParams(-1,dp(275)));

        LinearLayout hi=new LinearLayout(this);
        hi.setOrientation(LinearLayout.VERTICAL);
        hi.setPadding(dp(20),dp(16),dp(20),0);
        TextView cap=label("DNEŠNÍ PALUBNÍ DESKA");cap.setTextColor(TEAL);hi.addView(cap);
        TextView welcome=tv("NA CESTÁCH",31,TEXT);
        welcome.setTypeface(android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD));
        hi.addView(welcome);
        hi.addView(tv(new SimpleDateFormat("EEEE d. MMMM",new Locale("cs","CZ")).format(new Date()),14,MUTED));
        gap(hi,dp(10));
        location=tv("●  Zjišťuji polohu…",14,TEXT);
        location.setTypeface(android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD));
        hi.addView(location);
        LinearLayout wr=new LinearLayout(this);wr.setGravity(Gravity.CENTER_VERTICAL);
        temp=tv("— °C",44,TEXT);temp.setTypeface(android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD));
        wr.addView(temp,new LinearLayout.LayoutParams(0,dp(62),1));
        condition=tv("Počasí se načítá…",13,MUTED);condition.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);condition.setMaxLines(4);
        wr.addView(condition,new LinearLayout.LayoutParams(0,dp(62),1));
        hi.addView(wr);
        hero.addView(hi);
        content.addView(hero);

        LinearLayout quickPanel=panel();
        quickPanel.setBackground(themeWindowGradient(13,24));
        heading(quickPanel,"⚡ RYCHLÉ OVLÁDÁNÍ","Nejčastější akce jedním dotykem");
        LinearLayout qr1=new LinearLayout(this);
        TextView qKiss=action("KISS",PURPLE,v->{station=findStation("kiss");playing=false;radio();toggle();speakVoice("Spouštím Rádio KISS");});
        TextView qMap=action("MAPY",TEAL,v->{map();speakVoice("Otevírám mapy");});
        TextView qDrive=action("🚗 JEDU",ORANGE,v->{driveDashboard();speakVoice("Spouštím jízdní režim");});
        qr1.addView(qKiss,new LinearLayout.LayoutParams(0,dp(64),1));
        qr1.addView(qMap,new LinearLayout.LayoutParams(0,dp(64),1));
        LinearLayout.LayoutParams qdp=new LinearLayout.LayoutParams(0,dp(64),1);qdp.setMargins(dp(7),0,0,0);
        qr1.addView(qDrive,qdp);
        quickPanel.addView(qr1);
        LinearLayout qr2=new LinearLayout(this);
        TextView qFuel=action("⛽ BENZÍN",GREEN,v->{fuel();speakVoice("Otevírám palivo");});
        TextView qWeather=action("POČASÍ",BLUE,v->{weather();speakVoice("Otevírám počasí");});
        TextView qRadio=action("RÁDIO",PINK,v->{radio();speakVoice("Otevírám rádio");});
        qr2.addView(qFuel,new LinearLayout.LayoutParams(0,dp(64),1));
        LinearLayout.LayoutParams q2=new LinearLayout.LayoutParams(0,dp(64),1);q2.setMargins(dp(7),0,0,0);qr2.addView(qWeather,q2);
        LinearLayout.LayoutParams q3=new LinearLayout.LayoutParams(0,dp(64),1);q3.setMargins(dp(7),0,0,0);qr2.addView(qRadio,q3);
        quickPanel.addView(qr2);
        content.addView(quickPanel);

        // PROMINENT CAR NAVIGATION CARD — voice destination + route on the main dashboard.
        LinearLayout navCard=panel();
        navCard.setBackground(themeWindowGradient(0,26));
        heading(navCard,"🧭 KAM JEDU?","Navigace je přímo na hlavním displeji autorádia");
        EditText navTarget=input("Řekni nebo napiš cíl…");
        navCard.addView(navTarget,new LinearLayout.LayoutParams(-1,dp(62)));

        gap(navCard,dp(10));
        LinearLayout navRow=new LinearLayout(this);
        TextView navVoice=action("🎙 ŘÍCT CÍL",PURPLE,v->voiceDestination(navTarget));
        LinearLayout.LayoutParams nvp=new LinearLayout.LayoutParams(0,dp(76),1);
        navRow.addView(navVoice,nvp);
        TextView navGo=action("🧭 NAVIGOVAT",TEAL,v->startNavigation(navTarget.getText().toString().trim()));
        LinearLayout.LayoutParams ngp=new LinearLayout.LayoutParams(0,dp(76),1);
        ngp.setMargins(dp(9),0,0,0);
        navRow.addView(navGo,ngp);
        navCard.addView(navRow);

        TextView navHint=tv("Hlasem řekni třeba „Ostrava hlavní nádraží“ → potom stiskni NAVIGOVAT.",13,MUTED);
        navHint.setPadding(dp(4),dp(8),dp(4),0);
        navCard.addView(navHint);
        content.addView(navCard);

        LinearLayout videoCard=panel();
        videoCard.setBackground(themeWindowGradient(1,26));
        heading(videoCard,"▶ VIDEO","Videa z USB / SD / úložiště, YouTube a VLC");
        LinearLayout videoRow=new LinearLayout(this);
        TextView videoBtn=action("VIDEO",PINK,v->rearVideo());
        videoRow.addView(videoBtn,new LinearLayout.LayoutParams(0,66,1));
        TextView ytBtn=action("YOUTUBE",PINK,v->openYouTube());
        LinearLayout.LayoutParams ytp=new LinearLayout.LayoutParams(0,66,1); ytp.setMargins(dp(8),0,0,0);
        videoRow.addView(ytBtn,ytp);
        TextView vlcBtn=action("VLC",ORANGE,v->openVlc());
        LinearLayout.LayoutParams vlcp=new LinearLayout.LayoutParams(0,66,1); vlcp.setMargins(dp(8),0,0,0);
        videoRow.addView(vlcBtn,vlcp);
        videoCard.addView(videoRow);
        TextView videoHint=tv("VLC se otevře, pokud je nainstalované. Jinak nabídnu jeho instalaci z Obchodu Play.",13,MUTED);
        videoHint.setPadding(0,8,0,0);
        videoCard.addView(videoHint);
        content.addView(videoCard);

        LinearLayout dash=panel();
        dash.setBackground(themeWindowGradient(2,24));
        heading(dash,"RYCHLÁ PALUBNÍ DATA","Aktuálně z GPS autorádia");
        LinearLayout dr=new LinearLayout(this);
        TextView ds=statCard("—","km/h",TEAL); dr.addView(ds,new LinearLayout.LayoutParams(0,82,1));
        TextView ss=statCard(String.valueOf(satGps+satGlonass+satGalileo+satBeidou),"satelitů",BLUE); LinearLayout.LayoutParams ssp=new LinearLayout.LayoutParams(0,82,1);ssp.setMargins(7,0,0,0);dr.addView(ss,ssp);
        TextView acc=statCard("—","GPS přesnost",PURPLE); LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(0,82,1);ap.setMargins(7,0,0,0);dr.addView(acc,ap);
        dash.addView(dr);
        TextView dashHint=tv("🛰 GPS / GLONASS / Galileo / BeiDou • poloha se obnovuje průběžně",12,MUTED);dashHint.setPadding(0,8,0,0);dash.addView(dashHint);
        LinearLayout db=new LinearLayout(this);
        TextView driveBtn=action("🚗 PALUBNÍ DISPLEJ",ORANGE,v->driveDashboard());db.addView(driveBtn,new LinearLayout.LayoutParams(0,58,1));
        TextView gpsBtn=action("🛰 GPS CENTRUM",BLUE,v->gpsCenter());LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(0,58,1);gp.setMargins(8,0,0,0);db.addView(gpsBtn,gp);
        dash.addView(db);
        content.addView(dash);

        LinearLayout radio=panel();
        radio.setBackground(themeWindowGradient(3,24));
        LinearLayout rh=new LinearLayout(this);rh.setGravity(Gravity.CENTER_VERTICAL);
        TextView rt=label("RÁDIO • ŽIVĚ");rt.setTextColor(PURPLE);rh.addView(rt,new LinearLayout.LayoutParams(0,-2,1));
        rh.addView(tv(playing?"● HRAJE":"○ PŘIPRAVENO",11,playing?TEAL:MUTED));
        radio.addView(rh);
        TextView rn=tv(names[station],30,TEXT);rn.setTypeface(android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD));radio.addView(rn);
        radio.addView(tv(subs[station],13,MUTED));
        spectrum=new SpectrumView(this);spectrum.setActive(playing);radio.addView(spectrum,new LinearLayout.LayoutParams(-1,dp(150)));
        radio.addView(action(playing?"⏸ PAUZA":"▶ PŘEHRÁT",PURPLE,v->toggle()));
        LinearLayout stations=new LinearLayout(this);stations.setPadding(0,dp(9),0,0);
        for(int i=0;i<names.length;i++){final int x=i;TextView b=action(names[i],i==station?PURPLE:CARD2,v->{station=x;home();});b.setTextSize(12);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,dp(44),1);bp.setMargins(i==0?0:dp(6),0,0,0);stations.addView(b,bp);}
        radio.addView(stations);content.addView(radio);

        LinearLayout fmCard=panel();
        fmCard.setBackground(themeWindowGradient(4,24));
        heading(fmCard,"FM RÁDIO","Vestavěný tuner autorádia • ovládání přes systémové FM rádio");
        TextView fmInfo=tv("📻 Pozemní FM • 87,5–108 MHz",18,TEXT);
        fmInfo.setTypeface(android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD));
        fmCard.addView(fmInfo);
        gap(fmCard,8);
        TextView fmOpen=action("📻 OTEVŘÍT FM RÁDIO",TEAL,v->openFmRadio());
        fmOpen.setMinHeight(dp(76));
        fmCard.addView(fmOpen);
        content.addView(fmCard);

        LinearLayout driveCard=panel();
        driveCard.setBackground(themeWindowGradient(5,24));
        heading(driveCard,"JÍZDA • SMART ROADSTER","Palubní displej z GPS • bez OBD a bez propojení s autem");
        TextView driveOpen=action("🚗  OTEVŘÍT PALUBNÍ DISPLEJ",ORANGE,v->driveDashboard());
        driveOpen.setMinHeight(dp(78));
        driveCard.addView(driveOpen);
        TextView driveInfo=tv("Rychlost • trasa • výška • směr • přesnost GPS • průměr • maximum",13,MUTED);
        driveInfo.setPadding(0,8,0,0);
        driveCard.addView(driveInfo);
        content.addView(driveCard);

        LinearLayout quick=panel();
        heading(quick,"RYCHLÉ CENTRUM","Nejdůležitější věci pro řidiče");
        String[] q={"🅿 PARKOVÁNÍ","📍 KOLEM MĚ","⛽ PALIVO","📹 KAMERY","🏔 VÝLETY","🚨 POMOC","🔧 AUTOSERVIS","☕ ODPOČÍVADLA"};
        int[] qc={BLUE,TEAL,GREEN,PURPLE,ORANGE,PINK,BLUE,GREEN};
        View.OnClickListener[] ql={v->searchMap("parkoviště"),v->aroundMe(),v->fuel(),v->cameras(),v->trips(),v->emergency(),v->searchMap("autoservis"),v->searchMap("odpočívadlo")};
        for(int row=0;row<q.length;row+=2){
            LinearLayout rr=new LinearLayout(this);
            for(int col=0;col<2;col++){int k=row+col;TextView b=action(q[k],qc[k],ql[k]);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,dp(78),1);if(col>0)bp.setMargins(dp(8),0,0,0);rr.addView(b,bp);}
            if(row>0)rr.setPadding(0,dp(8),0,0);quick.addView(rr);
        }
        content.addView(quick);

        weatherPreview();
        transportHome();
        tankHome();
        calendarHome();
        roadToolsHome();
        ((ReorderLayout)content).restoreSavedOrder();
        ((ReorderLayout)content).applyHidden();
    }

    void radioHome(){
        LinearLayout p=panel();p.setBackground(themeWindowGradient(6,26));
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
        LinearLayout p=panel();p.setBackground(themeWindowGradient(7,26));
        heading(p,"mBENZIN","Ceny benzínu a nafty podle místa");
        TextView info=tv("⛽  Rychle zjistit cenu paliva v okolí",17,TEXT);info.setTypeface(null,1);p.addView(info);
        gap(p,8);
        p.addView(action("OTEVŘÍT mBENZIN",GREEN,v->web("https://www.mbenzin.cz/")));
        content.addView(p);
    }

    void gpsCenter(){
        clear("GPS CENTRUM");
        LinearLayout p=panel();
        heading(p,"GPS CENTRUM","Autorádio + dostupné GNSS konstelace");
        TextView big=tv("🛰",52,TEXT);big.setGravity(Gravity.CENTER);p.addView(big,new LinearLayout.LayoutParams(-1,75));
        String[][] rows={{"GPS",String.valueOf(satGps)},{"GLONASS",String.valueOf(satGlonass)},{"Galileo",String.valueOf(satGalileo)},{"BeiDou",String.valueOf(satBeidou)},{"QZSS",String.valueOf(satQzss)}};
        for(String[] row:rows){ LinearLayout rr=new LinearLayout(this); TextView a=tv(row[0],17,TEXT);rr.addView(a,new LinearLayout.LayoutParams(0,54,1)); TextView b=tv(row[1]+" sat.",22,TEAL);b.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);rr.addView(b,new LinearLayout.LayoutParams(0,54,1));p.addView(rr); }
        gap(p,8);
        p.addView(tv(String.format(Locale.US,"📍 %.6f, %.6f",lat,lon),15,TEXT));
        p.addView(tv("Wi‑Fi hotspot poskytuje internet, ale sám o sobě nepředává GPS telefonu.",13,MUTED));
        p.addView(action("🔄 OBNOVIT GPS",BLUE,v->{locationStarted=false;startLocation();gpsCenter();}));
        content.addView(p);
    }

    void weatherPreview(){
        LinearLayout p=panel();heading(p,"POČASÍ","Aktuální počasí podle GPS");
        weatherVisual=new WeatherVisualView(this);
        p.addView(weatherVisual,new LinearLayout.LayoutParams(-1,170));

        LinearLayout info=new LinearLayout(this);
        info.setGravity(Gravity.CENTER_VERTICAL);
        info.setPadding(dp(6),dp(8),dp(6),dp(2));

        weatherMiniTemp=tv("— °C",34,TEXT);
        weatherMiniTemp.setTypeface(android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD));
        info.addView(weatherMiniTemp,new LinearLayout.LayoutParams(0,dp(52),1));

        weatherMiniCondition=tv("Počasí se načítá…",14,MUTED);
        weatherMiniCondition.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        weatherMiniCondition.setMaxLines(3);
        info.addView(weatherMiniCondition,new LinearLayout.LayoutParams(0,dp(52),1));
        p.addView(info);

        LinearLayout r=new LinearLayout(this);r.setPadding(0,dp(8),0,0);
        TextView w=action("OTEVŘÍT POČASÍ",BLUE,v->weather());r.addView(w,new LinearLayout.LayoutParams(0,56,1));
        TextView cal=action("KALENDÁŘ",ORANGE,v->calendar());LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,56,1);cp.setMargins(8,0,0,0);r.addView(cal,cp);
        p.addView(r);content.addView(p);
    }

    void tankHome(){
        LinearLayout p=panel();heading(p,"TANKOVÁNÍ & SPOTŘEBA","Vyber auto, zapisuj tankování a sleduj skutečnou spotřebu");
        String car=getSharedPreferences("kj",0).getString("car","Moje auto");
        String fuel=getSharedPreferences("kj",0).getString("fuelType","Nafta");
        TextView info=tv("🚗  "+car+"  •  "+fuel,17,TEXT);info.setTypeface(null,1);p.addView(info);
        gap(p,8);
        LinearLayout r=new LinearLayout(this);
        TextView carBtn=action("🚗 VYBRAT AUTO",PURPLE,v->vehicleSetup());r.addView(carBtn,new LinearLayout.LayoutParams(0,58,1));
        TextView add=action("⛽ TANKOVÁNÍ",GREEN,v->addFuel());LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(0,58,1);ap.setMargins(8,0,0,0);r.addView(add,ap);
        p.addView(r);gap(p,8);
        p.addView(action("📊 SPOTŘEBA A STATISTIKY",BLUE,v->fuelStats()));
        content.addView(p);
    }

    void vehicleSetup(){
        clear("MOJE AUTO");
        LinearLayout p=panel();heading(p,"MOJE AUTO","Nastav si vozidlo pro výpočet spotřeby");
        EditText car=input("Značka a model");car.setText(getSharedPreferences("kj",0).getString("car",""));p.addView(car);gap(p,8);
        Spinner sp=new Spinner(this);
        String[] fuels={"Benzín","Nafta","LPG","CNG","Elektro"};
        ArrayAdapter<String> ad=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,fuels);sp.setAdapter(ad);
        String old=getSharedPreferences("kj",0).getString("fuelType","Nafta");
        for(int i=0;i<fuels.length;i++)if(fuels[i].equals(old))sp.setSelection(i);
        p.addView(sp);gap(p,8);
        p.addView(action("💾 ULOŽIT AUTO",TEAL,v->{
            String name=car.getText().toString().trim();if(name.isEmpty())name="Moje auto";
            getSharedPreferences("kj",0).edit().putString("car",name).putString("fuelType",sp.getSelectedItem().toString()).apply();
            home();
        }));
        content.addView(p);
    }

    void addFuel(){
        clear("TANKOVÁNÍ");
        LinearLayout p=panel();heading(p,"NOVÉ TANKOVÁNÍ","Zapiš tankování a aplikace spočítá skutečnou spotřebu");
        EditText odo=input("Tachometr • km");p.addView(odo);gap(p,8);
        EditText liters=input("Natankováno • litry");p.addView(liters);gap(p,8);
        EditText price=input("Cena za litr • Kč");p.addView(price);gap(p,8);
        p.addView(action("⛽ ULOŽIT TANKOVÁNÍ",GREEN,v->{
            try{
                double o=Double.parseDouble(odo.getText().toString().replace(",",".")); 
                double l=Double.parseDouble(liters.getText().toString().replace(",","."));
                double pr=Double.parseDouble(price.getText().toString().replace(",","."));
                if(o<=0||l<=0||pr<=0)throw new Exception();
                android.content.SharedPreferences sp=getSharedPreferences("kj",0);
                String old=sp.getString("fuel_history","");
                String entry=String.format(Locale.US,"%.0f|%.2f|%.2f|%d",o,l,pr,System.currentTimeMillis());
                String hist=old.isEmpty()?entry:old+";"+entry;
                double cons=-1;
                String[] rows=hist.split(";");
                if(rows.length>=2){
                    String[] prev=rows[rows.length-2].split("\\|");
                    double po=Double.parseDouble(prev[0]);
                    if(o>po)cons=l*100.0/(o-po);
                }
                sp.edit().putString("fuel_history",hist)
                  .putFloat("lastOdo",(float)o).putFloat("lastLiters",(float)l)
                  .putFloat("lastPrice",(float)pr).putFloat("lastConsumption",(float)cons).apply();
                fuelStats();
            }catch(Exception e){
                Toast.makeText(this,"Zadej platný tachometr, litry a cenu.",Toast.LENGTH_SHORT).show();
            }
        }));
        gap(p,8);
        p.addView(action("📊 OTEVŘÍT STATISTIKY",BLUE,v->fuelStats()));
        content.addView(p);
    }

    void fuelStats(){
        clear("SPOTŘEBA");
        LinearLayout p=panel();heading(p,"SPOTŘEBA & STATISTIKY","Přehled podle všech uložených tankování");
        android.content.SharedPreferences sp=getSharedPreferences("kj",0);
        String car=sp.getString("car","Moje auto"), fuel=sp.getString("fuelType","Nafta");
        p.addView(tv("🚗 "+car+"  •  "+fuel,17,TEXT));
        String hist=sp.getString("fuel_history","");
        String[] rows=hist.isEmpty()?new String[0]:hist.split(";");
        double totalL=0,totalCost=0,km=0,avg=-1,firstOdo=-1,lastOdo=-1;
        if(rows.length>0){
            try{
                for(String row:rows){
                    String[] z=row.split("\\|");
                    double o=Double.parseDouble(z[0]), l=Double.parseDouble(z[1]), pr=Double.parseDouble(z[2]);
                    totalL+=l;totalCost+=l*pr;
                    if(firstOdo<0)firstOdo=o;lastOdo=o;
                }
                if(rows.length>=2 && lastOdo>firstOdo)km=lastOdo-firstOdo;
                if(km>0)avg=totalL*100/km;
            }catch(Exception ignored){}
        }
        gap(p,12);
        LinearLayout cards=new LinearLayout(this);
        TextView c1=statCard(avg>0?String.format(Locale.US,"%.2f",avg):"—","l / 100 km",TEAL);cards.addView(c1,new LinearLayout.LayoutParams(0,92,1));
        TextView c2=statCard(String.format(Locale.US,"%.0f",km),"km",BLUE);LinearLayout.LayoutParams c2p=new LinearLayout.LayoutParams(0,92,1);c2p.setMargins(7,0,0,0);cards.addView(c2,c2p);
        TextView c3=statCard(String.format(Locale.US,"%.0f Kč",totalCost),"celkem",ORANGE);LinearLayout.LayoutParams c3p=new LinearLayout.LayoutParams(0,92,1);c3p.setMargins(7,0,0,0);cards.addView(c3,c3p);
        p.addView(cards);gap(p,10);
        if(km>0){
            double perKm=totalCost/km;
            p.addView(tv(String.format(Locale.US,"Průměrná cena: %.2f Kč/km  •  %.2f Kč/100 km",perKm,perKm*100),15,MUTED));
        }else p.addView(tv("Přidej alespoň dvě tankování a spočítáme skutečnou spotřebu.",14,MUTED));
        gap(p,10);
        p.addView(action("⛽ PŘIDAT TANKOVÁNÍ",GREEN,v->addFuel()));gap(p,7);
        p.addView(action("🚗 ZMĚNIT AUTO",PURPLE,v->vehicleSetup()));
        if(rows.length>0){
            gap(p,12);
            TextView h=tv("POSLEDNÍ TANKOVÁNÍ",14,MUTED);h.setTypeface(null,1);p.addView(h);
            for(int i=Math.max(0,rows.length-3);i<rows.length;i++){
                try{
                    String[] z=rows[i].split("\\|");
                    p.addView(tv(String.format(Locale.US,"⛽  %.0f km   •   %.1f l   •   %.2f Kč/l",Double.parseDouble(z[0]),Double.parseDouble(z[1]),Double.parseDouble(z[2])),15,TEXT));
                }catch(Exception ignored){}
            }
        }
        content.addView(p);
    }

    TextView statCard(String value,String label,int color){
        TextView t=tv(value+"\\n"+label,17,TEXT);t.setGravity(Gravity.CENTER);t.setTypeface(null,1);t.setBackground(themeActionDrawable(color));return t;
    }

    void journeyHome(){
        LinearLayout p=panel();heading(p,"MOJE CESTA","Napiš nebo řekni, kam chceš jet");
        LinearLayout row=new LinearLayout(this);
        EditText from=input("Odkud");from.setText("Moje poloha");row.addView(from,new LinearLayout.LayoutParams(0,58,1));
        EditText to=input("Kam");LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(0,58,1);tp.setMargins(8,0,0,0);row.addView(to,tp);p.addView(row);
        gap(p,8);
        LinearLayout vr=new LinearLayout(this);
        TextView voice=action("🎙  ŘÍCT CÍL",PURPLE,v->voiceDestination(to));
        TextView search=action("🧭  VYHLEDAT TRASU",TEAL,v->startNavigation(to.getText().toString().trim()));
        vr.addView(voice,new LinearLayout.LayoutParams(0,68,1));
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(0,68,1);sp.setMargins(8,0,0,0);vr.addView(search,sp);
        p.addView(vr);
        TextView hint=tv("Můžeš říct třeba: „Ostrava, Forum Nová Karolina“ nebo „Praha hlavní nádraží“.",13,MUTED);
        hint.setPadding(4,8,4,0);p.addView(hint);
        content.addView(p);
    }
    EditText input(String hint){
        EditText e=new EditText(this);e.setHint(hint);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setSingleLine(true);e.setTextSize(16);e.setPadding(14,0,14,0);e.setBackground(bg(CARD2,18));return e;
    }

    void roadToolsHome(){
        LinearLayout p=panel();heading(p,"NA CESTÁCH","Všechny důležité nástroje přehledně pod sebou");
        String[] n={
            "🧭 NAVIGACE","🎙 HLASOVÉ CÍLE","🅿 PARKOVÁNÍ","☕ ODPOČÍVADLA","🚨 POMOC","🏔 VÝLETY",
            "📹 KAMERY","📍 KOLEM MĚ","🔧 AUTOSERVIS","⛽ PALIVO",
            "📅 KALENDÁŘ","🗺 MAPA","🎨 VZHLED","🇨🇿 ZNÁMKA"
        };
        int[] co={TEAL,PURPLE,BLUE,GREEN,PINK,ORANGE,BLUE,TEAL,PURPLE,GREEN,ORANGE,PURPLE,TEAL,PINK};
        View.OnClickListener[] ls={
            v->routeDialog(),
            v->routeDialog(),
            v->searchMap("parkoviště"),
            v->searchMap("odpočívadlo"),
            v->emergency(),
            v->trips(),
            v->cameras(),
            v->aroundMe(),
            v->searchMap("autoservis"),
            v->fuel(),
            v->calendar(),
            v->map(),
            v->themeMenu(),
            v->web("https://edalnice.cz/")
        };
        for(int i=0;i<n.length;i++){
            TextView b=action(n[i],co[i],ls[i]);
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,68);
            if(i>0) bp.setMargins(0,7,0,0);
            p.addView(b,bp);
        }
        content.addView(p);
    }

    void emergency(){
        clear("POMOC");
        LinearLayout p=panel();heading(p,"POMOC NA CESTĚ","Rychlý přístup k důležitým službám");
        p.addView(action("🚨 112 • TÍSŇOVÁ LINKA",PINK,v->call("112")));gap(p,8);
        p.addView(action("🚑 155 • ZÁCHRANNÁ SLUŽBA",PINK,v->call("155")));gap(p,8);
        p.addView(action("🚓 158 • POLICIE",BLUE,v->call("158")));gap(p,8);
        p.addView(action("🚒 150 • HASIČI",ORANGE,v->call("150")));gap(p,8);
        p.addView(action("📍 NAJÍT AUTOSERVIS",GREEN,v->searchMap("autoservis")));content.addView(p);
    }

    void call(String number){
        try{startActivity(new Intent(Intent.ACTION_DIAL,Uri.parse("tel:"+number)));}catch(Exception ignored){}
    }

    void trips(){
        clear("VÝLETY");
        LinearLayout p=panel();heading(p,"KAM NA VÝLET","Místa, která můžeš otevřít rovnou v mapě");
        p.addView(action("🏔 ROZHLEDNY V OKOLÍ",ORANGE,v->searchMap("rozhledna")));gap(p,8);
        p.addView(action("🏰 HRADY A ZÁMKY",PURPLE,v->searchMap("hrad zámek")));gap(p,8);
        p.addView(action("🌲 PŘÍRODA A VÝLETY",GREEN,v->searchMap("přírodní zajímavost")));gap(p,8);
        p.addView(action("🌊 PŘEHRADY A VODNÍ PLOCHY",BLUE,v->searchMap("přehrada")));gap(p,8);
        p.addView(action("🍴 RESTAURACE",PINK,v->searchMap("restaurace")));content.addView(p);
        LinearLayout q=panel();heading(q,"TIP","Rychlý výlet z Ostravy");q.addView(action("BESKYDY",TEAL,v->searchMap("Beskydy výlet")));content.addView(q);
    }

    void transportHome(){
        LinearLayout p=panel();heading(p,"DOPRAVA","Ostrava • DPO • vlaky");
        LinearLayout r=new LinearLayout(this);
        TextView a=action("DPO ODJEZDY",ORANGE,v->liveDpo());a.setTextSize(13);r.addView(a,new LinearLayout.LayoutParams(0,64,1));
        TextView b=action("DPO VOZIDLA",BLUE,v->web("https://dashboard.dpo.cz/apps/vehicles"));b.setTextSize(13);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,64,1);bp.setMargins(8,0,0,0);r.addView(b,bp);
        TextView c=action("ČD SPOJENÍ",PURPLE,v->web("https://www.cd.cz/spojeni-a-jizdenka/"));c.setTextSize(13);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,64,1);cp.setMargins(8,0,0,0);r.addView(c,cp);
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

        LinearLayout fm=panel();
        fm.setBackground(themeWindowGradient(8,28));
        heading(fm,"FM RÁDIO","Vestavěný FM tuner autorádia");
        TextView fi=tv("Pozemní FM • 87,5–108 MHz • RDS podle jednotky",17,TEXT);
        fi.setTypeface(null,1); fm.addView(fi); gap(fm,8);
        TextView fo=action("📻 OTEVŘÍT FM RÁDIO",TEAL,v->openFmRadio());
        fo.setMinHeight(76); fm.addView(fo);
        TextView fh=tv("KJ Na Cestách otevře systémové FM rádio v autorádiu. Tím zůstane zachované skutečné ovládání vestavěného tuneru.",13,MUTED);
        fh.setPadding(0,10,0,0); fm.addView(fh);
        content.addView(fm);

        LinearLayout p=panel();p.setBackground(themeWindowGradient(9,28));
        TextView l=label("ŽIVÉ INTERNETOVÉ RÁDIO");l.setTextColor(PURPLE);p.addView(l);
        TextView n=tv(names[station],48,TEXT);n.setTypeface(null,1);n.setGravity(Gravity.CENTER);n.setMaxLines(1);p.addView(n);
        TextView s=tv(subs[station],16,MUTED);s.setGravity(Gravity.CENTER);p.addView(s);
        spectrum=new SpectrumView(this);spectrum.setActive(playing);p.addView(spectrum,new LinearLayout.LayoutParams(-1,150));
        TextView state=tv(playing?"●  PRÁVĚ HRAJE":"○  PŘIPRAVENO",14,playing?TEAL:MUTED);state.setGravity(Gravity.CENTER);state.setTypeface(null,1);p.addView(state);
        TextView play=action(playing?"ZASTAVIT PŘEHRÁVÁNÍ":"PŘEHRÁT RÁDIO",PURPLE,v->toggle());play.setMinHeight(66);p.addView(play);content.addView(p);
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

        LinearLayout hero=panel();hero.setPadding(18,16,18,16);hero.setBackground(themeWindowGradient(10,28));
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

        LinearLayout hours=panel();hours.setPadding(14,14,14,14);hours.setBackground(themeWindowGradient(11,24));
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
        LinearLayout p=panel();heading(p,"NA CESTÁCH","Praktické nástroje na jednom místě");
        p.addView(action("🅿 PARKOVÁNÍ V OKOLÍ",BLUE,v->searchMap("parkoviště")));gap(p,8);
        p.addView(action("☕ ODPOČÍVADLA V OKOLÍ",GREEN,v->searchMap("odpočívadlo")));gap(p,8);
        p.addView(action("🚨 POMOC NA CESTĚ",PINK,v->emergency()));gap(p,8);
        p.addView(action("🏔 VÝLETY",ORANGE,v->trips()));gap(p,8);
        p.addView(action("🔧 AUTOSERVIS",PURPLE,v->searchMap("autoservis")));gap(p,8);
        p.addView(action("⛽ PALIVO",GREEN,v->fuel()));gap(p,8);
        p.addView(action("📅 KALENDÁŘ",ORANGE,v->calendar()));gap(p,8);
        p.addView(action("🗺 MAPA",PURPLE,v->map()));gap(p,8); p.addView(action("📹 KAMERY",BLUE,v->cameras()));gap(p,8); p.addView(action("🎨 VZHLED APLIKACE",TEAL,v->themeMenu()));content.addView(p);
        LinearLayout q=panel();heading(q,"DÁLNIČNÍ ZNÁMKA","Rychlý přístup k oficiálním informacím");
        q.addView(action("🇨🇿 DÁLNIČNÍ ZNÁMKA",TEAL,v->web("https://edalnice.cz/")));content.addView(q);
    }

    void rearVideo(){
        try { startActivity(new Intent(this, RearVideoActivity.class)); }
        catch(Exception e){ Toast.makeText(this,"Přehrávač zadního videa není dostupný.",Toast.LENGTH_SHORT).show(); }
    }

    void openYouTube(){
        try{
            Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse("vnd.youtube://"));
            i.setPackage("com.google.android.youtube");
            if(i.resolveActivity(getPackageManager())!=null){startActivity(i);return;}
        }catch(Exception ignored){}
        browser("https://www.youtube.com/");
    }

    void openVlc(){
        try{
            Intent i=getPackageManager().getLaunchIntentForPackage("org.videolan.vlc");
            if(i!=null){startActivity(i);return;}
        }catch(Exception ignored){}
        try{
            Intent store=new Intent(Intent.ACTION_VIEW,Uri.parse("market://details?id=org.videolan.vlc"));
            startActivity(store);
        }catch(Exception e){
            browser("https://play.google.com/store/apps/details?id=org.videolan.vlc");
        }
    }

    void startNavigation(String q){
        q=q==null?"":q.trim();
        if(q.isEmpty()){
            Toast.makeText(this,"Nejdřív napiš nebo řekni cíl.",Toast.LENGTH_SHORT).show();
            return;
        }
        // First try Google Maps turn-by-turn, but do not require a fixed package.
        try{
            Intent nav=new Intent(Intent.ACTION_VIEW,Uri.parse("google.navigation:q="+Uri.encode(q)+"&mode=d"));
            if(nav.resolveActivity(getPackageManager())!=null){ startActivity(nav); return; }
        }catch(Exception ignored){}
        // Explicit Google Maps package as a second attempt.
        try{
            Intent nav=new Intent(Intent.ACTION_VIEW,Uri.parse("google.navigation:q="+Uri.encode(q)+"&mode=d"));
            nav.setPackage("com.google.android.apps.maps");
            if(nav.resolveActivity(getPackageManager())!=null){ startActivity(nav); return; }
        }catch(Exception ignored){}
        // Mapy.com search keeps the destination in the search field.
        try{
            Intent mapy=new Intent(Intent.ACTION_VIEW,Uri.parse("https://mapy.com/cs/hledani?query="+Uri.encode(q)));
            mapy.addCategory(Intent.CATEGORY_BROWSABLE);
            startActivity(mapy); return;
        }catch(Exception ignored){}
        // Generic geo fallback for vendor navigation apps in car head units.
        try{
            Intent geo=new Intent(Intent.ACTION_VIEW,Uri.parse("geo:0,0?q="+Uri.encode(q)));
            startActivity(geo);
        }catch(Exception e){
            Toast.makeText(this,"Nepodařilo se otevřít navigaci pro: "+q,Toast.LENGTH_LONG).show();
        }
    }

    void routeDialog(){
        final EditText e=input("Kam jedete?");
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.addView(e);
        TextView v=action("🎙  ŘÍCT CÍL HLASem",PURPLE,x->voiceDestination(e));box.addView(v,new LinearLayout.LayoutParams(-1,60));
        new AlertDialog.Builder(this).setTitle("Naplánovat cestu").setMessage("Zadej cíl nebo ho řekni nahlas.").setView(box)
            .setNegativeButton("ZRUŠIT",null).setPositiveButton("NAVIGOVAT",(d,w)->{String q=e.getText().toString().trim();searchMap(q.isEmpty()?"Ostrava":q);}).show();
    }

    void voiceAssistant(){
        startVoiceAnimation();
        final EditText commandTarget=new EditText(this);
        commandTarget.setSingleLine(true);
        pendingVoiceTarget=commandTarget;
        try{
            if(Build.VERSION.SDK_INT>=23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},78);
                Toast.makeText(this,"Povol mikrofon a hlasový asistent se spustí automaticky.",Toast.LENGTH_LONG).show();
                return;
            }
            Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"cs-CZ");
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,"cs-CZ");
            i.putExtra(RecognizerIntent.EXTRA_PROMPT,"Co chceš spustit?");
            if(i.resolveActivity(getPackageManager())!=null){
                startActivityForResult(i,REQ_VOICE);
                voiceAssistantPending=true;
                return;
            }
        }catch(Exception ignored){}
        try{
            if(!SpeechRecognizer.isRecognitionAvailable(this)){
                Toast.makeText(this,"Hlasové rozpoznávání není na tomto zařízení dostupné.",Toast.LENGTH_LONG).show();
                stopVoiceAnimation();
                return;
            }
            if(speechRecognizer!=null)try{speechRecognizer.destroy();}catch(Exception ignored){}
            speechRecognizer=SpeechRecognizer.createSpeechRecognizer(this);
            speechRecognizer.setRecognitionListener(new android.speech.RecognitionListener(){
                public void onReadyForSpeech(Bundle p){}
                public void onBeginningOfSpeech(){}
                public void onRmsChanged(float r){}
                public void onBufferReceived(byte[] b){}
                public void onEndOfSpeech(){}
                public void onPartialResults(Bundle b){}
                public void onEvent(int a,Bundle b){}
                public void onError(int e){stopVoiceAnimation();Toast.makeText(MainActivity.this,"Nerozuměl jsem. Zkus to znovu.",Toast.LENGTH_SHORT).show();}
                public void onResults(Bundle b){
                    ArrayList<String> a=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if(a!=null&&!a.isEmpty()){stopVoiceAnimation();executeVoiceCommand(a.get(0));}
                }
            });
            Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"cs-CZ");
            i.putExtra(RecognizerIntent.EXTRA_PROMPT,"Co chceš spustit?");
            speechRecognizer.startListening(i);
        }catch(Exception e){
            Toast.makeText(this,"Hlasové ovládání není dostupné.",Toast.LENGTH_LONG).show();
        }
    }

    boolean voiceAssistantPending=false;

    void executeVoiceCommand(String raw){
        String q=raw==null?"":raw.toLowerCase(new Locale("cs","CZ")).trim();
        if(q.isEmpty())return;
        q=q.replace("prosím tě","").replace("prosím","").replace("spusť","").replace("spust","").replace("otevři","").replace("otevri","").trim();

        if(q.contains("kiss")){
            station=findStation("kiss"); playing=false; radio(); toggle(); speakVoice("Spouštím Rádio KISS"); toastVoice("Spouštím Rádio KISS");
        }else if(q.contains("blaník")||q.contains("blanik")){
            station=findStation("blaník"); playing=false; radio(); toggle(); speakVoice("Spouštím Rádio Blaník"); toastVoice("Spouštím Rádio Blaník");
        }else if(q.contains("hej radio")||q.contains("hej rádio")||q.contains("hejradio")){
            station=findStation("hej"); playing=false; radio(); toggle(); speakVoice("Spouštím HEJ rádio"); toastVoice("Spouštím HEJ rádio");
        }else if(q.contains("fresh")){
            station=findStation("fresh"); playing=false; radio(); toggle(); speakVoice("Spouštím Fresh");
        }else if(q.contains("evropa 2")||q.contains("evropa dva")||q.contains("evropa")){
            station=findStation("evropa"); playing=false; radio(); toggle(); speakVoice("Spouštím Evropu 2");
        }else if(q.contains("zastav rádio")||q.contains("zastav radio")||q.contains("stop rádio")||q.contains("stop radio")||q.equals("pauza")){
            stop(); speakVoice("Rádio zastaveno"); toastVoice("Rádio zastaveno");
        }else if(q.contains("nejbližší benz")||q.contains("nejblizsi benz")||q.contains("benzínka")||q.contains("benzinka")||q.contains("čerpací stanice")||q.contains("cerpaci stanice")){
            searchMap("čerpací stanice"); speakVoice("Hledám nejbližší čerpací stanice"); toastVoice("Hledám benzínku");
        }else if(q.contains("sateli")||q.contains("gps")||q.contains("kolik mám satelit")){
            int sat=satGps+satGlonass+satGalileo+satBeidou+satQzss+satOther;
            String msg="Mám "+sat+" satelitů.";
            toastVoice(msg); speakVoice(msg);
        }else if(q.contains("rychlost")||q.contains("jak rychle")){
            String msg=String.format(Locale.US,"Aktuální rychlost je %.0f kilometrů za hodinu.",driveLastKmh);
            toastVoice(msg); speakVoice(msg);
        }else if(q.contains("mapy")||q.contains("mapu")){
            map(); speakVoice("Otevírám mapy"); toastVoice("Otevírám mapy");
        }else if(q.contains("naviguj")||q.contains("navigace")||q.contains("navigaci")||q.contains("jeď do")||q.contains("jed do")||q.contains("vezmi mě do")||q.contains("vezmi me do")){
            String dest=q;
            String[] cuts={"naviguj do","naviguj","navigace do","navigaci do","jeď do","jed do","vezmi mě do","vezmi me do","do "};
            for(String cut:cuts)if(dest.startsWith(cut)){dest=dest.substring(cut.length()).trim();break;}
            if(dest.isEmpty()){map();return;}
            startNavigation(dest); speakVoice("Naviguji do "+dest); toastVoice("Naviguji do "+dest);
        }else if(q.contains("palub")||q.contains("dashboard")||q.contains("jízdní režim")||q.contains("jizdni rezim")||q.equals("jedu")){
            driveDashboard(); speakVoice("Spouštím jízdní režim"); toastVoice("Spouštím palubní displej");
        }else if(q.contains("paliv")||q.contains("naft")||q.contains("tank")){
            fuel(); speakVoice("Otevírám ceny paliv"); toastVoice("Otevírám palivo");
        }else if(q.contains("počas")||q.contains("pocasi")){
            weather(); speakVoice("Otevírám počasí"); toastVoice("Otevírám počasí");
        }else if(q.contains("dopr")||q.contains("kolona")||q.contains("zácpa")||q.contains("zaca")){
            transport(); speakVoice("Otevírám dopravu"); toastVoice("Otevírám dopravu");
        }else if(q.contains("kamera")||q.contains("kamery")){
            cameras(); speakVoice("Otevírám kamery"); toastVoice("Otevírám kamery");
        }else if(q.contains("youtube")){
            openYouTube(); speakVoice("Spouštím YouTube"); toastVoice("Spouštím YouTube");
        }else if(q.contains("vlc")){
            openVlc(); speakVoice("Spouštím VLC"); toastVoice("Spouštím VLC");
        }else if(q.contains("video")){
            rearVideo(); speakVoice("Otevírám video"); toastVoice("Otevírám video");
        }else if(q.contains("rádio")||q.contains("radio")){
            radio(); speakVoice("Otevírám rádio"); toastVoice("Otevírám rádio");
        }else if(q.contains("domů")||q.contains("doma")){
            home(); speakVoice("Otevírám domovskou stránku");
        }else{
            new AlertDialog.Builder(this).setTitle("Nerozuměl jsem příkazu")
                .setMessage("Řekl jsi: „"+raw+"“\n\nChceš to použít jako cíl navigace?")
                .setNegativeButton("ZRUŠIT",null)
                .setPositiveButton("NAVIGOVAT",(d,w)->{startNavigation(raw.trim());speakVoice("Naviguji do "+raw.trim());}).show();
        }
    }

    int findStation(String wanted){
        for(int i=0;i<names.length;i++){
            String n=names[i].toLowerCase(new Locale("cs","CZ"));
            if(n.contains(wanted)||wanted.contains(n))return i;
        }
        return 0;
    }

    void toastVoice(String s){
        Toast.makeText(this,s,Toast.LENGTH_SHORT).show();
    }

    void voiceDestination(final EditText target){
        pendingVoiceTarget=target;
        try{
            if(Build.VERSION.SDK_INT>=23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},77);
                Toast.makeText(this,"Povol mikrofon a hlasové zadání se spustí automaticky.",Toast.LENGTH_LONG).show();
                return;
            }
            // Prefer the system speech UI. This works on more Android car head units
            // than a direct SpeechRecognizer service.
            Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"cs-CZ");
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,"cs-CZ");
            i.putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE,"cs-CZ");
            i.putExtra(RecognizerIntent.EXTRA_PROMPT,"Řekni cíl cesty");
            if(i.resolveActivity(getPackageManager())!=null){
                startActivityForResult(i,REQ_VOICE);
                return;
            }
        }catch(Exception ignored){}
        // Fallback to the embedded SpeechRecognizer when the system UI is unavailable.
        try{
            if(!SpeechRecognizer.isRecognitionAvailable(this)){
                Toast.makeText(this,"Hlasové rozpoznávání není v této jednotce dostupné.",Toast.LENGTH_LONG).show();
                return;
            }
            if(speechRecognizer!=null)try{speechRecognizer.destroy();}catch(Exception ignored){}
            speechRecognizer=SpeechRecognizer.createSpeechRecognizer(this);
            speechRecognizer.setRecognitionListener(new android.speech.RecognitionListener(){
                public void onReadyForSpeech(Bundle p){}
                public void onBeginningOfSpeech(){}
                public void onRmsChanged(float r){}
                public void onBufferReceived(byte[] b){}
                public void onEndOfSpeech(){}
                public void onPartialResults(Bundle b){}
                public void onEvent(int a,Bundle b){}
                public void onError(int e){Toast.makeText(MainActivity.this,"Hlas se nepodařilo rozpoznat. Zkus to znovu.",Toast.LENGTH_SHORT).show();}
                public void onResults(Bundle b){
                    ArrayList<String> a=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if(a!=null&&!a.isEmpty()&&pendingVoiceTarget!=null){
                        pendingVoiceTarget.setText(a.get(0));
                        pendingVoiceTarget.setSelection(pendingVoiceTarget.length());
                    }
                }
            });
            Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"cs-CZ");
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,"cs-CZ");
            i.putExtra(RecognizerIntent.EXTRA_PROMPT,"Řekni cíl cesty");
            speechRecognizer.startListening(i);
        }catch(Exception e){
            Toast.makeText(this,"Hlasové zadávání není na této jednotce dostupné.",Toast.LENGTH_LONG).show();
        }
    }

    void toggle(){
        if(playing){stop();return;}
        final int token=++playToken;
        try{
            player=new MediaPlayer();
            final MediaPlayer requestedPlayer=player;
            player.setAudioAttributes(new AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).setUsage(AudioAttributes.USAGE_MEDIA).build());
            player.setDataSource(urls[station]);
            player.setOnPreparedListener(m->{
                if(token!=playToken || requestedPlayer!=player){try{m.release();}catch(Exception e){}return;}
                m.start(); startVisualizer(requestedPlayer); playing=true;updateStatusStrip();refreshPage();
            });
            player.setOnErrorListener((m,w,e)->{
                if(token==playToken){playing=false;if(m==player)player=null;Toast.makeText(this,"Stream se nepodařilo načíst.",Toast.LENGTH_LONG).show();refreshPage();}
                try{m.release();}catch(Exception ex){}return true;
            });
            player.prepareAsync();
        }catch(Exception e){if(token==playToken){player=null;playing=false;}Toast.makeText(this,"Chyba rádia.",Toast.LENGTH_SHORT).show();}
    }
    void startVisualizer(MediaPlayer mp){
        stopVisualizer();
        try{
            int session=mp.getAudioSessionId();
            if(session<=0)return;
            visualizer=new android.media.audiofx.Visualizer(session);
            visualizer.setCaptureSize(android.media.audiofx.Visualizer.getCaptureSizeRange()[1]);
            visualizer.setDataCaptureListener(new android.media.audiofx.Visualizer.OnDataCaptureListener(){
                public void onWaveFormDataCapture(android.media.audiofx.Visualizer v,byte[] w,int rate){}
                public void onFftDataCapture(android.media.audiofx.Visualizer v,byte[] fft,int rate){
                    if(spectrum!=null)spectrum.setFft(fft);
                }
            },android.media.audiofx.Visualizer.getMaxCaptureRate()/2,true,false);
            visualizer.setEnabled(true);
        }catch(Exception e){stopVisualizer();}
    }
    void stopVisualizer(){
        if(visualizer!=null){try{visualizer.setEnabled(false);}catch(Exception e){}try{visualizer.release();}catch(Exception e){}visualizer=null;}
        if(spectrum!=null)spectrum.clearFft();
    }

    void stop(){
        playToken++;
        MediaPlayer p=player;player=null;playing=false; stopVisualizer(); updateStatusStrip();
        if(p!=null){try{p.setOnPreparedListener(null);p.setOnErrorListener(null);}catch(Exception e){}try{p.stop();}catch(Exception e){}try{p.release();}catch(Exception e){}}
        refreshPage();
    }
    void refreshPage(){if("RÁDIO".equals(current))radio();else if("DOMŮ".equals(current))home();}

    void startLocation(){
        if(locationStarted)return;
        locationStarted=true;
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED &&
           checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
            locationStarted=false;
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},55);
            return;
        }
        try{
            android.content.SharedPreferences sp=getSharedPreferences("kj",0);
            long savedAt=sp.getLong("loc_time",0);
            if(savedAt>0 && System.currentTimeMillis()-savedAt<30*60*1000L){
                lat=Double.longBitsToDouble(sp.getLong("loc_lat",Double.doubleToLongBits(lat)));
                lon=Double.longBitsToDouble(sp.getLong("loc_lon",Double.doubleToLongBits(lon)));
                applyLocationValues();
            }
            lm=(LocationManager)getSystemService(LOCATION_SERVICE);
            Location x=lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            if(x==null)x=lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if(x!=null)applyLocation(x);
            listener=new LocationListener(){
                public void onLocationChanged(Location l){applyLocation(l);}
                public void onProviderEnabled(String p){}
                public void onProviderDisabled(String p){}
                public void onStatusChanged(String p,int s,Bundle b){}
            };
            if(lm.isProviderEnabled(LocationManager.GPS_PROVIDER))
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000,1,listener);
            if(lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER,2000,5,listener);
            startGnssStatus();
        }catch(Exception ignored){}
    }
    void applyLocationValues(){
        if(location!=null)location.setText(String.format(Locale.US,"●  %.4f, %.4f  •  GPS aktivní\n🛰 %s",lat,lon,satelliteSummary()));
        updateStatusStrip();
        if("DOMŮ".equals(current)){
            long now=System.currentTimeMillis();
            float[] d=new float[1];
            Location.distanceBetween(lat,lon,lastWeatherLat,lastWeatherLon,d);
            boolean moved=lastWeatherLat==999 || d[0]>1000;
            if(now-lastWeatherFetchMs>10*60*1000L || moved) weatherFetch(lat,lon);
        }
    }
    void applyLocation(Location x){
        lat=x.getLatitude();lon=x.getLongitude();
        getSharedPreferences("kj",0).edit()
            .putLong("loc_lat",Double.doubleToLongBits(lat))
            .putLong("loc_lon",Double.doubleToLongBits(lon))
            .putLong("loc_time",System.currentTimeMillis()).apply();
        applyLocationValues();
    }

    void weatherFetch(double la,double lo){
        lastWeatherFetchMs=System.currentTimeMillis(); lastWeatherLat=la; lastWeatherLon=lo;
        new Thread(()->{
            try{
                JSONObject result=null;
                Exception firstError=null;
                try{
                    String u="https://api.open-meteo.com/v1/forecast?latitude="+
                        String.format(Locale.US,"%.5f",la)+"&longitude="+
                        String.format(Locale.US,"%.5f",lo)+
                        "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,relative_humidity_2m"+
                        "&hourly=temperature_2m,precipitation_probability,weather_code"+
                        "&forecast_days=2&timezone=auto&temperature_unit=celsius&wind_speed_unit=kmh";
                    result=getJson(u);
                }catch(Exception e){firstError=e;}

                double t; double ap; double wind; int hu; int code; String fh="";
                if(result!=null && result.has("current")){
                    JSONObject cur=result.getJSONObject("current");
                    t=cur.getDouble("temperature_2m");
                    ap=cur.optDouble("apparent_temperature",t);
                    wind=cur.optDouble("wind_speed_10m",0);
                    hu=cur.optInt("relative_humidity_2m",0);
                    code=cur.optInt("weather_code",0);
                    JSONObject hr=result.optJSONObject("hourly");
                    if(hr!=null){
                        JSONArray times=hr.optJSONArray("time"), temps=hr.optJSONArray("temperature_2m"), rain=hr.optJSONArray("precipitation_probability");
                        StringBuilder h=new StringBuilder(); int count=0;
                        if(times!=null&&temps!=null) for(int i=0;i<times.length()&&i<temps.length()&&count<10;i++){
                            String tm=times.optString(i,"");
                            if(tm.length()>15){
                                int rp=rain!=null&&i<rain.length()?rain.optInt(i,0):0;
                                h.append(tm.substring(11,16)).append("   ")
                                 .append(String.format(Locale.US,"%.0f°",temps.optDouble(i,t)))
                                 .append("   déšť ").append(rp).append("%\n");
                                count++;
                            }
                        }
                        fh=h.toString();
                    }
                }else{
                    // Fallback for phones/head units where Open-Meteo is unreachable.
                    String u="https://wttr.in/"+String.format(Locale.US,"%.4f,%.4f",la,lo)+"?format=j1";
                    JSONObject w=getJson(u);
                    JSONObject cc=w.getJSONArray("current_condition").getJSONObject(0);
                    t=Double.parseDouble(cc.optString("temp_C","0"));
                    ap=Double.parseDouble(cc.optString("FeelsLikeC",String.valueOf(t)));
                    wind=Double.parseDouble(cc.optString("windspeedKmph","0"));
                    hu=Integer.parseInt(cc.optString("humidity","0"));
                    code=wttrCodeToOpenMeteo(cc.optInt("weatherCode",0));
                }

                final double ft=t, fap=ap, fw=wind; final int fhu=hu, fc=code; final String fhFinal=fh;
                String fd=desc(fc)+"  •  pocit "+String.format(Locale.US,"%.1f °C\nVítr %.0f km/h  •  vlhkost %d %%",fap,fw,fhu);
                getSharedPreferences("kj",0).edit()
                    .putLong("weather_time",System.currentTimeMillis())
                    .putString("weather_temp",String.format(Locale.US,"%.1f °C",ft))
                    .putString("weather_condition",fd)
                    .apply();
                runOnUiThread(()->{
                    String tempText=String.format(Locale.US,"%.1f °C",ft);
                    if(temp!=null)temp.setText(tempText);
                    updateStatusStrip();
                    if(condition!=null)condition.setText(fd);
                    if(weatherMiniTemp!=null)weatherMiniTemp.setText(tempText);
                    if(weatherMiniCondition!=null)weatherMiniCondition.setText(fd);
                    if(hourly!=null&&!fhFinal.isEmpty())hourly.setText(fhFinal);
                    if(weatherVisual!=null){weatherVisual.setCode(fc);weatherVisual.invalidate();}
                    if(weatherScene!=null)weatherScene.setCode(fc);
                    setMood(fc);
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    android.content.SharedPreferences sp=getSharedPreferences("kj",0);
                    String cached=sp.getString("weather_temp","");
                    String cachedCond=sp.getString("weather_condition","");
                    if(temp!=null)temp.setText(cached.isEmpty()?"— °C":cached);
                    if(weatherMiniTemp!=null)weatherMiniTemp.setText(cached.isEmpty()?"— °C":cached);
                    if(condition!=null)condition.setText(cachedCond.isEmpty()?"Počasí není právě dostupné.":cachedCond);
                    if(weatherMiniCondition!=null)weatherMiniCondition.setText(cachedCond.isEmpty()?"Počasí není právě dostupné.":cachedCond);
                    if(hourly!=null&&cached.isEmpty())hourly.setText("Počasí se nepodařilo načíst.");
                });
            }
        }).start();
    }
    JSONObject getJson(String u)throws Exception{
        HttpURLConnection c=null;
        try{
            c=(HttpURLConnection)new URL(u).openConnection();
            c.setConnectTimeout(12000); c.setReadTimeout(12000); c.setRequestMethod("GET");
            c.setRequestProperty("Accept","application/json");
            c.setRequestProperty("User-Agent","Mozilla/5.0 (Android; KJ Na Cestach)");
            c.setUseCaches(false); c.connect();
            int status=c.getResponseCode();
            InputStream s=(status>=200&&status<300)?c.getInputStream():c.getErrorStream();
            if(s==null)throw new IOException("HTTP "+status);
            BufferedReader br=new BufferedReader(new InputStreamReader(s,"UTF-8"));
            StringBuilder sb=new StringBuilder(); String z;
            while((z=br.readLine())!=null)sb.append(z);
            br.close();
            if(status<200||status>=300)throw new IOException("HTTP "+status);
            return new JSONObject(sb.toString());
        }finally{if(c!=null)c.disconnect();}
    }
    int wttrCodeToOpenMeteo(int c){
        if(c==113)return 0;
        if(c==116)return 2;
        if(c==119||c==122)return 3;
        if(c==143||c==248||c==260)return 45;
        if(c==176||c==263||c==266||c==293||c==296||c==299||c==302||c==305||c==308||c==353||c==356||c==359||c==362||c==365||c==374||c==377)return 61;
        if(c==281||c==284||c==311||c==314||c==317||c==320||c==350||c==392||c==395)return 71;
        if(c==200||c==386)return 95;
        return 3;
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
    void driveDashboard(){
        clear("JÍZDA");
        driveActive=true;
        driveStartMs=System.currentTimeMillis();
        driveDistanceM=0;
        driveMaxKmh=0;
        driveLastKmh=0;
        driveLastLocation=null;

        selectedCar=getSharedPreferences("kj",0).getInt("selected_car",2);
        String[] modelNames={"SMART FORTWO 450 BRABUS","SMART FORTWO 451 BRABUS","SMART ROADSTER 452 BRABUS","SMART FORFOUR 454 BRABUS"};
        String[] modelYears={"1998–2007","2007–2014","2003–2005","2004–2006"};

        LinearLayout carPicker=panel();
        heading(carPicker,"🚗 PALUBNÍ DISPLEJ","Vyber model – fotografie je použita jako pozadí displeje");
        LinearLayout pickerRow=new LinearLayout(this);
        String[] carNames={"450 BRABUS","451 BRABUS","ROADSTER BRABUS","454 BRABUS"};
        int[] carCols={ORANGE,BLUE,TEAL,PURPLE};

        DriveCarPhotoView car=new DriveCarPhotoView(this);
        car.setCar(selectedCar);

        for(int i=0;i<4;i++){
            final int idx=i;
            TextView b=tv(carNames[i],11,TEXT);
            b.setGravity(Gravity.CENTER);
            b.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
            b.setMinHeight(dp(58));
            b.setPadding(dp(3),0,dp(3),0);
            b.setBackground(themeActionDrawable(carCols[i]));
            b.setOnClickListener(v->{
                selectedCar=idx;
                getSharedPreferences("kj",0).edit().putInt("selected_car",idx).apply();
                car.setCar(idx);
                updateCarPickerButtons(pickerRow,idx,carCols);
            });
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,dp(58),1);
            if(i>0)bp.setMargins(dp(5),0,0,0);
            pickerRow.addView(b,bp);
        }
        carPicker.addView(pickerRow);
        content.addView(carPicker);

        FrameLayout hero=new FrameLayout(this);
        hero.setBackground(themeWindowGradient(12,26));
        FrameLayout.LayoutParams carLp=new FrameLayout.LayoutParams(-1,dp(520));
        carLp.gravity=Gravity.TOP;
        hero.addView(car,carLp);

        View shade=new View(this);
        shade.setBackground(new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            new int[]{Color.argb(135,0,0,0),Color.argb(85,0,0,0),Color.argb(175,0,0,0)}
        ));
        hero.addView(shade,new FrameLayout.LayoutParams(-1,dp(520)));

        LinearLayout overlay=new LinearLayout(this);
        overlay.setOrientation(LinearLayout.VERTICAL);
        overlay.setPadding(dp(16),dp(16),dp(16),dp(16));
        overlay.setBackgroundColor(Color.argb(48,0,0,0));

        TextView model=tv(modelNames[selectedCar]+"  •  "+modelYears[selectedCar],16,TEXT);
        model.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        overlay.addView(model);

        TextView speed=tv("0",76,TEXT);
        speed.setGravity(Gravity.CENTER);
        speed.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        overlay.addView(speed,new LinearLayout.LayoutParams(-1,dp(105)));
        TextView unit=tv("km/h",18,TEAL);
        unit.setGravity(Gravity.CENTER);
        overlay.addView(unit,new LinearLayout.LayoutParams(-1,dp(30)));

        LinearLayout grid=new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        String[][] labels={{"TRASA","0,00 km"},{"PRŮMĚR","0 km/h"},{"MAXIMUM","0 km/h"},{"NADMOŘSKÁ VÝŠKA","— m"},{"SMĚR","—"},{"GPS PŘESNOST","— m"}};
        TextView[] vals=new TextView[labels.length];
        for(int row=0;row<3;row++){
            LinearLayout rr=new LinearLayout(this);
            for(int col=0;col<2;col++){
                int idx=row*2+col;
                LinearLayout cell=new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setPadding(dp(12),dp(8),dp(12),dp(8));
                cell.setBackgroundColor(Color.argb(105,0,0,0));
                TextView l=tv(labels[idx][0],10,Color.argb(220,255,255,255));
                l.setLetterSpacing(.08f);cell.addView(l);
                vals[idx]=tv(labels[idx][1],19,TEXT);
                vals[idx].setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
                cell.addView(vals[idx]);
                LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,dp(64),1);
                if(col>0)cp.setMargins(dp(7),0,0,0);
                rr.addView(cell,cp);
            }
            grid.addView(rr);
            if(row<2)gap(grid,6);
        }
        overlay.addView(grid);

        TextView coords=tv("📍 GPS čeká na přesnější polohu…",13,Color.WHITE);
        coords.setPadding(0,dp(10),0,0);
        overlay.addView(coords);
        hero.addView(overlay,new FrameLayout.LayoutParams(-1,dp(520)));

        content.addView(hero);

        LinearLayout controls=panel();
        heading(controls,"JÍZDA","Měření se aktualizuje podle GPS");
        TextView status=action("⏹  UKONČIT MĚŘENÍ",PINK,v->{driveActive=false;stopDriveGps();driveDashboard();});
        controls.addView(status);
        controls.addView(action("🗺  NAVIGOVAT ZDE",BLUE,v->map()));
        content.addView(controls);

        startDriveGps(speed,vals,coords,car);
    }

    void startDriveGps(TextView speed,TextView[] vals,TextView coords,DriveCarPhotoView car){
        try{
            if(Build.VERSION.SDK_INT>=23 && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
                requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},55);
                return;
            }
            if(lm==null)lm=(LocationManager)getSystemService(LOCATION_SERVICE);
            if(lm==null || !lm.isProviderEnabled(LocationManager.GPS_PROVIDER)){
                speed.setText("—");
                coords.setText("📡 GPS není zapnuté nebo ještě nemá fix.");
                return;
            }
            if(driveListener!=null)try{lm.removeUpdates(driveListener);}catch(Exception ignored){}
            driveListener=new LocationListener(){
                public void onLocationChanged(Location x){
                    if(!driveActive)return;
                    if(driveLastLocation!=null){
                        float[] d=new float[1];
                        Location.distanceBetween(driveLastLocation.getLatitude(),driveLastLocation.getLongitude(),x.getLatitude(),x.getLongitude(),d);
                        if(d[0]>1 && d[0]<1000)driveDistanceM+=d[0];
                    }
                    driveLastLocation=x;
                    float kmh=x.hasSpeed()?x.getSpeed()*3.6f:0;
                    driveLastKmh=kmh;
                    driveMaxKmh=Math.max(driveMaxKmh,kmh);
                    driveAltitude=x.hasAltitude()?x.getAltitude():0;
                    driveAccuracy=x.hasAccuracy()?x.getAccuracy():0;
                    driveBearing=x.hasBearing()?x.getBearing():0;
                    double elapsedH=Math.max(0.001,(System.currentTimeMillis()-driveStartMs)/3600000.0);
                    double avg=(driveDistanceM/1000.0)/elapsedH;
                    String dir=directionName(driveBearing);
                    speed.setText(String.format(Locale.US,"%.0f",kmh));
                    vals[0].setText(String.format(Locale.US,"%.2f km",driveDistanceM/1000.0));
                    vals[1].setText(String.format(Locale.US,"%.0f km/h",avg));
                    vals[2].setText(String.format(Locale.US,"%.0f km/h",driveMaxKmh));
                    vals[3].setText(String.format(Locale.US,"%.0f m",driveAltitude));
                    vals[4].setText(dir);
                    vals[5].setText(String.format(Locale.US,"%.0f m",driveAccuracy));
                    coords.setText(String.format(Locale.US,"📍 %.5f, %.5f  •  ±%.0f m\n🛰 %s",x.getLatitude(),x.getLongitude(),driveAccuracy,satelliteSummary()));
                    car.setMotion(kmh,driveBearing);
                }
            };
            long min=500, dist=1;
            if(Build.VERSION.SDK_INT>=31){
                if(lm.isProviderEnabled(LocationManager.GPS_PROVIDER))lm.requestLocationUpdates(LocationManager.GPS_PROVIDER,min,dist,driveListener,Looper.getMainLooper());
                if(lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER))lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER,min,dist,driveListener,Looper.getMainLooper());
            }else{
                if(lm.isProviderEnabled(LocationManager.GPS_PROVIDER))lm.requestLocationUpdates(LocationManager.GPS_PROVIDER,min,dist,driveListener);
                if(lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER))lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER,min,dist,driveListener);
            }
            startGnssStatus();
        }catch(Exception e){coords.setText("📡 GPS se nepodařilo spustit.");}
    }

    void startGnssStatus(){
        try{
            if(Build.VERSION.SDK_INT<24||lm==null)return;
            if(gnssCallback!=null)try{lm.unregisterGnssStatusCallback(gnssCallback);}catch(Exception ignored){}
            gnssCallback=new GnssStatus.Callback(){
                public void onSatelliteStatusChanged(GnssStatus s){
                    satGps=satGlonass=satGalileo=satBeidou=satQzss=satOther=0;
                    for(int i=0;i<s.getSatelliteCount();i++){
                        switch(s.getConstellationType(i)){
                            case GnssStatus.CONSTELLATION_GPS:satGps++;break;
                            case GnssStatus.CONSTELLATION_GLONASS:satGlonass++;break;
                            case GnssStatus.CONSTELLATION_GALILEO:satGalileo++;break;
                            case GnssStatus.CONSTELLATION_BEIDOU:satBeidou++;break;
                            case GnssStatus.CONSTELLATION_QZSS:satQzss++;break;
                            default:satOther++;
                        }
                    }
                }
            };
            lm.registerGnssStatusCallback(gnssCallback,new Handler(Looper.getMainLooper()));
        }catch(Exception ignored){}
    }

    String satelliteSummary(){
        return "GPS "+satGps+" • GLONASS "+satGlonass+" • Galileo "+satGalileo+" • BeiDou "+satBeidou+(satQzss>0?" • QZSS "+satQzss:"");
    }

    void stopDriveGps(){
        try{if(lm!=null&&driveListener!=null)lm.removeUpdates(driveListener);}catch(Exception ignored){}
        driveListener=null;
    }

    String directionName(float deg){
        if(Float.isNaN(deg))return "—";
        String[] d={"S","SV","V","JV","J","JZ","Z","SZ"};
        int i=(int)Math.round(deg/45.0)%8;
        return d[i];
    }

    void updateCarPickerButtons(LinearLayout row,int selected,int[] colors){
        for(int i=0;i<row.getChildCount();i++){
            View v=row.getChildAt(i);
            if(v instanceof TextView){
                ((TextView)v).setTextColor(i==selected?Color.WHITE:TEXT);
                ((TextView)v).setBackground(i==selected?grad(colors[i],Color.rgb(35,42,52),14):themeActionDrawable(colors[i]));
            }
        }
    }

    class DriveCarPhotoView extends ImageView{
        Paint overlay=new Paint(3);
        int carIndex=2;
        String[] carNames={"SMART FORTWO 450 BRABUS","SMART FORTWO 451 BRABUS","SMART ROADSTER 452 BRABUS","SMART FORFOUR 454 BRABUS"};
        String[] carYears={"1998–2007","2007–2014","2003–2005","2004–2006"};
        String[] carUrls={
            "https://commons.wikimedia.org/wiki/Special:Redirect/file/2004%20Brabus%20fortwo%20%286330212352%29.jpg",
            "https://commons.wikimedia.org/wiki/Special:Redirect/file/Smart%20fortwo%20coup%C3%A9%20Brabus.jpg",
            "https://commons.wikimedia.org/wiki/Special:Redirect/file/Smart%20roadster%20Brabus.jpg",
            "https://commons.wikimedia.org/wiki/Special:Redirect/file/Smart%20forfour%20brabus%20blue%20front.jpg"
        };
        Bitmap bitmap;
        Handler imageHandler=new Handler(Looper.getMainLooper());

        DriveCarPhotoView(Context c){
            super(c);
            // The car photo is intentionally cropped and used as a full-screen background.
            setScaleType(ImageView.ScaleType.CENTER_CROP);
            setAdjustViewBounds(false);
            setBackground(themeWindowGradient(13,22));
            setPadding(0,0,0,0);
        }

        void setCar(int idx){
            carIndex=Math.max(0,Math.min(3,idx));
            bitmap=null;
            setImageDrawable(null);
            invalidate();
            final int wanted=carIndex;
            new Thread(()->{
                try{
                    HttpURLConnection con=(HttpURLConnection)new URL(carUrls[wanted]).openConnection();
                    con.setConnectTimeout(9000);con.setReadTimeout(12000);
                    con.setRequestProperty("User-Agent","KJ-Na-Cestach/1.0");
                    InputStream in=con.getInputStream();
                    Bitmap b=BitmapFactory.decodeStream(in);
                    in.close();
                    imageHandler.post(()->{
                        if(carIndex==wanted){
                            bitmap=b;
                            setImageBitmap(bitmap);
                            invalidate();
                        }
                    });
                }catch(Exception e){
                    imageHandler.post(()->{if(carIndex==wanted)invalidate();});
                }
            }).start();
        }

        protected void onDraw(Canvas c){
            super.onDraw(c);
            int w=getWidth(),h=getHeight();
            if(w<2||h<2)return;

            // Keep the photo readable on a wide car display without cropping the vehicle.
            overlay.setShader(new LinearGradient(0,0,0,h,Color.argb(0,0,0,0),Color.argb(95,0,0,0),Shader.TileMode.CLAMP));
            c.drawRect(0,0,w,h,overlay);overlay.setShader(null);

            overlay.setColor(Color.argb(225,8,12,18));
            c.drawRoundRect(dp(12),dp(12),Math.min(w-dp(12),dp(245)),dp(55),dp(14),dp(14),overlay);
            overlay.setColor(Color.WHITE);
            overlay.setTextSize(dp(15));
            overlay.setTypeface(Typeface.DEFAULT_BOLD);
            c.drawText(carNames[carIndex]+"  •  "+carYears[carIndex],dp(25),dp(39),overlay);

            overlay.setColor(Color.argb(190,255,255,255));
            overlay.setTextSize(dp(10));
            overlay.setTypeface(Typeface.DEFAULT);
            c.drawText("FOTO Z INTERNETU • WIKIMEDIA COMMONS",dp(25),h-dp(12),overlay);

            if(bitmap==null){
                overlay.setColor(Color.argb(210,255,255,255));
                overlay.setTextSize(dp(15));
                overlay.setTypeface(Typeface.DEFAULT_BOLD);
                String s="Načítám fotografii auta…";
                c.drawText(s,(w-overlay.measureText(s))/2,h/2f,overlay);
            }
        }

        void setMotion(float s,float b){invalidate();}
        protected void onDetachedFromWindow(){
            imageHandler.removeCallbacksAndMessages(null);
            if(bitmap!=null){bitmap.recycle();bitmap=null;}
            super.onDetachedFromWindow();
        }
    }

    void openFmRadio(){
        String[] packages={
            // TopWay / FYT TS18 (UIS8581A) — common built-in FM radio package
            "com.syu.radio",
            "com.syu.radio.fm",
            "com.tw.radio_78cc",
            "com.tw.radio_78cc_TS18",
            "com.syu.ms.radio",
            "com.syu.ms",
            // Other common head-unit FM packages
            "com.android.fmradio",
            "com.sprd.fmradio",
            "com.ts.car.fm",
            "com.android.car.radio",
            "com.android.car.radio.fm"
        };
        for(String pkg:packages){
            try{
                Intent i=getPackageManager().getLaunchIntentForPackage(pkg);
                if(i!=null){
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                    return;
                }
            }catch(Exception ignored){}
        }

        String[] actions={
            // Common intents used by factory FM applications
            "com.syu.radio.action.MAIN",
            "com.syu.radio.action.RADIO",
            "android.intent.action.FM_RADIO",
            "com.android.fmradio.action.MAIN",
            "com.android.intent.action.FM_RADIO",
            "android.intent.action.RADIO"
        };
        for(String action:actions){
            try{
                Intent i=new Intent(action);
                i.addCategory(Intent.CATEGORY_DEFAULT);
                if(getPackageManager().resolveActivity(i,PackageManager.MATCH_DEFAULT_ONLY)!=null){
                    startActivity(i);
                    return;
                }
            }catch(Exception ignored){}
        }

        new AlertDialog.Builder(this)
            .setTitle("FM rádio")
            .setMessage("Vestavěný FM tuner je součástí systému autorádia, ale jednotka neposkytla známý spouštěč FM aplikace.")
            .setPositiveButton("OK",null)
            .show();
    }

    void browser(String url){try{Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(url));i.addCategory(Intent.CATEGORY_BROWSABLE);startActivity(i);}catch(Exception e){web(url);}}
    void map(){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("geo:"+lat+","+lon+"?q="+lat+","+lon)));}catch(Exception ignored){}}
    void searchMap(String q){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://mapy.com/cs/hledani?query="+Uri.encode(q))));}catch(Exception ignored){}}

    void nearby(String q){
        clear("V OKOLÍ");
        LinearLayout p=panel();heading(p,"V OKOLÍ","GPS poloha • data z OpenStreetMap • bez Mapy.cz");
        TextView status=tv("📍 Zjišťuji okolí…",15,MUTED);p.addView(status);
        content.addView(p);
        new Thread(()->{
            try{
                String filter=overpassFilter(q);
                String query="[out:json][timeout:12];(node(around:5000,"+lat+","+lon+")"+filter+";way(around:5000,"+lat+","+lon+")"+filter+";relation(around:5000,"+lat+","+lon+")"+filter+";);out center tags;";
                HttpURLConnection con=(HttpURLConnection)new URL("https://overpass-api.de/api/interpreter?data="+URLEncoder.encode(query,"UTF-8")).openConnection();
                con.setConnectTimeout(10000);con.setReadTimeout(15000);con.setRequestMethod("GET");
                BufferedReader br=new BufferedReader(new InputStreamReader(con.getInputStream()));StringBuilder sb=new StringBuilder();String z;while((z=br.readLine())!=null)sb.append(z);br.close();
                JSONArray a=new JSONObject(sb.toString()).optJSONArray("elements");
                ArrayList<NearbyItem> items=new ArrayList<>();
                if(a!=null)for(int i=0;i<a.length();i++){
                    JSONObject o=a.getJSONObject(i),t=o.optJSONObject("tags");if(t==null)continue;
                    double la=o.has("lat")?o.optDouble("lat",lat):o.optJSONObject("center").optDouble("lat",lat);
                    double lo=o.has("lon")?o.optDouble("lon",lon):o.optJSONObject("center").optDouble("lon",lon);
                    String name=t.optString("name",labelFor(q));if(name.trim().isEmpty())name=labelFor(q);
                    float[] d=new float[1];Location.distanceBetween(lat,lon,la,lo,d);
                    items.add(new NearbyItem(name,la,lo,d[0]));
                }
                Collections.sort(items,(a1,b1)->Float.compare(a1.distance,b1.distance));
                runOnUiThread(()->{
                    p.removeAllViews();heading(p,"V OKOLÍ",labelFor(q)+" • do 5 km • OpenStreetMap");
                    if(items.isEmpty()){p.addView(tv("Nic jsem v okolí nenašel. Zkus jinou kategorii.",16,MUTED));return;}
                    int count=Math.min(items.size(),15);
                    for(int i=0;i<count;i++){
                        NearbyItem it=items.get(i);LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);row.setPadding(12,10,12,10);row.setBackground(bg(themeCard(),18));
                        TextView n=tv((i+1)+". "+it.name,17,TEXT);n.setTypeface(null,1);row.addView(n);
                        row.addView(tv(String.format(Locale.getDefault(),"📍 %.0f m od tebe",it.distance),14,MUTED));
                        TextView nav=action("🧭 NAVIGOVAT",BLUE,v->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("geo:"+it.lat+","+it.lon+"?q="+Uri.encode(it.name))));}catch(Exception ignored){}});nav.setMinHeight(46);row.addView(nav);
                        p.addView(row);gap(p,7);
                    }
                });
            }catch(Exception e){runOnUiThread(()->{status.setText("Nepodařilo se načíst data okolí.");});}
        }).start();
    }

    String labelFor(String q){
        if(q.contains("park"))return "Parkování";if(q.contains("odpoč"))return "Odpočívadla";if(q.contains("restaur"))return "Restaurace";
        if(q.contains("káv"))return "Kavárny";if(q.contains("wc"))return "Veřejná WC";if(q.contains("autoservis"))return "Autoservisy";
        if(q.contains("benz"))return "Benzínky";if(q.contains("ubyt"))return "Ubytování";if(q.contains("nemoc"))return "Nemocnice";
        if(q.contains("rozhled"))return "Rozhledny";if(q.contains("hrad"))return "Hrady a zámky";if(q.contains("přehrad"))return "Přehrady";
        return q;
    }

    String overpassFilter(String q){
        if(q.contains("park"))return "[amenity=parking]";
        if(q.contains("odpoč"))return "[highway=rest_area]";
        if(q.contains("restaur"))return "[amenity=restaurant]";
        if(q.contains("káv"))return "[amenity=cafe]";
        if(q.contains("wc"))return "[amenity=toilets]";
        if(q.contains("autoservis"))return "[shop=car_repair][shop=car]";
        if(q.contains("benz"))return "[amenity=fuel]";
        if(q.contains("ubyt"))return "[tourism=hotel]";
        if(q.contains("nemoc"))return "[amenity=hospital]";
        if(q.contains("rozhled"))return "[tourism=viewpoint]";
        if(q.contains("hrad"))return "[historic=castle]";
        if(q.contains("přehrad"))return "[water=reservoir]";
        return "[name~\""+q.replace("\\","").replace("\"","")+"\",i]";
    }

    class NearbyItem{
        String name;double lat,lon;float distance;
        NearbyItem(String n,double a,double o,float d){name=n;lat=a;lon=o;distance=d;}
    }

    void tick(){new Handler().post(new Runnable(){public void run(){if(clock!=null)clock.setText(new SimpleDateFormat("HH:mm",Locale.getDefault()).format(new Date()));new Handler().postDelayed(this,30000);}});}

    @Override public void onBackPressed(){if(webOpen){shell();home();return;}if(!"DOMŮ".equals(current)){home();return;}super.onBackPressed();}
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==REQ_VOICE)stopVoiceAnimation();
        if(requestCode==REQ_BACKGROUND && resultCode==RESULT_OK && data!=null && data.getData()!=null){
            try{
                Uri u=data.getData(); getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                backgroundBitmap=decodeBackground(u);
                getSharedPreferences("kj",0).edit().putString("backgroundUri",u.toString()).apply();
                applyTheme();
            }catch(Exception ignored){}
        }else if(requestCode==REQ_VOICE && resultCode==RESULT_OK && data!=null && pendingVoiceTarget!=null){
            ArrayList<String> a=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if(a!=null&&!a.isEmpty()){
                if(voiceAssistantPending){ voiceAssistantPending=false; executeVoiceCommand(a.get(0)); }
                else{
                    pendingVoiceTarget.setText(a.get(0));
                    pendingVoiceTarget.setSelection(pendingVoiceTarget.length());
                }
            }
        }
    }

    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){
        super.onRequestPermissionsResult(r,p,g);
        if(r==55 && g!=null && g.length>0 && g[0]==PackageManager.PERMISSION_GRANTED)startLocation();
        if(r==77 && g!=null && g.length>0 && g[0]==PackageManager.PERMISSION_GRANTED && pendingVoiceTarget!=null)
            voiceDestination(pendingVoiceTarget);
        if(r==78 && g!=null && g.length>0 && g[0]==PackageManager.PERMISSION_GRANTED)
            voiceAssistant();
    }
    @Override protected void onDestroy(){try{if(lm!=null&&listener!=null)lm.removeUpdates(listener);}catch(Exception ignored){}stop();stopVoiceAnimation();try{if(tts!=null)tts.shutdown();}catch(Exception ignored){}super.onDestroy();}

    class ReorderLayout extends LinearLayout{
        String prefKey="homeOrder";
        View draggingView;
        boolean moving=false;
        boolean editMode=false;
        int nextKey=0;

        ReorderLayout(Context c){super(c);setOrientation(VERTICAL);setOnDragListener((v,e)->handleDrag(null,e));}

        @Override public void removeAllViews(){
            super.removeAllViews();
            nextKey=0;
        }

        @Override public void addView(View child){
            if(child.getTag()==null)child.setTag(nextKey++);
            super.addView(child);
            installDragListeners(child);
        }

        @Override public void addView(View child,ViewGroup.LayoutParams params){
            if(child.getTag()==null)child.setTag(nextKey++);
            super.addView(child,params);
            installDragListeners(child);
        }

        void installDragListeners(View view){
            view.setOnDragListener((v,e)->handleDrag(view,e));
            if(!(view instanceof EditText)) {
                view.setOnLongClickListener(v->{
                    View direct=v;
                    while(direct.getParent()!=this && direct.getParent() instanceof View) direct=(View)direct.getParent();
                    if(direct.getParent()!=this)return false;
                    draggingView=direct;
                    moving=true;
                    direct.setAlpha(.62f);
                    direct.setScaleX(1.015f);
                    direct.setScaleY(1.015f);
                    direct.setElevation(dp(18));
                    ClipData data=ClipData.newPlainText("KJ_PANEL","panel");
                    boolean ok=direct.startDragAndDrop(data,new View.DragShadowBuilder(direct),direct,0);
                    if(ok)Toast.makeText(MainActivity.this,"Přesouvej panel nahoru nebo dolů.",Toast.LENGTH_SHORT).show();
                    return ok;
                });
            }
            if(view instanceof ViewGroup){
                ViewGroup g=(ViewGroup)view;
                for(int i=0;i<g.getChildCount();i++)installDragListeners(g.getChildAt(i));
            }
        }

        boolean handleDrag(View target,DragEvent e){
            if(e.getAction()==DragEvent.ACTION_DRAG_STARTED){
                return e.getLocalState() instanceof View;
            }
            if(!(e.getLocalState() instanceof View))return false;
            View dragged=(View)e.getLocalState();
            if(dragged.getParent()!=this)return false;

            if(e.getAction()==DragEvent.ACTION_DRAG_LOCATION){
                View over=target;
                if(over==null){
                    float y=e.getY();
                    for(int i=0;i<getChildCount();i++){
                        View c=getChildAt(i);
                        if(c==dragged)continue;
                        if(y>=c.getTop() && y<=c.getBottom()){over=c;break;}
                    }
                }
                if(over!=null && over!=dragged && over.getParent()==this){
                    float localY=e.getY();
                    if(localY < over.getHeight()/2f)moveBefore(dragged,over);
                    else moveAfter(dragged,over);
                }
                return true;
            }
            if(e.getAction()==DragEvent.ACTION_DROP){
                saveOrder();
                finishDrag(dragged);
                return true;
            }
            if(e.getAction()==DragEvent.ACTION_DRAG_ENDED){
                finishDrag(dragged);
                return true;
            }
            return true;
        }

        void moveBefore(View dragged,View target){
            int from=indexOfChild(dragged),to=indexOfChild(target);
            if(from<0||to<0||from==to)return;
            removeViewAt(from);
            if(from<to)to--;
            addView(dragged,to);
            requestLayout();
        }

        void moveAfter(View dragged,View target){
            int from=indexOfChild(dragged),to=indexOfChild(target);
            if(from<0||to<0||from==to)return;
            removeViewAt(from);
            if(from<to)to--;
            addView(dragged,Math.min(getChildCount(),to+1));
            requestLayout();
        }

        void finishDrag(View v){
            if(v!=null && v.getParent()==this){
                v.setAlpha(1f);v.setScaleX(1f);v.setScaleY(1f);v.setElevation(0f);
            }
            if(moving){moving=false;saveOrder();}
            draggingView=null;
        }

        void saveOrder(){
            StringBuilder b=new StringBuilder();
            for(int i=0;i<getChildCount();i++){
                if(i>0)b.append(",");
                Object tag=getChildAt(i).getTag();
                b.append(tag==null?i:tag.toString());
            }
            getSharedPreferences("kj",0).edit().putString(prefKey,b.toString()).apply();
        }

        void restoreSavedOrder(){
            String raw=getSharedPreferences("kj",0).getString(prefKey,"");
            if(raw.isEmpty()||getChildCount()<2)return;
            String[] z=raw.split(",");
            ArrayList<View> original=new ArrayList<>();
            for(int i=0;i<getChildCount();i++)original.add(getChildAt(i));
            ArrayList<View> ordered=new ArrayList<>();
            boolean[] used=new boolean[original.size()];
            for(String q:z){
                try{
                    int key=Integer.parseInt(q);
                    for(int i=0;i<original.size();i++){
                        Object tag=original.get(i).getTag();
                        if(!used[i]&&tag!=null&&Integer.parseInt(tag.toString())==key){
                            ordered.add(original.get(i));used[i]=true;break;
                        }
                    }
                }catch(Exception ignored){}
            }
            for(int i=0;i<original.size();i++)if(!used[i])ordered.add(original.get(i));
            detachAllViewsFromParent();
            for(View v:ordered)super.addView(v);
            for(View v:ordered)installDragListeners(v);
            requestLayout();
            applyHidden();
        }

        void setEditMode(boolean on){
            editMode=on;
            for(int i=0;i<getChildCount();i++){
                View v=getChildAt(i);
                if(v instanceof LinearLayout && v.getTag()!=null){
                    if(on) addEditBar((LinearLayout)v);
                    else removeEditBar((LinearLayout)v);
                }
            }
            Toast.makeText(MainActivity.this,on?"REŽIM ÚPRAV: podrž panel pro přesun. Tlačítkem SKRÝT ho schováš.":"Úpravy uloženy.",Toast.LENGTH_SHORT).show();
        }

        void addEditBar(LinearLayout panel){
            if(panel.getChildCount()==0 || "KJ_EDIT_BAR".equals(panel.getChildAt(0).getTag()))return;
            LinearLayout bar=new LinearLayout(MainActivity.this);
            bar.setTag("KJ_EDIT_BAR");
            bar.setGravity(Gravity.CENTER_VERTICAL);
            TextView name=tv("☰  PANEL",11,theme==1?Color.rgb(205,170,245):MUTED);
            name.setTypeface(null,1);
            bar.addView(name,new LinearLayout.LayoutParams(0,dp(36),1));
            TextView hide=action("SKRÝT",PINK,v->{
                String key=String.valueOf(panel.getTag());
                getSharedPreferences("kj",0).edit().putBoolean("hidden_"+key,true).apply();
                panel.setVisibility(GONE);
                Toast.makeText(MainActivity.this,"Panel skrytý. Vrátíš ho přes Vzhled → Obnovit panely.",Toast.LENGTH_SHORT).show();
            });
            hide.setTextSize(11);hide.setMinHeight(dp(34));
            bar.addView(hide,new LinearLayout.LayoutParams(dp(82),dp(36)));
            panel.addView(bar,0);
        }

        void removeEditBar(LinearLayout panel){
            if(panel.getChildCount()>0 && "KJ_EDIT_BAR".equals(panel.getChildAt(0).getTag()))panel.removeViewAt(0);
        }

        void applyHidden(){
            for(int i=0;i<getChildCount();i++){
                View v=getChildAt(i);
                String key=String.valueOf(v.getTag());
                boolean hidden=getSharedPreferences("kj",0).getBoolean("hidden_"+key,false);
                v.setVisibility(hidden?GONE:VISIBLE);
            }
        }

        void restoreAllPanels(){
            for(int i=0;i<getChildCount();i++){
                View v=getChildAt(i);
                getSharedPreferences("kj",0).edit().remove("hidden_"+String.valueOf(v.getTag())).apply();
                v.setVisibility(VISIBLE);
            }
            Toast.makeText(MainActivity.this,"Všechny panely jsou znovu zobrazené.",Toast.LENGTH_SHORT).show();
        }
    }

    class BackgroundDrawable extends Drawable{
        Bitmap bmp;
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        BackgroundDrawable(Bitmap b){bmp=b;}
        public void draw(Canvas c){
            if(bmp==null||bmp.isRecycled())return;
            int w=getBounds().width(),h=getBounds().height();
            float scale=Math.max((float)w/bmp.getWidth(),(float)h/bmp.getHeight());
            float bw=bmp.getWidth()*scale,bh=bmp.getHeight()*scale;
            float l=(w-bw)/2f,t=(h-bh)/2f;
            c.drawBitmap(bmp,null,new RectF(l,t,l+bw,t+bh),paint);
            int overlay;
            if(theme==0)overlay=Color.argb(92,5,20,28);
            else if(theme==1)overlay=Color.argb(105,35,5,50);
            else if(theme==2)overlay=Color.argb(125,0,0,0);
            else if(theme==3)overlay=Color.argb(88,35,18,5);
            else overlay=Color.argb(135,0,0,0);
            paint.setColor(overlay);
            c.drawRect(0,0,w,h,paint);
        }
        public void setAlpha(int a){paint.setAlpha(a);}
        public void setColorFilter(android.graphics.ColorFilter f){paint.setColorFilter(f);}
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }

    class SpectrumView extends View{
        Paint paint=new Paint(3);float[] bars=new float[48],peaks=new float[48];byte[] fftData;boolean active=false;
        long animStart=System.currentTimeMillis();
        Runnable idle=new Runnable(){public void run(){
            if(active){
                // Some car head units block android.media.audiofx.Visualizer.
                // Keep a smooth fallback animation so the equalizer still moves.
                if(fftData==null){
                    float t=(System.currentTimeMillis()-animStart)/1000f;
                    for(int i=0;i<bars.length;i++){
                        float wave=(float)(Math.sin(t*5.2+i*.47)+Math.sin(t*7.1+i*.19)*.55);
                        float target=10+Math.max(0,wave)*32+((i%7==0)?10:0);
                        bars[i]=bars[i]*.72f+target*.28f;
                        peaks[i]=Math.max(5,bars[i]);
                    }
                }else{
                    for(int i=0;i<bars.length;i++){bars[i]*=.94f;if(bars[i]<4)bars[i]=4;peaks[i]=Math.max(4,peaks[i]-.7f);}
                }
                invalidate();postDelayed(this,35);
            }
        }};
        SpectrumView(Context c){super(c);for(int i=0;i<bars.length;i++){bars[i]=8;peaks[i]=8;}}
        void setActive(boolean a){active=a;if(a){animStart=System.currentTimeMillis();post(idle);}else{fftData=null;}invalidate();}
        void setFft(byte[] data){
            if(!active||data==null)return;
            fftData=data;
            int n=bars.length;
            for(int i=0;i<n;i++){
                double pos=i/(double)n;
                int bin=(int)(2+Math.pow(pos,2.25)*(data.length/2-3));
                int idx=Math.min(data.length-2,bin*2);
                int re=data[idx],im=data[idx+1];
                double mag=Math.sqrt(re*re+im*im);
                float v=(float)Math.min(112,Math.max(5,Math.log1p(mag)*18));
                bars[i]=bars[i]*.35f+v*.65f;
                peaks[i]=Math.max(peaks[i],bars[i]);
            }
            postInvalidate();
        }
        void clearFft(){fftData=null;for(int i=0;i<bars.length;i++){bars[i]=5;peaks[i]=5;}invalidate();}
        protected void onDraw(Canvas c){
            super.onDraw(c);int w=getWidth(),h=getHeight();if(w<2||h<2)return;
            paint.setStyle(Paint.Style.FILL);
            float gap=Math.max(2,w/190f),bw=Math.max(4,(w-gap*(bars.length+1))/bars.length);
            for(int i=0;i<bars.length;i++){
                float x=gap+i*(bw+gap),v=Math.min(h-28,bars[i]),ph=Math.min(h-28,peaks[i]);
                LinearGradient g=new LinearGradient(0,h-14-v,0,h-14,Color.rgb(105,185,255),Color.rgb(168,72,255),Shader.TileMode.CLAMP);
                paint.setShader(g);c.drawRoundRect(x,h-14-v,x+bw,h-14,8,8,paint);paint.setShader(null);
                paint.setColor(Color.argb(230,235,220,255));c.drawRoundRect(x,h-17-ph,x+bw,h-14-ph,4,4,paint);
            }
            paint.setColor(Color.argb(35,255,255,255));c.drawRect(0,h-14,w,h-12,paint);
        }
    }

    class WeatherSceneFull extends View{
        Paint p=new Paint(3); Bitmap hero; ArrayList<Float> parts=new ArrayList<>(); Random rnd=new Random(); Handler h=new Handler(); float phase=0; int code=0;
        WeatherSceneFull(Context c){super(c); hero=BitmapFactory.decodeResource(getResources(),R.drawable.weather_hero); for(int i=0;i<180;i++)parts.add(rnd.nextFloat()); h.post(anim);}
        Runnable anim=new Runnable(){public void run(){phase+=.012f;for(int i=0;i<parts.size();i++){float y=parts.get(i)+(code>=51?.008f:.001f);if(y>1.08f)y=-.08f;parts.set(i,y);}invalidate();h.postDelayed(this,35);}};
        void setDemo(int k){code=new int[]{0,2,45,61,95,71,45}[k];invalidate();}
        void setCode(int x){code=x;invalidate();}
        protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight(); if(w<2||h<2)return;
            if(hero!=null){
                float scale=Math.max((float)w/hero.getWidth(),(float)h/hero.getHeight());
                float bw=hero.getWidth()*scale,bh=hero.getHeight()*scale;
                float drift=(float)Math.sin(phase*.35f)*8;
                RectF dst=new RectF((w-bw)/2+drift,(h-bh)/2,bw+(w-bw)/2+drift,bh+(h-bh)/2);
                p.setAlpha(255);p.setColor(Color.WHITE);c.drawBitmap(hero,null,dst,p);
            }else{p.setColor(Color.rgb(12,40,58));c.drawRect(0,0,w,h,p);}
            // Realistic cinematic color grade for each condition.
            if(code>=95){p.setColor(Color.argb(95,18,24,48));c.drawRect(0,0,w,h,p);}
            else if(code>=71){p.setColor(Color.argb(70,205,220,230));c.drawRect(0,0,w,h,p);}
            else if(code>=51){p.setColor(Color.argb(48,20,55,72));c.drawRect(0,0,w,h,p);}
            else if(code>3){p.setColor(Color.argb(22,20,40,70));c.drawRect(0,0,w,h,p);}
            if(code>=51){
                for(int i=0;i<parts.size();i++){float q=parts.get(i),x=((i*73)%w+(float)Math.sin(phase*3+i)*12),y=h*(.12f+q*.88f);
                    if(code>=71){p.setColor(Color.argb((int)(55+q*140),255,255,255));c.drawCircle(x,y,1.5f+q*3.5f,p);}
                    else{p.setColor(Color.argb((int)(45+q*150),180,225,250));p.setStrokeWidth(1+q*2);c.drawLine(x,y,x-5,y+18+q*14,p);}
                }
            }
            if(code>=95 && ((int)(phase*24)%16<2)){p.setColor(Color.argb(210,255,255,220));p.setStrokeWidth(5);Path z=new Path();z.moveTo(w*.68f,h*.12f);z.lineTo(w*.62f,h*.36f);z.lineTo(w*.69f,h*.32f);z.lineTo(w*.62f,h*.58f);c.drawPath(z,p);p.setColor(Color.argb(38,255,255,245));c.drawRect(0,0,w,h,p);}
            p.setShader(new LinearGradient(0,h*.45f,0,h,Color.TRANSPARENT,Color.argb(180,0,8,18),Shader.TileMode.CLAMP));c.drawRect(0,h*.45f,w,h,p);p.setShader(null);
            p.setColor(Color.argb(215,255,255,255));p.setTextSize(15);p.setTypeface(Typeface.DEFAULT_BOLD);
            c.drawText(code>=95?"⚡ BOUŘKA":code>=71?"❄ SNÍH":code>=51?"🌧 DÉŠŤ":"☀ ŽIVÁ OBLOHA",18,h-20,p);
        }
        protected void onDetachedFromWindow(){h.removeCallbacks(anim);if(hero!=null){hero.recycle();hero=null;}super.onDetachedFromWindow();}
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