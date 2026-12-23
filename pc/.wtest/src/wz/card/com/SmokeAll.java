package wz.card.com;

import java.util.ArrayList;
import java.util.List;

/**
 * 全模式冒烟：不起界面，直接把每种模式跑若干局，随机出牌，抓崩溃/卡死。
 * 用法：java -cp out:.wtest/out wz.card.com.SmokeAll [每模式局数]
 */
public class SmokeAll {

    static int games, steps, kills;
    static List<String> errors = new ArrayList<String>();

    static class Host implements GameEngine.EngineHost {
        Game game;
        Host(Game g) { game = g; }
        static boolean LOG_ON = false;
        static final List<String> LOGS = new ArrayList<String>();
        public void log(String msg) { if (LOG_ON) LOGS.add(msg); }
        public void render() { }
        // 真实 App 里 post 是延迟到消息队列，不会同步递归；压测里同步执行会叠出几千层栈
        // （afterPlay → startTurn → post → aiTurn → afterPlay…），故意用蹦床压平，避免假崩
        static final java.util.ArrayDeque<Runnable> QUEUE = new java.util.ArrayDeque<Runnable>();
        static int depth = 0;
        public void post(Runnable r, long delayMs) {
            if (depth >= 120) { QUEUE.add(r); return; }
            depth++;
            try { r.run(); } catch (RuntimeException | Error e) { depth--; throw e; } finally { depth--; }
            if (depth == 0) {
                while (!QUEUE.isEmpty()) {
                    Runnable t = QUEUE.poll();
                    depth++;
                    try { t.run(); } catch (RuntimeException | Error e) { depth--; throw e; } finally { depth--; }
                }
            }
        }
        int pickTurn = 0;
        public void pickTarget(GameEngine.TargetCallback cb) {
            Player me = game.current();
            List<Player> os = game.aliveOthers(me);
            if (os.isEmpty()) { cb.canceled(); return; }
            // 分裂/多选要不同的人，按调用次序轮转，别每次都点同一个人
            cb.picked(os.get(pickTurn++ % os.size()));
        }
        public void askDefense(Player attacker, CardDef atkCard, Skill skill, int dmg,
                               GameEngine.DefenseCallback cb) {
            Player d = game.current();
            if (d != null) {
                for (int i = 0; i < d.hand.size(); i++) {
                    CardDef c = d.hand.get(i);
                    for (Skill s : c.skills) {
                        if (s != null && "defense".equals(s.type)) { cb.chosen(c, s); return; }
                    }
                }
            }
            cb.chosen(null, null);
        }
        public void askCopy(CardDef src, List<GameEngine.CopyChoice> choices, int remaining,
                            GameEngine.CopyCallback cb) { cb.canceled(); }
        public void showPlay(Player owner, CardDef card, boolean isDef) { }
        public void showEnemyHand(Player p) { }
        public void showEnemyHand(Player p, String source) { }
        public void cardSunk(Player owner, CardDef card) { }
        public void clearBattle() { }
        public void floatDamage(Player target, int amount) { }
        public void hitImpact(Player attacker, Player target, int dmg) { }
        public void onGameOver(boolean win, Player winner) { }
        public void onPlayerOut(Player p) { }
        public void sfx(String type) { }
        public void blowCardsAway(Player owner, List<CardDef> cards) { }
        public void slideAway(Player owner, CardDef card) { }
        public void onCrazy() { }
        public void bgmMarch(boolean on) { }
        public void pickPhoneOrder(List<CardDef> pool, GameEngine.PhoneOrderCallback cb) { cb.canceled(); }
    }

    public static void main(String[] a) {
        int per = a.length > 0 ? Integer.parseInt(a[0]) : 20;
        int[] modes = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9};
        for (int m : modes) {
            for (int i = 0; i < per; i++) {
                try {
                    playOne(m);
                } catch (Throwable t) {
                    kills++;
                    StringBuilder sb = new StringBuilder("模式 " + m + " 第 " + (i + 1) + " 局崩了: " + t);
                    StackTraceElement[] st = t.getStackTrace();
                    for (int k = 0; k < Math.min(6, st.length); k++) sb.append("\n    at " + st[k]);
                    errors.add(sb.toString());
                }
            }
            System.out.println("模式 " + m + " 跑完 " + per + " 局，累计局数 " + games + "，步数 " + steps);
        }
        System.out.println("==== 共 " + games + " 局，" + steps + " 步，崩 " + kills + " 次 ====");
        for (String e : errors) System.out.println(e);
    }

    static void playOne(int mode) {
        Game g = new Game();
        g.mode = mode;
        g.buildDeck();
        Player me = new Player("我", true, 0xFFE94560);   // 全员交给引擎自走，跑整局
        g.players.add(me);
        if (mode == 5) {
            me.team = "min"; me.hp = 10; me.maxHp = 15;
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
            String[] nm = {"钢筋甲", "蓝精灵", "小红", "烈焰鸟", "铁管生"};
            for (int i = 0; i < 3; i++) g.players.add(new Player(nm[i], true, 0xFF2980B9));
        }
        if (mode == 4) {
            for (Player p : g.players) {
                p.hp = 50; p.maxHp = 50;
                for (String id : new String[]{"mudengzi", "mudengzi", "mudengzi", "diaosedianzi", "zhuozishangdengzi", "tiejiazi"}) {
                    CardDef src = CardLibrary.byId(id);
                    if (src != null) p.hand.add(new CardDef(src.id, src.name, src.stars, src.skills));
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
        e.startTurn();   // post 走同步执行，整局一口气跑完
        steps += 1;
        if (!g.gameOver) {
            // 还没结束：可能是轮到"真人"没接上，手动推几次
            for (int k = 0; k < 50 && !g.gameOver; k++) e.nextTurn();
        }
        if (!g.gameOver) throw new IllegalStateException("整局没打完（模式 " + mode + "，用时 "
                + (System.currentTimeMillis() - t0) + "ms）");
        if (System.currentTimeMillis() - t0 > 20000) throw new IllegalStateException("单局超过 20 秒，可能死循环（模式 " + mode + "）");
    }
}
