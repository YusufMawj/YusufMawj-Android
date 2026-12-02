package com.yusufmawj.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.HashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class BackupDataTest {
    private static Map<String, Object> sample() {
        Map<String, Object> m = new HashMap<>();
        m.put("subs", "[{\"url\":\"https://youtube.com/channel/A\",\"name\":\"A\"}]");
        m.put("maxh", 720);
        m.put("bg", true);
        m.put("cc", "EG");
        m.put("dls", "[{\"x\":1}]");
        m.put("seen", "ignored");
        return m;
    }

    @Test
    public void exportSkipsDownloadsAndSeen() throws Exception {
        JSONObject r = BackupData.toJson(sample());
        JSONObject d = r.getJSONObject("data");
        assertFalse(d.has("dls"));
        assertFalse(d.has("seen"));
        assertTrue(d.has("subs"));
        assertEquals("YusufMawj", r.getString("app"));
    }

    @Test
    public void roundTripIntoEmptyApp() throws Exception {
        Map<String, Object> out = BackupData.importMerge(BackupData.toJson(sample()), new HashMap<String, Object>());
        assertEquals(720, out.get("maxh"));
        assertEquals(true, out.get("bg"));
        assertEquals("EG", out.get("cc"));
        assertEquals(1, new JSONArray((String) out.get("subs")).length());
    }

    @Test
    public void importMergesSubsWithoutDuplicates() throws Exception {
        Map<String, Object> cur = new HashMap<>();
        cur.put("subs", "[{\"url\":\"https://youtube.com/channel/A\",\"name\":\"A\"},{\"url\":\"https://youtube.com/channel/B\",\"name\":\"B\"}]");
        Map<String, Object> out = BackupData.importMerge(BackupData.toJson(sample()), cur);
        JSONArray a = new JSONArray((String) out.get("subs"));
        assertEquals(2, a.length());
    }

    @Test
    public void importAddsNewSubsKeepsExisting() throws Exception {
        Map<String, Object> cur = new HashMap<>();
        cur.put("subs", "[{\"url\":\"https://youtube.com/channel/Z\",\"name\":\"Z\"}]");
        Map<String, Object> out = BackupData.importMerge(BackupData.toJson(sample()), cur);
        JSONArray a = new JSONArray((String) out.get("subs"));
        assertEquals(2, a.length());
        assertEquals("Z", a.getJSONObject(0).getString("name"));
    }

    @Test
    public void rejectsForeignFile() throws Exception {
        try {
            BackupData.importMerge(new JSONObject("{\"app\":\"other\",\"format\":1,\"data\":{}}"), new HashMap<String, Object>());
            fail("expected exception");
        } catch (IllegalArgumentException expected) {
        }
    }

    @Test
    public void importIgnoresDownloadsKey() throws Exception {
        JSONObject root = BackupData.toJson(sample());
        root.getJSONObject("data").put("dls", new JSONObject("{\"t\":\"s\",\"v\":\"[1]\"}"));
        assertFalse(BackupData.importMerge(root, new HashMap<String, Object>()).containsKey("dls"));
    }
}
