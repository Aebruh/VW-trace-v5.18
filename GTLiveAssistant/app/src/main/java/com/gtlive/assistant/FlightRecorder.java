package com.gtlive.assistant;
import java.io.*;
import java.util.*;
/** Opt-in local diagnostic log. Never stores raw OCR, screenshots, coordinates,
 * account information, window identifiers or arbitrary free text. */
final class FlightRecorder {
 static final String HEADER="session,sequence,elapsed_ms,event,tool,detail,auto,green,"+ObservationJournal.HEADER.substring(ObservationJournal.HEADER.indexOf("diagnosis"));
 static final long MAX=8_000_000L;
 final File file; final String session=UUID.randomUUID().toString();final long start=System.nanoTime();
 private long seq,lastFrameMs=-9999,lastWaitMs=-9999;private String lastFrame="",lastWait="",state="";private boolean green,auto,active;
 private boolean failed;
 FlightRecorder(File file){this.file=file;event("session_start","","audited_candidate");}
 static String tool(String a){return a!=null&&Arrays.asList(Engine.TOOLS).contains(a)?a:"";}
 static String reason(String s){
  if(s==null)return "unknown";
  String t=s.toLowerCase(Locale.ROOT);
  if(t.contains("sedat")||t.contains("anesthe")||t.contains("wake"))return "sedation";
  if(t.contains("heart")||t.contains("defibr"))return "cardiac";
  if(t.contains("blood")||t.contains("bleed")||t.contains("pulse"))return "blood";
  if(t.contains("fever")||t.contains("antibiotic"))return "fever";
  if(t.contains("visib")||t.contains("sponge"))return "visibility";
  if(t.contains("bone")||t.contains("splint")||t.contains("pin"))return "bones";
  if(t.contains("incision")||t.contains("close")||t.contains("structur"))return "incision";
  if(t.contains("diagnos")||t.contains("ultrasound"))return "diagnosis";
  if(t.contains("fallback"))return "fallback";
  return "other";
 }
 static String issue(String s){
  if(s==null)return "unknown";
  if(s.startsWith("Unable to locate")||s.startsWith("Find "))return "tool_not_located";
  if(s.startsWith("Waiting"))return "waiting_for_response";
  if(s.startsWith("Confirming"))return "target_confirmation";
  if(s.contains("no verified progress"))return "watchdog_pause";
  if(s.startsWith("Check completion"))return "completion_unconfirmed";
  if(s.contains("OCR")||s.startsWith("Reading"))return "recognition";
  if(s.contains("Panel")||s.contains("panel"))return "panel_missing";
  if(s.contains("Gesture"))return "gesture_issue";
  if(s.contains("window"))return "window_changed";
  if(s.contains("resiz")||s.contains("coordinates"))return "screen_changed";
  if(s.contains("overlay")||s.contains("Overlay")||s.contains("Move Auto"))return "overlay_overlap";
  if(s.contains("sedation"))return "sedation_uncertain";
  if(s.contains("Case ended"))return "case_ended";
  if(s.contains("Auto stopped"))return "manual_stop";
  if(s.contains("Crop"))return "crop_edit";
  if(s.contains("hidden"))return "game_hidden";
  return "other";
 }
 long ms(){return (System.nanoTime()-start)/1_000_000;}
 synchronized void frame(String raw,boolean g,boolean automatic,String decision,String explanation){
  String row=ObservationJournal.observed(raw,g);
  if(row.isEmpty())return;
  state=row;green=g;auto=automatic;active=true;
  String action=tool(decision),category=action.isEmpty()?issue(decision):reason(explanation);
  String key=row+"|"+g+"|"+automatic+"|"+action+"|"+category;
  long now=ms();
  if(key.equals(lastFrame)&&now-lastFrameMs<2000)return;
  lastFrame=key;lastFrameMs=now;write("observation",action,category);
  if(row.endsWith(",completed")||row.endsWith(",failed"))active=false;
 }
 synchronized void terminal(String raw){
  if(!active)return;
  String t=Engine.flat(raw);
  String outcome=t.contains("surgery failed")?"failed":t.contains("surgery successful")||t.contains("surgery complete")?"completed":"";
  if(!outcome.isEmpty()){write("terminal","",outcome);active=false;state="";lastFrame="";}
 }
 synchronized void setAuto(boolean enabled,String why){
  auto=enabled;write(enabled?"auto_on":"auto_off","",enabled?"user_enabled":issue(why));lastWait="";
 }
 synchronized void waitFor(String why){
  String category=issue(why);long now=ms();
  if(category.equals(lastWait)&&now-lastWaitMs<2000)return;
  lastWait=category;lastWaitMs=now;write("unresolved","",category);
 }
 synchronized void event(String event,String action,String detail){write(event,tool(action),detail);}
 /** Separate, bounded CSV with elapsed durations only; no raw screen data. */
 synchronized void timing(String phase,String action,long elapsed){
  if(!Set.of("capture_to_dispatch","recognition_and_planning","target_location","dispatch_to_receipt","gesture_callback","between_dispatches").contains(phase)||elapsed<0||elapsed>600000)return;
  File target=new File(file.getParentFile(),"surgery-timing.csv");
  if(target.length()>=2_000_000)return;
  try(Writer w=new BufferedWriter(new FileWriter(target,true))){
   if(target.length()==0)w.write("session,elapsed_ms,phase,tool,duration_ms\n");
   w.write(session+","+ms()+","+phase+","+tool(action)+","+elapsed+"\n");
  }catch(IOException ignored){}
 }
 synchronized void requested(String raw,boolean g,String action){
  String row=ObservationJournal.observed(raw,g);
  writeSnapshot("tap_requested",tool(action),row.isEmpty()?"dispatch_unreadable":"dispatch",row,g);
 }
 private void write(String event,String action,String detail){writeSnapshot(event,action,detail,state,green);}
 private void writeSnapshot(String event,String action,String detail,String snapshot,boolean snapshotGreen){
  if(failed||file.length()>=MAX)return;
  // All event/detail arguments are fixed internal labels; validate defensively.
  if(!event.matches("[a-z_]{1,40}")||!detail.matches("[a-z_]{0,60}"))return;
  try(Writer w=new BufferedWriter(new FileWriter(file,true))){
   if(file.length()==0)w.write(HEADER+"\n");
   String data=snapshot.isEmpty()?",,,,,,,,,,,,,,,":snapshot;
   w.write(session+","+(++seq)+","+ms()+","+event+","+action+","+detail+","+auto+","+snapshotGreen+","+data+"\n");
  }catch(IOException e){failed=true;}
 }
 public static void main(String[]args)throws Exception{
  File f=File.createTempFile("flight-recorder",".csv");try{
   FlightRecorder r=new FlightRecorder(f);
   String raw="Surg-E\nDiagnosis: Brain Tumor\nPulse: Strong Status: Unconscious\nTemp: 98.84 Operation site: Clean\nIncisions: 4\nAnesthetic Scalpel Stitches Sponge\nprivate chat 123456";
   r.frame(raw,true,true,"Stitches","close incision private name");
   r.frame(raw,true,true,"Stitches","close incision private name");
   r.requested(raw.replace("Incisions: 4","Incisions: 3"),true,"Stitches");r.event("gesture_result","Stitches","completed");
   r.waitFor("Waiting for changed game state");r.waitFor("Waiting for changed game state");
   r.terminal("surgery successful");
   String s=new String(java.nio.file.Files.readAllBytes(f.toPath()),java.nio.charset.StandardCharsets.UTF_8);
   if(s.contains("private")||s.contains("123456")||!s.contains(",Stitches,incision,true,true,Brain Tumor")||!s.contains(",terminal,,completed,")||!s.contains(",tap_requested,Stitches,dispatch,true,true,Brain Tumor,strong,unconscious,98.84,3,")||s.lines().count()!=7)throw new AssertionError(s);
   int cols=HEADER.split(",",-1).length;
   for(String line:s.split("\n"))if(line.split(",",-1).length!=cols)throw new AssertionError("column mismatch "+line);
   System.out.println("Flight recorder privacy, deduplication, terminal and event tests passed");
  }finally{f.delete();}
 }
}
