package com.example.musickle;

import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService ARTWORK_EXECUTOR = Executors.newFixedThreadPool(2);
    private static final LruCache<Long, Bitmap> ARTWORK_CACHE = new LruCache<Long, Bitmap>(8 * 1024 * 1024) {
        @Override protected int sizeOf(Long key, Bitmap value) { return value.getByteCount(); }
    };

    public SongAdapter(List<Song> songs, boolean editable, Callbacks cb) {
        this.songs = songs; this.editable = editable; this.cb = cb;
    }

    public void setCurrent(String id) { currentId = id; notifyDataSetChanged(); }

    public void move(int from, int to) {
        songs.add(to, songs.remove(from));
        notifyItemMoved(from, to);
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView title, artist, newBadge; ImageView handle, cover; View more;
        VH(View v) {
            super(v);
            title = v.findViewById(R.id.title); artist = v.findViewById(R.id.artist);
            newBadge = v.findViewById(R.id.newBadge);
            cover = v.findViewById(R.id.songIcon);
            handle = v.findViewById(R.id.handle); more = v.findViewById(R.id.more);
        }
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup p, int t) {
        View item = LayoutInflater.from(p.getContext()).inflate(R.layout.item_song, p, false);
        Language.localize(item, p.getContext());
        return new VH(item);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public void onBindViewHolder(@NonNull VH h, int i) {
        Song s = songs.get(i);
        h.title.setText(s.title);
        h.artist.setText(Language.text(h.itemView.getContext(), s.artist));
        bindArtwork(h.cover, s.id);
        h.newBadge.setVisibility(s.syncedAt > 0 ? View.VISIBLE : View.GONE);
        boolean playing = String.valueOf(s.id).equals(currentId);
        h.title.setTextColor(h.itemView.getContext().getColor(playing ? R.color.accent : R.color.text));
        h.handle.setVisibility(editable ? View.VISIBLE : View.GONE);
        h.handle.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) cb.onStartDrag(h);
            return false;
        });
        Ui.addPressFeedback(h.itemView);
        h.itemView.setOnClickListener(v -> cb.onClick(h.getBindingAdapterPosition()));
        h.more.setOnClickListener(v -> cb.onMore(v, h.getBindingAdapterPosition()));
    }

    private static void bindArtwork(ImageView image, long songId) {
        image.setTag(songId);
        image.setPadding(10, 10, 10, 10);
        image.setImageTintList(android.content.res.ColorStateList.valueOf(
                image.getContext().getColor(R.color.text)));
        image.setImageResource(R.drawable.ic_songs);
        Bitmap cached = ARTWORK_CACHE.get(songId);
        if (cached != null) {
            showArtwork(image, songId, cached);
            return;
        }
        ARTWORK_EXECUTOR.execute(() -> {
            Bitmap artwork = null;
            String data = SongMeta.read(image.getContext().getApplicationContext(), songId).cover;
            if (data != null) {
                int comma = data.indexOf(',');
                if (comma >= 0) {
                    byte[] bytes = Base64.decode(data.substring(comma + 1), Base64.DEFAULT);
                    artwork = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                }
            }
            if (artwork == null) return;
            ARTWORK_CACHE.put(songId, artwork);
            Bitmap result = artwork;
            MAIN.post(() -> showArtwork(image, songId, result));
        });
    }

    private static void showArtwork(ImageView image, long songId, Bitmap artwork) {
        if (image.getTag() == null || !Long.valueOf(songId).equals(image.getTag())) return;
        image.setPadding(0, 0, 0, 0);
        image.setImageTintList(null);
        image.setImageBitmap(artwork);
    }

    @Override public int getItemCount() { return songs.size(); }
}
