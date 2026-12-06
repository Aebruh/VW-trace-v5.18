package com.gtlive.assistant;
import android.content.Context;
import android.graphics.*;
import android.view.*;
/** In-memory screenshot preview. Drag the box or its corners; no game input. */
public final class CropEditor extends View {
 public interface Listener {void finish(int[] crop,boolean auto);}
 private final Bitmap screenshot; private final Listener listener;
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final RectF image=new RectF(),box=new RectF();
 private final int[] initial;
 private float lastX,lastY; private int mode=0; private boolean initialized=false;
 public CropEditor(Context c,Bitmap b,int[] crop,Listener l){super(c);screenshot=b;listener=l;initial=crop.clone();setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
 private float dp(float x){return x*getResources().getDisplayMetrics().density;}
 @Override protected void onSizeChanged(int w,int h,int ow,int oh){
  float margin=dp(12),availH=h-dp(110);float scale=Math.min((w-2*margin)/screenshot.getWidth(),availH/screenshot.getHeight());
  float iw=scale*screenshot.getWidth(),ih=scale*screenshot.getHeight();
  image.set((w-iw)/2,dp(42)+(availH-ih)/2,(w+iw)/2,dp(42)+(availH+ih)/2);
  if(!initialized){box.set(image.left+image.width()*initial[0]/100f,image.top+image.height()*initial[1]/100f,image.left+image.width()*initial[2]/100f,image.top+image.height()*initial[3]/100f);initialized=true;}
 }
 @Override protected void onDraw(Canvas c){
  c.drawColor(0xff111827);p.setColor(Color.WHITE);p.setTextSize(dp(16));c.drawText("Drag crop box or corners",dp(12),dp(28),p);
  c.drawBitmap(screenshot,null,image,p);
  p.setColor(0xaa000000);c.drawRect(image.left,image.top,image.right,box.top,p);c.drawRect(image.left,box.bottom,image.right,image.bottom,p);c.drawRect(image.left,box.top,box.left,box.bottom,p);c.drawRect(box.right,box.top,image.right,box.bottom,p);
  p.setColor(0xff65ffb0);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));c.drawRect(box,p);p.setStyle(Paint.Style.FILL);
  for(float x:new float[]{box.left,box.right})for(float y:new float[]{box.top,box.bottom})c.drawCircle(x,y,dp(7),p);
  float y=getHeight()-dp(52);String[] labels={"Cancel","Auto","Save crop"};
  for(int i=0;i<3;i++){float l=getWidth()*i/3f+dp(5),r=getWidth()*(i+1)/3f-dp(5);p.setColor(i==2?0xff17653e:0xff344155);c.drawRoundRect(l,y,r,getHeight()-dp(8),dp(7),dp(7),p);p.setColor(Color.WHITE);p.setTextSize(dp(14));p.setTextAlign(Paint.Align.CENTER);c.drawText(labels[i],(l+r)/2,y+dp(27),p);p.setTextAlign(Paint.Align.LEFT);}
 }
 private float clamp(float v,float lo,float hi){return Math.max(lo,Math.min(hi,v));}
 @Override public boolean onTouchEvent(MotionEvent e){
  float x=e.getX(),y=e.getY();int action=e.getActionMasked();
  if(action==MotionEvent.ACTION_DOWN){lastX=x;lastY=y;
   if(y>getHeight()-dp(55)){mode=10+(int)(3*x/getWidth());return true;}
   float d=dp(28);boolean left=Math.abs(x-box.left)<d,right=Math.abs(x-box.right)<d,top=Math.abs(y-box.top)<d,bottom=Math.abs(y-box.bottom)<d;
   mode=left&&top?1:right&&top?2:left&&bottom?3:right&&bottom?4:box.contains(x,y)?5:0;return true;}
  if(action==MotionEvent.ACTION_MOVE){
   float minX=Math.max(dp(20),image.width()*.08f),minY=Math.max(dp(20),image.height()*.08f);
   if(mode==1||mode==3)box.left=clamp(x,image.left,box.right-minX);
   if(mode==2||mode==4)box.right=clamp(x,box.left+minX,image.right);
   if(mode==1||mode==2)box.top=clamp(y,image.top,box.bottom-minY);
   if(mode==3||mode==4)box.bottom=clamp(y,box.top+minY,image.bottom);
   if(mode==5)box.offset(clamp(x-lastX,image.left-box.left,image.right-box.right),clamp(y-lastY,image.top-box.top,image.bottom-box.bottom));
   lastX=x;lastY=y;invalidate();return true;}
  if(action==MotionEvent.ACTION_UP){
   if(mode==10)listener.finish(null,false);
   if(mode==11)listener.finish(null,true);
   if(mode==12){int[] crop={Math.max(0,(int)Math.floor(100*(box.left-image.left)/image.width())),Math.max(0,(int)Math.floor(100*(box.top-image.top)/image.height())),Math.min(100,(int)Math.ceil(100*(box.right-image.left)/image.width())),Math.min(100,(int)Math.ceil(100*(box.bottom-image.top)/image.height()))};listener.finish(crop,false);}
   mode=0;return true;}
  return true;
 }
}