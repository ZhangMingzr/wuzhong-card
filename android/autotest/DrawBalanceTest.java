import wz.card.com.*;
import java.util.*;

/** 大秦模式摸牌均衡自测：模拟 6 人反复打牌/补牌，统计米粮草在手牌里的占比 */
public class DrawBalanceTest {
    public static void main(String[] a) {
        Game g = new Game();
        g.mode = 5;
        String[] names = {"玩家", "秦军", "匈奴", "农民军", "甲", "乙"};
        for (int i = 0; i < 6; i++) g.players.add(new Player(names[i], i != 0, 0xFF000000));
        g.buildDeck();
        System.out.println("牌堆张数=" + g.deck.size());
        for (Player p : g.players) g.drawCards(p, 10);
        Random rnd = new Random(9);
        double worst = 0;
        int worstStep = -1;
        for (int step = 0; step < 400; step++) {
            for (Player p : g.players) {
                // 打光米粮草（模拟回血牌一摸到就打），再随机打 1 张
                List<CardDef> play = new ArrayList<CardDef>();
                for (CardDef c : p.hand) if ("licangcao".equals(c.id)) play.add(c);
                List<CardDef> rest = new ArrayList<CardDef>(p.hand);
                rest.removeAll(play);
                if (!rest.isEmpty()) play.add(rest.get(rnd.nextInt(rest.size())));
                for (CardDef c : play) { p.hand.remove(c); g.addDiscard(c); }
                if (p.hand.size() < 10) g.drawCards(p, 10 - p.hand.size());
            }
            for (Player p : g.players) {
                if (p.hand.isEmpty()) continue;
                int n = 0;
                for (CardDef c : p.hand) if ("licangcao".equals(c.id)) n++;
                double share = n / (double) p.hand.size();
                if (share > worst) { worst = share; worstStep = step; }
            }
        }
        System.out.printf("最高米粮草占比 %.0f%%（第 %d 轮）%n", worst * 100, worstStep);
        for (Player p : g.players) {
            int n = 0;
            StringBuilder sb = new StringBuilder();
            for (CardDef c : p.hand) { if ("licangcao".equals(c.id)) n++; sb.append(c.name).append(' '); }
            System.out.println(p.name + " 手牌" + p.hand.size() + " 粮草" + n + " | " + sb);
        }
    }
}
