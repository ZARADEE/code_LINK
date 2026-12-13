package com.codelink.app;
import java.util.List;

/** Screen totals are separate from the reminder engine's current batch. */
public final class WorkspaceStats {
 public final int waiting,running,batchDone,batchTotal;
 private WorkspaceStats(int waiting,int running,int done,int total){this.waiting=waiting;this.running=running;batchDone=done;batchTotal=total;}
 public static WorkspaceStats from(List<ReminderState.Item> items){
  int waiting=0,running=0,done=0,total=0;
  for(ReminderState.Item item:items){
   if(item.status.equals("approval")||item.status.equals("input"))waiting++;
   if(item.status.equals("running"))running++;
   if(item.group.equals("B")){total++;if(item.status.equals("completed"))done++;}
  }
  return new WorkspaceStats(waiting,running,done,total);
 }
}
