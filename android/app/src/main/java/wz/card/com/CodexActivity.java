package wz.card.com;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * 图鉴：全部卡牌一览（贴图 + 星级 + 技能说明），暗色卡片风格，和市场/主菜单同一套配色。
 * 大秦专属牌单独一栏，标「大秦」角标；战场事件虚拟牌不收录。
 */
public class CodexActivity extends Activity {

    private static final int C_BG = 0xFF0A0D14;
    private static final int C_PANEL = 0xFF121822;
    private static final int C_TEXT = 0xFFEAF0FA;
    private static final int C_DIM = 0xFF8A94A6;
    private static final int C_ORANGE = 0xFFF07A18;
    private static final int C_GOLD = 0xFFF5C065;

    private static final String[] TAB_NAMES = { "全部牌", "经典", "大秦" };

    private int tab = 0;
    private GridView grid;
    private final TextView[] tabViews = new TextView[3];
    private TextView countView;
    private final List<CardDef> list = new ArrayList<CardDef>();

    @Override
    protected void onResume() {
        super.onResume();
        MenuMusic.ensure(this);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Fullscreen.apply(this);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(C_BG);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        root.addView(page, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        page.addView(buildTopBar());
        page.addView(buildTabs());
        page.addView(buildGrid(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        refresh();
    }

    // ================= 顶栏 =================

    private View buildTopBar() {
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(10), dp(8), dp(12), dp(4));

        TextView back = new TextView(this);
        back.setText("‹");
        back.setTextSize(24);
        back.setTextColor(C_TEXT);
        back.setGravity(Gravity.CENTER);
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        top.addView(back, new LinearLayout.LayoutParams(dp(30), dp(34)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView t1 = new TextView(this);
        t1.setText("图鉴");
        t1.setTextSize(17);
        t1.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t1.setTextColor(C_TEXT);
        col.addView(t1);

        TextView t2 = new TextView(this);
        t2.setText("全部卡牌 · 星级与技能说明");
        t2.setTextSize(10);
        t2.setTextColor(C_DIM);
        col.addView(t2);

        top.addView(col, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        countView = new TextView(this);
        countView.setTextSize(10);
        countView.setTextColor(C_DIM);
        top.addView(countView);

        return top;
    }

    // ================= 分类 =================

    private View buildTabs() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(14), dp(4), dp(14), dp(6));

        for (int i = 0; i < TAB_NAMES.length; i++) {
            final int idx = i;
            TextView tv = new TextView(this);
            tv.setText(TAB_NAMES[i]);
            tv.setTextSize(11);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(dp(14), dp(5), dp(14), dp(5));
            tv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    tab = idx;
                    paintTabs();
                    refresh();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(7);
            row.addView(tv, lp);
            tabViews[i] = tv;
        }
        paintTabs();
        return row;
    }

    private void paintTabs() {
        for (int i = 0; i < tabViews.length; i++) {
            boolean on = i == tab;
            tabViews[i].setTextColor(on ? 0xFFFFFFFF : C_DIM);
            GradientDrawable g = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    on ? new int[]{ 0xFFF07A18, 0xFFC5500A } : new int[]{ 0x1FFFFFFF, 0x0FFFFFFF });
            g.setCornerRadius(dp(14));
            g.setStroke(dp(1), on ? 0x66FFC58A : 0x14FFFFFF);
            tabViews[i].setBackground(g);
        }
    }

    // ================= 网格 =================

    private View buildGrid() {
        grid = new GridView(this);
        grid.setNumColumns(5);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(dp(6));
        grid.setPadding(dp(10), dp(2), dp(10), dp(10));
        grid.setClipToPadding(false);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                if (pos >= 0 && pos < list.size()) showDetail(list.get(pos));
            }
        });
        return grid;
    }

    private void refresh() {
        list.clear();
        int classic = 0, qin = 0;
        for (CardDef d : CardLibrary.ALL) {
            if (d == null || d.virtual) continue;
            if (d.qinOnly || d.sgOnly) qin++; else classic++;
            if (tab == 1 && (d.qinOnly || d.sgOnly)) continue;
            if (tab == 2 && !(d.qinOnly || d.sgOnly)) continue;
            list.add(d);
        }
        if (tab == 0) countView.setText("共 " + list.size() + " 张");
        else if (tab == 1) countView.setText("经典 " + classic + " 张");
        else countView.setText("大秦 " + qin + " 张");
        bindGrid();
    }

    private void bindGrid() {
        grid.setAdapter(new BaseAdapter() {
            public int getCount() { return list.size(); }
            public Object getItem(int pos) { return list.get(pos); }
            public long getItemId(int pos) { return pos; }

            public View getView(int pos, View convertView, android.view.ViewGroup parent) {
                CardDef d = list.get(pos);

                LinearLayout box = new LinearLayout(CodexActivity.this);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setGravity(Gravity.CENTER_HORIZONTAL);
                box.setPadding(dp(2), dp(3), dp(2), dp(4));
                box.setBackground(roundBg(0x14FFFFFF, 7, 0x1AFFFFFF, 1));

                FrameLayout fl = new FrameLayout(CodexActivity.this);
                ImageView iv = new ImageView(CodexActivity.this);
                loadCard(iv, d.id);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                iv.setPadding(dp(2), dp(2), dp(2), dp(2));
                fl.addView(iv, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

                if (d.qinOnly || d.sgOnly) {
                    TextView badge = new TextView(CodexActivity.this);
                    badge.setText("大秦");
                    badge.setTextColor(0xFF2A1B08);
                    badge.setTextSize(7.5f);
                    badge.setGravity(Gravity.CENTER);
                    badge.setBackgroundColor(C_GOLD);
                    badge.setPadding(dp(3), 0, dp(3), 0);
                    FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.WRAP_CONTENT, dp(13));
                    blp.gravity = Gravity.RIGHT | Gravity.TOP;
                    fl.addView(badge, blp);
                }
                box.addView(fl, new LinearLayout.LayoutParams(dp(56), dp(73)));

                TextView nm = new TextView(CodexActivity.this);
                nm.setText(d.name);
                nm.setTextColor(C_TEXT);
                nm.setTextSize(9);
                nm.setGravity(Gravity.CENTER);
                nm.setSingleLine(true);
                nm.setEllipsize(TextUtils.TruncateAt.END);
                box.addView(nm, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT));

                TextView st = new TextView(CodexActivity.this);
                st.setText(d.redStar ? "★红星超稀有" : stars(d.stars));
                st.setTextColor(d.redStar ? 0xFFE23B3B : C_GOLD);
                st.setTextSize(8);
                st.setGravity(Gravity.CENTER);
                box.addView(st);
                return box;
            }
        });
    }

    // ================= 详情 =================

    private void showDetail(CardDef d) {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

        ScrollView sv = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(14), dp(14), dp(14), dp(12));
        panel.setBackground(roundBg(C_PANEL, 12, 0x33FFFFFF, 1));
        sv.addView(panel);

        FrameLayout imgBox = new FrameLayout(this);
        imgBox.setBackground(roundBg(0xFF07090E, 8, 0x1FFFFFFF, 1));
        ImageView big = new ImageView(this);
        loadCard(big, d.id);
        big.setScaleType(ImageView.ScaleType.FIT_CENTER);
        big.setPadding(dp(4), dp(4), dp(4), dp(4));
        imgBox.addView(big, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams ibp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(150));
        ibp.bottomMargin = dp(8);
        panel.addView(imgBox, ibp);

        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView nm = new TextView(this);
        nm.setText(d.name);
        nm.setTextSize(16);
        nm.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        nm.setTextColor(C_TEXT);
        nameRow.addView(nm);

        TextView st = new TextView(this);
        st.setText(d.redStar ? "  ★红星超稀有" : ("  " + stars(d.stars)));
        st.setTextSize(11);
        st.setTextColor(d.redStar ? 0xFFE23B3B : C_GOLD);
        nameRow.addView(st);

        if (d.qinOnly || d.sgOnly) {
            TextView qt = new TextView(this);
            qt.setText(" 大秦专属");
            qt.setTextSize(9);
            qt.setTextColor(0xFF2A1B08);
            qt.setBackgroundColor(C_GOLD);
            qt.setPadding(dp(5), dp(1), dp(5), dp(1));
            LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            qlp.leftMargin = dp(6);
            nameRow.addView(qt, qlp);
        }
        panel.addView(nameRow);

        View line = new View(this);
        line.setBackgroundColor(0x1FFFFFFF);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        llp.topMargin = dp(9);
        llp.bottomMargin = dp(9);
        panel.addView(line, llp);

        if (d.skills == null || d.skills.length == 0) {
            TextView tip = new TextView(this);
            tip.setText("这张牌没有技能：留在手里，赢了能带出去卖钱");
            tip.setTextSize(12);
            tip.setTextColor(C_DIM);
            panel.addView(tip);
        } else {
            for (Skill s : d.skills) {
                // 模式专属技能（会议室擦桌、极寒追加等）在普通浏览里不显示
                if (s.wipeTable > 0 || s.coldOnly) continue;
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);

                TextView tag = new TextView(this);
                tag.setText(kind(s));
                tag.setTextSize(9);
                tag.setTextColor(0xFFFFFFFF);
                tag.setGravity(Gravity.CENTER);
                tag.setPadding(dp(6), dp(2), dp(6), dp(2));
                tag.setBackground(roundBg(kindColor(s), 5, 0, 0));
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                        dp(40), LinearLayout.LayoutParams.WRAP_CONTENT);
                tlp.rightMargin = dp(8);
                tlp.topMargin = dp(1);
                row.addView(tag, tlp);

                TextView txt = new TextView(this);
                txt.setText(s.text == null ? "" : s.text);
                txt.setTextSize(12);
                txt.setTextColor(C_TEXT);
                txt.setLineSpacing(dp(3), 1f);
                row.addView(txt, new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(7);
                panel.addView(row, rlp);
            }
        }

        if (d.lore != null && !d.lore.trim().isEmpty()) {
            TextView loreTv = new TextView(this);
            loreTv.setText(d.lore);
            loreTv.setTextSize(10);
            loreTv.setTextColor(C_DIM);
            loreTv.setLineSpacing(dp(3), 1f);
            LinearLayout.LayoutParams lrlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lrlp.topMargin = dp(6);
            panel.addView(loreTv, lrlp);
        }

        TextView close = new TextView(this);
        close.setText("关闭");
        close.setTextSize(12);
        close.setTextColor(0xFFFFFFFF);
        close.setGravity(Gravity.CENTER);
        GradientDrawable cg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{ 0xFFF07A18, 0xFFC5500A });
        cg.setCornerRadius(dp(8));
        close.setBackground(cg);
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(34));
        clp.topMargin = dp(6);
        panel.addView(close, clp);

        dlg.setContentView(sv);
        Fullscreen.applyDialog(this, dlg);
        dlg.show();
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = Math.min(dp(330),
                    (int) (getResources().getDisplayMetrics().widthPixels * 0.72f));
            w.setLayout(width, (int) (getResources().getDisplayMetrics().heightPixels * 0.86f));
        }
    }

    private String kind(Skill s) {
        if (s == null || s.type == null) return "效果";
        if (s.slipHp > 0) return "滑倒";
        if ("attack".equals(s.type)) return "攻击";
        if ("def".equals(s.type)) return "防御";
        if ("control".equals(s.type)) return "控制";
        if ("equip".equals(s.type)) return "装备";
        return "功能";
    }

    private int kindColor(Skill s) {
        if (s == null || s.type == null) return 0xFF4A5568;
        if (s.slipHp > 0) return 0xFF2E9BC4;
        if ("attack".equals(s.type)) return 0xFFD94A32;
        if ("def".equals(s.type)) return 0xFF2E7BC4;
        if ("control".equals(s.type)) return 0xFF7B4BC4;
        if ("equip".equals(s.type)) return 0xFF2F8F6B;
        return 0xFF9A6B12;
    }

    // ================= 小工具 =================

    private String stars(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append("★");
        return sb.toString();
    }

    private int drawableId(String resName) {
        // 资源名不能以数字开头：502 胶水的 drawable 文件加了 n 前缀
        String r = "502jiaoshui".equals(resName) ? "n502jiaoshui" : ("naichabing".equals(resName) ? "mixuebingbingnaicha" : resName);
        int id = getResources().getIdentifier(r, "drawable", getPackageName());
        if (id == 0) id = getResources().getIdentifier("placeholder_card", "drawable", getPackageName());
        return id;
    }

    /** 卡面：内置牌走 drawable，实验室自定义牌走玩家从相册传的图 */
    private void loadCard(android.widget.ImageView iv, String id) {
        String resName = "502jiaoshui".equals(id) ? "n502jiaoshui" : ("naichabing".equals(id) ? "mixuebingbingnaicha" : id);
        int res = getResources().getIdentifier(resName, "drawable", getPackageName());
        if (res != 0) {
            iv.setImageResource(res);
            return;
        }
        android.graphics.Bitmap mb = Mods.bitmap(this, id);
        if (mb != null) {
            iv.setImageBitmap(mb);
            return;
        }
        iv.setImageResource(R.drawable.placeholder_card);
    }

    private GradientDrawable roundBg(int color, int radiusDp, int strokeColor, int strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) g.setStroke(dp(strokeDp), strokeColor);
        return g;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
