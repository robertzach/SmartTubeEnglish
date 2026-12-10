package com.liskovsoft.smartyoutubetv2.common.utils;

import android.content.Context;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import java.util.Locale;

public final class EnglishLanguageLock {
    private static volatile boolean unlocked;
    private static long generation;
    private static volatile boolean inferredEnglish;
    private static volatile String videoId;
    public static boolean isUnknown(String language) {
        return language == null || language.trim().isEmpty() || language.equalsIgnoreCase("und") || language.equalsIgnoreCase("unknown") || language.equalsIgnoreCase("original");
    }
    // Parent requested a literal case-insensitive substring match for audio only.
    public static boolean containsEnglishAudioMarker(String text) {
        return text != null && text.toLowerCase(Locale.ROOT).contains("en");
    }
    public static boolean acceptsAudio(String language) {
        return containsEnglishAudioMarker(language) || (inferredEnglish && isUnknown(language));
    }
    public static synchronized long begin(String id) { videoId = id; inferredEnglish = false; return ++generation; }
    public static synchronized boolean confirm(long ticket, String id) {
        if (ticket != generation || !java.util.Objects.equals(videoId, id)) return false;
        inferredEnglish = true; return true;
    }
    public static synchronized boolean current(long ticket) { return ticket == generation; }

    private EnglishLanguageLock() {}

    public static boolean isEnglish(String language) {
        if (language == null) return false;
        String code = language.trim().toLowerCase(Locale.ROOT).replaceAll("[*]+$", "").trim();
        return code.matches("en(g)?($|[-_ .*(].*)") || code.matches("english($|[ (\\-].*)");
    }

    public static boolean isUnlocked() { return unlocked; }

    public static synchronized void reset() {
        unlocked = false;
        inferredEnglish = false;
        videoId = null;
        generation++;
    }

    public static void authorize(Context context, Runnable action) {
        final long requestGeneration;
        synchronized (EnglishLanguageLock.class) {
            requestGeneration = generation;
        }
        String password = GeneralData.instance(context).getMasterPassword();
        if (password == null || password.isEmpty()) {
            MessageHelpers.showMessage(context, "Set a master password in Settings first.");
            return;
        }
        SimpleEditDialog.showPassword(context, "Parent password", null, value -> {
            synchronized (EnglishLanguageLock.class) {
                if (requestGeneration != generation) return true;
                String current = GeneralData.instance(context).getMasterPassword();
                if (current == null || current.isEmpty() || !current.equals(value)) {
                    MessageHelpers.showMessage(context, "Incorrect password");
                    return false;
                }
                unlocked = true;
            }
            action.run();
            return true;
        });
    }
}
