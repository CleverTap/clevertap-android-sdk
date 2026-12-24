## Font Size in HTML In-App Notifications

When the user raises the system font size, the CleverTap Android SDK can make the text of your custom HTML in-app bigger, up to 200%. At 100% nothing changes.

### Turn it on

This is off by default, so your live HTML in-apps do not change after an SDK update. To turn it on, add this inside `<application>` in your `AndroidManifest.xml`:

```xml
<meta-data
    android:name="CLEVERTAP_INAPP_HTML_FONT_SCALE_ENABLED"
    android:value="1" />
```

It applies to every HTML in-app of the app, except an in-app that loads a custom URL: its page is not changed. Advanced-builder (AIB) in-apps get the same style, but their text does not grow yet, because it is sized in `px`. Without the flag, or with the value `0`, your HTML in-apps stay the same at every system font size.

Use the value `1` (other values such as `true` do not turn it on). The flag is read from your manifest when the app runs, and the manifest is part of the app build, so to turn it on or off you need a new app version.

### What gets bigger

- Text sized in `rem`, or in `em` when no parent element sets a `px` font size. Example: `font-size: 1.5rem`.
- Text sized in `px` stays the same. Example: `font-size: 24px`.
- **Every other length in `rem` gets bigger too** (and `em` lengths that inherit from the root), not only text: padding, margins, widths, heights and button sizes. Frameworks such as Tailwind and Bootstrap size their layout in `rem` (for example `p-4`, `w-64`, `h-12`), so a card or a button can double in size and run out of the screen.
- Keep layout lengths in `px`, `vw` or `%`, and use `rem` only for `font-size`.

### If your page sets its own root size

If your CSS has a rule like `html { font-size: 62.5%; }`, your rule wins and the text will not get bigger. Multiply it by the value the SDK gives:

```css
html { font-size: calc(62.5% * var(--ct-font-scale, 1)); }
```

`--ct-font-scale` is the number the SDK multiplies the root size by. Before Android 14 it is the font scale (1.5 for 150% and 2 for 200%). From Android 14 the system grows big text less than small text, so the SDK uses the same curve as native text: about 1.44 for 150% and 1.75 for 200%. The `, 1` keeps your page the same when the SDK does not set it.

### Leave space for bigger text

Header and footer in-apps do not scroll, so bigger text can be cut off. Cover, interstitial and half-interstitial in-apps may scroll when the text does not fit. Leave room for bigger text. For one-line button labels, add `white-space: nowrap; overflow: hidden; text-overflow: ellipsis`. Test your in-app at 100%, 150% and 200%.
