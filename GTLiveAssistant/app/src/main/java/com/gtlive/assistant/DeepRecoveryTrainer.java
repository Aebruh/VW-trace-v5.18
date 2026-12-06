package com.gtlive.assistant;
import java.util.*;
import java.io.*;
/** Experimental receding-horizon policy portfolio. Offline simulator ONLY.
 * Every candidate is tested to termination under all three uncalibrated
 * transition families. No fixed diagnosis-specific tool sequence. */
public final class DeepRecoveryTrainer {
 static final double[] V33={2.551706407736471,4.274220943278532,1.9181413464277068,4.778155685132654,.9718470426980549,.175713077634977,6.804476560519327,.9497748896554926,.9020572318472716,2.8991809059049425,.561486824986414,3.557271061948943,.0884506407223103};
 static final double[][] PORTFOLIO={V33,{7,5,5,5,3,.3,7,5,1,5,7,.4,1},{5,8,6,6,3,.4,8,6,1,5,8,.2,1},{9,4,4,5,2,.2,7,6,.4,7,8,.2,1}};
 static final int SAMPLES=4, FAMILIES=3, NORMAL=350, STRESS=120;
 static long simulations,decisions;
 record Outcome(boolean won,boolean dead,int turns){}
 record Score(String action,int[] wins,int[] dead,int[] turns,int repeats){}
 static final class History{
  final Map<String,Integer> attempts=new HashMap<>();
  String key(TrainingSimulator s,String a){
   var x=s.state().patient();
   return a+":"+x.n()+":"+x.b()+":"+x.s()+":"+x.phase()+":"+x.sleep()+":"+x.heat()/5+":"+x.blood()/5+":"+x.bleed()+":"+x.sight()+":"+x.dirty()+":"+x.heart()+":"+x.lab()+":"+s.state().diagnosed();
  }
  int count(TrainingSimulator s,String a){return attempts.getOrDefault(key(s,a),0);}
  void add(TrainingSimulator s,String a){attempts.merge(key(s,a),1,Integer::sum);}
 }
 static String chooseRollout(TrainingSimulator s,int policy){
  return GeneralizedTrainer.choose(s,PORTFOLIO[policy]);
 }
 static List<String> candidates(TrainingSimulator s){
  var x=s.state().patient();var legal=s.policyLegal();
  List<String> a=new ArrayList<>();
  if(x.sight()==2)return legal.contains("Sponge")?List.of("Sponge"):a;
  if(x.heart()>0){
   if(legal.contains("Defibrillator"))a.add("Defibrillator");
   if(x.heart()>1&&x.sight()>0&&legal.contains("Sponge"))a.add("Sponge");
   return a;
  }
  for(String t:legal){
   if(!GeneralizedTrainer.useful(s,t))continue;
   // Closing the last open incision is a legitimate emergency alternative.
   if(t.equals("Scalpel")&&x.sleep()<=2)continue;
   a.add(t);
  }
  if(a.isEmpty()){String b=RobustTrainer.fixed(s);if(!b.isEmpty()&&legal.contains(b)&&!(b.equals("Scalpel")&&x.sleep()<=2))a.add(b);}
  Collections.sort(a);return a;
 }
 static TrainingSimulator fork(TrainingSimulator source,int family,long seed){
  var original=source.setup;var x=source.state().patient();
  Random r=new Random(seed);
  var setup=new TrainingSimulator.Setup(original.diagnosis(),original.skill(),original.buffs(),original.modifiers(),TrainingSimulator.Parameters.family(r,family));
  var s=new TrainingSimulator(setup,r.nextLong(),source.state().diagnosed());
  s.state=source.state();s.lastAction=source.lastAction;
  // Latent state approximation for cross-family rollouts. These bounds are
  // simulator hypotheses, not real server calibration.
  s.feverRate=source.setup.parameters().family()==0?(source.setup.rules().fast()?8:Math.max(0,(x.heat()-1004)/10)):source.feverRate;
  s.visibilityLoad=x.sight()==2?10+r.nextInt(5):x.sight()==1?4+r.nextInt(6):r.nextInt(4);
  s.sanitation=x.dirty()==0?15:x.dirty()==1?0:x.dirty()==2?-2:-5;
  return s;
 }
 static Outcome rollout(TrainingSimulator s,String first,int policy){
  int start=s.state().turn();String a=first;int n=0;
  while(!s.done()){
   if(n++>0)a=chooseRollout(s,policy);
   if(a.isEmpty()||!s.policyLegal().contains(a))break;
   s.apply(a);
  }
  simulations++;
  return new Outcome(s.won(),s.state().patient().dead(),s.state().turn()-start);
 }
 static Score evaluate(TrainingSimulator s,String a,long seed,int repeats){
  int[] wins=new int[FAMILIES],dead=new int[FAMILIES],turns=new int[FAMILIES];
  for(int f=0;f<FAMILIES;f++)for(int k=0;k<SAMPLES;k++){
   Outcome t=rollout(fork(s,f,seed+100003L*f+7919L*k),a,k%PORTFOLIO.length);
   wins[f]+=t.won?1:0;dead[f]+=t.dead?1:0;turns[f]+=t.turns;
  }return new Score(a,wins,dead,turns,repeats);
 }
 static int sum(int[] a){return Arrays.stream(a).sum();}
 static double value(Score s){
  // Worst family gets explicit weight. A small repetition cost discourages
  // cycles without prohibiting repeated necessary tools.
  return sum(s.wins)+1.5*Arrays.stream(s.wins).min().orElse(0)
   -.3*sum(s.dead)-.009*sum(s.turns)-.7*s.repeats;
 }
 static String choose(TrainingSimulator s,History h,long seed){
  List<String> actions=candidates(s);if(actions.isEmpty())return "";
  if(actions.size()==1)return actions.get(0);
  decisions++;String baseline=chooseRollout(s,0);Score best=null;
  for(String a:actions){
   Score t=evaluate(s,a,seed,h.count(s,a));
   if(best==null||value(t)>value(best)+1e-9||Math.abs(value(t)-value(best))<1e-9&&a.equals(baseline))best=t;
  }return best.action;
 }
 static Outcome play(TrainingSimulator.Setup setup,long seed,boolean deep){
  var s=new TrainingSimulator(setup,seed,false);History history=new History();
  while(!s.done()){
   String a=deep?choose(s,history,seed+1000003L*s.state().turn()):chooseRollout(s,0);
   if(a.isEmpty()||!s.policyLegal().contains(a))break;
   history.add(s,a);s.apply(a);
  }
  return new Outcome(s.won(),s.state().patient().dead(),s.state().turn());
 }
 static double lower(int wins,int n){double p=(double)wins/n,z=1.96,d=1+z*z/n;return (p+z*z/(2*n)-z*Math.sqrt(p*(1-p)/n+z*z/(4.0*n*n)))/d;}
 public static void main(String[]args)throws Exception{
  File out=new File(args.length>0?args[0]:"deep-recovery-results");out.mkdirs();
  var c=GameKnowledge.identify("brain tumor");
  if(c==null||c.depth()!=5)throw new AssertionError("brain tumor structural profile");
  Random test=new Random(349991);
  boolean pass=true;
  try(PrintWriter csv=new PrintWriter(new File(out,"brain-tumor.csv"));PrintWriter summary=new PrintWriter(new File(out,"summary.txt"))){
   csv.println("suite,model,cases,baseline_wins,search_wins,baseline_deaths,search_deaths,baseline_incomplete,search_incomplete,search_wilson_lower,baseline_turns,search_turns,paired_gains,paired_losses");
   summary.println("Offline surrogate results only. All cases skill 100; randomized equipment/role profile. Latent state privileged, not real game validation.");
   for(int suite=0;suite<2;suite++){
    String name=suite==0?"normal-max-skill":"modifier-stress";int n=suite==0?NORMAL:STRESS;
    int[] modifiers={1,2,4,8,16,32,3,5,12,17,33};
    for(int f=0;f<FAMILIES;f++){
     int bw=0,sw=0,bd=0,sd=0,bt=0,st=0,gain=0,loss=0;
     for(int i=0;i<n;i++){
      int mod=suite==0?0:modifiers[i%modifiers.length];
      // one permitted halving boost, with/without maximum role bonus
      int buffs=i%2==0?1:3;
      var setup=new TrainingSimulator.Setup(c,100,buffs,mod,TrainingSimulator.Parameters.family(test,f));
      long seed=test.nextLong();
      Outcome a=play(setup,seed,false),b=play(setup,seed,true);
      bw+=a.won?1:0;sw+=b.won?1:0;bd+=a.dead?1:0;sd+=b.dead?1:0;bt+=a.turns;st+=b.turns;
      gain+=b.won&&!a.won?1:0;loss+=a.won&&!b.won?1:0;
      if((i+1)%100==0)System.out.println(name+" model "+f+" completed "+(i+1)+"/"+n+" search wins "+sw+"; rollouts "+simulations);
     }
     double lb=lower(sw,n);
     String line=name+" model "+f+": V33 "+bw+"/"+n+" search "+sw+"/"+n+" deaths "+bd+" -> "+sd+" incomplete "+(n-bw-bd)+" -> "+(n-sw-sd)+" Wilson lower="+lb;
     summary.println(line);summary.flush();System.out.println(line);
     csv.println(name+","+f+","+n+","+bw+","+sw+","+bd+","+sd+","+(n-bw-bd)+","+(n-sw-sd)+","+lb+","+bt+","+st+","+gain+","+loss);csv.flush();
     pass&=lb>=.95&&sw>=bw&&sd<=bd;
    }
   }
   summary.println("Root decisions="+decisions+" rollouts="+simulations+" 95% confidence-bound screen="+pass+"; no live deployment.");
   System.out.println("V34 completed: root decisions="+decisions+" rollouts="+simulations+" 95% confidence-bound screen="+pass);
  }
 }
}