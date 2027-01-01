package wz.card.com;

import org.junit.Test;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import static org.junit.Assert.*;

/**
 * 讲台（旧）：两个技能——一技能摸三张牌；二技能「以旧换新」控自己一回合，
 * 被控这一回合结束后才把【讲台（新）】发到手里（不是打出当场就给）。
 * 讲台（新）：摸 4 张牌。
 */
public class JiangtaiTest {

    static class H implements GameEngine.EngineHost {
        final Game g;
        final Deque<Runnable> q = new ArrayDeque<Runnable>();
        final List<String> logs = new ArrayList<String>();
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
        public void onPlayerOut(Player p) { g.paused = true; }
        public void sfx(String t) {}
        public void blowCardsAway(Player o, List<CardDef> cs) {}
        public void slideAway(Player o, CardDef c) {}
        public void onCrazy() {}
        boolean has(String kw) { for (String s : logs) if (s.contains(kw)) return true; return false; }
    }

    @Test
    public void cardHasTwoSkillsDrawThreeThenTradeIn() {
        CardDef j = CardLibrary.byId("jiangtaijiu");
        assertNotNull(j);
        assertEquals("讲台（旧）两个技能", 2, j.skills.length);
        assertEquals("一技能是功能技", "func", j.skills[0].type);
        assertEquals("一技能摸三张牌", 3, j.skills[0].draw);
        assertEquals("二技能是功能技", "func", j.skills[1].type);
        assertEquals("以旧换新控自己一回合", 1, j.skills[1].selfCtrl);
        assertEquals("被控结束后才发新讲台", "jiangtaixin", j.skills[1].rewardAfterCtrl);
        assertNull("不是打出当场就给新讲台", j.skills[1].gainCardId);
        assertEquals("讲台（新）摸 4 张牌", 4, CardLibrary.byId("jiangtaixin").skills[0].draw);
    }

    @Test
    public void firstSkillDrawsThree() {
        Game g = new Game();
        g.mode = 0;
        g.rng = new Random(3);
        g.buildDeck();
        Player me = new Player("我", false, 0);
        me.hp = me.maxHp = 30;
        g.players.add(me);
        H h = new H(g);
        GameEngine e = new GameEngine(g, h);

        CardDef proto = CardLibrary.byId("jiangtaijiu");
        CardDef j = new CardDef(proto.id, proto.name, proto.stars, proto.skills);
        int deckBefore = g.deck.size();
        e.resolveFunc(me, j.skills[0], j, new GameEngine.Callback() { public void done() {} });
        assertEquals("一技能摸三张牌", 3, me.hand.size());
        assertEquals("牌堆少了 3 张", deckBefore - 3, g.deck.size());
        assertFalse("讲台（旧）打出后进弃牌堆", me.hand.contains(j));
        assertTrue(g.discard.contains(j));
    }

    @Test
    public void tradeInGivesNewPodiumOnlyAfterControlEnds() throws Exception {
        Game g = new Game();
        g.mode = 0;
        g.rng = new Random(4);
        g.buildDeck();
        Player me = new Player("我", false, 0);
        me.hp = me.maxHp = 30;
        g.players.add(me);
        H h = new H(g);
        GameEngine e = new GameEngine(g, h);

        CardDef proto = CardLibrary.byId("jiangtaijiu");
        CardDef j = new CardDef(proto.id, proto.name, proto.stars, proto.skills);
        e.resolveFunc(me, j.skills[1], j, new GameEngine.Callback() { public void done() {} });

        assertTrue("以旧换新先把自己控住", me.controlled);
        assertEquals("控结束后才发的新讲台", "jiangtaixin", me.pendingReward);
        for (CardDef c : me.hand) assertNotEquals("刚打出时手里还没有讲台（新）", "jiangtaixin", c.id);

        // 控制解除：和引擎 startTurn 里的 releaseControl + finishControlRelease 走同一条路
        Method rel = GameEngine.class.getDeclaredMethod("releaseControl", Player.class);
        rel.setAccessible(true);
        rel.invoke(e, me);
        Method fin = GameEngine.class.getDeclaredMethod("finishControlRelease", Player.class);
        fin.setAccessible(true);
        fin.invoke(e, me);

        assertFalse("控制结束", me.controlled);
        boolean got = false;
        for (CardDef c : me.hand) if ("jiangtaixin".equals(c.id)) got = true;
        assertTrue("被控一回合结束后拿到讲台（新）", got);
        assertNull("领完清空待发奖励", me.pendingReward);
    }
}
