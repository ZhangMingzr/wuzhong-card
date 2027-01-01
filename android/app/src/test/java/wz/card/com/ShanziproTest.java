package wz.card.com;

import org.junit.Test;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import static org.junit.Assert.*;

/**
 * 扇子 Pro：和百岁山一样是被动完全防御（不能主动出），扇飞来袭的攻击/控制，可用 2 次；
 * 第 1 次用掉后留在手里（剩 1 次），第 2 次用掉才进弃牌堆。
 */
public class ShanziproTest {

    static class H implements GameEngine.EngineHost {
        final Game g;
        final Deque<Runnable> q = new ArrayDeque<Runnable>();
        final List<String> logs = new ArrayList<String>();
        /** 模拟真人在防御弹窗里点了手里的某张牌（GameActivity 会先把牌从手里拿走再回调） */
        boolean autoPickDodge = false;
        H(Game g) { this.g = g; }
        public void log(String m) { logs.add(m); }
        public void render() {}
        public void post(Runnable r, long d) { q.add(r); }
        public void pickTarget(GameEngine.TargetCallback cb) { cb.canceled(); }
        public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) {
            if (!autoPickDodge) { cb.chosen(null, null); return; }
            Player me = g.players.get(0);
            for (int i = 0; i < me.hand.size(); i++) {
                CardDef card = me.hand.get(i);
                for (Skill sk : card.skills) {
                    if ("def".equals(sk.type) && "dodge".equals(sk.defMode)) {
                        me.hand.remove(i);
                        cb.chosen(card, sk);
                        return;
                    }
                }
            }
            cb.chosen(null, null);
        }
        public void askCopy(CardDef src, List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
        public void showPlay(Player o, CardDef c, boolean isDef) {}
        public void clearBattle() {}
        public void floatDamage(Player t, int a) {}
        public void hitImpact(Player a, Player t, int d) {}
        public void onGameOver(boolean win, Player w) {}
        public void onPlayerOut(Player p) { g.paused = true; }
        public void sfx(String t) {}
        public void blowCardsAway(Player o, List<CardDef> cs) {}
        public void slideAway(Player o, CardDef c) {}
        public void onCrazy() {}
        boolean has(String kw) { for (String s : logs) if (s.contains(kw)) return true; return false; }
    }

    @Test
    public void passiveFullDefenseOnlyNoActiveSkill() {
        CardDef p = CardLibrary.byId("shanzipro");
        assertNotNull(p);
        Skill s = p.skills[0];
        assertEquals("被动防御牌", "def", s.type);
        assertEquals("闪避（完全防御）", "dodge", s.defMode);
        assertEquals("可用 2 次", 2, s.reuseUses);
        for (Skill x : p.skills) {
            assertEquals("扇子 Pro 不能主动出，只有防御技能", "def", x.type);
        }
    }

    private void defend(GameEngine e, Player foe, Player me, CardDef atkCard, Skill atkSkill,
                        CardDef defCard, Skill defSkill) throws Exception {
        Method m = GameEngine.class.getDeclaredMethod("resolveDefense",
                Player.class, Player.class, CardDef.class, Skill.class, CardDef.class, Skill.class,
                int.class, String.class, GameEngine.Callback.class);
        m.setAccessible(true);
        m.invoke(e, foe, me, atkCard, atkSkill, defCard, defSkill, 3, "phys",
                new GameEngine.Callback() { public void done() {} });
    }

    @Test
    public void dodgesTwiceThenDiscard() throws Exception {
        Game g = new Game();
        g.mode = 0;
        g.rng = new Random(1);
        Player me = new Player("我", false, 0);
        Player foe = new Player("甲", true, 1);
        me.hp = me.maxHp = 30;
        foe.hp = foe.maxHp = 30;
        g.players.add(me);
        g.players.add(foe);
        for (int i = 0; i < 5; i++) foe.hand.add(CardLibrary.byId("xiaopai"));

        CardDef proto = CardLibrary.byId("shanzipro");
        CardDef p = new CardDef(proto.id, proto.name, proto.stars, proto.skills);
        me.hand.add(p);
        H h = new H(g);
        GameEngine e = new GameEngine(g, h);

        CardDef atkCard = new CardDef("tmpatk", "测试攻击", 1, new Skill[] { Skill.atk(3, "phys", "造成3物理伤害") });
        Skill atkSkill = atkCard.skills[0];

        // 第 1 次：真人点防御时已把牌从手里拿走（同 GameActivity.onDefenseClick）
        me.hand.remove(p);
        defend(e, foe, me, atkCard, atkSkill, p, p.skills[0]);
        assertEquals("第一次扇飞后不掉血", 30, me.hp);
        assertTrue("第 1 次用掉后扇子 Pro 回到手里", me.hand.contains(p));
        assertEquals("第 1 次用掉后剩 1 次", 1, p.copyRemain);
        assertTrue("日志提示还能扇飞", h.has("还能扇飞 1 次"));
        assertEquals("不会扫走对方手牌", 5, foe.hand.size());

        // 第 2 次
        CardDef atkCard2 = new CardDef("tmpatk", "测试攻击", 1, new Skill[] { Skill.atk(3, "phys", "造成3物理伤害") });
        me.hand.remove(p);
        defend(e, foe, me, atkCard2, atkCard2.skills[0], p, p.skills[0]);
        assertEquals("第二次扇飞后也不掉血", 30, me.hp);
        assertFalse("第 2 次用掉后扇子 Pro 不在手里", me.hand.contains(p));
        assertTrue("第 2 次用掉后进弃牌堆", g.discard.contains(p));
    }

    @Test
    public void blocksControlTwiceAndStaysInHandThenDiscard() {
        Game g = new Game();
        g.mode = 0;
        g.rng = new Random(2);
        Player me = new Player("我", false, 0);
        Player foe = new Player("甲", true, 1);
        me.hp = me.maxHp = 30;
        foe.hp = foe.maxHp = 30;
        g.players.add(me);
        g.players.add(foe);

        CardDef proto = CardLibrary.byId("shanzipro");
        CardDef p = new CardDef(proto.id, proto.name, proto.stars, proto.skills);
        me.hand.add(p);
        H h = new H(g);
        h.autoPickDodge = true;
        GameEngine e = new GameEngine(g, h);

        CardDef ctrlCard = new CardDef("tmpctrl", "测试控制", 1, new Skill[] { Skill.ctrl("控一回合").setCtrlTurns(1) });
        Skill ctrlSkill = ctrlCard.skills[0];

        e.resolveControl(foe, me, ctrlCard, ctrlSkill, new GameEngine.Callback() { public void done() {} });
        assertFalse("第 1 次扇飞控制成功，没被控住", me.controlled);
        assertTrue("第 1 次用掉后扇子 Pro 回到手里", me.hand.contains(p));
        assertEquals("第 1 次用掉后剩 1 次", 1, p.copyRemain);

        CardDef ctrlCard2 = new CardDef("tmpctrl", "测试控制", 1, new Skill[] { Skill.ctrl("控一回合").setCtrlTurns(1) });
        e.resolveControl(foe, me, ctrlCard2, ctrlCard2.skills[0], new GameEngine.Callback() { public void done() {} });
        assertFalse("第 2 次扇飞控制成功，没被控住", me.controlled);
        assertFalse("第 2 次用掉后扇子 Pro 不在手里", me.hand.contains(p));
        assertTrue("第 2 次用掉后进弃牌堆", g.discard.contains(p));
    }
}
