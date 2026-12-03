# Phase 3 false positives and over-claims

Check these before reporting. Source: past reviews, where each was refuted or narrowed after reading the code.
Read the real file again; this list is a prompt to be careful, not an excuse to skip.

## Refuted or narrowed in past reviews (kept because they touch threading and performance)
- "Race creating DBAdapter": `DBManager.loadDBAdapter` is `@Synchronized`. Look for a lock before claiming a race.
- "Discarded call is dead code": a result-discarded call may still set state (the `getTitle()` case).
- "Re-parses three fields": only `progress` was re-parsed. Count what is really repeated.
- GAID on the serial queue: narrowed to first launch with `useGoogleAdId=true` only.
- Global lock deadlock: no re-entrant lookup was found in construction. "Main-thread build": the old code also built on main, so it is not new.
- Cap items (Native Display) that mirror in-app behaviour are by design: list as a team question.

## Phase 3 specific (verified in the 9.0.0 era checkout)
- **Work inside `postAsyncSafelyTask`/`ioTask` lambdas is off main.** Do not file it under the main-thread rule. Only serial-queue blocking counts there.
- **`@WorkerThread` on `writeStringImmediate`/`persistImmediately` (`commit()`) is only an annotation.** Do not report the `commit()` itself. Report only a caller that can be reached from main, after reading the chain.
- **A short-lived raw `Thread` in `CTFirebaseMessagingReceiver` (~156) is a tolerated `goAsync` pattern.** It is MEDIUM at most ("use `CTExecutors`"), and the `finally` calls `finishReceiverAndCancelTimer`. Do not call it a leak or a missing `finish()`.
- **`ctrmt` parse (`Long.parseLong`, ~125) is only reachable by a malformed CleverTap payload** (the receiver needs the `SEND` permission). MEDIUM, not MAJOR.
- **`IOExecutor` having `max > core` is not a bug by itself.** Threads start lazily, so an idle app pays nothing. Report only a measured thread count or a new pool.
- **`beforeShow` runs on main by design.** Report only work done inside the callback, or a lock held while waiting for it.
- **`CleverTapFileProvider` in the manifest is lazy** (no `onCreate` work). It is not an init provider. Report only a new provider that does work, or a new `androidx.startup` entry.
- **String building in `Task.newRunnableForTask` logging runs inside the task, off main.** MINOR, never above.
- **The first `SharedPreferences` read of a file is a disk read by Android design.** It matters only if it is new on main or newly on the startup path.
- **Callbacks delivered on main (`MAIN_EXECUTOR`)** are by design. Only heavy work inside them counts.
- **Do not quote "10-30 ms per content provider".** It is an unverified blog number.
- **`apply()` ANR evidence is third-party blogs.** Keep such findings MEDIUM and say so.

## Process lessons
- Re-read the PR head after author pushes (obsolete comments happen).
- Check existing bot/human comments first (in PR 1166, 3 of 4 findings were already commented).
- Findings that also exist on the released tag are pre-existing, not regressions.
- Do not claim device behaviour without a device run; write it under "Not verified".
- A claim from an AI ticket suggestion or a teammate is a hypothesis; several were wrong.
