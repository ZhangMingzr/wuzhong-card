package wz.card.com;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 段位（PC 版，和安卓同一套规则）：六年级上 → 九年级下共 8 段，每段 100 分。
 * 赢上分、输掉分；新手期（前 10 局）不扣分、掉段保护 3 次、三连败后扣分减半。
 * 玩法模式（非经典）积分双倍；每天登录可领 5 分。
 */
public final class Rank {

    private static final String P = "wz_rank_";
    private static final int SEG = 100;

    public static final String[] TIERS = {
            "六年级上", "六年级下", "七年级上", "七年级下",
            "八年级上", "八年级下", "九年级上", "九年级下"
    };
    public static final String[] SHORT = {"六上", "六下", "七上", "七下", "八上", "八下", "九上", "九下"};

    private Rank() {}

    private static int get(String k, int d) {
        try { return Integer.parseInt(Store.pref(P + k, String.valueOf(d))); }
        catch (Exception e) { return d; }
    }

    private static void put(String k, int v) { Store.setPref(P + k, String.valueOf(v)); }

    public static int points() { return Math.max(0, get("points", 0)); }

    public static int best() { return Math.max(points(), get("best", 0)); }

    public static int tier() { return tierOf(points()); }

    public static int tierOf(int pts) {
        int t = Math.max(0, pts) / SEG;
        return Math.min(TIERS.length - 1, t);
    }

    public static String tierName() { return TIERS[tier()]; }

    public static String shortName() { return SHORT[tier()]; }

    public static int progress(int pts) {
        if (tierOf(pts) == TIERS.length - 1 && pts >= TIERS.length * SEG) return SEG;
        return Math.max(0, pts) % SEG;
    }

    public static int toNext(int pts) {
        if (tierOf(pts) == TIERS.length - 1) return 0;
        return SEG - progress(pts);
    }

    public static int pendingTier() { return get("pendingTier", -1); }

    public static int pendingFrom() { return get("pendingFrom", -1); }

    public static void clearPending() {
        Store.setPref(P + "pendingTier", "-1");
        Store.setPref(P + "pendingFrom", "-1");
    }

    public static boolean isMax() { return tier() == TIERS.length - 1 && points() >= TIERS.length * SEG; }

    public static int claimDaily() {
        String today = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        if (today.equals(Store.pref(P + "claimDay", ""))) return 0;
        Store.setPref(P + "claimDay", today);
        addPoints(5);
        return 5;
    }

    public static boolean claimable() {
        String today = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        return !today.equals(Store.pref(P + "claimDay", ""));
    }

    private static void addPoints(int delta) {
        int now = Math.max(0, points() + delta);
        Store.setPref(P + "points", String.valueOf(now));
        Store.setPref(P + "best", String.valueOf(Math.max(now, get("best", 0))));
    }

    public static class Result {
        public int delta;
        public int before, after;
        public int tierBefore, tierAfter;
        public boolean protectedLoss;
        public boolean newcomer;
        public boolean doubled;
    }

    /** 一局结算：win=夺冠，rank=名次（0 未知），mode 0=经典（其余双倍），aiLv 0=简单 */
    public static Result settle(boolean win, int rank, int players, int mode, int aiLv) {
        Result r = new Result();
        r.before = points();
        r.tierBefore = tierOf(r.before);

        int games = Stats.games();
        int loseStreak = get("loseStreak", 0);
        int protectLeft = get("protectLeft", 3);
        boolean newcomer = games < 10;
        r.newcomer = newcomer;

        int delta;
        if (win || rank == 1) {
            delta = 24;
            if (players >= 4) delta += 3;
        } else {
            delta = -18;
            if (rank == 2) delta = Math.round(delta * 0.5f);
            else if (rank == 3) delta = Math.round(delta * 0.25f);
        }
        if (aiLv <= 0) delta = Math.round(delta * 0.6f);
        if (mode != 0) {
            delta *= 2;
            r.doubled = true;
        }
        if (delta < 0) {
            if (newcomer) {
                delta = 0;
                r.protectedLoss = true;
            } else if (protectLeft > 0) {
                delta = 0;
                r.protectedLoss = true;
                protectLeft--;
            } else if (loseStreak >= 3) {
                delta = delta / 2;
            }
        }
        r.delta = delta;
        addPoints(delta);
        r.after = points();
        r.tierAfter = tierOf(r.after);

        if (delta < 0) put("loseStreak", loseStreak + 1);
        else if (win || rank == 1) put("loseStreak", 0);

        if (r.tierAfter > r.tierBefore) {
            put("protectLeft", 3);
            put("pendingTier", r.tierAfter);
            put("pendingFrom", r.tierBefore);
        } else if (delta == 0 && r.protectedLoss && !newcomer) {
            put("protectLeft", protectLeft);
        }
        return r;
    }
}
