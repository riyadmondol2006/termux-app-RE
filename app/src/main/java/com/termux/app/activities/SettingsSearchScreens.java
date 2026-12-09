package com.termux.app.activities;

import android.app.Activity;
import android.content.Context;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.content.res.XmlResourceParser;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.annotation.XmlRes;
import androidx.preference.PreferenceFragmentCompat;

import com.termux.R;
import com.termux.app.features.FeatureRegistry;
import com.termux.app.features.TermuxFeature;
import com.termux.app.features.sessions.SessionSettingsActivity;
import com.termux.app.fragments.settings.TermuxAPIPreferencesFragment;
import com.termux.app.fragments.settings.TermuxFloatPreferencesFragment;
import com.termux.app.fragments.settings.TermuxPreferencesFragment;
import com.termux.app.fragments.settings.TermuxTaskerPreferencesFragment;
import com.termux.app.fragments.settings.TermuxWidgetPreferencesFragment;
import com.termux.app.fragments.settings.termux.PermissionsPreferencesFragment;
import com.termux.app.fragments.settings.termux.TerminalIOPreferencesFragment;
import com.termux.app.fragments.settings.termux.TerminalViewPreferencesFragment;
import com.termux.shared.logger.Logger;

import org.xmlpull.v1.XmlPullParser;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

/**
 * The settings screens whose options Settings search finds, and how their options are read.
 *
 * A new preference XML must be added to {@link #SCREENS}, a test checks that none is missing.
 */
final class SettingsSearchScreens {

    private static final String LOG_TAG = "SettingsSearchScreens";

    /** A settings screen, opened from a row of the root settings. */
    static final class Screen {
        @NonNull final String id;
        @XmlRes final int xml;
        @StringRes final int title;
        /** The title of the screen it is opened from, like the plugin of a plugin's debugging screen, or 0. */
        @StringRes final int parentTitle;
        /**
         * The key of the row of the root settings that leads to the screen. The options of the
         * screen are only found while that row is shown, so not for plugins that aren't installed.
         */
        @NonNull final String rootKey;
        @DrawableRes final int icon;
        /** The fragment shown in {@link SettingsActivity}, or null if {@link #activity} is used. */
        @Nullable final Class<? extends PreferenceFragmentCompat> fragment;
        /** The activity started with {@link SessionSettingsActivity#EXTRA_SCROLL_TO} if {@link #fragment} is null. */
        @Nullable final Class<? extends Activity> activity;

        private Screen(@NonNull String id, @XmlRes int xml, @StringRes int title, @StringRes int parentTitle,
                       @NonNull String rootKey, @DrawableRes int icon,
                       @Nullable Class<? extends PreferenceFragmentCompat> fragment,
                       @Nullable Class<? extends Activity> activity) {
            this.id = id;
            this.xml = xml;
            this.title = title;
            this.parentTitle = parentTitle;
            this.rootKey = rootKey;
            this.icon = icon;
            this.fragment = fragment;
            this.activity = activity;
        }

        private static Screen ofFragment(@NonNull String id, @XmlRes int xml, @StringRes int title, @StringRes int parentTitle,
                                         @NonNull String rootKey, @DrawableRes int icon,
                                         @NonNull Class<? extends PreferenceFragmentCompat> fragment) {
            return new Screen(id, xml, title, parentTitle, rootKey, icon, fragment, null);
        }

        /** The title shown above the options found on the screen, like "Termux:API › Debugging". */
        @NonNull
        String getTitle(@NonNull Context context) {
            String title = context.getString(this.title);
            return parentTitle == 0 ? title : context.getString(R.string.settings_search_screen_path, context.getString(parentTitle), title);
        }
    }

    /** All screens except the root settings, which are searched where they are shown. */
    static final List<Screen> SCREENS = Collections.unmodifiableList(Arrays.asList(
        Screen.ofFragment("terminal_view", R.xml.termux_terminal_view_preferences, R.string.feature_theme_settings_terminal, 0,
            "settings_terminal", R.drawable.feature_theme_ic_terminal, TerminalViewPreferencesFragment.class),
        Screen.ofFragment("terminal_io", R.xml.termux_terminal_io_preferences, R.string.feature_theme_settings_keyboard, 0,
            "settings_keyboard", R.drawable.feature_theme_ic_keyboard, TerminalIOPreferencesFragment.class),
        new Screen("sessions", R.xml.feature_sessions_preferences, R.string.settings_sessions_title, 0,
            "open_session_settings", R.drawable.feature_theme_ic_sessions, null, SessionSettingsActivity.class),
        // Only links to the other screens, which are not found as options.
        Screen.ofFragment("general", R.xml.termux_preferences, R.string.settings_general_title, 0,
            "termux", R.drawable.ic_settings, TermuxPreferencesFragment.class),
        Screen.ofFragment("permissions", R.xml.termux_permissions_preferences, R.string.feature_theme_settings_permissions, 0,
            "settings_permissions", R.drawable.feature_theme_ic_shield, PermissionsPreferencesFragment.class),
        Screen.ofFragment("debugging", R.xml.termux_debugging_preferences, R.string.feature_theme_settings_advanced, 0,
            "settings_debugging", R.drawable.feature_theme_ic_bug,
            com.termux.app.fragments.settings.termux.DebuggingPreferencesFragment.class),
        Screen.ofFragment("termux_api", R.xml.termux_api_preferences, R.string.termux_api_preferences_title, 0,
            "termux_api", R.drawable.ic_settings, TermuxAPIPreferencesFragment.class),
        Screen.ofFragment("termux_api_debugging", R.xml.termux_api_debugging_preferences,
            R.string.termux_debugging_preferences_title, R.string.termux_api_preferences_title, "termux_api", R.drawable.ic_settings,
            com.termux.app.fragments.settings.termux_api.DebuggingPreferencesFragment.class),
        Screen.ofFragment("termux_float", R.xml.termux_float_preferences, R.string.termux_float_preferences_title, 0,
            "termux_float", R.drawable.ic_settings, TermuxFloatPreferencesFragment.class),
        Screen.ofFragment("termux_float_debugging", R.xml.termux_float_debugging_preferences,
            R.string.termux_debugging_preferences_title, R.string.termux_float_preferences_title, "termux_float", R.drawable.ic_settings,
            com.termux.app.fragments.settings.termux_float.DebuggingPreferencesFragment.class),
        Screen.ofFragment("termux_tasker", R.xml.termux_tasker_preferences, R.string.termux_tasker_preferences_title, 0,
            "termux_tasker", R.drawable.ic_settings, TermuxTaskerPreferencesFragment.class),
        Screen.ofFragment("termux_tasker_debugging", R.xml.termux_tasker_debugging_preferences,
            R.string.termux_debugging_preferences_title, R.string.termux_tasker_preferences_title, "termux_tasker", R.drawable.ic_settings,
            com.termux.app.fragments.settings.termux_tasker.DebuggingPreferencesFragment.class),
        Screen.ofFragment("termux_widget", R.xml.termux_widget_preferences, R.string.termux_widget_preferences_title, 0,
            "termux_widget", R.drawable.ic_settings, TermuxWidgetPreferencesFragment.class),
        Screen.ofFragment("termux_widget_debugging", R.xml.termux_widget_debugging_preferences,
            R.string.termux_debugging_preferences_title, R.string.termux_widget_preferences_title, "termux_widget", R.drawable.ic_settings,
            com.termux.app.fragments.settings.termux_widget.DebuggingPreferencesFragment.class)
    ));

    /** Tools not listed in the results, because they open the settings themselves. */
    private static final List<String> EXCLUDED_TOOLS = Collections.singletonList("theme_settings");

    private SettingsSearchScreens() {}

    @Nullable
    static Screen getScreen(@Nullable String id) {
        for (Screen screen : SCREENS) {
            if (screen.id.equals(id)) return screen;
        }
        return null;
    }

    /** Read the options of all screens and the tools. Slow, so not on the main thread. */
    @NonNull
    static SettingsSearchIndex buildIndex(@NonNull Context context) {
        List<SettingsSearchIndex.Entry> entries = new ArrayList<>();
        for (Screen screen : SCREENS) entries.addAll(readEntries(context, screen));

        List<SettingsSearchIndex.Tool> tools = new ArrayList<>();
        for (TermuxFeature feature : FeatureRegistry.getFeatures()) {
            if (EXCLUDED_TOOLS.contains(feature.getId())) continue;
            try {
                tools.add(new SettingsSearchIndex.Tool(feature.getId(), context.getString(feature.getTitle()),
                    context.getString(feature.getSummary()), feature.getIcon()));
            } catch (Resources.NotFoundException e) {
                Logger.logStackTraceWithMessage(LOG_TAG, "Failed to read the tool " + feature.getId(), e);
            }
        }
        return new SettingsSearchIndex(entries, tools);
    }

    /**
     * Read the options of {@code screen} from its preference XML. Categories are not options, and
     * neither are rows that only open another screen, since that screen's options are found
     * themselves. Options without a key or a title are left out too.
     */
    @NonNull
    static List<SettingsSearchIndex.Entry> readEntries(@NonNull Context context, @NonNull Screen screen) {
        List<SettingsSearchIndex.Entry> entries = new ArrayList<>();
        Resources resources = context.getResources();
        String screenTitle = screen.getTitle(context);
        // The categories the parser is in, innermost first.
        Deque<Group> groups = new ArrayDeque<>();
        XmlResourceParser parser = null;
        try {
            parser = resources.getXml(screen.xml);
            int event;
            while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.END_TAG && isGroup(parser.getName())) {
                    if (!groups.isEmpty()) groups.pop();
                    continue;
                }
                if (event != XmlPullParser.START_TAG) continue;

                TypedArray a = resources.obtainAttributes(parser, androidx.preference.R.styleable.Preference);
                String key = getString(a, androidx.preference.R.styleable.Preference_key, androidx.preference.R.styleable.Preference_android_key);
                String title = getString(a, androidx.preference.R.styleable.Preference_title, androidx.preference.R.styleable.Preference_android_title);
                String summary = getString(a, androidx.preference.R.styleable.Preference_summary, androidx.preference.R.styleable.Preference_android_summary);
                String fragment = getString(a, androidx.preference.R.styleable.Preference_fragment, androidx.preference.R.styleable.Preference_android_fragment);
                boolean visible = a.getBoolean(androidx.preference.R.styleable.Preference_isPreferenceVisible, true);
                a.recycle();

                if (isGroup(parser.getName())) {
                    groups.push(new Group(title, visible));
                    continue;
                }
                if (key == null || title == null || fragment != null) continue;

                // The summaries of a switch or check box when it is on and off.
                TypedArray s = resources.obtainAttributes(parser, androidx.preference.R.styleable.SwitchPreferenceCompat);
                String summaryOn = getString(s, androidx.preference.R.styleable.SwitchPreferenceCompat_summaryOn, androidx.preference.R.styleable.SwitchPreferenceCompat_android_summaryOn);
                String summaryOff = getString(s, androidx.preference.R.styleable.SwitchPreferenceCompat_summaryOff, androidx.preference.R.styleable.SwitchPreferenceCompat_android_summaryOff);
                s.recycle();

                // Where the option is: the titles of the screen and of its categories.
                StringBuilder where = new StringBuilder(screenTitle);
                boolean hidden = !visible || isHiddenAtRuntime(screen, key);
                for (Group group : groups) {
                    if (group.title != null) where.append('\n').append(group.title);
                    hidden |= !group.visible;
                }
                entries.add(new SettingsSearchIndex.Entry(screen.id, key, title, summary,
                    join(summaryOn, summaryOff), where.toString(), hidden));
            }
        } catch (Exception e) {
            // Rather find nothing on the screen than crash Settings.
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to read the options of the " + screen.id + " settings", e);
        } finally {
            if (parser != null) parser.close();
        }
        return entries;
    }

    /** Whether an option is hidden by the code of its screen, like options for newer Android versions. */
    private static boolean isHiddenAtRuntime(@NonNull Screen screen, @NonNull String key) {
        if (screen.fragment == PermissionsPreferencesFragment.class)
            return !PermissionsPreferencesFragment.isPreferenceShown(key);
        return false;
    }

    private static final class Group {
        @Nullable final String title;
        final boolean visible;

        Group(@Nullable String title, boolean visible) {
            this.title = title;
            this.visible = visible;
        }
    }

    private static boolean isGroup(@Nullable String tag) {
        return tag != null && (tag.endsWith("PreferenceCategory") || tag.endsWith("PreferenceScreen"));
    }

    @Nullable
    private static String getString(@NonNull TypedArray a, int index, int fallbackIndex) {
        CharSequence text = a.getText(index);
        if (text == null) text = a.getText(fallbackIndex);
        return text == null ? null : text.toString();
    }

    @Nullable
    private static String join(@Nullable String a, @Nullable String b) {
        if (a == null) return b;
        if (b == null) return a;
        return a + "\n" + b;
    }

}
