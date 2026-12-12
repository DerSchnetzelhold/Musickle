package com.example.sonora;

import androidx.annotation.Nullable;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;

/** Spielt Musik im Hintergrund inkl. Benachrichtigung & Sperrbildschirm-Steuerung. */
public class PlaybackService extends MediaSessionService {
    /** Audio-Session des Players (gleicher Prozess), wird für den Audio-Visualizer benötigt. */
    public static volatile int audioSessionId = 0;
    private MediaSession session;

    @Override
    public void onCreate() {
        super.onCreate();
        ExoPlayer player = new ExoPlayer.Builder(this)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .setUsage(C.USAGE_MEDIA).build(), true)
                .setHandleAudioBecomingNoisy(true)
                .build();
        audioSessionId = player.getAudioSessionId();
        player.addListener(new Player.Listener() {
            @Override public void onAudioSessionIdChanged(int id) { audioSessionId = id; }
        });
        session = new MediaSession.Builder(this, player).build();
    }

    @Nullable
    @Override
    public MediaSession onGetSession(MediaSession.ControllerInfo controllerInfo) {
        return session;
    }

    @Override
    public void onDestroy() {
        session.getPlayer().release();
        session.release();
        super.onDestroy();
    }
}
