package wz.card.com;

import java.util.List;

public class TestWin {
    public static void main(String[] args) {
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
            public void onGameOver(boolean w, Player winner) { System.out.println("[gameOver] win=" + w + " winner=" + (winner==null?"-":winner.name)); }
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
        };

        Game g = new Game();
        g.buildDeck();
        Player me = new Player("我", false, 0xFFE94560); me.hp = 8;
        Player ai1 = new Player("钢筋甲", true, 0xFF16A085); ai1.hp = 0;
        Player ai2 = new Player("蓝精灵", true, 0xFF16A085); ai2.hp = 3;
        Player ai3 = new Player("小红", true, 0xFF16A085); ai3.hp = 0;
        g.players.add(me); g.players.add(ai1); g.players.add(ai2); g.players.add(ai3);

        GameEngine eng = new GameEngine(g, stub);
        eng.checkWin();

        List<Player> alive = g.alivePlayers();
        System.out.println("存活人数=" + alive.size());
        for (Player p : alive) System.out.println("  存活: " + p.name + " " + p.hp);
        boolean ok = alive.size() == 2 && alive.contains(me) && alive.contains(ai2) && !g.gameOver;
        System.out.println(ok ? "PASS: 还有两人，没提前判胜" : "FAIL: 提前判胜或漏判存活");

        // 残留死亡标记：蓝精灵曾死过又回血到3，不应再算死
        ai2.dead = true; ai2.hp = 3;
        eng.checkWin();
        alive = g.alivePlayers();
        System.out.println("清死标记后存活=" + alive.size() + (alive.contains(ai2) ? "  PASS" : "  FAIL"));
    }
}
