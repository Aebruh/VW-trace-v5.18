package com.gtlive.assistant;
import java.util.*;
/** Symbolic interpretation and policy verification for the Growtopia minigame only. */
public final class ReasoningBrain {
 private boolean labDone,scanDone,wasOpening;
 private String known="",why="";
 public void reset(){labDone=false;scanDone=false;wasOpening=false;known="";why="";}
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
  if(!v.kind.isEmpty()&&!v.kind.equals("?"))known=v.kind;
  if(v.tools.contains("Antibiotics")||v.text.contains("performed lab work")||v.text.contains("already did lab work")||v.text.contains("already performed lab work"))labDone=true;
  if(v.text.contains("you scanned the patient")||v.text.contains("already scanned")||v.text.contains("already did an ultrasound"))scanDone=true;
  if(!known.isEmpty()&&!TrainedPolicy.FLU.contains(known))scanDone=true;
  Set<String> a=new LinkedHashSet<>(v.tools);
  if(labDone)a.remove("Lab Kit");
  if(scanDone)a.remove("Ultrasound");
  String belief=infer(v,known);
  if(v.status.equals("heart stopped"))return pick(a,"Defibrillator","Urgent game condition");
  if(v.pulse.equals("extremely weak"))return pick(a,"Transfusion","Critical game pulse");
  if(Engine.blind(v.text))return pick(a,"Sponge","Visibility blocked");
  if(!v.valid())return decide("Reading stats","Incomplete observation; no guess");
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
   if(proposal.equals("Scalpel")&&((v.green&&!v.ready)||TrainedPolicy.FLU.contains(belief)||(belief.equals("arm")&&v.shattered==0)))
    return decide("Verify objective","Policy veto: no evidence for another incision");
   if(proposal.equals("Stitches")&&v.n>0&&!v.ready&&!TrainedPolicy.BONE.contains(belief)&&!TrainedPolicy.fixed(v.text)&&!belief.equals("nose")&&!v.rapid)
    return decide("Verify objective","Policy veto: objective not confirmed");
   return decide(proposal,"Trained score accepted; "+belief);
  }
  if(v.ready&&a.contains("Fix it"))return decide("Fix it","Visible objective");
  if(v.kind.equals("?")&&!scanDone&&a.contains("Ultrasound"))return decide("Ultrasound","Resolve unknown objective");
  return decide("Verify objective","No supported policy action; "+belief);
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
  System.out.println("7 reasoning regression cases passed");
 }
 static void check(String name,String got,String want){if(!want.equals(got))throw new AssertionError(name+": expected "+want+" got "+got);}
}