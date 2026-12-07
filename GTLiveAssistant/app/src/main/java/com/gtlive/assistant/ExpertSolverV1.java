package com.gtlive.assistant;
import java.util.*;

/** Standalone qualitative decision core for manually supplied practice states.
 * No OCR, gestures, learned weights, simulated hidden state or server access.
 * GameKnowledge is inherited reference data, not independently calibrated. */
public final class ExpertSolverV1 {
 public enum Status { AWAKE, WAKING, ASLEEP, NEAR_COMA, HEART_STOPPED, UNKNOWN }
 public enum Pulse { STRONG, STEADY, WEAK, CRITICAL, UNKNOWN }
 public enum Bleeding { NONE, SLOW, RAPID, UNKNOWN }
 public enum Sight { CLEAR, REDUCED, BLOCKED, UNKNOWN }
 public enum Objective { NOT_OPEN, READY, DONE, UNKNOWN }
 public enum Temperature { NORMAL, RISING, HIGH, UNKNOWN }
 public record State(GameKnowledge.Case diagnosis,Status status,Pulse pulse,Bleeding bleeding,
   Sight sight,Temperature temperature,int incisions,int broken,int shattered,
   boolean tough,boolean hyper,boolean loveStruck,boolean lab,boolean clean,
   Objective objective,boolean depthReached,int sedationUpperBound,boolean lastWasDose,
   Set<String> offered) {
  public State { offered=Set.copyOf(offered); }
 }
 public record Decision(String tool,String rule,Map<String,String> rejected) {
  public boolean needsReview(){return tool.isEmpty();}
 }
 static boolean sleeping(State x){return x.status()==Status.ASLEEP||x.status()==Status.NEAR_COMA;}
 // The upper bound is caller-supplied, based on confirmed history only.
 // -1 means unverified. No credit for elapsed time or repeated readings.
 static boolean safeDose(State x){
  if(x.lastWasDose()||x.status()==Status.NEAR_COMA||x.status()==Status.HEART_STOPPED||x.status()==Status.UNKNOWN)return false;
  if(x.status()==Status.AWAKE||x.status()==Status.WAKING)return true;
  return !x.hyper()&&x.status()==Status.ASLEEP&&x.sedationUpperBound()>=0&&x.sedationUpperBound()<=5;
 }
 static int gate(State x){return x.tough()?2:1;}
 static int neededDepth(State x){
  if(x.diagnosis()==null)return -1;
  var c=x.diagnosis();
  int target=0;
  if(c.fix()&&x.objective()==Objective.NOT_OPEN||!c.fix()&&!c.flu()&&!x.depthReached())target=c.depth();
  if(x.shattered()>0)target=Math.max(target,1);
  if(x.tough()&&(x.broken()>0||x.shattered()>0||c.fix()&&x.objective()!=Objective.DONE))target=Math.max(target,2);
  return target;
 }
 static String invalid(State x,String a){
  int n=x.incisions(),b=x.broken(),s=x.shattered();
  var c=x.diagnosis();
  if(!x.offered().contains(a))return "Not among offered choices";
  if(x.sight()==Sight.BLOCKED&&!a.equals("Sponge"))return "Panel obstructed";
  if(x.status()==Status.HEART_STOPPED&&!a.equals("Defibrillator"))return "Cardiac emergency";
  return switch(a){
   case "Anesthetic" -> !safeDose(x)?"No verified safe dosing window":"";
   case "Scalpel" -> c==null?"Diagnosis unknown":!sleeping(x)?"Patient not safely asleep":n<0||b<0||s<0||x.objective()==Objective.UNKNOWN?"Unverified repair state":n>=neededDepth(x)?"No remaining incision requirement":"";
   case "Stitches" -> n<0?"Incisions unknown":n==0&&x.bleeding()!=Bleeding.SLOW&&x.bleeding()!=Bleeding.RAPID?"No confirmed wound or bleeding":n>0&&!sleeping(x)?"Open wound with waking patient":n>0&&s<0?"Shattered count unknown":n>0&&s>0&&n<=gate(x)?"Preserve pin access":x.tough()&&n<=2&&n>0&&(b>0||x.objective()==Objective.READY)?"Preserve tough-skin access":"";
   case "Splint" -> b<=0?"No confirmed broken bone":x.tough()&&n<2?"Tough-skin access unconfirmed":"";
   case "Pins" -> s<=0?"No confirmed shattered bone":n<1?"No open incision":!sleeping(x)?"Sedation unverified":"";
   case "Fix it" -> c==null?"Diagnosis unknown":x.objective()!=Objective.READY?"Repair not confirmed ready":x.tough()&&n<2?"Tough-skin access unconfirmed":"";
   case "Defibrillator" -> x.status()!=Status.HEART_STOPPED?"No cardiac arrest":"";
   case "Sponge" -> x.sight()!=Sight.BLOCKED&&x.sight()!=Sight.REDUCED?"No observed visibility problem":"";
   case "Clamp" -> n<gate(x)||x.bleeding()!=Bleeding.RAPID&&x.bleeding()!=Bleeding.SLOW?"No verified bleeding access":"";
   case "Transfusion" -> x.pulse()==Pulse.STRONG||x.pulse()==Pulse.UNKNOWN?"No verified blood deficit":"";
   case "Ultrasound" -> c!=null?"Diagnosis already known":"";
   case "Lab Kit" -> x.lab()?"Laboratory already complete":"";
   case "Antibiotics" -> !x.lab()?"Laboratory not completed":x.temperature()==Temperature.NORMAL&&(c==null||!c.flu())?"No observed infection indication":"";
   case "Antiseptic" -> x.clean()?"Site already clean":"";
   case "Love Mallet" -> !x.loveStruck()?"Modifier not present":"";
   default -> "Unrecognized tool";
  };
 }
 public static Decision choose(State x){
  Map<String,String> rejected=new LinkedHashMap<>();
  Set<String> valid=new LinkedHashSet<>();
  for(var a:GameKnowledge.TOOLS){String why=invalid(x,a.name());if(why.isEmpty())valid.add(a.name());else rejected.put(a.name(),why);}
  String a="",rule="";
  // Ordered rules, not opaque scores. No generic fallback to an available tool.
  if(x.sight()==Sight.BLOCKED){a="Sponge";rule="E01: restore visibility";}
  else if(x.status()==Status.HEART_STOPPED){a="Defibrillator";rule="E02: cardiac emergency";}
  else if(x.pulse()==Pulse.CRITICAL||x.pulse()==Pulse.WEAK&&x.bleeding()==Bleeding.RAPID){a="Transfusion";rule="E03: blood reserve";}
  else if(x.incisions()>0&&(x.status()==Status.AWAKE||x.status()==Status.WAKING)){a="Anesthetic";rule="E04: waking with open wound";}
  else if(x.temperature()==Temperature.HIGH){a=x.lab()?"Antibiotics":"Lab Kit";rule="E05: high temperature";}
  else if(x.loveStruck()&&valid.contains("Love Mallet")){a="Love Mallet";rule="E06: observed modifier";}
  else if(x.sight()==Sight.REDUCED&&valid.contains("Sponge")){a="Sponge";rule="E07: reduced visibility";}
  else if(x.diagnosis()==null){a=x.temperature()==Temperature.RISING&&!x.lab()?"Lab Kit":"Ultrasound";rule="D01: establish diagnosis";}
  else if(x.diagnosis().flu()){a=x.lab()?"Antibiotics":"Lab Kit";rule="D02: infection objective";}
  else if(x.temperature()==Temperature.RISING){a=x.lab()?"Antibiotics":"Lab Kit";rule="E08: rising temperature";}
  else if(x.bleeding()==Bleeding.RAPID&&valid.contains("Clamp")){a="Clamp";rule="E09: preserve access while controlling bleed";}
  else if(x.broken()<0||x.shattered()<0||x.incisions()<0||x.objective()==Objective.UNKNOWN){rule="V01: confirm outstanding objectives";}
  else {
   int needed=neededDepth(x);
   if(x.incisions()<needed){
    if(!sleeping(x)){
     if(x.diagnosis().name().equals("Brain Tumor")&&x.incisions()==0&&!x.lab()&&valid.contains("Lab Kit")){a="Lab Kit";rule="P00: user-described preventive lab preparation";}
     else if(!x.clean()&&valid.contains("Antiseptic")){a="Antiseptic";rule="P01: prepare site";}
     else {a="Anesthetic";rule="P02: establish sedation";}
    }else if(x.incisions()>0&&x.sedationUpperBound()>=0&&x.sedationUpperBound()<=5&&valid.contains("Anesthetic")&&needed-x.incisions()>=1&&x.incisions()>=4){
     a="Anesthetic";rule="P03: verified preventive refresh";
    }else{a="Scalpel";rule="R01: required access";}
   }else if(x.shattered()>0){a="Pins";rule="R02: repair shattered bone";}
   else if(x.tough()&&x.broken()>0){a="Splint";rule="R03: repair before access closes";}
   else if(x.tough()&&x.objective()==Objective.READY){a="Fix it";rule="R04: preserve locked repair access";}
   else if(x.incisions()>0){a="Stitches";rule="R05: close wound";}
   else if(x.broken()>0){a="Splint";rule="R06: repair ordinary bone";}
   else if(x.bleeding()==Bleeding.RAPID||x.bleeding()==Bleeding.SLOW){a="Stitches";rule="R07: remaining surface bleed";}
   else if(x.objective()==Objective.READY){a="Fix it";rule="R08: complete unlocked objective";}
   else if(x.objective()==Objective.NOT_OPEN&&x.diagnosis().fix()){rule="V02: verify repair unlock";}
   else {rule="V03: verify completion";}
  }
  if(!a.isEmpty()&&!valid.contains(a)){rule+="; blocked: "+rejected.getOrDefault(a,"unverified");a="";}
  return new Decision(a,rule,Collections.unmodifiableMap(rejected));
 }
}
