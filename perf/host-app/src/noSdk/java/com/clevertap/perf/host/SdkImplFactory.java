package com.clevertap.perf.host;

import android.app.Application;
import java.util.Map;

/** noSdk build: every call does nothing. This build is the floor we subtract from. */
final class SdkImplFactory {

    static final boolean PRESENT = false;

    private SdkImplFactory() {
    }

    static Sdk.Impl create() {
        return new Sdk.Impl() {
            @Override
            public void init(Application app) {
            }

            @Override
            public void pushEvent(String name) {
            }

            @Override
            public void pushEvent(String name, Map<String, Object> props) {
            }

            @Override
            public void pushProfile(Map<String, Object> props) {
            }

            @Override
            public void onUserLogin(Map<String, Object> props) {
            }

            @Override
            public void recordScreen(String name) {
            }

            @Override
            public int inboxMessageCount() {
                return 0;
            }
        };
    }
}
