package com.example.musickle;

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
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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
 * Ordnerinhalt: inhaltsadressierte Audiodateien, playlists.json und ein Zustandssnapshot je Gerät.
 */
public class SyncManager {
    public static final String ACTION_SYNC_FINISHED = "com.example.musickle.SYNC_FINISHED";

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
    private static final String CLOUD_SONG_PREFIX = "musickle-song-";
    private static final String DEVICE_PLAYLIST_PREFIX = "musickle-playlists-";
    private static final String SONG_HASH_CACHE_PREFIX = "songHash:";
    private static final String PLAYLIST_SYNC_STATE = "playlistSyncState";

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
            Map<String, Doc> remoteSongsByKey = new HashMap<>();
            List<Doc> remoteDeviceStates = new ArrayList<>();
            String deviceId = syncDeviceId();
            String deviceStateName = DEVICE_PLAYLIST_PREFIX + deviceId + ".json";
            for (Doc d : remote) {
                if (d.dir) continue;
                remoteNames.add(d.name);
                if (d.name.equals(PLAYLIST_FILE)) remotePlDoc = d;
                if (d.name.startsWith(DEVICE_PLAYLIST_PREFIX) && d.name.endsWith(".json")) {
                    remoteDeviceStates.add(d);
                }
                String key = cloudSongKey(d.name);
                if (key != null && AUDIO_EXT.contains(ext(originalFileName(d.name)))) {
                    remoteSongsByKey.putIfAbsent(key, d);
                }
            }
            String remotePl = remotePlDoc == null ? null : readText(remotePlDoc.id);
            List<String> remotePlaylistTexts = new ArrayList<>();
            if (remotePl != null) remotePlaylistTexts.add(remotePl);
            String ownDeviceState = null;
            for (Doc d : remoteDeviceStates) {
                String text = readText(d.id);
                remotePlaylistTexts.add(text);
                if (deviceStateName.equals(d.name) && ownDeviceState == null) ownDeviceState = text;
            }
            log(remoteNames.size() + Language.text(app, " Datei(en) im Cloud-Ordner."));

            // ---------- 1) Download: Songs, die lokal fehlen ----------
            List<Song> local = Library.load(app);
            Set<String> localNames = new HashSet<>();
            for (Song s : local) if (s.fileName != null) localNames.add(s.fileName);
            Map<Long, String> keyById = new HashMap<>();
            Map<String, Song> byKey = new HashMap<>();
            Map<String, Song> byName = new HashMap<>();
            indexSongs(local, keyById, byKey, byName);
            Map<Long, Song> byId = new HashMap<>();
            for (Song s : local) byId.put(s.id, s);

            List<String> newNames = new ArrayList<>();
            Map<String, Long> newIds = new HashMap<>();
            Map<String, String> newKeys = new HashMap<>();
            Set<String> availableKeys = new HashSet<>(byKey.keySet());
            for (Doc d : remote) {
                if (d.dir || !AUDIO_EXT.contains(ext(originalFileName(d.name)))) continue;
                String key = cloudSongKey(d.name);
                if ((key != null && !availableKeys.add(key))
                        || (key == null && localNames.contains(d.name))) continue;
                String fileName = originalFileName(d.name);
                String localName = uniqueLocalName(fileName, key, localNames);
                log("⬇ " + fileName);
                try {
                    long id = saveDownload(d, localName);
                    newNames.add(localName);
                    newIds.put(localName, id);
                    if (key != null) newKeys.put(localName, key);
                    localNames.add(localName);
                    downloaded++;
                } catch (Exception e) {
                    failed++;
                    log("   " + Language.text(app, "Fehler: ")
                            + Language.text(app, e.getMessage() == null ? e.toString() : e.getMessage()));
                }
            }
            SyncSettings.markNewSyncedSongs(app, newNames);
            if (!newNames.isEmpty()) local = Library.load(app);

            Map<String, Long> syncedSongTimes = SyncSettings.newSyncedSongs(app);
            keyById.clear();
            byKey.clear();
            byName.clear();
            byId.clear();
            indexSongs(local, keyById, byKey, byName);
            for (Song s : local) byId.put(s.id, s);
            // Falls MediaStore den neuen Song noch nicht liefert: Ersatzeintrag über die ID
            for (String n : newNames) {
                Long id = newIds.get(n);
                if (byName.containsKey(n) || id == null || id < 0) continue;
                Song s = new Song(id, n.replaceFirst("\\.[^.]+$", ""), "Unbekannter Künstler",
                        n, 0, 0, syncedSongTimes.getOrDefault(n, 0L));
                String key = newKeys.get(n);
                if (key == null) key = songKey(s);
                keyById.put(id, key);
                byKey.putIfAbsent(key, s);
                byId.put(id, s);
                if (s.fileName != null) {
                    byName.put(n, s);
                }
            }

            // ---------- 2) Playlists aus dem Cloud-Ordner einmischen ----------
            PlaylistStore store = new PlaylistStore(app);
            PlaylistSyncState syncState = loadPlaylistSyncState();
            playlistsDownChanged = mergePlaylists(remotePlaylistTexts, byKey, byName, keyById,
                    store, syncState);

            // ---------- 3) Upload: Songs, die im Cloud-Ordner fehlen ----------
            Set<Long> inPlaylists = new HashSet<>();
            for (PlaylistStore.Playlist p : store.all()) inPlaylists.addAll(p.songs);

            List<Song> toUpload = new ArrayList<>();
            Set<String> queued = new HashSet<>();
            for (Song s : local) {
                String key = keyById.get(s.id);
                if (s.fileName == null || key == null || remoteSongsByKey.containsKey(key)
                        || !queued.add(key)) continue;
                if (!st.uploadAll && !inPlaylists.contains(s.id)) continue;
                if (!AUDIO_EXT.contains(ext(s.fileName))) continue;
                toUpload.add(s);
            }
            int i = 0;
            for (Song s : toUpload) {
                i++;
                log("⬆ " + s.fileName + " (" + i + "/" + toUpload.size() + ")");
                try {
                    String key = keyById.get(s.id);
                    uploadSong(folderId, s, key);
                    remoteSongsByKey.put(key, null);
                    uploaded++;
                } catch (Exception e) {
                    failed++;
                    log("   " + Language.text(app, "Fehler: ")
                            + Language.text(app, e.getMessage() == null ? e.toString() : e.getMessage()));
                }
            }

            // ---------- 4) playlists.json aktualisieren ----------
            String json = buildPlaylistJson(store, keyById, byId, syncState);
            if (remotePl == null || !json.equals(remotePl)) {
                if (remotePlDoc != null) deleteRemoteDocument(remotePlDoc);
                writeText(folderId, PLAYLIST_FILE, json);
                playlistsUploaded = true;
                log("Playlists im Cloud-Ordner gespeichert.");
            }
            if (ownDeviceState == null || !json.equals(ownDeviceState)) {
                for (Doc d : remoteDeviceStates) {
                    if (deviceStateName.equals(d.name)) {
                        deleteRemoteDocument(d);
                    }
                }
                writeText(folderId, deviceStateName, json);
                playlistsUploaded = true;
            }
            savePlaylistSyncState(syncState);
        }

        String syncDeviceId() throws IOException {
            File file = new File(app.getNoBackupFilesDir(), "sync-device-id");
            if (file.exists()) {
                try (InputStream in = new FileInputStream(file)) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    copy(in, out);
                    String id = out.toString("UTF-8").trim();
                    UUID.fromString(id);
                    return id;
                } catch (IllegalArgumentException e) {
                    throw new IOException("Lokale Sync-Gerätekennung ist ungültig", e);
                }
            }
            String id = UUID.randomUUID().toString();
            try (OutputStream out = new FileOutputStream(file)) {
                out.write(id.getBytes(StandardCharsets.UTF_8));
            }
            return id;
        }

        void writeText(String folderId, String name, String text) throws IOException {
            Uri uri = create(folderId, "application/json", name);
            try (OutputStream os = cr.openOutputStream(uri, "w")) {
                if (os == null) throw new IOException(Language.text(app, "playlists.json nicht beschreibbar"));
                os.write(text.getBytes(StandardCharsets.UTF_8));
            }
        }

        void deleteRemoteDocument(Doc doc) throws IOException {
            if (!DocumentsContract.deleteDocument(cr, docUri(doc.id))) {
                throw new IOException("Cloud-Datei konnte nicht ersetzt werden: " + doc.name);
            }
        }

        void indexSongs(List<Song> songs, Map<Long, String> keyById, Map<String, Song> byKey,
                        Map<String, Song> byName) throws Exception {
            for (Song s : songs) {
                String key = songKey(s);
                keyById.put(s.id, key);
                byKey.putIfAbsent(key, s);
                if (s.fileName != null) byName.putIfAbsent(s.fileName, s);
            }
        }

        String songKey(Song song) throws Exception {
            android.content.SharedPreferences prefs =
                    app.getSharedPreferences("sync", Context.MODE_PRIVATE);
            String cacheKey = SONG_HASH_CACHE_PREFIX + song.id;
            String cacheValue = prefs.getString(cacheKey, null);
            String fingerprint = song.size + ":" + song.dateModified + ":";
            if (cacheValue != null && cacheValue.startsWith(fingerprint)) {
                return cacheValue.substring(fingerprint.length());
            }

            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = cr.openInputStream(song.uri())) {
                if (in == null) throw new IOException(Language.text(app, "Datei nicht lesbar"));
                byte[] buffer = new byte[64 * 1024];
                int n;
                while ((n = in.read(buffer)) > 0) digest.update(buffer, 0, n);
            }
            StringBuilder key = new StringBuilder(64);
            for (byte b : digest.digest()) key.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            String value = key.toString();
            prefs.edit().putString(cacheKey, fingerprint + value).apply();
            return value;
        }

        String cloudSongName(String key, String fileName) {
            return CLOUD_SONG_PREFIX + key + "--" + fileName;
        }

        String cloudSongKey(String name) {
            if (name == null || !name.startsWith(CLOUD_SONG_PREFIX)) return null;
            int keyStart = CLOUD_SONG_PREFIX.length();
            int separator = name.indexOf("--", keyStart);
            if (separator != keyStart + 64) return null;
            String key = name.substring(keyStart, separator);
            for (int i = 0; i < key.length(); i++) {
                char c = key.charAt(i);
                if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) return null;
            }
            return key;
        }

        String originalFileName(String cloudName) {
            String key = cloudSongKey(cloudName);
            if (key == null) return cloudName;
            return cloudName.substring(CLOUD_SONG_PREFIX.length() + 66);
        }

        String uniqueLocalName(String name, String key, Set<String> existing) {
            if (!existing.contains(name)) return name;
            String suffix = key == null ? "sync" : key.substring(0, 8);
            int dot = name.lastIndexOf('.');
            String stem = dot > 0 ? name.substring(0, dot) : name;
            String extension = dot > 0 ? name.substring(dot) : "";
            String candidate = stem + " (" + suffix + ")" + extension;
            int index = 2;
            while (existing.contains(candidate)) {
                candidate = stem + " (" + suffix + "-" + index++ + ")" + extension;
            }
            return candidate;
        }

        void uploadSong(String folderId, Song s, String key) throws Exception {
            Uri target = create(folderId, mimeFor(s.fileName), cloudSongName(key, s.fileName));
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
        long saveDownload(Doc d, String localName) throws Exception {
            String mime = mimeFor(localName);
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Audio.Media.DISPLAY_NAME, localName);
                v.put(MediaStore.Audio.Media.TITLE, localName.replaceFirst("\\.[^.]+$", ""));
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
                File out = new File(dir, localName);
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

        static class PlaylistSyncState {
            final Map<String, Set<String>> baseline = new HashMap<>();
            final Set<String> deletedPlaylists = new HashSet<>();
            final Map<String, Set<String>> deletedSongs = new HashMap<>();
        }

        PlaylistSyncState loadPlaylistSyncState() throws JSONException {
            String value = app.getSharedPreferences("sync", Context.MODE_PRIVATE)
                    .getString(PLAYLIST_SYNC_STATE, null);
            PlaylistSyncState state = new PlaylistSyncState();
            if (value == null) return state;
            JSONObject root = new JSONObject(value);
            JSONObject baseline = root.optJSONObject("baseline");
            if (baseline != null) {
                for (String id : keys(baseline)) {
                    state.baseline.put(id, readStringSet(baseline.optJSONArray(id)));
                }
            }
            addAll(state.deletedPlaylists, readStringSet(root.optJSONArray("deletedPlaylists")));
            JSONObject deletedSongs = root.optJSONObject("deletedSongs");
            if (deletedSongs != null) {
                for (String id : keys(deletedSongs)) {
                    state.deletedSongs.put(id, readStringSet(deletedSongs.optJSONArray(id)));
                }
            }
            return state;
        }

        void savePlaylistSyncState(PlaylistSyncState state) throws JSONException {
            JSONObject root = new JSONObject();
            JSONObject baseline = new JSONObject();
            for (String id : sorted(state.baseline.keySet())) {
                baseline.put(id, stringSetJson(state.baseline.get(id)));
            }
            JSONObject deletedSongs = new JSONObject();
            for (String id : sorted(state.deletedSongs.keySet())) {
                deletedSongs.put(id, stringSetJson(state.deletedSongs.get(id)));
            }
            root.put("baseline", baseline);
            root.put("deletedPlaylists", stringSetJson(state.deletedPlaylists));
            root.put("deletedSongs", deletedSongs);
            app.getSharedPreferences("sync", Context.MODE_PRIVATE).edit()
                    .putString(PLAYLIST_SYNC_STATE, root.toString()).apply();
        }

        JSONArray stringSetJson(Set<String> values) {
            JSONArray out = new JSONArray();
            for (String value : sorted(values)) out.put(value);
            return out;
        }

        List<String> sorted(Set<String> values) {
            List<String> out = new ArrayList<>(values);
            Collections.sort(out);
            return out;
        }

        Set<String> readStringSet(JSONArray values) {
            Set<String> out = new HashSet<>();
            for (int i = 0; values != null && i < values.length(); i++) {
                String value = values.optString(i, "");
                if (!value.isEmpty()) out.add(value);
            }
            return out;
        }

        void addAll(Set<String> target, Set<String> values) {
            target.addAll(values);
        }

        List<String> keys(JSONObject object) {
            List<String> out = new ArrayList<>();
            for (java.util.Iterator<String> it = object.keys(); it.hasNext(); ) out.add(it.next());
            return out;
        }

        Set<String> deletedSongs(PlaylistSyncState state, String playlistId) {
            Set<String> out = state.deletedSongs.get(playlistId);
            if (out == null) {
                out = new HashSet<>();
                state.deletedSongs.put(playlistId, out);
            }
            return out;
        }

        Set<String> playlistSongKeys(PlaylistStore.Playlist playlist, Map<Long, String> keyById) {
            Set<String> out = new HashSet<>();
            for (long songId : playlist.songs) {
                String key = keyById.get(songId);
                if (key != null) out.add(key);
            }
            return out;
        }

        void mergeRemoteTombstones(JSONObject root, PlaylistSyncState state) {
            if (root == null) return;
            addAll(state.deletedPlaylists, readStringSet(root.optJSONArray("deletedPlaylists")));
            JSONObject removedSongs = root.optJSONObject("deletedSongs");
            if (removedSongs == null) return;
            for (String id : keys(removedSongs)) {
                deletedSongs(state, id).addAll(readStringSet(removedSongs.optJSONArray(id)));
            }
        }

        /** Zusammenführen mit additiven Ergänzungen und dauerhaft gespeicherten Löschmarkierungen. */
        boolean mergePlaylists(List<String> remoteTexts, Map<String, Song> byKey, Map<String, Song> byName,
                               Map<Long, String> keyById, PlaylistStore store, PlaylistSyncState state)
                throws JSONException {
            boolean changed = false;
            List<PlaylistStore.Playlist> pls = store.all();
            Map<String, PlaylistStore.Playlist> byPlaylistId = new HashMap<>();
            Map<String, Set<String>> localReadds = new HashMap<>();
            for (PlaylistStore.Playlist p : pls) byPlaylistId.put(p.id, p);

            for (Map.Entry<String, Set<String>> previous : state.baseline.entrySet()) {
                PlaylistStore.Playlist current = byPlaylistId.get(previous.getKey());
                if (current == null) {
                    state.deletedPlaylists.add(previous.getKey());
                    continue;
                }
                Set<String> currentKeys = playlistSongKeys(current, keyById);
                Set<String> removed = deletedSongs(state, current.id);
                for (String key : previous.getValue()) {
                    if (!currentKeys.contains(key)) removed.add(key);
                }
                for (String key : currentKeys) {
                    if (!previous.getValue().contains(key)) {
                        removed.remove(key);
                        localReadds.computeIfAbsent(current.id, ignored -> new HashSet<>()).add(key);
                    }
                }
            }

            List<JSONObject> remoteRoots = new ArrayList<>();
            for (String remoteText : remoteTexts) {
                try {
                    remoteRoots.add(new JSONObject(remoteText));
                } catch (JSONException e) {
                    log("playlists.json im Cloud-Ordner ist ungültig und wird ignoriert.");
                }
            }
            for (JSONObject remoteRoot : remoteRoots) mergeRemoteTombstones(remoteRoot, state);
            for (Map.Entry<String, Set<String>> readds : localReadds.entrySet()) {
                if (!state.deletedPlaylists.contains(readds.getKey())) {
                    deletedSongs(state, readds.getKey()).removeAll(readds.getValue());
                }
            }

            if (findPlaylist(pls, ORPHAN_ID) != null) {
                pls.removeIf(p -> ORPHAN_ID.equals(p.id));
                byPlaylistId.remove(ORPHAN_ID);
                changed = true;
                log("Automatische Playlist „Drive Sync“ entfernt.");
            }

            for (String id : state.deletedPlaylists) {
                if (byPlaylistId.remove(id) != null) {
                    pls.removeIf(p -> p.id.equals(id));
                    changed = true;
                }
            }

            for (PlaylistStore.Playlist p : pls) {
                Set<String> removed = deletedSongs(state, p.id);
                if (p.songs.removeIf(songId -> removed.contains(keyById.get(songId)))) changed = true;
            }

            for (JSONObject remoteRoot : remoteRoots) {
                JSONArray playlists = remoteRoot.optJSONArray("playlists");
                for (int i = 0; playlists != null && i < playlists.length(); i++) {
                    JSONObject remotePlaylist = playlists.optJSONObject(i);
                    if (remotePlaylist == null) continue;
                    String id = remotePlaylist.optString("id", "");
                    String name = remotePlaylist.optString("name", "");
                    if (id.isEmpty() || name.isEmpty() || ORPHAN_ID.equals(id)
                            || state.deletedPlaylists.contains(id)) continue;
                    PlaylistStore.Playlist playlist = byPlaylistId.get(id);
                    if (playlist == null) {
                        playlist = new PlaylistStore.Playlist();
                        playlist.id = id;
                        playlist.name = name;
                        pls.add(playlist);
                        byPlaylistId.put(id, playlist);
                        changed = true;
                        log(Language.text(app, "Neue Playlist: ") + name);
                    }

                    Set<String> knownKeys = playlistSongKeys(playlist, keyById);
                    Set<String> removed = deletedSongs(state, id);
                    JSONArray remoteSongs = remotePlaylist.optJSONArray("songIds");
                    boolean hasStableIds = remoteSongs != null;
                    if (!hasStableIds) remoteSongs = remotePlaylist.optJSONArray("songs");
                    for (int j = 0; remoteSongs != null && j < remoteSongs.length(); j++) {
                        Object value = remoteSongs.opt(j);
                        String key = "";
                        Song song = null;
                        if (value instanceof JSONObject) {
                            JSONObject remoteSong = (JSONObject) value;
                            key = remoteSong.optString("id", "");
                            song = key.isEmpty() ? byName.get(remoteSong.optString("fileName", "")) : byKey.get(key);
                        } else if (value instanceof String) {
                            song = byName.get((String) value);
                        }
                        if (song == null) continue;
                        if (key.isEmpty()) key = keyById.get(song.id);
                        if (key == null || removed.contains(key) || !knownKeys.add(key)) continue;
                        playlist.songs.add(song.id);
                        changed = true;
                    }
                }
            }

            if (changed) store.replaceAll(pls);
            return changed;
        }

        PlaylistStore.Playlist findPlaylist(List<PlaylistStore.Playlist> list, String id) {
            for (PlaylistStore.Playlist p : list) if (p.id.equals(id)) return p;
            return null;
        }

        String buildPlaylistJson(PlaylistStore store, Map<Long, String> keyById,
                                 Map<Long, Song> byId,
                                 PlaylistSyncState state) throws JSONException {
            JSONArray playlists = new JSONArray();
            state.baseline.clear();
            for (PlaylistStore.Playlist p : store.all()) {
                JSONObject object = new JSONObject();
                object.put("id", p.id);
                object.put("name", p.name);
                JSONArray songs = new JSONArray();
                JSONArray songIds = new JSONArray();
                Set<String> baselineKeys = new HashSet<>();
                for (long songId : p.songs) {
                    String key = keyById.get(songId);
                    Song song = byId.get(songId);
                    if (key == null || song == null || song.fileName == null
                            || deletedSongs(state, p.id).contains(key)) continue;
                    JSONObject reference = new JSONObject();
                    reference.put("id", key);
                    reference.put("fileName", song.fileName);
                    songs.put(song.fileName);
                    songIds.put(reference);
                    baselineKeys.add(key);
                }
                object.put("songs", songs);
                object.put("songIds", songIds);
                playlists.put(object);
                state.baseline.put(p.id, baselineKeys);
            }
            JSONObject root = new JSONObject();
            root.put("version", 2);
            root.put("playlists", playlists);
            root.put("deletedPlaylists", stringSetJson(state.deletedPlaylists));
            JSONObject removedSongs = new JSONObject();
            for (String id : sorted(state.deletedSongs.keySet())) {
                removedSongs.put(id, stringSetJson(state.deletedSongs.get(id)));
            }
            root.put("deletedSongs", removedSongs);
            return root.toString(2);
        }
    }
}
