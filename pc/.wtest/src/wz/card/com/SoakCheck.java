package wz.card.com;

import java.util.*;

/** 2000 局巡检：崩不崩之外，还查死人行动 / 血量越界 / 手牌越界 / 被控跳过次数超过授予层数 */
public class SoakCheck {
    static int games, badCount;
    static List<String> bad = new ArrayList<String>();

    static class Host implements GameEngine.EngineHost {
        Game g;
        final List<String> logs = new ArrayList<String>();
        final ArrayDeque<Runnable> q = new ArrayDeque<Runnable>();
        int depth = 0;
        Host(Game game) { g = game; }
        public void log(String m) { logs.add(m); }
        public void render() { }
        public void post(Runnable r, long d) {
            if (depth >= 120) { q.add(r); return; }
            depth++;
            try { r.run(); } finally { depth--; }
            if (depth == 0) { while (!q.isEmpty()) { Runnable t = q.poll(); depth++; try { t.run(); } finally { depth--; } } }
        }
        int pick = 0;
        public void pickTarget(GameEngine.TargetCallback cb) {
            Player me = g.current();
            List<Player> os = g.aliveOthers(me);
            if (os.isEmpty()) { cb.canceled(); return; }
            cb.picked(os.get(pick++ % os.size()));
        }
        public void askDefense(Player a, CardDef c, Skill s, int d, GameEngine.DefenseCallback cb) {
            Player p = g.current();
            if (p != null) for (CardDef h : p.hand) for (Skill k : h.skills)
                if (k != null && "defense".equals(k.type)) { cb.chosen(h, k); return; }
            cb.chosen(null, null);
        }
        public void askCopy(CardDef s, List<GameEngine.CopyChoice> ch, int r, GameEngine.CopyCallback cb) { cb.canceled(); }
        public void showPlay(Player o, CardDef c, boolean d) { }
        public void showEnemyHand(Player p) { }
        public void showEnemyHand(Player p, String s) { }
        public void cardSunk(Player o, CardDef c) { }
        public void clearBattle() { }
        public void floatDamage(Player t, int n) { }
        public void hitImpact(Player a, Player t, int n) { }
        public void onGameOver(boolean w, Player p) { }
        final Map<String, Integer> outAt = new HashMap<String, Integer>();
        public void onPlayerOut(Player p) { outAt.put(p.name, logs.size()); }
        public void sfx(String t) { }
        public void blowCardsAway(Player o, List<CardDef> cs) { }
        public void slideAway(Player o, CardDef c) { }
        public void onCrazy() { }
        public void bgmMarch(boolean b) { }
        public void pickPhoneOrder(List<CardDef> po, GameEngine.PhoneOrderCallback cb) { cb.canceled(); }
    }

    static void fail(String msg) { badCount++; if (bad.size() < 40) bad.add(msg); }

    public static void main(String[] a) {
        int per = a.length > 0 ? Integer.parseInt(a[0]) : 200;
        for (int mode : new int[]{0, 1, 2, 3, 4, 5, 6, 7, 8, 9}) {
            for (int i = 0; i < per; i++) {
                try { one(mode); }
                catch (Throwable t) {
                    fail("模式 " + mode + " 第 " + (i + 1) + " 局异常: " + t);
                }
            }
            System.out.println("模式 " + mode + " 完成，累计 " + games + " 局，异常 " + badCount);
        }
        System.out.println("==== " + games + " 局，异常 " + badCount + " ====");
        for (String s : bad) System.out.println("  ! " + s);
    }

    static void one(int mode) {
        Game g = new Game();
        g.mode = mode;
        g.buildDeck();
        Player me = new Player("我", true, 0xFFE94560);
        g.players.add(me);
        if (mode == 5) {
            me.team = "jin"; me.hp = 10; me.maxHp = 15;
            String[] nm = {"钢金甲", "火烈鸟", "秦军", "农民军", "匈奴"};
            String[] tm = {"jin", "jin", "qin", "min", "xiongnu"};
            int[] hp = {10, 10, 50, 10, 5};
            int[] mx = {15, 15, 50, 10, 5};
            for (int i = 0; i < nm.length; i++) {
                Player u = new Player(nm[i], true, 0xFF16A085);
                u.team = tm[i]; u.hp = hp[i]; u.maxHp = mx[i];
                u.hungnu = "xiongnu".equals(tm[i]);
                u.peasant = "农民军".equals(nm[i]);
                g.players.add(u);
            }
        } else if (mode == 7) {
            me.team = "shu"; me.maxHp = 15; me.hp = 10;
            String[][] rs = {{"关兴", "shu"}, {"曹操", "wei"}, {"夏侯惇", "wei"}, {"孙权", "wu"}, {"周瑜", "wu"}};
            for (String[] r : rs) {
                Player u = new Player(r[0], true, 0xFF2980B9);
                u.team = r[1]; u.maxHp = 15; u.hp = "wei".equals(r[1]) ? 15 : 10;
                g.players.add(u);
            }
        } else {
            for (String nm : new String[]{"钢筋甲", "蓝精灵", "小红", "烈焰鸟", "铁管生"})
                g.players.add(new Player(nm, true, 0xFF2980B9));
        }
        if (mode == 4) {
            for (Player p : g.players) {
                p.hp = 50; p.maxHp = 50;
                for (String id : new String[]{"mudengzi", "mudengzi", "mudengzi", "diaosedianzi", "zhuozishangdengzi", "tiejiazi"}) {
                    CardDef s = CardLibrary.byId(id);
                    if (s != null) p.hand.add(new CardDef(s.id, s.name, s.stars, s.skills));
                }
            }
        } else {
            for (Player p : g.players) g.dealOpeningHand(p, 10);
        }
        Host h = new Host(g);
        GameEngine e = new GameEngine(g, h);
        e.aiLevel = 1;
        g.turnIdx = 0;
        games++;
        long t0 = System.currentTimeMillis();
        e.startTurn();
        for (int k = 0; k < 80 && !g.gameOver; k++) e.nextTurn();
        long ms = System.currentTimeMillis() - t0;

        if (!g.gameOver) fail("模式 " + mode + " 没打完（" + ms + "ms）");
        if (ms > 15000) fail("模式 " + mode + " 单局 " + ms + "ms，疑似卡死");

        // 状态巡检
        int limit = mode == 4 ? 200 : 60;
        for (Player p : g.players) {
            if (p.hand.size() > limit) fail("模式 " + mode + " " + p.name + " 手牌暴涨到 " + p.hand.size());
            if (p.hp > p.maxHp + 60) fail("模式 " + mode + " " + p.name + " 血量越界 " + p.hp + "/" + p.maxHp);
            if (p.dead && p.hp > 0) fail("模式 " + mode + " " + p.name + " 已死但血量 " + p.hp);
        }
        // 出局后还出牌（复活过就不算）
        int skipCnt = 0, grantCnt = 0;
        for (String lg : h.logs) {
            if (lg.contains("被控跳过")) skipCnt++;
            if (lg.contains("被控") && lg.contains("回合")) grantCnt++;
        }
        for (Map.Entry<String, Integer> en : h.outAt.entrySet()) {
            String dn = en.getKey();
            int start = en.getValue();
            for (int i = start + 1; i < h.logs.size(); i++) {
                String lg = h.logs.get(i);
                if (lg.contains(dn + "复活")) { start = i; continue; }
                if (lg.contains(dn + "行动中") || lg.contains(dn + "打出【")) {
                    fail("模式 " + mode + " " + dn + " 出局后还出牌: " + lg);
                    break;
                }
            }
        }
        if (skipCnt > grantCnt + g.players.size()) fail("模式 " + mode + " 被控跳过 " + skipCnt + " 次 > 授予 " + grantCnt + " 次");
    }
}
