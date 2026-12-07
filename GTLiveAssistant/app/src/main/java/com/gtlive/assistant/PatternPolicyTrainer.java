package com.gtlive.assistant;
import java.io.*;
import java.util.*;
/** Offline episode-based optimization of a no-lookahead numeric policy.
 * No direct access to server state. Observable-state projection is a
 * hypothesis and is deliberately shared by the comparison policies. */
public final class PatternPolicyTrainer {
 record Scenario(TrainingSimulator.Setup setup,long seed,int family,boolean brain){}
 record Result(int[] n,int[] wins,int[] brainN,int[] brainWins,long turns,long decisions,long nanos,int dead,int incomplete){
  double rate(int f){return wins[f]/(double)n[f];}
  double brainRate(int f){return brainWins[f]/(double)brainN[f];}
  double objective(){
   double worst=1,brain=1,total=0,bt=0;
   for(int f=0;f<3;f++){worst=Math.min(worst,rate(f));brain=Math.min(brain,brainRate(f));total+=rate(f);bt+=brainRate(f);}
   return 300*worst+220*brain+100*total/3+80*bt/3-.15*turns/Arrays.stream(n).sum();
  }
  void print(String label,PrintWriter out){
   for(int f=0;f<3;f++)out.printf(Locale.ROOT,"%s,family%d,%d,%d,%.5f,%d,%d,%.5f%n",label,f,n[f],wins[f],rate(f),brainN[f],brainWins[f],brainRate(f));
   String line=String.format(Locale.ROOT,"%s objective %.4f, mean turns %.3f, deaths %d, incomplete %d, decision mean %.3f us",label,objective(),turns/(double)Arrays.stream(n).sum(),dead,incomplete,nanos/1000.0/Math.max(1,decisions));
   System.out.println(line);out.flush();
  }
 }
 static HybridSolver.Patient observed(HybridSolver.Patient x,boolean hyper){
  // Categorical estimates, not privileged exact blood/sleep counters.
  // Thresholds are sensitivity assumptions, not measured game thresholds.
  int blood=x.blood()>=80?95:x.blood()>=55?70:x.blood()>=25?40:15;
  int sleep=x.sleep()==0?0:x.sleep()<=2?Math.min(2,x.sleep()):x.sleep()>=(hyper?7:14)?(hyper?7:14):3;
  int heart=x.heart()>0?1:0;
  return new HybridSolver.Patient(x.n(),x.b(),x.s(),x.phase(),sleep,x.heat(),blood,x.bleed(),x.sight(),x.dirty(),x.lab(),heart,x.dead());
 }
 static String structural(HybridSolver.Patient x,HybridSolver.Rules r,Set<String> legal){
  String best="";int cost=SurgeryTablebase.INF;
  for(var e:SurgeryTablebase.edges(r.profile(),x.structural())){
   if(!legal.contains(e.action()))continue;
   int v=HybridSolver.TABLE.value(r.diagnosis(),r.profile(),e.next());
   if(v<SurgeryTablebase.INF&&v+e.cost()<cost){best=e.action();cost=v+e.cost();}
  }return best;
 }
 static String choose(HybridSolver.Patient x,HybridSolver.Rules r,Set<String> available,double[] weights){
  if(x.sight()>=2)return available.contains("Sponge")?"Sponge":"";
  if(x.heart()>0)return available.contains("Defibrillator")?"Defibrillator":"";
  if(x.blood()<=18&&available.contains("Transfusion"))return "Transfusion";
  if(x.n()>0&&x.sleep()<=2&&available.contains("Anesthetic"))return "Anesthetic";
  Set<String> a=HybridSolver.options(x,r);a.retainAll(available);
  if(x.s()>0&&x.n()>0&&x.n()<=r.profile().gate())a.remove("Stitches");
  if(r.profile().gate()>1&&x.b()>0&&x.n()>0&&x.n()<=r.profile().gate())a.remove("Stitches");
  if(x.n()==0&&x.bleed()==0)a.remove("Stitches");
  if(x.sleep()<=2)a.remove("Scalpel");
  if(x.blood()>=90)a.remove("Transfusion");
  if(x.s()==0)a.remove("Pins");if(x.b()==0)a.remove("Splint");
  if(a.isEmpty())return "";
  String route=structural(x,r,a);
  String best="";double max=Double.NEGATIVE_INFINITY;
  for(String tool:a){double score=LiveRiskPolicy.score(x,r,tool,route,weights);
   if(score>max+1e-9||Math.abs(score-max)<1e-9&&tool.compareTo(best)<0){max=score;best=tool;}}
  return best;
 }
 static Scenario[] suite(int size,long seed){
  Random r=new Random(seed);Scenario[] out=new Scenario[size];var brain=GameKnowledge.identify("brain tumor");
  for(int i=0;i<size;i++){
   int family=i%3;boolean focused=(i/3)%4==0;
   var c=focused?brain:GameKnowledge.CASES.get(r.nextInt(GameKnowledge.CASES.size()));
   int mods=r.nextInt(5)==0?1<<r.nextInt(6):0;
   int buffs=r.nextBoolean()?1:3;
   var setup=new TrainingSimulator.Setup(c,100,buffs,mods,TrainingSimulator.Parameters.family(r,family));
   out[i]=new Scenario(setup,r.nextLong(),family,c.name().equals("Brain Tumor"));
  }return out;
 }
 static Result evaluate(Scenario[] scenarios,double[] weights){
  int[] n=new int[3],wins=new int[3],bn=new int[3],bw=new int[3];long turns=0,decisions=0,nanos=0;int dead=0,incomplete=0;
  for(Scenario scenario:scenarios){
   var setup=scenario.setup;var sim=new TrainingSimulator(setup,scenario.seed,false);int f=scenario.family;n[f]++;if(scenario.brain)bn[f]++;
   while(!sim.done()){
    var x=observed(sim.state().patient(),setup.hyper());var r=setup.rules();
    Set<String> legal=sim.policyLegal();String action="";
    long start=System.nanoTime();
    if(x.sight()==2&&legal.contains("Sponge"))action="Sponge";
    else if(x.heart()>0&&legal.contains("Defibrillator"))action="Defibrillator";
    else if(x.blood()<=18&&legal.contains("Transfusion"))action="Transfusion";
    else if(!sim.state().diagnosed()&&legal.contains("Ultrasound"))action="Ultrasound";
    else if(setup.diagnosis().flu()&&!x.lab()&&legal.contains("Lab Kit"))action="Lab Kit";
    else if(weights==null){var z=LiveRiskPolicy.solve(x,r,legal);if(z!=null)action=z.action();}
    else action=choose(x,r,legal,weights);
    nanos+=System.nanoTime()-start;decisions++;
    if(action.isEmpty()||!legal.contains(action))break;
    sim.apply(action);
   }
   turns+=sim.state().turn();
   if(sim.won()){wins[f]++;if(scenario.brain)bw[f]++;}else if(sim.state().patient().dead())dead++;else incomplete++;
  }return new Result(n,wins,bn,bw,turns,decisions,nanos,dead,incomplete);
 }
 public static void main(String[]args)throws Exception{
  try(InputStream in=new FileInputStream(args[0])){HybridSolver.TABLE.load(in);}
  try(InputStream in=new FileInputStream(args[1])){HybridSolver.TABLE.loadDense(in);}
  File dir=new File(args[2]);dir.mkdirs();int size=Integer.parseInt(args[3]),heldout=Integer.parseInt(args[4]);long episodes=0;
  Random mut=new Random(712701);double[] winner=LiveRiskPolicy.W.clone();
  try(PrintWriter csv=new PrintWriter(new File(dir,"results.csv"))){
   csv.println("candidate,family,episodes,wins,win_rate,brain_episodes,brain_wins,brain_rate");
   for(int round=0;round<5;round++){
    Scenario[] train=suite(size,70100L+round);double[] parent=winner.clone();double best=-Double.MAX_VALUE;
    for(int k=0;k<8;k++){
     double[] candidate=parent.clone();
     if(k>0)for(int j=0;j<candidate.length;j++)if(mut.nextDouble()<.55)candidate[j]=Math.max(.02,Math.min(25,candidate[j]*Math.exp(mut.nextGaussian()*(.65-.09*round))));
     Result result=evaluate(train,candidate);episodes+=size;result.print("train_"+round+"_"+k,csv);
     if(result.objective()>best){best=result.objective();winner=candidate;}
    }
    System.out.println("Completed training round "+(round+1)+"; episode evaluations "+episodes);
   }
   Scenario[] test=suite(heldout,98277131L);
   Result baseline=evaluate(test,null),trained=evaluate(test,winner);episodes+=2L*heldout;
   baseline.print("heldout_current_policy",csv);trained.print("heldout_trained_pattern",csv);
   boolean passed=true;
   for(int f=0;f<3;f++)passed&=trained.rate(f)>=baseline.rate(f)&&trained.brainRate(f)>=baseline.brainRate(f)&&trained.brainRate(f)>=.95&&trained.rate(f)>=.95;
   passed&=trained.turns<=baseline.turns&&trained.nanos/(double)trained.decisions<baseline.nanos/(double)baseline.decisions;
   try(PrintWriter report=new PrintWriter(new File(dir,"summary.txt"))){
    report.println("Total complete-episode evaluations: "+episodes+" (includes unsuccessful/incomplete episodes)");
    report.println("Distinct sampled scenarios: "+(5L*size+heldout)+"; shared among candidates for paired comparison.");
    report.println("Candidate weights: "+Arrays.toString(winner));
    report.println("Numerical release screen: "+passed+"; no live validation.");
    report.println("All results are from uncalibrated surrogate families with assumed categorical observation projection. Not real gameplay or full perception validation.");
   }
   System.out.println("Total episode evaluations "+episodes+"; numerical release screen="+passed+"; weights="+Arrays.toString(winner));
  }
 }
}
