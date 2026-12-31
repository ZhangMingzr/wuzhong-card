package wz.card.com;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * 五中币 + 仓库（持久化在 SharedPreferences）。
 * 仓库按牌 id 堆叠计数，格式 "id:count;id:count"。
 * 市场价 = 星数 × 10；出售价 = 市场价 - 5。
 */
public class Store {
    private static final String PREFS = "wz_prefs";
    private static final String KEY_COINS = "wz_coins";
    private static final String KEY_WH = "wz_warehouse";
    /** 大秦专属仓库：和普通仓库分开存，互不通用 */
    private static final String KEY_WH_QIN = "wz_warehouse_qin";
    private static final String KEY_DAILY = "wz_daily_date";

    /** 市场不可购买（雪球/雪块/冰溜子是极寒专属，雪块只能由雪球冻成），每日礼包同样不送 */
    private static final String[] MARKET_HIDDEN = { "xueqiu", "xuekuai", "bingliuzi", "tuankan", "xiwobaiban" };

    private static SharedPreferences sp(Context c) {
        return AccountManager.prefs(c, PREFS);
    }

    public static int coins(Context c) {
        return sp(c).getInt(KEY_COINS, 0);
    }

    public static void addCoins(Context c, int n) {
        SharedPreferences p = sp(c);
        int cur = p.getInt(KEY_COINS, 0) + n;
        if (cur < 0) cur = 0;
        p.edit().putInt(KEY_COINS, cur).apply();
        AccountSync.touchWallet(c);
    }

    public static boolean spendCoins(Context c, int n) {
        SharedPreferences p = sp(c);
        int cur = p.getInt(KEY_COINS, 0);
        if (cur < n) return false;
        p.edit().putInt(KEY_COINS, cur - n).apply();
        AccountSync.touchWallet(c);
        return true;
    }

    /** 普通仓库：id -> 数量（按加入顺序排列） */
    public static Map<String, Integer> warehouse(Context c) {
        return warehouse(c, false);
    }

    /** qin=true 取大秦专属仓库，false 取普通仓库 */
    public static Map<String, Integer> warehouse(Context c, boolean qin) {
        Map<String, Integer> out = new LinkedHashMap<String, Integer>();
        String raw = sp(c).getString(qin ? KEY_WH_QIN : KEY_WH, "");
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

    public static void saveWarehouse(Context c, Map<String, Integer> map) {
        saveWarehouse(c, map, false);
    }

    public static void saveWarehouse(Context c, Map<String, Integer> map, boolean qin) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            if (e.getValue() == null || e.getValue() <= 0) continue;
            if (sb.length() > 0) sb.append(";");
            sb.append(e.getKey()).append(":").append(e.getValue());
        }
        sp(c).edit().putString(qin ? KEY_WH_QIN : KEY_WH, sb.toString()).apply();
        AccountSync.touchWarehouse(c);
    }

    public static int countOf(Context c, String id) {
        return countOf(c, id, false);
    }

    public static int countOf(Context c, String id, boolean qin) {
        Integer n = warehouse(c, qin).get(id);
        return n == null ? 0 : n;
    }

    /** 加一张（同 id 自动堆叠） */
    public static void addCard(Context c, CardDef card) {
        addCard(c, card, false);
    }

    public static void addCard(Context c, CardDef card, boolean qin) {
        if (card == null || card.virtual) return;
        if (byId(card.id) == null) return;
        Map<String, Integer> map = warehouse(c, qin);
        Integer old = map.get(card.id);
        map.put(card.id, old == null ? 1 : old + 1);
        saveWarehouse(c, map, qin);
    }

    /** 减一张，减到 0 自动移除 */
    public static boolean removeOne(Context c, String id) {
        return removeOne(c, id, false);
    }

    public static boolean removeOne(Context c, String id, boolean qin) {
        Map<String, Integer> map = warehouse(c, qin);
        Integer old = map.get(id);
        if (old == null || old <= 0) return false;
        if (old - 1 <= 0) map.remove(id);
        else map.put(id, old - 1);
        saveWarehouse(c, map, qin);
        return true;
    }

    /** 清空仓库（一键转卖后调用） */
    public static void clearWarehouse(Context c) {
        saveWarehouse(c, new LinkedHashMap<String, Integer>(), false);
    }

    public static int totalCount(Context c) {
        return totalCount(c, false);
    }

    public static int totalCount(Context c, boolean qin) {
        int t = 0;
        for (Integer n : warehouse(c, qin).values()) if (n != null) t += n;
        return t;
    }

    /** 按 id 查牌定义 */
    public static CardDef byId(String id) {
        if (id == null) return null;
        for (CardDef d : CardLibrary.ALL) {
            if (d != null && id.equals(d.id)) return d;
        }
        // 实验室自定义牌：仓库里买了以后也要能按 id 找回卡面
        CardDef custom = Mods.byId(id);
        if (custom != null) return custom;
        return null;
    }

    /** 市场价 = 星数 × 10；红星超稀有牌一颗星 150 五中币（铲车 750、城南老虎 600） */
    public static int marketPrice(CardDef c) {
        // 实验室自定义牌：按作者自己在实验室里定的价
        if (c != null && c.custom) return Mods.priceOf(c.id);
        if (c != null && c.redStar) return Math.max(1, c.stars) * 150;
        return c.stars * 10;
    }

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
    public static int tradeInHave(Context ctx, CardDef c) {
        String id = tradeInCardId(c);
        return id == null || ctx == null ? 0 : countOf(ctx, id);
    }

    /** 出售价 = 市场价 - 5（最低 1）；带固定出售价的牌（团刊）按固定价 */
    public static int sellPrice(CardDef c) {
        // 实验室自定义牌：卖出按作者定价的一半（下限 0，不倒贴）
        if (c != null && c.custom) {
            int p = Mods.priceOf(c.id);
            return Math.max(0, p / 2);
        }
        if (c != null && c.skills != null) {
            for (Skill s : c.skills) {
                if (s != null && s.sellRandom) {
                    return s.randomSellMin + new Random().nextInt(Math.max(1, s.randomSellMax - s.randomSellMin + 1));
                }
            }
        }
        if (c != null && c.skills != null) {
            for (Skill s : c.skills) {
                if (s != null && s.sell > 0) return s.sell;
            }
        }
        // 0 星牌（如四不像）市场价 0：买是 0，卖也是 0，不能反手卖出 1 块
        if (c.stars <= 0) return 0;
        // 红星超稀有：按一颗星 150 的市场价折 5 块回收
        if (c.redStar) return Math.max(1, c.stars * 150 - 5);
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
    public static boolean dailyClaimedToday(Context c) {
        return today().equals(sp(c).getString(KEY_DAILY, ""));
    }

    /** 记录今天已领取 */
    public static void markDailyClaimed(Context c) {
        sp(c).edit().putString(KEY_DAILY, today()).apply();
    }

    public static boolean marketHidden(String id) {
        for (String h : MARKET_HIDDEN) if (h.equals(id)) return true;
        return false;
    }

    // ===== 抽卡记录：最近抽到的牌（新的在前，最多 10 条） =====

    private static final String KEY_DRAW_LOG = "wz_draw_log";

    public static void logDraw(Context c, CardDef d) {
        if (d == null) return;
        String old = sp(c).getString(KEY_DRAW_LOG, "");
        List<String> keep = new ArrayList<String>();
        keep.add(d.id);
        if (old != null && old.length() > 0) {
            for (String t : old.split(",")) {
                String id = t.trim();
                if (id.length() == 0) continue;
                keep.add(id);
                if (keep.size() >= 10) break;
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < keep.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(keep.get(i));
        }
        sp(c).edit().putString(KEY_DRAW_LOG, sb.toString()).apply();
    }

    /** 最近抽到的牌，新的在前 */
    public static List<CardDef> recentDraws(Context c) {
        List<CardDef> out = new ArrayList<CardDef>();
        String s = sp(c).getString(KEY_DRAW_LOG, "");
        if (s == null || s.length() == 0) return out;
        for (String t : s.split(",")) {
            String id = t.trim();
            if (id.length() == 0) continue;
            CardDef d = byId(id);
            if (d != null) out.add(d);
        }
        return out;
    }

    // ===== 对局奖励：打完一局（训练场不算）就攒 1 次抽卡，次数可叠加 =====

    private static final String KEY_DRAW = "wz_draw_chances";

    /** 攒着的抽卡次数 */
    public static int drawChances(Context c) {
        return sp(c).getInt(KEY_DRAW, 0);
    }

    public static void addDrawChance(Context c, int n) {
        int cur = drawChances(c) + n;
        if (cur < 0) cur = 0;
        sp(c).edit().putInt(KEY_DRAW, cur).apply();
        AccountSync.touchWallet(c);
    }

    /** 抽一次：够次数就扣一次并返回抽到的牌，不够返回 null */
    public static CardDef drawOnce(Context c) {
        if (drawChances(c) <= 0) return null;
        CardDef d = randomDrawCard();
        if (d == null) return null;
        addDrawChance(c, -1);
        if (!d.qinOnly && !d.sgOnly) Store.addCard(c, d);
        return d;
    }

    /** 对局奖励的抽卡池：普通牌权重高，4-5 星稀一点，红星铲车最难出 */
    public static CardDef randomDrawCard() {
        List<CardDef> pool = new ArrayList<CardDef>();
        List<Integer> weight = new ArrayList<Integer>();
        int total = 0;
        for (CardDef d : CardLibrary.ALL) {
            if (d == null || d.virtual || d.qinOnly || d.sgOnly || marketHidden(d.id)) continue;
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

    /** 从可交易牌池里随机抽一张（排除虚拟牌和隐藏牌） */
    public static CardDef randomDailyCard(Context c) {
        List<CardDef> pool = new ArrayList<CardDef>();
        for (CardDef d : CardLibrary.ALL) {
            if (d == null || d.virtual || d.qinOnly || d.sgOnly || marketHidden(d.id)) continue;
            pool.add(d);
        }
        if (pool.isEmpty()) return null;
        return pool.get(new Random().nextInt(pool.size()));
    }
}
