package wz.card.com;

import org.junit.Test;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import static org.junit.Assert.*;

/** 刺雷 Pro：只有一个技能，全场 6 物理，然后随机炸死两个人（含自己）。 */
public class CileiProTest {

    /** 队列式宿主：post 入队，paused 后驱动停止，和真实 GameActivity 等用户选观战一致 */
    static class H implements GameEngine.EngineHost {
        final Game g;
        final Deque<Runnable> q = new ArrayDeque<Runnable>();
        final List<String> logs = new ArrayList<String>();
        boolean outCalled = false;
        H(Game g) { this.g = g; }
        public void log(String m) { logs.add(m); }
        public void render() {}
        public void post(Runnable r, long d) { q.add(r); }
        public void pickTarget(GameEngine.TargetCallback cb) { cb.canceled(); }
        public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
        public void askCopy(CardDef src, List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
        public void showPlay(Player o, CardDef c, boolean isDef) {}
        public void clearBattle() {}
        public void floatDamage(Player t, int a) {}
        public void hitImpact(Player a, Player t, int d) {}
        public void onGameOver(boolean win, Player w) {}
        public void onPlayerOut(Player p) { outCalled = true; g.paused = true; }
        public void sfx(String t) {}
        public void blowCardsAway(Player o, List<CardDef> cs) {}
        public void slideAway(Player o, CardDef c) {}
        public void onCrazy() {}
        int count(String kw) { int n = 0; for (String s : logs) if (s.contains(kw)) n++; return n; }
    }

    @Test
    public void onlyOneSkill() {
        CardDef p = CardLibrary.byId("cileipro");
        assertNotNull(p);
        assertEquals("刺雷 Pro 只有一个技能", 1, p.skills.length);
        Skill s = p.skills[0];
        assertEquals("6 点物理", 6, s.val);
        assertEquals("phys", s.ele);
        assertTrue("全场（含自己）", s.allInclusive);
        assertEquals("随机炸死两个人", 2, s.randomKillCount);
        assertTrue("卡面写清两段效果", s.text.contains("6 物理伤害") && s.text.contains("随机炸死两个人"));
    }

    @Test
    public void hitsEveryoneSixAndKillsTwo() {
        Game g = new Game();
        g.mode = 0;
        g.rng = new Random(12345);
        Player me = new Player("我", false, 0);
        Player a = new Player("甲", true, 1);
        Player b = new Player("乙", true, 2);
        Player c = new Player("丙", true, 3);
        for (Player p : new Player[]{me, a, b, c}) { p.hp = 30; p.maxHp = 30; g.players.add(p); }
        // 对手被控住，不会自己出牌干扰统计
        for (Player p : new Player[]{a, b, c}) { p.controlled = true; p.ctrlStacks = 99; }
        for (int i = 0; i < 100; i++) g.deck.add(CardLibrary.byId("qianglijiaobang"));
        H h = new H(g);
        GameEngine e = new GameEngine(g, h);
        g.turnIdx = 0;

        me.hand.clear();
        me.hand.add(CardLibrary.byId("cileipro"));
        e.doPlayerPlay(0, 0);

        // 驱动队列，paused（真人出局弹窗）即停，不无限重试
        int steps = 0;
        while (!g.paused && !g.gameOver && steps < 500) {
            if (h.q.isEmpty()) break;
            h.q.poll().run();
            steps++;
        }

        int dead = 0;
        for (Player p : new Player[]{me, a, b, c}) if (p.dead || p.hp <= 0) dead++;
        assertEquals("随机炸死两个人", 2, dead);
        for (Player p : new Player[]{me, a, b, c}) {
            if (p.dead || p.hp <= 0) continue;
            assertEquals(p.name + " 先吃满 6 点物理", 24, p.hp);
        }
        assertEquals("6 点伤害打给全场 4 人", 4, h.count("受6伤害！"));

        // 真人若被炸死，必须触发出局回调并暂停，不能让回合继续空转
        if (me.dead || me.hp <= 0) {
            assertTrue("真人出局要触发 onPlayerOut", h.outCalled);
            assertTrue("出局后要暂停", g.paused);
        }
    }
}
