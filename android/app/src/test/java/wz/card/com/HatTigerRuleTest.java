package wz.card.com;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/** 田瑞的帽子只剩伤害×2；城南老虎 8 物理 + 拍晕控 5 回合。 */
public class HatTigerRuleTest {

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
    private Player me, foe;
    private GameEngine e;
    private H h;

    private void setup() {
        h = new H();
        g = new Game();
        g.mode = 0;
        me = new Player("我", false, 0); me.hp = 30; me.maxHp = 30;
        foe = new Player("对手", true, 1); foe.hp = 30; foe.maxHp = 30;
        g.players.add(me); g.players.add(foe);
        for (int i = 0; i < 100; i++) g.deck.add(CardLibrary.byId("qianglijiaobang"));
        e = new GameEngine(g, h);
        g.turnIdx = 0;
        h.pick = foe;
    }

    @Test
    public void hatOnlyDoublesDamage() {
        setup();
        CardDef hat = CardLibrary.byId("tianruidemaozi");
        assertNotNull(hat);
        Skill s = hat.skills[0];
        assertEquals("卡面只写伤害×2", "伤害×2", s.text);
        assertEquals("仍然是 ×2", 2, s.permDmgMul);
        assertFalse("不再常驻不消失", s.equipPersist);
        assertEquals("没有别的附加效果", 1, hat.skills.length);

        me.hand.clear();
        me.hand.add(hat);
        e.doPlayerPlay(0, 0);
        assertTrue("戴上就伤害×2", me.dmgX2);
        assertFalse("不再保暖", me.warmCold);
        assertTrue("日志只报伤害×2", h.has("伤害×2"));
        assertFalse("日志不再提保暖", h.has("保暖"));
    }

    @Test
    public void hatDoublesTransferredDamage() throws Exception {
        setup();
        Player c = new Player("丙", true, 2); c.hp = 30; c.maxHp = 30;
        g.players.add(c);
        me.dmgX2 = true;          // 我戴了田瑞的帽子
        me.hp = 30;

        CardDef atkCard = CardLibrary.byId("qianglijiaobang");
        CardDef defCard = CardLibrary.byId("xiaopai");   // 校牌：伤害全部转给自选的人
        Skill atkSkill = new Skill("attack"); atkSkill.val = 5; atkSkill.ele = "phys";
        Skill defSkill = defCard.skills[0];
        h.pick = c;

        java.lang.reflect.Method m = GameEngine.class.getDeclaredMethod("resolveDefense",
                Player.class, Player.class, CardDef.class, Skill.class, CardDef.class, Skill.class,
                int.class, String.class, GameEngine.Callback.class);
        m.setAccessible(true);
        m.invoke(e, foe, me, atkCard, atkSkill, defCard, defSkill, 5, "phys",
                new GameEngine.Callback() { public void done() {} });

        assertEquals("转给丙的 5 点被帽子翻成 10", 20, c.hp);
        assertEquals("自己一点没掉", 30, me.hp);
        assertTrue("日志要报翻倍", h.has("翻了倍"));
    }

    @Test
    public void tigerHitsEightAndStunsFive() {
        setup();
        CardDef tiger = CardLibrary.byId("chengnanlaohu");
        assertNotNull(tiger);
        Skill s = tiger.skills[0];
        assertEquals("8 点", 8, s.val);
        assertEquals("物理伤害", "phys", s.ele);
        assertFalse("不再是真伤", s.trueDmg);
        assertEquals("控 5 回合", 5, s.ctrlTurns);

        me.hand.clear();
        me.hand.add(tiger);
        e.doPlayerPlay(0, 0);

        assertEquals("对手吃 8 点物理", 22, foe.hp);
        assertTrue("被拍晕", foe.controlled);
        assertEquals("控 5 回合", 5, foe.ctrlStacks);
        assertTrue("日志报控制回合", h.has("被控5回合"));
    }
}