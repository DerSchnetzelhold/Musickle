package com.example.musickle;

import androidx.annotation.Nullable;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/** Spielt Musik im Hintergrund inkl. Benachrichtigung & Sperrbildschirm-Steuerung. */
public class PlaybackService extends MediaSessionService {
    /** Audio-Session des Players (gleicher Prozess), wird für den Audio-Visualizer benötigt. */
    public static volatile int audioSessionId = 0;
    private MediaSession session;
    private ListeningStats listeningStats;
    private ExoPlayer player;
    private long lastStatsTick;

    private final Handler statsHandler = new Handler(Looper.getMainLooper());
    private final Runnable statsTicker = new Runnable() {
        @Override public void run() {
            long now = SystemClock.elapsedRealtime();
            long elapsed = now - lastStatsTick;
            lastStatsTick = now;
            if (player != null && player.isPlaying() && player.getCurrentMediaItem() != null) {
                listeningStats.recordListening(player.getCurrentMediaItem().mediaId, Math.min(elapsed, 10000));
            }
            statsHandler.postDelayed(this, 5000);
        }
    };

    @Override
    @UnstableApi
    public void onCreate() {
        super.onCreate();
        listeningStats = new ListeningStats(this);
        player = new ExoPlayer.Builder(this)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .setUsage(C.USAGE_MEDIA).build(), true)
                .setHandleAudioBecomingNoisy(true)
                .build();
        player.setPauseAtEndOfMediaItems(false);
        audioSessionId = player.getAudioSessionId();
        player.addListener(new Player.Listener() {
            @Override public void onAudioSessionIdChanged(int id) { audioSessionId = id; }
            @Override public void onMediaItemTransition(androidx.media3.common.MediaItem item, int reason) {
                if (item != null) listeningStats.recordStarted();
            }
        });
        session = new MediaSession.Builder(this, player).build();
        lastStatsTick = SystemClock.elapsedRealtime();
        statsHandler.postDelayed(statsTicker, 5000);
    }

    @Nullable
    @Override
    public MediaSession onGetSession(MediaSession.ControllerInfo controllerInfo) {
        return session;
    }

    @Override
    public void onDestroy() {
        statsHandler.removeCallbacksAndMessages(null);
        session.getPlayer().release();
        session.release();
        super.onDestroy();
    }
}
