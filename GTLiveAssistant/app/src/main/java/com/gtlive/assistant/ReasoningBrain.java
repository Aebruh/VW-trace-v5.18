package com.gtlive.assistant;
import java.util.*;
/** Symbolic interpretation and policy verification for the Growtopia minigame only. */
public final class ReasoningBrain {
 private boolean labDone,scanDone,wasOpening,objectiveFixed,objectiveReady;
 private String previousFeedback="";
 private String known="",why="";
 public void reset(){labDone=false;scanDone=false;wasOpening=false;objectiveFixed=false;objectiveReady=false;previousFeedback="";known="";why="";}
 public String reason(){return why;}
 private String decide(String action,String reason){why=reason;return action;}
 private String pick(Set<String> tools,String action,String reason){return decide(tools.contains(action)?action:"Verify "+action,reason);}
 static final class View {
  final String text,kind,pulse,status;
  final Set<String> tools;
  final int n,broken,shattered;
  final double heat;
  final boolean green,ready,fast,rapid,bleed,dirty,hyper,tough,opening,complete;
  View(String raw,boolean green){
   text=Engine.flat(raw);kind=TrainedPolicy.identify(text);pulse=Engine.pulse(text);status=Engine.status(text);tools=Engine.available(raw);
   String inc=Engine.inc(text),temp=Engine.temp(text);
   n=inc.isEmpty()?-1:Engine.num(inc);heat=temp.isEmpty()?Double.NaN:Double.parseDouble(temp);
   broken=Engine.num(Engine.get(text,"(\\d+)\\s+broken"));shattered=Engine.num(Engine.get(text,"(\\d+)\\s+shattered"));
   this.green=green;ready=tools.contains("Fix it");fast=Engine.fast(text);rapid=Engine.rapid(text);bleed=text.contains("losing blood");
   dirty=text.matches(".*operation site\\s*[:;]?\\s*(unsanitary|unclean|not sanitized).*");
   hyper=text.contains("hyperactive");tough=text.contains("tough skin");
   opening=text.contains("patient is prepped for surgery");
   complete=text.contains("surgery failed")||text.contains("surgery successful")||text.contains("surgery complete");
  }
  boolean valid(){return !pulse.isEmpty()&&!status.isEmpty()&&n>=0&&n<=20&&heat>=90&&heat<=115;}
 }
 /** This is a qualitative belief, not a calibrated probability. */
 static String infer(View v,String known){
  if(!v.kind.isEmpty()&&!v.kind.equals("?"))return v.kind;
  if(!known.isEmpty())return known;
  if(v.fast&&v.n==0&&v.green)return "possible-fever";
  if(v.rapid&&v.n==0)return "possible-trauma";
  if(v.green&&v.n==0)return "possible-zero-depth";
  if(v.shattered>0||v.broken>0)return "possible-bones";
  return "uncertain";
 }
 public String next(String raw,boolean green){
  View v=new View(raw,green);
  if(v.complete){reset();return decide("Case ended","Result detected");}
  if(v.opening&&!wasOpening){reset();wasOpening=true;}
  if(!v.opening)wasOpening=false;
  if(!v.kind.isEmpty()&&!v.kind.equals("?")){
   if(!known.isEmpty()&&!known.equals(v.kind)){reset();}
   known=v.kind;
  }
  if(v.text.contains("now close the patient up")||TrainedPolicy.fixed(v.text)||v.text.contains("you fixed the"))objectiveFixed=true;
  if(v.ready||v.text.contains("you can fix the problem now")||v.text.contains("made enough incisions"))objectiveReady=true;
  if(objectiveFixed)objectiveReady=false;
  if(v.tools.contains("Antibiotics")||v.text.contains("performed lab work")||v.text.contains("already did lab work")||v.text.contains("already performed lab work"))labDone=true;
  if(v.text.contains("you scanned the patient")||v.text.contains("already scanned")||v.text.contains("already did an ultrasound"))scanDone=true;
  // A known label does not establish that a scan was used.
  Set<String> a=new LinkedHashSet<>(v.tools);
  if(labDone)a.remove("Lab Kit");
  if(scanDone)a.remove("Ultrasound");
  String belief=infer(v,known);
  if(v.status.equals("heart stopped"))return pick(a,"Defibrillator","Urgent game condition");
  if(v.pulse.equals("extremely weak"))return pick(a,"Transfusion","Critical game pulse");
  if(Engine.blind(v.text)||a.size()==1&&a.contains("Sponge")&&v.n>=0)return pick(a,"Sponge","Game controls indicate blocked visibility");
  // Re-evaluate interrupt conditions before resuming any remembered game plan.
  if(v.n>0&&(v.status.equals("awake")||v.status.equals("coming to")||v.text.contains("patient is coming to!")))
   return pick(a,"Anesthetic","Interrupt: waking during open objective");
  if(v.pulse.equals("weak")&&v.rapid&&a.contains("Transfusion"))return decide("Transfusion","Interrupt: rapidly falling game pulse");
  if(!Double.isNaN(v.heat)&&(v.heat>=104||(v.fast&&v.heat>=102)))
   return pick(a,labDone?"Antibiotics":"Lab Kit","Interrupt: rising game temperature");
  if(v.fast&&v.n==0&&known.isEmpty()&&!labDone&&a.contains("Lab Kit"))
   return decide("Lab Kit","Rapid fever clue before other diagnostic moves");
  if(TrainedPolicy.FLU.contains(belief)&&labDone&&a.contains("Antibiotics"))
   return decide("Antibiotics","Confirmed flu objective");
  // Outstanding game objectives take precedence over unrelated weighted suggestions.
  if(v.shattered>0&&v.n>=0&&!v.status.isEmpty()){
   if(v.n==0){
    if(v.status.equals("awake")||v.status.equals("coming to"))return pick(a,"Anesthetic","Remaining shattered-bone game objective");
    if(v.status.equals("unconscious")||v.status.equals("unconsious"))return pick(a,"Scalpel","Unlock bone objective in game");
   }
   if(v.n>0&&a.contains("Pins"))return decide("Pins","Advance shattered-bone game objective");
  }
  if(TrainedPolicy.BONE.contains(belief)&&v.shattered==0&&v.n>0&&a.contains("Stitches")&&v.status.equals("unconscious"))
   return decide("Stitches","Bone objective closure");
  // Only resume closure when the relevant changing conditions are actually observed.
  if(objectiveFixed&&v.n>0&&a.contains("Stitches")&&v.status.equals("unconscious")&&!v.pulse.isEmpty()&&!Double.isNaN(v.heat)&&v.shattered==0)return decide("Stitches","Closure phase, interrupt checks passed");
  if(v.broken>0&&v.shattered==0&&v.n==0&&a.contains("Splint")&&!v.rapid)return decide("Splint","Remaining bone objective");
  if(!v.valid()){
   if(v.ready&&v.n>=0&&a.contains("Fix it")&&!objectiveFixed)return decide("Fix it","Explicit visible objective");
   if(!Double.isNaN(v.heat)&&v.heat>=104)return pick(a,labDone?"Antibiotics":"Lab Kit","Urgent game temperature");
   return decide("Reading "+(v.pulse.isEmpty()?"pulse":v.status.isEmpty()?"status":v.n<0?"incisions":"temperature"),"Missing specific game field");
  }
  if(a.isEmpty())return decide("Reading tools","No confirmed tools");
  if(v.heat>=104||(v.fast&&v.heat>=102)){
   String tool=labDone?"Antibiotics":"Lab Kit";
   return pick(a,tool,"Fever risk before optional moves");
  }
  if(v.n>0&&(v.status.equals("awake")||(v.hyper&&v.status.equals("coming to")&&!v.ready)))
   return pick(a,"Anesthetic","Open objective and waking status");
  if(v.rapid&&v.n==0){
   if(v.pulse.equals("weak"))return pick(a,"Transfusion","Low game pulse with rapid loss");
   return pick(a,"Stitches","Rapid loss before diagnosis");
  }
  if(objectiveFixed){
   if(v.shattered>0&&v.n>0&&a.contains("Pins"))return decide("Pins","Remaining bone objective");
   if(v.n>0&&a.contains("Stitches"))return decide("Stitches","Complete closure phase");
   if(v.broken>0&&a.contains("Splint"))return decide("Splint","Remaining bone objective");
   if(v.bleed&&a.contains("Stitches"))return decide("Stitches","Remaining game bleeding");
   if(v.heat>100.4){String tool=labDone?"Antibiotics":"Lab Kit";if(a.contains(tool))return decide(tool,"Completion blocked by game temperature");}
   if(v.heat>98.6&&a.contains("Antibiotics")&&Engine.rising(v.text))return decide("Antibiotics","Remaining infection objective");
   return decide("Check completion","Main objective confirmed complete");
  }
  if(v.ready&&a.contains("Fix it"))return decide("Fix it","Explicit objective available");
  if(v.n==0&&v.green&&v.kind.equals("?")&&!scanDone&&!v.fast&&a.contains("Ultrasound"))
   return decide("Ultrasound","Zero-depth objective; avoid wasted cutting");
  if(v.kind.equals("?")&&v.fast&&!labDone&&a.contains("Lab Kit"))
   return decide("Lab Kit","Fever clue favors information gain");
  if(v.kind.equals("?")&&v.n==0&&!scanDone&&a.contains("Ultrasound"))
   return decide("Ultrasound","Unknown objective; one scan cheaper than blind actions");
  if(TrainedPolicy.BONE.contains(belief)&&v.n==0&&v.shattered==0&&v.broken>0&&!v.rapid)
   return pick(a,"Splint","Known bone objective, no incision needed");
  // Evaluate policy proposal against visible constraints and reject completed objectives.
  String proposal=TrainedPolicy.advise(raw,green);
  if(proposal.equals("Lab Kit")&&labDone){
   if(v.heat>100.4&&a.contains("Antibiotics"))return decide("Antibiotics","Lab already completed");
   if(v.kind.equals("?")&&a.contains("Ultrasound"))return decide("Ultrasound","Lab already completed; scan for remaining objective");
  }
  if(proposal.equals("Ultrasound")&&scanDone){
   if(v.ready&&a.contains("Fix it"))return decide("Fix it","Objective unlocked; scan already completed");
   if(v.n>0&&TrainedPolicy.fixed(v.text)&&a.contains("Stitches"))return decide("Stitches","Objective completed");
  }
  if(a.contains(proposal)){
   if(proposal.equals("Antibiotics")&&!TrainedPolicy.FLU.contains(belief)&&v.heat<=100.4&&!v.fast)return recover(v,a,belief);
   if(proposal.equals("Lab Kit")&&!TrainedPolicy.FLU.contains(belief)&&v.heat<=100.4&&!v.fast&&!Engine.rising(v.text))return recover(v,a,belief);
   if(proposal.equals("Scalpel")&&((v.green&&!v.ready)||TrainedPolicy.FLU.contains(belief)||(belief.equals("arm")&&v.shattered==0)))
    return recover(v,a,belief);
   if(proposal.equals("Stitches")&&v.n>0&&!v.ready&&!TrainedPolicy.BONE.contains(belief)&&!TrainedPolicy.fixed(v.text)&&!belief.equals("nose")&&!v.rapid)
    return recover(v,a,belief);
   return decide(proposal,"Trained score accepted; "+belief);
  }
  if(v.ready&&a.contains("Fix it"))return decide("Fix it","Visible objective");
  if(v.kind.equals("?")&&!scanDone&&a.contains("Ultrasound"))return decide("Ultrasound","Resolve unknown objective");
  return recover(v,a,belief);
 }
 // Recovery planner: score alternate legal moves against observable goals.
 // Scores are heuristic utilities, not calibrated probabilities.
 private String recover(View v,Set<String>a,String belief){
  Map<String,Double> scores=new LinkedHashMap<>();
  if(v.broken>0)score(scores,a,"Splint",18);
  if(v.shattered>0&&v.n>0)score(scores,a,"Pins",20);
  if(v.n>0&&(objectiveFixed||v.ready))score(scores,a,"Stitches",17);
  if(v.ready&&!objectiveFixed)score(scores,a,"Fix it",24);
  if(v.bleed&&v.n==0)score(scores,a,"Stitches",v.rapid?22:10);
  if(v.rapid&&v.n>0)score(scores,a,"Clamp",19);
  if(v.pulse.equals("weak"))score(scores,a,"Transfusion",v.rapid?23:11);
  if(v.heat>100.4||v.fast||TrainedPolicy.FLU.contains(belief))score(scores,a,labDone?"Antibiotics":"Lab Kit",7+Math.max(0,v.heat-98.6)*3);
  if(v.dirty&&v.n==0&&!objectiveFixed&&!v.text.contains("absolutely filthy"))score(scores,a,"Antiseptic",4+(v.fast?4:0));
  if(v.text.contains("hard to see your work"))score(scores,a,"Sponge",5);
  if(!scanDone&&!objectiveFixed&&!v.ready)score(scores,a,"Ultrasound",v.green||belief.equals("uncertain")?14:6);
  if(!objectiveFixed&&!v.green&&!objectiveReady&&TrainedPolicy.depth(belief)<99&&v.n<TrainedPolicy.depth(belief)&&!TrainedPolicy.FLU.contains(belief)&&!belief.equals("arm")){
   if(v.status.equals("awake")||v.status.equals("coming to"))score(scores,a,"Anesthetic",12);
   else if(v.status.equals("unconscious")||v.status.equals("unconsious"))score(scores,a,"Scalpel",12);
  }
  String best="";double max=0;
  for(Map.Entry<String,Double> e:scores.entrySet())if(e.getValue()>max){best=e.getKey();max=e.getValue();}
  if(!best.isEmpty())return decide(best,"Recovery: remaining goal and risk");
  return decide("Check objective","No supported progress; "+belief);
 }
 private static void score(Map<String,Double> s,Set<String>a,String tool,double value){if(a.contains(tool))s.put(tool,value);
 }
 public static void main(String[] args){
  String head="The patient has not been diagnosed.\nPulse: Strong Status: Awake\nTemp: 98.6 Operation site: Clean\nIncisions: 0\n";
  String tools="\nSponge Anesthetic Stitches Scalpel Ultrasound Antiseptic Lab Kit\nTransfusion Antibiotics";
  ReasoningBrain b=new ReasoningBrain();
  check("zero depth",b.next(head+tools,true),"Ultrasound");
  b.reset();
  check("unknown objective",b.next(head+tools,false),"Ultrasound");
  b.reset();
  String repeated="The patient is hyperactive.\nThe patient has not been diagnosed.\nPulse: Weak Status: Coming to\nTemp: 98.84 Operation site: Unsanitary\nIncisions: 1\nPatient is losing blood!\nPatient's fever is slowly rising.\nYou already did lab work."+tools;
  String result=b.next(repeated,true);if(result.equals("Lab Kit"))throw new AssertionError("Repeated lab");
  check("next frame still no lab",b.next(repeated.replace("You already did lab work.","You mopped up the operating site."),true),"Anesthetic");
  b.reset();
  check("fever opening",b.next(head.replace("98.6","104.6")+"\nPatient's fever is climbing rapidly!\nSponge Anesthetic Stitches Scalpel Ultrasound Antiseptic Lab Kit",true),"Lab Kit");
  b.reset();
  check("urgent incomplete frame",b.next("Pulse: Extremely weak\nTransfu...",false),"Transfusion");
  b.reset();
  check("known bone objective",b.next("Patient broke his arm.\nPulse: Strong Status: Awake\nTemp: 98.6 Operation site: Clean\nIncisions: 0 Bones: 1 broken\nSplint Stitches Sponge Anesthetic",true),"Splint");
  b.reset();
  String world="Diagnosis: Swallowed a World Lock\nPulse: Strong Status: Unconscious\nTemp: 99.8 Operation site: Unsanitary\nIncisions: ";
  check("world lock closure",b.next(world+"2\nYou fixed the swallowed a world lock! Now close the patient up.\nStitches Scalpel Sponge",true),"Stitches");
  check("persistent closure",b.next(world+"1\nYou stitched up an incision.\nStitches Scalpel Sponge",true),"Stitches");
  b.reset();
  check("single tool visibility",b.next(world+"2\nYou can't see what you are doing!\nSponge",true),"Sponge");
  b.reset();
  check("remaining trauma bone",b.next("Diagnosis: Serious Trauma\nPulse: Steady Status: Awake\nTemp: 100.34 Operation site: Unsanitary\nIncisions: 0\nBones: 1 broken, 0 shattered\nSplint Stitches Sponge",true),"Splint");
  b.reset();
  String brain="Diagnosis: Brain Tumor\nPulse: Strong Status: ";
  String bt="\nSponge Anesthetic Stitches Scalpel Ultrasound Antiseptic Lab Kit";
  check("brain waking interrupts new closure",b.next(brain+"Coming to\nTemp: 98.68 Operation site: Unsanitary\nIncisions: 5\nYou fixed the brain tumor! Now close the patient up."+bt,true),"Anesthetic");
  check("resume closure",b.next(brain+"Unconscious\nTemp: 98.84 Operation site: Unsanitary\nIncisions: 5\nThe patient falls into a deep sleep."+bt,true),"Stitches");
  check("waking interrupts remembered closure",b.next(brain+"Coming to\nTemp: 99.2 Operation site: Unsanitary\nIncisions: 4\nYou stitched up an incision."+bt,true),"Anesthetic");
  check("urgent fever interrupts closure",b.next(brain+"Unconscious\nTemp: 104.6 Operation site: Unsanitary\nIncisions: 4\nPatient's fever is climbing rapidly!"+bt,true),"Lab Kit");
  b.reset();
  String kidney="Diagnosis: Kidney Failure\nPulse: Strong Status: Unconscious\nTemp: 101.45 Operation site: Unclean\nIncisions: ";
  check("kidney fixed",b.next(kidney+"1\nYou fixed the kidney failure! Now close the patient up."+bt,true),"Stitches");
  check("kidney residual fever",b.next(kidney+"0\nPatient's fever is slowly rising.\nYou stitched up the last incision."+bt,true),"Lab Kit");
  b.reset();
  check("flu with missing temperature",b.next("Diagnosis: Turtle Flu\nPulse: Strong Status: Awake\nIncisions: 0\nLab results: the patient has Turtle Flu.\nYou performed lab work on the patient.\nAntibiotics Sponge",false),"Antibiotics");
  b.reset();
  check("initial fast fever",b.next(head.replace("98.6","100")+"Patient's fever is climbing rapidly!"+bt,false),"Lab Kit");
  b.reset();
  String leg="The patient is absolutely filthy.\nDiagnosis: Broken Leg\nPulse: Strong Status: ";
  String lt="\nSponge Anesthetic Stitches Scalpel Ultrasound Antiseptic Lab Kit\nAntibiotics Transfusion Splint";
  check("leg shattered opening",b.next(leg+"Awake\nTemp: 98.6 Operation site: Unclean\nIncisions: 0\nBones: 0 broken, 1 shattered\nPatient is losing blood slowly.\nYou splinted a broken bone."+lt,false),"Anesthetic");
  check("leg after unnecessary antibiotics",b.next(leg+"Awake\nTemp: 98.6 Operation site: Unsanitary\nIncisions: 0\nBones: 0 broken, 1 shattered\nYou used antibiotics to reduce the patient's infection."+lt,true),"Anesthetic");
  check("leg resume after premature closure",b.next(leg+"Unconscious\nTemp: 98.76 Operation site: Unsanitary\nIncisions: 0\nBones: 0 broken, 1 shattered\nYou stitched up the last incision. The bleeding stopped."+lt,true),"Scalpel");
  check("leg objective available",b.next(leg+"Unconscious\nTemp: 98.8 Operation site: Unsanitary\nIncisions: 1\nBones: 0 broken, 1 shattered"+lt+"\nPins",true),"Pins");
  check("leg close after objective progress",b.next(leg+"Unconscious\nTemp: 98.9 Operation site: Unsanitary\nIncisions: 1\nBones: 1 broken, 0 shattered"+lt,true),"Stitches");
  check("leg remaining broken bone",b.next(leg+"Unconscious\nTemp: 98.9 Operation site: Unsanitary\nIncisions: 0\nBones: 1 broken, 0 shattered"+lt,true),"Splint");
  // Check a state family rather than only the screenshots that exposed the bug.
  int variants=0;
  for(String kind:new String[]{"Broken Arm","Broken Leg","Serious Trauma"})
   for(String modifier:new String[]{"","The patient is absolutely filthy.\n","The patient is hyperactive.\n"})
    for(String site:new String[]{"Clean","Unsanitary"})
     for(String heat:new String[]{"98.6","99.2","100.0"})
      for(boolean g:new boolean[]{false,true})
       for(boolean lab:new boolean[]{false,true}){
        String header=modifier+"Diagnosis: "+kind+"\nPulse: Strong Status: ";
        String common="\nTemp: "+heat+" Operation site: "+site+"\n";
        String stock="\nSponge Anesthetic Stitches Scalpel Ultrasound Antiseptic Lab Kit Transfusion Splint"+(lab?" Antibiotics":"");
        ReasoningBrain test=new ReasoningBrain();
        check("variant awake",test.next(header+"Awake"+common+"Incisions: 0\nBones: 0 broken, 1 shattered"+stock,g),"Anesthetic");
        check("variant open objective",test.next(header+"Unconscious"+common+"Incisions: 0\nBones: 0 broken, 1 shattered"+stock,g),"Scalpel");
        check("variant objective progress",test.next(header+"Unconscious"+common+"Incisions: 1\nBones: 0 broken, 1 shattered"+stock+"\nPins",g),"Pins");
        variants+=3;
       }
  System.out.println("25 reasoning regressions plus "+variants+" state-family assertions passed");
 }
 static void check(String name,String got,String want){if(!want.equals(got))throw new AssertionError(name+": expected "+want+" got "+got);}
}