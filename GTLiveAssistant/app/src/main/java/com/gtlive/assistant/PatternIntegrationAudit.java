package com.gtlive.assistant;
import java.io.*;
import java.util.*;
/** Verifies integration on new seeds. Not a real-game or OCR benchmark. */
final class PatternIntegrationAudit {
 public static void main(String[]args)throws Exception{
  try(InputStream in=new FileInputStream(args[0])){HybridSolver.TABLE.load(in);}
  try(InputStream in=new FileInputStream(args[1])){HybridSolver.TABLE.loadDense(in);}
  var cases=PatternPolicyTrainer.suite(10000,372009147L);
  var base=PatternPolicyTrainer.evaluate(cases,null);
  var trained=PatternPolicyTrainer.evaluate(cases,PatternPolicy.WEIGHTS);
  int wins=Arrays.stream(trained.wins()).sum(),old=Arrays.stream(base.wins()).sum();
  System.out.printf(Locale.ROOT,"Integrated pattern audit: current %d/10000, trained %d/10000, deaths %d -> %d, incomplete %d -> %d, mean turns %.3f -> %.3f, numeric decision %.3f -> %.3f us%n",old,wins,base.dead(),trained.dead(),base.incomplete(),trained.incomplete(),base.turns()/10000.0,trained.turns()/10000.0,base.nanos()/1000.0/base.decisions(),trained.nanos()/1000.0/trained.decisions());
  for(int f=0;f<3;f++)System.out.printf(Locale.ROOT,"Integrated family %d: %d/%d wins, Brain Tumor %d/%d%n",f,trained.wins()[f],trained.n()[f],trained.brainWins()[f],trained.brainN()[f]);
  String raw="Surg-E\nDiagnosis: Broken Everything\nPulse: Strong Status: Unconscious\nTemp: 98.6 Operation site: Clean\nIncisions: 2\nBones: 0 broken, 4 shattered\nAnesthetic Stitches Pins Splint Scalpel Sponge\nGive up!";
  var advice=new StableAdvice();
  if(!advice.nextAuto(raw,false).equals("Pins"))throw new AssertionError("must preserve pin access");
  if(!advice.reason().contains("Pattern 300k"))throw new AssertionError("native planner is not using integrated policy: "+advice.reason());
  if(advice.nextAuto(raw.replace("Incisions: 2","Incisions: 175"),false).equals("Pins"))throw new AssertionError("invalid reading escaped guard");
  System.out.println("Integrated pattern route and invalid observation checks passed. Simulator results do not validate Android recognition or speed.");
 }
}
