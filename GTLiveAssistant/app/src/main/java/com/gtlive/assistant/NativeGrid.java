package com.gtlive.assistant;
import java.util.*;
/** Current-frame two-row native tile geometry. No absolute screen coordinates. */
final class NativeGrid {
 static final String[] SLOTS={"Defibrillator","Sponge","Anesthetic","Stitches","Scalpel","Ultrasound","Antiseptic","Fix it","Lab Kit","Antibiotics","Transfusion","Splint","Pins","Clamp","Love Mallet"};
 record Fit(double first,double y,double pitch,int support){
  int x(int index){return (int)Math.round(first+(index%9)*pitch);}
  int cy(int index){return (int)Math.round(y+(index>=9?.845*pitch:0));}
  int size(){return (int)Math.round(pitch*.60);}
  boolean aligned(int index,double lx,double ly){return Math.abs(lx-x(index))<=pitch*.18&&Math.abs(ly-(cy(index)+pitch*.43))<=pitch*.23;}
 }
 static int slot(String tool){for(int i=0;i<SLOTS.length;i++)if(SLOTS[i].equals(tool))return i;return -1;}
 static Fit find(int[] pixels,int w,int h,int upper,int lower){
  if(w<200||h<80||pixels.length!=w*h)return null;
  boolean[] gray=new boolean[pixels.length];
  for(int i=0;i<pixels.length;i++){int v=pixels[i],r=v>>16&255,g=v>>8&255,b=v&255;gray[i]=r>75&&r<180&&Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<18;}
  double[] centers=new double[w],widths=new double[w];
  for(int y=Math.max(0,upper);y<Math.min(h-2,lower);y++){
   int n=0;
   for(int x=0;x<w;){if(!gray[y*w+x]){x++;continue;}int l=x;while(x<w&&gray[y*w+x])x++;int rw=x-l;if(rw>=w*.025&&rw<=w*.105){centers[n]=(l+x)/2.0;widths[n++]=rw;}}
   if(n<8)continue;
   for(int i=0;i<n;i++)for(int j=i+7;j<Math.min(i+10,n);j++){
    double a=centers[i],p=(centers[j]-a)/8;if(p<w*.055||p>w*.125)continue;
    int support=0;for(int k=0;k<9;k++)for(int m=0;m<n;m++)if(Math.abs(centers[m]-a-k*p)<=p*.065&&widths[m]>=p*.34&&widths[m]<=p*.75){support++;break;}
    if(support<8)continue;
    for(int yy=(int)(y+p*.80);yy<=Math.min(h-1,(int)(y+p*.94));yy++){
     int second=0;
     for(int k=0;k<6;k++){int l=Math.max(0,(int)(a+k*p-p*.20)),r=Math.min(w,(int)(a+k*p+p*.20));int count=0;for(int x=l;x<r;x++)if(gray[yy*w+x])count++;if(r>l&&count>=.8*(r-l))second++;}
     if(second>=5){Fit fit=new Fit(a,y+p*.245,p,support);if(fit.cy(14)+fit.size()/2< h&&fit.x(8)+fit.size()/2<w)return fit;}
    }
   }
  }
  return null;
 }
}
