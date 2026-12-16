package com.codelink.app;
import org.json.*;

public final class SessionCatalogTest {
    private static void check(boolean ok,String why) { if (!ok) throw new AssertionError(why); }
    public static void main(String[] args) throws Exception {
        check(SessionCatalog.visible(null).length() == 0 && SessionCatalog.session(null,"x") == null, "No initial state");
        JSONObject mapped = new JSONObject().put("id","mapped").put("kind","observer").put("status","running").put("observedProcessId",42).put("observedWindowHandle",9999999999L);
        JSONObject free = new JSONObject().put("id","free").put("kind","terminal");
        JSONObject command = new JSONObject().put("sessionId","mapped").put("kind","observer").put("activityCycle",7);
        JSONObject missing = new JSONObject().put("key","unmapped").put("kind","observer").put("processId",8).put("windowHandle",12345678910L);
        JSONObject state = new JSONObject().put("sessions",new JSONArray().put(mapped).put(JSONObject.NULL).put(free))
            .put("commands",new JSONArray().put(command).put(JSONObject.NULL).put(missing));
        JSONArray visible = SessionCatalog.visible(state);
        check(visible.length() == 3, "Mapped session appears once and unmapped/free sessions survive");
        JSONObject first = visible.getJSONObject(0);
        check(first != mapped && "running".equals(mapped.getString("status")), "View changes never mutate host snapshot");
        check("unknown".equals(first.getString("status")) && first.getLong("activityCycle") == 7, "Observer catalogue status overrides with default");
        check("window:42:9999999999".equals(SessionCatalog.reminderId(first)), "Stable observer identity preserves 64-bit handles");
        JSONObject second = visible.getJSONObject(1);
        check("catalog:unmapped".equals(second.getString("id")) && "unknown".equals(second.getString("status")), "Unmapped observer/default state");
        check("window:8:12345678910".equals(SessionCatalog.reminderId(second)), "Unmapped observer identity");
        check(visible.getJSONObject(2) == free && "free".equals(SessionCatalog.reminderId(free)), "Unmapped live session retains object identity");
        check(SessionCatalog.session(state,"missing") == null, "Missing session remains nullable");
        System.out.println("Session catalogue merging, identity, missing values and snapshot isolation passed");
    }
}
