# Release Output Patterns — mined from history

**Mined on:** 2026-07-28, re-checked in December 2026 against `develop` (core 9.0.0), the tags and the GitHub releases up to `corev8.6.0`.
Patterns that did not hold were fixed or removed. Version numbers and dates in examples are examples.
**Sources:** PR #1005, GitHub releases `corev8.6.0` → `corev8.0.0`, Confluence SDK Releases space
**Purpose:** the exact, literal formats the `/release` skill must produce. Copy these shapes;
do not invent new wording.

## Decisions (2026-07-28, decision 2 revised December 2026)

| # | Decision | Consequence |
|---|---|---|
| 1 | Slack message is **authored fresh**, not copied from history — format in §7 | We own the format; no legacy inconsistency to inherit |
| 2 | "Previous tag" in a compare link means the **latest earlier tag of any module**, combined tags included. Propose it, let the user confirm. | This is what the team did: `corev8.6.0` vs `corev8.5.0_ptv2.7.0`, `corev8.5.0_ptv2.7.0` vs `ptv2.6.0`, `corev8.4.1` vs `corev8.4.0_ptv2.5.0` |
| 3 | The changelog date and the GitHub release date **must match** | Both come from one `release_date` field in the manifest. See §6 for the slippage edge case. |
| 4 | The Confluence page is created **at the start** of the release | Its URL is needed for the Slack message at the end. The skill ticks off checklist rows as it goes. |
| 5 | The Jira release ticket is **asked for**, never derived | It is an input to the manifest |

---

## 1. Release manifest — the single source of truth

Everything below is rendered from this. Fill this once per release.

```yaml
release_date: "2026-11-10"        # the day you actually publish to Maven Central
jira_release_ticket: "SDK-5955"   # the parent ticket holding all sub-tickets

modules:                          # only the modules actually shipping
  core:
    from: "8.5.0"
    to:   "8.6.0"

changes:                          # grouped exactly as the changelog headings below
  new_features: []
  improvements: []
  behavioral_notes: []
  breaking_api_changes: []
  bug_fixes:
    - "Fixes an issue where App Inbox messages were not saved on Android 6.0 to 10."

testing_scope:                    # bullet list, goes on the Confluence page
  - "App Inbox message save and read on Android 6.0, 7, 8, 9, 10"

dev_qa: "Lalitkumar Patil"
github_issues_fixed: []           # links, or N/A
```

### Derived values — never typed by hand

| Value | Rule | Example |
|---|---|---|
| Module tag | `core` → `corev<version>`, `pushtemplates` → `ptv<version>`, `hms` → `hmsv<version>`, `geofence` → `geofencev<version>` | `corev8.6.0` |
| Full tag | Module tags joined by `_`, **core first**. The order of the rest is not fixed in history, so ask the user. | `corev7.3.0_hmsv1.5.0_ptv1.4.0`, `corev7.2.0_ptv1.3.0_hmsv1.4.0_geofencev1.4.0`, `corev6.1.0_ptv1.2.3_hmsv1.3.4_geofencev1.3.0` |
| Sample app `versionCode` | `major * 1_000_000 + minor * 10_000 + patch * 100` | `8.2.0` → `8020000`; `8.1.0` → `8010000` |
| GitHub release name | The release date as `Month D, YYYY` (no zero-padding on the day) | `June 4, 2026` |
| Confluence page title | `[Android Release] Month D, YYYY`, or `[Android Hotfix] Month D, YYYY` for a hotfix | `[Android Release] June 4, 2026` |

---

## 2. The version-bump edits — and what is generated instead

Taken from the real diff of [PR #1005](https://github.com/CleverTap/clevertap-android-sdk/pull/1005)
(`8.1.0` → `8.2.0`), cross-checked against the `copyTemplates` task in `build.gradle`.

### `copyTemplates` is a template renderer, not a copy

This is the fact that determines everything else. From the `copyTemplates` task in `build.gradle`, the task loads every
version from `gradle/libs.versions.toml` into a property map, then:

```groovy
copy { from 'templates/README.md'; into "."      ; expand('ext': props.asImmutable()) }   // → root README.md
copy { from 'templates'; exclude "README.md"
       into "docs/"                              ; expand('ext': props.asImmutable()) }   // → docs/*
```

`expand()` performs Groovy token substitution. `templates/README.md` contains placeholders such as
`${ext.clevertap_android_sdk}`, `${ext.firebase_messaging}` and `${ext.media3}`.

**Two consequences:**

1. **Root `README.md` is generated, not hand-edited.** The version strings in its dependency
   snippets update by themselves once `libs.versions.toml` is bumped. Editing `README.md` directly
   would be overwritten on the next `copyTemplates`.
2. **Ordering is mandatory:** bump `gradle/libs.versions.toml` *first*, then run `copyTemplates`.
   Run it before the bump and the docs get the old version.

### Hand-edited files — the real list

| # | File | Edit |
|---|---|---|
| 1 | `gradle/libs.versions.toml` | `clevertap_android_sdk = "8.2.0"` under `#SDK Versions` |
| 2 | `sample/build.gradle` | core only: `versionCode 8020000` and `versionName "8.2.0"` |
| 3 | `sample/build.gradle` | `remoteImplementation("com.clevertap.android:clevertap-android-sdk:8.2.0")`, and one line for each other shipping module (`clevertap-geofence-sdk`, `push-templates`, `clevertap-hms-sdk`) |
| 4 | `sample/build.gradle` | `stagingImplementation(...)`, same lines as row 3 |
| 5 | `templates/CTCORECHANGELOG.md` | prepend the version entry — see §3. One per shipping module. |
| 6 | `CHANGELOG.md` (root) | prepend the dated entry — see §3. **Not** generated; there is no `templates/CHANGELOG.md`. |
| 7 | `templates/EXAMPLES.md` | only when the release changes public API usage |

So: `sample/build.gradle` is the one to be careful with. On `develop` it has 8 remote and staging
lines (4 modules x 2) plus core `versionCode` and `versionName`. A missed bump happens
(`corev7.7.1` shipped with `versionName "7.7.0"`), so grep for the old version at the end.

### Generated — never hand-edit (change `templates/`, then run `copyTemplates`)

| Generated file | Source |
|---|---|
| root `README.md` | `templates/README.md` |
| `docs/*` (24 files on `develop`) | the matching `templates/*` file (`templates/` has 21 files, README included) |

**Expect `git status` after `copyTemplates` to show files you never touched** — `docs/CTGEOFENCE.md`
and `docs/CTPUSHTEMPLATES.md` changed in PR #1005 purely because embedded version strings were
re-substituted. That is correct behaviour, not an accident.

Four docs have no counterpart in `templates/`, so they are never regenerated. Leave them alone:
`docs/InAppFrequencyCapsAndServing.md`, `docs/InAppNotificationsJavascriptInterface.md`,
`docs/NativeDisplayFrequencyCaps.md` and `docs/NativeDisplayServing.md`.

In PR #1005 the `docs/CTCORECHANGELOG.md` diff happens to be byte-identical to the
`templates/CTCORECHANGELOG.md` diff — but only because that particular changelog text contains no
placeholders. Do not generalise that to a plain copy.

### Branch and PR naming

Current practice (last releases) is one release branch and one PR straight into `develop`, then a
`develop` → `master` PR:

| Release | Branch | PR title |
|---|---|---|
| core 9.0.0 (#1140) | `release/core_9.0.0` | `Release core 9.0.0` |
| core 8.6.0 (#1125) | `release/core_8.5.1` | `Release core 8.6.0` |
| core 8.4.0 + PT 2.5.0 (#1042) | `release/core8.4.0_pt2.5.0` | (release PR) |
| core 8.4.1 (#1051) | `task/release/core/8.4.1` | (release PR) |
| PT 2.6.0 (#1102) | `task/SDK-6161-release-pt-2.6.0` | (release PR) |
| `develop` → `master` | `develop` | `Android Core 8.6.0` style, no fixed form |

The two-branch flow of PR #1005 (May 2026) is the older style: `task/release/core/8.2.0` plus
`chore/release/8.2.0`, title `docs changes and version bump SDK-5709`, empty body. No recent release
used a chores branch. Ask the user which style to use. CI accepts `release/`, `chore/` and `task/`
branches.

---

## 3. Changelog formats

### `templates/CTCORECHANGELOG.md` — prepend directly under the `##` title

```markdown
## CleverTap Android SDK CHANGE LOG
### Version 8.2.0 (May 19, 2026)

#### New Features
* **Feature Name:** One-sentence description ending in a full stop.
  * **Sub-point:** Nested detail.
    * **Note:** Caveats and gotchas go in a `**Note:**` bullet.

#### Improvements
* Description.

#### Behavioral Notes
* **Topic:** Description.

#### Breaking API Changes
* **Breaking Change:**
  * Details text

#### Bug Fixes
* Description.
```

Section heading order, exactly as observed: **New Features → Improvements → Behavioral
Notes → Breaking API Changes → Bug Fixes**. Omit any section with no entries.

Style rules observed consistently:
- Feature bullets lead with a **bold label**, then a colon, then prose.
- Code identifiers in backticks: `` `fetchInbox()` ``, `` `CleverTapAPI` ``.
- Nesting goes three levels deep for caveats.
- Every bullet ends with a full stop.

### `CHANGELOG.md` (root) — one dated entry per release date, newest first

One date, one bullet per shipping module (core first):

```markdown
## CHANGE LOG.

### December 3, 2026
* [CleverTap Android SDK v9.0.0](docs/CTCORECHANGELOG.md).
* [CleverTap Push Templates SDK v2.8.0](docs/CTPUSHTEMPLATESCHANGELOG.md).
* [CleverTap Geofence SDK v1.5.0](docs/CTGEOFENCECHANGELOG.md).
* [CleverTap Huawei Push SDK v1.6.0](docs/CTHUAWEIPUSHCHANGELOG.md).

### November 10, 2026
* [CleverTap Android SDK v8.6.0](docs/CTCORECHANGELOG.md).
```

Note the trailing full stop after the link, and the **relative** path.

### HMS and geofence changelogs use a different shape

`templates/CTHUAWEIPUSHCHANGELOG.md` and `templates/CTGEOFENCECHANGELOG.md`: a blank line after the
`##` title, then a flat bullet list directly under the version heading, with no `####` sections:

```markdown
## CleverTap Geofence SDK CHANGE LOG

### Version 1.5.0 (December 3, 2026)
* Adds support for Android 17, making it compliant with Android 17 requirements.
* Updates Minimum Android SDK version to API 23 (Android 6.0)
```

`templates/CTPUSHTEMPLATESCHANGELOG.md` has no blank line after the title and uses `####` sections
(for example `#### New Features`), like core. Copy the top of the existing file when you prepend.

---

## 4. GitHub release — fully deterministic

Release **name** is the date. For a single module the body is exactly:

```markdown
* [CleverTap Android SDK v8.6.0](https://github.com/CleverTap/clevertap-android-sdk/blob/master/docs/CTCORECHANGELOG.md)

**Full Changelog**: https://github.com/CleverTap/clevertap-android-sdk/compare/corev8.5.0_ptv2.7.0...corev8.6.0
```

Per-module link targets:

| Module | Bullet text | Changelog path |
|---|---|---|
| Core | `CleverTap Android SDK v<version>` | `docs/CTCORECHANGELOG.md` |
| Push Templates | `CleverTap Push Templates SDK v<version>` | `docs/CTPUSHTEMPLATESCHANGELOG.md` |
| Huawei | `CleverTap Huawei Push SDK v<version>` | `docs/CTHUAWEIPUSHCHANGELOG.md` |
| Geofence | `CleverTap Geofence SDK v<version>` | `docs/CTGEOFENCECHANGELOG.md` |

### Multi-module release body — verified against `corev8.5.0_ptv2.7.0`

Real body of the October 15, 2026 release (core 8.5.0 + push templates 2.7.0):

```markdown
* [CleverTap Android SDK v8.5.0](https://github.com/CleverTap/clevertap-android-sdk/blob/master/docs/CTCORECHANGELOG.md)
* [CleverTap Push Templates SDK v2.7.0](https://github.com/CleverTap/clevertap-android-sdk/blob/master/docs/CTPUSHTEMPLATESCHANGELOG.md)

**Full Changelog**: https://github.com/CleverTap/clevertap-android-sdk/compare/ptv2.6.0...corev8.5.0_ptv2.7.0
```

| Rule | Detail |
|---|---|
| One bullet per shipping module | Core first, then the others |
| The compare range | `<previous tag>...<new tag>`, previous first. The new tag is the combined tag for a multi-module release. |
| No trailing full stop | Old releases (`ptv2.4.0`, `corev7.2.0_...`) have a stray `.` after a link. Omit it. |

The Confluence page of such a release lists each module as its own row in the SDK table, each
linking the same combined tag (see `[Android Release] July 28, 2026`, id `6958383117`, core 8.4.0 + PT 2.5.0).

### Previous tag: what the team really did

| Tag | Compared against | Note |
|---|---|---|
| `corev8.6.0` | `corev8.5.0_ptv2.7.0` | latest tag of any module |
| `corev8.5.0_ptv2.7.0` | `ptv2.6.0` | latest tag of any module |
| `ptv2.6.0` | `corev8.4.0_ptv2.5.0` | latest tag of any module |
| `corev8.4.1` | `corev8.4.0_ptv2.5.0` | latest tag of any module |
| `corev8.4.0_ptv2.5.0` | `corev8.3.0` | |
| `corev8.3.0` | `corev8.2.0` | the link in that release is **reversed** (`corev8.3.0...corev8.2.0`) |
| `corev8.1.0` | `ptv2.4.0` | latest tag of any module |
| `hmsv1.5.1` | `corev7.5.2` | the link uses two dots (`..`) |

**Rule to implement:** `compare/<previous>...<current>`, previous first, three dots. `<previous>` is
the latest earlier tag of any module, combined tags included. Find candidates with
`git tag --merged origin/master --sort=-creatordate | head -5`, then confirm with the user.

To find one module's version, search with a leading glob, because the version may sit inside a
combined tag: `git tag --list '*ptv*'` (`ptv2.5.0` exists only as `corev8.4.0_ptv2.5.0`).

---

## 5. Confluence page

- **Parent:** SDK Releases — page id `2139258925`
- **Canonical template:** page id `4401070108` (not re-read in December 2026), `[<Platform> Release] Month DD, YYYY template`
- **Title:** `[Android Release] Month D, YYYY`
- **The space is shared across platforms** — sibling pages exist for ReactNative, Flutter and
  Cordova, and the template literally uses `<Platform>` as a variable. This is the strongest
  evidence that the renderer layer is genuinely reusable across SDKs.

### Structure, from the most recent real page (June 4, 2026, core 8.3.0)

```markdown
### SDK Releases:

| **SDK** | **Version** | **Link** | **New release** |
| --- | --- | --- | --- |
| Core | 8.3.0 | `<link to the github release tag>` | Yes |

### Changelog [Core]

```
<VERBATIM copy of the templates/CTCORECHANGELOG.md entry for this version>
```

### TAN
N/A

### Testing Scope
* bullet list

### Jira Tickets
<link to the parent Jira ticket>

_This above ticket has all the sub tickets that were addressed in this release_

### Dev QA
@mention

### QA Testing
TBD

### Github Issues Fixed
N/A

## Checklist

Publish process details : https://wizrocket.atlassian.net/wiki/spaces/EN/pages/2894692467

| **Tasks** |  |
| --- | --- |
| Develop branch ready | Yes |
| QA Done | No |
| Github Changelog Merged | No |
| Version Bump SDK | No |
| Master merge | No |
| Test sample app with latest changes (locally compiled project+app together) | No |
| Publishing process [link](https://wizrocket.atlassian.net/wiki/spaces/EN/pages/2894692467) | No |
| Test sample app with remote changes once changes are live | No |
| Update tickets marked in deployment/open bug status | No |
| Update sample apps - BR, CTSample | No |
| Clevertap website updates [docs page] Changelog, Version updates, new features | No |
```

Key point: the **Changelog [Core] code block is a verbatim copy** of the changelog entry
already written in `templates/CTCORECHANGELOG.md`. Zero new writing. Pure re-render.

Older pages (2025 and earlier) use a slightly different checklist that also has a "Release
ticket" row and a "Master tag" row instead of "Master merge". Follow the **June 2026** shape.

### Two gaps found in the current practice

1. **Pages are missing entirely for recent releases.** There is no page for `8.1.0`
   (April 17, 2026) or `8.2.0` (May 20, 2026). Confirmed by CQL search across the whole EN
   space, not just this parent. The step gets skipped under time pressure.
2. **The checklist is never updated after the release.** On the June 4, 2026 page — a release
   that shipped nearly two months ago — ten of eleven rows still read `No`. The page is
   created at draft time and abandoned.

**Fixed by decision 4:** the page is still created at the start — its URL is needed for the
Slack message — but the skill must **update the checklist as each step completes**, and the
final gate does not pass until every row reads `Yes`.

---

## 6. Date inconsistency worth deciding

For core 8.2.0 there are two different dates in play:

| Where | Date |
|---|---|
| `templates/CTCORECHANGELOG.md` heading | `Version 8.2.0 (May 19, 2026)` |
| `CHANGELOG.md` (root) entry | `### May 19, 2026` |
| GitHub release name | `May 20, 2026` |

The changelog date is when the release PR was written; the release name is when it actually
published (the release was published May 19, 20:43 UTC, which is May 20 in IST).

**Decision 3: they must match.** Both render from a single `release_date` in the manifest.

**Edge case the skill must handle.** The changelog date is committed *before* publishing, so if
the publish slips to the next day the committed date becomes wrong. Immediately before creating
the GitHub release, the skill must compare today's date against `release_date`:

| Situation | Action |
|---|---|
| Today matches `release_date` | Proceed |
| Publish slipped | Stop and ask. Either correct the date in `CHANGELOG.md` and `templates/CTCORECHANGELOG.md` (then run `copyTemplates` so `docs/` follows) with a follow-up PR (`develop`, then `master`), or knowingly accept the mismatch. Never silently name the GitHub release a different date than the changelog. |

---

## 7. Slack message for `#sdk-scrumteam`

Authored fresh (decision 1), not mined — no Slack MCP server is configured in `.mcp.json`, and
we would rather own a clean format than inherit an inconsistent one.

Agreed shape: **headline naming what went live → changelog → release tag → Confluence page →
thanks**.

### Slack does NOT understand Markdown — this matters for copy-paste

Slack uses its own syntax called `mrkdwn`. It overlaps with Markdown just enough to be
misleading.

| Thing | Markdown | Slack `mrkdwn` |
|---|---|---|
| Bold | `**text**` | `*text*` |
| Italic | `*text*` | `_text_` |
| Strikethrough | `~~text~~` | `~text~` |
| Link with a label | `[label](url)` | `<url\|label>` |
| Bullet list | `- item` | no syntax at all — paste a literal `•` character |
| Heading | `# Heading` | not supported |

**The catch that decides our format:** `<url|label>` is **API-only syntax**. It works when a
message is sent through `chat.postMessage` or an incoming webhook. If you *paste* it into the
Slack message box it stays literal — the reader sees
`<https://github.com/...|CTCORECHANGELOG.md>`, which looks broken.

So there are two variants. **Use the paste-safe one today.**

### Variant 1 — paste-safe (current default)

Bare URLs, which Slack auto-links on paste, and `*bold*`, which the composer converts.

```
🚀 *CleverTap Core Android SDK v8.6.0 is live!*

📝 *Changelog* → https://github.com/CleverTap/clevertap-android-sdk/blob/master/docs/CTCORECHANGELOG.md#version-860-november-10-2026
🏷️ *Release tag* → https://github.com/CleverTap/clevertap-android-sdk/releases/tag/corev8.6.0
📄 *Release page* → https://wizrocket.atlassian.net/wiki/spaces/EN/pages/1234567890

🙌 Huge thanks to everyone involved in this release!
```

Multi-module — one combined tag, so one tag link, but a changelog line per module:

```
🚀 *CleverTap Android SDKs are live!* — Core v8.5.0, Push Templates v2.7.0

📝 *Changelogs*
    • Core → https://github.com/CleverTap/clevertap-android-sdk/blob/master/docs/CTCORECHANGELOG.md#version-860-november-10-2026
    • Push Templates → https://github.com/CleverTap/clevertap-android-sdk/blob/master/docs/CTPUSHTEMPLATESCHANGELOG.md#version-270-october-15-2026
🏷️ *Release tag* → https://github.com/CleverTap/clevertap-android-sdk/releases/tag/corev8.5.0_ptv2.7.0
📄 *Release page* → https://wizrocket.atlassian.net/wiki/spaces/EN/pages/1234567890

🙌 Huge thanks to everyone involved in this release!
```

### Variant 2 — webhook / API (only if a Slack credential is obtained later)

Identical content, but labelled links become possible and the message reads much cleaner:

```
📝 *Changelog* → <https://github.com/CleverTap/clevertap-android-sdk/blob/master/docs/CTCORECHANGELOG.md#version-860-november-10-2026|Version 8.6.0>
🏷️ *Release tag* → <https://github.com/CleverTap/clevertap-android-sdk/releases/tag/corev8.6.0|corev8.6.0>
```

### The changelog link is a deep link to the version heading

Not the top of the file. GitHub generates a heading anchor by lowercasing the heading, removing
anything that is not alphanumeric / space / hyphen, then replacing spaces with hyphens.

| Changelog heading | Anchor |
|---|---|
| `### Version 8.6.0 (November 10, 2026)` | `#version-860-november-10-2026` |
| `### Version 2.7.0 (October 15, 2026)` | `#version-270-october-15-2026` |

Note the version's dots vanish (`8.6.0` → `860`) and the parentheses and comma disappear.

### Formatting notes

- Module display names: `Core`, `Push Templates`, `Huawei Push`, `Geofence`.
- The headline uses the full product name — `CleverTap Core Android SDK`, not `core`.
- **Ordering constraint:** this message is last, because it needs both the GitHub release URL
  and the Confluence page URL. The Confluence page is created first (decision 4), so its URL is
  already in hand.

### Delivery

No Slack credential exists today, so the skill **renders variant 1 and stops**. You copy and
send it. An incoming webhook would unlock variant 2 and direct posting — tracked as an open
question in `RELEASE_AUTOMATION_APPROACHES.md`.

---

## 8. Publishing to Maven Central — verified commands

### Which publish task to use, and why

The project uses the **`com.vanniktech.maven.publish` plugin**. On `master` (8.x releases) it is
**0.32.0** with `publishToMavenCentral("CENTRAL_PORTAL")`. On `develop` it is **0.36.0**
(`gradle/libs.versions.toml`, `vanniktech_maven_pulish_plugin`) and `gradle-scripts/commons.gradle`
calls `publishToMavenCentral()` with no argument. 9.0.0 is the first release on 0.36.0.
Everything marked "proven" below was proven on 0.32.0 only. Before the first 9.0.0 publish run
`./gradlew :clevertap-core:tasks --group publishing` and confirm the task names. A dry run on
`develop` lists `publishMavenPublicationToMavenCentralRepository`, `publishAllPublicationsToMavenCentralRepository`,
`publishToMavenCentral` and `publishAndReleaseToMavenCentral`, but nobody has run the upload on 0.36.0.
The 0.32.0 setup was:

```groovy
mavenPublishing {
    publishToMavenCentral("CENTRAL_PORTAL")
    signAllPublications()
    coordinates(publishedGroupId, artifact, libraryVersion)
    // pom { name / description / licenses / developers / scm }
}
```

The [runbook](https://wizrocket.atlassian.net/wiki/spaces/EN/pages/2894692467/Android+SDK+Publish+Process)
says to run `publishMavenPublicationToMavenCentralRepository`, and that is what the team actually
clicks in the Android Studio Gradle panel (`clevertap-core` → Tasks → publishing). **This is the
proven path — the skill uses it.**

For context, here is how it relates to the plugin's own task, compared with `--dry-run`:

| Task run | Task graph that actually executes |
|---|---|
| `publishMavenPublicationToMavenCentralRepository` | `prepareLintJarForPublish` → `bundleReleaseAar` → `signMavenPublication` → `publishMavenPublicationToMavenCentralRepository` |
| **`publishToMavenCentral`** | the same four, **plus** `publishAllPublicationsToMavenCentralRepository` → `publishToMavenCentral` |

So `publishToMavenCentral` is a **strict superset** — it runs the runbook's task first, then two
more steps.

**How the difference arises.** In `CENTRAL_PORTAL` mode the repository named `mavenCentral` is
not a remote server. The Central Portal API accepts a *zipped bundle*, not individual artifact
uploads, so the plugin stages the signed AAR, POM and sources into a local folder first, then
zips and POSTs that bundle. Splitting it that way means:

| Task | What it does |
|---|---|
| `publishMavenPublicationToMavenCentralRepository` | Signs the artifacts and writes them into the local staging folder. A prerequisite step. |
| `publishToMavenCentral` | The above, **then** zips the bundle and uploads it to the Central Portal, creating the deployment that shows as *Validated* |

### …but the per-repository task does upload, and that is settled empirically

The plugin's documentation
([vanniktech.github.io/gradle-maven-publish-plugin/central](https://vanniktech.github.io/gradle-maven-publish-plugin/central/))
documents only `publishToMavenCentral` and `publishAndReleaseToMavenCentral`, and never mentions
the per-repository task. That raised a worry that the runbook's task might stage artifacts
locally without uploading.

**On 0.32.0 that worry was unfounded.** Every 8.x CleverTap Android release — including core 8.3.0 — shipped
by clicking `publishMavenPublicationToMavenCentralRepository` in the IDE and then releasing the
resulting deployment from the Central Portal website. If it did not upload, there would be no
deployment on the website to release. The plugin evidently completes the bundle upload at build
end via its build service, even when only the per-repository task is invoked.

Shipped releases beat inference from documentation, so the command stays as is for 8.x. On 0.36.0
this is not proven: after the upload check the Sonatype page. If no deployment appears, stop and ask
the user whether to use `publishToMavenCentral` instead. It uploads without releasing, because the
bare `publishToMavenCentral()` has no automatic release.

Worth noting *why* the team uses this task: as the IDE Gradle panel screenshot shows, the
`publishing` group lists `publishAllPublicationsToMavenCentralRepository`,
`publishMavenPublicationToMavenCentralRepository`, `publishMavenPublicationToMavenLocal` and
`publishToMavenLocal` — but **not** `publishToMavenCentral`. The runbook documented what was
clickable. (Gradle's own `tasks --all` does list `publishToMavenCentral`, so the IDE panel is
likely stale and needs a Gradle sync — irrelevant now, but explains the history.)

### The three tasks, and which to use

| Task | What it does | Use it? |
|---|---|---|
| `publishMavenPublicationToMavenLocal` | Publishes to the local `~/.m2` cache | ✅ Safe dry run |
| **`publishMavenPublicationToMavenCentralRepository`** | Uploads a deployment to the Central Portal and **leaves it for manual publishing** | ✅ **This is the one** — proven in production, and it preserves the human gate |
| `publishToMavenCentral` | Same outcome via the plugin's documented entry point (a superset of the above) | 🟡 Works, but there is no reason to change a proven command |
| `publishAndReleaseToMavenCentral` | Uploads **and auto-releases to Maven Central** | ❌ **Never.** It destroys the irreversible-action gate. |

### Commands the skill runs

The command-line equivalent of what the team clicks in the IDE:

```bash
./gradlew clean
./gradlew :clevertap-core:assembleRelease
./gradlew :clevertap-core:publishMavenPublicationToMavenLocal              # optional dry run
./gradlew :clevertap-core:publishMavenPublicationToMavenCentralRepository  # the real upload
```

Repeat the module-scoped tasks for every module being released — `:clevertap-pushtemplates`,
`:clevertap-hms`, `:clevertap-geofence`. Maven artifact ids: `clevertap-android-sdk`, `push-templates`,
`clevertap-hms-sdk`, `clevertap-geofence-sdk`. The CI workflow `Release Sanity` runs after the master
merge but does not publish (the publish action is commented out), so publishing stays manual.

**Verification gate.** After the upload, the skill must confirm a deployment exists and reads
*Validated* at <https://central.sonatype.com/publishing/deployments> before going any further. You
then click **Publish** yourself. That check is what makes the choice of task low-risk: a command
that silently failed to upload would be caught here, not after the release was announced.

### Prerequisites

The publish is fully non-interactive: the GPG passphrase lives in `signing.password`, so nothing
prompts for input and the skill can run it directly. Check these (key names only, never print values):

| Requirement | Where |
|---|---|
| `signing.keyId`, `signing.password`, `signing.secretKeyRingFile` | `~/.gradle/gradle.properties` |
| `mavenCentralUsername`, `mavenCentralPassword` | `~/.gradle/gradle.properties` |
| The `.gpg` keyring file that `signing.secretKeyRingFile` points at | exists on disk |
| GPG installed, secret key present, not expired or revoked | `gpg --list-secret-keys` |

`developerId`, `developerName` and `developerEmail` are not prerequisites: they are hard-coded in
`gradle-scripts/commons.gradle`.

`local.properties` (gitignored) may also carry `ossrhUsername` / `ossrhPassword`. Those are legacy OSSRH
credentials; the Central Portal path does not read them. Harmless, but not what authenticates
the upload.

**If a future machine is missing any of the above**, the skill stops and walks the user through
the relevant section of the runbook — key generation, keyserver upload, then the 30-minute wait
for the public key to replicate before signing will verify.

---

## 9. Bearded Robot (BR) app

Moved to its own file: **`bearded-robot.md`**, in this same folder.

It covers the local CT-Apps paths, the existing `br-*` skills to reuse, the `br-sync-core-sdk.yml`
automation that owns the dependency bump, the BR version scheme, the build commands, the
`SDK Bearded Robot Builds` page format, and four points of drift in the Confluence build doc —
including the one trap that matters most: with `com.clevertap.sdkSource=true` set in
`local.properties`, a `remoteAars` build silently compiles the SDK from your local working tree
instead of Maven Central.
