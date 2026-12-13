package com.codelink.app;
import java.util.*;
public final class WorkspaceStatsTest {
 private static ReminderState.Item item(String id,String group,String status){return new ReminderState.Item(id,group,status,"","");}
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 public static void main(String[] args){
  List<ReminderState.Item> tasks=Arrays.asList(item("one","B","running"),item("two","B","approval"),item("three","A","input"),item("four","B","unknown"));
  WorkspaceStats active=WorkspaceStats.from(tasks);
  check(active.running==1&&active.waiting==2&&active.batchDone==0&&active.batchTotal==3,"Active and pending totals must include both groups");
  WorkspaceStats finished=WorkspaceStats.from(Arrays.asList(item("one","B","completed"),item("two","B","completed"),item("three","A","completed"),item("four","B","unknown")));
  check(finished.running==0&&finished.waiting==0&&finished.batchDone==2&&finished.batchTotal==3,"Only completed tasks advance B progress");
  WorkspaceStats joined=WorkspaceStats.from(Arrays.asList(item("one","B","completed")));
  check(joined.batchDone==1&&joined.batchTotal==1,"Joining after completion must still show the actual B total");
  WorkspaceStats moved=WorkspaceStats.from(Arrays.asList(item("one","A","completed"),item("two","B","failed")));
  check(moved.batchDone==0&&moved.batchTotal==1,"Group changes and failures update progress without false completion");
  WorkspaceStats empty=WorkspaceStats.from(Collections.emptyList());
  check(empty.running==0&&empty.waiting==0&&empty.batchTotal==0,"Removing all terminals clears totals");
  System.out.println("WorkspaceStats: live transitions, existing completed tasks, group changes, failures and removal passed");
 }
}
