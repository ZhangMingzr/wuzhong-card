package wz.card.com;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** 跑操音乐（听死）遇到转移/替扛类防御牌：验证听死真的转给别人，自己不死 */
public class KillMagicTransfer {

    static final List<String> LOGS = new ArrayList<String>();

    static class H implements GameEngine.EngineHost {
        Game game;
        int pickIdx = 2;   // pickTarget 返回第几个（默认 2 号）
        H(Game g) { game = g; }
        public void log(String msg) { LOGS.add(msg); }
        public void render() { }
        public void post(Runnable r, long delayMs) { r.run(); }
        public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(game.players.get(pickIdx)); }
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
    }

    static Game makeGame() {
        Game g = new Game();
        g.mode = 0;
        g.buildDeck();
        for (int i = 0; i < 4; i++) g.players.add(new Player("P" + i, true, 0xFF2980B9));
        for (Player p : g.players) { p.hp = 10; p.maxHp = 10; }
        g.turnIdx = 0;
        return g;
    }

    /** 用跑操音乐打 defender，defender 打出 defId 这张转移牌 */
    static String run(String defId) throws Exception {
        LOGS.clear();
        Game g = makeGame();
        H h = new H(g);
        GameEngine e = new GameEngine(g, h);
        Player attacker = g.players.get(0);
        Player defender = g.players.get(1);
        Player bystander = g.players.get(2);
        attacker.hp = 10; defender.hp = 10; bystander.hp = 10;

        CardDef atk = CardLibrary.byId("shiyiyangdepaocaoyinyue");
        Skill atkSkill = null;
        for (Skill s : atk.skills) if (s.killMagic) { atkSkill = s; break; }
        if (atkSkill == null) throw new IllegalStateException("跑操音乐没有 killMagic");

        CardDef def = CardLibrary.byId(defId);
        Skill defSkill = null;
        for (Skill s : def.skills) if ("defense".equals(s.type) || "def".equals(s.type)) { defSkill = s; break; }
        if (defSkill == null) throw new IllegalStateException(defId + " 没有防御技能");

        Method m = GameEngine.class.getDeclaredMethod("resolveDefense",
                Player.class, Player.class, CardDef.class, Skill.class, CardDef.class, Skill.class,
                int.class, String.class, GameEngine.Callback.class);
        m.setAccessible(true);
        m.invoke(e, attacker, defender, atk, atkSkill, def, defSkill, 999, "magic",
                new GameEngine.Callback() { public void done() { } });

        StringBuilder sb = new StringBuilder();
        sb.append(def.name).append("：")
          .append("自己").append(defender.hp).append("血").append(defender.dead ? "(死)" : "")
          .append(" 被转的人").append(bystander.hp).append("血").append(bystander.dead ? "(听死)" : "")
          .append(" 攻击者").append(attacker.hp).append("血");
        String log = LOGS.toString();
        sb.append("\n    日志：").append(log);
        return sb.toString();
    }

    public static void main(String[] a) throws Exception {
        String[] ids = {"xiaopai", "genwopao", "beiguowang", "mingzigaizhang", "luobodixie", "yingyu"};
        int bad = 0;
        for (String id : ids) {
            String out = run(id);
            System.out.println(out);
            // 断言：打转移牌的人必须活着，且不能是"挡下没事"的空结果
            if (out.contains("自己0血") || out.contains("自己0血(死)")) { System.out.println("  !! 转移牌没生效，自己听死了"); bad++; }
            if (!out.contains("听死") && !out.contains("死了")) { System.out.println("  !! 没人被听死，转移/挡下逻辑异常"); bad++; }
        }
        System.out.println(bad == 0 ? "全部通过" : ("失败 " + bad + " 项"));
        if (bad > 0) System.exit(1);
    }
}
