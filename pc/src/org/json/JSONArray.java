package org.json;

import java.util.ArrayList;
import java.util.List;

/** 最小 JSONArray：满足 PC 版联机/残局分支编译需要。 */
public class JSONArray {
    private final List<Object> list = new ArrayList<Object>();

    public JSONArray() { }

    public JSONArray put(Object v) { list.add(v); return this; }
    public int length() { return list.size(); }
    public Object get(int i) { return list.get(i); }
    public String getString(int i) { Object v = list.get(i); return v == null ? null : String.valueOf(v); }
    public String optString(int i, String def) { Object v = i < list.size() ? list.get(i) : null; return v == null ? def : String.valueOf(v); }
    public int optInt(int i, int def) { Object v = i < list.size() ? list.get(i) : null; if (v instanceof Number) return ((Number) v).intValue(); try { return Integer.parseInt(String.valueOf(v)); } catch (Exception e) { return def; } }
    public boolean optBoolean(int i, boolean def) { Object v = i < list.size() ? list.get(i) : null; if (v instanceof Boolean) return (Boolean) v; if (v == null) return def; return "true".equals(String.valueOf(v)); }
    public org.json.JSONObject optJSONObject(int i) {
        Object v = i < list.size() ? list.get(i) : null;
        if (v instanceof org.json.JSONObject) return (org.json.JSONObject) v;
        if (v instanceof java.util.Map) {
            org.json.JSONObject j = new org.json.JSONObject();
            for (java.util.Map.Entry<?, ?> e : ((java.util.Map<?, ?>) v).entrySet()) j.put(String.valueOf(e.getKey()), e.getValue());
            return j;
        }
        return null;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(org.json.JSONObject.value(list.get(i)));
        }
        return sb.append(']').toString();
    }
}
