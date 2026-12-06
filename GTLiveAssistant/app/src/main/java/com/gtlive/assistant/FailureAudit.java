package com.gtlive.assistant;
import java.io.*;
import java.util.*;
/** Offline diagnostic replay of the exact V34 test seeds. No policy or simulator changes. */
public final class FailureAudit {
 static String clean(Object v){return String.valueOf(v).replace("\t"," ").replace("\n"," ").replace("\r"," ");}
 record Result(boolean won, boolean dead, int turns, String terminal, int lockTurn, int blockedHeartTurn, int firstLowBlood, int firstFailedTool, String lastAction, String history){}
 static Result play(TrainingSimulator.Setup setup,long seed,boolean deep){
  var s=new TrainingSimulator(setup,seed,false);
  var h=new DeepRecoveryTrainer.History();
  var tail=new ArrayDeque<String>();
  int lock=-1,blocked=-1,low=-1,fail=-1;String last="",terminal="";
  while(!s.done()){
   var x=s.state().patient();int t=s.state().turn();
   if(lock<0&&x.n()>0&&x.sleep()==0&&x.sight()==2&&s.policyLegal().equals(Set.of("Sponge")))lock=t;
   if(blocked<0&&x.heart()>0&&!s.policyLegal().contains("Defibrillator"))blocked=t;
   if(low<0&&x.blood()<=20)low=t;
   String a=deep?DeepRecoveryTrainer.choose(s,h,seed+1000003L*t):DeepRecoveryTrainer.chooseRollout(s,0);
   if(a.isEmpty()||!s.policyLegal().contains(a)){terminal="no-policy-action";break;}
   h.add(s,a);last=a;s.apply(a);var y=s.state().patient();
   if(fail<0&&s.state().feedback().contains("skill failure"))fail=t+1;
   tail.addLast(t+":"+a+":"+clean(s.state().feedback())+":n="+x.n()+">"+y.n()+":sleep="+x.sleep()+">"+y.sleep()+":blood="+x.blood()+">"+y.blood()+":bleed="+x.bleed()+">"+y.bleed()+":sight="+x.sight()+">"+y.sight()+":heart="+x.heart()+">"+y.heart()+":heat="+x.heat()+">"+y.heat());
   if(tail.size()>12)tail.removeFirst();
  }
  var x=s.state().patient();
  if(s.won())terminal="win";
  else if(x.dead()){
   var reasons=new ArrayList<String>();
   if(x.blood()<=0)reasons.add("blood");
   if(x.heat()>1100)reasons.add("fever");
   if(x.n()>12||x.b()>24||x.s()>16)reasons.add("structural-limit");
   // Heart expiry, overdose, awake scalpel are possible when no numeric threshold is exposed.
   if(reasons.isEmpty())reasons.add("other-death-inspect-trace");
   terminal=String.join("+",reasons);
  }else if(terminal.isEmpty())terminal="turn-limit";
  return new Result(s.won(),x.dead(),s.state().turn(),terminal,lock,blocked,low,fail,last,String.join(" | ",tail));
 }
 public static void main(String[] args)throws Exception{
  File out=new File(args.length>0?args[0]:"failure-audit");out.mkdirs();
  var c=GameKnowledge.identify("brain tumor");Random test=new Random(349991);
  int[] mods={1,2,4,8,16,32,3,5,12,17,33};
  int cap=args.length>1?Integer.parseInt(args[1]):Integer.MAX_VALUE;
  try(PrintWriter traces=new PrintWriter(new File(out,"failed-traces.tsv"));PrintWriter all=new PrintWriter(new File(out,"all-cases.tsv"));PrintWriter summary=new PrintWriter(new File(out,"summary.tsv"))){
   String header="suite\tfamily\tcase\tseed\tbuffs\tmodifier\tpolicy\twon\tdead\tturns\tterminal\tawake_lock_turn\tblocked_heart_turn\tlow_blood_turn\tfirst_skill_failure\tlast_action";
   all.println(header);traces.println(header+"\tlast_12_transitions");
   summary.println("suite\tfamily\tpolicy\tcases\twins\tdeaths\tincomplete\tfailed_with_awake_lock\tfailed_with_blocked_heart\tfailed_with_low_blood\tterminal_counts");
   for(int suite=0;suite<2;suite++)for(int f=0;f<3;f++){
    int n=suite==0?350:120;String name=suite==0?"normal":"modifier";
    int[][] stats=new int[2][7];
    List<Map<String,Integer>> counts=List.of(new TreeMap<>(),new TreeMap<>());
    for(int i=0;i<n;i++){
     int mod=suite==0?0:mods[i%mods.length],buffs=i%2==0?1:3;
     var setup=new TrainingSimulator.Setup(c,100,buffs,mod,TrainingSimulator.Parameters.family(test,f));
     long seed=test.nextLong();if(i>=cap)continue;
     for(int p=0;p<2;p++){
      Result r=play(setup,seed,p==1);String policy=p==0?"V33":"V34";
      int[] st=stats[p];st[0]++;if(r.won)st[1]++;if(r.dead)st[2]++;
      if(!r.won&&!r.dead)st[3]++;
      if(!r.won&&r.lockTurn>=0)st[4]++;
      if(!r.won&&r.blockedHeartTurn>=0)st[5]++;
      if(!r.won&&r.firstLowBlood>=0)st[6]++;
      counts.get(p).merge(r.terminal,1,Integer::sum);
      String row=String.join("\t",name,""+f,""+i,""+seed,""+buffs,""+mod,policy,""+r.won,""+r.dead,""+r.turns,r.terminal,""+r.lockTurn,""+r.blockedHeartTurn,""+r.firstLowBlood,""+r.firstFailedTool,r.lastAction);
      all.println(row);if(!r.won)traces.println(row+"\t"+r.history);
     }
    }
    for(int p=0;p<2;p++){
     int[] st=stats[p];String row=name+"\t"+f+"\t"+(p==0?"V33":"V34")+"\t"+String.join("\t",Arrays.stream(st).mapToObj(Integer::toString).toArray(String[]::new))+"\t"+counts.get(p);
     summary.println(row);System.out.println(row);
    }all.flush();traces.flush();summary.flush();
   }
  }
 }
}
