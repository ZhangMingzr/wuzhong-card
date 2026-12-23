package wz.card.com;

import android.app.Activity;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 更新公告：更新后第一次打开游戏弹一次，关掉之后（按版本号记）再也不弹。
 * 文案写在 TITLES / DETAILS 里，换版本只改 NOTICE_KEY 和这两组字。
 */
public class UpdateNotice {

    /** 这一版公告的标识：改版本时换成新版本号，老标记自动失效 */
    private static final String NOTICE_KEY = "2.3.174";
    private static String keyCache = null;
    private static final String PREFS = "wz_notice";

    private static final String[] TITLES = new String[]{
            "正式版同步到测试版 2.3.174 的全部内容",
            "市场卖牌不再弹回最顶",
            "卖空的牌立刻消失",
            "卖牌一键「最大」",
            "仓库取牌、训练场加标签也不回顶",
            "垃圾桶：摸3张再翻出垃圾桶盖",
            "超级棉手套：只能拿团刊换",
            "跑操音乐听死",
            "口罩防魔改成永久",
            "有人死了，被控不再按六个人算",
            "三个AI各有自己的头像",
            "广播控制器换新《运动员进行曲》"
    };

    private static final String[] DETAILS = new String[]{
            "这一版安卓正式版用的是和测试版同一条代码，测试版 2.3.174 之前改过的规则、修过的毛病全部带过来了，下面一条一条列。",
            "市场中间那段网格不再交给系统表格控件，位置由自己记着：卖完牌、点一张牌看详情、买牌、仓库提取都不会再被弹回列表最顶，还停在你刚翻到的那一屏。只有切买牌卖牌仓库、换筛选、改排序、改搜索词时才回最上，那时候列表内容本来就换了。",
            "卖到 0 张的牌当场从列表里消失，不留灰格、不占位置；接着卖同一张，选中会接在原来那一格上。",
            "数量那一行加号右边多了个橙色「最大」按钮，一下按仓库持有全填上（买牌那边是按五中币能买多少张），数量上限从 99 提到 999。",
            "仓库拿完牌、训练场加完标签都保持原来的滚动位置，不再回到顶部。",
            "【垃圾桶】翻垃圾摸 3 张牌，之后顺手再从桶里翻出一个【垃圾桶盖】一起进手牌，这是明写的新设定，日志会写某某顺手从垃圾桶里翻出一个【垃圾桶盖】。",
            "【超级棉手套】市场里五中币买不到，只能拿 1 个【团刊】换 1 张，兑换不花五中币，仓库里没团刊就换不动；卖出去固定 95 五中币，不按星级折算。",
            "跑操音乐不再显示 99 伤害，日志直接写把某某听死；对面出防御牌挡下就完全没事，不防不管多少血都是必死，被控没法防御的人同样只听死。",
            "【口罩】防魔改成永久，戴上一直有效，被魔法伤害打中才脱落，物理伤害不摘。",
            "有人被打死以后，被控只剩活着的人轮流算，不再按六个人整圈往下跳。",
            "烈焰鸟、铁管生、蓝精灵三个 AI 各用自己那张单独头像，其余 AI 还是默认小人。",
            "广播控制器把人控住时放的《运动员进行曲》换成新版，节奏和旋律跟原来那条视频一致，能循环播满全场。"
    };

    /** 公告标记：直接用安装包的 versionName，正式版和测试版各记各的，升版自动重置 */
    private static String key(Activity a) {
        if (keyCache != null) return keyCache;
        String v = null;
        try {
            v = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
        } catch (Throwable ignored) { }
        keyCache = (v == null || v.length() == 0) ? NOTICE_KEY : v;
        return keyCache;
    }

    /** 版本胶囊直接读安装包的 versionName，升版后不用再回来手改 */
    private static String versionTag(Activity a) {
        try {
            String v = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
            if (v != null && v.length() > 0) return "v" + v;
        } catch (Throwable ignored) { }
        return "v" + NOTICE_KEY;
    }

    public static void showIfNeeded(final Activity a) {
        if (a == null || a.isFinishing()) return;
        SharedPreferences p = a.getSharedPreferences(PREFS, Activity.MODE_PRIVATE);
        String k = key(a);
        if (k.equals(p.getString("seen", ""))) return;
        try {
            show(a, p);
        } catch (Throwable ignored) {
        }
    }

    private static int dp(Activity a, float v) {
        return (int) (v * a.getResources().getDisplayMetrics().density + 0.5f);
    }

    private static GradientDrawable round(Activity a, int color, float radiusDp, int stroke, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(a, radiusDp));
        if (stroke != 0) g.setStroke(Math.max(1, dp(a, strokeDp)), stroke);
        return g;
    }

    private static void show(final Activity a, final SharedPreferences p) {
        final String k = key(a);
        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setCanceledOnTouchOutside(false);

        // 整屏压暗
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.TRANSPARENT);   // 周围纯透明：主菜单原样透出来

        // 卡片
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(a, 0xFF14171D, 16, 0x33FFFFFF, 1));
        card.setPadding(dp(a, 18), dp(a, 16), dp(a, 18), dp(a, 14));
        card.setElevation(dp(a, 14));   // 透明底色上靠阴影托出层次

        // ===== 顶部：标题 + 版本胶囊 + 关闭 =====
        LinearLayout head = new LinearLayout(a);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titles = new LinearLayout(a);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView t1 = new TextView(a);
        t1.setText("更新公告");
        t1.setTextSize(18);
        t1.setTextColor(0xFFF2F6FF);
        t1.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        TextView t2 = new TextView(a);
        t2.setText("本次更新内容");
        t2.setTextSize(10.5f);
        t2.setTextColor(0xFF8A94A6);
        titles.addView(t1);
        titles.addView(t2);
        head.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView ver = new TextView(a);
        ver.setText(versionTag(a));
        ver.setTextSize(10);
        ver.setTextColor(0xFFFFCE6C);
        ver.setPadding(dp(a, 8), dp(a, 3), dp(a, 8), dp(a, 3));
        ver.setBackground(round(a, 0x22FFCE6C, 9, 0x55FFCE6C, 1));
        head.addView(ver);

        TextView close = new TextView(a);
        close.setText("×");
        close.setTextSize(16);
        close.setTextColor(0xFFE6EDF6);
        close.setGravity(Gravity.CENTER);
        close.setBackground(round(a, 0x1AFFFFFF, 14, 0x33FFFFFF, 1));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(a, 28), dp(a, 28));
        clp.leftMargin = dp(a, 10);
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                markSeen(p, k);
                d.dismiss();
            }
        });
        head.addView(close, clp);
        card.addView(head);

        // 分隔线
        View line = new View(a);
        line.setBackgroundColor(0x1FFFFFFF);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(a, 1)));
        llp.topMargin = dp(a, 12);
        llp.bottomMargin = dp(a, 4);
        card.addView(line, llp);

        // ===== 内容（可滚动） =====
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, dp(a, 8), 0, dp(a, 8));

        for (int i = 0; i < TITLES.length; i++) {
            LinearLayout item = new LinearLayout(a);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(dp(a, 12), dp(a, 9), dp(a, 12), dp(a, 9));
            item.setBackground(round(a, 0x14FFFFFF, 10, 0x1AFFFFFF, 1));

            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            TextView no = new TextView(a);
            no.setText(String.valueOf(i + 1));
            no.setTextSize(10);
            no.setTextColor(0xFF11151C);
            no.setGravity(Gravity.CENTER);
            no.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            no.setBackground(round(a, UiKit.ORANGE, 9, 0, 0));
            row.addView(no, new LinearLayout.LayoutParams(dp(a, 18), dp(a, 18)));

            TextView name = new TextView(a);
            name.setText(TITLES[i]);
            name.setTextSize(12.5f);
            name.setTextColor(0xFFE6EDF6);
            name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.leftMargin = dp(a, 8);
            row.addView(name, nlp);
            item.addView(row);

            TextView detail = new TextView(a);
            detail.setText(DETAILS[i]);
            detail.setTextSize(10.5f);
            detail.setTextColor(0xFFAEB6C6);
            detail.setLineSpacing(dp(a, 3), 1f);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.leftMargin = dp(a, 26);
            dlp.topMargin = dp(a, 4);
            item.addView(detail, dlp);

            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ilp.topMargin = i == 0 ? 0 : dp(a, 7);
            body.addView(item, ilp);
        }

        ScrollView sc = new ScrollView(a);
        sc.setVerticalScrollBarEnabled(true);
        sc.addView(body);
        card.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ===== 底部 =====
        TextView tip = new TextView(a);
        tip.setText("这个公告只在更新后第一次打开时出现，关掉后不再弹出。");
        tip.setTextSize(9);
        tip.setTextColor(0xFF6E7A8E);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(a, 6);
        card.addView(tip, tlp);

        TextView ok = new TextView(a);
        ok.setText("知道了");
        ok.setTextSize(13);
        ok.setTextColor(Color.WHITE);
        ok.setGravity(Gravity.CENTER);
        ok.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        ok.setBackground(round(a, UiKit.ORANGE, 12, 0, 0));
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                markSeen(p, k);
                d.dismiss();
            }
        });
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 44));
        olp.topMargin = dp(a, 8);
        card.addView(ok, olp);

        LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams(
                (int) (a.getResources().getDisplayMetrics().widthPixels * 0.68f), 0);
        root.addView(card, clp2);

        d.setContentView(root);
        Window w = d.getWindow();
        if (w != null) {
            // 不用系统自带的压暗（FLAG_DIM_BEHIND），半透明交给上面的 root 背景
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setBackgroundDrawableResource(android.R.color.transparent);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.setDimAmount(0f);
        }
        d.show();
        if (w != null) w.setDimAmount(0f);

        // 设置完 show 之后再定高度，避免 measure 前拿不到屏高
        int h = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.80f);
        ViewGroup.LayoutParams lp = card.getLayoutParams();
        if (lp != null) {
            lp.height = h;
            card.setLayoutParams(lp);
        }
    }

    private static void markSeen(SharedPreferences p, String k) {
        try {
            p.edit().putString("seen", k).commit();
        } catch (Throwable ignored) {
        }
    }
}
