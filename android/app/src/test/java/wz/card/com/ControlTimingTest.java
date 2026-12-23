package wz.card.com;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/** 诊断：对齐原版1.5.1——一回合被控先跳过一回合并挂住控制，控制方第二次出完牌后才解除。 */
public class ControlTimingTest {

    static class StubHost implements GameEngine.EngineHost {
        List<String> logs = new ArrayList<String>();
        public void log(String m) { logs.add(m); }
        public void render() {}
        public void post(Runnable r, long d) { r.run(); }
        public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(null); }
        public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
        public void askCopy(CardDef src, List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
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

    private static GameEngine newEngine(Game g, StubHost host, Player me, Player ai) {
        g.players.add(me);
        g.players.add(ai);
        CardDef proto = CardLibrary.byId("mudengzi");
        ai.hand.add(new CardDef(proto.id, proto.name, proto.stars, proto.skills));
        me.hand.add(new CardDef(proto.id, proto.name, proto.stars, proto.skills));
        return new GameEngine(g, host);
    }

    @Test
    public void oneControlHoldsFirstSkipThenReleases() {
        Game g = new Game();
        g.mode = 0;
        g.buildDeck();
        Player me = new Player("你", false, 0);
        Player ai = new Player("AI", true, 1);
        StubHost host = new StubHost();
        GameEngine e = newEngine(g, host, me, ai);

        // 人类回合给 AI 上 1 回合控制
        ai.controlled = true;
        ai.ctrlStacks = 1;
        ai.controlSkipped = false;
        ai.coldControl = false;

        // AI 第 1 回合：跳过出牌，但控制仍挂着（不提前解除，被打仍不能防御）
        g.turnIdx = 1;
        e.startTurn();
        assertTrue("第 1 跳后控制仍应挂住", ai.controlled);
        assertTrue(ai.controlSkipped);
        assertEquals(1, ai.ctrlStacks);

        // AI 第 2 回合（控制方第二次出完牌后）：解除控制，正常行动
        g.turnIdx = 1;
        e.startTurn();
        assertFalse("第 2 回合应解除控制", ai.controlled);
        assertEquals(0, ai.ctrlStacks);
        assertFalse(ai.controlSkipped);
    }

    @Test
    public void twoControlTurnsSkipTwiceThenRelease() {
        Game g = new Game();
        g.mode = 0;
        g.buildDeck();
        Player me = new Player("你", false, 0);
        Player ai = new Player("AI", true, 1);
        StubHost host = new StubHost();
        GameEngine e = newEngine(g, host, me, ai);

        // 2 回合控制
        ai.controlled = true;
        ai.ctrlStacks = 2;
        ai.controlSkipped = false;
        ai.coldControl = false;

        // 第 1 回合：先跳过，控制挂住，还剩 2 回合
        g.turnIdx = 1;
        e.startTurn();
        assertTrue("2 回合控制第 1 跳后仍被控", ai.controlled);
        assertEquals(2, ai.ctrlStacks);

        // 第 2 回合：扣一回合，还剩 1 回合，仍被控
        g.turnIdx = 1;
        e.startTurn();
        assertTrue("2 回合控制第 2 跳后仍被控", ai.controlled);
        assertEquals(1, ai.ctrlStacks);

        // 第 3 回合：解除
        g.turnIdx = 1;
        e.startTurn();
        assertFalse("2 回合控制第 3 回合解除", ai.controlled);
        assertEquals(0, ai.ctrlStacks);
    }
}
