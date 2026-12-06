package com.gtlive.assistant;
/** Requires consistent target and observed progress before dispatching another tap. */
public final class AutoGate {
 private String pending="",lastState="",pendingState="";
 private long sentAt=0;private float px,py;private int votes=0;
 public void reset(){pending=lastState=pendingState="";sentAt=0;votes=0;}
 public boolean timedOut(long now){return sentAt>0&&now-sentAt>3500;}
 public boolean offer(String action,String state,float x,float y,long now){
  if(action.isEmpty()||state.isEmpty()||state.equals(lastState)||sentAt>0&&now-sentAt<350){pending="";votes=0;return false;}
  if(!action.equals(pending)||!state.equals(pendingState)||Math.abs(x-px)>16||Math.abs(y-py)>16){pending=action;pendingState=state;px=x;py=y;votes=1;return false;}
  if(++votes<2)return false;
  lastState=state;sentAt=now;pending="";votes=0;return true;
 }
 public void invalidate(){pending="";votes=0;}
 public void progress(String observed){if(sentAt>0&&!observed.isEmpty()&&!observed.equals(lastState))sentAt=0;}
 public void rejected(){lastState="";sentAt=0;invalidate();}
 public static String fingerprint(String raw){
  String t=Engine.flat(FieldRepair.normalize(raw));
  String p=Engine.pulse(t),s=Engine.status(t),n=Engine.inc(t),temp=Engine.temp(t);
  if(p.isEmpty()||s.isEmpty()||n.isEmpty()||temp.isEmpty())return "";
  String b=Engine.get(t,"(\\d+)\\s+broken"),sh=Engine.get(t,"(\\d+)\\s+shattered");
  String feedback=Engine.get(t,"((?:you\\s+(?:made|mopped|stitched|splinted|scanned|sanitized|disinfected|used|fixed|pinned|gave|applied|failed|performed)|the patient falls into)[^.]{0,90})");
  String site=Engine.get(t,"operation site\\s*[:;]?\\s*(unsanitary|unclean|not sanitized|clean)");
  java.util.List<String> tools=new java.util.ArrayList<>(Engine.available(raw));java.util.Collections.sort(tools);
  // Include stock only when the OCR associates a count with an actual tool.
  StringBuilder stock=new StringBuilder();
  for(String tool:tools){String count=Engine.get(t,Engine.label(tool)+"\\s*(\\d{1,3})(?!\\d)");if(!count.isEmpty())stock.append(tool).append(count).append(';');}
  return p+"|"+s+"|"+n+"|"+temp+"|"+b+"|"+sh+"|"+site+"|"+feedback+"|"+tools+"|"+stock;
 }
 public static void main(String[]args){
  AutoGate g=new AutoGate();
  if(g.offer("Pins","state1",100,100,1000)||!g.offer("Pins","state1",101,101,1100))throw new AssertionError("confirmation");
  if(g.offer("Pins","state1",100,100,1500)||g.offer("Pins","state1",100,100,1600))throw new AssertionError("repeat");
  if(g.offer("Pins","state2",100,100,1700)||!g.offer("Pins","state2",100,100,1800))throw new AssertionError("next state");
  if(!g.timedOut(5400))throw new AssertionError("timeout");
  g.reset();if(g.offer("Pins","state3",100,100,6000)||g.offer("Pins","state3",180,100,6200))throw new AssertionError("moving target");
  g.reset();g.offer("Fix it","a",100,100,7000);g.offer("Fix it","a",100,100,7100);g.progress("b");if(g.timedOut(12000))throw new AssertionError("observed progress must clear timeout");
  if(g.offer("Stitches","b",100,100,12000)||!g.offer("Stitches","b",100,100,12100))throw new AssertionError("resume after delayed response");
  g.rejected();if(g.offer("Stitches","b",100,100,13000)||!g.offer("Stitches","b",100,100,13100))throw new AssertionError("retry rejected dispatch");
  System.out.println("8 tap-gate behavior checks passed");
 }
}