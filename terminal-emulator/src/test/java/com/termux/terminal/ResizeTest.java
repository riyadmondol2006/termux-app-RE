package com.termux.terminal;

public class ResizeTest extends TerminalTestCase {

	public void testResizeWhenHasHistory() {
		final int cols = 3;
		withTerminalSized(cols, 3).enterString("111222333444555666777888999").assertCursorAt(2, 2).assertLinesAre("777", "888", "999");
		resize(cols, 5).assertCursorAt(4, 2).assertLinesAre("555", "666", "777", "888", "999");
		resize(cols, 3).assertCursorAt(2, 2).assertLinesAre("777", "888", "999");
	}

	private int countAllocatedRows() {
		int allocatedRows = 0;
		for (TerminalRow row : mTerminal.getScreen().mLines)
			if (row != null) allocatedRows++;
		return allocatedRows;
	}

	/** Resizing should not allocate all the rows of a large transcript (termux/termux-app#3541). */
	public void testResizeDoesNotAllocateWholeTranscript() {
		final int transcriptRows = TerminalEmulator.TERMINAL_TRANSCRIPT_ROWS_MAX;
		mTerminal = new TerminalEmulator(mOutput, 4, 5, INITIAL_CELL_WIDTH_PIXELS, INITIAL_CELL_HEIGHT_PIXELS, transcriptRows, null);
		assertEquals(transcriptRows, mTerminal.getScreen().mTotalRows);
		enterString("1\r\n2\r\n3\r\n4\r\n5\r\n6\r\n7").assertLinesAre("3   ", "4   ", "5   ", "6   ", "7   ");
		assertEquals(7, countAllocatedRows());

		// Changing the columns uses the slow path which reflows the lines.
		resize(3, 5).assertLinesAre("3  ", "4  ", "5  ", "6  ", "7  ").assertHistoryStartsWith("2  ", "1  ");
		assertEquals(7, countAllocatedRows());
		resize(6, 3).assertLinesAre("5     ", "6     ", "7     ").assertHistoryStartsWith("4     ", "3     ", "2     ", "1     ");
		assertEquals(7, countAllocatedRows());
		resize(6, 6).assertLinesAre("2     ", "3     ", "4     ", "5     ", "6     ", "7     ");
		assertEquals(7, countAllocatedRows());
		assertEquals("1\n2\n3\n4\n5\n6\n7", mTerminal.getScreen().getTranscriptText());

		// Rows scrolled into the transcript should be allocated lazily.
		enterString("\r\n8\r\n9").assertLinesAre("4     ", "5     ", "6     ", "7     ", "8     ", "9     ");
		assertEquals(9, countAllocatedRows());
		assertEquals("1\n2\n3\n4\n5\n6\n7\n8\n9", mTerminal.getScreen().getTranscriptText());
	}

	/** The transcript should still work as a ring buffer after a resize with lazily allocated rows. */
	public void testResizeThenFillTranscriptRingBuffer() {
		final int transcriptRows = TerminalEmulator.TERMINAL_TRANSCRIPT_ROWS_MIN;
		final int screenRows = 3;
		mTerminal = new TerminalEmulator(mOutput, 5, screenRows, INITIAL_CELL_WIDTH_PIXELS, INITIAL_CELL_HEIGHT_PIXELS, transcriptRows, null);
		enterString("a\r\nb\r\nc\r\nd");
		resize(4, screenRows).assertLinesAre("b   ", "c   ", "d   ").assertHistoryStartsWith("a   ");
		assertEquals(4, countAllocatedRows());

		StringBuilder input = new StringBuilder();
		for (int i = 0; i < 3 * transcriptRows; i++) input.append("\r\n").append(i % 10000);
		enterString(input.toString());
		assertEquals(transcriptRows, countAllocatedRows());
		assertEquals(transcriptRows - screenRows, mTerminal.getScreen().getActiveTranscriptRows());
		int last = 3 * transcriptRows - 1;
		assertLinesAre(String.format("%-4d", last - 2), String.format("%-4d", last - 1), String.format("%-4d", last));
		assertHistoryStartsWith(String.format("%-4d", last - 3), String.format("%-4d", last - 4));

		// Changing the columns again should only keep the rows that are used.
		resize(5, screenRows).assertLinesAre(String.format("%-5d", last - 2), String.format("%-5d", last - 1), String.format("%-5d", last));
		assertEquals(transcriptRows, countAllocatedRows());
		assertHistoryStartsWith(String.format("%-5d", last - 3), String.format("%-5d", last - 4));
	}

	public void testResizeWhenInAltBuffer() {
		final int rows = 3, cols = 3;
		withTerminalSized(cols, rows).enterString("a\r\ndef$").assertLinesAre("a  ", "def", "$  ").assertCursorAt(2, 1);

		// Resize and back again while in main buffer:
		resize(cols, 5).assertLinesAre("a  ", "def", "$  ", "   ", "   ").assertCursorAt(2, 1);
		resize(cols, rows).assertLinesAre("a  ", "def", "$  ").assertCursorAt(2, 1);

		// Switch to alt buffer:
		enterString("\033[?1049h").assertLinesAre("   ", "   ", "   ").assertCursorAt(2, 1);
		enterString("h").assertLinesAre("   ", "   ", " h ").assertCursorAt(2, 2);

		resize(cols, 5).resize(cols, rows);

		// Switch from alt buffer:
		enterString("\033[?1049l").assertLinesAre("a  ", "def", "$  ").assertCursorAt(2, 1);
	}

	public void testShrinkingInAltBuffer() {
		final int rows = 5;
		final int cols = 3;
		withTerminalSized(cols, rows).enterString("A\r\nB\r\nC\r\nD\r\nE").assertLinesAre("A  ", "B  ", "C  ", "D  ", "E  ");
		enterString("\033[?1049h").assertLinesAre("   ", "   ", "   ", "   ", "   ");
		resize(3, 3).enterString("\033[?1049lF").assertLinesAre("C  ", "D  ", "EF ");
	}

	public void testResizeAfterNewlineWhenInAltBuffer() {
		final int rows = 3;
		final int cols = 3;
		withTerminalSized(cols, rows);
		enterString("a\r\nb\r\nc\r\nd\r\ne\r\nf\r\n").assertLinesAre("e  ", "f  ", "   ").assertCursorAt(2, 0);
		assertLineWraps(false, false, false);

		// Switch to alt buffer:
		enterString("\033[?1049h").assertLinesAre("   ", "   ", "   ").assertCursorAt(2, 0);
		enterString("h").assertLinesAre("   ", "   ", "h  ").assertCursorAt(2, 1);

		// Grow by two rows:
		resize(cols, 5).assertLinesAre("   ", "   ", "h  ", "   ", "   ").assertCursorAt(2, 1);
		resize(cols, rows).assertLinesAre("   ", "   ", "h  ").assertCursorAt(2, 1);

		// Switch from alt buffer:
		enterString("\033[?1049l").assertLinesAre("e  ", "f  ", "   ").assertCursorAt(2, 0);
	}

	public void testResizeAfterHistoryWraparound() {
		final int rows = 3;
		final int cols = 10;
		withTerminalSized(cols, rows);
		StringBuilder buffer = new StringBuilder();
		for (int i = 0; i < 1000; i++) {
			String s = Integer.toString(i);
			enterString(s);
			buffer.setLength(0);
			buffer.append(s);
			while (buffer.length() < cols)
				buffer.append(' ');
			if (i > rows) {
				assertLineIs(rows - 1, buffer.toString());
			}
			enterString("\r\n");
		}
		assertLinesAre("998       ", "999       ", "          ");
		resize(cols, 2);
		assertLinesAre("999       ", "          ");
		resize(cols, 5);
		assertLinesAre("996       ", "997       ", "998       ", "999       ", "          ");
		resize(cols, rows);
		assertLinesAre("998       ", "999       ", "          ");
	}

	public void testVerticalResize() {
		final int rows = 5;
		final int cols = 3;

		withTerminalSized(cols, rows);
		// Foreground color to 119:
		enterString("\033[38;5;119m");
		// Background color to 129:
		enterString("\033[48;5;129m");
		// Clear with ED, Erase in Display:
		enterString("\033[2J");
		for (int r = 0; r < rows; r++) {
			for (int c = 0; c < cols; c++) {
				long style = getStyleAt(r, c);
				assertEquals(119, TextStyle.decodeForeColor(style));
				assertEquals(129, TextStyle.decodeBackColor(style));
			}
		}
		enterString("11\r\n22");
		assertLinesAre("11 ", "22 ", "   ", "   ", "   ").assertLineWraps(false, false, false, false, false);
		resize(cols, rows - 2).assertLinesAre("11 ", "22 ", "   ");

		// After resize, screen should still be same color:
		for (int r = 0; r < rows - 2; r++) {
			for (int c = 0; c < cols; c++) {
				long style = getStyleAt(r, c);
				assertEquals(119, TextStyle.decodeForeColor(style));
				assertEquals(129, TextStyle.decodeBackColor(style));
			}
		}

		// Background color to 200 and grow back size (which should be cleared to the new background color):
		enterString("\033[48;5;200m");
		resize(cols, rows);
		for (int r = 0; r < rows; r++) {
			for (int c = 0; c < cols; c++) {
                long style = getStyleAt(r, c);
				assertEquals(119, TextStyle.decodeForeColor(style));
				assertEquals("wrong at row=" + r, r >= 3 ? 200 : 129, TextStyle.decodeBackColor(style));
			}
		}
	}

	public void testHorizontalResize() {
		final int rows = 5;
		final int cols = 5;

		withTerminalSized(cols, rows);
		// Background color to 129:
		// enterString("\033[48;5;129m").assertLinesAre(" ", " ", " ", " ", " ");
		enterString("1111\r\n2222\r\n3333\r\n4444\r\n5555").assertCursorAt(4, 4);
		// assertEquals(129, TextStyle.decodeBackColor(getStyleAt(2, 2)));
		assertLinesAre("1111 ", "2222 ", "3333 ", "4444 ", "5555 ").assertLineWraps(false, false, false, false, false);
		resize(cols + 2, rows).assertLinesAre("1111   ", "2222   ", "3333   ", "4444   ", "5555   ").assertCursorAt(4, 4);
		assertLineWraps(false, false, false, false, false);
		resize(cols, rows).assertLinesAre("1111 ", "2222 ", "3333 ", "4444 ", "5555 ").assertCursorAt(4, 4);
		assertLineWraps(false, false, false, false, false);
		resize(cols - 1, rows).assertLinesAre("2222", "3333", "4444", "5555", "    ").assertCursorAt(4, 0);
		assertLineWraps(false, false, false, true, false);
		resize(cols - 2, rows).assertLinesAre("3  ", "444", "4  ", "555", "5  ").assertCursorAt(4, 1);
		assertLineWraps(false, true, false, true, false);
		// Back to original size:
		resize(cols, rows).assertLinesAre("1111 ", "2222 ", "3333 ", "4444 ", "5555 ").assertCursorAt(4, 4);
		assertLineWraps(false, false, false, false, false);
	}

	public void testLineWrap() {
		final int rows = 3, cols = 5;
		withTerminalSized(cols, rows).enterString("111111").assertLinesAre("11111", "1    ", "     ");
		assertCursorAt(1, 1).assertLineWraps(true, false, false);

		resize(7, rows).assertCursorAt(0, 6).assertLinesAre("111111 ", "       ", "       ").assertLineWraps(false, false, false);
		resize(cols, rows).assertCursorAt(1, 1).assertLinesAre("11111", "1    ", "     ").assertLineWraps(true, false, false);

		enterString("2").assertLinesAre("11111", "12   ", "     ").assertLineWraps(true, false, false);
		enterString("123").assertLinesAre("11111", "12123", "     ").assertLineWraps(true, false, false);
		enterString("W").assertLinesAre("11111", "12123", "W    ").assertLineWraps(true, true, false);

		withTerminalSized(cols, rows).enterString("1234512345");
		assertLinesAre("12345", "12345", "     ").assertLineWraps(true, false, false);
		enterString("W").assertLinesAre("12345", "12345", "W    ").assertLineWraps(true, true, false);
	}

	public void testCursorPositionWhenShrinking() {
		final int rows = 5, cols = 3;
		withTerminalSized(cols, rows).enterString("$ ").assertLinesAre("$  ", "   ", "   ", "   ", "   ").assertCursorAt(0, 2);
		resize(3, 3).assertLinesAre("$  ", "   ", "   ").assertCursorAt(0, 2);
		resize(cols, rows).assertLinesAre("$  ", "   ", "   ", "   ", "   ").assertCursorAt(0, 2);
	}

	public void testResizeWithCombiningCharInLastColumn() {
		withTerminalSized(3, 3).enterString("ABC\u0302DEF").assertLinesAre("ABC\u0302", "DEF", "   ");
		resize(4, 3).assertLinesAre("ABC\u0302D", "EF  ", "    ");

		// Same as above but with colors:
		withTerminalSized(3, 3).enterString("\033[37mA\033[35mB\033[33mC\u0302\033[32mD\033[31mE\033[34mF").assertLinesAre("ABC\u0302",
				"DEF", "   ");
		resize(4, 3).assertLinesAre("ABC\u0302D", "EF  ", "    ");
		assertForegroundIndices(effectLine(7, 5, 3, 2), effectLine(1, 4, 4, 4), effectLine(4, 4, 4, 4));
	}

	public void testResizeWithLineWrappingContinuing() {
		withTerminalSized(5, 3).enterString("\r\nAB DE").assertLinesAre("     ", "AB DE", "     ");
		resize(4, 3).assertLinesAre("AB D", "E   ", "    ");
		resize(3, 3).assertLinesAre("AB ", "DE ", "   ");
		resize(5, 3).assertLinesAre("     ", "AB DE", "     ");
	}

	public void testResizeWithWideChars() {
		final int rows = 3, cols = 4;
		String twoCharsWidthOne = new String(Character.toChars(TerminalRowTest.TWO_JAVA_CHARS_DISPLAY_WIDTH_ONE_1));
		withTerminalSized(cols, rows).enterString(twoCharsWidthOne).enterString("\r\n");
		enterString(twoCharsWidthOne).assertLinesAre(twoCharsWidthOne + "   ", twoCharsWidthOne + "   ", "    ");
		resize(3, 3).assertLinesAre(twoCharsWidthOne + "  ", twoCharsWidthOne + "  ", "   ");
		enterString(twoCharsWidthOne).assertLinesAre(twoCharsWidthOne + "  ", twoCharsWidthOne + twoCharsWidthOne + " ", "   ");
	}

	public void testResizeWithMoreWideChars() {
		final int rows = 4, cols = 5;

		withTerminalSized(cols, rows).enterString("qqrr").assertLinesAre("qqrr ", "     ", "     ", "     ");
		resize(2, rows).assertLinesAre("qq", "rr", "  ", "  ");
		resize(5, rows).assertLinesAre("qqrr ", "     ", "     ", "     ");

		withTerminalSized(cols, rows).enterString("ＱＲ").assertLinesAre("ＱＲ ", "     ", "     ", "     ");
		resize(2, rows).assertLinesAre("Ｑ", "Ｒ", "  ", "  ");
		resize(5, rows).assertLinesAre("ＱＲ ", "     ", "     ", "     ");
	}

	private static final int A = TerminalBuffer.PROMPT_MARK_PROMPT_START;
	private static final int C = TerminalBuffer.PROMPT_MARK_OUTPUT_START;
	private static final int D = TerminalBuffer.PROMPT_MARK_COMMAND_END;

	/** Get the external row of the line that is {@code text}, in the history or on the screen. */
	private int findLine(String text) {
		TerminalBuffer screen = mTerminal.getScreen();
		for (int row = -screen.getActiveTranscriptRows(); row < screen.mScreenRows; row++) {
			TerminalRow line = screen.getRowIfAllocated(row);
			if (line != null && new String(line.mText, 0, line.getSpaceUsed()).equals(text)) return row;
		}
		fail("No line '" + text + "'");
		return 0;
	}

	public void testPromptMarksSurviveResize() {
		withTerminalSized(10, 4);
		enterString("\033]133;A\007$ ls\r\n\033]133;C\007abcdefghij\r\n\033]133;D;0\007\033]133;A\007$ ");
		assertLinesAre("$ ls      ", "abcdefghij", "$         ", "          ");
		assertPromptMarks(A, C, D | A, 0);
		TerminalBuffer screen = mTerminal.getScreen();

		// Fewer columns: the lines are reflowed and the marks move with the text.
		resize(5, 4);
		assertEquals(A, screen.getPromptMarks(findLine("$ ls ")));
		assertEquals(C, screen.getPromptMarks(findLine("abcde")));
		assertEquals(0, screen.getPromptMarks(findLine("fghij")));
		assertEquals(D | A, screen.getPromptMarks(findLine("$    ")));

		// More rows: the text moves down from the history.
		resize(5, 6);
		assertEquals(A, screen.getPromptMarks(findLine("$ ls ")));
		assertEquals(D | A, screen.getPromptMarks(findLine("$    ")));

		resize(10, 4);
		assertEquals(A, screen.getPromptMarks(findLine("$ ls      ")));
		assertEquals(C, screen.getPromptMarks(findLine("abcdefghij")));
		int prompt = findLine("$         ");
		assertEquals(D | A, screen.getPromptMarks(prompt));
		assertEquals(0, screen.getPromptMarkColumn(prompt, A));
	}

	public void testPromptMarkColumnsFollowReflow() {
		withTerminalSized(10, 3);
		// Output without a newline at the end, then the prompt after it.
		enterString("\033]133;C\007abcdefgh\033]133;D;0\007\033]133;A\007$ ");
		resize(4, 3);
		TerminalBuffer screen = mTerminal.getScreen();
		assertEquals(C, screen.getPromptMarks(findLine("abcd")));
		assertEquals(0, screen.getPromptMarks(findLine("efgh")));
		// The marks were after "h", which is now at the start of the next line, before "$ ".
		int prompt = findLine("$   ");
		assertEquals(findLine("efgh") + 1, prompt);
		assertEquals(D | A, screen.getPromptMarks(prompt));
		assertEquals(0, screen.getPromptMarkColumn(prompt, D));
	}

	public void testBlankLineWithPromptMarkIsKeptOnResize() {
		withTerminalSized(5, 4);
		// A prompt that starts with an empty line, like PS1='\\n$ '.
		enterString("\033]133;A\007\r\n$ ");
		assertPromptMarks(A, 0, 0, 0);
		resize(4, 4).assertLinesAre("    ", "$   ", "    ", "    ");
		assertPromptMarks(A, 0, 0, 0);
	}

	/** Resizing must never fail because of marks, whatever the text and the sizes. */
	public void testResizeWithPromptMarksDoesNotFail() {
		java.util.Random random = new java.util.Random(133);
		String[] pieces = {"\033]133;A\007", "\033]133;B\007", "\033]133;C\007", "\033]133;D;1\007", "abc", "\u4e2d\u6587",
			"e\u0301", "\r\n", "\033[J", "\033[2J", "\033[H", "\033[?1049h", "\033[?1049l", "      ", "\033[3J"};
		for (int run = 0; run < 20; run++) {
			withTerminalSized(2 + random.nextInt(20), 2 + random.nextInt(10));
			for (int i = 0; i < 300; i++) {
				enterString(pieces[random.nextInt(pieces.length)]);
				if (random.nextInt(20) == 0) resize(2 + random.nextInt(20), 2 + random.nextInt(10));
			}
			TerminalBuffer screen = mTerminal.getScreen();
			for (int row = -screen.getActiveTranscriptRows(); row < screen.mScreenRows; row++) {
				for (int mark = 1; mark <= TerminalBuffer.PROMPT_MARK_ALL; mark <<= 1) {
					int column = screen.getPromptMarkColumn(row, mark);
					assertTrue(column >= -1 && column <= screen.mColumns);
				}
			}
		}
	}

}
