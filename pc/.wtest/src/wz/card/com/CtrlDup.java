package wz.card.com;
import java.util.ArrayList;
import java.util.List;

/** 同一回合被重复 startTurn 时，被控的人不能被放行出牌 */
public class CtrlDup {
    static final List<String> LOGS = new ArrayList<String>();
    static Game g; static GameEngine e;

    static class H implements GameEngine.EngineHost {
        public void log(String m) { LOGS.add(m); }
        public void render() { }
        public void post(Runnable r, long d) { r.run(); }
        public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(g.players.get(1)); }
        public void askDefense(Player a, CardDef c, Skill s, int d, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
        public void askCopy(CardDef s2, List<GameEngine.CopyChoice> c2, int r2, GameEngine.CopyCallback cb) { cb.canceled(); }
        public void showPlay(Player o, CardDef c, boolean def) { }
        public void showEnemyHand(Player p) { }
        public void showEnemyHand(Player p, String src) { }
        public void cardSunk(Player o, CardDef c) { }
        public void clearBattle() { }
        public void floatDamage(Player t, int a) { }
        public void hitImpact(Player a, Player t, int d) { }
        public void onGameOver(boolean w, Player p) { }
        public void onPlayerOut(Player p) { }
        public void sfx(String t) { }
        public void blowCardsAway(Player o, List<CardDef> c) { }
        public void slideAway(Player o, CardDef c) { }
        public void onCrazy() { }
        public void bgmMarch(boolean on) { }
        public void pickPhoneOrder(List<CardDef> pool, GameEngine.PhoneOrderCallback cb) { cb.canceled(); }
    }

    public static void main(String[] a) {
        g = new Game(); g.mode = 0; g.buildDeck();
        g.players.add(new Player("P0", false, 0xFF2980B9));
        for (int i = 1; i < 4; i++) g.players.add(new Player("P" + i, true, 0xFFE74C3C));
        for (Player p : g.players) { p.hp = 40; p.maxHp = 40; g.dealOpeningHand(p, 10); }
        e = new GameEngine(g, new H());
        Player p1 = g.players.get(1);

        p1.controlled = true; p1.ctrlStacks = 1; p1.controlSkipped = false; p1.ctrlChain = 0;
        g.turnIdx = 1; g.turnSerial = 7; p1.seenTurnSerial = -1;
        LOGS.clear();
        e.startTurn();
        boolean skipped = false;
        for (String s : LOGS) if (s.contains("P1被控跳过出牌")) skipped = true;
        System.out.println("[第一次] P1 被控跳过=" + skipped + "  controlled=" + p1.controlled
                + " stacks=" + p1.ctrlStacks + " 当前turn=" + g.turnIdx + " serial=" + g.turnSerial);
        int handMark = p1.hand.size();

        // 模拟同一次回合推进又收到一次 startTurn
        g.turnIdx = 1; g.turnSerial = 7;
        LOGS.clear();
        e.startTurn();
        boolean dealt = false;
        for (String s : LOGS) if (s.contains("P1打出") || s.contains("P1使用")) dealt = true;
        System.out.println("[重复回合] 日志条数=" + LOGS.size() + " P1出牌=" + dealt
                + " 手牌 " + handMark + "→" + p1.hand.size());
        System.out.println(dealt ? "  → BUG：重复回合把控制放行了" : "  → 通过：重复回合被拦下，控制没被放行");
    }
}
