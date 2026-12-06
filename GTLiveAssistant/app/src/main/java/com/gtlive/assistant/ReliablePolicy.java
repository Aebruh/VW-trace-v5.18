package com.gtlive.assistant;
import java.util.*;
import java.io.*;
/** V36 simulator-only candidate. Reuses V33 weights and V34 bounded lookahead.
 * Does not infer simulator family or access latent transition parameters.
 * No modification of the simulator or of any live capture/clicking code. */
public final class ReliablePolicy {
 static long decisions, searches, alternatives, repeatStates;
 static final class Session {
  final Map<String,Map<String,Integer>> attempts=new HashMap<>();
  String key(TrainingSimulator s){
   var x=s.state().patient();
   return x.toString()+":"+s.state().diagnosed()+":"+s.lastAction;
  }
  int attempts(TrainingSimulator s,String a){return attempts.getOrDefault(key(s),Map.of()).getOrDefault(a,0);}
  void record(TrainingSimulator s,String a){attempts.computeIfAbsent(key(s),k->new HashMap<>()).merge(a,1,Integer::sum);}
 }
 static boolean safe(TrainingSimulator s,String a){
  if(!s.policyLegal().contains(a))return false;
  var x=s.state().patient();
  if(a.equals("Scalpel")&&(x.sleep()<=2||!s.state().diagnosed()))return false;
  if(a.equals("Transfusion")&&x.blood()>=90)return false;
  return true;
 }
 static boolean useful(TrainingSimulator s,String a){
  return safe(s,a)&&GeneralizedTrainer.useful(s,a);
 }
 static boolean noWorse(DeepRecoveryTrainer.Score a,DeepRecoveryTrainer.Score b){
  for(int i=0;i<a.wins().length;i++)if(a.wins()[i]<b.wins()[i]||a.dead()[i]>b.dead()[i])return false;
  return true;
 }
 static String select(TrainingSimulator s,Session h,long seed){
  decisions++;
  var x=s.state().patient();var legal=s.policyLegal();
  if(legal.isEmpty())return "";
  // Forced actions are exempt from the repetition penalty: necessary retries
  // after a skill failure must remain possible.
  if(x.sight()==2&&legal.contains("Sponge"))return "Sponge";
  if(x.heart()>0&&legal.contains("Defibrillator"))return "Defibrillator";
  if(x.blood()<=18&&legal.contains("Transfusion"))return "Transfusion";
  if(x.n()>0&&x.sleep()<=2&&legal.contains("Anesthetic"))return "Anesthetic";
  String base=GeneralizedTrainer.choose(s,DeepRecoveryTrainer.V33);
  if(!safe(s,base)){
   base="";
   for(String a:new TreeSet<>(legal))if(useful(s,a)){base=a;break;}
   if(base.isEmpty())return "";
  }
  int repeats=h.attempts(s,base);
  if(repeats>0)repeatStates++;
  // In normal states keep the cheap, previously optimized policy. Only
  // enter recovery search for danger or observed repeated nonprogress.
  boolean risk=x.heat()>=1025||x.blood()<=55||x.n()>0&&x.sleep()<=3||repeats>=2;
  if(!risk)return base;
  var candidates=new ArrayList<String>();
  for(String a:new TreeSet<>(legal))if(useful(s,a))candidates.add(a);
  if(!candidates.contains(base))candidates.add(base);
  if(candidates.size()<2)return base;
  searches++;
  var baseline=DeepRecoveryTrainer.evaluate(s,base,seed,repeats);
  var best=baseline;
  for(String a:candidates){
   if(a.equals(base))continue;
   // Never replace the baseline with a move that scores worse on any
   // transition family in the small paired rollout sample.
   var alt=DeepRecoveryTrainer.evaluate(s,a,seed,h.attempts(s,a));
   if(!noWorse(alt,baseline))continue;
   int gain=DeepRecoveryTrainer.sum(alt.wins())-DeepRecoveryTrainer.sum(baseline.wins());
   boolean escape=repeats>=2&&h.attempts(s,a)<repeats;
   if(gain<2&&!escape)continue;
   if(DeepRecoveryTrainer.value(alt)>DeepRecoveryTrainer.value(best))best=alt;
  }
  if(!best.action().equals(base))alternatives++;
  return best.action();
 }
 record Episode(boolean won,boolean dead,int turns,String reason){}
 static Episode play(TrainingSimulator.Setup setup,long seed,int policy){
  var s=new TrainingSimulator(setup,seed,false);var h=new Session();
  var old=new DeepRecoveryTrainer.History();String reason="";
  while(!s.done()){
   int t=s.state().turn();
   String a=policy==0?DeepRecoveryTrainer.chooseRollout(s,0):policy==1?DeepRecoveryTrainer.choose(s,old,seed+1000003L*t):select(s,h,seed+1000003L*t);
   if(a.isEmpty()||!s.policyLegal().contains(a)){reason="no-safe-action";break;}
   h.record(s,a);old.add(s,a);s.apply(a);
  }
  if(s.won())reason="win";else if(s.state().patient().dead())reason="death";else if(reason.isEmpty())reason="turn-limit";
  return new Episode(s.won(),s.state().patient().dead(),s.state().turn(),reason);
 }
 static void fixture(){
  var c=GameKnowledge.identify("brain tumor");
  var s=new TrainingSimulator(new TrainingSimulator.Setup(c,100,1,0,TrainingSimulator.Parameters.standard()),17,true);
  var h=new Session();
  s.state=new TrainingSimulator.State(new HybridSolver.Patient(4,0,0,0,2,986,70,2,0,0,false,0,false),true,0,"fixture");
  if(!select(s,h,1).equals("Anesthetic"))throw new AssertionError("early wake protection");
  s.state=new TrainingSimulator.State(new HybridSolver.Patient(4,0,0,0,7,986,65,3,1,0,false,1,false),true,0,"fixture");
  if(!select(s,h,1).equals("Defibrillator"))throw new AssertionError("cardiac emergency");
  s.state=new TrainingSimulator.State(new HybridSolver.Patient(4,0,0,0,7,986,10,3,0,0,false,0,false),true,0,"fixture");
  if(!select(s,h,1).equals("Transfusion"))throw new AssertionError("low reserve");
  s.state=new TrainingSimulator.State(new HybridSolver.Patient(0,0,0,0,0,986,100,0,0,0,false,0,false),true,0,"fixture");
  if(select(s,h,1).equals("Scalpel"))throw new AssertionError("awake cut");
 }
 public static void main(String[]args)throws Exception{
  fixture();
  File out=new File(args.length>0?args[0]:"reliability-results");out.mkdirs();
  int[] mods={1,2,4,8,16,32,3,5,12,17,33};
  Random fresh=new Random(369991);
  var brain=GameKnowledge.identify("brain tumor");boolean passed=true;
  try(PrintWriter p=new PrintWriter(new File(out,"benchmark.csv"));PrintWriter report=new PrintWriter(new File(out,"summary.txt"))){
   p.println("suite,family,cases,policy,wins,deaths,incomplete,turns,wilson_lower");
   report.println("Offline uncalibrated surrogate only. Independent seed. V33 and V34 compared on same scenarios. No live reliability claim.");
   for(int suite=0;suite<3;suite++)for(int f=0;f<3;f++){
    String name=suite==0?"normal-brain":suite==1?"modifier-brain":"all-diagnoses";
    int n=suite==0?350:suite==1?120:290;
    int[][] totals=new int[3][4];
    for(int i=0;i<n;i++){
     var c=suite==2?GameKnowledge.CASES.get(i%29):brain;
     int mod=suite==0?0:suite==1?mods[i%mods.length]:i/29<5?0:mods[(i/29-5)%mods.length];
     var setup=new TrainingSimulator.Setup(c,100,i%2==0?1:3,mod,TrainingSimulator.Parameters.family(fresh,f));long seed=fresh.nextLong();
     for(int v=0;v<3;v++){
      Episode e=play(setup,seed,v);int[] a=totals[v];a[0]+=e.won?1:0;a[1]+=e.dead?1:0;a[2]+=e.won||e.dead?0:1;a[3]+=e.turns;
     }
    }
    for(int v=0;v<3;v++){
     int[] a=totals[v];double lower=DeepRecoveryTrainer.lower(a[0],n);
     String line=name+","+f+","+n+",V"+(v==0?33:v==1?34:36)+","+a[0]+","+a[1]+","+a[2]+","+a[3]+","+lower;
     p.println(line);report.println(line);System.out.println(line);
    }
    passed&=totals[2][0]>=Math.max(totals[0][0],totals[1][0])&&totals[2][2]==0&&DeepRecoveryTrainer.lower(totals[2][0],n)>=.95;
    p.flush();report.flush();
   }
   String end="decisions="+decisions+" recovery_searches="+searches+" changed_actions="+alternatives+" repeated_states="+repeatStates+" release_screen="+passed;
   report.println(end);System.out.println(end);
  }
 }
}
