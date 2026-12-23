package wz.card.com;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class LobbySmokeTest {

    private ViewGroup root(Activity a) {
        return (ViewGroup) a.findViewById(android.R.id.content);
    }

    /** 主菜单/大厅改成了自绘行（LinearLayout + TextView），按文字找最近一个可点的外层 */
    private View findButton(ViewGroup g, String text) {
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            String t = null;
            if (c instanceof android.widget.TextView) t = ((android.widget.TextView) c).getText().toString();
            if (t != null && t.contains(text)) {
                View clickable = c;
                View cur = c;
                while (cur != null) {
                    if (cur.hasOnClickListeners()) { clickable = cur; break; }
                    android.view.ViewParent par = cur.getParent();
                    cur = par instanceof View ? (View) par : null;
                }
                return clickable;
            }
            if (c instanceof ViewGroup) {
                View r = findButton((ViewGroup) c, text);
                if (r != null) return r;
            }
        }
        return null;
    }

    private EditText findEdit(ViewGroup g) {
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c instanceof EditText) return (EditText) c;
            if (c instanceof ViewGroup) {
                EditText r = findEdit((ViewGroup) c);
                if (r != null) return r;
            }
        }
        return null;
    }

    @After
    public void tearDown() {
        NetManager nm = NetManager.get(new android.os.Handler(android.os.Looper.getMainLooper()), null);
        nm.stop();
    }

    private Activity openLobby() {
        return Robolectric.buildActivity(LobbyActivity.class).setup().get();
    }

    @Test
    public void opensLobby() {
        assertNotNull(openLobby());
    }

    @Test
    public void lanCreateRoomFlow() {
        Activity a = openLobby();
        View create = findButton(root(a), "局域网建房");
        assertNotNull("找不到局域网建房按钮", create);
        create.performClick();
        View confirm = findButton(root(a), "确认创建");
        assertNotNull("没进到建房页", confirm);
        confirm.performClick();
        // 等待页出现（开房线程在跑，不能崩）
        assertNotNull("没进到等待页", findButton(root(a), "开始游戏"));
        // 房主必须在成员表里，否则人数永远显示 0
        NetManager nm = NetManager.get(new android.os.Handler(android.os.Looper.getMainLooper()), null);
        assertTrue("房主没进成员表", nm.getMemberCount() >= 1);
        String roster = nm.getRoster();
        assertTrue("成员表里没有真实昵称", roster.contains("我"));
        nm.stop();
    }

    @Test
    public void cloudCreateRoomFlow() {
        Activity a = openLobby();
        View create = findButton(root(a), "公网建房");
        assertNotNull("找不到公网建房按钮", create);
        create.performClick();
        View confirm = findButton(root(a), "确认创建");
        assertNotNull("没进到公网建房页", confirm);
        confirm.performClick();
        assertNotNull("没进到公网等待页", findButton(root(a), "开始游戏"));
    }

    @Test
    public void cloudJoinFlow() {
        Activity a = openLobby();
        View join = findButton(root(a), "公网加入");
        assertNotNull("找不到公网加入按钮", join);
        join.performClick();
        EditText code = findEdit(root(a));
        assertNotNull("没有房间号输入框", code);
        code.setText("123456");
        View go = findButton(root(a), "加入公网房间");
        assertNotNull(go);
        go.performClick();
    }

    @Test
    public void mainMenuHasOnlineEntry() {
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        View online = findButton(root(a), "联机对战");
        assertNotNull("主菜单没有联机对战入口", online);
        assertTrue(online.isEnabled());
    }
}
