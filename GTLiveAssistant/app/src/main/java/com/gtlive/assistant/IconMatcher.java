package com.gtlive.assistant;
import java.util.*;
/** Small color-template fallback derived from visible practice-game tool artwork.
 * Only searched within an independently recognized surgery dialog. */
public final class IconMatcher {
 static final Map<String,String> TEMPLATES=Map.ofEntries(
 Map.entry("Fix it","9998999aa899bcd899aaa999abcabc9ab9bb89a899999899bccbcc9aaacc8999999aabccbccabc8aa899788abbbccaccabbabb7998988aaabc89a89989999a8988898aa999999999999"),
 Map.entry("Ultrasound","999bcbdddbbbcdddddccc9a9999999999eeedddede999aaa999999dddddddcdaaabbbccc9999a9bccb9beee999999aaaccc999a9a9aa9aa999999999aaa999898999aaaaaa9aa999999"),
 Map.entry("Antibiotics","999999aaa999b99aaaaaa9997779899c7998baaaaa877baa887a98aaac89baa766864753b779c6ab89a9765baa865a99b989a9aa9888643876ad7a88a99999899988c77999999a88a99"),
 Map.entry("Sponge","888898999998999999999888999995ec5995aaa999888ba5ec5ec4ec4cb5999888ca3ec4ec4ec4db4999888984ca3db4db4997899888888986995998a99888888888888888888677666"),
 Map.entry("Anesthetic","888988888999999999999888898786888aaa9aa8998887a68b79998a9abc7888887a69b77999bc9bc7888887a69b79998aa9bc899888796796999999999889888888888888888677666"),
 Map.entry("Stitches","888666999888999d97987888999655999976ea8b86bbbda8a87765da8d97999888da7ea8766ea7776666888999ea8a76999888888888899a87a88899666888889888888888888766666"),
 Map.entry("Scalpel","888988999999999999999888999999999ccc888989888999999888cccaaa888888999999ccc999999888888999bbb999999999888888888888999999999888888888888888888777767"),
 Map.entry("Antiseptic","888999999888999999999888999999cccaaaaaa999888999432774443aaa999888999432684532a99999888999332543533999898888899554332544999889888888888888888aba888"),
 Map.entry("Lab Kit","988998888888898988999aa99aaabb9aaaccaaa999bba7bb9cd9998aa8cd9999997ccaeedddaaa99a9998997bb9dd9aaaaabba999888899999999999aaa898888888888888888777766"),
 Map.entry("Transfusion","8998889bc89a89a89899988899a9aa9bc9aaabc9998889aa8bd967a88aaa9998888abb33c44d55a9a999888999967b32c32a4499988888899998896699a888888888888888888888555"),
 Map.entry("Pins","888888888888988899999888999999deeaaaaaa888888999ded9999aaaaa8899a9bbb999aaaddd999899888999bbb999999999888888aaa999bbb999999888889888888889888888677"),
 Map.entry("Clamp","888888888888888988999888999999999bbbaaa999888999999999abbaaa999888999999cccbccbbb9998889a9ccc999999999999888999aaa999999999988888888888888888888666"),
 Map.entry("Splint","889888888888888988999888999999999998988999888999999877ca9ba8999888999877ca9b98999999888988ca9a87999999998888887977999999999998889888888888888888666"));
 record Match(int x,int y,int width,double score){}
 static int[] smooth(int[] pix,int w,int h){
  int[] a=pix.clone();
  for(int y=1;y<h-1;y++)for(int x=1;x<w-1;x++){
   int r=0,g=0,b=0;
   for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++){int v=pix[(y+j)*w+x+i];r+=v>>16&255;g+=v>>8&255;b+=v&255;}
   a[y*w+x]=(r/9<<16)|(g/9<<8)|b/9;
  }return a;
 }
 static int[] decode(String hex){
  int[] v=new int[49];for(int i=0;i<49;i++){int p=i*3;v[i]=((Character.digit(hex.charAt(p),16)*16+8)<<16)|((Character.digit(hex.charAt(p+1),16)*16+8)<<8)|(Character.digit(hex.charAt(p+2),16)*16+8);}return v;
 }
 static int diff(int a,int b){return Math.abs((a>>16&255)-(b>>16&255))+Math.abs((a>>8&255)-(b>>8&255))+Math.abs((a&255)-(b&255));}
 static Match scan(int[] a,int w,int h,int top,int bottom,int[] t,Match exclude){
  Match best=null;int bestSum=15*147;
  int step=Math.max(2,w/235);
  int min=Math.max(20,(int)(w*.043)),max=Math.min(90,(int)(w*.115));
  for(int size=min;size<=max;size+=2){
   int[] dx=new int[49],dy=new int[49];for(int j=0;j<7;j++)for(int i=0;i<7;i++){dx[j*7+i]=(int)Math.round((i-3)*size*.14);dy[j*7+i]=(int)Math.round((j-3)*size*.115);}
   int rx=size/2+2,ry=(int)(size*.43)+2;
   for(int y=Math.max(top+ry,ry);y<Math.min(bottom-ry,h-ry);y+=step)for(int x=rx;x<w-rx;x+=step){
    if(exclude!=null&&Math.abs(x-exclude.x)+Math.abs(y-exclude.y)<Math.max(size,exclude.width)*.85)continue;
    int sum=0;for(int k=0;k<49;k++){sum+=diff(a[(y+dy[k])*w+x+dx[k]],t[k]);if(sum>=bestSum)break;}
    if(sum<bestSum){bestSum=sum;best=new Match(x,y,size,sum/147.0);}
   }
  }return best;
 }
 // Compare all tool identities at the same image location, not just the
 // requested identity at different locations. Generic gray icons must not
 // masquerade as a specific tool when another identity fits better.
 static double classScore(int[] sample,int[] expected){
  int total=0;for(int i=0;i<49;i++)total+=diff(sample[i],expected[i]);return total/147.0;
 }
 static boolean distinctIdentity(int[] sample,String action){
  String hex=TEMPLATES.get(action);if(hex==null)return false;
  double own=classScore(sample,decode(hex)),other=Double.POSITIVE_INFINITY;
  for(var entry:TEMPLATES.entrySet())if(!entry.getKey().equals(action))other=Math.min(other,classScore(sample,decode(entry.getValue())));
  return own<=12.8&&other-own>=2.0;
 }
 static int[] sample(int[] a,int w,Match m){
  int[] out=new int[49];
  for(int j=0;j<7;j++)for(int i=0;i<7;i++){
   int x=m.x+(int)Math.round((i-3)*m.width*.14),y=m.y+(int)Math.round((j-3)*m.width*.115);
   out[j*7+i]=a[y*w+x];
  }
  return out;
 }
 public static Match locate(int[] pix,int w,int h,int top,int bottom,String action){
  String hex=TEMPLATES.get(action);if(hex==null||w<150||bottom-top<30)return null;
  int[] t=decode(hex),a=smooth(pix,w,h);
  Match best=scan(a,w,h,top,bottom,t,null);
  if(best==null||best.score>12.8||!distinctIdentity(sample(a,w,best),action))return null;
  Match other=scan(a,w,h,top,bottom,t,best);
  if(other!=null&&other.score-best.score<3.0)return null;
  return best;
 }
 public static void main(String[]args){
  for(String t:TEMPLATES.values())if(t.length()!=147)throw new AssertionError("Template length "+t.length());
  int[] blank=new int[400*350];Arrays.fill(blank,0x999999);
  for(String tool:TEMPLATES.keySet())if(locate(blank,400,350,40,300,tool)!=null)throw new AssertionError("Blank matched "+tool);
  int positives=0,negatives=0;
  for(var source:TEMPLATES.entrySet()){
   int[] original=decode(source.getValue());
   // Synthetic sampled-color perturbation. This is deliberately not a
   // claimed real screenshot accuracy measurement.
   for(int shift:new int[]{-4,0,4}){
    int[] colors=original.clone();
    for(int i=0;i<colors.length;i++){
     int v=colors[i],r=Math.max(0,Math.min(255,(v>>16&255)+shift)),g=Math.max(0,Math.min(255,(v>>8&255)+shift)),b=Math.max(0,Math.min(255,(v&255)+shift));
     colors[i]=(r<<16)|(g<<8)|b;
    }
    if(distinctIdentity(colors,source.getKey()))positives++;
    for(String other:TEMPLATES.keySet())if(!other.equals(source.getKey())){
     if(distinctIdentity(colors,other))throw new AssertionError("wrong icon class "+source.getKey()+" -> "+other);
     negatives++;
    }
   }
  }
  if(positives<30)throw new AssertionError("too few unambiguous synthetic matches "+positives);
  System.out.println(TEMPLATES.size()+" template integrity and blank-panel rejection checks passed; "+positives+" accepted synthetic identity samples, "+negatives+" wrong-class comparisons rejected");

 }
}