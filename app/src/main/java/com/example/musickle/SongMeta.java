package com.example.musickle;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.LruCache;
import java.io.ByteArrayOutputStream;

/** Liest Titel, Interpret, Album und Titelbild direkt aus der Audiodatei (ID3-/Container-Tags). */
public class SongMeta {
    public String title, artist, album;
    /** Titelbild als data:-URL (JPEG), nie null – ohne eingebettetes Cover wird ein Platzhalter erzeugt. */
    public String cover;
    public long durationMs;

    private static final LruCache<Long, SongMeta> CACHE = new LruCache<>(40);
    private static String placeholder;

    public static SongMeta read(Context ctx, long id) {
        SongMeta cached = CACHE.get(id);
        if (cached != null) return cached;
        SongMeta m = new SongMeta();
        Uri uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(ctx, uri);
            m.title = clean(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE));
            m.artist = clean(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST));
            if (m.artist == null) m.artist = clean(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST));
            m.album = clean(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM));
            String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (d != null) { try { m.durationMs = Long.parseLong(d); } catch (NumberFormatException ignored) { } }
            byte[] pic = r.getEmbeddedPicture();
            if (pic != null) m.cover = toDataUrl(pic);
        } catch (Exception ignored) {
        } finally {
            try { r.release(); } catch (Exception ignored) { }
        }
        if (m.title == null) m.title = fileTitle(ctx, uri);
        if (m.artist == null) m.artist = "Unbekannter Künstler";
        if (m.cover == null) m.cover = placeholder();
        CACHE.put(id, m);
        return m;
    }

    private static String clean(String s) {
        if (s == null) return null;
        s = s.trim();
        return s.isEmpty() ? null : s;
    }

    /** Fallback: Dateiname ohne Endung. */
    private static String fileTitle(Context ctx, Uri uri) {
        try (Cursor c = ctx.getContentResolver().query(uri,
                new String[]{MediaStore.Audio.Media.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null)
                return c.getString(0).replaceFirst("\\.[^.]+$", "");
        } catch (Exception ignored) { }
        return "Unbekannter Titel";
    }

    private static String toDataUrl(byte[] data) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            int max = Math.max(o.outWidth, o.outHeight), sample = 1;
            while (max / sample > 1280) sample *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length, o);
            if (b == null) return null;
            if (Math.max(b.getWidth(), b.getHeight()) > 700) {
                float f = 700f / Math.max(b.getWidth(), b.getHeight());
                Bitmap s = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * f), Math.round(b.getHeight() * f), true);
                if (s != b) b.recycle();
                b = s;
            }
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, 88, bo);
            b.recycle();
            return "data:image/jpeg;base64," + Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Violetter Farbverlauf mit Musiknote für Songs ohne eingebettetes Cover. */
    private static synchronized String placeholder() {
        if (placeholder != null) return placeholder;
        int s = 512;
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, s, s, 0xFFA58BFF, 0xFF5B3FD6, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, s, s, p);
        p.setShader(null);
        p.setColor(0xFFFFFFFF);
        // Musiknote (Material-Pfad, 24er-Raster, skaliert)
        Path note = new Path();
        float k = s / 24f * 0.55f, ox = s * 0.5f - 13 * k, oy = s * 0.5f - 12 * k;
        c.save();
        c.translate(ox, oy);
        c.scale(k, k);
        note.addCircle(10, 17, 4, Path.Direction.CW);
        note.addRect(12, 3, 14, 17, Path.Direction.CW);
        note.addRect(12, 3, 18, 7, Path.Direction.CW);
        c.drawPath(note, p);
        c.restore();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 85, bo);
        b.recycle();
        placeholder = "data:image/jpeg;base64," + Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
        return placeholder;
    }
}
