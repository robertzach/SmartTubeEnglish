package com.liskovsoft.smartyoutubetv2.common.utils;

import android.content.Context;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import java.util.Locale;

public final class EnglishLanguageLock {
    private static volatile boolean unlocked;
    private static long generation;

    private EnglishLanguageLock() {}

    public static boolean isEnglish(String language) {
        if (language == null) return false;
        String code = language.trim().toLowerCase(Locale.ROOT);
        return code.matches("en($|[-_ ].*)") || code.matches("english($|[ (\\-].*)");
    }

    public static boolean isUnlocked() { return unlocked; }

    public static synchronized void reset() {
        unlocked = false;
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
