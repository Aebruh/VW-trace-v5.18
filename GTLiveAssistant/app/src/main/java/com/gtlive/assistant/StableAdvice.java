package com.gtlive.assistant;
import java.util.Set;
/** Stabilizes game-only recommendations across noisy OCR frames. */
public final class StableAdvice {
 private String shown="",pending="",state="";
 private final KnowledgePlanner brain=new KnowledgePlanner();
 private final LiveStateGuard liveGuard=new LiveStateGuard();
 private final TacticalPlanner.Sedation sedation=new TacticalPlanner.Sedation();
 private String autoReason="";
 private String memoRaw="",memoAction="",memoReason="";private boolean memoGreen;
 private long memoAt;
 long memoHits=0,computed=0;
 private MoveEvaluator.Result lastEvaluation;
 public MoveEvaluator.Result lastEvaluation(){return lastEvaluation;}
 public String reason(){return autoReason.isEmpty()?brain.reason():autoReason;}
 private int votes=0;
 private long pendingSince=0;
 // Consume dose authorization as soon as the gesture is accepted, not on a later OCR guess.
 public synchronized void doseDispatched(){sedation.doseDispatched();memoAction=memoRaw=memoReason="";memoAt=0;}
 public boolean needsConfirmation(){return votes>0;}
 public synchronized void resetDisplay(){shown="";pending="";state="";votes=0;pendingSince=0;memoRaw=memoAction=memoReason="";memoAt=0;}
 public synchronized void reset(){resetDisplay();brain.reset();sedation.reset();liveGuard.reset();autoReason="";lastEvaluation=null;}
 static String signature(String raw,boolean green){
  String t=Engine.norm(raw).replaceAll("\\s+"," ");
  String pulse=Engine.pulse(t);
  String status=Engine.status(t);
  String inc=Engine.inc(t);
  String site=Engine.get(t,"operation site\\s*:\\s*(not sanitized|unsanitary|unclean|clean)");
  String temp=Engine.temp(t);
  if(pulse.isEmpty()||status.isEmpty()||inc.isEmpty()||temp.isEmpty())return "";
  String bones=Engine.get(t,"bones\\s*:\\s*(\\d+\\s+broken(?:\\s*,\\s*\\d+\\s+shattered)?)");
  String last=Engine.get(t,"((?:you(?:'ve| have)?\\s+(?:made|mopped|stitched|splinted|scanned|sanitized|cleaned|used|fixed|pinned|gave|applied|failed)|the patient falls into))");
  boolean ready=Engine.available(raw).contains("Fix it");
  int heat=(int)Math.floor(Double.parseDouble(temp)/2);
  return pulse+"|"+status+"|"+inc+"|"+site+"|"+bones+"|"+green+"|"+ready+"|"+heat+"|"+last+"|"+Engine.rapid(t)+"|"+Engine.fast(t)+"|"+Engine.blind(t)+"|"+String.valueOf(GameKnowledge.identify(t)==null?"unknown":GameKnowledge.identify(t).name());
 }
 public synchronized String nextAuto(String raw,boolean green){
  long now=System.nanoTime();
  // Identical current-frame evidence can reuse a recent recommendation.
  // It never reuses a decision across different recognized observations.
  if(!memoAction.isEmpty()&&memoGreen==green&&raw.equals(memoRaw)&&now-memoAt<750_000_000L){memoHits++;autoReason=memoReason;return memoAction;}
  computed++;
  String action=computeAuto(raw,green);
  if(java.util.Arrays.asList(Engine.TOOLS).contains(action)&&!LiveStateGuard.terminal(Engine.flat(raw))){memoRaw=raw;memoGreen=green;memoAction=action;memoReason=reason();memoAt=now;}
  else{memoRaw=memoAction=memoReason="";memoAt=0;}
  return action;
 }
 private String computeAuto(String raw,boolean green){
  String t=Engine.flat(FieldRepair.normalize(raw));
  String conflict=PatientFields.conflict(raw);
  if(conflict.isEmpty()&&Engine.nativeTitle(t))conflict=PatientFields.issue(raw);
  if(!conflict.isEmpty()&&!LiveStateGuard.terminal(t)){
   autoReason="Independent patient fields disagree or are invalid; state memory not updated";
   return "Reading "+conflict;
  }
  if(Engine.nativeTitle(t)&&!LiveStateGuard.terminal(t)){
   int n=LiveStateGuard.incision(t);
   if(n>12){
    autoReason="Implausible incision reading; independent observation required";
    return "Reading incisions";
   }
  }
  if(Engine.nativeTitle(t)&&!LiveStateGuard.terminal(t)){
   var diagnosis=GameKnowledge.identify(t);
   if(LiveStateGuard.fresh(t,Engine.available(raw))||diagnosis!=null&&liveGuard.known!=null&&diagnosis!=liveGuard.known){
    brain.reset();sedation.reset();liveGuard.reset();
   }
  }
  if(Engine.nativeTitle(t))sedation.observe(raw);
  String prepared=liveGuard.prepare(raw,green);
  String proposed=nextAutoCore(prepared,green);
  String recovery=FailureRecovery.recommend(prepared,proposed);
  if(!recovery.equals(proposed))autoReason="Observed skill failure: stabilize complication before repair";
  // Apply the same restrictions to actual tools and requests to locate
  // missing tools. Recovery must not bypass the safety layer.
  String requested=recovery.startsWith("Find ")&&java.util.Arrays.asList(Engine.TOOLS).contains(recovery.substring(5))?recovery.substring(5):recovery;
  String guarded=liveGuard.guard(prepared,requested,green);
  if(!guarded.equals(requested))autoReason="Live state guard: "+liveGuard.why;
  if(Engine.nativeTitle(t)&&!LiveStateGuard.terminal(t)){
   String tool=guarded.startsWith("Find ")?guarded.substring(5):guarded;
   String observedStatus=Engine.status(t);
   if(tool.equals("Anesthetic")&&(!observedStatus.equals(sedation.status)||!sedation.canRefresh())){
    autoReason="Anesthesia blocked: no verified safe sedation window";
    return "Check sedation";
   }
   if(tool.equals("Scalpel")&&(!java.util.Set.of("unconscious","unconsious","near coma").contains(observedStatus)||Engine.inc(t).isEmpty())){
    autoReason="Cut blocked: verified sedation and incision count required";
    return "Reading status";
   }
   int n=LiveStateGuard.incision(t);
   var known=liveGuard.known;
   var context=brain.context();
   if(tool.equals("Scalpel")&&known!=null){
    int gate=liveGuard.tough?2:1;
    boolean depthNeeded=!context.fixed()&&!context.unlocked()&&known.fix()||
      (known.name().equals("Nose Job")||known.name().equals("Broken Everything"))&&!context.opened();
    int required=depthNeeded?Math.max(known.depth(),liveGuard.tough?2:0):0;
    if(liveGuard.shattered>0)required=Math.max(required,gate);
    if(liveGuard.tough&&(liveGuard.broken>0||known.fix()&&!context.fixed()))required=Math.max(required,gate);
    if(n>=required){
     autoReason="Cut blocked: no verified outstanding incision requirement";
     return "Check repair access";
    }
   }
   if(tool.equals("Pins")&&(n<1||liveGuard.shattered<=0)){
    autoReason="Pin blocked: open incision and positive shattered-bone objective required";
    return "Reading bones";
   }
   if(tool.equals("Splint")&&liveGuard.broken<=0){
    autoReason="Splint blocked: positive broken-bone objective required";
    return "Reading bones";
   }
   if(tool.equals("Defibrillator")&&!observedStatus.equals("heart stopped")){
    autoReason="Shock blocked: no observed cardiac arrest";
    return "Reading status";
   }
   if(tool.equals("Fix it")&&brain.context().fixed()){
    autoReason="Repair already reported complete";
    return "Check completion";
   }
  }
  return java.util.Arrays.asList(Engine.TOOLS).contains(guarded)&&!Engine.available(prepared).contains(guarded)?"Find "+guarded:guarded;
 }
 private String nextAutoCore(String raw,boolean green){
  raw=ReasoningSupervisor.recoverStatus(raw,"");
  KnowledgePlanner.Context prior=brain.context();
  String observed=brain.next(raw,green,true);
  if(observed.equals("Case ended")){reset();return observed;}
  boolean tracked=Engine.nativeTitle(Engine.flat(raw));
  HybridSolver.Choice choice=HybridSolver.recommend(raw,prior,brain.context(),green,tracked?sedation:null);
  if(choice!=null){lastEvaluation=null;autoReason=choice.explanation();return choice.action();}
  String candidate=brain.next(raw,green);
  ReasoningSupervisor.Decision d=ReasoningSupervisor.review(raw,candidate,brain.reason());
  lastEvaluation=MoveEvaluator.evaluate(raw,d.action(),d.reason(),brain.context());
  autoReason="Legacy fallback: "+lastEvaluation.explanation();
  String action=lastEvaluation.action(),t=Engine.flat(raw);
  if(action.equals("Stitches")&&Engine.num(Engine.inc(t))>0){
   String sh=Engine.get(t,"(\\d+)\\s+shattered");
   int remaining=sh.isEmpty()?Math.max(prior.shattered(),brain.context().shattered()):Engine.num(sh);
   if(remaining>0&&Engine.num(Engine.inc(t))<=(t.contains("tough skin")?2:1)){
    autoReason="Missing verified state; preserve required bone access";
    return "Reading bones";
   }
  }
  if(tracked&&action.equals("Anesthetic")&&!sedation.canRefresh()){
   autoReason="Sedation window uncertain or previous action was anesthesia; verify before refreshing";
   return "Check sedation";
  }
  return action;
 }
 public String next(String raw,boolean green,long now){
  if(Engine.nativeTitle(Engine.flat(raw)))return nextAuto(raw,green);
  autoReason="";raw=ReasoningSupervisor.recoverStatus(raw,"");
  String sig=signature(raw,green);
  Set<String>a=Engine.available(raw);
  String candidate=brain.next(raw,green);
  if(a.contains(candidate)&&(Engine.urgent(raw,candidate)||brain.reason().startsWith("Interrupt:")||brain.reason().equals("Confirmed flu objective")||brain.reason().equals("Rapid fever clue before other diagnostic moves")||brain.reason().startsWith("Partial observation:")||candidate.equals("Ultrasound")&&brain.reason().startsWith("Ambiguous diagnosis")||candidate.equals("Ultrasound")&&brain.reason().startsWith("Confirm zero-depth"))){shown=candidate;pending="";votes=0;state=sig;return shown;}
  if(candidate.equals("Case ended")){reset();return candidate;}
  if(sig.isEmpty()){shown="";state="";pending="";votes=0;return a.contains(candidate)?"Reading stats":candidate;}
  if(!a.contains(candidate)){shown="";pending="";votes=0;state=sig;return candidate;}
  boolean changed=!sig.equals(state);
  if(changed){shown="";state=sig;if(!candidate.equals(pending)){pending="";votes=0;}}
  if(candidate.equals(shown)){pending="";votes=0;return shown;}
  if(!candidate.equals(pending)){pending=candidate;votes=1;pendingSince=now;}else votes++;
  if(votes>=2&&now-pendingSince>=35){shown=candidate;pending="";votes=0;return shown;}
  // Do not leave a stale recommendation on screen after a changed state.
  // Never retain a conflicting action when the reasoner changes its decision.
  return "Confirming";
 }

 public static void main(String[]args){
  StableAdvice a=new StableAdvice();
  String prefix="Diagnosis: Brain Tumor\nPulse: Strong Status: ";
  String suffix="\nTemp: 98.84 Operation site: Unsanitary\nIncisions: 4\nStitches Anesthetic Sponge Scalpel Lab Kit";
  String close=prefix+"Unconscious"+suffix+"\nYou fixed the brain tumor! Now close the patient up.";
  check(a.next(close,true,1000),"Confirming");
  check(a.next(close,true,1100),"Stitches");
  String wake=prefix+"Coming to"+suffix+"\nYou stitched up an incision.";
  check(a.next(wake,true,1150),"Anesthetic");
  check(a.next(prefix+"Unconscious"+suffix+"\nThe patient falls into a deep sleep.",true,1250),"Confirming");
  check(a.next(prefix+"Unconscious"+suffix+"\nThe patient falls into a deep sleep.",true,1350),"Stitches");
  a.reset();
  check(a.next("Diagnosis: Turtle Flu\nPulse: Strong Status: Awake\nIncisions: 0\nYou performed lab work on the patient.\nAntibio...\nSponge",false,2000),"Antibiotics");
  a.reset();
  check(a.next("The patient has not been diagnosed.\nPulse: Strong Status: Awake\nTemp: 100 Operation site: Unclean\nIncisions: 0\nPatient's fever is climbing rapidly!\nLab Kit Ultrasound Sponge",false,3000),"Lab Kit");
  a.reset();
  check(a.next("The patient has not been diagnosed.\nPulse: Strong Status: Awake\nIncisions: 0\nUltrasound Sponge Lab Kit",false,4000),"Ultrasound");
  a.reset();
  check(a.next("Diagnosis: Massive Trauma\nPulse: Strong\nTemp: 101\nIncisions: 0\nBones: 3 broken, 2 shattered\nPatient's fever is climbing.\nLab Kit Sponge Anesthetic",false,5000),"Lab Kit");
  a.reset();
  String truck="Diagnosis: Broken Everything\nPulse: Strong Status: Awake\nTemp: 99 Operation site: Unsanitary\nIncisions: 0\nBones: 0 broken, 4 shattered\nSponge Anesth... Stitches Scalpel Ultraso... Antisep...\nLab Kit Transfu... Splint";
  check(a.next(truck,false,6000),"Confirming");
  check(a.next(truck.replace("Temp: 99","Temp: 99.2").replace("Pulse: Strong","Pulse: Steady"),false,6100),"Antiseptic");
  System.out.println("11 text-to-overlay sequence assertions passed");
 }
 private static void check(String got,String want){if(!got.equals(want))throw new AssertionError("Expected "+want+" got "+got);}
}
