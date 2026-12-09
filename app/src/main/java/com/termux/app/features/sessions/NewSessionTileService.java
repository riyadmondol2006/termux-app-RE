package com.termux.app.features.sessions;

import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import androidx.annotation.NonNull;

import com.termux.R;
import com.termux.shared.logger.Logger;

/**
 * The New session Quick Settings tile: starts a session like the New session button, with the
 * profile used for New session if there is one, and shows the terminal.
 *
 * Only the system can bind the service, and the session is started by the not exported
 * {@link ProfileSessionActivity}.
 */
public class NewSessionTileService extends TileService {

    private static final String LOG_TAG = "NewSessionTileService";

    @Override
    public void onStartListening() {
        super.onStartListening();
        Tile tile = getQsTile();
        if (tile == null) return;
        tile.setState(Tile.STATE_INACTIVE);
        tile.setLabel(getString(R.string.feature_sessions_tile_label));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            tile.setSubtitle(getString(R.string.application_name));
        tile.updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        // Don't show a terminal on the lock screen.
        if (isLocked())
            unlockAndRun(this::startSession);
        else
            startSession();
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private void startSession() {
        Intent intent = ProfileSessionActivity.newIntent(this, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                // The Intent overload throws on Android 14 and later.
                startActivityAndCollapse(newPendingIntent(intent));
            } else {
                startActivityAndCollapse(intent);
            }
        } catch (RuntimeException e) {
            // Like if the tile is not bound anymore.
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to start a session from the tile", e);
        }
    }

    @NonNull
    private PendingIntent newPendingIntent(@NonNull Intent intent) {
        return PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

}
