# Phase 17 false positives (do not report)
- `TODO` comments that already exist on base (check with `git blame`/base grep); only NEW ones count.
- `Log.d`/`println` in `sample/`, `test/`, `androidTest/` or build scripts.
- `printStackTrace` inside the SDK's own logger wrapper.
- `!!` in tests; `lateinit` set in `@Before`.
- Changed `docs/` or root `README.md` lines that equal the `templates/` source after placeholder expansion (`${ext.*}`): that is the normal generated flow.
- Large diffs that are mechanical (rename, import order, license header) when the PR says so and the rest is unchanged.
- `@Suppress("unused")` on public API kept for Java/hybrid callers.
- Co-Authored-By lines on commits already merged to the release branch by others: note once as MINOR, do not block.
- `catch (Throwable)` in the SDK boundary (AnalyticsManager, CleverTapAPI entry points) is the intended "never crash the host app" pattern; flag only if the catch hides a failure with no log or swallows data loss.
