package com.codelink.app;

import java.nio.file.*;
import java.util.*;

/** Fixtures were exported by the original Java implementation before migration. */
public final class MigrationCompatibilityTest {
    private static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }
    private static ReminderState restore(String name) throws Exception {
        ReminderState state = new ReminderState();
        state.restore(new String(Files.readAllBytes(Paths.get("android/tests/fixtures/java-" + name + ".properties")), "UTF-8"));
        return state;
    }
    private static ReminderState.Item i(String id,String group,String status,String turn,String request) {
        return new ReminderState.Item(id,group,status,turn,request);
    }
    public static void main(String[] args) throws Exception {
        ReminderState state = restore("partly-read");
        check(state.unread("one") == null && state.unread("two") != null && state.batchUnread(), "Java partial read survives");
        String previous = state.batchNoticeKey();
        check(state.update(Arrays.asList(i("one","B","completed","1",""), i("two","B","completed","1","")),true).isEmpty(), "No duplicate restored completion");
        state.acknowledge("two"); check(!state.batchUnread(), "Last unread member clears summary");
        state.update(Arrays.asList(i("one","B","running","2",""),i("two","B","running","2","")),true);
        state.update(Arrays.asList(i("one","B","completed","2",""),i("two","B","completed","2","")),true);
        check(!previous.equals(state.batchNoticeKey()) && state.batchUnread(), "Next batch advances persisted counter");

        state = restore("pending-request");
        check(state.unread("pc") != null, "Uncertain state retains Java request");
        check(state.update(Arrays.asList(i("pc","A","approval","turn","request-1")),true).isEmpty(), "Restored request deduplication");
        state.update(Arrays.asList(i("pc","A","running","turn","")),true);
        check(state.unread("pc") == null, "Desktop resolution clears Java request");
        check(state.update(Arrays.asList(i("pc","A","approval","turn","request-2")),true).size() == 1, "New request still alerts");

        state = restore("failed-batch");
        check("failed".equals(state.unread("two").kind) && !state.batchUnread(), "Java failed batch remains incomplete");
        state.update(Arrays.asList(i("one","B","completed","2",""),i("two","B","running","3","")),true);
        List<ReminderState.Notice> notes = state.update(Arrays.asList(i("one","B","completed","2",""),i("two","B","completed","3","")),true);
        check(notes.size() == 1 && "batch".equals(notes.get(0).kind), "Retry completes restored batch");

        OutputCache cache = new OutputCache();
        char[] chars = new char[120000]; Arrays.fill(chars, 'x');
        cache.accept("", new String(chars), false);
        check(cache.text().length() == 120000, "Threshold is exclusive");
        cache.accept("", "y", false);
        check(cache.text().length() == 100000 && cache.text().endsWith("y"), "Threshold crossing keeps latest UTF-16 units");
        cache.accept("other", "", false); check(cache.text().isEmpty(), "Empty replacement cannot retain previous session");
        state.restore(null); state.restore(""); state.restore("s.bad=running\nq.bad=invalid");
        System.out.println("Legacy Java fixtures, request/batch recovery and cache boundaries passed");
    }
}
