package com.termux.app.features.registry;

import androidx.annotation.NonNull;

import com.termux.app.features.TermuxFeature;
import com.termux.app.features.system.doctor.DeviceCheckFeature;
import com.termux.app.features.system.floating.FloatingTerminalFeature;
import com.termux.app.features.system.monitor.SystemMonitorFeature;
import com.termux.app.features.system.update.UpdateManagerFeature;

import java.util.List;

/** Features for: System resource monitor, floating terminal, update manager, device check. */
public final class SystemFeatures {

    private SystemFeatures() {}

    /** Add the features of this area to {@code features}, in the order they should be listed. */
    public static void register(@NonNull List<TermuxFeature> features) {
        features.add(new SystemMonitorFeature());
        features.add(new FloatingTerminalFeature());
        features.add(new UpdateManagerFeature());
        features.add(new DeviceCheckFeature());
    }

}
