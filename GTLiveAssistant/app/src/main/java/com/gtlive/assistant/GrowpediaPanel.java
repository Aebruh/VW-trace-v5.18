package com.gtlive.assistant;
import android.graphics.*;
import com.google.mlkit.vision.text.Text;
import java.util.*;
/** Growpedia white tool-card adapter. Uses current OCR positions and actual
 * enabled card backgrounds, never treats faded labels as legal actions. */
final class GrowpediaPanel {
 static final String[] ORDER={"Defibrillator","Sponge","Anesthetic","Stitches","Scalpel","Ultrasound","Antiseptic","Fix it","Lab Kit","Antibiotics","Transfusion","Splint","Pins","Clamp"};
 record Card(String name,PointF center){}
 record Panel(String raw,Map<String,PointF> active){}
 static List<Text.Line> lines(Text text){
  List<Text.Line> out=new ArrayList<>();
  for(Text.TextBlock b:text.getTextBlocks())out.addAll(b.getLines());
  out.sort(Comparator.comparingInt(l->l.getBoundingBox()==null?0:l.getBoundingBox().centerY()));return out;
 }
 static String label(String text){
  String t=Engine.flat(text).replaceAll("[.!?]","").trim();
  if(t.equals("defib"))return "Defibrillator";
  return ToolTarget.exact(t);
 }
 static boolean pale(int c){int r=Color.red(c),g=Color.green(c),b=Color.blue(c);return r>=248&&g>=246&&b>=239&&Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<=18;}
 static double white(Bitmap image,float x,float y,float rx,float ry){
  int count=0,bright=0;
  for(int j=-5;j<=5;j++)for(int i=-5;i<=5;i++){
   int px=Math.round(x+i*rx/5),py=Math.round(y+j*ry/5);
   if(px<0||py<0||px>=image.getWidth()||py>=image.getHeight())continue;
   count++;if(pale(image.getPixel(px,py)))bright++;
  }
  return count==0?0:bright/(double)count;
 }
 static Panel read(Text text,Bitmap image){
  List<Text.Line> lines=lines(text);Rect tray=null,log=null,inc=null,pulse=null;int start=-1;
  for(Text.Line l:lines){
   Rect r=l.getBoundingBox();if(r==null)continue;String t=Engine.flat(l.getText());
   if(t.contains("surgical tool tray")||t.contains("tool tray"))tray=new Rect(r);
   if(t.contains("operating log"))log=new Rect(r);
   if(t.contains("incisions"))inc=new Rect(r);
   if(t.contains("pulse:")||t.contains("pulse "))pulse=new Rect(r);
   if(t.matches(".*\\b(?:surg|train)\\s*[-– ]\\s*e\\b.*")&&!t.contains("simulator"))start=r.top;
  }
  if(tray==null||log==null||inc==null||pulse==null||log.top<=tray.bottom||inc.bottom>tray.top||pulse.top>tray.top)return null;
  int top=tray.bottom,bottom=log.top;float h=bottom-top;
  if(h<30)return null;
  Map<String,PointF> active=new LinkedHashMap<>();
  Map<String,Rect> known=new HashMap<>();
  for(Text.Line l:lines){
   Rect r=l.getBoundingBox();if(r==null||r.centerY()<=top||r.centerY()>=bottom)continue;
   String name=label(l.getText());if(!name.isEmpty())known.put(name,new Rect(r));
   List<Text.Element> elements=l.getElements();
   for(int i=0;i<elements.size();i++)for(int k=i;k<Math.min(i+3,elements.size());k++){
    StringBuilder s=new StringBuilder();Rect box=null;
    for(int j=i;j<=k;j++){Text.Element e=elements.get(j);s.append(e.getText()).append(' ');Rect q=e.getBoundingBox();if(q!=null){if(box==null)box=new Rect(q);else box.union(q);}}
    if(box==null)continue;name=label(s.toString());if(!name.isEmpty())known.putIfAbsent(name,box);
   }
  }
  // Fit seven-column, two-row grid only if OCR corroborates geometry.
  // Other responsive layouts still use independently recognized labels.
  List<Double> steps=new ArrayList<>(),origins=new ArrayList<>(),rows0=new ArrayList<>(),rows1=new ArrayList<>();
  for(int i=0;i<14;i++)for(int j=i+1;j<14;j++)if(i/7==j/7&&known.containsKey(ORDER[i])&&known.containsKey(ORDER[j])){
   Rect a=known.get(ORDER[i]),b=known.get(ORDER[j]);
   if(Math.abs(a.centerY()-b.centerY())<h*.12&&b.centerX()>a.centerX())steps.add((b.centerX()-a.centerX())/(double)(j-i));
  }
  if(!steps.isEmpty()){
   double dx=median(steps);
   for(int i=0;i<14;i++){Rect r=known.get(ORDER[i]);if(r!=null){origins.add(r.centerX()-i%7*dx);(i<7?rows0:rows1).add((double)r.centerY());}}
   if(known.size()>=4&&!rows0.isEmpty()&&!rows1.isEmpty()&&dx>=image.getWidth()*.07&&dx<=image.getWidth()*.18){
    double x0=median(origins),y0=median(rows0),y1=median(rows1),dy=y1-y0;boolean consistent=dy>h*.22&&dy<h*.65&&x0-dx*.42>=0&&x0+6.42*dx<image.getWidth();
    for(int i=0;i<14;i++){Rect r=known.get(ORDER[i]);if(r!=null&&(Math.abs(r.centerX()-(x0+i%7*dx))>dx*.22||Math.abs(r.centerY()-(i<7?y0:y1))>dy*.2))consistent=false;}
    if(consistent)for(int i=0;i<14;i++){
     float x=(float)(x0+i%7*dx),y=(float)((i<7?y0:y1)-dy*.25);
     if(white(image,x,y,(float)(dx*.40),(float)(dy*.36))>.43)active.put(ORDER[i],new PointF(x,y));
    }
   }
  }
  if(active.isEmpty())for(var e:known.entrySet()){
   Rect r=e.getValue();float y=r.centerY()-Math.max(r.height()*2,h*.14f),x=r.centerX();
   if(white(image,x,y,Math.max(r.width()*.6f,h*.12f),h*.12f)>.43)active.put(e.getKey(),new PointF(x,r.centerY()));
  }
  // Keep only current case, excluding settings, faded labels and historical log.
  StringBuilder raw=new StringBuilder("Growpedia panel\n");
  int begin=start>=0?start:Math.max(0,pulse.top-Math.round(h*.45f));
  for(Text.Line l:lines){Rect r=l.getBoundingBox();if(r!=null&&r.top>=begin&&r.bottom<=tray.top)raw.append(l.getText()).append('\n');}
  raw.append("Growpedia enabled:");
  for(String tool:active.keySet())raw.append(" ").append(tool).append(";");
  raw.append('\n');
  for(Text.Line l:lines){Rect r=l.getBoundingBox();if(r!=null&&Math.abs(r.centerY()-log.centerY())<=Math.max(r.height(),log.height())){
   String entry=Engine.get(Engine.flat(l.getText()),"(\\d+)\\s+entr(?:y|ies)");
   if(!entry.isEmpty())raw.append("Growpedia log count: ").append(entry).append('\n');
  }}
  return new Panel(FieldRepair.normalize(raw.toString()),active);
 }
 static double median(List<Double> v){Collections.sort(v);return v.get(v.size()/2);}
}