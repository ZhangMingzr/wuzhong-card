package wz.card.com;

import java.util.*;

public class TestRepro {
    public static void main(String[] args) {
        final List<String> played = new ArrayList<String>();
        GameEngine.EngineHost stub = new GameEngine.EngineHost() {
            public void log(String m) { System.out.println("[log] " + m); }
            public void render() {}
            public void post(Runnable r, long d) { r.run(); }
            public void pickTarget(GameEngine.TargetCallback cb) {}
            public void askDefense(Player a, CardDef c, Skill s, int d, GameEngine.DefenseCallback cb) {}
            public void askCopy(List<GameEngine.CopyChoice> l, int n, GameEngine.CopyCallback cb) {}
            public void showPlay(Player o, CardDef c, boolean b) { played.add(o.name + ":" + (c==null?"null":c.id)); }
            public void clearBattle() { played.clear(); }
            public void floatDamage(Player t, int a) {}
            public void onGameOver(boolean w, Player winner) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
        };

        Game g = new Game();
        g.buildDeck();
        Player me = new Player("我", false, 0xFFE94560);
        Player ai = new Player("钢筋甲", true, 0xFF16A085);
        g.players.add(me); g.players.add(ai);
        for (Player p : g.players) g.drawCards(p, 10);

        dump("我", me);
        dump("钢筋甲", ai);

        // 牌堆里机械硬盘出现次数
        int jx = 0;
        for (CardDef c : g.deck) if ("jixieyingpan".equals(c.id)) jx++;
        System.out.println("deck jixieyingpan count = " + jx);
    }

    static void dump(String name, Player p) {
        Map<String,Integer> cnt = new LinkedHashMap<String,Integer>();
        for (CardDef c : p.hand) {
            String k = c==null?"null":c.id;
            cnt.put(k, cnt.containsKey(k)?cnt.get(k)+1:1);
        }
        System.out.println(name + " hand=" + p.hand.size() + " distinct=" + cnt.size());
        for (Map.Entry<String,Integer> e : cnt.entrySet())
            System.out.println("   " + e.getKey() + " x" + e.getValue());
    }
}
