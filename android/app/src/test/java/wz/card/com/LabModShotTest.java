package wz.card.com;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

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

/** 实验室截图：玩法规则页 / 底图音效页 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w430dp-h1000dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LabModShotTest {
    static final int W = 860, H = 2000;
    static File dir = new File("/home/user/Doubao/chats/38449319190660098/ui-shots");

    static void shot(Activity a, String name) throws Exception {
        View content = a.getWindow().getDecorView();
        content.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, W, H);
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        content.draw(new Canvas(bmp));
        dir.mkdirs();
        File f = new File(dir, name);
        FileOutputStream out = new FileOutputStream(f);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
        System.out.println("SHOT=" + f.getAbsolutePath());
    }

    @Test
    public void rulesPage() throws Exception {
        LabActivity a = Robolectric.buildActivity(LabActivity.class).setup().get();
        Mods.Pack p = Mods.newPack(a, "我的整合包");
        p.startHp = 20;
        p.handBonus = 3;
        p.startHand = 12;
        p.noStore = true;
        Field f = LabActivity.class.getDeclaredField("curPackId");
        f.setAccessible(true);
        f.set(a, p.id);
        Method m = LabActivity.class.getDeclaredMethod("showRules", Mods.Pack.class);
        m.setAccessible(true);
        m.invoke(a, p);
        shot(a, "lab-rules.png");
    }

    @Test
    public void modeEditor() throws Exception {
        LabActivity a = Robolectric.buildActivity(LabActivity.class).setup().get();
        Mods.Mode m = Mods.newMode(a, "六人血战");
        m.players = 6;
        m.hp = 20;
        m.handCap = 12;
        m.startHand = 10;
        m.drainEvery = 3;
        m.drainHp = 1;
        m.noStore = true;
        Mods.saveModes(a);
        Mods.setCurrentMode(a, m);
        Method mth = LabActivity.class.getDeclaredMethod("showModeEdit", Mods.Mode.class);
        mth.setAccessible(true);
        mth.invoke(a, m);
        shot(a, "lab-mode-edit.png");
    }

    @Test
    public void modesListSwitch() throws Exception {
        LabActivity a = Robolectric.buildActivity(LabActivity.class).setup().get();
        for (Mods.Mode x : new java.util.ArrayList<Mods.Mode>(Mods.modes(a))) Mods.deleteMode(a, x);
        Mods.Mode m = Mods.newMode(a, "六人血战");
        m.players = 6;
        m.hp = 20;
        m.visible = true;
        Mods.Mode m2 = Mods.newMode(a, "三人快打");
        m2.players = 3;
        m2.hp = 10;
        m2.visible = true;
        Mods.Mode m3 = Mods.newMode(a, "极寒大乱斗");
        m3.players = 4;
        m3.hp = 15;
        m3.visible = false;
        Mods.saveModes(a);
        Mods.setCurrentMode(a, m);
        Method mth = LabActivity.class.getDeclaredMethod("showModes");
        mth.setAccessible(true);
        mth.invoke(a);
        shot(a, "lab-modes-switch.png");
    }

    @Test
    public void packsPageSwitch() throws Exception {
        LabActivity a = Robolectric.buildActivity(LabActivity.class).setup().get();
        Mods.Pack p = Mods.newPack(a, "清洁系列加强版");
        p.enabled = true;
        Mods.save(a);
        Mods.Mode m = Mods.newMode(a, "六人血战");
        Mods.saveModes(a);
        Mods.setCurrentMode(a, m);
        shot(a, "lab-entry-switch.png");
    }
}
