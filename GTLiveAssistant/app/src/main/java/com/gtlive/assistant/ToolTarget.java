package com.gtlive.assistant;
import android.graphics.*;
import com.google.mlkit.vision.text.Text;
import java.util.*;
/** Recognize labels, isolate a unique game target, and find its visual tile. */
public final class ToolTarget {
 static String exact(String raw){
  String t=Engine.flat(LayoutReader.expand(raw)).trim().replaceAll("[.…]+$","").trim();
  for(String tool:Engine.TOOLS)if(t.equals(tool.toLowerCase(Locale.ROOT)))return tool;
  for(String[] a:LayoutReader.ALIASES)if(t.equals(a[0]))return a[1];
  return "";
 }
 static PointF locate(Text text,Bitmap image,String tool){
  List<Text.Line> lines=new ArrayList<>();for(Text.TextBlock b:text.getTextBlocks())lines.addAll(b.getLines());
  int top=-1,bottom=image.getHeight();boolean quit=false;
  for(Text.Line l:lines){Rect r=l.getBoundingBox();if(r==null)continue;String t=Engine.flat(l.getText());
   if(t.contains("incisions")||t.contains("bones:"))top=Math.max(top,r.bottom);
   if(t.contains("give up")||t.contains("give up!")){bottom=Math.min(bottom,r.top);quit=true;}
  }
  if(top<0||!quit||bottom<=top)return null;
  List<Rect> hits=new ArrayList<>();
  for(Text.Line l:lines){
   Rect r=l.getBoundingBox();if(r==null||r.centerY()<=top||r.centerY()>=bottom)continue;
   String line=Engine.flat(l.getText());
   if(line.matches(".*(?:you |patient|diagnosis|fever|blood|operation site|incisions|bones|wiki|guide).*"))continue;
   List<Text.Element> es=l.getElements();
   for(int i=0;i<es.size();i++)for(int j=i;j<Math.min(i+3,es.size());j++){
    StringBuilder s=new StringBuilder();Rect box=null;
    for(int q=i;q<=j;q++){s.append(es.get(q).getText()).append(' ');Rect v=es.get(q).getBoundingBox();if(v!=null){if(box==null)box=new Rect(v);else box.union(v);}}
    if(box==null||!tool.equals(exact(s.toString())))continue;
    boolean duplicate=false;for(Rect h:hits)if(Rect.intersects(h,box)){duplicate=true;break;}if(!duplicate)hits.add(box);
   }
   if(tool.equals(exact(l.getText()))&&hits.stream().noneMatch(h->Rect.intersects(h,r)))hits.add(new Rect(r));
  }
  if(hits.size()!=1)return null;
  Rect label=hits.get(0);
  if(tool.equals("Fix it"))return new PointF(label.exactCenterX(),label.exactCenterY());
  int w=image.getWidth(),h=image.getHeight();int[] pixels=new int[w*h];image.getPixels(pixels,0,w,0,0,w,h);
  TileGeometry.Box box=TileGeometry.locate((x,y)->pixels[y*w+x],w,h,new TileGeometry.Box(label.left,label.top,label.right,label.bottom),top);
  return box==null?null:new PointF(box.cx(),box.cy());
 }
}