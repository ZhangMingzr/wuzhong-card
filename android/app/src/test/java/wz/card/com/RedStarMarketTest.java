package wz.card.com;

import org.junit.Test;
import static org.junit.Assert.*;

/** 红星超稀有牌：铲车、城南老虎进市场，一颗星 150 五中币。 */
public class RedStarMarketTest {

    @Test
    public void redStarCardsPricedByStar() {
        CardDef truck = CardLibrary.byId("chanchehong");
        CardDef tiger = CardLibrary.byId("chengnanlaohu");
        assertNotNull("铲车要在牌库", truck);
        assertNotNull("城南老虎要在牌库", tiger);
        assertTrue(truck.redStar);
        assertTrue(tiger.redStar);

        assertEquals("铲车 5 星 × 150 = 750", 750, Store.marketPrice(truck));
        assertEquals("城南老虎 4 星 × 150 = 600", 600, Store.marketPrice(tiger));
        assertEquals("卖价按市场价折 5", 745, Store.sellPrice(truck));
        assertEquals("卖价按市场价折 5", 595, Store.sellPrice(tiger));
    }

    @Test
    public void normalCardsKeepOldPrice() {
        CardDef rod = CardLibrary.byId("diaopingchi");
        assertEquals("普通 4 星牌还是 40", 40, Store.marketPrice(rod));
    }
}