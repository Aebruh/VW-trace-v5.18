package com.gtlive.assistant;
import java.util.*;
import java.io.*;
/** Generalized risk evaluation, optimized end-to-end across simulated cases.
 * No per-diagnosis tactics or memorized position keys. Simulation experiment
 * only: never called by capture, accessibility or the live predictor. */
public final class GeneralizedTrainer {
 static final String[] FEATURES={"structural_progress","bleeding_control","reserve_recovery","fever_control","visibility","sanitation","sedation","diagnosis","incision_risk","access_preservation","wake_risk","baseline_prior","repeated_nonprogress"};
 static final double[] INITIAL={3,3,4,3,2,1,3,4,2,2,4,.3,.3};
 static final int FAMILIES=3,PROFILES=48,POP=18,GENERATIONS=8;
 static final int TRAIN_PER_MODEL=232,DEV_PER_MODEL=348,TEST_PER_MODEL=1392;
 static long simulated=0,decisions=0;
 record Scenario(TrainingSimulator.Setup setup,long seed){}
 record Result(int[] wins,int[] deaths,int[] turns,int[] incomplete){}
 record Episode(boolean won,boolean dead,int turns){}
 record Evaluated(double[] weights,Result result){}
 static double clamp(double x,double lo,double hi){return Math.max(lo,Math.min(hi,x));}
 static double urgency(double heat){return .3+Math.max(0,heat-1004)/15+Math.pow(Math.max(0,heat-1040)/20,2);}
 static double reserve(int blood){return Math.max(0,90-blood)/35.0+Math.pow(Math.max(0,50-blood)/25.0,2);}
 static double hazard(TrainingSimulator s){
  var x=s.state().patient();
  return (1+reserve(x.blood()))*(s.setup.hemophilia()?1.8:1);
 }
 static int structural(TrainingSimulator s){
  var x=s.state().patient();var r=s.setup.rules();
  return HybridSolver.TABLE.value(r.diagnosis(),r.profile(),x.structural());
 }
 static double progress(TrainingSimulator s,String a){
  if(!s.state().diagnosed()||!HybridSolver.STRUCT.contains(a)||a.equals("Anesthetic"))return 0;
  var x=s.state().patient();var r=s.setup.rules();int old=structural(s);
  for(var e:SurgeryTablebase.edges(r.profile(),x.structural()))if(e.action().equals(a)){
   int v=HybridSolver.TABLE.value(r.diagnosis(),r.profile(),e.next());
   if(v>=SurgeryTablebase.INF)return -2;
   if(old>=SurgeryTablebase.INF)return 1;
   return clamp((old-v)/100.0,-3,3);
  }
  return a.equals("Stitches")&&x.n()>0?-.8:0;
 }
 static boolean useful(TrainingSimulator s,String a){
  var x=s.state().patient();
  if(a.equals("Scalpel")&&(x.sleep()<=2||!s.state().diagnosed()))return false;
  if(a.equals("Anesthetic")){
   if(x.n()==0&&(!s.state().diagnosed()||x.phase()==2&&x.s()==0&&!(s.setup.tough()&&x.b()>0)))return false;
   if(x.n()==0&&x.sleep()>2)return false;
  }
  if(a.equals("Lab Kit")&&s.state().diagnosed()&&x.heat()<=1004&&!s.setup.rules().fast())return false;
  if(a.equals("Transfusion")&&x.blood()>=90)return false;
  if(a.equals("Antibiotics")&&x.heat()<=1004&&!s.setup.rules().fast())return false;
  if(a.equals("Antiseptic")&&x.n()==0&&x.bleed()==0&&x.phase()==2&&x.heat()<=1004)return false;
  return true;
 }
 static double[] features(TrainingSimulator s,String a,String baseline){
  var x=s.state().patient();boolean known=s.state().diagnosed(),tough=s.setup.tough(),hyper=s.setup.hyper();
  double risk=hazard(s),heat=urgency(x.heat());
  double[] v=new double[FEATURES.length];
  v[0]=progress(s,a);
  switch(a){
   case "Stitches" -> {
    int stopped=x.n()==1?x.bleed():Math.min(2,x.bleed());
    v[1]=stopped*risk;
    if(x.n()>0)v[0]+=.25;
    if(x.n()==1&&(x.s()>0||tough&&(x.b()>0||x.phase()==1)))v[9]=-2;
    if(known&&x.phase()==0&&x.n()>0)v[9]-=.6;
    if(x.n()>0&&x.sleep()<=2)v[10]=x.n()==1?2:.5;
   }
   case "Clamp" -> v[1]=risk*(x.bleed()>=2?1.3:1);
   case "Transfusion" -> v[2]=reserve(x.blood())*(1+.15*x.bleed());
   case "Sponge" -> v[4]=(x.sight()==2?4:1)*(1+Math.min(.5,s.setup.fail()*5))*(x.n()>=4?.65:1);
   case "Antiseptic" -> v[5]=(x.dirty()/3.0)*(x.n()==0?1.5:.65)*(1+.1*heat)/(s.setup.filthy()?2:1);
   case "Lab Kit" -> {v[3]=.8*heat;if(!known&&!s.legal().contains("Ultrasound"))v[7]=2;}
   case "Antibiotics" -> v[3]=heat*(s.setup.resistant()?.8:1.3);
   case "Ultrasound" -> v[7]=2;
   case "Anesthetic" -> {
    if(x.n()>0)v[6]=x.sleep()<=1?5:x.sleep()<=2?3.5:x.sleep()<=4?1.7:.5;
    else v[6]=x.sleep()==0?1.25:.3;
    if(hyper&&x.n()>0&&x.sleep()<=2)v[6]+=.5;
    if(x.n()==0&&x.dirty()>=2)v[6]-=.3;
   }
   case "Scalpel" -> {
    v[8]=-((x.bleed()+1)*.25*risk+.15*x.n()+Math.max(0,4-x.sleep())*.6+Math.max(0,x.heat()-1030)/30.0);
   }
   case "Pins" -> v[8]=-.25*risk;
   case "Fix it" -> v[0]+=.25;
  }
  if(x.n()>0&&x.sleep()<=2&&!a.equals("Anesthetic")&&!a.equals("Stitches"))v[10]=-2;
  if(x.n()>0&&x.sleep()==1&&a.equals("Stitches")&&x.n()>1)v[10]=-1;
  if(x.bleed()>=2&&x.blood()<55&&!a.equals("Stitches")&&!a.equals("Clamp")&&!a.equals("Transfusion"))v[8]-=.75*risk;
  if(a.equals(baseline))v[11]=1;
  if(a.equals(s.lastAction)&&Set.of("Antiseptic","Lab Kit","Ultrasound","Transfusion","Sponge").contains(a))v[12]=-1;
  return v;
 }
 static String choose(TrainingSimulator s,double[] weights){
  String baseline=RobustTrainer.fixed(s);
  if(weights==null)return baseline;
  var x=s.state().patient();var legal=s.policyLegal();
  if(legal.isEmpty())return "";
  // Hard safety constraints independent of optimized coefficients.
  if(x.sight()==2)return legal.contains("Sponge")?"Sponge":baseline;
  if(x.heart()>0&&legal.contains("Defibrillator"))return "Defibrillator";
  if(x.blood()<=18&&legal.contains("Transfusion"))return "Transfusion";
  if(x.n()>0&&x.sleep()<=1&&legal.contains("Anesthetic"))return "Anesthetic";
  String best="";double top=Double.NEGATIVE_INFINITY;
  for(String a:legal){
   if(!useful(s,a))continue;
   double[] f=features(s,a,baseline);double score=0;
   for(int i=0;i<f.length;i++)score+=weights[i]*f[i];
   if(score>top+1e-9||Math.abs(score-top)<=1e-9&&(a.equals(baseline)||!best.equals(baseline)&&a.compareTo(best)<0)){top=score;best=a;}
  }
  decisions++;
  if(!best.isEmpty())return best;
  if(baseline.equals("Anesthetic")&&!s.canUseAnesthetic()||baseline.equals("Scalpel")&&x.sleep()<=2)return "";
  return baseline;
 }
 static Episode play(Scenario sc,double[] w){
  TrainingSimulator s=new TrainingSimulator(sc.setup,sc.seed,false);
  while(!s.done()){
   String a=choose(s,w);if(a.isEmpty()||!s.policyLegal().contains(a))break;
   s.apply(a);
  }
  simulated++;
  return new Episode(s.won(),s.state().patient().dead(),s.state().turn());
 }
 static List<List<Scenario>> scenarios(int perModel,long seed,boolean v32){
  List<List<Scenario>> all=new ArrayList<>();Random rng=new Random(seed);
  for(int f=0;f<FAMILIES;f++){
   List<Scenario> a=new ArrayList<>();
   for(int i=0;i<perModel;i++){
    int profile=v32?i/29:rng.nextInt(PROFILES);
    int index=i%29+29*profile;
    a.add(new Scenario(RobustTrainer.setup(index,f,rng),rng.nextLong()));
   }all.add(a);
  }return all;
 }
 static Result evaluate(List<List<Scenario>> sc,double[] w){
  int[] wins=new int[3],dead=new int[3],turns=new int[3],incomplete=new int[3];
  for(int f=0;f<3;f++)for(Scenario c:sc.get(f)){Episode e=play(c,w);wins[f]+=e.won?1:0;dead[f]+=e.dead?1:0;turns[f]+=e.turns;incomplete[f]+=e.won||e.dead?0:1;}
  return new Result(wins,dead,turns,incomplete);
 }
 static int sum(int[] a){return Arrays.stream(a).sum();}
 static double score(Result r,int n){
  // Optimize average and worst-family survival. Small efficiency term only.
  return (.65*sum(r.wins)/3.0+.35*Arrays.stream(r.wins).min().orElse(0))/n
   -.025*sum(r.deaths)/(3.0*n)-.00008*sum(r.turns)/(3.0*n);
 }
 static String fmt(Result r,int n){return "wins="+Arrays.toString(r.wins)+"/"+n+" deaths="+Arrays.toString(r.deaths)+" turns="+Arrays.toString(r.turns)+" incomplete="+Arrays.toString(r.incomplete);}
 static double[] mutate(double[] parent,Random r,double spread){
  double[] w=parent.clone();
  for(int i=0;i<w.length;i++)if(r.nextDouble()<.75)w[i]=clamp(Math.max(.1,w[i])*Math.exp(r.nextGaussian()*spread),.025,25);
  return w;
 }
 static void checkSafety(){
  var c=GameKnowledge.identify("brain tumor");var setup=new TrainingSimulator.Setup(c,100,1,0,TrainingSimulator.Parameters.standard());
  var s=new TrainingSimulator(setup,33,true);
  s.state=new TrainingSimulator.State(new HybridSolver.Patient(4,0,0,0,7,986,65,3,1,0,false,1,false),true,0,"fixture");
  if(!choose(s,INITIAL).equals("Defibrillator"))throw new AssertionError("last shock");
  s.state=new TrainingSimulator.State(new HybridSolver.Patient(4,0,0,0,14,986,70,1,0,0,false,0,false),true,0,"fixture");
  if(choose(s,INITIAL).equals("Anesthetic"))throw new AssertionError("near coma");
  s.state=new TrainingSimulator.State(new HybridSolver.Patient(4,0,0,0,1,986,70,1,0,0,false,0,false),true,0,"fixture");
  if(!choose(s,INITIAL).equals("Anesthetic"))throw new AssertionError("waking");
  s.state=new TrainingSimulator.State(new HybridSolver.Patient(0,0,0,0,0,986,100,0,0,0,false,0,false),true,0,"fixture");
  if(choose(s,INITIAL).equals("Scalpel"))throw new AssertionError("awake cut");
 }
 public static void main(String[] args)throws Exception{
  checkSafety();
  File out=new File(args.length>0?args[0]:"generalized-results");out.mkdirs();
  Random rng=new Random(330001);
  var dev=scenarios(DEV_PER_MODEL,330099,false);
  Result devBase=evaluate(dev,null);
  Result devBest=evaluate(dev,INITIAL);double[] best=INITIAL.clone();
  List<double[]> parents=List.of(INITIAL.clone());
  System.out.println("Development baseline: "+fmt(devBase,DEV_PER_MODEL));
  System.out.println("Initial generalized: "+fmt(devBest,DEV_PER_MODEL));
  try(PrintWriter history=new PrintWriter(new File(out,"optimization.csv"))){
   history.println("generation,train_score,dev_score,dev_wins,dev_deaths");
   for(int gen=0;gen<GENERATIONS;gen++){
    var train=scenarios(TRAIN_PER_MODEL,330100L+gen,false);
    List<Evaluated> pop=new ArrayList<>();
    for(int k=0;k<POP;k++){
     double[] w=k==0?best.clone():k==1?INITIAL.clone():mutate(parents.get(rng.nextInt(parents.size())),rng,Math.max(.24,.85-gen*.075));
     pop.add(new Evaluated(w,evaluate(train,w)));
    }
    pop.sort((a,b)->Double.compare(score(b.result,TRAIN_PER_MODEL),score(a.result,TRAIN_PER_MODEL)));
    parents=new ArrayList<>();for(int i=0;i<4;i++)parents.add(pop.get(i).weights);
    for(int i=0;i<3;i++){
     var cand=pop.get(i);Result r=evaluate(dev,cand.weights);
     if(score(r,DEV_PER_MODEL)>score(devBest,DEV_PER_MODEL)){devBest=r;best=cand.weights.clone();}
    }
    String msg="Generation "+(gen+1)+": development "+fmt(devBest,DEV_PER_MODEL)+"; simulated episodes="+simulated;
    System.out.println(msg);
    history.println((gen+1)+","+score(pop.get(0).result,TRAIN_PER_MODEL)+","+score(devBest,DEV_PER_MODEL)+","+sum(devBest.wins)+","+sum(devBest.deaths));history.flush();
   }
  }
  long optimizationEpisodes=simulated;
  try(PrintWriter weights=new PrintWriter(new File(out,"evaluator-weights.csv"))){
   weights.println("feature,weight");for(int i=0;i<FEATURES.length;i++)weights.println(FEATURES[i]+","+best[i]);
  }
  // Reproduce V32 test settings and seeds for directly comparable baseline.
  // This previously reported benchmark is not a new blind dataset. Also
  // test an independent randomly stratified seed not used during tuning.
  boolean promote=true;
  try(PrintWriter p=new PrintWriter(new File(out,"holdout.csv"));PrintWriter summary=new PrintWriter(new File(out,"summary.txt"));PrintWriter byCase=new PrintWriter(new File(out,"diagnoses.csv"))){
   p.println("suite,model,cases,baseline_wins,generalized_wins,baseline_deaths,generalized_deaths,baseline_turns,generalized_turns,paired_gains,paired_losses");
   byCase.println("suite,model,diagnosis,cases,baseline_wins,generalized_wins");
   summary.println("Experimental simulator evaluation. Not real game accuracy or a deployable APK.");
   summary.println("Optimization episodes="+optimizationEpisodes+" features="+FEATURES.length+" generations="+GENERATIONS);
   for(int suite=0;suite<2;suite++){
    String name=suite==0?"v32-reproduction":"fresh-holdout";var test=scenarios(TEST_PER_MODEL,suite==0?329991:339991,suite==0);
    int totalB=0,totalG=0;
    for(int f=0;f<3;f++){
     int bw=0,gw=0,bd=0,gd=0,bt=0,gt=0,gain=0,loss=0;
     int[][] per=new int[29][3];
     for(Scenario c:test.get(f)){
      Episode a=play(c,null),b=play(c,best);
      bw+=a.won?1:0;gw+=b.won?1:0;bd+=a.dead?1:0;gd+=b.dead?1:0;bt+=a.turns;gt+=b.turns;
      if(b.won&&!a.won)gain++;if(a.won&&!b.won)loss++;
      int d=GameKnowledge.CASES.indexOf(c.setup.diagnosis());per[d][0]++;per[d][1]+=a.won?1:0;per[d][2]+=b.won?1:0;
     }
     for(int d=0;d<29;d++)byCase.println(name+","+f+","+GameKnowledge.CASES.get(d).name()+","+per[d][0]+","+per[d][1]+","+per[d][2]);
     p.println(name+","+f+","+TEST_PER_MODEL+","+bw+","+gw+","+bd+","+gd+","+bt+","+gt+","+gain+","+loss);
     String line=name+" model "+f+": baseline "+bw+"/"+TEST_PER_MODEL+" generalized "+gw+"/"+TEST_PER_MODEL+" deaths "+bd+" -> "+gd+" paired "+gain+"/"+loss;
     summary.println(line);System.out.println(line);totalB+=bw;totalG+=gw;
     promote&=gw>=bw&&gd<=bd;
    }
    String line=name+" total "+totalB+" -> "+totalG+" / "+(3*TEST_PER_MODEL);
    summary.println(line);System.out.println(line);promote&=totalG>totalB;
   }
   summary.println("Promotion screen="+promote+"; no live integration.");
   System.out.println("V33 complete optimization episodes="+optimizationEpisodes+" total episodes="+simulated+" promotion screen="+promote);
  }
 }
}