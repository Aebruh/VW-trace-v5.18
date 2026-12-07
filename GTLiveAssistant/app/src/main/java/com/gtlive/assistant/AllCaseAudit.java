package com.gtlive.assistant;
import java.io.*;
import java.util.*;
/** Independent per-diagnosis audit. Numeric estimates and simulator transitions
 * are hypotheses, not server calibration. Does not exercise Android OCR. */
final class AllCaseAudit {
 static String frame(GameKnowledge.Case c,String status,int n,int b,int s,String extra,String tools){
  return "Train-E\nDiagnosis: "+c.name()+"\nPulse: Strong Status: "+status+"\nTemp: 98.6 Operation site: Clean\nIncisions: "+n+"\nBones: "+b+" broken, "+s+" shattered\n"+extra+"\n"+tools+"\nGive up!";
 }
 static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 static void invariants(GameKnowledge.Case c){
  String tools="Anesthetic Scalpel Stitches Sponge Lab Kit Antiseptic Ultrasound Transfusion";
  int b=Math.max(0,c.broken()),s=Math.max(0,c.shattered());
  for(String status:List.of("Awake","Coming to","Near coma","Unconscious")){
   var advice=new StableAdvice();
   String raw=frame(c,status,0,b,s,"",tools);
   String action=advice.nextAuto(raw,false);
   if(status.equals("Awake")||status.equals("Coming to"))
    check(!action.equals("Scalpel")&&!action.equals("Find Scalpel"),c.name()+" cut without sedation: "+action);
   if(status.equals("Near coma")||status.equals("Unconscious"))
    check(!action.equals("Anesthetic")&&!action.equals("Find Anesthetic"),c.name()+" dose without established history: "+action);
   check(!action.equals("Stitches")&&!action.equals("Find Stitches"),c.name()+" stitch without incision or bleeding");
   check(!action.equals("Defibrillator")&&!action.equals("Find Defibrillator"),c.name()+" shock without arrest");
   check(!action.equals("Pins")&&!action.equals("Find Pins"),c.name()+" pins without access");
   if(b==0)check(!action.equals("Splint")&&!action.equals("Find Splint"),c.name()+" splint without broken bone");
   String bad=raw.replace("Incisions: 0","Incisions: 175");
   check(advice.nextAuto(bad,false).equals("Reading incisions"),c.name()+" malformed incision reading");
  }
 }
 public static void main(String[] args)throws Exception{
  try(InputStream in=new FileInputStream(args[0])){HybridSolver.TABLE.load(in);}
  try(InputStream in=new FileInputStream(args[1])){HybridSolver.TABLE.loadDense(in);}
  for(var c:GameKnowledge.CASES)invariants(c);
  System.out.println("All 29 diagnoses passed 116 synthetic recommendation-state invariant fixtures");
  Random random=new Random(831729L);boolean target=true;int total=0,wins=0;
  // Equal samples per case and family; no overall score can conceal a weak diagnosis.
  for(var c:GameKnowledge.CASES){
   var trials=new PatternPolicyTrainer.Scenario[600];
   for(int i=0;i<trials.length;i++){
    int family=i%3,mod=i/3%10<4?1<<(i/3%6):0;
    var setup=new TrainingSimulator.Setup(c,100,3,mod,TrainingSimulator.Parameters.family(random,family));
    trials[i]=new PatternPolicyTrainer.Scenario(setup,random.nextLong(),family,c.name().equals("Brain Tumor"));
   }
   var r=PatternPolicyTrainer.evaluate(trials,PatternPolicy.WEIGHTS);
   int w=Arrays.stream(r.wins()).sum();total+=trials.length;wins+=w;
   boolean pass=true;for(int f=0;f<3;f++)pass&=r.rate(f)>=.95;
   target&=pass;
   System.out.printf(Locale.ROOT,"ALLCASE %s: %d/%d (%.2f%%); families %d/%d %d/%d %d/%d; deaths %d incomplete %d; target %s%n",c.name(),w,trials.length,100.0*w/trials.length,r.wins()[0],r.n()[0],r.wins()[1],r.n()[1],r.wins()[2],r.n()[2],r.dead(),r.incomplete(),pass?"PASS":"FAIL");
  }
  System.out.printf(Locale.ROOT,"ALLCASE total %d/%d; per-diagnosis per-family 95%% target=%s. Numeric surrogate only; not full live-policy validation.%n",wins,total,target);
 }
}
