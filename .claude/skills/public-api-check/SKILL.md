---
name: public-api-check
description: Find out whether a change alters the SDK's public API (signatures, visibility, nullability, behaviour, defaults) by comparing the compiled classes before and after. Use when a PR touches CleverTapAPI or any public class, removes or renames code, changes Kotlin visibility, or says "no API change".
---

# Check the public API

Customers and the hybrid wrappers (Flutter, React Native, Cordova, .NET) call the SDK. A removed or changed
public member breaks them at compile time or, for binary changes, at run time. This repo has no API dump or
binary-compatibility plugin yet, so compare the compiled classes by hand.

## What is public

- Every public or protected member of a class not marked `@RestrictTo` (Java and Kotlin).
- Treat `@RestrictTo` as "unsupported", not "invisible". Wrappers import classes that are not `@RestrictTo`
  (for example `CTProductConfigController`, `CTFeatureFlagsController`, `Logger`, `PushNotificationHandler`) and
  some that are (`CTVariableUtils`). Sibling modules call `LIBRARY_GROUP` members. Run the wrapper grep from
  `hybrid-sdk-impact` before you remove or rename anything.
- Kotlin: `internal` is not public. But `internal` compiles to a public JVM member, so bytecode alone cannot
  tell. Members get a name suffix: the module name (with `_`) plus the variant, for example
  `foo$clevertap_core_debug` in the debug classes this skill compares, `foo$clevertap_core_release` in a release
  AAR. Treat a mangled name as internal.
  Whole `internal` classes do not get a suffix. For those, check the Kotlin source.
- `CleverTapAPI.java` is the main entry point. Also the listener interfaces, callbacks, and the public
  classes of `clevertap-pushtemplates`, `clevertap-geofence` and `clevertap-hms`.

## Steps

1. List the changed classes: `git diff --name-only <base>...HEAD -- '*.java' '*.kt'`.
2. Compile base and head, the same way as in the `verify-no-behaviour-change` skill (a clean worktree for the base,
   then copy the two class folders of the module to scratch folders). That compiles the **debug** classes. For what
   the wrappers consume, compare the two release AARs instead (`unzip` each, then use `classes.jar`). Build both
   fresh: `<module>/build/outputs/aar/` can hold an old AAR from an earlier build.
3. For each changed class, dump the members that callers can see, in both folders, and diff the text:
   ```
   javap -protected -cp <classes-folder> com.clevertap.android.sdk.SomeClass
   ```
   `-protected` prints public and protected members. Do not combine it with `-public`.
   Ignore the noise from `Companion`, `access$...` and `$default` members (Kotlin, `@JvmOverloads`). A changed
   default argument shows up as a changed `$default` signature.
4. Annotations are not in that output. For a class or member that looks public, check the source for
   `@RestrictTo`. A new `@RestrictTo` on an existing public member is itself an API change for customers.
5. Read every line of the diff and sort it:

| Diff | Verdict |
|---|---|
| Member removed or renamed, parameter or return type changed, class made final or abstract | **Breaking.** Needs a decision before merge. |
| Nullability changed (`@Nullable`, `@NonNull`, Kotlin `?`) | Breaking for Kotlin callers. Treat as breaking. |
| Member added to a class customers extend, or abstract method added to an interface they implement | **Breaking** for them. A `default` or Kotlin default body is safe. |
| New public member on a class customers only call | Not breaking. Name it in the changelog. |
| A default value or a behaviour changed with the same signature | Not visible here. Read the diff and say it. |

## Also check by hand

- Anything a wrapper calls. Use the `hybrid-sdk-impact` skill to find what the wrappers use.
- Deprecations: add `@Deprecated` with a replacement, do not remove in the same release.
- Constants customers read (event names, keys, string values).

## Report

List each public difference, your verdict, and how many classes you compared. Say what you did not
check. If you found no difference, say "public API unchanged" and name the classes you compared.

## Suggestion for the team

A binary-compatibility validator in Gradle would run this check on every PR. The Kotlin
`binary-compatibility-validator` plugin dumps the public API into a file under version control and fails the
build when the dump changes. It is not set up in this repo (mixed Java and Kotlin), so spike it before
relying on it.
