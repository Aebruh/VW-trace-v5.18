package com.gtlive.assistant;
import java.util.*;
/** Live adaptation of V33 generalized feature weights.
 * Inputs are the existing OCR-derived Patient estimates, not simulator internals.
 * No V36 rollout model is assumed calibrated; structural access is protected
 * before scoring. The separate LiveStateGuard also covers partial observations. */
final class LiveRiskPolicy {
 static final double[] W=DeepRecoveryTrainer.V33.clone();
 static double reserve(int blood){return Math.max(0,90-blood)/35.0+Math.pow(Math.max(0,50-blood)/25.0,2);}
 static double urgency(int heat){return .3+Math.max(0,heat-1004)/15.0+Math.pow(Math.max(0,heat-1040)/20.0,2);}
 static double progress(HybridSolver.Patient x,HybridSolver.Rules r,String a){
  if(!HybridSolver.STRUCT.contains(a)||a.equals("Anesthetic"))return 0;
  int old=HybridSolver.TABLE.value(r.diagnosis(),r.profile(),x.structural());
  for(var e:SurgeryTablebase.edges(r.profile(),x.structural()))if(e.action().equals(a)){
   int v=HybridSolver.TABLE.value(r.diagnosis(),r.profile(),e.next());
   if(v>=SurgeryTablebase.INF)return -2;
   if(old>=SurgeryTablebase.INF)return 1;
   return Math.max(-3,Math.min(3,(old-v)/100.0));
  }
  return a.equals("Stitches")&&x.n()>0?-.8:0;
 }
 static double score(HybridSolver.Patient x,HybridSolver.Rules r,String a,String baseline){return score(x,r,a,baseline,W);}
 static double score(HybridSolver.Patient x,HybridSolver.Rules r,String a,String baseline,double[] weights){
  double risk=(1+reserve(x.blood()))*(r.hemophiliac()?1.8:1),heat=urgency(x.heat());
  double[] v=new double[weights.length];v[0]=progress(x,r,a);
  switch(a){
   case "Stitches" -> {
    v[1]=(x.n()==1?x.bleed():Math.min(2,x.bleed()))*risk;
    if(x.n()>0)v[0]+=.25;
    if(x.n()==1&&(x.s()>0||r.profile().gate()>1&&(x.b()>0||x.phase()==1)))v[9]=-2;
    if(x.phase()==0&&x.n()>0)v[9]-=.6;
    if(x.n()>0&&x.sleep()<=2)v[10]=x.n()==1?2:.5;
   }
   case "Clamp" -> v[1]=risk*(x.bleed()>=2?1.3:1);
   case "Transfusion" -> v[2]=reserve(x.blood())*(1+.15*x.bleed());
   case "Sponge" -> v[4]=(x.sight()==2?4:1)*(1+Math.min(.5,r.fail()*5))*(x.n()>=4?.65:1);
   case "Antiseptic" -> v[5]=(x.dirty()/3.0)*(x.n()==0?1.5:.65)*(1+.1*heat)/(r.filthy()?2:1);
   case "Lab Kit" -> v[3]=.8*heat;
   case "Antibiotics" -> v[3]=heat*(r.resistant()?.8:1.3);
   case "Anesthetic" -> {
    v[6]=x.n()>0?(x.sleep()<=1?5:x.sleep()<=2?3.5:x.sleep()<=4?1.7:.5):(x.sleep()==0?1.25:.3);
    if(r.hyper()&&x.n()>0&&x.sleep()<=2)v[6]+=.5;
    if(x.n()==0&&x.dirty()>=2)v[6]-=.3;
   }
   case "Scalpel" -> v[8]=-((x.bleed()+1)*.25*risk+.15*x.n()+Math.max(0,4-x.sleep())*.6+Math.max(0,x.heat()-1030)/30.0);
   case "Pins" -> v[8]=-.25*risk;
   case "Fix it" -> v[0]+=.25;
  }
  if(x.n()>0&&x.sleep()<=2&&!a.equals("Anesthetic")&&!a.equals("Stitches"))v[10]=-2;
  if(x.n()>0&&x.sleep()==1&&a.equals("Stitches")&&x.n()>1)v[10]=-1;
  if(x.bleed()>=2&&x.blood()<55&&!Set.of("Stitches","Clamp","Transfusion").contains(a))v[8]-=.75*risk;
  if(a.equals(baseline))v[11]=1;
  double sum=0;for(int i=0;i<weights.length;i++)sum+=weights[i]*v[i];
  return sum;
 }
 /** Calm, fully modeled states use the table directly. Do not use this
  * shortcut to infer safety from uncertain or high-risk observations. */
 static HybridSolver.Choice structuralFastPath(HybridSolver.Patient x,HybridSolver.Rules r,Set<String> permitted){
  if(x.dead()||x.heart()!=0||x.bleed()!=0||x.sight()!=0||x.dirty()>0||x.blood()<90||
     x.heat()>1004||r.fast()||r.hyper()||r.hemophiliac()||r.filthy()||r.vicious()||
     (x.n()>0&&x.sleep()<=3)||r.fail()>.05)return null;
  var state=x.structural();
  int current=HybridSolver.TABLE.value(r.diagnosis(),r.profile(),state);
  if(current>=SurgeryTablebase.INF||current==0)return null;
  SurgeryTablebase.Edge best=null;int bestCost=SurgeryTablebase.INF;
  for(var edge:SurgeryTablebase.edges(r.profile(),state)){
   if(!permitted.contains(edge.action()))continue;
   int remaining=HybridSolver.TABLE.value(r.diagnosis(),r.profile(),edge.next());
   if(remaining>=current||remaining>=SurgeryTablebase.INF)continue;
   int total=edge.cost()+remaining;
   if(total<bestCost||(total==bestCost&&best!=null&&edge.action().compareTo(best.action())<0)){best=edge;bestCost=total;}
  }
  // A missing optimal action is a perception issue, not permission to take
  // a longer structural route. Let the ordinary evaluator handle that state.
  if(best==null||bestCost!=current)return null;
  return new HybridSolver.Choice(best.action(),bestCost,"Precomputed structural route (calm state)");
 }
 static HybridSolver.Choice solve(HybridSolver.Patient x,HybridSolver.Rules r,Set<String> visible){
  Set<String> moves=HybridSolver.options(x,r);moves.retainAll(visible);
  int gate=r.profile().gate();
  if(x.s()>0&&x.n()<=gate&&x.n()>0)moves.remove("Stitches");
  if(gate>1&&x.b()>0&&x.n()<=gate&&x.n()>0)moves.remove("Stitches");
  if(x.bleed()==0&&x.n()==0)moves.remove("Stitches");
  if(x.blood()>=90)moves.remove("Transfusion");
  if(x.sleep()<=2)moves.remove("Scalpel");
  if(x.s()==0)moves.remove("Pins");
  if(x.b()==0)moves.remove("Splint");
  if(moves.isEmpty())return null;
  var fast=structuralFastPath(x,r,moves);if(fast!=null)return fast;
  var ref=HybridSolver.solve(x,r,moves);String baseline=ref==null?"":ref.action();
  String best="";double max=Double.NEGATIVE_INFINITY;
  for(String a:new TreeSet<>(moves)){
   double value=score(x,r,a,baseline);
   if(value>max+1e-9){max=value;best=a;}
  }
  return new HybridSolver.Choice(best,-max,"V38 live V33-weighted evaluator; "+moves.size()+" observed candidates");
 }
 public static void main(String[]args){
  var c=GameKnowledge.identify("Broken Everything");
  var r=new HybridSolver.Rules(new SurgeryTablebase.Profile(2,false,false),false,false,false,.02,c,false,false,false);
  var x=new HybridSolver.Patient(1,0,2,2,5,986,95,0,0,0,true,0,false);
  var choice=solve(x,r,Set.of("Pins","Stitches","Scalpel"));
  if(choice==null||!choice.action().equals("Pins"))throw new AssertionError("preserve last access "+choice);
  var y=new HybridSolver.Patient(1,1,0,2,5,986,95,0,0,0,true,0,false);
  choice=solve(y,r,Set.of("Stitches","Splint"));
  if(choice==null||!Set.of("Stitches","Splint").contains(choice.action()))throw new AssertionError("finish ordinary bone repair");
  var closed=new HybridSolver.Patient(0,1,0,2,0,986,95,0,0,0,true,0,false);
  choice=solve(closed,r,Set.of("Splint","Stitches","Scalpel"));
  if(choice==null||!choice.action().equals("Splint"))throw new AssertionError("no unnecessary incision "+choice);
  System.out.println("Three live weighted policy structural checks passed");
 }
}
