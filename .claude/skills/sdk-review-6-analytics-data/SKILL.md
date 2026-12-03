---
name: sdk-review-6-analytics-data
description: Review a CleverTap Android SDK change for analytics and data correctness: events fired only when the thing really happened (Viewed/Clicked/Rendered), duplicate or missing events, af header and device-state fields, frequency caps and counters, identity and onUserLogin resets, cache and store overwrites, stale server state, serialization round-trips, iOS parity, privacy of new fields. Use when the user asks about events, analytics, caps, display units, in-app triggers, profile/identity, stale data, or as phase 6 of a full PR review.
---

# Phase 6 - Analytics, data and identity

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite (the main skill runs all phases and merges them into one report). This phase also works alone:
`/sdk-review-6-analytics-data <PR# | base..head>`.

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`. Standalone use is fine; the main skill `sdk-pr-review` calls this skill for each full review.
For a PR number: `gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files` and `gh pr view <N> --comments`, then
`git fetch origin <headRefName>` and read the diff with `git diff <base>...<head>`. Read-only: never post to the PR, never edit tracked files,
never leave local paths in the repo. If `git status` is dirty, do not checkout; read via `git show <sha>:path`.

**Read `references/checklist.md` (the deep checklist) before starting, and `references/false-positives.md` before reporting.**

## Method
1. **List every event, counter, cache and persisted record the diff creates, changes or reads**: events (`App Launched`, `Notification Viewed/Clicked`, `UTM Visited`, display-unit Viewed/Clicked, push impressions), header/`af` fields, frequency-cap counters, in-app/inbox/display-unit stores, queue tables, prefs keys.
2. **For each event ask the four truth questions**: Did the thing really happen? (an early return, dropped notification or missing channel between "decide to show" and "record shown"); Exactly once? (second delivery path, rotation/restore, retry, double register); With the right data? (stale/partial values, wrong user, thread-timing); For the right user? (`onUserLogin` and identity switches).
3. **State machine pass** for caps/counters/windows: when is it incremented, reset, trimmed, persisted? Is the gate, the counting and the trimming using one definition? Calendar windows vs iOS parity (off-by-one at midnight is a known class).
4. **Persistence pass**: persisted-after-success, overwrite with empty/partial/null response, delete on transient failure, stale server state not removed, migration/encryption failure leaving consistent data, round-trip (`toJSONString()` writes every field the JSON constructor reads).
5. **Privacy pass** on any new field sent to the server: questions for product/legal, not defects.
6. **Consent, clock and identity pass** (added from web best practices, see the last section of `references/checklist.md`): does opt-out/mute reach every new send path? Can a double send be counted twice? Which clock does each new timestamp use? Do events for user A leave with A's identity? Is a GAID or App Set ID used as a stable key?
7. Cross-check with code: `AnalyticsManager`, `CTJsonConverter`, `QueueHeaderBuilder`, `NdFCManager`/`NdEvaluationManager`, `InAppFCManager`, `DisplayUnitResponse`, `LoginController`, `InAppResponse`.

## Severity for this phase
- MAJOR: a new send path or stored id that ignores opt-out; wrong analytics/billing-relevant data (events for things never shown, counts lost permanently), cross-user data leak after `onUserLogin`, "done" marker before work, good cache replaced by empty/partial data, stale in-app shown after the server removed it.
- MEDIUM: new count-sensitive event with no duplicate-safety; a new timestamp that drives deletion, caps or sessions with no clock rule; GAID/App Set ID cached as a stable key; duplicate Viewed/Clicked in realistic flows; af/header fields missing or stale in App Launched; gate/count/trim definitions disagree; parity gap with iOS; missing impression on a path; behaviour that depends on thread timing.
- MINOR: key collisions guarded elsewhere, naming of fields, latent round-trip gap with no current reader.
- QUESTION (Status: QUESTION, heading label MINOR): new data fields (privacy), parity semantics, cap semantics that are by design.

## Do not report
- Cap behaviour that mirrors in-app semantics by design (ND cap items were mostly team decisions: label QUESTION).
- Anything already answered in PR comments; check them first.
- Today's fixed 20-minute session, 5-day queue expiry and `Int` epoch fields: by design or PRE-EXISTING (see `references/false-positives.md`).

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
Write `phase-6-analytics-data.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). Use exactly this layout, because the main skill merges it by machine. The file starts with a `## Summary table` (No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`:

```markdown
# Phase 6 - Analytics, data and identity
**Ref:** PR #<N> @ <sha> | **Scope checked:** <passes done, files read>

### [P6-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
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
