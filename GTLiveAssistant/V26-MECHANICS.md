# V26 mechanics provenance and limits

## Sources (consulted 2026-12-06)
- https://growtopiawiki.com/w/Surgery_Guide — community documentation: opening bone counts and diagnosis depths, tool prerequisites, skill-fail feedback, success conditions, extra conditions and malady events.
- https://growtopia.fandom.com/wiki/Guide:Surgery — independent copy of community guide; not independent server validation.
- https://miwamiwa.cc/en/surgery/ — explicitly states numerical server transitions are estimates.
- https://growpedia.cc/simulator/surgery — independent practice implementation, not verified against server.
- https://github.com/CantFindDev/SurgE — public alternative simulator; not assumed to be server source.

## Direct observations supplied by user
- Native Surg-E truck injury: 0 incisions, 4 shattered, unconscious, steady; Pins absent. At 1 incision, 4 shattered, Pins and Clamp visible. A failed Stitches attempt consumes stock without reducing incisions.
- Native Surg-E serious trauma with tough skin: 2 incisions, 3 broken, unconscious, steady, 102.56, fever climbing, Lab Kit/Scalpel/Splint/Clamp/Pins visible; Fix it not visible. No evidence here that a third incision necessarily unlocks Fix it.
- Brain tumor log: tumor found; heart stopped; failed defibrillator; sponge; death from missed resuscitation deadline. A failed defibrillator must not reset the deadline.

## Structural table
Reachability is computed from guide starting bone counts and useful modeled actions, including natural loss of sleep, then shortest remaining cost is calculated backwards. Variable-bone diagnoses without a confirmed initial count do not get speculative precomputed roots. A real observed state missing from the book is solved from that state. This is a structural graph, not a full stochastic solution or proof of real server reachability. The table does not contain arbitrary Cartesian products of counts. Actual availability of tools is checked at the root.

## Quantitative limits
The game guide reports approximately 20% base skill failure at skill 0, 5% at skill 100, visibility can multiply it up to 5x, and no failures on Train-E. It reports a two-move cardiac arrest deadline, anesthesia increments of 9/4 turns, maximum normal sleep around 15 turns, and temperature success threshold 100.4. Exact decay, failure subtype distribution, random malady event rates, effect sizes and hidden timers are unavailable. The stress simulator uses explicitly assumed numerical magnitudes and should not be advertised as actual success probability. Vicious malady state changes require observed feedback; they are not exhaustively precomputed.
