package com.example.sonora;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.widget.Toast;
import android.os.Bundle;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.LinearLayout;
import androidx.appcompat.widget.SearchView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private final List<Song> songs = new ArrayList<>();
    private final List<Song> allSongs = new ArrayList<>();
    private final List<PlaylistStore.Playlist> playlists = new ArrayList<>();
    private PlayerBar bar;
    private ListeningStats listeningStats;
    private SongAdapter songAdapter;
    private PlaylistAdapter plAdapter;
    private SongAdapter homeAdapter;
    private PlaylistStore store;
    private RecyclerView songList, plList, homeRecentList;
    private TextView empty, homeRecentEmpty;
    private TextView homeSongCount, homePlaylistCount;
    private TextView statListeningTime, statSongsPlayed, statArtistsHeard, statNoData;
    private TextView statWeek, statMonth, statYear;
    private LinearLayout statTopArtists;
    private ListeningChartView listeningChart, homeListeningChart;
    private TextView homeListeningTime;
    private View fab;
    private View homeScreen, libraryScreen, statsScreen;
    private BottomNavigationView bottomNavigation;
    private final List<Song> recentSongs = new ArrayList<>();
    private int tab = 0;
    private int statsPeriod = ListeningStats.YEAR;
    private boolean librarySearchOpen;
    private String languageAtCreation;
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
        languageAtCreation = Language.current(this);
        setContentView(R.layout.activity_main);
        Language.localize(findViewById(android.R.id.content), this);
        store = new PlaylistStore(this);
        songList = findViewById(R.id.songList);
        plList = findViewById(R.id.playlistList);
        empty = findViewById(R.id.empty);
        fab = findViewById(R.id.fabNew);
        homeScreen = findViewById(R.id.homeScreen);
        libraryScreen = findViewById(R.id.libraryScreen);
        homeRecentList = findViewById(R.id.homeRecentList);
        homeRecentEmpty = findViewById(R.id.homeRecentEmpty);
        homeSongCount = findViewById(R.id.homeSongCount);
        homePlaylistCount = findViewById(R.id.homePlaylistCount);
        bottomNavigation = findViewById(R.id.bottomNavigation);
        bottomNavigation.setItemActiveIndicatorEnabled(false);
        statsScreen = findViewById(R.id.statsScreen);
        listeningStats = new ListeningStats(this);
        statListeningTime = findViewById(R.id.statListeningTime);
        statSongsPlayed = findViewById(R.id.statSongsPlayed);
        statArtistsHeard = findViewById(R.id.statArtistsHeard);
        statTopArtists = findViewById(R.id.statTopArtists);
        statNoData = findViewById(R.id.statNoData);
        listeningChart = findViewById(R.id.listeningChart);
        statWeek = findViewById(R.id.statWeek);
        statMonth = findViewById(R.id.statMonth);
        statYear = findViewById(R.id.statYear);
        homeListeningChart = findViewById(R.id.homeListeningChart);
        homeListeningTime = findViewById(R.id.homeListeningTime);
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
        findViewById(R.id.btnLibrarySearch).setOnClickListener(v -> {
            librarySearchOpen = true;
            songSearch.setVisibility(View.VISIBLE);
            findViewById(R.id.btnLibrarySearch).setVisibility(View.GONE);
            songSearch.setIconified(false);
            songSearch.requestFocus();
        });
        songSearch.setOnCloseListener(() -> {
            librarySearchOpen = false;
            songSearch.setVisibility(View.GONE);
            findViewById(R.id.btnLibrarySearch).setVisibility(View.VISIBLE);
            return true;
        });
        View.OnClickListener openSync = v -> startActivity(new Intent(this, SyncActivity.class));
        findViewById(R.id.btnSync).setOnClickListener(openSync);
        findViewById(R.id.btnLibrarySync).setOnClickListener(openSync);
        findViewById(R.id.btnSettings).setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));

        bar = new PlayerBar(this, id -> {
            if (songAdapter != null) songAdapter.setCurrent(id);
            if (homeAdapter != null) homeAdapter.setCurrent(id);
            updateCurrentSong(id);
        });
        bar.setCompact(true);
        bar.setVisible(false);
        bar.bindHomePlayer(findViewById(R.id.homeHeroTitle), findViewById(R.id.homeHeroArtist),
                findViewById(R.id.btnHeroLibrary), findViewById(R.id.homeHeroTrackInfo),
                findViewById(R.id.homeHeroProgress),
                () -> showLibrary(0));

        songAdapter = new SongAdapter(songs, false, new SongAdapter.Callbacks() {
            @Override public void onClick(int pos) { bar.play(songs, pos, "library"); }
            @Override public void onMore(View a, int pos) {
                PopupMenu m = new PopupMenu(MainActivity.this, a);
                m.getMenu().add(Language.text(MainActivity.this, "Zu Playlist hinzufügen"));
                m.setOnMenuItemClickListener(i -> { Ui.addToPlaylist(MainActivity.this, songs.get(pos)); return true; });
                m.show();
            }
            @Override public void onStartDrag(RecyclerView.ViewHolder h) { }
        });
        homeAdapter = new SongAdapter(recentSongs, false, new SongAdapter.Callbacks() {
            @Override public void onClick(int pos) {
                bar.play(recentSongs, pos, "library");
            }
            @Override public void onMore(View anchor, int pos) {
                PopupMenu m = new PopupMenu(MainActivity.this, anchor);
                m.getMenu().add(Language.text(MainActivity.this, "Zu Playlist hinzufügen"));
                m.setOnMenuItemClickListener(i -> { Ui.addToPlaylist(MainActivity.this, recentSongs.get(pos)); return true; });
                m.show();
            }
            @Override public void onStartDrag(RecyclerView.ViewHolder h) { }
        });
        homeRecentList.setLayoutManager(new LinearLayoutManager(this));
        homeRecentList.setAdapter(homeAdapter);
        songList.setLayoutManager(new LinearLayoutManager(this));
        songList.setAdapter(songAdapter);

        plAdapter = new PlaylistAdapter();
        plList.setLayoutManager(new LinearLayoutManager(this));
        plList.setAdapter(plAdapter);

        ((TabLayout) findViewById(R.id.tabs)).addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override public void onTabSelected(TabLayout.Tab t) {
                tab = t.getPosition();
                if (tab != 0) librarySearchOpen = false;
                updateVisibility();
            }
            @Override public void onTabUnselected(TabLayout.Tab t) { }
            @Override public void onTabReselected(TabLayout.Tab t) { }
        });
        bottomNavigation.setOnItemSelectedListener(item -> {
            boolean showHome = item.getItemId() == R.id.navHome;
            boolean showLibrary = item.getItemId() == R.id.navLibrary;
            homeScreen.setVisibility(showHome ? View.VISIBLE : View.GONE);
            libraryScreen.setVisibility(showLibrary ? View.VISIBLE : View.GONE);
            statsScreen.setVisibility(item.getItemId() == R.id.navStats ? View.VISIBLE : View.GONE);
            bar.setCompact(!showLibrary);
            bar.setVisible(!showHome);
            if (item.getItemId() == R.id.navStats) refreshStatistics();
            return true;
        });
        View.OnClickListener selectWeek = v -> setStatsPeriod(ListeningStats.WEEK);
        View.OnClickListener selectMonth = v -> setStatsPeriod(ListeningStats.MONTH);
        View.OnClickListener selectYear = v -> setStatsPeriod(ListeningStats.YEAR);
        statWeek.setOnClickListener(selectWeek);
        statMonth.setOnClickListener(selectMonth);
        statYear.setOnClickListener(selectYear);
        setStatsPeriod(statsPeriod);
        handler.postDelayed(statsUiTicker, 10000);
        findViewById(R.id.homeStatisticsCard).setOnClickListener(v ->
                bottomNavigation.setSelectedItemId(R.id.navStats));
        findViewById(R.id.btnSeeLibrary).setOnClickListener(v -> showLibrary(0));
        findViewById(R.id.btnSeeRecent).setOnClickListener(v -> showLibrary(0));
        findViewById(R.id.btnHomeSongs).setOnClickListener(v -> showLibrary(0));
        findViewById(R.id.btnHomePlaylists).setOnClickListener(v -> showLibrary(1));
        fab.setOnClickListener(v -> Ui.promptName(this, Language.text(this, "Neue Playlist"), "", n -> { store.create(n); reloadPlaylists(); }));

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
        if (!Language.current(this).equals(languageAtCreation)) {
            recreate();
            return;
        }
        loadSongs();
        reloadPlaylists();
        updateCurrentSong(bar.currentId());
        songAdapter.setCurrent(bar.currentId());
        homeAdapter.setCurrent(bar.currentId());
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
                if (ok && (changed || !summary.contains("↑ 0 "
                        + Language.text(MainActivity.this, "hochgeladen")))) {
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
        homeSongCount.setText(allSongs.size() + " "
                + Language.text(this, allSongs.size() == 1 ? "song lower" : "songs lower"));
        refreshHomeRecent();
    }

    private void showLibrary(int libraryTab) {
        bottomNavigation.setSelectedItemId(R.id.navLibrary);
        TabLayout tabs = findViewById(R.id.tabs);
        if (tabs.getSelectedTabPosition() != libraryTab) tabs.selectTab(tabs.getTabAt(libraryTab));
    }

    private void rememberRecent(String id) {
        if (id == null || id.isEmpty()) return;
        String saved = getSharedPreferences("home", MODE_PRIVATE).getString("recent_song_ids", "");
        List<String> ids = new ArrayList<>();
        if (!saved.isEmpty()) Collections.addAll(ids, saved.split(","));
        ids.remove(id);
        ids.add(0, id);
        if (ids.size() > 20) ids = new ArrayList<>(ids.subList(0, 20));
        getSharedPreferences("home", MODE_PRIVATE).edit()
                .putString("recent_song_ids", android.text.TextUtils.join(",", ids)).apply();
        refreshHomeRecent();
    }

    private void refreshHomeRecent() {
        if (homeAdapter == null) return;
        recentSongs.clear();
        String saved = getSharedPreferences("home", MODE_PRIVATE).getString("recent_song_ids", "");
        if (!saved.isEmpty()) {
            for (String id : saved.split(",")) {
                for (Song song : allSongs) {
                    if (String.valueOf(song.id).equals(id)) {
                        recentSongs.add(song);
                        break;
                    }
                }
                if (recentSongs.size() == 1) break;
            }
        }
        homeAdapter.notifyDataSetChanged();
        homeRecentEmpty.setVisibility(recentSongs.isEmpty() ? View.VISIBLE : View.GONE);
        homeRecentList.setVisibility(recentSongs.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void updateCurrentSong(String id) {
        if (id != null && !id.isEmpty()) rememberRecent(id);
    }

    private final Runnable statsUiTicker = new Runnable() {
        @Override public void run() {
            if (statsScreen.getVisibility() == View.VISIBLE || homeScreen.getVisibility() == View.VISIBLE) {
                refreshStatistics();
            }
            handler.postDelayed(this, 10000);
        }
    };

    private void setStatsPeriod(int period) {
        statsPeriod = period;
        statWeek.setSelected(period == ListeningStats.WEEK);
        statMonth.setSelected(period == ListeningStats.MONTH);
        statYear.setSelected(period == ListeningStats.YEAR);
        refreshStatistics();
    }

    private void refreshStatistics() {
        ListeningStats.Summary summary = listeningStats.summary(statsPeriod, allSongs);
        statListeningTime.setText(formatListeningTime(summary.listeningMillis));
        statSongsPlayed.setText(String.valueOf(summary.plays));
        statArtistsHeard.setText(String.valueOf(summary.artists.size()));
        listeningChart.setValues(summary.chart);
        homeListeningChart.setValues(summary.chart);
        homeListeningTime.setText(formatListeningTime(summary.listeningMillis) + " "
                + Language.text(this, "gehört"));
        statNoData.setVisibility(summary.listeningMillis == 0 && summary.plays == 0 ? View.VISIBLE : View.GONE);
        statTopArtists.setVisibility(summary.artists.isEmpty() ? View.GONE : View.VISIBLE);
        statTopArtists.removeAllViews();
        long maxMillis = summary.artists.isEmpty() ? 0 : summary.artists.get(0).millis;
        int count = Math.min(5, summary.artists.size());
        for (int i = 0; i < count; i++) {
            ListeningStats.ArtistTotal artist = summary.artists.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, dp(7), 0, dp(7));

            LinearLayout labels = new LinearLayout(this);
            labels.setGravity(Gravity.CENTER_VERTICAL);
            TextView rank = new TextView(this);
            rank.setText(String.valueOf(i + 1));
            rank.setTextColor(getColor(R.color.text2));
            rank.setTextSize(13);
            labels.addView(rank, new LinearLayout.LayoutParams(dp(24), ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView name = new TextView(this);
            name.setText(Language.text(this, artist.name));
            name.setTextColor(getColor(R.color.text));
            name.setTextSize(14);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            labels.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView duration = new TextView(this);
            duration.setText(formatArtistTime(artist.millis));
            duration.setTextColor(getColor(R.color.text2));
            duration.setTextSize(12);
            labels.addView(duration);
            row.addView(labels);

            ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            progress.setMax(1000);
            progress.setProgress((int) Math.round(artist.millis * 1000d / maxMillis));
            progress.setProgressTintList(ColorStateList.valueOf(getColor(R.color.accent)));
            progress.setProgressBackgroundTintList(ColorStateList.valueOf(getColor(R.color.outline)));
            LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(4));
            progressParams.setMargins(dp(24), dp(5), 0, 0);
            row.addView(progress, progressParams);
            statTopArtists.addView(row);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private String formatListeningTime(long millis) {
        long minutes = millis / 60000;
        if (minutes < 1) return "0 min";
        if (minutes < 60) return minutes + " min";
        double hours = minutes / 60d;
        return new java.text.DecimalFormat("0.#").format(hours) + " h";
    }

    private String formatArtistTime(long millis) {
        long minutes = millis / 60000;
        if (minutes < 60) return minutes + " min";
        return (minutes / 60) + " h";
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
        homePlaylistCount.setText(playlists.size() + " "
                + Language.text(this, playlists.size() == 1 ? "playlist lower" : "playlists lower"));
        plAdapter.notifyDataSetChanged();
        updateVisibility();
    }

    private void updateVisibility() {
        songList.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        plList.setVisibility(tab == 1 ? View.VISIBLE : View.GONE);
        findViewById(R.id.songSearch).setVisibility(tab == 0 && librarySearchOpen ? View.VISIBLE : View.GONE);
        findViewById(R.id.btnLibrarySearch).setVisibility(tab == 0 && !librarySearchOpen ? View.VISIBLE : View.GONE);
        fab.setVisibility(tab == 1 ? View.VISIBLE : View.GONE);
        boolean noItems = tab == 0 ? songs.isEmpty() : playlists.isEmpty();
        empty.setVisibility(noItems ? View.VISIBLE : View.GONE);
        if (tab == 0) {
            empty.setText(Language.text(this, allSongs.isEmpty()
                    ? "Keine Songs gefunden.\nLege MP3-Dateien auf das Handy und erlaube den Zugriff auf Audiodateien."
                    : "Keine passenden Songs gefunden."));
        } else {
            empty.setText(Language.text(this, "Noch keine Playlists.\nTippe unten auf „Neue Playlist“."));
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
            h.artist.setText(p.songs.size() + " " + Language.text(MainActivity.this, "Titel"));
            h.newBadge.setVisibility(View.GONE);
            h.cover.setPadding(10, 10, 10, 10);
            h.cover.setImageTintList(ColorStateList.valueOf(getColor(R.color.text)));
            h.cover.setImageResource(R.drawable.ic_playlist);
            h.itemView.setOnClickListener(v -> startActivity(
                    new Intent(MainActivity.this, PlaylistActivity.class).putExtra("id", p.id)));
            h.more.setOnClickListener(v -> {
                PopupMenu m = new PopupMenu(MainActivity.this, v);
                m.getMenu().add(0, 1, 0, Language.text(MainActivity.this, "Umbenennen"));
                m.getMenu().add(0, 2, 1, Language.text(MainActivity.this, "Löschen"));
                m.setOnMenuItemClickListener(item -> {
                    if (item.getItemId() == 1) {
                        Ui.promptName(MainActivity.this, Language.text(MainActivity.this, "Umbenennen"), p.name, n -> { p.name = n; store.update(p); reloadPlaylists(); });
                    } else {
                        String deleteTitle = "de".equals(Language.current(MainActivity.this))
                                ? "„" + p.name + "“ löschen?"
                                : "Delete “" + p.name + "”?";
                        new MaterialAlertDialogBuilder(MainActivity.this).setTitle(deleteTitle)
                                .setPositiveButton(Language.text(MainActivity.this, "Löschen"), (d, w) -> { store.delete(p.id); reloadPlaylists(); })
                                .setNegativeButton(Language.text(MainActivity.this, "Abbrechen"), null).show();
                    }
                    return true;
                });
                m.show();
            });
        }

        @Override public int getItemCount() { return playlists.size(); }
    }
}
