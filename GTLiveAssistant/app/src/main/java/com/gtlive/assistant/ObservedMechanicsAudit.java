package com.gtlive.assistant;
/** Reconstructed diagnostic observations, not raw OCR or real server replay.
 * Conservative recommendation invariants. No simulated win-rate claim. */
final class ObservedMechanicsAudit {
 static String frame(String diagnosis,String status,int n,String extra,String tools){
  return "Surg-E\nDiagnosis: "+diagnosis+"\nPulse: Strong Status: "+status+"\nTemp: 98.6 Operation site: Not sanitized\nIncisions: "+n+"\n"+extra+"\n"+tools+"\nGive up!";
 }
 static void require(boolean b,String s){if(!b)throw new AssertionError(s);}
 public static void main(String[] args){
  String tools="Anesthetic Antiseptic Lab Kit Scalpel Sponge Stitches Ultrasound";
  // 89.086s to 95.594s from the latest diagnostic, preserving observed status
  // and incision counts. The second anesthesia outcome was not observed.
  var advice=new StableAdvice();
  advice.nextAuto(frame("Brain Tumor","Awake",0,"",tools),false);
  advice.nextAuto(frame("Brain Tumor","Unconscious",0,"The patient falls into a deep sleep.",tools),false);
  for(int n=1;n<=2;n++){
   String obs=frame("Brain Tumor","Unconscious",n,"",tools+" Clamp Pins Splint Transfusion");
   String action=advice.nextAuto(obs,false);
   require(!action.equals("Anesthetic")&&!action.equals("Find Anesthetic"),"premature anesthesia at "+n+" incisions: "+action);
  }
  // Even a deliberately underestimated counter cannot authorize a dose
  // if the displayed status is still unconscious.
  var sedation=new TacticalPlanner.Sedation();
  sedation.status="unconscious";sedation.low=3;sedation.high=3;sedation.last="Other";
  require(!sedation.canRefresh(),"underestimated sedation");
  sedation.status="near coma";require(!sedation.canRefresh(),"near coma");
  sedation.status="coming to";sedation.low=1;sedation.high=2;require(sedation.canRefresh(),"legitimate waking refresh");
  sedation.last="Anesthetic";require(!sedation.canRefresh(),"immediately repeated dose");
  // Ordinary Broken Arm should not create an incision for an ordinary bone.
  var guard=new LiveStateGuard();
  String arm=frame("Broken Arm","Awake",0,"Bones: 1 broken",tools+" Splint");
  String prepared=guard.prepare(arm,false);
  require(guard.guard(prepared,"Scalpel",false).equals("Splint"),"ordinary arm cut");
  require(guard.guard(prepared,"Anesthetic",false).equals("Splint"),"ordinary arm sedation");
  // Published Tough Skin prerequisite conflicts with this recorded OCR
  // sequence. A label alone does not prove that the button is active.
  guard.reset();
  String tough=arm+"\nThe patient exhibits very tough skin.";
  String uncertain=guard.prepare(tough,true);
  require(guard.guard(uncertain,"Scalpel",true).equals("Check splint availability"),"contradictory arm access");
  require(guard.guard(uncertain,"Anesthetic",true).equals("Check splint availability"),"contradictory arm sedation");
  String response=frame("Broken Arm","Unconscious",0,"The patient exhibits very tough skin.\nYou splinted a broken bone.\nPatient is losing blood slowly.",tools+" Splint");
  String after=guard.prepare(response,true);
  require(!guard.guard(after,"Splint",true).equals("Splint"),"reported last splint repeated");
  String dropout=frame("Broken Arm","Unconscious",0,"The patient exhibits very tough skin.\nPatient is losing blood slowly.",tools+" Splint");
  after=guard.prepare(dropout,true);
  require(!guard.guard(after,"Splint",true).equals("Splint"),"last splint receipt dropout");
  // User's preventive Brain Tumor route: one witnessed initial dose,
  // four actual successful incision advances, then a safe refresh window.
  var history=new TacticalPlanner.Sedation();
  String awake=frame("Brain Tumor","Awake",0,"",tools);
  String dose=frame("Brain Tumor","Unconscious",0,"The patient falls into a deep sleep.",tools);
  history.observe(awake);history.observe(dose);
  require(!history.canRefresh(),"immediate duplicate dose");
  for(int n=1;n<=4;n++){
   String cut=frame("Brain Tumor","Unconscious",n,"You made an incision.",tools);
   for(int repeat=0;repeat<10;repeat++)history.observe(cut);
   require(history.canRefresh()==(n==4),"verified cut "+n+" safe refresh");
  }
  require(history.confirmedCuts==4,"duplicate frames did not count as additional turns");
  history.doseDispatched();
  history.observe(frame("Brain Tumor","Unconscious",4,"You made an incision.",tools));
  require(!history.canRefresh(),"unreadable dose result must not restore permission");
  history.reset();history.observe(awake);history.observe(dose);
  history.observe(frame("Brain Tumor","Unconscious",4,"You made an incision.",tools));
  require(!history.canRefresh(),"skipped incision observations");
  history.reset();history.observe(awake+"\\nThe patient is hyperactive.");history.observe(dose);
  for(int n=1;n<=4;n++)history.observe(frame("Brain Tumor","Unconscious",n,"You made an incision.",tools));
  require(!history.canRefresh(),"hyperactive modifier dropout must not authorize normal redose");
  history.reset();
  for(int n=0;n<=4;n++)history.observe(frame("Brain Tumor","Unconscious",n,"You made an incision.",tools));
  require(!history.canRefresh(),"no witnessed initial dose");
  System.out.println("22 observed-mechanics assertions passed: premature redose, safe four-cut window, duplicate frames, lost dose receipt, unknown history, hyperactive dropout, ordinary bone repair and last-splint receipt.");
 }
}
