package wz.card.com;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.FrameLayout;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.FileOutputStream;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w1424dp-h660dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreenshotProbeTest {
    @Test
    public void probe() throws Exception {
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        FrameLayout root = new FrameLayout(a);
        root.setBackgroundColor(0xFF070B12);
        android.widget.TextView t = UiKit.primary(a, "深色按钮 TEST");
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(600, 120);
        lp.leftMargin = 200; lp.topMargin = 200;
        root.addView(t, lp);
        root.measure(View.MeasureSpec.makeMeasureSpec(2848, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1320, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 2848, 1320);
        Bitmap bmp = Bitmap.createBitmap(2848, 1320, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        root.draw(c);
        java.io.File dir = new java.io.File("/home/user/Doubao/chats/38449319190660098/ui-shots");
        dir.mkdirs();
        FileOutputStream out = new FileOutputStream(new java.io.File(dir, "probe.png"));
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
        System.out.println("SHOT=" + new java.io.File(dir, "probe.png").getAbsolutePath() + " " + bmp.getWidth() + "x" + bmp.getHeight());
    }
}
