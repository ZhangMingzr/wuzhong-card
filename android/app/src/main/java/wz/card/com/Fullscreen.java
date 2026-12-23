package wz.card.com;

import android.app.Activity;
import android.app.Dialog;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

/**
 * 全屏：隐藏状态栏和导航栏，让画面真正铺满整块屏幕。
 * 一并处理了刘海/挖孔屏横屏时左侧被塞黑边的问题（cutout 铺到短边外）。
 * 想临时呼出系统栏，从屏幕边缘滑一下即可，松手后自动收回。
 */
public final class Fullscreen {

    private Fullscreen() {}

    public static void apply(Activity act) {
        if (act == null) return;
        try {
            apply(act, act.getWindow(), true);
        } catch (Throwable ignored) {}
    }

    /** 弹窗（Dialog 有独立 Window，不处理的话会把状态栏放出来） */
    public static void applyDialog(Activity act, Dialog dlg) {
        if (act == null || dlg == null) return;
        try {
            apply(act, dlg.getWindow(), false);
        } catch (Throwable ignored) {}
    }

    private static void apply(final Activity act, final Window w, boolean watchFocus) {
        if (w == null) return;

        w.setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);

        // 刘海/挖孔：允许内容延伸到短边，横屏时左侧不再留黑条
        WindowManager.LayoutParams lp = w.getAttributes();
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            if (Build.VERSION.SDK_INT >= 30) {
                lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            }
        }
        if (Build.VERSION.SDK_INT < 30) {
            lp.flags |= WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        }
        w.setAttributes(lp);

        final View decor = w.getDecorView();
        decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);

        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
            final android.view.WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                c.hide(android.view.WindowInsets.Type.statusBars()
                        | android.view.WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(
                        android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        }

        // 系统栏被滑出来后自动再收回
        decor.setOnSystemUiVisibilityChangeListener(new View.OnSystemUiVisibilityChangeListener() {
            public void onSystemUiVisibilityChange(int visibility) {
                if ((visibility & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0) {
                    decor.postDelayed(new Runnable() {
                        public void run() {
                            apply(act, w, false);
                        }
                    }, 1200);
                }
            }
        });

        // 弹窗关闭 / 返回页面时重新铺满
        if (watchFocus) {
            decor.post(new Runnable() {
                public void run() {
                    apply(act, w, false);
                }
            });
            w.getDecorView().setOnApplyWindowInsetsListener(null);
        }
    }
}
