package wz.card.com;

import org.junit.Test;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import static org.junit.Assert.*;

/** 扇子 Pro：扇飞对方一张牌，可用 2 次，剩余次数像硬盘那样在牌上标记，用完才进弃牌堆。 */
public class ShanziproTest {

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
    }

    @Test
    public void cardConfigReusableTwice() {
        CardDef p = CardLibrary.byId("shanzipro");
        assertNotNull(p);
        Skill s = p.skills[0];
        assertTrue("主动扇飞对方一张牌", s.sweepAway);
        assertEquals("可使用 2 次", 2, s.reuseUses);
    }

    @Test
    public void reusableTwiceThenDiscard() {
        Game g = new Game();
        g.mode = 0;
        g.rng = new Random(1);
        Player me = new Player("我", false, 0);
        Player foe = new Player("甲", true, 1);
        me.hp = me.maxHp = 30;
        foe.hp = foe.maxHp = 30;
        g.players.add(me);
        g.players.add(foe);
        for (int i = 0; i < 10; i++) foe.hand.add(CardLibrary.byId("xiaopai"));

        CardDef proto = CardLibrary.byId("shanzipro");
        CardDef p = new CardDef(proto.id, proto.name, proto.stars, proto.skills);
        H h = new H(g);
        GameEngine e = new GameEngine(g, h);
        GameEngine.Callback noop = new GameEngine.Callback() { public void done() {} };

        me.hand.remove(p);
        e.resolveFunc(me, p.skills[0], p, noop);
        assertTrue("第一次后扇 Pro 留在手里", me.hand.contains(p));
        assertEquals("第一次后剩 1 次", 1, p.copyRemain);
        assertTrue("日志提示还能扇飞", h.logs.toString().contains("还能扇飞 1 次"));

        me.hand.remove(p);
        e.resolveFunc(me, p.skills[0], p, noop);
        assertFalse("第二次后扇 Pro 不在手里", me.hand.contains(p));
        assertTrue("第二次后进弃牌堆", g.discard.contains(p));
    }
}
