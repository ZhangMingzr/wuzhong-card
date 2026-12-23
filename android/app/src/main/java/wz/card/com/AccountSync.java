package wz.card.com;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * 账号数据打包：导出/导入。
 *
 * 导出一个 zip 压缩包，里面 account.json 是明文账号数据（不再设密码加密）；
 * 另附一份说明.txt，方便家里人知道这是啥。老版本导出的加密 account.enc 仍可导入。
 *
 * 导入按「区块」合并：档案（昵称/头像）、五中币、仓库、生涯战绩、段位各带自己的最后修改时间，
 * 只让时间更新的覆盖本机，旧的整块跳过，所以拿旧压缩包导入不会把新数据顶掉。
 */
public final class AccountSync {

    private AccountSync() {}

    /** 账号数据版本号 / 文件格式 */
    public static final String MAGIC = "WZA1";
    public static final int FORMAT = 1;

    private static final String SYNC = "wz_sync";
    private static final int ITER = 60000;

    public static final String SEC_PROFILE = "profile";
    public static final String SEC_WALLET = "wallet";
    public static final String SEC_WAREHOUSE = "warehouse";
    public static final String SEC_STATS = "stats";
    public static final String SEC_RANK = "rank";
    public static final String[] SECTIONS = {SEC_PROFILE, SEC_WALLET, SEC_WAREHOUSE, SEC_STATS, SEC_RANK};
    public static final String[] SECTION_NAMES = {"档案", "五中币", "仓库", "生涯战绩", "段位"};

    private static SharedPreferences sync(Context c) {
        return AccountManager.prefs(c, SYNC);
    }

    /** 账号ID：首次用到时生成，装到别的手机导入后会沿用包里的账号ID */
    public static String accountId(Context c) {
        return AccountManager.currentId(c);
    }

    public static void setAccountId(Context c, String id) {
        if (id == null || id.length() == 0) return;
        sync(c).edit().putString("account_id", id).apply();
    }

    /** 某个区块最后修改时间（毫秒） */
    public static long ts(Context c, String section) {
        return sync(c).getLong("ts_" + section, 0L);
    }

    public static void touch(Context c, String section) {
        sync(c).edit().putLong("ts_" + section, System.currentTimeMillis()).apply();
    }

    public static void touchProfile(Context c) { touch(c, SEC_PROFILE); }
    public static void touchWallet(Context c) { touch(c, SEC_WALLET); }
    public static void touchWarehouse(Context c) { touch(c, SEC_WAREHOUSE); }
    public static void touchStats(Context c) { touch(c, SEC_STATS); }
    public static void touchRank(Context c) { touch(c, SEC_RANK); }

    /** 最近一次导出/导入的时间，0 表示没有 */
    public static long lastTransfer(Context c) {
        return sync(c).getLong("last_transfer", 0L);
    }

    private static void markTransfer(Context c) {
        sync(c).edit().putLong("last_transfer", System.currentTimeMillis()).apply();
    }

    public static String stamp(long t) {
        if (t <= 0) return "没有";
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(new Date(t));
    }

    // ===== 导出 =====

    public static String defaultFileName() {
        return "五中装备牌账号-" + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date()) + ".zip";
    }

    /** 打包并写出到输出流（不再加密；password 形参仅为兼容旧调用，忽略） */
    public static void export(Context c, OutputStream os, String password) throws Exception {
        JSONObject root = buildPayload(c);
        byte[] plain = root.toString().getBytes("UTF-8");

        ZipOutputStream zos = new ZipOutputStream(os);
        try {
            zos.setLevel(9);
            zos.putNextEntry(new ZipEntry("说明.txt"));
            zos.write(readme(c).getBytes("UTF-8"));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("account.json"));
            zos.write(plain);
            zos.closeEntry();
            // 实验室模组（整合包、自定义玩法模式、牌面贴图）一起打包，换设备不丢
            packMods(c, zos);
        } finally {
            try { zos.finish(); } catch (Exception ignored) {}
        }
        markTransfer(c);
    }

    /** 导出到指定文件 */
    public static File exportToFile(Context c, File f, String password) throws Exception {
        FileOutputStream fos = new FileOutputStream(f);
        try {
            export(c, fos, password);
        } finally {
            try { fos.close(); } catch (Exception ignored) {}
        }
        return f;
    }

    private static String readme(Context c) {
        return "五中装备牌 · 账号数据包\n"
                + "=========================\n"
                + "账号ID：" + accountId(c) + "\n"
                + "导出时间：" + stamp(System.currentTimeMillis()) + "\n"
                + "格式版本：" + FORMAT + "\n\n"
                + "这个 zip 里是一份账号数据 account.json，导入时不用输密码。\n"
                + "换个手机：打开游戏 → 个人中心 → 账号与数据 → 导入账号数据，选这个 zip 即可。\n\n"
                + "实验室整合包、自定义玩法模式、牌面贴图也在这个包里，换设备不丢。\n"
                + "合并规则：昵称头像、五中币、仓库、生涯战绩、段位各算一块，\n"
                + "只有压缩包里的这块比手机上这块新，才会覆盖；旧的会跳过，不会把新数据顶掉。\n";
    }

    private static JSONObject buildPayload(Context c) throws Exception {
        JSONObject root = new JSONObject();
        root.put("format", FORMAT);
        root.put("pkg", "wz.card.com");
        root.put("account", accountId(c));
        root.put("exportedAt", System.currentTimeMillis());

        JSONObject sections = new JSONObject();
        sections.put(SEC_PROFILE, wrapTs(c, SEC_PROFILE, profile(c)));
        sections.put(SEC_WALLET, wrapTs(c, SEC_WALLET, wallet(c)));
        sections.put(SEC_WAREHOUSE, wrapTs(c, SEC_WAREHOUSE, warehouse(c)));
        sections.put(SEC_STATS, wrapTs(c, SEC_STATS, stats(c)));
        sections.put(SEC_RANK, wrapTs(c, SEC_RANK, rank(c)));
        root.put("sections", sections);
        return root;
    }

    private static JSONObject wrapTs(Context c, String section, JSONObject data) throws Exception {
        JSONObject o = new JSONObject();
        o.put("ts", ts(c, section));
        o.put("data", data);
        return o;
    }

    private static SharedPreferences prefs(Context c) {
        return AccountManager.prefs(c, MainActivity.PREFS);
    }

    private static JSONObject profile(Context c) throws Exception {
        SharedPreferences p = prefs(c);
        JSONObject o = new JSONObject();
        o.put("name", p.getString(MainActivity.KEY_NAME, ""));
        o.put("avatar", p.getString("wz_avatar", "😀"));
        o.put("hasImg", p.getBoolean("wz_avatar_img", false));
        File img = AccountManager.avatarFile(c);
        if (img != null && img.exists() && img.length() > 0 && img.length() < 4 * 1024 * 1024) {
            byte[] b = readFile(img);
            o.put("img", Base64.encodeToString(b, Base64.NO_WRAP));
        }
        return o;
    }

    private static JSONObject wallet(Context c) throws Exception {
        JSONObject o = new JSONObject();
        o.put("coins", Store.coins(c));
        o.put("draw", Store.drawChances(c));   // 攒着的抽卡次数跟着账号走，换设备不丢
        return o;
    }

    private static JSONObject warehouse(Context c) throws Exception {
        JSONObject o = new JSONObject();
        JSONObject items = new JSONObject();
        for (Map.Entry<String, Integer> e : Store.warehouse(c).entrySet()) {
            if (e.getKey() == null || e.getValue() == null || e.getValue() <= 0) continue;
            items.put(e.getKey(), e.getValue().intValue());
        }
        o.put("items", items);
        JSONObject qin = new JSONObject();
        for (Map.Entry<String, Integer> e : Store.warehouse(c, true).entrySet()) {
            if (e.getKey() == null || e.getValue() == null || e.getValue() <= 0) continue;
            qin.put(e.getKey(), e.getValue().intValue());
        }
        o.put("qin", qin);   // 大秦专属仓库，和普通仓库分开同步
        return o;
    }

    private static JSONObject stats(Context c) throws Exception {
        SharedPreferences p = AccountManager.prefs(c, "wz_stats");
        JSONObject o = new JSONObject();
        o.put("games", p.getInt("games", 0));
        o.put("wins", p.getInt("wins", 0));
        o.put("champ", p.getInt("champ", 0));
        o.put("birth", Stats.birth(c));
        JSONArray arr = new JSONArray();
        for (String s : p.getString("recent", "").split("\n")) {
            if (s != null && s.trim().length() > 0) arr.put(s);
        }
        o.put("recent", arr);
        return o;
    }

    private static JSONObject rank(Context c) throws Exception {
        SharedPreferences p = AccountManager.prefs(c, "wz_rank");
        JSONObject o = new JSONObject();
        JSONObject entries = new JSONObject();
        for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
            Object v = e.getValue();
            if (v == null) continue;
            JSONObject one = new JSONObject();
            if (v instanceof Integer) { one.put("t", "i"); one.put("v", ((Integer) v).intValue()); }
            else if (v instanceof Long) { one.put("t", "l"); one.put("v", ((Long) v).longValue()); }
            else if (v instanceof Boolean) { one.put("t", "b"); one.put("v", ((Boolean) v).booleanValue()); }
            else if (v instanceof Float) { one.put("t", "f"); one.put("v", ((Float) v).doubleValue()); }
            else { one.put("t", "s"); one.put("v", String.valueOf(v)); }
            entries.put(e.getKey(), one);
        }
        o.put("entries", entries);
        return o;
    }

    // ===== 导入 =====

    public static class Result {
        public boolean ok;
        /** true=本机新建了账号；false=本机已有同一账号，只做了合并 */
        public boolean created;
        public String message;
        public String account;
        /** 落到的本机账号ID */
        public String newAccountId;
        public List<String> applied = new ArrayList<String>();
        public List<String> skipped = new ArrayList<String>();
    }

    /**
     * 导入账号包。
     *
     * 按包里的「账号ID」认人：
     *  · 本机没有这个账号 → 新建一个（ID 沿用包里的），自动切过去，整包铺进去；
     *  · 本机已经有这个账号 → 不新建、不覆盖，只按区块时间戳合并，旧块跳过。
     *
     * 所以同一个补偿包反复导，第二次开始五中币这块会被判「较旧」，不会把花掉的币刷回来；
     * 而换新手机（本机没这个账号）仍然能完整恢复。
     */
    public static Result importAccount(Context c, InputStream in, String password) {
        Result r = new Result();
        try {
            byte[] all = readAll(in);
            byte[] enc = findEncEntry(new ByteArrayInputStream(all));
            if (enc == null) {
                r.message = "这个压缩包里没有账号数据（缺 account.json）";
                return r;
            }
            byte[] plain = decodePayload(enc, password);
            if (plain == null) {
                r.message = "密码不对，或者文件被改坏了";
                return r;
            }
            JSONObject root = new JSONObject(new String(plain, "UTF-8"));
            if (root.optInt("format", 0) != FORMAT) {
                r.message = "数据包版本不支持（" + root.optInt("format", 0) + "）";
                return r;
            }
            JSONObject sections = root.optJSONObject("sections");
            if (sections == null) {
                r.message = "数据包内容不完整";
                return r;
            }
            // 实验室模组（整合包/自定义模式/贴图）先补进本机目录，已有的不覆盖
            restoreMods(c, new ByteArrayInputStream(all));

            String src = root.optString("account", "");
            r.account = src;

            String name = "";
            JSONObject prof = sections.optJSONObject(SEC_PROFILE);
            if (prof != null) {
                JSONObject pd = prof.optJSONObject("data");
                if (pd != null) name = pd.optString("name", "");
            }
            if (name == null || name.trim().length() == 0) name = "导入的账号";

            // 认人：先认包里的账号ID；老包没有ID（或ID对不上）时，退一步按昵称找本机同名账号，
            // 免得同一个包反复导出一堆同名账号
            AccountManager.Account exist = (src != null && src.length() > 0)
                    ? AccountManager.get(c, src) : null;
            if (exist == null && (src == null || src.length() == 0)) {
                for (AccountManager.Account a : AccountManager.list(c)) {
                    if (a.name != null && a.name.equals(name)) { exist = a; break; }
                }
            }

            String prev = AccountManager.currentId(c);
            String target;
            if (exist == null) {
                target = AccountManager.createWithId(c, src, name);
                r.created = true;
            } else {
                target = exist.id;
                name = exist.name;
            }
            r.newAccountId = target;
            if (!target.equals(prev)) AccountManager.switchTo(c, target);

            try {
                for (int i = 0; i < SECTIONS.length; i++) {
                    String key = SECTIONS[i];
                    JSONObject sec = sections.optJSONObject(key);
                    if (sec == null) continue;
                    JSONObject data = sec.optJSONObject("data");
                    if (data == null) continue;
                    long remote = sec.optLong("ts", 0L);
                    // 老包没有区块时间戳：按「最旧」算，只有本机这块从没改过才让进
                    if (remote <= 0L) remote = 1L;
                    long now = System.currentTimeMillis();
                    // 包里的时间戳不许超过现在，否则就成了一把「永久覆盖」的钥匙
                    if (remote > now) remote = now;
                    long local = ts(c, key);
                    // 五中币单独上锁：本机已经有币了，导入一律不许改余额（花掉也补不回来）
                    if (SEC_WALLET.equals(key) && !r.created && Store.coins(c) > 0) {
                        r.skipped.add(SECTION_NAMES[i]);
                        continue;
                    }
                    if (remote <= local) {
                        r.skipped.add(SECTION_NAMES[i]);
                        continue;
                    }
                    applySection(c, key, data);
                    sync(c).edit().putLong("ts_" + key, remote).apply();
                    r.applied.add(SECTION_NAMES[i]);
                }
            } finally {
                // 只是合并已有账号时，把当前账号切回原来那个，不打扰玩家
                if (!r.created && prev != null && prev.length() > 0) {
                    AccountManager.switchTo(c, prev);
                }
            }

            markTransfer(c);
            r.ok = true;
            StringBuilder sb = new StringBuilder();
            if (r.created) {
                sb.append("已新增账号「").append(name).append("」并切换过去");
                if (!r.applied.isEmpty()) {
                    sb.append("\n恢复内容：");
                    for (int i = 0; i < r.applied.size(); i++) {
                        if (i > 0) sb.append("、");
                        sb.append(r.applied.get(i));
                    }
                } else {
                    sb.append("\n包里没有可用的数据");
                }
                sb.append("\n本机原有账号不受影响。");
            } else {
                sb.append("本机已有账号「").append(name).append("」，没有新建，只按新旧合并。");
                if (!r.applied.isEmpty()) {
                    sb.append("\n已更新：");
                    for (int i = 0; i < r.applied.size(); i++) {
                        if (i > 0) sb.append("、");
                        sb.append(r.applied.get(i));
                    }
                }
                if (!r.skipped.isEmpty()) {
                    sb.append("\n较旧已跳过（不会把新数据顶掉）：");
                    for (int i = 0; i < r.skipped.size(); i++) {
                        if (i > 0) sb.append("、");
                        sb.append(r.skipped.get(i));
                    }
                }
                if (r.applied.isEmpty() && r.skipped.isEmpty()) sb.append("\n包里没有可用的数据");
            }
            r.message = sb.toString();
            return r;
        } catch (Throwable t) {
            r.message = "导入失败：" + t;
            return r;
        }
    }

    /** 从 zip 输入流导入（会先备份本机旧数据到私有目录） */
    public static Result importZip(Context c, InputStream in, String password) {
        Result r = new Result();
        try {
            byte[] all = readAll(in);
            byte[] enc = findEncEntry(new ByteArrayInputStream(all));
            if (enc == null) {
                r.message = "这个压缩包里没有账号数据（缺 account.json）";
                return r;
            }
            byte[] plain = decodePayload(enc, password);
            if (plain == null) {
                r.message = "密码不对，或者文件被改坏了";
                return r;
            }
            JSONObject root = new JSONObject(new String(plain, "UTF-8"));
            if (root.optInt("format", 0) != FORMAT) {
                r.message = "数据包版本不支持（" + root.optInt("format", 0) + "）";
                return r;
            }
            backupLocal(c);
            JSONObject sections = root.optJSONObject("sections");
            if (sections == null) {
                r.message = "数据包内容不完整";
                return r;
            }
            // 实验室模组先补进本机目录，已有的不覆盖
            restoreMods(c, new ByteArrayInputStream(all));
            r.account = root.optString("account", "");

            for (int i = 0; i < SECTIONS.length; i++) {
                String key = SECTIONS[i];
                JSONObject sec = sections.optJSONObject(key);
                if (sec == null) continue;
                long remote = sec.optLong("ts", 0L);
                // 2.2.0 之前的包没有区块时间戳（ts=0）：按「最旧」处理，
                // 只有本机这块也从没改过（ts=0）才让进，免得旧包顶掉新数据
                if (remote <= 0L) remote = 1L;
                long local = ts(c, key);
                if (remote <= local) {
                    r.skipped.add(SECTION_NAMES[i]);
                    continue;
                }
                JSONObject data = sec.optJSONObject("data");
                if (data == null) continue;
                applySection(c, key, data);
                sync(c).edit().putLong("ts_" + key, remote).apply();
                r.applied.add(SECTION_NAMES[i]);
            }
            markTransfer(c);
            r.ok = true;
            StringBuilder sb = new StringBuilder("导入完成");
            if (!r.applied.isEmpty()) {
                sb.append("\n已更新：");
                for (int i = 0; i < r.applied.size(); i++) {
                    if (i > 0) sb.append("、");
                    sb.append(r.applied.get(i));
                }
            }
            if (!r.skipped.isEmpty()) {
                sb.append("\n较旧已跳过（没覆盖新数据）：");
                for (int i = 0; i < r.skipped.size(); i++) {
                    if (i > 0) sb.append("、");
                    sb.append(r.skipped.get(i));
                }
            }
            if (r.applied.isEmpty() && r.skipped.isEmpty()) sb.append("\n包里没有可用的数据");
            r.message = sb.toString();
            return r;
        } catch (Throwable t) {
            r.message = "导入失败：" + t;
            return r;
        }
    }

    private static void applySection(Context c, String key, JSONObject d) throws Exception {
        if (SEC_PROFILE.equals(key)) {
            SharedPreferences p = prefs(c);
            SharedPreferences.Editor e = p.edit();
            if (d.has("name")) e.putString(MainActivity.KEY_NAME, d.optString("name", ""));
            if (d.has("avatar")) e.putString("wz_avatar", d.optString("avatar", "😀"));
            if (d.has("hasImg")) e.putBoolean("wz_avatar_img", d.optBoolean("hasImg", false));
            e.apply();
            if (d.has("img")) {
                byte[] b = Base64.decode(d.optString("img", ""), Base64.NO_WRAP);
                if (b != null && b.length > 0) {
                    FileOutputStream fos = new FileOutputStream(AccountManager.avatarFile(c));
                    try { fos.write(b); } finally { try { fos.close(); } catch (Exception ignored) {} }
                }
            } else if (d.has("hasImg") && !d.optBoolean("hasImg", false)) {
                File img = AccountManager.avatarFile(c);
                if (img != null && img.exists()) img.delete();
            }
        } else if (SEC_WALLET.equals(key)) {
            int coins = Math.max(0, d.optInt("coins", Store.coins(c)));
            prefs(c).edit().putInt("wz_coins", coins).apply();
            int draw = Math.max(0, d.optInt("draw", Store.drawChances(c)));
            prefs(c).edit().putInt("wz_draw_chances", draw).apply();
        } else if (SEC_WAREHOUSE.equals(key)) {
            JSONObject items = d.optJSONObject("items");
            Map<String, Integer> map = new LinkedHashMap<String, Integer>();
            if (items != null) {
                Iterator<String> it = items.keys();
                while (it.hasNext()) {
                    String id = it.next();
                    int n = items.optInt(id, 0);
                    if (n <= 0 || Store.byId(id) == null) continue;
                    Integer old = map.get(id);
                    map.put(id, old == null ? n : old + n);
                }
            }
            Store.saveWarehouse(c, map);
            JSONObject qin = d.optJSONObject("qin");
            if (qin != null) {
                Map<String, Integer> qmap = new LinkedHashMap<String, Integer>();
                Iterator<String> qit = qin.keys();
                while (qit.hasNext()) {
                    String id = qit.next();
                    int n = qin.optInt(id, 0);
                    if (n <= 0 || Store.byId(id) == null) continue;
                    Integer old = qmap.get(id);
                    qmap.put(id, old == null ? n : old + n);
                }
                Store.saveWarehouse(c, qmap, true);
            }
        } else if (SEC_STATS.equals(key)) {
            SharedPreferences p = AccountManager.prefs(c, "wz_stats");
            SharedPreferences.Editor e = p.edit();
            e.putInt("games", Math.max(0, d.optInt("games", 0)));
            e.putInt("wins", Math.max(0, d.optInt("wins", 0)));
            e.putInt("champ", Math.max(0, d.optInt("champ", 0)));
            long birth = d.optLong("birth", 0L);
            if (birth > 0L) e.putLong("birth", birth);
            JSONArray arr = d.optJSONArray("recent");
            StringBuilder sb = new StringBuilder();
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    String line = arr.optString(i, "");
                    if (line == null || line.trim().length() == 0) continue;
                    if (sb.length() > 0) sb.append('\n');
                    sb.append(line);
                }
            }
            e.putString("recent", sb.toString());
            e.apply();
        } else if (SEC_RANK.equals(key)) {
            SharedPreferences p = AccountManager.prefs(c, "wz_rank");
            JSONObject entries = d.optJSONObject("entries");
            SharedPreferences.Editor e = p.edit();
            e.clear();
            if (entries != null) {
                Iterator<String> it = entries.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    JSONObject one = entries.optJSONObject(k);
                    if (one == null) continue;
                    String t = one.optString("t", "s");
                    if ("i".equals(t)) e.putInt(k, one.optInt("v", 0));
                    else if ("l".equals(t)) e.putLong(k, one.optLong("v", 0L));
                    else if ("b".equals(t)) e.putBoolean(k, one.optBoolean("v", false));
                    else if ("f".equals(t)) e.putFloat(k, (float) one.optDouble("v", 0));
                    else e.putString(k, one.optString("v", ""));
                }
            }
            e.apply();
        }
    }

    /** 导入前把本机现有数据原样存一份到私有目录，万一合错了还能找回来 */
    private static void backupLocal(Context c) {
        try {
            JSONObject root = buildPayload(c);
            File dir = new File(c.getFilesDir(), "account-bak");
            if (!dir.exists()) dir.mkdirs();
            String name = "before-import-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".json";
            FileOutputStream fos = new FileOutputStream(new File(dir, name));
            try { fos.write(root.toString().getBytes("UTF-8")); } finally { try { fos.close(); } catch (Exception ignored) {} }
            // 只留最近 3 份
            File[] all = dir.listFiles();
            if (all != null && all.length > 3) {
                java.util.Arrays.sort(all, new java.util.Comparator<File>() {
                    public int compare(File a, File b) { return Long.compare(a.lastModified(), b.lastModified()); }
                });
                for (int i = 0; i < all.length - 3; i++) all[i].delete();
            }
        } catch (Throwable ignored) {}
    }

    private static byte[] findEncEntry(InputStream in) throws Exception {
        ZipInputStream zis = new ZipInputStream(in);
        try {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                String n = e.getName();
                if (n != null && (n.endsWith("account.json") || n.endsWith("account.enc") || n.endsWith(".enc"))) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int r;
                    while ((r = zis.read(buf)) > 0) bos.write(buf, 0, r);
                    return bos.toByteArray();
                }
            }
        } finally {
            try { zis.close(); } catch (Exception ignored) {}
        }
        return null;
    }

    // ===== 加密 =====

    private static byte[] encrypt(byte[] plain, String password) throws Exception {
        byte[] salt = new byte[16];
        byte[] iv = new byte[16];
        SecureRandom sr = new SecureRandom();
        sr.nextBytes(salt);
        sr.nextBytes(iv);
        byte[][] keys = derive(password, salt);
        Cipher ci = Cipher.getInstance("AES/CBC/PKCS5Padding");
        ci.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keys[0], "AES"), new IvParameterSpec(iv));
        byte[] ct = ci.doFinal(plain);
        byte[] tag = hmac(keys[1], salt, iv, ct);

        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        bos.write(MAGIC.getBytes("US-ASCII"));
        bos.write(salt);
        bos.write(iv);
        bos.write(tag);
        bos.write(ct);
        return bos.toByteArray();
    }

    /** 解码数据包：新包是明文 JSON，老包是加密（用密码解）；都失败返回 null */
    private static byte[] decodePayload(byte[] enc, String password) {
        if (enc == null) return null;
        try {
            new JSONObject(new String(enc, "UTF-8"));
            return enc; // 明文
        } catch (Throwable ignored) {}
        return decrypt(enc, password);
    }

    /** 解密失败（密码错/被改）返回 null */
    private static byte[] decrypt(byte[] all, String password) {
        try {
            if (all == null || all.length < 4 + 16 + 16 + 32) return null;
            if (!MAGIC.equals(new String(all, 0, 4, "US-ASCII"))) return null;
            byte[] salt = new byte[16];
            byte[] iv = new byte[16];
            byte[] tag = new byte[32];
            System.arraycopy(all, 4, salt, 0, 16);
            System.arraycopy(all, 20, iv, 0, 16);
            System.arraycopy(all, 36, tag, 0, 32);
            byte[] ct = new byte[all.length - 68];
            System.arraycopy(all, 68, ct, 0, ct.length);

            byte[][] keys = derive(password, salt);
            byte[] my = hmac(keys[1], salt, iv, ct);
            if (!MessageDigest.isEqual(tag, my)) return null;
            Cipher ci = Cipher.getInstance("AES/CBC/PKCS5Padding");
            ci.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keys[0], "AES"), new IvParameterSpec(iv));
            return ci.doFinal(ct);
        } catch (Throwable t) {
            return null;
        }
    }

    private static byte[][] derive(String password, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, ITER, 512);
        SecretKeyFactory f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1");
        byte[] okm = f.generateSecret(spec).getEncoded();
        byte[] enc = new byte[32];
        byte[] mac = new byte[32];
        System.arraycopy(okm, 0, enc, 0, 32);
        System.arraycopy(okm, 32, mac, 0, 32);
        return new byte[][]{enc, mac};
    }

    private static byte[] hmac(byte[] key, byte[] salt, byte[] iv, byte[] ct) throws Exception {
        Mac m = Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec(key, "HmacSHA256"));
        m.update(salt);
        m.update(iv);
        m.update(ct);
        return m.doFinal();
    }

    // ===== 实验室模组（整合包 / 自定义模式 / 牌面贴图）随账号包迁移 =====

    private static final String MOD_PREFIX = "mods/";

    /** 把 files/mods/ 整个目录压进压缩包，条目名以 mods/ 开头 */
    private static void packMods(Context c, ZipOutputStream zos) throws Exception {
        File root = Mods.root(c);
        File[] fs = root.listFiles();
        if (fs == null) return;
        for (File f : fs) addModFile(zos, f, "");
    }

    private static void addModFile(ZipOutputStream zos, File f, String rel) throws Exception {
        if (f.isDirectory()) {
            File[] fs = f.listFiles();
            if (fs != null) for (File x : fs) addModFile(zos, x, rel + f.getName() + "/");
            return;
        }
        if (f.length() <= 0 || f.length() > 4 * 1024 * 1024) return;
        String entry = MOD_PREFIX + rel + f.getName();
        zos.putNextEntry(new ZipEntry(entry));
        zos.write(readFile(f));
        zos.closeEntry();
    }

    /**
     * 从账号包还原模组目录。本机已存在的文件一律不覆盖（旧包不会顶掉本机后改的模组）；
     * 包里缺的整合包 / 模式 / 贴图补进来。
     */
    private static void restoreMods(Context c, InputStream in) {
        File root = Mods.root(c);
        try {
            ZipInputStream zis = new ZipInputStream(in);
            try {
                ZipEntry e;
                while ((e = zis.getNextEntry()) != null) {
                    String n = e.getName();
                    if (n == null || e.isDirectory()) continue;
                    if (!n.startsWith(MOD_PREFIX)) continue;
                    String rel = n.substring(MOD_PREFIX.length());
                    if (rel.length() == 0 || rel.contains("..")) continue;
                    File target = new File(root, rel);
                    File parent = target.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    if (target.exists()) continue;   // 本机已有，不覆盖
                    FileOutputStream fos = new FileOutputStream(target);
                    try {
                        byte[] buf = new byte[8192];
                        int r;
                        while ((r = zis.read(buf)) > 0) fos.write(buf, 0, r);
                    } finally {
                        try { fos.close(); } catch (Exception ignored) {}
                    }
                }
            } finally {
                try { zis.close(); } catch (Exception ignored) {}
            }
            Mods.reload();
        } catch (Throwable ignored) {}
    }

    // ===== 小工具 =====

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int r;
        while ((r = in.read(buf)) > 0) bos.write(buf, 0, r);
        return bos.toByteArray();
    }

    private static byte[] readFile(File f) throws Exception {
        FileInputStream fis = new FileInputStream(f);
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int r;
            while ((r = fis.read(buf)) > 0) bos.write(buf, 0, r);
            return bos.toByteArray();
        } finally {
            try { fis.close(); } catch (Exception ignored) {}
        }
    }

    private static String randHex(int bytes) {
        byte[] b = new byte[bytes];
        new SecureRandom().nextBytes(b);
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format(Locale.US, "%02x", x & 0xFF));
        return sb.toString();
    }
}
