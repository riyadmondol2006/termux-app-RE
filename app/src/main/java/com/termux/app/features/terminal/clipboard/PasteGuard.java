package com.termux.app.features.terminal.clipboard;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Decides whether text must be confirmed before it is pasted into the terminal, and builds the
 * preview and the "paste as one line" text of the confirmation. Plain logic, no Android calls.
 *
 * Without bracketed paste (DECSET 2004), a shell gets pasted text as if it was typed: a line break
 * is an Enter key press, so a command copied from a web page runs as soon as it is pasted, and
 * control characters act like key presses such as Ctrl+C, Ctrl+U or Ctrl+O (run the line in
 * bash). When the program enabled bracketed paste, it inserts the text without running it, so no
 * confirmation is needed.
 *
 * A single line with a trailing line break is confirmed too: the line break runs the command on
 * paste, and copying a whole line from a web page usually copies it, which is how a "copy this
 * command" button can run something the user did not mean to run.
 *
 * Tabs alone are not confirmed. They are common in copied text and at worst start completion.
 */
public final class PasteGuard {

    /** The most lines shown in the preview. */
    static final int PREVIEW_MAX_LINES = 12;
    /** The most characters of a line shown in the preview. Longer lines are cut with an ellipsis. */
    static final int PREVIEW_MAX_LINE_LENGTH = 200;

    private PasteGuard() {}

    /**
     * @param text The text to paste, as read from the clipboard.
     * @param bracketedPasteMode Whether the program enabled bracketed paste.
     * @return Whether the user should confirm before {@code text} is pasted.
     */
    public static boolean needsConfirmation(@Nullable String text, boolean bracketedPasteMode) {
        if (text == null || text.isEmpty() || bracketedPasteMode) return false;
        return hasLineBreak(text) || hasControlCharacter(text);
    }

    /** Whether {@code text} has a line feed or a carriage return, which run the line in a shell. */
    static boolean hasLineBreak(@NonNull String text) {
        return text.indexOf('\n') >= 0 || text.indexOf('\r') >= 0;
    }

    /** Whether {@code text} has a control character other than tab and line breaks. */
    static boolean hasControlCharacter(@NonNull String text) {
        for (int i = 0; i < text.length(); i++) {
            if (isControl(text.charAt(i))) return true;
        }
        return false;
    }

    /** C0 control characters except tab, line feed and carriage return, DEL, and C1 control characters. */
    static boolean isControl(char c) {
        if (c < 0x20) return c != '\t' && c != '\n' && c != '\r';
        return c >= 0x7f && c <= 0x9f;
    }

    /**
     * Count the lines of {@code text}. A line break at the end does not start another line, so
     * "ls\n" is one line. "\r\n" is one line break, and a lone "\r" is one too.
     */
    public static int countLines(@NonNull String text) {
        if (text.isEmpty()) return 0;
        int lines = 1;
        int length = text.length();
        for (int i = 0; i < length; i++) {
            char c = text.charAt(i);
            if (c == '\r' && i + 1 < length && text.charAt(i + 1) == '\n') i++;
            if ((c == '\n' || c == '\r') && i + 1 < length) lines++;
        }
        return lines;
    }

    /**
     * The preview of {@code text}: the first {@link #PREVIEW_MAX_LINES} lines, each cut to
     * {@link #PREVIEW_MAX_LINE_LENGTH} characters, so a huge paste never lays out more than a few
     * thousand characters. Control characters are shown like {@code cat -v} does, as {@code ^C} or
     * {@code ^[} for escape, so the user can see them.
     */
    @NonNull
    public static Preview preview(@NonNull String text) {
        StringBuilder builder = new StringBuilder();
        int shownLines = 0;
        int lineLength = 0;
        boolean lineCut = false;
        boolean anyLineCut = false;
        boolean hasControl = false;
        int length = text.length();
        for (int i = 0; i < length && shownLines < PREVIEW_MAX_LINES; i++) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < length && text.charAt(i + 1) == '\n') i++;
                shownLines++;
                if (shownLines < PREVIEW_MAX_LINES && i + 1 < length) builder.append('\n');
                lineLength = 0;
                lineCut = false;
                continue;
            }
            if (lineCut) continue;
            if (lineLength >= PREVIEW_MAX_LINE_LENGTH) {
                builder.append('…');
                lineCut = true;
                anyLineCut = true;
                continue;
            }
            if (isControl(c)) {
                hasControl = true;
                appendControl(builder, c);
            } else {
                builder.append(c);
            }
            lineLength++;
        }
        int totalLines = countLines(text);
        // Strip a line break left at the end, like when the text ends with blank lines.
        int end = builder.length();
        while (end > 0 && builder.charAt(end - 1) == '\n') end--;
        builder.setLength(end);
        // Control characters after the shown lines are still reported.
        if (!hasControl) hasControl = hasControlCharacter(text);
        return new Preview(builder.toString(), totalLines, Math.min(totalLines, PREVIEW_MAX_LINES),
            anyLineCut, hasControl, hasLineBreak(text));
    }

    /** Append control character {@code c} in caret notation, with "M-" for C1 characters, like {@code cat -v}. */
    private static void appendControl(@NonNull StringBuilder builder, char c) {
        if (c >= 0x80) {
            builder.append("M-");
            c = (char) (c - 0x80);
        }
        builder.append('^').append(c == 0x7f ? '?' : (char) (c + 0x40));
    }

    /**
     * Turn {@code text} into one line that runs nothing until the user presses Enter: line breaks
     * become a single space, a backslash that continues a line onto the next is removed, blank
     * lines are dropped, tabs become spaces and other control characters are removed.
     *
     * Lines are joined with a space, not with "; " or " && ": a space never adds a command
     * separator the user did not write, so the result is still a single command line to read and
     * edit at the prompt. A command wrapped over lines with "\" comes out right, as does a command
     * with a trailing line break. Several separate commands come out as one longer command, which
     * the user sees before pressing Enter.
     *
     * The first line keeps its leading spaces, since a shell may keep a command that starts with
     * a space out of its history; later lines lose their indentation.
     */
    @NonNull
    public static String toOneLine(@NonNull String text) {
        StringBuilder result = new StringBuilder(Math.min(text.length(), 1 << 16));
        StringBuilder line = new StringBuilder();
        boolean first = true;
        int length = text.length();
        for (int i = 0; i <= length; i++) {
            char c = i < length ? text.charAt(i) : '\n';
            if (c != '\n' && c != '\r') {
                if (c == '\t') line.append(' ');
                else if (!isControl(c)) line.append(c);
                continue;
            }
            if (c == '\r' && i + 1 < length && text.charAt(i + 1) == '\n') i++;

            // End of a line.
            int end = line.length();
            while (end > 0 && line.charAt(end - 1) == ' ') end--;
            int start = 0;
            if (!first) {
                while (start < end && line.charAt(start) == ' ') start++;
            }
            if (start < end) {
                if (!first) {
                    boolean separate = true;
                    if (endsWithContinuation(result)) {
                        // Remove the backslash continuing the previous line onto this one. Like
                        // in a shell, the words stay apart only if there was a space around it.
                        result.setLength(result.length() - 1);
                        separate = start > 0 || (result.length() > 0 && result.charAt(result.length() - 1) == ' ');
                    }
                    trimTrailingSpaces(result);
                    if (separate) result.append(' ');
                }
                result.append(line, start, end);
                first = false;
            }
            line.setLength(0);
        }
        return result.toString();
    }

    /** Whether {@code text} ends with an odd number of backslashes, so its last one escapes the line break. */
    static boolean endsWithContinuation(@NonNull CharSequence text) {
        int count = 0;
        for (int i = text.length() - 1; i >= 0 && text.charAt(i) == '\\'; i--) count++;
        return count % 2 == 1;
    }

    private static void trimTrailingSpaces(@NonNull StringBuilder builder) {
        int end = builder.length();
        while (end > 0 && builder.charAt(end - 1) == ' ') end--;
        builder.setLength(end);
    }

    /** The preview of pasted text, see {@link #preview(String)}. */
    public static final class Preview {
        /** The text to show, at most {@link #PREVIEW_MAX_LINES} lines. */
        @NonNull public final String text;
        /** The number of lines of the pasted text. */
        public final int totalLines;
        /** The number of lines in {@link #text}. */
        public final int shownLines;
        /** Whether a shown line was cut at {@link #PREVIEW_MAX_LINE_LENGTH} characters. */
        public final boolean lineCut;
        /** Whether the pasted text has control characters. */
        public final boolean hasControlCharacters;
        /** Whether the pasted text has line breaks. */
        public final boolean hasLineBreaks;

        Preview(@NonNull String text, int totalLines, int shownLines, boolean lineCut,
                boolean hasControlCharacters, boolean hasLineBreaks) {
            this.text = text;
            this.totalLines = totalLines;
            this.shownLines = shownLines;
            this.lineCut = lineCut;
            this.hasControlCharacters = hasControlCharacters;
            this.hasLineBreaks = hasLineBreaks;
        }

        /** Whether lines are left out of {@link #text}. */
        public boolean isTruncated() {
            return shownLines < totalLines;
        }
    }

}
