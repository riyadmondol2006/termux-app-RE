package com.termux.app.features.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.termux.terminal.TerminalColorScheme;
import com.termux.terminal.TextStyle;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

public class ThemeManagerLogicTest {

    private static final long MAX_BYTES = TermuxThemeManager.MAX_BACKGROUND_BITMAP_BYTES;

    private static long bytes(int width, int height, int sample) {
        return (long) (width / sample) * (height / sample) * 4;
    }

    @Test
    public void smallImagesAreNotSampled() {
        assertEquals(1, TermuxThemeManager.sampleSize(1080, 2400, 1080, 2400, MAX_BYTES));
        assertEquals(1, TermuxThemeManager.sampleSize(2000, 3000, 1080, 2400, MAX_BYTES));
    }

    @Test
    public void largePhotosFitTheByteBudget() {
        // These were decoded at 108 MB and about 200 MB before, which can't be drawn.
        int[][] images = {{12000, 9000}, {15000, 3500}, {8160, 6120}, {3500, 15000}, {30000, 30000}};
        for (int[] image : images) {
            int sample = TermuxThemeManager.sampleSize(image[0], image[1], 1080, 2400, MAX_BYTES);
            assertTrue(image[0] + "x" + image[1] + " at 1/" + sample, bytes(image[0], image[1], sample) <= MAX_BYTES);
            assertTrue(image[0] / sample <= 2 * 1080 && image[1] / sample <= 2 * 2400);
        }
    }

    @Test
    public void sampleSizeHandlesBadSizes() {
        assertTrue(TermuxThemeManager.sampleSize(100, 100, 0, 0, MAX_BYTES) >= 1);
        assertTrue(TermuxThemeManager.sampleSize(Integer.MAX_VALUE, Integer.MAX_VALUE, 1, 1, MAX_BYTES) <= 1 << 12);
    }

    @Test
    public void editPropertiesKeepsOtherLines() {
        Map<String, String> changes = new LinkedHashMap<>();
        changes.put("terminal-cursor-style", "bar");
        changes.put("terminal-cursor-blink-rate", "530");
        String original = "# my settings\nextra-keys = [['ESC']]\n  terminal-cursor-style : block\nbell-character=ignore\n";
        assertEquals("# my settings\nextra-keys = [['ESC']]\nterminal-cursor-style=bar\nbell-character=ignore\n"
            + "terminal-cursor-blink-rate=530\n", TermuxThemeManager.editProperties(original, changes));
    }

    @Test
    public void editPropertiesReplacesTheLastActiveLineOnly() {
        Map<String, String> changes = new LinkedHashMap<>();
        changes.put("terminal-cursor-style", "underline");
        // The last one wins when the file is loaded, and comments are not settings.
        String original = "terminal-cursor-style=block\n# terminal-cursor-style=bar\nterminal-cursor-style=bar";
        assertEquals("terminal-cursor-style=block\n# terminal-cursor-style=bar\nterminal-cursor-style=underline\n",
            TermuxThemeManager.editProperties(original, changes));
        assertEquals("terminal-cursor-style=underline\n", TermuxThemeManager.editProperties("", changes));
        // A key that only starts with the same text is another setting.
        assertEquals("terminal-cursor-style-x=1\nterminal-cursor-style=underline\n",
            TermuxThemeManager.editProperties("terminal-cursor-style-x=1\n", changes));
    }

    @Test
    public void colorSchemeOfATheme() {
        TermuxTheme theme = BundledThemes.all().get(5);
        TerminalColorScheme scheme = TermuxThemeManager.toColorScheme(theme);
        assertEquals(theme.foreground, scheme.mDefaultColors[TextStyle.COLOR_INDEX_FOREGROUND]);
        assertEquals(theme.background, scheme.mDefaultColors[TextStyle.COLOR_INDEX_BACKGROUND]);
        assertEquals(theme.cursor, scheme.mDefaultColors[TextStyle.COLOR_INDEX_CURSOR]);
        for (int i = 0; i < TermuxTheme.ANSI_COUNT; i++) assertEquals("color" + i, theme.ansi[i], scheme.mDefaultColors[i]);
        // The rest of the 256 color table is the default one.
        TerminalColorScheme defaults = new TerminalColorScheme();
        for (int i = TermuxTheme.ANSI_COUNT; i < 256; i++) assertEquals("color" + i, defaults.mDefaultColors[i], scheme.mDefaultColors[i]);
    }

    @Test
    public void themePropertiesHaveAllColors() {
        TermuxTheme theme = BundledThemes.defaultTheme();
        java.util.Properties properties = theme.toProperties();
        assertEquals(3 + TermuxTheme.ANSI_COUNT, properties.size());
        assertEquals(TermuxTheme.toHex(theme.background), properties.getProperty("background"));
        assertEquals(TermuxTheme.toHex(theme.ansi[15]), properties.getProperty("color15"));
    }

    @Test
    public void savedThemeIdsCanOnlyNameFilesInTheThemesDirectory() {
        assertTrue(TermuxThemeManager.isSavedThemeId("user-my-theme"));
        assertTrue(TermuxThemeManager.isSavedThemeId("re-ocean-imported"));
        assertTrue(TermuxThemeManager.isSavedThemeId("custom-12.3"));
        assertFalse(TermuxThemeManager.isSavedThemeId("../shared_prefs/x"));
        assertFalse(TermuxThemeManager.isSavedThemeId(".."));
        assertFalse(TermuxThemeManager.isSavedThemeId("a/b"));
        assertFalse(TermuxThemeManager.isSavedThemeId("dracula theme"));
        assertFalse(TermuxThemeManager.isSavedThemeId(""));
    }

    @Test
    public void fontHeaders() {
        assertTrue(TermuxTheme.isFontHeader(new byte[]{0, 1, 0, 0}));
        assertTrue(TermuxTheme.isFontHeader("OTTO".getBytes()));
        assertTrue(TermuxTheme.isFontHeader("true".getBytes()));
        assertTrue(TermuxTheme.isFontHeader("ttcf".getBytes()));
        assertFalse(TermuxTheme.isFontHeader("%PDF".getBytes()));
        assertFalse(TermuxTheme.isFontHeader(new byte[]{(byte) 0x89, 'P', 'N', 'G'}));
        assertFalse(TermuxTheme.isFontHeader(new byte[]{0, 1}));
    }
}
