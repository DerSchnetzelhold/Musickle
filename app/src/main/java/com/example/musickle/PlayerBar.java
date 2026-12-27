package com.example.musickle;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageButton;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.ProgressBar;
import androidx.core.content.ContextCompat;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.C;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Untere Player-Leiste, verbindet sich mit dem PlaybackService. */
public class PlayerBar {
    public interface Listener { void onCurrentChanged(String mediaId); }

    private final Activity act;
    private final Listener listener;
    private final TextView title, artist, pos, dur;
    private final SeekBar seek;
    private final ImageButton btnPlay, btnCompactPlay, btnShuffle, btnRepeat;
    private final View progressRow, controlsRow, playerRoot;
    private final SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ListenableFuture<MediaController> future;
    private MediaController c;
    private boolean dragging;
    private List<Song> pendingPlaySongs, pendingQueueSongs;
    private int pendingPlayIndex;
    private String pendingPlaySource, pendingQueueSource;
    private TextView homeTitle, homeArtist;
    private ImageButton homePlay;
    private View homeTrackInfo;
    private ProgressBar homeProgress;

    public PlayerBar(Activity a, Listener l) {
        act = a; listener = l;
        title = a.findViewById(R.id.barTitle);
        artist = a.findViewById(R.id.barArtist);
        pos = a.findViewById(R.id.barPos);
        dur = a.findViewById(R.id.barDur);
        seek = a.findViewById(R.id.barSeek);
        btnPlay = a.findViewById(R.id.btnPlay);
        btnCompactPlay = a.findViewById(R.id.btnCompactPlay);
        progressRow = a.findViewById(R.id.barProgressRow);
        controlsRow = a.findViewById(R.id.barControls);
        btnShuffle = a.findViewById(R.id.btnShuffle);
        btnRepeat = a.findViewById(R.id.btnRepeat);
        playerRoot = a.findViewById(R.id.playerBar);
        prefs = a.getSharedPreferences("player", Activity.MODE_PRIVATE);

        btnShuffle.setOnClickListener(v -> {
            if (c == null) return;
            boolean on = !c.getShuffleModeEnabled();
            c.setShuffleModeEnabled(on);
            prefs.edit().putBoolean("shuffle", on).apply();
        });
        btnRepeat.setOnClickListener(v -> {
            if (c == null) return;
            int next;
            switch (c.getRepeatMode()) {
                case Player.REPEAT_MODE_OFF: next = Player.REPEAT_MODE_ALL; break;
                case Player.REPEAT_MODE_ALL: next = Player.REPEAT_MODE_ONE; break;
                default: next = Player.REPEAT_MODE_OFF;
            }
            c.setRepeatMode(next);
            prefs.edit().putInt("repeat", next).apply();
        });

        View.OnClickListener openPlayer = v -> {
            if (c != null && c.getMediaItemCount() > 0) act.startActivity(new Intent(act, NowPlayingActivity.class));
        };
        title.setOnClickListener(openPlayer);
        artist.setOnClickListener(openPlayer);

        View.OnClickListener togglePlayback = v -> {
            if (c == null) return;
            if (c.isPlaying()) c.pause(); else c.play();
        };
        btnPlay.setOnClickListener(togglePlayback);
        btnCompactPlay.setOnClickListener(togglePlayback);
        a.findViewById(R.id.btnNext).setOnClickListener(v -> { if (c != null) c.seekToNextMediaItem(); });
        a.findViewById(R.id.btnPrev).setOnClickListener(v -> {
            if (c == null) return;
            if (c.getCurrentPosition() > 3000) c.seekTo(0); else c.seekToPreviousMediaItem();
        });
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser) pos.setText(fmt(p));
            }
            @Override public void onStartTrackingTouch(SeekBar s) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar s) {
                dragging = false;
                if (c != null) c.seekTo(s.getProgress());
            }
        });

        SessionToken token = new SessionToken(a, new ComponentName(a, PlaybackService.class));
        future = new MediaController.Builder(a, token).buildAsync();
        future.addListener(() -> {
            try { c = future.get(); } catch (Exception e) { return; }
            c.setShuffleModeEnabled(prefs.getBoolean("shuffle", false));
            c.setRepeatMode(prefs.getInt("repeat", Player.REPEAT_MODE_OFF));
            c.addListener(new Player.Listener() {
                @Override public void onEvents(Player p, Player.Events e) { refresh(); }
            });
            if (pendingPlaySongs != null) {
                List<Song> songs = pendingPlaySongs;
                int index = pendingPlayIndex;
                String source = pendingPlaySource;
                pendingPlaySongs = null;
                pendingPlaySource = null;
                play(songs, index, source);
            }
            if (pendingQueueSongs != null) {
                List<Song> songs = pendingQueueSongs;
                String source = pendingQueueSource;
                pendingQueueSongs = null;
                pendingQueueSource = null;
                syncQueue(source, songs);
            }
            refresh();
            handler.post(ticker);
        }, ContextCompat.getMainExecutor(a));
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (c != null && !dragging) {
                long position = Math.max(0, c.getCurrentPosition());
                seek.setProgress((int) position);
                pos.setText(fmt(position));
                updateHomeProgress(position, c.getDuration());
            }
            handler.postDelayed(this, 500);
        }
    };

    private void refresh() {
        if (c == null) return;
        MediaItem item = c.getCurrentMediaItem();
        if (item != null) {
            title.setText(item.mediaMetadata.title == null
                    ? Language.text(act, "Unbekannter Titel") : item.mediaMetadata.title);
            artist.setText(item.mediaMetadata.artist == null ? ""
                    : Language.text(act, item.mediaMetadata.artist.toString()));
        } else {
            title.setText(Language.text(act, "Nichts ausgewählt"));
            artist.setText("");
        }
        long d = c.getDuration();
        if (d != C.TIME_UNSET && d > 0) { seek.setMax((int) d); dur.setText(fmt(d)); }
        updateHomeProgress(c.getCurrentPosition(), d);
        btnPlay.setImageResource(c.isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);
        btnCompactPlay.setImageResource(c.isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);
        if (homePlay != null) {
            homePlay.setImageResource(c.isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);
            homePlay.setContentDescription(Language.text(act,
                    c.isPlaying() ? "Wiedergabe pausieren" : "Wiedergabe fortsetzen"));
        }
        if (homeTitle != null) {
            homeTitle.setText(item == null || item.mediaMetadata.title == null
                    ? Language.text(act, "Noch nichts läuft") : item.mediaMetadata.title);
            homeArtist.setText(item == null || item.mediaMetadata.artist == null
                    ? Language.text(act, "Wähle einen Song aus deiner Bibliothek")
                    : Language.text(act, item.mediaMetadata.artist.toString()));
        }
        int on = act.getColor(R.color.accent), off = act.getColor(R.color.text2);
        btnShuffle.setImageTintList(ColorStateList.valueOf(c.getShuffleModeEnabled() ? on : off));
        int rm = c.getRepeatMode();
        btnRepeat.setImageResource(rm == Player.REPEAT_MODE_ONE ? R.drawable.ic_repeat_one : R.drawable.ic_repeat);
        btnRepeat.setImageTintList(ColorStateList.valueOf(rm == Player.REPEAT_MODE_OFF ? off : on));
        if (listener != null) listener.onCurrentChanged(item == null ? null : item.mediaId);
    }

    private static MediaItem toItem(Song s, String sourceId) {
        Bundle extras = new Bundle();
        extras.putString("src", sourceId);
        return new MediaItem.Builder()
                .setMediaId(String.valueOf(s.id))
                .setUri(s.uri())
                .setMediaMetadata(new MediaMetadata.Builder()
                        .setTitle(s.title).setArtist(s.artist).setExtras(extras).build())
                .build();
    }

    /** Spielt die Liste ab dem angegebenen Index; danach läuft die Liste weiter.
     *  sourceId kennzeichnet die Quelle (z. B. Playlist-ID), damit Änderungen live übernommen werden können. */
    public void play(List<Song> songs, int index, String sourceId) {
        if (index < 0 || index >= songs.size()) return;
        if (c == null) {
            pendingPlaySongs = new ArrayList<>(songs);
            pendingPlayIndex = index;
            pendingPlaySource = sourceId;
            return;
        }
        String selectedId = String.valueOf(songs.get(index).id);
        MediaItem currentItem = c.getCurrentMediaItem();
        if (currentItem != null && currentItem.mediaId.equals(selectedId)) {
            openNowPlaying();
            return;
        }
        List<MediaItem> items = new ArrayList<>();
        for (Song s : songs) items.add(toItem(s, sourceId));
        c.setMediaItems(items, index, 0);
        c.prepare();
        c.play();
        if (PlaybackSettings.openVisualizerOnPlay(act)) openNowPlaying();
    }

    private void openNowPlaying() {
        act.startActivity(new Intent(act, NowPlayingActivity.class));
    }

    private String currentSource() {
        if (c == null) return null;
        MediaItem it = c.getCurrentMediaItem();
        if (it == null || it.mediaMetadata.extras == null) return null;
        return it.mediaMetadata.extras.getString("src");
    }

    /**
     * Übernimmt Änderungen (Reihenfolge, Entfernen, Hinzufügen) in die laufende Warteschlange,
     * falls diese gerade aus der angegebenen Quelle abgespielt wird. Der aktuelle Song läuft ungestört weiter.
     */
    public void syncQueue(String sourceId, List<Song> songs) {
        if (sourceId == null) return;
        if (c == null) {
            pendingQueueSource = sourceId;
            pendingQueueSongs = new ArrayList<>(songs);
            return;
        }
        if (!sourceId.equals(currentSource())) return;
        Set<String> want = new HashSet<>();
        for (Song s : songs) want.add(String.valueOf(s.id));
        // entfernte Songs raus
        for (int i = c.getMediaItemCount() - 1; i >= 0; i--) {
            if (!want.contains(c.getMediaItemAt(i).mediaId)) c.removeMediaItem(i);
        }
        // neue Songs hinten anhängen
        Set<String> have = new HashSet<>();
        for (int i = 0; i < c.getMediaItemCount(); i++) have.add(c.getMediaItemAt(i).mediaId);
        for (Song s : songs) if (!have.contains(String.valueOf(s.id))) c.addMediaItem(toItem(s, sourceId));
        // Reihenfolge angleichen
        for (int i = 0; i < songs.size() && i < c.getMediaItemCount(); i++) {
            String id = String.valueOf(songs.get(i).id);
            for (int j = i; j < c.getMediaItemCount(); j++) {
                if (c.getMediaItemAt(j).mediaId.equals(id)) {
                    if (j != i) c.moveMediaItem(j, i);
                    break;
                }
            }
        }
    }

    public String currentId() {
        if (c == null || c.getCurrentMediaItem() == null) return null;
        return c.getCurrentMediaItem().mediaId;
    }

    public void setCompact(boolean compact) {
        progressRow.setVisibility(compact ? View.GONE : View.VISIBLE);
        controlsRow.setVisibility(compact ? View.GONE : View.VISIBLE);
        btnPlay.setVisibility(compact ? View.GONE : View.VISIBLE);
        btnCompactPlay.setVisibility(compact ? View.VISIBLE : View.GONE);
    }

    public void bindHomePlayer(TextView homeTitle, TextView homeArtist, ImageButton homePlay,
                               View homeTrackInfo, ProgressBar homeProgress, Runnable onEmpty) {
        this.homeTitle = homeTitle;
        this.homeArtist = homeArtist;
        this.homePlay = homePlay;
        this.homeTrackInfo = homeTrackInfo;
        this.homeProgress = homeProgress;
        homePlay.setOnClickListener(v -> togglePlayback());
        View.OnClickListener openCurrent = v -> {
            if (hasCurrentTrack()) act.startActivity(new Intent(act, NowPlayingActivity.class));
            else onEmpty.run();
        };
        homeTrackInfo.setOnClickListener(openCurrent);
        refresh();
    }

    private void updateHomeProgress(long position, long duration) {
        if (homeProgress == null) return;
        int progress = duration == C.TIME_UNSET || duration <= 0
                ? 0 : (int) Math.min(1000, Math.max(0, position * 1000 / duration));
        homeProgress.setProgress(progress);
    }

    public void setVisible(boolean visible) {
        playerRoot.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private boolean hasCurrentTrack() {
        return c != null && c.getCurrentMediaItem() != null;
    }

    private void togglePlayback() {
        if (!hasCurrentTrack()) return;
        if (c.isPlaying()) c.pause(); else c.play();
    }

    public void release() {
        handler.removeCallbacksAndMessages(null);
        MediaController.releaseFuture(future);
    }

    private static String fmt(long ms) {
        long s = ms / 1000;
        return String.format(Locale.getDefault(), "%d:%02d", s / 60, s % 60);
    }
}
