package wz.card.com;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/** 小苏打诅咒按「回合」算：三回合内出多少张牌都滑飞，不按张数消耗，也不用每张牌各扣一回合。 */
public class SodaCurseTest {

    static class H implements GameEngine.EngineHost {
        final List<String> logs = new ArrayList<String>();
        public void log(String m) { logs.add(m); }
        public void render() {}
        public void post(Runnable r, long d) { r.run(); }
        Player pick;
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
    private Player me, foe;
    private GameEngine e;

    private void setup() {
        H h = new H();
        g = new Game();
        g.mode = 0;
        me = new Player("我", false, 0); me.hp = 30; me.maxHp = 30;
        foe = new Player("对手", true, 1); foe.hp = 30; foe.maxHp = 30;
        g.players.add(me); g.players.add(foe);
        for (int i = 0; i < 20; i++) g.deck.add(CardLibrary.byId("qianglijiaobang"));
        e = new GameEngine(g, h);
        g.turnIdx = 0;
    }

    private int countId(List<CardDef> hand, String id) {
        int n = 0;
        for (CardDef c : hand) if (c != null && id.equals(c.id)) n++;
        return n;
    }

    @Test
    public void oneTurnCostsOnlyOneTurnNotTwo() {
        setup();
        H h = (H) e.host;
        me.curseSlideLeft = 3;
        me.hand.clear();
        me.hand.add(CardLibrary.byId("qianglijiaobang"));

        // 出这一张牌被滑飞：这个回合最多只扣 1 回合，不能再叠加一次扣减
        e.doPlayerPlay(0, 0);
        assertEquals("三回合的诅咒，出一次牌只该掉到 2", 2, me.curseSlideLeft);
        assertTrue("牌要被滑飞", h.has("被小苏打滑飞了"));
        assertEquals("被滑飞的牌不能生效", 0, me.extraPlays);
    }

    @Test
    public void blockerEatsOneCardNotOneTurn() {
        setup();
        H h = (H) e.host;
        me.curseSlideLeft = 3;
        me.hand.clear();
        me.hand.add(CardLibrary.byId("tuobu"));
        me.hand.add(CardLibrary.byId("qianglijiaobang"));

        e.doPlayerPlay(1, 0);
        assertEquals("拖布只吃一张牌，诅咒仍是一回合只掉一回合", 2, me.curseSlideLeft);
        assertTrue("要报挡下来了", h.has("挡下来了"));
        assertEquals("这张牌正常打出去，效果照常生效", 1, me.extraPlays);
        assertFalse("不该被滑飞", h.has("被小苏打滑飞了"));
    }

    @Test
    public void curseExpiresByTurnOnly() {
        setup();
        H h = (H) e.host;
        me.curseSlideLeft = 3;
        int guard = 0;
        while (me.curseSlideLeft > 0 && guard++ < 10) {
            g.turnIdx = 0;
            e.startTurn();
        }
        assertEquals("三个自己的回合后失效", 0, me.curseSlideLeft);
        assertTrue("要报失效", h.has("失效"));
    }

    @Test
    public void strongerCurseIsNotWateredDown() {
        setup();
        H h = (H) e.host;
        // 对手已经被超级小苏打压着 10 回合，再撒一次散装（3 回合）不能缩水成 3
        h.pick = foe;
        foe.curseSlideLeft = 10;
        me.hand.clear();
        me.hand.add(CardLibrary.byId("sanzhuangxiaosuda"));
        e.doPlayerPlay(0, 0);
        assertEquals("已有更长的诅咒不该被压短", 9, foe.curseSlideLeft);
        assertTrue("要说明撒出去了", h.has("撒了小苏打"));
    }
}