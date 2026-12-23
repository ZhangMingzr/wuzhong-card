package wz.card.com;

import android.content.Intent;
import android.media.MediaPlayer;
import android.os.Looper;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowMediaPlayer;
import org.robolectric.shadows.util.DataSource;

import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * 回归：结束对局回主菜单后 BGM 不能继续放。
 * 真实链路上 finish() 之后系统会走 onPause onStop onDestroy，这里用控制器同口径驱动。
 */
@RunWith(RobolectricTestRunner.class)
public class BgmLeakTest {

    private ActivityController<GameActivity> ctl;
    private GameActivity a;

    @Before
    public void enableCreate() {
        // Robolectric 下 MediaPlayer.create 需先注册 MediaInfo，否则 create 直接返回 null
        ShadowMediaPlayer.setMediaInfoProvider(new ShadowMediaPlayer.MediaInfoProvider() {
            public ShadowMediaPlayer.MediaInfo get(DataSource ds) {
                return new ShadowMediaPlayer.MediaInfo();
            }
        });
    }

    private void launch() {
        Intent it = new Intent();
        it.putExtra("mode", 0);
        ctl = Robolectric.buildActivity(GameActivity.class, it).setup();
        a = ctl.get();
        // onResume 里 postDelayed 2 秒才 start，把主线程消息排空
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(2, TimeUnit.SECONDS);
    }

    /** 模拟点「回主菜单」：finish 后系统销毁 Activity */
    private void backToMenu() {
        a.finish();
        ctl.pause().stop().destroy();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(3, TimeUnit.SECONDS);
    }

    private MediaPlayer field(String name) throws Exception {
        Field f = GameActivity.class.getDeclaredField(name);
        f.setAccessible(true);
        return (MediaPlayer) f.get(a);
    }

    @Test
    public void bgm_releasedAfterFinish() throws Exception {
        launch();
        MediaPlayer bgm = field("bgm");
        assertNotNull(bgm);
        assertEquals("开局后 BGM 应在播放", ShadowMediaPlayer.State.STARTED,
                Shadows.shadowOf(bgm).getState());

        backToMenu();
        assertEquals("回主菜单后 BGM 必须释放", ShadowMediaPlayer.State.END,
                Shadows.shadowOf(bgm).getState());
    }

    @Test
    public void marchBgm_releasedAfterFinish() throws Exception {
        launch();
        a.bgmMarch(true);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(2, TimeUnit.SECONDS);
        MediaPlayer march = field("marchBgm");
        assertNotNull(march);
        assertEquals("进行曲应在播放", ShadowMediaPlayer.State.STARTED,
                Shadows.shadowOf(march).getState());

        backToMenu();
        assertEquals("回主菜单后进行曲必须释放", ShadowMediaPlayer.State.END,
                Shadows.shadowOf(march).getState());
    }

    @Test
    public void allBgm_stoppedOnGameOver() throws Exception {
        launch();
        a.bgmMarch(true);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(2, TimeUnit.SECONDS);
        MediaPlayer bgm = field("bgm");
        MediaPlayer march = field("marchBgm");
        assertNotNull(bgm);
        assertNotNull(march);

        // 对局结束：普通 BGM 和进行曲都必须立刻停掉释放
        a.onGameOver(false, null);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(2, TimeUnit.SECONDS);
        assertEquals(ShadowMediaPlayer.State.END, Shadows.shadowOf(bgm).getState());
        assertEquals(ShadowMediaPlayer.State.END, Shadows.shadowOf(march).getState());
    }
}
