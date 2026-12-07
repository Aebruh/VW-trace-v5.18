package com.gtlive.assistant;
import java.io.*;
import java.util.*;
/** Closed-loop audit of structural actions only. Not a game win-rate estimate:
 * each modeled action succeeds, sedation is maintained, and complications
 * do not occur. Uses the same packaged lookup and policy as live recommendations. */
final class StructuralEfficiencyAudit {
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 static int walk(GameKnowledge.Case c,boolean tough){
  var profile=ReachableTablebase.profile(c,tough);
  var state=new SurgeryTablebase.State(0,c.broken(),c.shattered(),ReachableTablebase.phase(c,profile),false);
  var rules=new HybridSolver.Rules(profile,false,false,false,.02,c,false,false,false);
  var visible=new HashSet<>(Arrays.asList(Engine.TOOLS));
  int start=HybridSolver.TABLE.value(c,profile,state),cost=0,turns=0;
  Map<String,Integer> usage=new TreeMap<>();
  while(!state.goal()&&turns<80){
   var patient=new HybridSolver.Patient(state.n(),state.b(),state.s(),state.phase(),state.sleep()?5:0,986,95,0,0,0,true,0,false);
   var choice=LiveRiskPolicy.solve(patient,rules,visible);
   check(choice!=null,c.name()+" no choice "+state);
   SurgeryTablebase.Edge chosen=null;
   for(var edge:SurgeryTablebase.edges(profile,state))if(edge.action().equals(choice.action())){chosen=edge;break;}
   check(chosen!=null,c.name()+" nonstructural move in calm audit "+choice);
   int before=HybridSolver.TABLE.value(c,profile,state);
   int after=HybridSolver.TABLE.value(c,profile,chosen.next());
   check(chosen.cost()+after==before,c.name()+" unnecessary cost "+choice.action()+" "+state);
   check(choice.explanation().startsWith("Precomputed"),c.name()+" did not use primary table route");
   usage.merge(choice.action(),1,Integer::sum);cost+=chosen.cost();turns++;state=chosen.next();
  }
  check(state.goal()&&cost==start,c.name()+" incomplete or nonoptimal structural route");
  if(c.name().equals("Broken Everything")&&!tough){
   check(usage.getOrDefault("Stitches",0)==2,"Broken Everything stitches "+usage);
   check(usage.getOrDefault("Scalpel",0)==2,"Broken Everything cuts "+usage);
   System.out.println("Broken Everything ideal structural route: "+usage+"; "+turns+" total modeled actions");
  }
  return turns;
 }
 public static void main(String[]args)throws Exception{
  try(InputStream in=new FileInputStream(args[0])){HybridSolver.TABLE.load(in);}
  try(InputStream in=new FileInputStream(args[1])){HybridSolver.TABLE.loadDense(in);}
  int cases=0,turns=0;
  for(var c:GameKnowledge.CASES)if(!c.flu()&&c.broken()>=0&&c.shattered()>=0){
   for(boolean tough:new boolean[]{false,true}){turns+=walk(c,tough);cases++;}
  }
  check(ReachableTablebase.fallback.isEmpty(),"Unexpected generation during structural route audit");
  var r=new HybridSolver.Rules(new SurgeryTablebase.Profile(2,false,false),false,false,false,.02);
  var emergency=new HybridSolver.Patient(1,0,1,2,5,986,15,3,0,0,true,0,false);
  check(LiveRiskPolicy.structuralFastPath(emergency,r,Set.of("Pins","Transfusion"))==null,"Risk shortcut");
  System.out.printf(Locale.ROOT,"Structural efficiency audit: %d complete idealized diagnosis/modifier routes, %d actions, all exact modeled cost, zero excess structural cost%n",cases,turns);
 }
}
