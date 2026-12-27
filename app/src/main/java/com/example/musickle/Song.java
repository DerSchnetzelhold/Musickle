package com.example.musickle;

import android.content.ContentUris;
import android.net.Uri;
import android.provider.MediaStore;

public class Song {
    public final long id;
    public final String title, artist;
    /** Dateiname auf dem Gerät (z. B. "lied.mp3"), wird für den Cloud-Sync als stabile Kennung genutzt. */
    public final String fileName;
    public final long size, dateModified;
    /** Zeitpunkt, zu dem der Titel per Cloud-Sync hinzugefügt wurde; 0 für andere Titel. */
    public final long syncedAt;

    public Song(long id, String title, String artist, String fileName, long size,
                long dateModified, long syncedAt) {
        this.id = id; this.title = title; this.artist = artist; this.fileName = fileName;
        this.size = size; this.dateModified = dateModified; this.syncedAt = syncedAt;
    }

    public Uri uri() {
        return ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
    }
}
