package com.gtlive.assistant;
import java.util.*;
import static com.gtlive.assistant.ExpertSolverV1.*;
/** Hand-authored structured practice fixtures, not a win-rate benchmark. */
public final class ExpertSolverV1Audit {
 static final Set<String> TOOLS=new LinkedHashSet<>();
 static {for(var t:GameKnowledge.TOOLS)TOOLS.add(t.name());}
 static int assertions=0;
 static void check(boolean ok,String label){assertions++;if(!ok)throw new AssertionError(label);}
 static State state(GameKnowledge.Case c,Status status,int n,int b,int s,boolean tough,boolean hyper,boolean lab,boolean clean,Objective objective,boolean reached,int upper,boolean lastDose){
  return new State(c,status,Pulse.STRONG,Bleeding.NONE,Sight.CLEAR,Temperature.NORMAL,n,b,s,tough,hyper,false,lab,clean,objective,reached,upper,lastDose,TOOLS);
 }
 static void expect(State x,String tool){Decision d=choose(x);check(d.tool().equals(tool),tool+" expected, got "+d.tool()+" "+d.rule());}
 public static void main(String[] args){
  for(var c:GameKnowledge.CASES){
   int b=Math.max(0,c.broken()),s=Math.max(0,c.shattered());
   Objective o=c.fix()?Objective.NOT_OPEN:Objective.DONE;
   for(boolean tough:new boolean[]{false,true}){
    var awake=state(c,Status.AWAKE,0,b,s,tough,false,true,true,o,c.depth()==0,-1,false);
    var d=choose(awake);
    check(d.rejected().containsKey("Scalpel"),c.name()+" awake cut");
    check(d.rejected().containsKey("Pins"),c.name()+" pins without access");
    check(d.rejected().containsKey("Stitches"),c.name()+" stitch intact");
    check(d.rejected().containsKey("Defibrillator"),c.name()+" shock without arrest");
    var sleeping=state(c,Status.ASLEEP,0,b,s,tough,false,true,true,o,c.depth()==0,-1,false);
    check(choose(sleeping).rejected().containsKey("Anesthetic"),c.name()+" uncertain dose");
    var coma=state(c,Status.NEAR_COMA,0,b,s,tough,false,true,true,o,c.depth()==0,0,false);
    check(choose(coma).rejected().containsKey("Anesthetic"),c.name()+" coma dose");
    if(c.flu())expect(awake,"Antibiotics");
   }
  }
  var c=GameKnowledge.identify("brain tumor");
  expect(state(null,Status.AWAKE,0,0,0,false,false,false,false,Objective.UNKNOWN,false,-1,false),"Ultrasound");
  expect(state(c,Status.AWAKE,0,0,0,false,false,false,false,Objective.NOT_OPEN,false,0,false),"Lab Kit");
  expect(state(c,Status.AWAKE,0,0,0,false,false,true,false,Objective.NOT_OPEN,false,0,false),"Antiseptic");
  expect(state(c,Status.AWAKE,0,0,0,false,false,true,true,Objective.NOT_OPEN,false,0,false),"Anesthetic");
  for(int n=0;n<4;n++)expect(state(c,Status.ASLEEP,n,0,0,false,false,true,true,Objective.NOT_OPEN,false,9-n,n==0),"Scalpel");
  expect(state(c,Status.ASLEEP,4,0,0,false,false,true,true,Objective.NOT_OPEN,false,5,false),"Anesthetic");
  expect(state(c,Status.ASLEEP,4,0,0,false,false,true,true,Objective.NOT_OPEN,false,14,true),"Scalpel");
  for(int n=5;n>0;n--)expect(state(c,Status.ASLEEP,n,0,0,false,false,true,true,Objective.READY,true,n+7,false),"Stitches");
  expect(state(c,Status.ASLEEP,0,0,0,false,false,true,true,Objective.READY,true,6,false),"Fix it");
  check(choose(state(c,Status.ASLEEP,0,0,0,false,false,true,true,Objective.DONE,true,6,false)).needsReview(),"completed repair");
  var arm=GameKnowledge.identify("broken arm");
  expect(state(arm,Status.AWAKE,0,1,0,false,false,true,true,Objective.DONE,true,0,false),"Splint");
  check(choose(state(arm,Status.AWAKE,0,0,0,false,false,true,true,Objective.DONE,true,0,false)).needsReview(),"last bone repaired");
  check(choose(state(c,Status.ASLEEP,4,0,0,false,true,true,true,Objective.NOT_OPEN,false,5,false)).rejected().containsKey("Anesthetic"),"hyperactive normal refresh prohibited");
  System.out.println("Expert V1: "+assertions+" assertions passed across "+GameKnowledge.CASES.size()+" diagnosis records and hand-authored route fixtures.");
 }
}
