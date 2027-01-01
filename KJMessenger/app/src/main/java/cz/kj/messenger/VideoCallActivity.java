package cz.kj.messenger;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.Gravity;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;
import org.webrtc.*;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public class VideoCallActivity extends Activity {
    public static boolean active = false;
    private static final int PERMS = 7001;
    private SupabaseClient backend;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private PeerConnectionFactory factory;
    private PeerConnection peer;
    private EglBase egl;
    private SurfaceViewRenderer remoteView, localView;
    private VideoTrack localVideo;
    private AudioTrack localAudio;
    private VideoCapturer capturer;
    private String otherId, otherName, session;
    private boolean incoming, accepted, finished;
    private String incomingOffer;
    private final List<String> seen = new ArrayList<>();
    private final List<IceCandidate> pendingIce = new ArrayList<>();
    private boolean remoteDescriptionSet = false;
    private final PeerConnection.IceServer stun = PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer();

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        active = true;
        otherId = getIntent().getStringExtra("other_user_id");
        otherName = getIntent().getStringExtra("other_name");
        session = getIntent().getStringExtra("session");
        incoming = getIntent().getBooleanExtra("incoming", false);
        incomingOffer = getIntent().getStringExtra("offer");
        if (session == null) session = UUID.randomUUID().toString();
        backend = new SupabaseClient(this);
        buildUi();
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO}, PERMS);
        } else startCall();
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        remoteView = new SurfaceViewRenderer(this);
        localView = new SurfaceViewRenderer(this);
        root.addView(remoteView, new FrameLayout.LayoutParams(-1,-1));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(125),dp(170),Gravity.TOP|Gravity.END);
        lp.setMargins(0,dp(16),dp(12),0);
        root.addView(localView,lp);

        TextView status = new TextView(this);
        status.setText(incoming ? "Příchozí videohovor od " + otherName : "Volám " + otherName + "…");
        status.setTextColor(Color.WHITE); status.setTextSize(17); status.setGravity(Gravity.CENTER);
        status.setBackgroundColor(0x66000000);
        FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(-1,dp(52),Gravity.TOP); sp.topMargin=dp(8); root.addView(status,sp);

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(dp(8),dp(8),dp(8),dp(12));
        Button mute=new Button(this); mute.setText("🎤");
        Button cam=new Button(this); cam.setText("📹");
        Button end=new Button(this); end.setText("❌");
        controls.addView(mute,new LinearLayout.LayoutParams(dp(70),dp(55)));
        controls.addView(cam,new LinearLayout.LayoutParams(dp(70),dp(55)));
        controls.addView(end,new LinearLayout.LayoutParams(dp(90),dp(55)));
        FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-1,dp(80),Gravity.BOTTOM);
        root.addView(controls,cp);
        setContentView(root);
        mute.setOnClickListener(v->{ if(localAudio!=null) localAudio.setEnabled(!localAudio.enabled()); });
        cam.setOnClickListener(v->{ if(localVideo!=null) localVideo.setEnabled(!localVideo.enabled()); });
        end.setOnClickListener(v->finishCall(true));
        if (incoming) {
            new android.app.AlertDialog.Builder(this).setTitle("Příchozí videohovor")
                .setMessage(otherName + " ti volá.")
                .setPositiveButton("Přijmout", (d,w)->{ accepted=true; startCall(); })
                .setNegativeButton("Odmítnout", (d,w)->finishCall(true)).setCancelable(false).show();
        }
    }

    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){
        super.onRequestPermissionsResult(r,p,g);
        if(r==PERMS && g.length>=2 && g[0]==PackageManager.PERMISSION_GRANTED && g[1]==PackageManager.PERMISSION_GRANTED) startCall();
        else { Toast.makeText(this,"Pro videohovor je potřeba kamera a mikrofon.",Toast.LENGTH_LONG).show(); finish(); }
    }

    private void startCall() {
        if(finished || (incoming && !accepted)) return;
        try {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(this).createInitializationOptions());
            factory=PeerConnectionFactory.builder().createPeerConnectionFactory();
            egl=EglBase.create();
            remoteView.init(egl.getEglBaseContext(),null);
            localView.init(egl.getEglBaseContext(),null);
            remoteView.setEnableHardwareScaler(true);
            localView.setEnableHardwareScaler(true);
            remoteView.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT);
            localView.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL);
            localView.setZOrderMediaOverlay(true);
            localView.setMirror(true);
            startMedia();

            PeerConnection.RTCConfiguration cfg=new PeerConnection.RTCConfiguration(Arrays.asList(stun));
            cfg.sdpSemantics=PeerConnection.SdpSemantics.UNIFIED_PLAN;
            peer=factory.createPeerConnection(cfg,new Observer());
            if(peer==null) throw new Exception("Nelze vytvořit WebRTC spojení");

            // Create exactly one Unified Plan transceiver per media type and
            // attach our local track to its sender. This avoids duplicate m-lines
            // and also guarantees that the offer contains a valid send/receive
            // video section on QuickBlox WebRTC m105.
            RtpTransceiver.RtpTransceiverInit init =
                    new RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_RECV);
            RtpTransceiver audioTransceiver = peer.addTransceiver(
                    MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO, init);
            RtpTransceiver videoTransceiver = peer.addTransceiver(
                    MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO, init);
            if (audioTransceiver == null || videoTransceiver == null)
                throw new Exception("Nelze vytvořit audio/video transceiver");

            audioTransceiver.getSender().setTrack(localAudio, false);
            videoTransceiver.getSender().setTrack(localVideo, false);

            if(incoming) {
                // IMPORTANT: createAnswer is legal only after the remote OFFER has
                // successfully been applied. The old code called createAnswer
                // immediately, before the async setRemoteDescription completed.
                setRemote(incomingOffer, SessionDescription.Type.OFFER, () -> {
                    if (finished || peer == null) return;
                    peer.createAnswer(new SdpObserver(){
                        public void onCreateSuccess(SessionDescription d){
                            peer.setLocalDescription(new SdpObserver(){
                                public void onCreateSuccess(SessionDescription ignored){}
                                public void onSetSuccess(){ send("answer",enc(d.description)); }
                                public void onCreateFailure(String s){ showError("SDP create: "+s); }
                                public void onSetFailure(String s){ showError("SDP set: "+s); }
                            },new SessionDescription(d.type, sanitizeVideoSdp(d.description)));
                        }
                        public void onSetSuccess(){}
                        public void onCreateFailure(String s){ showError("SDP create: "+s); }
                        public void onSetFailure(String s){ showError("SDP set: "+s); }
                    },new MediaConstraints());
                });
            } else {
                peer.createOffer(new SdpObserver(){
                    public void onCreateSuccess(SessionDescription d){
                        peer.setLocalDescription(new SdpObserver(){
                            public void onCreateSuccess(SessionDescription ignored){}
                            public void onSetSuccess(){ send("offer",enc(d.description)); }
                            public void onCreateFailure(String s){ showError("SDP create: "+s); }
                            public void onSetFailure(String s){ showError("SDP set: "+s); }
                        },new SessionDescription(d.type, sanitizeVideoSdp(d.description)));
                    }
                    public void onSetSuccess(){}
                    public void onCreateFailure(String s){ showError("SDP create: "+s); }
                    public void onSetFailure(String s){ showError("SDP set: "+s); }
                },new MediaConstraints());
            }
            poll();
        } catch(Exception e){
            Toast.makeText(this,"Videohovor se nepodařilo spustit: "+e.getMessage(),Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private void startMedia() {
        VideoCapturer vc=createCapturer();
        capturer=vc;
        VideoSource vs=factory.createVideoSource(vc.isScreencast());
        vc.initialize(SurfaceTextureHelper.create("ICQ-Camera",egl.getEglBaseContext()),this,vs.getCapturerObserver());
        vc.startCapture(640,480,24);
        localVideo=factory.createVideoTrack("ICQ-V",vs);
        localVideo.addSink(localView);
        AudioSource as=factory.createAudioSource(new MediaConstraints());
        localAudio=factory.createAudioTrack("ICQ-A",as);
    }

    private VideoCapturer createCapturer() {
        CameraEnumerator e = Camera2Enumerator.isSupported(this) ? new Camera2Enumerator(this) : new Camera1Enumerator(true);
        for(String n:e.getDeviceNames()) if(e.isFrontFacing(n)) {
            VideoCapturer c=e.createCapturer(n,null); if(c!=null) return c;
        }
        for(String n:e.getDeviceNames()) { VideoCapturer c=e.createCapturer(n,null); if(c!=null) return c; }
        throw new RuntimeException("Kamera nebyla nalezena");
    }

    private void setRemote(String s, SessionDescription.Type t, Runnable afterSet) {
        if(s==null || s.isEmpty()) { showError("Chybí vzdálené SDP"); return; }
        s = sanitizeVideoSdp(s);
        peer.setRemoteDescription(new SdpObserver(){
            public void onCreateSuccess(SessionDescription d){}
            public void onSetSuccess(){
                remoteDescriptionSet = true;
                for(IceCandidate ice : pendingIce) peer.addIceCandidate(ice);
                pendingIce.clear();
                if(afterSet != null) runOnUiThread(afterSet);
            }
            public void onCreateFailure(String s){ showError("Remote SDP: "+s); }
            public void onSetFailure(String s){ showError("Remote SDP set: "+s); }
        },new SessionDescription(t,s));
    }

    // QuickBlox WebRTC m105 may advertise H264 in the generated SDP even
    // when the bundled receiver cannot accept H264. That causes:
    // "Failed to set local video description recv parameters".
    // Keep VP8 (and its RTX) for the video m-section on both sides.
    private String sanitizeVideoSdp(String sdp) {
        try {
            String[] lines = sdp.split("\\r\\n", -1);
            StringBuilder out = new StringBuilder();
            boolean inVideo = false;
            java.util.HashSet<String> keepPts = new java.util.HashSet<>();
            java.util.HashSet<String> rtxPts = new java.util.HashSet<>();
            for (String line : lines) {
                if (line.startsWith("m=")) {
                    inVideo = line.startsWith("m=video ");
                    keepPts.clear();
                    rtxPts.clear();
                    if (inVideo) {
                        String[] parts = line.split(" ");
                        for (int i = 3; i < parts.length; i++) keepPts.add(parts[i]);
                    }
                    out.append(line).append("\r\n");
                    continue;
                }
                if (!inVideo) {
                    out.append(line).append("\r\n");
                    continue;
                }
                if (line.startsWith("a=rtpmap:")) {
                    int colon=line.indexOf(':');
                    int space=line.indexOf(' ',colon+1);
                    String pt=line.substring(colon+1,space);
                    String codec=line.substring(space+1).toUpperCase(java.util.Locale.US);
                    if (codec.startsWith("H264/")) {
                        keepPts.remove(pt);
                        continue;
                    }
                    if (codec.startsWith("RTX/")) {
                        String[] kv=codec.split(" ");
                        // handled below from fmtp; keep candidate until fmtp tells us its apt
                    }
                }
                if (line.startsWith("a=fmtp:") && line.toLowerCase(java.util.Locale.US).contains("apt=")) {
                    int colon=line.indexOf(':');
                    int space=line.indexOf(' ',colon+1);
                    String pt=line.substring(colon+1,space);
                    String low=line.toLowerCase(java.util.Locale.US);
                    int apt=low.indexOf("apt=");
                    String aptPt=low.substring(apt+4).split("[; ]")[0];
                    if (!keepPts.contains(aptPt)) {
                        rtxPts.add(pt);
                        continue;
                    }
                }
                if (line.startsWith("a=rtpmap:")) {
                    int colon=line.indexOf(':');
                    int space=line.indexOf(' ',colon+1);
                    String pt=line.substring(colon+1,space);
                    if (rtxPts.contains(pt)) continue;
                }
                if (line.startsWith("a=fmtp:")) {
                    int colon=line.indexOf(':');
                    int space=line.indexOf(' ',colon+1);
                    String pt=line.substring(colon+1,space);
                    if (rtxPts.contains(pt)) continue;
                }
                if (line.startsWith("a=rtcp-fb:")) {
                    int colon=line.indexOf(':');
                    int space=line.indexOf(' ',colon+1);
                    String pt=line.substring(colon+1,space);
                    if (!keepPts.contains(pt)) continue;
                }
                out.append(line).append("\r\n");
            }
            // Rebuild video m-line using only VP8/RTX payloads that survived.
            String result=out.toString();
            String[] sec=result.split("(?=m=video )");
            StringBuilder rebuilt=new StringBuilder();
            for(String section:sec){
                if(!section.startsWith("m=video ")){rebuilt.append(section);continue;}
                String[] ls=section.split("\r\n",-1);
                StringBuilder sb=new StringBuilder();
                String m=ls[0];
                String[] mp=m.split(" ");
                sb.append(mp[0]).append(" ").append(mp[1]).append(" ").append(mp[2]);
                for(int i=3;i<mp.length;i++){
                    if(keepPts.contains(mp[i])) sb.append(" ").append(mp[i]);
                }
                sb.append("\r\n");
                for(int i=1;i<ls.length;i++){
                    String l=ls[i];
                    if(l.startsWith("a=rtpmap:")||l.startsWith("a=fmtp:")||l.startsWith("a=rtcp-fb:")){
                        int colon=l.indexOf(':'); int space=l.indexOf(' ',colon+1);
                        if(colon>0&&space>colon){
                            String pt=l.substring(colon+1,space);
                            if(!keepPts.contains(pt)) continue;
                        }
                    }
                    sb.append(l).append("\r\n");
                }
                rebuilt.append(sb);
            }
            return rebuilt.toString();
        } catch(Exception e) {
            return sdp;
        }
    }

    private void send(String type,String data) {
        try {
            String body="ICQ_CALL|"+type+"|"+session+"|"+data;
            backend.sendMessage(otherId,body,(ok,e)-> kotlin.Unit.INSTANCE);
        } catch(Exception ignored){}
    }

    private String enc(String s){ return Base64.encodeToString(s.getBytes(StandardCharsets.UTF_8),Base64.NO_WRAP|Base64.URL_SAFE); }
    private String dec(String s){ return new String(Base64.decode(s,Base64.NO_WRAP|Base64.URL_SAFE),StandardCharsets.UTF_8); }

    private void poll() {
        handler.postDelayed(()->{
            if(finished)return;
            backend.loadMessages(otherId,(ok,arr,err)->{
                if(ok) for(int i=0;i<arr.length();i++) {
                    try {
                        JSONObject m=arr.getJSONObject(i);
                        if(m.optString("sender_id").equals(getMyId())) continue;
                        String id=m.optString("id"); if(seen.contains(id))continue; seen.add(id);
                        String body=m.optString("body"); if(!body.startsWith("ICQ_CALL|"))continue;
                        String[] p=body.split("\\|",4); if(p.length<4 || !session.equals(p[2]))continue;
                        if("answer".equals(p[1])) setRemote(dec(p[3]),SessionDescription.Type.ANSWER,null);
                        else if("ice".equals(p[1])) {
                            JSONObject j=new JSONObject(dec(p[3]));
                            IceCandidate ice = new IceCandidate(j.optString("mid"),j.optInt("index"),j.optString("candidate"));
                            if (remoteDescriptionSet) peer.addIceCandidate(ice); else pendingIce.add(ice);
                        } else if("end".equals(p[1])) finishCall(false);
                    }catch(Exception ignored){}
                }
                return kotlin.Unit.INSTANCE;
            });
            poll();
        },700);
    }

    private void showError(String s){ runOnUiThread(() -> Toast.makeText(VideoCallActivity.this,s,Toast.LENGTH_SHORT).show()); }

    private String getMyId(){ return getSharedPreferences("kj_messenger",0).getString("supabase_user_id",""); }

    private void finishCall(boolean notify) {
        if(finished)return; finished=true;
        try{if(notify && otherId!=null)send("end","x");}catch(Exception ignored){}
        handler.removeCallbacksAndMessages(null);
        try{if(capturer!=null)capturer.stopCapture();}catch(Exception ignored){}
        if(peer!=null)peer.close();
        if(localView!=null)localView.release(); if(remoteView!=null)remoteView.release();
        if(egl!=null)egl.release();
        if(factory!=null)factory.dispose();
        active=false; finish();
    }

    @Override protected void onDestroy(){ finishCall(false); super.onDestroy(); }

    private int dp(int x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}

    private class Observer implements PeerConnection.Observer {
        public void onSignalingChange(PeerConnection.SignalingState s){}
        public void onIceConnectionChange(PeerConnection.IceConnectionState s){
            runOnUiThread(() -> {
                if(s == PeerConnection.IceConnectionState.CONNECTED || s == PeerConnection.IceConnectionState.COMPLETED)
                    Toast.makeText(VideoCallActivity.this,"Videohovor připojen",Toast.LENGTH_SHORT).show();
            });
        }
        public void onIceConnectionReceivingChange(boolean b){}
        public void onIceGatheringChange(PeerConnection.IceGatheringState s){}
        public void onIceCandidate(IceCandidate c){
            try{ JSONObject j=new JSONObject().put("mid",c.sdpMid).put("index",c.sdpMLineIndex).put("candidate",c.sdp); send("ice",enc(j.toString())); }catch(Exception ignored){}
        }
        public void onIceCandidatesRemoved(IceCandidate[] c){}
        public void onAddStream(MediaStream s){
            if(s.videoTracks.size()>0) runOnUiThread(() -> s.videoTracks.get(0).addSink(remoteView));
        }
        public void onRemoveStream(MediaStream s){}
        public void onDataChannel(DataChannel d){}
        public void onRenegotiationNeeded(){}
        public void onAddTrack(RtpReceiver r,MediaStream[] streams){
            MediaStreamTrack t=r.track();
            if(t instanceof VideoTrack) runOnUiThread(() -> {
                VideoTrack vt=(VideoTrack)t;
                vt.setEnabled(true);
                vt.addSink(remoteView);
            });
        }
        public void onRemoveTrack(RtpReceiver r){}
        public void onTrack(RtpTransceiver t){
            MediaStreamTrack track=t.getReceiver().track();
            if(track instanceof VideoTrack) runOnUiThread(() -> {
                VideoTrack vt=(VideoTrack)track;
                vt.setEnabled(true);
                vt.addSink(remoteView);
            });
        }
        public void onStandardizedIceConnectionChange(PeerConnection.IceConnectionState s){}
        public void onConnectionChange(PeerConnection.PeerConnectionState s){}
    }
}
