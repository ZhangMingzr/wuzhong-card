package wz.card.com;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/**
 * 空的西方树叶：附带控制仅极寒模式生效，普通模式只打 2 魔法、不挂控制。
 * 隔夜冰红茶：改判全体攻击牌，对所有人 3 魔法（含自己）。
 */
public class LeafColdControlTest {

    static class H implements GameEngine.EngineHost {
        final List<String> logs = new ArrayList<String>();
        Player pick;
        public void log(String m) { logs.add(m); }
        public void render() {}
        public void post(Runnable r, long d) { r.run(); }
        public void pickTarget(GameEngine.TargetCallback cb) { if (pick != null) cb.picked(pick); else cb.canceled(); }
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

    private Game g;
    private Player me, foe;
    private GameEngine e;
    private H h;

    private void setup(int mode) {
        h = new H();
        g = new Game();
        g.mode = mode;
        me = new Player("我", false, 0); me.hp = 30; me.maxHp = 30;
        foe = new Player("对手", true, 1); foe.hp = 30; foe.maxHp = 30;
        g.players.add(me); g.players.add(foe);
        e = new GameEngine(g, h);
        g.turnIdx = 0;
    }

    private void playLeaf() {
        CardDef leaf = CardLibrary.byId("kongxifangshuye");
        assertNotNull("树叶存在", leaf);
        me.hand.clear();
        me.hand.add(leaf);
        foe.hand.clear();
        h.pick = foe;
        e.doPlayerPlay(0, 0);
    }

    @Test
    public void leafNoControlInNormalMode() {
        setup(0);
        playLeaf();
        assertFalse("普通模式树叶只打伤害，不该被控", foe.controlled);
        assertEquals(0, foe.ctrlStacks);
    }

    @Test
    public void leafControlsInColdMode() {
        setup(1);
        playLeaf();
        assertTrue("极寒模式树叶命中后被控", foe.controlled);
        assertTrue(foe.ctrlStacks >= 1);
    }

    @Test
    public void overnightTeaIsAllInclusiveAttack() {
        CardDef tea = CardLibrary.byId("geyebinghongcha");
        assertNotNull("冰红茶存在", tea);
        assertTrue("冰红茶应归类为攻击牌", tea.hasAttack());
        Skill s = tea.skills[0];
        assertEquals("attack", s.type);
        assertTrue("全体（含自己）", s.allInclusive);
        assertEquals(3, s.val);
        assertEquals("magic", s.ele);
        assertFalse("不再挂下回合延迟爆", s.delayedGas > 0);
    }
}
