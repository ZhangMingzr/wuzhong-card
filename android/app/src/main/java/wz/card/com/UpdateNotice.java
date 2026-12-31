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
    private static final String NOTICE_KEY = "2.3.177k";
    private static String keyCache = null;
    private static final String PREFS = "wz_notice";

    private static final String[] TITLES = new String[]{
            "按钮、面板、弹窗改成拟物立体",
            "按键手感与弹窗回弹",
            "受击反馈按伤害分档",
            "防御分成三种表现",
            "控人 / 回血 / 穿戴各有专属提示",
            "出牌飞行重做：真飞过去再砸下",
            "修 502 胶水：螺丝刀拆掉后不再被控",
            "按键音已去掉",
            "拖拉机和铲车共用一个音效",
            "钓钩尺：挂着装备的增益也能钩走",
            "糖纸规则与两个新特效",
            "被控节奏对齐网页版：不再刚控上就秒解",
            "新增 2027 新年答题活动",
            "修战场牌越打越小",
            "训练场能给 AI 换头像",
            "修活动中心列表不能滑动",
            "缺贴图的牌显示占位牌面",
            "修训练场本人头像不显示",
            "铲车装备挂「铲雪」标签",
            "极寒冷坏牌可点出但挡不住"
    };

    private static final String[] DETAILS = new String[]{
            "按钮改成上亮下暗的凸起键，按下凹陷并缩一下；面板换成带极淡亚麻纹的凸起圆角，主菜单五行错峰入场。战场牌下面垫了一层托座（上沿高光、下沿厚边、带投影），牌看着是放在桌上，不再像贴图。",
            "所有按钮、菜单行、头像、开始对战都有按压缩放：按下 0.96，抬手回弹到 1.03 再回正。弹窗入场改成 0.94→1.06→1.0 回弹，像卡片从桌面浮起来。",
            "受击按伤害分档：轻伤小爆点、中伤加震动 30ms、重伤（≥5）大爆点带金描边、震动 60ms 两段；伤害数字按轻/中/重分字号，先弹一下再上浮。",
            "格挡是蓝白盾环外扩加火星，软防是灰蓝波纹向内收，闪避是目标侧身让开、留残影并飘「Miss」，三者在局内能一眼分清。",
            "被控的人会亮一圈紫环加两条定身横杠；回血是绿字 +N 配绿色光点上浮；穿戴类牌打出时牌位收一圈金环并轻轻上扬。",
            "出牌先向后撤一点再射出去，飞得远的会留拖尾；飞行时长按距离分档，落点放大→下压→回正的挤压回弹，不再是一路平移过去。",
            "这是真 bug：用螺丝刀挡 502 胶水这类控制牌时，牌虽然被拆掉了，控制仍然结算到身上。现在拆掉控制牌后控制一起作废，两张都进弃牌堆，日志写明「控制被挡掉」。",
            "按钮、菜单、模式页点击不再出声，只保留按压的视觉回弹；命中、防御、各牌专属音效不变，BGM 不变。",
            "拖拉机、屎一样的铲车改用同一个音效，出牌就响：打没打出伤害、被小苏打滑飞、极寒里滑飞或冻坏，都照样放这一声（「新版音效」开关关掉时按设置不出专属音）。",
            "以前钓钩尺只认伤害、物防、免魔、免控、弹药这些数字，挂在身上的装备（370安全卫士、免魔口罩和耳机、跟我跑、反弹甲、物防装）被当成「没有增益」，钩了报空。现在装备类增益也能钩走：装备牌连同效果一起转到你场上，对方那一份同步撤掉；免死复活件和五中战旗不动。",
            "大样糖、小样糖改成只有第一次吃这张糖时剥下一张【糖纸】收进手里，之后再吃不再给（原来 50% 中奖返糖的口子关掉）；剥到糖纸时头像上飘金色「＋糖纸」并收一圈金环。糖纸扔出去也有受击特效了：糖纸从扔的人手里翻着飞过去落到对方头上，炸开一把碎纸屑，对方被糊得左右晃一下、身上压一层暖白光。",
            "被控的节奏按 1.5.1 网页版对齐：被控者要等到控他的人下一回合打完牌或选择不出之后，控制才解除，不会刚挂上就秒解；多层控制按层依次耗完。被控期间不能主动出牌、也不能防御，硬吃伤害。",
            "活动中心新增「新年答题」：到 2027 年自动解锁，一轮 10 道游戏题，答对一道加 1 万五中币，答错那道不计、其余照算；题库上万道，同一轮不重复。2027 年之前入口置灰、显示「2027 解锁」。",
            "这是真 bug：战场牌的大小原来每次重新布局都拿「当前战场区高度」重算，人一多、增益行一多、日志一长，战场区被挤窄，牌就被缩一点，再打再缩，越打越小。现在只认布局里出现过的最大可用高度，牌一开局定好就不动，只有真的放不下才缩，而且空间回来会自动长回去。",
            "训练场每张 AI 卡片多了「换头像」按钮，直接从相册选图，压成 96×96 后按 AI 名字存下来；之后同名 AI 开局自动带上这张头像，单机、大秦、三国都认，联机不串。",
            "活动中心左侧分类栏原来没套滚动容器，条目一多，最下面「2027 开放」这类小字就被面板裁掉、滑不上去。现在左侧列表和右侧说明一样可以上下滑动，底部小字不再被裁。",
            "牌面缺贴图或贴图读不出来时，原来会显示成应用图标。现在统一换成红三角感叹号的占位牌面（写着「此牌牌无贴图」），局内、图鉴、市场、设置预览都认，一眼能看出这张牌缺图。",
            "训练场调试面板里，你自己的卡片原来只认 AI 换过的头像，读不到你在设置里换的相册头像，一直显示默认小人。现在本人头像、联机对方头像、AI 换图、默认小人按同一套顺序解析，训练场卡片上能正常看到你自己的头像。",
            "铲车、红星铲车装备到场上后，头像旁挂绿色「铲雪」标签，不再挂装备名；这份 +3 防御不是永久的，被打光后铲车一起报废、铲雪保暖跟着失效，战报提示铲车被打坏。",
            "极寒里广播这类被冻坏的牌，被控时可以点出来，但按冻坏报废进弃牌堆，挡不住这次控制；控制专用的闪避牌只在控制来袭时亮出，普通物理/魔法攻击不会出。"
    };

    /** 公告标记：版本号 + 公告编号组合。版本号不变时，只要改 NOTICE_KEY 就会重新弹一次；
     *  正式版/测试版靠 versionName 区分，各记各的。 */
    private static String key(Activity a) {
        if (keyCache != null) return keyCache;
        String v = null;
        try {
            v = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
        } catch (Throwable ignored) { }
        if (v == null || v.length() == 0) v = NOTICE_KEY;
        keyCache = v + "#" + NOTICE_KEY;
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
        UiKit.elevation(card, dp(a, 14));   // 透明底色上靠阴影托出层次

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
        Fullscreen.applyDialog(a, d);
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
