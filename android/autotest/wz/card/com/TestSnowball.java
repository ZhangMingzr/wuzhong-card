package wz.card.com;

import java.util.List;

public class TestSnowball {
    static String lastLog = "";

    public static void main(String[] args) {
        GameEngine.EngineHost stub = new GameEngine.EngineHost() {
            public void log(String m) { lastLog = m; System.out.println("[log] " + m); }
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
        g.mode = 1;
        Player me = new Player("我", false, 0xFFE94560);
        Player ai = new Player("钢筋甲", true, 0xFF16A085);
        g.players.add(me);
        g.players.add(ai);
        g.drawCards(me, 5);
        g.drawCards(ai, 5);

        GameEngine eng = new GameEngine(g, stub);
        String[] before = dump(me);
        int idx = 0;

        // 捏第一张
        boolean ok1 = eng.makeSnowball(me, idx);
        System.out.println("第一次捏雪球: " + ok1 + " 手牌数=" + me.hand.size());
        // 再捏一张（同样下标）
        boolean ok2 = eng.makeSnowball(me, 0);
        System.out.println("第二次捏雪球: " + ok2 + " 手牌数=" + me.hand.size());

        int snow = 0, count = 0;
        for (CardDef c : me.hand) {
            if ("xueqiu".equals(c.id)) { snow++; count = c.snowCount; }
        }
        System.out.println("手里雪球牌数=" + snow + " 叠数=" + count);
        System.out.println("busy=" + g.busy + " 回合=" + g.turnIdx);
        System.out.println(snow == 1 && count == 2 ? "PASS: 雪球融合成 ×2，没结束回合"
                : "FAIL: 雪球没融合");

        // 雪球不能再捏
        int si = -1;
        for (int i = 0; i < me.hand.size(); i++) if ("xueqiu".equals(me.hand.get(i).id)) si = i;
        boolean ok3 = eng.makeSnowball(me, si);
        System.out.println("雪球再捏: " + ok3 + " -> " + lastLog);
        System.out.println(!ok3 ? "PASS: 雪球不能捏雪球" : "FAIL");

        // 叠数必须是独立实例，不能改到牌库公共定义
        CardDef base = CardLibrary.byId("xueqiu");
        System.out.println("牌库定义叠数=" + base.snowCount
                + (base.snowCount == 1 ? "  PASS: 没污染牌库" : "  FAIL: 污染牌库"));
    }

    static String[] dump(Player p) {
        String[] a = new String[p.hand.size()];
        for (int i = 0; i < a.length; i++) a[i] = p.hand.get(i).name;
        return a;
    }
}
