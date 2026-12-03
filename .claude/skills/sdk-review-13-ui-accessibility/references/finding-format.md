# Finding format (shared by every phase skill)

Each phase writes ONE file `phase-<N>-<slug>.md` in the run folder:

```markdown
# Phase <N> - <Name>
**Ref:** PR #<N> @ <sha> | **Scope checked:** <passes done, files read>

### [P<N>-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
- **Status:** CONFIRMED | NARROWED | PRE-EXISTING | QUESTION
- **In simple words:** ONE sentence, max 30 words, beginner-level English, no jargon (explain any technical term in a few words). Used as the table cell.
- **Code:** (quoted from the head commit, a few lines)
- **Why it is a problem:** plain words
- **Scenario:** (this is the EXAMPLE column of the summary table: one concrete story a beginner can picture, 1-2 plain sentences: who does what, what breaks, who is hurt; so the reader can judge the severity)  user/app action -> internal steps -> visible damage (races: Thread A at L1, Thread B at L2, result)
- **Fix:** smallest correct change, code
- **Test:** sketch naming real classes; fails before the fix, passes after
- **Already raised by:** <reviewer/bot> (only if true)

## Not verified
- <anything needing a device, hybrid, full suite, ...>

## Dropped / narrowed
- <claim> -> dropped because <reason> | narrowed from <x> to <y>
```

Language rule: every phase writes plain, simple English. Short sentences, concrete words, say what happens to the user or developer. Each item in `## Not verified` and `## Dropped / narrowed` is one short plain sentence too, and also states how to check it.

Rules: the heading line is machine-parsed (label, location and title separated by ` | `). Use exactly the three labels.
A phase with no findings still writes the file with "No findings" and its Scope checked / Not verified lists.


## Summary table at the top of every phase file
Every phase file starts (after the title and `Ref:` line) with `## Summary table`: one row per finding, columns
`No. | Severity | Review (what is the issue) | Example (what could happen) | Recommended solution`, ordered MAJOR, MEDIUM, MINOR.
The orchestrator generates it with `scripts/phase_summary.py` (idempotent, between `<!-- summary-table:start -->` and `<!-- summary-table:end -->`).
When a phase skill runs alone, write the same table yourself. Cells are short and plain; details stay in the finding blocks below.
