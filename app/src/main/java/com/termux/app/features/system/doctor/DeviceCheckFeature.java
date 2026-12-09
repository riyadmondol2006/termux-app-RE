package com.termux.app.features.system.doctor;

import androidx.annotation.NonNull;

import com.termux.R;
import com.termux.app.TermuxActivity;
import com.termux.app.features.TermuxFeature;

/** Device check, see {@link DeviceCheckActivity}. */
public final class DeviceCheckFeature extends TermuxFeature {

    @NonNull
    @Override
    public String getId() {
        return "device_check";
    }

    @Override
    public int getTitle() {
        return R.string.feature_device_check_title;
    }

    @Override
    public int getSummary() {
        return R.string.feature_device_check_summary;
    }

    @Override
    public int getIcon() {
        return R.drawable.feature_system_ic_device_check;
    }

    @Override
    public void open(@NonNull TermuxActivity activity) {
        DeviceCheckActivity.start(activity);
    }

}
