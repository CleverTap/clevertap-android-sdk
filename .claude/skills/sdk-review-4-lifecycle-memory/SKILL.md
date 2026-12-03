---
name: sdk-review-4-lifecycle-memory
description: Review a CleverTap Android SDK change for Android lifecycle and memory bugs and crash-on-bad-input: rotation, foldables, process death and restore, Intent size, window overlays, RecyclerView recycling, busy-flag wedging, Context/Activity leaks, unbounded payloads and OOM, null or malformed server and push data, uninitialised sub-modules. Use when the user asks about crashes, NPE, leaks, rotation, process death, TransactionTooLarge, OOM, in-app/inbox UI behaviour, or as phase 4 of a full PR review.
---

# Phase 4 - Lifecycle, memory and crash on input

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite (the main skill runs all phases and merges them into one report). This phase also works alone:
`/sdk-review-4-lifecycle-memory <PR# | base..head>`.

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`. Standalone use is fine; the main skill `sdk-pr-review` calls this skill for each full review.
For a PR number: `gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files` and `gh pr view <N> --comments`, then
`git fetch origin <headRefName>` and read the diff with `git diff <base>...<head>`. Read-only: never post to the PR, never edit tracked files,
never leave local paths in the repo. If `git status` is dirty, do not checkout; read via `git show <sha>:path`.

**Read `references/checklist.md` (the deep checklist) before starting, and `references/false-positives.md` before reporting.**

## Method
1. **Classify the touched code**: UI (in-app fragments/activities, inbox, push primer, PIP/media), holders of long-lived state (`InAppController`, `CallbackManager`, `CleverTapAPI` instances, singletons), persistence (in-app store, queue, DB), parsers of external data (push extras, `/a1` responses, Intent/Bundle, deep links).
2. **Lifecycle matrix.** For each UI/stateful class run the diff through these events and write the outcome: rotation / fold / size change | background then foreground | **process death with the screen on top** (Android recreates the Activity and saved fragments in a fresh process where in-memory singletons are empty) |
   "Don't keep activities" | second Activity on top | user switch (`onUserLogin`) | low memory / `onTrimMemory` | Direct Boot.
3. **Memory flow.** Trace every `Context`, `Activity`, `View`, listener and large buffer the diff stores or passes: who holds it, for how long, is it released on destroy/logout?
4. **Input pass.** For each field read from an external source: missing, null, wrong type, empty, huge, hostile. What happens: crash, silent skip (needs a log), wrong default?
5. **Prove with a recipe** where possible: process death = show the in-app, press HOME, then `adb shell am kill <pkg>`, then return via recents (`am kill` only kills a BACKGROUND process; with the app in the foreground it does nothing, and `am force-stop` also clears saved state, so it is not a process-death test; see checklist section "Process-death recipe"); Developer options "Don't keep activities"; rotate with a Robolectric `ActivityScenario.recreate()`
   (Robolectric cannot reproduce real process death or Binder limits: say so and mark Not verified if untested on a device); LeakCanary/heap dump for leaks.

## Severity for this phase
- MAJOR: crash (NPE/IAE/ISE/TransactionTooLarge/OOM) reachable by a realistic user/server/OS event; Activity/Context leaked into a static or singleton; "busy" flag not cleared on an error path so the queue wedges for the whole session; data loss on process death.
- MEDIUM: impression/click recorded twice on rotation or restore; restore path diverges from the normal path (queueing, permission listeners); fixed timeout that repeats silently; layout computed once and wrong after fold/rotation (no crash).
- MINOR: unnecessary strong reference with a short life, missing null guard on an effectively non-null value, defensive cleanups.

## Do not report
- Crashes that need an impossible state (a field only a test sets). Say what you checked.
- Leak claims without naming the holder and its lifetime.

## Verification protocol (applies to every candidate)
1. **Read, do not infer.** Open the file on the PR head (`git show <sha>:path` or the checkout) around the cited lines and quote the real code.
   Read the whole function, and the callers (`grep -rn`), not just the hunk.
2. **Name the condition.** A finding needs the exact situation that triggers it. If you cannot state it, it is not a finding.
3. **Base check.** If the same code exists on the base or the last released tag, label it `PRE-EXISTING` (never above MEDIUM, never blocks).
4. **Existing comments.** If a reviewer or bot already raised it, say "Already raised by".
5. **Refutation pass.** Try to break your own claim: is there a `@Synchronized`, a null guard, a caller that already runs on the right thread,
   a test that covers it? Several plausible claims in this repo were wrong (`references/false-positives.md`). Narrow or drop.
6. **Severity** follows user impact (below). Unsure between two labels: take the lower and say what evidence would raise it.
7. **Be honest about limits.** Anything you could not run (device, hybrid, full suite) goes under Not verified. Never claim it.

## Output: findings file
Write `phase-4-lifecycle-memory.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). The file starts with a `## Summary table`
(No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`.
Use exactly this layout, because the main skill merges it by machine:

```markdown
# Phase 4 - Lifecycle, memory and crash on input
**Ref:** PR #<N> @ <sha> | **Scope checked:** <passes done, files read>

### [P4-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
- **Status:** CONFIRMED | NARROWED | PRE-EXISTING | QUESTION
- **In simple words:** ONE plain-English sentence (max 30 words, no jargon) - used as the table cell
- **Code:** (quoted from the head commit, a few lines)
- **Why it is a problem:** plain words
- **Scenario:** user/app action -> internal steps -> visible damage
- **Fix:** smallest correct change, code
- **Test:** sketch naming real classes; fails before the fix, passes after
- **Already raised by:** <reviewer/bot> (only if true)

## Not verified
- <what needs a device, a hybrid app, the full suite ...>

## Dropped / narrowed
- <claim> -> dropped because <reason> | narrowed from <x> to <y>
```
No findings still gets a file: "No findings", plus Scope checked and Not verified. After writing, print a 5-line summary in chat
(counts per label, top finding, what was not verified). Reply in the user's language, short.
