---
name: sdk-review-18-security-privacy
description: Review a CleverTap Android SDK change for security and privacy of the SDK itself, mapped to OWASP MASVS (storage, crypto, network, platform, privacy). Use this whenever a PR touches a manifest (exported, intent-filter, permission, FileProvider), a PendingIntent, startActivity/sendBroadcast built from push/in-app/inbox payload data, deep links, WebView or custom HTML in-apps, AESCrypt/AESGCMCrypt/Keystore/hashing/random, SharedPreferences or DB storage, backup, HTTP/TLS/cleartext/pinning, logging of identifiers, a new identifier (GAID, ANDROID_ID, IMEI, serial), a new permission, a new field in the event payload, opt-out or consent handling, secrets in the repo or build, or a new dependency. Also use when the user asks "is this secure", "can another app abuse this", "does this leak PII", "does opt-out still work". Phase 18 of a full PR review; also works alone.
---

# Phase 18 - Security and privacy of the SDK

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite. This phase also works alone:
`/sdk-review-18-security-privacy <PR# | base..head>`.

The SDK runs inside every host app. It takes input from a server (push, in-app, inbox, display units), from other apps (intents, deep links) and from the host. It stores an identity and sends it out. So two questions for each changed line: **who can feed this code something hostile**, and **does it collect, store or send more about the user than the user allowed**.

Phase 5 (public API, R8, build policy), phase 14 (OS and device) and phase 15 (wrappers) point here for PendingIntent, `exported`, FileProvider, crypto and privacy items. This phase is the single owner of them.

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`. For a PR number:
`gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files` and `gh pr view <N> --comments`, then
`git fetch origin <headRefName>` and read the diff with `git diff <base>...<head>`. Read-only: never post to the PR, never edit tracked files,
never leave local paths in the repo. If `git status` is dirty, do not checkout; read via `git show <sha>:path`.

**Read `references/checklist.md` before starting and `references/false-positives.md` before reporting.**

## Method
1. **Run the scan.** `bash .claude/skills/sdk-review-18-security-privacy/scripts/security_scan.sh <base> [head]` from the repo root. It lists added lines for exported components, intent filters, PendingIntent, FileProvider, intents built from data, WebView settings, crypto, cleartext, TLS overrides, logging of ids, new permissions, new identifiers, and consent gates. Hits are hypotheses. A quiet scan is not a clean bill.
2. **Draw the trust boundary.** For each changed flow write: source (server JSON, intent extra, deep link, host call, file) -> code -> sink (`startActivity`, `sendBroadcast`, `loadUrl`, file/DB write, network body, log). Untrusted data must be checked before it reaches a sink.
3. **Walk the checklist sections** that match (A platform, B WebView, C crypto, D storage and backup, E network, F privacy and consent, G logging, H secrets and supply chain). Each item has a MASVS group.
4. **For every new stored or sent value** answer: is it personal data or an id? Does opt-out stop it? Does a consent switch stop it? Is it in the changelog and docs so hosts can update their Data safety form?
5. **For every new or changed manifest line** read the merged result from a sample host if you can (`./gradlew :sample:processDebugManifest`), because the host merges it.
6. **Refute** with `references/false-positives.md`, then write the finding.

## Kotlin migration: consumer R8 rules and visibility (the Kotlin migration, not merged yet)
These checks are true on `develop` today and after the Kotlin migration; the examples come from the migration line.
- **Consumer R8 rules** (`<module>/consumer-rules.pro`): a class read by name needs its own keep rule, and a rule for an outer class does not cover its nested class. `DeviceInfo` calls `isLimitAdTrackingEnabled()` and `getId()` on `AdvertisingIdClient$Info` by reflection, but `develop` today keeps only `AdvertisingIdClient`, so R8 can rename `Info` and a minified app never sends the ad id (and the opt-out flag is not read). the migration review fixes (not merged) adds the `$Info` rule. Also check that a keep rule is real: `-keepattributes JavascriptInterface` is not an attribute (the annotation is already kept by `*Annotation*`).
- **`@RestrictTo(LIBRARY_GROUP)` is not a security control.** It is a lint hint (`RestrictedApi`); the member is still public in bytecode and any app or wrapper can call it. Kotlin `internal` is also public in bytecode (name-mangled). Do not accept either as the guard for a sensitive action; validate inside the method.
- After the Kotlin migration every `internal` is also `@RestrictTo(LIBRARY_GROUP)` (`apiInteropCheck` fails otherwise). A new public or `@RestrictTo` entry point that starts an activity, reads a file or returns identity data is a Phase 18 finding like any exported component.
- Details: `.claude/skills/sdk-pr-review/references/kotlin-migration.md`.

## Severity for this phase
- MAJOR: another app or a hostile payload can launch a non-exported host component, read SDK files or hijack a PendingIntent; new exported component with no permission and no validation; mutable or implicit PendingIntent; new write path using legacy `AESCrypt`; a null crypto key that stores or sends plain text; secret or key in the repo; cleartext or disabled TLS checks; data collected or sent after opt-out or before consent; WebView exposes file access or a new JS interface to untrusted content.
- MEDIUM: new identifier, permission or payload field with no gate or changelog line; PII or identifiers in logs; FileProvider path wider than one folder; weak hash or random for a non-secret purpose; backup copies identity state; missing scheme allow-list on a payload deep link; new dependency with a CVE or an unclear licence.
- MINOR: missing explicit `android:exported="false"`, lint ids not run, hygiene.
- Question: product choice (new permission, new identifier, what counts as consent).

## Do not report
- Anything also present on the released tag (label `PRE-EXISTING`, never above MEDIUM) unless the diff extends it.
- Items in `references/false-positives.md` (for example the exported `CTFirebaseMessagingReceiver`, the legacy `AESCrypt` constants when only decrypt is used).
- Style, naming and Kotlin mechanics (other phases).

## Verification protocol (applies to every candidate)
1. **Read, do not infer.** Open the file on the PR head, quote the real code, read the whole function and its callers.
2. **Name the attacker or the user.** Who triggers it (another app, a server payload, the user, a device thief) and what they gain. No attacker and no user harm means it is not a finding.
3. **Base check.** Same on the released tag means `PRE-EXISTING`.
4. **Existing comments.** "Already raised by".
5. **Refutation pass.** Is the component not exported? Is there a permission, a check of `intent.action`, a scheme allow-list, `setPackage`? Does a test cover it?
6. **Severity** follows impact. Unsure: take the lower and say what evidence would raise it.
7. **Be honest about limits.** Nothing was run on a device unless you ran it. Do not claim "secure". Write "no issue found in the paths read".

## Not verified rules
- Android behaviour by level (Android 14 PendingIntent rule, 16 intent redirection hardening, 17 Certificate Transparency and Keystore limit) must be checked in the Android docs for that level; if you did not, write it under Not verified.
- Exploits need a test app. Without one, say "reasoned from code".
- What data the backend does with a field is outside this repo.

## Output: findings file
Write `phase-18-security-privacy.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). Use exactly this layout,
because the main skill merges it by machine. Right after the `Ref:` line put a `## Summary table`
(No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`.

```markdown
# Phase 18 - Security and privacy of the SDK
**Ref:** PR #<N> @ <sha> | **Scope checked:** <MASVS groups walked, scan run, files read>

### [P18-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
- **Status:** CONFIRMED | NARROWED | PRE-EXISTING | QUESTION
- **In simple words:** ONE plain-English sentence (max 30 words, no jargon) - used as the table cell
- **Code:** (quoted from the head commit, a few lines)
- **Why it is a problem:** plain words
- **Scenario:** attacker or user action -> internal steps -> visible damage
- **Fix:** smallest correct change, code
- **Test:** sketch naming real classes; fails before the fix, passes after
- **Already raised by:** <reviewer/bot> (only if true)

## Not verified
- <what needs a device, a test app, docs for an OS level ... and how to check it>

## Dropped / narrowed
- <claim> -> dropped because <reason> | narrowed from <x> to <y>
```
No findings still gets a file: "No findings", plus Scope checked and Not verified. After writing, print a 5-line summary in chat
(counts per label, top finding, what was not verified). Reply in the user's language, short.
