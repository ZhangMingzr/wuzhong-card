package wz.card.com;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 极简 JSON 读写：只解决账号包的解析与生成，够用就好。 */
public final class Json {
    private final String s; private int i;
    private Json(String s) { this.s = s; }
    public static Object parse(String text) { Json p = new Json(text); p.ws(); Object v = p.value(); return v; }

    private void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
    private Object value() {
        ws();
        if (i >= s.length()) return null;
        char c = s.charAt(i);
        if (c == '{') return obj();
        if (c == '[') return arr();
        if (c == '"') return str();
        if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
        if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
        if (s.startsWith("null", i)) { i += 4; return null; }
        int st = i;
        while (i < s.length() && "-+.eE0123456789".indexOf(s.charAt(i)) >= 0) i++;
        try { return Double.valueOf(s.substring(st, i)); } catch (Exception e) { return null; }
    }
    private Map<String, Object> obj() {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        i++; ws();
        if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
        while (i < s.length()) {
            ws(); String k = str(); ws();
            if (i < s.length() && s.charAt(i) == ':') i++;
            m.put(k, value()); ws();
            if (i < s.length() && s.charAt(i) == ',') { i++; continue; }
            if (i < s.length() && s.charAt(i) == '}') { i++; break; }
            break;
        }
        return m;
    }
    private List<Object> arr() {
        List<Object> l = new ArrayList<Object>();
        i++; ws();
        if (i < s.length() && s.charAt(i) == ']') { i++; return l; }
        while (i < s.length()) {
            l.add(value()); ws();
            if (i < s.length() && s.charAt(i) == ',') { i++; continue; }
            if (i < s.length() && s.charAt(i) == ']') { i++; break; }
            break;
        }
        return l;
    }
    private String str() {
        if (i >= s.length() || s.charAt(i) != '"') return "";
        i++; StringBuilder sb = new StringBuilder();
        while (i < s.length()) {
            char c = s.charAt(i++);
            if (c == '"') break;
            if (c == '\\' && i < s.length()) {
                char e = s.charAt(i++);
                if (e == 'n') sb.append('\n');
                else if (e == 't') sb.append('\t');
                else if (e == 'r') sb.append('\r');
                else if (e == 'u' && i + 4 <= s.length()) {
                    sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4;
                } else sb.append(e);
            } else sb.append(c);
        }
        return sb.toString();
    }

    // ===== 生成 =====
    public static String write(Object o) {
        StringBuilder sb = new StringBuilder();
        w(o, sb);
        return sb.toString();
    }
    @SuppressWarnings("unchecked")
    private static void w(Object o, StringBuilder sb) {
        if (o == null) { sb.append("null"); return; }
        if (o instanceof Map) {
            sb.append('{'); boolean first = true;
            for (Map.Entry<String, Object> e : ((Map<String, Object>) o).entrySet()) {
                if (!first) sb.append(','); first = false;
                esc(e.getKey(), sb); sb.append(':'); w(e.getValue(), sb);
            }
            sb.append('}'); return;
        }
        if (o instanceof List) {
            sb.append('['); boolean first = true;
            for (Object x : (List<Object>) o) { if (!first) sb.append(','); first = false; w(x, sb); }
            sb.append(']'); return;
        }
        if (o instanceof Number) {
            double d = ((Number) o).doubleValue();
            if (d == Math.floor(d) && !Double.isInfinite(d)) sb.append((long) d); else sb.append(d);
            return;
        }
        if (o instanceof Boolean) { sb.append(o.toString()); return; }
        esc(o.toString(), sb);
    }
    private static void esc(String s, StringBuilder sb) {
        sb.append('"');
        for (int k = 0; k < s.length(); k++) {
            char c = s.charAt(k);
            if (c == '"' || c == '\\') sb.append('\\').append(c);
            else if (c == '\n') sb.append("\\n");
            else if (c == '\r') sb.append("\\r");
            else if (c == '\t') sb.append("\\t");
            else if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
            else sb.append(c);
        }
        sb.append('"');
    }
}
