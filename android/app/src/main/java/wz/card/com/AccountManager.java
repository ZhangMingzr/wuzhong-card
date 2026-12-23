package wz.card.com;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 本机多账号：像微信一样，一台手机存好几个账号，随时切换。
 *
 * 每个账号一套独立数据：存档名前缀加账号ID（wz_prefs_WZ-XXXX 这种），
 * 头像文件也是 wz_avatar_WZ-XXXX.png，残局目录同理，切账号互不影响。
 *
 * 账号不再设密码：注册、登录、切换都不验密码；昵称和本机多账号保留。
 */
public final class AccountManager {

    private AccountManager() {}

    private static final String P = "wz_accounts";

    public static class Account {
        public String id = "";
        public String name = "";
        public long created;
        // 老版本存过密码哈希，这里只读兼容，新账号不再写
        public String salt = "";
        public String hash = "";
        public boolean hasPassword() { return hash != null && hash.length() > 0; }
    }

    private static SharedPreferences raw(Context c) {
        return c.getSharedPreferences(P, Context.MODE_PRIVATE);
    }

    /** 首次升级：把老的单账号数据搬进默认账号 */
    private static synchronized void ensure(Context c) {
        SharedPreferences p = raw(c);
        if (p.getBoolean("init", false)) return;

        String id = c.getSharedPreferences("wz_sync", Context.MODE_PRIVATE).getString("account_id", "");
        if (id == null || id.length() == 0) id = newId(c);
        String name = c.getSharedPreferences("wz_prefs", Context.MODE_PRIVATE).getString(MainActivity.KEY_NAME, "");
        if (name == null || name.trim().length() == 0) name = "我的账号";

        copyPrefs(c, "wz_prefs", "wz_prefs_" + id);
        copyPrefs(c, "wz_stats", "wz_stats_" + id);
        copyPrefs(c, "wz_rank", "wz_rank_" + id);
        copyPrefs(c, "wz_sync", "wz_sync_" + id);

        // 老残局搬到账号名下
        try {
            File oldDir = new File(c.getFilesDir(), "wz_resume");
            File newDir = new File(c.getFilesDir(), "wz_resume_" + id);
            if (oldDir.isDirectory()) {
                if (!newDir.exists()) newDir.mkdirs();
                File[] fs = oldDir.listFiles();
                if (fs != null) for (File f : fs) {
                    if (!f.isFile()) continue;
                    File nf = new File(newDir, f.getName());
                    if (nf.exists()) continue;
                    FileInputStream in = new FileInputStream(f);
                    FileOutputStream out = new FileOutputStream(nf);
                    byte[] b = new byte[8192];
                    int r;
                    while ((r = in.read(b)) > 0) out.write(b, 0, r);
                    in.close();
                    out.close();
                }
            }
        } catch (Throwable ignored) {}

        // 老头像搬到账号名下
        try {
            File old = new File(c.getFilesDir(), "wz_avatar.png");
            File nf = new File(c.getFilesDir(), "wz_avatar_" + id + ".png");
            if (old.exists() && !nf.exists()) {
                FileInputStream in = new FileInputStream(old);
                FileOutputStream out = new FileOutputStream(nf);
                byte[] buf = new byte[8192];
                int r;
                while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
                in.close();
                out.close();
            }
        } catch (Throwable ignored) {}

        // 老数据算「很旧」：哪块有内容就记 ts=1，这样换机导入时任何新包都能覆盖它；
        // 空块记 0，啥也不写，避免新手机上的空账号把导入挡掉
        long now = 1L;
        SharedPreferences np = c.getSharedPreferences("wz_prefs_" + id, Context.MODE_PRIVATE);
        SharedPreferences ns = c.getSharedPreferences("wz_stats_" + id, Context.MODE_PRIVATE);
        SharedPreferences nr = c.getSharedPreferences("wz_rank_" + id, Context.MODE_PRIVATE);
        boolean hasProfile = np.contains(MainActivity.KEY_NAME) || new File(c.getFilesDir(), "wz_avatar_" + id + ".png").exists();
        boolean hasWallet = np.getInt("wz_coins", 0) > 0;
        boolean hasWh = np.getString("wz_warehouse", "").length() > 0;
        boolean hasStats = ns.getInt("games", 0) > 0;
        boolean hasRank = nr.getInt("points", 0) > 0;
        c.getSharedPreferences("wz_sync_" + id, Context.MODE_PRIVATE).edit()
                .putLong("ts_profile", hasProfile ? now : 0L)
                .putLong("ts_wallet", hasWallet ? now : 0L)
                .putLong("ts_warehouse", hasWh ? now : 0L)
                .putLong("ts_stats", hasStats ? now : 0L)
                .putLong("ts_rank", hasRank ? now : 0L)
                .commit();

        JSONArray arr = new JSONArray();
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("name", name);
            o.put("created", System.currentTimeMillis());
            o.put("salt", "");
            o.put("hash", "");
            arr.put(o);
        } catch (Exception ignored) {}
        p.edit().putString("list", arr.toString()).putString("current", id).putBoolean("init", true).commit();
    }

    private static void copyPrefs(Context c, String from, String to) {
        try {
            SharedPreferences src = c.getSharedPreferences(from, Context.MODE_PRIVATE);
            SharedPreferences dst = c.getSharedPreferences(to, Context.MODE_PRIVATE);
            SharedPreferences.Editor e = dst.edit();
            e.clear();
            for (Map.Entry<String, ?> en : src.getAll().entrySet()) {
                Object v = en.getValue();
                if (v == null) continue;
                if (v instanceof Integer) e.putInt(en.getKey(), (Integer) v);
                else if (v instanceof Long) e.putLong(en.getKey(), (Long) v);
                else if (v instanceof Boolean) e.putBoolean(en.getKey(), (Boolean) v);
                else if (v instanceof Float) e.putFloat(en.getKey(), (Float) v);
                else e.putString(en.getKey(), String.valueOf(v));
            }
            e.commit();
        } catch (Throwable ignored) {}
    }

    public static String currentId(Context c) {
        ensure(c);
        SharedPreferences p = raw(c);
        String id = p.getString("current", "");
        if (id == null || id.length() == 0) {
            List<Account> list = list(c);
            if (!list.isEmpty()) {
                id = list.get(0).id;
                p.edit().putString("current", id).apply();
            }
        }
        return id == null ? "" : id;
    }

    /** 某类存档在本账号下的真实名字，例如 wz_prefs_WZ-3F9A2C */
    public static SharedPreferences prefs(Context c, String base) {
        return c.getSharedPreferences(base + "_" + currentId(c), Context.MODE_PRIVATE);
    }

    public static String prefName(Context c, String base) {
        return base + "_" + currentId(c);
    }

    public static List<Account> list(Context c) {
        ensure(c);
        return listRaw(c);
    }

    /** 不触发初始化，给 ensure 内部用，避免递归 */
    private static List<Account> listRaw(Context c) {
        List<Account> out = new ArrayList<Account>();
        try {
            JSONArray arr = new JSONArray(raw(c).getString("list", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Account a = new Account();
                a.id = o.optString("id", "");
                a.name = o.optString("name", "账号");
                a.created = o.optLong("created", 0L);
                a.salt = o.optString("salt", "");
                a.hash = o.optString("hash", "");
                if (a.id.length() > 0) out.add(a);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    public static Account get(Context c, String id) {
        for (Account a : list(c)) if (a.id.equals(id)) return a;
        return null;
    }

    public static Account current(Context c) {
        Account a = get(c, currentId(c));
        if (a == null) {
            a = new Account();
            a.id = currentId(c);
            a.name = "我的账号";
        }
        return a;
    }

    private static void saveList(Context c, List<Account> list) {
        JSONArray arr = new JSONArray();
        for (Account a : list) {
            JSONObject o = new JSONObject();
            try {
                o.put("id", a.id);
                o.put("name", a.name);
                o.put("created", a.created);
                o.put("salt", a.salt);
                o.put("hash", a.hash);
            } catch (Exception ignored) {}
            arr.put(o);
        }
        raw(c).edit().putString("list", arr.toString()).commit();
    }

    /** 新建账号（不切换），返回账号ID */
    public static String create(Context c, String name) {
        return createWithId(c, null, name);
    }

    /**
     * 新建账号，尽量沿用指定ID（导入压缩包时用包里的账号ID，保证同一账号只有一份）。
     * ID 已被占用或格式不对时退回随机ID。
     */
    public static String createWithId(Context c, String wantId, String name) {
        ensure(c);
        List<Account> all = list(c);
        Account a = new Account();
        String id = wantId == null ? "" : wantId.trim();
        if (id.length() == 0 || id.length() > 32 || !id.matches("[A-Za-z0-9\\-]+") || get(c, id) != null) {
            id = newId(c);
        }
        a.id = id;
        a.name = (name == null || name.trim().length() == 0) ? "账号" + (all.size() + 1) : name.trim();
        if (a.name.length() > 12) a.name = a.name.substring(0, 12);
        a.created = System.currentTimeMillis();
        all.add(a);
        saveList(c, all);
        c.getSharedPreferences("wz_prefs_" + a.id, Context.MODE_PRIVATE).edit()
                .putString(MainActivity.KEY_NAME, a.name).apply();
        c.getSharedPreferences("wz_stats_" + a.id, Context.MODE_PRIVATE).edit()
                .putLong("birth", a.created).apply();
        return a.id;
    }

    // ===== 首次进入的注册/登录引导 =====

    /** 老用户（有密码或有任何数据）不该再被引导页拦住 */
    public static boolean welcomeDone(Context c) {
        return raw(c).getBoolean("welcome_done", false);
    }

    public static void markWelcomeDone(Context c) {
        raw(c).edit().putBoolean("welcome_done", true).commit();
    }

    /** 清掉「已经进过引导页」的标记：账号被清空后重新走引导 */
    public static void resetWelcome(Context c) {
        raw(c).edit().putBoolean("welcome_done", false).commit();
    }

    /** 空账号：没昵称、没钱、没仓库、没头像、没战绩、没段位 */
    public static boolean isBlankAccount(Context c, String id) {
        if (id == null || id.length() == 0) return true;
        SharedPreferences p = c.getSharedPreferences("wz_prefs_" + id, Context.MODE_PRIVATE);
        if (p.getString(MainActivity.KEY_NAME, "").trim().length() > 0) return false;
        if (p.getInt("wz_coins", 0) > 0) return false;
        if (p.getString("wz_warehouse", "").length() > 0) return false;
        if (p.getString("wz_warehouse_qin", "").length() > 0) return false;
        File img = new File(c.getFilesDir(), "wz_avatar_" + id + ".png");
        if (img.exists() && img.length() > 0) return false;
        if (c.getSharedPreferences("wz_stats_" + id, Context.MODE_PRIVATE).getInt("games", 0) > 0) return false;
        if (c.getSharedPreferences("wz_rank_" + id, Context.MODE_PRIVATE).getInt("points", 0) > 0) return false;
        return true;
    }

    /** 有没有「真」账号：有任何数据 */
    public static boolean hasRealAccount(Context c) {
        for (Account a : list(c)) {
            if (!isBlankAccount(c, a.id)) return true;
        }
        return false;
    }

    /** 首次启动且本机还没有真账号 → 走引导页 */
    public static boolean needWelcome(Context c) {
        return !welcomeDone(c) && !hasRealAccount(c);
    }

    /**
     * 首次注册：如果本机只有一个系统建的空账号，就直接把它变成正式账号，
     * 免得新手一进来就顶着两个账号。返回账号ID。
     */
    public static String register(Context c, String name) {
        ensure(c);
        List<Account> all = list(c);
        String curId = currentId(c);
        if (all.size() == 1 && all.get(0).id.equals(curId) && isBlankAccount(c, curId)) {
            Account a = all.get(0);
            String n = (name == null || name.trim().length() == 0) ? "我的账号" : name.trim();
            if (n.length() > 12) n = n.substring(0, 12);
            a.name = n;
            a.created = System.currentTimeMillis();
            saveList(c, all);
            c.getSharedPreferences("wz_prefs_" + a.id, Context.MODE_PRIVATE).edit()
                    .putString(MainActivity.KEY_NAME, a.name).apply();
            c.getSharedPreferences("wz_stats_" + a.id, Context.MODE_PRIVATE).edit()
                    .putLong("birth", a.created).apply();
            return a.id;
        }
        String id = create(c, name);
        switchTo(c, id);
        return id;
    }

    /**
     * 删除账号：昵称、五中币、普通/大秦仓库、战绩、段位一起清掉。
     * 至少保留一个账号，删不掉返回 false。
     */
    public static boolean delete(Context c, String id) {
        ensure(c);
        List<Account> all = list(c);
        if (all.size() <= 1) return false;
        Account target = null;
        for (Account a : all) if (a.id.equals(id)) target = a;
        if (target == null) return false;
        boolean isCur = id.equals(currentId(c));
        all.remove(target);
        saveList(c, all);
        if (isCur) switchTo(c, all.get(0).id);
        c.getSharedPreferences("wz_prefs_" + id, Context.MODE_PRIVATE).edit().clear().commit();
        c.getSharedPreferences("wz_stats_" + id, Context.MODE_PRIVATE).edit().clear().commit();
        c.getSharedPreferences("wz_rank_" + id, Context.MODE_PRIVATE).edit().clear().commit();
        c.getSharedPreferences("wz_sync_" + id, Context.MODE_PRIVATE).edit().clear().commit();
        return true;
    }

    public static void switchTo(Context c, String id) {
        if (get(c, id) == null) return;
        raw(c).edit().putString("current", id).commit();
    }

    public static void rename(Context c, String id, String name) {
        List<Account> all = list(c);
        for (Account a : all) {
            if (!a.id.equals(id)) continue;
            if (name == null || name.trim().length() == 0) return;
            a.name = name.trim();
            if (a.name.length() > 12) a.name = a.name.substring(0, 12);
        }
        saveList(c, all);
    }

    public static File avatarFile(Context c) {
        return new File(c.getFilesDir(), "wz_avatar_" + currentId(c) + ".png");
    }

    private static String newId(Context c) {
        List<Account> existing = listRaw(c);
        SecureRandom sr = new SecureRandom();
        for (int tries = 0; tries < 20; tries++) {
            byte[] b = new byte[3];
            sr.nextBytes(b);
            StringBuilder sb = new StringBuilder("WZ-");
            for (byte x : b) sb.append(String.format(Locale.US, "%02X", x & 0xFF));
            String id = sb.toString();
            boolean dup = false;
            for (Account a : existing) if (a.id.equals(id)) { dup = true; break; }
            if (!dup) return id;
        }
        return "WZ-" + System.currentTimeMillis() % 1000000L;
    }
}
