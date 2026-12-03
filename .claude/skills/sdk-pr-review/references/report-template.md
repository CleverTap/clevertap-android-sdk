# Report layout (built by scripts/merge_report.py)

```
# Code Review: PR #<N> - <title>
PR | Base | Head @ sha | date | type
Verdict / Counts / Highest-value fix
## Summary table (all phases, MAJOR first)
## Phase 17 - General baseline first, then Phase 0 - Regression sweep ... Phase 22 - Code formatting   (phase files verbatim, "not run" if skipped)
## Not verified (union of all phases)
## Dropped / narrowed (union)
## Footer: phases run, commit reviewed, MAJORs re-verified by the orchestrator
```
Plain English, short sentences. Snippets copied from real source. No local paths, secrets, personal data.
