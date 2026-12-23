package wz.card.com;

import org.junit.Test;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * 全模式全牌库高强度压测（安卓测试版引擎，纯 JVM 队列驱动，不依赖 UI/延迟）。
 * 覆盖模式 0 经典 / 1 极寒 / 2 操场 / 3 排球 / 4 狂轰乱炸 / 5 大秦 / 6 河流战争。
 * 收集：开局/出牌异常崩溃、卡死未结束、血量死亡标记不一致、控制计数非法、手牌/装备空牌、
 * 加伤弹药为负、已判结束仍多人存活等。
 */
public class StressBigTest {

    // 局数可由 -Dstress.total=xxxx 覆盖；默认先跑一批验证稳定性
    static final int TOTAL = Integer.getInteger("stress.total", 50000);

    final List<String> findings = new ArrayList<String>();
    final List<Integer> stepsPerGame = new ArrayList<Integer>();
    final long[] modeGames = new long[7];
    int gamesWithDamage = 0;
    int crazyReached = 0;
    long startNanos = System.nanoTime();

    static class H implements GameEngine.EngineHost {
        final Game g;
        final Random r;
        final Deque<Runnable> q = new ArrayDeque<Runnable>();

        H(Game g, Random r) { this.g = g; this.r = r; }

        public void log(String m) { if (Boolean.getBoolean("stress.log")) System.out.println(m); }
        public void render() {}
        public void post(Runnable rn, long d) { q.add(rn); }

        private Player aliveOther(Player self) {
            List<Player> o = g.aliveOthers(self);
            if (o.isEmpty()) return null;
            return o.get(r.nextInt(o.size()));
        }

        public void pickTarget(GameEngine.TargetCallback cb) {
            Player t = aliveOther(g.current());
            if (t != null) cb.picked(t); else cb.canceled();
        }
        public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) {
            cb.chosen(null, null);
        }
        public void askCopy(CardDef src, List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) {
            cb.canceled();
        }
        public void showPlay(Player o, CardDef c, boolean isDef) {}
        public void clearBattle() {}
        public void floatDamage(Player t, int a) {}
        public void hitImpact(Player a, Player t, int d) {}
        public void onGameOver(boolean win, Player w) {}
        public void onPlayerOut(Player p) {}
        public void sfx(String t) {}
        public void blowCardsAway(Player o, List<CardDef> cs) {}
        public void slideAway(Player o, CardDef c) {}
        public void onCrazy() {}
    }

    private static void addChaos(Player p, String id, int n) {
        CardDef proto = CardLibrary.byId(id);
        if (proto == null) return;
        for (int k = 0; k < n; k++) {
            p.hand.add(new CardDef(proto.id, proto.name, proto.stars, proto.skills));
        }
    }

    private void playOne(int mode, int seed, int playerCount) {
        Game g = new Game();
        g.mode = mode;
        g.rng = new Random(seed);
        g.buildDeck();
        Random r = new Random(seed);

        if (mode == 5) {
            // 大秦：固定六单位（玩家 min + 钢金甲/火烈鸟/秦军/农民军/匈奴）
            Player me = new Player("玩家", true, 0);
            me.team = "min"; me.hp = 10; me.maxHp = 15;
            g.players.add(me);
            String[][] qinUnits = {
                {"钢金甲", "jin", "10", "15", "0"},
                {"火烈鸟", "jin", "10", "15", "0"},
                {"秦军", "qin", "50", "50", "0"},
                {"农民军", "min", "10", "10", "0"},
                {"匈奴", "xiongnu", "5", "5", "1"}
            };
            for (String[] u : qinUnits) {
                Player p = new Player(u[0], true, 0);
                p.team = u[1];
                p.hp = Integer.parseInt(u[2]);
                p.maxHp = Integer.parseInt(u[3]);
                p.hungnu = "1".equals(u[4]);
                p.peasant = "农民军".equals(u[0]);
                g.players.add(p);
            }
        } else {
            for (int i = 0; i < playerCount; i++) {
                g.players.add(new Player("P" + i, true, i));
            }
        }

        if (mode == 4) {
            for (Player p : g.players) {
                p.hp = 50; p.maxHp = 50;
                addChaos(p, "mudengzi", 15);
                addChaos(p, "diaosedianzi", 5);
                addChaos(p, "zhuozishangdengzi", 3);
            }
            List<Integer> order = new ArrayList<Integer>();
            for (int i = 0; i < g.players.size(); i++) order.add(i);
            Collections.shuffle(order, g.rng);
            int tieLeft = 2;
            for (int idx : order) {
                if (tieLeft <= 0) break;
                addChaos(g.players.get(idx), "tiejiazi", 1);
                tieLeft--;
            }
            if (tieLeft > 0 && !g.players.isEmpty()) addChaos(g.players.get(0), "tiejiazi", tieLeft);
        } else if (mode != 5) {
            for (Player p : g.players) g.drawCards(p, 10);
        }

        if (mode == 1) {
            CardDef src = CardLibrary.byId("mianshoutao");
            if (src != null) {
                for (Player p : g.players) {
                    p.equips.add(new CardDef(src.id, src.name, src.stars, src.skills));
                    p.physBlock += 1;
                }
            }
        }

        g.turnIdx = r.nextInt(g.players.size());
        H h = new H(g, r);
        GameEngine e = new GameEngine(g, h);
        e.online = false;
        try {
            e.startTurn();
        } catch (Throwable t) {
            findings.add("开局异常 mode=" + mode + " seed=" + seed + " n=" + playerCount + " : " + t);
            return;
        }

        int steps = 0;
        final int MAX_STEPS = 1500;
        while (!g.gameOver && !h.q.isEmpty() && steps < MAX_STEPS) {
            Runnable rn = h.q.poll();
            try {
                rn.run();
            } catch (Throwable t) {
                findings.add("执行异常 mode=" + mode + " seed=" + seed + " n=" + playerCount
                        + " step=" + steps + " : " + t);
                break;
            }
            steps++;
        }

        stepsPerGame.add(steps);
        boolean damaged = false;
        for (Player p : g.players) if (p.hp < p.maxHp) damaged = true;
        if (damaged) gamesWithDamage++;
        if (g.crazy) crazyReached++;

        if (!g.gameOver) {
            findings.add("卡死/未结束 mode=" + mode + " seed=" + seed + " n=" + playerCount
                    + " steps=" + steps + " alive=" + g.alivePlayers().size());
        }

        for (Player p : g.players) {
            if (p.dead && p.hp > 0) findings.add("死亡标记与血量不一致 mode=" + mode + " seed=" + seed + " " + p.name);
            if (!p.dead && p.hp <= 0) findings.add("血量<=0 未判死亡 mode=" + mode + " seed=" + seed + " " + p.name);
            if (p.ctrlStacks < 0) findings.add("控制计数为负 mode=" + mode + " seed=" + seed + " " + p.name);
            if (!p.controlled && p.ctrlStacks > 0) findings.add("控制标记已清但计数残留 mode=" + mode + " seed=" + seed + " " + p.name);
            if (p.hand.size() > Game.HAND_LIMIT) findings.add("手牌超上限 mode=" + mode + " seed=" + seed + " " + p.name);
            if (p.hand.contains(null)) findings.add("手牌含空牌 mode=" + mode + " seed=" + seed + " " + p.name);
            if (p.equips.contains(null)) findings.add("装备含空牌 mode=" + mode + " seed=" + seed + " " + p.name);
            if (p.bonusDmg < 0) findings.add("加伤为负 mode=" + mode + " seed=" + seed + " " + p.name);
            if (p.ammo < 0) findings.add("弹药为负 mode=" + mode + " seed=" + seed + " " + p.name);
        }
        if (g.gameOver && g.alivePlayers().size() > 1) {
            StringBuilder sb = new StringBuilder("已判结束但仍有多人存活 mode=" + mode + " seed=" + seed);
            for (Player p : g.players) {
                sb.append(" [").append(p.name).append(" hp=").append(p.hp)
                        .append(" dead=").append(p.dead)
                        .append(" riding=").append(p.riverRiding)
                        .append(" thrown=").append(p.riverThrown)
                        .append(" mates=").append(p.riverMates.size()).append("]");
            }
            findings.add(sb.toString());
        }
    }

    @Test
    public void reproduceRiver() {
        System.setProperty("stress.log", "true");
        int[] seeds = {207139};
        for (int seed : seeds) {
            int n = 2 + (seed % 5);
            playOne(6, seed, n);
        }
        System.out.println("复现问题条数：" + findings.size());
        for (String f : findings) System.out.println("  - " + f);
    }

    @Test
    public void runAcrossAllModes() {
        for (int i = 0; i < TOTAL; i++) {
            int mode = i % 7;
            int seed = 200000 + i;
            int n = 2 + (seed % 5); // 2..6 人（大秦固定 6 单位，人数忽略）
            playOne(mode, seed, n);
            modeGames[mode]++;
        }
        long millis = (System.nanoTime() - startNanos) / 1_000_000;
        int min = Integer.MAX_VALUE, max = 0, sum = 0;
        for (int s : stepsPerGame) { min = Math.min(min, s); max = Math.max(max, s); sum += s; }
        System.out.println("=== 压测报告 ===");
        System.out.println("总局数：" + TOTAL + "，耗时 " + millis + " ms，平均 " + (millis * 1000 / Math.max(1, TOTAL)) + " µs/局");
        System.out.println("各模式局数（0经典/1极寒/2操场/3排球/4狂轰/5大秦/6河流）："
                + modeGames[0] + "/" + modeGames[1] + "/" + modeGames[2] + "/" + modeGames[3]
                + "/" + modeGames[4] + "/" + modeGames[5] + "/" + modeGames[6]);
        System.out.println("回合步数：平均 " + (sum / Math.max(1, TOTAL)) + "，最少 " + min + "，最多 " + max
                + "；掉血对局 " + gamesWithDamage + "/" + TOTAL + "；进入疯狂 " + crazyReached);
        System.out.println("问题条数：" + findings.size());
        for (String f : findings) System.out.println("  - " + f);
    }
}
