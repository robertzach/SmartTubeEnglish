package com.liskovsoft.smartyoutubetv2.common.utils;

import android.content.Context;
import android.content.SharedPreferences;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import java.util.Locale;
import java.util.regex.Pattern;

public final class EnglishContentFilter {
    public static final int OFF = 0, PREFER = 1, STRICT = 2;
    private static final Pattern FOREIGN = Pattern.compile("(?iu)\\b(und|oder|aber|nicht|deutsch|deutsche|deutscher|deutschen|für|über|mit|eine|einen|einem|einer|ist|sind|warum|heute|morgen|kinder|folge|erklärt|anleitung|nachrichten|[äöüß]+)\\b");
    private static final Pattern ENGLISH = Pattern.compile("(?i)\\b(the|and|with|how|what|why|your|you|this|that|from|for|english|learn|kids|story|stories|episode)\\b");
    private EnglishContentFilter() {}
    private static SharedPreferences prefs() {
        Context c = GlobalPreferences.context();
        return c == null ? null : c.getSharedPreferences("english_content_filter", Context.MODE_PRIVATE);
    }
    public static int mode() {
        SharedPreferences p = prefs();
        return p == null ? PREFER : p.getInt("mode", PREFER);
    }
    public static void setMode(int value) {
        SharedPreferences p = prefs();
        if (p != null && value >= OFF && value <= STRICT) p.edit().putInt("mode", value).apply();
    }
    public static void record(String id, boolean english) {
        SharedPreferences p = prefs();
        if (p != null && id != null) p.edit().putInt("v:" + id, english ? 1 : -1).apply();
    }
    public static int evidence(String id) {
        SharedPreferences p = prefs();
        return p == null || id == null ? 0 : p.getInt("v:" + id, 0);
    }
    public static boolean allows(Video v) {
        if (v == null) return false;
        int mode = mode();
        if (mode == OFF || v.videoId == null) return true;
        int evidence = evidence(v.videoId);
        if (evidence != 0) return evidence > 0;
        if (mode == STRICT) return false;
        String title = v.title;
        if (title == null) return true;
        if (title.matches(".*[\\p{IsCyrillic}\\p{IsArabic}\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}].*")) return false;
        return !FOREIGN.matcher(title).find() || ENGLISH.matcher(title).find();
    }
}
