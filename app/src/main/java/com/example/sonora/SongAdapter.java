package com.example.sonora;

import android.annotation.SuppressLint;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

public class SongAdapter extends RecyclerView.Adapter<SongAdapter.VH> {
    public interface Callbacks {
        void onClick(int pos);
        void onMore(View anchor, int pos);
        void onStartDrag(RecyclerView.ViewHolder h);
    }

    private final List<Song> songs;
    private final boolean editable;
    private final Callbacks cb;
    private String currentId;

    public SongAdapter(List<Song> songs, boolean editable, Callbacks cb) {
        this.songs = songs; this.editable = editable; this.cb = cb;
    }

    public void setCurrent(String id) { currentId = id; notifyDataSetChanged(); }

    public void move(int from, int to) {
        songs.add(to, songs.remove(from));
        notifyItemMoved(from, to);
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView title, artist, newBadge; ImageView handle; View more;
        VH(View v) {
            super(v);
            title = v.findViewById(R.id.title); artist = v.findViewById(R.id.artist);
            newBadge = v.findViewById(R.id.newBadge);
            handle = v.findViewById(R.id.handle); more = v.findViewById(R.id.more);
        }
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup p, int t) {
        return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_song, p, false));
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public void onBindViewHolder(@NonNull VH h, int i) {
        Song s = songs.get(i);
        h.title.setText(s.title);
        h.artist.setText(s.artist);
        h.newBadge.setVisibility(s.syncedAt > 0 ? View.VISIBLE : View.GONE);
        boolean playing = String.valueOf(s.id).equals(currentId);
        h.title.setTextColor(h.itemView.getContext().getColor(playing ? R.color.accent : R.color.text));
        h.handle.setVisibility(editable ? View.VISIBLE : View.GONE);
        h.handle.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) cb.onStartDrag(h);
            return false;
        });
        h.itemView.setOnClickListener(v -> cb.onClick(h.getBindingAdapterPosition()));
        h.more.setOnClickListener(v -> cb.onMore(v, h.getBindingAdapterPosition()));
    }

    @Override public int getItemCount() { return songs.size(); }
}
