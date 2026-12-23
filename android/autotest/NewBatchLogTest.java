import wz.card.com.*;
import java.util.*;

/** 25 张新牌逐张验证：看真实日志有没有按口径触发 */
public class NewBatchLogTest {
    static List<String> logs = new ArrayList<String>();

    static class Host implements GameEngine.EngineHost {
        Game game; Random rng; LinkedList<Runnable> q; boolean[] over; Player[] win;
        CardDef defToPlay;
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
                int idx = a == null ? -1 : 0;
                Player me = game.players.get(0);
                int i = me.hand.indexOf(defToPlay);
                if (i >= 0) me.hand.remove(i);
                cb.chosen(defToPlay, defToPlay.skills[0]);
                defToPlay = null;
            }
        }
        public void askCopy(CardDef src, List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) {
            if (ch.isEmpty()) cb.canceled(); else cb.chosen(ch.get(0));
        }
        public void showPlay(Player o, CardDef c, boolean d) {}
        public void clearBattle() {}
        public void floatDamage(Player t, int a) {}
        public void sfx(String t) {}
        public void onGameOver(boolean w, Player p) { over[0] = true; win[0] = p; }
        public void onPlayerOut(Player p) {}
        public void blowCardsAway(Player o, List<CardDef> c) {}
        public void onCrazy() {}
        public void slideAway(Player o, CardDef c) {}
        public void hitImpact(Player a, Player t, int d) {}
    }

    static Game game; static GameEngine engine; static Host host;
    static LinkedList<Runnable> q; static boolean[] over; static Player[] win;

    static void newGame(int mode) {
        logs.clear();
        game = new Game(); game.mode = mode;
        String[] n = {"甲","乙","丙"};
        for (int i = 0; i < 3; i++) game.players.add(new Player(n[i], i > 0, 0xFF111111));
        game.buildDeck();
        for (Player p : game.players) { p.hand.clear(); game.drawCards(p, 10); }
        q = new LinkedList<Runnable>(); over = new boolean[]{false}; win = new Player[]{null};
        host = new Host(game, new Random(3), q, over, win);
        engine = new GameEngine(game, host);
    }
    static void pump() { int s = 0; while (!q.isEmpty() && s++ < 5000) q.poll().run(); }

    static void play(String id) {
        CardDef proto = CardLibrary.byId(id);
        Player me = game.players.get(0);
        CardDef inst = new CardDef(proto.id, proto.name, proto.stars, proto.skills);
        me.hand.add(0, inst);
        int si = -1;
        for (int i = 0; i < inst.skills.length; i++) if (!"def".equals(inst.skills[i].type)) { si = i; break; }
        if (si < 0) return;
        engine.doPlayerPlay(0, si);
        pump();
    }

    static void show(String title) {
        System.out.println("--- " + title + " ---");
        int n = 0;
        for (String s : logs) { System.out.println("   " + s); if (++n >= 6) break; }
    }

    public static void main(String[] a) {
        // 攻击/功能各来一发
        String[] funcs = {"huailedeshizhong","shiyiyangdelajitong","wuzhonghonglanxiaofu","cdqudongqi",
            "tongxianquanzi","zhongbiaopro","danganadai","bijibendiannao","sanzhongzhanqi","mochiwan",
            "yuwenlaoshidemaozi","sibuxiang","lianjiroudejingboyu","chanchehong","yibaoweishengzhi"};
        for (String id : funcs) {
            newGame(0);
            game.players.get(1).virus = 1;               // 卫生纸能清
            game.players.get(1).permPhysBlock = 1;       // 三中战旗能抹
            play(id);
            show(id);
        }
        String[] atks = {"yigentiaosaojian","guaizhang","zhuantou","shiyiyangdesuliaotiao","zuqiuwang","dabitizhi"};
        for (String id : atks) { newGame(0); play(id); show(id); }
        // 极寒专属：铜线圈子滑倒技能
        newGame(1);
        play("tongxianquanzi");
        show("tongxianquanzi 极寒技能（第二技能）");
        // 防御牌：橡皮 / 禁止抽音
        newGame(0);
        Player p0 = game.players.get(0), p1 = game.players.get(1);
        CardDef rubber = new CardDef(CardLibrary.byId("xiangpi").id, "橡皮", 4, CardLibrary.byId("xiangpi").skills);
        p0.hand.add(rubber);
        host.defToPlay = rubber;
        CardDef atk = new CardDef(CardLibrary.byId("zhuantou").id, "砖头", 2, CardLibrary.byId("zhuantou").skills);
        engine.resolveAttack(p1, p0, atk, atk.skills[0], new GameEngine.Callback(){ public void done(){} });
        pump(); show("橡皮挡砖头");

        newGame(0);
        p0 = game.players.get(0); p1 = game.players.get(1);
        CardDef jz = new CardDef(CardLibrary.byId("jinzhichouyin").id, "禁止抽音", 4, CardLibrary.byId("jinzhichouyin").skills);
        p0.hand.add(jz); host.defToPlay = jz;
        CardDef magic = new CardDef(CardLibrary.byId("dabitizhi").id, "大鼻涕纸", 2, CardLibrary.byId("dabitizhi").skills);
        engine.resolveAttack(p1, p0, magic, magic.skills[0], new GameEngine.Callback(){ public void done(){} });
        pump(); show("禁止抽音收魔法");
        System.out.println("乙被控=" + game.players.get(1).controlled + " 层数=" + game.players.get(1).ctrlStacks);
        // 坏了的时钟：先让乙丙各出一张，再收
        newGame(0);
        game.players.get(1).hand.add(0, new CardDef(CardLibrary.byId("zhuantou").id, "砖头", 2, CardLibrary.byId("zhuantou").skills));
        game.players.get(2).hand.add(0, new CardDef(CardLibrary.byId("yigentiaosaojian").id, "一根条扫剑", 3, CardLibrary.byId("yigentiaosaojian").skills));
        if (game.players.get(1).hand.size() > 0) engine.resolveAttack(game.players.get(1), game.players.get(0), game.players.get(1).hand.get(0), game.players.get(1).hand.get(0).skills[0], new GameEngine.Callback(){ public void done(){} });
        pump(); logs.clear();
        engine.resolveAttack(game.players.get(2), game.players.get(0), new CardDef(CardLibrary.byId("zhuantou").id, "砖头", 2, CardLibrary.byId("zhuantou").skills), CardLibrary.byId("zhuantou").skills[0], new GameEngine.Callback(){ public void done(){} });
        pump(); logs.clear();
        play("huailedeshizhong");
        show("坏了的时钟（有牌可收）");
        System.out.println("甲手牌数=" + game.players.get(0).hand.size());
        // 奖状不可出
        newGame(0);
        CardDef jiang = new CardDef(CardLibrary.byId("jiangzhuang").id, "奖状", 5, CardLibrary.byId("jiangzhuang").skills);
        game.players.get(0).hand.add(0, jiang);
        engine.doPlayerPlay(0, 0);
        pump(); show("奖状被拦");
        System.out.println("手牌还有奖状=" + game.players.get(0).hand.contains(jiang) + " 回合=" + game.turnIdx);
    }
}
