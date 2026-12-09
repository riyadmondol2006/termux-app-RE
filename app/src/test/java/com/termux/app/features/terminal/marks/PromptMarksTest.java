package com.termux.app.features.terminal.marks;

import com.termux.terminal.TerminalBuffer;

import org.junit.Assert;
import org.junit.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class PromptMarksTest {

    private static final int A = TerminalBuffer.PROMPT_MARK_PROMPT_START;
    private static final int B = TerminalBuffer.PROMPT_MARK_COMMAND_START;
    private static final int C = TerminalBuffer.PROMPT_MARK_OUTPUT_START;
    private static final int D = TerminalBuffer.PROMPT_MARK_COMMAND_END;

    /** Rows from {@code firstRow} to {@code lastRow} with marks set by {@link #mark}. */
    private static final class FakeRows implements PromptMarks.Rows {
        final int firstRow, lastRow, columns;
        final Map<Integer, Integer> marks = new HashMap<>();
        final Map<String, Integer> markColumns = new HashMap<>();
        final Set<Integer> wrapped = new HashSet<>();

        FakeRows(int firstRow, int lastRow, int columns) {
            this.firstRow = firstRow;
            this.lastRow = lastRow;
            this.columns = columns;
        }

        FakeRows mark(int row, int mark, int column) {
            marks.put(row, getMarks(row) | mark);
            markColumns.put(row + ":" + mark, column);
            return this;
        }

        FakeRows mark(int row, int mark) {
            return mark(row, mark, 0);
        }

        @Override public int getFirstRow() { return firstRow; }
        @Override public int getLastRow() { return lastRow; }
        @Override public int getColumns() { return columns; }
        @Override public int getMarks(int row) { return marks.getOrDefault(row, 0); }
        @Override public int getColumn(int row, int mark) { return markColumns.getOrDefault(row + ":" + mark, -1); }
        @Override public boolean isWrapped(int row) { return wrapped.contains(row); }
    }

    private static void assertRange(String expected, PromptMarks.Output output) {
        Assert.assertNotNull(output);
        Assert.assertEquals(expected, String.valueOf(output.range));
    }

    @Test
    public void testFindPromptTopRow() {
        // Prompts in the history at -30 and -10, and on the screen at 5 and 20.
        FakeRows rows = new FakeRows(-50, 23, 80).mark(-30, A).mark(-10, A).mark(5, A).mark(20, A);
        Assert.assertTrue(PromptMarks.hasMarks(rows));

        // At the bottom, the previous prompt is the one above the top of the view.
        Assert.assertEquals(-10, PromptMarks.findPromptTopRow(rows, 0, true));
        Assert.assertEquals(-30, PromptMarks.findPromptTopRow(rows, -10, true));
        Assert.assertEquals(PromptMarks.NONE, PromptMarks.findPromptTopRow(rows, -30, true));

        Assert.assertEquals(-10, PromptMarks.findPromptTopRow(rows, -30, false));
        // The view can't scroll below the screen: a prompt on the screen scrolls to the bottom.
        Assert.assertEquals(0, PromptMarks.findPromptTopRow(rows, -10, false));
        Assert.assertEquals(PromptMarks.NONE, PromptMarks.findPromptTopRow(rows, 0, false));
        // Between prompts.
        Assert.assertEquals(-30, PromptMarks.findPromptTopRow(rows, -20, true));
        Assert.assertEquals(-10, PromptMarks.findPromptTopRow(rows, -20, false));
    }

    @Test
    public void testNoMarks() {
        FakeRows rows = new FakeRows(-5, 10, 80);
        Assert.assertFalse(PromptMarks.hasMarks(rows));
        Assert.assertEquals(PromptMarks.NONE, PromptMarks.findPromptTopRow(rows, 0, true));
        Assert.assertEquals(PromptMarks.NONE, PromptMarks.findPromptTopRow(rows, -5, false));
        Assert.assertNull(PromptMarks.findLastOutput(rows, 3, 0));
        // Marks without prompts or output.
        Assert.assertNull(PromptMarks.findLastOutput(rows.mark(2, B, 2), 3, 0));
    }

    @Test
    public void testLastOutputOfFinishedCommand() {
        // $ ls       row 0, A and B
        // a b c      row 1, C
        // d e        row 2
        // $          row 3, D and A
        FakeRows rows = new FakeRows(-5, 9, 80).mark(0, A).mark(0, B, 2).mark(1, C).mark(3, D).mark(3, A);
        assertRange("(1,0)-(2,79)", PromptMarks.findLastOutput(rows, 3, 2));
    }

    @Test
    public void testLastOutputWithoutNewlineEndsAtTheMark() {
        // $ printf foo   row 0
        // foo$           row 1: C at 0, D and A at 3
        FakeRows rows = new FakeRows(0, 9, 80).mark(0, A).mark(1, C).mark(1, D, 3).mark(1, A, 3);
        assertRange("(1,0)-(1,2)", PromptMarks.findLastOutput(rows, 1, 5));
    }

    @Test
    public void testLastOutputOfCommandWithoutOutput() {
        FakeRows rows = new FakeRows(0, 9, 80).mark(0, A).mark(1, C).mark(1, D).mark(1, A);
        PromptMarks.Output output = PromptMarks.findLastOutput(rows, 1, 2);
        Assert.assertNotNull(output);
        Assert.assertNull(output.range);
    }

    @Test
    public void testLastOutputUsesTheLastCommand() {
        FakeRows rows = new FakeRows(-20, 9, 80)
            .mark(-20, A).mark(-19, C).mark(-15, D).mark(-15, A)
            .mark(-14, C).mark(-2, D).mark(-2, A)
            // An empty command line, which has no output start.
            .mark(-1, A);
        assertRange("(-14,0)-(-3,79)", PromptMarks.findLastOutput(rows, -1, 2));
    }

    @Test
    public void testLastOutputOfRunningCommandEndsAtTheCursor() {
        FakeRows rows = new FakeRows(0, 9, 80).mark(0, A).mark(1, C);
        assertRange("(1,0)-(4,9)", PromptMarks.findLastOutput(rows, 4, 10));
        // At the start of a line, the output ends at the end of the previous one.
        assertRange("(1,0)-(3,79)", PromptMarks.findLastOutput(rows, 4, 0));
    }

    @Test
    public void testMarksBelowTheCursorAreIgnored() {
        FakeRows rows = new FakeRows(0, 9, 80).mark(0, A).mark(1, C).mark(2, D).mark(2, A)
            // Left from before the screen was cleared.
            .mark(6, C).mark(8, D);
        assertRange("(1,0)-(1,79)", PromptMarks.findLastOutput(rows, 2, 2));
    }

    @Test
    public void testEndAfterTheLastColumn() {
        // The output filled the last column of row 1.
        FakeRows rows = new FakeRows(0, 9, 10).mark(0, A).mark(1, C).mark(1, D, 10).mark(2, A);
        assertRange("(1,0)-(1,9)", PromptMarks.findLastOutput(rows, 2, 2));
        // An output start after the last column starts on the next row.
        rows = new FakeRows(0, 9, 10).mark(0, C, 10).mark(3, D);
        assertRange("(1,0)-(2,9)", PromptMarks.findLastOutput(rows, 3, 0));
    }

    @Test
    public void testLastOutputBetweenPromptsWithoutOutputMarks() {
        // $ make all   row 2, A, wrapped to row 3
        // output       rows 4 to 6
        // $            row 7, A
        FakeRows rows = new FakeRows(0, 9, 10).mark(2, A).mark(7, A, 0);
        rows.wrapped.add(2);
        assertRange("(4,0)-(6,9)", PromptMarks.findLastOutput(rows, 7, 2));

        // A prompt of two lines, with the command after the B mark on its second line.
        rows = new FakeRows(0, 9, 10).mark(1, A).mark(2, B, 2).mark(5, A);
        assertRange("(3,0)-(4,9)", PromptMarks.findLastOutput(rows, 5, 2));

        // Only one prompt.
        Assert.assertNull(PromptMarks.findLastOutput(new FakeRows(0, 9, 10).mark(1, A), 5, 0));
    }

    @Test
    public void testTrimEndAndCountLines() {
        Assert.assertEquals("  a\n b", PromptMarks.trimEnd("  a\n b  \n\n "));
        Assert.assertEquals("", PromptMarks.trimEnd(" \n"));
        Assert.assertEquals("", PromptMarks.trimEnd(null));
        Assert.assertEquals(1, PromptMarks.countLines("a"));
        Assert.assertEquals(3, PromptMarks.countLines("a\n\nb"));
    }

}
