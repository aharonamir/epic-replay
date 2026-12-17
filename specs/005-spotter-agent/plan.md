# Implementation Plan: The Spotter as an agent (spike first)

**Spec**: `spec.md` revision 1 · **Branch**: `005-spotter-agent` from `main` · **Part A estimate**: 4 to 5 h

## 1. Approach

1. **T501, the tool.** Write `pc/tools/spike_choose.py` on top of `spotter_check.py`'s steps, and run it once on one clip with a local profile.
2. **T502, the measurement.** Run all clips, first on the local profile (free), then on DeepSeek after the owner's yes. The owner marks the outcome sentences. Write the results and the gate's answer.
3. **Stop.** The owner reads the gate and decides go, keep choose, or stop. Nothing in `pc/src/` changes in part A.

## 2. Files (part A)

```
pc/tools/spike_choose.py                       the spike (spec FR-001 to FR-005)
pc/eval/spike/choose_<profile>.md, _runs.json  results
pc/eval/spike/recordings/choose/<profile>/...  the recorded calls (replay for the report)
docs/provider-notes.md                         section "Spike 005: choose" (FR-006)
```

## 3. The tool, step by step

For each clip with a label, and each repeat `k`:

1. **Prepare** as `spotter_check.prepare`: S0 and S1 once per clip in `runs/t012-<clip>/`, reused.
2. **Base:** a fresh run folder `runs/choose-<profile>-r<k>-<clip>/`, a `Ledger` with its own day file, the `VisionAdapter` with a `Recorder` in record mode at `pc/eval/spike/recordings/choose/<profile>/r<k>/<clip>/`. Run `s2_analysis.run` and `s3_key_moment.run`, as `spotter_check.measure` does. Score `play_sheet.json` as `measure` does: strict, any, tolerance, recall.
3. **Choose:** read `play_sheet.json` and `spotter_trace.json`.
   - Candidate frames: `climax.frame`, then each of `climax.candidates[*].frame`, in time order, without duplicates within 0.5 s, at most nine (the order of precedence is in spec section 3).
   - Write the sheet with `contact_sheet.write_sheet(work.mp4, frames, sheets/choose.jpg)`, which returns cells with their frames and times.
   - Ask with `VisionAdapter.look_sheet(img, cells, CHOOSE_Q, schema=CHOOSE_SCHEMA)`. The question gives the surest sheet's `activity` and `outcome`, says the cells are moments in time order, and asks for `climax_cell`, `second_cell` and `sure`. Like the overview question, it says any kind of moment, not necessarily sport (working rule 8), and asks for no description of people.
   - New proposal: the chosen cell's frame, then the sound snap exactly as `build_play_sheet` does it (onsets from `signals.json`, `EPIC_SOUND_SNAP_S` before to 0.1 s after).
   - Score the new proposal the same way. Recall is unchanged by construction (same candidate set), and the tool asserts it.
   - A failed choose call (misfit after the retry, timeout, HTTP error) keeps base's proposal and is counted.
4. **Choose+zoom** (flag `--zoom`): `contact_sheet.refine(frames, chosen_cell, fps, n)`, one look with the overview question, then the surest-cell rule: keep the refined cell if it answers, otherwise keep choose's.
5. **Row:** the `measure` columns plus `variant`, `kept_or_changed`, `moved` (towards, away or none, against the nearest valid moment), `extra_s`, `extra_usd`.

Then the report: one table per variant, totals (within tolerance strict and any, recall, moved away, mean extra seconds and USD), and the gate's four lines filled in from the DeepSeek rows.

## 4. Command line

```bash
cd pc
EPIC_VISION_PROFILE=<local-id> python tools/spike_choose.py --repeats 2              # free
EPIC_VISION_PROFILE=<local-id> python tools/spike_choose.py --clip FlippingPancakes.mp4 --repeats 1   # smoke test
python tools/spike_choose.py --profile deepseek-flash --repeats 2                    # prints the estimate, sends nothing
python tools/spike_choose.py --profile deepseek-flash --repeats 2 --paid --max-usd 0.90   # after the owner's yes
python tools/spike_choose.py --report-only --profile deepseek-flash                  # replays, no calls
```

## 5. Risks

| Risk | Response |
|---|---|
| A local model answers the choose call badly or not at all | Counted as kept; the DeepSeek run decides the gate |
| Whole-second labels blur a gain of a few frames | The gate counts "any" within tolerance; the report also gives the error within 0.75 s, as T003 did |
| Choose always agrees with base (it saw the same frames) | The extra call shows the moments side by side, which the overview never does; if it still agrees, line 1 fails and the gate says stop |
| A paid run goes over the cap | `--max-usd` plus the `Ledger`'s run and day caps; the tool stops at the cap and writes what it has |
