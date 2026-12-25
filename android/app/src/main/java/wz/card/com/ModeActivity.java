package wz.card.com;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 玩法模式选择页：和主菜单同一套深色战术终端皮肤。
 */
public class ModeActivity extends Activity {

    private static final String[] MODE_NAMES = {
            "经典模式", "极寒模式", "操场草坪", "排球场", "狂轰乱炸", "大秦模式", "河流战争", "三国", "大会议室", "自定义模式"
    };
    private static final String[] MODE_CODES = {
            "CLASSIC", "FROST", "GRASS", "VOLLEY", "BLAST", "QIN", "RIVER", "SANGUO", "MEETING", "CUSTOM"
    };
    private static final String[] MODE_TAGS = {
            "原版规则", "冻手 / 雪球", "大风 / 足球", "排球 / 捡球", "50 血 / 混战", "停止维护", "过河 / 掉水", "六人三阵营", "擦桌子 / 查岗", "自己定规则"
    };
    private static final int[] MODE_ACCENTS = {
            0xFFF07A18, 0xFF49C6D8, 0xFF54B87A, 0xFFFFC46B,
            0xFFD94A4A, 0xFF9B7BDA, 0xFF4A9EFF, 0xFFB8862B, 0xFF5FA8A0, 0xFF7C4DFF
    };

    private LinearLayout listBox;
    private TextView currentChip;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Fullscreen.apply(this);

        FrameLayout root = (FrameLayout) UiKit.screen(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        root.addView(page, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        page.addView(UiKit.topBar(this, "玩法模式", "MODE SELECT", new Runnable() {
            public void run() { finish(); }
        }));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.HORIZONTAL);
        info.setGravity(Gravity.CENTER_VERTICAL);
        info.setPadding(UiKit.dp(this, 22), 0, UiKit.dp(this, 22), UiKit.dp(this, 10));
        currentChip = UiKit.chip(this, "当前 · 经典", UiKit.ORANGE);
        info.addView(currentChip);
        TextView hint = UiKit.text(this, "点卡片切换，回主菜单点「开始对战」", 10.5f, UiKit.DIM, false);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.leftMargin = UiKit.dp(this, 10);
        info.addView(hint, hlp);
        page.addView(info);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(false);
        sv.setClipToPadding(false);
        sv.setVerticalScrollBarEnabled(false);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(UiKit.dp(this, 22), 0, UiKit.dp(this, 22), UiKit.dp(this, 18));
        sv.addView(listBox, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        page.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        refresh();
    }

    private void refresh() {
        listBox.removeAllViews();
        int cur = Math.max(0, Math.min(MODE_NAMES.length - 1, MainActivity.modeOf(this)));
        currentChip.setText("当前 · " + MODE_NAMES[cur]);
        currentChip.setBackground(UiKit.round(
                (MODE_ACCENTS[cur] & 0x00FFFFFF) | 0x22000000, 8,
                (MODE_ACCENTS[cur] & 0x00FFFFFF) | 0x66000000, 1, this));
        currentChip.setTextColor(UiKit.mix(MODE_ACCENTS[cur], 0xFFFFFFFF, 0.28f));

        // 0-8 固定模式 + 每个打开开关的自定义模式各占一张卡
        java.util.List<Integer> visible = new java.util.ArrayList<Integer>();
        final java.util.List<String> visibleCustom = new java.util.ArrayList<String>();
        for (int i = 0; i < 9; i++) { visible.add(i); visibleCustom.add(null); }
        for (Mods.Mode vm : Mods.visibleModes(this)) { visible.add(9); visibleCustom.add(vm.id); }
        for (int row = 0; row < visible.size(); row += 2) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            llp.bottomMargin = UiKit.dp(this, 11);
            line.setLayoutParams(llp);

            for (int col = 0; col < 2; col++) {
                int mode = row + col < visible.size() ? visible.get(row + col) : -99;
                String custom = row + col < visibleCustom.size() ? visibleCustom.get(row + col) : null;
                if (mode != -99) {
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0,
                            LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    if (col == 0) clp.rightMargin = UiKit.dp(this, 6);
                    else clp.leftMargin = UiKit.dp(this, 6);
                    boolean sel = custom != null
                            ? (cur == 9 && Mods.currentMode(this) != null
                                && custom.equals(Mods.currentMode(this).id))
                            : (cur == mode);
                    line.addView(buildCard(mode, sel, custom), clp);
                } else {
                    View empty = new View(this);
                    LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, 1, 1f);
                    if (col == 0) elp.rightMargin = UiKit.dp(this, 6);
                    else elp.leftMargin = UiKit.dp(this, 6);
                    line.addView(empty, elp);
                }
            }
            listBox.addView(line);
        }

        TextView tip = UiKit.text(this, "选好模式后，回主菜单点「开始对战」就是这套规则；每个模式的「?」里有单独说明。",
                10.5f, UiKit.FAINT, false);
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(0, UiKit.dp(this, 6), 0, UiKit.dp(this, 8));
        listBox.addView(tip);
    }

    private View buildCard(final int mode, boolean selected) {
        return buildCard(mode, selected, null);
    }

    private View buildCard(final int mode, boolean selected, final String customId) {
        Mods.Mode cm = customId == null ? null : Mods.modeById(this, customId);
        int accent = customId == null ? MODE_ACCENTS[mode] : 0xFF7C4DFF;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(UiKit.dp(this, 15), UiKit.dp(this, 13),
                UiKit.dp(this, 15), UiKit.dp(this, 14));
        card.setMinimumHeight(UiKit.dp(this, 136));
        card.setBackground(UiKit.grad(
                selected ? UiKit.mix(accent, 0xFF0B1119, 0.78f) : 0xFF121B26,
                selected ? UiKit.mix(accent, 0xFF070B12, 0.88f) : 0xFF0B1119,
                13,
                selected ? (accent & 0x00FFFFFF) | 0xAA000000 : 0x26A9C6E8,
                selected ? 2 : 1, this));
        card.setClickable(true);
        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (customId != null) {
                    Mods.Mode picked = Mods.modeById(ModeActivity.this, customId);
                    if (picked != null) Mods.setCurrentMode(ModeActivity.this, picked);
                }
                AccountManager.prefs(ModeActivity.this, MainActivity.PREFS)
                        .edit().putInt(MainActivity.KEY_MODE, mode).apply();
                String nm = customId != null && cm != null ? cm.name : MODE_NAMES[mode];
                Toast.makeText(ModeActivity.this, "已切换" + nm, Toast.LENGTH_SHORT).show();
                refresh();
            }
        });
        card.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, android.view.MotionEvent e) {
                if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) v.setAlpha(0.82f);
                else if (e.getAction() == android.view.MotionEvent.ACTION_UP
                        || e.getAction() == android.view.MotionEvent.ACTION_CANCEL) v.setAlpha(1f);
                return false;
            }
        });

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        View bar = new View(this);
        bar.setBackground(UiKit.round(accent, 2, 0, 0, this));
        head.addView(bar, new LinearLayout.LayoutParams(UiKit.dp(this, 4), UiKit.dp(this, 30)));

        LinearLayout nameCol = new LinearLayout(this);
        nameCol.setOrientation(LinearLayout.VERTICAL);
        nameCol.setPadding(UiKit.dp(this, 10), 0, 0, 0);
        TextView code = UiKit.text(this,
                (customId != null ? "CUSTOM · 实验室" : MODE_CODES[mode]), 8.5f, UiKit.FAINT, false);
        if (android.os.Build.VERSION.SDK_INT >= 21) code.setLetterSpacing(0.18f);
        nameCol.addView(code);
        TextView name = UiKit.text(this,
                (customId != null && cm != null ? cm.name : MODE_NAMES[mode]), 17, UiKit.TEXT, true);
        name.setPadding(0, UiKit.dp(this, 1), 0, 0);
        nameCol.addView(name);
        head.addView(nameCol, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView state = UiKit.chip(this, selected ? "✔ 当前" : "切换", selected ? UiKit.GREEN : accent);
        head.addView(state);
        card.addView(head);

        TextView tag = UiKit.text(this,
                (customId != null
                ? (cm == null ? "自定义规则" : cm.players + " 人 · 每人 " + cm.hp + " 血 · 手牌上限 " + cm.handCap)
                : MODE_TAGS[mode]), 10, UiKit.mix(accent, 0xFFFFFFFF, 0.18f), false);
        tag.setPadding(0, UiKit.dp(this, 10), 0, 0);
        card.addView(tag);

        String desc = customId != null
                ? "实验室自制玩法：规则全由你自己填（人数、血量、手牌上限、开局发牌、牌库、回合事件、AI 难度、伤害加成等），主菜单点开始对战就按这套规则开局；玩法模式页和主菜单都会单独出现这一格。"
                : MainActivity.modeDesc(mode);
        if (desc == null) desc = "";
        if (desc.length() > 150) desc = desc.substring(0, 150).trim() + "…";
        TextView de = UiKit.text(this, desc, 11, 0xFFB8C8DC, false);
        de.setLineSpacing(UiKit.dp(this, 2), 1f);
        de.setPadding(0, UiKit.dp(this, 6), 0, 0);
        card.addView(de);

        View spacer = new View(this);
        card.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));

        TextView action = UiKit.text(this, selected ? "当前使用中" : "点击设为当前模式",
                9.5f, selected ? UiKit.mix(UiKit.GREEN, 0xFFFFFFFF, 0.2f) : UiKit.DIM, false);
        action.setPadding(0, UiKit.dp(this, 10), 0, 0);
        card.addView(action);
        return card;
    }
}
