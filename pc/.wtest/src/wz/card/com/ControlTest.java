package wz.card.com;
import java.util.ArrayList;
import java.util.List;

/** 控制验证：玩家用「长在桌子上的凳子」控住 AI，AI 的下一个回合必须跳过出牌 */
public class ControlTest {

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

    public static void main(String[] a) {
        Game g = new Game();
        g.mode = 0;
        g.buildDeck();
        for (int i = 0; i < 4; i++) g.players.add(new Player("P" + i, true, 0xFF2980B9));
        for (Player p : g.players) { p.hp = 30; p.maxHp = 30; g.dealOpeningHand(p, 10); }
        g.turnIdx = 0;
        H h = new H(g);
        GameEngine e = new GameEngine(g, h);
        Player p0 = g.players.get(0), p1 = g.players.get(1);

        // 直接挂上一层控制（绕开 AI 的闪避判定），模拟"控制确实生效"的场面
        p1.controlled = true;
        p1.ctrlStacks = 1;
        p1.controlSkipped = false;
        p1.ctrlChain = 0;
        System.out.println("控住后：P1 controlled=" + p1.controlled + " ctrlStacks=" + p1.ctrlStacks
                + " skipped=" + p1.controlSkipped + " 手牌=" + p1.hand.size());

        int handBefore = p1.hand.size();
        LOGS.clear();
        e.endTurnManual();   // P0 结束回合 → 轮到 P1

        int handAfter = p1.hand.size();
        boolean skipped = false;
        for (String l : LOGS) if (l.contains("P1被控") || l.contains("P1跳过")) skipped = true;
        System.out.println("P1 第一个回合：手牌 " + handBefore + " → " + handAfter);
        System.out.println("日志：" + LOGS);
        System.out.println("跳过出牌：" + (skipped || handAfter >= handBefore ? "是" : "否（BUG：被控还出了牌）"));
        if (!skipped && handAfter < handBefore) System.exit(1);
    }
}
