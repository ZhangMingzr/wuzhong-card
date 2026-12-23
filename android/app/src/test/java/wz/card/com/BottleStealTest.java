package wz.card.com;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/** 钓瓶尺：一次偷三张先塞进瓶子，自己被控这一回合结束时才倒进手里；铁实心球：防御牌挡不住。 */
public class BottleStealTest {

    static class H implements GameEngine.EngineHost {
        final List<String> logs = new ArrayList<String>();
        Player pick;
        boolean autoDef = false;
        public void log(String m) { logs.add(m); }
        public void render() {}
        public void post(Runnable r, long d) { r.run(); }
        public void pickTarget(GameEngine.TargetCallback cb) { if (pick != null) cb.picked(pick); else cb.canceled(); }
        public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) {
            if (!autoDef) { cb.chosen(null, null); return; }
            for (CardDef h : a.hand) {
                for (Skill sk : h.skills) {
                    if ("def".equals(sk.type) && !"equip".equals(sk.type)) { cb.chosen(h, sk); return; }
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
        public void onPlayerOut(Player p) {}
        public void sfx(String t) {}
        public void blowCardsAway(Player o, List<CardDef> cs) {}
        public void slideAway(Player o, CardDef c) {}
        public void onCrazy() {}
        boolean has(String kw) { for (String s : logs) if (s.contains(kw)) return true; return false; }
        String all() { StringBuilder sb = new StringBuilder(); for (String s : logs) sb.append(s).append('\n'); return sb.toString(); }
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
        for (int i = 0; i < 200; i++) g.deck.add(CardLibrary.byId("qianglijiaobang"));
        e = new GameEngine(g, h);
        g.turnIdx = 0;
    }

    /** 找一张最普通的物理格挡牌（不带闪避/免死/转移，方便验证「挡了也挡不住」） */
    private CardDef defCard() {
        for (CardDef c : CardLibrary.ALL) {
            for (Skill s : c.skills) {
                if (!"def".equals(s.type)) continue;
                if (s.dmg < 1) continue;
                if (s.defOnly != null && !"phys".equals(s.defOnly)) continue;
                if (s.defMode != null || s.blockBoth || s.eleBlock != null || s.shieldBy
                        || s.transferAll || s.randomTransfer || s.reflectMagicVal > 0
                        || s.controlAttackerOnDef || s.dismantle || s.wolfExecute) continue;
                return c;
            }
        }
        return null;
    }

    @Test
    public void bottleStealTakesThreeAndHoldsThemInBottle() {
        setup();
        CardDef rod = CardLibrary.byId("diaopingchi");
        assertNotNull(rod);
        Skill s0 = rod.skills[0];
        assertEquals("偷牌张数应为 3", 3, s0.stealCount);
        assertTrue("偷来的牌先装瓶子", s0.bottleSteal);
        assertEquals("自己要被控一回合", 1, s0.selfCtrl);

        me.hand.clear();
        me.hand.add(rod);
        foe.hand.clear();
        for (int i = 0; i < 5; i++) foe.hand.add(CardLibrary.byId("qianglijiaobang"));

        h.pick = foe;
        e.doPlayerPlay(0, 0);

        assertTrue("日志要报从对手手里钩走三张", h.all().contains("钩走【强力胶棒】 【强力胶棒】 【强力胶棒】"));
        assertTrue("日志要报塞进瓶子", h.has("塞进瓶子"));
        assertTrue("偷来的牌走完控制流程后会倒出来", h.has("倒出3张牌"));
        assertTrue("瓶子最终要清空", me.bottleCards.isEmpty());
    }

    @Test
    public void bottlePoursOutAfterControlEnds() {
        setup();
        CardDef rod = CardLibrary.byId("diaopingchi");
        me.hand.clear();
        me.hand.add(rod);
        foe.hand.clear();
        for (int i = 0; i < 4; i++) foe.hand.add(CardLibrary.byId("qianglijiaobang"));

        h.pick = foe;
        e.doPlayerPlay(0, 0);
        assertTrue("瓶子该空了", me.bottleCards.isEmpty());
        assertTrue("控制该结束", !me.controlled);
        assertTrue("日志要报倒出来", h.has("倒出3张牌"));
    }

    @Test
    public void ironBallCrushesDefenseCardAndStillHits() {
        setup();
        CardDef ball = CardLibrary.byId("tieshixinqiu");
        assertNotNull(ball);
        assertTrue("铁实心球是防不住", ball.skills[0].noBlock);

        me.hand.clear();
        me.hand.add(ball);
        foe.hand.clear();
        CardDef d = defCard();
        assertNotNull("找一个物理防御牌", d);
        foe.hand.add(d);
        foe.hp = 16;
        h.autoDef = true;
        h.pick = foe;

        e.doPlayerPlay(0, 0);

        assertEquals("防御牌挡不住，10 点物理照打", 6, foe.hp);
        assertTrue("要报被砸碎", h.has("砸碎了"));
        assertFalse("不该再走普通格挡的『挡了N点』结算", h.all().contains("挡了1点"));
    }

    @Test
    public void ironBallKillsThroughDefense() {
        setup();
        CardDef ball = CardLibrary.byId("tieshixinqiu");
        me.hand.clear();
        me.hand.add(ball);
        foe.hand.clear();
        foe.hand.add(defCard());
        foe.hp = 6;
        h.autoDef = true;
        h.pick = foe;

        e.doPlayerPlay(0, 0);

        assertTrue("穿防打死", foe.hp <= 0);
        assertTrue("要报被砸死", h.has("被砸死了"));
    }
}