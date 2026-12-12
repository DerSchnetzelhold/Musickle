package com.example.sonora;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Einstellungen für den Cloud-Sync (lokal in den SharedPreferences). */
public class SyncSettings {
    public static final String DEFAULT_FOLDER = "Sonora-Musik";
    private static final String NEW_SONG_PREFIX = "newSyncedSong:";
    private static final long NEW_SONG_DURATION_MS = 7L * 24 * 60 * 60 * 1000;

    /** Vom Nutzer gewählter Speicherort (z. B. Google Drive), als Tree-URI. */
    public String treeUri = "";
    /** Name des Unterordners, der dort automatisch angelegt bzw. verwendet wird. */
    public String folderName = DEFAULT_FOLDER;
    public boolean uploadAll = false, auto = false;
    public long lastAuto = 0;

    public static SyncSettings load(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences("sync", Context.MODE_PRIVATE);
        SyncSettings s = new SyncSettings();
        s.treeUri = sp.getString("treeUri", "");
        s.folderName = sp.getString("folderName", DEFAULT_FOLDER);
        s.uploadAll = sp.getBoolean("uploadAll", false);
        s.auto = sp.getBoolean("auto", false);
        s.lastAuto = sp.getLong("lastAuto", 0);
        return s;
    }

    public void save(Context ctx) {
        ctx.getSharedPreferences("sync", Context.MODE_PRIVATE).edit()
                .putString("treeUri", treeUri).putString("folderName", folderName)
                .putBoolean("uploadAll", uploadAll).putBoolean("auto", auto)
                .putLong("lastAuto", lastAuto).apply();
    }

    public boolean configured() {
        return treeUri != null && !treeUri.isEmpty() && folderName != null && !folderName.trim().isEmpty();
    }

    public static Map<String, Long> newSyncedSongs(Context ctx) {
        Map<String, Long> out = new HashMap<>();
        long cutoff = System.currentTimeMillis() - NEW_SONG_DURATION_MS;
        for (Map.Entry<String, ?> entry : ctx.getSharedPreferences("sync", Context.MODE_PRIVATE).getAll().entrySet()) {
            if (!entry.getKey().startsWith(NEW_SONG_PREFIX) || !(entry.getValue() instanceof Long)) continue;
            long timestamp = (Long) entry.getValue();
            if (timestamp >= cutoff) out.put(entry.getKey().substring(NEW_SONG_PREFIX.length()), timestamp);
        }
        return out;
    }

    public static void markNewSyncedSongs(Context ctx, List<String> fileNames) {
        if (fileNames.isEmpty()) return;
        SharedPreferences prefs = ctx.getSharedPreferences("sync", Context.MODE_PRIVATE);
        long cutoff = System.currentTimeMillis() - NEW_SONG_DURATION_MS;
        SharedPreferences.Editor editor = prefs.edit();
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            if (entry.getKey().startsWith(NEW_SONG_PREFIX)
                    && (!(entry.getValue() instanceof Long) || (Long) entry.getValue() < cutoff)) {
                editor.remove(entry.getKey());
            }
        }
        long now = System.currentTimeMillis();
        for (String fileName : fileNames) editor.putLong(NEW_SONG_PREFIX + fileName, now);
        editor.apply();
    }
}
