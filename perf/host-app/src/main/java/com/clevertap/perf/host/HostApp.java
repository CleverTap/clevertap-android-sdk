package com.clevertap.perf.host;

import android.app.Application;

/** Starts the SDK in Application.onCreate, as the CleverTap integration guide tells apps to. */
public class HostApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        Planted.work(); // no-op in every build except the test-only candidateSlow
        Sdk.init(this);
    }
}
