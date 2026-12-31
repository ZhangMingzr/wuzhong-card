package wz.card.com;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaPlayer;

/**
 * 主菜单/账号页用的系统音效（不依赖对局里的 SoundPool）。
 * 现在只有三条：Windows 登录音、关机音、错误音，都尊重「音效」开关。
 */
public final class UiSound {

    private static final java.util.ArrayList<MediaPlayer> POOL = new java.util.ArrayList<MediaPlayer>();

    private UiSound() {}

    public static void logon(Context c)      { play(c, R.raw.win_logon, 1f); }
    public static void shutdown(Context c)   { play(c, R.raw.win_shutdown, 1f); }
    public static void error(Context c)      { play(c, R.raw.win_error, 1f); }
    /** 极寒把硬盘/U盘冻坏：Windows 硬件连接失败音 */
    public static void hwFail(Context c)     { play(c, R.raw.win_hw_fail, 1f); }
    /** 获得物品/奖励弹窗弹出：领奖音 */
    public static void reward(Context c)     { play(c, R.raw.sfx_reward, 1f); }

    /**
     * 主菜单界面按键音：独立开关 wz_key_sound（默认开），不随对局音效/对局音乐开关。
     * 当前素材 sfx_mouse1 被反馈像勺子刮碗，先暂停发声；待提供干净的短滴答点击音后再接入。
     */
    public static void keyClick(Context c) {
        if (c == null) return;
        SharedPreferences sp = AccountManager.prefs(c, "wz_prefs");
        if ("off".equals(sp.getString("wz_key_sound", "on"))) return;
        // TODO(按键音素材)：换成干净短促的点击音后，在此 MediaPlayer.create 播放
    }

    /** 音效开关在偏好里，键和对局一致：wz_sound = on / off */
    public static boolean on(Context c) {
        SharedPreferences sp = c.getSharedPreferences("wz_prefs", Context.MODE_PRIVATE);
        return !"off".equals(sp.getString("wz_sound", "on"));
    }

    private static void play(Context c, int res, float vol) {
        if (c == null || res == 0) return;
        try {
            if (!on(c)) return;
            final MediaPlayer mp = MediaPlayer.create(c.getApplicationContext(), res);
            if (mp == null) return;
            mp.setVolume(vol, vol);
            POOL.add(mp);
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                public void onCompletion(MediaPlayer m) {
                    try { m.release(); } catch (Throwable ignored) {}
                    POOL.remove(m);
                }
            });
            mp.start();
        } catch (Throwable ignored) {
        }
    }
}
