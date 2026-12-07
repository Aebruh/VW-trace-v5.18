package com.gtlive.assistant;
import android.graphics.Rect;
import com.google.mlkit.vision.text.Text;
import java.util.*;
/** Converts positioned OCR lines into a game observation, independent of arrangement. */
public final class LayoutReader {
 static final String[][] ALIASES={{"anesth","Anesthetic"},{"ultraso","Ultrasound"},{"antisep","Antiseptic"},{"antibio","Antibiotics"},{"transfu","Transfusion"},{"defibri","Defibrillator"}};
 static String expand(String s){
  for(String[] a:ALIASES)s=s.replaceAll("(?i)\\b"+a[0]+"[a-z]*\\s*(?:\\.{1,3}|…)(?![a-z])",a[1]);
  return s;
 }
 static String read(Text result){
  List<Text.Line> lines=new ArrayList<>();
  for(Text.TextBlock b:result.getTextBlocks())lines.addAll(b.getLines());
  // Sort by visual row, then horizontal position. OCR often splits colored
  // numbers from their labels into separate blocks.
  lines.sort(Comparator.comparingInt(l->l.getBoundingBox()==null?0:l.getBoundingBox().centerY()));
  List<List<Text.Line>> rows=new ArrayList<>();
  for(Text.Line line:lines){
   Rect a=line.getBoundingBox();
   List<Text.Line> row=rows.isEmpty()?null:rows.get(rows.size()-1);
   Rect b=row==null?null:row.get(0).getBoundingBox();
   if(a==null||b==null||Math.abs(a.centerY()-b.centerY())>Math.max(3,Math.min(a.height(),b.height())*0.6f)){
    row=new ArrayList<>();rows.add(row);
   }
   row.add(line);
  }
  List<String> visual=new ArrayList<>();
  for(List<Text.Line> row:rows){
   row.sort(Comparator.comparingInt(l->l.getBoundingBox()==null?0:l.getBoundingBox().left));
   StringBuilder joined=new StringBuilder();
   for(Text.Line l:row)joined.append(l.getText()).append(' ');
   visual.add(expand(joined.toString().trim()));
  }
  int start=-1,end=-1;
  for(int i=0;i<visual.size();i++){String s=Engine.flat(visual.get(i));
   if(start<0&&(s.contains("pulse")||s.contains("incisions")||s.contains("surgery failed")||s.contains("surgery successful")))start=i;
   if(s.contains("give up")){end=i;break;}
  }
  if(start<0)return FieldRepair.normalize(result.getText());
  if(end<0)end=visual.size()-1;
  StringBuilder b=new StringBuilder();
  for(int i=Math.max(0,start-6);i<=end;i++)b.append(expand(visual.get(i))).append('\n');
  // Preserve labels separately even if the OCR grouped a row differently.
  for(int i=start;i<=end;i++){
   String s=expand(visual.get(i));
   String rest=s;
   Set<String> labels=new LinkedHashSet<>();
   for(String tool:Engine.TOOLS){String p=Engine.label(tool);if(java.util.regex.Pattern.compile(p,java.util.regex.Pattern.CASE_INSENSITIVE).matcher(s).find()){labels.add(tool);rest=rest.replaceAll("(?i)"+p," ");}}
   if(!labels.isEmpty()&&rest.replaceAll("[\\s\\d!.,:|…]","").isEmpty())for(String tool:labels)b.append(tool).append('\n');
  }
  // Recover isolated OCR-confusable tool labels only inside the recognized
  // tool region, never from feedback prose or rows above patient statistics.
  int toolTop=-1,toolBottom=Integer.MAX_VALUE;
  for(Text.Line line:lines){
   Rect r=line.getBoundingBox();if(r==null)continue;
   String t=Engine.flat(FieldRepair.normalize(line.getText()));
   if(t.contains("incisions")||t.contains("bones:"))toolTop=Math.max(toolTop,r.bottom);
   if(t.contains("give up"))toolBottom=Math.min(toolBottom,r.top);
  }
  if(toolTop>=0&&toolBottom>toolTop&&toolBottom!=Integer.MAX_VALUE){
   Set<String> recovered=new LinkedHashSet<>();
   for(Text.Line line:lines){
    Rect r=line.getBoundingBox();if(r==null||r.centerY()<=toolTop||r.centerY()>=toolBottom||ToolLabels.prose(line.getText()))continue;
    String tool=ToolLabels.recognize(line.getText());
    if(!tool.isEmpty())recovered.add(tool);
   }
   for(String tool:recovered)b.append(tool).append('\n');
  }
  // Match an isolated stock number just above each visible tool label.
  // Do not attach arbitrary row numbers or numbers from patient statistics.
  for(Text.Line label:lines){
   Rect r=label.getBoundingBox();if(r==null)continue;
   if(toolTop<0||toolBottom==Integer.MAX_VALUE||r.centerY()<=toolTop||r.centerY()>=toolBottom)continue;
   String tool=ToolLabels.recognize(label.getText());
   if(tool.isEmpty()||ToolLabels.prose(label.getText()))continue;
   Text.Line best=null;float bestDistance=Float.MAX_VALUE;
   for(Text.Line number:lines){
    Rect q=number.getBoundingBox();if(q==null||q.centerY()<=toolTop||q.centerY()>=toolBottom||!number.getText().trim().matches("\\d{1,3}"))continue;
    float dy=r.centerY()-q.centerY(),dx=Math.abs(r.centerX()-q.centerX());
    if(dy<r.height()*.5f||dy>r.height()*3.5f||dx>Math.max(r.width()*.65f,r.height()*1.5f))continue;
    float distance=dy+dx*2;
    if(distance<bestDistance){bestDistance=distance;best=number;}
   }
   if(best!=null)b.append("Stock ").append(tool).append(' ').append(best.getText().trim()).append('\n');
  }
  return FieldRepair.normalize(b.toString());
 }
}