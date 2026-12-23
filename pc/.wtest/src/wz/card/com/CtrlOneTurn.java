package wz.card.com;

import java.util.ArrayList;
import java.util.List;

/** 被控一回合 = 只跳过 1 个回合；第 2 次轮到必须恢复出牌 */
public class CtrlOneTurn {
    static class Host implements GameEngine.EngineHost {
        Game game;
        static final List<String> LOGS = new ArrayList<String>();
        Host(Game g) { game = g; }
        public void log(String m) { LOGS.add(m); }
        public void render() { }
        public void post(Runnable r, long d) { r.run(); }
        public void pickTarget(GameEngine.TargetCallback cb) { cb.canceled(); }
        public void askDefense(Player a, CardDef c, Skill s, int d, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
        public void askCopy(CardDef src, List<GameEngine.CopyChoice> ch, int r, GameEngine.CopyCallback cb) { cb.canceled(); }
        public void showPlay(Player o, CardDef c, boolean def) { }
        public void showEnemyHand(Player p) { }
        public void showEnemyHand(Player p, String s) { }
        public void cardSunk(Player o, CardDef c) { }
        public void clearBattle() { }
        public void floatDamage(Player t, int a) { }
        public void hitImpact(Player a, Player t, int d) { }
        public void onGameOver(boolean w, Player win) { }
        public void onPlayerOut(Player p) { }
        public void sfx(String t) { }
        public void blowCardsAway(Player o, List<CardDef> cs) { }
        public void slideAway(Player o, CardDef c) { }
        public void onCrazy() { }
        public void bgmMarch(boolean on) { }
        public void pickPhoneOrder(List<CardDef> pool, GameEngine.PhoneOrderCallback cb) { cb.canceled(); }
    }

    static int count(String key) {
        int n = 0;
        for (String s : Host.LOGS) if (s.contains(key)) n++;
        return n;
    }

    public static void main(String[] a) {
        int bad = 0;
        for (int trial = 0; trial < 30; trial++) {
            Host.LOGS.clear();
            Game g = new Game();
            g.mode = 0;
            g.buildDeck();
            Player me = new Player("我", false, 0xFFE94560);     // 真人，回合不会自走
            Player ai = new Player("钢金甲", true, 0xFF2980B9);
            g.players.add(me);
            g.players.add(ai);
            g.dealOpeningHand(me, 10);
            g.dealOpeningHand(ai, 10);
            GameEngine e = new GameEngine(g, new Host(g));

            g.turnIdx = 0;
            e.startTurn();                       // 我的回合，正常开始
            // 挂 1 回合控制（桌上凳子/修长城那套挂法）
            ai.controlled = true;
            ai.ctrlStacks = 1;
            ai.controlSkipped = false;
            ai.coldControl = false;

            e.nextTurn();                        // → AI 回合：跳过 1 次
            boolean skipped1 = count("被控跳过") >= 1;
            boolean stuck1 = ai.controlled;
            if (!skipped1) { bad++; System.out.println("FAIL 第一次没跳过"); }
            if (stuck1) { bad++; System.out.println("FAIL 跳过一次后标签还挂着（会显示成被控=两回合）"); }

            // 第一次跳过之后，控制必须当场结束（标签消失），且只跳了 1 次
            int skipAfterFirst = 0;
            for (String lg : Host.LOGS) if (lg.contains("被控跳过")) skipAfterFirst++;
            if (skipAfterFirst != 1) { bad++; System.out.println("FAIL 1 层控跳了 " + skipAfterFirst + " 次"); }
            if (ai.controlled || ai.ctrlStacks != 0) { bad++; System.out.println("FAIL 跳过后仍是 controlled=" + ai.controlled + " stacks=" + ai.ctrlStacks); }

            e.nextTurn();                        // → 我的回合（真人停住）
            e.nextTurn();                        // → AI 回合 2：必须能正常行动
            if (ai.controlled) { bad++; System.out.println("FAIL 第二回合又被算被控"); }
        }
        System.out.println(bad == 0 ? "CtrlOneTurn PASS（1 层控只跳 1 次，跳完标签立刻消失）"
                                    : "CtrlOneTurn FAIL " + bad + " 处");
    }
}
