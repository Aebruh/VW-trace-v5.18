package com.gtlive.assistant;
import java.util.*;
/** Independent, adjustable game surrogate. Does not call HybridSolver.step
 * or options. Quantitative transition magnitudes are hypotheses, not server data. */
public final class TrainingSimulator {
 public record Parameters(int bloodLoss,int feverRise,int transfusion,int antibiotic,double eventRate,double visibilityFactor,int family,double ordinaryArrest){
  public Parameters(int bloodLoss,int feverRise,int transfusion,int antibiotic,double eventRate,double visibilityFactor){this(bloodLoss,feverRise,transfusion,antibiotic,eventRate,visibilityFactor,0,0);}
  static Parameters family(Random r,int family){
   if(family==0)return sample(r);
   return new Parameters(2+r.nextInt(4),1+r.nextInt(5),30+r.nextInt(21),20+r.nextInt(21),.01+r.nextDouble()*.05,1+r.nextDouble()*4,family,family==1?r.nextDouble()*.035:.035+r.nextDouble()*.065);
  }
  public static Parameters sample(Random r){return new Parameters(2+r.nextInt(4),1+r.nextInt(5),35+r.nextInt(36),10+r.nextInt(16),.005+r.nextDouble()*.045,1+r.nextDouble()*4);}
  public static Parameters standard(){return new Parameters(3,3,55,20,.02,3);}
 }
 public record Setup(GameKnowledge.Case diagnosis,int skill,int buffs,int modifiers,Parameters parameters){
  public boolean tough(){return (modifiers&1)!=0;}public boolean hyper(){return (modifiers&2)!=0;}public boolean hemophilia(){return (modifiers&4)!=0;}public boolean filthy(){return (modifiers&8)!=0;}public boolean resistant(){return (modifiers&16)!=0;}public boolean vicious(){return (modifiers&32)!=0;}
  public double fail(){double rate=.20-.15*Math.max(0,Math.min(100,skill))/100.0;
   double role=(buffs&2)!=0?.03:0;boolean half=(buffs&1)!=0;
   return Math.max(0,parameters.family==2?(half?rate*.5:rate)-role:(half?.5:1)*(rate-role));}
  HybridSolver.Rules rules(){return new HybridSolver.Rules(ReachableTablebase.profile(diagnosis,tough()),hyper(),diagnosis.clues().contains("fast fever"),resistant(),fail(),diagnosis,hemophilia(),filthy(),vicious());}
 }
 public record State(HybridSolver.Patient patient,boolean diagnosed,int turn,String feedback){}
 final Setup setup;final Random rng; State state; String lastAction=""; int feverRate,visibilityLoad,sanitation;
 public TrainingSimulator(Setup setup,long seed,boolean known){
  this.setup=setup;rng=new Random(seed);var c=setup.diagnosis;String clues=c.clues();int b=c.broken()<0?rng.nextInt(5):c.broken(),s=c.shattered()<0?rng.nextInt(4):c.shattered();
  int blood=clues.contains("weak pulse")?40:clues.contains("steady pulse")?70:95;
  int bleed=clues.contains("rapid bleeding")?3:clues.contains("slow bleeding")?1:clues.contains("bleeding")?2:0;
  int heat=clues.contains("high")?1050:clues.contains("medium")?1020:clues.contains("slight")?1000:clues.contains("near-fever")?1003:986;
  int dirt=clues.contains("unsanitary")?3:clues.contains("dirty")?2:clues.contains("clean")?0:1;
  if(c.name().equals("Lupus")&&setup.vicious()){b=1;s=0;}
  int phase=ReachableTablebase.phase(c,setup.rules().profile());
  feverRate=clues.contains("fast fever")?8:clues.contains("fever")&&!clues.contains("stable")?3:0;
  visibilityLoad=clues.contains("poor sight")?5:0;sanitation=20-8*dirt;
  state=new State(new HybridSolver.Patient(0,b,s,phase,0,heat,blood,bleed,clues.contains("poor sight")?1:0,dirt,false,0,false),known||c.name().equals("Nose Job"),0,"Patient prepared");
 }
 public State state(){return state;}
 public boolean done(){return state.patient.dead()||won()||state.turn>=80;}
 public boolean won(){return state.diagnosed&&state.patient.won()&&(!setup.diagnosis.flu()||state.patient.lab());}
 public Set<String> legal(){
  var x=state.patient;var c=setup.diagnosis;Set<String> a=new LinkedHashSet<>();if(done())return a;
  if(x.sight()>=2){a.add("Sponge");return a;}
  if(x.heart()>0)a.add("Defibrillator");
  if(x.sight()>0)a.add("Sponge");
  if(!state.diagnosed&&!c.flu())a.add("Ultrasound");
  if(!x.lab())a.add("Lab Kit");else if(x.heat()>986)a.add("Antibiotics");
  if(x.blood()<100)a.add("Transfusion");
  if(x.dirty()>0)a.add("Antiseptic");
  a.add("Anesthetic"); // exposed even if wasteful or dangerous; policy filters it
  if(x.n()>0||x.bleed()>0)a.add("Stitches");
  if(x.n()>=(setup.tough()?2:1)&&x.bleed()>0)a.add("Clamp");
  if(!state.diagnosed&&x.n()==0&&!c.flu())a.add("Scalpel");
  if(state.diagnosed){
   int gate=setup.tough()?2:1,depth=setup.rules().profile().required();
   if(x.n()<Math.max(x.phase()==0?depth:0,x.s()>0?1:setup.tough()&&x.b()>0?gate:0)||x.phase()==1&&setup.tough()&&x.n()<gate)a.add("Scalpel");
   if(x.n()>=1&&x.s()>0)a.add("Pins");
   if(x.b()>0&&(!setup.tough()||x.n()>=gate))a.add("Splint");
   if(x.phase()==1&&(!setup.tough()||x.n()>=gate))a.add("Fix it");
  }
  return a;
 }
 public State apply(String a){return apply(a,null,null);}
 // Explicit outcomes are used for rule tests and replay, not by the predictor.
 State apply(String a,Boolean forcedSuccess,Boolean forcedEvent){
  if(!legal().contains(a))throw new IllegalArgumentException("Unavailable "+a);
  var x=state.patient;var c=setup.diagnosis;var z=setup.parameters;
  int n=x.n(),b=x.b(),s=x.s(),p=x.phase(),sleep=x.sleep(),heat=x.heat(),blood=x.blood(),bleed=x.bleed(),sight=x.sight(),dirty=x.dirty(),heart=x.heart();
  boolean lab=x.lab(),dead=false,diagnosed=state.diagnosed;
  double f=Math.min(.95,setup.fail()*(sight>0?z.visibilityFactor:1));
  boolean success=forcedSuccess==null?rng.nextDouble()>=f:forcedSuccess;String feedback=a+(success?" succeeded":" skill failure");
  if(success||a.equals("Scalpel"))switch(a){
   case "Ultrasound" -> diagnosed=true;
   case "Lab Kit" -> {lab=true;if(c.flu())diagnosed=true;}
   case "Scalpel" -> {if(sleep==0)dead=true;else{int gate=setup.tough()?2:1;int need=Math.max(p==0?setup.rules().profile().required():0,Math.max(s>0?1:0,setup.tough()&&(b>0||p==1)?gate:0));if(n>=Math.max(1,need)){bleed=3;feedback="Vital organ: no incision";}else{n++;bleed=Math.min(3,bleed+(success?1:2));if(p==0&&n>=setup.rules().profile().required())p=c.fix()?1:2;}}}
   case "Stitches" -> {int before=n;if(n>0)n--;bleed=before==1?0:Math.max(0,bleed-2);}
   case "Clamp" -> bleed=Math.max(0,bleed-1);
   case "Pins" -> {s--;b++;}
   case "Splint" -> b--;
   case "Fix it" -> p=2;
   case "Anesthetic" -> {sleep+=setup.hyper()?4:9;if(sleep>(setup.hyper()?8:15))dead=true;}
   case "Sponge" -> {sight=Math.max(0,sight-1);visibilityLoad=0;}
   case "Antiseptic" -> {dirty=Math.max(0,dirty-2);sanitation=20;}
   case "Antibiotics" -> {int amount=setup.resistant()?z.antibiotic/2:z.antibiotic;if(z.family==0)heat=Math.max(986,heat-amount);else feverRate=Math.max(-35,feverRate-amount);}
   case "Transfusion" -> {if(blood<90)blood=Math.min(100,blood+z.transfusion);}
   case "Defibrillator" -> heart=0;
  }
  if(!success)switch(a){
   case "Anesthetic" -> sight=Math.min(2,sight+1);
   case "Scalpel" -> { /* incision and excess bleeding already applied */ }
   case "Pins" -> {bleed=Math.min(3,bleed+1);sight=Math.min(2,sight+1);if(c.name().equals("Ecto-Bones")&&(setup.vicious()||rng.nextBoolean()))s++;}
   case "Splint" -> bleed=Math.min(3,bleed+1);
   case "Transfusion" -> {dirty=Math.min(3,dirty+1);sight=Math.min(2,sight+1);}
   case "Antibiotics" -> {if(z.family==0)heat+=5;else feverRate+=10;}
  }
  if(!a.equals("Anesthetic")||!success)sleep=Math.max(0,sleep-1);
  if(n>0&&sleep==0){bleed=3;sight=2;}
  blood-=(bleed*z.bloodLoss+(z.family==0?0:n>0?2:0))*(setup.hemophilia()?2:1);
  if(setup.filthy()&&rng.nextDouble()<.25)dirty=Math.min(3,dirty+1);
  if(z.family==0){
  if((n>0||bleed>0)&&dirty>=2)heat+=z.feverRise;
  if(c.clues().contains("fast fever")&&heat>986&&!a.equals("Antibiotics"))heat+=z.feverRise;
  if(bleed>0&&!a.equals("Antiseptic")&&rng.nextDouble()<.04*bleed)dirty=Math.min(3,dirty+1);
  if((n>0||bleed>0)&&!a.equals("Sponge")&&rng.nextDouble()<Math.min(.7,.025*n+.06*bleed))sight=Math.min(2,sight+1);
  }else{
   if(sight>x.sight())visibilityLoad=Math.max(visibilityLoad,sight==2?10:4);
   visibilityLoad=Math.min(20,visibilityLoad+bleed+n);
   sight=visibilityLoad>=10?2:visibilityLoad>=4?1:0;
   sanitation=Math.max(-25,sanitation-visibilityLoad/3-(setup.filthy()?2:0));
   dirty=sanitation>=1?0:sanitation>=-1?1:sanitation>=-3?2:3;
   if((n>0||bleed>0)&&dirty>=2&&feverRate>=0)feverRate=Math.min(40,feverRate+z.feverRise);
   heat=Math.max(986,heat+feverRate);if(feverRate<0)feverRate=Math.min(0,feverRate+Math.max(1,-feverRate/3));
  }
  if(heart>0&&--heart==0)dead=true;
  if(z.family!=0&&sleep>0&&heart==0&&!dead&&!a.equals("Defibrillator")&&forcedEvent==null&&rng.nextDouble()<z.ordinaryArrest)heart=2;
  if(forcedEvent==null?rng.nextDouble()<z.eventRate*(setup.vicious()?2:1):forcedEvent)switch(c.name()){
   case "Broken Heart" -> {if(x.heart()==0)heart=2;}
   case "Fatty-Liver" -> {if(sleep>0&&x.heart()==0)heart=2;}
   case "Lupus" -> {n++;bleed=Math.min(3,bleed+1);}
   case "Brainworms" -> {if(p==2)p=1;}
   case "Moldy Guts" -> sight=2;
   case "Chaos Infection" -> {switch(rng.nextInt(5)){case 0->heat+=10;case 1->heat=Math.max(986,heat-10);case 2->{if(x.heart()==0)heart=2;}case 3->sleep=setup.hyper()?4:9;case 4->sleep=0;}}
  }
  if(n>0&&sleep==0){bleed=3;sight=2;}
  if(c.name().equals("Swallowed a World Lock")&&a.equals("Scalpel")&&n>x.n()){dirty=3;sight=Math.min(2,sight+1);}
  if(c.name().equals("Moldy Guts")&&setup.vicious()&&!a.equals("Antibiotics"))heat+=z.feverRise;
  if(blood<=0||heat>1100||n>12||b>24||s>16)dead=true;
  lastAction=a;
  state=new State(new HybridSolver.Patient(n,Math.max(0,b),Math.max(0,s),p,sleep,heat,Math.max(0,blood),bleed,sight,dirty,lab,heart,dead),diagnosed,state.turn+1,feedback);
  return state;
 }
 public boolean canUseAnesthetic(){return !lastAction.equals("Anesthetic")&&state.patient.sleep()<=(setup.hyper()?4:6);}
 public Set<String> policyLegal(){Set<String> a=legal();if(!canUseAnesthetic())a.remove("Anesthetic");return a;}
 public String baseline(){
  Set<String> a=policyLegal();var x=state.patient;if(a.isEmpty())return "";
  if(x.heart()>0&&a.contains("Defibrillator"))return "Defibrillator";
  if(x.sight()==2&&a.contains("Sponge"))return "Sponge";
  if(x.blood()<=18&&a.contains("Transfusion"))return "Transfusion";
  if(!state.diagnosed){if(a.contains("Ultrasound"))return "Ultrasound";if(a.contains("Lab Kit"))return "Lab Kit";}
  if(setup.diagnosis.flu()&&!x.lab()&&a.contains("Lab Kit"))return "Lab Kit";
  var choice=HybridSolver.solve(x,setup.rules(),a);
  if(choice!=null)return choice.action();
  if(a.contains("Sponge"))return "Sponge";
  for(String fallback:List.of("Transfusion","Sponge","Antiseptic","Lab Kit","Antibiotics","Ultrasound","Stitches","Splint","Pins","Fix it","Clamp"))if(a.contains(fallback))return fallback;
  return "";
 }
}