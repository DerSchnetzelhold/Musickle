package com.example.musickle;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Speichert Playlists lokal als JSON in den SharedPreferences. */
public class PlaylistStore {
    public static class Playlist {
        public String id, name;
        public List<Long> songs = new ArrayList<>();
    }

    private final SharedPreferences sp;

    public PlaylistStore(Context ctx) {
        sp = ctx.getSharedPreferences("playlists", Context.MODE_PRIVATE);
    }

    public List<Playlist> all() {
        List<Playlist> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp.getString("data", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Playlist p = new Playlist();
                p.id = o.getString("id");
                p.name = o.getString("name");
                JSONArray s = o.getJSONArray("songs");
                for (int j = 0; j < s.length(); j++) p.songs.add(s.getLong(j));
                out.add(p);
            }
        } catch (Exception ignored) { }
        return out;
    }

    private void saveAll(List<Playlist> list) {
        try {
            JSONArray arr = new JSONArray();
            for (Playlist p : list) {
                JSONObject o = new JSONObject();
                o.put("id", p.id);
                o.put("name", p.name);
                JSONArray s = new JSONArray();
                for (long id : p.songs) s.put(id);
                o.put("songs", s);
                arr.put(o);
            }
            sp.edit().putString("data", arr.toString()).apply();
        } catch (Exception ignored) { }
    }

    public Playlist get(String id) {
        for (Playlist p : all()) if (p.id.equals(id)) return p;
        return null;
    }

    public Playlist create(String name) {
        List<Playlist> list = all();
        Playlist p = new Playlist();
        p.id = UUID.randomUUID().toString();
        p.name = name;
        list.add(p);
        saveAll(list);
        return p;
    }

    /** Legt eine Playlist mit vorgegebener ID an (für den Sync zwischen Geräten). */
    public Playlist create(String id, String name) {
        List<Playlist> list = all();
        Playlist p = new Playlist();
        p.id = id;
        p.name = name;
        list.add(p);
        saveAll(list);
        return p;
    }

    public void update(Playlist p) {
        List<Playlist> list = all();
        for (int i = 0; i < list.size(); i++) if (list.get(i).id.equals(p.id)) list.set(i, p);
        saveAll(list);
    }

    public void replaceAll(List<Playlist> playlists) {
        saveAll(playlists);
    }

    public void delete(String id) {
        List<Playlist> list = all();
        list.removeIf(p -> p.id.equals(id));
        saveAll(list);
    }
}
