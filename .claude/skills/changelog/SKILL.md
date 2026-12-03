---
name: changelog
description: Add changelog entries for the CleverTap Android SDK in the right files and format. Use when a change is visible to SDK users, when asked to "add changelog", or before opening a PR that touches module code.
---

# Changelog entries

Add an entry only for changes that SDK users can see (new feature, behaviour change, bug fix, new
dependency). Pure refactors, tests and CI changes need none.

## Which files

| Module | File you edit |
|---|---|
| Core | `templates/CTCORECHANGELOG.md` |
| Push Templates | `templates/CTPUSHTEMPLATESCHANGELOG.md` |
| Geofence | `templates/CTGEOFENCECHANGELOG.md` |
| HMS | `templates/CTHUAWEIPUSHCHANGELOG.md` |

`CTRENDERMAXCHANGELOG.md` and `CTXIAOMIPUSHCHANGELOG.md` also exist, but CI does not check them.

`docs/CT*CHANGELOG.md` is generated from `templates/` by the `copyTemplates` task. Edit only `templates/`,
then run `./gradlew copyTemplates` and commit the regenerated `docs/` file too. Never hand-edit `docs/`.
Check `git status` afterwards: other `docs/` files may change if their version strings were out of date.
Do not write `${...}` in a template (for example a Kotlin string template in an example): `copyTemplates` expands it as a placeholder and can fail. Today the changelog templates have none, so `docs/` ends up identical to `templates/`.

## Format

Core format (the newest version is at the top, under the `## CleverTap Android SDK CHANGE LOG` heading):

```
### Version 8.6.0 (November 10, 2026)

#### Improvements
* **Short Title:** What changed, in plain words, and what the app developer must do (if anything).
  Continue on the next line, indented by two spaces.

#### Bug Fixes
* **Short Title:** What was wrong, who was affected, and what happens now.
```

- Headings: `#### New Features`, `#### Improvements`, `#### Bug Fixes`, `#### Breaking Changes`. Use Breaking
  Changes for removed API or behaviour, and say what apps must do first. Announce a removal in an earlier
  version before you remove it. `#### Notes` is optional.
- Push Templates: heading `## CleverTap Push Templates SDK CHANGE LOG`, sections `#### New Features`,
  `#### Enhancements`, `#### Bug Fixes`.
- Geofence and HMS: flat `* ` bullets under the `### Version x.y.z (date)` header, no `####` sections, no bold title.
- Write for an app developer, not for the SDK team. Name the exception or symptom for a crash fix.
- Say if apps must change something, and which apps are not affected.
- If the version header for the release already exists, add to it. Do not start a new one.

## Release PR only

The release PR (`develop` to `master`) also needs:

- `CHANGELOG.md` at the root: a new `### <Month D, YYYY>` block with one link line for every module released
  that day, such as `* [CleverTap Android SDK v8.6.0](docs/CTCORECHANGELOG.md).`
- The module version in `gradle/libs.versions.toml`. The root `build.gradle` task `copyTemplates` reads
  versions from there, so do not edit the generated version files by hand.

The workflow `mandatory_filechanges` is one check for the whole PR. If the `src/` folder of any of the four
modules changed, then root `CHANGELOG.md`, `gradle/libs.versions.toml`, at least one of the four module changelogs
in `docs/` and at least one in `templates/` must change (`copyTemplates` gives you the `docs/` copy). It is enough
that any one module changelog changed. Other `docs/` files do not count. If the changes are only internal
(tests, refactors), add one honest line such as `Internal refactoring, no change for apps` so the check
passes. Do not invent a user-visible change.
