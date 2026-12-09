package com.termux.app.features.terminal.clipboard;

import android.content.Context;

import androidx.annotation.NonNull;

/** The setting of the paste guard, stored in its own private preferences. On by default. */
public final class PasteGuardPreferences {

    static final String PREFERENCES_NAME = "feature_terminal_paste_guard";
    static final String KEY_ENABLED = "enabled";

    /** The key of the switch in the terminal input settings. */
    public static final String SETTINGS_KEY_ENABLED = "paste_guard_enabled";

    private PasteGuardPreferences() {}

    /** Whether to ask before pasting text that could run commands. */
    public static boolean isEnabled(@NonNull Context context) {
        return context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true);
    }

    public static void setEnabled(@NonNull Context context, boolean enabled) {
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

}
