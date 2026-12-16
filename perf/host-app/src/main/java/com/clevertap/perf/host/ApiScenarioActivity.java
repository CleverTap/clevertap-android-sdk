package com.clevertap.perf.host;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
import java.util.HashMap;
import java.util.Map;

/**
 * Runs one SDK API scenario on the main thread, the thread apps most often call the SDK from.
 *
 * <p>The benchmark starts this screen with {@code --es scenario <name>}. The calls run after the
 * first frame has drawn, so screen drawing and SDK calls never overlap in the trace. When done,
 * the screen shows the text {@link #DONE}; the benchmark waits for it before ending the run.
 *
 * <p>Example: scenario {@code pushEvent_x100} makes 100 {@code pushEvent} calls in a row. The trace
 * then has 100 {@code CT#pushEvent} sections; their sum is the total time the UI was blocked.
 */
public class ApiScenarioActivity extends Activity {

    public static final String EXTRA_SCENARIO = "scenario";
    public static final String DONE = "scenario-done";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView status = new TextView(this);
        status.setText("running");
        setContentView(status);

        String scenario = getIntent().getStringExtra(EXTRA_SCENARIO);
        status.post(() -> {
            run(scenario == null ? "" : scenario);
            status.setText(DONE);
        });
    }

    static void run(String scenario) {
        switch (scenario) {
            case "pushEvent_x1":
                Sdk.pushEvent("Product Viewed");
                break;
            case "pushEvent_x100":
                for (int i = 0; i < 100; i++) {
                    Sdk.pushEvent("Product Viewed");
                }
                break;
            case "pushEvent_x10000":
                // Flood case: far more than any normal app sends at once. Shows how the SDK
                // copes when events arrive faster than it can store them (memory, survival).
                for (int i = 0; i < 10_000; i++) {
                    Sdk.pushEvent("Product Viewed");
                }
                break;
            case "pushEventProps_x1":
                Sdk.pushEvent("Product Viewed", productProps(1));
                break;
            case "pushEventProps_x100":
                for (int i = 0; i < 100; i++) {
                    Sdk.pushEvent("Product Viewed", productProps(i));
                }
                break;
            case "pushProfile_x1":
                Sdk.pushProfile(profileProps());
                break;
            case "onUserLogin_x1":
                Map<String, Object> login = profileProps();
                login.put("Identity", "perf-user-1");
                Sdk.onUserLogin(login);
                break;
            case "recordScreen_x1":
                Sdk.recordScreen("Cart");
                break;
            case "getInboxMessageCount_x1":
                Sdk.inboxMessageCount();
                break;
            default:
                throw new IllegalArgumentException("Unknown scenario: " + scenario);
        }
    }

    /** A realistic e-commerce event: 6 properties of mixed types. */
    private static Map<String, Object> productProps(int i) {
        Map<String, Object> props = new HashMap<>();
        props.put("Product ID", "SKU-" + i);
        props.put("Product Name", "Running Shoe");
        props.put("Category", "Footwear");
        props.put("Price", 79.99);
        props.put("Quantity", 1);
        props.put("In Stock", true);
        return props;
    }

    /** A realistic profile update: 10 properties. */
    private static Map<String, Object> profileProps() {
        Map<String, Object> props = new HashMap<>();
        props.put("Name", "Perf User");
        props.put("Email", "perf.user@example.com");
        props.put("Phone", "+14155551234");
        props.put("Gender", "F");
        props.put("City", "Mumbai");
        props.put("Plan", "Gold");
        props.put("Age", 31);
        props.put("Score", 72.5);
        props.put("MSG-email", true);
        props.put("MSG-push", true);
        return props;
    }
}
