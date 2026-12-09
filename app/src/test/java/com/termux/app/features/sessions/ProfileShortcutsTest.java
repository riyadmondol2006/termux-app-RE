package com.termux.app.features.sessions;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class ProfileShortcutsTest {

    private static TerminalProfile profile(String id, String name) {
        TerminalProfile profile = new TerminalProfile(id);
        profile.name = name;
        return profile;
    }

    private static List<String> ids(List<TerminalProfile> profiles) {
        List<String> ids = new ArrayList<>();
        for (TerminalProfile profile : profiles) ids.add(profile.id);
        return ids;
    }

    private static final List<TerminalProfile> PROFILES = Arrays.asList(
        profile("a", "Local"), profile("b", "ssh prod"), profile("c", "Build"), profile("d", "Notes"));

    @Test
    public void testDefaultProfileFirstThenListOrder() {
        Assert.assertEquals(Arrays.asList("c", "a", "b"), ids(ProfileShortcuts.selectProfiles(PROFILES, "c", 3)));
        Assert.assertEquals(Arrays.asList("a", "b", "c"), ids(ProfileShortcuts.selectProfiles(PROFILES, "a", 3)));
        Assert.assertEquals(Arrays.asList("d", "a"), ids(ProfileShortcuts.selectProfiles(PROFILES, "d", 2)));
    }

    @Test
    public void testWithoutDefaultProfile() {
        Assert.assertEquals(Arrays.asList("a", "b", "c"), ids(ProfileShortcuts.selectProfiles(PROFILES, null, 3)));
        // A default profile that was deleted.
        Assert.assertEquals(Arrays.asList("a", "b", "c"), ids(ProfileShortcuts.selectProfiles(PROFILES, "gone", 3)));
    }

    @Test
    public void testFewProfilesOrNoSlots() {
        Assert.assertEquals(Collections.singletonList("a"), ids(ProfileShortcuts.selectProfiles(PROFILES.subList(0, 1), "a", 3)));
        Assert.assertTrue(ProfileShortcuts.selectProfiles(Collections.emptyList(), "a", 3).isEmpty());
        Assert.assertTrue(ProfileShortcuts.selectProfiles(PROFILES, "a", 0).isEmpty());
        Assert.assertTrue(ProfileShortcuts.selectProfiles(PROFILES, "a", -2).isEmpty());
    }

    @Test
    public void testStaleProfileIdIsNotFound() {
        Assert.assertEquals("b", ProfileShortcuts.findProfile(PROFILES, "b").id);
        Assert.assertNull(ProfileShortcuts.findProfile(PROFILES, "deleted"));
        Assert.assertNull(ProfileShortcuts.findProfile(PROFILES, null));
    }

    @Test
    public void testShortcutIds() {
        Assert.assertEquals("profile:abc", ProfileShortcuts.getShortcutId("abc"));
        Assert.assertEquals("abc", ProfileShortcuts.getProfileId("profile:abc"));
        Assert.assertNull(ProfileShortcuts.getProfileId("profile:"));
        Assert.assertNull(ProfileShortcuts.getProfileId("new_session"));
        Assert.assertNull(ProfileShortcuts.getProfileId(null));
    }

    @Test
    public void testShortLabel() {
        Assert.assertEquals("ssh prod", ProfileShortcuts.getShortLabel("  ssh\n prod ", "Unnamed"));
        Assert.assertEquals("Unnamed", ProfileShortcuts.getShortLabel(" \t", "Unnamed"));
    }

    @Test
    public void testPendingSessionExpires() {
        ProfileShortcuts.PendingSession pending = new ProfileShortcuts.PendingSession("a", 1000);
        Assert.assertFalse(pending.isExpired(1000));
        Assert.assertFalse(pending.isExpired(1000 + ProfileShortcuts.PENDING_SESSION_TIMEOUT));
        Assert.assertTrue(pending.isExpired(1001 + ProfileShortcuts.PENDING_SESSION_TIMEOUT));
        // The clock of another boot.
        Assert.assertTrue(pending.isExpired(999));
    }

    @Test
    public void testPublishedShortcuts() {
        Context context = RuntimeEnvironment.getApplication();
        ShortcutManager manager = context.getSystemService(ShortcutManager.class);

        ProfileShortcuts.Api25.publish(context, ProfileShortcuts.getShortcutProfiles(PROFILES, "c", "Unnamed"));

        List<ShortcutInfo> shortcuts = new ArrayList<>(manager.getDynamicShortcuts());
        shortcuts.sort((first, second) -> Integer.compare(first.getRank(), second.getRank()));
        Assert.assertEquals(ProfileShortcuts.MAX_SHORTCUTS, shortcuts.size());
        Assert.assertEquals("profile:c", shortcuts.get(0).getId());
        Assert.assertEquals("profile:a", shortcuts.get(1).getId());
        Assert.assertEquals("profile:b", shortcuts.get(2).getId());
        Assert.assertEquals("Build", shortcuts.get(0).getShortLabel().toString());

        // The intent only has the profile id, for the activity that is not exported.
        Intent intent = shortcuts.get(0).getIntent();
        Assert.assertNotNull(intent);
        Assert.assertEquals(ProfileSessionActivity.ACTION_NEW_SESSION, intent.getAction());
        Assert.assertEquals(ProfileSessionActivity.class.getName(), intent.getComponent().getClassName());
        Assert.assertEquals("c", intent.getStringExtra(ProfileSessionActivity.EXTRA_PROFILE_ID));
        Assert.assertEquals(1, intent.getExtras().size());

        // All profiles deleted.
        ProfileShortcuts.Api25.publish(context, ProfileShortcuts.getShortcutProfiles(Collections.emptyList(), null, "Unnamed"));
        Assert.assertTrue(manager.getDynamicShortcuts().isEmpty());
    }

    @Test
    public void testPublishedShortcutsFitNextToStaticShortcuts() {
        Context context = RuntimeEnvironment.getApplication();
        ShortcutManager manager = context.getSystemService(ShortcutManager.class);
        List<ShortcutInfo> manifestShortcuts = new ArrayList<>();
        for (String id : new String[]{"new_session", "new_failsafe_session", "settings", "other"})
            manifestShortcuts.add(new ShortcutInfo.Builder(context, id).setShortLabel(id).setIntent(new Intent(Intent.ACTION_RUN)).build());
        Shadows.shadowOf(manager).setManifestShortcuts(manifestShortcuts);

        ProfileShortcuts.Api25.publish(context, ProfileShortcuts.getShortcutProfiles(PROFILES, "c", "Unnamed"));

        int slots = manager.getMaxShortcutCountPerActivity() - manifestShortcuts.size();
        Assert.assertEquals(Math.max(0, Math.min(ProfileShortcuts.MAX_SHORTCUTS, slots)), manager.getDynamicShortcuts().size());
    }

    @Test
    public void testIntentWithoutProfile() {
        Intent intent = ProfileSessionActivity.newIntent(RuntimeEnvironment.getApplication(), null);
        Assert.assertEquals(ProfileSessionActivity.ACTION_NEW_SESSION, intent.getAction());
        Assert.assertFalse(intent.hasExtra(ProfileSessionActivity.EXTRA_PROFILE_ID));
    }

}
