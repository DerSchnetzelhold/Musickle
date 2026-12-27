package com.example.musickle;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.appcompat.widget.SearchView;
import com.google.android.material.textfield.TextInputLayout;
import java.util.HashMap;
import java.util.Map;

public final class Language {
    private static final String PREFS = "app_settings";
    private static final String KEY = "language";
    private static final Map<String, String> ENGLISH = new HashMap<>();

    static {
        add("Deine Musik.\nDeine Regeln.", "Your music.\nYour rules.");
        add("JETZT LÄUFT", "NOW PLAYING");
        add("Noch nichts läuft", "Nothing playing yet");
        add("Wähle einen Song aus deiner Bibliothek", "Choose a song from your library");
        add("Wiedergabe starten oder pausieren", "Play or pause");
        add("Wiedergabe pausieren", "Pause playback");
        add("Wiedergabe fortsetzen", "Resume playback");
        add("Deine Bibliothek", "Your library");
        add("Alle anzeigen  ›", "See all  ›");
        add("Deine Sammlung", "Your collection");
        add("Für jede Stimmung", "For every mood");
        add("Zuletzt gehört", "Recently played");
        add("Spiele einen Song und er erscheint hier.", "Play a song and it will appear here.");
        add("Deine Statistiken", "Your statistics");
        add("Mehr anzeigen  ›", "See more  ›");
        add("gehört", "listened");
        add("Statistiken öffnen", "Open statistics");
        add("Start", "Home");
        add("Bibliothek", "Library");
        add("Statistik", "Statistics");
        add("Bibliothek durchsuchen", "Search library");
        add("Cloud-Sync", "Cloud sync");
        add("Alle", "All");
        add("Titel, Interpret oder Datei suchen", "Search title, artist, or file");
        add("Neue Playlist", "New playlist");
        add("Statistiken", "Statistics");
        add("Woche", "Week");
        add("Monat", "Month");
        add("Jahr", "Year");
        add("Gesamthörzeit", "Total listening time");
        add("Songs gespielt", "Songs played");
        add("Künstler gehört", "Artists heard");
        add("Top Künstler", "Top artists");
        add("Top 10 Songs", "Top 10 songs");
        add("Dein Wrapped", "Your Wrapped");
        add("DEIN MUSIKJAHR", "YOUR MUSIC YEAR");
        add("DEIN JAHRESRÜCKBLICK", "YOUR YEAR IN MUSIC");
        add("DEIN JAHR IN MUSIK", "YOUR YEAR IN MUSIC");
        add("DEIN TOP-KÜNSTLER", "YOUR TOP ARTIST");
        add("DEIN TOP-SONG", "YOUR TOP SONG");
        add("DAS WAR DEIN JAHR", "THAT WAS YOUR YEAR");
        add("Noch keine Hörzeit", "No listening time yet");
        add("Musik gehört im Jahr", "Music listened to in");
        add("Songs gestartet", "Songs started");
        add("Künstler entdeckt", "artists explored");
        add("Deine Musikmomente des Jahres – als persönlicher Rückblick.",
                "Your music highlights of the year, in a personal recap.");
        add("Rückblick ansehen  ›", "View recap  ›");
        add("Hör Musik, um deinen Jahresrückblick zu erstellen.",
                "Listen to music to create your year in review.");
        add("In ", "In ");
        add(" hast du ", " you listened to ");
        add(" Musik gehört.", " of music.");
        add("Dein Top-Künstler war", "Your top artist was");
        add("Dein Top-Song war", "Your top song was");
        add(" Hörzeit", " listening time");
        add("Du hast ", "You played ");
        add(" Songs gestartet und ", " songs and ");
        add(" Künstler gehört.", " artists.");
        add("Schließen", "Close");
        add("Weiter", "Next");
        add("Fertig", "Done");
        add("Hör Musik, um hier deine Statistiken zu sehen.", "Listen to music to see your statistics here.");
        add("Nichts ausgewählt", "Nothing selected");
        add("Zufällig", "Shuffle");
        add("Wiederholen", "Repeat");
        add("NEU", "NEW");
        add("PLAYLIST", "PLAYLIST");
        add("Antippen zum Abspielen · ☰ ziehen zum Sortieren", "Tap to play · Drag ☰ to reorder");
        add("Songs hinzufügen", "Add songs");
        add("Zu Playlist hinzufügen", "Add to playlist");
        add("DEINE PLAYLISTS", "YOUR PLAYLISTS");
        add("+  Neue Playlist erstellen", "+  Create new playlist");
        add("0 Songs ausgewählt", "0 songs selected");
        add("Keine Songs gefunden.", "No songs found.");
        add("Halte deine Musik auf allen Geräten aktuell.", "Keep your music up to date on all your devices.");
        add("Speicherort", "Storage location");
        add("Wähle einen Cloud-Ordner, zum Beispiel in Google Drive. Musickle gleicht dort Songs und Playlists ab.",
                "Choose a cloud folder, such as one in Google Drive. Musickle syncs songs and playlists there.");
        add("Name des Musikordners", "Music folder name");
        add("Cloud-Ordner auswählen", "Choose cloud folder");
        add("Sync-Einstellungen", "Sync settings");
        add("Automatisch synchronisieren, sobald Internet verfügbar ist", "Sync automatically when the internet is available");
        add("Alle Songs hochladen (sonst nur Songs aus Playlists)", "Upload all songs (otherwise, only songs in playlists)");
        add("Jetzt synchronisieren", "Sync now");
        add("Aktivität", "Activity");
        add("Noch kein Sync gestartet.", "No sync started yet.");
        add("Noch kein Speicherort gewählt.", "No storage location selected.");
        add("✓ Speicherort: ", "✓ Storage location: ");
        add("⚠ Zugriff fehlt, bitte neu wählen: ", "⚠ Access missing; please select again: ");
        add("Noch keine Playlists vorhanden.", "No playlists yet.");
        add("Song bereits enthalten", "Song already added");
        add("Song", "song");
        add("Songs", "Songs");
        add("Playlist", "Playlist");
        add("Playlists", "Playlists");
        add("playlist lower", "playlist");
        add("playlists lower", "playlists");
        add("song lower", "song");
        add("songs lower", "songs");
        add("Bereits in „", "Already in playlist “");
        add("Zu „", "Added to “");
        add("“ enthalten", "”");
        add("“ hinzugefügt", "”");
        add("Abbrechen", "Cancel");
        add("Zurück", "Back");
        add("Hinzufügen", "Add");
        add("Hinzufügen (0)", "Add (0)");
        add("Deine Musikbibliothek ist noch leer.", "Your music library is empty.");
        add("Alle Songs sind bereits in dieser Playlist.", "All songs are already in this playlist.");
        add("Keine passenden Songs gefunden.", "No matching songs found.");
        add("1 Song ausgewählt", "1 song selected");
        add("Songs ausgewählt", "songs selected");
        add("Aus Playlist entfernen", "Remove from playlist");
        add("Umbenennen", "Rename");
        add("Löschen", "Delete");
        add("Unbekannter Künstler", "Unknown artist");
        add("Unbekannter Titel", "Unknown title");
        add("Unbekannt", "Unknown");
        add("Visualizer im Takt der Musik", "Visualizer in sync with the music");
        add("Damit die Anzeige echt auf die Musik reagiert, verlangt Android für die Audio-Analyse die "
                        + "Berechtigung „Mikrofon“. Musickle nimmt nichts auf und hat keinen Internetzugriff. "
                        + "Ohne Erlaubnis läuft die Anzeige mit einem Beat, den du selbst antippen kannst.",
                "For the visualizer to react to your music, Android requires microphone permission for audio analysis. "
                        + "Musickle does not record anything and has no internet access. Without permission, you can tap "
                        + "along to set the beat yourself.");
        add("Erlauben", "Allow");
        add("Nein danke", "No thanks");
        add("Zugriff konnte nicht gespeichert werden", "Could not save access permission");
        add("Kein Dateiauswahl-Dialog verfügbar", "No file picker is available");
        add("Ein Sync läuft bereits …", "A sync is already running …");
        add("Bitte zuerst einen Speicherort wählen", "Please choose a storage location first");
        add("Bitte zuerst einen Speicherort wählen.", "Please choose a storage location first.");
        add("Keine Internetverbindung", "No internet connection");
        add("Keine Internetverbindung.", "No internet connection.");
        add("Keine Songs gefunden.\nLege MP3-Dateien auf das Handy und erlaube den Zugriff auf Audiodateien.",
                "No songs found.\nAdd music files to your device and allow access to audio files.");
        add("Noch keine Playlists.\nTippe unten auf „Neue Playlist“.", "No playlists yet.\nTap “New playlist” below.");
        add("Ordner „", "Folder “");
        add("“ wurde angelegt.", "” created.");
        add("“ gefunden.", "” found.");
        add(" Datei(en) im Cloud-Ordner.", " file(s) in cloud folder.");
        add("Konnte \"", "Could not create \"");
        add("\" im Cloud-Ordner nicht anlegen", "\" in the cloud folder");
        add("Fehler: ", "Error: ");
        add("Datei nicht lesbar", "File could not be read");
        add("Datei nicht les-/schreibbar", "File could not be read or written");
        add("Datei konnte nicht angelegt werden", "Could not create file");
        add("Ordner konnte nicht angelegt werden", "Could not create folder");
        add("Schreibrecht für Speicher fehlt", "Storage write permission is missing");
        add("playlists.json nicht beschreibbar", "playlists.json is not writable");
        add("Playlists im Cloud-Ordner gespeichert.", "Playlists saved to cloud folder.");
        add("Automatische Playlist „Drive Sync“ entfernt.", "Automatic playlist “Drive Sync” removed.");
        add("playlists.json im Cloud-Ordner ist ungültig und wird ignoriert.",
                "playlists.json in the cloud folder is invalid and will be ignored.");
        add("Neue Playlist: ", "New playlist: ");
        add("Titel", "titles");
        add("Zugriff auf den Speicherort fehlt – bitte neu wählen", "Storage access is missing — please select again");
        add("Zugriff auf den Speicherort fehlt – bitte neu wählen.", "Storage access is missing — please select again.");
        add("Speicherort nicht erreichbar – bitte neu wählen", "Storage location is unavailable — please select again");
        add("Zugriff auf Audiodateien fehlt (in den App-Berechtigungen erlauben).",
                "Access to audio files is missing (allow it in the app permissions).");
        add("Playlists aktualisiert", "Playlists updated");
        add("Playlists hochgeladen", "Playlists uploaded");
        add("heruntergeladen", "downloaded");
        add("hochgeladen", "uploaded");
        add("Fehler", "errors");
        add("Fertig: ", "Done: ");
        add("Sprache", "Language");
        add("Einstellungen", "Settings");
        add("Deutsch", "German");
        add("Englisch", "English");
        add("Wiedergabe", "Playback");
        add("Visualizer beim Start eines Songs öffnen", "Open the visualizer when starting a song");
        add("Standardmäßig aus: Tippe erneut auf den laufenden Song, um den Visualizer zu öffnen.",
                "Off by default: tap a playing song again to open the visualizer.");
    }

    private Language() { }

    private static void add(String german, String english) {
        ENGLISH.put(german, english);
    }

    public static String current(Context context) {
        return preferences(context).getString(KEY, "en");
    }

    public static void set(Context context, String language) {
        preferences(context).edit().putString(KEY, "de".equals(language) ? "de" : "en").apply();
    }

    public static String text(Context context, String german) {
        if ("de".equals(current(context))) return german;
        String translated = ENGLISH.get(german);
        return translated == null ? german : translated;
    }

    public static void localize(View view, Context context) {
        if (view instanceof TextView) {
            TextView text = (TextView) view;
            CharSequence value = text.getText();
            if (value != null) text.setText(text(context, value.toString()));
            CharSequence hint = text.getHint();
            if (hint != null) text.setHint(text(context, hint.toString()));
        }
        CharSequence description = view.getContentDescription();
        if (description != null) view.setContentDescription(text(context, description.toString()));
        if (view instanceof SearchView) {
            SearchView search = (SearchView) view;
            CharSequence hint = search.getQueryHint();
            if (hint != null) search.setQueryHint(text(context, hint.toString()));
        }
        if (view instanceof TextInputLayout) {
            TextInputLayout input = (TextInputLayout) view;
            CharSequence hint = input.getHint();
            if (hint != null) input.setHint(text(context, hint.toString()));
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) localize(group.getChildAt(i), context);
        }
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
