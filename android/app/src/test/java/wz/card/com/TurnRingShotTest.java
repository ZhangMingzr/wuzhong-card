package wz.card.com;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;

/** 出牌头像圈：开局 4 人，把回合轮到 1 号（AI），截图看圈画在谁头上 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w1424dp-h660dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TurnRingShotTest {
    static final int W = 2848, H = 1320;

    @Test
    public void shot() throws Exception {
        Intent i = new Intent(RuntimeEnvironment.getApplication(), GameActivity.class);
        i.putExtra("fresh", true);
        i.putExtra("num", 4);
        i.putExtra("mode", 0);
        GameActivity a = Robolectric.buildActivity(GameActivity.class, i).setup().get();
        ShadowLooper.idleMainLooper();

        Field gf = GameActivity.class.getDeclaredField("game");
        gf.setAccessible(true);
        Object game = gf.get(a);
        Field tf = game.getClass().getField("turnIdx");
        tf.setInt(game, 1);
        a.render();
        ShadowLooper.idleMainLooper();

        View content = a.getWindow().getDecorView();
        content.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, W, H);
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        content.draw(new Canvas(bmp));
        File dir = new File("/home/user/Doubao/chats/38449319190660098/ui-shots");
        dir.mkdirs();
        File f = new File(dir, "turn-ring.png");
        FileOutputStream out = new FileOutputStream(f);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
        System.out.println("SHOT=" + f.getAbsolutePath());
    }
}
