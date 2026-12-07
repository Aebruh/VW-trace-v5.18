package com.gtlive.assistant;
import android.app.*;import android.content.*;import android.content.pm.ServiceInfo;import android.graphics.*;import android.hardware.display.*;import android.media.*;import android.media.projection.*;import android.os.*;import android.view.*;import android.widget.*;import com.google.mlkit.vision.common.InputImage;import com.google.mlkit.vision.text.*;import com.google.mlkit.vision.text.latin.TextRecognizerOptions;import java.nio.ByteBuffer;import java.util.concurrent.atomic.AtomicBoolean;
public class CaptureService extends Service {
 HandlerThread worker;Handler bg,main;MediaProjection projection;VirtualDisplay display;ImageReader reader;TextRecognizer recognizer;WindowManager wm;TextView overlay;int[] crop={0,0,100,100};AtomicBoolean busy=new AtomicBoolean();volatile boolean stopped;long lastStart;long previousHash;boolean hasHash;int width,height,dpi;volatile int generation;final StableAdvice stability=new StableAdvice();int[] panel=null;int misses=0;volatile int recognitionRetries=0;volatile boolean autoRecovering=false;long lastLocate=0;boolean autoLayout=true;boolean explain=false; volatile boolean cropRequested=false,editing=false; CropEditor editor; Bitmap preview;
 ObservationJournal journal; FlightRecorder flight;
 TextView autoButton;volatile boolean autoEnabled=false;volatile int autoToken=0;AutoTapService.Session autoSession;final AutoGate gate=new AutoGate();long autoUnresolved=0;long lastVerifiedProgress=0;long lastDispatchAt=0;String verifiedFingerprint="";boolean gesturePending=false;volatile String autoPhase="";
 @Override public IBinder onBind(Intent i){return null;}
 @Override public int onStartCommand(Intent i,int flags,int id){if(i==null||"stop".equals(i.getAction())){stopSelf();return START_NOT_STICKY;}if(projection!=null){if("crop".equals(i.getAction()))requestCrop();return START_NOT_STICKY;}
 try{main=new Handler(Looper.getMainLooper());NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("live","Live capture",NotificationManager.IMPORTANCE_LOW));PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,CaptureService.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);PendingIntent edit=PendingIntent.getService(this,2,new Intent(this,CaptureService.class).setAction("crop"),PendingIntent.FLAG_IMMUTABLE);Notification note=new Notification.Builder(this,"live").setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("GT Live: screen capture active").addAction(new Notification.Action.Builder(null,"Stop",stop).build()).addAction(new Notification.Action.Builder(null,"Set crop",edit).build()).setOngoing(true).build();startForeground(1,note,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
 if(i.getBooleanExtra("recordEvidence",false)){journal=new ObservationJournal(new java.io.File(getFilesDir(),"surgery-observations.csv"));flight=new FlightRecorder(new java.io.File(getFilesDir(),"surgery-flight.csv"));}
 int[] requested=i.getIntArrayExtra("crop");if(requested!=null)crop=requested;autoLayout=i.getBooleanExtra("autoLayout",true);explain=i.getBooleanExtra("explain",false);wm=getSystemService(WindowManager.class);overlay=new TextView(this);overlay.setText("Reading game…");overlay.setTextSize(13);overlay.setSingleLine(false);overlay.setMaxLines(2);overlay.setTextColor(Color.WHITE);overlay.setBackgroundColor(0xff14241d);overlay.setPadding(10,4,10,4);WindowManager.LayoutParams lp=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);lp.gravity=Gravity.TOP|Gravity.START;lp.y=12;lp.alpha=0.75f;wm.addView(overlay,lp);overlay.setOnClickListener(v->requestCrop());createAutoButton();
 worker=new HandlerThread("GT OCR");worker.start();bg=new Handler(worker.getLooper());bg.post(()->{try(java.io.InputStream in=getAssets().open("surgery-structural-dense.tb")){HybridSolver.TABLE.loadDense(in);}catch(Exception e){android.util.Log.e("GTTablebase","Precomputed dense table unavailable",e);}try(java.io.InputStream in=getAssets().open("surgery-v31.tb")){HybridSolver.TABLE.load(in);}catch(Exception e){android.util.Log.w("GTTablebase","Sparse table unavailable",e);}});recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);android.util.DisplayMetrics dm=getResources().getDisplayMetrics();dpi=dm.densityDpi;Rect bounds=wm.getMaximumWindowMetrics().getBounds();width=bounds.width();height=bounds.height();loadCrop(width,height);projection=getSystemService(MediaProjectionManager.class).getMediaProjection(i.getIntExtra("code",0),i.getParcelableExtra("consent"));projection.registerCallback(new MediaProjection.Callback(){@Override public void onStop(){stopSelf();}@Override public void onCapturedContentResize(int w,int h){bg.post(()->resize(w,h));}@Override public void onCapturedContentVisibilityChanged(boolean v){if(!v){disableAuto("Shared game hidden");publish("Shared game hidden");}}},main);reader=newReader(width,height);display=projection.createVirtualDisplay("GT read only",width,height,dpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,bg);
 }catch(Exception e){publish("Capture failed: "+e.getClass().getSimpleName());stopSelf();}return START_NOT_STICKY;}
 ImageReader newReader(int w,int h){ImageReader r=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,2);r.setOnImageAvailableListener(this::onImage,bg);return r;}
 void resize(int w,int h){if(stopped||w<1||h<1||(w==width&&h==height)||display==null)return;generation++;hasHash=false;stability.reset();main.post(()->{disableAuto("Screen resized");dismissCrop();});loadCrop(w,h);panel=null;misses=0;recognitionRetries=0;lastLocate=0;ImageReader old=reader;reader=newReader(w,h);display.setSurface(null);display.resize(w,h,dpi);display.setSurface(reader.getSurface());old.close();width=w;height=h;}
 void publish(String msg){if(main!=null)main.post(()->{if(!stopped&&overlay!=null)overlay.setText(msg+(autoEnabled&&!autoPhase.isEmpty()?"\n"+autoPhase:""));});}
 void onImage(ImageReader r){try(Image im=r.acquireLatestImage()){if(im==null||stopped||r!=reader||busy.get()||editing)return;long now=SystemClock.elapsedRealtime();if(now-lastStart<45)return;int w=im.getWidth(),h=im.getHeight();int x=w*crop[0]/100,y=h*crop[1]/100,cw=Math.max(1,w*crop[2]/100-x),ch=Math.max(1,h*crop[3]/100-y);Image.Plane p=im.getPlanes()[0];ByteBuffer b=p.getBuffer();int stride=p.getRowStride(),px=p.getPixelStride();
 if(cropRequested){cropRequested=false;editing=true;final int requestGen=generation;Bitmap snap=copyPreview(b,stride,px,w,h);int[] selected=panel!=null&&autoLayout?new int[]{panel[0]*100/w,panel[1]*100/h,(panel[2]*100+w-1)/w,(panel[3]*100+h-1)/h}:crop.clone();main.post(()->{if(stopped||requestGen!=generation){snap.recycle();editing=false;}else showCrop(snap,selected,w,h);});return;}
 if(autoLayout){
 if(panel==null||misses>=2||now-lastLocate>=700){lastLocate=now;boolean[] mask=new boolean[PanelLocator.GW*PanelLocator.GH];for(int gy=0;gy<PanelLocator.GH;gy++)for(int gx=0;gx<PanelLocator.GW;gx++){int off=((gy*h+h/2)/PanelLocator.GH)*stride+((gx*w+w/2)/PanelLocator.GW)*px;if(off+2<b.limit())mask[gy*PanelLocator.GW+gx]=PanelLocator.blue(b.get(off)&255,b.get(off+1)&255,b.get(off+2)&255);}
 int[] found=PanelLocator.locate(mask,PanelLocator.GW,PanelLocator.GH);if(found!=null){int[] next={found[0]*w/PanelLocator.GW,found[1]*h/PanelLocator.GH,found[2]*w/PanelLocator.GW,found[3]*h/PanelLocator.GH};if(panel==null||Math.abs(panel[0]-next[0])+Math.abs(panel[1]-next[1])+Math.abs(panel[2]-next[2])+Math.abs(panel[3]-next[3])>w/50){panel=next;hasHash=false;}}else panel=null;
 }
 if(panel!=null&&misses%3!=2){x=panel[0];y=panel[1];cw=panel[2]-x;ch=panel[3]-y;}else{x=0;y=0;cw=w;ch=h;}
 }
 long hash=0xcbf29ce484222325L;
 for(int yy=y;yy<y+ch;yy+=Math.max(1,ch/80))for(int xx=x;xx<x+cw;xx+=Math.max(1,cw/100)){int off=yy*stride+xx*px;if(off+2<b.limit()){hash=(hash^(b.get(off)&255))*0x100000001b3L;hash=(hash^(b.get(off+1)&255))*0x100000001b3L;hash=(hash^(b.get(off+2)&255))*0x100000001b3L;}}
 if(hasHash&&hash==previousHash&&now-lastStart<350&&!autoEnabled&&!stability.needsConfirmation()&&recognitionRetries==0)return;if(!busy.compareAndSet(false,true))return;lastStart=now;previousHash=hash;hasHash=true;final int gen=generation,token=autoToken;final int frameX=x,frameY=y,frameW=cw,frameH=ch,screenW=w,screenH=h;
 // Copy only the selected rectangle, scaled to a recognition-friendly width.
 int ow=Math.min(cw,w<h?1800:1300),oh=Math.max(1,ch*ow/cw);
 Bitmap out=Bitmap.createBitmap(ow,oh,Bitmap.Config.ARGB_8888);
 int[] pixels=new int[ow*oh];byte[] rowBytes=new byte[cw*px];
 for(int row=0;row<oh;row++){int off=(y+row*ch/oh)*stride+x*px;b.position(off);b.get(rowBytes,0,cw*px);
 for(int col=0;col<ow;col++){int k=(col*cw/ow)*px;pixels[row*ow+col]=0xff000000|((rowBytes[k]&255)<<16)|((rowBytes[k+1]&255)<<8)|(rowBytes[k+2]&255);}}
 out.setPixels(pixels,0,ow,0,0,ow,oh);
 // Alternate the raw and contrast-normalized frame when a required field is missing.
 final int retry=recognitionRetries;
 final Bitmap source=retry>0&&ow<1100?Bitmap.createScaledBitmap(out,Math.min(1500,ow*2),Math.max(1,(int)((long)oh*Math.min(1500,ow*2)/ow)),true):out;
 final Bitmap input=w<h?source:retry%3==1?enhance(source,false):retry%3==2?enhance(source,true):source;
 FocusedFields.read(recognizer,input,source,command->bg.post(command),retry).addOnCompleteListener(command->bg.post(command),task->{try{if(!stopped&&gen==generation&&token==autoToken){String answer="OCR failed";if(task.isSuccessful()){Text result=task.getResult().positioned();String raw=task.getResult().raw();String flat=Engine.flat(raw);if(journal!=null)try{journal.observe(raw,false);}catch(java.io.IOException ignored){}if(LiveStateGuard.terminal(flat)){if(flight!=null)flight.terminal(raw);stability.reset();misses=0;answer="Case ended";if(autoEnabled)main.post(()->{if(token==autoToken)disableAuto("Case ended");});}else{boolean valid=!Engine.pulse(flat).isEmpty()&&!Engine.status(flat).isEmpty()&&!Engine.inc(flat).isEmpty(); boolean urgentPartial=(flat.contains("incisions")||flat.contains("patient")||flat.contains("give up"))&&Engine.available(raw).size()>=2&&(Engine.pulse(flat).equals("extremely weak")||Engine.status(flat).equals("heart stopped"));boolean partialGame=Engine.available(raw).size()>=2&&(flat.contains("diagnosis:")||flat.contains("patient"))&&(flat.contains("incisions")||flat.contains("pulse")||flat.contains("status"));if(valid||urgentPartial||partialGame||Engine.forcedVisibility(raw)||Engine.livePanel(raw)){misses=0;boolean green=greenIncision(result,source);
 if(autoEnabled&&token==autoToken){
  autoPhase="PLAN: evaluating current state";answer=stability.nextAuto(raw,green);
  // If the planner is blocked by a missing button label, independently
  // look for the relevant visible artwork, then reconsider the same frame.
  if(!Engine.available(raw).contains(answer)){
   String target=answer.startsWith("Find ")&&java.util.Arrays.asList(Engine.TOOLS).contains(answer.substring(5))?answer.substring(5):answer.contains("Fix it")?"Fix it":answer.contains("Antibiotics")?"Antibiotics":answer.contains("diagnosis")?"Ultrasound":"";
   if(answer.contains("diagnosis")&&Engine.rising(flat)&&(flat.contains("performed lab work")||Engine.available(raw).contains("Antibiotics"))&&!Engine.available(raw).contains("Antibiotics"))target="Antibiotics";
   if(!target.isEmpty()&&ToolTarget.artwork(result,source,target)!=null){raw=raw+"\n"+target;answer=stability.nextAuto(raw,green);}
  }
  if(flight!=null)flight.frame(raw,green,true,answer,stability.reason());
  observeAuto(result,source,raw,answer,green,frameX,frameY,frameW,frameH,screenW,screenH,token,now);
 }else {answer=stability.next(raw,green,SystemClock.elapsedRealtime());if(flight!=null)flight.frame(raw,green,false,answer,stability.reason());}}else if(flat.contains("surgery failed")||flat.contains("surgery successful")||flat.contains("surgery complete")){if(flight!=null)flight.terminal(raw);stability.reset();misses=0;answer="Case ended";if(autoEnabled)main.post(()->{if(token==autoToken)disableAuto("Case ended");});}else{misses++;stability.resetDisplay();answer="Locating panel";if(autoEnabled)main.post(()->unresolvedAuto("Panel not found",token));}}}if(autoEnabled&&answer.equals("OCR failed"))main.post(()->unresolvedAuto("OCR failed",token));boolean stalled=answer.startsWith("Reading")||answer.startsWith("Find ")||answer.equals("Locating panel")||answer.equals("OCR failed")||answer.equals("Check completion");recognitionRetries=stalled||autoEnabled&&autoRecovering?Math.min(999,recognitionRetries+1):0;if(stalled&&recognitionRetries>=6)answer=(autoEnabled?"Auto: ":"Unresolved: ")+answer;publish(answer+" · "+(SystemClock.elapsedRealtime()-now)+"ms"+(explain&&!stability.reason().isEmpty()?" | "+stability.reason():""));}}catch(RuntimeException failure){android.util.Log.e("GTPerception","Frame processing failed",failure);main.post(()->{if(token==autoToken&&autoEnabled)unresolvedAuto("OCR processing error",token);});publish("Unreadable observation — retrying");}finally{if(input!=source)input.recycle();if(source!=out)source.recycle();out.recycle();busy.set(false);}});
 }catch(Exception e){busy.set(false);hasHash=false;if(editor==null)editing=false;publish("Check capture / OCR");}}

 void createAutoButton(){
  autoButton=new TextView(this);autoButton.setText("Auto OFF");autoButton.setTextSize(14);autoButton.setTextColor(Color.WHITE);autoButton.setBackgroundColor(0xff424b57);autoButton.setPadding(20,14,20,14);
  WindowManager.LayoutParams ap=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
  ap.gravity=Gravity.TOP|Gravity.RIGHT;ap.x=8;ap.y=(int)(84*getResources().getDisplayMetrics().density);
  wm.addView(autoButton,ap);
  autoButton.setOnTouchListener(new View.OnTouchListener(){float sx,sy;int ox,oy;boolean moved;
   public boolean onTouch(View v,android.view.MotionEvent e){
    if(e.getAction()==android.view.MotionEvent.ACTION_DOWN){sx=e.getRawX();sy=e.getRawY();ox=ap.x;oy=ap.y;moved=false;return true;}
    if(e.getAction()==android.view.MotionEvent.ACTION_MOVE){float dx=e.getRawX()-sx,dy=e.getRawY()-sy;if(Math.abs(dx)+Math.abs(dy)>18)moved=true;if(moved){Rect b=wm.getMaximumWindowMetrics().getBounds();ap.x=Math.max(0,Math.min(b.width()-v.getWidth(),ox-(int)dx));ap.y=Math.max(0,Math.min(b.height()-v.getHeight(),oy+(int)dy));wm.updateViewLayout(v,ap);}return true;}
    if(e.getAction()==android.view.MotionEvent.ACTION_UP){if(!moved)toggleAuto();return true;}return true;
   }});
 }
 void toggleAuto(){
  if(autoEnabled){disableAuto("Auto stopped");return;}
  if(editing||stopped)return;
  if(!HybridSolver.TABLE.precomputedReady()){Toast.makeText(this,"Validated tablebase unavailable; recommendation only",Toast.LENGTH_LONG).show();return;}
  AutoTapService service=AutoTapService.instance;
  if(service==null){Toast.makeText(this,"Enable GT Auto tools in Android Accessibility first",Toast.LENGTH_LONG).show();return;}
  AutoTapService.Session session=service.current();
  if(session==null){Toast.makeText(this,"Open the surgery game before enabling Auto",Toast.LENGTH_SHORT).show();return;}
  android.graphics.Point size=new android.graphics.Point();wm.getDefaultDisplay().getRealSize(size);
  if(width!=size.x||height!=size.y){Toast.makeText(this,"Restart capture and choose entire screen for Auto",Toast.LENGTH_LONG).show();return;}
  autoToken++;autoSession=session;gate.reset();autoUnresolved=0;lastDispatchAt=0;lastVerifiedProgress=SystemClock.elapsedRealtime();verifiedFingerprint="";gesturePending=false;autoRecovering=false;autoPhase="SCAN: locating surgery panel";autoEnabled=true;if(flight!=null)flight.setAuto(true,"");watchProgress(autoToken);
  autoButton.setText("Auto ON");autoButton.setBackgroundColor(0xff146c43);publish("Auto enabled — finding game tool");
 }
 void watchProgress(int token){
  main.postDelayed(()->{if(stopped||!autoEnabled||token!=autoToken)return;
   if(SystemClock.elapsedRealtime()-lastVerifiedProgress>=9000){if(flight!=null)flight.event("watchdog","","no_verified_progress");disableAuto("Auto paused: no verified progress");publish("No verified progress — check patient and tools");return;}
   watchProgress(token);
  },500);
 }
 void disableAuto(String why){
  boolean was=autoEnabled;if(was&&flight!=null)flight.setAuto(false,why);autoEnabled=false;autoToken++;autoSession=null;gate.reset();gesturePending=false;autoUnresolved=0;autoRecovering=false;autoPhase="";
  if(autoButton!=null){autoButton.setText("Auto OFF");autoButton.setBackgroundColor(0xff424b57);}
  if(was&&!why.isEmpty())Toast.makeText(this,why,Toast.LENGTH_SHORT).show();
 }
 void unresolvedAuto(String why,int token){
  if(!autoEnabled||token!=autoToken)return;
  AutoTapService service=AutoTapService.instance;
  if(service==null||!service.same(autoSession)){disableAuto("Auto stopped: active window changed");return;}
  if(flight!=null)flight.waitFor(why);long now=SystemClock.elapsedRealtime();gate.softMiss(now);if(autoUnresolved==0)autoUnresolved=now;
  autoRecovering=true;autoButton.setText("Auto ON");autoButton.setBackgroundColor(0xff146c43);
  // Keep the opt-in session armed. A timeout is not permission to repeat an unverified tap.
  autoPhase=why.startsWith("Unable to locate")?"LOCATE: "+why:why.startsWith("Waiting")?"VERIFY: "+why:why.startsWith("Reading")||why.startsWith("Find")?"EVIDENCE: "+why:"RECOVERY: "+why;
 }
 void observeAuto(Text result,Bitmap image,String raw,String action,boolean green,int x,int y,int cw,int ch,int sw,int sh,int token,long frameTime){
  if(action.equals("Case ended")){main.post(()->{if(token==autoToken)disableAuto("Case ended");});return;}
  long planningDone=SystemClock.elapsedRealtime();
  String fingerprint=AutoGate.fingerprint(raw);
  // Confirm the previous turn even if the next tool cannot yet be located.
  // This must happen on the same UI thread as the dispatch gate.
  if(!fingerprint.isEmpty())main.post(()->{
   if(stopped||editing||!autoEnabled||token!=autoToken||frameTime<=lastDispatchAt)return;
   AutoTapService service=AutoTapService.instance;
   if(service==null||!service.same(autoSession))return;
   long now=SystemClock.elapsedRealtime();if(now-frameTime>1800)return;
   if(verifiedFingerprint.isEmpty()){verifiedFingerprint=fingerprint;lastVerifiedProgress=now;}
   if(gate.progress(fingerprint)){
    lastVerifiedProgress=now;verifiedFingerprint=fingerprint;autoUnresolved=0;
    if(flight!=null){flight.event("action_response",gate.lastAction(),"observed_response");flight.timing("dispatch_to_receipt",gate.lastAction(),now-lastDispatchAt);}
   }
  });
  if(!Engine.available(raw).contains(action)||fingerprint.isEmpty()){
   main.post(()->{if(action.equals("Confirming")){if(autoEnabled&&token==autoToken&&gate.timedOut(SystemClock.elapsedRealtime()))unresolvedAuto("Waiting for verified game response",token);}else unresolvedAuto(action,token);});
   return;
  }
  android.graphics.PointF loc=action.equals("Fix it")||autoRecovering?ToolTarget.artwork(result,image,action):null;
  if(loc==null)loc=ToolTarget.locate(result,image,action);
  if(loc==null){main.post(()->unresolvedAuto("Unable to locate "+action,token));return;}
  long locationDone=SystemClock.elapsedRealtime();
  float tx=x+loc.x*cw/image.getWidth(),ty=y+loc.y*ch/image.getHeight();
  main.post(()->{
   if(!autoEnabled||token!=autoToken||stopped||editing)return;
   if(frameTime<=lastDispatchAt)return; // never use an observation captured before the last gesture
   AutoTapService service=AutoTapService.instance;
   if(service==null||!service.same(autoSession)){disableAuto("Auto stopped: active window changed");return;}
   android.graphics.Point size=new android.graphics.Point();wm.getDefaultDisplay().getRealSize(size);
   if(sw!=size.x||sh!=size.y||sw!=width||sh!=height){disableAuto("Auto stopped: capture coordinates changed");return;}
   long now=SystemClock.elapsedRealtime();if(now-frameTime>1800){autoPhase="SCAN: discarding stale frame";return;}
   // Previous-turn evidence is processed independently above; unrelated OCR changes cannot reset the watchdog.
   // Timeout alone must not prevent the bounded missed-tap recovery in AutoGate.
   int[] ab=new int[2];autoButton.getLocationOnScreen(ab);
   if(new Rect(ab[0],ab[1],ab[0]+autoButton.getWidth(),ab[1]+autoButton.getHeight()).contains((int)tx,(int)ty)){disableAuto("Move Auto button away from tool");return;}
   int[] ob=new int[2];overlay.getLocationOnScreen(ob);
   if(new Rect(ob[0],ob[1],ob[0]+overlay.getWidth(),ob[1]+overlay.getHeight()).contains((int)tx,(int)ty)){disableAuto("Overlay covers tool");return;}
   autoRecovering=false;autoButton.setText("Auto ON");autoButton.setBackgroundColor(0xff146c43);
   if(gesturePending){autoPhase="TAP: awaiting gesture completion";if(flight!=null)flight.waitFor("Waiting for gesture completion");return;}
   if(!gate.offer(action,fingerprint,tx,ty,now)){boolean waiting=gate.waitingFor(fingerprint);autoPhase=waiting?"VERIFY: waiting for changed state":"TARGET: "+action+" located; confirming";if(flight!=null)flight.waitFor(waiting?"Waiting for changed game state":"Confirming target");if(gate.timedOut(now))unresolvedAuto("Waiting for changed game state",token);return;}
   long previousDispatch=lastDispatchAt;lastDispatchAt=now;if(flight!=null){flight.requested(raw,green,action);flight.timing("capture_to_dispatch",action,now-frameTime);flight.timing("recognition_and_planning",action,planningDone-frameTime);flight.timing("target_location",action,locationDone-planningDone);if(previousDispatch>0)flight.timing("between_dispatches",action,now-previousDispatch);}gesturePending=true;autoPhase="TAP: "+action+" @ "+Math.round(tx)+","+Math.round(ty);
   boolean accepted=service.tap(autoSession,new PointF(tx,ty),new Rect(x,y,x+cw,y+ch),ok->{if(flight!=null){flight.event("gesture_result",action,ok?"completed":"cancelled");flight.timing("gesture_callback",action,SystemClock.elapsedRealtime()-now);}if(token!=autoToken)return;gesturePending=false;if(!ok)unresolvedAuto("Gesture cancelled; verify state",token);else autoPhase="VERIFY: gesture completed; checking result";});
   if(!accepted){lastDispatchAt=0;if(flight!=null)flight.event("gesture_result",action,"rejected");gesturePending=false;gate.rejected();unresolvedAuto("Gesture not accepted",token);}
  });
 }
 // Different exposure views preserve red/green game text against blue panels.
 static Bitmap enhance(Bitmap source,boolean invert){
  int w=source.getWidth(),h=source.getHeight();int[] px=new int[w*h];source.getPixels(px,0,w,0,0,w,h);
  for(int i=0;i<px.length;i++){int c=px[i],r=Color.red(c),g=Color.green(c),b=Color.blue(c);
   int luminance=(3*r+5*g+2*b)/10;
   int signal=(r>b+25||g>b+25)?Math.max(r,g):luminance;
   if(b>r+22&&b>g+10)signal=Math.min(signal,75);
   int v=Math.max(0,Math.min(255,(signal-85)*3));
   if(invert)v=255-v;
   px[i]=Color.rgb(v,v,v);
  }
  return Bitmap.createBitmap(px,w,h,Bitmap.Config.ARGB_8888);
 }
 // Use the color of the actual incision digits rather than the nearby bone counts.
 static boolean greenIncision(Text text,Bitmap image){
  java.util.regex.Pattern p=java.util.regex.Pattern.compile("incisions?\\s*[:\\-]?\\s*(\\d+)",java.util.regex.Pattern.CASE_INSENSITIVE);
  for(Text.TextBlock block:text.getTextBlocks())for(Text.Line line:block.getLines()){
   String s=line.getText();java.util.regex.Matcher m=p.matcher(s);
   if(!m.find())continue;
   int pos=0;
   for(Text.Element el:line.getElements()){
    String token=el.getText();int start=s.indexOf(token,pos);if(start<0)continue;pos=start+token.length();
    if(start>m.start(1)||pos<m.end(1))continue;
    Rect r=el.getBoundingBox();if(r==null)continue;
    int l=r.left+(r.width()*(m.start(1)-start))/Math.max(1,token.length()),rr=r.left+(r.width()*(m.end(1)-start))/Math.max(1,token.length());
    int count=0;
    for(int y=Math.max(0,r.top);y<Math.min(image.getHeight(),r.bottom);y++)for(int x=Math.max(0,l);x<Math.min(image.getWidth(),rr);x++){int rgb=image.getPixel(x,y),red=Color.red(rgb),g=Color.green(rgb),b=Color.blue(rgb);if(g>145&&g-red>55&&g-b>35)count++;}
    if(count>=4)return true;
   }
  }return false;
 }

 void requestCrop(){disableAuto("Crop editor");if(!editing&&!stopped){cropRequested=true;publish("Preparing crop preview…");}}
 String cropKey(int w,int h){return w>=h?"landscape":"portrait";}
 void loadCrop(int w,int h){
  android.content.SharedPreferences prefs=getSharedPreferences("visual_crop",MODE_PRIVATE);String key=cropKey(w,h);
  String saved=prefs.getString(key,"");if(saved.equals("auto")){autoLayout=true;return;}
  if(!saved.isEmpty()){try{String[] p=saved.split(",");int[] c=new int[4];for(int j=0;j<4;j++)c[j]=Integer.parseInt(p[j]);if(c[0]>=0&&c[1]>=0&&c[2]<=100&&c[3]<=100&&c[0]<c[2]&&c[1]<c[3]){crop=c;autoLayout=false;}}catch(Exception ignored){}}
 }
 static Bitmap copyPreview(ByteBuffer b,int stride,int px,int w,int h){
  float scale=Math.min(1f,1400f/Math.max(w,h));int ow=Math.max(1,Math.round(w*scale)),oh=Math.max(1,Math.round(h*scale));
  int[] data=new int[ow*oh];for(int y=0;y<oh;y++)for(int x=0;x<ow;x++){int off=(y*h/oh)*stride+(x*w/ow)*px;if(off+2<b.limit())data[y*ow+x]=0xff000000|((b.get(off)&255)<<16)|((b.get(off+1)&255)<<8)|(b.get(off+2)&255);}
  return Bitmap.createBitmap(data,ow,oh,Bitmap.Config.ARGB_8888);
 }
 void showCrop(Bitmap snap,int[] selected,int w,int h){
  preview=snap;
  editor=new CropEditor(this,snap,selected,(next,auto)->{
   if(next!=null||auto){android.content.SharedPreferences.Editor prefs=getSharedPreferences("visual_crop",MODE_PRIVATE).edit();String key=cropKey(w,h);if(auto){prefs.putString(key,"auto");}else{prefs.putString(key,next[0]+","+next[1]+","+next[2]+","+next[3]);}prefs.apply();
    bg.post(()->{autoLayout=auto;if(next!=null)crop=next;panel=null;misses=0;recognitionRetries=0;lastLocate=0;hasHash=false;stability.resetDisplay();});
   }
   dismissCrop();publish("Reading game…");
  });
  WindowManager.LayoutParams lp=new WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.OPAQUE);
  try{wm.addView(editor,lp);}catch(Exception e){dismissCrop();publish("Crop preview unavailable");}
 }
 void dismissCrop(){if(editor!=null){try{wm.removeView(editor);}catch(Exception ignored){}editor=null;}if(preview!=null){preview.recycle();preview=null;}editing=false;cropRequested=false;}
 @Override public void onDestroy(){stopped=true;disableAuto("");if(flight!=null)flight.event("session_end","","capture_stopped");dismissCrop();if(autoButton!=null){try{wm.removeView(autoButton);}catch(Exception ignored){}}if(overlay!=null){try{wm.removeView(overlay);}catch(Exception ignored){}}if(display!=null)display.release();if(reader!=null)reader.close();if(projection!=null)projection.stop();if(recognizer!=null)recognizer.close();if(worker!=null)worker.quitSafely();super.onDestroy();}
}