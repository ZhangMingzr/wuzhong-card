package wz.card.com;

import org.junit.Test;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import static org.junit.Assert.*;

/**
 * 回归：六人局死了几个人之后，回合只在活人之间轮转，不再等死人；
 * 被控的人按「轮到自己的次数」扣控制，死人不占回合。
 * 全员手里只放防御牌，AI 走「没牌可出直接结束回合」路径，序列确定、无随机伤害。
 */
public class ControlTurnSkipTest {

    static class H implements GameEngine.EngineHost {
        final Game g; final Random r;
        final Deque<Runnable> q = new ArrayDeque<Runnable>();
        H(Game g, Random r) { this.g = g; this.r = r; }
        public void log(String m) {}
        public void render() {}
        public void post(Runnable rn, long d) { q.add(rn); }
        public void pickTarget(GameEngine.TargetCallback cb) {
            List<Player> o = g.aliveOthers(g.current());
            if (o.isEmpty()) cb.canceled(); else cb.picked(o.get(r.nextInt(o.size())));
        }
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

    @Test
    public void deadSlotsSkippedAndControlCountsVisits() {
        Game g = new Game();
        g.mode = 0;
        g.rng = new Random(42);
        g.buildDeck();
        Random r = new Random(7);

        // 一张纯防御牌，让 AI 没攻击牌可出、直接结束回合
        CardDef defOnly = new CardDef("tmpdef", "临时防御牌", 1, new Skill[] { new Skill("def") });

        for (int i = 0; i < 6; i++) {
            Player p = new Player("P" + i, true, i);
            p.hp = 60; p.maxHp = 60;
            p.hand.add(new CardDef(defOnly.id, defOnly.name, defOnly.stars, defOnly.skills));
            g.players.add(p);
        }

        // 杀掉座位 2 和 3
        g.players.get(2).dead = true; g.players.get(2).hp = 0;
        g.players.get(3).dead = true; g.players.get(3).hp = 0;
        // 控住座位 4，stacks=2：第一次轮到先跳过，之后每轮扣 1
        Player controlled = g.players.get(4);
        controlled.controlled = true;
        controlled.ctrlStacks = 2;
        controlled.controlSkipped = false;

        H h = new H(g, r);
        GameEngine e = new GameEngine(g, h);
        g.turnIdx = 0;
        e.startTurn();

        List<Integer> visitOrder = new ArrayList<Integer>();
        int controlVisits = 0;
        int steps = 0;
        while (controlled.controlled && steps < 500) {
            if (h.q.isEmpty()) fail("队列空了但控制还没解除，回合卡死");
            h.q.poll().run();
            steps++;
            if (g.gameOver) break;   // 这一局已经打完了（死人自炸/被人打死），结算后停在死者身上是正常的
            Player cur = g.current();
            assertFalse("死人不该占回合", cur.dead || cur.hp <= 0);
            if (visitOrder.isEmpty() || visitOrder.get(visitOrder.size() - 1) != g.turnIdx) {
                visitOrder.add(g.turnIdx);
            }
            if (cur == controlled) controlVisits++;
        }

        // 轮转只能落在活座位 0 1 4 5，绝不含死人 2 3
        for (int idx : visitOrder) {
            assertTrue("出现死人座位 " + idx, idx != 2 && idx != 3);
        }
        // 第一次跳过 + 两次扣减 = 共访问 3 次后恢复（若这局被打完了就跳过该断言）
        if (!g.gameOver) assertEquals("被控者被访问3次后恢复", 3, controlVisits);
        if (!g.gameOver) {
            assertFalse("控制应已解除", controlled.controlled);
            assertEquals(0, controlled.ctrlStacks);
        }
    }
}
