package wz.card.com;

import java.util.ArrayList;
import java.util.List;

/** 路障全防压测：除真伤外全挡（物理/魔法/铁实心球 noBlock），铲车走 findRoadblock 对称分支复核 */
public class RoadblockTest {

    static final List<String> LOGS = new ArrayList<String>();

    static class H implements GameEngine.EngineHost {
        Game game;
        H(Game g) { game = g; }
        public void log(String msg) { LOGS.add(msg); }
        public void render() { }
        public void post(Runnable r, long delayMs) { r.run(); }
        public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(game.players.get(1)); }
        public void askDefense(Player attacker, CardDef atkCard, Skill skill, int dmg,
                               GameEngine.DefenseCallback cb) {
            // 防御者手牌里有路障就甩路障
            CardDef rb = findRb(game.players.get(1));
            if (rb != null) {
                Skill rs = rb.skills[0];
                cb.chosen(rb, rs);
            } else cb.chosen(null, null);
        }
        public void askCopy(CardDef src, List<GameEngine.CopyChoice> choices, int remaining,
                            GameEngine.CopyCallback cb) { cb.canceled(); }
        public void showPlay(Player owner, CardDef card, boolean isDef) { }
        public void showEnemyHand(Player p) { }
        public void showEnemyHand(Player p, String source) { }
        public void cardSunk(Player owner, CardDef card) { }
        public void clearBattle() { }
        public void floatDamage(Player target, int amount) { }
        public void hitImpact(Player attacker, Player target, int dmg) { }
        public void onGameOver(boolean win, Player winner) { }
        public void onPlayerOut(Player p) { }
        public void sfx(String type) { }
        public void blowCardsAway(Player owner, List<CardDef> cards) { }
        public void slideAway(Player owner, CardDef card) { }
        public void onCrazy() { }
        public void bgmMarch(boolean on) { }
        public void pickPhoneOrder(List<CardDef> pool, GameEngine.PhoneOrderCallback cb) { cb.canceled(); }
    }

    static Game g;
    static GameEngine e;
    static H h;

    static CardDef findRb(Player p) {
        for (CardDef c : p.hand) if ("luzhang".equals(c.id)) return c;
        return null;
    }

    static CardDef copyCard(CardDef src) {
        return new CardDef(src.id, src.name, src.stars, src.skills);
    }

    static void boot() {
        g = new Game();
        g.mode = 0;
        g.buildDeck();
        g.players.add(new Player("P0", false, 0xFF2980B9));
        g.players.add(new Player("P1", false, 0xFFE74C3C));
        for (Player p : g.players) { p.hp = 30; p.maxHp = 30; }
        h = new H(g);
        e = new GameEngine(g, h);
        LOGS.clear();
    }

    /** 重置防御者：30 血、手牌一张新路障；攻击者清空手牌 */
    static void reset() {
        Player p1 = g.players.get(1);
        p1.hand.clear(); p1.equips.clear(); p1.virus = 0; p1.dead = false;
        p1.hp = 30; p1.maxHp = 30;
        p1.hand.add(copyCard(CardLibrary.byId("luzhang")));
        g.players.get(0).hand.clear();
        g.discard.clear();
        LOGS.clear();
    }

    static CardDef findAtk(String ele, boolean wantNoBlock, boolean wantTrue) {
        for (CardDef c : CardLibrary.ALL) {
            if (c.skills == null || c.skills.length == 0) continue;
            Skill s = c.skills[0];
            if (!"attack".equals(s.type)) continue;
            if (wantNoBlock) { if (s.noBlock) return c; else continue; }
            if (wantTrue) { if (s.trueDmg) return c; else continue; }
            if (ele == null) return c;
            if (ele.equals(s.ele) && s.val > 0) return c;
        }
        return null;
    }

    static void runCase(String name, CardDef atk, boolean expectBlocked) {
        reset();
        Player p0 = g.players.get(0), p1 = g.players.get(1);
        Skill s = atk.skills[0];
        e.resolveAttack(p0, p1, copyCard(atk), s, new GameEngine.Callback() { public void done() { } });
        int hp = p1.hp;
        boolean smashed = false;
        for (String l : LOGS) if (l.contains("砸碎")) smashed = true;
        boolean blocked = hp == 30;
        String verdict = (blocked == expectBlocked) ? "PASS" : "FAIL";
        System.out.println("[" + verdict + "] " + name + "  攻击牌=" + atk.id + "(" + s.ele
                + " 伤" + s.val + ")  防御者hp=" + hp + "  被砸碎=" + smashed);
        if (!LOGS.isEmpty()) {
            for (String l : LOGS) System.out.println("      " + l);
        }
    }

    public static void main(String[] a) {
        boot();
        CardDef phys = findAtk("phys", false, false);
        CardDef magic = findAtk("magic", false, false);
        CardDef ball = CardLibrary.byId("tieshixinqiu");
        CardDef trueDmg = CardLibrary.byId("football");

        System.out.println("物理攻击牌=" + (phys == null ? "缺" : phys.id));
        System.out.println("魔法攻击牌=" + (magic == null ? "缺" : magic.id));
        System.out.println("铁实心球=" + (ball == null ? "缺" : ball.id));
        System.out.println("真伤牌=" + (trueDmg == null ? "缺" : trueDmg.id));

        if (phys != null) runCase("路障挡物理", phys, true);
        if (magic != null) runCase("路障挡魔法", magic, true);
        if (ball != null) runCase("路障挡铁实心球(noBlock)", ball, true);
        if (trueDmg != null) runCase("真伤路障挡不住", trueDmg, false);
    }
}
