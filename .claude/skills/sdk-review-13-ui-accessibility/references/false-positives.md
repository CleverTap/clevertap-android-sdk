# False positives for Phase 13 (UI, accessibility, RTL, dark mode, font scale)

Check these before reporting. Each item was refuted, narrowed or is a known trap in this repo. Read the real file again; this list is a prompt to be careful, not an excuse to skip. Entries marked (2026-12-02) come from a re-check of the SDK source.

## Do not report (UI)
- Payload-driven values: colours (`parseColor` on payload strings), alt text (`KEY_ALT_TEXT`), titles, button labels. They are the sender's choice. Report only a hard-coded SDK colour pair, or a crash on a bad string.
- `left/right` attributes that already exist. 32 layout files in core and push templates use them today (2026-12-02): PRE-EXISTING; flag only ADDED lines. When a view has both `start/end` and `left/right`, `start/end` wins: not a bug.
- Mirroring the play triangle or media transport icons, or `layoutDirection="ltr"` on the player control bar (`ct_exo_styled_player_control_view.xml`): intentional. Not a missing `autoMirrored`.
- Missing `autoMirrored`/`-ldrtl` on non-directional icons (logos, close X, star). Only arrows, chevrons and back icons need it.
- "No `layoutDirection` set in code": views inflated with the activity or fragment context inherit the direction. Report only a view built with the application context or added to the host window by `WindowManager` (no `WindowManager.addView` call was found in `clevertap-core/src/main` on 2026-12-02; PIP views are added to a container).
- `supportsRtl` not set by the SDK manifest: the host app decides.
- Host-theme problems the SDK cannot control: host forces a light theme, host disables RTL, host edge-to-edge setup.
- Decorative views without a label: correct; they need `importantForAccessibility="no"`, not a `contentDescription`. A label on a decorative view is the noise.
- Same `contentDescription` string on a repeated icon that is not interactive.
- `ContentDescription`/`HardcodedText` lint hits on `tools:` attributes or preview-only text.
- Fixed `dp` height on a container with NO text (icon rows, dividers, image frames). Only text-holding containers matter at font scale 2.0.
- "Exceeds 252dp expanded / 88dp heads-up" from XML numbers alone: those limits are AOSP ranges that vary by version and OEM. Measure with `uiautomator` before claiming; without a measurement it is a QUESTION.
- Notification text colours or backgrounds from the server (`pt_*` payload colours): sender's choice.
- Edge-to-edge or inset claims on an API below 35 where the window is not enforced edge-to-edge; check on the right API first. The API 29 `CONSUMED` sibling issue needs an API 29 emulator; without one it is Not verified.
- Gesture-only actions that are old (carousel swipe has `ACTION_CLICK`; inbox delete may have a button): verify before flagging; old code is PRE-EXISTING.
- Predictive back claims on API below 33, or on a screen that already uses `OnBackPressedDispatcher`.
- Robolectric font-scale or measurement results as proof of clipping: approximate. Real bounds come from a device.
- Documented decisions: the 9.0.0 changelog notes on portrait lock on large screens and auto-play muted video; product questions (should the play button mirror in RTL) are QUESTIONs.

## Refuted before
- Build warnings (`sonarqube` deprecation, `kotlinOptions {}` on KGP 2.2) that do not appear with `--warning-mode all`.

## Process lessons
- Do not describe a screen you did not see. Anything not run on a device goes under Not verified.
- Re-read the PR head after the author pushes; check existing comments first.
- Every claim about size needs a measured bound or a screenshot.
