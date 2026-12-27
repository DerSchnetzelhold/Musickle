package com.example.musickle;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class ListeningStats {
    static final int WEEK = 0;
    static final int MONTH = 1;
    static final int YEAR = 2;

    static final class ArtistTotal {
        final String name;
        final long millis;

        ArtistTotal(String name, long millis) {
            this.name = name;
            this.millis = millis;
        }
    }

    static final class SongTotal {
        final String title;
        final String artist;
        final long millis;

        SongTotal(String title, String artist, long millis) {
            this.title = title;
            this.artist = artist;
            this.millis = millis;
        }
    }

    static final class Summary {
        final long listeningMillis;
        final int plays;
        final float[] chart;
        final List<ArtistTotal> artists;
        final List<SongTotal> songs;

        Summary(long listeningMillis, int plays, float[] chart, List<ArtistTotal> artists,
                List<SongTotal> songs) {
            this.listeningMillis = listeningMillis;
            this.plays = plays;
            this.chart = chart;
            this.artists = artists;
            this.songs = songs;
        }
    }

    private final SharedPreferences preferences;

    ListeningStats(Context context) {
        preferences = context.getSharedPreferences("listening_stats", Context.MODE_PRIVATE);
    }

    void recordStarted() {
        String today = dayKey(Calendar.getInstance());
        preferences.edit().putInt("plays_" + today,
                preferences.getInt("plays_" + today, 0) + 1).apply();
    }

    void recordListening(String songId, long millis) {
        if (songId == null || millis <= 0) return;
        String today = dayKey(Calendar.getInstance());
        String key = "daily_" + today + "_" + songId;
        preferences.edit()
                .putLong(key, preferences.getLong(key, 0) + millis)
                .apply();
    }

    Summary summary(int period, List<Song> songs) {
        return summary(period, songs, Calendar.getInstance().get(Calendar.YEAR));
    }

    Summary summaryForYear(int year, List<Song> songs) {
        return summary(YEAR, songs, year);
    }

    private Summary summary(int period, List<Song> songs, int year) {
        int binCount = period == WEEK ? 7 : period == MONTH ? 6 : 12;
        float[] chart = new float[binCount];
        Calendar today = Calendar.getInstance();
        today.set(Calendar.HOUR_OF_DAY, 0);
        today.set(Calendar.MINUTE, 0);
        today.set(Calendar.SECOND, 0);
        today.set(Calendar.MILLISECOND, 0);

        Map<Integer, Integer> dayBins = new HashMap<>();
        Calendar cursor = (Calendar) today.clone();
        if (period == WEEK) {
            int daysSinceStart = (today.get(Calendar.DAY_OF_WEEK) - today.getFirstDayOfWeek() + 7) % 7;
            cursor.add(Calendar.DAY_OF_YEAR, -daysSinceStart);
            for (int i = 0; i < 7; i++) {
                dayBins.put(Integer.parseInt(dayKey(cursor)), i);
                cursor.add(Calendar.DAY_OF_YEAR, 1);
            }
        } else if (period == MONTH) {
            cursor.set(Calendar.DAY_OF_MONTH, 1);
            Calendar nextMonth = (Calendar) cursor.clone();
            nextMonth.add(Calendar.MONTH, 1);
            while (cursor.before(nextMonth)) {
                dayBins.put(Integer.parseInt(dayKey(cursor)), (cursor.get(Calendar.DAY_OF_MONTH) - 1) / 5);
                cursor.add(Calendar.DAY_OF_YEAR, 1);
            }
        } else {
            cursor.set(Calendar.YEAR, year);
            cursor.set(Calendar.DAY_OF_YEAR, 1);
            Calendar nextYear = (Calendar) cursor.clone();
            nextYear.add(Calendar.YEAR, 1);
            while (cursor.before(nextYear)) {
                dayBins.put(Integer.parseInt(dayKey(cursor)), cursor.get(Calendar.MONTH));
                cursor.add(Calendar.DAY_OF_YEAR, 1);
            }
        }

        Map<String, String> songArtists = new HashMap<>();
        Map<String, String> songTitles = new HashMap<>();
        for (Song song : songs) {
            String id = String.valueOf(song.id);
            songArtists.put(id, song.artist == null || song.artist.trim().isEmpty()
                    ? "Unbekannt" : song.artist.trim());
            songTitles.put(id, song.title == null || song.title.trim().isEmpty()
                    ? "Unbekannter Titel" : song.title.trim());
        }

        long totalMillis = 0;
        int totalPlays = 0;
        Map<String, Long> artistMillis = new HashMap<>();
        Map<String, Long> songMillis = new HashMap<>();
        Map<String, ?> values = preferences.getAll();
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            String key = entry.getKey();
            if (key.startsWith("daily_")) {
                String[] parts = key.split("_", 3);
                if (parts.length != 3) continue;
                Integer bin = dayBins.get(parseDay(parts[1]));
                if (bin == null || !(entry.getValue() instanceof Long)) continue;
                long millis = (Long) entry.getValue();
                if (millis <= 0) continue;
                totalMillis += millis;
                chart[bin] += millis / 3600000f;
                songMillis.put(parts[2], songMillis.getOrDefault(parts[2], 0L) + millis);
                String artist = songArtists.get(parts[2]);
                if (artist != null) artistMillis.put(artist, artistMillis.getOrDefault(artist, 0L) + millis);
            } else if (key.startsWith("plays_")) {
                Integer day = parseDay(key.substring("plays_".length()));
                if (dayBins.containsKey(day) && entry.getValue() instanceof Integer) {
                    totalPlays += (Integer) entry.getValue();
                }
            }
        }

        List<ArtistTotal> artists = new ArrayList<>();
        for (Map.Entry<String, Long> entry : artistMillis.entrySet()) {
            artists.add(new ArtistTotal(entry.getKey(), entry.getValue()));
        }
        Collections.sort(artists, Comparator.comparingLong((ArtistTotal artist) -> artist.millis).reversed());
        List<SongTotal> topSongs = new ArrayList<>();
        for (Map.Entry<String, Long> entry : songMillis.entrySet()) {
            String id = entry.getKey();
            String title = songTitles.get(id);
            if (title == null) continue;
            topSongs.add(new SongTotal(title, songArtists.get(id), entry.getValue()));
        }
        Collections.sort(topSongs, Comparator.comparingLong((SongTotal song) -> song.millis).reversed());
        return new Summary(totalMillis, totalPlays, chart, artists, topSongs);
    }

    private static String dayKey(Calendar calendar) {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(calendar.getTime());
    }

    private static Integer parseDay(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
