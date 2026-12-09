package com.termux.app.activities;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.widget.EditText;

import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;

import com.termux.R;
import com.termux.app.TermuxActivity;
import com.termux.app.features.sessions.SessionSettingsActivity;
import com.termux.app.fragments.settings.termux.TerminalViewPreferencesFragment;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

@RunWith(RobolectricTestRunner.class)
// Android 9, so the display over other apps permission is not shown, see PermissionsPreferencesFragment.
@Config(sdk = 28)
public class SettingsSearchTest {

    private static final String SAVE_TRANSCRIPTS = SettingsActivity.RootPreferencesFragment.SEARCH_RESULT_KEY_PREFIX + "sessions:save_transcripts";
    private static final String TERMINAL_MARGIN = SettingsActivity.RootPreferencesFragment.SEARCH_RESULT_KEY_PREFIX + "terminal_view:terminal_margin_adjustment";

    private static boolean isVisible(SettingsActivity.RootPreferencesFragment fragment, String key) {
        Preference preference = fragment.findPreference(key);
        return preference != null && preference.isVisible();
    }

    private static SettingsActivity.RootPreferencesFragment getRootFragment(SettingsActivity activity) {
        return (SettingsActivity.RootPreferencesFragment) activity.getSupportFragmentManager().findFragmentById(R.id.settings);
    }

    /** Run the main looper until {@code condition} is met, while the plugins are looked up in the background. */
    private static void waitFor(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 10000;
        while (!condition.getAsBoolean() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertTrue(condition.getAsBoolean());
    }

    /** The keys of the search results shown, in order. */
    private static List<String> searchResultKeys(PreferenceGroup group) {
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < group.getPreferenceCount(); i++) {
            Preference preference = group.getPreference(i);
            if (preference.getKey() != null && preference.getKey().startsWith("settings_search_") && preference.isVisible())
                keys.add(preference.getKey());
            if (preference instanceof PreferenceGroup) keys.addAll(searchResultKeys((PreferenceGroup) preference));
        }
        return keys;
    }

    private static void click(SettingsActivity.RootPreferencesFragment fragment, String key) {
        Preference preference = fragment.findPreference(key);
        assertNotNull(key, preference);
        assertNotNull(key, preference.getOnPreferenceClickListener());
        preference.getOnPreferenceClickListener().onPreferenceClick(preference);
        shadowOf(Looper.getMainLooper()).idle();
    }

    @Test
    public void searchShowsTheRowsOfAMatchingCategoryAndNoEmptyCategories() throws Exception {
        SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        SettingsActivity.RootPreferencesFragment fragment = getRootFragment(activity);
        EditText search = activity.findViewById(R.id.settings_search);

        // Typed before the plugins were looked up in the background, like a query restored after a
        // rotation. It is applied when the lookup finishes.
        search.setText("appearance");
        waitFor(() -> !isVisible(fragment, "cat_terminal"));
        assertFalse(isVisible(fragment, "cat_terminal"));
        assertTrue(isVisible(fragment, "cat_appearance"));
        // The category title matches, so its rows are shown, not only its header.
        assertTrue(isVisible(fragment, "theme_studio"));
        assertTrue(isVisible(fragment, "theme_preview"));

        // No plugin is installed, so the matching category has no rows and is not shown.
        search.setText("plugins");
        assertFalse(isVisible(fragment, "cat_plugins"));
        assertFalse(isVisible(fragment, "termux_api"));

        search.setText("");
        assertTrue(isVisible(fragment, "cat_terminal"));
        assertTrue(isVisible(fragment, "theme_studio"));
        assertTrue(isVisible(fragment, "cat_plugins"));
        assertFalse(isVisible(fragment, "termux_api"));
    }

    @Test
    public void searchFindsTheOptionsOfEveryScreenAndTools() throws Exception {
        SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        SettingsActivity.RootPreferencesFragment fragment = getRootFragment(activity);
        EditText search = activity.findViewById(R.id.settings_search);

        // Found by its key, "save_transcripts", and listed under the title of its screen.
        search.setText("transcript");
        waitFor(() -> isVisible(fragment, SAVE_TRANSCRIPTS));
        Preference saveTranscripts = fragment.findPreference(SAVE_TRANSCRIPTS);
        assertEquals(activity.getString(R.string.feature_sessions_save_transcripts_title), saveTranscripts.getTitle().toString());
        assertEquals(activity.getString(R.string.feature_sessions_save_transcripts_summary), saveTranscripts.getSummary().toString());
        assertEquals(activity.getString(R.string.settings_sessions_title), saveTranscripts.getParent().getTitle().toString());
        assertFalse(isVisible(fragment, "cat_terminal"));

        // Rows of the root settings first, then the options of other screens, then tools.
        search.setText("Cursor");
        List<String> keys = searchResultKeys(fragment.getPreferenceScreen());
        assertTrue(isVisible(fragment, "theme_studio"));
        assertTrue(keys.toString(), keys.contains(SettingsActivity.RootPreferencesFragment.SEARCH_TOOL_KEY_PREFIX + "theme_studio"));
        assertEquals(SettingsActivity.RootPreferencesFragment.SEARCH_TOOLS_KEY, keys.get(0));
        // The tool that opens the settings is not listed in them.
        search.setText("settings");
        assertFalse(searchResultKeys(fragment.getPreferenceScreen()).contains(SettingsActivity.RootPreferencesFragment.SEARCH_TOOL_KEY_PREFIX + "theme_settings"));

        // Several words in any order, case and accents ignored.
        search.setText("ADJUSTMENT márgin");
        assertEquals(List.of(SettingsActivity.RootPreferencesFragment.SEARCH_SCREEN_KEY_PREFIX + "terminal_view", TERMINAL_MARGIN),
            searchResultKeys(fragment.getPreferenceScreen()));

        // Clearing the search restores the root settings, without results.
        search.setText("");
        assertEquals(List.of(), searchResultKeys(fragment.getPreferenceScreen()));
        assertTrue(isVisible(fragment, "cat_terminal"));
        assertFalse(isVisible(fragment, "termux_api"));

        search.setText("no option has this name");
        assertEquals(List.of(SettingsActivity.RootPreferencesFragment.SEARCH_NO_RESULTS_KEY), searchResultKeys(fragment.getPreferenceScreen()));
    }

    @Test
    public void optionsThatAreNotShownAreNotFound() throws Exception {
        SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        SettingsActivity.RootPreferencesFragment fragment = getRootFragment(activity);
        EditText search = activity.findViewById(R.id.settings_search);

        // The log level of the app, not of the plugins, which aren't installed.
        search.setText("log level");
        String appLogLevel = SettingsActivity.RootPreferencesFragment.SEARCH_RESULT_KEY_PREFIX + "debugging:log_level";
        waitFor(() -> isVisible(fragment, appLogLevel));
        assertEquals(List.of(SettingsActivity.RootPreferencesFragment.SEARCH_SCREEN_KEY_PREFIX + "debugging", appLogLevel),
            searchResultKeys(fragment.getPreferenceScreen()));

        // Only shown on Android 10+.
        search.setText("display over other apps");
        assertNull(fragment.findPreference(SettingsActivity.RootPreferencesFragment.SEARCH_RESULT_KEY_PREFIX + "permissions:display_over_other_apps"));
        search.setText("battery optimizations");
        assertTrue(isVisible(fragment, SettingsActivity.RootPreferencesFragment.SEARCH_RESULT_KEY_PREFIX + "permissions:battery_optimizations"));
    }

    @Test
    public void resultsOpenTheirScreenAndBackReturnsToTheResults() throws Exception {
        SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        SettingsActivity.RootPreferencesFragment fragment = getRootFragment(activity);
        EditText search = activity.findViewById(R.id.settings_search);

        search.setText("margin");
        waitFor(() -> isVisible(fragment, TERMINAL_MARGIN));
        click(fragment, TERMINAL_MARGIN);
        assertTrue(activity.getSupportFragmentManager().findFragmentById(R.id.settings) instanceof TerminalViewPreferencesFragment);
        // The search box only works on the root settings.
        assertEquals(View.GONE, search.getVisibility());

        activity.getOnBackPressedDispatcher().onBackPressed();
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(activity.getSupportFragmentManager().findFragmentById(R.id.settings) instanceof SettingsActivity.RootPreferencesFragment);
        assertEquals(View.VISIBLE, search.getVisibility());
        assertEquals("margin", search.getText().toString());
        assertTrue(isVisible(getRootFragment(activity), TERMINAL_MARGIN));

        // The session settings are an activity, which scrolls to the option itself.
        search.setText("transcript");
        click(fragment, SAVE_TRANSCRIPTS);
        Intent intent = shadowOf(activity).getNextStartedActivity();
        assertEquals(SessionSettingsActivity.class.getName(), intent.getComponent().getClassName());
        assertEquals("save_transcripts", intent.getStringExtra(SessionSettingsActivity.EXTRA_SCROLL_TO));

        // Tools are opened in the terminal, like from the Tools list.
        search.setText("cursor");
        click(fragment, SettingsActivity.RootPreferencesFragment.SEARCH_TOOL_KEY_PREFIX + "theme_studio");
        intent = shadowOf(activity).getNextStartedActivity();
        assertEquals(TermuxActivity.class.getName(), intent.getComponent().getClassName());
        assertEquals("theme_studio", intent.getStringExtra(TermuxActivity.EXTRA_OPEN_FEATURE));
    }

    @Test
    public void rotationKeepsTheQueryAndTheResults() throws Exception {
        ActivityController<SettingsActivity> controller = Robolectric.buildActivity(SettingsActivity.class).setup();
        EditText search = controller.get().findViewById(R.id.settings_search);
        search.setText("transcript");
        waitFor(() -> isVisible(getRootFragment(controller.get()), SAVE_TRANSCRIPTS));

        controller.recreate();
        SettingsActivity activity = controller.get();
        assertEquals("transcript", ((EditText) activity.findViewById(R.id.settings_search)).getText().toString());
        waitFor(() -> isVisible(getRootFragment(activity), SAVE_TRANSCRIPTS));
        assertFalse(isVisible(getRootFragment(activity), "cat_terminal"));
    }

    @Test
    public void rotationOnAScreenOpenedFromTheResultsKeepsTheResultsForBack() throws Exception {
        ActivityController<SettingsActivity> controller = Robolectric.buildActivity(SettingsActivity.class).setup();
        ((EditText) controller.get().findViewById(R.id.settings_search)).setText("margin");
        waitFor(() -> isVisible(getRootFragment(controller.get()), TERMINAL_MARGIN));
        click(getRootFragment(controller.get()), TERMINAL_MARGIN);

        controller.recreate();
        SettingsActivity activity = controller.get();
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(activity.getSupportFragmentManager().findFragmentById(R.id.settings) instanceof TerminalViewPreferencesFragment);
        assertEquals(View.GONE, activity.findViewById(R.id.settings_search).getVisibility());

        activity.getOnBackPressedDispatcher().onBackPressed();
        shadowOf(Looper.getMainLooper()).idle();
        waitFor(() -> getRootFragment(activity) != null && isVisible(getRootFragment(activity), TERMINAL_MARGIN));
        // The terminal row matches "margins" in its summary, the packages don't match.
        assertTrue(isVisible(getRootFragment(activity), "settings_terminal"));
        assertFalse(isVisible(getRootFragment(activity), "cat_packages"));
    }

    @Test
    public void everyPreferenceScreenIsSearched() throws Exception {
        SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        SettingsActivity.RootPreferencesFragment fragment = getRootFragment(activity);

        Set<Integer> searched = new HashSet<>();
        Set<String> ids = new HashSet<>();
        for (SettingsSearchScreens.Screen screen : SettingsSearchScreens.SCREENS) {
            searched.add(screen.xml);
            assertTrue("Duplicate screen id " + screen.id, ids.add(screen.id));
            assertNotNull("No row " + screen.rootKey + " in the root settings for " + screen.id, fragment.findPreference(screen.rootKey));
            assertTrue(screen.id, (screen.fragment == null) != (screen.activity == null));
        }
        for (Field field : R.xml.class.getFields()) {
            if (!field.getName().endsWith("_preferences") || field.getName().equals("root_preferences")) continue;
            assertTrue("Add R.xml." + field.getName() + " to SettingsSearchScreens.SCREENS so Settings search finds its options",
                searched.contains(field.getInt(null)));
        }
    }

    @Test
    public void optionsAreReadFromThePreferenceXmls() {
        SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class).setup().get();

        List<String> sessions = new ArrayList<>();
        for (SettingsSearchIndex.Entry entry : SettingsSearchScreens.readEntries(activity, SettingsSearchScreens.getScreen("sessions")))
            sessions.add(entry.key);
        // Not the categories, nor the info text without a title.
        assertEquals(List.of("startup_commands", "manage_profiles", "profile_shortcuts_info", "new_session_tile", "prompt_marks", "restore_sessions", "save_transcripts", "transcript_lines",
            "clear_saved_sessions", "terminal_notifications", "notify_long_commands", "notify_long_commands_seconds",
            "notification_settings"), sessions);

        // Only rows that open other screens, whose options are found themselves.
        assertEquals(List.of(), SettingsSearchScreens.readEntries(activity, SettingsSearchScreens.getScreen("general")));

        // The on and off summaries of switches are searched.
        SettingsSearchIndex index = new SettingsSearchIndex(
            SettingsSearchScreens.readEntries(activity, SettingsSearchScreens.getScreen("debugging")), List.of());
        String offSummary = activity.getString(R.string.termux_crash_report_notifications_enabled_off);
        SettingsSearchIndex.Results results = index.search(SettingsSearchIndex.Query.parse(offSummary), id -> true);
        assertEquals("crash_report_notifications_enabled", results.screens.get(0).entries.get(0).key);
    }

}
