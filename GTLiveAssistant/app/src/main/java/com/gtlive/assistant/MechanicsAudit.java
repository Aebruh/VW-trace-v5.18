package com.gtlive.assistant;
import java.util.*;
/** Rule invariants from community documentation. These verify implementation
 * consistency, not accuracy of unpublished numeric parameters. */
public final class MechanicsAudit {
 static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
 static TrainingSimulator sim(String name,int mods,boolean diagnosed){
  return new TrainingSimulator(new TrainingSimulator.Setup(GameKnowledge.identify(name),100,0,mods,TrainingSimulator.Parameters.standard()),31001,diagnosed);
 }
 static void set(TrainingSimulator s,int n,int b,int sh,int p,int sleep,int heat,int blood,int bleed,int sight,int dirt,boolean lab,int heart,boolean diagnosed){
  s.state=new TrainingSimulator.State(new HybridSolver.Patient(n,b,sh,p,sleep,heat,blood,bleed,sight,dirt,lab,heart,false),diagnosed,0,"fixture");s.lastAction="";
 }
 public static void main(String[] args){
  var brain=sim("brain tumor",0,true);
  set(brain,0,0,0,0,0,986,100,0,0,0,false,0,true);
  check(brain.apply("Anesthetic",true,false).patient().sleep()==9,"normal anesthesia +9");
  for(int i=0;i<4;i++){var x=brain.state().patient();if(x.sight()==2)brain.apply("Sponge",true,false);brain.apply("Scalpel",true,false);}
  check(brain.state().patient().n()==4,"four cuts");
  var x=brain.state().patient();check(x.sleep()<=5,"action countdown");
  set(brain,4,0,0,0,5,986,95,1,0,0,false,0,true);
  check(brain.apply("Anesthetic",true,false).patient().sleep()==14,"refresh to near coma");
  check(!brain.canUseAnesthetic(),"no consecutive refresh");
  set(brain,4,0,0,0,7,986,95,1,0,0,false,0,true);
  check(brain.apply("Anesthetic",true,false).patient().dead(),"overdose");
  set(brain,1,0,0,0,5,986,95,3,0,0,false,0,true);
  check(brain.apply("Stitches",true,false).patient().bleed()==0,"close last incision");
  set(brain,0,0,0,0,0,986,95,3,0,0,false,0,true);
  check(brain.apply("Stitches",true,false).patient().bleed()>0,"surface stitches not equivalent to last incision");
  set(brain,1,0,0,0,5,986,95,3,0,0,false,0,true);
  var clamp=brain.apply("Clamp",true,false).patient();check(clamp.n()==1&&clamp.bleed()<3,"clamp preserves access");
  set(brain,0,0,0,0,5,986,95,0,0,0,false,0,true);
  var scar=brain.apply("Scalpel",false,false).patient();check(scar.n()==1&&scar.bleed()>=2,"failed incision still cuts");
  set(brain,4,0,0,0,5,986,90,1,0,0,false,0,true);
  var fail=brain.apply("Anesthetic",false,false).patient();check(fail.sleep()==4&&fail.sight()>0,"failed anesthesia spends turn and harms vision");
  set(brain,4,0,0,0,8,986,60,0,0,0,false,2,true);
  check(brain.apply("Defibrillator",false,false).patient().heart()==1,"failed shock spends opportunity");
  check(brain.apply("Defibrillator",false,false).patient().dead(),"second failed shock");
  set(brain,0,0,0,0,0,986,40,0,0,0,false,0,true);
  var spill=brain.apply("Transfusion",false,false).patient();check(spill.blood()==40&&spill.dirty()>0&&spill.sight()>0,"failed transfusion");
  var tough=sim("serious trauma",1,true);
  set(tough,1,2,1,0,5,986,100,2,0,0,false,0,true);
  check(!tough.legal().contains("Clamp")&&!tough.legal().contains("Splint")&&!tough.legal().contains("Fix it"),"tough gates");
  check(tough.legal().contains("Pins"),"pin access based on general guide; verify live");
  var pin=tough.apply("Pins",true,false).patient();check(pin.b()==3&&pin.s()==0,"pin conversion");
  set(tough,2,3,0,1,5,986,95,1,0,0,false,0,true);
  check(tough.legal().contains("Fix it"),"tough unlock");
  tough.apply("Stitches",true,false);check(!tough.legal().contains("Fix it"),"tough relock");
  var head=sim("serious head injury",0,false);
  set(head,0,0,0,0,5,986,100,1,0,0,false,0,false);
  head.apply("Scalpel",true,false);check(!head.legal().contains("Fix it"),"diagnosis required");
  head.apply("Ultrasound",true,false);check(head.legal().contains("Fix it"),"diagnosis reveals repair");
  var hyper=sim("brain tumor",2,true);set(hyper,0,0,0,0,0,986,100,0,0,0,false,0,true);
  check(hyper.apply("Anesthetic",true,false).patient().sleep()==4,"hyperactive +4");
  var sed=new TacticalPlanner.Sedation();sed.observe("Pulse: Strong Status: Near coma Temp: 98.6 Incisions: 4 Anesthetic Scalpel");
  check(!sed.canRefresh(),"near coma guard");
  System.out.println("V31 documented rule and replay checks passed (numeric surrogate not calibrated)");
 }
}