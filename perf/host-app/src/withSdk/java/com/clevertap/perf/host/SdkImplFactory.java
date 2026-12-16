package com.clevertap.perf.host;

import android.app.Application;
import com.clevertap.android.sdk.ActivityLifecycleCallback;
import com.clevertap.android.sdk.CleverTapAPI;
import java.util.Map;

/**
 * previous and candidate builds: the integration the CleverTap docs describe for a typical app.
 * Only public SDK APIs are used, the same ones customer apps call.
 */
final class SdkImplFactory {

    static final boolean PRESENT = true;

    private SdkImplFactory() {
    }

    static Sdk.Impl create() {
        return new Sdk.Impl() {
            private CleverTapAPI ct;

            @Override
            public void init(Application app) {
                ActivityLifecycleCallback.register(app);
                ct = CleverTapAPI.getDefaultInstance(app);
                if (ct != null) {
                    ct.initializeInbox();
                }
            }

            @Override
            public void pushEvent(String name) {
                if (ct != null) {
                    ct.pushEvent(name);
                }
            }

            @Override
            public void pushEvent(String name, Map<String, Object> props) {
                if (ct != null) {
                    ct.pushEvent(name, props);
                }
            }

            @Override
            public void pushProfile(Map<String, Object> props) {
                if (ct != null) {
                    ct.pushProfile(props);
                }
            }

            @Override
            public void onUserLogin(Map<String, Object> props) {
                if (ct != null) {
                    ct.onUserLogin(props);
                }
            }

            @Override
            public void recordScreen(String name) {
                if (ct != null) {
                    ct.recordScreen(name);
                }
            }

            @Override
            public int inboxMessageCount() {
                return ct != null ? ct.getInboxMessageCount() : 0;
            }
        };
    }
}
