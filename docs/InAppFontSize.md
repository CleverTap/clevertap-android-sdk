## Font Size in In-App Notifications

When the user raises the system font size, the CleverTap Android SDK makes the text of your in-app notifications bigger, up to 200%. At 100% nothing changes. This works for native in-apps (Cover, Interstitial, Half-Interstitial, Header, Footer) and for custom HTML in-apps. Advanced-builder (AIB) in-apps get the same style, but their text does not grow yet (see the HTML section below).

### It is on by default

Starting with this version the font size follows the system setting without any change in your app. **This changes how your live in-apps look for users who use a bigger font size**, so check your in-apps at 150% and 200% before you release your app. If you do not want this, turn it off as described below.

### Turn it off

Use one of these two ways. Both turn it off for every in-app (native and HTML) of the instance.

**Turning it off also turns off the native 200% limit.** If you only want to avoid a problem in an HTML in-app, test your native in-apps at 200% first.

**1. In the manifest.** Add this inside `<application>` in your `AndroidManifest.xml`:

```xml
<meta-data
    android:name="CLEVERTAP_INAPP_FONT_SCALE_ENABLED"
    android:value="0" />
```

The value `0` or `false` turns it off. Any other value, or no flag at all, keeps it on. The manifest is part of the app build, so to change it you need a new app version.

**Note:** The manifest value is applied when the instance is created, so create the instance in `Application.onCreate`. If a push starts the app before the instance is created, the saved config is used instead of the manifest. A config saved by 9.0.1 or earlier has no value for this, so scaling is on.

**2. In code, for one instance.** Set it on the `CleverTapInstanceConfig` before you create the instance. The value set in code wins over the manifest, so you can also use it to turn it on for one instance when the manifest turns it off.

```kotlin
val config = CleverTapInstanceConfig.createInstance(context, "ACCOUNT_ID", "ACCOUNT_TOKEN")
config?.isInAppFontScalingEnabled = false
val cleverTapAPI = CleverTapAPI.instanceWithConfig(context, config)
```

```java
CleverTapInstanceConfig config = CleverTapInstanceConfig.createInstance(context, "ACCOUNT_ID", "ACCOUNT_TOKEN");
config.setInAppFontScalingEnabled(false);
CleverTapAPI cleverTapAPI = CleverTapAPI.instanceWithConfig(context, config);
```

When it is off, HTML in-apps keep their size at every system font size, as in earlier versions. Native in-app text follows the system font size as before, **without the 200% limit and without the "…" ending**, so very large text can be cut in the fixed-height Header and Footer.

### Native in-apps

- The text follows the system font size. From Android 10 it stops growing at 200%. Before Android 10 there is no 200% limit.
- Above 100%, the line limits of the layout are removed so the text can use the space it needs. Text that still does not fit ends with "…".
- Button labels stay on one line and end with "…" when they do not fit.
- Image-only in-apps and in-apps shown as a system alert dialog are not changed.

### HTML in-apps

It applies to every HTML in-app of the CleverTap instance, except an in-app that loads a custom URL: its page is not changed. Advanced-builder (AIB) in-apps get the same style, but their text does not grow yet, because it is sized in `px`.

### What gets bigger

- Text sized in `rem`, or in `em` when no parent element sets a `px` font size. Example: `font-size: 1.5rem`.
- Text sized in `px` stays the same. Example: `font-size: 24px`.
- **Every other length in `rem` gets bigger too** (and `em` lengths that inherit from the root), not only text: padding, margins, widths, heights and button sizes. Frameworks such as Tailwind and Bootstrap size their layout in `rem` (for example `p-4`, `w-64`, `h-12`), so a card or a button can double in size and run out of the screen.
- **Text with no font size of its own** (for example `<h1>` and `<p>`), font sizes in `%`, and the default margins of elements such as `<p>` and `<h1>` grow too, because the SDK sets the root font size. A page without any `rem` can still change.
- Keep layout lengths in `px`, `vw` or `%`, and use `rem` only for `font-size`.

### If your page sets its own root size

If your CSS has a rule like `html { font-size: 62.5%; }`, your rule wins and the text will not get bigger. Multiply it by the value the SDK gives:

```css
html { font-size: calc(62.5% * var(--ct-font-scale, 1)); }
```

`--ct-font-scale` is the number the SDK multiplies the root size by. Before Android 14 it is the font scale (1.5 for 150% and 2 for 200%). From Android 14 the system grows big text less than small text, so the SDK uses the same curve as native text: about 1.44 for 150% and 1.75 for 200%. The `, 1` keeps your page the same when the SDK does not set it.

### Leave space for bigger text

Header and footer in-apps do not scroll, so bigger text can be cut off. Cover, interstitial and half-interstitial in-apps may scroll when the text does not fit. Leave room for bigger text. For one-line button labels, add `white-space: nowrap; overflow: hidden; text-overflow: ellipsis`. Test your in-app at 100%, 150% and 200%.
