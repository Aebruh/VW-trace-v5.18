package com.gtlive.assistant;
import java.util.*;
/** Bounded Monte Carlo policy improvement: compare full simulated trajectories
 * from every observed legal root move, using shared random draws. The rollout
 * policy is a cheap tablebase-guided one-step stochastic evaluator. This is
 * not exact value iteration; numerical transitions remain surrogate models. */
public final class SurvivalSearch {
 public static final int HORIZON=64,SAMPLES=24;
 record Key(HybridSolver.Patient x,HybridSolver.Rules r,Set<String> visible,boolean unrestricted){}
 record Estimate(String action,int wins,int deaths,int unresolved,double turns,double risk){}
 record Outcome(boolean won,boolean dead,int turns){}
 static final Map<Key,HybridSolver.Choice> CACHE=Collections.synchronizedMap(new LinkedHashMap<Key,HybridSolver.Choice>(1024,.75f,true){
  protected boolean removeEldestEntry(Map.Entry<Key,HybridSolver.Choice> e){return size()>4096;}
 });
 static double failure(HybridSolver.Patient x,HybridSolver.Rules r){return Math.min(.95,r.fail()*(x.sight()==1?5:1));}
 // Common random draws, stratified across low/base/high assumed rates.
 static double factor(int sample){return switch(sample%3){case 0->.75;case 1->1;default->1.25;};}
 static HybridSolver.Patient transition(HybridSolver.Patient x,HybridSolver.Rules r,String action,double u,double v,double event,double factor){
  double f=Math.min(.95,failure(x,r)*factor);
  int outcome=u>=f?0:v<.2?2:1;
  // Independent malady frequency is a stress assumption, not a measured game rate.
  double maladyRate=(r.vicious()?.06:.02)*factor;
  return HybridSolver.step(x,r,action,outcome,event<maladyRate);
 }
 static String policy(HybridSolver.Patient x,HybridSolver.Rules r,Map<HybridSolver.Patient,String> memo){
  String cached=memo.get(x);if(cached!=null)return cached;
  Set<String> a=HybridSolver.options(x,r);
  if(a.isEmpty())return "";
  String best="";double score=Double.POSITIVE_INFINITY;
  for(String tool:a){
   double f=failure(x,r);
   double q=100+8*x.n()+15*x.bleed();
   q+=(1-f)*HybridSolver.terminal(HybridSolver.step(x,r,tool,0),r);
   if(f>0)q+=f*.8*HybridSolver.terminal(HybridSolver.step(x,r,tool,1),r)+f*.2*HybridSolver.terminal(HybridSolver.step(x,r,tool,2),r);
   if(q<score-1e-9||Math.abs(q-score)<1e-9&&tool.compareTo(best)<0){score=q;best=tool;}
  }
  if(memo.size()<30000)memo.put(x,best);
  return best;
 }
 static Outcome rollout(HybridSolver.Patient start,HybridSolver.Rules r,String first,int sample,Map<HybridSolver.Patient,String> memo){
  // Same random stream for every candidate root move.
  Random rng=new Random(270019L+7919L*sample);
  HybridSolver.Patient x=start;
  int t=0;
  while(t<HORIZON&&!x.won()&&!x.dead()){
   String action=t==0?first:policy(x,r,memo);
   if(action.isEmpty())break;
   x=transition(x,r,action,rng.nextDouble(),rng.nextDouble(),rng.nextDouble(),factor(sample));
   t++;
  }
  return new Outcome(x.won(),x.dead(),t);
 }
 static Estimate evaluate(HybridSolver.Patient x,HybridSolver.Rules r,String action,Map<HybridSolver.Patient,String> memo){
  int wins=0,deaths=0,unresolved=0;double turns=0;
  for(int i=0;i<SAMPLES;i++){
   Outcome out=rollout(x,r,action,i,memo);
   if(out.won)wins++;else if(out.dead)deaths++;else unresolved++;
   turns+=out.turns;
  }
  return new Estimate(action,wins,deaths,unresolved,turns/SAMPLES,HybridSolver.cost(x,r,action,2,new HashMap<>()));
 }
 static int compare(Estimate a,Estimate b){
  int c=Integer.compare(b.wins,a.wins);if(c!=0)return c;
  c=Integer.compare(a.deaths,b.deaths);if(c!=0)return c;
  c=Double.compare(a.turns,b.turns);if(c!=0)return c;
  c=Double.compare(a.risk,b.risk);if(c!=0)return c;
  return a.action.compareTo(b.action);
 }
 public static HybridSolver.Choice solve(HybridSolver.Patient x,HybridSolver.Rules r,Set<String> visible){
  Set<String> moves=HybridSolver.options(x,r);if(visible!=null)moves.retainAll(visible);
  if(moves.isEmpty())return null;
  if(moves.size()==1)return new HybridSolver.Choice(moves.iterator().next(),0,"Single verified modeled move");
  Key key=new Key(x,r,visible==null?Set.of():Set.copyOf(visible),visible==null);
  HybridSolver.Choice old=CACHE.get(key);if(old!=null)return old;
  Map<HybridSolver.Patient,String> memo=new HashMap<>();
  List<Estimate> results=new ArrayList<>();
  for(String a:moves)results.add(evaluate(x,r,a,memo));
  results.sort(SurvivalSearch::compare);Estimate best=results.get(0);
  HybridSolver.Choice choice=new HybridSolver.Choice(best.action,best.risk,
   "Survival rollouts "+best.wins+"/"+SAMPLES+" modeled wins; "+moves.size()+" candidates");
  CACHE.put(key,choice);return choice;
 }
 public static void main(String[]args){
  var p=new SurgeryTablebase.Profile(5,false,true);
  var r=new HybridSolver.Rules(p,false,false,false,.12);
  var arrest=new HybridSolver.Patient(5,0,0,1,5,986,70,2,1,0,true,1,false);
  if(!solve(arrest,r,Set.of("Sponge","Defibrillator")).action().equals("Defibrillator"))throw new AssertionError("last turn shock");
  var scar=new HybridSolver.Patient(4,0,0,0,7,986,65,3,1,0,false,0,false);
  var response=solve(scar,r,Set.of("Clamp","Scalpel","Sponge","Transfusion"));
  if(response==null||response.action().equals("Scalpel"))throw new AssertionError("bleeding recovery");
  var truck=new HybridSolver.Patient(1,0,4,2,5,986,95,0,0,0,true,0,false);
  var b=new HybridSolver.Rules(new SurgeryTablebase.Profile(2,false,false),false,false,false,0);
  if(!solve(truck,b,Set.of("Pins","Stitches","Scalpel")).action().equals("Pins"))throw new AssertionError("preserve pin access");
  var closed=new HybridSolver.Patient(0,1,0,2,0,986,95,0,0,0,false,0,false);
  if(!solve(closed,b,Set.of("Splint")).action().equals("Splint"))throw new AssertionError("ordinary splint");
  System.out.println("V27 emergency and structural regressions passed");
  // Paired, independent test streams. Keep baseline and rollout evaluation
  // separate; neither is ground truth for the actual game.
  int n=0,baseWins=0,newWins=0,baseDead=0,newDead=0,baseTurns=0,newTurns=0;
  long started=System.nanoTime();
  for(GameKnowledge.Case c:GameKnowledge.CASES)for(double f:new double[]{0,.12,.20})for(int i=0;i<2;i++){
   boolean tough=i==1;var prof=ReachableTablebase.profile(c,tough);
   var rules=new HybridSolver.Rules(prof,false,c.clues().contains("fast fever"),false,f,c,false,false,false);
   int bcount=Math.max(0,c.broken()),scount=Math.max(0,c.shattered());
   if(c.broken()<0)bcount=2;if(c.shattered()<0)scount=1;
   int bleed=c.clues().contains("rapid bleeding")?3:c.clues().contains("slow bleeding")?1:c.clues().contains("bleeding")?2:0;
   int blood=c.clues().contains("weak pulse")?40:c.clues().contains("steady pulse")?70:95;
   var initial=new HybridSolver.Patient(0,bcount,scount,ReachableTablebase.phase(c,prof),0,c.flu()?1040:990,blood,bleed,c.clues().contains("poor sight")?1:0,c.clues().contains("dirty")?2:0,false,0,false);
   for(int mode=0;mode<2;mode++){
    Random rng=new Random(893123L+n*101L);
    var x=initial;int turns=0;
    for(;turns<HORIZON&&!x.dead()&&!x.won();turns++){
     var choice=mode==0?HybridSolver.solve(x,rules,null):solve(x,rules,null);
     if(choice==null)break;
     x=transition(x,rules,choice.action(),rng.nextDouble(),rng.nextDouble(),rng.nextDouble(),1);
    }
    if(mode==0){if(x.won())baseWins++;if(x.dead())baseDead++;baseTurns+=turns;}
    else{if(x.won())newWins++;if(x.dead())newDead++;newTurns+=turns;}
   }
   n++;
  }
  System.out.printf(Locale.ROOT,"Paired surrogate benchmark: baseline %d/%d wins, %d deaths, %.2f turns; V27 %d/%d wins, %d deaths, %.2f turns; %.2fs%n",baseWins,n,baseDead,(double)baseTurns/n,newWins,n,newDead,(double)newTurns/n,(System.nanoTime()-started)/1e9);
 }
}