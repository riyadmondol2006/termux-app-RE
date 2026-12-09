package com.termux.terminal;


public class HistoryTest extends TerminalTestCase {

	public void testHistory() {
		final int rows = 3;
		final int cols = 3;
		withTerminalSized(cols, rows).enterString("111222333444555666777888999");
		assertCursorAt(2, 2);
		assertLinesAre("777", "888", "999");
		assertHistoryStartsWith("666", "555");

		resize(cols, 2);
		assertHistoryStartsWith("777", "666", "555");

		resize(cols, 3);
		assertHistoryStartsWith("666", "555");
	}

	public void testHistoryWithScrollRegion() {
		// "CSI P_s ; P_s r" - set Scrolling Region [top;bottom] (default = full size of window) (DECSTBM).
		withTerminalSized(3, 4).enterString("111222333444");
		assertLinesAre("111", "222", "333", "444");
		enterString("\033[2;3r");
		// NOTE: "DECSTBM moves the cursor to column 1, line 1 of the page."
		assertCursorAt(0, 0);
		enterString("\nCDEFGH").assertLinesAre("111", "CDE", "FGH", "444");
		enterString("IJK").assertLinesAre("111", "FGH", "IJK", "444").assertHistoryStartsWith("CDE");
		enterString("LMN").assertLinesAre("111", "IJK", "LMN", "444").assertHistoryStartsWith("FGH", "CDE");
	}

	public void testPromptMarksScrollIntoHistory() {
		withTerminalSized(5, 3);
		enterString("\033]133;A\007$ a\r\n\033]133;C\0071\r\n2\r\n3\r\n\033]133;D;0\007\033]133;A\007$ ");
		assertLinesAre("2    ", "3    ", "$    ");
		assertHistoryStartsWith("1    ", "$ a  ");
		TerminalBuffer screen = mTerminal.getScreen();
		assertEquals(TerminalBuffer.PROMPT_MARK_OUTPUT_START, screen.getPromptMarks(-1));
		assertEquals(TerminalBuffer.PROMPT_MARK_PROMPT_START, screen.getPromptMarks(-2));
		assertPromptMarks(0, 0, TerminalBuffer.PROMPT_MARK_COMMAND_END | TerminalBuffer.PROMPT_MARK_PROMPT_START);
	}

	public void testPromptMarksAreClearedWhenRowsAreReused() {
		// The smallest transcript, so the rows of the ring buffer are reused soon.
		mTerminal = new TerminalEmulator(mOutput, 5, 3, INITIAL_CELL_WIDTH_PIXELS, INITIAL_CELL_HEIGHT_PIXELS,
			TerminalEmulator.TERMINAL_TRANSCRIPT_ROWS_MIN, null);
		TerminalBuffer screen = mTerminal.getScreen();
		for (int i = 0; i < 3 * screen.mTotalRows; i++) {
			if (i % 7 == 0) enterString("\033]133;A\007");
			enterString("x\r\n");
		}
		// The marks are on the rows the prompts were written to, not on the rows reused for later lines.
		for (int row = -screen.getActiveTranscriptRows(); row < 3; row++) {
			boolean prompt = screen.getPromptMarks(row) != 0;
			// The last line written is at row 1, after it row 2 is blank.
			int line = 3 * screen.mTotalRows - 2 + row;
			assertEquals("row " + row, line >= 0 && line < 3 * screen.mTotalRows && line % 7 == 0, prompt);
		}
	}

}
