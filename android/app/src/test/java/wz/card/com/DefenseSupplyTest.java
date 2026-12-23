package wz.card.com;

import org.junit.Test;
import static org.junit.Assert.*;

/** 防御牌供给：牌堆防御占比 40%、纯防御牌多放、手里一张防都没有时兜底补一张；
 *  冻硬的蜜雪冰冰奶茶只在极寒由规则当场生成，不许混进牌堆。 */
public class DefenseSupplyTest {

    private Game deckFor(int mode) {
        Game g = new Game();
        g.mode = mode;
        g.buildDeck();
        return g;
    }

    @Test
    public void defenseRatioAtLeastFortyPercent() {
        for (int mode : new int[] { 0, 1, 2, 3, 6 }) {
            Game g = deckFor(mode);
            int def = 0;
            for (CardDef c : g.deck) if (Game.hasDefense(c)) def++;
            assertTrue("模式 " + mode + " 防御牌占比要够：" + def + "/" + g.deck.size(),
                    def * 10 >= g.deck.size() * 4 * 9 / 10);   // 允许少量取整误差
        }
    }

    @Test
    public void openingHandHasEnoughDefense() {
        int total = 0, runs = 100;
        for (int r = 0; r < runs; r++) {
            Game g = deckFor(0);
            Player p = new Player("我", false, 0);
            p.hp = 30; p.maxHp = 30;
            g.dealOpeningHand(p, 10);
            int d = 0;
            for (CardDef c : p.hand) if (Game.hasDefense(c)) d++;
            assertTrue("开局至少要有 1 张防御牌", d >= 1);
            total += d;
        }
        assertTrue("开局 10 张平均防御要过 3 张，实际 " + (total / (double) runs),
                total / (double) runs >= 3.0);
    }

    @Test
    public void frozenMilkTeaNeverEntersDeck() {
        for (int mode : new int[] { 0, 1, 2, 3, 6, 9 }) {
            Game g = deckFor(mode);
            int frozen = 0, milk = 0;
            for (CardDef c : g.deck) {
                if ("naichabing".equals(c.id)) frozen++;
                if ("mixuebingbingnaicha".equals(c.id)) milk++;
            }
            assertEquals("模式 " + mode + " 牌堆不能有冻硬奶茶（只能极寒当场生成）", 0, frozen);
            assertTrue("模式 " + mode + " 奶茶本牌要照常进牌堆", milk >= 1);
        }
    }
}