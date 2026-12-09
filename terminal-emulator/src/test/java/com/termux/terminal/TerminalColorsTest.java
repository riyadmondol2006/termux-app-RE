package com.termux.terminal;

import java.util.Properties;

/** The colors of a session with its own color scheme, see {@link TerminalColors#setColorScheme}. */
public class TerminalColorsTest extends TerminalTestCase {

    private static TerminalColorScheme scheme(int foreground, int background, int color1) {
        Properties properties = new Properties();
        properties.setProperty("foreground", String.format("#%06x", foreground & 0xFFFFFF));
        properties.setProperty("background", String.format("#%06x", background & 0xFFFFFF));
        properties.setProperty("cursor", "#ff0000");
        properties.setProperty("color1", String.format("#%06x", color1 & 0xFFFFFF));
        TerminalColorScheme scheme = new TerminalColorScheme();
        scheme.updateWith(properties);
        return scheme;
    }

    private void assertSchemeColors(TerminalColorScheme scheme) {
        for (int i = 0; i < TextStyle.NUM_INDEXED_COLORS; i++)
            assertEquals("index=" + i, scheme.mDefaultColors[i], mTerminal.mColors.mCurrentColors[i]);
    }

    public void testSessionSchemeIsUsed() {
        withTerminalSized(5, 5);
        TerminalColorScheme scheme = scheme(0xFF112233, 0xFF445566, 0xFF778899);
        mTerminal.mColors.setColorScheme(scheme);
        assertSame(scheme, mTerminal.mColors.getColorScheme());
        assertSchemeColors(scheme);
        assertEquals(0xFF445566, mTerminal.mColors.mCurrentColors[TextStyle.COLOR_INDEX_BACKGROUND]);
        // The 256 color table that the scheme does not set stays the default one.
        assertEquals(TerminalColors.COLOR_SCHEME.mDefaultColors[100], mTerminal.mColors.mCurrentColors[100]);
    }

    public void testResetsGoBackToTheSessionScheme() {
        withTerminalSized(5, 5);
        TerminalColorScheme scheme = scheme(0xFF112233, 0xFF445566, 0xFF778899);
        mTerminal.mColors.setColorScheme(scheme);

        // OSC 104 without parameters resets all colors.
        enterString("\033]4;1;#00ff00\007\033]11;#ffffff\007");
        assertEquals(0xFF00FF00, mTerminal.mColors.mCurrentColors[1]);
        enterString("\033]104\007");
        assertSchemeColors(scheme);

        // OSC 104 with a color, and OSC 110 and 111 for the foreground and background.
        enterString("\033]4;1;#00ff00\007\033]104;1\007");
        assertEquals(0xFF778899, mTerminal.mColors.mCurrentColors[1]);
        enterString("\033]10;#00ff00\007\033]11;#00ff00\007\033]110\007\033]111\007");
        assertSchemeColors(scheme);

        // A full reset (RIS), like the reset command.
        enterString("\033]4;1;#00ff00\007\033c");
        assertSchemeColors(scheme);
        mTerminal.reset();
        assertSchemeColors(scheme);
    }

    public void testRemovingTheSessionSchemeUsesTheGlobalOne() {
        withTerminalSized(5, 5);
        mTerminal.mColors.setColorScheme(scheme(0xFF112233, 0xFF445566, 0xFF778899));
        mTerminal.mColors.setColorScheme(null);
        assertNull(mTerminal.mColors.getColorScheme());
        assertSchemeColors(TerminalColors.COLOR_SCHEME);
    }

}
