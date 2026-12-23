package wz.card.com;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/** 手机点外卖：真人自己从整副牌里挑一张；不点了手机退回手牌，不浪费。 */
public class PhoneOrderTest {

    static class H implements GameEngine.EngineHost {
        final List<String> sfx = new ArrayList<String>();
        final List<String> logs = new ArrayList<String>();
        List<CardDef> pool;
        CardDef answer;          // null = 取消
        boolean asked;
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
        public void bgmMarch(boolean on) {}
        public void pickPhoneOrder(List<CardDef> p, GameEngine.PhoneOrderCallback cb) {
            asked = true;
            pool = p;
            if (answer == null) cb.canceled(); else cb.picked(answer);
        }
    }

    private GameEngine seat(H h, Player[] out) {
        Game g = new Game();
        g.mode = 0;
        Player me = new Player("我", false, 0);
        Player foe = new Player("对手", true, 1);
        me.hp = 10; me.maxHp = 10; foe.hp = 10; foe.maxHp = 10;
        g.players.add(me); g.players.add(foe);
        out[0] = me;
        return new GameEngine(g, h);
    }

    private void playPhone(GameEngine e, Player me, CardDef phone) {
        me.hand.add(phone);
        e.resolveFunc(me, phone.skills[0], phone, new GameEngine.Callback() { public void done() {} });
    }

    @Test
    public void humanPicksTheCardHimself() {
        H h = new H();
        Player[] me = new Player[1];
        GameEngine e = seat(h, me);
        CardDef phone = CardLibrary.byId("shouji");
        CardDef want = CardLibrary.byId("mabu");
        h.answer = want;
        playPhone(e, me[0], phone);

        assertTrue("真人出手机必须弹选牌", h.asked);
        assertNotNull("牌池不能是空的", h.pool);
        assertTrue("牌池里要有牌库里的牌", h.pool.size() > 50);
        for (CardDef d : h.pool) assertFalse("虚拟牌不该出现在外卖里：" + d.id, d.virtual);

        assertEquals("点哪张就送哪张", want.id, me[0].pendingCardId);
        assertEquals("3 回合后送达", 3, me[0].pendingCardTurns);
        assertTrue("下单成功要有外卖音效", h.sfx.contains("dianwaimai_ok"));
        boolean said = false;
        for (String s : h.logs) if (s.contains("点外卖成功") && s.contains(want.name)) said = true;
        assertTrue("落地日志要报出点的是哪张", said);
    }

    @Test
    public void cancelGivesPhoneBack() {
        H h = new H();
        Player[] me = new Player[1];
        GameEngine e = seat(h, me);
        CardDef phone = CardLibrary.byId("shouji");
        h.answer = null;
        playPhone(e, me[0], phone);

        assertTrue(h.asked);
        assertNull("没点成就没有待送外卖", me[0].pendingCardId);
        boolean back = false;
        for (CardDef c : me[0].hand) if ("shouji".equals(c.id)) back = true;
        assertTrue("点取消，手机要回手牌", back);
        assertFalse("没下单不该响外卖音效", h.sfx.contains("dianwaimai_ok"));
    }

    @Test
    public void aiStillAutoOrders() {
        H h = new H();
        Game g = new Game();
        g.mode = 0;
        Player me = new Player("我", false, 0);
        Player ai = new Player("AI", true, 1);
        me.hp = 10; me.maxHp = 10; ai.hp = 10; ai.maxHp = 10;
        g.players.add(me); g.players.add(ai);
        g.deck.add(CardLibrary.byId("mabu"));
        g.deck.add(CardLibrary.byId("shuipen"));
        g.deck.add(CardLibrary.byId("yizi"));
        GameEngine e = new GameEngine(g, h);
        CardDef phone = CardLibrary.byId("shouji");
        ai.hand.add(phone);
        e.resolveFunc(ai, phone.skills[0], phone, new GameEngine.Callback() { public void done() {} });
        assertFalse("AI 不弹选牌界面", h.asked);
        assertNotNull("AI 照旧自己点一份", ai.pendingCardId);
    }
}