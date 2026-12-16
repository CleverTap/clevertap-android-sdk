package com.clevertap.perf.host;

import android.app.Application;
import android.os.Trace;
import java.util.Map;

/**
 * The only door between the host app and the CleverTap SDK.
 *
 * <p>Each build plugs in its own {@link Impl}: an empty one for {@code noSdk}, the real SDK for
 * {@code previous} and {@code candidate}. Screens call these methods the same way in all three
 * builds, so the benchmarks run identical steps everywhere.
 *
 * <p>Every call is wrapped in a trace section named {@code CT#<api>}. Macrobenchmark's
 * {@code TraceSectionMetric} reads these from the Perfetto trace to get the exact time each call
 * held the calling thread. Example: {@code CT#pushEvent} lasting 0.08 ms means the app's UI was
 * blocked for 0.08 ms by that call. This needs no change inside the SDK itself.
 */
public final class Sdk {

    /** What every build must provide. */
    public interface Impl {
        void init(Application app);

        void pushEvent(String name);

        void pushEvent(String name, Map<String, Object> props);

        void pushProfile(Map<String, Object> props);

        void onUserLogin(Map<String, Object> props);

        void recordScreen(String name);

        int inboxMessageCount();
    }

    private static final Impl IMPL = SdkImplFactory.create();

    private Sdk() {
    }

    /** True in the previous and candidate builds, false in noSdk. */
    public static boolean isPresent() {
        return SdkImplFactory.PRESENT;
    }

    public static void init(Application app) {
        Trace.beginSection("CT#init");
        try {
            IMPL.init(app);
        } finally {
            Trace.endSection();
        }
    }

    public static void pushEvent(String name) {
        Trace.beginSection("CT#pushEvent");
        try {
            IMPL.pushEvent(name);
        } finally {
            Trace.endSection();
        }
    }

    public static void pushEvent(String name, Map<String, Object> props) {
        Trace.beginSection("CT#pushEventProps");
        try {
            IMPL.pushEvent(name, props);
        } finally {
            Trace.endSection();
        }
    }

    public static void pushProfile(Map<String, Object> props) {
        Trace.beginSection("CT#pushProfile");
        try {
            IMPL.pushProfile(props);
        } finally {
            Trace.endSection();
        }
    }

    public static void onUserLogin(Map<String, Object> props) {
        Trace.beginSection("CT#onUserLogin");
        try {
            IMPL.onUserLogin(props);
        } finally {
            Trace.endSection();
        }
    }

    public static void recordScreen(String name) {
        Trace.beginSection("CT#recordScreen");
        try {
            IMPL.recordScreen(name);
        } finally {
            Trace.endSection();
        }
    }

    public static int inboxMessageCount() {
        Trace.beginSection("CT#getInboxMessageCount");
        try {
            return IMPL.inboxMessageCount();
        } finally {
            Trace.endSection();
        }
    }
}
