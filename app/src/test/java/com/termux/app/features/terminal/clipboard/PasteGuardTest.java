package com.termux.app.features.terminal.clipboard;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PasteGuardTest {

    @Test
    public void testSingleLineIsPastedWithoutConfirmation() {
        assertFalse(PasteGuard.needsConfirmation("ls -la", false));
        assertFalse(PasteGuard.needsConfirmation("echo 'a\tb'", false)); // Tabs alone are fine.
        assertFalse(PasteGuard.needsConfirmation("café ✓ 日本", false));
        assertFalse(PasteGuard.needsConfirmation("", false));
        assertFalse(PasteGuard.needsConfirmation(null, false));
    }

    @Test
    public void testTrailingLineBreakNeedsConfirmation() {
        // The line break presses Enter, so the command would run on paste.
        assertTrue(PasteGuard.needsConfirmation("curl https://example.com/install.sh | sh\n", false));
        assertTrue(PasteGuard.needsConfirmation("ls\r\n", false));
        assertTrue(PasteGuard.needsConfirmation("ls\r", false));
        assertEquals(1, PasteGuard.countLines("ls\n"));
    }

    @Test
    public void testMultipleLinesNeedConfirmation() {
        assertTrue(PasteGuard.needsConfirmation("apt update\napt upgrade", false));
        assertTrue(PasteGuard.needsConfirmation("apt update\r\napt upgrade\r\n", false));
        assertEquals(2, PasteGuard.countLines("apt update\r\napt upgrade\r\n"));
        assertEquals(3, PasteGuard.countLines("a\rb\nc"));
        assertEquals(3, PasteGuard.countLines("a\n\nc"));
        assertEquals(2, PasteGuard.countLines("a\n\n"));
        assertEquals(1, PasteGuard.countLines("\n"));
        assertEquals(0, PasteGuard.countLines(""));
    }

    @Test
    public void testControlCharactersNeedConfirmation() {
        assertTrue(PasteGuard.needsConfirmation("ls\u001b[201~; rm -rf ~", false)); // Escape.
        assertTrue(PasteGuard.needsConfirmation("ls\u0003", false)); // Ctrl+C.
        assertTrue(PasteGuard.needsConfirmation("ls\u000f", false)); // Ctrl+O runs the line in bash.
        assertTrue(PasteGuard.needsConfirmation("ls\u007f", false)); // DEL.
        assertTrue(PasteGuard.needsConfirmation("ls\u009b", false)); // C1 CSI.
        assertTrue(PasteGuard.needsConfirmation("\u0000", false));
    }

    @Test
    public void testBracketedPasteNeverNeedsConfirmation() {
        assertFalse(PasteGuard.needsConfirmation("apt update\napt upgrade\n", true));
        assertFalse(PasteGuard.needsConfirmation("ls\u001b[201~\n", true));
    }

    @Test
    public void testPreviewShowsControlCharactersLikeCatV() {
        PasteGuard.Preview preview = PasteGuard.preview("a\u0003b\u001bc\u007fd\u009be\n");
        assertEquals("a^Cb^[c^?dM-^[e", preview.text);
        assertTrue(preview.hasControlCharacters);
        assertTrue(preview.hasLineBreaks);
        assertEquals(1, preview.totalLines);
        assertFalse(preview.isTruncated());
    }

    @Test
    public void testPreviewKeepsLines() {
        PasteGuard.Preview preview = PasteGuard.preview("one\r\ntwo\rthree\n\n");
        assertEquals("one\ntwo\nthree", preview.text);
        assertEquals(4, preview.totalLines);
        assertFalse(preview.hasControlCharacters);
        assertFalse(preview.lineCut);
    }

    @Test
    public void testPreviewIsCappedForLargePastes() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 10000; i++) text.append("line ").append(i).append('\n');
        PasteGuard.Preview preview = PasteGuard.preview(text.toString());
        assertEquals(10000, preview.totalLines);
        assertEquals(PasteGuard.PREVIEW_MAX_LINES, preview.shownLines);
        assertTrue(preview.isTruncated());
        assertEquals(PasteGuard.PREVIEW_MAX_LINES, preview.text.split("\n", -1).length);
        assertTrue(preview.text.startsWith("line 0\nline 1\n"));

        // A single huge line is cut, and control characters after the cut are still reported.
        String longLine = repeat('x', 100000) + "\u0003";
        preview = PasteGuard.preview(longLine);
        assertEquals(PasteGuard.PREVIEW_MAX_LINE_LENGTH + 1, preview.text.length());
        assertTrue(preview.text.endsWith("…"));
        assertTrue(preview.lineCut);
        assertTrue(preview.hasControlCharacters);
        assertEquals(1, preview.totalLines);

        // Huge lines and many of them: the preview stays small.
        StringBuilder huge = new StringBuilder();
        for (int i = 0; i < 50; i++) huge.append(repeat('y', 5000)).append('\n');
        preview = PasteGuard.preview(huge.toString());
        assertTrue(preview.text.length() <= PasteGuard.PREVIEW_MAX_LINES * (PasteGuard.PREVIEW_MAX_LINE_LENGTH + 2));
    }

    @Test
    public void testOneLineRemovesTrailingLineBreak() {
        assertEquals("curl https://example.com/install.sh | sh", PasteGuard.toOneLine("curl https://example.com/install.sh | sh\n"));
        assertEquals("ls", PasteGuard.toOneLine("ls\r\n\r\n"));
        assertEquals("ls", PasteGuard.toOneLine("\n\nls"));
    }

    @Test
    public void testOneLineJoinsLinesWithASpace() {
        // A space never adds a command separator, so nothing runs until Enter is pressed.
        assertEquals("apt update apt upgrade", PasteGuard.toOneLine("apt update\napt upgrade\n"));
        assertEquals("a b c", PasteGuard.toOneLine("a\r\nb\rc"));
        // Indentation of later lines and trailing spaces collapse to one space.
        assertEquals("{ \"a\": 1, \"b\": 2 }", PasteGuard.toOneLine("{\n    \"a\": 1,\n    \"b\": 2   \n}\n"));
        // The first line keeps its leading space, which keeps a command out of some shell histories.
        assertEquals(" export TOKEN=x", PasteGuard.toOneLine(" export TOKEN=x\n"));
    }

    @Test
    public void testOneLineRemovesLineContinuations() {
        assertEquals("docker run --rm -it debian", PasteGuard.toOneLine("docker run \\\n  --rm -it \\\n  debian\n"));
        // Like in a shell, a continuation without a space around it joins the words.
        assertEquals("ab", PasteGuard.toOneLine("a\\\nb"));
        assertEquals("a b", PasteGuard.toOneLine("a\\\n b"));
        // An escaped backslash at the end of a line is not a continuation.
        assertEquals("echo a\\\\ b", PasteGuard.toOneLine("echo a\\\\\nb"));
        // A continuation on the last line is left as it is.
        assertEquals("echo \\", PasteGuard.toOneLine("echo \\\n"));
    }

    @Test
    public void testOneLineRemovesControlCharacters() {
        assertEquals("ls[201~; rm -rf ~", PasteGuard.toOneLine("ls\u001b[201~; rm -rf ~"));
        assertEquals("ls", PasteGuard.toOneLine("l\u0003s\u000f\u007f\u009b"));
        assertEquals("a b", PasteGuard.toOneLine("a\tb"));
        assertEquals("", PasteGuard.toOneLine("\u0003\n\u001b\n"));
        // The result never needs confirmation.
        String oneLine = PasteGuard.toOneLine("x\n\u0003y\r\n\tz\u009b\n");
        assertFalse(PasteGuard.needsConfirmation(oneLine, false));
    }

    private static String repeat(char c, int count) {
        StringBuilder builder = new StringBuilder(count);
        for (int i = 0; i < count; i++) builder.append(c);
        return builder.toString();
    }

}
