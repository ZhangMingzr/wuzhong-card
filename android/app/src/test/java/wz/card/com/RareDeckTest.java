package wz.card.com;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** 稀有牌堆回归：稀有牌在牌堆里只放 1 张，普通牌 2 张。 */
public class RareDeckTest {

    private int count(Game g, String id) {
        int n = 0;
        for (CardDef c : g.deck) if (c != null && id.equals(c.id)) n++;
        return n;
    }

    @Test
    public void cileiIsRareSingleCopy() {
        Game g = new Game();
        g.mode = 0;
        g.buildDeck();
        assertEquals("刺雷是稀有牌，牌堆只放 1 张", 1, count(g, "cilei"));
    }

    @Test
    public void normalCardHasTwoCopies() {
        Game g = new Game();
        g.mode = 0;
        g.buildDeck();
        // 桌角战斧是普通牌，应放 2 张
        assertEquals(2, count(g, "zhuojiaozhanfu"));
    }

    @Test
    public void volleyBallMergedIntoPaiwangqiu() {
        // 排球事件牌与排王球合并为同一张牌：旧的独立事件牌 paiqiu 已不存在，排王球正常进牌堆
        assertEquals("独立排球事件牌已合并", null, CardLibrary.byId("paiqiu"));
        Game g = new Game();
        g.mode = 3;
        g.buildDeck();
        assertTrue("排王球进牌堆", count(g, "paiwangqiu") > 0);
    }

    @Test
    public void chaosDeckOnlyFourCards() {
        Game g = new Game();
        g.mode = 4;
        g.buildDeck();
        for (CardDef c : g.deck) {
            assertTrue("狂轰乱炸牌库只含四种牌：" + c.id, Game.CHAOS_CARDS.contains(c.id));
        }
        assertEquals("木凳子进牌堆", true, count(g, "mudengzi") > 0);
        assertEquals("铁架子不进牌堆（整局仅开局2张）", 0, count(g, "tiejiazi"));
        assertEquals("掉色垫子进牌堆", true, count(g, "diaosedianzi") > 0);
        assertEquals("桌上凳子进牌堆", true, count(g, "zhuozishangdengzi") > 0);
    }
}
