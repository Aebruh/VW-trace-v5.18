package com.gtlive.assistant;
import java.util.*;
import java.io.*;
/** Targeted policy improvement under alternative uncalibrated simulators.
 * Each candidate is compared with the baseline from the same anchor and seed.
 * No diagnosis-specific route, no live deployment, no claimed game win rate. */
public final class RobustTrainer {
 static final int FAMILIES=3,TRIALS=24,MAX_PER_CASE=24;
 record Key(PolicyBook.Key state,boolean justAnesthetic){}
 record Anchor(TrainingSimulator.Setup setup,TrainingSimulator.State state,String last,int fever,int visibility,int sanitation){}
 record Trial(boolean won,boolean dead,int turns){}
 record Candidate(String move,int[] wins,int[] deaths,int[] pairedGain,int[] pairedLoss,int[] turns){}
 record Entry(String baseline,String chosen,Candidate evidence){}
 static final Map<Key,Entry> learned=new HashMap<>();
 static long trajectories=0;
 static Key key(TrainingSimulator s){return new Key(PolicyBook.key(s.state().patient(),s.setup.rules(),s.state().diagnosed()),s.lastAction.equals("Anesthetic"));}
 static TrainingSimulator.Setup setup(int i,int family,Random rng){
  var c=GameKnowledge.CASES.get(i%29);int j=i/29;
  int[] mods={0,1,2,4,8,16,32,3,5,12,17,33};
  int[] skills={100,100,50,0};int[] buffs={3,1,2,0};
  int m=mods[j%mods.length],k=(j/mods.length)%4;
  return new TrainingSimulator.Setup(c,skills[k],buffs[k],m,TrainingSimulator.Parameters.family(rng,family));
 }
 static String fixed(TrainingSimulator s){
  String a=s.baseline();var legal=s.policyLegal();
  if(legal.contains(a)&&!(a.equals("Scalpel")&&s.state().patient().sleep()==0))return a;
  for(String b:List.of("Defibrillator","Sponge","Anesthetic","Transfusion","Stitches","Clamp","Lab Kit","Antibiotics","Ultrasound","Antiseptic","Splint","Pins","Fix it"))if(legal.contains(b))return b;
  return "";
 }
 static List<String> candidates(TrainingSimulator s,String baseline){
  var x=s.state().patient();List<String>a=new ArrayList<>();
  if(baseline.isEmpty())return a;
  a.add(baseline);
  // Forced emergency priorities preserved; explore alternatives elsewhere.
  if(!s.state().diagnosed()||x.heart()>0||x.sight()==2||x.blood()<=18||x.n()>0&&x.sleep()<=2)return a;
  Set<String> legal=s.policyLegal();
  for(String t:legal){
   if(t.equals(baseline)||t.equals("Scalpel")&&x.sleep()<=2)continue;
   if(t.equals("Anesthetic")&&x.n()==0&&x.phase()==2)continue;
   if(t.equals("Transfusion")&&x.blood()>=90)continue;
   if(t.equals("Lab Kit")&&x.heat()<=1004)continue;
   a.add(t);
  }Collections.sort(a);return a;
 }
 static TrainingSimulator clone(Anchor a,int family,long seed){
  Random r=new Random(seed);
  var p=new TrainingSimulator.Setup(a.setup.diagnosis(),a.setup.skill(),a.setup.buffs(),a.setup.modifiers(),TrainingSimulator.Parameters.family(r,family));
  TrainingSimulator s=new TrainingSimulator(p,r.nextLong(),a.state.diagnosed());
  s.state=a.state;s.lastAction=a.last;s.feverRate=a.fever;s.visibilityLoad=a.visibility;s.sanitation=a.sanitation;
  return s;
 }
 static Trial play(TrainingSimulator s,String first,boolean useLearned){
  int start=s.state().turn();boolean initial=true;
  while(!s.done()){
   String a=initial&&first!=null?first:fixed(s);initial=false;
   if(useLearned&&first==null){Entry e=learned.get(key(s));if(e!=null&&e.baseline.equals(a)&&s.policyLegal().contains(e.chosen))a=e.chosen;}
   if(a.isEmpty()||!s.policyLegal().contains(a))break;
   s.apply(a);
  }
  trajectories++;
  return new Trial(s.won(),s.state().patient().dead(),s.state().turn()-start);
 }
 static int total(int[] a){return Arrays.stream(a).sum();}
 static Candidate evaluate(Anchor a,String action,Trial[][] base,long seed){
  int[] wins=new int[3],deaths=new int[3],gain=new int[3],loss=new int[3],turns=new int[3];
  for(int f=0;f<FAMILIES;f++)for(int k=0;k<TRIALS;k++){
   long trialSeed=seed+100003L*f+7919L*k;Trial v=play(clone(a,f,trialSeed),action,false);Trial b=base[f][k];
   if(v.won)wins[f]++;if(v.dead)deaths[f]++;if(v.won&&!b.won)gain[f]++;if(!v.won&&b.won)loss[f]++;turns[f]+=v.turns;
  }return new Candidate(action,wins,deaths,gain,loss,turns);
 }
 static boolean qualifies(Candidate c,int[] bw,int[] bd){
  // Screening criterion, not statistical proof; holdout handles selection bias.
  for(int f=0;f<3;f++)if(c.wins[f]<bw[f]||c.deaths[f]>bd[f])return false;
  return total(c.pairedGain)-total(c.pairedLoss)>=4;
 }
 static void learn(Anchor a,long seed){
  TrainingSimulator s=clone(a,0,seed);String baseline=fixed(s);List<String> moves=candidates(s,baseline);if(moves.size()<2)return;
  Trial[][] b=new Trial[3][TRIALS];int[] bw=new int[3],bd=new int[3];
  for(int f=0;f<3;f++)for(int k=0;k<TRIALS;k++){
   b[f][k]=play(clone(a,f,seed+100003L*f+7919L*k),baseline,false);
   if(b[f][k].won)bw[f]++;if(b[f][k].dead)bd[f]++;
  }
  Candidate best=null;
  for(String move:moves)if(!move.equals(baseline)){
   Candidate c=evaluate(a,move,b,seed);
   if(qualifies(c,bw,bd)&&(best==null||total(c.wins)>total(best.wins)||total(c.wins)==total(best.wins)&&total(c.turns)<total(best.turns)))best=c;
  }
  if(best!=null)learned.put(key(s),new Entry(baseline,best.move,best));
 }
 static Anchor snapshot(TrainingSimulator s){
  return new Anchor(s.setup,s.state(),s.lastAction,s.feverRate,s.visibilityLoad,s.sanitation);
 }
 static String quote(Object x){return "\""+x.toString().replace("\"","\"\"")+"\"";}
 public static void main(String[] args)throws Exception{
  File out=new File(args.length>0?args[0]:"training-results");out.mkdirs();
  Map<Key,Anchor> anchors=new LinkedHashMap<>();int[] counts=new int[29];Random rng=new Random(320011);
  // Collect actual reachable simulator positions, not Cartesian state combinations.
  for(int i=0;i<3480;i++){
   int d=i%29;var s=new TrainingSimulator(setup(i,i%3,rng),rng.nextLong(),false);
   while(!s.done()){
    String a=fixed(s);if(a.isEmpty())break;
    if(counts[d]<MAX_PER_CASE&&candidates(s,a).size()>1&&!anchors.containsKey(key(s))){
     anchors.put(key(s),snapshot(s));counts[d]++;
    }s.apply(a);
   }
  }
  System.out.println("Reachable training anchors: "+anchors.size()+" across "+Arrays.stream(counts).filter(x->x>0).count()+" diagnoses; "+TRIALS+" rollouts per action per model");
  int index=0;
  for(Anchor a:anchors.values()){
   learn(a,320101L+1000003L*index++);
   if(index%100==0)System.out.println("Anchors evaluated "+index+"; retained improvements "+learned.size()+"; trajectories "+trajectories);
  }
  long trainingRollouts=trajectories;
  try(PrintWriter p=new PrintWriter(new File(out,"targeted-policy.csv"))){
   p.println("state_key,baseline,chosen,wins_by_family,deaths_by_family,paired_gains,paired_losses");
   for(var e:learned.entrySet()){Entry v=e.getValue();p.println(quote(e.getKey())+","+v.baseline+","+v.chosen+","+quote(Arrays.toString(v.evidence.wins))+","+quote(Arrays.toString(v.evidence.deaths))+","+quote(Arrays.toString(v.evidence.pairedGain))+","+quote(Arrays.toString(v.evidence.pairedLoss)));}
  }
  // Independent episode seed; pair the scenario and RNG seed for both policies.
  // Case settings are identical for each pair. Held-out cases are never fitted.
  Random test=new Random(329991);boolean accept=true;int combinedBase=0,combinedLearned=0;
  try(PrintWriter p=new PrintWriter(new File(out,"holdout.csv"));PrintWriter summary=new PrintWriter(new File(out,"summary.txt"))){
   p.println("model,cases,baseline_wins,learned_wins,baseline_deaths,learned_deaths,baseline_turns,learned_turns,paired_gains,paired_losses");
   summary.println("Experimental surrogate results; not live-game accuracy.");
   summary.println("Anchors="+anchors.size()+" retained="+learned.size()+" training trajectories="+trainingRollouts);
   for(int f=0;f<3;f++){
    int n=1392,bw=0,lw=0,bd=0,ld=0,bt=0,lt=0,g=0,l=0;
    for(int i=0;i<n;i++){
     var psetup=setup(i,f,test);long seed=test.nextLong();
     Trial a=play(new TrainingSimulator(psetup,seed,false),null,false),b=play(new TrainingSimulator(psetup,seed,false),null,true);
     bw+=a.won?1:0;lw+=b.won?1:0;bd+=a.dead?1:0;ld+=b.dead?1:0;bt+=a.turns;lt+=b.turns;
     if(b.won&&!a.won)g++;if(a.won&&!b.won)l++;
    }
    p.println(f+","+n+","+bw+","+lw+","+bd+","+ld+","+bt+","+lt+","+g+","+l);
    String line="Model "+f+": baseline "+bw+"/"+n+" learned "+lw+"/"+n+" deaths "+bd+" -> "+ld+" discordant "+g+"/"+l;
    summary.println(line);System.out.println(line);
    combinedBase+=bw;combinedLearned+=lw;accept&=lw>=bw&&ld<=bd;
   }
   accept&=combinedLearned>combinedBase;
   summary.println("Experimental promotion screen="+accept+" (live deployment prohibited until real-game validation)");
   System.out.println("Training complete: "+trainingRollouts+" trajectories; learned states="+learned.size()+"; holdout "+combinedBase+" -> "+combinedLearned+"; promotion screen="+accept);
  }
 }
}