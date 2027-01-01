package cz.kj.messenger;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Toast;

import org.jitsi.meet.sdk.JitsiMeet;
import org.jitsi.meet.sdk.JitsiMeetActivity;
import org.jitsi.meet.sdk.JitsiMeetConferenceOptions;
import org.jitsi.meet.sdk.JitsiMeetUserInfo;

import java.net.URL;

/**
 * ICQ video call bridge.
 *
 * The old hand-written WebRTC PeerConnection implementation is intentionally
 * removed. Jitsi Meet SDK owns the complete media/signalling stack.
 *
 * ICQ Messenger still uses its own backend to invite the other user. Both
 * clients then join the same private-looking random Jitsi room.
 */
public class VideoCallActivity extends Activity {
    public static boolean active = false;

    private String room = "";
    private String otherName = "";
    private String myName = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        active = true;
        room = getIntent().getStringExtra("room");
        otherName = getIntent().getStringExtra("other_name");
        myName = getIntent().getStringExtra("my_name");

        if (room == null || room.trim().isEmpty()) {
            Toast.makeText(this, "Chybí místnost videohovoru.", Toast.LENGTH_LONG).show();
            active = false;
            finish();
            return;
        }

        try {
            Toast.makeText(this, "Volám… připojování videohovoru", Toast.LENGTH_SHORT).show();
            URL serverUrl = new URL("https://meet.ffmuc.net");

            JitsiMeetUserInfo userInfo = new JitsiMeetUserInfo();
            if (myName != null && !myName.trim().isEmpty()) {
                userInfo.setDisplayName(myName.trim());
            }

            JitsiMeetConferenceOptions options =
                    new JitsiMeetConferenceOptions.Builder()
                            .setServerURL(serverUrl)
                            .setRoom(room)
                            .setUserInfo(userInfo)
                            .setFeatureFlag("welcomepage.enabled", false)
                            .setFeatureFlag("prejoinpage.enabled", false)
                            .setFeatureFlag("call-integration.enabled", false)
                            .setFeatureFlag("invite.enabled", false)
                            .setFeatureFlag("pip.enabled", true)
                            .setFeatureFlag("chat.enabled", false)
                            .setFeatureFlag("recording.enabled", false)
                            .setFeatureFlag("live-streaming.enabled", false)
                            .setVideoMuted(false)
                            .setAudioMuted(false)
                            .build();

            JitsiMeet.instantiateReactNative(this);
            JitsiMeetActivity.launch(this, options);
            finish();
        } catch (Exception e) {
            active = false;
            Toast.makeText(this,
                    "Videohovor se nepodařilo spustit: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override
    protected void onDestroy() {
        active = false;
        super.onDestroy();
    }
}
