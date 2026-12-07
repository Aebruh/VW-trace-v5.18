package com.gtlive.assistant;
import android.accessibilityservice.*;
import android.graphics.*;
import android.view.accessibility.*;
import android.os.*;
import java.util.*;
/** Explicit user-enabled gesture dispatcher. No background or cross-app session. */
public final class AutoTapService extends AccessibilityService {
 static volatile AutoTapService instance;
 static final class Session {final String pkg;final int window;Session(String p,int w){pkg=p;window=w;}}
 @Override protected void onServiceConnected(){instance=this;}
 @Override public void onAccessibilityEvent(AccessibilityEvent e){}
 @Override public void onInterrupt(){}
 @Override public void onDestroy(){if(instance==this)instance=null;super.onDestroy();}
 Session current(){
  AccessibilityNodeInfo r=getRootInActiveWindow();if(r==null)return null;
  try{CharSequence p=r.getPackageName();if(p==null||p.toString().equals(getPackageName())||p.toString().equals("com.android.systemui")||p.toString().equals("com.android.settings"))return null;return new Session(p.toString(),r.getWindowId());}finally{r.recycle();}
 }
 boolean same(Session s){Session now=current();return now!=null&&s!=null&&s.pkg.equals(now.pkg)&&s.window==now.window;}
 interface Result{void done(boolean ok);}
 boolean tap(Session s,PointF point,Rect bounds,Result result){
  if(!Float.isFinite(point.x)||!Float.isFinite(point.y)||!same(s)||!bounds.contains((int)point.x,(int)point.y))return false;
  AccessibilityNodeInfo root=getRootInActiveWindow();if(root==null)return false;try{CharSequence pkg=root.getPackageName();if(pkg==null||!s.pkg.contentEquals(pkg)||root.getWindowId()!=s.window)return false;Rect visible=new Rect();root.getBoundsInScreen(visible);if(!visible.contains((int)point.x,(int)point.y))return false;}finally{root.recycle();}
  Path p=new Path();p.moveTo(point.x,point.y);
  return dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p,0,55)).build(),new GestureResultCallback(){
   @Override public void onCompleted(GestureDescription g){result.done(true);}
   @Override public void onCancelled(GestureDescription g){result.done(false);}
  },new Handler(Looper.getMainLooper()));
 }
}