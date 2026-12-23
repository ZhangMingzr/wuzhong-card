package wz.card.com;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * 多账号（PC 版）：账号表存在 ~/.wuzhong/accounts.properties，
 * 每个账号一份存档 save_<id>.properties，币、仓库、战绩各算各的。
 * 密码 PBKDF2WithHmacSHA1 100000 轮 + 16 字节盐，和安卓同一套算法。
 */
public final class Accounts {

    public static class Acc {
        public String id;
        public String name;
        public String salt = "";
        public String hash = "";
        public long created;
        public boolean hasPassword() { return hash != null && hash.length() > 0; }
    }

    private static final Properties P = new Properties();
    private static File file() {
        File dir = new File(System.getProperty("user.home"), ".wuzhong");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, "accounts.properties");
    }

    static {
        try {
            File f = file();
            if (f.exists()) { FileInputStream in = new FileInputStream(f); try { P.load(in); } finally { in.close(); } }
        } catch (Exception ignored) { }
    }

    private static void flush() {
        try { FileOutputStream out = new FileOutputStream(file());
            try { P.store(out, "wuzhong accounts"); } finally { out.close(); }
        } catch (Exception ignored) { }
    }

    public static List<Acc> list() {
        List<Acc> out = new ArrayList<Acc>();
        String ids = P.getProperty("order", "");
        if (ids.length() > 0) {
            for (String id : ids.split(",")) {
                if (id.length() == 0 || P.getProperty("a." + id + ".name") == null) continue;
                Acc a = new Acc();
                a.id = id;
                a.name = P.getProperty("a." + id + ".name", "账号");
                a.salt = P.getProperty("a." + id + ".salt", "");
                a.hash = P.getProperty("a." + id + ".hash", "");
                try { a.created = Long.parseLong(P.getProperty("a." + id + ".created", "0")); } catch (Exception e) { }
                out.add(a);
            }
        }
        return out;
    }

    public static Acc get(String id) {
        for (Acc a : list()) if (a.id.equals(id)) return a;
        return null;
    }

    public static String currentId() {
        String id = P.getProperty("current", "");
        if (id.length() > 0 && get(id) != null) return id;
        List<Acc> all = list();
        if (all.isEmpty()) return "";
        return all.get(0).id;
    }

    public static Acc current() {
        Acc a = get(currentId());
        if (a != null) return a;
        a = new Acc();
        a.id = "";
        a.name = "我的账号";
        return a;
    }

    public static void switchTo(String id) {
        if (get(id) == null) return;
        P.setProperty("current", id);
        flush();
        Store.bind(id);
    }

    public static synchronized String create(String name, String password) {
        return createWithId(null, name, password);
    }

    /** 新建账号；wantId 来自账号包时尽量沿用，保证同一账号只有一份 */
    public static synchronized String createWithId(String wantId, String name, String password) {
        String id = wantId == null ? "" : wantId.trim();
        if (id.length() == 0 || id.length() > 32 || !id.matches("[A-Za-z0-9\\-]+") || get(id) != null) {
            id = "PC-" + Long.toHexString(System.currentTimeMillis()).toUpperCase();
        }
        String nm = (name == null || name.trim().length() == 0) ? "账号" + (list().size() + 1) : name.trim();
        if (nm.length() > 12) nm = nm.substring(0, 12);
        P.setProperty("a." + id + ".name", nm);
        P.setProperty("a." + id + ".created", String.valueOf(System.currentTimeMillis()));
        if (password != null && password.length() > 0) {
            String salt = randHex();
            P.setProperty("a." + id + ".salt", salt);
            P.setProperty("a." + id + ".hash", hash(password, salt));
        } else {
            P.setProperty("a." + id + ".salt", "");
            P.setProperty("a." + id + ".hash", "");
        }
        String order = P.getProperty("order", "");
        P.setProperty("order", order.length() == 0 ? id : order + "," + id);
        P.setProperty("current", id);
        flush();
        Store.bind(id);
        return id;
    }

    /** 至少保留一个账号 */
    public static synchronized boolean delete(String id) {
        List<Acc> all = list();
        if (all.size() <= 1) return false;
        Acc t = get(id);
        if (t == null) return false;
        boolean isCur = id.equals(currentId());
        StringBuilder sb = new StringBuilder();
        for (Acc a : all) {
            if (a.id.equals(id)) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(a.id);
        }
        P.setProperty("order", sb.toString());
        for (String k : new String[]{".name", ".salt", ".hash", ".created"}) P.remove("a." + id + k);
        if (isCur) P.setProperty("current", sb.toString().split(",")[0]);
        flush();
        File dir = new File(System.getProperty("user.home"), ".wuzhong");
        new File(dir, "save_" + id + ".properties").delete();
        if (isCur) Store.bind(currentId());
        return true;
    }

    public static boolean verify(String id, String password) {
        Acc a = get(id);
        if (a == null) return false;
        if (!a.hasPassword()) return password == null || password.length() == 0;
        if (password == null) return false;
        return MessageDigest.isEqual(a.hash.getBytes(), hash(password, a.salt).getBytes());
    }

    public static int changePassword(String id, String oldPwd, String newPwd) {
        if (get(id) == null) return 3;
        if (!verify(id, oldPwd)) return 1;
        if (newPwd == null || newPwd.length() < 6) return 2;
        String salt = randHex();
        P.setProperty("a." + id + ".salt", salt);
        P.setProperty("a." + id + ".hash", hash(newPwd, salt));
        flush();
        return 0;
    }

    public static void rename(String id, String name) {
        if (get(id) == null || name == null || name.trim().length() == 0) return;
        String nm = name.trim();
        if (nm.length() > 12) nm = nm.substring(0, 12);
        P.setProperty("a." + id + ".name", nm);
        flush();
    }

    /** 首次启动：没有账号就自动建一个，老存档归到它名下 */
    public static synchronized String ensure() {
        List<Acc> all = list();
        if (!all.isEmpty()) return currentId();
        String id = "PC-" + Long.toHexString(System.currentTimeMillis()).toUpperCase();
        P.setProperty("a." + id + ".name", "我的账号");
        P.setProperty("a." + id + ".created", String.valueOf(System.currentTimeMillis()));
        P.setProperty("a." + id + ".salt", "");
        P.setProperty("a." + id + ".hash", "");
        P.setProperty("order", id);
        P.setProperty("current", id);
        flush();
        return id;
    }

    static String randHex() {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    static String hash(String pwd, String saltHex) {
        try {
            byte[] salt = new byte[saltHex.length() / 2];
            for (int i = 0; i < salt.length; i++) salt[i] = (byte) Integer.parseInt(saltHex.substring(i * 2, i * 2 + 2), 16);
            javax.crypto.SecretKeyFactory f = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1");
            javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(pwd.toCharArray(), salt, 100000, 256);
            byte[] out = f.generateSecret(spec).getEncoded();
            StringBuilder sb = new StringBuilder();
            for (byte x : out) sb.append(String.format("%02x", x));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
