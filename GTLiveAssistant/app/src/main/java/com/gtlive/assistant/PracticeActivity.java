package com.gtlive.assistant;
import android.app.*;
import android.os.*;
import android.graphics.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import android.net.Uri;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.*;
import org.json.JSONObject;
/** Automatic practice is confined to the public MiwaMiwa surgery simulator in this WebView.
 * No accessibility service, external app input, hidden simulator state, or purchases.
 */
public final class PracticeActivity extends Activity {
 private WebView web;
 private TextView info;
 private Button start,stop;
 private final Handler ui=new Handler(Looper.getMainLooper());
 private TextRecognizer reader;
 private final KnowledgePlanner planner=new KnowledgePlanner();
 private boolean running=false,busy=false;
 private int generation=0,steps=0,retries=0,successes=0,failures=0;
 private String previous="",previousAction="",pending="";
 private long clickedAt=0,startedAt=0;
 private static final String URL="https://miwamiwa.cc/en/surgery/";
 static boolean allowed(String u){
  if(u==null)return false;Uri a=Uri.parse(u);String p=a.getPath();
  return "https".equals(a.getScheme())&&"miwamiwa.cc".equalsIgnoreCase(a.getHost())&&
    (a.getPort()==-1||a.getPort()==443)&&("/en/surgery/".equals(p)||"/en/surgery".equals(p));
 }
 @Override public void onCreate(Bundle b){
  super.onCreate(b);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
  LinearLayout bar=new LinearLayout(this);start=new Button(this);start.setText("Run one patient");stop=new Button(this);stop.setText("Stop");bar.addView(start,new LinearLayout.LayoutParams(0,-2,1));bar.addView(stop,new LinearLayout.LayoutParams(0,-2,1));root.addView(bar);
  info=new TextView(this);info.setText("Choose a patient on MiwaMiwa, then run. Simulator only.");info.setPadding(12,6,12,6);root.addView(info);
  web=new WebView(this);root.addView(web,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
  web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);web.getSettings().setSupportMultipleWindows(false);
  web.getSettings().setMediaPlaybackRequiresUserGesture(true);web.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !allowed(r.getUrl().toString());}
   @Override public void onPageStarted(WebView v,String u,Bitmap f){if(running)finishRun("Page changed",false);}
  });
  reader=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
  start.setOnClickListener(v->begin());stop.setOnClickListener(v->{if(running)finishRun("Stopped by user",false);});
  web.loadUrl(URL);
 }
 private void begin(){
  if(running||busy||!allowed(web.getUrl()))return;
  planner.reset();steps=retries=0;previous=previousAction=pending="";clickedAt=0;startedAt=SystemClock.elapsedRealtime();generation++;
  running=true;start.setEnabled(false);show("Running");tick();
 }
 private void show(String s){info.setText(s+" | moves "+steps+" | pass "+successes+" / fail "+failures);}
 private void finishRun(String msg,boolean count){
  if(!running)return;running=false;generation++;start.setEnabled(true);
  if(count)failures++;show(msg);
 }
 private void pass(){successes++;finishRun("Completed independently",false);}
 private void later(int ms){if(running)ui.postDelayed(this::tick,ms);}
 @Override protected void onPause(){if(running)finishRun("Paused: practice left foreground",false);super.onPause();}
 @Override protected void onDestroy(){running=false;generation++;ui.removeCallbacksAndMessages(null);if(reader!=null)reader.close();if(web!=null)web.destroy();super.onDestroy();}
 private void tick(){
  if(!running||busy)return;
  if(!allowed(web.getUrl())||!hasWindowFocus()){finishRun("Practice no longer visible",false);return;}
  if(steps>=150||SystemClock.elapsedRealtime()-startedAt>180000){finishRun("Practice limit reached",true);return;}
  int w=web.getWidth(),h=web.getHeight();if(w<100||h<100){later(300);return;}
  busy=true;int token=generation;Bitmap snap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
  int[] loc=new int[2];web.getLocationInWindow(loc);Rect src=new Rect(loc[0],loc[1],loc[0]+w,loc[1]+h);
  try{PixelCopy.request(getWindow(),src,snap,result->{
   if(result!=PixelCopy.SUCCESS||!running||token!=generation){snap.recycle();busy=false;if(running)retry("Screen copy unavailable");return;}
   int scale=(retries%3!=0&&w<1100)?Math.min(1500,w*2):w;
   Bitmap image=scale==w?snap:Bitmap.createScaledBitmap(snap,scale,Math.max(1,(int)((long)h*scale/w)),true);
   Bitmap enhanced=retries%3==2?CaptureService.enhance(image,false):image;
   reader.process(InputImage.fromBitmap(enhanced,0)).addOnCompleteListener(task->{
    try{if(running&&token==generation){if(task.isSuccessful())observe(task.getResult(),image,w,h);else retry("OCR failed");}}
    finally{if(enhanced!=image)enhanced.recycle();if(image!=snap)image.recycle();snap.recycle();busy=false;if(running)later(180);}
   });
  },ui);}catch(Exception e){snap.recycle();busy=false;retry("Screen copy failed");}
 }
 private void retry(String why){
  if(!running)return;
  if(++retries>=9){finishRun("Failed: "+why,true);return;}
  show("Retry "+retries+": "+why);if(!busy)later(230);
 }
 private void observe(Text text,Bitmap image,int w,int h){
  String raw=FieldRepair.normalize(LayoutReader.read(text)),t=Engine.flat(raw);
  if(t.contains("surgery successful")||t.contains("surgery complete")||t.contains("surgery was a success")||t.contains("you successfully completed")){pass();return;}
  if(t.contains("surgery failed")||t.contains("surgery was a failure")||t.contains("patient has died")){finishRun("Game reported failure",true);return;}
  // Require actual game dialog, not a wiki guide, ads or settings.
  if(!t.contains("give up")||(!t.contains("diagnosis")&&!t.contains("not been diagnosed"))||Engine.available(raw).size()<2){
   retry("Game panel unavailable or out of view");return;
  }
  String state=raw.replaceAll("\\s+"," ").trim();
  if(!previous.isEmpty()&&state.equals(previous)){
   if(SystemClock.elapsedRealtime()-clickedAt>3500)retry("No observed response to "+previousAction);
   else show("Waiting for "+previousAction+" response");
   return;
  }
  String action=planner.next(raw,CaptureService.greenIncision(text,image));
  if(action.equals("Case ended")){finishRun("Result could not be classified",true);return;}
  if(!Engine.available(raw).contains(action)){retry(action+" — "+planner.reason());return;}
  // Match the recommendation and game text twice before the very first action;
  // thereafter require a new observed state following each accepted move.
  if(!action.equals(pending)){pending=action;show("Confirm "+action);return;}
  Rect target=find(text,action);
  if(target==null){retry("Cannot uniquely locate "+action);return;}
  float x=target.exactCenterX()*w/image.getWidth(),y=target.exactCenterY()*h/image.getHeight();
  if(!action.equals("Fix it")&&!action.equals("Love Mallet"))y-=Math.max(12,target.height()*2.0f)*h/image.getHeight();
  if(x<0||y<0||x>=w||y>=h){retry("Tool outside game view");return;}
  final float xx=x,yy=y;
  final int token=generation;
  // Prefer an exact visible DOM button if the site exposes one; otherwise use
  // the uniquely located on-screen tool. No private JS state is accessed.
  String js="(function(){if(location.origin!=='https://miwamiwa.cc'||!/^\\/en\\/surgery\\/?$/.test(location.pathname))return 'blocked';"+
    "const wanted="+JSONObject.quote(action.toLowerCase(Locale.ROOT))+";const norm=s=>(s||'').trim().toLowerCase().replace(/\\s+/g,' ');"+
    "const hits=[...document.querySelectorAll('button,[role=button]')].filter(e=>!e.disabled&&e.getClientRects().length&&[e.getAttribute('aria-label'),e.getAttribute('title'),e.innerText].some(v=>norm(v)===wanted));"+
    "if(hits.length===1){hits[0].click();return 'clicked';}return 'fallback';})()";
  previous=state;previousAction=action;pending="";clickedAt=SystemClock.elapsedRealtime();retries=0;steps++;show("Move "+action);
  web.evaluateJavascript(js,res->{
   if(!running||token!=generation||!allowed(web.getUrl())||!hasWindowFocus())return;
   if("\"clicked\"".equals(res))return;
   if(!"\"fallback\"".equals(res)){finishRun("Tool click could not be verified",true);return;}
   long now=SystemClock.uptimeMillis();MotionEvent down=MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,xx,yy,0);
   MotionEvent up=MotionEvent.obtain(now,now+40,MotionEvent.ACTION_UP,xx,yy,0);
   web.dispatchTouchEvent(down);web.dispatchTouchEvent(up);down.recycle();up.recycle();
  });
 }
 static Rect find(Text text,String action){
  List<Text.Line> lines=new ArrayList<>();for(Text.TextBlock b:text.getTextBlocks())lines.addAll(b.getLines());
  int top=-1,bottom=Integer.MAX_VALUE;
  for(Text.Line l:lines){Rect r=l.getBoundingBox();if(r==null)continue;String t=Engine.flat(l.getText());if(t.contains("incisions"))top=Math.max(top,r.bottom);if(t.contains("give up"))bottom=Math.min(bottom,r.top);}
  if(top<0||bottom==Integer.MAX_VALUE||bottom<=top)return null;
  List<Rect> hits=new ArrayList<>();
  for(Text.Line l:lines){Rect r=l.getBoundingBox();if(r==null||r.centerY()<=top||r.centerY()>=bottom)continue;
   List<Text.Element> es=l.getElements();
   for(int i=0;i<es.size();i++)for(int j=i;j<Math.min(i+3,es.size());j++){
    StringBuilder s=new StringBuilder();Rect box=null;
    for(int q=i;q<=j;q++){s.append(es.get(q).getText()).append(' ');Rect v=es.get(q).getBoundingBox();if(v!=null){if(box==null)box=new Rect(v);else box.union(v);}}
    if(box==null)continue;String label=Engine.flat(s.toString()).trim().replaceAll("[0-9]+$","").trim();
    Set<String> names=Engine.available(label);
    if(names.size()!=1||!names.contains(action)||label.contains("patient")||label.contains("you "))continue;
    boolean dup=false;for(Rect h:hits)if(Rect.intersects(h,box)){dup=true;break;}if(!dup)hits.add(box);
   }
  }
  return hits.size()==1?hits.get(0):null;
 }
}