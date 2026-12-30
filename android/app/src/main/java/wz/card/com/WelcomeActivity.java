package wz.card.com;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 首次进入游戏的账号引导：注册新账号 / 登录本机账号 / 导入压缩包。
 *
 * 只在「本机还没有真账号」时由 SplashActivity 拉起来；老用户（有密码或有数据）直接进主菜单。
 * 注册会把系统预建的空账号直接转正，不会留一个空账号在旁边。
 */
public class WelcomeActivity extends Activity {

    private static final int REQ_IMPORT = 311;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        MainActivity.applyOrientation(this);
        Fullscreen.apply(this);
        setContentView(build());
    }

    private int dp(float v) {
        return Math.round(getResources().getDisplayMetrics().density * v + 0.5f);
    }

    private GradientDrawable round(int color, float radius, int stroke, float width) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        if (width > 0) g.setStroke(dp(width), stroke);
        return g;
    }

    private TextView label(String s, float size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private View build() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B0D11);

        View glow = new View(this);
        glow.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x2E5DADE2, 0x00000000}));
        root.addView(glow, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(150)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(24), dp(16), dp(24), dp(12));

        // ===== 顶部品牌 =====
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        ImageView badge = new ImageView(this);
        badge.setImageResource(R.drawable.wz_badge);
        badge.setScaleType(ImageView.ScaleType.FIT_CENTER);
        head.addView(badge, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        TextView name = label("五中装备牌", 21, 0xFFF3F6FB);
        name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        brand.addView(name);
        TextView en = label("W U Z H O N G   E Q U I P M E N T   C A R D S", 7.5f, 0xFF708294);
        brand.addView(en);
        TextView school = label("讷河五中 · 卡牌对战", 10, 0xFF8CA0B4);
        school.setPadding(0, dp(2), 0, 0);
        brand.addView(school);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = dp(12);
        head.addView(brand, blp);

        head.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        TextView ver = label(appVersion(), 9, 0xFF6E7A8E);
        ver.setBackground(round(0x1AFFFFFF, 9, 0x1FFFFFFF, 1));
        ver.setPadding(dp(8), dp(4), dp(8), dp(4));
        head.addView(ver);
        col.addView(head);

        // ===== 主体：左说明 + 右选择 =====
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = dp(12);
        col.addView(body, bodyLp);

        // 左
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER_VERTICAL);
        body.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.36f));

        TextView h1 = label("第一次进来，", 15, 0xFF8CA0B4);
        left.addView(h1);
        TextView h2 = label("先选一个账号", 25, 0xFFF3F6FB);
        h2.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        left.addView(h2);

        TextView desc = label("账号数据只保存在这台手机里，\n不联网、不上传服务器。换手机时，\n用导出的压缩包把数据搬过去。", 11.5f, 0xFF9EAAB6);
        desc.setLineSpacing(dp(3), 1f);
        desc.setPadding(0, dp(8), dp(12), 0);
        left.addView(desc);

        LinearLayout tip = new LinearLayout(this);
        tip.setOrientation(LinearLayout.HORIZONTAL);
        tip.setGravity(Gravity.CENTER_VERTICAL);
        tip.setBackground(round(0x1AFFFFFF, 9, 0x1FFFFFFF, 1));
        tip.setPadding(dp(10), dp(6), dp(10), dp(6));
        TextView tipT = label("账号ID 形如 WZ-C413E6，注册后自动生成", 9.5f, 0xFF96B4D2);
        tip.addView(tipT);
        LinearLayout.LayoutParams tipLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tipLp.topMargin = dp(10);
        tipLp.rightMargin = dp(16);
        left.addView(tip, tipLp);

        LinearLayout steps = new LinearLayout(this);
        steps.setOrientation(LinearLayout.VERTICAL);
        steps.setPadding(0, dp(12), dp(12), 0);
        String[] lines = {
                "① 注册：取个昵称，30 秒开打",
                "② 登录：选本机账号接着玩",
                "③ 换机：导入压缩包恢复数据"
        };
        for (String s : lines) {
            TextView t = label(s, 10.5f, 0xFF8C98A6);
            t.setPadding(0, dp(2), 0, dp(2));
            steps.addView(t);
        }
        left.addView(steps);

        // 右
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.CENTER_VERTICAL);
        body.addView(right, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.64f));

        LinearLayout cards = new LinearLayout(this);
        cards.setOrientation(LinearLayout.HORIZONTAL);
        right.addView(cards, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // 注册卡
        LinearLayout reg = new LinearLayout(this);
        reg.setOrientation(LinearLayout.VERTICAL);
        reg.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable regBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF2E7BC4, 0xFF225E96});
        regBg.setCornerRadius(dp(16));
        regBg.setStroke(dp(1), 0x99A8D4F0);
        reg.setBackground(regBg);

        FrameLayout regIcon = new FrameLayout(this);
        regIcon.setBackground(round(0xF2FFFFFF, 100, 0, 0));
        TextView plus = label("＋", 22, 0xFF1E5FA0);
        plus.setGravity(Gravity.CENTER);
        regIcon.addView(plus, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        reg.addView(regIcon, new LinearLayout.LayoutParams(dp(40), dp(40)));

        TextView regTitle = label("注册新账号", 20, 0xFFFFFFFF);
        regTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        regTitle.setPadding(0, dp(10), 0, 0);
        reg.addView(regTitle);

        TextView regDesc = label("第一次玩？取个昵称\n就能开打。", 11, 0xE6E8F2FA);
        regDesc.setLineSpacing(dp(2), 1f);
        regDesc.setPadding(0, dp(4), 0, 0);
        reg.addView(regDesc);

        TextView tag = label("推荐新玩家", 9, 0xFF1E5FA0);
        tag.setBackground(round(0xEBFFFFFF, 100, 0, 0));
        tag.setPadding(dp(9), dp(3), dp(9), dp(3));
        LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tagLp.topMargin = dp(8);
        reg.addView(tag, tagLp);


        TextView regBtn = label("创建账号  →", 14.5f, 0xFF0C2D55);
        regBtn.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        regBtn.setGravity(Gravity.CENTER);
        regBtn.setBackground(round(0xF5FFFFFF, 100, 0, 0));
        regBtn.setClickable(true);
        regBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showRegister(); }
        });
        LinearLayout.LayoutParams regBtnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
        regBtnLp.topMargin = dp(10);
        reg.addView(regBtn, regBtnLp);

        LinearLayout.LayoutParams regLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        regLp.rightMargin = dp(10);
        cards.addView(reg, regLp);

        // 登录卡
        LinearLayout log = new LinearLayout(this);
        log.setOrientation(LinearLayout.VERTICAL);
        log.setPadding(dp(16), dp(14), dp(16), dp(14));
        log.setBackground(round(0xFF11141A, 16, 0x2AFFFFFF, 1));

        FrameLayout logIcon = new FrameLayout(this);
        logIcon.setBackground(round(0x12FFFFFF, 100, 0x3DFFFFFF, 1));
        TextView arrow = label("→", 18, 0xFFC4DAF0);
        arrow.setGravity(Gravity.CENTER);
        logIcon.addView(arrow, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        log.addView(logIcon, new LinearLayout.LayoutParams(dp(40), dp(40)));

        TextView logTitle = label("登录已有账号", 20, 0xFFF2F5FA);
        logTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        logTitle.setPadding(0, dp(10), 0, 0);
        log.addView(logTitle);

        TextView logDesc = label("选一个本机账号，\n接着玩。", 11, 0xFFB0BCC8);
        logDesc.setLineSpacing(dp(2), 1f);
        logDesc.setPadding(0, dp(4), 0, 0);
        log.addView(logDesc);

        TextView accCount = label(accountCountText(), 9, 0xFF7F8B9E);
        accCount.setPadding(0, dp(8), 0, 0);
        log.addView(accCount);

        TextView phantom = label("推荐新玩家", 9, 0xFF1E5FA0);
        phantom.setVisibility(View.INVISIBLE);
        phantom.setBackground(round(0xEBFFFFFF, 100, 0, 0));
        phantom.setPadding(dp(9), dp(3), dp(9), dp(3));
        LinearLayout.LayoutParams phantomLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        phantomLp.topMargin = dp(8);
        log.addView(phantom, phantomLp);

        TextView logBtn = label("选择账号登录  →", 14.5f, 0xFFFFFFFF);
        logBtn.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        logBtn.setGravity(Gravity.CENTER);
        logBtn.setBackground(round(0xFF2E7BC4, 100, 0, 0));
        logBtn.setClickable(true);
        logBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showLogin(); }
        });
        LinearLayout.LayoutParams logBtnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
        logBtnLp.topMargin = dp(10);
        log.addView(logBtn, logBtnLp);

        cards.addView(log, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        // 导入条
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), 0, dp(14), 0);
        bar.setBackground(round(0xFF14181F, 13, 0x5A5DADE2, 1));
        bar.setClickable(true);
        bar.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pickImport(); }
        });

        TextView barA = label("换手机了？", 13, 0xFFBBD3EC);
        barA.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        bar.addView(barA);
        TextView barB = label("用之前导出的压缩包恢复数据", 11, 0xFFCDDAE8);
        barB.setPadding(dp(8), 0, 0, 0);
        bar.addView(barB);
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView barC = label("导入账号数据  →", 12.5f, 0xFF9FD0F0);
        barC.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        bar.addView(barC);

        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        barLp.topMargin = dp(10);
        right.addView(bar, barLp);

        // 弹性占位：屏幕高度够时把页脚压到底部，不够时会被挤掉、整页改为可滚动
        col.addView(new View(this), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // ===== 页脚 =====
        TextView foot = label("账号数据只保存在本机 · 不上传服务器 · 换手机用导出的压缩包搬过去", 9.5f, 0xFF6E7A8E);
        LinearLayout.LayoutParams footLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        footLp.topMargin = dp(8);
        col.addView(foot, footLp);

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        sv.addView(col, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        return root;
    }

    private String appVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "";
        }
    }

    /** 登录卡上那行小字：本机有几个能选的账号 */
    private String accountCountText() {
        int n = realAccounts().size();
        if (n <= 0) return "本机还没有账号";
        return "本机已有 " + n + " 个账号，点按钮选择";
    }

    private List<AccountManager.Account> realAccounts() {
        List<AccountManager.Account> out = new ArrayList<AccountManager.Account>();
        for (AccountManager.Account a : AccountManager.list(this)) {
            if (!AccountManager.isBlankAccount(this, a.id)) out.add(a);
        }
        return out;
    }

    // ===== 注册 =====

    private void showRegister() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), 0);

        final EditText name = new EditText(this);
        name.setHint("账号昵称（最多 12 字）");
        name.setSingleLine(true);
        name.setInputType(InputType.TYPE_CLASS_TEXT);
        name.setTextColor(0xFFE6EDF6);
        name.setHintTextColor(0xFF5F6B7E);
        box.addView(name);

        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("注册新账号")
                .setView(box)
                .setPositiveButton("创建", null)
                .setNegativeButton("取消", null)
                .create();
        d.show();
        Fullscreen.applyDialog(this, d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String n = name.getText().toString().trim();
                String id = AccountManager.register(WelcomeActivity.this, n);
                if (id == null || id.length() == 0) { toast("创建失败，再试一次"); return; }
                AccountManager.switchTo(WelcomeActivity.this, id);
                AccountManager.markWelcomeDone(WelcomeActivity.this);
                UiSound.logon(WelcomeActivity.this);
                d.dismiss();
                toast("账号已创建：" + AccountManager.current(WelcomeActivity.this).name);
                goMain();
            }
        });
    }

    // ===== 登录 =====

    private void showLogin() {
        final List<AccountManager.Account> all = realAccounts();
        if (all.isEmpty()) {
            AlertDialog d = new AlertDialog.Builder(this)
                    .setTitle("本机还没有账号")
                    .setMessage("这台手机上还没注册过账号。可以新注册一个，或者用另一台手机导出的压缩包恢复数据。")
                    .setPositiveButton("注册新账号", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) { showRegister(); }
                    })
                    .setNegativeButton("导入压缩包", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) { pickImport(); }
                    })
                    .create();
            Fullscreen.applyDialog(this, d);
            d.show();
            return;
        }

        String[] items = new String[all.size()];
        for (int i = 0; i < all.size(); i++) {
            AccountManager.Account a = all.get(i);
            items[i] = a.name + "　·　" + a.id;
        }
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("选择要登录的账号")
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) { login(all.get(which)); }
                })
                .setNegativeButton("取消", null)
                .create();
        Fullscreen.applyDialog(this, d);
        d.show();
    }

    private void login(final AccountManager.Account a) {
        doLogin(a, "");
    }

    private void doLogin(AccountManager.Account a, String pwd) {
        AccountManager.switchTo(this, a.id);
        AccountManager.markWelcomeDone(this);
        UiSound.logon(this);
        toast("已登录：" + a.name);
        goMain();
    }

    private void styleInput(EditText e) {
        e.setHintTextColor(0xFF5F6B7E);
        e.setTextColor(0xFFE6EDF6);
        e.setTextSize(13);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        e.setPadding(dp(12), dp(8), dp(12), dp(8));
    }

    // ===== 导入 =====

    private void pickImport() {
        Intent it;
        if (Build.VERSION.SDK_INT >= 19) {
            it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            it.addCategory(Intent.CATEGORY_OPENABLE);
            it.setType("*/*");
        } else {
            it = new Intent(Intent.ACTION_GET_CONTENT);
            it.setType("*/*");
        }
        try {
            startActivityForResult(it, REQ_IMPORT);
        } catch (Throwable t) {
            toast("这台手机没有文件选择器：" + t);
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_IMPORT || res != RESULT_OK || data == null || data.getData() == null) return;
        runImport(data.getData(), null);
    }

    private void runImport(final Uri uri, final String pwd) {
        toast("正在读取压缩包…");
        new Thread(new Runnable() {
            public void run() {
                AccountSync.Result r;
                try {
                    InputStream in = getContentResolver().openInputStream(uri);
                    if (in == null) throw new Exception("打不开这个文件");
                    try {
                        r = AccountSync.importAccount(WelcomeActivity.this, in, pwd);
                    } finally {
                        try { in.close(); } catch (Exception ignored) {}
                    }
                } catch (Throwable t) {
                    r = new AccountSync.Result();
                    r.message = "导入失败：" + t;
                }
                final AccountSync.Result res = r;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (res.ok) {
                            // 导入 = 新账号会新建并切过去；同一账号只合并，不重复刷数据
                            AccountManager.markWelcomeDone(WelcomeActivity.this);
                            AlertDialog d = new AlertDialog.Builder(WelcomeActivity.this)
                                    .setTitle("导入成功")
                                    .setMessage(res.message + "\n\n当前账号：" + AccountManager.current(WelcomeActivity.this).name)
                                    .setPositiveButton("进入游戏", new DialogInterface.OnClickListener() {
                                        public void onClick(DialogInterface d, int w) { goMain(); }
                                    })
                                    .setCancelable(false)
                                    .create();
                            Fullscreen.applyDialog(WelcomeActivity.this, d);
                            d.show();
                        } else {
                            AlertDialog d = new AlertDialog.Builder(WelcomeActivity.this)
                                    .setTitle("导入失败")
                                    .setMessage(res.message)
                                    .setPositiveButton("重试", new DialogInterface.OnClickListener() {
                                        public void onClick(DialogInterface d, int w) { pickImport(); }
                                    })
                                    .setNegativeButton("取消", null)
                                    .create();
                            Fullscreen.applyDialog(WelcomeActivity.this, d);
                            d.show();
                        }
                    }
                });
            }
        }).start();
    }

    // ===== 收尾 =====

    private void goMain() {
        Intent i = new Intent(this, MainActivity.class);
        startActivity(i);
        overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
        finish();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
