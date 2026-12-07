import java.awt.image.BufferedImage;
import java.util.*;

/** Offline, closed-vocabulary crop classifier. Reference crops must be labeled
 * manually. Unknown crops can abstain. No game capture or automation. */
public final class PracticeCropMatcher {
 public static final int W=96,H=24;
 public record Template(String label,boolean[] pixels){}
 public record Match(String label,double distance,double margin,boolean accepted){}
 private final List<Template> references=new ArrayList<>();
 public void add(String label,BufferedImage crop){references.add(new Template(label,normalize(crop)));}
 static boolean[] normalize(BufferedImage img){
  int w=img.getWidth(),h=img.getHeight();
  if(w<1||h<1||w>4096||h>4096)throw new IllegalArgumentException("Invalid crop dimensions");
  int minX=w,minY=h,maxX=-1,maxY=-1;
  boolean[] ink=new boolean[w*h];
  // Prototype assumes pale foreground on a dark practice-card background.
  // A real screenshot corpus must validate or replace this assumption.
  for(int y=0;y<h;y++)for(int x=0;x<w;x++){
   int c=img.getRGB(x,y),r=c>>16&255,g=c>>8&255,b=c&255;
   boolean on=(r+g+b)/3>=155;
   ink[y*w+x]=on;
   if(on){minX=Math.min(minX,x);minY=Math.min(minY,y);maxX=Math.max(maxX,x);maxY=Math.max(maxY,y);}
  }
  boolean[] out=new boolean[W*H];if(maxX<minX)return out;
  int sw=maxX-minX+1,sh=maxY-minY+1;
  double scale=Math.min((W-4.0)/sw,(H-4.0)/sh);
  int dw=Math.max(1,(int)Math.round(sw*scale)),dh=Math.max(1,(int)Math.round(sh*scale));
  int ox=(W-dw)/2,oy=(H-dh)/2;
  for(int y=0;y<dh;y++)for(int x=0;x<dw;x++){
   int sx=minX+Math.min(sw-1,(int)((x+.5)*sw/dw));
   int sy=minY+Math.min(sh-1,(int)((y+.5)*sh/dh));
   out[(y+oy)*W+x+ox]=ink[sy*w+sx];
  }
  return out;
 }
 static double distance(boolean[] a,boolean[] b){
  int mismatches=0,union=0;
  for(int i=0;i<a.length;i++){if(a[i]||b[i])union++;if(a[i]!=b[i])mismatches++;}
  return union==0?1:(double)mismatches/union;
 }
 public Match classify(BufferedImage crop,double maxDistance,double minMargin){
  if(!Double.isFinite(maxDistance)||!Double.isFinite(minMargin)||maxDistance<0||maxDistance>1||minMargin<0||minMargin>1)throw new IllegalArgumentException("Threshold");
  boolean[] pixels=normalize(crop);
  Map<String,Double> scores=new HashMap<>();
  for(var t:references)scores.merge(t.label(),distance(pixels,t.pixels()),Math::min);
  var ranked=new ArrayList<>(scores.entrySet());
  ranked.sort(Comparator.<Map.Entry<String,Double>>comparingDouble(Map.Entry::getValue).thenComparing(Map.Entry::getKey));
  if(ranked.size()<2)return new Match("",1,0,false);
  var best=ranked.get(0);double margin=ranked.get(1).getValue()-best.getValue();
  boolean accepted=best.getValue()<=maxDistance&&margin>=minMargin;
  return new Match(accepted?best.getKey():"",best.getValue(),margin,accepted);
 }
}
