package wz.card.com;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.GridView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** 卖牌页：数量行「最大」按钮的排版，以及卖完牌网格不回顶部 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w851dp-h393dp-land-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MarketSellShotTest {
    static final int W = 2340, H = 1080;
    static File dir = new File("/home/user/Doubao/chats/38449319190660098/ui-shots");

    static void shot(Activity a, String name) throws Exception {
        View content = a.getWindow().getDecorView();
        content.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, W, H);
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        content.draw(new Canvas(bmp));
        dir.mkdirs();
        FileOutputStream out = new FileOutputStream(new File(dir, name));
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
        System.out.println("SHOT=" + new File(dir, name).getAbsolutePath());
    }

    /** 右侧详情滚到底，让数量行露出来 */
    static void scrollDetailToBottom(Activity a) throws Exception {
        android.widget.LinearLayout d = (android.widget.LinearLayout) get(a, "detail");
        android.view.ViewParent p = d.getParent();
        if (p instanceof android.widget.ScrollView) {
            android.widget.ScrollView sv = (android.widget.ScrollView) p;
            sv.scrollTo(0, 4000);
            System.out.println("详情高=" + d.getHeight() + " 视口高=" + sv.getHeight()
                    + " 滚到=" + sv.getScrollY());
        }
    }

    static Object get(Object o, String f) throws Exception {
        Field fl = o.getClass().getDeclaredField(f);
        fl.setAccessible(true);
        return fl.get(o);
    }

    static void set(Object o, String f, Object v) throws Exception {
        Field fl = o.getClass().getDeclaredField(f);
        fl.setAccessible(true);
        fl.set(o, v);
    }

    @Test
    public void sellPage() throws Exception {
        Context c = org.robolectric.RuntimeEnvironment.getApplication();
        java.util.List<CardDef> all = java.util.Arrays.asList(CardLibrary.ALL);
        int added = 0;
        for (CardDef d : all) {
            if (d == null || d.virtual || d.qinOnly || d.sgOnly) continue;
            Store.addCard(c, d);
            Store.addCard(c, d);
            Store.addCard(c, d);
            if (++added >= 40) break;
        }

        MarketActivity a = Robolectric.buildActivity(MarketActivity.class).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        set(a, "tab", 1);
        Method rf = MarketActivity.class.getDeclaredMethod("refreshAll");
        rf.setAccessible(true);
        rf.invoke(a);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();

        GridView g = (GridView) get(a, "grid");
        java.util.List<CardDef> vl = (java.util.List<CardDef>) get(a, "viewList");
        System.out.println("卖牌列表=" + vl.size());
        if (vl.isEmpty()) return;

        // 选一张 3 张的牌，看「最大」按钮填不填满
        set(a, "sel", vl.get(0));
        rf.invoke(a);
        Method mq = MarketActivity.class.getDeclaredMethod("maxQty", int.class, boolean.class);
        mq.setAccessible(true);
        int mx = (Integer) mq.invoke(a, Store.sellPrice(vl.get(0)), false);
        System.out.println("最大可卖=" + mx + " 持有=" + Store.countOf(c, vl.get(0).id));
        scrollDetailToBottom(a);
        shot(a, "market-sell-max.png");

        // 滚到中段再卖光一张靠后的牌
        g.setSelection(15);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        g.measure(View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.AT_MOST));
        g.layout(0, 0, 1200, 900);
        int before = g.getFirstVisiblePosition();
        CardDef sold = vl.get(Math.min(20, vl.size() - 1));
        int idx = vl.indexOf(sold);
        set(a, "sel", sold);
        set(a, "qty", Store.countOf(c, sold.id));
        Method ds = MarketActivity.class.getDeclaredMethod("doSell", CardDef.class);
        ds.setAccessible(true);
        ds.invoke(a, sold);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        a.getWindow().getDecorView().measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        a.getWindow().getDecorView().layout(0, 0, W, H);
        int after = g.getFirstVisiblePosition();
        Object sel = get(a, "sel");
        System.out.println("卖 " + sold.name + "（第 " + idx + " 格）持有清零="
                + (Store.countOf(c, sold.id) == 0));
        System.out.println("网格首个可见 before=" + before + " after=" + after);
        System.out.println("选中=" + (sel == null ? "null" : ((CardDef) sel).name));
        shot(a, "market-sell-after.png");
    }
}