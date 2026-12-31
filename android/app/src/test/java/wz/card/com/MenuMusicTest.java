package wz.card.com;

import android.media.MediaPlayer;
import android.os.Looper;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowMediaPlayer;
import org.robolectric.shadows.util.DataSource;

import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MenuMusicTest {

    @Before
    public void enableCreate() {
        ShadowMediaPlayer.setMediaInfoProvider(new ShadowMediaPlayer.MediaInfoProvider() {
            public ShadowMediaPlayer.MediaInfo get(DataSource ds) {
                return new ShadowMediaPlayer.MediaInfo();
            }
        });
        MenuMusic.resetForTest();
        // 显式注册前后台监听（真机由 App.onCreate 注册）
        MenuMusic.watch(org.robolectric.RuntimeEnvironment.getApplication());
    }

    private static MediaPlayer mp() throws Exception {
        Field f = MenuMusic.class.getDeclaredField("mp");
        f.setAccessible(true);
        return (MediaPlayer) f.get(null);
    }

    @Test
    public void menuBgmStartsOnMainMenu() throws Exception {
        Robolectric.buildActivity(MainActivity.class).setup().get();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(2, TimeUnit.SECONDS);
        MediaPlayer mp = mp();
        assertNotNull("主菜单 BGM 播放器应被创建", mp);
        assertEquals("主菜单 BGM 应在播放", ShadowMediaPlayer.State.STARTED,
                Shadows.shadowOf(mp).getState());
    }

    @Test
    public void bgmPausesInBackgroundResumesOnReturn() throws Exception {
        ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(2, TimeUnit.SECONDS);
        MediaPlayer mp = mp();
        assertNotNull(mp);
        assertEquals(ShadowMediaPlayer.State.STARTED, Shadows.shadowOf(mp).getState());

        // 切后台：全部 stopped，应暂停
        ctl.pause().stop();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS);
        assertEquals("切后台应暂停", ShadowMediaPlayer.State.PAUSED, Shadows.shadowOf(mp).getState());

        // 回前台：应续播
        ctl.start().resume();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS);
        assertEquals("回前台应续播", ShadowMediaPlayer.State.STARTED, Shadows.shadowOf(mp).getState());
    }

    @Test
    public void splashDoesNotStartMenuMusic() throws Exception {
        // 启动页（开屏校徽动画）期间不兜底起播菜单音乐，等动画放完进主菜单再放
        Robolectric.buildActivity(SplashActivity.class).setup();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.MILLISECONDS);
        assertNull("启动页动画期间不应起播菜单音乐", mp());
    }

    @Test
    public void enterGameReleasesAndMenuRestartsOnReturn() throws Exception {
        Robolectric.buildActivity(MainActivity.class).setup().get();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(2, TimeUnit.SECONDS);
        assertNotNull(mp());

        // 进对局：菜单播放器彻底释放
        MenuMusic.enterGame();
        assertNull("进对局后菜单播放器应被释放", mp());

        // 打完一局回主菜单：ensure 全新起播
        MenuMusic.ensure(org.robolectric.RuntimeEnvironment.getApplication());
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS);
        MediaPlayer mp = mp();
        assertNotNull("回主菜单应重新起播", mp);
        assertEquals(ShadowMediaPlayer.State.STARTED, Shadows.shadowOf(mp).getState());
    }
}
