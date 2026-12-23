package wz.card.com;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/** 广播控制器：《运动员进行曲》只在「控全体」控到人时放，用「自己免控」技能不放。 */
public class BroadcastMusicTest {

    static class H implements GameEngine.EngineHost {
        final List<Boolean> march = new ArrayList<Boolean>();
        final List<String> sfx = new ArrayList<String>();
        final List<String> logs = new ArrayList<String>();
        public void log(String m) { logs.add(m); }
        public void render() {}
        public void post(Runnable r, long d) { r.run(); }
        public void pickTarget(GameEngine.TargetCallback cb) { cb.canceled(); }
        public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
        public void askCopy(CardDef src, List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
        public void showPlay(Player o, CardDef c, boolean isDef) {}
        public void clearBattle() {}
        public void floatDamage(Player t, int a) {}
        public void hitImpact(Player a, Player t, int d) {}
        public void onGameOver(boolean win, Player w) {}
        public void onPlayerOut(Player p) {}
        public void sfx(String t) { sfx.add(t); }
        public void blowCardsAway(Player o, List<CardDef> cs) {}
        public void slideAway(Player o, CardDef c) {}
        public void onCrazy() {}
        public void bgmMarch(boolean on) { march.add(on); }
    }

    @Test
    public void immuneSkillDoesNotPlayMarch() {
        Game g = new Game();
        g.mode = 0;
        Player me = new Player("我", false, 0);
        Player foe = new Player("对手", true, 1);
        me.hp = 10; me.maxHp = 10; foe.hp = 10; foe.maxHp = 10;
        g.players.add(me); g.players.add(foe);
        H h = new H();
        GameEngine e = new GameEngine(g, h);
        CardDef card = CardLibrary.byId("guangbokongzhiqi");
        e.resolveFunc(me, card.skills[0], card, new GameEngine.Callback() { public void done() {} });
        assertTrue("用免控技能不该放进行曲", h.march.isEmpty());
    }

    @Test
    public void controlSkillPlaysMarchThenStopsWhenCleared() {
        Game g = new Game();
        g.mode = 0;
        Player me = new Player("我", false, 0);
        Player foe = new Player("对手", false, 1);
        me.hp = 10; me.maxHp = 10; foe.hp = 10; foe.maxHp = 10;
        g.players.add(me); g.players.add(foe);
        H h = new H();
        GameEngine e = new GameEngine(g, h);
        CardDef card = CardLibrary.byId("guangbokongzhiqi");
        e.resolveFunc(me, card.skills[1], card, new GameEngine.Callback() { public void done() {} });
        assertEquals("控住人立刻切曲", 1, h.march.size());
        assertTrue(h.march.get(0));

        // 被控的人每次轮到自己扣一回合，控完就恢复默认 BGM
        for (int i = 0; i < 8 && !foe.dead; i++) {
            g.turnIdx = 1;
            e.startTurn();
            if (!h.march.isEmpty() && Boolean.FALSE.equals(h.march.get(h.march.size() - 1))) break;
        }
        assertFalse("对面解控后应恢复默认 BGM", foe.controlled);
        assertEquals("应发出过一次「关曲」", 2, h.march.size());
        assertFalse(h.march.get(1));
    }
}
