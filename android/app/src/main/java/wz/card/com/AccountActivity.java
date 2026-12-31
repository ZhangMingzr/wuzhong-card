package wz.card.com;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/**
 * 账号与数据：
 * ① 多账号（一台手机存几个账号，点一下就切，像微信）
 * ② 导出压缩包 / 导入（不设密码加密）
 */
public class AccountActivity extends Activity {

    private static final int REQ_EXPORT = 301;
    private static final int REQ_IMPORT = 302;

    private TextView status;
    private TextView headName;
    private TextView headId;
    private LinearLayout accountList;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Fullscreen.apply(this);
        setContentView(build());
        refreshAll();
    }

    @Override
    protected void onResume() {
        super.onResume();
        MenuMusic.ensure(this);
        refreshAll();
    }

    private int dp(int v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }

    private GradientDrawable roundBg(int color, int radius, int stroke, int width) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        if (width > 0) g.setStroke(dp(width), stroke);
        return g;
    }

    private TextView button(String text, boolean primary) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(14);
        b.setGravity(Gravity.CENTER);
        b.setPadding(0, dp(11), 0, dp(11));
        if (primary) {
            b.setTextColor(0xFFFFFFFF);
            b.setBackground(roundBg(0xFF2E7BC4, 12, 0x00FFFFFF, 0));
        } else {
            b.setTextColor(0xFFBBD3EC);
            b.setBackground(roundBg(0x2E2E7BC4, 12, 0x46537FC2, 1));
        }
        b.setClickable(true);
        return b;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(13), dp(16), dp(13));
        c.setBackground(roundBg(0xFF11141A, 14, 0x22FFFFFF, 1));
        return c;
    }

    private TextView label(String s, int size, int color) {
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
                new int[]{0x1F5DADE2, 0x00000000}));
        root.addView(glow, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(180)));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(18), dp(10), dp(18), dp(6));

        FrameLayout back = new FrameLayout(this);
        back.setBackground(roundBg(0xFF181C24, 22, 0x33FFFFFF, 1));
        back.setClickable(true);
        TextView arrow = new TextView(this);
        arrow.setText("‹");
        arrow.setTextSize(24);
        arrow.setTextColor(0xFFE6EDF6);
        arrow.setGravity(Gravity.CENTER);
        back.addView(arrow, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        top.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("账号与数据");
        title.setTextSize(21);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setTextColor(0xFFF2F5FA);
        titleBox.addView(title);
        TextView sub = new TextView(this);
        sub.setText("ACCOUNTS");
        sub.setTextSize(9);
        sub.setTextColor(0xFF6E7A8E);
        titleBox.addView(sub);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(12);
        top.addView(titleBox, tlp);

        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(56));
        topLp.gravity = Gravity.TOP;
        top.setBackgroundColor(0xFF0B0D11);
        root.addView(top, topLp);

        ScrollView sv = new ScrollView(this);
        FrameLayout.LayoutParams svLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        svLp.topMargin = dp(60);
        svLp.bottomMargin = dp(8);
        root.addView(sv, svLp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(6), dp(20), dp(20));
        sv.addView(col, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        // 当前账号
        LinearLayout cur = card();
        headName = label("", 18, 0xFFF2F5FA);
        headName.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        cur.addView(headName);
        headId = label("", 11, 0xFF7F8B9E);
        headId.setPadding(0, dp(5), 0, dp(10));
        cur.addView(headId);

        LinearLayout curBtns = new LinearLayout(this);
        curBtns.setOrientation(LinearLayout.HORIZONTAL);
        TextView newAcc = button("＋ 新建账号", false);
        curBtns.addView(newAcc, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        cur.addView(curBtns);
        newAcc.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showCreateAccount(); }
        });

        LinearLayout.LayoutParams curLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        curLp.bottomMargin = dp(12);
        col.addView(cur, curLp);

        // 账号列表
        LinearLayout listCard = card();
        listCard.addView(label("本机账号", 15, 0xFFF2F5FA));
        TextView listTip = label("点一下就切过去，数据各存各的，互不影响。", 11, 0xFF7F8B9E);
        listTip.setPadding(0, dp(5), 0, dp(8));
        listCard.addView(listTip);
        accountList = new LinearLayout(this);
        accountList.setOrientation(LinearLayout.VERTICAL);
        listCard.addView(accountList);
        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        listLp.bottomMargin = dp(12);
        col.addView(listCard, listLp);

        // 导出
        LinearLayout exCard = card();
        exCard.addView(label("导出账号数据", 15, 0xFFF2F5FA));
        TextView exTip = label("导出当前账号为一个 zip 压缩包，换机时用它把数据搬过去。", 11, 0xFF7F8B9E);
        exTip.setPadding(0, dp(6), 0, dp(8));
        exCard.addView(exTip);

        TextView exportBtn = button("导出压缩包", true);
        LinearLayout.LayoutParams eblp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        eblp.topMargin = dp(12);
        exCard.addView(exportBtn, eblp);
        exportBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { doExport(); }
        });
        LinearLayout.LayoutParams exLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        exLp.bottomMargin = dp(12);
        col.addView(exCard, exLp);

        // 导入
        LinearLayout imCard = card();
        imCard.addView(label("导入账号数据", 15, 0xFFF2F5FA));
        TextView imTip = label("选一个导出的 zip 直接导入。本机没有这个账号就新增一个并切过去；已经有就按新旧合并，旧的不会顶掉新的（币花完再导同一个包不会刷回来）。", 11, 0xFF7F8B9E);
        imTip.setPadding(0, dp(6), 0, dp(8));
        imCard.addView(imTip);
        TextView importBtn = button("选择压缩包导入", false);
        imCard.addView(importBtn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        importBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { doPickImport(); }
        });
        LinearLayout.LayoutParams imLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        imLp.bottomMargin = dp(12);
        col.addView(imCard, imLp);

        status = label("", 11, 0xFF7F8B9E);
        status.setPadding(dp(4), 0, dp(4), 0);
        col.addView(status);

        TextView foot = label("账号数据只含昵称头像、五中币、仓库、生涯战绩、段位，不含设置和对局录像。导入前会自动备份一份本机旧数据。", 10, 0xFF5F6B7E);
        foot.setPadding(dp(4), dp(10), dp(4), 0);
        col.addView(foot);

        return root;
    }

    private void refreshAll() {
        AccountManager.Account a = AccountManager.current(this);
        if (headName != null) headName.setText(a.name);
        if (headId != null) {
            headId.setText("ID " + a.id + "　·　建号第 " + Stats.days(this) + " 天");
        }
        if (status != null) {
            long t = AccountSync.lastTransfer(this);
            status.setText(t > 0 ? "上次导出/导入：" + AccountSync.stamp(t) : "还没有导出或导入过");
        }
        refreshList();
    }

    private void refreshList() {
        if (accountList == null) return;
        accountList.removeAllViews();
        List<AccountManager.Account> all = AccountManager.list(this);
        String cur = AccountManager.currentId(this);
        for (final AccountManager.Account a : all) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            boolean isCur = a.id.equals(cur);
            row.setBackground(roundBg(isCur ? 0x332E7BC4 : 0x1AFFFFFF, 10, isCur ? 0x66537FC2 : 0x22FFFFFF, 1));

            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            TextView n = label(a.name + (isCur ? "　·　当前" : ""), 14, isCur ? 0xFFBBD3EC : 0xFFE6EDF6);
            TextView s = label(a.id, 10, 0xFF6E7A8E);
            txt.addView(n);
            txt.addView(s);
            row.addView(txt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            if (!isCur) {
                TextView sw = new TextView(this);
                sw.setText("切换");
                sw.setTextSize(12);
                sw.setTextColor(0xFF9FD0F0);
                sw.setPadding(dp(14), dp(6), dp(14), dp(6));
                sw.setBackground(roundBg(0x2E2E7BC4, 10, 0x46537FC2, 1));
                sw.setClickable(true);
                sw.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { switchAccount(a); }
                });
                row.addView(sw);
            }

            // 删除：一直显示，删到唯一账号时确认后清空回引导页
            {
                TextView del = new TextView(this);
                del.setText("删除");
                del.setTextSize(12);
                del.setTextColor(0xFFE08A8A);
                del.setPadding(dp(12), dp(6), dp(12), dp(6));
                del.setBackground(roundBg(0x22C0392B, 10, 0x44C0392B, 1));
                del.setClickable(true);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                dlp.leftMargin = dp(8);
                del.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { confirmDelete(a); }
                });
                row.addView(del, dlp);
            }

            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = dp(7);
            accountList.addView(row, rlp);
        }
    }

    // ===== 账号操作 =====

    private void confirmDelete(final AccountManager.Account a) {
        final boolean only = AccountManager.list(this).size() <= 1;
        String msg = only
                ? "这是本机唯一的账号。\n删掉它，五中币、仓库、战绩、卡牌会一起清空，然后回到「先选一个账号」的引导页。\n\n确定要清空吗？"
                : "这个账号的五中币、仓库、战绩、段位会一起删掉，删了找不回来。";
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("删除账号「" + a.name + "」")
                .setMessage(msg)
                .setPositiveButton(only ? "清空" : "删除", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (only) {
                            // 造一个空壳顶上，删掉真账号，再把「进过引导页」的标记清掉 → 回引导页
                            UiSound.shutdown(AccountActivity.this);
                            String shell = AccountManager.create(AccountActivity.this, "我的账号");
                            getSharedPreferences("wz_prefs_" + shell, MODE_PRIVATE).edit()
                                    .remove(MainActivity.KEY_NAME).commit();
                            AccountManager.switchTo(AccountActivity.this, shell);
                            AccountManager.delete(AccountActivity.this, a.id);
                            AccountManager.resetWelcome(AccountActivity.this);
                            try {
                                Intent i = new Intent(AccountActivity.this, WelcomeActivity.class);
                                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                                startActivity(i);
                            } catch (Throwable ignored) {}
                            finish();
                            return;
                        }
                        boolean isCur = a.id.equals(AccountManager.currentId(AccountActivity.this));
                        boolean ok = AccountManager.delete(AccountActivity.this, a.id);
                        if (!ok) { toast("至少要留一个账号"); return; }
                        UiSound.shutdown(AccountActivity.this);
                        toast("已删除「" + a.name + "」");
                        if (isCur) restartApp(); else refreshAll();
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        Fullscreen.applyDialog(this, d);
        d.show();
    }

    private void switchAccount(final AccountManager.Account a) {
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("切换到「" + a.name + "」")
                .setMessage("切换后数据各算各的，互不影响。")
                .setPositiveButton("切换", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        AccountManager.switchTo(AccountActivity.this, a.id);
                        UiSound.logon(AccountActivity.this);
                        restartApp();
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        Fullscreen.applyDialog(this, d);
        d.show();
    }

    private void showCreateAccount() {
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
                .setTitle("新建账号")
                .setView(box)
                .setPositiveButton("创建并切换", null)
                .setNegativeButton("取消", null)
                .create();
        d.show();
        Fullscreen.applyDialog(this, d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String n = name.getText().toString().trim();
                String id = AccountManager.create(AccountActivity.this, n);
                AccountManager.switchTo(AccountActivity.this, id);
                UiSound.logon(AccountActivity.this);
                toast("账号已创建，正在切换…");
                restartApp();
            }
        });
    }

    private void restartApp() {
        try {
            Intent i = new Intent(this, SplashActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(i);
        } catch (Throwable ignored) {}
        finish();
    }

    // ===== 导出 =====

    private void doExport() {
        if (Build.VERSION.SDK_INT >= 19) {
            Intent it = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            it.addCategory(Intent.CATEGORY_OPENABLE);
            it.setType("application/zip");
            it.putExtra(Intent.EXTRA_TITLE, AccountSync.defaultFileName());
            try {
                startActivityForResult(it, REQ_EXPORT);
                return;
            } catch (Throwable ignored) {}
        }
        try {
            File dir = getExternalFilesDir("账号导出");
            if (dir == null) dir = new File(getFilesDir(), "账号导出");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, AccountSync.defaultFileName());
            AccountSync.exportToFile(this, f, null);
            refreshAll();
            toast("已导出到：" + f.getAbsolutePath());
        } catch (Throwable t) {
            toast("导出失败：" + t);
        }
    }

    private void writeToUri(final Uri uri) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    OutputStream os = getContentResolver().openOutputStream(uri);
                    if (os == null) throw new Exception("无法写入所选位置");
                    try {
                        AccountSync.export(AccountActivity.this, os, null);
                    } finally {
                        try { os.close(); } catch (Exception ignored) {}
                    }
                    runOnUiThread(new Runnable() {
                        public void run() {
                            refreshAll();
                            toast("导出成功");
                        }
                    });
                } catch (final Throwable t) {
                    runOnUiThread(new Runnable() {
                        public void run() { toast("导出失败：" + t); }
                    });
                }
            }
        }).start();
    }

    // ===== 导入 =====

    private void doPickImport() {
        Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        it.addCategory(Intent.CATEGORY_OPENABLE);
        it.setType("*/*");
        try {
            startActivityForResult(it, REQ_IMPORT);
        } catch (Throwable t) {
            toast("这台手机没有文件选择器：" + t);
        }
    }

    private void runImport(final Uri uri) {
        toast("正在读取压缩包…");
        new Thread(new Runnable() {
            public void run() {
                AccountSync.Result r;
                try {
                    InputStream in = getContentResolver().openInputStream(uri);
                    if (in == null) throw new Exception("打不开这个文件");
                    try {
                        r = AccountSync.importAccount(AccountActivity.this, in, null);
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
                            refreshAll();
                            AlertDialog.Builder b = new AlertDialog.Builder(AccountActivity.this)
                                    .setTitle("导入成功")
                                    .setMessage(res.message)
                                    .setCancelable(false);
                            if (res.created) {
                                b.setPositiveButton("切换到新账号", new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface d, int w) { restartApp(); }
                                });
                            } else {
                                b.setPositiveButton("知道了", null);
                            }
                            AlertDialog d = b.create();
                            Fullscreen.applyDialog(AccountActivity.this, d);
                            d.show();
                        } else {
                            AlertDialog d = new AlertDialog.Builder(AccountActivity.this)
                                    .setTitle("导入失败")
                                    .setMessage(res.message)
                                    .setPositiveButton("知道了", null)
                                    .create();
                            Fullscreen.applyDialog(AccountActivity.this, d);
                            d.show();
                        }
                    }
                });
            }
        }).start();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (req == REQ_EXPORT) {
            writeToUri(uri);
        } else if (req == REQ_IMPORT) {
            runImport(uri);
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
