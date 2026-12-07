package com.gtlive.assistant;
import java.io.*;
import java.util.*;
/** Tests the current numeric policy under independently parameterized
 * surrogate transitions; deliberately bypasses OCR and Android. */
final class LivePolicyStressAudit {
 public static void main(String[]args)throws Exception{
  try(InputStream in=new FileInputStream(args[0])){HybridSolver.TABLE.load(in);}
  try(InputStream in=new FileInputStream(args[1])){HybridSolver.TABLE.loadDense(in);}
  Random random=new Random(20261207);
  for(int family=0;family<3;family++){
   int wins=0,deaths=0,incomplete=0,turns=0,trials=0,brainWins=0,brainTrials=0;
   for(var diagnosis:GameKnowledge.CASES)for(int i=0;i<12;i++){
    int modifiers=i<6?0:1<<(i-6);
    var setup=new TrainingSimulator.Setup(diagnosis,100,3,modifiers,TrainingSimulator.Parameters.family(random,family));
    var sim=new TrainingSimulator(setup,random.nextLong(),true);
    int k=0;
    for(;k<80&&!sim.done();k++){
     var patient=sim.state().patient();var legal=sim.policyLegal();
     String action="";
     if(patient.heart()>0&&legal.contains("Defibrillator"))action="Defibrillator";
     else if(diagnosis.flu()&&!patient.lab()&&legal.contains("Lab Kit"))action="Lab Kit";
     else {
      var choice=LiveRiskPolicy.solve(patient,setup.rules(),legal);
      if(choice!=null)action=choice.action();
     }
     if(action.isEmpty()||!legal.contains(action))break;
     sim.apply(action);
    }
    trials++;turns+=k;if(sim.won())wins++;else if(sim.state().patient().dead())deaths++;else incomplete++;
    if(diagnosis.name().equals("Brain Tumor")){brainTrials++;if(sim.won())brainWins++;}
   }
   System.out.printf(Locale.ROOT,"Current numeric policy stress family %d: %d/%d wins (%.2f%%), %d dead, %d incomplete, %.2f mean turns, Brain Tumor %d/%d%n",family,wins,trials,100.0*wins/trials,deaths,incomplete,(double)turns/trials,brainWins,brainTrials);
  }
  System.out.println("Uncalibrated surrogate results only; not live success rates or a complete closed-loop test.");
 }
}
