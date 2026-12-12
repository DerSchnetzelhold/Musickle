package com.example.sonora;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.content.IntentFilter;
import android.widget.Toast;
import android.os.Bundle;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupMenu;
import android.widget.TextView;
import androidx.appcompat.widget.SearchView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private final List<Song> songs = new ArrayList<>();
    private final List<Song> allSongs = new ArrayList<>();
    private final List<PlaylistStore.Playlist> playlists = new ArrayList<>();
    private PlayerBar bar;
    private SongAdapter songAdapter;
    private PlaylistAdapter plAdapter;
    private PlaylistStore store;
    private RecyclerView songList, plList;
    private TextView empty;
    private View fab;
    private int tab = 0;
    private ConnectivityManager.NetworkCallback netCb;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final BroadcastReceiver syncReceiver = new BroadcastReceiver() {
        @Override public void onReceive(android.content.Context context, Intent intent) {
            if (intent.getBooleanExtra("changed", false)) {
                loadSongs();
                reloadPlaylists();
            }
        }
    };

    private final ActivityResultLauncher<String[]> permLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), r -> loadSongs());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        store = new PlaylistStore(this);
        songList = findViewById(R.id.songList);
        plList = findViewById(R.id.playlistList);
        empty = findViewById(R.id.empty);
        fab = findViewById(R.id.fabNew);
        SearchView songSearch = findViewById(R.id.songSearch);
        songSearch.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override public boolean onQueryTextSubmit(String query) {
                applySongFilter(query);
                songSearch.clearFocus();
                return true;
            }
            @Override public boolean onQueryTextChange(String newText) {
                applySongFilter(newText);
                return true;
            }
        });
        findViewById(R.id.btnSync).setOnClickListener(v -> startActivity(new Intent(this, SyncActivity.class)));

        bar = new PlayerBar(this, id -> songAdapter.setCurrent(id));

        songAdapter = new SongAdapter(songs, false, new SongAdapter.Callbacks() {
            @Override public void onClick(int pos) { bar.play(songs, pos, "library"); startActivity(new Intent(MainActivity.this, NowPlayingActivity.class)); }
            @Override public void onMore(View a, int pos) {
                PopupMenu m = new PopupMenu(MainActivity.this, a);
                m.getMenu().add("Zu Playlist hinzufügen");
                m.setOnMenuItemClickListener(i -> { Ui.addToPlaylist(MainActivity.this, songs.get(pos).id); return true; });
                m.show();
            }
            @Override public void onStartDrag(RecyclerView.ViewHolder h) { }
        });
        songList.setLayoutManager(new LinearLayoutManager(this));
        songList.setAdapter(songAdapter);

        plAdapter = new PlaylistAdapter();
        plList.setLayoutManager(new LinearLayoutManager(this));
        plList.setAdapter(plAdapter);

        ((TabLayout) findViewById(R.id.tabs)).addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override public void onTabSelected(TabLayout.Tab t) { tab = t.getPosition(); updateVisibility(); }
            @Override public void onTabUnselected(TabLayout.Tab t) { }
            @Override public void onTabReselected(TabLayout.Tab t) { }
        });
        fab.setOnClickListener(v -> Ui.promptName(this, "Neue Playlist", "", n -> { store.create(n); reloadPlaylists(); }));

        List<String> perms = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33) {
            perms.add(Manifest.permission.READ_MEDIA_AUDIO);
            perms.add(Manifest.permission.POST_NOTIFICATIONS);
        } else {
            perms.add(Manifest.permission.READ_EXTERNAL_STORAGE);
            if (Build.VERSION.SDK_INT <= 28) perms.add(Manifest.permission.WRITE_EXTERNAL_STORAGE); // für Downloads (Android 9 und älter)
        }
        permLauncher.launch(perms.toArray(new String[0]));
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadSongs();
        reloadPlaylists();
        songAdapter.setCurrent(bar.currentId());
    }

    @Override
    protected void onStart() {
        super.onStart();
        ContextCompat.registerReceiver(this, syncReceiver,
                new IntentFilter(SyncManager.ACTION_SYNC_FINISHED), ContextCompat.RECEIVER_NOT_EXPORTED);
        // Sobald eine Internetverbindung besteht (oder bereits besteht), ggf. automatisch synchronisieren
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        netCb = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network n) {
                handler.postDelayed(() -> maybeAutoSync(), 3000);
            }
        };
        try { cm.registerDefaultNetworkCallback(netCb); } catch (Exception e) { netCb = null; }
    }

    @Override
    protected void onStop() {
        try { unregisterReceiver(syncReceiver); } catch (IllegalArgumentException ignored) { }
        if (netCb != null) {
            try { ((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).unregisterNetworkCallback(netCb); }
            catch (Exception ignored) { }
            netCb = null;
        }
        super.onStop();
    }

    private void maybeAutoSync() {
        if (isDestroyed() || isFinishing()) return;
        SyncSettings st = SyncSettings.load(this);
        long now = System.currentTimeMillis();
        if (!st.auto || !st.configured() || now - st.lastAuto < 5 * 60 * 1000L) return; // höchstens alle 5 Minuten
        if (SyncManager.isRunning() || !SyncManager.online(this)) return;
        st.lastAuto = now;
        st.save(this);
        SyncManager.start(this, new SyncManager.Callback() {
            @Override public void onLog(String line) { }
            @Override public void onDone(boolean ok, boolean changed, String summary) {
                if (isDestroyed()) return;
                if (changed) { loadSongs(); reloadPlaylists(); }
                if (ok && (changed || !summary.contains("↑ 0 hochgeladen"))) {
                    Toast.makeText(MainActivity.this, summary, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        bar.release();
        super.onDestroy();
    }

    private void loadSongs() {
        allSongs.clear();
        allSongs.addAll(Library.load(this));
        allSongs.sort((a, b) -> {
            int recent = Long.compare(b.syncedAt, a.syncedAt);
            return recent != 0 ? recent : String.CASE_INSENSITIVE_ORDER.compare(
                    String.valueOf(a.title), String.valueOf(b.title));
        });
        applySongFilter(((SearchView) findViewById(R.id.songSearch)).getQuery().toString());
    }

    private void applySongFilter(String query) {
        String filter = query == null ? "" : query.trim().toLowerCase(java.util.Locale.ROOT);
        songs.clear();
        for (Song song : allSongs) {
            if (filter.isEmpty()
                    || String.valueOf(song.title).toLowerCase(java.util.Locale.ROOT).contains(filter)
                    || String.valueOf(song.artist).toLowerCase(java.util.Locale.ROOT).contains(filter)
                    || String.valueOf(song.fileName).toLowerCase(java.util.Locale.ROOT).contains(filter)) {
                songs.add(song);
            }
        }
        songAdapter.notifyDataSetChanged();
        updateVisibility();
    }

    private void reloadPlaylists() {
        playlists.clear();
        playlists.addAll(store.all());
        plAdapter.notifyDataSetChanged();
        updateVisibility();
    }

    private void updateVisibility() {
        songList.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        plList.setVisibility(tab == 1 ? View.VISIBLE : View.GONE);
        findViewById(R.id.songSearch).setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        fab.setVisibility(tab == 1 ? View.VISIBLE : View.GONE);
        boolean noItems = tab == 0 ? songs.isEmpty() : playlists.isEmpty();
        empty.setVisibility(noItems ? View.VISIBLE : View.GONE);
        if (tab == 0) {
            empty.setText(allSongs.isEmpty()
                    ? "Keine Songs gefunden.\nLege MP3-Dateien auf das Handy und erlaube den Zugriff auf Audiodateien."
                    : "Keine passenden Songs gefunden.");
        } else {
            empty.setText("Noch keine Playlists.\nTippe unten auf „Neue Playlist“.");
        }
    }

    private class PlaylistAdapter extends RecyclerView.Adapter<SongAdapter.VH> {
        @NonNull @Override
        public SongAdapter.VH onCreateViewHolder(@NonNull ViewGroup p, int t) {
            return new SongAdapter.VH(android.view.LayoutInflater.from(p.getContext()).inflate(R.layout.item_song, p, false));
        }

        @Override
        public void onBindViewHolder(@NonNull SongAdapter.VH h, int i) {
            PlaylistStore.Playlist p = playlists.get(i);
            h.title.setText(p.name);
            h.artist.setText(p.songs.size() + " Titel");
            h.newBadge.setVisibility(View.GONE);
            h.itemView.setOnClickListener(v -> startActivity(
                    new Intent(MainActivity.this, PlaylistActivity.class).putExtra("id", p.id)));
            h.more.setOnClickListener(v -> {
                PopupMenu m = new PopupMenu(MainActivity.this, v);
                m.getMenu().add(0, 1, 0, "Umbenennen");
                m.getMenu().add(0, 2, 1, "Löschen");
                m.setOnMenuItemClickListener(item -> {
                    if (item.getItemId() == 1) {
                        Ui.promptName(MainActivity.this, "Umbenennen", p.name, n -> { p.name = n; store.update(p); reloadPlaylists(); });
                    } else {
                        new MaterialAlertDialogBuilder(MainActivity.this).setTitle("„" + p.name + "“ löschen?")
                                .setPositiveButton("Löschen", (d, w) -> { store.delete(p.id); reloadPlaylists(); })
                                .setNegativeButton("Abbrechen", null).show();
                    }
                    return true;
                });
                m.show();
            });
        }

        @Override public int getItemCount() { return playlists.size(); }
    }
}
