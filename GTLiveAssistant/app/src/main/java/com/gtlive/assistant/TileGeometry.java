package com.gtlive.assistant;
/** Locate the actual rectangular tool tile close to its recognized label.
 * Searches variable sizes and offsets; no fixed grid coordinates.
 */
public final class TileGeometry {
 public record Box(int l,int t,int r,int b){
  int cx(){return (l+r)/2;}int cy(){return (t+b)/2;}
 }
 public interface Pixels{int get(int x,int y);}
 static int diff(int a,int b){return (Math.abs((a>>16&255)-(b>>16&255))+Math.abs((a>>8&255)-(b>>8&255))+Math.abs((a&255)-(b&255)))/3;}
 static double border(Pixels p,int l,int t,int r,int b){
  double left=0,right=0,top=0,bottom=0;
  for(int i=1;i<=5;i++){
   int y=t+(b-t)*i/6,x=l+(r-l)*i/6;
   left+=diff(p.get(l-2,y),p.get(l+2,y));right+=diff(p.get(r-2,y),p.get(r+2,y));
   top+=diff(p.get(x,t-2),p.get(x,t+2));bottom+=diff(p.get(x,b-2),p.get(x,b+2));
  }
  left/=5;right/=5;top/=5;bottom/=5;
  return (left+right+top+bottom)/4+Math.min(Math.min(left,right),Math.min(top,bottom))*.8;
 }
 public static Box locate(Pixels p,int w,int h,Box label,int upper){
  int lh=Math.max(8,label.b-label.t),cx=label.cx(),step=Math.max(1,lh/5);
  double best=0;Box hit=null;
  int minW=Math.max(16,(int)(lh*2.1)),maxW=Math.min(w/3,lh*5);
  int minH=Math.max(15,(int)(lh*1.8)),maxH=Math.min(h/4,lh*4);
  for(int tw=minW;tw<=maxW;tw+=step)for(int th=minH;th<=maxH;th+=step){
   if(tw<.7*th||tw>1.7*th)continue;
   for(int dx=-lh/2;dx<=lh/2;dx+=step)for(int gap=0;gap<=lh*2;gap+=step){
    int l=cx+dx-tw/2,r=l+tw,b=label.t-gap,t=b-th;
    if(l<3||r>=w-3||t<Math.max(3,upper)||b>=h-3)continue;
    double score=border(p,l,t,r,b)-Math.abs(dx)*.8-gap*.12;
    if(score>best){best=score;hit=new Box(l,t,r,b);}
   }
  }
  return best>=24?hit:null;
 }
 public static void main(String[]args){
  for(int size:new int[]{36,54,78}){
   int[] a=new int[500*400];java.util.Arrays.fill(a,0x347f9b);
   int x=174,y=120,h=size*4/5;
   for(int j=y;j<y+h;j++)for(int i=x;i<x+size;i++)a[j*500+i]=0x999999;
   int lh=size/4;
   Box label=new Box(x+2,y+h+lh/2,x+size-2,y+h+lh/2+lh);
   Box found=locate((i,j)->a[j*500+i],500,400,label,20);
   if(found==null||Math.abs(found.cx()-(x+size/2))>size/5||Math.abs(found.cy()-(y+h/2))>h/4)throw new AssertionError("Tile "+size+" "+found);
  }
  if(locate((i,j)->0x347f9b,500,400,new Box(174,200,220,213),20)!=null)throw new AssertionError("Blank tile matched");
  System.out.println("4 variable-layout tile geometry checks passed");
 }
}