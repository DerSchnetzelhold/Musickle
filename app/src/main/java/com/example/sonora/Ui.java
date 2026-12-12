package com.example.sonora;

import android.content.Context;
import android.widget.EditText;
import android.widget.Toast;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class Ui {
    public static void promptName(Context ctx, String title, String initial, Consumer<String> onOk) {
        EditText et = new EditText(ctx);
        et.setText(initial);
        et.setSingleLine();
        new MaterialAlertDialogBuilder(ctx).setTitle(title).setView(et)
                .setPositiveButton("OK", (d, w) -> {
                    String n = et.getText().toString().trim();
                    if (!n.isEmpty()) onOk.accept(n);
                })
                .setNegativeButton("Abbrechen", null).show();
    }

    public static void addToPlaylist(Context ctx, long songId) {
        PlaylistStore store = new PlaylistStore(ctx);
        List<PlaylistStore.Playlist> lists = store.all();
        List<String> names = new ArrayList<>();
        for (PlaylistStore.Playlist p : lists) names.add(p.name);
        names.add("+ Neue Playlist …");
        new MaterialAlertDialogBuilder(ctx).setTitle("Zu Playlist hinzufügen")
                .setItems(names.toArray(new String[0]), (d, which) -> {
                    if (which < lists.size()) {
                        add(ctx, store, lists.get(which), songId);
                    } else {
                        promptName(ctx, "Neue Playlist", "", n -> add(ctx, store, store.create(n), songId));
                    }
                }).show();
    }

    private static void add(Context ctx, PlaylistStore store, PlaylistStore.Playlist p, long songId) {
        if (!p.songs.contains(songId)) { p.songs.add(songId); store.update(p); }
        Toast.makeText(ctx, "Hinzugefügt: " + p.name, Toast.LENGTH_SHORT).show();
    }

    /** Mehrfachauswahl aus der Bibliothek (ohne bereits enthaltene Songs). */
    public static void pickSongs(Context ctx, List<Song> library, List<Long> existing, Consumer<List<Song>> onOk) {
        List<Song> candidates = new ArrayList<>();
        for (Song s : library) if (!existing.contains(s.id)) candidates.add(s);
        String[] labels = new String[candidates.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = candidates.get(i).title + " – " + candidates.get(i).artist;
        boolean[] checked = new boolean[labels.length];
        new MaterialAlertDialogBuilder(ctx).setTitle("Songs auswählen")
                .setMultiChoiceItems(labels, checked, (d, i, c) -> checked[i] = c)
                .setPositiveButton("Hinzufügen", (d, w) -> {
                    List<Song> sel = new ArrayList<>();
                    for (int i = 0; i < checked.length; i++) if (checked[i]) sel.add(candidates.get(i));
                    onOk.accept(sel);
                })
                .setNegativeButton("Abbrechen", null).show();
    }
}
