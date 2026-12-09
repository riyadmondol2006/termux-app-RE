package com.termux.app.features.terminal.marks;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.termux.terminal.TerminalBuffer;
import com.termux.terminal.TerminalEmulator;

/**
 * Finds prompts and the output of commands from the shell integration marks that shells set with
 * OSC 133, see {@link TerminalBuffer#PROMPT_MARK_PROMPT_START} and the other marks. Rows are the
 * external rows of {@link TerminalBuffer}: the history has negative rows, the screen starts at 0.
 *
 * This class has no Android dependencies, so it can be tested on the JVM.
 */
public final class PromptMarks {

    /** Returned when there is no row to scroll to. */
    public static final int NONE = Integer.MIN_VALUE;

    private static final int PROMPT_START = TerminalBuffer.PROMPT_MARK_PROMPT_START;
    private static final int COMMAND_START = TerminalBuffer.PROMPT_MARK_COMMAND_START;
    private static final int OUTPUT_START = TerminalBuffer.PROMPT_MARK_OUTPUT_START;
    private static final int COMMAND_END = TerminalBuffer.PROMPT_MARK_COMMAND_END;

    private PromptMarks() {}

    /** The rows of a terminal buffer and their marks. */
    public interface Rows {
        /** The first row, the oldest row of the history. */
        int getFirstRow();
        /** The last row of the screen. */
        int getLastRow();
        int getColumns();
        /** Get the marks of {@code row}, a combination of the {@code TerminalBuffer.PROMPT_MARK_*} bits. */
        int getMarks(int row);
        /** Get the column of {@code mark} on {@code row}, which has the mark. May be {@link #getColumns()}. */
        int getColumn(int row, int mark);
        /** Whether the text of {@code row} continues on the next row because it was too long. */
        boolean isWrapped(int row);
    }

    /** Get the {@link Rows} of the current screen of {@code emulator}. */
    @NonNull
    public static Rows of(@NonNull TerminalEmulator emulator) {
        TerminalBuffer buffer = emulator.getScreen();
        int columns = emulator.mColumns;
        return new Rows() {
            @Override public int getFirstRow() { return -buffer.getActiveTranscriptRows(); }
            @Override public int getLastRow() { return buffer.getActiveRows() - buffer.getActiveTranscriptRows() - 1; }
            @Override public int getColumns() { return columns; }
            @Override public int getMarks(int row) { return buffer.getPromptMarks(row); }
            @Override public int getColumn(int row, int mark) { return buffer.getPromptMarkColumn(row, mark); }
            @Override public boolean isWrapped(int row) { return buffer.getLineWrap(row); }
        };
    }

    /** Whether any row has a mark. */
    public static boolean hasMarks(@NonNull Rows rows) {
        for (int row = rows.getFirstRow(); row <= rows.getLastRow(); row++)
            if (rows.getMarks(row) != 0) return true;
        return false;
    }

    /**
     * Get the top row to scroll to, to show the previous or next prompt at the top of the view.
     *
     * @param topRow The top row shown now, 0 if the view is not scrolled back.
     * @param previous Whether to find the prompt above {@code topRow}, or else the one below it.
     * @return The new top row, which is at most 0, or {@link #NONE} if there is no prompt to scroll to.
     */
    public static int findPromptTopRow(@NonNull Rows rows, int topRow, boolean previous) {
        if (previous) {
            for (int row = Math.min(topRow - 1, rows.getLastRow()); row >= rows.getFirstRow(); row--)
                if ((rows.getMarks(row) & PROMPT_START) != 0) return row;
            return NONE;
        }
        for (int row = Math.max(topRow + 1, rows.getFirstRow()); row <= rows.getLastRow(); row++) {
            if ((rows.getMarks(row) & PROMPT_START) != 0) {
                // The view can't scroll below the screen, so a prompt on the screen is shown at the bottom.
                int newTopRow = Math.min(0, row);
                return newTopRow > topRow ? newTopRow : NONE;
            }
        }
        return NONE;
    }

    /** A range of text from a start cell to an end cell, both inclusive. */
    public static final class Range {
        public final int startRow, startColumn, endRow, endColumn;

        Range(int startRow, int startColumn, int endRow, int endColumn) {
            this.startRow = startRow;
            this.startColumn = startColumn;
            this.endRow = endRow;
            this.endColumn = endColumn;
        }

        @NonNull
        @Override
        public String toString() {
            return "(" + startRow + "," + startColumn + ")-(" + endRow + "," + endColumn + ")";
        }
    }

    /** The result of {@link #findLastOutput}. */
    public static final class Output {
        /** The range of the output, or {@code null} if the command had no output. */
        @Nullable public final Range range;

        Output(@Nullable Range range) {
            this.range = range;
        }
    }

    /**
     * Find the output of the last command at or before the cursor: from its output start mark to
     * the next command end or prompt start mark, or to the cursor if the command still runs. If the
     * shell marks only prompts, the output is the rows between the line of the previous prompt and
     * the last prompt.
     *
     * @return The output, or {@code null} if no command was found.
     */
    @Nullable
    public static Output findLastOutput(@NonNull Rows rows, int cursorRow, int cursorColumn) {
        int lastRow = Math.min(cursorRow, rows.getLastRow());
        for (int row = lastRow; row >= rows.getFirstRow(); row--) {
            if ((rows.getMarks(row) & OUTPUT_START) == 0) continue;
            int startColumn = rows.getColumn(row, OUTPUT_START);
            if (row == cursorRow && startColumn > cursorColumn) continue;
            int[] end = findEnd(rows, row, startColumn, lastRow);
            // Without an end, the command still runs: its output so far ends at the cursor.
            if (end == null) end = new int[]{cursorRow, cursorColumn};
            return new Output(toRange(rows, row, startColumn, end[0], end[1]));
        }

        // No output marks: use the rows between the last two prompts.
        int lastPrompt = findMark(rows, lastRow, PROMPT_START);
        if (lastPrompt == NONE) return null;
        int previousPrompt = findMark(rows, lastPrompt - 1, PROMPT_START);
        if (previousPrompt == NONE) return null;
        // The command was typed after the end of the prompt, which may be on a later line.
        int commandRow = previousPrompt;
        for (int row = previousPrompt; row < lastPrompt; row++)
            if ((rows.getMarks(row) & COMMAND_START) != 0) commandRow = row;
        while (commandRow < lastPrompt && rows.isWrapped(commandRow)) commandRow++;
        return new Output(toRange(rows, commandRow + 1, 0, lastPrompt, rows.getColumn(lastPrompt, PROMPT_START)));
    }

    /** Remove the whitespace and empty lines at the end of {@code text}. */
    @NonNull
    public static String trimEnd(@Nullable String text) {
        if (text == null) return "";
        int end = text.length();
        while (end > 0 && Character.isWhitespace(text.charAt(end - 1))) end--;
        return text.substring(0, end);
    }

    /** Count the lines of {@code text}. */
    public static int countLines(@NonNull String text) {
        int lines = 1;
        for (int i = 0; i < text.length(); i++)
            if (text.charAt(i) == '\n') lines++;
        return lines;
    }

    /** Find the last row at or before {@code fromRow} with {@code mark}, or {@link #NONE}. */
    private static int findMark(@NonNull Rows rows, int fromRow, int mark) {
        for (int row = Math.min(fromRow, rows.getLastRow()); row >= rows.getFirstRow(); row--)
            if ((rows.getMarks(row) & mark) != 0) return row;
        return NONE;
    }

    /**
     * Find the first command end or prompt start mark after the output start at {@code startRow}
     * and {@code startColumn}, up to {@code lastRow}.
     *
     * @return The row and the column, or {@code null}.
     */
    @Nullable
    private static int[] findEnd(@NonNull Rows rows, int startRow, int startColumn, int lastRow) {
        for (int row = startRow; row <= lastRow; row++) {
            int column = Integer.MAX_VALUE;
            for (int mark : new int[]{COMMAND_END, PROMPT_START}) {
                if ((rows.getMarks(row) & mark) == 0) continue;
                int markColumn = rows.getColumn(row, mark);
                if (row == startRow && markColumn < startColumn) continue;
                column = Math.min(column, markColumn);
            }
            if (column != Integer.MAX_VALUE) return new int[]{row, column};
        }
        return null;
    }

    /**
     * Get the inclusive range from the start cell to before the end cell, or {@code null} if it is
     * empty. Columns may be the number of columns, meaning after the last column.
     */
    @Nullable
    static Range toRange(@NonNull Rows rows, int startRow, int startColumn, int endRow, int endColumn) {
        int columns = rows.getColumns();
        if (startColumn >= columns) {
            startRow++;
            startColumn = 0;
        }
        // The end is exclusive, the range is inclusive.
        if (endColumn <= 0) {
            endRow--;
            endColumn = columns - 1;
        } else {
            endColumn = Math.min(endColumn, columns) - 1;
        }
        startRow = Math.max(startRow, rows.getFirstRow());
        endRow = Math.min(endRow, rows.getLastRow());
        if (startRow > endRow || (startRow == endRow && startColumn > endColumn)) return null;
        return new Range(startRow, startColumn, endRow, endColumn);
    }

}
