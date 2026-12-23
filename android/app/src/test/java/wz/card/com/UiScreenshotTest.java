package wz.card.com;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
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

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w1424dp-h660dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class UiScreenshotTest {
    static final int W = 2848, H = 1320;
    static File dir = new File("/home/user/Doubao/chats/38449319190660098/ui-shots");

    static void shotActivity(Activity a, String name) throws Exception {
        View content = a.getWindow().getDecorView();
        content.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, W, H);
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        content.draw(new Canvas(bmp));
        save(bmp, name);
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

    static void save(Bitmap bmp, String name) throws Exception {
        dir.mkdirs();
        File f = new File(dir, name);
        FileOutputStream out = new FileOutputStream(f);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
        System.out.println("SHOT=" + f.getAbsolutePath() + " " + bmp.getWidth() + "x" + bmp.getHeight());
    }

    @Test
    public void training() throws Exception {
        Intent i = new Intent(org.robolectric.RuntimeEnvironment.getApplication(), GameActivity.class);
        i.putExtra("fresh", true);
        i.putExtra("num", 2);
        i.putExtra("mode", 0);
        i.putExtra("open_train", true);
        GameActivity a = Robolectric.buildActivity(GameActivity.class, i).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotDialog(a, "training.png");
    }
    static android.widget.ScrollView findScroll(View v) {
        if (v instanceof android.widget.ScrollView) return (android.widget.ScrollView) v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.ScrollView r = findScroll(g.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    static void shotDialogScroll(Activity a, String name, int scrollY) throws Exception {
        Dialog d = ShadowDialog.getLatestDialog();
        if (d == null) throw new RuntimeException("no dialog");
        View decor = d.getWindow().getDecorView();
        decor.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, W, H);
        android.widget.ScrollView sv = findScroll(decor);
        if (sv != null) sv.scrollTo(0, scrollY);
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

    static void shotDialogBottom(Activity a, String name) throws Exception {
        Dialog d = ShadowDialog.getLatestDialog();
        if (d == null) throw new RuntimeException("no dialog");
        View decor = d.getWindow().getDecorView();
        decor.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, W, H);
        android.widget.ScrollView sv = findScroll(decor);
        if (sv != null) sv.scrollTo(0, 100000);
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

    @Test
    public void settings() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("showSettings");
        m.setAccessible(true);
        m.invoke(a);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotDialog(a, "settings.png");
    }

    @Test
    public void settingsBottom() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("showSettings");
        m.setAccessible(true);
        m.invoke(a);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotDialogBottom(a, "settings-bottom.png");
    }

    @Test
    public void settingsNotes() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("showSettings");
        m.setAccessible(true);
        m.invoke(a);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotDialogScroll(a, "settings-notes.png", 300);
    }

    @Test
    public void settingsLower() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("showSettings");
        m.setAccessible(true);
        m.invoke(a);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotDialogScroll(a, "settings-lower.png", 620);
    }

    @Test
    public void settingsPhotoAvatar() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        java.io.File f = AccountManager.avatarFile(a);
        java.io.File parent = f.getParentFile();
        if (parent != null) parent.mkdirs();
        Bitmap bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.drawColor(0xFF1E88E5);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(48, 48, 22, p);
        java.io.FileOutputStream out = new java.io.FileOutputStream(f);
        bmp.compress(Bitmap.CompressFormat.PNG, 95, out);
        out.close();
        AccountManager.prefs(a, MainActivity.PREFS).edit()
                .putBoolean("wz_avatar_img", true).apply();
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("showSettings");
        m.setAccessible(true);
        m.invoke(a);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotDialog(a, "settings-photo.png");
        // 还原，避免影响其它截图
        f.delete();
        AccountManager.prefs(a, MainActivity.PREFS).edit()
                .putBoolean("wz_avatar_img", false).apply();
    }

    @Test
    public void settingsPhotoLower() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        java.io.File f = AccountManager.avatarFile(a);
        java.io.File parent = f.getParentFile();
        if (parent != null) parent.mkdirs();
        Bitmap bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.drawColor(0xFF1E88E5);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(48, 48, 22, p);
        java.io.FileOutputStream out = new java.io.FileOutputStream(f);
        bmp.compress(Bitmap.CompressFormat.PNG, 95, out);
        out.close();
        AccountManager.prefs(a, MainActivity.PREFS).edit()
                .putBoolean("wz_avatar_img", true).apply();
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("showSettings");
        m.setAccessible(true);
        m.invoke(a);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotDialogScroll(a, "settings-photo-lower.png", 620);
        f.delete();
        AccountManager.prefs(a, MainActivity.PREFS).edit()
                .putBoolean("wz_avatar_img", false).apply();
    }

    @Test
    public void homePhotoAvatar() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        java.io.File f = AccountManager.avatarFile(a);
        java.io.File parent = f.getParentFile();
        if (parent != null) parent.mkdirs();
        Bitmap bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.drawColor(0xFF1E88E5);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(48, 48, 22, p);
        java.io.FileOutputStream out = new java.io.FileOutputStream(f);
        bmp.compress(Bitmap.CompressFormat.PNG, 95, out);
        out.close();
        AccountManager.prefs(a, MainActivity.PREFS).edit()
                .putBoolean("wz_avatar_img", true).apply();
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("fillAvatar");
        m.setAccessible(true);
        m.invoke(a);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotActivity(a, "home-photo.png");
        f.delete();
        AccountManager.prefs(a, MainActivity.PREFS).edit()
                .putBoolean("wz_avatar_img", false).apply();
    }

    @Test
    public void battle() throws Exception {
        Intent i = new Intent(org.robolectric.RuntimeEnvironment.getApplication(), GameActivity.class);
        i.putExtra("fresh", true);
        i.putExtra("num", 2);
        i.putExtra("mode", 0);
        GameActivity a = Robolectric.buildActivity(GameActivity.class, i).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotActivity(a, "battle.png");
    }

    @Test
    public void battleLogOff() throws Exception {
        AccountManager.prefs(org.robolectric.RuntimeEnvironment.getApplication(), "wz_prefs")
                .edit().putBoolean("wz_battle_log", false).apply();
        Intent i = new Intent(org.robolectric.RuntimeEnvironment.getApplication(), GameActivity.class);
        i.putExtra("fresh", true);
        i.putExtra("num", 2);
        i.putExtra("mode", 0);
        GameActivity a = Robolectric.buildActivity(GameActivity.class, i).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotActivity(a, "battle-no-log.png");
    }

    @Test
    public void battleLogOn() throws Exception {
        AccountManager.prefs(org.robolectric.RuntimeEnvironment.getApplication(), "wz_prefs")
                .edit().putBoolean("wz_battle_log", true).apply();
        Intent i = new Intent(org.robolectric.RuntimeEnvironment.getApplication(), GameActivity.class);
        i.putExtra("fresh", true);
        i.putExtra("num", 2);
        i.putExtra("mode", 0);
        GameActivity a = Robolectric.buildActivity(GameActivity.class, i).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotActivity(a, "battle-with-log.png");
        AccountManager.prefs(org.robolectric.RuntimeEnvironment.getApplication(), "wz_prefs")
                .edit().putBoolean("wz_battle_log", false).apply();
    }

    @Test
    public void battleAction() throws Exception {
        AccountManager.prefs(org.robolectric.RuntimeEnvironment.getApplication(), "wz_prefs")
                .edit().putBoolean("wz_battle_log", false).apply();
        Intent i = new Intent(org.robolectric.RuntimeEnvironment.getApplication(), GameActivity.class);
        i.putExtra("fresh", true);
        i.putExtra("num", 2);
        i.putExtra("mode", 0);
        GameActivity a = Robolectric.buildActivity(GameActivity.class, i).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        java.lang.reflect.Field gf = GameActivity.class.getDeclaredField("game");
        gf.setAccessible(true);
        Object game = gf.get(a);
        java.lang.reflect.Field pf = game.getClass().getField("players");
        java.util.List<?> players = (java.util.List<?>) pf.get(game);
        Object me = players.get(0);
        java.lang.reflect.Field hf = me.getClass().getField("hand");
        java.util.List<?> hand = (java.util.List<?>) hf.get(me);
        Object card = null;
        for (Object o : hand) {
            CardDef c = (CardDef) o;
            Skill sk = c.firstNonDef();
            if (sk != null && "attack".equals(sk.type)) { card = c; break; }
        }
        if (card != null) {
            // 先让战场完成一次布局，飘字 post 时才有 fxLayer 的真实宽高；否则测试里会飘到 (0,0)。
            android.view.View content = a.getWindow().getDecorView();
            content.measure(android.view.View.MeasureSpec.makeMeasureSpec(W, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(H, android.view.View.MeasureSpec.EXACTLY));
            content.layout(0, 0, W, H);
            org.robolectric.shadows.ShadowLooper.idleMainLooper();
            java.lang.reflect.Method m = GameActivity.class.getDeclaredMethod("showPlay",
                    me.getClass(), CardDef.class, boolean.class);
            m.setAccessible(true);
            m.invoke(a, me, card, false);
            org.robolectric.shadows.ShadowLooper.idleMainLooper();
        }
        shotActivity(a, "battle-action.png");
    }

    @Test
    public void modes() throws Exception {
        ModeActivity a = Robolectric.buildActivity(ModeActivity.class).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotActivity(a, "modes.png");
    }

    @Test
    public void numPick() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("showNumPick");
        m.setAccessible(true);
        m.invoke(a);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotDialog(a, "numpick.png");
    }

    @Test
    public void home() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotActivity(a, "home.png");
    }

    @Test
    public void activityGiftDialog() throws Exception {
        AccountManager.prefs(org.robolectric.RuntimeEnvironment.getApplication(), "wz_prefs")
                .edit().putBoolean("wz_gift_claimed", false).apply();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("openActivityGift");
        m.setAccessible(true);
        m.invoke(a);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotDialog(a, "activity-gift.png");
    }

    @Test
    public void activityGiftClaimedDialog() throws Exception {
        AccountManager.prefs(org.robolectric.RuntimeEnvironment.getApplication(), "wz_prefs")
                .edit().putBoolean("wz_gift_claimed", true).apply();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("openActivityGift");
        m.setAccessible(true);
        m.invoke(a);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotDialog(a, "activity-gift-claimed.png");
    }

    @Test
    public void pauseMenu() throws Exception {
        Intent i = new Intent(org.robolectric.RuntimeEnvironment.getApplication(), GameActivity.class);
        i.putExtra("fresh", true);
        i.putExtra("num", 2);
        i.putExtra("mode", 0);
        GameActivity a = Robolectric.buildActivity(GameActivity.class, i).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        java.lang.reflect.Method m = GameActivity.class.getDeclaredMethod("showPauseMenu");
        m.setAccessible(true);
        m.invoke(a);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotDialog(a, "pause.png");
    }

    @Test
    public void codex502Resource() {
        android.content.Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        int bad = ctx.getResources().getIdentifier("502jiaoshui", "drawable", ctx.getPackageName());
        int good = ctx.getResources().getIdentifier("n502jiaoshui", "drawable", ctx.getPackageName());
        org.junit.Assert.assertEquals("数字开头的资源名应解析失败（因此需要 n 前缀映射）", 0, bad);
        org.junit.Assert.assertTrue("n502jiaoshui 贴图应存在", good != 0);
    }

    @Test
    public void codex502Detail() throws Exception {
        CodexActivity a = Robolectric.buildActivity(CodexActivity.class).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        CardDef d = CardLibrary.byId("502jiaoshui");
        java.lang.reflect.Method m = CodexActivity.class.getDeclaredMethod("showDetail", CardDef.class);
        m.setAccessible(true);
        m.invoke(a, d);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        shotDialog(a, "codex-502.png");
    }

}
