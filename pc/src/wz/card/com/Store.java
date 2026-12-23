package wz.card.com;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Random;

/**
 * 五中币 + 仓库 + 设置（PC 版：存在用户目录下的 Properties 文件里）。
 * 仓库按牌 id 堆叠计数，格式 "id:count;id:count"。
 * 市场价 = 星数 × 10；出售价 = 市场价 - 5。
 */
public class Store {
    private static final String KEY_COINS = "wz_coins";
    private static final String KEY_WH = "wz_warehouse";
    /** 大秦专属仓库：和普通仓库完全分开，大秦牌只能在这里 */
    private static final String KEY_WH_QIN = "wz_warehouse_qin";
    private static final String KEY_DAILY = "wz_daily_date";

    /** 市场不可购买（雪球/雪块/冰溜子是极寒专属，雪块只能由雪球冻成），每日礼包同样不送 */
    private static final String[] MARKET_HIDDEN = { "xueqiu", "xuekuai", "bingliuzi", "tuankan" };
    /** 当前账号的存档；切账号时整份换掉，币与仓库各算各的 */
    private static Properties PROPS = new Properties();
    private static String acctId = "";

    /** 相册头像文件（自己上传的自拍/照片）；没有就返回 null，回退到表情头像 */
    static File avatarFile() {
        return new File(dir(), "avatar.png");
    }

    private static java.awt.image.BufferedImage avatarCache;
    private static long avatarStamp = -1;

    static java.awt.image.BufferedImage avatarImage() {
        if ("false".equals(pref("wz_avatar_img", "true"))) return null;
        File f = avatarFile();
        if (!f.isFile()) return null;
        if (avatarCache != null && f.lastModified() == avatarStamp) return avatarCache;
        try {
            avatarCache = javax.imageio.ImageIO.read(f);
            avatarStamp = f.lastModified();
        } catch (Exception e) {
            avatarCache = null;
        }
        return avatarCache;
    }

    /** 存头像：居中裁成正方形并缩到 160×160，省空间也不糊 */
    static String setAvatarImage(File src) throws Exception {
        return setAvatarImage(javax.imageio.ImageIO.read(src));
    }

    /** 同上，但素材已经在内存里（拖进来的、剪贴板粘的） */
    static String setAvatarImage(java.awt.image.BufferedImage raw) throws Exception {
        if (raw == null) throw new Exception("这个文件不是图片");
        int side = Math.min(raw.getWidth(), raw.getHeight());
        if (side <= 0) throw new Exception("这张图读不出像素");
        int x = (raw.getWidth() - side) / 2, y = (raw.getHeight() - side) / 2;
        java.awt.image.BufferedImage sq = new java.awt.image.BufferedImage(160, 160,
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g2 = sq.createGraphics();
        g2.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.drawImage(raw, 0, 0, 160, 160, x, y, x + side, y + side, null);
        g2.dispose();
        File out = avatarFile();
        if (out.getParentFile() != null) out.getParentFile().mkdirs();
        javax.imageio.ImageIO.write(sq, "png", out);
        avatarCache = null;
        avatarStamp = -1;
        setPref("wz_avatar_img", "true");
        return out.getAbsolutePath();
    }

    static void clearAvatarImage() {
        File f = avatarFile();
        if (f.isFile()) f.delete();
        avatarCache = null;
        avatarStamp = -1;
    }

    /** 存档目录（残局快照等也放这儿） */
    static File dataDir() {
        return dir();
    }

    private static File dir() {
        File dir = new File(System.getProperty("user.home"), ".wuzhong");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private static File saveFile() {
        return new File(dir(), acctId.length() == 0 ? "save.properties" : "save_" + acctId + ".properties");
    }

    /** 切到某个账号：把它的存档读进来；老版本的 save.properties 自动归到第一个账号 */
    public static synchronized void bind(String id) {
        acctId = id == null ? "" : id;
        Properties np = new Properties();
        File f = saveFile();
        try {
            if (f.exists()) {
                FileInputStream in = new FileInputStream(f);
                try { np.load(in); } finally { in.close(); }
            } else {
                File old = new File(dir(), "save.properties");
                if (acctId.length() > 0 && old.exists()) {
                    FileInputStream in = new FileInputStream(old);
                    try { np.load(in); } finally { in.close(); }
                }
            }
        } catch (Exception ignored) { }
        PROPS = np;
    }

    static {
        String id = "";
        try { id = Accounts.ensure(); } catch (Throwable ignored) { }
        bind(id);
    }

    private static void flush() {
        try {
            FileOutputStream out = new FileOutputStream(saveFile());
            try { PROPS.store(out, "wuzhong save"); } finally { out.close(); }
        } catch (Exception ignored) { }
    }

    // ===== 设置项（昵称/模式/头像/键盘） =====
    public static String pref(String key, String def) {
        return PROPS.getProperty(key, def);
    }
    public static void setPref(String key, String val) {
        if (val == null) PROPS.remove(key); else PROPS.setProperty(key, val);
        flush();
    }

    /** 区块时间戳：档案 / 五中币 / 仓库各记各的，导入时只让更新的覆盖 */
    public static long ts(String sec) {
        try { return Long.parseLong(PROPS.getProperty("ts_" + sec, "0")); } catch (Exception e) { return 0; }
    }
    public static void setTs(String sec, long v) {
        PROPS.setProperty("ts_" + sec, String.valueOf(v));
        flush();
    }
    public static void touch(String sec) { setTs(sec, System.currentTimeMillis()); }

    public static int coins() {
        try { return Integer.parseInt(PROPS.getProperty(KEY_COINS, "0")); }
        catch (Exception e) { return 0; }
    }

    public static void setCoins(int n) {
        PROPS.setProperty(KEY_COINS, String.valueOf(Math.max(0, n)));
        flush();
    }

    public static void addCoins(int n) {
        int cur = Math.max(0, coins() + n);
        PROPS.setProperty(KEY_COINS, String.valueOf(cur));
        PROPS.setProperty("ts_wallet", String.valueOf(System.currentTimeMillis()));
        flush();
    }

    public static boolean spendCoins(int n) {
        int cur = coins();
        if (cur < n) return false;
        PROPS.setProperty(KEY_COINS, String.valueOf(cur - n));
        PROPS.setProperty("ts_wallet", String.valueOf(System.currentTimeMillis()));
        flush();
        return true;
    }

    /** 仓库：id -> 数量（按加入顺序排列） */
    public static Map<String, Integer> warehouse() { return warehouse(false); }

    public static Map<String, Integer> warehouse(boolean qin) {
        Map<String, Integer> out = new LinkedHashMap<String, Integer>();
        String raw = PROPS.getProperty(qin ? KEY_WH_QIN : KEY_WH, "");
        if (raw == null || raw.length() == 0) return out;
        // 兼容旧格式 "id,id,id"
        if (raw.indexOf(':') < 0) {
            for (String s : raw.split(",")) {
                s = s.trim();
                if (s.length() > 0 && byId(s) != null) {
                    Integer n = out.get(s);
                    out.put(s, n == null ? 1 : n + 1);
                }
            }
            return out;
        }
        for (String part : raw.split(";")) {
            part = part.trim();
            if (part.length() == 0) continue;
            int p = part.indexOf(':');
            String id = p > 0 ? part.substring(0, p) : part;
            int n = 1;
            if (p > 0) {
                try { n = Integer.parseInt(part.substring(p + 1)); } catch (Exception e) { n = 1; }
            }
            if (n <= 0) continue;
            if (byId(id) == null) continue;
            Integer old = out.get(id);
            out.put(id, old == null ? n : old + n);
        }
        return out;
    }

    public static void saveWarehouse(Map<String, Integer> map) { saveWarehouse(map, false); }

    public static void saveWarehouse(Map<String, Integer> map, boolean qin) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            if (e.getValue() == null || e.getValue() <= 0) continue;
            if (sb.length() > 0) sb.append(";");
            sb.append(e.getKey()).append(":").append(e.getValue());
        }
        PROPS.setProperty(qin ? KEY_WH_QIN : KEY_WH, sb.toString());
        PROPS.setProperty(qin ? "ts_warehouse_qin" : "ts_warehouse", String.valueOf(System.currentTimeMillis()));
        flush();
    }

    public static int countOf(String id) { return countOf(id, false); }

    public static int countOf(String id, boolean qin) {
        Integer n = warehouse(qin).get(id);
        return n == null ? 0 : n;
    }

    /** 加一张（同 id 自动堆叠）；qin=true 进大秦专属仓库 */
    public static void addCard(CardDef card) { addCard(card, false); }

    public static void addCard(CardDef card, boolean qin) {
        if (card == null || card.virtual) return;
        if (byId(card.id) == null) return;
        Map<String, Integer> map = warehouse(qin);
        Integer old = map.get(card.id);
        map.put(card.id, old == null ? 1 : old + 1);
        saveWarehouse(map, qin);
    }

    /** 减一张，减到 0 自动移除 */
    public static boolean removeOne(String id) { return removeOne(id, false); }

    public static boolean removeOne(String id, boolean qin) {
        Map<String, Integer> map = warehouse(qin);
        Integer old = map.get(id);
        if (old == null || old <= 0) return false;
        if (old - 1 <= 0) map.remove(id);
        else map.put(id, old - 1);
        saveWarehouse(map, qin);
        return true;
    }

    /** 清空仓库（一键转卖后调用） */
    public static void clearWarehouse() { clearWarehouse(false); }

    public static void clearWarehouse(boolean qin) {
        saveWarehouse(new LinkedHashMap<String, Integer>(), qin);
    }

    public static int totalCount() { return totalCount(false); }

    public static int totalCount(boolean qin) {
        int t = 0;
        for (Integer n : warehouse(qin).values()) if (n != null) t += n;
        return t;
    }

    /** 按 id 查牌定义 */
    public static CardDef byId(String id) {
        if (id == null) return null;
        for (CardDef d : CardLibrary.ALL) {
            if (d != null && id.equals(d.id)) return d;
        }
        // 实验室自定义牌（mod_ 开头）不在内置牌库里，从整合包反查
        return Mods.byId(id);
    }

    /** 市场价 = 星数 × 10；红星牌一颗星 150 五中币（和安卓同口径） */
    public static int marketPrice(CardDef c) {
        if (c == null) return 0;
        if (c.redStar) return Math.max(1, c.stars) * 150;
        return c.stars * 10;
    }

    /** 出售价 = 市场价 - 5（最低 1）；带固定出售价的牌（团刊）按固定价 */
    /** 只能用团刊换、五中币买不到的牌（超级棉手套）：换一张要几个团刊，不是这类牌返回 0 */
    public static int tradeInNeed(CardDef c) {
        if (c == null) return 0;
        return "chaojimianshoutao".equals(c.id) ? 1 : 0;
    }

    /** 拿什么牌去换（超级棉手套 → 团刊），不需要换的返回 null */
    public static String tradeInCardId(CardDef c) {
        return tradeInNeed(c) > 0 ? "tuankan" : null;
    }

    /** 仓库里现有的兑换物（团刊）张数 */
    public static int tradeInHave(CardDef c) {
        String id = tradeInCardId(c);
        return id == null ? 0 : countOf(id);
    }

    public static int sellPrice(CardDef c) {
        if (c != null && c.skills != null) {
            for (Skill s : c.skills) {
                if (s != null && s.sell > 0) return s.sell;
            }
        }
        // 0 星牌（如四不像）市场价 0：买是 0，卖也是 0，不能反手卖出 1 块
        if (c.stars <= 0) return 0;
        if (c.redStar) return Math.max(1, c.stars) * 150 - 5;
        int v = c.stars * 10 - 5;
        return v < 1 ? 1 : v;
    }

    /** 胜利奖励：2人5、3人10、4人15 */
    public static int winReward(int playerCount) {
        return (playerCount - 1) * 5;
    }

    // ===== 每日礼包：每天限领一张随机牌进仓库 =====

    /** 今天日期 yyyy-MM-dd（本地时区） */
    public static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
    }

    /** 今天是否已经领过礼包 */
    public static boolean dailyClaimedToday() {
        return today().equals(PROPS.getProperty(KEY_DAILY, ""));
    }

    /** 记录今天已领取 */
    public static void markDailyClaimed() {
        PROPS.setProperty(KEY_DAILY, today());
        flush();
    }

    public static boolean marketHidden(String id) {
        for (String h : MARKET_HIDDEN) if (h.equals(id)) return true;
        return false;
    }

    /** 从可交易牌池里随机抽一张（排除虚拟牌和隐藏牌） */
    public static CardDef randomDailyCard() {
        List<CardDef> pool = new ArrayList<CardDef>();
        for (CardDef d : CardLibrary.ALL) {
            if (d == null || d.virtual || d.qinOnly || marketHidden(d.id)) continue;
            pool.add(d);
        }
        if (pool.isEmpty()) return null;
        return pool.get(new Random().nextInt(pool.size()));
    }

    // ===== 抽卡（对局奖励）=====
    private static final String KEY_DRAW = "wz_draw_chances";
    private static final String KEY_DRAW_LOG = "wz_draw_log";
    private static final String KEY_REDEEMED = "wz_redeemed";
    private static final int LOG_MAX = 8;

    /** 攒着的抽卡次数 */
    public static int drawChances() {
        try { return Math.max(0, Integer.parseInt(PROPS.getProperty(KEY_DRAW, "0"))); }
        catch (Exception e) { return 0; }
    }

    public static void setDrawChances(int n) {
        PROPS.setProperty(KEY_DRAW, String.valueOf(Math.max(0, n)));
        PROPS.setProperty("ts_wallet", String.valueOf(System.currentTimeMillis()));
        flush();
    }

    public static void addDrawChance(int n) { setDrawChances(drawChances() + n); }

    /** 抽卡池：普通牌权重高，4-5 星稀一点，红星最难出（大秦专属/隐藏牌不进池） */
    public static CardDef randomDrawCard() {
        List<CardDef> pool = new ArrayList<CardDef>();
        List<Integer> weight = new ArrayList<Integer>();
        int total = 0;
        for (CardDef d : CardLibrary.ALL) {
            if (d == null || d.virtual || d.qinOnly || marketHidden(d.id)) continue;
            int w = d.redStar ? 1 : (d.stars >= 4 ? 3 : 16);
            pool.add(d);
            weight.add(w);
            total += w;
        }
        if (pool.isEmpty()) return null;
        int r = new Random().nextInt(total);
        for (int i = 0; i < pool.size(); i++) {
            r -= weight.get(i);
            if (r < 0) return pool.get(i);
        }
        return pool.get(pool.size() - 1);
    }

    /** 抽卡记录：新的在前，只留最近 8 张 */
    public static void logDraw(CardDef d) {
        if (d == null) return;
        List<String> keep = new ArrayList<String>();
        keep.add(d.id);
        for (CardDef old : recentDraws()) {
            if (keep.size() >= LOG_MAX) break;
            if (old != null && !old.id.equals(d.id)) keep.add(old.id);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < keep.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(keep.get(i));
        }
        PROPS.setProperty(KEY_DRAW_LOG, sb.toString());
        flush();
    }

    public static List<CardDef> recentDraws() {
        List<CardDef> out = new ArrayList<CardDef>();
        String s = PROPS.getProperty(KEY_DRAW_LOG, "");
        if (s == null || s.length() == 0) return out;
        for (String t : s.split(",")) {
            CardDef d = byId(t.trim());
            if (d != null) out.add(d);
        }
        return out;
    }

    // ===== 激活码：按账号隔离，一个码在一个号上只能兑一次 =====
    public static boolean redeemed(String code) {
        String raw = PROPS.getProperty(KEY_REDEEMED, "");
        if (raw == null || raw.length() == 0) return false;
        for (String t : raw.split(",")) if (t.trim().equalsIgnoreCase(code)) return true;
        return false;
    }

    public static void markRedeemed(String code) {
        String raw = PROPS.getProperty(KEY_REDEEMED, "");
        String nv = (raw == null || raw.length() == 0) ? code.toUpperCase() : raw + "," + code.toUpperCase();
        PROPS.setProperty(KEY_REDEEMED, nv);
        flush();
    }
}
