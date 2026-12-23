package wz.card.com;
import java.util.List;
public class OneGame {
    public static void main(String[] a) {
        int mode = a.length > 0 ? Integer.parseInt(a[0]) : 0;
        Game g = new Game();
        g.mode = mode;
        g.buildDeck();
        System.out.println("牌堆 " + g.deck.size() + " 张");
        Player me = new Player("我", false, 0xFFE94560);
        g.players.add(me);
        for (int i = 0; i < 3; i++) g.players.add(new Player("AI" + i, true, 0xFF2980B9));
        for (Player p : g.players) g.dealOpeningHand(p, 10);
        SmokeAll.Host h = new SmokeAll.Host(g);
        GameEngine e = new GameEngine(g, h);
        g.turnIdx = 0;
        int guard = 0;
        while (!g.gameOver && guard++ < 60) {
            Player cur = g.current();
            System.out.println("步" + guard + " 轮到 " + (cur == null ? "null" : cur.name) + " 手牌 " + (cur == null ? -1 : cur.hand.size()) + " 血 " + (cur == null ? -1 : cur.hp) + " gameOver=" + g.gameOver);
            if (cur == null || cur.dead) break;
            if (!cur.hand.isEmpty()) e.doPlayerPlay(0, 0);
            e.endTurnManual();
        }
        System.out.println("结束 gameOver=" + g.gameOver + " 步数=" + guard);
    }
}
