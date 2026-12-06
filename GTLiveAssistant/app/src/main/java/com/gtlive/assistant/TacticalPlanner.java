package com.gtlive.assistant;
import java.util.*;
/** Game-only tactical comparison. Compare conventional hemostasis with the
 * single-incision closure shortcut using paired randomized simulator trials.
 * Does not treat a symptom hypothesis or simulated probability as certainty. */
public final class TacticalPlanner {
 static final int SAMPLES=32;
 static final double MAX_EXPERT_FAIL=.025;
 static boolean head(GameKnowledge.Case c){return c!=null&&c.name().equals("Serious Head Injury");}
 static boolean headClues(String t){
  return Engine.pulse(t).equals("weak")&&Engine.rapid(t)&&t.contains("unsanitary")
   &&(t.contains("hard to see")||t.contains("harder to see"))
   &&Engine.inc(t).equals("0")&&!t.contains("bones")&&!t.contains("tough skin")
   &&!t.contains("hemophiliac")&&!t.contains("hyperactive")&&!t.contains("vicious");
 }
 static String route(TrainingSimulator sim,boolean shortcut){
  var x=sim.state().patient();Set<String> a=sim.policyLegal();
  if(a.isEmpty())return "";
  if(x.heart()>0&&a.contains("Defibrillator"))return "Defibrillator";
  if(x.sight()==2&&a.contains("Sponge"))return "Sponge";
  if(x.blood()<=18&&a.contains("Transfusion"))return "Transfusion";
  if(x.n()>0&&x.sleep()<=2&&a.contains("Anesthetic"))return "Anesthetic";
  if(!head(sim.setup.diagnosis())||sim.setup.tough()||sim.setup.hyper()||sim.setup.hemophilia())return sim.baseline();
  if(!shortcut){
   if(x.n()==0&&x.bleed()>0&&a.contains("Stitches"))return "Stitches";
   return sim.baseline();
  }
  if(x.sight()>0&&a.contains("Sponge")&&x.blood()>40)return "Sponge";
  if(x.heat()>=1040)return sim.baseline();
  if(x.blood()<75&&x.bleed()>0&&a.contains("Transfusion"))return "Transfusion";
  if(x.n()==0&&x.phase()==0&&x.bleed()>0){
   if(x.sleep()==0&&a.contains("Anesthetic"))return "Anesthetic";
   if(x.sleep()>2&&a.contains("Scalpel"))return "Scalpel";
  }
  if(x.n()>0&&!sim.state().diagnosed()&&a.contains("Ultrasound"))return "Ultrasound";
  if(x.n()==1&&x.phase()==1&&sim.state().diagnosed()&&a.contains("Stitches"))return "Stitches";
  return sim.baseline();
 }
 record Score(int wins,int deaths,int incomplete,int stitches,int tools){}
 static Score evaluate(TrainingSimulator source,boolean shortcut,long seed,int count){
  Random rng=new Random(seed);int wins=0,deaths=0,unfinished=0,stitches=0,tools=0;
  for(int i=0;i<count;i++){
   var old=source.setup;var setup=new TrainingSimulator.Setup(old.diagnosis(),old.skill(),old.buffs(),old.modifiers(),TrainingSimulator.Parameters.sample(rng));
   TrainingSimulator sim=new TrainingSimulator(setup,rng.nextLong(),source.state().diagnosed());
   sim.state=source.state();sim.lastAction=source.lastAction;
   while(!sim.done()){String a=route(sim,shortcut);if(a.isEmpty()||!sim.legal().contains(a))break;
    if(a.equals("Stitches"))stitches++;tools++;sim.apply(a);}
   if(sim.won())wins++;else if(sim.state().patient().dead())deaths++;else unfinished++;
  }return new Score(wins,deaths,unfinished,stitches,tools);
 }
 static boolean prefer(Score normal,Score shortcut,int count){
  // Small-sample empirical comparison, not a guarantee. Never spend a
  // measured win or death to save stitches; require a meaningful saving.
  return shortcut.wins>=normal.wins&&shortcut.deaths<=normal.deaths
    &&shortcut.incomplete<=normal.incomplete&&shortcut.stitches+count/2<=normal.stitches;
 }
 static String choose(TrainingSimulator sim){
  if(!head(sim.setup.diagnosis())||sim.setup.fail()>MAX_EXPERT_FAIL||sim.setup.modifiers()!=0)return route(sim,false);
  if(sim.state().diagnosed()&&sim.state().patient().n()==0&&sim.state().patient().phase()!=0)return sim.baseline();
  Score normal=evaluate(sim,false,30137L,SAMPLES),shortcut=evaluate(sim,true,30137L,SAMPLES);
  return route(sim,prefer(normal,shortcut,SAMPLES));
 }
 /** Keep action restrictions based on current observed status and explicit
  * last-action feedback. Never count repeated OCR frames as elapsed moves. */
 static final class Sedation {
  int low=-1,high=-1;String fingerprint="",last="",status="";
  boolean hyper=false;int previousInc=-1;String previousFeedback="";
  void reset(){low=high=-1;fingerprint=last=status=previousFeedback="";previousInc=-1;hyper=false;}
  void observe(String raw){
   String t=Engine.flat(raw),st=Engine.status(t),f=AutoGate.fingerprint(raw);
   if(st.isEmpty()||f.isEmpty())return;
   if(t.contains("patient is prepped for surgery")&&previousInc>0)reset();
   hyper=t.contains("hyperactive");int cap=hyper?8:15,add=hyper?4:9;
   int n=Engine.inc(t).isEmpty()?-1:Integer.parseInt(Engine.inc(t));
   String feedback=Engine.get(t,"((?:you (?:made|mopped|stitched|splinted|scanned|sanitized|disinfected|used|fixed|pinned|gave|applied|failed|performed|end up inhaling)|the patient falls into)[^.]{0,90})");
   boolean changed=!fingerprint.isEmpty()&&!f.equals(fingerprint);
   boolean fresh=changed&&!feedback.isEmpty()&&!feedback.equals(previousFeedback);
   boolean anesthesia=fresh&&(feedback.contains("falls into a deep sleep")||feedback.contains("gave")&&feedback.contains("anesthetic")||feedback.contains("inhaling"));
   if(anesthesia){
    last="Anesthetic";
    if(feedback.contains("inhaling")){if(low>=0)low=Math.max(0,low-1);if(high>=0)high=Math.max(0,high-1);}
    else if(low>=0&&high>=0){low=Math.min(cap,low+add);high=Math.min(cap,high+add);}
   }else if(fresh||changed&&previousInc>=0&&n>=0&&previousInc!=n){
    last="Other";if(low>=0)low=Math.max(0,low-1);if(high>=0)high=Math.max(0,high-1);
   }
   int lo,hi;
   switch(st){
    case "awake" -> {lo=0;hi=0;}
    case "coming to" -> {lo=1;hi=hyper?1:2;}
    case "near coma" -> {lo=hyper?7:14;hi=cap;}
    case "unconscious","unconsious" -> {lo=hyper?2:3;hi=hyper?6:13;}
    default -> {lo=-1;hi=-1;}
   }
   if(lo>=0){if(low<0||high<lo||low>hi){low=lo;high=hi;}else{low=Math.max(low,lo);high=Math.min(high,hi);}}
   else low=high=-1;
   if(status.equals("awake")&&(st.equals("unconscious")||st.equals("near coma"))&&!fresh)last="Anesthetic";
   fingerprint=f;previousFeedback=feedback;previousInc=n;status=st;
  }
  boolean canRefresh(){return !last.equals("Anesthetic")&&high>=0&&high<=(hyper?4:6)&&!status.equals("near coma");}
  Set<String> filter(Set<String> tools){Set<String> a=new HashSet<>(tools);if(!canRefresh())a.remove("Anesthetic");return a;}
 }
 public static void main(String[] args){
  var c=GameKnowledge.identify("serious head injury");
  if(!headClues("Pulse: Weak Status: Awake Temp: 98.6 Operation site: Unsanitary Incisions: 0 Patient is losing blood quickly! It is becoming hard to see your work."))throw new AssertionError("symptom recognition");
  var setup=new TrainingSimulator.Setup(c,100,3,0,TrainingSimulator.Parameters.standard());
  var sim=new TrainingSimulator(setup,1,false);
  if(!sim.legal().contains("Scalpel"))throw new AssertionError("pre-diagnosis scalpels must be represented");
  Sedation sed=new Sedation();
  sed.observe("Pulse: Strong Status: Near coma Temp: 98.6 Incisions: 4 Anesthetic Scalpel");
  if(sed.canRefresh())throw new AssertionError("near coma");
  sed.reset();sed.observe("Pulse: Strong Status: Awake Temp: 98.6 Incisions: 0 Anesthetic Scalpel");
  if(!sed.canRefresh())throw new AssertionError("awake");
  sed.observe("Pulse: Strong Status: Unconscious Temp: 98.6 Incisions: 0 The patient falls into a deep sleep. Anesthetic Scalpel");
  if(sed.canRefresh())throw new AssertionError("consecutive");
  for(int buff=0;buff<=3;buff++){
   var p=new TrainingSimulator.Setup(c,100,buff,0,TrainingSimulator.Parameters.standard());
   var initial=new TrainingSimulator(p,302,false);
   Score a=evaluate(initial,false,30087L,256),b=evaluate(initial,true,30087L,256);
   System.out.println("Head injury base fail="+p.fail()+" conventional "+a+" shortcut "+b+" prefer="+prefer(a,b,256));
  }
  System.out.println("Tactical regressions passed");
 }
}