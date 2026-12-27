package com.example.musickle;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.PopupMenu;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PlaylistActivity extends AppCompatActivity {
    private final List<Song> songs = new ArrayList<>();
    private PlaylistStore store;
    private PlaylistStore.Playlist playlist;
    private PlayerBar bar;
    private SongAdapter adapter;
    private ItemTouchHelper touchHelper;
    private List<Song> library;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_playlist);
        Language.localize(findViewById(android.R.id.content), this);
        Ui.animateScreenEnter(findViewById(android.R.id.content));
        store = new PlaylistStore(this);
        playlist = store.get(getIntent().getStringExtra("id"));
        if (playlist == null) { finish(); return; }
        ((TextView) findViewById(R.id.plTitle)).setText(playlist.name);

        library = Library.load(this);
        Map<Long, Song> byId = new HashMap<>();
        for (Song s : library) byId.put(s.id, s);
        for (long id : playlist.songs) { Song s = byId.get(id); if (s != null) songs.add(s); }

        bar = new PlayerBar(this, id -> adapter.setCurrent(id));

        adapter = new SongAdapter(songs, true, new SongAdapter.Callbacks() {
            @Override public void onClick(int pos) { bar.play(songs, pos, playlist.id); } // ab hier läuft die Playlist weiter
            @Override public void onMore(View a, int pos) {
                PopupMenu m = new PopupMenu(PlaylistActivity.this, a);
                m.getMenu().add(Language.text(PlaylistActivity.this, "Aus Playlist entfernen"));
                m.setOnMenuItemClickListener(i -> { songs.remove(pos); adapter.notifyItemRemoved(pos); persist(); return true; });
                m.show();
            }
            @Override public void onStartDrag(RecyclerView.ViewHolder h) { touchHelper.startDrag(h); }
        });

        touchHelper = new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
            @Override public boolean onMove(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder from, @NonNull RecyclerView.ViewHolder to) {
                adapter.move(from.getBindingAdapterPosition(), to.getBindingAdapterPosition());
                return true;
            }
            @Override public void onSwiped(@NonNull RecyclerView.ViewHolder vh, int dir) { }
            @Override public boolean isLongPressDragEnabled() { return false; }
            @Override public void clearView(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder vh) {
                super.clearView(rv, vh);
                persist(); // neue Reihenfolge speichern
            }
        });

        RecyclerView list = findViewById(R.id.songList);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
        touchHelper.attachToRecyclerView(list);

        View addButton = findViewById(R.id.btnAdd);
        addButton.setOnClickListener(v ->
                Ui.pickSongs(this, library, playlist.songs, sel -> {
                    songs.addAll(sel);
                    adapter.notifyDataSetChanged();
                    persist();
                }));
        Ui.addPressFeedback(addButton);
    }

    private void persist() {
        playlist.songs.clear();
        for (Song s : songs) playlist.songs.add(s.id);
        store.update(playlist);
        if (bar != null) bar.syncQueue(playlist.id, songs); // Änderung gilt sofort auch während der Wiedergabe
    }

    @Override
    protected void onDestroy() {
        if (bar != null) bar.release();
        super.onDestroy();
    }
}
