# False positives for Phase 9 (release hygiene)

Check these before reporting. Each item was refuted, narrowed or is a known trap in this repo. Read the real file again; this list is a prompt to be careful, not an excuse to skip. Entries marked (2026-12-02) come from a re-check of the SDK source.

## Do not report (release hygiene)
- Missing changelog line for a pure internal refactor with no visible effect (say so). Release-process steps that belong to the release owner.
- Changelog date style, heading names or section order that match the last 5 entries (`### Version X.Y.Z (Month D, YYYY)`, headings such as `New Features`, `Improvements`, `Bug Fixes`, `Breaking Changes`, `API Changes`, `Behavior Changes`, `Notes`). Keep a Changelog wants ISO dates and `Unreleased`/`Yanked`; the repo does not use them. Consistency beats the outside standard (2026-12-02).
- "Deprecation has no `ReplaceWith`" for a Java file: Java uses Javadoc `@deprecated` plus `{@link}`. Today 93 of 101 `@Deprecated` in `src/main` are Java (2026-12-02).
- Kotlin `@Deprecated("Deprecated in Java")` on an `override` (for example `Media3PlayerListener.kt`): it only mirrors a Media3 deprecation; it is not an SDK API deprecation.
- "Missing API dump / `apiCheck`": the repo has none (PRE-EXISTING). Ask for the "binary compatible yes/no" line and signature list instead; do not write "apiCheck passed".
- "ExoPlayer removal is breaking with no notice": announced as deprecated in 8.1.0 and removed in 9.0.0, and the changelog says so.
- "Maven publishing lacks sources/javadoc/checksums": the vanniktech plugin creates them. Check only that `publishToMavenCentral()`, `signAllPublications()` and the POM fields are still there.
- `maven_release` mini-flow is commented out: known state. Report only if the PR changes it.
- Third-party actions pinned by tag: all of them are today (`actions/checkout@v4`, `slack-github-action@v1.18.0`, ...). PRE-EXISTING; flag only new `uses:` lines. First-party `actions/*` by tag is MINOR at most.
- `trigger-automation-from-comment.yml` having no top-level `permissions:`: check job-level blocks first. It sanitises the comment text and passes it through `env:`, which is the safe pattern.
- No `distributionSha256Sum` in `gradle-wrapper.properties`: PRE-EXISTING, optional.
- `versionCode "${major}0${minor}0${patch}"`: a brute-force check (major 1-11, minor 0-24, patch 0-24) found no collision (2026-12-02). Do not report it as a bug.
- README AGP classpath `8.9.3` vs template placeholder `9.1.1`: known drift on `release/core_9.0.0`; PRE-EXISTING unless the PR touched it.
- `docs/` differs from `templates/` only because `copyTemplates` has not run: judge `templates/` (the source).
- No task CI on a `release/*` head or a stacked PR: true and by design. Say "CI not run"; it is not a defect of the PR.

## Refuted before
- "`getCoreState()` became final / `Var(CTVariables)` removed": documented in `docs/KotlinMigrationPublicSurface.md`.
- "Break in push-templates / missing Signed Call versions": same on released 8.6.0 or already baselined.

## Process lessons
- Re-read the PR head after pushes; check existing comments (one review had 3 of 4 findings already commented).
- Findings that also exist on the released tag are PRE-EXISTING, not regressions.
