package wz.card.com;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

/**
 * 主菜单循环 BGM 全局单例：主菜单体系各页面（市场/个人中心/图鉴/大厅等）共享续播，
 * 进对局交给对局 BGM，切到后台自动暂停，回前台续播。开关：wz_menu_music，默认开。
 *
 * 前后台计数在 Application.onCreate 最早注册，基准从 0 开始，避免晚注册导致 Activity
 * started/stopped 事件漏配、计数误判归零把音乐误停。
 */
final class MenuMusic {
    private static MediaPlayer mp;
    private static Context appCtx;
    private static final float VOL = 0.5f;
    private static final Handler h = new Handler(Looper.getMainLooper());
    private static int started = 0;
    private static boolean watching = false;

    private MenuMusic() {}

    static void watch(Application app) {
        if (watching) return;
        watching = true;
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            public void onActivityStarted(Activity a) { started++; }
            public void onActivityStopped(Activity a) {
                started--;
                if (started <= 0) {
                    started = 0;
                    pause();
                    diag("background-stop");
                }
            }
            public void onActivityResumed(Activity a) {
                // 对局页播自己的 BGM；启动页/注册引导页动画期间不兜底起播菜单音乐，
                // 等启动动画放完、进主菜单（MainActivity.onResume）再放
                if (a instanceof GameActivity || a instanceof SplashActivity || a instanceof WelcomeActivity) return;
                ensure(a);
            }
            public void onActivityCreated(Activity a, Bundle b) {}
            public void onActivityPaused(Activity a) {}
            public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            public void onActivityDestroyed(Activity a) {}
        });
    }

    private static boolean musicOn(Context c) {
        return !"off".equals(AccountManager.prefs(c, "wz_prefs").getString("wz_menu_music", "on"));
    }

    private static MediaPlayer createPlayer(Context app) {
        MediaPlayer p = MediaPlayer.create(app, R.raw.bgm_menu);
        if (p == null) return null;
        p.setLooping(true);
        p.setVolume(VOL, VOL);
        // 兜底：个别机型循环未生效时播完自动重启，而不是停在结尾
        p.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            public void onCompletion(MediaPlayer m) {
                try { m.start(); } catch (Throwable ignored) {}
            }
        });
        p.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            public boolean onError(MediaPlayer m, int what, int extra) {
                diag("mp-error what=" + what + " extra=" + extra);
                release();
                return true;
            }
        });
        return p;
    }

    private static void diag(String event) {
        if (appCtx == null) return;
        try {
            android.content.SharedPreferences sp = appCtx.getSharedPreferences("wz_diag", Context.MODE_PRIVATE);
            String prev = sp.getString("wz_menu_log", "");
            String next = prev + System.currentTimeMillis() + " " + event + "\n";
            String[] lines = next.split("\n");
            if (lines.length > 20) next = next.substring(next.indexOf("\n") + 1);
            sp.edit().putString("wz_menu_log", next).apply();
        } catch (Throwable ignored) {}
    }

    /** 页面回到前台：开关开就起播，关就停；旧实例长时间挂起/失效时释放重建，全新起播 */
    static synchronized void ensure(Context c) {
        if (c == null) return;
        appCtx = c.getApplicationContext();
        Context app = appCtx;
        h.removeCallbacksAndMessages(null);
        if (!musicOn(app)) { diag("ensure:off"); pause(); return; }
        if (!startIfNeeded()) {
            release();
            mp = createPlayer(app);
            if (!startIfNeeded()) { release(); diag("ensure:fail"); }
        }
    }

    private static boolean startIfNeeded() {
        try {
            if (mp == null) return false;
            if (!mp.isPlaying()) mp.start();
            diag("ensure:start");
            return true;
        } catch (Throwable t) {
            diag("ensure:err " + t);
            return false;
        }
    }

    static synchronized void pause() {
        try { if (mp != null && mp.isPlaying()) { mp.pause(); diag("pause"); } } catch (Throwable ignored) {}
    }

    static synchronized void release() {
        try {
            h.removeCallbacksAndMessages(null);
            if (mp != null) { mp.stop(); mp.release(); mp = null; diag("release"); }
        } catch (Throwable ignored) {}
    }

    /** 进对局：彻底释放菜单播放器，交给对局 BGM；回主菜单 ensure 时全新起播，避免整局挂起的实例失效 */
    static void enterGame() {
        release();
    }

    /** 仅供单元测试隔离：清空播放器与前后台计数 */
    static void resetForTest() {
        release();
        started = 0;
        watching = false;
        appCtx = null;
    }
}
