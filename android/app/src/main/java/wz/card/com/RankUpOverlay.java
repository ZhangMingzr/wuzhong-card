package wz.card.com;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/**
 * 升段过场：回到主菜单后盖一层全屏动画。
 * 3.2 秒时序：暗幕 → 徽章弹入 → 金环扩散 → 「段位提升」→ 新段位名 → 淡出。
 * 点任意处可提前跳过。
 */
public class RankUpOverlay extends FrameLayout {

    public interface OnDone { void onDone(); }

    private static final long TOTAL = 3200L;
    private final Stage stage;
    private OnDone onDone;
    private boolean closed;

    public RankUpOverlay(Activity act, int fromTier, int toTier, OnDone done) {
        super(act);
        this.onDone = done;
        setClickable(true);
        setFocusable(true);
        stage = new Stage(act, fromTier, toTier);
        stage.endCb = new Runnable() {
            @Override public void run() { dismiss(); }
        };
        addView(stage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { dismiss(); }
        });
    }

    /** 挂到 Activity 根布局上并开始播放 */
    public static RankUpOverlay play(Activity act, ViewGroup host, int fromTier, int toTier, OnDone done) {
        RankUpOverlay ov = new RankUpOverlay(act, fromTier, toTier, done);
        host.addView(ov, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ov.stage.start();
        return ov;
    }

    private void dismiss() {
        if (closed) return;
        closed = true;
        animate().alpha(0f).setDuration(220).withEndAction(new Runnable() {
            @Override public void run() {
                ViewGroup p = (ViewGroup) getParent();
                if (p != null) p.removeView(RankUpOverlay.this);
                if (onDone != null) onDone.onDone();
            }
        }).start();
    }

    // ===== 动画画布 =====

    private static class Stage extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF();
        private final Path shield = new Path();
        private int fromTier, toTier;
        private long t0;
        private float t;
        private boolean running;
        Runnable endCb;

        Stage(Context c, int from, int to) {
            super(c);
            fromTier = from;
            toTier = to;
            txt.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            setLayerType(LAYER_TYPE_HARDWARE, null);
        }

        void start() {
            t0 = System.currentTimeMillis();
            running = true;
            invalidate();
        }

        private float dp(float v) {
            return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                    getResources().getDisplayMetrics());
        }

        private static float clamp(float v) { return v < 0f ? 0f : (v > 1f ? 1f : v); }

        private static float smooth(float v) {
            v = clamp(v);
            return v * v * (3f - 2f * v);
        }

        /** 先冲过一点再回弹 */
        private static float backOut(float v) {
            v = clamp(v);
            float s = 1.9f;
            float u = v - 1f;
            return 1f + u * u * ((s + 1f) * u + s);
        }

        @Override
        protected void onDraw(Canvas c) {
            long now = System.currentTimeMillis();
            t = clamp((now - t0) / (float) TOTAL);
            if (running && t < 1f) postInvalidateOnAnimation();

            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h * 0.44f;

            // 1) 暗幕
            float scrim = smooth(t / 0.12f) * 0.88f;
            float fade = 1f - smooth((t - 0.86f) / 0.14f);
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF06080C);
            p.setAlpha((int) (255 * scrim * fade));
            c.drawRect(0, 0, w, h, p);

            if (t < 0.06f) return;

            // 2) 背光
            float glow = smooth((t - 0.06f) / 0.22f) * fade;
            p.setShader(new RadialGradient(cx, cy, dp(230),
                    new int[]{0x66FFD37A, 0x22FFC24A, 0x00000000},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            p.setAlpha((int) (255 * glow));
            c.drawCircle(cx, cy, dp(230), p);
            p.setShader(null);

            // 3) 旋转光柱（细长三角，慢转）
            float rayA = smooth((t - 0.14f) / 0.3f) * fade * 0.28f;
            if (rayA > 0.004f) {
                c.save();
                c.rotate((now - t0) * 0.012f, cx, cy);
                p.setColor(0xFFFFD98A);
                p.setAlpha((int) (255 * rayA));
                for (int i = 0; i < 12; i++) {
                    c.save();
                    c.rotate(i * 30f, cx, cy);
                    shield.reset();
                    shield.moveTo(cx - dp(2.4f), cy - dp(58));
                    shield.lineTo(cx + dp(2.4f), cy - dp(58));
                    shield.lineTo(cx + dp(11), cy - dp(300));
                    shield.lineTo(cx - dp(11), cy - dp(300));
                    shield.close();
                    c.drawPath(shield, p);
                    c.restore();
                }
                c.restore();
                p.setAlpha(255);
            }

            // 4) 金环扩散（两道）
            drawRing(c, cx, cy, 0.16f, 0.70f, dp(62), dp(150), fade, 0.75f);
            drawRing(c, cx, cy, 0.30f, 0.90f, dp(62), dp(210), fade, 0.42f);

            // 5) 徽章
            float bp = clamp((t - 0.07f) / 0.24f);
            if (bp <= 0f) return;
            float scale;
            if (bp < 1f) scale = 0.5f + 0.5f * backOut(bp);
            else scale = 1f + 0.018f * (float) Math.sin((now - t0) / 260f);
            float alphaB = smooth(bp * 2f) * fade;
            float R = dp(62) * scale;

            c.save();
            c.translate(cx, cy);
            // 外圈发光
            p.setStyle(Paint.Style.FILL);
            p.setShader(new RadialGradient(0, 0, R * 1.9f,
                    new int[]{0x55FFC24A, 0x11FFC24A, 0x00000000},
                    new float[]{0.42f, 0.7f, 1f}, Shader.TileMode.CLAMP));
            p.setAlpha((int) (255 * alphaB));
            c.drawCircle(0, 0, R * 1.9f, p);
            p.setShader(null);

            // 金色环
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(4.5f) * scale);
            p.setColor(0xFFFFD37A);
            p.setAlpha((int) (255 * alphaB));
            c.drawCircle(0, 0, R, p);
            p.setStrokeWidth(dp(1.4f) * scale);
            p.setColor(0x99FFEFC2);
            c.drawCircle(0, 0, R * 0.88f, p);

            // 内盘
            p.setStyle(Paint.Style.FILL);
            p.setShader(new RadialGradient(0, -R * 0.3f, R * 1.25f,
                    new int[]{0xFF2A3140, 0xFF11141B},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(0, 0, R * 0.84f, p);
            p.setShader(null);

            // 段位简称
            txt.setColor(0xFFFFDE9A);
            txt.setTextAlign(Paint.Align.CENTER);
            txt.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            txt.setTextSize(R * 0.62f);
            txt.setShadowLayer(dp(8), 0, 0, 0xAAFFC24A);
            txt.setAlpha((int) (255 * alphaB));
            Paint.FontMetrics fm = txt.getFontMetrics();
            c.drawText(Rank.SHORT[toTier], 0, -fm.top / 2f - fm.bottom / 2f, txt);
            txt.clearShadowLayer();
            txt.setAlpha(255);
            c.restore();

            // 6) 文案
            drawText(c, "段 位 提 升", dp(17), 0xFFFFD98A,
                    cx, cy + dp(118), 0.26f, 0.12f, txt, fade);
            drawText(c, Rank.TIERS[toTier], dp(44), 0xFFFFFFFF,
                    cx, cy + dp(176), 0.34f, 0.18f, txt, fade);
            drawText(c, Rank.TIERS[fromTier] + "  →  " + Rank.TIERS[toTier], dp(15), 0xB8C7DCEA,
                    cx, cy + dp(210), 0.44f, 0.14f, txt, fade);

            // 7) 底部提示
            float hintA = smooth((t - 0.62f) / 0.2f) * fade * 0.55f;
            if (hintA > 0.01f) {
                txt.setTextAlign(Paint.Align.CENTER);
                txt.setTypeface(Typeface.DEFAULT);
                txt.setTextSize(dp(13));
                txt.setColor(Color.WHITE);
                txt.setAlpha((int) (255 * hintA));
                c.drawText("点击任意处继续", cx, h - dp(42), txt);
                txt.setAlpha(255);
            }

            if (t >= 1f && running) {
                running = false;
                if (endCb != null) endCb.run();
            }
        }

        private void drawRing(Canvas c, float cx, float cy, float from, float to,
                              float r0, float r1, float fade, float maxA) {
            float v = clamp((t - from) / (to - from));
            if (v <= 0f || v >= 1f) return;
            float e = 1f - (1f - v) * (1f - v);
            float r = r0 + (r1 - r0) * e;
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(3.2f) * (1f - v) + dp(0.8f));
            p.setColor(0xFFFFD37A);
            p.setAlpha((int) (255 * (1f - v) * maxA * fade));
            c.drawCircle(cx, cy, r, p);
        }

        private void drawText(Canvas c, String s, float size, int color,
                              float x, float y, float from, float dur,
                              Paint paint, float fade) {
            float v = clamp((t - from) / dur);
            if (v <= 0f) return;
            float a = smooth(v) * fade;
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            paint.setTextSize(size);
            paint.setColor(color);
            paint.setAlpha((int) (255 * a));
            c.drawText(s, x, y + (1f - smooth(v)) * dp(18), paint);
            paint.setAlpha(255);
        }
    }
}
