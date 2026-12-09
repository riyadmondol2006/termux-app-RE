package com.termux.terminal;

import android.view.KeyEvent;

import junit.framework.TestCase;

public class KeyHandlerTest extends TestCase {

	private static String stringToHex(String s) {
		if (s == null) return null;
		StringBuilder buffer = new StringBuilder();
		for (int i = 0; i < s.length(); i++) {
			if (buffer.length() > 0) {
				buffer.append(" ");
			}
			buffer.append("0x");
			buffer.append(Integer.toHexString(s.charAt(i)));
		}
		return buffer.toString();
	}

	private static void assertKeysEquals(String expected, String actual) {
		if (!expected.equals(actual)) {
			assertEquals(stringToHex(expected), stringToHex(actual));
		}
	}

	/** See http://pubs.opengroup.org/onlinepubs/7990989799/xcurses/terminfo.html */
	public void testTermCaps() {
		// Backspace.
		assertKeysEquals("\u007f", KeyHandler.getCodeFromTermcap("kb", false, false));

		// Back tab.
		assertKeysEquals("\033[Z", KeyHandler.getCodeFromTermcap("kB", false, false));

		// Arrow keys (up/down/right/left):
		assertKeysEquals("\033[A", KeyHandler.getCodeFromTermcap("ku", false, false));
		assertKeysEquals("\033[B", KeyHandler.getCodeFromTermcap("kd", false, false));
		assertKeysEquals("\033[C", KeyHandler.getCodeFromTermcap("kr", false, false));
		assertKeysEquals("\033[D", KeyHandler.getCodeFromTermcap("kl", false, false));
		// .. shifted:
		assertKeysEquals("\033[1;2A", KeyHandler.getCodeFromTermcap("kUP", false, false));
		assertKeysEquals("\033[1;2B", KeyHandler.getCodeFromTermcap("kDN", false, false));
		assertKeysEquals("\033[1;2C", KeyHandler.getCodeFromTermcap("%i", false, false));
		assertKeysEquals("\033[1;2D", KeyHandler.getCodeFromTermcap("#4", false, false));

		// Home/end keys:
		assertKeysEquals("\033[H", KeyHandler.getCodeFromTermcap("kh", false, false));
		assertKeysEquals("\033[F", KeyHandler.getCodeFromTermcap("@7", false, false));
		// ... shifted:
		assertKeysEquals("\033[1;2H", KeyHandler.getCodeFromTermcap("#2", false, false));
		assertKeysEquals("\033[1;2F", KeyHandler.getCodeFromTermcap("*7", false, false));

		// The traditional keyboard keypad:
		// [Insert] [Home] [Page Up ]
		// [Delete] [End] [Page Down]
		//
		// Termcap names (with xterm response in parenthesis):
		// K1=Upper left of keypad (xterm sends same "<ESC>[H" = Home).
		// K2=Center of keypad (xterm sends invalid response).
		// K3=Upper right of keypad (xterm sends "<ESC>[5~" = Page Up).
		// K4=Lower left of keypad (xterm sends "<ESC>[F" = End key).
		// K5=Lower right of keypad (xterm sends "<ESC>[6~" = Page Down).
		//
		// vim/neovim (runtime/doc/term.txt):
		// t_K1 <kHome> keypad home key
		// t_K3 <kPageUp> keypad page-up key
		// t_K4 <kEnd> keypad end key
		// t_K5 <kPageDown> keypad page-down key
		//
		assertKeysEquals("\033[H", KeyHandler.getCodeFromTermcap("K1", false, false));
		assertKeysEquals("\033OH", KeyHandler.getCodeFromTermcap("K1", true, false));
		assertKeysEquals("\033[5~", KeyHandler.getCodeFromTermcap("K3", false, false));
		assertKeysEquals("\033[F", KeyHandler.getCodeFromTermcap("K4", false, false));
		assertKeysEquals("\033OF", KeyHandler.getCodeFromTermcap("K4", true, false));
		assertKeysEquals("\033[6~", KeyHandler.getCodeFromTermcap("K5", false, false));

		// Function keys F1-F12:
		assertKeysEquals("\033OP", KeyHandler.getCodeFromTermcap("k1", false, false));
		assertKeysEquals("\033OQ", KeyHandler.getCodeFromTermcap("k2", false, false));
		assertKeysEquals("\033OR", KeyHandler.getCodeFromTermcap("k3", false, false));
		assertKeysEquals("\033OS", KeyHandler.getCodeFromTermcap("k4", false, false));
		assertKeysEquals("\033[15~", KeyHandler.getCodeFromTermcap("k5", false, false));
		assertKeysEquals("\033[17~", KeyHandler.getCodeFromTermcap("k6", false, false));
		assertKeysEquals("\033[18~", KeyHandler.getCodeFromTermcap("k7", false, false));
		assertKeysEquals("\033[19~", KeyHandler.getCodeFromTermcap("k8", false, false));
		assertKeysEquals("\033[20~", KeyHandler.getCodeFromTermcap("k9", false, false));
		assertKeysEquals("\033[21~", KeyHandler.getCodeFromTermcap("k;", false, false));
		assertKeysEquals("\033[23~", KeyHandler.getCodeFromTermcap("F1", false, false));
		assertKeysEquals("\033[24~", KeyHandler.getCodeFromTermcap("F2", false, false));
		// Function keys F13-F24 (same as shifted F1-F12):
		assertKeysEquals("\033[1;2P", KeyHandler.getCodeFromTermcap("F3", false, false));
		assertKeysEquals("\033[1;2Q", KeyHandler.getCodeFromTermcap("F4", false, false));
		assertKeysEquals("\033[1;2R", KeyHandler.getCodeFromTermcap("F5", false, false));
		assertKeysEquals("\033[1;2S", KeyHandler.getCodeFromTermcap("F6", false, false));
		assertKeysEquals("\033[15;2~", KeyHandler.getCodeFromTermcap("F7", false, false));
		assertKeysEquals("\033[17;2~", KeyHandler.getCodeFromTermcap("F8", false, false));
		assertKeysEquals("\033[18;2~", KeyHandler.getCodeFromTermcap("F9", false, false));
		assertKeysEquals("\033[19;2~", KeyHandler.getCodeFromTermcap("FA", false, false));
		assertKeysEquals("\033[20;2~", KeyHandler.getCodeFromTermcap("FB", false, false));
		assertKeysEquals("\033[21;2~", KeyHandler.getCodeFromTermcap("FC", false, false));
		assertKeysEquals("\033[23;2~", KeyHandler.getCodeFromTermcap("FD", false, false));
		assertKeysEquals("\033[24;2~", KeyHandler.getCodeFromTermcap("FE", false, false));
	}

	public void testKeyCodes() {
		// Return sends carriage return (\r), which normally gets translated by the device driver to newline (\n) unless the ICRNL termios
		// flag has been set.
		assertKeysEquals("\r", KeyHandler.getCode(KeyEvent.KEYCODE_ENTER, 0, false, false));

		// Backspace.
		assertKeysEquals("\u007f", KeyHandler.getCode(KeyEvent.KEYCODE_DEL, 0, false, false));

		// Space.
		assertNull(KeyHandler.getCode(KeyEvent.KEYCODE_SPACE, 0, false, false));
		assertKeysEquals("\u0000", KeyHandler.getCode(KeyEvent.KEYCODE_SPACE, KeyHandler.KEYMOD_CTRL, false, false));

		// Back tab.
		assertKeysEquals("\033[Z", KeyHandler.getCode(KeyEvent.KEYCODE_TAB, KeyHandler.KEYMOD_SHIFT, false, false));

		// Arrow keys (up/down/right/left):
		assertKeysEquals("\033[A", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_UP, 0, false, false));
		assertKeysEquals("\033[B", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_DOWN, 0, false, false));
		assertKeysEquals("\033[C", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_RIGHT, 0, false, false));
		assertKeysEquals("\033[D", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_LEFT, 0, false, false));
		// .. shifted:
		assertKeysEquals("\033[1;2A", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_UP, KeyHandler.KEYMOD_SHIFT, false, false));
		assertKeysEquals("\033[1;2B", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_DOWN, KeyHandler.KEYMOD_SHIFT, false, false));
		assertKeysEquals("\033[1;2C", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_RIGHT, KeyHandler.KEYMOD_SHIFT, false, false));
		assertKeysEquals("\033[1;2D", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_LEFT, KeyHandler.KEYMOD_SHIFT, false, false));
		// .. ctrl:ed:
		assertKeysEquals("\033[1;5A", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_UP, KeyHandler.KEYMOD_CTRL, false, false));
		assertKeysEquals("\033[1;5B", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_DOWN, KeyHandler.KEYMOD_CTRL, false, false));
		assertKeysEquals("\033[1;5C", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_RIGHT, KeyHandler.KEYMOD_CTRL, false, false));
		assertKeysEquals("\033[1;5D", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_LEFT, KeyHandler.KEYMOD_CTRL, false, false));
		// .. ctrl:ed and shifted:
		int mod = KeyHandler.KEYMOD_CTRL | KeyHandler.KEYMOD_SHIFT;
		assertKeysEquals("\033[1;6A", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_UP, mod, false, false));
		assertKeysEquals("\033[1;6B", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_DOWN, mod, false, false));
		assertKeysEquals("\033[1;6C", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_RIGHT, mod, false, false));
		assertKeysEquals("\033[1;6D", KeyHandler.getCode(KeyEvent.KEYCODE_DPAD_LEFT, mod, false, false));

		// Home/end keys:
		assertKeysEquals("\033[H", KeyHandler.getCode(KeyEvent.KEYCODE_MOVE_HOME, 0, false, false));
		assertKeysEquals("\033[F", KeyHandler.getCode(KeyEvent.KEYCODE_MOVE_END, 0, false, false));
		// ... shifted:
		assertKeysEquals("\033[1;2H", KeyHandler.getCode(KeyEvent.KEYCODE_MOVE_HOME, KeyHandler.KEYMOD_SHIFT, false, false));
		assertKeysEquals("\033[1;2F", KeyHandler.getCode(KeyEvent.KEYCODE_MOVE_END, KeyHandler.KEYMOD_SHIFT, false, false));

		// Function keys F1-F12:
		assertKeysEquals("\033OP", KeyHandler.getCode(KeyEvent.KEYCODE_F1, 0, false, false));
		assertKeysEquals("\033OQ", KeyHandler.getCode(KeyEvent.KEYCODE_F2, 0, false, false));
		assertKeysEquals("\033OR", KeyHandler.getCode(KeyEvent.KEYCODE_F3, 0, false, false));
		assertKeysEquals("\033OS", KeyHandler.getCode(KeyEvent.KEYCODE_F4, 0, false, false));
		assertKeysEquals("\033[15~", KeyHandler.getCode(KeyEvent.KEYCODE_F5, 0, false, false));
		assertKeysEquals("\033[17~", KeyHandler.getCode(KeyEvent.KEYCODE_F6, 0, false, false));
		assertKeysEquals("\033[18~", KeyHandler.getCode(KeyEvent.KEYCODE_F7, 0, false, false));
		assertKeysEquals("\033[19~", KeyHandler.getCode(KeyEvent.KEYCODE_F8, 0, false, false));
		assertKeysEquals("\033[20~", KeyHandler.getCode(KeyEvent.KEYCODE_F9, 0, false, false));
		assertKeysEquals("\033[21~", KeyHandler.getCode(KeyEvent.KEYCODE_F10, 0, false, false));
		assertKeysEquals("\033[23~", KeyHandler.getCode(KeyEvent.KEYCODE_F11, 0, false, false));
		assertKeysEquals("\033[24~", KeyHandler.getCode(KeyEvent.KEYCODE_F12, 0, false, false));
		// Function keys F13-F24 (same as shifted F1-F12):
		assertKeysEquals("\033[1;2P", KeyHandler.getCode(KeyEvent.KEYCODE_F1, KeyHandler.KEYMOD_SHIFT, false, false));
		assertKeysEquals("\033[1;2Q", KeyHandler.getCode(KeyEvent.KEYCODE_F2, KeyHandler.KEYMOD_SHIFT, false, false));
		assertKeysEquals("\033[1;2R", KeyHandler.getCode(KeyEvent.KEYCODE_F3, KeyHandler.KEYMOD_SHIFT, false, false));
		assertKeysEquals("\033[1;2S", KeyHandler.getCode(KeyEvent.KEYCODE_F4, KeyHandler.KEYMOD_SHIFT, false, false));
		assertKeysEquals("\033[15;2~", KeyHandler.getCode(KeyEvent.KEYCODE_F5, KeyHandler.KEYMOD_SHIFT, false, false));
		assertKeysEquals("\033[17;2~", KeyHandler.getCode(KeyEvent.KEYCODE_F6, KeyHandler.KEYMOD_SHIFT, false, false));
		assertKeysEquals("\033[18;2~", KeyHandler.getCode(KeyEvent.KEYCODE_F7, KeyHandler.KEYMOD_SHIFT, false, false));
		assertKeysEquals("\033[19;2~", KeyHandler.getCode(KeyEvent.KEYCODE_F8, KeyHandler.KEYMOD_SHIFT, false, false));
		assertKeysEquals("\033[20;2~", KeyHandler.getCode(KeyEvent.KEYCODE_F9, KeyHandler.KEYMOD_SHIFT, false, false));
		assertKeysEquals("\033[21;2~", KeyHandler.getCode(KeyEvent.KEYCODE_F10, KeyHandler.KEYMOD_SHIFT, false, false));
		assertKeysEquals("\033[23;2~", KeyHandler.getCode(KeyEvent.KEYCODE_F11, KeyHandler.KEYMOD_SHIFT, false, false));
		assertKeysEquals("\033[24;2~", KeyHandler.getCode(KeyEvent.KEYCODE_F12, KeyHandler.KEYMOD_SHIFT, false, false));

		assertKeysEquals("0", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_0, KeyHandler.KEYMOD_NUM_LOCK, false, false));
		assertKeysEquals("1", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_1, KeyHandler.KEYMOD_NUM_LOCK, false, false));
		assertKeysEquals("2", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_2, KeyHandler.KEYMOD_NUM_LOCK, false, false));
		assertKeysEquals("3", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_3, KeyHandler.KEYMOD_NUM_LOCK, false, false));
		assertKeysEquals("4", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_4, KeyHandler.KEYMOD_NUM_LOCK, false, false));
		assertKeysEquals("5", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_5, KeyHandler.KEYMOD_NUM_LOCK, false, false));
		assertKeysEquals("6", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_6, KeyHandler.KEYMOD_NUM_LOCK, false, false));
		assertKeysEquals("7", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_7, KeyHandler.KEYMOD_NUM_LOCK, false, false));
		assertKeysEquals("8", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_8, KeyHandler.KEYMOD_NUM_LOCK, false, false));
		assertKeysEquals("9", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_9, KeyHandler.KEYMOD_NUM_LOCK, false, false));
		assertKeysEquals(",", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_COMMA, KeyHandler.KEYMOD_NUM_LOCK, false, false));
		assertKeysEquals(".", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_DOT, KeyHandler.KEYMOD_NUM_LOCK, false, false));

        assertKeysEquals("\033[2~", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_0, 0, false, false));
        assertKeysEquals("\033[F", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_1, 0, false, false));
        assertKeysEquals("\033[B", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_2, 0, false, false));
        assertKeysEquals("\033[6~", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_3, 0, false, false));
        assertKeysEquals("\033[D", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_4, 0, false, false));
        assertKeysEquals("5", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_5, 0, false, false));
        assertKeysEquals("\033[C", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_6, 0, false, false));
        assertKeysEquals("\033[H", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_7, 0, false, false));
        assertKeysEquals("\033[A", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_8, 0, false, false));
        assertKeysEquals("\033[5~", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_9, 0, false, false));
        assertKeysEquals("\033[3~", KeyHandler.getCode(KeyEvent.KEYCODE_NUMPAD_DOT, 0, false, false));
	}

	public void testCodePointWithCtrl() {
		assertEquals(1, KeyHandler.getCodePointWithCtrl('a'));
		assertEquals(26, KeyHandler.getCodePointWithCtrl('z'));
		assertEquals(1, KeyHandler.getCodePointWithCtrl('A'));
		assertEquals(26, KeyHandler.getCodePointWithCtrl('Z'));
		assertEquals(0, KeyHandler.getCodePointWithCtrl(' '));
		assertEquals(0, KeyHandler.getCodePointWithCtrl('2'));
		assertEquals(27, KeyHandler.getCodePointWithCtrl('['));
		assertEquals(27, KeyHandler.getCodePointWithCtrl('3'));
		assertEquals(28, KeyHandler.getCodePointWithCtrl('\\'));
		assertEquals(28, KeyHandler.getCodePointWithCtrl('4'));
		assertEquals(29, KeyHandler.getCodePointWithCtrl(']'));
		assertEquals(29, KeyHandler.getCodePointWithCtrl('5'));
		assertEquals(30, KeyHandler.getCodePointWithCtrl('^'));
		assertEquals(30, KeyHandler.getCodePointWithCtrl('6'));
		assertEquals(31, KeyHandler.getCodePointWithCtrl('_'));
		assertEquals(31, KeyHandler.getCodePointWithCtrl('7'));
		assertEquals(31, KeyHandler.getCodePointWithCtrl('/'));
		assertEquals(127, KeyHandler.getCodePointWithCtrl('8'));

		// Ctrl+@ should send NUL and Ctrl+? should send DEL (termux/termux-app#3896).
		assertEquals(0, KeyHandler.getCodePointWithCtrl('@'));
		assertEquals(127, KeyHandler.getCodePointWithCtrl('?'));

		// Code points not modified by ctrl.
		assertEquals('1', KeyHandler.getCodePointWithCtrl('1'));
		assertEquals('9', KeyHandler.getCodePointWithCtrl('9'));
		assertEquals('~', KeyHandler.getCodePointWithCtrl('~'));
		assertEquals(0xE9, KeyHandler.getCodePointWithCtrl(0xE9));
		assertEquals(0x1F600, KeyHandler.getCodePointWithCtrl(0x1F600));
	}

	private static final int SHIFT = KeyHandler.KEYMOD_SHIFT;
	private static final int ALT = KeyHandler.KEYMOD_ALT;
	private static final int CTRL = KeyHandler.KEYMOD_CTRL;
	private static final int DISAMBIGUATE = KeyHandler.KEYBOARD_FLAG_DISAMBIGUATE;

	private static String code(int keyCode, int keyMod, boolean cursorApp, int flags) {
		return KeyHandler.getCode(keyCode, keyMod, cursorApp, false, flags);
	}

	/** Without keyboard flags, the keys send what they always did. */
	public void testNoKeyboardFlagsIsLegacy() {
		assertKeysEquals("\r", code(KeyEvent.KEYCODE_ENTER, 0, false, 0));
		assertKeysEquals("\r", code(KeyEvent.KEYCODE_ENTER, SHIFT, false, 0));
		assertKeysEquals("\r", code(KeyEvent.KEYCODE_ENTER, CTRL, false, 0));
		assertKeysEquals("\033\r", code(KeyEvent.KEYCODE_ENTER, ALT, false, 0));
		assertKeysEquals("\t", code(KeyEvent.KEYCODE_TAB, 0, false, 0));
		assertKeysEquals("\t", code(KeyEvent.KEYCODE_TAB, CTRL, false, 0));
		assertKeysEquals("\033[Z", code(KeyEvent.KEYCODE_TAB, SHIFT, false, 0));
		assertKeysEquals("\u007f", code(KeyEvent.KEYCODE_DEL, 0, false, 0));
		assertKeysEquals("\u007f", code(KeyEvent.KEYCODE_DEL, SHIFT, false, 0));
		assertKeysEquals("\b", code(KeyEvent.KEYCODE_DEL, CTRL, false, 0));
		assertKeysEquals("\033\u007f", code(KeyEvent.KEYCODE_DEL, ALT, false, 0));
		assertKeysEquals("\033", code(KeyEvent.KEYCODE_ESCAPE, 0, false, 0));
		assertKeysEquals("\033", code(KeyEvent.KEYCODE_ESCAPE, SHIFT, false, 0));
		assertKeysEquals("\033", code(KeyEvent.KEYCODE_BACK, 0, false, 0));
		assertKeysEquals("\033OA", code(KeyEvent.KEYCODE_DPAD_UP, 0, true, 0));
		assertKeysEquals("\033OH", code(KeyEvent.KEYCODE_MOVE_HOME, 0, true, 0));
		assertKeysEquals("\033OP", code(KeyEvent.KEYCODE_F1, 0, false, 0));
		assertKeysEquals("\033OR", code(KeyEvent.KEYCODE_F3, 0, false, 0));
		assertKeysEquals("\033[1;2R", code(KeyEvent.KEYCODE_F3, SHIFT, false, 0));

		// The old method and flags 0 are the same for every key and modifiers.
		for (int keyCode = 0; keyCode <= 400; keyCode++) {
			for (int keyMod : new int[]{0, SHIFT, ALT, CTRL, SHIFT | ALT, SHIFT | CTRL, ALT | CTRL, SHIFT | ALT | CTRL, KeyHandler.KEYMOD_NUM_LOCK}) {
				for (boolean cursorApp : new boolean[]{false, true}) {
					assertEquals(KeyHandler.getCode(keyCode, keyMod, cursorApp, cursorApp),
						KeyHandler.getCode(keyCode, keyMod, cursorApp, cursorApp, 0));
				}
			}
		}

		// Text keys with Ctrl or Alt are not changed either.
		for (int codePoint = 0; codePoint < 0x3000; codePoint++) {
			assertNull(KeyHandler.getCodePointCode(codePoint, true, false, 0));
			assertNull(KeyHandler.getCodePointCode(codePoint, false, true, 0));
			assertNull(KeyHandler.getCodePointCode(codePoint, true, true, 0));
		}
	}

	/** The "disambiguate escape codes" flag of the kitty keyboard protocol. */
	public void testDisambiguateFunctionalKeys() {
		// Enter, Tab and Backspace without modifiers, and Shift+Tab, are not changed.
		assertKeysEquals("\r", code(KeyEvent.KEYCODE_ENTER, 0, false, DISAMBIGUATE));
		assertKeysEquals("\t", code(KeyEvent.KEYCODE_TAB, 0, false, DISAMBIGUATE));
		assertKeysEquals("\033[Z", code(KeyEvent.KEYCODE_TAB, SHIFT, false, DISAMBIGUATE));
		assertKeysEquals("\u007f", code(KeyEvent.KEYCODE_DEL, 0, false, DISAMBIGUATE));
		// Num lock is not reported.
		assertKeysEquals("\r", code(KeyEvent.KEYCODE_ENTER, KeyHandler.KEYMOD_NUM_LOCK, false, DISAMBIGUATE));

		// With modifiers they are reported with CSI u.
		assertKeysEquals("\033[13;2u", code(KeyEvent.KEYCODE_ENTER, SHIFT, false, DISAMBIGUATE));
		assertKeysEquals("\033[13;2u", code(KeyEvent.KEYCODE_ENTER, SHIFT | KeyHandler.KEYMOD_NUM_LOCK, false, DISAMBIGUATE));
		assertKeysEquals("\033[13;3u", code(KeyEvent.KEYCODE_ENTER, ALT, false, DISAMBIGUATE));
		assertKeysEquals("\033[13;5u", code(KeyEvent.KEYCODE_ENTER, CTRL, false, DISAMBIGUATE));
		assertKeysEquals("\033[13;6u", code(KeyEvent.KEYCODE_ENTER, CTRL | SHIFT, false, DISAMBIGUATE));
		assertKeysEquals("\033[13;8u", code(KeyEvent.KEYCODE_ENTER, CTRL | ALT | SHIFT, false, DISAMBIGUATE));
		assertKeysEquals("\033[9;5u", code(KeyEvent.KEYCODE_TAB, CTRL, false, DISAMBIGUATE));
		assertKeysEquals("\033[9;6u", code(KeyEvent.KEYCODE_TAB, CTRL | SHIFT, false, DISAMBIGUATE));
		assertKeysEquals("\033[9;3u", code(KeyEvent.KEYCODE_TAB, ALT, false, DISAMBIGUATE));
		assertKeysEquals("\033[127;2u", code(KeyEvent.KEYCODE_DEL, SHIFT, false, DISAMBIGUATE));
		assertKeysEquals("\033[127;3u", code(KeyEvent.KEYCODE_DEL, ALT, false, DISAMBIGUATE));
		assertKeysEquals("\033[127;5u", code(KeyEvent.KEYCODE_DEL, CTRL, false, DISAMBIGUATE));

		// Escape is always reported with CSI u, also the back button mapped to it.
		assertKeysEquals("\033[27u", code(KeyEvent.KEYCODE_ESCAPE, 0, false, DISAMBIGUATE));
		assertKeysEquals("\033[27u", code(KeyEvent.KEYCODE_BACK, 0, false, DISAMBIGUATE));
		assertKeysEquals("\033[27;2u", code(KeyEvent.KEYCODE_ESCAPE, SHIFT, false, DISAMBIGUATE));
		assertKeysEquals("\033[27;3u", code(KeyEvent.KEYCODE_ESCAPE, ALT, false, DISAMBIGUATE));
		assertKeysEquals("\033[27;5u", code(KeyEvent.KEYCODE_ESCAPE, CTRL, false, DISAMBIGUATE));

		// No SS3 forms of cursor key mode, and F3 is CSI 13 ~.
		assertKeysEquals("\033[A", code(KeyEvent.KEYCODE_DPAD_UP, 0, true, DISAMBIGUATE));
		assertKeysEquals("\033[B", code(KeyEvent.KEYCODE_DPAD_DOWN, 0, true, DISAMBIGUATE));
		assertKeysEquals("\033[C", code(KeyEvent.KEYCODE_DPAD_RIGHT, 0, true, DISAMBIGUATE));
		assertKeysEquals("\033[D", code(KeyEvent.KEYCODE_DPAD_LEFT, 0, true, DISAMBIGUATE));
		assertKeysEquals("\033[H", code(KeyEvent.KEYCODE_MOVE_HOME, 0, true, DISAMBIGUATE));
		assertKeysEquals("\033[F", code(KeyEvent.KEYCODE_MOVE_END, 0, true, DISAMBIGUATE));
		assertKeysEquals("\033[1;2A", code(KeyEvent.KEYCODE_DPAD_UP, SHIFT, true, DISAMBIGUATE));
		assertKeysEquals("\033[1;5D", code(KeyEvent.KEYCODE_DPAD_LEFT, CTRL, false, DISAMBIGUATE));
		assertKeysEquals("\033[P", code(KeyEvent.KEYCODE_F1, 0, false, DISAMBIGUATE));
		assertKeysEquals("\033[Q", code(KeyEvent.KEYCODE_F2, 0, false, DISAMBIGUATE));
		assertKeysEquals("\033[13~", code(KeyEvent.KEYCODE_F3, 0, false, DISAMBIGUATE));
		assertKeysEquals("\033[S", code(KeyEvent.KEYCODE_F4, 0, false, DISAMBIGUATE));
		assertKeysEquals("\033[1;5P", code(KeyEvent.KEYCODE_F1, CTRL, false, DISAMBIGUATE));
		assertKeysEquals("\033[13;2~", code(KeyEvent.KEYCODE_F3, SHIFT, false, DISAMBIGUATE));

		// Keys that already use the CSI forms, and other keys, are not changed.
		int[] unchanged = {KeyEvent.KEYCODE_F5, KeyEvent.KEYCODE_F12, KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_PAGE_DOWN,
			KeyEvent.KEYCODE_INSERT, KeyEvent.KEYCODE_FORWARD_DEL, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_A,
			KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_NUMPAD_8, KeyEvent.KEYCODE_DPAD_CENTER};
		for (int keyCode : unchanged) {
			for (int keyMod : new int[]{0, SHIFT, ALT, CTRL, SHIFT | CTRL}) {
				assertEquals(KeyHandler.getCode(keyCode, keyMod, true, true), KeyHandler.getCode(keyCode, keyMod, true, true, DISAMBIGUATE));
			}
		}
	}

	public void testDisambiguateTextKeys() {
		assertKeysEquals("\033[97;5u", KeyHandler.getCodePointCode('a', true, false, DISAMBIGUATE));
		assertKeysEquals("\033[99;5u", KeyHandler.getCodePointCode('c', true, false, DISAMBIGUATE));
		assertKeysEquals("\033[97;3u", KeyHandler.getCodePointCode('a', false, true, DISAMBIGUATE));
		assertKeysEquals("\033[97;7u", KeyHandler.getCodePointCode('a', true, true, DISAMBIGUATE));
		// Shifted letters are reported with their un-shifted key and Shift.
		assertKeysEquals("\033[97;4u", KeyHandler.getCodePointCode('A', false, true, DISAMBIGUATE));
		assertKeysEquals("\033[97;6u", KeyHandler.getCodePointCode('A', true, false, DISAMBIGUATE));
		assertKeysEquals("\033[49;3u", KeyHandler.getCodePointCode('1', false, true, DISAMBIGUATE));
		assertKeysEquals("\033[47;5u", KeyHandler.getCodePointCode('/', true, false, DISAMBIGUATE));
		assertKeysEquals("\033[91;5u", KeyHandler.getCodePointCode('[', true, false, DISAMBIGUATE));
		assertKeysEquals("\033[92;5u", KeyHandler.getCodePointCode('\\', true, false, DISAMBIGUATE));
		assertKeysEquals("\033[96;3u", KeyHandler.getCodePointCode('`', false, true, DISAMBIGUATE));

		// Without Ctrl or Alt, text is text.
		assertNull(KeyHandler.getCodePointCode('a', false, false, DISAMBIGUATE));
		assertNull(KeyHandler.getCodePointCode('A', false, false, DISAMBIGUATE));
		// Not legacy text keys: the shifted symbols, whose key is not known, space and other characters.
		assertNull(KeyHandler.getCodePointCode('$', false, true, DISAMBIGUATE));
		assertNull(KeyHandler.getCodePointCode('?', true, false, DISAMBIGUATE));
		assertNull(KeyHandler.getCodePointCode(' ', true, false, DISAMBIGUATE));
		assertNull(KeyHandler.getCodePointCode('\u00e9', false, true, DISAMBIGUATE));
		assertNull(KeyHandler.getCodePointCode(27, true, false, DISAMBIGUATE));
	}

}
