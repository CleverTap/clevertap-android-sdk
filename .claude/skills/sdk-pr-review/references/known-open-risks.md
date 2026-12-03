# Known open risks (dated 2026-12-02: verify in code before relying)

- **#1113 (OPEN)** duplicate CleverTapAPI/CoreState on first init from a background thread. Code fix `CleverTapInstanceStore.getOrCreate` (SDK-6254, 88d9e7032) is on the unreleased 9.0.0 line. Residual: the factory runs inside `synchronized(this)`; another thread that misses the lock-free fast path for the same account waits until the build finishes. Commit 0d6b513ed reverted resolve-by-accountId, the inbox teardown NPE guard, cold-start push-event drop fix and SDK-6356 "to be redone later": treat those as open until re-landed.
- **#1013 (OPEN)** `QueueHeaderBuilder.kt` adds `debug=true` only at debug level `== 3` (VERBOSE), so DEBUG(2) hides events from live debug.
- `CleverTapAPI.java` "TODO: start synchronizing entire flow" above `renderPushNotification`: push render flow not synchronised.
- `task/Task.java` TODO: task state not set correctly.
- `ProfileStateTraverser.kt` is documented NOT thread-safe: check every caller synchronises.
- Pattern: `Task`/executors/`PushProviders` historically catch only `Exception`; only specific sites were fixed.
- kotlinx.coroutines is used in core but not declared as a dependency (arrives transitively).
- No CI size gate, no startup benchmark; lint never blocks (`abortOnError false`); detekt `ignoreFailures`.
- SDK-6376 / PR 1164 (CS in-app stale) merged into `release/core_9.0.0`. ExoPlayer v2 removal landed (SDK-6432, PR 1167, commit 26d1adc47).
