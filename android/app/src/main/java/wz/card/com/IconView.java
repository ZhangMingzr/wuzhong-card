package wz.card.com;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * 主菜单用的线性图标：全部用 Canvas 直接画，避免往包里塞一堆图片。
 * kind: target / people / crate / gear / cards / snow / grass / volley / bomb / wall
 */
public class IconView extends View {

    private String kind = "target";
    private int color = 0xFFF2F6FC;

    public IconView(Context c) {
        super(c);
    }

    public IconView icon(String k) {
        kind = k;
        invalidate();
        return this;
    }

    public IconView tint(int c) {
        color = c;
        invalidate();
        return this;
    }

    @Override
    protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight();
        float u = Math.min(w, h) / 48f;
        float cx = w / 2f, cy = h / 2f;

        Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
        st.setColor(color);
        st.setStyle(Paint.Style.STROKE);
        st.setStrokeWidth(3.4f * u);
        st.setStrokeCap(Paint.Cap.ROUND);
        st.setStrokeJoin(Paint.Join.ROUND);

        Paint fl = new Paint(st);
        fl.setStyle(Paint.Style.FILL);

        if ("target".equals(kind)) {
            cv.drawCircle(cx, cy, 17 * u, st);
            cv.drawCircle(cx, cy, 11 * u, st);
            cv.drawCircle(cx, cy, 3.4f * u, fl);
            for (int i = 0; i < 4; i++) {
                float dx = i == 0 ? 0 : i == 1 ? 0 : i == 2 ? -1 : 1;
                float dy = i == 0 ? -1 : i == 1 ? 1 : 0;
                cv.drawLine(cx + dx * 14 * u, cy + dy * 14 * u, cx + dx * 19.5f * u, cy + dy * 19.5f * u, st);
            }
        } else if ("people".equals(kind)) {
            cv.drawCircle(cx - 8.5f * u, cy - 6.5f * u, 5.8f * u, st);
            cv.drawCircle(cx + 8.5f * u, cy - 6.5f * u, 5.8f * u, st);
            RectF a = new RectF(cx - 16.5f * u, cy + 0.5f * u, cx - 0.5f * u, cy + 17 * u);
            cv.drawArc(a, 195, 150, false, st);
            RectF b = new RectF(cx + 0.5f * u, cy + 0.5f * u, cx + 16.5f * u, cy + 17 * u);
            cv.drawArc(b, 195, 150, false, st);
            cv.drawLine(cx - 4 * u, cy + 9.5f * u, cx + 4 * u, cy + 9.5f * u, st);
        } else if ("crate".equals(kind)) {
            RectF box = new RectF(cx - 15 * u, cy - 9 * u, cx + 15 * u, cy + 16 * u);
            cv.drawRoundRect(box, 3 * u, 3 * u, st);
            cv.drawLine(cx - 15 * u, cy - 1 * u, cx + 15 * u, cy - 1 * u, st);
            cv.drawLine(cx - 9 * u, cy - 9 * u, cx - 9 * u, cy + 16 * u, st);
            cv.drawLine(cx + 9 * u, cy - 9 * u, cx + 9 * u, cy + 16 * u, st);
            RectF tag = new RectF(cx + 10 * u, cy - 15 * u, cx + 20 * u, cy - 4 * u);
            cv.drawRoundRect(tag, 2 * u, 2 * u, fl);
        } else if ("gear".equals(kind)) {
            Path p = new Path();
            int teeth = 8;
            for (int i = 0; i < teeth; i++) {
                double a = 2 * Math.PI * i / teeth;
                double r1 = 9.5 * u, r2 = 15.5 * u, half = 0.20;
                float[][] pts = new float[4][];
                double[] da = {-half, -half * 0.75, half * 0.75, half};
                double[] rr = {r1, r2, r2, r1};
                for (int k = 0; k < 4; k++) {
                    pts[k] = new float[]{(float) (cx + Math.cos(a + da[k]) * rr[k]),
                            (float) (cy + Math.sin(a + da[k]) * rr[k])};
                }
                p.moveTo(pts[0][0], pts[0][1]);
                for (int k = 1; k < 4; k++) p.lineTo(pts[k][0], pts[k][1]);
                p.close();
            }
            cv.drawPath(p, fl);
            Paint hole = new Paint(Paint.ANTI_ALIAS_FLAG);
            hole.setColor(0x00000000);
            hole.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
            cv.drawCircle(cx, cy, 5.4f * u, hole);
        } else if ("cards".equals(kind)) {
            cv.drawRoundRect(new RectF(cx - 13 * u, cy - 15 * u, cx + 5 * u, cy + 15 * u), 3 * u, 3 * u, st);
            cv.drawRoundRect(new RectF(cx - 4 * u, cy - 11 * u, cx + 13 * u, cy + 17 * u), 3 * u, 3 * u, st);
        } else if ("snow".equals(kind)) {
            for (int i = 0; i < 3; i++) {
                double a = Math.toRadians(60 * i);
                float x1 = (float) (cx - Math.cos(a) * 14 * u), y1 = (float) (cy - Math.sin(a) * 14 * u);
                float x2 = (float) (cx + Math.cos(a) * 14 * u), y2 = (float) (cy + Math.sin(a) * 14 * u);
                cv.drawLine(x1, y1, x2, y2, st);
                for (int s = -1; s <= 1; s += 2) {
                    double aa = a + s * 0.9;
                    cv.drawLine((float) (cx + Math.cos(a) * 9 * u), (float) (cy + Math.sin(a) * 9 * u),
                            (float) (cx + Math.cos(a) * 9 * u + Math.cos(aa) * 5 * u),
                            (float) (cy + Math.sin(a) * 9 * u + Math.sin(aa) * 5 * u), st);
                }
            }
        } else if ("grass".equals(kind)) {
            float[][] blades = {{-7, 15}, {-2, 20}, {3, 17}, {8, 13}};
            for (float[] b : blades) {
                cv.drawLine(cx + b[0] * u, cy + 15 * u, cx + (b[0] + 5) * u, cy + (15 - b[1]) * u, st);
            }
            cv.drawLine(cx - 15 * u, cy + 16 * u, cx + 15 * u, cy + 16 * u, st);
        } else if ("volley".equals(kind)) {
            cv.drawLine(cx - 14 * u, cy - 12 * u, cx - 14 * u, cy + 15 * u, st);
            cv.drawLine(cx + 14 * u, cy - 12 * u, cx + 14 * u, cy + 15 * u, st);
            cv.drawLine(cx - 14 * u, cy - 4 * u, cx + 14 * u, cy - 4 * u, st);
            for (int i = -7; i <= 7; i += 7) {
                cv.drawLine(cx + i * u, cy - 4 * u, cx + i * u, cy + 14 * u, st);
            }
            cv.drawLine(cx - 14 * u, cy + 5 * u, cx + 14 * u, cy + 5 * u, st);
            cv.drawLine(cx - 14 * u, cy + 14 * u, cx + 14 * u, cy + 14 * u, st);
        } else if ("bomb".equals(kind)) {
            cv.drawCircle(cx, cy + 1 * u, 11.5f * u, fl);
            cv.drawLine(cx + 6 * u, cy - 9 * u, cx + 11 * u, cy - 15 * u, st);
            cv.drawLine(cx + 11 * u, cy - 15 * u, cx + 15 * u, cy - 11 * u, st);
            cv.drawLine(cx + 15 * u, cy - 17 * u, cx + 18 * u, cy - 13 * u, st);
        } else if ("wall".equals(kind)) {
            cv.drawRect(cx - 15 * u, cy - 2 * u, cx + 15 * u, cy + 15 * u, st);
            for (int i = 0; i < 4; i++) {
                float x = cx - 15 * u + i * 7.5f * u;
                cv.drawRect(x, cy - 12 * u, x + 5 * u, cy - 2 * u, fl);
            }
        }
    }
}
