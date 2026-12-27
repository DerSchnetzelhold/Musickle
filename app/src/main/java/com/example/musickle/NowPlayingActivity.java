package com.example.musickle;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.ComponentName;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.audiofx.Visualizer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;
import com.google.common.util.concurrent.ListenableFuture;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Vollbild-Player mit dem Visualizer-Design von Luca.Dev (https://github.com/lkohberg/NowPlaying).
 * Die Oberfläche ist eine lokale HTML-Seite (assets/nowplaying), die ohne Internet läuft.
 * Titel, Interpret und Titelbild werden direkt aus der Audiodatei gelesen.
 */
public class NowPlayingActivity extends AppCompatActivity {
    private WebView web;
    private ListenableFuture<MediaController> future;
    private MediaController c;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private boolean pageReady;
    private String pushedId;
    private int insetT, insetB, insetL, insetR;

    // Audio-Analyse (echter Spektrum-Verlauf der Musik)
    private Visualizer viz;
    private int vizSession;
    private volatile byte[] lastWave;

    private final ActivityResultLauncher<String> micPerm =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), g -> updateViz());

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(false);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, wi) -> {
            Insets i = wi.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            float d = getResources().getDisplayMetrics().density;
            insetT = Math.round(i.top / d); insetB = Math.round(i.bottom / d);
            insetL = Math.round(i.left / d); insetR = Math.round(i.right / d);
            pushInsets();
            return wi;
        });

        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);          // speichert die Einstellungen des Visualizers
        ws.setAllowFileAccess(false);           // android_asset bleibt trotzdem erreichbar
        ws.setAllowContentAccess(false);
        ws.setBlockNetworkLoads(true);          // die Seite arbeitet komplett offline
        ws.setMediaPlaybackRequiresUserGesture(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
        });
        web.addJavascriptInterface(new Bridge(), "Android");
        web.loadUrl("file:///android_asset/nowplaying/index.html");

        SessionToken token = new SessionToken(this, new ComponentName(this, PlaybackService.class));
        future = new MediaController.Builder(this, token).buildAsync();
        future.addListener(() -> {
            try { c = future.get(); } catch (Exception e) { return; }
            c.addListener(new Player.Listener() {
                @Override public void onEvents(Player p, Player.Events e) {
                    if (e.contains(Player.EVENT_TIMELINE_CHANGED) || e.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) pushQueue();
                    pushTrack();
                    pushState();
                    updateViz();
                }
            });
            pushAll();
        }, ContextCompat.getMainExecutor(this));
    }

    // ---------- Nachrichten an die Seite ----------

    private void js(String code) {
        if (web != null) web.evaluateJavascript(code, null);
    }

    private void pushInsets() {
        if (pageReady) js("NP.insets(" + insetT + "," + insetB + "," + insetL + "," + insetR + ")");
    }

    private void pushAll() {
        if (!pageReady || c == null) return;
        pushInsets();
        pushedId = null;
        pushTrack();
        pushQueue();
        pushState();
        updateViz();
    }

    private void pushState() {
        if (!pageReady || c == null) return;
        long dur = c.getDuration();
        js("NP.state({playing:" + c.isPlaying() + ",pos:" + Math.max(0, c.getCurrentPosition())
                + ",dur:" + (dur == C.TIME_UNSET ? 0 : dur) + "})");
    }

    private void pushTrack() {
        if (!pageReady || c == null) return;
        MediaItem item = c.getCurrentMediaItem();
        if (item == null) {
            if (pushedId != null || c.getMediaItemCount() == 0) { pushedId = null; js("NP.track(null)"); }
            return;
        }
        final String id = item.mediaId;
        if (id.equals(pushedId)) return;
        pushedId = id;
        io.execute(() -> {
            SongMeta m;
            try { m = SongMeta.read(this, Long.parseLong(id)); } catch (Exception e) { return; }
            final SongMeta meta = m;
            handler.post(() -> {
                if (isDestroyed() || !id.equals(pushedId)) return; // inzwischen anderer Song
                try {
                    JSONObject o = new JSONObject();
                    o.put("id", id); o.put("title", Language.text(NowPlayingActivity.this, meta.title));
                    o.put("artist", Language.text(NowPlayingActivity.this, meta.artist));
                    o.put("album", meta.album == null ? "" : meta.album);
                    o.put("dur", meta.durationMs); o.put("cover", meta.cover);
                    js("NP.track(" + o + ")");
                    pushState();
                } catch (Exception ignored) { }
            });
        });
    }

    private void pushQueue() {
        if (!pageReady || c == null) return;
        try {
            JSONArray arr = new JSONArray();
            for (int i = 0; i < c.getMediaItemCount(); i++) {
                MediaItem it = c.getMediaItemAt(i);
                JSONObject o = new JSONObject();
                o.put("t", it.mediaMetadata.title == null ? "" : it.mediaMetadata.title.toString());
                o.put("a", it.mediaMetadata.artist == null ? "" : it.mediaMetadata.artist.toString());
                arr.put(o);
            }
            js("NP.queue({items:" + arr + ",idx:" + c.getCurrentMediaItemIndex() + "})");
        } catch (Exception ignored) { }
    }

    // ---------- Befehle der Seite ----------

    private class Bridge {
        @JavascriptInterface
        public void cmd(String cmd) {
            handler.post(() -> handle(cmd));
        }
    }

    private void handle(String cmd) {
        if (cmd.equals("ready")) { pageReady = true; pushAll(); askMicOnce(); return; }
        if (cmd.equals("refresh")) { pushAll(); return; }
        if (cmd.equals("close")) { finish(); return; }
        if (c == null) return;
        if (cmd.equals("toggle")) { if (c.isPlaying()) c.pause(); else c.play(); }
        else if (cmd.equals("next")) c.seekToNextMediaItem();
        else if (cmd.equals("prev")) { if (c.getCurrentPosition() > 3000) c.seekTo(0); else c.seekToPreviousMediaItem(); }
        else if (cmd.startsWith("seek:")) {
            try { c.seekTo(Long.parseLong(cmd.substring(5))); } catch (NumberFormatException ignored) { }
        } else if (cmd.startsWith("jump:")) {
            try { c.seekToDefaultPosition(Integer.parseInt(cmd.substring(5))); c.play(); } catch (NumberFormatException ignored) { }
        }
    }

    // ---------- Audio-Visualizer ----------

    private void askMicOnce() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return;
        SharedPreferences sp = getSharedPreferences("player", MODE_PRIVATE);
        if (sp.getBoolean("micAsked", false)) return;
        sp.edit().putBoolean("micAsked", true).apply();
        new AlertDialog.Builder(this)
                .setTitle(Language.text(this, "Visualizer im Takt der Musik"))
                .setMessage(Language.text(this, "Damit die Anzeige echt auf die Musik reagiert, verlangt Android für die Audio-Analyse die "
                        + "Berechtigung „Mikrofon“. Musickle nimmt nichts auf und hat keinen Internetzugriff. "
                        + "Ohne Erlaubnis läuft die Anzeige mit einem Beat, den du selbst antippen kannst."))
                .setPositiveButton(Language.text(this, "Erlauben"), (d, w) -> micPerm.launch(Manifest.permission.RECORD_AUDIO))
                .setNegativeButton(Language.text(this, "Nein danke"), null)
                .show();
    }

    private void updateViz() {
        boolean want = pageReady && c != null && c.isPlaying()
                && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        if (!want) { stopViz(); return; }
        int sid = PlaybackService.audioSessionId;
        if (viz != null && sid != vizSession) stopViz();
        if (viz != null || sid == 0) return;
        try {
            Visualizer v = new Visualizer(sid);
            v.setEnabled(false);
            v.setCaptureSize(Math.min(1024, Visualizer.getCaptureSizeRange()[1]));
            v.setDataCaptureListener(new Visualizer.OnDataCaptureListener() {
                @Override public void onWaveFormDataCapture(Visualizer vz, byte[] wf, int rate) { lastWave = wf.clone(); }
                @Override public void onFftDataCapture(Visualizer vz, byte[] fft, int rate) { sendSpectrum(fft, rate); }
            }, Visualizer.getMaxCaptureRate() / 2, true, true);
            v.setEnabled(true);
            viz = v;
            vizSession = sid;
        } catch (Exception e) {
            viz = null; // z. B. nicht unterstützt: Seite bleibt im Beat-Tipp-Modus
        }
    }

    private void stopViz() {
        if (viz != null) {
            try { viz.setEnabled(false); viz.release(); } catch (Exception ignored) { }
            viz = null;
            if (pageReady) js("NP.audioOff()");
        }
    }

    /** Rechnet die FFT-Rohdaten in 48 logarithmische Bänder um (wie die Seite sie erwartet) und schickt sie an die Seite. */
    private void sendSpectrum(byte[] fft, int rateMilliHz) {
        final int N = 48, n = fft.length;
        double hzPerBin = (rateMilliHz / 1000.0) / n;
        if (hzPerBin <= 0) return;
        int bins = n / 2;
        double[] mag = new double[bins];
        for (int k = 1; k < bins; k++) mag[k] = Math.hypot(fft[2 * k], fft[2 * k + 1]);

        StringBuilder sb = new StringBuilder(700);
        sb.append("NP.audio({b:[");
        double fMin = 40, fMax = Math.min(16000, rateMilliHz / 2000.0 * 0.95);
        for (int i = 0; i < N; i++) {
            double lo = fMin * Math.pow(fMax / fMin, i / (double) N), hi = fMin * Math.pow(fMax / fMin, (i + 1) / (double) N);
            int kLo = Math.max(1, (int) Math.round(lo / hzPerBin)), kHi = Math.max(kLo + 1, (int) Math.round(hi / hzPerBin));
            double m = 0;
            for (int k = kLo; k < kHi && k < bins; k++) if (mag[k] > m) m = mag[k];
            double gain = 2.8 * (1 + 1.2 * i / (N - 1.0)); // höhere Frequenzen sind leiser, leicht anheben
            if (i > 0) sb.append(',');
            sb.append(Math.min(255, (int) (m * gain)));
        }
        double bass = 0; int cnt = 0;
        for (int k = Math.max(1, (int) Math.round(40 / hzPerBin)); k <= Math.round(140 / hzPerBin) && k < bins; k++) { bass += mag[k]; cnt++; }
        bass = cnt == 0 ? 0 : bass / cnt;
        sb.append("],bass:").append(Math.min(255, (int) (bass * 2.8)));

        byte[] w = lastWave;
        double sq = 0;
        if (w != null && w.length > 0) {
            for (byte x : w) { double v = ((x & 0xFF) - 128) / 128.0; sq += v * v; }
            sq = Math.sqrt(sq / w.length);
        }
        sb.append(",lvl:").append(String.format(java.util.Locale.US, "%.3f", sq));
        if (w != null) {
            sb.append(",w:[");
            int step = Math.max(1, w.length / 128);
            for (int i = 0, j = 0; i < 128 && j < w.length; i++, j += step) {
                if (i > 0) sb.append(',');
                sb.append(w[j] & 0xFF);
            }
            sb.append(']');
        }
        sb.append("})");
        final String code = sb.toString();
        handler.post(() -> { if (viz != null) js(code); });
    }

    // ---------- Lebenszyklus ----------

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            pushState();
            updateViz();
            handler.postDelayed(this, 1000);
        }
    };

    @Override protected void onStart() { super.onStart(); handler.post(ticker); }

    @Override protected void onStop() {
        handler.removeCallbacks(ticker);
        stopViz(); // Analyse nur, solange die Seite sichtbar ist
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        stopViz();
        io.shutdownNow();
        if (future != null) MediaController.releaseFuture(future);
        if (web != null) { web.removeJavascriptInterface("Android"); web.destroy(); web = null; }
        super.onDestroy();
    }
}
