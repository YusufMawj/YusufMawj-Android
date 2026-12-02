package com.yusufmawj.app;

import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Export / import of local app data (follows, history, bookmarks, playlists, settings). */
final class BackupData {
    private BackupData() {
    }

    static final Set<String> SKIP = new HashSet<>(java.util.Arrays.asList("dls", "seen", "lastSync"));

    static JSONObject toJson(Map<String, ?> all) throws Exception {
        JSONObject data = new JSONObject();
        for (Map.Entry<String, ?> e : all.entrySet()) {
            if (SKIP.contains(e.getKey())) continue;
            Object v = e.getValue();
            JSONObject o = new JSONObject();
            if (v instanceof String) {
                o.put("t", "s");
                o.put("v", v);
            } else if (v instanceof Boolean) {
                o.put("t", "b");
                o.put("v", v);
            } else if (v instanceof Integer) {
                o.put("t", "i");
                o.put("v", ((Integer) v).intValue());
            } else {
                continue;
            }
            data.put(e.getKey(), o);
        }
        JSONObject root = new JSONObject();
        root.put("app", "YusufMawj");
        root.put("format", 1);
        root.put("data", data);
        return root;
    }

    private static String itemKey(Object o) {
        if (o instanceof JSONObject) {
            String u = ((JSONObject) o).optString("url", "");
            if (!u.isEmpty()) return u;
        }
        return String.valueOf(o);
    }

    /** Merges two JSON-array strings: existing first, then new items that are not already there. */
    static String mergeArrays(String existing, String incoming) throws Exception {
        JSONArray a = new JSONArray(existing == null || existing.isEmpty() ? "[]" : existing);
        JSONArray b = new JSONArray(incoming);
        Set<String> have = new HashSet<>();
        for (int i = 0; i < a.length(); i++) have.add(itemKey(a.get(i)));
        for (int i = 0; i < b.length(); i++) {
            Object x = b.get(i);
            if (have.add(itemKey(x))) a.put(x);
        }
        return a.toString();
    }

    /** Returns the values to write. JSON-array strings are merged with existing data; settings overwrite. */
    static Map<String, Object> importMerge(JSONObject root, Map<String, ?> existing) throws Exception {
        if (!"YusufMawj".equals(root.optString("app")) || root.optInt("format") != 1) {
            throw new IllegalArgumentException("Not a YusufMawj backup file");
        }
        JSONObject data = root.getJSONObject("data");
        Map<String, Object> out = new LinkedHashMap<>();
        Iterator<String> it = data.keys();
        while (it.hasNext()) {
            String k = it.next();
            if (SKIP.contains(k)) continue;
            JSONObject o = data.getJSONObject(k);
            String t = o.optString("t");
            if ("s".equals(t)) {
                String v = o.getString("v");
                if (v.startsWith("[")) {
                    Object cur = existing.get(k);
                    out.put(k, mergeArrays(cur instanceof String ? (String) cur : "[]", v));
                } else {
                    out.put(k, v);
                }
            } else if ("b".equals(t)) {
                out.put(k, o.getBoolean("v"));
            } else if ("i".equals(t)) {
                out.put(k, o.getInt("v"));
            }
        }
        return out;
    }
}
