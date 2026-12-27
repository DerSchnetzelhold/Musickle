package com.example.musickle;

import android.app.Dialog;
import android.Manifest;
import android.content.BroadcastReceiver;
import android.graphics.Typeface;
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
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.ScrollView;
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
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private static final class WrappedPage {
        final String eyebrow, highlight, detail;

        WrappedPage(String eyebrow, String highlight, String detail) {
            this.eyebrow = eyebrow;
            this.highlight = highlight;
            this.detail = detail;
        }
    }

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
    private LinearLayout statTopArtists, statTopSongs;
    private ListeningChartView listeningChart, homeListeningChart;
    private TextView homeListeningTime;
    private View fab;
    private View homeScreen, libraryScreen, statsScreen;
    private BottomNavigationView bottomNavigation;
    private final List<Song> recentSongs = new ArrayList<>();
    private int tab = 0;
    private int currentNavigationItem = R.id.navHome;
    private int statsPeriod = ListeningStats.YEAR;
    private boolean librarySearchOpen;
    private String languageAtCreation;
    private ConnectivityManager.NetworkCallback netCb;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable pendingStatsRefresh;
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
        localizeNavigationMenu();
        bottomNavigation.setItemActiveIndicatorEnabled(false);
        Ui.animateScreenEnter(findViewById(android.R.id.content));
        statsScreen = findViewById(R.id.statsScreen);
        listeningStats = new ListeningStats(this);
        statListeningTime = findViewById(R.id.statListeningTime);
        statSongsPlayed = findViewById(R.id.statSongsPlayed);
        statArtistsHeard = findViewById(R.id.statArtistsHeard);
        statTopArtists = findViewById(R.id.statTopArtists);
        statTopSongs = findViewById(R.id.statTopSongs);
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
            Ui.animateContentChange(songSearch);
            findViewById(R.id.btnLibrarySearch).setVisibility(View.GONE);
            songSearch.setIconified(false);
            songSearch.requestFocus();
        });
        songSearch.setOnCloseListener(() -> {
            librarySearchOpen = false;
            songSearch.setVisibility(View.GONE);
            View searchButton = findViewById(R.id.btnLibrarySearch);
            searchButton.setVisibility(View.VISIBLE);
            Ui.animateContentChange(searchButton);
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
                int previousTab = tab;
                tab = t.getPosition();
                if (tab != 0) librarySearchOpen = false;
                updateVisibility();
                if (previousTab != tab) animateLibraryTabChange(previousTab, tab);
            }
            @Override public void onTabUnselected(TabLayout.Tab t) { }
            @Override public void onTabReselected(TabLayout.Tab t) { }
        });
        bottomNavigation.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            showNavigationPage(itemId);
            boolean showHome = itemId == R.id.navHome;
            boolean showLibrary = itemId == R.id.navLibrary;
            bar.setCompact(!showLibrary);
            bar.setVisible(!showHome);
            if (itemId == R.id.navStats) refreshStatistics();
            return true;
        });
        View.OnClickListener selectWeek = v -> setStatsPeriod(ListeningStats.WEEK);
        View.OnClickListener selectMonth = v -> setStatsPeriod(ListeningStats.MONTH);
        View.OnClickListener selectYear = v -> setStatsPeriod(ListeningStats.YEAR);
        statWeek.setOnClickListener(selectWeek);
        statMonth.setOnClickListener(selectMonth);
        statYear.setOnClickListener(selectYear);
        updateWrappedVisibility();
        findViewById(R.id.statsWrappedCard).setOnClickListener(v -> showWrapped());
        setStatsPeriod(statsPeriod);
        handler.postDelayed(statsUiTicker, 10000);
        findViewById(R.id.homeStatisticsCard).setOnClickListener(v ->
                bottomNavigation.setSelectedItemId(R.id.navStats));
        findViewById(R.id.btnSeeLibrary).setOnClickListener(v -> showLibrary(0));
        findViewById(R.id.btnSeeRecent).setOnClickListener(v -> showLibrary(0));
        findViewById(R.id.btnHomeSongs).setOnClickListener(v -> showLibrary(0));
        findViewById(R.id.btnHomePlaylists).setOnClickListener(v -> showLibrary(1));
        Ui.addPressFeedback(findViewById(R.id.homeStatisticsCard));
        Ui.addPressFeedback(findViewById(R.id.btnHomeSongs));
        Ui.addPressFeedback(findViewById(R.id.btnHomePlaylists));
        Ui.addPressFeedback(findViewById(R.id.btnHeroLibrary));
        Ui.addPressFeedback(findViewById(R.id.btnLibrarySearch));
        Ui.addPressFeedback(findViewById(R.id.btnLibrarySync));
        Ui.addPressFeedback(findViewById(R.id.btnSync));
        Ui.addPressFeedback(findViewById(R.id.btnSettings));
        Ui.addPressFeedback(statWeek);
        Ui.addPressFeedback(statMonth);
        Ui.addPressFeedback(statYear);
        Ui.addPressFeedback(fab);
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

    private void localizeNavigationMenu() {
        for (int i = 0; i < bottomNavigation.getMenu().size(); i++) {
            android.view.MenuItem item = bottomNavigation.getMenu().getItem(i);
            item.setTitle(Language.text(this, item.getTitle().toString()));
        }
    }

    private void showNavigationPage(int itemId) {
        View outgoing = navigationPage(currentNavigationItem);
        View incoming = navigationPage(itemId);
        if (outgoing == null || incoming == null || itemId == currentNavigationItem) return;

        for (View page : new View[]{homeScreen, libraryScreen, statsScreen}) {
            page.animate().cancel();
            if (page != outgoing) {
                page.setVisibility(View.GONE);
                page.setTranslationX(0);
                page.setAlpha(1f);
            }
        }

        boolean movingForward = navigationOrder(itemId) > navigationOrder(currentNavigationItem);
        float distance = dp(28) * (movingForward ? 1 : -1);
        outgoing.setVisibility(View.VISIBLE);
        outgoing.setTranslationX(0);
        outgoing.setAlpha(1f);
        incoming.setVisibility(View.VISIBLE);
        incoming.setTranslationX(distance);
        incoming.setAlpha(0f);
        currentNavigationItem = itemId;

        DecelerateInterpolator interpolator = new DecelerateInterpolator(1.5f);
        incoming.animate().translationX(0).alpha(1f).setDuration(240)
                .setInterpolator(interpolator).start();
        outgoing.animate().translationX(-distance).alpha(0f).setDuration(190)
                .setInterpolator(interpolator)
                .withEndAction(() -> {
                    if (currentNavigationItem != itemId) return;
                    outgoing.setVisibility(View.GONE);
                    outgoing.setTranslationX(0);
                    outgoing.setAlpha(1f);
                }).start();

        View selectedItem = bottomNavigation.findViewById(itemId);
        if (selectedItem != null) Ui.animateSelection(selectedItem);
        bottomNavigation.animate().cancel();
        bottomNavigation.setTranslationY(0);
        bottomNavigation.animate().translationY(-dp(3)).setDuration(110)
                .withEndAction(() -> bottomNavigation.animate().translationY(0)
                        .setDuration(170).setInterpolator(interpolator).start())
                .start();
    }

    private View navigationPage(int itemId) {
        if (itemId == R.id.navHome) return homeScreen;
        if (itemId == R.id.navLibrary) return libraryScreen;
        if (itemId == R.id.navStats) return statsScreen;
        return null;
    }

    private int navigationOrder(int itemId) {
        if (itemId == R.id.navHome) return 0;
        if (itemId == R.id.navLibrary) return 1;
        return 2;
    }

    private void animateLibraryTabChange(int previousTab, int nextTab) {
        View outgoing = previousTab == 0 ? songList : plList;
        View incoming = nextTab == 0 ? songList : plList;
        boolean oldEmpty = previousTab == 0 ? songs.isEmpty() : playlists.isEmpty();
        boolean newEmpty = nextTab == 0 ? songs.isEmpty() : playlists.isEmpty();
        float distance = dp(20) * (nextTab > previousTab ? 1 : -1);
        android.view.animation.DecelerateInterpolator interpolator =
                new android.view.animation.DecelerateInterpolator(1.5f);

        songList.animate().cancel();
        plList.animate().cancel();
        empty.animate().cancel();
        for (View page : new View[]{songList, plList}) {
            page.setTranslationX(0);
            page.setAlpha(1f);
            if (page != outgoing && page != incoming) page.setVisibility(View.GONE);
        }
        empty.setTranslationX(0);
        empty.setAlpha(1f);
        if (oldEmpty) outgoing.setVisibility(View.GONE);
        else outgoing.setVisibility(View.VISIBLE);
        incoming.setVisibility(View.VISIBLE);
        incoming.setTranslationX(distance);
        incoming.setAlpha(0f);
        incoming.animate().translationX(0).alpha(1f).setDuration(210)
                .setInterpolator(interpolator).start();

        if (oldEmpty && newEmpty) {
            animateEmptyState(distance, interpolator);
        } else {
            if (oldEmpty) {
                empty.animate().cancel();
                empty.setVisibility(View.VISIBLE);
                empty.setTranslationX(0);
                empty.setAlpha(1f);
                empty.animate().translationX(-distance).alpha(0f).setDuration(170)
                        .setInterpolator(interpolator)
                        .withEndAction(() -> {
                            if (tab != previousTab) {
                                empty.setVisibility(View.GONE);
                                empty.setTranslationX(0);
                                empty.setAlpha(1f);
                            }
                        }).start();
            } else {
                outgoing.setVisibility(View.VISIBLE);
                outgoing.setTranslationX(0);
                outgoing.setAlpha(1f);
                outgoing.animate().translationX(-distance).alpha(0f).setDuration(170)
                        .setInterpolator(interpolator)
                        .withEndAction(() -> {
                            if (tab == nextTab) {
                                outgoing.setVisibility(View.GONE);
                                outgoing.setTranslationX(0);
                                outgoing.setAlpha(1f);
                            }
                        }).start();
            }
            if (newEmpty) animateEmptyState(distance, interpolator);
        }
    }

    private void animateEmptyState(float distance, android.view.animation.Interpolator interpolator) {
        empty.animate().cancel();
        empty.setVisibility(View.VISIBLE);
        empty.setTranslationX(distance);
        empty.setAlpha(0f);
        empty.animate().translationX(0).alpha(1f).setDuration(210)
                .setInterpolator(interpolator).start();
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
            updateWrappedVisibility();
            if (statsScreen.getVisibility() == View.VISIBLE || homeScreen.getVisibility() == View.VISIBLE) {
                refreshStatistics();
            }
            handler.postDelayed(this, 10000);
        }
    };

    private void setStatsPeriod(int period) {
        boolean changed = statsPeriod != period;
        statsPeriod = period;
        statWeek.setSelected(period == ListeningStats.WEEK);
        statMonth.setSelected(period == ListeningStats.MONTH);
        statYear.setSelected(period == ListeningStats.YEAR);
        View selectedPeriod = period == ListeningStats.WEEK ? statWeek
                : period == ListeningStats.MONTH ? statMonth : statYear;
        Ui.animateSelection(selectedPeriod);
        if (!changed) {
            refreshStatistics();
            return;
        }

        if (pendingStatsRefresh != null) handler.removeCallbacks(pendingStatsRefresh);
        View overview = findViewById(R.id.statsOverview);
        View metrics = findViewById(R.id.statsMetrics);
        View[] animatedViews = { overview, metrics, statTopArtists, statTopSongs, statNoData };
        for (View view : animatedViews) {
            view.animate().cancel();
            view.animate().alpha(0f).translationY(-dp(4)).setDuration(110)
                    .setInterpolator(new DecelerateInterpolator(1.5f)).start();
        }

        pendingStatsRefresh = () -> {
            refreshStatistics();
            for (View view : animatedViews) {
                view.animate().cancel();
                view.animate().alpha(1f).translationY(0).setDuration(260)
                        .setInterpolator(new DecelerateInterpolator(1.5f)).start();
            }
        };
        handler.postDelayed(pendingStatsRefresh, 90);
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
        statTopSongs.setVisibility(summary.songs.isEmpty() ? View.GONE : View.VISIBLE);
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

        statTopSongs.removeAllViews();
        long maxSongMillis = summary.songs.isEmpty() ? 0 : summary.songs.get(0).millis;
        int songCount = Math.min(10, summary.songs.size());
        for (int i = 0; i < songCount; i++) {
            ListeningStats.SongTotal song = summary.songs.get(i);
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
            LinearLayout songInfo = new LinearLayout(this);
            songInfo.setOrientation(LinearLayout.VERTICAL);
            TextView title = new TextView(this);
            title.setText(Language.text(this, song.title));
            title.setTextColor(getColor(R.color.text));
            title.setTextSize(14);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            songInfo.addView(title);
            TextView artist = new TextView(this);
            artist.setText(Language.text(this, song.artist == null ? "Unbekannt" : song.artist));
            artist.setTextColor(getColor(R.color.text2));
            artist.setTextSize(12);
            artist.setSingleLine(true);
            artist.setEllipsize(android.text.TextUtils.TruncateAt.END);
            songInfo.addView(artist);
            labels.addView(songInfo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView duration = new TextView(this);
            duration.setText(formatArtistTime(song.millis));
            duration.setTextColor(getColor(R.color.text2));
            duration.setTextSize(12);
            labels.addView(duration);
            row.addView(labels);

            ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            progress.setMax(1000);
            progress.setProgress((int) Math.round(song.millis * 1000d / maxSongMillis));
            progress.setProgressTintList(ColorStateList.valueOf(getColor(R.color.accent)));
            progress.setProgressBackgroundTintList(ColorStateList.valueOf(getColor(R.color.outline)));
            LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(4));
            progressParams.setMargins(dp(24), dp(5), 0, 0);
            row.addView(progress, progressParams);
            statTopSongs.addView(row);
        }
    }

    private void showWrapped() {
        Calendar now = Calendar.getInstance();
        int recapYear = wrappedYear(now);
        ListeningStats.Summary year = listeningStats.summaryForYear(recapYear, allSongs);
        List<WrappedPage> pages = new ArrayList<>();
        if (year.listeningMillis == 0 && year.plays == 0) {
            pages.add(new WrappedPage(Language.text(this, "DEIN JAHRESRÜCKBLICK"),
                    Language.text(this, "Noch keine Hörzeit"),
                    Language.text(this, "Hör Musik, um deinen Jahresrückblick zu erstellen.")));
        } else {
            pages.add(new WrappedPage(Language.text(this, "DEIN JAHR IN MUSIK"),
                    formatListeningTime(year.listeningMillis),
                    Language.text(this, "Musik gehört im Jahr") + " " + recapYear));
            if (!year.artists.isEmpty()) {
                ListeningStats.ArtistTotal artist = year.artists.get(0);
                pages.add(new WrappedPage(Language.text(this, "DEIN TOP-KÜNSTLER"),
                        wrappedMetadata(artist.name),
                        formatListeningTime(artist.millis) + Language.text(this, " Hörzeit")));
            }
            if (!year.songs.isEmpty()) {
                ListeningStats.SongTotal song = year.songs.get(0);
                pages.add(new WrappedPage(Language.text(this, "DEIN TOP-SONG"),
                        wrappedMetadata(song.title),
                        wrappedMetadata(song.artist == null ? "Unbekannt" : song.artist)
                                + " · " + formatListeningTime(song.millis) + Language.text(this, " Hörzeit")));
            }
            pages.add(new WrappedPage(Language.text(this, "DAS WAR DEIN JAHR"),
                    String.valueOf(year.plays),
                    Language.text(this, "Songs gestartet") + " · "
                            + year.artists.size() + " " + Language.text(this, "Künstler entdeckt")));
        }

        showWrappedStory(recapYear, pages);
    }

    private String wrappedMetadata(String value) {
        if ("Unbekannt".equals(value) || "Unbekannter Künstler".equals(value)
                || "Unbekannter Titel".equals(value)) {
            return Language.text(this, value);
        }
        return value;
    }

    private void updateWrappedVisibility() {
        Calendar now = Calendar.getInstance();
        boolean available = now.get(Calendar.MONTH) == Calendar.DECEMBER
                || (now.get(Calendar.MONTH) == Calendar.JANUARY && now.get(Calendar.DAY_OF_MONTH) == 1);
        View card = findViewById(R.id.statsWrappedCard);
        if (card != null) card.setVisibility(available ? View.VISIBLE : View.GONE);
        if (available) {
            TextView title = findViewById(R.id.statWrappedTitle);
            if (title != null) title.setText(Language.text(this, "Dein Wrapped") + " " + wrappedYear(now));
        }
    }

    private int wrappedYear(Calendar date) {
        int year = date.get(Calendar.YEAR);
        return date.get(Calendar.MONTH) == Calendar.JANUARY && date.get(Calendar.DAY_OF_MONTH) == 1
                ? year - 1 : year;
    }

    private void showWrappedStory(int year, List<WrappedPage> pages) {
        Dialog dialog = new Dialog(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(18), dp(24), dp(24));
        root.setBackgroundResource(R.drawable.bg_wrapped_screen);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand = wrappedText("MUSICKLE  ·  WRAPPED " + year, 12,
                getColor(R.color.accentBright), true);
        brand.setLetterSpacing(0.08f);
        header.addView(brand, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView close = wrappedText("×", 30, getColor(R.color.text2), false);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription(Language.text(this, "Schließen"));
        header.addView(close, new LinearLayout.LayoutParams(dp(42), dp(42)));
        close.setOnClickListener(v -> dialog.dismiss());
        root.addView(header);

        LinearLayout indicators = new LinearLayout(this);
        LinearLayout.LayoutParams indicatorParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3));
        indicatorParams.setMargins(0, dp(12), 0, dp(24));
        root.addView(indicators, indicatorParams);

        ScrollView storyScroll = new ScrollView(this);
        storyScroll.setFillViewport(true);
        LinearLayout storyContent = new LinearLayout(this);
        storyContent.setGravity(Gravity.CENTER);
        storyContent.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams storyParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        storyParams.setMargins(0, dp(8), 0, dp(8));

        TextView eyebrow = wrappedText("", 12, getColor(R.color.accentBright), true);
        eyebrow.setGravity(Gravity.CENTER);
        eyebrow.setLetterSpacing(0.12f);
        TextView highlight = wrappedText("", 38, getColor(R.color.text), true);
        highlight.setGravity(Gravity.CENTER);
        highlight.setMaxLines(4);
        highlight.setEllipsize(android.text.TextUtils.TruncateAt.END);
        highlight.setPadding(0, dp(18), 0, dp(18));
        View divider = new View(this);
        divider.setBackgroundColor(getColor(R.color.accent));
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(dp(44), dp(2));
        dividerParams.setMargins(0, dp(2), 0, dp(18));
        TextView detail = wrappedText("", 16, getColor(R.color.text2), false);
        detail.setGravity(Gravity.CENTER);
        detail.setLineSpacing(dp(4), 1f);

        LinearLayout storyCard = new LinearLayout(this);
        storyCard.setOrientation(LinearLayout.VERTICAL);
        storyCard.setGravity(Gravity.CENTER);
        storyCard.setPadding(dp(24), dp(32), dp(24), dp(32));
        storyCard.setBackgroundResource(R.drawable.bg_card_song);
        storyCard.addView(eyebrow);
        storyCard.addView(highlight);
        storyCard.addView(divider, dividerParams);
        storyCard.addView(detail);
        storyContent.addView(storyCard, storyParams);
        storyScroll.addView(storyContent);
        root.addView(storyScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout footer = new LinearLayout(this);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(0, dp(14), 0, 0);
        TextView previous = wrappedText(Language.text(this, "Zurück"), 14,
                getColor(R.color.text2), true);
        previous.setGravity(Gravity.CENTER);
        footer.addView(previous, new LinearLayout.LayoutParams(dp(80), dp(48)));
        TextView pageCount = wrappedText("", 13, getColor(R.color.text2), false);
        pageCount.setGravity(Gravity.CENTER);
        footer.addView(pageCount, new LinearLayout.LayoutParams(0, dp(48), 1));
        TextView next = wrappedText("", 14, getColor(R.color.text), true);
        next.setGravity(Gravity.CENTER);
        next.setBackgroundResource(R.drawable.bg_wrapped_button);
        footer.addView(next, new LinearLayout.LayoutParams(dp(120), dp(48)));
        root.addView(footer);

        final int[] page = {0};
        Runnable renderPage = () -> {
            WrappedPage current = pages.get(page[0]);
            eyebrow.setText(current.eyebrow);
            highlight.setText(current.highlight);
            detail.setText(current.detail);
            pageCount.setText((page[0] + 1) + " / " + pages.size());
            previous.setVisibility(page[0] == 0 ? View.INVISIBLE : View.VISIBLE);
            next.setText(Language.text(this, page[0] == pages.size() - 1 ? "Schließen" : "Weiter") + "  ›");
            indicators.removeAllViews();
            for (int i = 0; i < pages.size(); i++) {
                View segment = new View(this);
                segment.setBackgroundColor(getColor(i <= page[0] ? R.color.accent : R.color.outline));
                LinearLayout.LayoutParams segmentParams = new LinearLayout.LayoutParams(0, dp(3), 1);
                if (i > 0) segmentParams.setMarginStart(dp(5));
                indicators.addView(segment, segmentParams);
            }
        };
        previous.setOnClickListener(v -> {
            if (page[0] > 0) {
                page[0]--;
                renderPage.run();
            }
        });
        next.setOnClickListener(v -> {
            if (page[0] == pages.size() - 1) {
                dialog.dismiss();
            } else {
                page[0]++;
                renderPage.run();
            }
        });
        renderPage.run();

        dialog.setContentView(root);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            window.setStatusBarColor(getColor(R.color.bg));
            window.setNavigationBarColor(getColor(R.color.bg));
        }
    }

    private TextView wrappedText(String text, int sizeSp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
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
        boolean showFab = tab == 1;
        fab.animate().cancel();
        if (showFab) {
            if (fab.getVisibility() != View.VISIBLE) {
                fab.setVisibility(View.VISIBLE);
                fab.setAlpha(0f);
                fab.setScaleX(0.85f);
                fab.setScaleY(0.85f);
            }
            fab.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(190)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator())
                    .start();
        } else if (fab.getVisibility() == View.VISIBLE) {
            fab.animate().alpha(0f).scaleX(0.85f).scaleY(0.85f).setDuration(140)
                    .withEndAction(() -> {
                        if (tab != 1) {
                            fab.setVisibility(View.GONE);
                            fab.setAlpha(1f);
                            fab.setScaleX(1f);
                            fab.setScaleY(1f);
                        }
                    }).start();
        }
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
            Ui.addPressFeedback(h.itemView);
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
