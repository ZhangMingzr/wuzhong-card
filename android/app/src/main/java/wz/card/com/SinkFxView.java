package wz.card.com;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * 河流战争：卡牌掉水的下沉特效层。
 * 飞出去 → 砸进水面（水花 + 三圈扩散波纹）→ 打转往下沉（颜色发暗发青、冒气泡）→ 消失只剩涟漪。
 * 只画特效，不拦触摸；河岸、水面都是静态贴图，不做流动。
 */
public class SinkFxView extends View {

    private static final long DUR = 2000L;      // 单张牌从落水到沉底
    private static final long FALL = 420L;      // 飞行段

    private final Paint pCard = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pTint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pBub = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pDrop = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Anim> anims = new ArrayList<Anim>();

    public SinkFxView(Context c) {
        super(c);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        pCard.setFilterBitmap(true);
        pTint.setStyle(Paint.Style.FILL);
        pRing.setStyle(Paint.Style.STROKE);
        pRing.setStrokeWidth(dp(2f));
        pBub.setStyle(Paint.Style.STROKE);
        pBub.setStrokeWidth(dp(1.6f));
        pDrop.setStyle(Paint.Style.FILL);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private static class Anim {
        Bitmap bmp;
        long start;
        float x;
    }

    /** 播一张牌的下沉（cardId 取 drawable 卡面） */
    public void play(String cardId) {
        Bitmap bmp = null;
        try {
            int res = getResources().getIdentifier(
                    "502jiaoshui".equals(cardId) ? "n502jiaoshui" : ("naichabing".equals(cardId) ? "mixuebingbingnaicha" : cardId),
                    "drawable", getContext().getPackageName());
            if (res != 0) bmp = BitmapFactory.decodeResource(getResources(), res);
            else bmp = Mods.bitmap(getContext(), cardId);
        } catch (Throwable ignored) {
        }
        if (bmp == null) return;
        Anim a = new Anim();
        a.bmp = bmp;
        a.start = android.os.SystemClock.uptimeMillis();
        a.x = getWidth() > 0 ? getWidth() * (0.42f + 0.16f * (anims.size() % 3)) : 0;
        anims.add(a);
        invalidate();
    }

    public boolean busy() {
        return !anims.isEmpty();
    }

    @Override
    protected void onDraw(Canvas cv) {
        if (anims.isEmpty()) return;
        long now = android.os.SystemClock.uptimeMillis();
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) { postInvalidate(); return; }

        // 水面位置：夜里那张图的河面大约在屏幕 55%~78% 之间
        final float waterY = h * 0.66f;

        for (int i = anims.size() - 1; i >= 0; i--) {
            Anim a = anims.get(i);
            long el = now - a.start;
            float t = el / (float) DUR;
            if (t >= 1.25f) { anims.remove(i); continue; }

            float cw = Math.min(w * 0.145f, dp(150));
            float ch = cw * a.bmp.getHeight() / (float) a.bmp.getWidth();

            float cx, cy, rot;
            if (el < FALL) {                              // 飞行：从下方手牌区抛到水面
                float q = el / (float) FALL;
                float fromX = (float) (w * 0.5), fromY = h * 1.02f;
                cx = fromX + (a.x - fromX) * q;
                cy = fromY + (waterY - fromY) * q - (float) Math.sin(q * Math.PI) * dp(150);
                rot = -q * 24f;
                drawCard(cv, a.bmp, cx, cy, cw, ch, rot, 1f, 0f);
            } else {
                float q = Math.min(1f, (el - FALL) / (float) (DUR - FALL));  // 0..1 下沉
                cx = a.x;
                cy = waterY + dp(8) + dp(64) * q;
                rot = -24f + (float) Math.sin(q * 7f) * 7f + q * 30f;
                float alpha = Math.max(0f, 1f - (float) Math.pow(q, 1.5));
                drawCard(cv, a.bmp, cx, cy, cw, ch, rot, alpha, q);
                drawRipples(cv, a.x, waterY, q);
                drawBubbles(cv, a.x, waterY, q, i);
            }
            // 落水那一下：水花 + 最大一圈波纹
            if (el > FALL - 60 && el < FALL + 520) {
                float q = (el - (FALL - 60)) / 520f;
                drawSplash(cv, a.x, waterY, q);
            }
        }
        if (!anims.isEmpty()) postInvalidateOnAnimation();
    }

    private void drawCard(Canvas cv, Bitmap b, float cx, float cy, float cw, float ch,
                          float rot, float alpha, float sunk) {
        cv.save();
        cv.rotate(rot, cx, cy);
        RectF r = new RectF(cx - cw / 2f, cy - ch / 2f, cx + cw / 2f, cy + ch / 2f);
        pCard.setAlpha((int) (255 * alpha));
        cv.drawBitmap(b, null, r, pCard);
        if (sunk > 0.02f) {                       // 泡在水里越来越青、越来越暗
            pTint.setColor(Color.argb((int) (150 * Math.min(1f, sunk * 1.2f)), 26, 74, 92));
            cv.drawRect(r, pTint);
        }
        cv.restore();
    }

    private void drawSplash(Canvas cv, float cx, float cy, float q) {
        float r = dp(20) + q * dp(150);
        pRing.setColor(Color.argb((int) (150 * (1 - q)), 200, 232, 245));
        cv.drawOval(cx - r, cy - r * 0.32f, cx + r, cy + r * 0.32f, pRing);
        if (q < 0.55f) {
            float s = q / 0.55f;
            for (int i = 0; i < 12; i++) {
                double ang = -Math.PI / 2 + (i - 5.5) * 0.17;
                float dist = (float) (dp(90) * s);
                float x = cx + (float) Math.cos(ang) * dist;
                float y = cy + (float) Math.sin(ang) * dist + dp(70) * s * s;
                float rr = Math.max(dp(1), dp(3.4f) * (1 - s));
                pDrop.setColor(Color.argb((int) (215 * (1 - s)), 228, 242, 252));
                cv.drawCircle(x, y, rr, pDrop);
            }
        }
    }

    private void drawRipples(Canvas cv, float cx, float cy, float q) {
        for (int k = 0; k < 4; k++) {
            float rr = dp(50) + dp(24) * k + dp(44) * q;
            int al = (int) (78 * (1 - q));
            if (al <= 2) continue;
            pRing.setColor(Color.argb(al, 190, 226, 242));
            cv.drawOval(cx - rr, cy - rr * 0.30f, cx + rr, cy + rr * 0.30f, pRing);
        }
    }

    private void drawBubbles(Canvas cv, float cx, float cy, float q, int seed) {
        for (int i = 0; i < 9; i++) {
            float ph = (q * 1.6f + i / 9f + seed * 0.13f) % 1f;
            float bx = cx + (float) Math.sin(i * 2.1f + q * 9f) * dp(30 + i * 3);
            float by = cy + dp(36) - ph * dp(120);
            float r = dp(2) + (i % 3) * dp(1.6f);
            int al = (int) (200 * (1 - ph) * Math.min(1f, ph * 6));
            pBub.setColor(Color.argb(al, 220, 240, 250));
            cv.drawCircle(bx, by, r, pBub);
        }
    }
}
