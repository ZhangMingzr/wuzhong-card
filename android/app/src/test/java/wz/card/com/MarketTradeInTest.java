package wz.card.com;

import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static org.junit.Assert.*;

/** 超级棉手套：五中币买不到，只能用 1 个团刊换，卖出 95 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w1424dp-h660dp-land-xhdpi")
public class MarketTradeInTest {

    private static Object get(Object o, String f) throws Exception {
        Field fd = MarketActivity.class.getDeclaredField(f);
        fd.setAccessible(true);
        return fd.get(o);
    }

    private static void set(Object o, String f, Object v) throws Exception {
        Field fd = MarketActivity.class.getDeclaredField(f);
        fd.setAccessible(true);
        fd.set(o, v);
    }

    private MarketActivity openBuy() throws Exception {
        MarketActivity a = Robolectric.buildActivity(MarketActivity.class).setup().get();
        set(a, "tab", 0);
        Method refresh = MarketActivity.class.getDeclaredMethod("refreshAll");
        refresh.setAccessible(true);
        refresh.invoke(a);
        return a;
    }

    @Test
    public void priceRules() {
        CardDef d = Store.byId("chaojimianshoutao");
        assertNotNull(d);
        assertEquals("卖出固定 95", 95, Store.sellPrice(d));
        assertEquals("换一张要 1 个团刊", 1, Store.tradeInNeed(d));
        assertEquals("拿团刊换", "tuankan", Store.tradeInCardId(d));
        // 别的牌不受影响
        CardDef other = Store.byId("mianshoutao");
        assertEquals(0, Store.tradeInNeed(other));
        assertEquals("三星 25 一张，照旧", 25, Store.sellPrice(other));
    }

    @Test
    public void buyWithCoinsIsRefusedWhenNoTuankan() throws Exception {
        MarketActivity a = openBuy();
        CardDef d = Store.byId("chaojimianshoutao");
        Store.addCoins(a, 5000);
        int coins = Store.coins(a);
        int own = Store.countOf(a, d.id);

        Method doBuy = MarketActivity.class.getDeclaredMethod("doBuy", CardDef.class);
        doBuy.setAccessible(true);
        doBuy.invoke(a, d);

        assertEquals("没团刊就换不到", own, Store.countOf(a, d.id));
        assertEquals("五中币一分不花", coins, Store.coins(a));
    }

    @Test
    public void exchangeOneTuankanForOneGlove() throws Exception {
        MarketActivity a = openBuy();
        CardDef glove = Store.byId("chaojimianshoutao");
        CardDef tk = Store.byId("tuankan");
        Store.addCard(a, tk);
        Store.addCard(a, tk);
        Store.addCoins(a, 5000);
        int coins = Store.coins(a);

        Method doBuy = MarketActivity.class.getDeclaredMethod("doBuy", CardDef.class);
        doBuy.setAccessible(true);
        doBuy.invoke(a, glove);

        assertEquals("换到 1 张", 1, Store.countOf(a, glove.id));
        assertEquals("团刊少 1 张", 1, Store.countOf(a, tk.id));
        assertEquals("不花五中币", coins, Store.coins(a));

        // 再换一张，团刊用完
        doBuy.invoke(a, glove);
        assertEquals(2, Store.countOf(a, glove.id));
        assertEquals(0, Store.countOf(a, tk.id));

        // 团刊没了就换不动
        doBuy.invoke(a, glove);
        assertEquals("没团刊不再加", 2, Store.countOf(a, glove.id));
        assertEquals(coins, Store.coins(a));
    }

    @Test
    public void detailShowsTradeInInsteadOfPrice() throws Exception {
        MarketActivity a = openBuy();
        CardDef glove = Store.byId("chaojimianshoutao");
        set(a, "sel", glove);
        Method bd = MarketActivity.class.getDeclaredMethod("buildDetail");
        bd.setAccessible(true);
        bd.invoke(a);
        assertEquals("详情进入团刊兑换模式", 1, (int) (Integer) get(a, "qtyTradeIn"));

        // 有团刊时按钮文案是「兑换 · N 团刊」
        Store.addCard(a, Store.byId("tuankan"));
        bd.invoke(a);
        android.widget.LinearLayout detail = (android.widget.LinearLayout) get(a, "detail");
        String all = collect(detail);
        System.out.println("DETAIL=" + all);
        assertTrue(all.contains("团刊"));
        assertTrue("五中币买不到要写明", all.contains("五中币买不到"));
    }

    private static String collect(View v) {
        StringBuilder sb = new StringBuilder();
        if (v instanceof android.widget.TextView) sb.append(((android.widget.TextView) v).getText()).append(" | ");
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) sb.append(collect(g.getChildAt(i)));
        }
        return sb.toString();
    }
}