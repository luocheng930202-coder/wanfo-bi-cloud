package com.wanfo.bi.ai;

import java.util.*;
import java.util.function.*;

/** Server-owned plan: no client/model supplied tool names, identity or executable text. */
public final class AiExecutionPlan {
 enum Step { READ_AUTHORIZED_EVIDENCE, GENERATE_ANSWER, RECHECK_AUTHORIZED_EVIDENCE }
 public record Receipt(String step,String status,long durationMs) {}
 private final LongSupplier clock;private final Runnable guard;private final long started;
 private final List<Receipt> receipts=new ArrayList<>();private int next;
 private boolean failed;
 static final long LIMIT_NANOS=95_000_000_000L;
 AiExecutionPlan(Runnable guard){this(guard,System::nanoTime);}
 AiExecutionPlan(Runnable guard,LongSupplier clock){this.guard=guard;this.clock=clock;this.started=clock.getAsLong();}
 private void check(){try{if(failed||Thread.currentThread().isInterrupted()||clock.getAsLong()-started>=LIMIT_NANOS)throw new IllegalStateException("执行已取消或超过时限");guard.run();}catch(RuntimeException error){failed=true;throw error;}}
 <T>T execute(Step step,Supplier<T> action){
  if(next>=Step.values().length||step!=Step.values()[next])throw new IllegalStateException("执行步骤不合法");
  check();long start=clock.getAsLong();
  try{T result=action.get();check();receipts.add(new Receipt(step.name(),"SUCCEEDED",Math.max(0,(clock.getAsLong()-start)/1_000_000)));next++;return result;}
  catch(RuntimeException error){failed=true;receipts.add(new Receipt(step.name(),"FAILED",Math.max(0,(clock.getAsLong()-start)/1_000_000)));throw error;}
 }
 List<Receipt> completed(){check();if(next!=Step.values().length)throw new IllegalStateException("执行尚未完成");return List.copyOf(receipts);}
}
