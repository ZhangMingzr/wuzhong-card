package wz.card.com;
import java.util.ArrayList;
import java.util.List;

/** 真实路径复现：真人用【桌子】控 AI，AI 下一个回合是否照常出牌 */
public class ControlReal {

    static final List<String> LOGS = new ArrayList<String>();

    static class H implements GameEngine.EngineHost {
        Game game;
        H(Game g) { game = g; }
        public void log(String msg) { LOGS.add(msg); }
        public void render() { }
        public void post(Runnable r, long delayMs) { r.run(); }
        public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(game.players.get(1)); }
        public void askDefense(Player attacker, CardDef atkCard, Skill skill, int dmg,
                               GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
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

    static void boot() {
        g = new Game();
        g.mode = 0;
        g.buildDeck();
        g.players.add(new Player("P0", false, 0xFF2980B9)); // 真人
        for (int i = 1; i < 4; i++) g.players.add(new Player("P" + i, true, 0xFFE74C3C));
        for (Player p : g.players) { p.hp = 30; p.maxHp = 30; g.dealOpeningHand(p, 10); }
        g.turnIdx = 0;
        h = new H(g);
        e = new GameEngine(g, h);
        LOGS.clear();
    }

    /** 用桌子控 P1，返回是否挂上控制 */
    static boolean controlP1(int tryTimes) {
        Player p0 = g.players.get(0), p1 = g.players.get(1);
        CardDef zhuozi = CardLibrary.byId("zhuozi");
        Skill cs = null;
        for (Skill s : zhuozi.skills) if ("control".equals(s.type) || s.ctrlTurns > 0 || s.type == null) { }
        for (Skill s : zhuozi.skills) if (s.ctrlTurns > 0 || (s.type != null && s.type.contains("ctrl"))) { cs = s; break; }
        if (cs == null) cs = zhuozi.skills[0];
        for (int i = 0; i < tryTimes; i++) {
            CardDef card = new CardDef(zhuozi.id, zhuozi.name, zhuozi.stars, zhuozi.skills);
            p0.hand.add(card);
            LOGS.clear();
            e.resolveControl(p0, p1, card, cs, new GameEngine.Callback() { public void done() { } });
            if (p1.controlled && p1.ctrlStacks > 0) return true;
        }
        return false;
    }

    public static void main(String[] a) {
        boot();
        Player p0 = g.players.get(0), p1 = g.players.get(1);
        boolean ok = controlP1(30);
        System.out.println("[场景1] 桌子控 P1 成功=" + ok + " controlled=" + p1.controlled
                + " stacks=" + p1.ctrlStacks + " skipped=" + p1.controlSkipped + " chain=" + p1.ctrlChain);

        int handBefore = p1.hand.size();
        LOGS.clear();
        e.endTurnManual();     // P0 结束 → P1 回合
        List<String> l1 = new ArrayList<String>(LOGS);
        boolean dealt = false;
        for (String s : l1) if (s.startsWith("P1") && (s.contains("出牌") || s.contains("使用") || s.contains("造成"))) dealt = true;
        int handAfter = p1.hand.size();
        System.out.println("[场景1] P1 首个回合日志：");
        for (String s : l1) System.out.println("   " + s);
        System.out.println("[场景1] 手牌 " + handBefore + "→" + handAfter + "  出牌=" + dealt);

        // 场景2：P0 再结束一回合，P1 第二次回合（控制应已解除，可正常出牌）
        for (int guard = 0; guard < 12 && g.turnIdx != 0 && !g.gameOver; guard++) { e.nextTurn(); }
        int hb2 = p1.hand.size();
        LOGS.clear();
        e.endTurnManual();
        System.out.println("[场景2] P1 第二次回合日志：");
        for (String s : LOGS) System.out.println("   " + s);
        System.out.println("[场景2] 手牌 " + hb2 + "→" + p1.hand.size()
                + " controlled=" + p1.controlled + " stacks=" + p1.ctrlStacks);

        // 场景3：连续 200 次真实控制，统计"挂上控制后 P1 首个回合仍出牌"次数
        int bug = 0, total = 0, noCtrl = 0;
        for (int i = 0; i < 200; i++) {
            boot();
            p0 = g.players.get(0); p1 = g.players.get(1);
            if (!controlP1(30)) { noCtrl++; continue; }
            total++;
            int hb = p1.hand.size();
            LOGS.clear();
            e.endTurnManual();
            boolean skipLog = false;
            for (String s : LOGS) if (s.contains("被控") && s.contains("跳过")) skipLog = true;
            if (!skipLog) bug++;
        }
        // 场景4：同一回合被重复 startTurn（真机延迟队列重入 / 结束回合连点）不能把控制放行
        boot();
        p0 = g.players.get(0); p1 = g.players.get(1);
        controlP1(30);
        g.turnIdx = 1;
        g.turnSerial = 7;
        p1.seenTurnSerial = -1;
        LOGS.clear();
        e.startTurn();                 // P1 回合：应跳过
        int afterFirst = p1.hand.size();
        boolean skippedOnce = false;
        for (String s2 : LOGS) if (s2.contains("被控跳过出牌")) skippedOnce = true;
        // 模拟同一次回合推进又收到一次 startTurn
        g.turnIdx = 1;
        g.turnSerial = 7;
        LOGS.clear();
        e.startTurn();
        boolean secondDealt = false;
        for (String s2 : LOGS) if (s2.startsWith("P1") && (s2.contains("打出") || s2.contains("使用"))) secondDealt = true;
        System.out.println("[场景4] 第一次跳过=" + skippedOnce + " 第一次后手牌=" + afterFirst
                + " 重复回合后出牌=" + secondDealt + " 日志=" + LOGS);
        if (secondDealt) System.out.println("  → BUG：重复回合把控制放行了");

        System.out.println("[场景3] 成功控住 " + total + " 次，未控住 " + noCtrl
                + " 次；挂上控制后首个回合没跳过出牌的次数=" + bug);
        if (bug > 0) System.out.println("  → BUG 复现");
        else System.out.println("  → 未复现");
    }
}
