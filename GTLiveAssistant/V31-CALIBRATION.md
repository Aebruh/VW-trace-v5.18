# V31: mechanics calibration, not strategy imitation

References: https://growtopiawiki.com/w/Surgery_Guide (tool effects, patient alerts, usage limits, diagnoses, modifiers); https://miwamiwa.cc/en/surgery/ (explicitly estimated hidden values).
User observation: normal Brain Tumor anesthesia refreshed after four cuts often avoids waking; this is a timing observation, not a fixed diagnosis route. Head injury shortcut is not a policy.

## Documented / tested constraints
Sedation +9 or +4 for hyperactive, cap 15 or approximately 8 for hyperactive (guide is internally uncertain on hyperactive cap), awake incision fatal, 2-turn cardiac arrest deadline, last incision closure clears bleeding, clamp preserves incision, pin converts shattered to broken, tough-skin Fix it/Splint/Clamp gate two. General pin gate one; tough-skin pin exception has not been confirmed in-game. Skill-failure effects distinguished by tool. Temperature goal <=100.4, infection death above 110. Partial closure/reopening included in structural graph. No route selector tied to a particular user's strategy.

## Unknown and not calibrated
Blood reserve thresholds and decay, transfusion amount, fever growth, antibiotic amount, bleeding increments, visibility/cleanliness thresholds and evolution, ordinary cardiac arrest frequency, specific malady event rates, exact action ordering, initial latent state distributions, skill formula and equipment stacking. Numerical parameters in TrainingSimulator remain hypotheses. Skill-failure rates from the guide are approximate, not fitted. The simulator's turn cap, structural state bounds, and availability pruning are computational choices, not actual server rules. Love Struck and some rare events remain incomplete. The simulator still has useful-action pruning, so is not yet an exhaustive legal-action enumerator.

## Collect actual data
1. Enable Record native surgery observations locally and start recognition. Play manually in permitted practice/game mode. Optionally record the screen separately for auditing. Stop capture then share the observation CSV from the app. Do not send account credentials or unrelated personal data.
2. The journal saves two-frame corroborated, changed observations. It is not a guaranteed turn-by-turn log and does not capture screenshots. Missing fields are blank; "not reported" is not a verified zero. Verify single-action transitions and feedback with the recording before entering them into audited_transitions.csv. Include successful as well as failed actions, and the equipment/skill profile. Do not deliberately harm patients to collect failure data.
3. Run python3 calibration/summarize_transitions.py calibration/audited_transitions.csv. Groups of fewer than 30 independent observations are exploratory, not calibrated. Cases are split by case identifier; no fitting on the holdout. The report estimates net temperature response, visible pulse transitions and observed failure rates with intervals, not hidden server parameters.
4. Use repeated real transitions to revise the simulator and compare on held-out real cases. Train-E is useful for failure-free ordinary transitions but covers limited cases. Real Surg-E traces are needed for random failures/maladies.
5. Rebuild the structural book on rule corrections. Do not ship a learned stochastic policy until the game model is validated against observations and a separate policy benchmark shows improvement.

No real-game transition dataset has been supplied yet. No claim that the simulator matches the server or that the stochastic tablebase is complete.
