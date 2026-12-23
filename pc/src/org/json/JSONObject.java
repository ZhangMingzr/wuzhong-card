package org.json;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 最小 JSONObject：仅满足本工程联机分支的编译与序列化需要（PC 版不启用联机）。
 */
public class JSONObject {
    private final Map<String, Object> map = new LinkedHashMap<String, Object>();

    public JSONObject() { }

    /** 从 JSON 文本粗略解析（PC 版只用于残局恢复，够用即可） */
    public JSONObject(String json) {
        try { parse(new JsonReader(json)); } catch (Throwable ignored) { }
    }

    private static class JsonReader {
        final String s; int i = 0;
        JsonReader(String s) { this.s = s; }
        void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
        Object val() {
            ws();
            if (i >= s.length()) return null;
            char c = s.charAt(i);
            if (c == '{') { i++; Map<String, Object> m = new LinkedHashMap<String, Object>(); ws(); if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
                while (i < s.length()) { ws(); String k = (String) val(); ws(); if (i < s.length() && s.charAt(i) == ':') i++; Object v = val(); m.put(k, v); ws(); if (i < s.length() && s.charAt(i) == ',') { i++; continue; } if (i < s.length() && s.charAt(i) == '}') { i++; break; } break; }
                return m; }
            if (c == '[') { i++; java.util.List<Object> l = new java.util.ArrayList<Object>(); ws(); if (i < s.length() && s.charAt(i) == ']') { i++; return l; }
                while (i < s.length()) { l.add(val()); ws(); if (i < s.length() && s.charAt(i) == ',') { i++; continue; } if (i < s.length() && s.charAt(i) == ']') { i++; break; } break; }
                return l; }
            if (c == '"') { i++; StringBuilder b = new StringBuilder(); while (i < s.length()) { char ch = s.charAt(i++); if (ch == '\\') { if (i < s.length()) b.append(s.charAt(i++)); } else if (ch == '"') break; else b.append(ch); } return b.toString(); }
            int st = i;
            while (i < s.length() && "-+.0123456789eEtruefalsn".indexOf(s.charAt(i)) >= 0) i++;
            String t = s.substring(st, i);
            if ("true".equals(t)) return Boolean.TRUE;
            if ("false".equals(t)) return Boolean.FALSE;
            if ("null".equals(t) || t.isEmpty()) return null;
            try { return Double.valueOf(t); } catch (Exception e) { return t; }
        }
    }

    @SuppressWarnings("unchecked")
    private void parse(JsonReader r) {
        Object o = r.val();
        if (o instanceof Map) map.putAll((Map<String, Object>) o);
    }

    public JSONObject put(String key, Object value) {
        map.put(key, value);
        return this;
    }

    public Object get(String key) {
        if (!map.containsKey(key)) return null;
        return map.get(key);
    }

    public int optInt(String key) { return optInt(key, 0); }

    public int optInt(String key, int def) {
        Object v = map.get(key);
        if (v instanceof Number) return ((Number) v).intValue();
        try { return Integer.parseInt(String.valueOf(v)); } catch (Exception e) { return def; }
    }

    public boolean optBoolean(String key) { return optBoolean(key, false); }

    public boolean optBoolean(String key, boolean def) {
        Object v = map.get(key);
        if (v instanceof Boolean) return (Boolean) v;
        if (v == null) return def;
        return "true".equals(String.valueOf(v));
    }

    public org.json.JSONArray optJSONArray(String key) {
        Object v = map.get(key);
        if (v instanceof org.json.JSONArray) return (org.json.JSONArray) v;
        if (v instanceof java.util.List) {
            org.json.JSONArray a = new org.json.JSONArray();
            for (Object o : (java.util.List<?>) v) a.put(o);
            return a;
        }
        return null;
    }

    public JSONObject optJSONObject(String key) {
        Object v = map.get(key);
        if (v instanceof JSONObject) return (JSONObject) v;
        if (v instanceof Map) { JSONObject j = new JSONObject(); for (Map.Entry<?, ?> e : ((Map<?, ?>) v).entrySet()) j.put(String.valueOf(e.getKey()), e.getValue()); return j; }
        return null;
    }

    public String optString(String key, String def) {
        Object v = map.get(key);
        return v == null ? def : String.valueOf(v);
    }

    public String getString(String key) {
        Object v = map.get(key);
        return v == null ? null : String.valueOf(v);
    }

    public int getInt(String key) {
        Object v = map.get(key);
        if (v instanceof Number) return ((Number) v).intValue();
        try { return Integer.parseInt(String.valueOf(v)); } catch (Exception e) { return 0; }
    }

    public boolean getBoolean(String key) {
        Object v = map.get(key);
        return Boolean.TRUE.equals(v);
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> e : map.entrySet()) {
            if (!first) sb.append(',');
            first = false;
            sb.append(quote(e.getKey())).append(':').append(value(e.getValue()));
        }
        return sb.append('}').toString();
    }

    static String value(Object v) {
        if (v == null) return "null";
        if (v instanceof JSONObject) return ((JSONObject) v).toString();   // 嵌对象要原样展开，不能加引号
        if (v instanceof org.json.JSONArray) return ((org.json.JSONArray) v).toString();
        if (v instanceof java.util.Map) {   // 解析回来的嵌套对象是 Map，也要原样展开
            StringBuilder sb = new StringBuilder("{");
            boolean first = true;
            for (java.util.Map.Entry<?, ?> e : ((java.util.Map<?, ?>) v).entrySet()) {
                if (!first) sb.append(',');
                first = false;
                sb.append(quote(String.valueOf(e.getKey()))).append(':').append(value(e.getValue()));
            }
            return sb.append('}').toString();
        }
        if (v instanceof java.util.List) {
            StringBuilder sb = new StringBuilder("[");
            java.util.List<?> l = (java.util.List<?>) v;
            for (int i = 0; i < l.size(); i++) { if (i > 0) sb.append(','); sb.append(value(l.get(i))); }
            return sb.append(']').toString();
        }
        if (v instanceof Double) {
            double d = (Double) v;
            if (d == Math.rint(d) && !Double.isInfinite(d)) return String.valueOf((long) d);   // 9.0 输出成 9，手机好读
        }
        if (v instanceof Number || v instanceof Boolean) return String.valueOf(v);
        return quote(String.valueOf(v));
    }

    static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default: sb.append(c);
            }
        }
        return sb.append('"').toString();
    }
}
