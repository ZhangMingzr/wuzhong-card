package wz.card.com;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/** 新口径：口罩防魔永久生效 不按次数衰减 只有被别人打来的魔法打中 挡下后才脱落。 */
public class MaskRuleTest {

    static class H implements GameEngine.EngineHost {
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
        public void sfx(String t) {}
        public void blowCardsAway(Player o, List<CardDef> cs) {}
        public void slideAway(Player o, CardDef c) {}
        public void onCrazy() {}
        public void bgmMarch(boolean on) {}
    }

    private GameEngine engine(H h, Player me, Player foe) {
        Game g = new Game();
        g.mode = 0;
        g.players.add(me); g.players.add(foe);
        for (int i = 0; i < 10; i++) g.deck.add(CardLibrary.byId("mabu"));
        return new GameEngine(g, h);
    }

    private Player meWithMask() {
        Player me = new Player("我", false, 0);
        me.hp = 30; me.maxHp = 30;
        CardDef mask = CardLibrary.byId("kouzhao");
        me.equips.add(mask);
        me.maskMagic = 1;
        return me;
    }

    @Test
    public void magicHitFromOthersKnocksMaskOff() {
        H h = new H();
        Player me = meWithMask();
        Player foe = new Player("对手", true, 1);
        foe.hp = 30; foe.maxHp = 30;
        Game g = new Game();
        g.mode = 0; g.players.add(me); g.players.add(foe);
        for (int i = 0; i < 10; i++) g.deck.add(CardLibrary.byId("mabu"));
        GameEngine e = new GameEngine(g, h);

        e.applyDamage(me, foe, 4, "magic", false, new GameEngine.Callback() { public void done() {} });
        assertEquals("魔法被挡住 不掉血", 30, me.hp);
        assertEquals("口罩脱落", 0, me.equips.size());
        assertEquals(0, me.maskMagic);
        boolean inDiscard = false;
        for (CardDef c : g.discard) if ("kouzhao".equals(c.id)) inDiscard = true;
        assertTrue("口罩进弃牌堆", inDiscard);
        boolean logged = false;
        for (String s : h.logs) if (s.contains("口罩被打落")) logged = true;
        assertTrue("有脱落日志", logged);
    }

    @Test
    public void selfMagicDoesNotRemoveMask() {
        H h = new H();
        Player me = meWithMask();
        Player foe = new Player("对手", true, 1);
        foe.hp = 30; foe.maxHp = 30;
        GameEngine e = engine(h, me, foe);

        e.applyDamage(me, me, 4, "magic", false, new GameEngine.Callback() { public void done() {} });
        assertEquals("自己打的魔法不摘掉口罩", 1, me.equips.size());
        assertEquals(1, me.maskMagic);
    }

    @Test
    public void physicalHitKeepsMaskAndOffsetsOne() {
        H h = new H();
        Player me = meWithMask();
        Player foe = new Player("对手", true, 1);
        foe.hp = 30; foe.maxHp = 30;
        GameEngine e = engine(h, me, foe);

        e.applyDamage(me, foe, 4, "phys", false, new GameEngine.Callback() { public void done() {} });
        assertEquals("抵消1点物理 掉3血", 27, me.hp);
        assertEquals("物理打不掉口罩", 1, me.equips.size());
        assertEquals(1, me.maskMagic);
    }
}
