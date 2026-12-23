package wz.card.com;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * 好友名册（本机存储，按账号分开存）：好友 / 待处理申请 / 最近一起玩。
 * 文件：~/.wuzhong/friends_<账号ID>.properties
 */
public class Friends {

    public static class F {
        public String id = "";
        public String name = "";
        public String note = "";
        public long ts = 0;
    }

    private static File file() {
        File dir = new File(System.getProperty("user.home"), ".wuzhong");
        if (!dir.exists()) dir.mkdirs();
        String acc = Accounts.currentId();
        if (acc == null || acc.length() == 0) acc = "nobody";
        return new File(dir, "friends_" + acc.replaceAll("[^A-Za-z0-9_-]", "_") + ".properties");
    }

    private static Properties load() {
        Properties p = new Properties();
        try {
            File f = file();
            if (f.exists()) {
                FileInputStream in = new FileInputStream(f);
                try { p.load(in); } finally { in.close(); }
            }
        } catch (Throwable ignored) { }
        return p;
    }

    private static void save(Properties p) {
        try {
            FileOutputStream out = new FileOutputStream(file());
            try { p.store(out, "wuzhong friends"); } finally { out.close(); }
        } catch (Throwable ignored) { }
    }

    private static List<F> read(Properties p, String key) {
        List<F> out = new ArrayList<F>();
        String raw = p.getProperty(key, "");
        if (raw == null || raw.length() == 0) return out;
        for (String line : raw.split("\n")) {
            if (line.trim().length() == 0) continue;
            String[] a = line.split("\t", -1);
            F f = new F();
            f.id = a.length > 0 ? a[0] : "";
            f.name = a.length > 1 ? a[1] : "";
            f.note = a.length > 2 ? a[2] : "";
            try { f.ts = a.length > 3 ? Long.parseLong(a[3]) : 0; } catch (Throwable ignored) { }
            if (f.id.length() > 0) out.add(f);
        }
        return out;
    }

    private static String write(List<F> list) {
        StringBuilder sb = new StringBuilder();
        for (F f : list) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(f.id).append('\t').append(f.name).append('\t').append(f.note).append('\t').append(f.ts);
        }
        return sb.toString();
    }

    // ===== 好友 =====
    public static List<F> list() {
        return read(load(), "list");
    }

    public static F find(String id) {
        for (F f : list()) if (f.id.equalsIgnoreCase(id)) return f;
        return null;
    }

    public static boolean isFriend(String id) {
        return find(id) != null;
    }

    public static void add(String id, String name) {
        if (id == null) return;
        id = id.trim();
        if (id.length() == 0 || id.equalsIgnoreCase(Accounts.currentId())) return;
        Properties p = load();
        List<F> l = read(p, "list");
        for (F f : l) {
            if (f.id.equalsIgnoreCase(id)) {
                if (name != null && name.length() > 0) f.name = name;
                p.setProperty("list", write(l));
                save(p);
                return;
            }
        }
        F f = new F();
        f.id = id;
        f.name = name == null ? id : name;
        f.ts = System.currentTimeMillis();
        l.add(0, f);
        p.setProperty("list", write(l));
        // 加成功就不再挂在申请里
        List<F> rq = read(p, "reqs");
        for (int i = rq.size() - 1; i >= 0; i--) if (rq.get(i).id.equalsIgnoreCase(id)) rq.remove(i);
        p.setProperty("reqs", write(rq));
        // 最近里也去掉
        List<F> rc = read(p, "recent");
        for (int i = rc.size() - 1; i >= 0; i--) if (rc.get(i).id.equalsIgnoreCase(id)) rc.remove(i);
        p.setProperty("recent", write(rc));
        save(p);
    }

    public static void remove(String id) {
        Properties p = load();
        List<F> l = read(p, "list");
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id.equalsIgnoreCase(id)) l.remove(i);
        p.setProperty("list", write(l));
        save(p);
    }

    public static void setNote(String id, String note) {
        Properties p = load();
        List<F> l = read(p, "list");
        for (F f : l) if (f.id.equalsIgnoreCase(id)) f.note = note == null ? "" : note;
        p.setProperty("list", write(l));
        save(p);
    }

    public static void bumpName(String id, String name) {
        if (id == null || name == null || name.length() == 0) return;
        Properties p = load();
        List<F> l = read(p, "list");
        boolean hit = false;
        for (F f : l) if (f.id.equalsIgnoreCase(id) && !name.equals(f.name)) { f.name = name; hit = true; }
        if (hit) { p.setProperty("list", write(l)); save(p); }
    }

    // ===== 好友申请 =====
    public static List<F> reqs() {
        return read(load(), "reqs");
    }

    public static void addReq(String id, String name) {
        if (id == null || id.trim().length() == 0) return;
        if (isFriend(id)) return;
        Properties p = load();
        List<F> l = read(p, "reqs");
        for (F f : l) if (f.id.equalsIgnoreCase(id)) { return; }
        F f = new F();
        f.id = id.trim();
        f.name = name == null ? f.id : name;
        f.ts = System.currentTimeMillis();
        l.add(0, f);
        p.setProperty("reqs", write(l));
        save(p);
    }

    public static void removeReq(String id) {
        Properties p = load();
        List<F> l = read(p, "reqs");
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id.equalsIgnoreCase(id)) l.remove(i);
        p.setProperty("reqs", write(l));
        save(p);
    }

    // ===== 最近一起玩（最多 20 个，已在好友里的不重复记）=====
    public static List<F> recent() {
        return read(load(), "recent");
    }

    public static void addRecent(String id, String name) {
        if (id == null || id.trim().length() == 0) return;
        if (id.equalsIgnoreCase(Accounts.currentId())) return;
        if (isFriend(id)) return;
        Properties p = load();
        List<F> l = read(p, "recent");
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id.equalsIgnoreCase(id)) l.remove(i);
        F f = new F();
        f.id = id.trim();
        f.name = name == null ? f.id : name;
        f.ts = System.currentTimeMillis();
        l.add(0, f);
        while (l.size() > 20) l.remove(l.size() - 1);
        p.setProperty("recent", write(l));
        save(p);
    }
}
