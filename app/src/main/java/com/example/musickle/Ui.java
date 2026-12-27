package com.example.musickle;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.widget.SearchView;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

public class Ui {
    public static void animateSelection(View view) {
        view.animate().cancel();
        view.setScaleX(1f);
        view.setScaleY(1f);
        DecelerateInterpolator interpolator = new DecelerateInterpolator(1.5f);
        view.animate().scaleX(1.07f).scaleY(1.07f).setDuration(260)
                .setInterpolator(new OvershootInterpolator(2f))
                .withEndAction(() -> view.animate().scaleX(1f).scaleY(1f)
                        .setDuration(140).setInterpolator(interpolator).start())
                .start();
    }

    public static void animateContentChange(View view) {
        view.animate().cancel();
        view.setAlpha(0f);
        view.setTranslationY(dp(view.getContext(), 8));
        view.animate().alpha(1f).translationY(0).setDuration(220)
                .setInterpolator(new DecelerateInterpolator(1.5f)).start();
    }

    public static void animateScreenEnter(View view) {
        view.animate().cancel();
        view.setAlpha(0f);
        view.setTranslationY(dp(view.getContext(), 12));
        view.animate().alpha(1f).translationY(0).setDuration(260)
                .setInterpolator(new DecelerateInterpolator(1.5f)).start();
    }

    @SuppressLint("ClickableViewAccessibility")
    public static void addPressFeedback(View view) {
        view.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.animate().cancel();
                v.animate().scaleX(0.975f).scaleY(0.975f).alpha(0.88f)
                        .setDuration(90).start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.animate().cancel();
                v.animate().scaleX(1f).scaleY(1f).alpha(1f)
                        .setDuration(150).start();
            }
            return false;
        });
    }

    public static void promptName(Context ctx, String title, String initial, Consumer<String> onOk) {
        EditText et = new EditText(ctx);
        et.setText(initial);
        et.setSingleLine();
        new MaterialAlertDialogBuilder(ctx).setTitle(title).setView(et)
                .setPositiveButton("OK", (d, w) -> {
                    String n = et.getText().toString().trim();
                    if (!n.isEmpty()) onOk.accept(n);
                })
                .setNegativeButton(Language.text(ctx, "Abbrechen"), null).show();
    }

    public static void addToPlaylist(Context ctx, Song song) {
        PlaylistStore store = new PlaylistStore(ctx);
        List<PlaylistStore.Playlist> lists = store.all();
        View content = LayoutInflater.from(ctx).inflate(R.layout.dialog_add_to_playlist, null);
        Language.localize(content, ctx);
        TextView songTitle = content.findViewById(R.id.dialogSongTitle);
        LinearLayout playlistContainer = content.findViewById(R.id.dialogPlaylistContainer);
        songTitle.setText(song.title);
        AlertDialog dialog = new MaterialAlertDialogBuilder(ctx).setView(content).create();

        if (lists.isEmpty()) {
            TextView empty = new TextView(ctx);
            empty.setText(Language.text(ctx, "Noch keine Playlists vorhanden."));
            empty.setTextColor(ContextCompat.getColor(ctx, R.color.text2));
            empty.setTextSize(14);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(16, dp(ctx, 28), 16, dp(ctx, 28));
            playlistContainer.addView(empty);
        } else {
            for (PlaylistStore.Playlist playlist : lists) {
                playlistContainer.addView(playlistRow(ctx, playlist, song.id, store, dialog));
            }
        }

        content.findViewById(R.id.btnCreatePlaylist).setOnClickListener(v -> {
            dialog.dismiss();
            promptName(ctx, Language.text(ctx, "Neue Playlist"), "", n -> add(ctx, store, store.create(n), song.id));
        });
        addPressFeedback(content.findViewById(R.id.btnCreatePlaylist));
        dialog.show();
    }

    private static View playlistRow(Context ctx, PlaylistStore.Playlist playlist, long songId,
                                    PlaylistStore store, AlertDialog dialog) {
        boolean alreadyAdded = playlist.songs.contains(songId);
        LinearLayout row = new LinearLayout(ctx);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(ctx, 8), dp(ctx, 9), dp(ctx, 10), dp(ctx, 9));
        row.setMinimumHeight(dp(ctx, 64));
        TypedValue selectableBackground = new TypedValue();
        if (ctx.getTheme().resolveAttribute(android.R.attr.selectableItemBackground,
                selectableBackground, true)) {
            row.setBackgroundResource(selectableBackground.resourceId);
        }
        row.setClickable(true);
        row.setFocusable(true);

        TextView icon = new TextView(ctx);
        icon.setText("♫");
        icon.setTextSize(21);
        icon.setTextColor(ContextCompat.getColor(ctx, R.color.accent));
        icon.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.rgb(48, 37, 76));
        icon.setBackground(circle);
        row.addView(icon, new LinearLayout.LayoutParams(dp(ctx, 42), dp(ctx, 42)));

        LinearLayout labels = new LinearLayout(ctx);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(dp(ctx, 14), 0, dp(ctx, 8), 0);
        TextView name = new TextView(ctx);
        name.setText(playlist.name);
        name.setTextColor(ContextCompat.getColor(ctx, R.color.text));
        name.setTextSize(15);
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView detail = new TextView(ctx);
        detail.setText(alreadyAdded ? Language.text(ctx, "Song bereits enthalten")
                : playlist.songs.size() + " "
                + Language.text(ctx, playlist.songs.size() == 1 ? "Song" : "Songs"));
        detail.setTextColor(ContextCompat.getColor(ctx, alreadyAdded ? R.color.accent : R.color.text2));
        detail.setTextSize(12);
        labels.addView(name);
        labels.addView(detail);
        row.addView(labels, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        TextView indicator = new TextView(ctx);
        indicator.setText(alreadyAdded ? "✓" : "›");
        indicator.setTextColor(ContextCompat.getColor(ctx, alreadyAdded ? R.color.accent : R.color.text2));
        indicator.setTextSize(alreadyAdded ? 19 : 26);
        indicator.setGravity(Gravity.CENTER);
        row.addView(indicator, new LinearLayout.LayoutParams(dp(ctx, 32), dp(ctx, 42)));

        row.setOnClickListener(v -> {
            add(ctx, store, playlist, songId);
            dialog.dismiss();
        });
        addPressFeedback(row);
        return row;
    }

    private static void add(Context ctx, PlaylistStore store, PlaylistStore.Playlist p, long songId) {
        if (p.songs.contains(songId)) {
            Toast.makeText(ctx, Language.text(ctx, "Bereits in „") + p.name
                    + Language.text(ctx, "“ enthalten"), Toast.LENGTH_SHORT).show();
            return;
        }
        p.songs.add(songId);
        store.update(p);
        Toast.makeText(ctx, Language.text(ctx, "Zu „") + p.name
                + Language.text(ctx, "“ hinzugefügt"), Toast.LENGTH_SHORT).show();
    }

    private static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }

    /** Mehrfachauswahl aus der Bibliothek (ohne bereits enthaltene Songs). */
    public static void pickSongs(Context ctx, List<Song> library, List<Long> existing, Consumer<List<Song>> onOk) {
        List<Song> candidates = new ArrayList<>();
        for (Song s : library) if (!existing.contains(s.id)) candidates.add(s);
        View content = LayoutInflater.from(ctx).inflate(R.layout.dialog_pick_songs, null);
        Language.localize(content, ctx);
        SearchView search = content.findViewById(R.id.songPickerSearch);
        TextView selectionCount = content.findViewById(R.id.songPickerCount);
        TextView empty = content.findViewById(R.id.songPickerEmpty);
        LinearLayout rows = content.findViewById(R.id.songPickerRows);
        ScrollView scroll = content.findViewById(R.id.songPickerScroll);
        Map<Long, Song> selected = new LinkedHashMap<>();

        AlertDialog dialog = new MaterialAlertDialogBuilder(ctx)
                .setView(content)
                .setNegativeButton(Language.text(ctx, "Abbrechen"), null)
                .setPositiveButton(Language.text(ctx, "Hinzufügen (0)"), (d, w) -> {
                    onOk.accept(new ArrayList<>(selected.values()));
                })
                .create();

        Runnable render = () -> {
            String query = search.getQuery().toString().trim().toLowerCase(Locale.ROOT);
            rows.removeAllViews();
            int visibleCount = 0;
            for (Song song : candidates) {
                if (!query.isEmpty()
                        && !String.valueOf(song.title).toLowerCase(Locale.ROOT).contains(query)
                        && !String.valueOf(song.artist).toLowerCase(Locale.ROOT).contains(query)
                        && !String.valueOf(song.fileName).toLowerCase(Locale.ROOT).contains(query)) {
                    continue;
                }
                rows.addView(songSelectionRow(ctx, song, selected, () -> {
                    updateSongPickerSelection(dialog, selectionCount, selected.size());
                }));
                visibleCount++;
            }
            selectionCount.setText(selectionLabel(ctx, selected.size()));
            empty.setVisibility(visibleCount == 0 ? View.VISIBLE : View.GONE);
            scroll.setVisibility(visibleCount == 0 ? View.GONE : View.VISIBLE);
            if (candidates.isEmpty()) {
                empty.setText(library.isEmpty()
                        ? Language.text(ctx, "Deine Musikbibliothek ist noch leer.")
                        : Language.text(ctx, "Alle Songs sind bereits in dieser Playlist."));
            } else {
                empty.setText(Language.text(ctx, "Keine passenden Songs gefunden."));
            }
            if (dialog.isShowing()) {
                updateSongPickerSelection(dialog, selectionCount, selected.size());
            }
        };

        search.setIconifiedByDefault(false);
        search.setQueryHint(Language.text(ctx, "Titel, Interpret oder Datei suchen"));
        search.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override public boolean onQueryTextSubmit(String query) {
                render.run();
                search.clearFocus();
                return true;
            }
            @Override public boolean onQueryTextChange(String newText) {
                render.run();
                return true;
            }
        });
        render.run();
        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    .setText(Language.text(ctx, "Hinzufügen") + " (" + selected.size() + ")");
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    .setEnabled(!selected.isEmpty());
            android.view.Window window = dialog.getWindow();
            if (window != null) {
                int width = ctx.getResources().getDisplayMetrics().widthPixels - dp(ctx, 32);
                window.setLayout(width, android.view.WindowManager.LayoutParams.WRAP_CONTENT);
            }
        });
        dialog.show();
    }

    private static void updateSongPickerSelection(AlertDialog dialog, TextView countView, int count) {
        countView.setText(selectionLabel(countView.getContext(), count));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setText(Language.text(dialog.getContext(), "Hinzufügen") + " (" + count + ")");
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(count > 0);
    }

    private static String selectionLabel(Context context, int count) {
        return count == 1 ? Language.text(context, "1 Song ausgewählt")
                : count + " " + Language.text(context, "Songs ausgewählt");
    }

    private static View songSelectionRow(Context ctx, Song song, Map<Long, Song> selected, Runnable onChanged) {
        LinearLayout row = new LinearLayout(ctx);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8));
        row.setMinimumHeight(dp(ctx, 68));
        row.setBackgroundResource(R.drawable.bg_card_song);
        TypedValue selectableBackground = new TypedValue();
        if (ctx.getTheme().resolveAttribute(android.R.attr.selectableItemBackground,
                selectableBackground, true)) {
            row.setForeground(ContextCompat.getDrawable(ctx, selectableBackground.resourceId));
        }
        row.setClickable(true);
        row.setFocusable(true);

        TextView icon = new TextView(ctx);
        icon.setText("♫");
        icon.setTextSize(20);
        icon.setTextColor(ContextCompat.getColor(ctx, R.color.text));
        icon.setGravity(Gravity.CENTER);
        icon.setBackgroundResource(R.drawable.bg_song_icon);
        row.addView(icon, new LinearLayout.LayoutParams(dp(ctx, 44), dp(ctx, 44)));

        LinearLayout labels = new LinearLayout(ctx);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(dp(ctx, 12), 0, dp(ctx, 6), 0);
        TextView title = new TextView(ctx);
        title.setText(song.title);
        title.setTextColor(ContextCompat.getColor(ctx, R.color.text));
        title.setTextSize(14);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView artist = new TextView(ctx);
        artist.setText(Language.text(ctx, song.artist));
        artist.setTextColor(ContextCompat.getColor(ctx, R.color.text2));
        artist.setTextSize(12);
        artist.setSingleLine(true);
        artist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        labels.addView(title);
        labels.addView(artist);
        row.addView(labels, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        CheckBox checkBox = new CheckBox(ctx);
        checkBox.setButtonTintList(ContextCompat.getColorStateList(ctx, R.color.accent));
        checkBox.setChecked(selected.containsKey(song.id));
        checkBox.setClickable(false);
        row.addView(checkBox, new LinearLayout.LayoutParams(dp(ctx, 48), dp(ctx, 48)));
        row.setOnClickListener(v -> {
            if (selected.containsKey(song.id)) selected.remove(song.id);
            else selected.put(song.id, song);
            checkBox.setChecked(selected.containsKey(song.id));
            onChanged.run();
        });
        addPressFeedback(row);
        return row;
    }
}
