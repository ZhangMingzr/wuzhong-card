package wz.card.com;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/** 铜线圈子：极寒模式打出百分百打滑脱手，出牌人自己被控一回合，捆不住对手；单技能无第二个可选项。 */
public class CopperCoilTest {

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

    @Test
    public void slipOnlyAvailableInCold() {
        CardDef c = CardLibrary.byId("tongxianquanzi");
        assertNotNull("铜线圈存在", c);
        assertEquals("只保留一个技能", 1, c.skills.length);
        assertTrue("挂极寒滑倒标记", c.skills[0].slipHp > 0);
    }

    @Test
    public void coldModeSlipsAndControlsSelfOnly() {
        setup(1);
        CardDef c = CardLibrary.byId("tongxianquanzi");
        Skill s = c.skills[0];
        e.resolveControl(me, foe, c, s, new GameEngine.Callback() { public void done() {} });

        String msg = "logs=" + h.logs + " | me.controlled=" + me.controlled + " | foe.controlled=" + foe.controlled;
        assertTrue(msg, me.controlled);
        assertFalse(msg, foe.controlled);
    }
}
