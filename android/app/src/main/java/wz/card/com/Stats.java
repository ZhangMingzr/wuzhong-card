package wz.card.com;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 生涯数据：对局/胜场/冠军 计数 + 最近战绩列表 + 建号日期。
 * 都存在 wz_stats 里，轻量，不参与联机同步。
 */
public final class Stats {

    private static final String P = "wz_stats";
    private static final String RECENT_MAX = "\n";

    private Stats() {}

    private static SharedPreferences sp(Context c) {
        return AccountManager.prefs(c, P);
    }

    /** 建号日：2026-10-19 00:00（CST），游戏开做那天算第 1 天 */
    private static final long BIRTH=1792339200000L;
    /** 旧版本误用的时间戳（2026-10-20 08:00 CST），老存档要迁过来 */
    private static final long BIRTH_OLD=1792454400000L;

    public static long birth(Context c) {
        SharedPreferences p = sp(c);
        long b = p.getLong("birth", 0L);
        if (b <= 0L || b == BIRTH_OLD) {
            b = BIRTH;
            p.edit().putLong("birth", b).apply();
        }
        return b;
    }

    /** 按本地日历日算，过零点就 +1，不会因为差几小时卡在同一天 */
    public static int days(Context c) {
        java.util.Calendar a = java.util.Calendar.getInstance();
        a.setTimeInMillis(birth(c));
        a.set(java.util.Calendar.HOUR_OF_DAY, 0);
        a.set(java.util.Calendar.MINUTE, 0);
        a.set(java.util.Calendar.SECOND, 0);
        a.set(java.util.Calendar.MILLISECOND, 0);
        java.util.Calendar b = java.util.Calendar.getInstance();
        long n = b.getTimeInMillis();
        b.set(java.util.Calendar.HOUR_OF_DAY, 0);
        b.set(java.util.Calendar.MINUTE, 0);
        b.set(java.util.Calendar.SECOND, 0);
        b.set(java.util.Calendar.MILLISECOND, 0);
        long d = (b.getTimeInMillis() - a.getTimeInMillis()) / 86400000L;
        return (int) Math.max(0, d) + 1;
    }

    public static int games(Context c) { return sp(c).getInt("games", 0); }

    public static int wins(Context c) { return sp(c).getInt("wins", 0); }

    public static int champ(Context c) { return sp(c).getInt("champ", 0); }

    public static int rate(Context c) {
        int g = games(c);
        if (g <= 0) return 0;
        return Math.round(wins(c) * 100f / g);
    }

    /** 最近战绩：每行 mode|名次|时间 */
    public static List<String[]> recent(Context c) {
        List<String[]> out = new ArrayList<String[]>();
        String raw = sp(c).getString("recent", "");
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n")) {
            if (line.trim().isEmpty()) continue;
            String[] p = line.split("\\|");
            if (p.length >= 3) out.add(p);
        }
        return out;
    }

    public static void record(Context c, String mode, int players, boolean win, int rank) {
        SharedPreferences p = sp(c);
        int games = p.getInt("games", 0) + 1;
        int wins = p.getInt("wins", 0) + (win ? 1 : 0);
        int champ = p.getInt("champ", 0) + (win ? 1 : 0);
        String rankText = rank > 0 ? ("第" + rank + "名") : (win ? "第1名" : "淘汰");
        String when = new SimpleDateFormat("MM-dd HH:mm").format(new Date());

        List<String[]> list = recent(c);
        list.add(0, new String[]{mode, rankText, when, String.valueOf(players)});
        while (list.size() > 8) list.remove(list.size() - 1);

        StringBuilder sb = new StringBuilder();
        for (String[] row : list) {
            if (sb.length() > 0) sb.append(RECENT_MAX);
            sb.append(row[0]).append('|').append(row[1]).append('|').append(row[2])
              .append('|').append(row.length > 3 ? row[3] : "0");
        }
        p.edit().putInt("games", games).putInt("wins", wins).putInt("champ", champ)
                .putString("recent", sb.toString()).apply();
        AccountSync.touchStats(c);
    }
}
