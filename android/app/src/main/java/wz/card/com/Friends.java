package wz.card.com;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 好友名册（手机版）：存在本账号的 SharedPreferences 里（好友 / 申请 / 最近一起玩）。
 */
public class Friends {

    public static class F {
        public String id = "";
        public String name = "";
        public String note = "";
        public long ts = 0;
    }

    private static SharedPreferences p(Context c) {
        return AccountManager.prefs(c, "wz_friends");
    }

    private static List<F> read(Context c, String key) {
        List<F> out = new ArrayList<F>();
        try {
            String raw = p(c).getString(key, "[]");
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                F f = new F();
                f.id = o.optString("id", "");
                f.name = o.optString("name", "");
                f.note = o.optString("note", "");
                f.ts = o.optLong("ts", 0L);
                if (f.id.length() > 0) out.add(f);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static void write(Context c, String key, List<F> list) {
        JSONArray a = new JSONArray();
        for (F f : list) {
            JSONObject o = new JSONObject();
            try {
                o.put("id", f.id);
                o.put("name", f.name);
                o.put("note", f.note);
                o.put("ts", f.ts);
                a.put(o);
            } catch (Throwable ignored) {
            }
        }
        p(c).edit().putString(key, a.toString()).apply();
    }

    public static List<F> list(Context c) {
        return read(c, "list");
    }

    public static F find(Context c, String id) {
        for (F f : list(c)) if (f.id.equalsIgnoreCase(id)) return f;
        return null;
    }

    public static boolean isFriend(Context c, String id) {
        return find(c, id) != null;
    }

    public static void add(Context c, String id, String name) {
        if (id == null) return;
        id = id.trim();
        if (id.length() == 0 || id.equalsIgnoreCase(AccountManager.currentId(c))) return;
        List<F> l = list(c);
        for (F f : l) {
            if (f.id.equalsIgnoreCase(id)) {
                if (name != null && name.length() > 0) f.name = name;
                write(c, "list", l);
                removeReq(c, id);
                return;
            }
        }
        F f = new F();
        f.id = id;
        f.name = name == null ? id : name;
        f.ts = System.currentTimeMillis();
        l.add(0, f);
        write(c, "list", l);
        removeReq(c, id);
        List<F> rc = read(c, "recent");
        for (int i = rc.size() - 1; i >= 0; i--) if (rc.get(i).id.equalsIgnoreCase(id)) rc.remove(i);
        write(c, "recent", rc);
    }

    public static void remove(Context c, String id) {
        List<F> l = list(c);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id.equalsIgnoreCase(id)) l.remove(i);
        write(c, "list", l);
    }

    public static void setNote(Context c, String id, String note) {
        List<F> l = list(c);
        for (F f : l) if (f.id.equalsIgnoreCase(id)) f.note = note == null ? "" : note;
        write(c, "list", l);
    }

    public static void bumpName(Context c, String id, String name) {
        if (id == null || name == null || name.length() == 0) return;
        List<F> l = list(c);
        boolean hit = false;
        for (F f : l) if (f.id.equalsIgnoreCase(id) && !name.equals(f.name)) { f.name = name; hit = true; }
        if (hit) write(c, "list", l);
    }

    // ===== 申请 =====
    public static List<F> reqs(Context c) {
        return read(c, "reqs");
    }

    public static void addReq(Context c, String id, String name) {
        if (id == null || id.trim().length() == 0) return;
        if (isFriend(c, id)) return;
        List<F> l = read(c, "reqs");
        for (F f : l) if (f.id.equalsIgnoreCase(id)) return;
        F f = new F();
        f.id = id.trim();
        f.name = name == null ? f.id : name;
        f.ts = System.currentTimeMillis();
        l.add(0, f);
        write(c, "reqs", l);
    }

    public static void removeReq(Context c, String id) {
        List<F> l = read(c, "reqs");
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id.equalsIgnoreCase(id)) l.remove(i);
        write(c, "reqs", l);
    }

    // ===== 最近一起玩 =====
    public static List<F> recent(Context c) {
        return read(c, "recent");
    }

    public static void addRecent(Context c, String id, String name) {
        if (id == null || id.trim().length() == 0) return;
        if (id.equalsIgnoreCase(AccountManager.currentId(c))) return;
        if (isFriend(c, id)) return;
        List<F> l = read(c, "recent");
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id.equalsIgnoreCase(id)) l.remove(i);
        F f = new F();
        f.id = id.trim();
        f.name = name == null ? f.id : name;
        f.ts = System.currentTimeMillis();
        l.add(0, f);
        while (l.size() > 20) l.remove(l.size() - 1);
        write(c, "recent", l);
    }

    /** 从成员表 JSON 里把其他人记进「最近一起玩」 */
    public static void rememberRoster(Context c, String rosterJson) {
        try {
            JSONArray a = new JSONArray(rosterJson == null ? "[]" : rosterJson);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("id", "");
                if (id.length() > 0) addRecent(c, id, o.optString("name", id));
            }
        } catch (Throwable ignored) {
        }
    }
}
