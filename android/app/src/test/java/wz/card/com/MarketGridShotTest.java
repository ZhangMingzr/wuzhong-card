package wz.card.com;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.ScrollView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** 市场网格改成自管 ScrollView 后，出图看一眼排版有没有崩 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w1424dp-h660dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MarketGridShotTest {
    static final int W = 2848, H = 1320;
    static File dir = new File("/home/user/Doubao/chats/38449319190660098/ui-shots");

    static void shot(Activity a, String name) throws Exception {
        View content = a.getWindow().getDecorView();
        content.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, W, H);
        ShadowLooper.idleMainLooper();
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        content.draw(new Canvas(bmp));
        dir.mkdirs();
        FileOutputStream out = new FileOutputStream(new File(dir, name));
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
        System.out.println("SHOT=" + new File(dir, name).getAbsolutePath());
    }

    private MarketActivity open(int tab) throws Exception {
        MarketActivity a = Robolectric.buildActivity(MarketActivity.class).setup().get();
        for (CardDef d : CardLibrary.ALL) {
            if (d == null || d.virtual || d.qinOnly || d.sgOnly) continue;
            Store.addCard(a, d);
            Store.addCard(a, d);
            if (Store.countOf(a, d.id) >= 60) break;
        }
        Field f = MarketActivity.class.getDeclaredField("tab");
        f.setAccessible(true);
        f.setInt(a, tab);
        Method refresh = MarketActivity.class.getDeclaredMethod("refreshAll");
        refresh.setAccessible(true);
        refresh.invoke(a);
        shot(a, "market-tab" + tab + ".png");
        return a;
    }

    @Test
    public void shots() throws Exception {
        open(0);
        MarketActivity sell = open(1);
        Field f = MarketActivity.class.getDeclaredField("gridScroll");
        f.setAccessible(true);
        ScrollView sv = (ScrollView) f.get(sell);
        Field fr = MarketActivity.class.getDeclaredField("gridRows");
        fr.setAccessible(true);
        android.widget.LinearLayout rows = (android.widget.LinearLayout) fr.get(sell);
        System.out.println("ROWW=" + rows.getWidth() + " firstRowW=" + rows.getChildAt(0).getWidth()
                + " cellW=" + ((android.view.ViewGroup) rows.getChildAt(0)).getChildAt(0).getWidth()
                + " cellH=" + ((android.view.ViewGroup) rows.getChildAt(0)).getChildAt(0).getHeight());
        sv.scrollTo(0, 900);
        shot(sell, "market-tab1-scrolled.png");
    }
}