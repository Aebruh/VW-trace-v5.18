package com.gtlive.assistant;
/** Requires consistent target and observed progress before dispatching another tap. */
public final class AutoGate {
 private String pending="",lastState="",pendingState="";
 private long sentAt=0,pendingAt=0;private float px,py;private int votes=0,repeats=0;private boolean waiting=false;private String lastAction="";
 public void reset(){pending=lastState=pendingState="";sentAt=0;pendingAt=0;votes=0;repeats=0;waiting=false;lastAction="";}
 public boolean timedOut(long now){return waiting&&sentAt>0&&now-sentAt>3500;}
 public boolean offer(String action,String state,float x,float y,long now){
  if(action.isEmpty()||state.isEmpty()||sentAt>0&&now-sentAt<350){invalidate();return false;}
  if(action.equals("Anesthetic")&&lastAction.equals("Anesthetic")){invalidate();return false;}
  boolean unchanged=!lastState.isEmpty()&&!ObservationEvidence.responseFor(lastAction,lastState,state);
  // A visible diagnostic or fix button may be re-tapped once after a likely
  // missed gesture. Never endlessly spend tools on an unchanged observation.
  boolean failedShock=action.equals("Defibrillator")&&state.contains("heart stopped")&&state.contains("electrocuted yourself");
  boolean retry=unchanged&&action.equals(lastAction)&&repeats==0&&(failedShock&&now-sentAt>=350||(action.equals("Fix it")||action.equals("Ultrasound"))&&now-sentAt>=1800);
  if(unchanged&&!retry){invalidate();return false;}
  if(!action.equals(pending)||!compatible(action,pendingState,state)||now-pendingAt>1800||Math.abs(x-px)>16||Math.abs(y-py)>16){pending=action;pendingState=state;px=x;py=y;votes=1;pendingAt=now;return false;}
  if(++votes<2)return false;
  repeats=retry?repeats+1:0;lastState=state;lastAction=action;sentAt=now;waiting=true;pending="";votes=0;return true;
 }
 static boolean compatible(String action,String first,String second){
  if(!java.util.Set.of("Scalpel","Stitches","Pins","Splint").contains(action))return true;
  String[] a=first.split("\\|",-1),b=second.split("\\|",-1);
  if(a.length<10||b.length<10)return first.equals(second);
  // Confirm the fields on which structural actions depend. Do not require
  // identical tool-list OCR, temperature formatting or arbitrary feedback.
  for(int i:new int[]{0,2,3,4,6,7})if(!a[i].equals(b[i]))return false;
  return FieldRepair.validIncision(b[4]);
 }
 public void invalidate(){pending="";votes=0;pendingAt=0;}
 public void softMiss(long now){if(now-pendingAt>1800)invalidate();}
 public boolean waitingFor(String state){return waiting&&!ObservationEvidence.responseFor(lastAction,lastState,state);}
 public String lastAction(){return lastAction;}
 public boolean progress(String observed){if(waiting&&sentAt>0&&ObservationEvidence.responseFor(lastAction,lastState,observed)){waiting=false;return true;}return false;}
 public void rejected(){lastState="";sentAt=0;repeats=0;waiting=false;invalidate();}
 public static String fingerprint(String raw){
  String t=Engine.flat(FieldRepair.normalize(raw));
  if(!PatientFields.conflict(raw).isEmpty()||Engine.nativeTitle(t)&&!PatientFields.issue(raw).isEmpty())return "";
  String p=Engine.pulse(t),s=Engine.status(t),n=Engine.inc(t),temp=Engine.temp(t);
  if(!n.isEmpty()&&!FieldRepair.validIncision(n))return "";
  if(n.isEmpty()&&(p.isEmpty()||s.isEmpty())||p.isEmpty()&&s.isEmpty()&&temp.isEmpty())return "";
  String b=Engine.get(t,"(\\d+)\\s+broken"),sh=Engine.get(t,"(\\d+)\\s+shattered");
  String feedback=Engine.get(t,"((?:you\\s+(?:made|mopped|stitched|splinted|scanned|sanitized|disinfected|used|fixed|pinned|gave|applied|failed|performed)|the patient falls into)[^.]{0,90})");
  if(t.contains("electrocuted yourself"))feedback="electrocuted yourself";
  feedback=feedback.replace('|',' ');
  String receipt=ObservationJournal.feedbackCode(t);
  String bleed=Engine.rapid(t)?"rapid":t.contains("losing blood slowly")?"slow":t.contains("losing blood")||t.contains("nasty scar")?"medium":"not_reported";
  String sight=Engine.blind(t)?"blocked":t.contains("hard to see")||t.contains("harder to see")?"reduced":"not_reported";
  feedback+=";receipt="+receipt+";bleed="+bleed+";sight="+sight;
  String site=Engine.get(t,"operation site\\s*[:;]?\\s*(unsanitary|unclean|not sanitized|clean)");
  java.util.List<String> tools=new java.util.ArrayList<>(Engine.available(raw));java.util.Collections.sort(tools);
  // Include stock only when the OCR associates a count with an actual tool.
  StringBuilder stock=new StringBuilder();
  for(String tool:tools){String count=Engine.get(t,"stock "+Engine.label(tool)+"\\s*(\\d{1,3})(?!\\d)");if(!count.isEmpty())stock.append(tool).append(count).append(';');}
  String diagnosis=GameKnowledge.identify(t)==null?"unknown":GameKnowledge.identify(t).name();
  return diagnosis+"|"+Engine.get(t,"growpedia log count:\\s*(\\d+)")+"|"+p+"|"+s+"|"+n+"|"+temp+"|"+b+"|"+sh+"|"+site+"|"+feedback+"|"+tools+"|"+stock;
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
  g.reset();g.offer("Fix it","x",100,100,14000);if(!g.offer("Fix it","x",100,100,14100))throw new AssertionError("initial fix");
  if(g.offer("Fix it","x",100,100,16000)||!g.offer("Fix it","x",100,100,16100))throw new AssertionError("one retry");
  if(g.offer("Fix it","x",100,100,19000)||g.offer("Fix it","x",100,100,19100))throw new AssertionError("bounded retry");
  g.reset();if(g.offer("Ultrasound","ocrA",100,100,20000)||!g.offer("Ultrasound","ocrB",100,100,20100))throw new AssertionError("same target across noisy fields");
  g.reset();if(g.offer("Anesthetic","s",100,100,22000))throw new AssertionError("first observation");g.softMiss(22300);if(!g.offer("Anesthetic","s",101,101,22600))throw new AssertionError("transient missing target must not erase consistent evidence");
  g.reset();String failed="heart stopped|electrocuted yourself";
  g.offer("Defibrillator",failed,100,100,23000);if(!g.offer("Defibrillator",failed,100,100,23100))throw new AssertionError("first shock");
  if(g.offer("Defibrillator",failed,100,100,23500)||!g.offer("Defibrillator",failed,100,100,23600))throw new AssertionError("bounded emergency recovery");
  if(g.offer("Defibrillator",failed,100,100,24000)||g.offer("Defibrillator",failed,100,100,24100))throw new AssertionError("do not blindly repeat unchanged emergency");
  g.reset();String zero="Nose Job|0|strong|unconscious|0|98.6|||clean|";String one="Nose Job|0|strong|unconscious|1|98.6|||clean|";
  if(g.offer("Stitches",one,100,100,25000)||g.offer("Stitches",zero,100,100,25100))throw new AssertionError("contradictory structural state");
  if(!fingerprint("Surg-E\nPulse: Strong Status: Unconscious\nTemp: 98.6\nIncisions: 175").isEmpty())throw new AssertionError("invalid incision fingerprint");
  String clean="Surg-E\nPulse: Strong Status: Unconscious\nTemp: 98.6\nIncisions: 1\nPins 175 Stitches 188\nGive up!";
  if(!fingerprint(clean).endsWith("|"))throw new AssertionError("unverified stock in fingerprint");
  if(!fingerprint(clean+"\nStock Pins 8").endsWith("|Pins8;"))throw new AssertionError("verified stock");
  g.reset();String before="Broken Everything||strong|unconscious|2|98.6|0|4|clean|you made an incision|[Pins, Scalpel]|Pins8;Scalpel10;";
  g.offer("Pins",before,100,100,26000);if(!g.offer("Pins",before,100,100,26100))throw new AssertionError("initial pin");
  String unrelated=before.replace("98.6","99.1");
  g.progress(unrelated);
  if(g.offer("Scalpel",unrelated,100,100,26600)||g.offer("Scalpel",unrelated,100,100,26700))throw new AssertionError("unrelated progress authorized next tap");
  String response=before.replace("|0|4|","|1|3|");
  if(!g.progress(response)||g.progress(response))throw new AssertionError("confirm each response only once");
  if(g.offer("Pins",response,100,100,26800)||!g.offer("Pins",response,100,100,26900))throw new AssertionError("confirmed pin effect did not permit next action");
  System.out.println("24 tap-gate behavior checks passed");
 }
}