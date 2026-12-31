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
 * 回归：shieldBy（考不好的英语小卷/跟我跑这类替扛/转移牌）把这次攻击附带的控制一起转给替扛者，
 * 替扛者身上必须挂上被控标记并能持续到自己回合被跳过，不能提前脱控出牌。
 */
public class ControlTransferTest {

    static class H implements GameEngine.EngineHost {
        final List<String> logs = new ArrayList<String>();
        final Deque<Runnable> q = new ArrayDeque<Runnable>();
        Player pick;
        public void log(String m) { logs.add(m); }
        public void render() {}
        public void post(Runnable r, long d) { q.add(r); }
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
        g.rng = new Random(42);
        me = new Player("我", false, 0); me.hp = 30; me.maxHp = 30;
        foe = new Player("对手", true, 1); foe.hp = 30; foe.maxHp = 30;
        g.players.add(me); g.players.add(foe);
        e = new GameEngine(g, h);
    }

    private void doTransfer(String atkId) throws Exception {
        CardDef atk = CardLibrary.byId(atkId);
        Skill atkSk = atk.skills[0];
        CardDef def = CardLibrary.byId("yingyu");
        Skill defSk = def.skills[0];
        h.pick = foe;
        // 模拟 me 正被 foe 控着
        me.controlled = true;
        me.ctrlStacks = 1;
        me.ctrlBy = foe;
        Method m = GameEngine.class.getDeclaredMethod("transferOrShield",
                Player.class, Player.class, CardDef.class, CardDef.class, Skill.class, Skill.class,
                int.class, String.class, GameEngine.Callback.class, boolean.class);
        m.setAccessible(true);
        m.invoke(e, foe, me,
                new CardDef(atk.id, atk.name, atk.stars, atk.skills),
                new CardDef(def.id, def.name, def.stars, def.skills),
                defSk, atkSk, 2, "phys",
                new GameEngine.Callback() { public void done() {} }, false);
    }

    @Test
    public void shieldByPassesWithControlTo替扛者() throws Exception {
        setup();
        doTransfer("zhansunchi");
        assertTrue("替扛者（攻击者）应被挂上控制", foe.controlled);
        assertTrue("控制层数至少 1", foe.ctrlStacks >= 1);
        assertEquals("控制方应为原攻击者", foe, foe.ctrlBy);
        assertFalse("原被控者甩出去后应解脱", me.controlled);
        assertEquals(0, me.ctrlStacks);
    }

    @Test
    public void 独立控制牌也能随转移挂到替扛者() throws Exception {
        setup();
        doTransfer("fangbaocha");
        assertTrue("独立控制牌应随替扛转移给攻击者", foe.controlled);
        assertTrue("控制层数至少 1", foe.ctrlStacks >= 1);
        assertFalse("原被控者甩出去后应解脱", me.controlled);
    }

    @Test
    public void 转控后替扛者回合被跳过不提前脱控() throws Exception {
        setup();
        doTransfer("zhansunchi");
        assertTrue("前置：替扛者已被控", foe.controlled);

        // 轮到替扛者（攻击者）的回合
        g.turnIdx = 1;
        e.startTurn();

        assertTrue("替扛者回合开始后仍应保持被控", foe.controlled);
        assertTrue("本回合应被跳过（跳过标记置位）", foe.controlSkipped);
        assertFalse("不应提前释放控制", g.gameOver);
    }
}
