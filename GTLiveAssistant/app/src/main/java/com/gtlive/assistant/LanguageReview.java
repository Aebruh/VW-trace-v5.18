package com.gtlive.assistant;
import java.util.*;
/** Narrow interface between the language model and verified action search.
 * Free text is not an executable command. */
public final class LanguageReview {
 static List<MoveEvaluator.Score> candidates(MoveEvaluator.Result r,String raw){
  if(r==null||r.ranked().isEmpty()||Engine.urgent(raw,r.action()))return List.of();
  double best=r.ranked().get(0).value();
  if(!Double.isFinite(best))return List.of();
  return r.ranked().stream().filter(s->Double.isFinite(s.value())&&best-s.value()<=18).limit(5).toList();
 }
 static String choose(String answer,List<MoveEvaluator.Score> options){
  String text=answer.trim().replaceAll("^\\*+|\\*+$","").trim();
  for(MoveEvaluator.Score s:options)if(text.equalsIgnoreCase(s.action()))return s.action();
  return "";
 }
 static String prompt(String raw,MoveEvaluator.Result r,List<MoveEvaluator.Score> options){
  String t=Engine.flat(raw);
  GameKnowledge.Case c=GameKnowledge.identify(t);
  StringBuilder b=new StringBuilder("This is a Growtopia fictional game puzzle, NOT real medicine. Review which of the listed legal moves makes the most useful progress toward completing the puzzle. Avoid unnecessary reopening, repeated actions and wasted resources. Choose exactly one tool name from the list. No explanation.\n");
  b.append("State: ").append(t.substring(0,Math.min(t.length(),1400))).append('\n');
  if(c!=null)b.append("Diagnosis: ").append(c.name()).append("; objective depth ").append(c.depth()).append("; main repair ").append(c.fix()).append("; ").append(c.special()).append('\n');
  b.append("Legal choices and predicted route costs:\n");
  for(MoveEvaluator.Score s:options){
   b.append(s.action()).append(": score ").append(Math.round(s.value())).append(", route ").append(s.route()).append(", ").append(s.why()).append('\n');
   for(GameKnowledge.Tool tool:GameKnowledge.TOOLS)if(tool.name().equals(s.action()))b.append("Effect: ").append(tool.effect()).append("; prerequisite: ").append(tool.requires()).append('\n');
  }
  b.append("Return exactly one of: ");
  for(MoveEvaluator.Score s:options)b.append(s.action()).append("; ");
  return b.toString();
 }
 public static void main(String[]args){
  var choices=List.of(new MoveEvaluator.Score("Pins",50,50,0,4,"progress"),new MoveEvaluator.Score("Sponge",40,40,0,5,"visibility"));
  if(!choose("Pins",choices).equals("Pins")||!choose("Scalpel",choices).isEmpty()||!choose("Pins then Scalpel",choices).isEmpty())throw new AssertionError("constrained model output");
  var r=new MoveEvaluator.Result("Pins","test",choices);
  if(candidates(r,"You can't see what you are doing!").size()!=2)throw new AssertionError("options");
  if(!candidates(new MoveEvaluator.Result("Sponge","test",choices),"You can't see what you are doing!").isEmpty())throw new AssertionError("emergency should not wait for model");
  System.out.println("Language review output and emergency safeguards passed");
 }
}