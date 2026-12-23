package wz.card.com;

import org.junit.Test;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import static org.junit.Assert.assertTrue;

/**
 * 1000 局全模式压测：全部 AI 自动行动，队列驱动回合，不依赖 UI/延迟。
 * 收集异常崩溃、卡死未结束、血量/死亡标记不一致、控制计数非法、手牌超上限等问题。
 */
public class Stress1000Test {

    static final int TOTAL = 1000;
    final List<String> findings = new ArrayList<String>();
    final List<Integer> stepsPerGame = new ArrayList<Integer>();
    int gamesWithDamage = 0;
    int crazyReached = 0;

    static class H implements GameEngine.EngineHost {
        final Game g;
        final Random r;
        final Deque<Runnable> q = new ArrayDeque<Runnable>();
        final List<String> logs = new ArrayList<String>();

        H(Game g, Random r) { this.g = g; this.r = r; }

        public void log(String m) { logs.add(m); }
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

        for (int i = 0; i < playerCount; i++) {
            g.players.add(new Player("P" + i, true, i));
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
        } else {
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

        g.turnIdx = r.nextInt(playerCount);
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
            findings.add("已判结束但仍有多人存活 mode=" + mode + " seed=" + seed);
        }
    }

    @Test
    public void run1000AcrossAllModes() {
        int perMode = TOTAL / 5;
        long[] modeGames = new long[5];
        for (int i = 0; i < TOTAL; i++) {
            int mode = i % 5;
            int seed = 100000 + i;
            int n = 2 + (seed % 5); // 2..6 人
            playOne(mode, seed, n);
            modeGames[mode]++;
        }
        System.out.println("压测完成：共 " + TOTAL + " 局；各模式 "
                + modeGames[0] + "/" + modeGames[1] + "/" + modeGames[2] + "/" + modeGames[3] + "/" + modeGames[4]);
        int min = Integer.MAX_VALUE, max = 0, sum = 0;
        for (int s : stepsPerGame) { min = Math.min(min, s); max = Math.max(max, s); sum += s; }
        System.out.println("回合步数：平均 " + (sum / TOTAL) + "，最少 " + min + "，最多 " + max
                + "；出现掉血的对局 " + gamesWithDamage + "/" + TOTAL + "；进入彻底疯狂的对局 " + crazyReached);
        System.out.println("问题条数：" + findings.size());
        for (String f : findings) System.out.println("  - " + f);
        assertTrue("压测发现 " + findings.size() + " 个问题：\n" + String.join("\n", findings), findings.isEmpty());
    }
}
