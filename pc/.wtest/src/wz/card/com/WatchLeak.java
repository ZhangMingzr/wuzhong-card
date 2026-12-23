package wz.card.com;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** 显卡看牌泄露验证：AI 用显卡不该把别人手牌摊给主人（玩家）看 */
public class WatchLeak {

    static int shown = 0;

    static class H implements GameEngine.EngineHost {
        Game game;
        H(Game g) { game = g; }
        public void log(String msg) { }
        public void render() { }
        public void post(Runnable r, long delayMs) { r.run(); }
        public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(game.players.get(2)); }
        public void askDefense(Player attacker, CardDef atkCard, Skill skill, int dmg,
                               GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
        public void askCopy(CardDef src, List<GameEngine.CopyChoice> choices, int remaining,
                            GameEngine.CopyCallback cb) { cb.canceled(); }
        public void showPlay(Player owner, CardDef card, boolean isDef) { }
        public void showEnemyHand(Player p) { shown++; }
        public void showEnemyHand(Player p, String source) { shown++; }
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
    }

    static int run(boolean shooterIsAI) throws Exception {
        shown = 0;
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

        CardDef card = CardLibrary.byId("xianka");
        Skill sk = null;
        for (Skill s : card.skills) if (s.peekHand) { sk = s; break; }
        if (sk == null) throw new IllegalStateException("显卡没有 peekHand");

        Method m = GameEngine.class.getDeclaredMethod("resolveFunc",
                Player.class, Skill.class, CardDef.class, GameEngine.Callback.class);
        m.setAccessible(true);
        m.invoke(e, shooter, sk, card, new GameEngine.Callback() { public void done() { } });
        return shown;
    }

    public static void main(String[] a) throws Exception {
        int ai = run(true);
        int mine = run(false);
        System.out.println("AI 用显卡 → 弹窗次数 " + ai + "（应为 0）");
        System.out.println("我自己用显卡 → 弹窗次数 " + mine + "（应为 1）");
        if (ai != 0 || mine != 1) { System.out.println("失败"); System.exit(1); }
        System.out.println("通过");
    }
}
