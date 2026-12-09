# Severity guide

Rule: severity = what happens to an integrator's app or end user, never code aesthetics.
If unsure between two levels, pick the lower and write what evidence would raise it.
Mark `pre-existing` when the same code is on the base or a released tag; those never block.

## MAJOR (must fix before merge)
- Crash, ANR, `TransactionTooLarge`, OOM that kills the process.
- Race with a permanent effect: duplicate CleverTapAPI/DB, lost counter increments, corrupted persisted state.
- "Done" marker persisted before the work; destructive delete on a transient failure.
- New main-thread disk/DB/prefs/network, or blocking in `getCoreState`.
- Wrong analytics/billing: events for things never shown, user data leaking across `onUserLogin`.
- `NoClassDefFoundError` / `AbstractMethodError` on older Core, older WorkManager, API 23, or R8/AGP 9 release builds.
- Security: mutable/implicit PendingIntent, exported component, weak crypto, security feature failing open silently.
- New `implementation` dependency without justification; size over the MAJOR threshold.

## MEDIUM (fix or consciously accept)
- Duplicate or missing events in realistic flows (rotation, restore, second delivery path).
- Behaviour divergence between OS versions or between restore and normal paths.
- Stale/overwritten good data (null over last good value, stale cache not cleared).
- Public behaviour change with no changelog line; missing minimum-Core note; fix absent from the shipping branch.
- New executor/thread outside `CTExecutors`; new hot-path prefs write; moderate size growth.
- Bug-fix or race-fix PR with no test, or only a happy-path test; test that cannot fail.
- Cross-platform divergence (Android vs iOS/hybrid).

## MINOR (nice to fix)
- Duplication, dead code, stale comments/logs, naming, Kotlin idioms, missing `@Volatile` with no live race.
- Docs/changelog drift that is not a release blocker; test hygiene (static state not reset).
- Hygiene findings where no concrete interleaving or failure exists ("latent").

## Question (not a finding)
Product/legal decisions (new data fields, parity semantics, cap semantics). Phrase as a question to the author, not a defect.
