package com.liskovsoft.smartyoutubetv2.common.utils;

import android.content.Context;
import android.content.SharedPreferences;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import java.util.Locale;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class EnglishContentFilter {
    public static final int OFF = 0, PREFER = 1, STRICT = 2;
    private static final Set<String> FOREIGN = new HashSet<>(Arrays.asList(
            "und", "oder", "aber", "nicht", "deutsch", "deutsche", "deutscher", "deutschen",
            "für", "über", "mit", "eine", "einen", "einem", "einer", "ist", "sind",
            "warum", "heute", "morgen", "kinder", "folge", "erklärt", "anleitung", "nachrichten"));
    private static final Set<String> ENGLISH = new HashSet<>(Arrays.asList(
            "the", "and", "with", "how", "what", "why", "your", "you", "this", "that",
            "from", "for", "english", "learn", "kids", "story", "stories", "episode"));

    // Avoid ICU regex properties and flags that differ across Fire OS releases.
    private static boolean foreignScript(int cp) {
        return (cp >= 0x0400 && cp <= 0x052F) || (cp >= 0x2DE0 && cp <= 0x2DFF)
                || (cp >= 0xA640 && cp <= 0xA69F)
                || (cp >= 0x0600 && cp <= 0x06FF) || (cp >= 0x0750 && cp <= 0x077F)
                || (cp >= 0x08A0 && cp <= 0x08FF) || (cp >= 0xFB50 && cp <= 0xFDFF)
                || (cp >= 0xFE70 && cp <= 0xFEFF && cp != 0xFEFF)
                || (cp >= 0x3040 && cp <= 0x30FF) || (cp >= 0x31F0 && cp <= 0x31FF)
                || (cp >= 0xFF66 && cp <= 0xFF9D)
                || (cp >= 0x3400 && cp <= 0x4DBF) || (cp >= 0x4E00 && cp <= 0x9FFF)
                || (cp >= 0xF900 && cp <= 0xFAFF) || (cp >= 0x20000 && cp <= 0x323AF);
    }

    static boolean allowsTitle(String title) {
        if (title == null) return true;
        String lower = title.toLowerCase(Locale.ROOT);
        StringBuilder word = new StringBuilder();
        boolean foreign = false, english = false;
        for (int i = 0; i <= lower.length();) {
            int cp = i == lower.length() ? -1 : lower.codePointAt(i);
            if (foreignScript(cp)) return false;
            if (cp >= 0 && Character.isLetterOrDigit(cp)) {
                word.appendCodePoint(cp);
            } else if (word.length() > 0) {
                String token = word.toString();
                foreign |= FOREIGN.contains(token);
                english |= ENGLISH.contains(token);
                word.setLength(0);
            }
            if (cp < 0) break;
            i += Character.charCount(cp);
        }
        return !foreign || english;
    }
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
        return allowsTitle(v.title);
    }
}
