package com.termux.app.features.sessions;

import android.content.Context;

import com.termux.app.features.theme.TermuxTheme;
import com.termux.app.features.theme.TermuxThemeManager;
import com.termux.shared.termux.TermuxConstants;
import com.termux.terminal.TerminalColorScheme;
import com.termux.terminal.TextStyle;

import org.json.JSONObject;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public class TerminalProfileTest {

    @Test
    public void testJsonRoundTrip() throws Exception {
        TerminalProfile profile = new TerminalProfile("id-1");
        profile.name = "Work";
        profile.shell = "zsh";
        profile.workingDirectory = "~/work";
        profile.startupCommands = "cd src\nexport A=1";
        profile.colorSchemeId = "dracula";
        profile.fontSize = 14;

        TerminalProfile copy = TerminalProfile.fromJson(new JSONObject(profile.toJson().toString()));
        Assert.assertNotNull(copy);
        Assert.assertEquals("id-1", copy.id);
        Assert.assertEquals("Work", copy.name);
        Assert.assertEquals("zsh", copy.shell);
        Assert.assertEquals("~/work", copy.workingDirectory);
        Assert.assertEquals("cd src\nexport A=1", copy.startupCommands);
        Assert.assertEquals("dracula", copy.colorSchemeId);
        Assert.assertEquals(14, copy.fontSize);
    }

    @Test
    public void testInvalidJson() throws Exception {
        Assert.assertNull(TerminalProfile.fromJson(new JSONObject("{\"name\": \"no id\"}")));
        TerminalProfile profile = TerminalProfile.fromJson(new JSONObject("{\"id\": \"x\", \"fontSize\": 1000}"));
        Assert.assertNotNull(profile);
        Assert.assertEquals(TerminalProfile.SHELL_DEFAULT, profile.shell);
        Assert.assertEquals(TerminalProfile.MAX_FONT_SIZE, profile.fontSize);
    }

    @Test
    public void testClampFontSize() {
        Assert.assertEquals(0, TerminalProfile.clampFontSize(0));
        Assert.assertEquals(0, TerminalProfile.clampFontSize(-3));
        Assert.assertEquals(TerminalProfile.MIN_FONT_SIZE, TerminalProfile.clampFontSize(1));
        Assert.assertEquals(12, TerminalProfile.clampFontSize(12));
    }

    @Test
    public void testProfileFontSize() {
        TerminalProfile profile = new TerminalProfile("id-1");
        // No profile, or a profile without font size: the terminal font size.
        Assert.assertEquals(30, ProfileAppearance.getFontSize(null, 2f, 30, false));
        Assert.assertEquals(30, ProfileAppearance.getFontSize(profile, 2f, 30, false));
        profile.fontSize = 14;
        Assert.assertEquals(28, ProfileAppearance.getFontSize(profile, 2f, 30, false));
        Assert.assertEquals(21, ProfileAppearance.getFontSize(profile, 1.5f, 30, false));
        // Both panes of the split screen use the terminal font size.
        Assert.assertEquals(30, ProfileAppearance.getFontSize(profile, 2f, 30, true));
        // Font sizes out of range, like from a changed preferences file, are clamped.
        profile.fontSize = 500;
        Assert.assertEquals(TerminalProfile.MAX_FONT_SIZE * 2, ProfileAppearance.getFontSize(profile, 2f, 30, false));
        profile.fontSize = 1;
        Assert.assertEquals(TerminalProfile.MIN_FONT_SIZE * 2, ProfileAppearance.getFontSize(profile, 2f, 30, false));
    }

    @Test
    public void testProfileColorScheme() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        // The default colors, and unknown ids like from the old free text field, use the terminal colors.
        Assert.assertNull(TermuxThemeManager.getColorScheme(context, null));
        Assert.assertNull(TermuxThemeManager.getColorScheme(context, ""));
        Assert.assertNull(TermuxThemeManager.getColorScheme(context, "dracula"));
        Assert.assertNull(TermuxThemeManager.getColorScheme(context, "../../shared_prefs/x"));

        TermuxTheme ocean = TermuxThemeManager.findTheme(context, "re-ocean");
        Assert.assertNotNull(ocean);
        TerminalColorScheme scheme = TermuxThemeManager.getColorScheme(context, "re-ocean");
        Assert.assertNotNull(scheme);
        Assert.assertEquals(ocean.background, scheme.mDefaultColors[TextStyle.COLOR_INDEX_BACKGROUND]);
        // The same scheme, so sessions with the same colors are not reset.
        Assert.assertSame(scheme, TermuxThemeManager.getColorScheme(context, "re-ocean"));

        // A saved theme, found after it is saved and not after it is deleted.
        Assert.assertNull(TermuxThemeManager.getColorScheme(context, "user-prod"));
        TermuxTheme prod = ocean.copy("user-prod", "Prod");
        prod.background = 0xFF400000;
        TermuxThemeManager.saveUserTheme(context, prod);
        TerminalColorScheme prodScheme = TermuxThemeManager.getColorScheme(context, "user-prod");
        Assert.assertNotNull(prodScheme);
        Assert.assertEquals(0xFF400000, prodScheme.mDefaultColors[TextStyle.COLOR_INDEX_BACKGROUND]);
        TermuxThemeManager.deleteUserTheme(context, "user-prod");
        Assert.assertNull(TermuxThemeManager.getColorScheme(context, "user-prod"));

        Assert.assertTrue(ProfileAppearance.isSameScheme(null, null));
        TerminalColorScheme sameColors = new TerminalColorScheme();
        sameColors.updateWith(ocean.toProperties());
        Assert.assertTrue(ProfileAppearance.isSameScheme(scheme, sameColors));
        Assert.assertFalse(ProfileAppearance.isSameScheme(scheme, null));
        Assert.assertFalse(ProfileAppearance.isSameScheme(scheme, prodScheme));
    }

    @Test
    public void testExpandHome() {
        String home = TermuxConstants.TERMUX_HOME_DIR_PATH;
        Assert.assertNull(SessionStartup.expandHome(null));
        Assert.assertNull(SessionStartup.expandHome("  "));
        Assert.assertEquals(home, SessionStartup.expandHome("~"));
        Assert.assertEquals(home + "/src", SessionStartup.expandHome("~/src"));
        Assert.assertEquals(home + "/src", SessionStartup.expandHome("$HOME/src"));
        Assert.assertEquals("/sdcard", SessionStartup.expandHome(" /sdcard "));
    }

    @Test
    public void testProfileStartupFilePath() {
        Assert.assertEquals(SessionStartup.PROFILES_DIR_PATH + "/abc-1.sh", SessionStartup.getProfileStartupFilePath("abc-1"));
        // Ids can't be used to write files outside of the profiles directory.
        Assert.assertEquals(SessionStartup.PROFILES_DIR_PATH + "/___x.sh", SessionStartup.getProfileStartupFilePath("../x"));
    }

}
