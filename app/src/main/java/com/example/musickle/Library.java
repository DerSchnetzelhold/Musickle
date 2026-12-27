package com.example.musickle;

import android.content.Context;
import android.database.Cursor;
import android.provider.MediaStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class Library {
    public static List<Song> load(Context ctx) {
        List<Song> out = new ArrayList<>();
        Map<String, Long> newSyncedSongs = SyncSettings.newSyncedSongs(ctx);
        String[] proj = {MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.SIZE,
                MediaStore.Audio.Media.DATE_MODIFIED};
        try (Cursor c = ctx.getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, proj,
                MediaStore.Audio.Media.IS_MUSIC + "!=0", null, MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC")) {
            if (c == null) return out;
            while (c.moveToNext()) {
                String artist = c.getString(2);
                if (artist == null || artist.equals("<unknown>")) artist = "Unbekannter Künstler";
                String fileName = c.getString(3);
                out.add(new Song(c.getLong(0), c.getString(1), artist, fileName, c.getLong(4),
                        c.getLong(5), newSyncedSongs.getOrDefault(fileName, 0L)));
            }
        } catch (SecurityException ignored) { }
        return out;
    }
}
