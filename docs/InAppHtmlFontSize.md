## Font Size in HTML In-App Notifications

When the user raises the system font size, the CleverTap Android SDK makes the text of your custom HTML in-app bigger, up to 200%. At 100% nothing changes.

### What gets bigger

- Text sized in `rem` or `em`. Example: `font-size: 1.5rem`.
- Text sized in `px` stays the same. Example: `font-size: 24px`.

### If your page sets its own root size

If your CSS has a rule like `html { font-size: 62.5%; }`, your rule wins and the text will not get bigger. Multiply it by the value the SDK gives:

```css
html { font-size: calc(62.5% * var(--ct-font-scale, 1)); }
```

`--ct-font-scale` is 1.5 for 150% and 2 for 200%. The `, 1` keeps your page the same when the SDK does not set it.

### Leave space for bigger text

The in-app has a fixed size and does not scroll. Bigger text can be cut off. Leave room, and add `text-overflow: ellipsis` to buttons. Test your in-app at 100%, 150% and 200%.
