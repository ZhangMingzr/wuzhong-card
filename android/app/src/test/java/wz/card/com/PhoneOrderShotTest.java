package wz.card.com;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.Window;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/** 手机点外卖选牌界面截图：整副牌摊开 + 搜索 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w360dp-h800dp-port-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PhoneOrderShotTest {
    static final int W = 1080, H = 2400;
    static File dir = new File("/home/user/Doubao/chats/38449319190660098/ui-shots");

    static void save(Bitmap bmp, String name) throws Exception {
        dir.mkdirs();
        FileOutputStream out = new FileOutputStream(new File(dir, name));
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
        System.out.println("SHOT=" + new File(dir, name).getAbsolutePath());
    }

    static void shotDialog(Activity a, String name) throws Exception {
        Dialog d = ShadowDialog.getLatestDialog();
        if (d == null) throw new RuntimeException("no dialog");
        Window win = d.getWindow();
        View decor = win.getDecorView();
        decor.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, W, H);
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        View activityRoot = a.getWindow().getDecorView();
        activityRoot.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        activityRoot.layout(0, 0, W, H);
        activityRoot.draw(c);
        decor.draw(c);
        save(bmp, name);
    }

    static android.widget.EditText findSearch(View v) {
        if (v instanceof android.widget.EditText) return (android.widget.EditText) v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.EditText e = findSearch(g.getChildAt(i));
                if (e != null) return e;
            }
        }
        return null;
    }

    private GameActivity openGame() {
        android.content.Intent i = new android.content.Intent(
                org.robolectric.RuntimeEnvironment.getApplication(), GameActivity.class);
        i.putExtra("fresh", true);
        i.putExtra("num", 2);
        i.putExtra("mode", 0);
        GameActivity a = Robolectric.buildActivity(GameActivity.class, i).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        return a;
    }

    private void invokePicker(GameActivity a) throws Exception {
        List<CardDef> pool = new ArrayList<CardDef>();
        for (CardDef d : CardLibrary.ALL) {
            if (d == null || d.virtual) continue;
            pool.add(d);
        }
        java.lang.reflect.Method m = GameActivity.class.getDeclaredMethod(
                "pickPhoneOrder", List.class, GameEngine.PhoneOrderCallback.class);
        m.setAccessible(true);
        m.invoke(a, pool, new GameEngine.PhoneOrderCallback() {
            public void picked(CardDef card) { }
            public void canceled() { }
        });
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
    }

    @Test
    public void phoneOrderGrid() throws Exception {
        GameActivity a = openGame();
        invokePicker(a);
        shotDialog(a, "phone-order.png");
    }

    @Test
    public void phoneOrderSearch() throws Exception {
        GameActivity a = openGame();
        invokePicker(a);
        Dialog d = ShadowDialog.getLatestDialog();
        android.widget.EditText e = findSearch(d.getWindow().getDecorView());
        if (e == null) throw new RuntimeException("no search box");
        e.setText("奶");
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotDialog(a, "phone-order-search.png");
    }
}