# Tasks: The Spotter as an agent (spike first)

**Spec**: `spec.md` revision 1 · **Plan**: `plan.md` · **Branch**: `005-spotter-agent`, from `main`

Rules: in order; one commit per task with the task id; nothing in `pc/src/`, `shared/` or any test's expected output changes in part A; the full suite and `spotter_check.py --count` (54 calls, 5 new) stay as they are. Local calls are free. Any DeepSeek call needs the owner's yes with the cost estimate first (working rule 3). Stop at the gate.

## Part A: the spike (about 4 to 5 h)

- [ ] **T501 The spike tool** (2.5 h). Write `pc/tools/spike_choose.py` as plan sections 3 and 4 say: base, choose and the `--zoom` variant; recordings and the ledger per run; `--paid` and `--max-usd` for cloud profiles (spec FR-004); the report and the runs file. Smoke test: one clip, one repeat, on the owner's chosen local profile.
  *Done when*: the smoke test writes a `choose_<profile>.md` with base and choose rows; `--report-only` rewrites it from the recordings with no call; the full suite and `spotter_check.py --count` are unchanged; on a cloud profile without `--paid` the tool prints the estimate and sends nothing.

- [ ] **T502 Measure and answer the gate** (2 h, plus the owner's marking). Run the 8 starter clips, 2 repeats, on the local profile: base, choose, and choose+zoom. Show the owner the totals. Then, after the owner's yes to the printed estimate (about 0.57 USD, cap 0.90), the same on `deepseek-flash` (choose+zoom too if the local run showed it moving answers). The owner marks the outcome sentences that are new. Write "Spike 005: choose" in `docs/provider-notes.md`: both tables, the gate's four lines with yes or no and evidence, and the recommendation (go, keep choose, or stop).
  *Done when*: both result files and the provider-notes section are committed; the owner has the gate's answer. Then stop: part B starts only on the owner's decision.

## Part B: the agent (outline, only after a "go")

Written in full after the spike, from its numbers: the tools in `agents/spotter.py`, the agent with agent-core and its recording and replay, the fallback, `spotter_check --agent`, the measurement, documents and review (about 20 h). The Android port is a separate estimate (about 12 h).
