package com.gtlive.assistant;
import java.util.*;
/** Small color-template fallback derived from visible practice-game tool artwork.
 * Only searched within an independently recognized surgery dialog. */
public final class IconMatcher {
 static final Map<String,String> TEMPLATES=Map.of(
 "Fix it","9998999aa899bcd899aaa999abcabc9ab9bb89a899999899bccbcc9aaacc8999999aabccbccabc8aa899788abbbccaccabbabb7998988aaabc89a89989999a8988898aa999999999999",
 "Ultrasound","999bcbdddbbbcdddddccc9a9999999999eeedddede999aaa999999dddddddcdaaabbbccc9999a9bccb9beee999999aaaccc999a9a9aa9aa999999999aaa999898999aaaaaa9aa999999",
 "Antibiotics","999999aaa999b99aaaaaa9997779899c7998baaaaa877baa887a98aaac89baa766864753b779c6ab89a9765baa865a99b989a9aa9888643876ad7a88a99999899988c77999999a88a99");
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
 public static Match locate(int[] pix,int w,int h,int top,int bottom,String action){
  String hex=TEMPLATES.get(action);if(hex==null||w<150||bottom-top<30)return null;
  int[] t=decode(hex),a=smooth(pix,w,h);
  Match best=scan(a,w,h,top,bottom,t,null);
  if(best==null||best.score>12.8)return null;
  Match other=scan(a,w,h,top,bottom,t,best);
  if(other!=null&&other.score-best.score<3.0)return null;
  return best;
 }
 public static void main(String[]args){
  for(String t:TEMPLATES.values())if(t.length()!=147)throw new AssertionError("Template length "+t.length());
  int[] blank=new int[400*350];Arrays.fill(blank,0x999999);
  for(String tool:TEMPLATES.keySet())if(locate(blank,400,350,40,300,tool)!=null)throw new AssertionError("Blank matched "+tool);
  System.out.println("3 template integrity and 3 blank-panel rejection checks passed");
 }
}