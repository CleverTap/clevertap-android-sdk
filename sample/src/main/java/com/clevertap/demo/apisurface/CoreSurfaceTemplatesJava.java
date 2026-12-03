package com.clevertap.demo.apisurface;

import android.app.Activity;
import android.util.Log;
import androidx.annotation.NonNull;
import com.clevertap.android.sdk.CleverTapAPI;
import com.clevertap.android.sdk.CleverTapInstanceConfig;
import com.clevertap.android.sdk.inapp.customtemplates.CustomTemplate;
import com.clevertap.android.sdk.inapp.customtemplates.CustomTemplateContext;
import com.clevertap.android.sdk.inapp.customtemplates.CustomTemplateException;
import com.clevertap.android.sdk.inapp.customtemplates.CustomTemplatePresenter;
import com.clevertap.android.sdk.inapp.customtemplates.CustomTemplatesExtKt;
import com.clevertap.android.sdk.inapp.customtemplates.FunctionPresenter;
import com.clevertap.android.sdk.inapp.customtemplates.TemplatePresenter;
import com.clevertap.android.sdk.inapp.customtemplates.TemplateProducer;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import kotlin.Unit;

/**
 * Compile-only coverage of the clevertap-core public API from Java (SDK-6444): custom in-app templates and app
 * functions (builders, presenters, producers and the template context). Not called by the app.
 */
@SuppressWarnings("unused")
final class CoreSurfaceTemplatesJava {

    private static final String TAG = "CoreSurfaceTemplatesJava";

    private CoreSurfaceTemplatesJava() {
    }

    /** Presents the "Spin the wheel" template. */
    static final class WheelPresenter implements TemplatePresenter {

        @Override
        public void onPresent(@NonNull CustomTemplateContext.TemplateContext context) {
            String title = context.getString("title");
            Boolean showConfetti = context.getBoolean("showConfetti");
            Byte segments = context.getByte("segments");
            Short spins = context.getShort("spins");
            Integer prizeCount = context.getInt("prizeCount");
            Long durationMs = context.getLong("durationMs");
            Float speed = context.getFloat("speed");
            Double odds = context.getDouble("odds");
            Map<String, Object> theme = context.getMap("theme");
            String background = context.getFile("background");
            Log.d(TAG, context.getTemplateName() + " " + title + " " + showConfetti + " " + segments + " " + spins
                    + " " + prizeCount + " " + durationMs + " " + speed + " " + odds + " " + theme + " " + background
                    + " " + context.toString());
            context.setPresented();
        }

        @Override
        public void onClose(@NonNull CustomTemplateContext.TemplateContext context) {
            context.triggerActionArgument("onClose");
            context.setDismissed();
        }
    }

    /** Runs the "Open settings" app function. */
    static final class OpenSettingsPresenter implements FunctionPresenter {

        @Override
        public void onPresent(@NonNull CustomTemplateContext.FunctionContext context) {
            Log.d(TAG, "running " + context.getTemplateName());
            context.setPresented();
            context.setDismissed();
        }
    }

    /** Defines the app's templates for every CleverTap instance. */
    static final class AppTemplateProducer implements TemplateProducer {

        @NonNull
        @Override
        public Set<CustomTemplate> defineTemplates(@NonNull CleverTapInstanceConfig ctConfig) {
            return CustomTemplatesExtKt.templatesSet(wheelTemplate(), openSettingsFunction(), extensionTemplates());
        }
    }

    @NonNull
    static CustomTemplate wheelTemplate() {
        Map<String, Object> theme = new HashMap<>();
        theme.put("color", "#FF0000");
        theme.put("rounded", true);
        return new CustomTemplate.TemplateBuilder()
                .name("Spin the wheel")
                .stringArgument("title", "Spin to win")
                .booleanArgument("showConfetti", true)
                .byteArgument("segments", (byte) 8)
                .shortArgument("spins", (short) 3)
                .intArgument("prizeCount", 5)
                .longArgument("durationMs", 4_000L)
                .floatArgument("speed", 1.5f)
                .doubleArgument("odds", 0.25)
                .mapArgument("theme", theme)
                .fileArgument("background")
                .actionArgument("onClose")
                .presenter(new WheelPresenter())
                .build();
    }

    @NonNull
    static CustomTemplate openSettingsFunction() {
        return new CustomTemplate.FunctionBuilder(false)
                .name("Open settings")
                .stringArgument("screen", "notifications")
                .presenter(new OpenSettingsPresenter())
                .build();
    }

    @NonNull
    static CustomTemplate extensionTemplates() {
        CustomTemplate template = CustomTemplatesExtKt.template(builder -> {
            builder.name("Rate us");
            builder.presenter(new WheelPresenter());
            return Unit.INSTANCE;
        });
        CustomTemplate function = CustomTemplatesExtKt.function(true, builder -> {
            builder.name("Show toast");
            builder.presenter(new OpenSettingsPresenter());
            return Unit.INSTANCE;
        });
        Log.d(TAG, template.getName() + " visual=" + template.isVisual() + " " + function.getName());
        return template;
    }

    static void register(@NonNull CleverTapAPI cleverTap) {
        CleverTapAPI.registerCustomInAppTemplates(new AppTemplateProducer());
        cleverTap.syncRegisteredInAppTemplates();
    }

    static void inspect(@NonNull CustomTemplate template, @NonNull CustomTemplate other) {
        CustomTemplatePresenter<?> presenter = template.getPresenter();
        Log.d(TAG, template.getName() + " visual=" + template.isVisual() + " presenter=" + presenter
                + " equal=" + template.equals(other) + " hash=" + template.hashCode() + " " + template.toString());
    }

    static void activeContext(@NonNull CleverTapAPI cleverTap, @NonNull Activity activity) {
        CustomTemplateContext context = cleverTap.getActiveContextForTemplate("Spin the wheel");
        if (context instanceof CustomTemplateContext.TemplateContext) {
            ((CustomTemplateContext.TemplateContext) context).triggerActionArgument("onClose", activity);
        } else if (context instanceof CustomTemplateContext.FunctionContext) {
            context.setDismissed();
        }
    }

    @NonNull
    static CustomTemplateException invalidTemplate(@NonNull Throwable cause) {
        return new CustomTemplateException("Template \"Spin the wheel\" is invalid", cause);
    }
}
