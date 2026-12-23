package wz.card.com;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;

/** 更新公告弹窗出图：确认条数、文案、排版没崩 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w1424dp-h660dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class NoticeShotTest {
    static final int W = 2848, H = 1320;
    static File dir = new File("/home/user/Doubao/chats/38449319190660098/ui-shots");

    @Test
    public void shotNotice() throws Exception {
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        a.getSharedPreferences("wz_notice", Activity.MODE_PRIVATE).edit().clear().commit();
        UpdateNotice.showIfNeeded(a);
        ShadowLooper.idleMainLooper();
        Dialog d = ShadowDialog.getLatestDialog();
        System.out.println("DIALOG=" + (d != null ? d.getClass().getName() : "null"));
        if (d == null) return;
        View content = d.getWindow().getDecorView();
        content.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, W, H);
        ShadowLooper.idleMainLooper();
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        content.draw(new Canvas(bmp));
        dir.mkdirs();
        File f = new File(dir, "update-notice-2.1.4.png");
        FileOutputStream out = new FileOutputStream(f);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
        System.out.println("SHOT=" + f.getAbsolutePath());
        countText(content, "");
    }

    static void countText(View v, String pad) {
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && t.length() > 0) System.out.println("TXT " + t.toString().replace('\n', ' '));
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) countText(g.getChildAt(i), pad + " ");
        }
    }
}
