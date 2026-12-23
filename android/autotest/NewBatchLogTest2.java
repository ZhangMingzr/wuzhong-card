import wz.card.com.*;
import java.util.*;

public class NewBatchLogTest2 {
    static List<String> logs = new ArrayList<String>();
    static class Host implements GameEngine.EngineHost {
        Game game; Random rng; LinkedList<Runnable> q; boolean[] over; Player[] win; CardDef defToPlay;
        Host(Game g, Random r, LinkedList<Runnable> qq, boolean[] o, Player[] w) { game=g; rng=r; q=qq; over=o; win=w; }
        public void log(String m) { logs.add(m); }
        public void render() {}
        public void post(Runnable r, long d) { q.add(r); }
        public void pickTarget(GameEngine.TargetCallback cb) {
            List<Player> os = game.aliveOthers(game.players.get(0));
            if (os.isEmpty()) cb.canceled(); else cb.picked(os.get(0));
        }
        public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) {
            if (defToPlay == null) cb.chosen(null, null);
            else {
                Player me = game.players.get(0);
                int i = me.hand.indexOf(defToPlay);
                if (i >= 0) me.hand.remove(i);
                CardDef d = defToPlay; defToPlay = null;
                cb.chosen(d, d.skills[0]);
            }
        }
        public void askCopy(CardDef s, List<GameEngine.CopyChoice> ch, int r, GameEngine.CopyCallback cb) {
            if (ch.isEmpty()) cb.canceled(); else cb.chosen(ch.get(0));
        }
        public void showPlay(Player o, CardDef c, boolean d) {}
        public void clearBattle() {}
        public void floatDamage(Player t, int a) {}
        public void sfx(String t) {}
        public void onGameOver(boolean w, Player p) { over[0] = true; }
        public void onPlayerOut(Player p) {}
        public void blowCardsAway(Player o, List<CardDef> c) {}
        public void onCrazy() {}
        public void slideAway(Player o, CardDef c) {}
        public void hitImpact(Player a, Player t, int d) {}
    }
    static Game game; static GameEngine engine; static Host host;
    static LinkedList<Runnable> q;
    static void newGame(int mode) {
        logs.clear();
        game = new Game(); game.mode = mode;
        String[] n = {"甲","乙","丙"};
        for (int i = 0; i < 3; i++) game.players.add(new Player(n[i], i > 0, 0xFF111111));
        game.buildDeck();
        for (Player p : game.players) { p.hand.clear(); game.drawCards(p, 10); }
        q = new LinkedList<Runnable>();
        host = new Host(game, new Random(3), q, new boolean[]{false}, new Player[]{null});
        engine = new GameEngine(game, host);
    }
    static void pump() { int s = 0; while (!q.isEmpty() && s++ < 3000) q.poll().run(); }
    static void show(String t, int lim) {
        System.out.println("--- " + t + " ---");
        int n = 0;
        for (String s : logs) { System.out.println("   " + s); if (++n >= lim) break; }
    }
    static CardDef inst(String id) {
        CardDef p = CardLibrary.byId(id);
        return new CardDef(p.id, p.name, p.stars, p.skills);
    }
    static void run(String t, Runnable r) {
        try { r.run(); } catch (Throwable e) { System.out.println("--- " + t + " 异常 " + e + " ---"); }
    }
    public static void main(String[] a) {
        // 1 卫生纸清新冠
        run("卫生纸", new Runnable(){ public void run() {
            newGame(0);
            game.players.get(0).virus = 1;
            engine.doPlayerPlay(0, 0);
            game.players.get(0).hand.add(0, inst("yibaoweishengzhi"));
            engine.doPlayerPlay(0, 0);
            pump(); show("卫生纸·清新冠", 4);
            System.out.println("甲病毒=" + game.players.get(0).virus + " 手牌有大鼻涕纸=" + hasCard(game.players.get(0), "dabitizhi"));
        }});
        // 2 铜线圈子 极寒滑倒技能（第 2 个技能）
        run("线圈滑倒", new Runnable(){ public void run() {
            newGame(1);
            game.players.get(0).hand.add(0, inst("tongxianquanzi"));
            engine.doPlayerPlay(0, 1);
            pump(); show("铜线圈子·极寒滑倒", 4);
            System.out.println("乙滑倒剩余=" + game.players.get(1).slipLeft);
        }});
        // 3 橡皮
        run("橡皮", new Runnable(){ public void run() {
            newGame(0);
            Player p0 = game.players.get(0), p1 = game.players.get(1);
            CardDef rub = inst("xiangpi"); p0.hand.add(rub); host.defToPlay = rub;
            CardDef atk = inst("zhuantou");
            engine.resolveAttack(p1, p0, atk, atk.skills[0], new GameEngine.Callback(){ public void done(){} });
            pump(); show("橡皮挡砖头", 4);
            System.out.println("甲血=" + p0.hp);
        }});
        // 4 禁止抽音
        run("禁止抽音", new Runnable(){ public void run() {
            newGame(0);
            Player p0 = game.players.get(0), p1 = game.players.get(1);
            CardDef jz = inst("jinzhichouyin"); p0.hand.add(jz); host.defToPlay = jz;
            CardDef mg = inst("dabitizhi");
            engine.resolveAttack(p1, p0, mg, mg.skills[0], new GameEngine.Callback(){ public void done(){} });
            pump(); show("禁止抽音收魔法", 4);
            System.out.println("乙被控=" + p1.controlled + " 层=" + p1.ctrlStacks + " 甲血=" + p0.hp);
        }});
        // 5 奖状
        run("奖状", new Runnable(){ public void run() {
            newGame(0);
            game.players.get(0).hand.add(0, inst("jiangzhuang"));
            logs.clear();
            engine.doPlayerPlay(0, 0);
            pump(); show("奖状被拦", 3);
            System.out.println("手牌还有奖状=" + hasCard(game.players.get(0), "jiangzhuang") + " turn=" + game.turnIdx);
        }});
        // 6 坏了的时钟（有牌可收）
        run("时钟", new Runnable(){ public void run() {
            newGame(0);
            CardDef a1 = inst("zhuantou"), a2 = inst("guaizhang");
            engine.resolveAttack(game.players.get(1), game.players.get(0), a1, a1.skills[0], new GameEngine.Callback(){ public void done(){} });
            pump();
            engine.resolveAttack(game.players.get(2), game.players.get(0), a2, a2.skills[0], new GameEngine.Callback(){ public void done(){} });
            pump(); logs.clear();
            engine.doPlayerPlay(0, 0);
            game.players.get(0).hand.add(0, inst("huailedeshizhong"));
            engine.doPlayerPlay(0, 0);
            pump(); show("坏了的时钟·有牌可收", 4);
            System.out.println("甲手里砖头=" + hasCard(game.players.get(0), "zhuantou") + " 拐杖=" + hasCard(game.players.get(0), "guaizhang"));
        }});
        // 7 鲸博鱼：下回合生效 + 回血撤销
        run("鲸博鱼", new Runnable(){ public void run() {
            newGame(0);
            game.players.get(0).hand.add(0, inst("lianjiroudejingboyu"));
            engine.doPlayerPlay(0, 0); pump();
            engine.nextTurn(); pump(); engine.nextTurn(); pump(); engine.nextTurn(); pump();
            System.out.println("甲加伤=" + game.players.get(0).bonusDmg);
        }});
    }
    static boolean hasCard(Player p, String id) {
        for (CardDef c : p.hand) if (c != null && id.equals(c.id)) return true;
        return false;
    }
}
