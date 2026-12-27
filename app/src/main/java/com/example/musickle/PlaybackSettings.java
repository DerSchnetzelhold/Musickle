package com.example.musickle;

import android.content.Context;
import android.content.SharedPreferences;

public final class PlaybackSettings {
    private static final String PREFS = "app_settings";
    private static final String OPEN_VISUALIZER_ON_PLAY = "open_visualizer_on_play";

    private PlaybackSettings() { }

    public static boolean openVisualizerOnPlay(Context context) {
        return preferences(context).getBoolean(OPEN_VISUALIZER_ON_PLAY, false);
    }

    public static void setOpenVisualizerOnPlay(Context context, boolean enabled) {
        preferences(context).edit().putBoolean(OPEN_VISUALIZER_ON_PLAY, enabled).apply();
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
