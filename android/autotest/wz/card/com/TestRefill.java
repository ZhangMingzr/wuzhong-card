package wz.card.com;

import java.lang.reflect.Method;
import java.util.List;

public class TestRefill {
    public static void main(String[] args) throws Exception {
        GameEngine.EngineHost stub = new GameEngine.EngineHost() {
            public void log(String m) { System.out.println("[log] " + m); }
            public void render() {}
            public void post(Runnable r, long d) { r.run(); }
            public void pickTarget(GameEngine.TargetCallback cb) {}
            public void askDefense(Player a, CardDef c, Skill s, int d, GameEngine.DefenseCallback cb) {}
            public void askCopy(List<GameEngine.CopyChoice> l, int n, GameEngine.CopyCallback cb) {}
            public void showPlay(Player o, CardDef c, boolean b) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int a) {}
            public void onGameOver(boolean w, Player winner) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
        };

        Game g = new Game();
        g.buildDeck();
        Player me = new Player("我", false, 0xFFE94560);
        Player ai = new Player("钢筋甲", true, 0xFF16A085);
        g.players.add(me);
        g.players.add(ai);
        g.drawCards(me, 10);
        g.drawCards(ai, 10);

        System.out.println("AI 开局手牌:");
        for (CardDef c : ai.hand) System.out.println("  " + c.name + " atk=" + c.hasAttack());

        // 模拟 AI 手里只剩防御/功能牌，没有攻击牌
        ai.hand.clear();
        int def = 0;
        for (CardDef c : g.deck) {
            if (!c.hasAttack() && def < 3) { ai.hand.add(c); def++; }
        }
        System.out.println("清空后 AI 手牌:");
        for (CardDef c : ai.hand) System.out.println("  " + c.name + " atk=" + c.hasAttack());

        GameEngine eng = new GameEngine(g, stub);
        Method m = GameEngine.class.getDeclaredMethod("refillAttacks", Player.class);
        m.setAccessible(true);
        int n = (Integer) m.invoke(eng, ai);
        System.out.println("refillAttacks 补了: " + n);
        for (CardDef c : ai.hand) System.out.println("  " + c.name + " atk=" + c.hasAttack());

        int atk = 0;
        for (CardDef c : ai.hand) if (c.hasAttack()) atk++;
        System.out.println(atk > 0 ? "PASS: AI 补到了攻击牌" : "FAIL: AI 没补到攻击牌");
    }
}
