package com.gtlive.assistant;
import java.util.*;
/** Exact lightweight policy evaluated in the 300,000-episode campaign.
 * No search or rollouts. Inputs are the production observed-state estimates. */
final class PatternPolicy {
 static final String ID="pattern_300k";
 static final double[] WEIGHTS={2.201722210318201,5.645046397883434,0.8964767092207439,8.012719656625881,1.1174031856918003,0.1855318726466026,9.741691068756289,0.8556821740506882,3.4554115173294746,2.189581090792776,0.9413022798726649,2.8716952938607103,0.03960314737245672};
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
  // When an observed bone objective is accessible and the patient is calm,
  // finish pinning before closing even a surplus incision. Closing first
  // can require re-opening and wastes anesthesia and recovery turns.
  if(x.s()>0&&x.n()>=r.profile().gate()&&x.sleep()>2&&
     x.blood()>=90&&x.bleed()==0&&x.sight()==0&&x.heat()<=1004&&
     !r.fast()&&!r.hyper()&&(!r.profile().button()||x.phase()!=0||x.n()>=r.profile().required())&&
     a.contains("Pins"))return "Pins";
  String route=structural(x,r,a);
  String best="";double max=Double.NEGATIVE_INFINITY;
  for(String tool:a){double score=LiveRiskPolicy.score(x,r,tool,route,weights);
   if(score>max+1e-9||Math.abs(score-max)<1e-9&&tool.compareTo(best)<0){max=score;best=tool;}}
  return best;
 }

 static HybridSolver.Choice recommend(HybridSolver.Patient x,HybridSolver.Rules r,Set<String> available){
  String a=choose(x,r,available,WEIGHTS);
  return a.isEmpty()?null:new HybridSolver.Choice(a,0,"Pattern 300k trained policy");
 }
}
