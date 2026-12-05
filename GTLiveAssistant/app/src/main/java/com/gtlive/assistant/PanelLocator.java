package com.gtlive.assistant;
/** Layout detector based on the visible blue game dialog. No fixed screen positions. */
public final class PanelLocator {
 public static final int GW=160,GH=120;
 public static boolean blue(int r,int g,int b){return g-r>20&&b-r>35&&g>65&&g<185&&b<220&&b>=g-8;}
 public static int[] locate(boolean[] raw,int w,int h){
  if(raw.length!=w*h)return null;
  boolean[] dil=new boolean[raw.length],m=new boolean[raw.length],seen=new boolean[raw.length];
  for(int y=0;y<h;y++)for(int x=0;x<w;x++){boolean hit=false;for(int yy=Math.max(0,y-2);yy<=Math.min(h-1,y+2)&&!hit;yy++)for(int xx=Math.max(0,x-2);xx<=Math.min(w-1,x+2);xx++)if(raw[yy*w+xx]){hit=true;break;}dil[y*w+x]=hit;}
  for(int y=0;y<h;y++)for(int x=0;x<w;x++){boolean ok=true;for(int yy=Math.max(0,y-2);yy<=Math.min(h-1,y+2)&&ok;yy++)for(int xx=Math.max(0,x-2);xx<=Math.min(w-1,x+2);xx++)if(!dil[yy*w+xx]){ok=false;break;}m[y*w+x]=ok;}
  int[] q=new int[m.length];int[] best=null;double score=0;
  for(int start=0;start<m.length;start++){
   if(!m[start]||seen[start])continue;int n=1,i=0;seen[start]=true;q[0]=start;int l=w,r=0,t=h,b=0;int[] rows=new int[h],cols=new int[w];
   while(i<n){int k=q[i++],x=k%w,y=k/w;rows[y]++;cols[x]++;l=Math.min(l,x);r=Math.max(r,x);t=Math.min(t,y);b=Math.max(b,y);
    for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){if(dx==0&&dy==0)continue;int xx=x+dx,yy=y+dy;if(xx<0||yy<0||xx>=w||yy>=h)continue;int z=yy*w+xx;if(m[z]&&!seen[z]){seen[z]=true;q[n++]=z;}}
   }
   int maxRow=0,maxCol=0;for(int v:rows)maxRow=Math.max(maxRow,v);for(int v:cols)maxCol=Math.max(maxCol,v);
   while(t<b&&rows[t]<maxRow*.40)t++;while(b>t&&rows[b]<maxRow*.40)b--;
   while(l<r&&cols[l]<maxCol*.40)l++;while(r>l&&cols[r]<maxCol*.40)r--;
   int bw=r-l+1,bh=b-t+1;double fill=0;for(int y=t;y<=b;y++)for(int x=l;x<=r;x++)if(m[y*w+x])fill++;
   double density=fill/(bw*bh);
   if(bw<w*.35||bh<h*.12||density<.55)continue;
   double value=fill*density;if(value>score){score=value;best=new int[]{Math.max(0,l-3),Math.max(0,t-3),Math.min(w,r+4),Math.min(h,b+4)};}
  }
  return best;
 }
 public static void main(String[]args){
  for(int[] bounds:new int[][]{{22,15,138,105},{18,31,143,67},{35,5,145,55}}){
   boolean[] m=new boolean[GW*GH];for(int y=bounds[1];y<bounds[3];y++)for(int x=bounds[0];x<bounds[2];x++)m[y*GW+x]=true;
   int[] a=locate(m,GW,GH);if(a==null||a[0]>bounds[0]||a[1]>bounds[1]||a[2]<bounds[2]||a[3]<bounds[3])throw new AssertionError("Panel bounds");
  }
  if(locate(new boolean[GW*GH],GW,GH)!=null)throw new AssertionError("Blank panel");
  System.out.println("4 layout fixtures passed");
 }
}