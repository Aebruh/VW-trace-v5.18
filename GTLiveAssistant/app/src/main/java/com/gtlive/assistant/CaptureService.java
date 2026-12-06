package com.gtlive.assistant;
import android.app.*;import android.content.*;import android.content.pm.ServiceInfo;import android.graphics.*;import android.hardware.display.*;import android.media.*;import android.media.projection.*;import android.os.*;import android.view.*;import android.widget.*;import com.google.mlkit.vision.common.InputImage;import com.google.mlkit.vision.text.*;import com.google.mlkit.vision.text.latin.TextRecognizerOptions;import java.nio.ByteBuffer;import java.util.concurrent.atomic.AtomicBoolean;
public class CaptureService extends Service {
 HandlerThread worker;Handler bg,main;MediaProjection projection;VirtualDisplay display;ImageReader reader;TextRecognizer recognizer;WindowManager wm;TextView overlay;int[] crop={0,0,100,100};AtomicBoolean busy=new AtomicBoolean();volatile boolean stopped;long lastStart;long previousHash;boolean hasHash;int width,height,dpi;volatile int generation;final StableAdvice stability=new StableAdvice();int[] panel=null;int misses=0;int recognitionRetries=0;long lastLocate=0;boolean autoLayout=true;boolean explain=false; volatile boolean cropRequested=false,editing=false; CropEditor editor; Bitmap preview;
 @Override public IBinder onBind(Intent i){return null;}
 @Override public int onStartCommand(Intent i,int flags,int id){if(i==null||"stop".equals(i.getAction())){stopSelf();return START_NOT_STICKY;}if(projection!=null){if("crop".equals(i.getAction()))requestCrop();return START_NOT_STICKY;}
 try{main=new Handler(Looper.getMainLooper());NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("live","Live capture",NotificationManager.IMPORTANCE_LOW));PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,CaptureService.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);PendingIntent edit=PendingIntent.getService(this,2,new Intent(this,CaptureService.class).setAction("crop"),PendingIntent.FLAG_IMMUTABLE);Notification note=new Notification.Builder(this,"live").setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("GT Live: screen capture active").addAction(new Notification.Action.Builder(null,"Stop",stop).build()).addAction(new Notification.Action.Builder(null,"Set crop",edit).build()).setOngoing(true).build();startForeground(1,note,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
 int[] requested=i.getIntArrayExtra("crop");if(requested!=null)crop=requested;autoLayout=i.getBooleanExtra("autoLayout",true);explain=i.getBooleanExtra("explain",false);wm=getSystemService(WindowManager.class);overlay=new TextView(this);overlay.setText("Reading game…");overlay.setTextSize(13);overlay.setSingleLine(true);overlay.setTextColor(Color.WHITE);overlay.setBackgroundColor(0xff14241d);overlay.setPadding(10,4,10,4);WindowManager.LayoutParams lp=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);lp.gravity=Gravity.TOP|Gravity.START;lp.y=12;lp.alpha=0.75f;wm.addView(overlay,lp);overlay.setOnClickListener(v->requestCrop());
 worker=new HandlerThread("GT OCR");worker.start();bg=new Handler(worker.getLooper());recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);android.util.DisplayMetrics dm=getResources().getDisplayMetrics();dpi=dm.densityDpi;Rect bounds=wm.getMaximumWindowMetrics().getBounds();width=bounds.width();height=bounds.height();loadCrop(width,height);projection=getSystemService(MediaProjectionManager.class).getMediaProjection(i.getIntExtra("code",0),i.getParcelableExtra("consent"));projection.registerCallback(new MediaProjection.Callback(){@Override public void onStop(){stopSelf();}@Override public void onCapturedContentResize(int w,int h){bg.post(()->resize(w,h));}@Override public void onCapturedContentVisibilityChanged(boolean v){if(!v)publish("Shared game hidden");}},main);reader=newReader(width,height);display=projection.createVirtualDisplay("GT read only",width,height,dpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,bg);
 }catch(Exception e){publish("Capture failed: "+e.getClass().getSimpleName());stopSelf();}return START_NOT_STICKY;}
 ImageReader newReader(int w,int h){ImageReader r=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,2);r.setOnImageAvailableListener(this::onImage,bg);return r;}
 void resize(int w,int h){if(stopped||w<1||h<1||(w==width&&h==height)||display==null)return;generation++;hasHash=false;stability.reset();main.post(()->dismissCrop());loadCrop(w,h);panel=null;misses=0;recognitionRetries=0;lastLocate=0;ImageReader old=reader;reader=newReader(w,h);display.setSurface(null);display.resize(w,h,dpi);display.setSurface(reader.getSurface());old.close();width=w;height=h;}
 void publish(String msg){if(main!=null)main.post(()->{if(!stopped&&overlay!=null)overlay.setText(msg);});}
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
 if(hasHash&&hash==previousHash&&now-lastStart<350&&!stability.needsConfirmation()&&recognitionRetries==0)return;if(!busy.compareAndSet(false,true))return;lastStart=now;previousHash=hash;hasHash=true;final int gen=generation;
 // Copy only the selected rectangle, scaled to a recognition-friendly width.
 int ow=Math.min(cw,1300),oh=Math.max(1,ch*ow/cw);
 Bitmap out=Bitmap.createBitmap(ow,oh,Bitmap.Config.ARGB_8888);
 int[] pixels=new int[ow*oh];byte[] rowBytes=new byte[cw*px];
 for(int row=0;row<oh;row++){int off=(y+row*ch/oh)*stride+x*px;b.position(off);b.get(rowBytes,0,cw*px);
 for(int col=0;col<ow;col++){int k=(col*cw/ow)*px;pixels[row*ow+col]=0xff000000|((rowBytes[k]&255)<<16)|((rowBytes[k+1]&255)<<8)|(rowBytes[k+2]&255);}}
 out.setPixels(pixels,0,ow,0,0,ow,oh);
 // Alternate the raw and contrast-normalized frame when a required field is missing.
 final int retry=recognitionRetries;
 final Bitmap source=retry>0&&ow<1100?Bitmap.createScaledBitmap(out,Math.min(1500,ow*2),Math.max(1,(int)((long)oh*Math.min(1500,ow*2)/ow)),true):out;
 final Bitmap input=retry%3==1?enhance(source,false):retry%3==2?enhance(source,true):source;
 recognizer.process(InputImage.fromBitmap(input,0)).addOnCompleteListener(command->bg.post(command),task->{try{if(!stopped&&gen==generation){String answer="OCR failed";if(task.isSuccessful()){Text result=task.getResult();String raw=LayoutReader.read(result);String flat=Engine.flat(raw);boolean valid=!Engine.pulse(flat).isEmpty()&&!Engine.status(flat).isEmpty()&&!Engine.inc(flat).isEmpty(); boolean urgentPartial=(flat.contains("incisions")||flat.contains("patient")||flat.contains("give up"))&&Engine.available(raw).size()>=2&&(Engine.pulse(flat).equals("extremely weak")||Engine.status(flat).equals("heart stopped"));boolean partialGame=Engine.available(raw).size()>=2&&(flat.contains("diagnosis:")||flat.contains("patient"))&&(flat.contains("incisions")||flat.contains("pulse")||flat.contains("status"));if(valid||urgentPartial||partialGame){misses=0;answer=stability.next(raw,greenIncision(result,source),SystemClock.elapsedRealtime());}else if(flat.contains("surgery failed")||flat.contains("surgery successful")||flat.contains("surgery complete")){stability.reset();misses=0;answer="Case ended";}else{misses++;if(misses>=12)stability.reset();else stability.resetDisplay();answer="Locating panel";}}boolean stalled=answer.startsWith("Reading")||answer.startsWith("Find ")||answer.equals("Locating panel")||answer.equals("OCR failed")||answer.equals("Check completion");recognitionRetries=stalled?Math.min(999,recognitionRetries+1):0;if(stalled&&recognitionRetries>=6)answer="Unresolved: "+answer;publish(answer+" · "+(SystemClock.elapsedRealtime()-now)+"ms"+(explain&&!stability.reason().isEmpty()?" | "+stability.reason():""));}}finally{if(input!=source)input.recycle();if(source!=out)source.recycle();out.recycle();busy.set(false);}});
 }catch(Exception e){busy.set(false);hasHash=false;if(editor==null)editing=false;publish("Check capture / OCR");}}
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

 void requestCrop(){if(!editing&&!stopped){cropRequested=true;publish("Preparing crop preview…");}}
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
 @Override public void onDestroy(){stopped=true;dismissCrop();if(overlay!=null){try{wm.removeView(overlay);}catch(Exception ignored){}}if(display!=null)display.release();if(reader!=null)reader.close();if(projection!=null)projection.stop();if(recognizer!=null)recognizer.close();if(worker!=null)worker.quitSafely();super.onDestroy();}
}