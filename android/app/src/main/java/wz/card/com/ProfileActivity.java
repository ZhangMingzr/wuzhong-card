package wz.card.com;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.List;

/**
 * 个人中心：主菜单左上角头像点进来。
 * 左边竖列切页；中间资料卡（点头像换图、点昵称改名）；右侧大头像。
 */
public class ProfileActivity extends Activity {

    private static final int REQ_PICK = 200;

    private FrameLayout smallAvatar;
    private FrameLayout bigAvatar;
    private TextView nameView;
    private TextView bigName;
    private TextView coinView;
    private TextView idView;
    private LinearLayout tagRow;
    private LinearLayout navCol;
    private LinearLayout recentBox;
    private LinearLayout statRow;
    private LinearLayout pageProfile;
    private LinearLayout pageRecords;
    private LinearLayout recordsBox;
    private LinearLayout recordSummary;
    private TextView rankPtsView;
    private TextView claimBtn;
    private FrameLayout barBg;
    private View barFill;

    private final String[] NAV = {"档案", "战绩", "图鉴", "设置"};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Fullscreen.apply(this);
        try {
            Stats.birth(this);
            setContentView(build());
        } catch (Throwable t) {
            TextView tv = new TextView(this);
            tv.setText("个人中心打开失败：" + t);
            tv.setTextColor(0xFFFF7777);
            tv.setPadding(dp(20), dp(20), dp(20), dp(20));
            setContentView(tv);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) refreshRank();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Fullscreen.apply(this);
        MenuMusic.ensure(this);
        refresh();
    }

    // ===== 界面 =====

    private View build() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B0D11);

        // 顶部一层很淡的光，别整块死黑
        View glow = new View(this);
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x1F5DADE2, 0x00000000});
        glow.setBackground(gd);
        root.addView(glow, matchParent(dp(180)));

        // ===== 顶栏 =====
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(18), dp(10), dp(18), dp(6));

        FrameLayout back = new FrameLayout(this);
        back.setBackground(roundBg(0xFF181C24, 22, 0x33FFFFFF, 1));
        back.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, android.view.MotionEvent e) {
                if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) v.setAlpha(0.6f);
                else v.setAlpha(1f);
                return false;
            }
        });
        back.setClickable(true);
        TextView backArrow = new TextView(this);
        backArrow.setText("‹");
        backArrow.setTextSize(24);
        backArrow.setTextColor(0xFFE6EDF6);
        backArrow.setGravity(Gravity.CENTER);
        back.addView(backArrow, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        top.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("个人中心");
        title.setTextSize(21);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setTextColor(0xFFF2F5FA);
        titleBox.addView(title);
        TextView sub = new TextView(this);
        sub.setText("PROFILE");
        sub.setTextSize(9);
        sub.setTextColor(0xFF6E7A8E);
        titleBox.addView(sub);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(12);
        top.addView(titleBox, tlp);

        View spacer = new View(this);
        top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        LinearLayout coinChip = new LinearLayout(this);
        coinChip.setOrientation(LinearLayout.HORIZONTAL);
        coinChip.setGravity(Gravity.CENTER_VERTICAL);
        coinChip.setPadding(dp(10), dp(6), dp(14), dp(6));
        coinChip.setBackground(roundBg(0xFF181C24, 16, 0x33FFFFFF, 1));
        ImageView coin = new ImageView(this);
        coin.setImageResource(R.drawable.biz_coin);
        coinChip.addView(coin, new LinearLayout.LayoutParams(dp(30), dp(15)));
        coinView = new TextView(this);
        coinView.setTextColor(0xFFFFCE6C);
        coinView.setTextSize(14);
        coinView.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = dp(6);
        coinChip.addView(coinView, clp);
        TextView coinLab = new TextView(this);
        coinLab.setText("五中币");
        coinLab.setTextSize(9);
        coinLab.setTextColor(0xFF7F8B9E);
        LinearLayout.LayoutParams cl2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cl2.leftMargin = dp(8);
        coinChip.addView(coinLab, cl2);
        top.addView(coinChip, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        top.setTag("wz_top");

        // ===== 中间可滚区域 =====
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, dp(58), 0, dp(16));
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        root.addView(scroll, slp);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        body.setPadding(dp(18), 0, dp(18), 0);
        scroll.addView(body, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        // 左侧导航
        navCol = new LinearLayout(this);
        navCol.setOrientation(LinearLayout.VERTICAL);
        body.addView(navCol, new LinearLayout.LayoutParams(dp(112),
                LinearLayout.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < NAV.length; i++) {
            final int idx = i;
            TextView item = new TextView(this);
            item.setText(NAV[i]);
            item.setTextSize(14);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(14), 0, 0, 0);
            item.setClickable(true);
            item.setBackground(roundBg(idx == 0 ? 0xFF2E7BC4 : 0x33000000, 12,
                    idx == 0 ? 0x00000000 : 0x22FFFFFF, 1));
            item.setTextColor(idx == 0 ? 0xFFFFFFFF : 0xFF97A2B4);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
            ilp.bottomMargin = dp(8);
            navCol.addView(item, ilp);
            item.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    onNav(idx);
                    paintNav(idx);
                }
            });
        }

        // 中间资料卡
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(roundBg(0xFF14171D, 18, 0x22FFFFFF, 1));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(dp(330),
                LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.leftMargin = dp(16);
        cardLp.rightMargin = dp(16);
        body.addView(card, cardLp);

        pageProfile = new LinearLayout(this);
        pageProfile.setOrientation(LinearLayout.VERTICAL);
        card.addView(pageProfile, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        pageRecords = new LinearLayout(this);
        pageRecords.setOrientation(LinearLayout.VERTICAL);
        pageRecords.setVisibility(View.GONE);
        card.addView(pageRecords, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // 头像 + 名字
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        smallAvatar = new FrameLayout(this);
        smallAvatar.setClickable(true);
        smallAvatar.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pickImage(); }
        });
        head.addView(smallAvatar, new LinearLayout.LayoutParams(dp(64), dp(64)));

        LinearLayout nameBox = new LinearLayout(this);
        nameBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams nblp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        nblp.leftMargin = dp(14);

        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        nameView = new TextView(this);
        nameView.setTextSize(22);
        nameView.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        nameView.setTextColor(0xFFF2F5FA);
        nameView.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { rename(); }
        });
        nameRow.addView(nameView);

        TextView renameBtn = new TextView(this);
        renameBtn.setText("改名 ›");
        renameBtn.setTextSize(11);
        renameBtn.setTextColor(0xFF9DB6D8);
        renameBtn.setPadding(dp(10), dp(4), dp(10), dp(4));
        renameBtn.setBackground(roundBg(0xFF1E232B, 9, 0x22FFFFFF, 1));
        renameBtn.setClickable(true);
        renameBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { rename(); }
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.leftMargin = dp(10);
        nameRow.addView(renameBtn, rlp);
        nameBox.addView(nameRow);

        idView = new TextView(this);
        idView.setTextSize(10);
        idView.setTextColor(0xFF7F8B9E);
        LinearLayout.LayoutParams idlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        idlp.topMargin = dp(4);
        nameBox.addView(idView, idlp);

        tagRow = new LinearLayout(this);
        tagRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        trlp.topMargin = dp(8);
        nameBox.addView(tagRow, trlp);

        head.addView(nameBox, nblp);
        pageProfile.addView(head);

        pageProfile.addView(divider());

        // ===== 段位 =====
        LinearLayout rankRow = new LinearLayout(this);
        rankRow.setOrientation(LinearLayout.HORIZONTAL);
        rankRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout rankLeft = new LinearLayout(this);
        rankLeft.setOrientation(LinearLayout.VERTICAL);
        TextView rankName = new TextView(this);
        rankName.setText(Rank.tierName(this));
        rankName.setTextSize(18);
        rankName.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        rankName.setTextColor(0xFFFFD479);
        rankLeft.addView(rankName);
        rankPtsView = new TextView(this);
        rankPtsView.setTextSize(10);
        rankPtsView.setTextColor(0xFF7F8B9E);
        LinearLayout.LayoutParams rplp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rplp.topMargin = dp(3);
        rankLeft.addView(rankPtsView, rplp);
        rankRow.addView(rankLeft, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        claimBtn = new TextView(this);
        claimBtn.setTextSize(11);
        claimBtn.setTextColor(0xFFBFE3FF);
        claimBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
        claimBtn.setClickable(true);
        claimBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { claimDaily(); }
        });
        rankRow.addView(claimBtn);
        LinearLayout.LayoutParams rrLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(46));
        rrLp.topMargin = dp(2);
        pageProfile.addView(rankRow, rrLp);

        // 进度条
        barBg = new FrameLayout(this);
        barBg.setBackground(roundBg(0xFF232833, 4, 0x00000000, 0));
        barFill = new View(this);
        barFill.setBackground(roundBg(0xFFE0A83C, 4, 0x00000000, 0));
        barBg.addView(barFill, new FrameLayout.LayoutParams(0, FrameLayout.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(6));
        barLp.topMargin = dp(8);
        pageProfile.addView(barBg, barLp);

        pageProfile.addView(divider());

        TextView statLab = new TextView(this);
        statLab.setText("生涯数据");
        statLab.setTextSize(10);
        statLab.setTextColor(0xFF7F8B9E);
        pageProfile.addView(statLab);

        statRow = new LinearLayout(this);
        statRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams srlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        srlp.topMargin = dp(8);
        pageProfile.addView(statRow, srlp);

        pageProfile.addView(divider());

        TextView recLab = new TextView(this);
        recLab.setText("最近战绩");
        recLab.setTextSize(10);
        recLab.setTextColor(0xFF7F8B9E);
        pageProfile.addView(recLab);

        recentBox = new LinearLayout(this);
        recentBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rblp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rblp.topMargin = dp(8);
        pageProfile.addView(recentBox, rblp);
        // 账号与数据入口
        TextView accountBtn = new TextView(this);
        accountBtn.setText("账号与数据　·　导出 / 导入压缩包　›");
        accountBtn.setTextSize(13);
        accountBtn.setTextColor(0xFF9FD0F0);
        accountBtn.setGravity(Gravity.CENTER_VERTICAL);
        accountBtn.setPadding(dp(14), dp(11), dp(14), dp(11));
        accountBtn.setBackground(roundBg(0xFF14171D, 12, 0x2E5DADE2, 1));
        accountBtn.setClickable(true);
        accountBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(ProfileActivity.this, AccountActivity.class));
            }
        });
        LinearLayout.LayoutParams abLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        abLp.topMargin = dp(14);
        pageProfile.addView(accountBtn, abLp);

        // 右侧大头像
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        rightLp.topMargin = dp(6);
        body.addView(right, rightLp);

        bigAvatar = new FrameLayout(this);
        bigAvatar.setClickable(true);
        bigAvatar.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pickImage(); }
        });
        right.addView(bigAvatar, new LinearLayout.LayoutParams(dp(150), dp(150)));

        bigName = new TextView(this);
        bigName.setTextSize(14);
        bigName.setGravity(Gravity.CENTER);
        bigName.setTextColor(0xFFF2F5FA);
        bigName.setPadding(dp(16), dp(7), dp(16), dp(7));
        bigName.setBackground(roundBg(0xFF14171D, 14, 0x22FFFFFF, 1));
        LinearLayout.LayoutParams bnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bnLp.topMargin = dp(12);
        right.addView(bigName, bnLp);

        TextView bigTag = new TextView(this);
        bigTag.setTextSize(11);
        bigTag.setGravity(Gravity.CENTER);
        bigTag.setTextColor(0xFFBBD3EC);
        bigTag.setPadding(dp(14), dp(6), dp(14), dp(6));
        bigTag.setBackground(roundBg(0x2E2E7BC4, 12, 0x46537FC2, 1));
        LinearLayout.LayoutParams btLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btLp.topMargin = dp(8);
        right.addView(bigTag, btLp);

        TextView hint = new TextView(this);
        hint.setText("点头像也能换");
        hint.setTextSize(9);
        hint.setTextColor(0xFF6E7A8E);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hLp.topMargin = dp(8);
        right.addView(hint, hLp);

        // 底部提示
        TextView foot = new TextView(this);
        String ver = "2.2.0";
        try { ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Throwable ignored) {}
        foot.setText("① 点头像换图　② 点昵称改名　·　v" + ver);
        foot.setTextSize(10);
        foot.setTextColor(0xFF7F8B9E);
        foot.setPadding(dp(16), dp(6), dp(16), dp(6));
        foot.setBackground(roundBg(0xDD11141A, 10, 0x22FFFFFF, 1));
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        flp.gravity = Gravity.BOTTOM | Gravity.LEFT;
        flp.leftMargin = dp(18);
        flp.bottomMargin = dp(12);
        root.addView(foot, flp);

        // 顶栏最后加，盖在滚动层上面，否则返回按钮被 ScrollView 吃掉点击
        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(56));
        topLp.gravity = Gravity.TOP;
        top.setBackgroundColor(0xFF0B0D11);
        root.addView(top, topLp);

        // 兜底：左上角再放一层透明热区，确保返回一定点得到
        View hit = new View(this);
        hit.setBackgroundColor(0x00000000);
        hit.setClickable(true);
        hit.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        FrameLayout.LayoutParams hitLp = new FrameLayout.LayoutParams(dp(56), dp(56));
        hitLp.gravity = Gravity.TOP | Gravity.LEFT;
        hitLp.leftMargin = dp(10);
        hitLp.topMargin = dp(4);
        root.addView(hit, hitLp);

        return root;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(0x14FFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        lp.topMargin = dp(14);
        lp.bottomMargin = dp(12);
        v.setLayoutParams(lp);
        return v;
    }

    private void paintNav(int sel) {
        for (int i = 0; i < navCol.getChildCount(); i++) {
            TextView item = (TextView) navCol.getChildAt(i);
            boolean on = i == sel;
            item.setTextColor(on ? 0xFFFFFFFF : 0xFF97A2B4);
            item.setBackground(roundBg(on ? 0xFF2E7BC4 : 0x33000000, 12,
                    on ? 0x00000000 : 0x22FFFFFF, 1));
        }
    }

    private void onNav(int idx) {
        if (idx == 0 || idx == 1) {
            if (pageProfile != null && pageRecords != null) {
                pageProfile.setVisibility(idx == 0 ? View.VISIBLE : View.GONE);
                pageRecords.setVisibility(idx == 1 ? View.VISIBLE : View.GONE);
            }
            return;
        }
        if (idx == 2) {  // 图鉴
            try { startActivity(new Intent(this, CodexActivity.class)); }
            catch (Throwable t) { Toast.makeText(this, "图鉴打不开", Toast.LENGTH_SHORT).show(); }
        } else if (idx == 3) {  // 设置
            Intent it = new Intent(this, MainActivity.class);
            it.putExtra("open_settings", true);
            it.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(it);
            finish();
        } else if (idx == 1) {  // 战绩
            showHistory();
        }
    }

    // ===== 数据刷新 =====

    private void refresh() {
        SharedPreferences sp = AccountManager.prefs(ProfileActivity.this, MainActivity.PREFS);
        String name = sp.getString(MainActivity.KEY_NAME, "");
        if (name == null || name.trim().isEmpty()) name = "玩家01";

        nameView.setText(name);
        bigName.setText(name);
        idView.setText("ID 100086 · 建号第 " + Stats.days(this) + " 天");
        coinView.setText(String.valueOf(Store.coins(this)));

        int mode = MainActivity.modeOf(this);
        String[] modes = {"经典", "极寒", "操场草坪", "排球场", "狂轰乱炸", "大秦"};
        String modeName = modes[Math.max(0, Math.min(5, mode))];

        tagRow.removeAllViews();
        addTag(modeName + "模式", 0x2E2E7BC4, 0xFFA8C8E8);
        addTag("已玩 " + Stats.games(this) + " 局", 0x2E2F8F6B, 0xFF8FD3B6);

        refreshRank();
        buildStats();
        buildRecent();
        buildRecords();
        fillAvatar();
    }

    /** 完整战绩：最近 8 局，可上下滑 */
    private void showHistory() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(16), dp(18), dp(10));
        root.setBackground(roundBg(0xFF14171D, 18, 0x33FFFFFF, 1));

        TextView title = new TextView(this);
        title.setText("战绩记录");
        title.setTextSize(18);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setTextColor(0xFFF2F5FA);
        root.addView(title);

        TextView sum = new TextView(this);
        sum.setTextSize(10);
        sum.setTextColor(0xFF7F8B9E);
        sum.setText("总对局 " + Stats.games(this) + " · 胜 " + Stats.wins(this)
                + " · 胜率 " + Stats.rate(this) + "% · 冠军 " + Stats.champ(this));
        LinearLayout.LayoutParams slp2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp2.topMargin = dp(4);
        root.addView(sum, slp2);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        List<String[]> rows = Stats.recent(this);
        if (rows.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("还没有战绩，先打一局");
            empty.setTextSize(12);
            empty.setTextColor(0xFF6E7A8E);
            empty.setPadding(0, dp(14), 0, dp(14));
            list.addView(empty);
        } else {
            for (String[] row : rows) {
                LinearLayout item = new LinearLayout(this);
                item.setOrientation(LinearLayout.HORIZONTAL);
                item.setGravity(Gravity.CENTER_VERTICAL);
                item.setPadding(dp(12), dp(9), dp(12), dp(9));
                item.setBackground(roundBg(0xFF1A1E25, 10, 0x1AFFFFFF, 1));

                LinearLayout left = new LinearLayout(this);
                left.setOrientation(LinearLayout.VERTICAL);
                TextView mode = new TextView(this);
                mode.setText(row[0] + (row.length > 3 && !"0".equals(row[3]) ? " · " + row[3] + " 人" : ""));
                mode.setTextSize(13);
                mode.setTextColor(0xFFE2E8F1);
                left.addView(mode);
                TextView when = new TextView(this);
                when.setText(row[2]);
                when.setTextSize(10);
                when.setTextColor(0xFF7A8698);
                left.addView(when);
                item.addView(left, new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                TextView rank = new TextView(this);
                rank.setText(row[1]);
                rank.setTextSize(13);
                rank.setTextColor(row[1].contains("1") ? 0xFFFFC65C : 0xFF97A2B4);
                item.addView(rank);

                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                ilp.topMargin = dp(6);
                list.addView(item, ilp);
            }
        }

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(true);
        sv.addView(list);
        int maxH = Math.min(dp(340), (int) (getResources().getDisplayMetrics().heightPixels * 0.55f));
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, maxH);
        svLp.topMargin = dp(10);
        root.addView(sv, svLp);

        TextView close = new TextView(this);
        close.setText("关闭");
        close.setTextSize(12);
        close.setTextColor(0xFF7F8B9E);
        close.setGravity(Gravity.CENTER);
        close.setClickable(true);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        cLp.topMargin = dp(6);
        root.addView(close, cLp);

        final android.app.Dialog dlg = new android.app.Dialog(this);
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        FrameLayout shell = new FrameLayout(this);
        shell.setPadding(dp(18), dp(10), dp(18), dp(10));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(dp(360),
                FrameLayout.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.CENTER;
        shell.addView(root, clp);
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        dlg.setContentView(shell);
        android.view.Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xB3000000));
        }
        dlg.show();
        Fullscreen.applyDialog(this, dlg);
    }

    private void refreshRank() {
        int pts = Rank.points(this);
        String tier = Rank.tierName(this);
        boolean max = Rank.isMax(this);
        rankPtsView.setText(max
                ? "已毕业 · 历史最高 " + Rank.TIERS[Rank.tierOf(Rank.best(this))]
                : tier + " " + Rank.progress(pts) + "/100 · 距下一段 " + Rank.toNext(pts) + " 分");

        int w = barBg.getWidth();
        if (w <= 0) w = dp(280);
        int pct = max ? 100 : Rank.progress(pts);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) barFill.getLayoutParams();
        lp.width = Math.max(0, w * pct / 100);
        barFill.setLayoutParams(lp);

        if (Rank.claimable(this)) {
            claimBtn.setText("今日 +5 领取");
            claimBtn.setBackground(roundBg(0xFF2E7BC4, 10, 0x00000000, 0));
            claimBtn.setTextColor(0xFFFFFFFF);
        } else {
            claimBtn.setText("今日已领");
            claimBtn.setBackground(roundBg(0xFF1E232B, 10, 0x22FFFFFF, 1));
            claimBtn.setTextColor(0xFF6E7A8E);
        }
    }

    private void claimDaily() {
        int got = Rank.claimDaily(this);
        if (got > 0) {
            Toast.makeText(this, "领取 " + got + " 积分", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "今天已经领过了", Toast.LENGTH_SHORT).show();
        }
        refreshRank();
    }

    private void addTag(String text, int bg, int fg) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(10);
        t.setTextColor(fg);
        t.setPadding(dp(8), dp(3), dp(8), dp(3));
        t.setBackground(roundBg(bg, 8, 0x00000000, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(6);
        tagRow.addView(t, lp);
    }

    private void buildStats() {
        statRow.removeAllViews();
        String[][] data = {
                {String.valueOf(Stats.games(this)), "总对局"},
                {String.valueOf(Stats.wins(this)), "胜场"},
                {Stats.rate(this) + "%", "胜率"},
                {String.valueOf(Stats.champ(this)), "冠军"}
        };
        for (String[] d : data) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView big = new TextView(this);
            big.setText(d[0]);
            big.setTextSize(21);
            big.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            big.setTextColor(0xFFF2F5FA);
            col.addView(big);
            TextView lab = new TextView(this);
            lab.setText(d[1]);
            lab.setTextSize(10);
            lab.setTextColor(0xFF7F8B9E);
            col.addView(lab);
            statRow.addView(col, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    /** 战绩页：生涯汇总 + 段位 + 最近 8 场（独立一页，能一直往下看） */
    private void buildRecords() {
        if (pageRecords == null) return;
        pageRecords.removeAllViews();

        TextView t = new TextView(this);
        t.setText("生涯总结");
        t.setTextSize(10);
        t.setTextColor(0xFF7F8B9E);
        pageRecords.addView(t);

        LinearLayout sum = new LinearLayout(this);
        sum.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(8);
        String[][] data = {
                {String.valueOf(Stats.games(this)), "总对局"},
                {String.valueOf(Stats.wins(this)), "胜场"},
                {Stats.rate(this) + "%", "胜率"},
                {String.valueOf(Stats.champ(this)), "冠军"}
        };
        for (String[] dd : data) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView big = new TextView(this);
            big.setText(dd[0]);
            big.setTextSize(19);
            big.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            big.setTextColor(0xFFF2F5FA);
            col.addView(big);
            TextView lab = new TextView(this);
            lab.setText(dd[1]);
            lab.setTextSize(10);
            lab.setTextColor(0xFF7F8B9E);
            col.addView(lab);
            sum.addView(col, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        pageRecords.addView(sum, slp);

        TextView rankLine = new TextView(this);
        rankLine.setText("当前段位 " + Rank.tierName(this) + " · " + Rank.points(this) + " 分"
                + (Rank.isMax(this) ? "（已毕业）" : " · 距下一段 " + Rank.toNext(Rank.points(this)) + " 分"));
        rankLine.setTextSize(11);
        rankLine.setTextColor(0xFFFFD479);
        LinearLayout.LayoutParams rlp2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp2.topMargin = dp(10);
        pageRecords.addView(rankLine, rlp2);

        pageRecords.addView(divider());

        TextView lab = new TextView(this);
        lab.setText("最近战绩（最多 8 场）");
        lab.setTextSize(10);
        lab.setTextColor(0xFF7F8B9E);
        pageRecords.addView(lab);

        recordsBox = new LinearLayout(this);
        recordsBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(8);
        pageRecords.addView(recordsBox, blp);

        List<String[]> list = Stats.recent(this);
        if (list.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("还没有战绩，先打一局");
            empty.setTextSize(11);
            empty.setTextColor(0xFF6E7A8E);
            recordsBox.addView(empty);
            return;
        }
        for (String[] row : list) {
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(12), dp(9), dp(12), dp(9));
            item.setBackground(roundBg(0xFF1A1E25, 10, 0x1AFFFFFF, 1));

            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            TextView mode = new TextView(this);
            mode.setText(row[0] + (row.length > 3 && !"0".equals(row[3]) ? " · " + row[3] + " 人" : ""));
            mode.setTextSize(12);
            mode.setTextColor(0xFFE2E8F1);
            left.addView(mode);
            TextView when = new TextView(this);
            when.setText(row[2]);
            when.setTextSize(9);
            when.setTextColor(0xFF7A8698);
            left.addView(when);
            item.addView(left, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView rank = new TextView(this);
            rank.setText(row[1]);
            rank.setTextSize(12);
            rank.setTextColor(row[1].contains("1") ? 0xFFFFC65C : 0xFF97A2B4);
            item.addView(rank);

            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            ilp.topMargin = dp(6);
            recordsBox.addView(item, ilp);
        }
    }

    private void buildRecent() {
        recentBox.removeAllViews();
        List<String[]> list = Stats.recent(this);
        if (list.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("还没有战绩，先打一局");
            empty.setTextSize(11);
            empty.setTextColor(0xFF6E7A8E);
            recentBox.addView(empty);
            return;
        }
        int show = Math.min(3, list.size());
        for (int i = 0; i < show; i++) {
            String[] row = list.get(i);
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(12), dp(8), dp(12), dp(8));
            item.setBackground(roundBg(0xFF1A1E25, 10, 0x1AFFFFFF, 1));

            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            TextView mode = new TextView(this);
            mode.setText(row[0] + (row.length > 3 && !"0".equals(row[3]) ? " · " + row[3] + " 人" : ""));
            mode.setTextSize(12);
            mode.setTextColor(0xFFE2E8F1);
            left.addView(mode);
            TextView when = new TextView(this);
            when.setText(row[2]);
            when.setTextSize(9);
            when.setTextColor(0xFF7A8698);
            left.addView(when);
            item.addView(left, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView rank = new TextView(this);
            rank.setText(row[1]);
            rank.setTextSize(12);
            rank.setTextColor(row[1].contains("1") ? 0xFFFFC65C : 0xFF97A2B4);
            item.addView(rank);

            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            ilp.topMargin = dp(6);
            recentBox.addView(item, ilp);
        }
    }

    /** 小头像（卡内）和大头像（右侧）一起刷新 */
    private void fillAvatar() {
        fillOne(smallAvatar, 56);
        fillOne(bigAvatar, 132);
    }

    private void fillOne(FrameLayout box, int sizeDp) {
        box.removeAllViews();
        // 按屏幕像素出图：大图 150dp 在 2K 屏上要 500+ 像素，直接缩 256 的旧图会糊
        int targetPx = Math.min(900, dp(sizeDp));
        Bitmap bmp = null;
        try {
            File f = AccountManager.avatarFile(this);
            boolean useImg = AccountManager.prefs(this, MainActivity.PREFS)
                    .getBoolean("wz_avatar_img", false);
            if (useImg && f.exists()) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(f.getAbsolutePath(), o);
                int sample = 1;
                int maxSide = Math.max(o.outWidth, o.outHeight);
                while (maxSide / (sample * 2) >= targetPx * 2) sample *= 2;
                BitmapFactory.Options d = new BitmapFactory.Options();
                d.inSampleSize = sample;
                d.inPreferredConfig = Bitmap.Config.ARGB_8888;
                bmp = BitmapFactory.decodeFile(f.getAbsolutePath(), d);
            }
        } catch (Throwable ignored) { }
        if (bmp != null) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setAdjustViewBounds(false);
            try { iv.setImageBitmap(circleBitmap(bmp, targetPx)); } catch (Throwable t) { iv.setImageBitmap(bmp); }
            box.addView(iv, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            box.setBackground(null);
        } else {
            box.setBackground(roundBg(0xFF2A3040, sizeDp / 2, 0x33FFFFFF, 1));
            TextView tv = new TextView(this);
            SharedPreferences sp = AccountManager.prefs(ProfileActivity.this, MainActivity.PREFS);
            tv.setText(sp.getString("wz_avatar", "😀"));
            tv.setTextSize(sizeDp / 3.4f);
            tv.setGravity(Gravity.CENTER);
            box.addView(tv, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        }
    }

    /** 圆形头像：按目标像素出图，等比铺满裁切（不拉伸），开启双线性过滤 */
    private Bitmap circleBitmap(Bitmap src, int targetPx) {
        int size = Math.max(48, targetPx);
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        pt.setDither(true);
        BitmapShader sh = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        float scale = Math.max(size / (float) src.getWidth(), size / (float) src.getHeight());
        m.setScale(scale, scale);
        m.postTranslate((size - src.getWidth() * scale) / 2f,
                (size - src.getHeight() * scale) / 2f);
        sh.setLocalMatrix(m);
        pt.setShader(sh);
        cv.drawCircle(size / 2f, size / 2f, size / 2f, pt);
        return out;
    }

    // ===== 改名 =====

    private void rename() {
        final SharedPreferences sp = AccountManager.prefs(ProfileActivity.this, MainActivity.PREFS);
        final EditText input = new EditText(this);
        input.setText(sp.getString(MainActivity.KEY_NAME, ""));
        input.setTextColor(UiKit.TEXT);
        input.setTextSize(14);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setPadding(dp(12), 0, dp(12), 0);
        input.setBackground(UiKit.round(0xFF09111A, 8, 0x3DA9C6E8, 1, this));

        final Dialog[] dref = new Dialog[1];
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(UiKit.dialogHeader(this, "改名字", "最多 12 个字", new Runnable() {
            public void run() { if (dref[0] != null) dref[0].dismiss(); }
        }));
        page.addView(UiKit.divider(this));
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20), dp(14), dp(20), dp(10));
        body.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(46)));
        page.addView(body, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setPadding(dp(20), dp(8), dp(20), dp(16));
        TextView cancel = UiKit.button(this, "取消");
        cancel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (dref[0] != null) dref[0].dismiss();
        }});
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        clp.rightMargin = dp(8);
        foot.addView(cancel, clp);
        TextView save = UiKit.primary(this, "保存");
        save.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            String n = input.getText().toString().trim();
            if (n.isEmpty()) { Toast.makeText(ProfileActivity.this, "名字不能为空", Toast.LENGTH_SHORT).show(); return; }
            if (n.length() > 12) n = n.substring(0, 12);
            sp.edit().putString(MainActivity.KEY_NAME, n).apply();
            AccountManager.rename(ProfileActivity.this, AccountManager.currentId(ProfileActivity.this), n);
            AccountSync.touchProfile(ProfileActivity.this);
            refresh();
            if (dref[0] != null) dref[0].dismiss();
        }});
        foot.addView(save, new LinearLayout.LayoutParams(0, dp(44), 1f));
        page.addView(foot);

        Dialog d = UiKit.dialog(this, page, 0.56f, 0.38f);
        dref[0] = d;
    }

    // ===== 换头像 =====

    private void pickImage() {
        try {
            Intent it = new Intent(Intent.ACTION_GET_CONTENT);
            it.setType("image/*");
            it.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(it, "选一张头像"), REQ_PICK);
        } catch (Throwable t) {
            Toast.makeText(this, "打不开相册", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_PICK && res == RESULT_OK && data != null && data.getData() != null) {
            try {
                Uri uri = data.getData();
                InputStream is = getContentResolver().openInputStream(uri);
                Bitmap bmp = BitmapFactory.decodeStream(is);
                if (is != null) is.close();
                if (bmp == null) throw new IllegalStateException("decode null");
                bmp = scaleBitmap(bmp, 768);
                FileOutputStream fos = new FileOutputStream(AccountManager.avatarFile(this));
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
                fos.flush();
                fos.close();
                AccountManager.prefs(ProfileActivity.this, MainActivity.PREFS).edit()
                        .putBoolean("wz_avatar_img", true).apply();
                AccountSync.touchProfile(ProfileActivity.this);
                fillAvatar();
                Toast.makeText(this, "头像已换好", Toast.LENGTH_SHORT).show();
            } catch (Throwable t) {
                Toast.makeText(this, "图片读取失败", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private Bitmap scaleBitmap(Bitmap src, int maxDim) {
        int w = src.getWidth(), h = src.getHeight();
        if (w <= maxDim && h <= maxDim) return src;
        float scale = (float) maxDim / Math.max(w, h);
        return Bitmap.createScaledBitmap(src, (int) (w * scale), (int) (h * scale), true);
    }

    private GradientDrawable roundBg(int color, int radiusDp, int stroke, int strokeW) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (strokeW > 0) g.setStroke(dp(strokeW), stroke);
        return g;
    }

    private FrameLayout.LayoutParams matchParent(int h) {
        return new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, h);
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
