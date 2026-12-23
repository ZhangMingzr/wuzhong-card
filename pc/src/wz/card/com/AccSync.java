package wz.card.com;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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
 * 账号包导出/导入（PC 版），格式和安卓完全一致：
 * WZA1 + salt16 + iv16 + hmac32 + AES-256-CBC(PKCS5)，PBKDF2-HMAC-SHA1 60000 轮 64 字节。
 * 所以安卓导出的包能在 PC 导入，PC 导出的包也能在安卓导入。
 */
public final class AccSync {
    public static final int FORMAT = 1;
    private static final int ITER = 60000;

    public static class Res {
        public boolean ok;
        public boolean created;
        public String message = "";
        public String account = "";
        public String newId = "";
        public boolean needPwd = false;
        public List<String> applied = new ArrayList<String>();
        public List<String> skipped = new ArrayList<String>();
    }

    private static final String[] SECS = {"profile", "wallet", "warehouse", "warehouse_qin"};
    private static final String[] NAMES = {"档案", "五中币", "仓库", "大秦仓库"};

    // ===== 导出 =====
    /** 无密码导出：直接写 account.json，谁的电脑都能打开看（账号本来就不设密码了） */
    public static void exportPlain(File zip) throws Exception {
        Accounts.Acc id = Accounts.current();
        Map<String, Object> root = buildRoot(id);
        ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip));
        try {
            z.putNextEntry(new ZipEntry("account.json"));
            z.write(Json.write(root).getBytes("UTF-8"));
            z.closeEntry();
            z.putNextEntry(new ZipEntry("说明.txt"));
            z.write(("五中装备牌 · 账号备份\n\n账号：" + id.name + "\n\n"
                    + "这是五中币、仓库、昵称、抽卡次数、实验室模组的备份，换手机/换电脑时在「账号与数据 → 导入备份」里选它。\n"
                    + "没有密码，直接导入；导入是新增一个账号，不会覆盖本机已有账号。\n").getBytes("UTF-8"));
            z.closeEntry();
            packMods(z);
        } finally { z.close(); }
    }

    public static void export(File zip, String pwd) throws Exception {
        Accounts.Acc id = Accounts.current();
        Map<String, Object> root = buildRoot(id);
        byte[] enc = encrypt(Json.write(root).getBytes("UTF-8"), pwd);

        ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip));
        try {
            z.putNextEntry(new ZipEntry("account.enc"));
            z.write(enc);
            z.closeEntry();
            z.putNextEntry(new ZipEntry("说明.txt"));
            z.write(("五中装备牌 · 账号备份\n\n账号：" + id.name + "\n密码：你自己设的那个\n\n"
                    + "这是五中币、仓库、昵称的加密备份，换手机/换电脑时在「账号与数据 → 导入账号」里选它。\n"
                    + "导入是新增一个账号，不会覆盖本机已有账号；同一个包反复导入不会把花掉的币刷回来。\n").getBytes("UTF-8"));
            z.closeEntry();
            packMods(z);
        } finally { z.close(); }
    }

    private static Map<String, Object> buildRoot(Accounts.Acc id) {
        long now = System.currentTimeMillis();
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("format", Double.valueOf(FORMAT));
        root.put("pkg", "wz.card.com");
        root.put("account", id.id);
        root.put("exportedAt", Double.valueOf(now));

        Map<String, Object> secs = new LinkedHashMap<String, Object>();
        Map<String, Object> prof = new LinkedHashMap<String, Object>();
        prof.put("name", id.name);
        prof.put("avatar", Store.pref("wz_avatar", "\uD83D\uDE00"));
        try {
            java.awt.image.BufferedImage av = Store.avatarImage();
            if (av != null) {
                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                javax.imageio.ImageIO.write(av, "png", bo);
                prof.put("hasImg", Boolean.TRUE);
                prof.put("img", java.util.Base64.getEncoder().encodeToString(bo.toByteArray()));
            }
        } catch (Throwable ignored) { }
        secs.put("profile", wrap(Store.ts("profile") > 0 ? Store.ts("profile") : now, prof));

        Map<String, Object> wal = new LinkedHashMap<String, Object>();
        long wts = Store.ts("wallet");
        wal.put("coins", Double.valueOf(Store.coins()));
        wal.put("draw", Double.valueOf(Store.drawChances()));
        secs.put("wallet", wrap(wts > 0 ? wts : now, wal));

        Map<String, Object> wh = new LinkedHashMap<String, Object>();
        Map<String, Object> items = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, Integer> e : Store.warehouse().entrySet()) items.put(e.getKey(), Double.valueOf(e.getValue()));
        wh.put("items", items);
        long hts = Store.ts("warehouse");
        secs.put("warehouse", wrap(hts > 0 ? hts : now, wh));

        Map<String, Object> qwh = new LinkedHashMap<String, Object>();
        Map<String, Object> qitems = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, Integer> e : Store.warehouse(true).entrySet()) qitems.put(e.getKey(), Double.valueOf(e.getValue()));
        qwh.put("items", qitems);
        long qts = Store.ts("warehouse_qin");
        secs.put("warehouse_qin", wrap(qts > 0 ? qts : now, qwh));

        root.put("sections", secs);
        return root;
    }

    private static Map<String, Object> wrap(long ts, Map<String, Object> data) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("ts", Double.valueOf(ts));
        m.put("data", data);
        return m;
    }

    // ===== 导入 =====
    @SuppressWarnings("unchecked")
    public static Res importZip(File zip, String pwd) {
        Res r = new Res();
        try {
            byte[] plain = findPlain(zip);
            if (plain == null) {
                byte[] enc = findEnc(zip);
                if (enc == null) { r.message = "这个压缩包里没有账号数据"; return r; }
                if (pwd == null || pwd.length() == 0) {
                    r.needPwd = true;
                    r.message = "这是老版本的加密账号包，需要密码";
                    return r;
                }
                plain = decrypt(enc, pwd);
                if (plain == null) { r.message = "密码不对，或者文件被改坏了"; return r; }
            }
            Object parsed = Json.parse(new String(plain, "UTF-8"));
            if (!(parsed instanceof Map)) { r.message = "数据包内容不完整"; return r; }
            Map<String, Object> root = (Map<String, Object>) parsed;
            int fmt = num(root.get("format"));
            if (fmt != FORMAT) { r.message = "数据包版本不支持（" + fmt + "）"; return r; }
            Map<String, Object> sections = (Map<String, Object>) root.get("sections");
            if (sections == null) { r.message = "数据包内容不完整"; return r; }

            // 实验室模组先补进本机目录，已有的不覆盖
            restoreMods(zip);

            String src = str(root.get("account"));
            String name = "";
            Map<String, Object> prof = (Map<String, Object>) sections.get("profile");
            if (prof != null) {
                Map<String, Object> pd = (Map<String, Object>) prof.get("data");
                if (pd != null) name = str(pd.get("name"));
            }
            if (name.length() == 0) name = "导入的账号";
            r.account = src;

            Accounts.Acc exist = src.length() > 0 ? Accounts.get(src) : null;
            if (exist == null && src.length() == 0) {
                for (Accounts.Acc a : Accounts.list()) if (a.name.equals(name)) { exist = a; break; }
            }

            String prev = Accounts.currentId();
            String target;
            if (exist == null) {
                target = Accounts.createWithId(src, name, pwd);
                r.created = true;
            } else {
                target = exist.id;
                name = exist.name;
            }
            r.newId = target;
            if (!target.equals(prev)) Accounts.switchTo(target);

            try {
                for (int k = 0; k < SECS.length; k++) {
                    String key = SECS[k];
                    Map<String, Object> sec = (Map<String, Object>) sections.get(key);
                    if (sec == null) continue;
                    Map<String, Object> data = (Map<String, Object>) sec.get("data");
                    if (data == null) continue;
                    long remote = (long) dbl(sec.get("ts"));
                    if (remote <= 0) remote = 1;
                    long now = System.currentTimeMillis();
                    if (remote > now) remote = now;
                    long local = Store.ts(key);
                    if ("wallet".equals(key) && !r.created && Store.coins() > 0) {
                        r.skipped.add(NAMES[k]);
                        continue;
                    }
                    if (remote <= local) { r.skipped.add(NAMES[k]); continue; }
                    apply(key, data, name);
                    Store.setTs(key, remote);
                    r.applied.add(NAMES[k]);
                }
            } finally {
                if (!r.created && prev.length() > 0) Accounts.switchTo(prev);
            }

            r.ok = true;
            StringBuilder sb = new StringBuilder();
            if (r.created) {
                sb.append("已新增账号「").append(name).append("」并切换过去");
                sb.append(r.applied.isEmpty() ? "\n包里没有可用的数据" : "\n恢复内容：" + join(r.applied));
                sb.append("\n本机原有账号不受影响。");
            } else {
                sb.append("本机已有账号「").append(name).append("」，没有新建，只按新旧合并。");
                if (!r.applied.isEmpty()) sb.append("\n已更新：").append(join(r.applied));
                if (!r.skipped.isEmpty()) sb.append("\n较旧已跳过：" ).append(join(r.skipped));
            }
            r.message = sb.toString();
            return r;
        } catch (Throwable t) {
            r.message = "导入失败：" + t;
            return r;
        }
    }

    private static String join(List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < l.size(); i++) { if (i > 0) sb.append("、"); sb.append(l.get(i)); }
        return sb.toString();
    }

    private static void apply(String key, Map<String, Object> data, String name) {
        if ("profile".equals(key)) {
            Accounts.rename(Accounts.currentId(), name);
            Store.setPref("wz_name", name);
            String av = str(data.get("avatar"));
            if (av.length() > 0) Store.setPref("wz_avatar", av);
            Object img = data.get("img");
            if (img instanceof String && ((String) img).length() > 0) {
                try {
                    byte[] raw = java.util.Base64.getDecoder().decode((String) img);
                    java.awt.image.BufferedImage bi = javax.imageio.ImageIO.read(
                            new java.io.ByteArrayInputStream(raw));
                    if (bi != null) Store.setAvatarImage(bi);
                } catch (Throwable ignored) { }
            }
        } else if ("wallet".equals(key)) {
            int coins = Math.max(0, num(data.get("coins")));
            Store.setCoins(coins);
            if (data.get("draw") != null) Store.setDrawChances(Math.max(0, num(data.get("draw"))));
        } else if ("warehouse".equals(key)) {
            Map<String, Integer> map = new LinkedHashMap<String, Integer>();
            Object it = data.get("items");
            if (it instanceof Map) {
                for (Map.Entry<String, Object> e : ((Map<String, Object>) it).entrySet()) {
                    int n = num(e.getValue());
                    if (n <= 0 || Store.byId(e.getKey()) == null) continue;
                    map.put(e.getKey(), n);
                }
            }
            Store.saveWarehouse(map);
        } else if ("warehouse_qin".equals(key)) {
            Map<String, Integer> map = new LinkedHashMap<String, Integer>();
            Object it = data.get("items");
            if (it instanceof Map) {
                for (Map.Entry<String, Object> e : ((Map<String, Object>) it).entrySet()) {
                    int n = num(e.getValue());
                    if (n <= 0 || Store.byId(e.getKey()) == null) continue;
                    map.put(e.getKey(), n);
                }
            }
            Store.saveWarehouse(map, true);
        }
    }

    private static int str2int(Object o) { return num(o); }
    private static int num(Object o) { return o instanceof Number ? ((Number) o).intValue() : 0; }
    private static double dbl(Object o) { return o instanceof Number ? ((Number) o).doubleValue() : 0; }
    private static String str(Object o) { return o == null ? "" : o.toString(); }

    // ===== 实验室模组（整合包 / 自定义模式 / 牌面贴图 / 背景 / 音效）随账号包迁移 =====
    private static final String MOD_PREFIX = "mods/";

    private static void packMods(ZipOutputStream z) throws Exception {
        File root = Mods.root();
        File[] fs = root.listFiles();
        if (fs == null) return;
        for (File f : fs) addModFile(z, f, "");
    }

    private static void addModFile(ZipOutputStream z, File f, String rel) throws Exception {
        if (f.isDirectory()) {
            File[] fs = f.listFiles();
            if (fs != null) for (File x : fs) addModFile(z, x, rel + f.getName() + "/");
            return;
        }
        if (f.length() <= 0 || f.length() > 8 * 1024 * 1024) return;
        z.putNextEntry(new ZipEntry(MOD_PREFIX + rel + f.getName()));
        FileInputStream fis = new FileInputStream(f);
        try {
            byte[] buf = new byte[8192]; int n;
            while ((n = fis.read(buf)) > 0) z.write(buf, 0, n);
        } finally { try { fis.close(); } catch (Throwable ignored) { } }
        z.closeEntry();
    }

    private static void restoreMods(File zip) {
        File root = Mods.root();
        try {
            ZipInputStream z = new ZipInputStream(new FileInputStream(zip));
            try {
                ZipEntry e;
                while ((e = z.getNextEntry()) != null) {
                    String n = e.getName();
                    if (n == null || e.isDirectory() || !n.startsWith(MOD_PREFIX)) continue;
                    String rel = n.substring(MOD_PREFIX.length());
                    if (rel.length() == 0 || rel.contains("..")) continue;
                    File target = new File(root, rel);
                    File parent = target.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    if (target.exists()) continue;
                    FileOutputStream fos = new FileOutputStream(target);
                    try {
                        byte[] buf = new byte[8192]; int r;
                        while ((r = z.read(buf)) > 0) fos.write(buf, 0, r);
                    } finally { try { fos.close(); } catch (Throwable ignored) { } }
                }
            } finally { z.close(); }
            Mods.invalidate();
        } catch (Throwable ignored) { }
    }

    // ===== 加密 =====
    private static byte[] encrypt(byte[] plain, String pwd) throws Exception {
        byte[] salt = new byte[16], iv = new byte[16];
        SecureRandom r = new SecureRandom(); r.nextBytes(salt); r.nextBytes(iv);
        byte[] k = derive(pwd, salt);
        Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(slice(k, 0, 32), "AES"), new IvParameterSpec(iv));
        byte[] ct = c.doFinal(plain);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(slice(k, 32, 32), "HmacSHA256"));
        mac.update(salt); mac.update(iv); mac.update(ct);
        byte[] tag = mac.doFinal();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write("WZA1".getBytes("UTF-8")); out.write(salt); out.write(iv); out.write(tag); out.write(ct);
        return out.toByteArray();
    }

    private static byte[] decrypt(byte[] b, String pwd) {
        try {
            if (b.length < 68 || b[0] != 'W' || b[1] != 'Z' || b[2] != 'A' || b[3] != '1') return null;
            byte[] salt = slice(b, 4, 16), iv = slice(b, 20, 16), tag = slice(b, 36, 32), ct = slice(b, 68, b.length - 68);
            byte[] k = derive(pwd, salt);
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(slice(k, 32, 32), "HmacSHA256"));
            mac.update(salt); mac.update(iv); mac.update(ct);
            if (!MessageDigest.isEqual(mac.doFinal(), tag)) return null;
            Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
            c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(slice(k, 0, 32), "AES"), new IvParameterSpec(iv));
            return c.doFinal(ct);
        } catch (Throwable t) { return null; }
    }

    private static byte[] derive(String pwd, byte[] salt) throws Exception {
        SecretKeyFactory f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1");
        PBEKeySpec spec = new PBEKeySpec(pwd.toCharArray(), salt, ITER, 512);
        return f.generateSecret(spec).getEncoded();
    }

    private static byte[] slice(byte[] b, int off, int len) {
        byte[] r = new byte[len];
        System.arraycopy(b, off, r, 0, len);
        return r;
    }

    private static byte[] findEnc(File zip) throws Exception {
        ZipInputStream z = new ZipInputStream(new FileInputStream(zip));
        try {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                if (!e.getName().endsWith("account.enc")) continue;
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192]; int n;
                while ((n = z.read(buf)) > 0) out.write(buf, 0, n);
                return out.toByteArray();
            }
        } finally { z.close(); }
        return null;
    }

    /** 无密码包：直接读 account.json */
    private static byte[] findPlain(File zip) throws Exception {
        ZipInputStream z = new ZipInputStream(new FileInputStream(zip));
        try {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                if (!e.getName().endsWith("account.json")) continue;
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192]; int n;
                while ((n = z.read(buf)) > 0) out.write(buf, 0, n);
                return out.toByteArray();
            }
        } finally { z.close(); }
        return null;
    }
}
