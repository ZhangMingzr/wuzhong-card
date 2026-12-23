package wz.card.com;

import org.junit.Test;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import static org.junit.Assert.assertTrue;

/**
 * 三国模式冒烟压测：六人三方全 AI 自动对局，检查崩溃/卡死/状态异常，
 * 并统计八王之乱是否会被触发。
 */
public class SanGuoSmokeTest {

    static class H implements GameEngine.EngineHost {
        final Game g;
        final Random r;
        final Deque<Runnable> q = new ArrayDeque<Runnable>();
        final List<String> logs = new ArrayList<String>();
        boolean over;
        boolean winFlag;

        H(Game g, Random r) { this.g = g; this.r = r; }

        public void log(String m) { logs.add(m); }
        public void render() {}
        public void post(Runnable rn, long d) { q.add(rn); }

        public void pickTarget(GameEngine.TargetCallback cb) {
            List<Player> o = g.aliveOthers(g.current());
            if (o.isEmpty()) { cb.canceled(); return; }
            cb.picked(o.get(r.nextInt(o.size())));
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
        public void onGameOver(boolean win, Player w) { over = true; winFlag = win; }
        public void onPlayerOut(Player p) {}
        public void sfx(String t) {}
        public void blowCardsAway(Player o, List<CardDef> cs) {}
        public void slideAway(Player o, CardDef c) {}
        public void onCrazy() {}
    }

    private static final String[] NAMES = {"你", "关兴", "曹操", "夏侯惇", "孙权", "周瑜"};
    private static final String[] TEAMS = {"shu", "shu", "wei", "wei", "wu", "wu"};
    private static final int[] HP = {10, 10, 15, 15, 10, 10};

    private void playOne(int seed, List<String> findings) {
        Game g = new Game();
        g.mode = 7;
        g.rng = new Random(seed);
        g.buildDeck();
        if (g.deck.size() < 60) findings.add("牌堆太少 " + g.deck.size());

        for (int i = 0; i < 6; i++) {
            Player p = new Player(NAMES[i], true, i);
            p.team = TEAMS[i];
            p.hp = HP[i];
            p.maxHp = 15;
            g.players.add(p);
        }
        for (Player p : g.players) g.drawCards(p, 10);

        g.turnIdx = new Random(seed).nextInt(6);
        H h = new H(g, new Random(seed));
        GameEngine e = new GameEngine(g, h);
        try {
            e.startTurn();
        } catch (Throwable t) {
            findings.add("开局异常 seed=" + seed + " : " + t);
            return;
        }

        int steps = 0;
        boolean bagong = false;
        while (!g.gameOver && !h.q.isEmpty() && steps < 6000) {
            Runnable rn = h.q.poll();
            try {
                rn.run();
            } catch (Throwable t) {
                findings.add("执行异常 seed=" + seed + " step=" + steps + " : " + t);
                break;
            }
            steps++;
            if (g.bagongStarted) bagong = true;
        }
        if (bagong) bagongGames++;
        if (g.gameOver) finishedGames++;
        else if (steps >= 6000) timeouts++;
        else {
            findings.add("回合队列空了但没结束 seed=" + seed + " steps=" + steps);
            if (seed == 5003) {
                System.out.println("DEBUG turnIdx=" + g.turnIdx + " current=" + (g.current()==null?"null":g.current().name)
                    + " busy=" + g.busy + " paused=" + g.paused + " over=" + g.gameOver);
                for (Player p : g.players) System.out.println("  " + p.name + " hp=" + p.hp + " dead=" + p.dead
                    + " hand=" + p.hand.size() + " ctrl=" + p.controlled + " team=" + p.team);
                int from = Math.max(0, h.logs.size()-25);
                for (int i=from;i<h.logs.size();i++) System.out.println("  LOG " + h.logs.get(i));
            }
        }

        for (Player p : g.players) {
            if (p.dead && p.hp > 0) findings.add("死亡标记与血量不一致 seed=" + seed + " " + p.name);
            if (!p.dead && p.hp <= 0) findings.add("血量<=0未判死 seed=" + seed + " " + p.name);
            if (p.hand.contains(null)) findings.add("手牌含空牌 seed=" + seed + " " + p.name);
            if (p.hp > p.maxHp) findings.add("血量超上限 seed=" + seed + " " + p.name + " " + p.hp + "/" + p.maxHp);
        }
        if (g.bagongStarted) {
            boolean hasJin = false;
            for (Player p : g.players) if (p.jin) hasJin = true;
            if (!hasJin) findings.add("八王之乱没有晋 seed=" + seed);
        }
    }

    int bagongGames, finishedGames, timeouts;

    @Test
    public void runSanGuo() {
        List<String> findings = new ArrayList<String>();
        int n = 40;
        for (int i = 0; i < n; i++) playOne(5000 + i, findings);
        System.out.println("三国压测：" + n + " 局，正常结束 " + finishedGames
                + "，进入八王之乱 " + bagongGames + "，超步数 " + timeouts);
        assertTrue("三国压测发现 " + findings.size() + " 个问题：\n" + String.join("\n", findings), findings.isEmpty());
    }

    @Test public void deckContainsSanguoCards() {
        Game g = new Game();
        g.mode = 7;
        g.rng = new Random(1);
        g.buildDeck();
        String[] ids = {"bingliangduan","guohechaiqiao","jiedaosharen","xietianzi","kongzhipai",
                "huoshaolianying","sanguimaolu","taoyuanjieyi"};
        for (String id : ids) {
            int n = 0;
            for (CardDef c : g.deck) if (id.equals(c.id)) n++;
            System.out.println("牌堆里的【" + id + "】= " + n + " 张");
            assertTrue(id + " 没进三国牌堆", n > 0);
        }
        int total = g.deck.size();
        System.out.println("三国牌堆总张数 = " + total);
        assertTrue("牌堆太小", total > 88);
    }
}
