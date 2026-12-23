package wz.card.com;

import org.junit.Test;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import static org.junit.Assert.assertTrue;

/**
 * 四楼大会议室冒烟压测：全 AI 自动对局，检查崩溃/卡死/状态异常，
 * 并统计老师查岗、闷热、抹布擦桌子这些新规则有没有真的跑到。
 */
public class MeetingSmokeTest {

    static class H implements GameEngine.EngineHost {
        final Game g;
        final Random r;
        final Deque<Runnable> q = new ArrayDeque<Runnable>();
        final List<String> logs = new ArrayList<String>();
        boolean over;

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
        public void onGameOver(boolean win, Player w) { over = true; }
        public void onPlayerOut(Player p) {}
        public void sfx(String t) {}
        public void blowCardsAway(Player o, List<CardDef> cs) {}
        public void slideAway(Player o, CardDef c) {}
        public void onCrazy() {}
    }

    int finishedGames, timeouts, inspectLogs, heatLogs, wipeLogs;

    private void playOne(int seed, int players, List<String> findings) {
        Game g = new Game();
        g.mode = 8;
        g.rng = new Random(seed);
        g.buildDeck();
        if (g.deck.size() < 40) findings.add("牌堆太少 " + g.deck.size());

        for (int i = 0; i < players; i++) {
            Player p = new Player("AI" + i, true, i);
            p.hp = 10;
            p.maxHp = 10;
            g.players.add(p);
        }
        for (Player p : g.players) g.drawCards(p, 10);

        g.turnIdx = new Random(seed).nextInt(players);
        H h = new H(g, new Random(seed));
        GameEngine e = new GameEngine(g, h);
        try {
            e.startTurn();
        } catch (Throwable t) {
            findings.add("开局异常 seed=" + seed + " : " + t);
            return;
        }

        int steps = 0;
        boolean sawInspect = false, sawHeat = false, sawWipe = false;
        while (!g.gameOver && !h.q.isEmpty() && steps < 8000) {
            Runnable rn = h.q.poll();
            try {
                rn.run();
            } catch (Throwable t) {
                findings.add("执行异常 seed=" + seed + " step=" + steps + " : " + t);
                break;
            }
            steps++;
            if (g.fieldRound >= 10) sawHeat = true;
            if (g.mode == 8 && g.fieldRound >= 5) sawInspect = true;
            for (String m : h.logs) if (m != null && m.indexOf("把桌子擦干净了") >= 0) sawWipe = true;
        }
        if (sawInspect) inspectLogs++;
        if (sawHeat) heatLogs++;
        if (sawWipe) wipeLogs++;
        if (g.gameOver) finishedGames++;
        else if (steps >= 8000) timeouts++;
        else findings.add("回合队列空了但没结束 seed=" + seed + " steps=" + steps);

        for (Player p : g.players) {
            if (p.dead && p.hp > 0) findings.add("死亡标记与血量不一致 seed=" + seed + " " + p.name);
            if (!p.dead && p.hp <= 0) findings.add("血量<=0未判死 seed=" + seed + " " + p.name);
            if (p.hand.contains(null)) findings.add("手牌含空牌 seed=" + seed + " " + p.name);
            if (p.hp > p.maxHp) findings.add("血量超上限 seed=" + seed + " " + p.name + " " + p.hp + "/" + p.maxHp);
            for (CardDef c : p.hand) {
                if ("mabu".equals(c.id) && c.copyRemain < 0) findings.add("抹布没有擦桌子次数 seed=" + seed);
            }
        }
    }

    @Test
    public void runMeeting() {
        List<String> findings = new ArrayList<String>();
        int n = 60;
        for (int i = 0; i < n; i++) playOne(9000 + i, 2 + (i % 5), findings);
        System.out.println("大会议室压测：" + n + " 局，正常结束 " + finishedGames
                + "，超步数 " + timeouts + "，跑到查岗 " + inspectLogs
                + "，跑到闷热 " + heatLogs + "，有 AI 擦桌子 " + wipeLogs);
        assertTrue("大会议室压测发现 " + findings.size() + " 个问题：\n" + String.join("\n", findings), findings.isEmpty());
    }

    @Test
    public void deckContainsCleaningCards() {
        Game g = new Game();
        g.mode = 8;
        g.rng = new Random(1);
        g.buildDeck();
        String[] ids = {"mabu", "shiyiyangdemabu", "xieshuazi", "shuipen", "matong", "yizi",
                "shiyongxiaosuda", "zhuozi", "tuobu", "fenfen", "fenbitou"};
        for (String id : ids) {
            int n = 0;
            for (CardDef c : g.deck) if (id.equals(c.id)) n++;
            System.out.println("大会议室牌堆里的【" + id + "】= " + n + " 张");
            assertTrue(id + " 没进大会议室牌堆", n > 0);
        }
        for (CardDef c : g.deck) {
            boolean ok = false;
            for (String id : ids) if (id.equals(c.id)) ok = true;
            assertTrue("大会议室混进了别的牌：" + c.id, ok);
        }
        System.out.println("大会议室牌堆总张数 = " + g.deck.size());
    }

    @Test
    public void cardsExistEverywhere() {
        // 六张清洁牌是公共牌，普通模式牌堆里也得有
        CardDef[] defs = { CardLibrary.byId("xieshuazi"), CardLibrary.byId("mabu"),
                CardLibrary.byId("shiyiyangdemabu"), CardLibrary.byId("shuipen"),
                CardLibrary.byId("matong"), CardLibrary.byId("yizi") };
        int[] stars = { 2, 2, 3, 3, 4, 2 };
        for (int i = 0; i < defs.length; i++) {
            assertTrue("缺牌 " + i, defs[i] != null);
            assertTrue(defs[i].name + " 星级不对", defs[i].stars == stars[i]);
            assertTrue(defs[i].name + " 不该是模式专属", !defs[i].qinOnly && !defs[i].sgOnly);
        }
        Game g = new Game();
        g.mode = 0;
        g.rng = new Random(7);
        g.buildDeck();
        for (CardDef d : defs) {
            int n = 0;
            for (CardDef c : g.deck) if (d.id.equals(c.id)) n++;
            assertTrue("普通牌堆没有 " + d.name, n > 0);
        }
    }
}