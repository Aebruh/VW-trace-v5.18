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
  if(end<0)end=lines.size()-1;
  StringBuilder b=new StringBuilder();
  for(int i=Math.max(0,start-6);i<=end;i++)b.append(expand(lines.get(i).getText())).append('\n');
  // Preserve labels separately even if the OCR grouped a row differently.
  for(int i=start;i<=end;i++){
   String s=expand(lines.get(i).getText());
   String rest=s;
   Set<String> labels=new LinkedHashSet<>();
   for(String tool:Engine.TOOLS){String p=Engine.label(tool);if(java.util.regex.Pattern.compile(p,java.util.regex.Pattern.CASE_INSENSITIVE).matcher(s).find()){labels.add(tool);rest=rest.replaceAll("(?i)"+p," ");}}
   if(!labels.isEmpty()&&rest.replaceAll("[\\s\\d!.,:|…]","").isEmpty())for(String tool:labels)b.append(tool).append('\n');
  }
  return FieldRepair.normalize(b.toString());
 }
}