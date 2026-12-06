package com.gtlive.assistant;
import java.util.*;
/** Independent, adjustable game surrogate. Does not call HybridSolver.step
 * or options. Quantitative transition magnitudes are hypotheses, not server data. */
public final class TrainingSimulator {
 public record Parameters(int bloodLoss,int feverRise,int transfusion,int antibiotic,double eventRate,double visibilityFactor){
  public static Parameters sample(Random r){return new Parameters(2+r.nextInt(4),1+r.nextInt(5),35+r.nextInt(36),10+r.nextInt(16),.005+r.nextDouble()*.045,1+r.nextDouble()*4);}
  public static Parameters standard(){return new Parameters(3,3,55,20,.02,3);}
 }
 public record Setup(GameKnowledge.Case diagnosis,int skill,int buffs,int modifiers,Parameters parameters){
  public boolean tough(){return (modifiers&1)!=0;}public boolean hyper(){return (modifiers&2)!=0;}public boolean hemophilia(){return (modifiers&4)!=0;}public boolean filthy(){return (modifiers&8)!=0;}public boolean resistant(){return (modifiers&16)!=0;}public boolean vicious(){return (modifiers&32)!=0;}
  public double fail(){return (.20-.15*Math.max(0,Math.min(100,skill))/100.0)/Math.pow(2,Math.max(0,Math.min(3,buffs)));}
  HybridSolver.Rules rules(){return new HybridSolver.Rules(ReachableTablebase.profile(diagnosis,tough()),hyper(),diagnosis.clues().contains("fast fever"),resistant(),fail(),diagnosis,hemophilia(),filthy(),vicious());}
 }
 public record State(HybridSolver.Patient patient,boolean diagnosed,int turn,String feedback){}
 final Setup setup;final Random rng; State state; String lastAction="";
 public TrainingSimulator(Setup setup,long seed,boolean known){
  this.setup=setup;rng=new Random(seed);var c=setup.diagnosis;String clues=c.clues();int b=c.broken()<0?rng.nextInt(5):c.broken(),s=c.shattered()<0?rng.nextInt(4):c.shattered();
  int blood=clues.contains("weak pulse")?40:clues.contains("steady pulse")?70:95;
  int bleed=clues.contains("rapid bleeding")?3:clues.contains("slow bleeding")?1:clues.contains("bleeding")?2:0;
  int heat=clues.contains("high")?1050:clues.contains("medium")?1020:clues.contains("slight")?1000:clues.contains("near-fever")?1003:986;
  int dirt=clues.contains("unsanitary")?3:clues.contains("dirty")?2:clues.contains("clean")?0:1;
  int phase=ReachableTablebase.phase(c,setup.rules().profile());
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
  if(x.sleep()<(setup.hyper()?7:14))a.add("Anesthetic");
  if(x.n()>0||x.bleed()>0)a.add("Stitches");
  if(x.n()>=(setup.tough()?2:1)&&x.bleed()>0)a.add("Clamp");
  if(!state.diagnosed&&x.n()==0&&!c.flu())a.add("Scalpel");
  if(state.diagnosed){
   int gate=setup.tough()?2:1,depth=setup.rules().profile().required();
   if(x.n()<Math.max(x.phase()==0?depth:0,x.s()>0||setup.tough()&&x.b()>0?gate:0)||x.phase()==1&&setup.tough()&&x.n()<gate)a.add("Scalpel");
   if(x.n()>=gate&&x.s()>0)a.add("Pins");
   if(x.b()>0&&(!setup.tough()||x.n()>=gate))a.add("Splint");
   if(x.phase()==1&&(!setup.tough()||x.n()>=gate))a.add("Fix it");
  }
  return a;
 }
 public State apply(String a){
  if(!legal().contains(a))throw new IllegalArgumentException("Unavailable "+a);
  var x=state.patient;var c=setup.diagnosis;var z=setup.parameters;
  int n=x.n(),b=x.b(),s=x.s(),p=x.phase(),sleep=x.sleep(),heat=x.heat(),blood=x.blood(),bleed=x.bleed(),sight=x.sight(),dirty=x.dirty(),heart=x.heart();
  boolean lab=x.lab(),dead=false,diagnosed=state.diagnosed;
  double f=Math.min(.95,setup.fail()*(sight>0?z.visibilityFactor:1));
  boolean success=rng.nextDouble()>=f;String feedback=a+(success?" succeeded":" skill failure");
  if(success||a.equals("Scalpel"))switch(a){
   case "Ultrasound" -> diagnosed=true;
   case "Lab Kit" -> {lab=true;if(c.flu())diagnosed=true;}
   case "Scalpel" -> {if(sleep==0)dead=true;n++;bleed=Math.min(3,bleed+(success?1:2));if(p==0&&n>=setup.rules().profile().required())p=c.fix()?1:2;}
   case "Stitches" -> {if(n>0)n--;bleed=n==0?0:Math.max(0,bleed-1);}
   case "Clamp" -> bleed=Math.max(0,bleed-1);
   case "Pins" -> {s--;b++;}
   case "Splint" -> b--;
   case "Fix it" -> p=2;
   case "Anesthetic" -> {sleep+=setup.hyper()?4:9;if(sleep>(setup.hyper()?8:15))dead=true;}
   case "Sponge" -> sight=Math.max(0,sight-1);
   case "Antiseptic" -> dirty=Math.max(0,dirty-2);
   case "Antibiotics" -> heat=Math.max(986,heat-(setup.resistant()?z.antibiotic/2:z.antibiotic));
   case "Transfusion" -> blood=Math.min(100,blood+z.transfusion);
   case "Defibrillator" -> heart=0;
  }
  if(!success)switch(a){
   case "Scalpel","Anesthetic" -> sight=Math.min(2,sight+1);
   case "Pins" -> {bleed=Math.min(3,bleed+1);if(c.name().equals("Ecto-Bones"))s++;}
   case "Transfusion" -> dirty=Math.min(3,dirty+1);
   case "Antibiotics" -> heat+=5;
  }
  if(!a.equals("Anesthetic")||!success)sleep=Math.max(0,sleep-1);
  if(n>0&&sleep==0){bleed=3;sight=2;}
  blood-=bleed*z.bloodLoss*(setup.hemophilia()?2:1);
  if(setup.filthy()&&rng.nextDouble()<.25)dirty=Math.min(3,dirty+1);
  if((n>0||bleed>0)&&dirty>=2)heat+=z.feverRise;
  if(c.clues().contains("fast fever")&&heat>986&&!a.equals("Antibiotics"))heat+=z.feverRise;
  if(n>0&&bleed>=2&&!a.equals("Sponge")&&rng.nextDouble()<Math.min(.7,.04*n*bleed))sight=Math.min(2,sight+1);
  if(heart>0&&--heart==0)dead=true;
  if(rng.nextDouble()<z.eventRate*(setup.vicious()?2:1))switch(c.name()){
   case "Broken Heart" -> {if(x.heart()==0)heart=2;}
   case "Fatty-Liver" -> {if(sleep>0&&x.heart()==0)heart=2;}
   case "Lupus" -> {n++;bleed=Math.min(3,bleed+1);}
   case "Brainworms" -> {if(p==2&&n>0)p=1;}
   case "Moldy Guts" -> sight=2;
   case "Chaos Infection" -> {heat+=10;sleep=0;}
  }
  if(blood<=0||heat>=1100||n>12||b>24||s>16)dead=true;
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