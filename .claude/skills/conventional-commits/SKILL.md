---
name: conventional-commits
description: Write commit messages and PR titles in the recommended `type(SDK-1234): text` format. Use when committing, changing a commit message, or writing a PR title or squash-merge message.
---

# Conventional Commits

Recent history mixes `feat`/`fix`/`chore(SDK-1234):`, `task(SDK-1234):`, `SDK-1234:` and plain text, and no CI
enforces a format. New commits should use the format below. `task(SDK-1234):` is also seen and is accepted.
Squash merge is common, so the PR title becomes the commit message (GitHub adds ` (#1234)`).

Format: `type(scope): description`

- `type`: one of the types below.
- `scope`: the Jira key, for example `SDK-1234`. Leave it out only when there is no ticket.
- `description`: imperative, no full stop, short (aim for 72 characters or fewer; history has longer ones and capital first letters).

## Types

| Type | Use for |
|---|---|
| `feat` | New feature |
| `fix` | Bug fix |
| `refactor` | Code change that keeps behaviour the same |
| `perf` | Performance improvement |
| `test` | Adding or fixing tests only |
| `docs` | Documentation only (README, `docs/`, changelog text) |
| `style` | Formatting only, no logic change |
| `build` | Gradle, dependencies, versions |
| `ci` | Workflows under `.github/` |
| `chore` | Cleanup and anything that fits nowhere else |
| `revert` | Reverting an earlier commit |

`task` is also used as a type in history. Otherwise, for a `task/` branch use `feat`, `refactor` or `chore`,
and for a `bug/` branch use `fix`.

## Rules

1. One logical change per commit.
2. The PR title uses the same format. If the PR is squash-merged, the title becomes the commit message.
3. Breaking change: put `!` after the type or scope, for example `feat(SDK-1234)!: remove deprecated init`,
   and say what breaks in the PR description.
4. Revert: `revert(SDK-1234): short description`.

## Examples

- `fix(SDK-1234): use the current screen size to pick the tablet layout`
- `feat(SDK-1234): subscribe to the broadcast topic explicitly`
- `chore(SDK-1234): remove unused imports`
- `test(SDK-1234): complete the ignored executor test`
- `ci: run PR checks for release branches`
