# Feature Specification: The Spotter as an agent (spike first)

**Feature branch**: `005-spotter-agent`
**Created**: 2026-12-17
**Status**: Draft, revision 1. Part A (the spike, T501 and T502) is specified and may start. Part B (the agent) is an outline, written in full only if the spike's gate (section 6) says go.
**Input**: "how can the spotter become an agent" ... "ok prepare a plan and let's start with the 4-hour spike as suggested, sync with the current state of this repo. i will try on PC first" (owner, 2026-12-17).
**Read from**: `main` at `1252f1d` (2026-12-17): `pc/src/epic_replay/agents/spotter.py`, `pc/src/epic_replay/media/contact_sheet.py`, `pc/tools/spotter_check.py`, `shared/copy/spotter.json`, `docs/provider-notes.md`, 001 `plan.md` 4.3, 4.4 and 4.15.

## 1. Summary

Today the Spotter (S2) is a fixed sequence of plain vision calls: five contact sheets and one events call, sent at once (001 plan.md 4.3, revision 8). The code then proposes the key moment from the surest sheet, and the user picks the climax on the play card. The only agent in the pipeline is the Commentator (S5).

This feature asks whether an agent, choosing what to look at next, would propose the right moment more often. It starts with a spike that tests the one extra look an agent would most often take, on the PC, before any agent is built.

## 2. What the measurements already say (sync with the repository)

The idea discussed on 2026-12-17 was that the overview finds roughly the right moment and an agent would zoom in to make it precise. **The T003 numbers do not support that**, so the spike tests something else:

- **T003 already had zooming.** It ran refining passes on the surest sheet (`contact_sheet.refine`, still in the code), and still got 2 of 16 strict and 3 of 16 "any" within 0.25 s (docs/provider-notes.md, "T003 contact sheets (2026-10-20)").
- **The misses are the wrong moment, not an imprecise one.** Half the strict errors (8 of 16) are 2.8 to 6.2 s. When the label was within 1.5 s of an S1 candidate (6 of 8 clips), the model still missed it on 10 of 12 repeats. The notes conclude that "the candidates are not what limits the key moment, the choice is".
- **Several valid moments are common**: two baskets, two flips, a skater's flip. A model asked for "the high point" picks one of several, differently each repeat.
- **The outcome is mostly right**: 13 of 16 by the owner's verdicts. The model knows what happened, but not when.
- **The current S2 and S3 have never been measured on DeepSeek.** The DeepSeek row in provider-notes is the T003 spike: five candidates, refining passes, calls in sequence. The local profiles were measured on the current code (`spotter_check --profile`). Only local profiles are measured so far: Qwen3.5 4B 1/16 strict and 2/16 any, Gemma 4 E2B 0/16 and 1/16, Qwen3-VL 2B 1/16 and 2/16.

So the agent's most useful extra look is **a choice between the moments already found**, not a zoom. That was the `compare` tool of the 2026-12-17 discussion.

## 3. The spike (part A)

**Question:** after the overview, does one extra call that shows the vision model the candidate moments side by side and asks which one is the climax make the proposal land on a valid moment more often?

**The extra call, "choose":**
- **One sheet of up to nine cells**, built by the existing `contact_sheet.write_sheet` from a list of frames. The cells are the candidate moments in time order, with no duplicates within `OTHER_MOMENT_GAP_S` (0.5 s): the overview's proposal, the other high points it reported, and the top five S1 candidates at their sound onsets, which together are the play card's `climax.candidates`. If there are more than nine, keep the proposal, then the S1 candidates in score order, then the other high points.
- **Asks:** given the outcome the overview already found (the surest sheet's `activity` and `outcome`), which cell shows the moment the video is about, the second-best cell, and how sure, 0 to 10. The answer is a cell (working rule 10). The question goes in `shared/copy/` beside the Spotter's other words, only if the gate says go; during the spike it lives in the spike tool.
- **Does not ask for a time or a frame**, and does not show the overview sheets again: one image, nine cells.

**Variants measured on the same clips, repeats and labels:**

| Variant | What runs | Calls a run |
|---|---|---|
| **base** | The current S2 and S3, unchanged | 6 (5 sheets, 1 events), in parallel |
| **choose** | base, then the choose call; the proposal becomes the chosen cell's frame, snapped to sound as today | 7 (the 7th after the others) |
| **choose+zoom** (only if time allows) | choose, then one `refine` pass around the chosen cell | 8 |

**Measured per clip and repeat** (the columns of `spotter_check --profile`, plus two): outcome sentence; error strict and any; within tolerance strict and any; **candidate recall** (a valid moment among the play card's choices, which choose must not lower because it reorders and never removes); **latency to the play sheet**; **cost**. Plus, for choose: whether it kept or changed the overview's proposal, and whether a change moved towards or away from a valid moment.

**Where:** on the PC, with the 8 starter clips in `eval/clips/` and the labels in `eval/labels/`, as T003. fk_save has a label but was not run in T003; it is included if its clip is present.

**Profiles:**
1. **First, free:** the local profile the owner chooses (the best local Spotter so far: Qwen3.5 4B or Qwen3-VL 2B), 8 clips with 2 repeats, at no cost. This checks the tool end to end and gives a first answer.
2. **Then, paid, after the owner's yes:** `deepseek-flash`, 8 clips with 2 repeats, base and choose. This is the first like-for-like DeepSeek measurement of the current S2 and S3. The estimated cost is below.

## 4. Requirements (spike)

- **FR-001** The spike is a tool, `pc/tools/spike_choose.py`, plus a report. It does not change `agents/spotter.py`, the stages, the prompts in `shared/copy/`, the recordings or any test's expected output. The full suite and `spotter_check.py --count` (54 calls, 5 new) are unchanged.
- **FR-002** It reuses the running code: `spotter_check.prepare` and `measure`, or the same steps, for base; `SpotterTools`, `build_play_sheet` and `contact_sheet` for choose. Choose builds its sheet only from frames the code already has, with cell-to-frame mapping in code.
- **FR-003** Every vision call goes through `VisionAdapter` with a `Recorder` in record mode into `pc/eval/spike/recordings/choose/<profile>/r<k>/<clip>/`, and through the `Ledger`, so the spending caps hold and a re-run of the report replays without paying.
- **FR-004** A cloud profile runs only with `--paid` and an explicit `--max-usd`, which defaults to the estimate in section 5 plus 50 percent. The tool prints the estimate and stops before the first call unless `--paid` is given (working rule 3). Local profiles need neither.
- **FR-005** Output: `pc/eval/spike/choose_<profile>.md` (per-run table and totals per variant) and `choose_<profile>_runs.json`. The owner's outcome verdicts are reused from `<profile>_outcomes.json` where the overview's sentence is the same, and asked for otherwise.
- **FR-006** Results and the gate's answer are written to `docs/provider-notes.md`, in a new section "Spike 005: choose".

## 5. Cost and time

- **Local profile:** 0 USD; about 16 runs of 7 calls, roughly 6 to 20 s a run, so about 10 minutes of machine time.
- **DeepSeek:** base is about 0.032 USD a run (T003's per-run cost; the current base sends fewer calls, so likely less), and choose adds one call of about 0.0035 USD. Base and choose on 8 clips with 2 repeats: 16 × 0.032 + 16 × 0.0035 ≈ **0.57 USD**. Choose reuses the same run's base calls, so base is not paid twice. With choose+zoom, about 0.06 USD more. **Cap: 0.90 USD.**
- **Latency:** choose adds one sequential call. T003 measured a sheet call at median 7.1 s and 90th percentile 33 s, so the play card would come about 7 s later, sometimes about 30 s.
- **Work:** about 4 to 5 hours (tasks T501 and T502), plus the owner's marking.

## 6. The gate (decided from the DeepSeek numbers)

**Go to part B (the agent)** only if all of these hold on DeepSeek:
1. Choose's proposal is within tolerance of a valid moment ("any") on **at least 3 more of the 16 repeats** than base.
2. Candidate recall does not drop on any clip.
3. Choose changes base's proposal away from a valid moment on **at most 1 repeat**.
4. Extra cost under 0.01 USD a run, and extra latency at median under 15 s.

**Keep choose without an agent** (a one-line change to the fixed sequence, specified then as a revision of 001) if lines 1 to 4 hold, but choose+zoom adds nothing over choose. A seventh fixed call is cheaper than an agent and gets the same gain.

**Stop** if line 1 fails. The play card already makes the user's pick the climax, so an agent would not pay for itself. Record the result and close this spec.

If the local profile already fails line 1 badly (0 or 1 more), the owner decides whether DeepSeek is still worth 0.57 USD.

## 7. Part B, outline (only after a "go")

A ReAct agent on the text profile, built like the Commentator, over these tools. Images never reach agent-core: the tools call the vision model and return text (working rule 4).
- `clip_info()`: code only.
- `overview()`: today's six parallel calls, returned as text per sheet.
- `choose(cells)`: the spike's call, over the candidates the agent selects.
- `zoom(sheet, cell)`: a `refine` pass, only if the spike's choose+zoom earned it.
- `submit(proposal, alternatives)`: validated like `submit_play_sheet`, with cells only (rule 10).

Limits live in the tools: at most 3 extra vision calls a run, a cost reservation per call, a fixed iteration limit. The coded fallback is today's sequence plus choose if that was kept. On Android it would be a Kotlin loop like `CommentatorRun.kt`. Estimate: about 20 h on the PC and 12 h on Android, re-estimated from the spike.

## 8. Out of scope

Changing the play card or the user's pick (FR-007 and FR-010 of 001 stay), the events call, the Commentator, Android in part A, and new labels. If the labels' whole-second rounding blurs the result, the owner may relabel the clips the spike disagrees on, as a separate decision.

## 9. Revision history

- Revision 1 (2026-12-17): first draft, from `main` at `1252f1d`. It replaces the "zoom first" idea of the same day with "choose first", following the T003 findings in section 2.
