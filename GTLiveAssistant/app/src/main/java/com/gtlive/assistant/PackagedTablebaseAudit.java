package com.gtlive.assistant;
import java.io.*;
import java.util.*;
/** Checks the files which are packaged, not merely an in-memory generator. */
final class PackagedTablebaseAudit {
 public static void main(String[]args)throws Exception{
  if(args.length!=2)throw new IllegalArgumentException("sparse and dense file paths required");
  ReachableTablebase loaded=new ReachableTablebase();
  try(InputStream in=new FileInputStream(args[0])){loaded.load(in);}
  try(InputStream in=new FileInputStream(args[1])){loaded.loadDense(in);}
  if(!loaded.precomputedReady())throw new AssertionError("Dense table not ready");
  SurgeryTablebase dense=new SurgeryTablebase();
  try(InputStream in=new FileInputStream(args[1])){dense.load(in);}
  int sparse=0;
  for(var row:loaded.book.entrySet())for(var entry:row.getValue().entrySet()){
   var state=SurgeryTablebase.decode(entry.getKey());
   if(dense.value(row.getKey().profile(),state)!=entry.getValue())throw new AssertionError("Sparse/dense disagreement "+state);
   sparse++;
  }
  int states=0,finite=0;
  long start=System.nanoTime();
  for(int p=0;p<SurgeryTablebase.PROFILES;p++){
   var profile=SurgeryTablebase.profile(p);
   for(int id=0;id<SurgeryTablebase.N;id++){
    var state=SurgeryTablebase.decode(id);
    int value=loaded.value(null,profile,state);
    if(value!=dense.value(profile,state))throw new AssertionError("Indexed lookup disagreement");
    states++;if(value<SurgeryTablebase.INF)finite++;
   }
  }
  if(!ReachableTablebase.fallback.isEmpty())throw new AssertionError("Unexpected runtime graph generation");
  System.out.printf(Locale.ROOT,"Packaged table audit: %d sparse entries agree, %d dense entries checked, %d finite, %.3f ms total lookup audit; zero runtime graph generation%n",sparse,states,finite,(System.nanoTime()-start)/1e6);
 }
}
