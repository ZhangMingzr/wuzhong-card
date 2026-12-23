package wz.card.com;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/** 黄金竹节蛇是装备：被打摸 2 张，摸完不消失（竹节蛇还是摸一次就没了）。 */
public class SnakeEquipTest {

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
    }

    private GameEngine engine(H h, Player[] me, Player[] foe) {
        Game g = new Game();
        g.mode = 0;
        me[0] = new Player("我", false, 0); me[0].hp = 30; me[0].maxHp = 30;
        foe[0] = new Player("对手", true, 1); foe[0].hp = 30; foe[0].maxHp = 30;
        g.players.add(me[0]); g.players.add(foe[0]);
        for (int i = 0; i < 10; i++) g.deck.add(CardLibrary.byId("mabu"));
        return new GameEngine(g, h);
    }

    private void hit(GameEngine e, Player src, Player tgt) {
        e.applyDamage(tgt, src, 3, "phys", false, new GameEngine.Callback() { public void done() {} });
    }

    @Test
    public void goldSnakeStaysAfterDrawing() {
        H h = new H();
        Player[] me = new Player[1], foe = new Player[1];
        GameEngine e = engine(h, me, foe);

        CardDef gold = CardLibrary.byId("huangjinzhujieshe");
        me[0].equips.add(gold);
        me[0].ondraw = true;
        me[0].ondrawDraw = 2;

        int hand0 = me[0].hand.size();
        hit(e, foe[0], me[0]);
        assertEquals("第一次被打：摸 2 张", hand0 + 2, me[0].hand.size());
        assertEquals("装备还在身上", 1, me[0].equips.size());
        assertTrue("摸牌能力还在", me[0].ondraw);

        hit(e, foe[0], me[0]);
        assertEquals("第二次被打：再摸 2 张", hand0 + 4, me[0].hand.size());
        assertEquals("装备依然在", 1, me[0].equips.size());
        assertEquals("huangjinzhujieshe", me[0].equips.get(0).id);
    }

    @Test
    public void plainSnakeStillDisappears() {
        H h = new H();
        Player[] me = new Player[1], foe = new Player[1];
        GameEngine e = engine(h, me, foe);

        CardDef snake = CardLibrary.byId("zhujieshe");
        me[0].equips.add(snake);
        me[0].ondraw = true;
        me[0].ondrawDraw = 1;

        int hand0 = me[0].hand.size();
        hit(e, foe[0], me[0]);
        assertEquals("竹节蛇摸 1 张", hand0 + 1, me[0].hand.size());
        assertEquals("竹节蛇摸完没了", 0, me[0].equips.size());
        assertFalse(me[0].ondraw);

        hit(e, foe[0], me[0]);
        assertEquals("没了就不再摸", hand0 + 1, me[0].hand.size());
    }
}