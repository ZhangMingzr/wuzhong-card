package wz.card.com;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** 不在自己回合也要补牌：别人的回合里手牌被打光/偷光，应立刻补到 3 张 */
public class OffTurnRefill {
    static class Host implements GameEngine.EngineHost {
        Game game;
        static final List<String> LOGS = new ArrayList<String>();
        Host(Game g) { game = g; }
        public void log(String msg) { LOGS.add(msg); }
        public void render() { }
        public void post(Runnable r, long delayMs) { }
        public void pickTarget(GameEngine.TargetCallback cb) { cb.canceled(); }
        public void askDefense(Player a, CardDef c, Skill s, int d, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
        public void askCopy(CardDef src, List<GameEngine.CopyChoice> ch, int r, GameEngine.CopyCallback cb) { cb.canceled(); }
        public void showPlay(Player o, CardDef c, boolean def) { }
        public void showEnemyHand(Player p) { }
        public void showEnemyHand(Player p, String src) { }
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

    public static void main(String[] a) throws Exception {
        int bad = 0;
        for (int trial = 0; trial < 20; trial++) {
            Host.LOGS.clear();
            Game g = new Game();
            g.mode = 0;
            g.buildDeck();
            for (String nm : new String[]{"我", "蓝精灵", "小红"}) g.players.add(new Player(nm, true, 0xFFE94560));
            for (Player p : g.players) g.dealOpeningHand(p, 10);
            GameEngine e = new GameEngine(g, new Host(g));
            Method m = GameEngine.class.getDeclaredMethod("refillAll");
            m.setAccessible(true);

            g.turnIdx = 0;                  // 当前是"我"的回合
            Player p1 = g.players.get(1);   // 别人
            Player p2 = g.players.get(2);
            p1.hand.clear();                // 被偷光/打光
            p2.hand.clear();
            p2.hand.add(g.deck.remove(0)); // 只剩 1 张
            m.invoke(e);

            if (p1.hand.size() < 10) { bad++; System.out.println("FAIL 空手牌没补到10: " + p1.hand.size()); }
            if (p2.hand.size() < 10) { bad++; System.out.println("FAIL 1张没补到10: " + p2.hand.size()); }

            // 正好 3 张也要补
            p2.hand.clear();
            while (p2.hand.size() < 3) p2.hand.add(g.deck.remove(0));
            m.invoke(e);
            if (p2.hand.size() != 10) { bad++; System.out.println("FAIL 正好3张没补: " + p2.hand.size()); }

            // 4 张不补
            p2.hand.clear();
            while (p2.hand.size() < 4) p2.hand.add(g.deck.remove(0));
            m.invoke(e);
            if (p2.hand.size() != 4) { bad++; System.out.println("FAIL 4张被乱补: " + p2.hand.size()); }

            // 手牌 5 张的正常玩家不该被补
            Player p0 = g.players.get(0);
            int before = p0.hand.size();
            m.invoke(e);
            if (p0.hand.size() != before) { bad++; System.out.println("FAIL 正常手牌被乱补: " + before + "→" + p0.hand.size()); }

            // 兵粮寸断：本回合不补
            p1.hand.clear();
            p1.skipRefillTurn = true;
            m.invoke(e);
            if (!p1.hand.isEmpty()) { bad++; System.out.println("FAIL 兵粮寸断还被补: " + p1.hand.size()); }
        }
        System.out.println(bad == 0 ? "OffTurnRefill PASS（非己方回合 ≤3 张补到10 / 4张不动 / 兵粮寸断豁免）"
                                    : "OffTurnRefill FAIL 共 " + bad + " 处");
    }
}
