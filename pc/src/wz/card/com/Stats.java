package wz.card.com;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 生涯数据（PC 版）：对局/胜场/冠军计数、最近战绩、建号日期。
 */
public final class Stats {

    private static final String P = "wz_stats_";
    /** 建号日：2026-10-19 00:00（CST），游戏开做那天算第 1 天 */
    private static final long BIRTH = 1792339200000L;
    private static final long BIRTH_OLD = 1792454400000L;

    private Stats() {}

    private static int get(String k, int d) {
        try { return Integer.parseInt(Store.pref(P + k, String.valueOf(d))); }
        catch (Exception e) { return d; }
    }

    private static void put(String k, int v) { Store.setPref(P + k, String.valueOf(v)); }

    public static long birth() {
        long b;
        try { b = Long.parseLong(Store.pref(P + "birth", "0")); } catch (Exception e) { b = 0; }
        if (b <= 0L || b == BIRTH_OLD) {
            b = BIRTH;
            Store.setPref(P + "birth", String.valueOf(b));
        }
        return b;
    }

    public static int days() {
        java.util.Calendar a = java.util.Calendar.getInstance();
        a.setTimeInMillis(birth());
        a.set(java.util.Calendar.HOUR_OF_DAY, 0);
        a.set(java.util.Calendar.MINUTE, 0);
        a.set(java.util.Calendar.SECOND, 0);
        a.set(java.util.Calendar.MILLISECOND, 0);
        java.util.Calendar b = java.util.Calendar.getInstance();
        b.set(java.util.Calendar.HOUR_OF_DAY, 0);
        b.set(java.util.Calendar.MINUTE, 0);
        b.set(java.util.Calendar.SECOND, 0);
        b.set(java.util.Calendar.MILLISECOND, 0);
        long d = (b.getTimeInMillis() - a.getTimeInMillis()) / 86400000L;
        return (int) Math.max(0, d) + 1;
    }

    public static int games() { return get("games", 0); }

    public static int wins() { return get("wins", 0); }

    public static int champ() { return get("champ", 0); }

    public static int rate() {
        int g = games();
        if (g <= 0) return 0;
        return Math.round(wins() * 100f / g);
    }

    /** 最近战绩：mode|名次|时间|人数 */
    public static List<String[]> recent() {
        List<String[]> out = new ArrayList<String[]>();
        String raw = Store.pref(P + "recent", "");
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n")) {
            if (line.trim().isEmpty()) continue;
            String[] p = line.split("\\|");
            if (p.length >= 3) out.add(p);
        }
        return out;
    }

    public static void record(String mode, int players, boolean win, int rank) {
        int games = get("games", 0) + 1;
        int wins = get("wins", 0) + (win ? 1 : 0);
        int champ = get("champ", 0) + (win ? 1 : 0);
        String rankText = rank > 0 ? ("第" + rank + "名") : (win ? "第1名" : "淘汰");
        String when = new SimpleDateFormat("MM-dd HH:mm", Locale.US).format(new Date());

        List<String[]> list = recent();
        list.add(0, new String[]{mode, rankText, when, String.valueOf(players)});
        while (list.size() > 8) list.remove(list.size() - 1);

        StringBuilder sb = new StringBuilder();
        for (String[] row : list) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(row[0]).append('|').append(row[1]).append('|').append(row[2])
              .append('|').append(row.length > 3 ? row[3] : "0");
        }
        put("games", games);
        put("wins", wins);
        put("champ", champ);
        Store.setPref(P + "recent", sb.toString());
    }
}
