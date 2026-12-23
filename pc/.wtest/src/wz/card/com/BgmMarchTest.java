package wz.card.com;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** 广播控制器：谁出的都应该切《运动员进行曲》（真人 / AI 都算） */
public class BgmMarchTest {

    static List<String> calls = new ArrayList<String>();

    static class H implements GameEngine.EngineHost {
        Game game;
        H(Game g) { game = g; }
        public void log(String msg) { calls.add("log:" + msg); }
        public void render() { }
        public void post(Runnable r, long delayMs) { r.run(); }
        public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(game.players.get(2)); }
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
        public void bgmMarch(boolean on) { calls.add("bgmMarch:" + on); }
    }

    static String run(boolean shooterIsAI) throws Exception {
        calls.clear();
        Game g = new Game();
        g.mode = 0;
        g.buildDeck();
        Player me = new Player("我", false, 0xFFE94560);
        g.players.add(me);
        for (int i = 0; i < 3; i++) g.players.add(new Player("AI" + i, true, 0xFF2980B9));
        for (Player p : g.players) { p.hp = 10; p.maxHp = 10; }
        g.turnIdx = 0;
        H h = new H(g);
        GameEngine e = new GameEngine(g, h);
        Player shooter = shooterIsAI ? g.players.get(1) : me;

        CardDef card = CardLibrary.byId("guangbokongzhiqi");
        Skill sk = null;
        for (Skill s : card.skills) if (s.ctrlAllOthers) { sk = s; break; }
        if (sk == null) throw new IllegalStateException("广播控制器没有 ctrlAllOthers");

        Method m = GameEngine.class.getDeclaredMethod("resolveFunc",
                Player.class, Skill.class, CardDef.class, GameEngine.Callback.class);
        m.setAccessible(true);
        m.invoke(e, shooter, sk, card, new GameEngine.Callback() { public void done() { } });

        boolean marched = calls.contains("bgmMarch:true");
        return (shooterIsAI ? "AI" : "真人") + " 出广播控制器 → 切进行曲 " + (marched ? "是" : "否")
             + "，被控人数 " + g.players.stream().filter(p -> p.controlled).count();
    }

    public static void main(String[] a) throws Exception {
        String ai = run(true);
        String human = run(false);
        System.out.println(ai);
        System.out.println(human);
        if (!ai.contains("是") || !human.contains("是")) { System.out.println("失败"); System.exit(1); }
        System.out.println("通过");
    }
}
