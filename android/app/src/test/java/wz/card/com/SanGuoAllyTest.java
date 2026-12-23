package wz.card.com;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;
import java.util.Random;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** 三国：同阵营队友之间不能互相指定，蜀吴前 5 回合也不能互打 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SanGuoAllyTest {

    private Game newGame(long seed) {
        Game g = new Game();
        g.mode = 7;
        g.rng = new Random(seed);
        g.buildDeck();
        String[][] roster = {{"关兴", "shu"}, {"张飞", "shu"}, {"曹操", "wei"},
                {"夏侯惇", "wei"}, {"孙权", "wu"}, {"周瑜", "wu"}};
        for (int i = 0; i < roster.length; i++) {
            Player p = new Player(roster[i][0], true, i);
            p.team = roster[i][1];
            p.maxHp = 15;
            p.hp = roster[i][1].equals("wei") ? 15 : 10;
            g.players.add(p);
        }
        for (Player p : g.players) g.drawCards(p, 8);
        g.turnIdx = 0;
        g.fieldRound = 1;
        return g;
    }

    @Test
    public void teammatesCannotHitEachOther() {
        Game g = newGame(11);
        GameEngine e = new GameEngine(g, new MeetingSmokeTest.H(g, new Random(11)));
        Player shu1 = g.players.get(0), shu2 = g.players.get(1);
        Player wei1 = g.players.get(2), wei2 = g.players.get(3);
        Player wu1 = g.players.get(4), wu2 = g.players.get(5);

        assertFalse("蜀打不了蜀（队友）", e.validTargetFor(shu1, shu2));
        assertFalse("魏打不了魏（队友）", e.validTargetFor(wei1, wei2));
        assertFalse("吴打不了吴（队友）", e.validTargetFor(wu1, wu2));
        assertTrue("蜀能打魏", e.validTargetFor(shu1, wei1));
        assertTrue("魏能打蜀", e.validTargetFor(wei1, shu1));
        assertTrue("魏能打吴", e.validTargetFor(wei1, wu1));
        // 前 5 回合蜀吴同盟，彼此不能打
        assertFalse("前 5 回合蜀打不了吴", e.validTargetFor(shu1, wu1));
        // 第 6 回合同盟解除
        g.fieldRound = 6;
        assertTrue("第 6 回合蜀能打吴", e.validTargetFor(shu1, wu1));
        // 队友关系一直有效，跟回合无关
        g.fieldRound = 12;
        assertFalse("第 12 回合蜀仍然打不了蜀", e.validTargetFor(shu1, shu2));
    }

    @Test
    public void aiGamesNeverHitTeammate() {
        int finished = 0;
        for (int seed = 0; seed < 20; seed++) {
            Game g = newGame(seed);
            MeetingSmokeTest.H h = new MeetingSmokeTest.H(g, new Random(seed));
            GameEngine e = new GameEngine(g, h);
            int cutoff = -1;
            try {
                e.startTurn();
                for (int step = 0; step < 4000 && !g.gameOver; step++) {
                    Runnable r = h.q.poll();
                    if (r == null) break;
                    r.run();
                    // 八王之乱开打后队伍解散，诸侯互砍是设计内的，不再检查
                    if (cutoff < 0 && g.bagongStarted) cutoff = h.logs.size();
                }
            } catch (Throwable t) {
                throw new AssertionError("三国 AI 跑挂了 seed=" + seed + " : " + t, t);
            }
            List<String> before = cutoff < 0 ? h.logs : h.logs.subList(0, cutoff);
            for (String lg : before) {
                if (lg.contains("关兴") && lg.contains("张飞") && (lg.contains("打") || lg.contains("砍"))) {
                    throw new AssertionError("队友互相打了：" + lg + " seed=" + seed);
                }
            }
            if (g.gameOver) finished++;
        }
        System.out.println("SG_FINISHED=" + finished);
        assertTrue("20 局里几乎没有一局能打完，可能被队友免打规则卡死", finished >= 5);
    }
}
