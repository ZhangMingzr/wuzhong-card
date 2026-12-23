package wz.card.com;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 玩法模式选择页：左上角返回，列出可选玩法。
 */
public class ModeActivity extends Activity {
    private LinearLayout listBox;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        MainActivity.applyOrientation(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0F0F1A);

        // 顶栏：返回 + 标题
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(8), dp(8), dp(8), dp(8));

        Button back = new Button(this);
        back.setText("< 返回");
        back.setTextColor(0xFFFFFFFF);
        back.setTextSize(13);
        back.setBackgroundColor(0xFF33334D);
        back.setPadding(dp(10), dp(4), dp(10), dp(4));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        top.addView(back);

        TextView title = new TextView(this);
        title.setText("玩法模式");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(16);
        title.setGravity(Gravity.CENTER);
        top.addView(title, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(top);

        ScrollView sv = new ScrollView(this);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(12), dp(4), dp(12), dp(12));
        sv.addView(listBox);
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        refresh();
    }

    private void refresh() {
        listBox.removeAllViews();
        int cur = MainActivity.modeOf(this);
        addModeCard(0, "经典模式", "原版规则：正常发牌、正常出牌，没有极寒效果", cur == 0);
        addModeCard(1, "极寒模式",
                "开局2回合后随机冻住2张手牌（不能出不能防）\n"
                + "连续3回合主动出牌会被冻僵，下回合不能出牌\n"
                + "任意牌可捏成雪球砸1物理伤害，连砸3次变雪人\n"
                + "雪人不能攻击防御，受物理伤害×2，3回合后融化\n"
                + "钟表/竹节人/发射器/木弓/广播/硬盘/U盘/农夫三拳/空水瓶被冻坏，出了没效果\n"
                + "百岁山冻成冰改为主动攻击2物理伤害，铲车直接滑飞\n"
                + "睡觉会着凉感染新冠，跑操/扫帚/铁锹可保暖\n"
                + "10回合后每回合-1血，棉手套、校服、口罩可免疫",
                cur == 1);
        TextView tip = new TextView(this);
        tip.setText("选好模式后，回主菜单点「开始对战」就是这套规则");
        tip.setTextColor(0xFF888899);
        tip.setTextSize(12);
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(0, dp(12), 0, dp(4));
        listBox.addView(tip);
    }

    private void addModeCard(final int mode, String name, String desc, boolean selected) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setBackgroundColor(selected ? 0xFF1E3A5F : 0xFF1E1E38);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        TextView nm = new TextView(this);
        nm.setText(name);
        nm.setTextColor(0xFFFFFFFF);
        nm.setTextSize(16);
        head.addView(nm, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView state = new TextView(this);
        state.setText(selected ? "✔ 已选" : "选择");
        state.setTextColor(selected ? 0xFF7BD88F : 0xFFFFD60A);
        state.setTextSize(13);
        head.addView(state);
        card.addView(head);

        TextView de = new TextView(this);
        de.setText(desc);
        de.setTextColor(0xFFBFC0D0);
        de.setTextSize(12);
        de.setPadding(0, dp(6), 0, 0);
        card.addView(de);

        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                getSharedPreferences(MainActivity.PREFS, MODE_PRIVATE)
                        .edit().putInt(MainActivity.KEY_MODE, mode).apply();
                Toast.makeText(ModeActivity.this,
                        mode == 1 ? "已切换极寒模式" : "已切换经典模式", Toast.LENGTH_SHORT).show();
                refresh();
            }
        });
        listBox.addView(card);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
