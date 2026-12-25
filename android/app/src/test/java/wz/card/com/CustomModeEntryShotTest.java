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

/** 自定义模式入口截图：每个模式各自开关，开着的各自在主菜单占一格 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w1424dp-h660dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CustomModeEntryShotTest {
    static final int W = 2848, H = 1320;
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

    private void seed(android.content.Context c) {
        Mods.appCtx = c;
        for (Mods.Mode m : new java.util.ArrayList<Mods.Mode>(Mods.modes(c))) Mods.deleteMode(c, m);
        Mods.Mode a = Mods.newMode(c, "六人血战");
        a.players = 6; a.hp = 20; a.handCap = 12; a.visible = true;
        Mods.Mode b = Mods.newMode(c, "三人快打");
        b.players = 3; b.hp = 10; b.handCap = 8; b.visible = true;
        Mods.Mode d = Mods.newMode(c, "极寒大乱斗");
        d.players = 4; d.hp = 15; d.visible = false;
        Mods.saveModes(c);
        Mods.setCurrentMode(c, a);
    }

    @Test
    public void mainMenuTabs() throws Exception {
        seed(org.robolectric.RuntimeEnvironment.getApplication());
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shot(a, "menu-custom-tabs.png");
    }

    @Test
    public void modePageCards() throws Exception {
        seed(org.robolectric.RuntimeEnvironment.getApplication());
        ModeActivity a = Robolectric.buildActivity(ModeActivity.class).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shot(a, "mode-page-custom.png");
    }

    private int tabCount(MainActivity a) throws Exception {
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("tabViews");
        f.setAccessible(true);
        return ((java.util.List) f.get(a)).size();
    }

    @Test
    public void tabsDisappearWhenOff() throws Exception {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        seed(c);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        int before = tabCount(a);
        System.out.println("TABS_BEFORE=" + before);
        for (Mods.Mode m : Mods.modes(c)) m.visible = false;
        Mods.saveModes(c);
        a.onResume();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        int after = tabCount(a);
        System.out.println("TABS_AFTER=" + after);
        shot(a, "menu-tabs-off.png");
        org.junit.Assert.assertEquals("开着两个模式时应有 11 格（9 固定 + 2 自定义）", 11, before);
        org.junit.Assert.assertEquals("全部关掉后应剩 9 格（9 固定）", 9, after);
    }
}
