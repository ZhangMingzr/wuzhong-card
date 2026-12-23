package wz.card.com;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * 段位：六年级上 → 九年级下，共 8 段，每段 100 分，积分制。
 * 赢上分、输掉分；有新手期保护、掉段保护和连败减半。
 * 玩法模式（非经典）积分双倍；每天登录可领 5 分。
 */
public final class Rank {

    private static final String P = "wz_rank";
    private static final int SEG = 100;

    public static final String[] TIERS = {
            "六年级上", "六年级下", "七年级上", "七年级下",
            "八年级上", "八年级下", "九年级上", "九年级下"
    };
    public static final String[] SHORT = {"六上", "六下", "七上", "七下", "八上", "八下", "九上", "九下"};

    private Rank() {}

    private static SharedPreferences sp(Context c) {
        return AccountManager.prefs(c, P);
    }

    public static int points(Context c) {
        return Math.max(0, sp(c).getInt("points", 0));
    }

    public static int best(Context c) {
        return Math.max(points(c), sp(c).getInt("best", 0));
    }

    /** 0..7 */
    public static int tier(Context c) {
        return tierOf(points(c));
    }

    public static int tierOf(int pts) {
        int t = Math.max(0, pts) / SEG;
        return Math.min(TIERS.length - 1, t);
    }

    public static String tierName(Context c) {
        return TIERS[tier(c)];
    }

    public static String shortName(Context c) {
        return SHORT[tier(c)];
    }

    /** 段内进度 0..100 */
    public static int progress(int pts) {
        if (tierOf(pts) == TIERS.length - 1 && pts >= TIERS.length * SEG) return SEG;
        return Math.max(0, pts) % SEG;
    }

    /** 距离下一段还差多少，顶段返回 0 */
    public static int toNext(int pts) {
        if (tierOf(pts) == TIERS.length - 1) return 0;
        return SEG - progress(pts);
    }

    /** 有升段动画待播时返回目标段位，否则 -1 */
    public static int pendingTier(Context c) {
        return sp(c).getInt("pendingTier", -1);
    }

    public static int pendingFrom(Context c) {
        return sp(c).getInt("pendingFrom", -1);
    }

    public static void clearPending(Context c) {
        sp(c).edit().remove("pendingTier").remove("pendingFrom").apply();
    }

    public static boolean isMax(Context c) {
        return tier(c) == TIERS.length - 1 && points(c) >= TIERS.length * SEG;
    }

    /** 每天第一次登录能领 5 分，返回本次实际领到的分数（0 = 今天领过了） */
    public static int claimDaily(Context c) {
        String today = new SimpleDateFormat("yyyyMMdd").format(new Date());
        SharedPreferences p = sp(c);
        if (today.equals(p.getString("claimDay", ""))) return 0;
        p.edit().putString("claimDay", today).apply();
        addPoints(c, 5);
        return 5;
    }

    public static boolean claimable(Context c) {
        String today = new SimpleDateFormat("yyyyMMdd").format(new Date());
        return !today.equals(sp(c).getString("claimDay", ""));
    }

    private static void addPoints(Context c, int delta) {
        SharedPreferences p = sp(c);
        int now = Math.max(0, p.getInt("points", 0) + delta);
        p.edit().putInt("points", now)
                .putInt("best", Math.max(now, p.getInt("best", 0)))
                .apply();
        AccountSync.touchRank(c);
    }

    public static class Result {
        public int delta;
        public int before, after;
        public int tierBefore, tierAfter;
        public boolean protectedLoss;
        public boolean newcomer;
        public boolean doubled;
    }

    /**
     * 一局结算。
     * @param win    是否夺冠（最后活着）
     * @param rank   名次（1 起，0 表示未知/淘汰）
     * @param mode   玩法模式编号，0=经典（其余算玩法模式，积分双倍）
     * @param aiLv   1=普通，0=简单
     */
    public static Result settle(Context c, boolean win, int rank, int players, int mode, int aiLv) {
        Result r = new Result();
        r.before = points(c);
        r.tierBefore = tierOf(r.before);

        SharedPreferences p = sp(c);
        int games = Stats.games(c);
        int loseStreak = p.getInt("loseStreak", 0);
        int protectLeft = p.getInt("protectLeft", 3);
        // 新手期（前 10 局）只加不扣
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

        // 难度：简单档少给，防刷
        if (aiLv <= 0) delta = Math.round(delta * 0.6f);

        // 玩法模式双倍
        if (mode != 0) {
            delta *= 2;
            r.doubled = true;
        }

        if (delta < 0) {
            if (newcomer) {
                delta = 0;
                r.protectedLoss = true;
                r.newcomer = true;
            } else if (protectLeft > 0) {
                delta = 0;
                r.protectedLoss = true;
                protectLeft--;
            } else if (loseStreak >= 3) {
                delta = delta / 2;
            }
        }

        r.delta = delta;
        addPoints(c, delta);
        r.after = points(c);
        r.tierAfter = tierOf(r.after);

        // 连败计数（赢一把清零）
        if (delta < 0) p.edit().putInt("loseStreak", loseStreak + 1).apply();
        else if (win || rank == 1) p.edit().putInt("loseStreak", 0).apply();

        // 进新段位：刷新掉段保护，并留一个「待播放升段动画」标记（回主菜单再演）
        if (r.tierAfter > r.tierBefore) {
            p.edit().putInt("protectLeft", 3)
                    .putInt("pendingTier", r.tierAfter)
                    .putInt("pendingFrom", r.tierBefore)
                    .apply();
        } else if (delta == 0 && r.protectedLoss && !newcomer) {
            p.edit().putInt("protectLeft", protectLeft).apply();
        }
        return r;
    }
}
