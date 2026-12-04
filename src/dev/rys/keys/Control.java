package dev.rys.keys;

import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Build;

enum Control {
    HEIGHT("Keyboard height", "%", 70, 140, 100),
    SUGGESTION_HEIGHT("Suggestion bar height", "%", 60, 160, 100),
    GAP_X("Horizontal key spacing", " dp", 0, 12, 4),
    GAP_Y("Vertical key spacing", " dp", 0, 12, 8),
    LETTER_WIDTH("Letter width", "%", 60, 140, 100),
    LETTER_WEIGHT("Letter weight", "", 1, 9, 7),
    TRAIL("Swipe trail width", " dp", 1, 12, 3),
    TRAIL_FADE("Swipe trail fade time", " ms", 60, 1000, 240),
    HOLD("Long-press delay", " ms", 180, 850, 400),
    REPEAT("Delete repeat interval", " ms", 25, 200, 65);

    final String label, unit;
    final int min, max, initial;
    Control(String label,String unit,int min,int max,int initial) {
        this.label=label;this.unit=unit;this.min=min;this.max=max;this.initial=initial;
    }
    int read(SharedPreferences prefs) {
        int fallback=(this==GAP_X || this==GAP_Y)?prefs.getInt("GAP",initial):initial;
        return Math.max(min, Math.min(max, prefs.getInt(name(),fallback)));
    }
    String format(int value) {
        return label+" · "+(this==LETTER_WEIGHT?100*value:value)+unit;
    }
    static Typeface letterFont(int weight) {
        if(Build.VERSION.SDK_INT>=28) return Typeface.create(Typeface.DEFAULT,weight*100,false);
        String[] families={"sans-serif-thin","sans-serif-thin","sans-serif-light","sans-serif",
            "sans-serif-medium","sans-serif-medium","sans-serif","sans-serif-black","sans-serif-black"};
        return Typeface.create(families[weight-1],weight==7?Typeface.BOLD:Typeface.NORMAL);
    }
}
