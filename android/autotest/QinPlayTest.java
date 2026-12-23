import wz.card.com.*;
import java.util.*;

/** 大秦模式实跑自测：6 人全 AI 跑若干步，统计玩家手牌里米粮草的占比，并检查不崩溃 */
public class QinPlayTest {
    public static void main(String[] a) throws Exception {
        Random rng = new Random(11);
        double worst = 0;
        int runs = 30;
        for (int g = 0; g < runs; g++) {
            Game game = new Game();
            game.mode = 5;
            String[] names = {"玩家", "秦军", "匈奴", "农民军", "同学A", "同学B"};
            for (int i = 0; i < 6; i++) game.players.add(new Player(names[i], true, 0xFF123456));
            game.deck = new AutoTest.GuardList("deck");
            game.discard = new AutoTest.GuardList("discard");
            for (Player p : game.players) {
                p.hand = new AutoTest.GuardList(p.name + ".hand");
                p.equips = new AutoTest.GuardList(p.name + ".equips");
            }
            game.buildDeck();
            for (Player p : game.players) game.drawCards(p, 10);

            final LinkedList<Runnable> queue = new LinkedList<Runnable>();
            final boolean[] over = {false};
            final Player[] winner = {null};
            GameEngine.EngineHost host = new AutoTest.MockHost(game, rng, queue, over, winner);
            GameEngine engine = new GameEngine(game, host);
            engine.startTurn();

            int steps = 0;
            while (!over[0] && steps < 60000 && !queue.isEmpty()) {
                queue.poll().run();
                steps++;
                if (steps % 200 == 0) {
                    for (Player p : game.players) {
                        if (p.hand.isEmpty()) continue;
                        int n = 0;
                        for (CardDef c : p.hand) if ("licangcao".equals(c.id)) n++;
                        worst = Math.max(worst, n / (double) p.hand.size());
                    }
                }
            }
            // 手牌分布抽样
            if (g < 3) {
                for (Player p : game.players) {
                    Map<String, Integer> m = new TreeMap<String, Integer>();
                    for (CardDef c : p.hand) {
                        Integer k = m.get(c.name);
                        m.put(c.name, k == null ? 1 : k + 1);
                    }
                    System.out.println("第" + g + "局 " + p.name + " 手牌" + p.hand.size() + " " + m);
                }
            }
        }
        System.out.printf("最高米粮草占比 %.0f%%%n", worst * 100);
    }
}
