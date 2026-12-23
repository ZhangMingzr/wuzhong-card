package wz.card.com;

import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import static org.junit.Assert.*;

/**
 * 市场网格（现在是自管 ScrollView，不再用 GridView）：
 * 点一张牌、卖一张、卖光，滚动位置一律不许动。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w1424dp-h660dp-land-xhdpi")
public class MarketScrollTest {
    static final int W = 2848, H = 1320;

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

    private static void layout(MarketActivity a) {
        View d = a.getWindow().getDecorView();
        d.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        d.layout(0, 0, W, H);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    private MarketActivity openSellTab() throws Exception {
        MarketActivity a = Robolectric.buildActivity(MarketActivity.class).setup().get();
        for (CardDef d : CardLibrary.ALL) {
            if (d == null || d.virtual || d.qinOnly || d.sgOnly) continue;
            Store.addCard(a, d);
            if (Store.countOf(a, d.id) >= 60) break;
        }
        set(a, "tab", 1);
        Method refresh = MarketActivity.class.getDeclaredMethod("refreshAll");
        refresh.setAccessible(true);
        refresh.invoke(a);
        layout(a);
        return a;
    }

    /** 把网格滚到指定位置，返回实际滚动值 */
    private static int scrollTo(MarketActivity a, int y) throws Exception {
        ScrollView sv = (ScrollView) get(a, "gridScroll");
        sv.scrollTo(0, y);
        layout(a);
        return sv.getScrollY();
    }

    @Test
    public void sellOneKeepsScroll() throws Exception {
        MarketActivity a = openSellTab();
        ScrollView sv = (ScrollView) get(a, "gridScroll");
        List view = (List) get(a, "viewList");
        int before = scrollTo(a, 900);
        assertTrue("先得真的滚下去，不然这个用例没意义", before > 300);

        CardDef sell = (CardDef) view.get(Math.min(20, view.size() - 1));
        Method doSell = MarketActivity.class.getDeclaredMethod("doSell", CardDef.class);
        doSell.setAccessible(true);
        doSell.invoke(a, sell);
        layout(a);
        layout(a);

        System.out.println("ONE before=" + before + " after=" + sv.getScrollY()
                + " sold=" + sell.name + " left=" + Store.countOf(a, sell.id));
        assertEquals("卖一张后滚动位置不许变", before, sv.getScrollY());
        assertEquals("卖空的那张要从列表消失", 0, Store.countOf(a, sell.id));
    }

    @Test
    public void sellAllKeepsScroll() throws Exception {
        MarketActivity a = openSellTab();
        ScrollView sv = (ScrollView) get(a, "gridScroll");
        List view = (List) get(a, "viewList");
        int before = scrollTo(a, 700);
        int rowsBefore = view.size();

        Method doSell = MarketActivity.class.getDeclaredMethod("doSell", CardDef.class);
        doSell.setAccessible(true);
        // 只卖滚动位置后面的牌：前面的牌一张不少，位置就该一动不动
        int sold = 0;
        for (int i = 40; i < view.size(); i++) {
            CardDef d = (CardDef) view.get(i);
            if (Store.countOf(a, d.id) <= 0) continue;
            doSell.invoke(a, d);
            sold++;
            if (sold % 5 == 0) {
                layout(a);
                assertEquals("卖到第 " + sold + " 张时位置跳了", before, sv.getScrollY());
            }
        }
        layout(a);
        List after = (List) get(a, "viewList");
        System.out.println("ALL before=" + before + " after=" + sv.getScrollY()
                + " sold=" + sold + " rows " + rowsBefore + "->" + after.size());
        assertTrue("确实卖掉了一批", sold > 0);
        assertTrue("卖空的牌全消失", after.size() < rowsBefore);
        assertEquals("卖牌后不许回顶", before, sv.getScrollY());
    }

    /** 只是点一张牌（不卖），网格也不能回弹到最顶 */
    @Test
    public void tapCardKeepsScroll() throws Exception {
        MarketActivity a = openSellTab();
        ScrollView sv = (ScrollView) get(a, "gridScroll");
        List view = (List) get(a, "viewList");
        Object cells = get(a, "cellViews");
        int before = scrollTo(a, 800);
        int pos = 20;
        View cell = ((java.util.ArrayList<View>) cells).get(pos);
        cell.performClick();
        layout(a);
        layout(a);
        System.out.println("TAP before=" + before + " after=" + sv.getScrollY()
                + " pos=" + pos + " sel=" + ((CardDef) get(a, "sel")).name);
        assertEquals("点牌后不许回顶", before, sv.getScrollY());
        assertSame("点的就是这张", view.get(pos), get(a, "sel"));
    }
}