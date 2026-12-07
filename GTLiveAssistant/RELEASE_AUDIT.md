# GT Live Assistant — release audit
Status: internal candidate, not validated for unattended live play.

## Reviewed risk surface
| Area | Failure mode | Mitigation / remaining evidence |
|---|---|---|
| Screen capture | Wrong crop, orientation change, stale capture, asynchronous callback from prior Auto session | Generation/token checks, pre-dispatch timestamp rejection, bounds checks; verify on physical Android devices |
| OCR | Corrupted numbers, inventory contamination, missing rows, contradictory reads | Field-local range checks, positioned secondary OCR, conflict quarantine; real screenshot corpus not available |
| Visual tool recognition | Clipped text, visually similar icons, false location | Isolated label normalization, image identity margin, geometry tests; 13 icon templates do not cover every tool |
| Patient state | Missing bone counts treated as zero, prior diagnosis leaking into new case | No unconditional zero inference for bone cases, positive objective requirement, coordinated reset; same-diagnosis transitions and final omitted counters require more evidence |
| Progress confirmation | OCR jitter/stock changes treated as action outcome | Meaningful evidence checks; actual action-effect confirmation remains imperfect, stock consumption is not success |
| Anesthesia | Stale state, uncertain turn budget, excess anesthesia | Status guard, near-coma restriction, observed-change tracking; exact server duration still uncalibrated |
| Decision engine | Surrogate transitions diverge from server, legacy fallback, contradictory emergency objectives | Current bounded policy, structural lookup, guards; no validated stochastic tablebase, no proven live survival probability |
| Structural table | Missing/corrupt file, invalid profile, unexpected runtime generation | Generated assets and exhaustive checks, bounds/value validation, Auto disabled if dense table absent |
| Execution | Old frame, moved target, changed window, overlay covering target, canceled gesture | Session and coordinate checks, gate, timestamp guard, bounded retry; Android gesture completion is not confirmed tool effect |
| Recovery | Missing observations, stalled repair, repeated skill failure | Bounded watchdog and safe pause; manual intervention may still be needed; zero stalls not established |
| Diagnostics | Stale snapshot, old version label, truncated or absent logs | Dispatch snapshot, audited candidate label, local opt-in; no raw screenshot corpus; log caps and asynchronous export remain limitations |
| Build | Unit-test-only confidence, missing assets | Regression gate, verified APK asset inclusion; no physical device or calibrated game outcome benchmark |

## Release criteria (not achieved merely by a green build)
- Validated >=95% surgery success, with denominator and confidence interval.
- Report median and tail latency from image capture through observed action response; target under one second.
- Measure perception accuracy and coverage separately on labeled, held-out screenshots; target >=99.5% critical fields and tool identity. Include altered layouts, partial visibility, all 15 tools, and ambiguous cases.
- Record resource use relative to feasible reference routes; report failures, stalls, rejected observations, manual interventions and unconfirmed outcomes.
- Do not claim a complete stochastic solver or exact server mechanics. No live surgery spending for development without user's agreement. Follow applicable game rules.
- Do not publish candidate as production-ready until these requirements are met.

## Current known evidence
Prior run 47770110715 passed exhaustive structural table audit (795600 entries, 661700 finite), 48 idealized routes, 36 label checks, 16 patient-field checks, 12 progress-evidence checks, 39 synthetic icon identity samples and 468 wrong-class comparisons, and APK compilation. These are modeled or synthetic checks, not real-game metrics. The additional audit changes require their own combined build.
