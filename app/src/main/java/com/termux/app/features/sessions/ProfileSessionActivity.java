package com.termux.app.features.sessions;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.termux.app.TermuxActivity;

/**
 * Opened by a launcher shortcut of a profile or the New session tile: asks to start a session,
 * with the profile of the intent if it has one, shows {@link TermuxActivity} and finishes.
 *
 * Not exported, so other apps can't use it. The session is started by
 * {@link ProfilesActivity#startPendingSession}, like a session started from the profiles manager,
 * whether TermuxActivity is visible, in the background, recreated or not running.
 */
public class ProfileSessionActivity extends Activity {

    /** The action of the intents, which launcher shortcuts must have. */
    static final String ACTION_NEW_SESSION = "com.termux.app.features.sessions.NEW_SESSION";

    /** The {@link TerminalProfile#id} of the profile to start the session with, if any. */
    static final String EXTRA_PROFILE_ID = "profile_id";

    /** An intent that starts a session with the profile with {@code profileId}, or like New session if {@code null}. */
    @NonNull
    static Intent newIntent(@NonNull Context context, @Nullable String profileId) {
        Intent intent = new Intent(context, ProfileSessionActivity.class).setAction(ACTION_NEW_SESSION);
        if (profileId != null) intent.putExtra(EXTRA_PROFILE_ID, profileId);
        return intent;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Not again if Android recreates the activity.
        if (savedInstanceState == null) {
            String profileId = null;
            try {
                profileId = getIntent() != null ? getIntent().getStringExtra(EXTRA_PROFILE_ID) : null;
            } catch (RuntimeException e) {
                // Bad extras, start a session like New session.
            }
            ProfilesActivity.requestSession(profileId);
            if (profileId != null) ProfileShortcuts.reportUsed(this, profileId);

            // TermuxActivity does not start again if it is visible, like behind the notification shade.
            TermuxActivity activity = SessionNotifications.getVisibleActivity();
            if (activity != null && !activity.isFinishing()) ProfilesActivity.startPendingSession(activity);

            TermuxActivity.startTermuxActivity(this);
        }
        finish();
    }

}
