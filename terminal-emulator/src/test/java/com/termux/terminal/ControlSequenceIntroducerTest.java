package com.termux.terminal;

import java.util.List;

/** "\033[" is the Control Sequence Introducer char sequence (CSI). */
public class ControlSequenceIntroducerTest extends TerminalTestCase {

	/** CSI Ps P Scroll down Ps lines (default = 1) (SD). */
	public void testCsiT() {
		withTerminalSized(4, 6).enterString("1\r\n2\r\n3\r\nhi\033[2Tyo\r\nA\r\nB").assertLinesAre("    ", "    ", "1   ", "2 yo", "A   ",
				"Bi  ");
		// Default value (1):
		withTerminalSized(4, 6).enterString("1\r\n2\r\n3\r\nhi\033[Tyo\r\nA\r\nB").assertLinesAre("    ", "1   ", "2   ", "3 yo", "Ai  ",
				"B   ");
	}

	/** CSI Ps S Scroll up Ps lines (default = 1) (SU). */
	public void testCsiS() {
		// The behaviour here is a bit inconsistent between terminals - this is how the OS X Terminal.app does it:
		withTerminalSized(3, 4).enterString("1\r\n2\r\n3\r\nhi\033[2Sy").assertLinesAre("3  ", "hi ", "   ", "  y");
		// Default value (1):
		withTerminalSized(3, 4).enterString("1\r\n2\r\n3\r\nhi\033[Sy").assertLinesAre("2  ", "3  ", "hi ", "  y");
	}

	/** CSI Ps X  Erase Ps Character(s) (default = 1) (ECH). */
	public void testCsiX() {
		// See https://code.google.com/p/chromium/issues/detail?id=212712 where test was extraced from.
		withTerminalSized(13, 2).enterString("abcdefghijkl\b\b\b\b\b\033[X").assertLinesAre("abcdefg ijkl ", "             ");
		withTerminalSized(13, 2).enterString("abcdefghijkl\b\b\b\b\b\033[1X").assertLinesAre("abcdefg ijkl ", "             ");
		withTerminalSized(13, 2).enterString("abcdefghijkl\b\b\b\b\b\033[2X").assertLinesAre("abcdefg  jkl ", "             ");
		withTerminalSized(13, 2).enterString("abcdefghijkl\b\b\b\b\b\033[20X").assertLinesAre("abcdefg      ", "             ");
	}

	/** CSI Pm m  Set SGR parameter(s) from semicolon-separated list Pm. */
	public void testCsiSGRParameters() {
		// Set more parameters (19) than supported (16).  Additional parameters should be silently consumed.
		withTerminalSized(3, 2).enterString("\033[0;38;2;255;255;255;48;2;0;0;0;1;2;3;4;5;7;8;9mabc").assertLinesAre("abc", "   ");
	}

	/** CSI Ps b  Repeat the preceding graphic character Ps times (REP). */
	public void testRepeat() {
		withTerminalSized(3, 2).enterString("a\033[b").assertLinesAre("aa ", "   ");
		withTerminalSized(3, 2).enterString("a\033[2b").assertLinesAre("aaa", "   ");
		// When no char has been output we ignore REP:
		withTerminalSized(3, 2).enterString("\033[b").assertLinesAre("   ", "   ");
		// This shows that REP outputs the last emitted code point and not the one relative to the
		// current cursor position:
		withTerminalSized(5, 2).enterString("abcde\033[2G\033[2b\n").assertLinesAre("aeede", "     ");
	}

	/** CSI 3 J  Clear scrollback (xterm, libvte; non-standard). */
	public void testCsi3J() {
		withTerminalSized(3, 2).enterString("a\r\nb\r\nc\r\nd");
		assertEquals("a\nb\nc\nd", mTerminal.getScreen().getTranscriptText());
		enterString("\033[3J");
		assertEquals("c\nd", mTerminal.getScreen().getTranscriptText());

		withTerminalSized(3, 2).enterString("Lorem_ipsum");
		assertEquals("Lorem_ipsum", mTerminal.getScreen().getTranscriptText());
		enterString("\033[3J");
		assertEquals("ipsum", mTerminal.getScreen().getTranscriptText());

		withTerminalSized(3, 2).enterString("w\r\nx\r\ny\r\nz\033[?1049h\033[3J\033[?1049l");
		assertEquals("y\nz", mTerminal.getScreen().getTranscriptText());
	}

    public void testReportPixelSize() {
        int columns = 3;
        int rows = 3;
        withTerminalSized(columns, rows);
        int cellWidth = TerminalTest.INITIAL_CELL_WIDTH_PIXELS;
        int cellHeight = TerminalTest.INITIAL_CELL_HEIGHT_PIXELS;
        assertEnteringStringGivesResponse("\033[14t", "\033[4;" + (rows*cellHeight) + ";" + (columns*cellWidth) + "t");
        assertEnteringStringGivesResponse("\033[16t", "\033[6;" + cellHeight + ";" + cellWidth + "t");
        columns = 23;
        rows = 33;
        resize(columns, rows);
        assertEnteringStringGivesResponse("\033[14t", "\033[4;" + (rows*cellHeight) + ";" + (columns*cellWidth) + "t");
        assertEnteringStringGivesResponse("\033[16t", "\033[6;" + cellHeight + ";" + cellWidth + "t");
        cellWidth = 8;
        cellHeight = 18;
        mTerminal.resize(columns, rows, cellWidth, cellHeight);
        assertEnteringStringGivesResponse("\033[14t", "\033[4;" + (rows*cellHeight) + ";" + (columns*cellWidth) + "t");
        assertEnteringStringGivesResponse("\033[16t", "\033[6;" + cellHeight + ";" + cellWidth + "t");
    }

    /**
     * See <a href="https://sw.kovidgoyal.net/kitty/underlines/">Colored and styled underlines</a>:
     *
     * <pre>
     *  <ESC>[4:0m  # no underline
     *  <ESC>[4:1m  # straight underline
     *  <ESC>[4:2m  # double underline
     *  <ESC>[4:3m  # curly underline
     *  <ESC>[4:4m  # dotted underline
     *  <ESC>[4:5m  # dashed underline
     *  <ESC>[4m    # straight underline (for backwards compat)
     *  <ESC>[24m   # no underline (for backwards compat)
     * </pre>
     * <p>
     * We currently parse the variants, but map them to normal/no underlines as appropriate
     */
    public void testUnderlineVariants() {
        for (String suffix : List.of("", ":1", ":2", ":3", ":4", ":5")) {
            for (String stop : List.of("24", "4:0")) {
                withTerminalSized(3, 3);
                enterString("\033[4" + suffix + "m").assertLinesAre("   ", "   ", "   ");
                assertEquals(TextStyle.CHARACTER_ATTRIBUTE_UNDERLINE, mTerminal.mEffect);
                enterString("\033[4;1m").assertLinesAre("   ", "   ", "   ");
                assertEquals(TextStyle.CHARACTER_ATTRIBUTE_BOLD | TextStyle.CHARACTER_ATTRIBUTE_UNDERLINE, mTerminal.mEffect);
                enterString("\033[" + stop + "m").assertLinesAre("   ", "   ", "   ");
                assertEquals(TextStyle.CHARACTER_ATTRIBUTE_BOLD, mTerminal.mEffect);
            }
        }
    }

    public void testManyParameters() {
        StringBuilder b = new StringBuilder("\033[");
        for (int i = 0; i < 30; i++) {
            b.append("0;");
        }
        b.append("4:2");
        // This clearing of underline should be ignored as the parameters pass the threshold for too many parameters:
        b.append("4:0m");
        withTerminalSized(3, 3)
            .enterString(b.toString())
            .assertLinesAre("   ", "   ", "   ");
        assertEquals(TextStyle.CHARACTER_ATTRIBUTE_UNDERLINE, mTerminal.mEffect);
    }

	/** The progressive enhancement of the kitty keyboard protocol: https://sw.kovidgoyal.net/kitty/keyboard-protocol/ */
	public void testKeyboardFlags() {
		withTerminalSized(10, 3);
		assertEnteringStringGivesResponse("\033[?u", "\033[?0u");
		assertEquals(0, mTerminal.getKeyboardFlags());

		// Push.
		assertEnteringStringGivesResponse("\033[>1u\033[?u", "\033[?1u");
		assertEquals(KeyHandler.KEYBOARD_FLAG_DISAMBIGUATE, mTerminal.getKeyboardFlags());
		// Only the supported flag is kept.
		assertEnteringStringGivesResponse("\033[>31u\033[?u", "\033[?1u");
		assertEnteringStringGivesResponse("\033[>2u\033[?u", "\033[?0u");
		assertEnteringStringGivesResponse("\033[>u\033[?u", "\033[?0u");

		// Pop: one by default, back to the flags pushed before.
		assertEnteringStringGivesResponse("\033[<u\033[?u", "\033[?0u");
		assertEnteringStringGivesResponse("\033[<1u\033[?u", "\033[?1u");
		assertEnteringStringGivesResponse("\033[<2u\033[?u", "\033[?0u");
		// Popping more than the stack has empties it.
		assertEnteringStringGivesResponse("\033[>1u\033[<5u\033[?u", "\033[?0u");
		assertEnteringStringGivesResponse("\033[<u\033[?u", "\033[?0u");

		// Set: replace by default, or set or reset the given bits.
		assertEnteringStringGivesResponse("\033[=1u\033[?u", "\033[?1u");
		assertEnteringStringGivesResponse("\033[=1;3u\033[?u", "\033[?0u");
		assertEnteringStringGivesResponse("\033[=1;2u\033[?u", "\033[?1u");
		assertEnteringStringGivesResponse("\033[=0;2u\033[?u", "\033[?1u");
		assertEnteringStringGivesResponse("\033[=0;1u\033[?u", "\033[?0u");
		assertEnteringStringGivesResponse("\033[=1;4u\033[?u", "\033[?0u");
		// A pop that empties the stack resets the flags that were set without a push.
		assertEnteringStringGivesResponse("\033[=1u\033[<u\033[?u", "\033[?0u");
		// Set changes the pushed entry, which a pop removes.
		assertEnteringStringGivesResponse("\033[>0u\033[=1u\033[?u", "\033[?1u");
		assertEnteringStringGivesResponse("\033[<u\033[?u", "\033[?0u");

		// The text is not changed.
		assertLinesAre("          ", "          ", "          ");
	}

	public void testKeyboardFlagsStackIsLimited() {
		withTerminalSized(10, 3);
		enterString("\033[>0u");
		for (int i = 0; i < 16; i++) enterString("\033[>1u");
		// The first push was evicted, so after popping all but one, a pushed 1 is left.
		for (int i = 0; i < 15; i++) enterString("\033[<u");
		assertEnteringStringGivesResponse("\033[?u", "\033[?1u");
		enterString("\033[<u");
		assertEnteringStringGivesResponse("\033[?u", "\033[?0u");
	}

	public void testKeyboardFlagsOfScreensAreSeparate() {
		withTerminalSized(10, 3);
		enterString("\033[>1u");
		// The alternate screen has its own flags.
		assertEnteringStringGivesResponse("\033[?1049h\033[?u", "\033[?0u");
		assertEnteringStringGivesResponse("\033[>1u\033[?u", "\033[?1u");
		assertEnteringStringGivesResponse("\033[?1049l\033[?u", "\033[?1u");
		// The alternate screen starts without flags, also if a program did not pop them.
		assertEnteringStringGivesResponse("\033[?1049h\033[?u", "\033[?0u");
		assertEnteringStringGivesResponse("\033[?1049l\033[?u", "\033[?1u");
		assertEnteringStringGivesResponse("\033[<u\033[?u", "\033[?0u");
	}

	public void testKeyboardFlagsAreReset() {
		withTerminalSized(10, 3);
		// Reset to initial state.
		assertEnteringStringGivesResponse("\033[>1u\033c\033[?u", "\033[?0u");
		// Soft reset.
		assertEnteringStringGivesResponse("\033[>1u\033[!p\033[?u", "\033[?0u");
		// When the program of the session ended.
		enterString("\033[>1u\033[?1049h\033[>1u");
		mTerminal.resetKeyboardFlags();
		assertEquals(0, mTerminal.getKeyboardFlags());
		assertEnteringStringGivesResponse("\033[?1049l\033[?u", "\033[?0u");
	}

	public void testOtherSequencesWithLessThanAndEqualsAreIgnored() {
		withTerminalSized(10, 3);
		assertEnteringStringGivesResponse("\033[<0;1;2M\033[<0;1;2m\033[=c\033[=1;2;3x\033[<1 q\033[?5u", "");
		enterString("ab");
		assertLinesAre("ab        ", "          ", "          ");
		assertEquals(0, mTerminal.getKeyboardFlags());
	}

}
