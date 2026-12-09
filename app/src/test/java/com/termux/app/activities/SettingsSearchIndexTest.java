package com.termux.app.activities;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class SettingsSearchIndexTest {

    private static SettingsSearchIndex.Entry entry(String screen, String key, String title, String summary) {
        return new SettingsSearchIndex.Entry(screen, key, title, summary, null, screen, false);
    }

    private static final List<SettingsSearchIndex.Entry> ENTRIES = Arrays.asList(
        entry("permissions", "storage", "Storage", "Allow access to shared storage, like the Downloads folder"),
        entry("sessions", "restore_sessions", "Restore sessions", "Reopen the sessions of the last time"),
        entry("sessions", "save_transcripts", "Save terminal history", "Also save the last lines of each session"),
        entry("sessions", "transcript_lines", "Lines of history to save", null),
        entry("sessions", "notify_long_commands_seconds", "Minimum duration", null),
        entry("terminal_view", "terminal_margin_adjustment", "Terminal Margin Adjustment", null),
        new SettingsSearchIndex.Entry("terminal_io", "soft_keyboard_enabled", "Soft Keyboard Enabled", null,
            "Soft keyboard will be enabled.\nSoft keyboard will be disabled.", "Keyboard", false),
        new SettingsSearchIndex.Entry("permissions", "display_over_other_apps", "Display over other apps", null,
            null, "Permissions", true),
        entry("debugging", "log_level", "Log Level", null),
        entry("termux_api_debugging", "log_level", "Log Level", null),
        entry("other", "resume", "Résumé", "Café history"),
        entry("downloads", "download_folder", "Folder for downloads", null));

    private static final List<SettingsSearchIndex.Tool> TOOLS = Arrays.asList(
        new SettingsSearchIndex.Tool("theme_studio", "Theme Studio", "Bundled and custom terminal themes, fonts, cursor and background", 0),
        new SettingsSearchIndex.Tool("terminal_search", "Terminal search", "Find text in the terminal history", 0),
        new SettingsSearchIndex.Tool("command_history", "Command history", "Search shell history", 0));

    private static final SettingsSearchIndex INDEX = new SettingsSearchIndex(ENTRIES, TOOLS);

    private static SettingsSearchIndex.Results search(String query) {
        return INDEX.search(SettingsSearchIndex.Query.parse(query), screen -> !screen.equals("termux_api_debugging"));
    }

    /** The found options as "screen/key", in the order they are shown. */
    private static List<String> found(String query) {
        List<String> found = new ArrayList<>();
        for (SettingsSearchIndex.ScreenResult screen : search(query).screens) {
            for (SettingsSearchIndex.Entry entry : screen.entries) {
                assertEquals(screen.screenId, entry.screenId);
                found.add(entry.toString());
            }
        }
        return found;
    }

    private static List<String> tools(String query) {
        List<String> tools = new ArrayList<>();
        for (SettingsSearchIndex.Tool tool : search(query).tools) tools.add(tool.id);
        return tools;
    }

    @Test
    public void anEmptyQueryFindsNothing() {
        assertTrue(search("").isEmpty());
        assertTrue(search("   ").isEmpty());
        assertTrue(SettingsSearchIndex.Query.parse(" \t").isEmpty());
    }

    @Test
    public void findsOptionsByTheirKey() {
        // Neither title nor summary say "transcript", the keys do.
        assertEquals(Arrays.asList("sessions/save_transcripts", "sessions/transcript_lines"), found("transcript"));
    }

    @Test
    public void ignoresCaseAndAccents() {
        assertEquals(Collections.singletonList("terminal_view/terminal_margin_adjustment"), found("MARGIN"));
        assertEquals(Collections.singletonList("other/resume"), found("resume"));
        assertEquals(Collections.singletonList("other/resume"), found("RÉSUMÉ"));
        assertEquals(Collections.singletonList("other/resume"), found("cafe"));
    }

    @Test
    public void everyWordMustMatchInAnyOrder() {
        assertEquals(Collections.singletonList("sessions/save_transcripts"), found("history save terminal"));
        assertEquals(Collections.emptyList(), found("margin keyboard"));
        assertEquals(Collections.singletonList("terminal_io/soft_keyboard_enabled"), found("disabled KEYBOARD"));
        // "sessions" is only where the option is, it narrows the results down.
        assertEquals(Collections.singletonList("sessions/notify_long_commands_seconds"), found("minimum sessions"));
    }

    @Test
    public void aWordFoundOnlyInTheCategoryFindsNothing() {
        assertEquals(Collections.emptyList(), found("permissions"));
        assertEquals(Collections.emptyList(), found("keyboard enabled permissions"));
    }

    @Test
    public void titleMatchesComeBeforeSummaryMatches() {
        // "lines" is in the summary of save_transcripts and in the title of transcript_lines.
        assertEquals(Arrays.asList("sessions/transcript_lines", "sessions/save_transcripts"), found("lines"));
        // The title of restore_sessions, the summary of save_transcripts and only where the others are.
        assertEquals(Arrays.asList("sessions/restore_sessions", "sessions/save_transcripts"), found("session"));
    }

    @Test
    public void screensWithTheBestMatchComeFirst() {
        // The title of the option on the downloads screen matches, the summary of the permissions one.
        List<SettingsSearchIndex.ScreenResult> screens = search("folder").screens;
        assertEquals(2, screens.size());
        assertEquals("downloads", screens.get(0).screenId);
        assertEquals("permissions", screens.get(1).screenId);
        // Otherwise in the order of the screens.
        assertEquals(Arrays.asList("sessions/save_transcripts", "sessions/transcript_lines", "other/resume"), found("history"));
    }

    @Test
    public void hiddenOptionsAndScreensAreNotFound() {
        // Hidden on its screen, like an option for newer Android versions.
        assertEquals(Collections.emptyList(), found("display over"));
        // The screen of a plugin that is not installed.
        assertEquals(Collections.singletonList("debugging/log_level"), found("log level"));
    }

    @Test
    public void searchesTheOnAndOffSummariesOfSwitches() {
        assertEquals(Collections.singletonList("terminal_io/soft_keyboard_enabled"), found("disabled"));
    }

    @Test
    public void findsTools() {
        assertEquals(Collections.singletonList("theme_studio"), tools("cursor"));
        // The title match first, then the summary match.
        assertEquals(Arrays.asList("command_history", "terminal_search"), tools("history"));
        assertEquals(Arrays.asList("terminal_search", "theme_studio"), tools("terminal"));
        assertEquals(Collections.emptyList(), tools("margin"));
    }

    @Test
    public void toolsAreFoundWithTheOptions() {
        SettingsSearchIndex.Results results = search("history");
        assertEquals(3, results.screens.get(0).entries.size() + results.screens.get(1).entries.size());
        assertEquals(2, results.tools.size());
        assertFalse(results.isEmpty());
        // Only tools.
        results = search("cursor");
        assertTrue(results.screens.isEmpty());
        assertEquals(1, results.tools.size());
        assertFalse(results.isEmpty());
        assertTrue(search("nothing matches this").isEmpty());
    }

    @Test
    public void queryMatchesAnyOfSeveralTexts() {
        SettingsSearchIndex.Query query = SettingsSearchIndex.Query.parse("check  UPDATES");
        assertTrue(query.matchesAny("Check for updates now", null));
        assertTrue(query.matchesAny("Updates", "Check automatically"));
        assertFalse(query.matchesAny("Check for", null));
        assertFalse(SettingsSearchIndex.Query.parse("").matchesAny("anything"));
        assertEquals(SettingsSearchIndex.Query.parse("Check updates"), SettingsSearchIndex.Query.parse(" check   updates "));
    }

}
