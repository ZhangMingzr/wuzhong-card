import wz.card.com.*;
import java.util.*;

/** 25 张新牌专项压测：牌堆只放新牌，跑多模式多局，看有没有异常/卡死 */
public class NewBatchTest {
    static final String[] IDS = {
        "huailedeshizhong","shiyiyangdelajitong","wuzhonghonglanxiaofu","chanche",
        "cdqudongqi","tongxianquanzi","yigentiaosaojian","zhongbiaopro","xiangpi","guaizhang",
        "danganadai","bijibendiannao","sanzhongzhanqi","zhuantou","mochiwan",
        "shiyiyangdesuliaotiao","zuqiuwang","yuwenlaoshidemaozi","sibuxiang","lianjiroudejingboyu",
        "chanchehong","jiangzhuang","yibaoweishengzhi","dabitizhi","jinzhichouyin"
    };
    public static void main(String[] a) throws Exception {
        Random rng = new Random(7);
        int[] modes = {0, 1, 2, 3};
        int errs = 0, done = 0;
        List<String> bad = new ArrayList<String>();
        for (int m : modes) {
            for (int g = 0; g < 60; g++) {
                try {
                    boolean ok = runOne(m, rng);
                    if (ok) done++; else { errs++; if (bad.size() < 8) bad.add("mode" + m + " #" + g + " 未结束"); }
                } catch (Throwable t) {
                    errs++;
                    if (bad.size() < 8) {
                        String s = "mode" + m + " #" + g + " 异常: " + t;
                        for (StackTraceElement e : t.getStackTrace()) { s += "\n   " + e; if (s.length() > 700) break; }
                        bad.add(s);
                    }
                }
            }
        }
        System.out.println("新牌专项：完成=" + done + " 失败=" + errs);
        for (String s : bad) System.out.println(s);
    }

    static boolean runOne(int mode, Random rng) {
        Game game = new Game();
        game.mode = mode;
        String[] names = {"甲","乙","丙"};
        for (int i = 0; i < 3; i++) game.players.add(new Player(names[i], true, 0xFF123456));
        game.buildDeck();
        // 换成只放新牌的牌堆
        game.deck.clear();
        for (String id : IDS) {
            CardDef d = CardLibrary.byId(id);
            if (d == null) throw new RuntimeException("找不到牌 " + id);
            for (int k = 0; k < 6; k++) game.deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
        }
        Collections.shuffle(game.deck, game.rng);
        game.discard.clear();
        for (Player p : game.players) { p.hand.clear(); game.drawCards(p, 10); }
        game.turnIdx = 0;

        final LinkedList<Runnable> queue = new LinkedList<Runnable>();
        final boolean[] over = {false};
        final Player[] winner = {null};
        GameEngine.EngineHost host = new AutoTest.MockHost(game, rng, queue, over, winner);
        GameEngine engine = new GameEngine(game, host);
        engine.startTurn();
        int steps = 0;
        while (!over[0] && steps < 200000 && !queue.isEmpty()) {
            Runnable r = queue.poll();
            r.run();
            steps++;
        }
        return over[0];
    }
}
