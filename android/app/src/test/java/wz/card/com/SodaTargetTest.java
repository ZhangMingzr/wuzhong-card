package wz.card.com;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/** 小苏打系列：真人撒的时候自己挑撒谁，不再随机。 */
public class SodaTargetTest {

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
        boolean has(String kw) { for (String s : logs) if (s.contains(kw)) return true; return false; }
    }

    private Game g;
    private Player me, a, b;
    private GameEngine e;
    private H h;

    private void setup() {
        h = new H();
        g = new Game();
        g.mode = 0;
        me = new Player("我", false, 0); me.hp = 30; me.maxHp = 30;
        a = new Player("甲", true, 1); a.hp = 30; a.maxHp = 30;
        b = new Player("乙", true, 2); b.hp = 30; b.maxHp = 30;
        g.players.add(me); g.players.add(a); g.players.add(b);
        for (int i = 0; i < 200; i++) g.deck.add(CardLibrary.byId("qianglijiaobang"));
        e = new GameEngine(g, h);
        g.turnIdx = 0;
        a.controlled = true; a.ctrlStacks = 5;    // 按住对手，别让 AI 回合盖过断言
        b.controlled = true; b.ctrlStacks = 5;
    }

    @Test
    public void sprinkleHitsPickedPlayerOnly() {
        setup();
        me.hand.clear();
        me.hand.add(CardLibrary.byId("sanzhuangxiaosuda"));
        h.pick = a;

        e.doPlayerPlay(0, 0);

        assertTrue("撒到选中的人身上（对手回合会先扣掉 1）", a.curseSlideLeft >= 2);
        assertEquals("没选的人不中招", 0, b.curseSlideLeft);
        assertTrue("日志报撒给谁", h.has("撒了小苏打，甲接下来3回合"));
    }

    @Test
    public void superSodaAlsoTargeted() {
        setup();
        me.hand.clear();
        me.hand.add(CardLibrary.byId("chaojixiaosuda"));
        h.pick = b;

        e.doPlayerPlay(0, 0);

        assertTrue("10 回合撒给乙（对手回合会先扣掉 1）", b.curseSlideLeft >= 9);
        assertEquals("甲没中招", 0, a.curseSlideLeft);
    }

    @Test
    public void cancelKeepsCardInHand() {
        setup();
        me.hand.clear();
        me.hand.add(CardLibrary.byId("sanzhuangxiaosuda"));
        h.pick = null;    // 直接点取消

        int before = me.hand.size();
        e.doPlayerPlay(0, 0);

        assertEquals("取消后牌退回手牌", before, me.hand.size());
        assertEquals(0, a.curseSlideLeft);
        assertEquals(0, b.curseSlideLeft);
        assertTrue("日志报取消", h.has("取消撒小苏打"));
    }
}