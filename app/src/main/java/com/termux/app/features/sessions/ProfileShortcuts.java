package com.termux.app.features.sessions;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import com.termux.R;
import com.termux.shared.logger.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Launcher shortcuts that start a session with a {@link TerminalProfile}, shown when the app icon is
 * long pressed (Android 7.1 and later).
 *
 * Shortcuts are published for the profile used by New session first, then for the other profiles
 * in the order of the profiles manager, so they stay in the same place, up to {@link #MAX_SHORTCUTS}
 * and the number of shortcuts the launcher allows next to the app's static ones. They are published
 * again whenever profiles are saved or deleted, and once per process for profiles from before.
 *
 * The shortcuts and the New session tile open {@link ProfileSessionActivity}, which is not exported,
 * with only the id of a profile, so other apps can't use them to start sessions or run commands.
 */
public final class ProfileShortcuts {

    private static final String LOG_TAG = "ProfileShortcuts";

    /** The max number of profile shortcuts. Launchers show about four, the app's static ones first. */
    static final int MAX_SHORTCUTS = 3;

    /** The prefix of the shortcut ids, followed by the {@link TerminalProfile#id}. */
    static final String SHORTCUT_ID_PREFIX = "profile:";

    /** How long a request to start a session waits for the terminal to be shown, in milliseconds. */
    static final long PENDING_SESSION_TIMEOUT = 60_000;

    @Nullable private static ExecutorService sExecutor;
    private static boolean sPublished;

    private ProfileShortcuts() {}

    /**
     * A session the user asked to start from outside the terminal, which is started once
     * TermuxActivity is connected to the service, see {@link ProfilesActivity#startPendingSession}.
     */
    static final class PendingSession {
        /** The id of the profile, or {@code null} to start a session like the New session button. */
        @Nullable final String profileId;
        /** The time of the request, in milliseconds of {@link android.os.SystemClock#elapsedRealtime()}. */
        final long time;

        PendingSession(@Nullable String profileId, long time) {
            this.profileId = profileId;
            this.time = time;
        }

        /** If the request is too old to be started, like if the terminal could not be shown. */
        boolean isExpired(long now) {
            return now < time || now - time > PENDING_SESSION_TIMEOUT;
        }
    }

    /**
     * Get the profiles to publish shortcuts for: the profile with {@code defaultProfileId} first,
     * then the others in the order of {@code profiles}, at most {@code maxCount}.
     */
    @NonNull
    static List<TerminalProfile> selectProfiles(@NonNull List<TerminalProfile> profiles, @Nullable String defaultProfileId, int maxCount) {
        List<TerminalProfile> selected = new ArrayList<>();
        if (maxCount <= 0) return selected;
        TerminalProfile defaultProfile = findProfile(profiles, defaultProfileId);
        if (defaultProfile != null) selected.add(defaultProfile);
        for (TerminalProfile profile : profiles) {
            if (selected.size() >= maxCount) break;
            if (defaultProfile == null || !profile.id.equals(defaultProfile.id)) selected.add(profile);
        }
        return selected;
    }

    /** Get the profile with {@code id} in {@code profiles}, or {@code null} if it does not exist. */
    @Nullable
    static TerminalProfile findProfile(@NonNull List<TerminalProfile> profiles, @Nullable String id) {
        if (id == null) return null;
        for (TerminalProfile profile : profiles) {
            if (profile.id.equals(id)) return profile;
        }
        return null;
    }

    @NonNull
    static String getShortcutId(@NonNull String profileId) {
        return SHORTCUT_ID_PREFIX + profileId;
    }

    /** Get the profile id of a shortcut, or {@code null} if it is not a profile shortcut. */
    @Nullable
    static String getProfileId(@Nullable String shortcutId) {
        if (shortcutId == null || !shortcutId.startsWith(SHORTCUT_ID_PREFIX) || shortcutId.length() == SHORTCUT_ID_PREFIX.length())
            return null;
        return shortcutId.substring(SHORTCUT_ID_PREFIX.length());
    }

    /** Get the label of a shortcut for a profile named {@code name}, which must not be empty. */
    @NonNull
    static String getShortLabel(@NonNull String name, @NonNull String unnamed) {
        String label = name.replaceAll("\\s+", " ").trim();
        return label.isEmpty() ? unnamed : label;
    }



    /** Publish the shortcuts once per process, for profiles saved by a version without shortcuts or restored from a backup. */
    public static void publishOnce(@NonNull Context context) {
        synchronized (ProfileShortcuts.class) {
            if (sPublished) return;
            sPublished = true;
        }
        refresh(context);
    }

    /** Publish the shortcuts in the background, like after a profile was saved or deleted. */
    public static void refresh(@NonNull Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return;
        Context appContext = context.getApplicationContext();
        // Read the profiles here, since they are edited on the main thread.
        List<ShortcutProfile> profiles = getShortcutProfiles(ProfileStore.getProfiles(appContext),
            ProfileStore.getDefaultProfileId(appContext), appContext.getString(R.string.feature_sessions_profile_unnamed));
        execute(() -> Api25.publish(appContext, profiles));
    }

    /** Get the data of the shortcuts of all profiles, in the order of {@link #selectProfiles}. */
    @NonNull
    static List<ShortcutProfile> getShortcutProfiles(@NonNull List<TerminalProfile> profiles, @Nullable String defaultProfileId,
                                                     @NonNull String unnamed) {
        List<ShortcutProfile> shortcutProfiles = new ArrayList<>();
        for (TerminalProfile profile : selectProfiles(profiles, defaultProfileId, Integer.MAX_VALUE))
            shortcutProfiles.add(new ShortcutProfile(profile.id, getShortLabel(profile.name, unnamed)));
        return shortcutProfiles;
    }

    /** Tell the launcher that the shortcut of the profile with {@code profileId} was used, for its predictions. */
    static void reportUsed(@NonNull Context context, @NonNull String profileId) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return;
        Context appContext = context.getApplicationContext();
        execute(() -> Api25.reportUsed(appContext, getShortcutId(profileId)));
    }

    private static void execute(@NonNull Runnable task) {
        ExecutorService executor;
        synchronized (ProfileShortcuts.class) {
            if (sExecutor == null) sExecutor = Executors.newSingleThreadExecutor();
            executor = sExecutor;
        }
        try {
            executor.execute(task);
        } catch (RuntimeException e) {
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to update the profile shortcuts", e);
        }
    }

    /** The data of a shortcut, read from a profile on the main thread. */
    static final class ShortcutProfile {
        @NonNull final String id;
        @NonNull final String label;

        ShortcutProfile(@NonNull String id, @NonNull String label) {
            this.id = id;
            this.label = label;
        }
    }

    @RequiresApi(api = Build.VERSION_CODES.N_MR1)
    static final class Api25 {

        /** @param profiles All profiles, in the order of the shortcuts. */
        static void publish(@NonNull Context context, @NonNull List<ShortcutProfile> profiles) {
            try {
                ShortcutManager manager = context.getSystemService(ShortcutManager.class);
                if (manager == null) return;

                // The static shortcuts of res/xml/shortcuts.xml count towards the limit too.
                int slots = Math.min(MAX_SHORTCUTS, manager.getMaxShortcutCountPerActivity() - manager.getManifestShortcuts().size());

                Map<String, ShortcutInfo> shortcuts = new HashMap<>();
                List<ShortcutInfo> dynamicShortcuts = new ArrayList<>();
                for (int i = 0; i < profiles.size(); i++) {
                    ShortcutInfo shortcut = build(context, profiles.get(i), i);
                    shortcuts.put(shortcut.getId(), shortcut);
                    if (i < slots) dynamicShortcuts.add(shortcut);
                }
                // Also updates the pinned shortcuts with the same ids.
                if (dynamicShortcuts.isEmpty())
                    manager.removeAllDynamicShortcuts();
                else
                    manager.setDynamicShortcuts(dynamicShortcuts);

                // Shortcuts the user pinned to the home screen stay when they are not published
                // anymore: rename them with their profile, and disable those of deleted profiles.
                List<ShortcutInfo> renamed = new ArrayList<>();
                List<String> enabled = new ArrayList<>();
                List<String> deleted = new ArrayList<>();
                for (ShortcutInfo pinned : manager.getPinnedShortcuts()) {
                    if (getProfileId(pinned.getId()) == null) continue;
                    ShortcutInfo shortcut = shortcuts.get(pinned.getId());
                    if (shortcut == null) {
                        if (pinned.isEnabled()) deleted.add(pinned.getId());
                        continue;
                    }
                    if (!pinned.isEnabled()) enabled.add(pinned.getId());
                    if (!dynamicShortcuts.contains(shortcut)) renamed.add(shortcut);
                }
                if (!enabled.isEmpty()) manager.enableShortcuts(enabled);
                if (!renamed.isEmpty()) manager.updateShortcuts(renamed);
                if (!deleted.isEmpty())
                    manager.disableShortcuts(deleted, context.getString(R.string.feature_sessions_shortcut_profile_deleted));
            } catch (RuntimeException e) {
                // IllegalStateException while the user is locked, IllegalArgumentException if
                // the launcher allows fewer shortcuts, or the system service failed.
                Logger.logStackTraceWithMessage(LOG_TAG, "Failed to publish the profile shortcuts", e);
            }
        }

        static void reportUsed(@NonNull Context context, @NonNull String shortcutId) {
            try {
                ShortcutManager manager = context.getSystemService(ShortcutManager.class);
                if (manager != null) manager.reportShortcutUsed(shortcutId);
            } catch (RuntimeException e) {
                Logger.logStackTraceWithMessage(LOG_TAG, "Failed to report the use of a profile shortcut", e);
            }
        }

        @NonNull
        private static ShortcutInfo build(@NonNull Context context, @NonNull ShortcutProfile profile, int rank) {
            return new ShortcutInfo.Builder(context, getShortcutId(profile.id))
                .setShortLabel(profile.label)
                .setLongLabel(context.getString(R.string.feature_sessions_shortcut_long_label, profile.label))
                .setIcon(Icon.createWithResource(context, R.drawable.ic_new_session))
                .setIntent(ProfileSessionActivity.newIntent(context, profile.id))
                .setRank(rank)
                .build();
        }

    }

}
