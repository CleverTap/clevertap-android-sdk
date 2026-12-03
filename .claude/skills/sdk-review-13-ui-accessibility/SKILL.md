---
name: sdk-review-13-ui-accessibility
description: Review a CleverTap Android SDK change for UI quality on real devices - accessibility (TalkBack, contentDescription, 48dp touch targets, focus order, announcements), color contrast, dark mode and force-dark, font scale up to 200 percent and display size, RTL and start/end, landscape/foldable/tablet (sw600dp), edge-to-edge insets and cutouts, back gesture, reduced motion, RemoteViews limits in push templates, hard-coded strings and localization. Use whenever a PR touches layout XML, drawables, colors, dimens, strings, App Inbox (CTInboxActivity, video rows, play button, tabs), in-app fragments, PIP or Media3 player UI, or clevertap-pushtemplates layouts, or when the user asks about TalkBack, dark mode, RTL, font size, tablets or notification layout. Also phase 13 of a full PR review.
---

# Phase 13 - UI, accessibility, RTL, dark mode, font scale

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite (the main skill runs all phases and merges them into one report). This phase also works alone:
`/sdk-review-13-ui-accessibility <PR# | base..head>`.

The SDK draws UI inside the host app. It does not control the host theme, the user font size, the language or the screen. So every view the SDK adds must survive all of those. This phase checks that.

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`. For a PR number:
`gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files` and `gh pr view <N> --comments`, then
`git fetch origin <headRefName>` and read the diff with `git diff <base>...<head>`. Read-only: never post to the PR, never edit tracked files,
never leave local paths in the repo. If `git status` is dirty, do not checkout; read via `git show <sha>:path`.

**Read `references/checklist.md` before starting, and `references/false-positives.md` before reporting.**
The device procedure is in `references/device-test-procedure.md`.

## Method
1. **Classify the touched UI.** Which surface? App Inbox (`CTInboxActivity`, `inbox_*` layouts, video rows, play button, tabs), in-app fragment (`CTInAppBaseFragment` and the half-interstitial, cover, footer, header, alert, HTML, native display classes), PIP / Media3 player (`pipsdk`, `ct_media3_inapp_player_view.xml`), push template (`clevertap-pushtemplates`, RemoteViews), or a resource-only change (strings, colors, dimens, drawables).
2. **Run the mechanical scan.** `bash scripts/ui_scan.sh <base> [head]` from the repo root. It lists added lines for layout, colors, dimens, left/right, `contentDescription`, hard-coded text. Hits are hypotheses only.
3. **Walk the checklist sections that match** (including the section "Added from web best practices (2026-12-02)": gesture-only actions, `RtlHardcoded` scan, code-built views and `layoutDirection`, edge-to-edge insets, 48/88/252dp notification budget). For every added or changed view ask the seven questions in the next section.
4. **Check every resource variant.** A layout exists in several folders: `layout`, `layout-land`, `layout-sw600dp`, `layout-sw600dp-land`, `layout-v31` (push templates). A fix in one file and not its siblings is the most common miss. List the siblings with `git ls-files '*/res/layout*/<name>.xml'` and compare.
5. **Run the device matrix when a device or emulator is attached.** `scripts/device_ui_matrix.sh`. If none is attached, say so under Not verified. Never describe a screen you did not see.
6. **Refute.** Try to break your own claim with `references/false-positives.md`, then write the finding.

## The seven questions for every view
1. **Say what it is.** Does a screen reader get a label (`contentDescription`, visible text, or `importantForAccessibility="no"` for pure decoration)?
2. **Can a finger hit it.** Is the touch area at least 48dp x 48dp (use `minWidth/minHeight` or a `TouchDelegate`, not only the drawable size)?
3. **Does it grow.** At font scale 2.0, does text clip, overlap or push a button off screen? Is any height a fixed `dp` around text? Is text in `sp`?
4. **Does it flip.** Under RTL, does it use `start/end`? Are directional icons (arrows, chevrons, play) mirrored or intentionally not?
5. **Does it theme.** Is any color hard-coded as hex while another part follows the theme (white text on a light dark-mode card)? Are there `values-night` entries?
6. **Does it fit.** Phone portrait, phone landscape, fold, tablet (sw600dp), split-screen, cutout, system bars with target 35+ edge-to-edge?
7. **Is it plain.** Hard-coded user-visible string, concatenated sentence, missing plural, missing translation?

## Severity for this phase
- MAJOR: an action the user cannot reach or perform (button off screen at font scale 2.0, close button under the status bar, tap target not tappable, back gesture traps the user); crash from a missing resource on a size/orientation/night variant; text unreadable (same color on same background) in dark mode; push template layout that exceeds RemoteViews limits and is dropped.
- MEDIUM: new gesture-only action with no accessibility action or button; overlay/dialog view built in code with no `layoutDirection` from the configuration; scroll list hidden behind the nav bar (`clipToPadding`); notification layout over the Google height budget and not measured; added `left/right` attribute on a close/CTA button or text block; screen-reader user gets no label or a wrong one on an actionable view; touch target under 48dp; clipped text that is still readable; RTL layout broken but usable; layout differs across `layout-land` / `sw600dp` siblings; hard-coded user-visible string; inset ignored but content still reachable.
- MINOR: decorative image missing `importantForAccessibility="no"`; `left/right` where `start/end` would be the same in LTR and RTL; unused resource; contrast slightly under 4.5:1 on non-essential text; naming.
- Question (not a defect): product/design choices (should the play button mirror in RTL, is a fixed height by design).

## Do not report
- Problems on the released tag that this PR did not touch (label `PRE-EXISTING`, never above MEDIUM).
- Host-app theme problems the SDK cannot control (the host disabled `supportsRtl`, host forces light theme).
- Documented decisions (see `references/false-positives.md`).

## Verification protocol (applies to every candidate)
1. **Read, do not infer.** Open the layout/class on the PR head and quote the real lines. Read the whole layout and its sibling variants.
2. **Name the condition.** Exact setting that triggers it: font scale, density, locale, night mode, API level, orientation, screen width. No condition, no finding.
3. **Measure on a device when you claim a size.** Use `uiautomator dump` (see the device procedure). Do not guess dp from XML. A claim about clipping or overlap needs bounds or a screenshot.
4. **Base check.** Same code on the base or last released tag means `PRE-EXISTING`.
5. **Existing comments.** If a reviewer or bot raised it, write "Already raised by".
6. **Refutation pass.** Is there a `values-night` override, an `-sw600dp` sibling, a `TouchDelegate`, a style that sets the color, `android:supportsRtl` in the host? Narrow or drop.
7. **Severity** follows user impact. Unsure between two labels: take the lower and say what evidence would raise it.
8. **Be honest about limits.** Anything not run on a device goes under Not verified.

## Not verified rules
- Anything that needs TalkBack speech, a real OEM font, a foldable, a tablet, or a cutout device is not verified by reading XML. List it with the exact check to run.
- Never write "looks fine at 200%" without a font scale 2.0 screenshot or a bounds dump.
- Contrast ratios computed by hand from hex are fine to report as computed; say they are computed, not measured.
- RemoteViews rendering inside the real system shade differs by OEM (One UI, MIUI, ColorOS). Emulator-only checks must say "AOSP only".
- Wrapper or host-app behaviour (host theme, host `supportsRtl`) is not verified unless a sample app run is named.

## Output: findings file
Write `phase-13-ui-accessibility.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). Exactly this layout,
because the main skill merges it by machine. After the `Ref:` line add a `## Summary table`
(No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`.

```markdown
# Phase 13 - UI, accessibility, RTL, dark mode, font scale
**Ref:** PR #<N> @ <sha> | **Scope checked:** <surfaces, resource variants, device matrix run or not>

### [P13-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.xml:123> | <short title>
- **Status:** CONFIRMED | NARROWED | PRE-EXISTING | QUESTION
- **In simple words:** ONE plain-English sentence (max 30 words, no jargon) - used as the table cell
- **Code:** (quoted from the head commit, a few lines)
- **Why it is a problem:** plain words
- **Scenario:** setting (font scale / locale / night / device) -> what the user does -> what they see
- **Fix:** smallest correct change, code or XML
- **Test:** how to prove it (device matrix row, or Espresso/Robolectric sketch naming real classes); fails before the fix, passes after
- **Already raised by:** <reviewer/bot> (only if true)

## Not verified
- <what needs a device, TalkBack, a tablet, an OEM skin ... and how to check it>

## Dropped / narrowed
- <claim> -> dropped because <reason> | narrowed from <x> to <y>
```
No findings still gets a file: "No findings", plus Scope checked and Not verified. After writing, print a 5-line summary in chat
(counts per label, top finding, what was not verified). Reply in the user's language, short.
