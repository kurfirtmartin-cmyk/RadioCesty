package cz.radiocesty;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.VideoView;

public class RearVideoActivity extends Activity {
    private static final int PICK_VIDEO = 7101;
    private VideoView video;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);

        getWindow().setStatusBarColor(0xFF05070A);
        getWindow().setNavigationBarColor(0xFF05070A);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF05070A);

        video = new VideoView(this);
        video.setKeepScreenOn(true);
        video.setMediaController(new MediaController(this));
        root.addView(video, new FrameLayout.LayoutParams(-1, -1));

        TextView info = new TextView(this);
        info.setText("ZADNÍ VIDEO • PRO DĚTI\nVyber video z USB / SD / úložiště");
        info.setTextColor(0xFFFFFFFF);
        info.setTextSize(16);
        info.setGravity(Gravity.CENTER);
        info.setPadding(24, 18, 24, 18);
        info.setBackgroundColor(0xCC10151D);

        FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(-1, -2);
        ip.gravity = Gravity.TOP;
        root.addView(info, ip);

        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.setGravity(Gravity.CENTER);
        tools.setPadding(12,12,12,12);
        tools.setBackgroundColor(0xCC10151D);

        Button choose = new Button(this);
        choose.setText("VYBRAT VIDEO");
        choose.setOnClickListener(v -> pickVideo());
        tools.addView(choose,new LinearLayout.LayoutParams(0,-2,1));

        Button youtube = new Button(this);
        youtube.setText("YOUTUBE");
        youtube.setOnClickListener(v -> openYouTube());
        LinearLayout.LayoutParams yp = new LinearLayout.LayoutParams(0,-2,1);
        yp.setMargins(8,0,0,0);
        tools.addView(youtube,yp);

        Button vlc = new Button(this);
        vlc.setText("VLC");
        vlc.setOnClickListener(v -> openVlc());
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(0,-2,1);
        vp.setMargins(8,0,0,0);
        tools.addView(vlc,vp);

        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-1,-2);
        tp.gravity = Gravity.BOTTOM;
        root.addView(tools,tp);

        setContentView(root);
    }

    private void openYouTube() {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube://"));
            i.setPackage("com.google.android.youtube");
            if (i.resolveActivity(getPackageManager()) != null) { startActivity(i); return; }
        } catch (Exception ignored) {}
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/"))); } catch (Exception ignored) {}
    }

    private void openVlc() {
        try {
            Intent i = getPackageManager().getLaunchIntentForPackage("org.videolan.vlc");
            if (i != null) { startActivity(i); return; }
        } catch (Exception ignored) {}
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=org.videolan.vlc")));
        } catch (Exception e) {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=org.videolan.vlc"))); } catch (Exception ignored) {}
        }
    }

    private void pickVideo() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("video/*");
        startActivityForResult(i, PICK_VIDEO);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_VIDEO && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {}
            video.setVideoURI(uri);
            video.start();
        }
    }
}
