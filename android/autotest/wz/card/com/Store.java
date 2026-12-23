package wz.card.com;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 五中币 + 仓库（持久化在 SharedPreferences）。
 * 仓库按牌 id 堆叠计数，格式 "id:count;id:count"。
 * 市场价 = 星数 × 10；出售价 = 市场价 - 5。
 */
public class Store {
    private static final String PREFS = "wz_prefs";
    private static final String KEY_COINS = "wz_coins";
    private static final String KEY_WH = "wz_warehouse";

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static int coins(Context c) {
        return sp(c).getInt(KEY_COINS, 0);
    }

    public static void addCoins(Context c, int n) {
        SharedPreferences p = sp(c);
        int cur = p.getInt(KEY_COINS, 0) + n;
        if (cur < 0) cur = 0;
        p.edit().putInt(KEY_COINS, cur).apply();
    }

    public static boolean spendCoins(Context c, int n) {
        SharedPreferences p = sp(c);
        int cur = p.getInt(KEY_COINS, 0);
        if (cur < n) return false;
        p.edit().putInt(KEY_COINS, cur - n).apply();
        return true;
    }

    /** 仓库：id -> 数量（按加入顺序排列） */
    public static Map<String, Integer> warehouse(Context c) {
        Map<String, Integer> out = new LinkedHashMap<String, Integer>();
        String raw = sp(c).getString(KEY_WH, "");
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
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            if (e.getValue() == null || e.getValue() <= 0) continue;
            if (sb.length() > 0) sb.append(";");
            sb.append(e.getKey()).append(":").append(e.getValue());
        }
        sp(c).edit().putString(KEY_WH, sb.toString()).apply();
    }

    public static int countOf(Context c, String id) {
        Integer n = warehouse(c).get(id);
        return n == null ? 0 : n;
    }

    /** 加一张（同 id 自动堆叠） */
    public static void addCard(Context c, CardDef card) {
        if (card == null || card.virtual) return;
        if (byId(card.id) == null) return;
        Map<String, Integer> map = warehouse(c);
        Integer old = map.get(card.id);
        map.put(card.id, old == null ? 1 : old + 1);
        saveWarehouse(c, map);
    }

    /** 减一张，减到 0 自动移除 */
    public static boolean removeOne(Context c, String id) {
        Map<String, Integer> map = warehouse(c);
        Integer old = map.get(id);
        if (old == null || old <= 0) return false;
        if (old - 1 <= 0) map.remove(id);
        else map.put(id, old - 1);
        saveWarehouse(c, map);
        return true;
    }

    public static int totalCount(Context c) {
        int t = 0;
        for (Integer n : warehouse(c).values()) if (n != null) t += n;
        return t;
    }

    /** 按 id 查牌定义 */
    public static CardDef byId(String id) {
        if (id == null) return null;
        for (CardDef d : CardLibrary.ALL) {
            if (d != null && id.equals(d.id)) return d;
        }
        return null;
    }

    /** 市场价 = 星数 × 10 */
    public static int marketPrice(CardDef c) {
        return c.stars * 10;
    }

    /** 出售价 = 市场价 - 5（最低 1） */
    public static int sellPrice(CardDef c) {
        int v = c.stars * 10 - 5;
        return v < 1 ? 1 : v;
    }

    /** 胜利奖励：2人5、3人10、4人15 */
    public static int winReward(int playerCount) {
        return (playerCount - 1) * 5;
    }
}
