package com.example.sonora;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import androidx.core.content.ContextCompat;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Gleicht Songs und Playlists mit einem Cloud-Ordner ab (z. B. Google Drive), der über das
 * Android-Dateisystem (Storage Access Framework) eingebunden ist. Die App kennt keine Zugangsdaten
 * und greift selbst nicht auf das Internet zu – das erledigt die Drive-App.
 *
 * Ordnerinhalt:
 *   <Name>/lied.mp3 ...   Audiodateien
 *   <Name>/playlists.json Playlists (Songs über Dateinamen referenziert, daher geräteunabhängig)
 */
public class SyncManager {
    public static final String ACTION_SYNC_FINISHED = "com.example.sonora.SYNC_FINISHED";

    public interface Callback {
        void onLog(String line);
        void onDone(boolean ok, boolean changed, String summary);
    }

    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Set<String> AUDIO_EXT =
            new HashSet<>(Arrays.asList("mp3", "m4a", "aac", "flac", "ogg", "opus", "wav"));
    private static final String ORPHAN_ID = "drive-sync";
    private static final String PLAYLIST_FILE = "playlists.json";

    public static boolean isRunning() { return RUNNING.get(); }

    public static boolean online(Context ctx) {
        ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        Network n = cm.getActiveNetwork();
        if (n == null) return false;
        NetworkCapabilities nc = cm.getNetworkCapabilities(n);
        return nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    /** Startet den Sync im Hintergrund. Gibt false zurück, wenn bereits einer läuft. */
    public static boolean start(Context ctx, Callback cb) {
        if (!RUNNING.compareAndSet(false, true)) return false;
        final Context app = ctx.getApplicationContext();
        EXEC.execute(() -> work(app, cb));
        return true;
    }

    private static void work(Context app, Callback cb) {
        Run run = new Run(app, cb);
        boolean ok = false;
        String summary;
        try {
            run.execute();
            ok = true;
            summary = run.summary();
        } catch (Exception e) {
            summary = Language.text(app, "Fehler: ")
                    + Language.text(app, e.getMessage() != null ? e.getMessage() : e.toString());
        } finally {
            RUNNING.set(false);
        }
        final boolean fOk = ok, changed = run.changed();
        final String fSummary = summary;
        MAIN.post(() -> {
            if (changed) {
                app.sendBroadcast(new Intent(ACTION_SYNC_FINISHED)
                        .setPackage(app.getPackageName())
                        .putExtra("changed", true));
            }
            cb.onDone(fOk, changed, fSummary);
        });
    }

    private static String ext(String name) {
        int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(i + 1).toLowerCase(Locale.ROOT);
    }

    private static String mimeFor(String name) {
        switch (ext(name)) {
            case "m4a": return "audio/mp4";
            case "aac": return "audio/aac";
            case "flac": return "audio/flac";
            case "ogg": case "opus": return "audio/ogg";
            case "wav": return "audio/wav";
            default: return "audio/mpeg";
        }
    }

    private static class Doc {
        String id, name;
        boolean dir;
    }

    private static class Run {
        final Context app;
        final ContentResolver cr;
        final Callback cb;
        Uri tree;
        int downloaded, uploaded, failed;
        boolean playlistsDownChanged, playlistsUploaded;

        Run(Context app, Callback cb) { this.app = app; this.cr = app.getContentResolver(); this.cb = cb; }

        void log(String s) { MAIN.post(() -> cb.onLog(Language.text(app, s))); }

        boolean changed() { return downloaded > 0 || playlistsDownChanged; }

        String summary() {
            List<String> p = new ArrayList<>();
            p.add("↓ " + downloaded + " " + Language.text(app, "heruntergeladen"));
            p.add("↑ " + uploaded + " " + Language.text(app, "hochgeladen"));
            if (playlistsDownChanged) p.add(Language.text(app, "Playlists aktualisiert"));
            if (playlistsUploaded) p.add(Language.text(app, "Playlists hochgeladen"));
            if (failed > 0) p.add(failed + " " + Language.text(app, "Fehler"));
            return Language.text(app, "Fertig: ") + String.join(", ", p);
        }

        // ---------- Zugriff auf den Cloud-Ordner (Storage Access Framework) ----------

        List<Doc> list(String parentId) {
            List<Doc> out = new ArrayList<>();
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId);
            String[] proj = {DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE};
            try (Cursor c = cr.query(children, proj, null, null, null)) {
                while (c != null && c.moveToNext()) {
                    Doc d = new Doc();
                    d.id = c.getString(0);
                    d.name = c.getString(1);
                    d.dir = DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2));
                    if (d.name != null) out.add(d);
                }
            }
            return out;
        }

        Uri docUri(String docId) { return DocumentsContract.buildDocumentUriUsingTree(tree, docId); }

        Uri create(String parentId, String mime, String name) throws IOException {
            try {
                Uri u = DocumentsContract.createDocument(cr, docUri(parentId), mime, name);
                if (u == null) throw new IOException(Language.text(app, "Konnte \"") + name
                        + Language.text(app, "\" im Cloud-Ordner nicht anlegen"));
                return u;
            } catch (java.io.FileNotFoundException e) {
                throw new IOException(Language.text(app, "Speicherort nicht erreichbar – bitte neu wählen"));
            }
        }

        String readText(String docId) throws IOException {
            try (InputStream in = cr.openInputStream(docUri(docId))) {
                if (in == null) throw new IOException(Language.text(app, "Datei nicht lesbar"));
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                return bo.toString("UTF-8");
            }
        }

        // ---------- Ablauf ----------

        void execute() throws Exception {
            SyncSettings st = SyncSettings.load(app);
            if (!st.configured()) throw new IOException(Language.text(app, "Bitte zuerst einen Speicherort wählen."));
            if (!online(app)) throw new IOException(Language.text(app, "Keine Internetverbindung."));
            String perm = Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO
                    : Manifest.permission.READ_EXTERNAL_STORAGE;
            if (ContextCompat.checkSelfPermission(app, perm) != PackageManager.PERMISSION_GRANTED)
                throw new IOException(Language.text(app, "Zugriff auf Audiodateien fehlt (in den App-Berechtigungen erlauben)."));

            tree = Uri.parse(st.treeUri);
            boolean granted = false;
            for (UriPermission p : cr.getPersistedUriPermissions()) {
                if (p.getUri().equals(tree) && p.isReadPermission() && p.isWritePermission()) granted = true;
            }
            if (!granted) throw new IOException(Language.text(app, "Zugriff auf den Speicherort fehlt – bitte neu wählen."));

            // Musikordner finden oder automatisch anlegen
            String folderName = st.folderName.trim();
            String rootId = DocumentsContract.getTreeDocumentId(tree);
            String folderId = null;
            for (Doc d : list(rootId)) if (d.dir && d.name.equals(folderName)) { folderId = d.id; break; }
            if (folderId == null) {
                Uri created = create(rootId, DocumentsContract.Document.MIME_TYPE_DIR, folderName);
                folderId = DocumentsContract.getDocumentId(created);
                log(Language.text(app, "Ordner „") + folderName + Language.text(app, "“ wurde angelegt."));
            } else {
                log(Language.text(app, "Ordner „") + folderName + Language.text(app, "“ gefunden."));
            }

            List<Doc> remote = list(folderId);
            Doc remotePlDoc = null;
            Set<String> remoteNames = new HashSet<>();
            for (Doc d : remote) {
                if (d.dir) continue;
                remoteNames.add(d.name);
                if (d.name.equals(PLAYLIST_FILE)) remotePlDoc = d;
            }
            String remotePl = remotePlDoc == null ? null : readText(remotePlDoc.id);
            log(remoteNames.size() + Language.text(app, " Datei(en) im Cloud-Ordner."));

            // ---------- 1) Download: Songs, die lokal fehlen ----------
            List<Song> local = Library.load(app);
            Set<String> localNames = new HashSet<>();
            for (Song s : local) if (s.fileName != null) localNames.add(s.fileName);

            List<String> newNames = new ArrayList<>();
            Map<String, Long> newIds = new HashMap<>();
            for (Doc d : remote) {
                if (d.dir || !AUDIO_EXT.contains(ext(d.name)) || localNames.contains(d.name)) continue;
                log("⬇ " + d.name);
                try {
                    long id = saveDownload(d);
                    newNames.add(d.name);
                    newIds.put(d.name, id);
                    downloaded++;
                } catch (Exception e) {
                    failed++;
                    log("   " + Language.text(app, "Fehler: ")
                            + Language.text(app, e.getMessage() == null ? e.toString() : e.getMessage()));
                }
            }
            SyncSettings.markNewSyncedSongs(app, newNames);
            if (!newNames.isEmpty()) local = Library.load(app);

            Map<String, Song> byName = new HashMap<>();
            Map<Long, Song> byId = new HashMap<>();
            for (Song s : local) {
                if (s.fileName != null) byName.putIfAbsent(s.fileName, s);
                byId.put(s.id, s);
            }
            Map<String, Long> syncedSongTimes = SyncSettings.newSyncedSongs(app);
            // Falls MediaStore den neuen Song noch nicht liefert: Ersatzeintrag über die ID
            for (String n : newNames) {
                Long id = newIds.get(n);
                if (!byName.containsKey(n) && id != null && id >= 0) {
                    Song s = new Song(id, n.replaceFirst("\\.[^.]+$", ""), "Unbekannter Künstler", n, 0,
                            syncedSongTimes.getOrDefault(n, 0L));
                    byName.put(n, s);
                    byId.put(id, s);
                }
            }

            // ---------- 2) Playlists aus dem Cloud-Ordner einmischen ----------
            PlaylistStore store = new PlaylistStore(app);
            playlistsDownChanged = mergePlaylists(remotePl, byName, store);

            // ---------- 3) Upload: Songs, die im Cloud-Ordner fehlen ----------
            Set<Long> inPlaylists = new HashSet<>();
            for (PlaylistStore.Playlist p : store.all()) inPlaylists.addAll(p.songs);

            List<Song> toUpload = new ArrayList<>();
            Set<String> queued = new HashSet<>();
            for (Song s : local) {
                if (s.fileName == null || remoteNames.contains(s.fileName) || !queued.add(s.fileName)) continue;
                if (!st.uploadAll && !inPlaylists.contains(s.id)) continue;
                if (!AUDIO_EXT.contains(ext(s.fileName))) continue;
                toUpload.add(s);
            }
            int i = 0;
            for (Song s : toUpload) {
                i++;
                log("⬆ " + s.fileName + " (" + i + "/" + toUpload.size() + ")");
                try {
                    uploadSong(folderId, s);
                    uploaded++;
                } catch (Exception e) {
                    failed++;
                    log("   " + Language.text(app, "Fehler: ")
                            + Language.text(app, e.getMessage() == null ? e.toString() : e.getMessage()));
                }
            }

            // ---------- 4) playlists.json aktualisieren ----------
            String json = buildPlaylistJson(store, byId);
            if (remotePl == null || !json.equals(remotePl)) {
                if (remotePlDoc != null) DocumentsContract.deleteDocument(cr, docUri(remotePlDoc.id));
                Uri u = create(folderId, "application/json", PLAYLIST_FILE);
                try (OutputStream os = cr.openOutputStream(u, "w")) {
                    if (os == null) throw new IOException(Language.text(app, "playlists.json nicht beschreibbar"));
                    os.write(json.getBytes(StandardCharsets.UTF_8));
                }
                playlistsUploaded = true;
                log("Playlists im Cloud-Ordner gespeichert.");
            }
        }

        void uploadSong(String folderId, Song s) throws Exception {
            Uri target = create(folderId, mimeFor(s.fileName), s.fileName);
            try (InputStream in = cr.openInputStream(s.uri()); OutputStream os = cr.openOutputStream(target, "w")) {
                if (in == null || os == null) throw new IOException(Language.text(app, "Datei nicht les-/schreibbar"));
                copy(in, os);
            } catch (Exception e) {
                try { DocumentsContract.deleteDocument(cr, target); } catch (Exception ignored) { }
                throw e;
            }
        }

        static void copy(InputStream in, OutputStream out) throws IOException {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }

        /** Speichert die Datei im Musikordner (Music/Musickle) und gibt die MediaStore-ID zurück (oder -1). */
        long saveDownload(Doc d) throws Exception {
            String name = d.name;
            String mime = mimeFor(name);
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Audio.Media.DISPLAY_NAME, name);
                v.put(MediaStore.Audio.Media.TITLE, name.replaceFirst("\\.[^.]+$", ""));
                v.put(MediaStore.Audio.Media.MIME_TYPE, mime);
                v.put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Musickle");
                v.put(MediaStore.Audio.Media.IS_MUSIC, 1);
                v.put(MediaStore.Audio.Media.IS_PENDING, 1);
                Uri u = cr.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
                if (u == null) throw new IOException(Language.text(app, "Datei konnte nicht angelegt werden"));
                try (InputStream in = cr.openInputStream(docUri(d.id)); OutputStream os = cr.openOutputStream(u)) {
                    if (in == null || os == null) throw new IOException(Language.text(app, "Datei nicht les-/schreibbar"));
                    copy(in, os);
                } catch (Exception e) {
                    cr.delete(u, null, null);
                    throw e;
                }
                ContentValues done = new ContentValues();
                done.put(MediaStore.Audio.Media.IS_PENDING, 0);
                cr.update(u, done, null, null);
                return ContentUris.parseId(u);
            } else {
                if (ContextCompat.checkSelfPermission(app, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        != PackageManager.PERMISSION_GRANTED)
                    throw new IOException(Language.text(app, "Schreibrecht für Speicher fehlt"));
                File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Musickle");
                if (!dir.exists() && !dir.mkdirs()) throw new IOException(Language.text(app, "Ordner konnte nicht angelegt werden"));
                File out = new File(dir, name);
                try (InputStream in = cr.openInputStream(docUri(d.id)); OutputStream os = new FileOutputStream(out)) {
                    if (in == null) throw new IOException(Language.text(app, "Datei nicht lesbar"));
                    copy(in, os);
                } catch (Exception e) {
                    out.delete();
                    throw e;
                }
                final long[] id = {-1};
                CountDownLatch latch = new CountDownLatch(1);
                MediaScannerConnection.scanFile(app, new String[]{out.getAbsolutePath()}, new String[]{mime},
                        (p, uri) -> {
                            if (uri != null) { try { id[0] = ContentUris.parseId(uri); } catch (Exception ignored) { } }
                            latch.countDown();
                        });
                latch.await(10, TimeUnit.SECONDS);
                return id[0];
            }
        }

        PlaylistStore.Playlist find(List<PlaylistStore.Playlist> list, String id) {
            for (PlaylistStore.Playlist p : list) if (p.id.equals(id)) return p;
            return null;
        }

        /** Playlists aus dem Cloud-Ordner einmischen; die lokale Reihenfolge bleibt erhalten. */
        boolean mergePlaylists(String remoteText, Map<String, Song> byName, PlaylistStore store)
                throws JSONException {
            boolean changed = false;
            List<PlaylistStore.Playlist> pls = store.all();
            Map<String, PlaylistStore.Playlist> byPlaylistId = new HashMap<>();
            Map<String, Set<Long>> songIdsByPlaylist = new HashMap<>();
            for (PlaylistStore.Playlist p : pls) {
                byPlaylistId.put(p.id, p);
                songIdsByPlaylist.put(p.id, new HashSet<>(p.songs));
            }
            if (find(pls, ORPHAN_ID) != null) {
                pls.removeIf(p -> ORPHAN_ID.equals(p.id));
                byPlaylistId.remove(ORPHAN_ID);
                songIdsByPlaylist.remove(ORPHAN_ID);
                changed = true;
                log("Automatische Playlist „Drive Sync“ entfernt.");
            }
            if (remoteText != null) {
                try {
                    JSONArray arr = new JSONObject(remoteText).optJSONArray("playlists");
                    for (int i = 0; arr != null && i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        String id = o.optString("id"), name = o.optString("name");
                        if (id.isEmpty() || name.isEmpty() || ORPHAN_ID.equals(id)) continue;
                        PlaylistStore.Playlist p = byPlaylistId.get(id);
                        boolean pc = false;
                        if (p == null) {
                            p = new PlaylistStore.Playlist();
                            p.id = id;
                            p.name = name;
                            pls.add(p);
                            byPlaylistId.put(id, p);
                            songIdsByPlaylist.put(id, new HashSet<>());
                            pc = true;
                            log(Language.text(app, "Neue Playlist: ") + name);
                        }
                        JSONArray ss = o.optJSONArray("songs");
                        Set<Long> knownSongIds = songIdsByPlaylist.get(id);
                        for (int j = 0; ss != null && j < ss.length(); j++) {
                            Song s = byName.get(ss.optString(j));
                            if (s != null && knownSongIds.add(s.id)) {
                                p.songs.add(s.id);
                                pc = true;
                            }
                        }
                        if (pc) changed = true;
                    }
                } catch (JSONException e) {
                    log("playlists.json im Cloud-Ordner ist ungültig und wird ignoriert.");
                }
            }
            if (changed) store.replaceAll(pls);
            return changed;
        }

        String buildPlaylistJson(PlaylistStore store, Map<Long, Song> byId) throws JSONException {
            JSONArray arr = new JSONArray();
            for (PlaylistStore.Playlist p : store.all()) {
                JSONObject o = new JSONObject();
                o.put("id", p.id);
                o.put("name", p.name);
                JSONArray ss = new JSONArray();
                for (long id : p.songs) {
                    Song s = byId.get(id);
                    if (s != null && s.fileName != null) ss.put(s.fileName);
                }
                o.put("songs", ss);
                arr.put(o);
            }
            return new JSONObject().put("version", 1).put("playlists", arr).toString(2);
        }
    }
}
