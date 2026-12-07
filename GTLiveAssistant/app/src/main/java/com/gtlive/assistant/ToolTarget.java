package com.gtlive.assistant;
import android.graphics.*;
import com.google.mlkit.vision.text.Text;
import java.util.*;
/** Recognize labels, isolate a unique game target, and find its visual tile. */
public final class ToolTarget {
 static String exact(String raw){return ToolLabels.recognize(raw);}
 static PointF locate(Text text,Bitmap image,String tool){
  GrowpediaPanel.Panel web=GrowpediaPanel.read(text,image);if(web!=null)return web.active().get(tool);
  List<Text.Line> lines=new ArrayList<>();for(Text.TextBlock b:text.getTextBlocks())lines.addAll(b.getLines());
  int top=-1,bottom=image.getHeight();boolean quit=false;
  for(Text.Line l:lines){Rect r=l.getBoundingBox();if(r==null)continue;String t=Engine.flat(FieldRepair.normalize(l.getText()));
   if(t.contains("incisions")||t.contains("bones:"))top=Math.max(top,r.bottom);
   if(t.contains("give up")||t.contains("give up!")){bottom=Math.min(bottom,r.top);quit=true;}
  }
  // The native grid is visually detected each frame. Require three
  // distinct label/slot agreements before using direct geometry.
  // Unlike the legacy route, a missed Give up label is not fatal.
  PointF fast=gridTarget(text,image,lines,tool,top,bottom,false);
  if(fast!=null)return fast;
  if(top<0||!quit||bottom<=top)return null;
  List<Rect> hits=new ArrayList<>();
  for(Text.Line l:lines){
   Rect r=l.getBoundingBox();if(r==null||r.centerY()<=top||r.centerY()>=bottom)continue;
   String line=Engine.flat(FieldRepair.normalize(l.getText()));
   if(ToolLabels.prose(line))continue;
   List<Text.Element> es=l.getElements();
   for(int i=0;i<es.size();i++)for(int j=i;j<Math.min(i+3,es.size());j++){
    StringBuilder s=new StringBuilder();Rect box=null;
    for(int q=i;q<=j;q++){s.append(es.get(q).getText()).append(' ');Rect v=es.get(q).getBoundingBox();if(v!=null){if(box==null)box=new Rect(v);else box.union(v);}}
    if(box==null||!tool.equals(exact(s.toString())))continue;
    boolean duplicate=false;for(Rect h:hits)if(Rect.intersects(h,box)){duplicate=true;break;}if(!duplicate)hits.add(box);
   }
   if(tool.equals(exact(l.getText()))&&hits.stream().noneMatch(h->Rect.intersects(h,r)))hits.add(new Rect(r));
  }
  if(hits.size()!=1)return visual(image,tool,top,bottom);
  Rect label=hits.get(0);

  int w=image.getWidth(),h=image.getHeight();int[] pixels=new int[w*h];image.getPixels(pixels,0,w,0,0,w,h);
  TileGeometry.Box box=TileGeometry.locate((x,y)->pixels[y*w+x],w,h,new TileGeometry.Box(label.left,label.top,label.right,label.bottom),top);
  return box==null?visual(image,tool,top,bottom):new PointF(box.cx(),box.cy());
 }

 static PointF gridTarget(Text text,Bitmap image,List<Text.Line> lines,String tool,int top,int bottom,boolean artwork){
  int wanted=NativeGrid.slot(tool);
  String flat=Engine.flat(FieldRepair.normalize(text.getText()));
  if(wanted<0||top<0||!Engine.nativeTitle(flat)||Engine.pulse(flat).isEmpty()||Engine.status(flat).isEmpty())return null;
  int w=image.getWidth(),h=image.getHeight();int[] pixels=new int[w*h];image.getPixels(pixels,0,w,0,0,w,h);
  NativeGrid.Fit fit=NativeGrid.find(pixels,w,h,top,bottom);
  if(fit==null||fit.cy(wanted)+fit.size()/2>=bottom)return null;
  Set<Integer> aligned=new HashSet<>();boolean disagreement=false;
  for(Text.Line line:lines){
   Rect bounds=line.getBoundingBox();
   if(bounds==null||bounds.centerY()<=top||bounds.centerY()>=bottom||ToolLabels.prose(line.getText()))continue;
   List<Text.Element> elements=line.getElements();
   for(int i=0;i<elements.size();i++)for(int j=i;j<Math.min(elements.size(),i+3);j++){
    StringBuilder name=new StringBuilder();Rect box=null;
    for(int k=i;k<=j;k++){Text.Element e=elements.get(k);name.append(e.getText()).append(' ');Rect v=e.getBoundingBox();if(v!=null){if(box==null)box=new Rect(v);else box.union(v);}}
    int slot=NativeGrid.slot(exact(name.toString()));
    if(slot<0||box==null)continue;
    if(fit.aligned(slot,box.centerX(),box.centerY()))aligned.add(slot);
    else if(fit.aligned(wanted,box.centerX(),box.centerY()))disagreement=true;
   }
  }
  if(disagreement||aligned.size()<3)return null;
  if(aligned.contains(wanted))return new PointF(fit.x(wanted),fit.cy(wanted));
  if(!artwork||!IconMatcher.TEMPLATES.containsKey(tool))return null;
  // Local icon verification is independent of the missing OCR label.
  int[] sample=IconMatcher.sample(pixels,w,new IconMatcher.Match(fit.x(wanted),fit.cy(wanted),fit.size(),0));
  double sum=0,square=0;for(int rgb:sample){double v=((rgb>>16&255)+(rgb>>8&255)+(rgb&255))/3.0;sum+=v;square+=v*v;}
  if(square/sample.length-Math.pow(sum/sample.length,2)<144)return null;
  return IconMatcher.distinctIdentity(sample,tool)?new PointF(fit.x(wanted),fit.cy(wanted)):null;
 }
 static PointF visual(Bitmap image,String tool,int top,int bottom){
  if(!IconMatcher.TEMPLATES.containsKey(tool))return null;
  int w=Math.min(709,image.getWidth()),h=Math.max(1,image.getHeight()*w/image.getWidth());
  Bitmap scaled=w==image.getWidth()?image:Bitmap.createScaledBitmap(image,w,h,true);
  try{
   int[] pix=new int[w*h];scaled.getPixels(pix,0,w,0,0,w,h);
   IconMatcher.Match m=IconMatcher.locate(pix,w,h,top*h/image.getHeight(),bottom*h/image.getHeight(),tool);
   return m==null?null:new PointF(m.x()*image.getWidth()/(float)w,m.y()*image.getHeight()/(float)h);
  }finally{if(scaled!=image)scaled.recycle();}
 }
 static PointF artwork(Text text,Bitmap image,String tool){
  GrowpediaPanel.Panel web=GrowpediaPanel.read(text,image);if(web!=null)return web.active().get(tool);
  int top=-1,bottom=image.getHeight();boolean quit=false,stats=false;
  for(Text.TextBlock b:text.getTextBlocks())for(Text.Line l:b.getLines()){
   Rect r=l.getBoundingBox();if(r==null)continue;String t=Engine.flat(FieldRepair.normalize(l.getText()));
   if(t.contains("incisions")||t.contains("bones:"))top=Math.max(top,r.bottom);
   if(t.contains("pulse")||t.contains("status"))stats=true;
   if(t.contains("give up")){bottom=Math.min(bottom,r.top);quit=true;}
  }
  List<Text.Line> lines=new ArrayList<>();for(Text.TextBlock b:text.getTextBlocks())lines.addAll(b.getLines());
  PointF fast=gridTarget(text,image,lines,tool,top,bottom,true);
  if(fast!=null)return fast;
  return top>=0&&quit&&stats&&bottom>top?visual(image,tool,top,bottom):null;
 }
}