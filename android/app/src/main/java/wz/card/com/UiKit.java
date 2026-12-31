package wz.card.com;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 全局界面皮肤：深色战术终端风。
 * 所有页面、弹窗、按钮、输入框都从这里取色和取背景，避免再出现 Holo 原生灰按钮。
 */
public final class UiKit {

    public static final int BG = 0xFF070B12;
    public static final int PANEL = 0xFF101823;
    public static final int PANEL_2 = 0xFF16212E;
    public static final int TEXT = 0xFFEAF2FF;
    public static final int DIM = 0xFF8FA3BC;
    public static final int FAINT = 0xFF5C6B80;
    public static final int ORANGE = 0xFFF07A18;
    public static final int GOLD = 0xFFFFC46B;
    public static final int BLUE = 0xFF4A9EFF;
    public static final int RED = 0xFFD94A4A;
    public static final int GREEN = 0xFF3FBF72;
    public static final int PURPLE = 0xFF9B7BDA;
    public static final int CYAN = 0xFF49C6D8;

    private UiKit() {}

    public static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    public static int sp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().scaledDensity + 0.5f);
    }

    /**
     * 阴影高度（elevation）：API 21 才引入。4.x 及更老系统上 View 上没有这个方法，
     * 直接调会抛 NoSuchMethodError 闪退；这里按版本守卫，老系统静默忽略。
     */
    public static void elevation(View v, float px) {
        if (v == null) return;
        if (Build.VERSION.SDK_INT >= 21) v.setElevation(px);
    }

    public static GradientDrawable round(int fill, int radiusDp, int strokeColor, int strokeDp, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (strokeDp > 0) g.setStroke(dp(c, strokeDp), strokeColor);
        return g;
    }

    public static GradientDrawable grad(int top, int bottom, int radiusDp, int strokeColor, int strokeDp, Context c) {
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        g.setCornerRadius(dp(c, radiusDp));
        if (strokeDp > 0) g.setStroke(dp(c, strokeDp), strokeColor);
        return g;
    }

    /** 全屏底：深蓝黑渐变 + 细网格 + 两侧光晕，替代死黑/纯色 Activity 背景 */
    public static View screen(Context c) {
        FrameLayout root = new FrameLayout(c);
        root.setBackground(new TechBackground(c));
        return root;
    }

    /** 低对比亚麻/细纹平铺纹理：代码生成的 64×64 噪点小图，只压一点点，避免盖住牌面文字 */
    private static android.graphics.Bitmap linenTile;

    public static Drawable linen(Context c) {
        if (linenTile == null) {
            int n = 64;
            linenTile = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888);
            java.util.Random r = new java.util.Random(20261019L);
            int[] px = new int[n * n];
            for (int i = 0; i < n; i++) {
                int y = i / n, x = i % n;
                int v = r.nextInt(46);
                // 横向细纹：隔行略亮，模拟织纹
                int base = (y % 3 == 0) ? 16 : 0;
                int a = Math.min(30, v + base);
                px[i] = (a << 24) | 0x00FFFFFF;
            }
            linenTile.setPixels(px, 0, n, 0, 0, n, n);
        }
        android.graphics.drawable.BitmapDrawable bd =
                new android.graphics.drawable.BitmapDrawable(c.getResources(), linenTile);
        bd.setTileModeXY(android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT);
        return bd;
    }

    public static LinearLayout panel(Context c, int radiusDp) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        // 拟物面板：上沿提亮、下沿压暗，冷色细描边 + 极淡亚麻纹（贴边裁圆，不冒出方角）
        box.setBackground(new LinenPanel(c, radiusDp));
        return box;
    }

    /** 圆角凸起面板 + 平铺亚麻纹，纹理按圆角裁剪 */
    private static class LinenPanel extends Drawable {
        private final android.graphics.Paint fill = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint stroke = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint texPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path clip = new android.graphics.Path();
        private final android.graphics.RectF r = new android.graphics.RectF();
        private final float rad;

        LinenPanel(Context c, int radiusDp) {
            rad = dp(c, radiusDp);
            fill.setShader(new android.graphics.LinearGradient(0, 0, 0, 1,
                    new int[]{0xF21B2840, 0xF20A1018}, null,
                    android.graphics.Shader.TileMode.CLAMP));
            stroke.setStyle(android.graphics.Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(c, 1));
            stroke.setColor(0x55B7D6F2);
            android.graphics.drawable.BitmapDrawable bd = (android.graphics.drawable.BitmapDrawable) linen(c);
            texPaint.setShader(new android.graphics.BitmapShader(bd.getBitmap(),
                    android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT));
        }

        @Override public void draw(android.graphics.Canvas cv) {
            r.set(getBounds());
            clip.reset();
            clip.addRoundRect(r, rad, rad, android.graphics.Path.Direction.CW);
            int save = cv.save();
            cv.clipPath(clip);
            // 纵向渐变：把 shader 的 0..1 映射到控件高度
            android.graphics.LinearGradient lg = new android.graphics.LinearGradient(0, r.top, 0, r.bottom,
                    new int[]{0xF21B2840, 0xF20A1018}, null, android.graphics.Shader.TileMode.CLAMP);
            fill.setShader(lg);
            cv.drawRect(r, fill);
            cv.drawRect(r, texPaint);
            cv.restoreToCount(save);
            cv.drawRoundRect(r, rad, rad, stroke);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(android.graphics.ColorFilter cf) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    public static TextView text(Context c, CharSequence s, float sizeSp, int color, boolean bold) {
        TextView tv = new TextView(c);
        tv.setText(s);
        tv.setTextSize(sizeSp);
        tv.setTextColor(color);
        tv.setIncludeFontPadding(false);
        if (bold) tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return tv;
    }

    public static TextView title(Context c, String s, float sizeSp) {
        TextView tv = text(c, s, sizeSp, TEXT, true);
        if (Build.VERSION.SDK_INT >= 21) tv.setLetterSpacing(0.02f);
        return tv;
    }

    public static TextView label(Context c, String s) {
        return text(c, s, 10, DIM, false);
    }

    /** 次级按钮：深色玻璃底 + 冷色描边 */
    public static TextView button(Context c, String s) {
        return toneButton(c, s, 0xFF1A2636, TEXT, false);
    }

    public static TextView primary(Context c, String s) {
        return toneButton(c, s, ORANGE, 0xFF221000, true);
    }

    public static TextView danger(Context c, String s) {
        return toneButton(c, s, 0xFF9E3030, 0xFFFFE8E8, false);
    }

    public static TextView success(Context c, String s) {
        return toneButton(c, s, 0xFF278353, 0xFFE9FFF2, false);
    }

    public static TextView ghost(Context c, String s) {
        return toneButton(c, s, 0x00000000, DIM, false);
    }

    /** 训练场/工具栏用的色块按钮，保证铺满格子，不再受系统 Button 内边距影响 */
    public static TextView action(Context c, String s, int base) {
        return toneButton(c, s, base, 0xFFFFFFFF, false);
    }

    private static TextView toneButton(Context c, String s, int base, int textColor, boolean strong) {
        TextView b = new TextView(c);
        b.setText(s);
        b.setTextSize(strong ? 14 : 12.5f);
        b.setTextColor(textColor);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setIncludeFontPadding(false);
        b.setPadding(dp(c, 10), 0, dp(c, 10), 0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setClickable(true);
        b.setFocusable(true);
        b.setBackground(buttonBg(c, base, strong));
        // 按钮文字压一道暗色阴影，保证渐变底上立体可读
        if (Build.VERSION.SDK_INT >= 21) {
            b.setShadowLayer(dp(c, 1), 0, dp(c, 1), 0x99000000);
        }
        pressable(b, null);
        return b;
    }

    /**
     * 统一按压反馈：按下缩到 0.94，抬手 1.03 回弹到 1.0（overshoot）。
     * 触摸监听返回 false，不拦截 onClick；传 null 表示只挂按压手感、点击另设。
     */
    public static void pressable(final View v, final View.OnClickListener l) {
        pressable(v, l, false);
    }

    /**
     * 统一按压反馈：按下缩到 0.96，抬手 1.03 回弹到 1.0（overshoot），不出声。
     * hard=true 用于「开始对战 / 兑换 / 领取」这类主操作，按压幅度略大。
     */
    public static void pressable(final View v, final View.OnClickListener l, final boolean hard) {
        v.setClickable(true);
        v.setFocusable(true);
        final float down = hard ? 0.93f : 0.96f;
        v.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View view, android.view.MotionEvent e) {
                int a = e.getAction();
                if (a == android.view.MotionEvent.ACTION_DOWN) {
                    view.animate().scaleX(down).scaleY(down).setDuration(hard ? 55 : 60).start();
                } else if (a == android.view.MotionEvent.ACTION_UP) {
                    view.animate().scaleX(1.03f).scaleY(1.03f).setDuration(70).withEndAction(new Runnable() {
                        public void run() {
                            view.animate().scaleX(1f).scaleY(1f).setDuration(70).start();
                        }
                    }).start();
                } else if (a == android.view.MotionEvent.ACTION_CANCEL) {
                    view.animate().scaleX(1.03f).scaleY(1.03f).setDuration(70).withEndAction(new Runnable() {
                        public void run() {
                            view.animate().scaleX(1f).scaleY(1f).setDuration(70).start();
                        }
                    }).start();
                }
                return false;
            }
        });
        if (l != null) v.setOnClickListener(l);
    }

    /** 拟物凸起按钮背景：上亮下暗渐变 + 顶部高光描边，按压凹陷反转 */
    private static Drawable buttonBg(Context c, int base, boolean strong) {
        StateListDrawable s = new StateListDrawable();
        if ((base >>> 24) == 0) {
            s.addState(new int[]{android.R.attr.state_pressed},
                    grad(0x332C3E53, 0x55202C3B, 10, 0x884A9EFF, 1, c));
            s.addState(new int[]{},
                    grad(0x14FFFFFF, 0x0D0A1018, 10, 0x33A9C6E8, 1, c));
            return s;
        }
        // 常态：顶部偏亮、底部偏暗，描边提亮一圈，模拟凸起受光
        int top = mix(base, Color.WHITE, strong ? 0.22f : 0.18f);
        int bottom = mix(base, Color.BLACK, strong ? 0.16f : 0.22f);
        // 按压：上暗下亮、描边压暗，像按下去一颗物理键
        int pressedTop = mix(base, Color.BLACK, 0.18f);
        int pressedBottom = mix(base, Color.BLACK, 0.34f);
        int edge = mix(base, Color.WHITE, strong ? 0.46f : 0.32f);
        s.addState(new int[]{android.R.attr.state_pressed},
                grad(pressedTop, pressedBottom, 10, 0x66000000, 1, c));
        s.addState(new int[]{android.R.attr.state_enabled},
                grad(top, bottom, 10, (edge & 0x00FFFFFF) | 0x66000000, 1, c));
        s.addState(new int[]{},
                grad(0xFF2A303A, 0xFF1B2027, 10, 0x22FFFFFF, 1, c));
        return s;
    }

    public static TextView chip(Context c, String s, int accent) {
        TextView tv = text(c, s, 9.5f, mix(accent, Color.WHITE, 0.22f), false);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setPadding(dp(c, 7), dp(c, 3), dp(c, 7), dp(c, 3));
        GradientDrawable g = round((accent & 0x00FFFFFF) | 0x22000000, 8,
                (accent & 0x00FFFFFF) | 0x55000000, 1, c);
        tv.setBackground(g);
        return tv;
    }

    public static EditText edit(Context c, String value, int widthDp) {
        EditText e = new EditText(c);
        e.setText(value);
        e.setTextSize(14);
        e.setTextColor(TEXT);
        e.setGravity(Gravity.CENTER);
        e.setSingleLine(true);
        e.setIncludeFontPadding(false);
        e.setPadding(dp(c, 6), 0, dp(c, 6), 0);
        e.setBackground(round(0xFF09111A, 8, 0x3DA9C6E8, 1, c));
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setSelectAllOnFocus(true);
        e.setLayoutParams(new LinearLayout.LayoutParams(dp(c, widthDp), dp(c, 38)));
        if (Build.VERSION.SDK_INT >= 21) e.setBackgroundTintList(null);
        return e;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(0x1FA9C6E8);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.6f))));
        return v;
    }

    public static LinearLayout topBar(Activity a, String title, String subtitle, final Runnable back) {
        LinearLayout top = new LinearLayout(a);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(a, 18), dp(a, 12), dp(a, 18), dp(a, 8));

        TextView b = text(a, "‹", 26, TEXT, false);
        b.setGravity(Gravity.CENTER);
        b.setBackground(round(0xCC131C28, 20, 0x33A9C6E8, 1, a));
        b.setClickable(true);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (back != null) back.run(); }
        });
        top.addView(b, new LinearLayout.LayoutParams(dp(a, 42), dp(a, 42)));

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(a, 12), 0, 0, 0);
        TextView t1 = title(a, title, 19);
        col.addView(t1);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView t2 = text(a, subtitle, 9.5f, FAINT, false);
            t2.setLetterSpacing(0.12f);
            col.addView(t2);
        }
        top.addView(col, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return top;
    }

    /** 自定义弹窗：全屏半透明遮罩 + 居中面板，替代系统 AlertDialog 的蓝标题/蓝分隔线 */
    public static Dialog dialog(Activity a, View content, float widthRatio, float heightRatio) {
        return dialog(a, content, widthRatio, heightRatio, true);
    }

    /** 自定义弹窗：cancelOutside=false 时点面板外空白区域不关窗（结算等） */
    public static Dialog dialog(Activity a, View content, float widthRatio, float heightRatio,
                                final boolean cancelOutside) {
        final Dialog d = new Dialog(a, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout root = new FrameLayout(a);
        root.setBackgroundColor(0x88000000);
        root.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (cancelOutside) d.dismiss();
            }
        });

        FrameLayout panel = new FrameLayout(a);
        panel.setBackground(grad(0xF71B2840, 0xF70A1018, 16, 0x66B7D6F2, 1, a));
        panel.setClickable(true);
        panel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { /* 吃掉点击，不关窗 */ }
        });
        if (Build.VERSION.SDK_INT >= 21) panel.setElevation(dp(a, 18));
        panel.addView(content, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        int sw = a.getResources().getDisplayMetrics().widthPixels;
        int sh = a.getResources().getDisplayMetrics().heightPixels;
        int w = (int) (sw * widthRatio);
        // heightRatio <= 0：面板高度按内容自适应，不强行占屏幕比例
        int h = heightRatio <= 0 ? FrameLayout.LayoutParams.WRAP_CONTENT : (int) (sh * heightRatio);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(w, h);
        plp.gravity = Gravity.CENTER;
        root.addView(panel, plp);

        d.setContentView(root);
        d.setCanceledOnTouchOutside(true);
        Window win = d.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = win.getAttributes();
            lp.dimAmount = 0.32f;
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.MATCH_PARENT;
            win.setAttributes(lp);
        }
        d.show();
        if (win != null) {
            win.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT);
        }
        // 弹窗入场：0.94 → 1.06 → 1.0 overshoot，卡片像真的从桌面浮起来
        panel.setScaleX(0.94f);
        panel.setScaleY(0.94f);
        panel.setAlpha(0f);
        panel.animate().scaleX(1.06f).scaleY(1.06f).alpha(1f).setDuration(150)
                .setInterpolator(new android.view.animation.DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    public void run() {
                        panel.animate().scaleX(1f).scaleY(1f).setDuration(110).start();
                    }
                }).start();
        Fullscreen.applyDialog(a, d);
        return d;
    }

    /** 奖励弹窗里的一格：内置贴图资源优先，否则用 bitmap；badge 是数量角标，name 是格底名称 */
    public static final class RewardItem {
    public final int res;
    public final android.graphics.Bitmap bm;
    public final String badge;
    public final String name;
    public RewardItem(int res, String badge, String name) { this.res = res; this.bm = null; this.badge = badge; this.name = name; }
    public RewardItem(android.graphics.Bitmap bm, String badge, String name) { this.res = 0; this.bm = bm; this.badge = badge; this.name = name; }
    }

    /**
     * 通用"获得物品"奖励弹窗：标题居中 + 横排奖励格 + 确定按钮。
     * 入场动画复用 dialog 的浮起，奖励格再逐格弹入。
     */
    public static Dialog rewardDialog(Activity a, String title, java.util.List<RewardItem> items, Runnable onConfirm) {
        LinearLayout page = new LinearLayout(a);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(a, 20), dp(a, 16), dp(a, 20), dp(a, 14));

        TextView head = title(a, title, 18);
        head.setGravity(Gravity.CENTER);
        page.addView(head, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        View dec = new View(a);
        dec.setBackground(round(GOLD, 2, 0, 0, a));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(a, 44), dp(a, 3));
        dlp.topMargin = dp(a, 8);
        page.addView(dec, dlp);

        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, dp(a, 20), 0, dp(a, 6));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        page.addView(row, rlp);

        int n = items == null ? 0 : items.size();
        for (int i = 0; i < n; i++) {
        RewardItem it = items.get(i);
        LinearLayout cell = new LinearLayout(a);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);

        FrameLayout card = new FrameLayout(a);
        card.setBackground(round(0xFF16212E, 14, 0x663FBF72, 1, a));
        ImageView iv = new ImageView(a);
        int imgSize = dp(a, 54);
        FrameLayout.LayoutParams ivlp = new FrameLayout.LayoutParams(imgSize, imgSize);
        ivlp.gravity = Gravity.CENTER;
        card.addView(iv, ivlp);
        if (it.res != 0) iv.setImageResource(it.res);
        else if (it.bm != null) iv.setImageBitmap(it.bm);

        TextView badge = text(a, it.badge, 12.5f, TEXT, true);
        badge.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        blp.topMargin = dp(a, 6);
        card.addView(badge, blp);

        int cardSize = dp(a, 92);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(cardSize, cardSize);
        clp.rightMargin = i < n - 1 ? dp(a, 14) : 0;
        card.setLayoutParams(clp);
        cell.addView(card);

        TextView nm = text(a, it.name, 11.5f, DIM, false);
        nm.setGravity(Gravity.CENTER);
        nm.setPadding(0, dp(a, 8), 0, 0);
        cell.addView(nm);

        LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        cell.setLayoutParams(cellLp);
        row.addView(cell);

        // 逐格弹入：从缩小透明浮起来，间隔 70ms
        cell.setScaleX(0.6f);
        cell.setScaleY(0.6f);
        cell.setAlpha(0f);
        cell.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(120 + i * 70)
            .setDuration(200).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }

        final Dialog[] dref = new Dialog[1];
        TextView ok = primary(a, "确定");
        ok.setPadding(dp(a, 30), 0, dp(a, 30), 0);
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (dref[0] != null) dref[0].dismiss();
                if (onConfirm != null) onConfirm.run();
            }
        });
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(a, 42));
        olp.topMargin = dp(a, 16);
        page.addView(ok, olp);

        dref[0] = dialog(a, page, 0.60f, 0, false);
        UiSound.reward(a);
        return dref[0];
    }

    /** 弹窗标准头：左侧竖条 + 标题/副标题 + 关闭 */
    public static LinearLayout dialogHeader(Context c, String title, String subtitle, final Runnable onClose) {
        return dialogHeader(c, title, subtitle, onClose, true);
    }

    public static LinearLayout dialogHeader(Context c, String title, String subtitle,
                                            final Runnable onClose, boolean showClose) {
        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(c, 20), dp(c, 15), dp(c, 16), dp(c, 12));

        View bar = new View(c);
        bar.setBackground(round(ORANGE, 2, 0, 0, c));
        head.addView(bar, new LinearLayout.LayoutParams(dp(c, 4), dp(c, 30)));

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(c, 10), 0, 0, 0);
        col.addView(title(c, title, 17));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = text(c, subtitle, 10, DIM, false);
            sub.setPadding(0, dp(c, 2), 0, 0);
            col.addView(sub);
        }
        head.addView(col, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        if (showClose) {
            TextView close = text(c, "×", 18, TEXT, false);
            close.setGravity(Gravity.CENTER);
            close.setBackground(round(0x331A2636, 16, 0x33FFFFFF, 1, c));
            close.setClickable(true);
            close.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { if (onClose != null) onClose.run(); }
            });
            head.addView(close, new LinearLayout.LayoutParams(dp(c, 32), dp(c, 32)));
        }
        return head;
    }

    /** 兼容旧代码：把页面里剩下的系统 Button / EditText 刷成同一套皮肤 */
    public static void styleTree(View v) {
        if (v == null) return;
        if (v instanceof Button) {
            Button b = (Button) v;
            b.setTextColor(TEXT);
            b.setTextSize(14);
            b.setAllCaps(false);
            b.setMinHeight(0);
            b.setMinimumHeight(0);
            b.setMinWidth(0);
            b.setMinimumWidth(0);
            b.setPadding(dp(v.getContext(), 12), 0, dp(v.getContext(), 12), 0);
            b.setBackground(buttonBg(v.getContext(), 0xFF1A2636, false));
            if (Build.VERSION.SDK_INT >= 21) b.setBackgroundTintList(null);
            stretchInVerticalColumn(b, 46);
        } else if (v instanceof EditText) {
            EditText e = (EditText) v;
            e.setTextColor(TEXT);
            e.setHintTextColor(FAINT);
            e.setBackground(round(0xFF09111A, 8, 0x3DA9C6E8, 1, v.getContext()));
            if (Build.VERSION.SDK_INT >= 21) e.setBackgroundTintList(null);
            stretchInVerticalColumn(e, 46);
        } else if (v instanceof SeekBar) {
            SeekBar s = (SeekBar) v;
            try {
                if (s.getProgressDrawable() != null)
                    s.getProgressDrawable().setColorFilter(BLUE, android.graphics.PorterDuff.Mode.SRC_IN);
                if (s.getThumb() != null)
                    s.getThumb().setColorFilter(ORANGE, android.graphics.PorterDuff.Mode.SRC_IN);
            } catch (Throwable ignored) {}
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) styleTree(g.getChildAt(i));
        }
    }


    public interface OnToggle { void onChanged(boolean checked); }

    /** iOS 风格拨动开关：蓝色开、灰色关、白色圆钮，带短动画 */
    public static class Toggle extends View {
        private static final int OFF = 0xFF3A3F47;
        private static final int ON = 0xFF0A84FF;
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint knobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean checked;
        private float anim;
        private OnToggle listener;

        public Toggle(Context c) {
            super(c);
            setFocusable(true);
            setClickable(true);
            setContentDescription("开关");
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(dp(c, 1));
            ringPaint.setColor(0x33000000);
        }

        public boolean isChecked() { return checked; }

        public void setChecked(boolean v) {
            if (checked == v) return;
            checked = v;
            animateTo(v ? 1f : 0f);
            invalidate();
        }

        public void setCheckedSilently(boolean v) {
            checked = v;
            anim = v ? 1f : 0f;
            invalidate();
        }

        public void setOnToggleListener(OnToggle l) { listener = l; }

        private void animateTo(float to) {
            android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(anim, to);
            a.setDuration(150);
            a.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(android.animation.ValueAnimator va) {
                    anim = (Float) va.getAnimatedValue();
                    invalidate();
                }
            });
            a.start();
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            setMeasuredDimension(dp(getContext(), 54), dp(getContext(), 32));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float r = h / 2f;
            trackPaint.setColor(mix(OFF, ON, anim));
            canvas.drawRoundRect(0, 0, w, h, r, r, trackPaint);
            float kd = h - dp(getContext(), 4);
            float left = dp(getContext(), 2) + (w - dp(getContext(), 4) - kd) * anim;
            float top = (h - kd) / 2f;
            // 轻微投影
            knobPaint.setColor(0x33000000);
            canvas.drawCircle(left + kd / 2f, top + kd / 2f + dp(getContext(), 1.5f), kd / 2f, knobPaint);
            // 白色圆钮
            knobPaint.setColor(0xFFFFFFFF);
            canvas.drawCircle(left + kd / 2f, top + kd / 2f, kd / 2f, knobPaint);
            ringPaint.setColor(0x22000000);
            canvas.drawCircle(left + kd / 2f, top + kd / 2f, kd / 2f, ringPaint);
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent e) {
            if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                setPressed(true);
                return true;
            }
            if (e.getAction() == android.view.MotionEvent.ACTION_UP) {
                setPressed(false);
                if (e.getX() >= 0 && e.getX() <= getWidth() && e.getY() >= 0 && e.getY() <= getHeight()) {
                    performClick();
                }
                return true;
            }
            if (e.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                setPressed(false);
                return true;
            }
            return true;
        }

        @Override
        public boolean performClick() {
            super.performClick();
            checked = !checked;
            animateTo(checked ? 1f : 0f);
            if (listener != null) listener.onChanged(checked);
            return true;
        }
    }

    /** 设置页开关行：左标题/说明，右 iOS 风格开关 */
    public static LinearLayout switchRow(Context c, String title, String subtitle,
                                         boolean checked, final OnToggle listener) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 15), dp(c, 13), dp(c, 12), dp(c, 13));
        row.setMinimumHeight(dp(c, 58));
        row.setBackground(round(0xFF141C28, 14, 0x22A9C6E8, 1, c));

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = text(c, title, 14.5f, TEXT, false);
        col.addView(t);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = text(c, subtitle, 11.0f, DIM, false);
            sub.setSingleLine(false);
            sub.setMaxLines(Integer.MAX_VALUE);
            sub.setEllipsize(null);
            sub.setHorizontallyScrolling(false);
            sub.setLineSpacing(dp(c, 2), 1f);
            sub.setPadding(0, dp(c, 3), 0, 0);
            col.addView(sub);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final Toggle toggle = new Toggle(c);
        toggle.setCheckedSilently(checked);
        toggle.setOnToggleListener(listener);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(c, 54), dp(c, 32));
        tlp.leftMargin = dp(c, 10);
        row.addView(toggle, tlp);

        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { toggle.performClick(); }
        });
        return row;
    }

    public interface OnChoice { void onChoice(int index); }

    /** 通用选项弹窗：替代 AlertDialog.setItems，深色面板 + 整行大按钮 */
    public static Dialog choice(Activity a, String title, String subtitle, String[] items,
                                final OnChoice onChoice, final Runnable onCancel) {
        return choice(a, title, subtitle, items, true, true, onChoice, onCancel);
    }

    /** showNumbers=选项前是否带 01/02；showCancel=底部是否有取消按钮（暂停页这种自己就是取消语义的别放） */
    public static Dialog choice(Activity a, String title, String subtitle, String[] items,
                                boolean showNumbers, boolean showCancel,
                                final OnChoice onChoice, final Runnable onCancel) {
        return choiceEx(a, title, subtitle, items, null, null, showNumbers, showCancel, onChoice, onCancel);
    }

    /** 带禁用项的选项弹窗：disabled[i]=true 的那一行变灰、点不动，只弹一句 disableNote 说明原因 */
    public static Dialog choiceEx(Activity a, String title, String subtitle, String[] items,
                                  final boolean[] disabled, final String disableNote,
                                  boolean showNumbers, boolean showCancel,
                                  final OnChoice onChoice, final Runnable onCancel) {
        final Dialog[] dref = new Dialog[1];
        final boolean[] picked = {false};
        LinearLayout page = new LinearLayout(a);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(dialogHeader(a, title, subtitle, new Runnable() {
            public void run() { if (dref[0] != null) dref[0].dismiss(); }
        }));
        page.addView(divider(a));

        ScrollView sv = new ScrollView(a);
        sv.setFillViewport(false);
        sv.setClipToPadding(false);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(a, 14), dp(a, 10), dp(a, 14), dp(a, 8));
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(a, 14), dp(a, 11), dp(a, 12), dp(a, 11));
            row.setBackground(round(0x16FFFFFF, 10, 0x22A9C6E8, 1, a));
            row.setClickable(true);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(a, 6);
            row.setLayoutParams(rlp);

            if (showNumbers) {
                TextView num = text(a, String.format(java.util.Locale.US, "%02d", i + 1),
                        9, FAINT, false);
                row.addView(num, new LinearLayout.LayoutParams(dp(a, 28),
                        LinearLayout.LayoutParams.WRAP_CONTENT));
            }
            boolean off = disabled != null && i < disabled.length && disabled[i];
            TextView label = text(a, items[i], 12.5f, off ? 0xFF6D7A88 : TEXT, false);
            label.setLineSpacing(dp(a, 2), 1f);
            row.addView(label, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            if (off) {
                row.setBackground(round(0x0DFFFFFF, 10, 0x1A66707C, 1, a));
                row.addView(text(a, disableNote == null ? "不可选" : disableNote, 10.5f, 0xFF7E8B99, false));
            } else {
                TextView arrow = text(a, "›", 20, DIM, false);
                row.addView(arrow);
            }

            if (off) {
                row.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        if (disableNote != null)
                            Toast.makeText(a, disableNote, Toast.LENGTH_SHORT).show();
                    }
                });
            } else {
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    picked[0] = true;
                    if (dref[0] != null) dref[0].dismiss();
                    if (onChoice != null) onChoice.onChoice(idx);
                }
            });
            }
            row.setOnTouchListener(new View.OnTouchListener() {
                public boolean onTouch(View v, android.view.MotionEvent e) {
                    if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) v.setAlpha(0.72f);
                    else if (e.getAction() == android.view.MotionEvent.ACTION_UP
                            || e.getAction() == android.view.MotionEvent.ACTION_CANCEL) v.setAlpha(1f);
                    return false;
                }
            });
            list.addView(row);
        }
        sv.addView(list, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        page.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        if (showCancel) {
            LinearLayout foot = new LinearLayout(a);
            foot.setOrientation(LinearLayout.HORIZONTAL);
            foot.setPadding(dp(a, 16), dp(a, 8), dp(a, 16), dp(a, 14));
            TextView cancel = button(a, "取消");
            cancel.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { if (dref[0] != null) dref[0].dismiss(); }
            });
            foot.addView(cancel, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(a, 42)));
            page.addView(foot);
        }

        int sh = a.getResources().getConfiguration().screenHeightDp;
        if (sh <= 0) {
            float den = a.getResources().getDisplayMetrics().density;
            sh = Math.round(a.getResources().getDisplayMetrics().heightPixels / (den <= 0 ? 1f : den));
        }
        // 没有取消按钮时，底部那一条（按钮 42 + 上下留白 22）要一起扣掉，不然底下留一截空的
        float h = ((showCancel ? 180f : 118f) + items.length * 36f) / Math.max(1, sh);
        if (h < 0.30f) h = 0.30f;
        if (h > 0.92f) h = 0.92f;
        Dialog d = dialog(a, page, 0.72f, h);
        dref[0] = d;
        d.setCanceledOnTouchOutside(false);
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface x) {
                if (!picked[0] && onCancel != null) onCancel.run();
            }
        });
        return d;
    }

    /** 通用消息/结算弹窗 */
    public static Dialog message(Activity a, String title, CharSequence message,
                                 String positiveText, final Runnable positive,
                                 String negativeText, final Runnable negative,
                                 boolean cancelable) {
        final Dialog[] dref = new Dialog[1];
        final boolean[] picked = {false};
        LinearLayout page = new LinearLayout(a);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(dialogHeader(a, title, "MESSAGE", new Runnable() {
            public void run() { if (dref[0] != null) dref[0].dismiss(); }
        }, cancelable));
        page.addView(divider(a));

        ScrollView sv = new ScrollView(a);
        sv.setFillViewport(false);
        sv.setPadding(dp(a, 20), dp(a, 14), dp(a, 20), dp(a, 10));
        TextView msg = text(a, message, 12.5f, 0xFFC4D2E2, false);
        msg.setLineSpacing(dp(a, 4), 1f);
        sv.addView(msg, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        page.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout foot = new LinearLayout(a);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setPadding(dp(a, 18), dp(a, 8), dp(a, 18), dp(a, 14));
        if (negativeText != null && negativeText.length() > 0) {
            TextView neg = button(a, negativeText);
            neg.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    picked[0] = true;
                    if (dref[0] != null) dref[0].dismiss();
                    if (negative != null) negative.run();
                }
            });
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(dp(a, 104), dp(a, 40));
            nlp.rightMargin = dp(a, 8);
            foot.addView(neg, nlp);
        }
        TextView pos = primary(a, positiveText);
        pos.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                picked[0] = true;
                if (dref[0] != null) dref[0].dismiss();
                if (positive != null) positive.run();
            }
        });
        // 确认按钮短、靠右下：先塞一个弹性占位把按钮顶到右边
        foot.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        foot.addView(pos, new LinearLayout.LayoutParams(dp(a, 124), dp(a, 40)));
        page.addView(foot);

        Dialog d = dialog(a, page, 0.72f, 0.66f, cancelable);
        dref[0] = d;
        d.setCancelable(cancelable);
        d.setCanceledOnTouchOutside(cancelable);
        return d;
    }

    private static void stretchInVerticalColumn(View v, int heightDp) {
        if (!(v.getParent() instanceof LinearLayout)) return;
        LinearLayout p = (LinearLayout) v.getParent();
        if (p.getOrientation() != LinearLayout.VERTICAL) return;
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams l = (LinearLayout.LayoutParams) lp;
            if (l.width == LinearLayout.LayoutParams.WRAP_CONTENT) {
                l.width = LinearLayout.LayoutParams.MATCH_PARENT;
            }
            // LinearLayout 给竖排子控件的默认宽度常是 MATCH_PARENT，不能只看宽度，
            // 否则设置页里的旧 Button 会只按文字高度画成一条细线。
            if (l.height == LinearLayout.LayoutParams.WRAP_CONTENT) {
                l.height = dp(v.getContext(), heightDp);
            }
            l.bottomMargin = Math.max(l.bottomMargin, dp(v.getContext(), 6));
            v.setLayoutParams(l);
        }
    }

    public static int mix(int a, int b, float f) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF, aa = (a >>> 24) & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF, ba = (b >>> 24) & 0xFF;
        int r = (int) (ar + (br - ar) * f);
        int g = (int) (ag + (bg - ag) * f);
        int bl = (int) (ab + (bb - ab) * f);
        int al = (int) (aa + (ba - aa) * f);
        return (al << 24) | (r << 16) | (g << 8) | bl;
    }

    private static class TechBackground extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float grid;
        private final int w;
        private final int h;

        TechBackground(Context c) {
            grid = dp(c, 46);
            w = c.getResources().getDisplayMetrics().widthPixels;
            h = c.getResources().getDisplayMetrics().heightPixels;
        }

        public void draw(Canvas canvas) {
            int ww = Math.max(w, canvas.getWidth());
            int hh = Math.max(h, canvas.getHeight());
            paint.setShader(new LinearGradient(0, 0, ww, hh,
                    new int[]{0xFF0B1522, 0xFF060A11, 0xFF0A0F18},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, ww, hh, paint);

            paint.setShader(new RadialGradient(ww * 0.82f, hh * 0.12f, ww * 0.55f,
                    new int[]{0x22F07A18, 0x00000000}, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, ww, hh, paint);
            paint.setShader(new RadialGradient(ww * 0.08f, hh * 0.92f, ww * 0.5f,
                    new int[]{0x184A9EFF, 0x00000000}, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, ww, hh, paint);

            paint.setShader(null);
            paint.setStrokeWidth(1f);
            paint.setColor(0x0DFFFFFF);
            for (float x = 0; x < ww; x += grid) canvas.drawLine(x, 0, x, hh, paint);
            for (float y = 0; y < hh; y += grid) canvas.drawLine(0, y, ww, y, paint);
        }

        public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        public int getOpacity() { return PixelFormat.OPAQUE; }
    }
}
