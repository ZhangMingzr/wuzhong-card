package wz.card.com;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;

/**
 * 选择攻击目标浮层：仿 1.5.1 正式版那一版样式
 * 深色蒙版 + 黄色标题「选择攻击目标」+ 圆角目标卡（圆形头像 / 名字 血量）+ 底部「取消」
 * 目标超过三人时第四个自动换行，最多一行三个。
 */
public class TargetPickerView extends View {

    public interface Pick {
        void onPick(Player p);
        void onCancel();
    }

    private static final int PER_ROW = 3;

    private final Player[] ps;
    private final Bitmap[] avatars;
    private final String[] emojis;
    private final int[] avatarColors;
    private final Pick pick;

    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pTitle = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final ArrayList<RectF> cardRects = new ArrayList<RectF>();
    private final RectF cancelRect = new RectF();
    private int pressed = -2;      // -2 无，-1 取消，>=0 目标序号
    private float titleY;
    private float titleSize;
    private float nameSize;

    public TargetPickerView(Context c, Player[] ps, Bitmap[] avatars, String[] emojis,
                            int[] avatarColors, Pick pick) {
        super(c);
        this.ps = ps;
        this.avatars = avatars;
        this.emojis = emojis;
        this.avatarColors = avatarColors;
        this.pick = pick;
        setClickable(true);
        setFocusable(true);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private void layout() {
        cardRects.clear();
        if (getWidth() == 0 || getHeight() == 0) return;
        int n = ps.length;
        float cw = dp(150), ch = dp(96);
        float gap = dp(14), gapY = dp(12);
        float avail = getWidth() - dp(20);
        if (PER_ROW * cw + (PER_ROW - 1) * gap > avail) {
            cw = (avail - (PER_ROW - 1) * gap) / PER_ROW;
        }
        int rows = (n + PER_ROW - 1) / PER_ROW;
        float blockH = rows * ch + (rows - 1) * gapY;
        float cancelH = dp(38);
        float titleGap = dp(52);      // 标题与卡片之间
        float cancelGap = dp(30);     // 卡片与取消之间
        float totalH = titleGap + blockH + cancelGap + cancelH;
        float top = (getHeight() - totalH) * 0.42f;

        titleSize = dp(23);
        nameSize = dp(15);
        titleY = top;

        float gridTop = top + titleGap;
        for (int i = 0; i < n; i++) {
            int row = i / PER_ROW;
            int col = i % PER_ROW;
            int inRow = Math.min(PER_ROW, n - row * PER_ROW);
            float rowW = inRow * cw + (inRow - 1) * gap;
            float x0 = (getWidth() - rowW) / 2f + col * (cw + gap);
            float y0 = gridTop + row * (ch + gapY);
            cardRects.add(new RectF(x0, y0, x0 + cw, y0 + ch));
        }
        float cwid = dp(116), chh = cancelH;
        float cy = gridTop + blockH + cancelGap;
        cancelRect.set((getWidth() - cwid) / 2f, cy, (getWidth() + cwid) / 2f, cy + chh);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        layout();
    }

    @Override
    protected void onDraw(Canvas c) {
        layout();
        // 深色蒙版（底下战场压暗，但还能看见）
        c.drawColor(0xB8000000);

        // 标题
        pTitle.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        pTitle.setTextSize(titleSize);
        pTitle.setColor(0xFFF5E04A);
        pTitle.setTextAlign(Paint.Align.CENTER);
        pTitle.setShadowLayer(dp(5), 0, dp(1), 0xC0000000);
        c.drawText("选择攻击目标", getWidth() / 2f, titleY + titleSize, pTitle);

        for (int i = 0; i < cardRects.size(); i++) {
            RectF r = cardRects.get(i);
            boolean down = pressed == i;
            pFill.setStyle(Paint.Style.FILL);
            pFill.setColor(down ? 0xFF4B4B86 : 0xFF3B3B66);
            c.drawRoundRect(r, dp(12), dp(12), pFill);
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(dp(1.6f));
            pStroke.setColor(down ? 0xFF9C9CFF : 0xFF6B6BAB);
            c.drawRoundRect(r, dp(12), dp(12), pStroke);

            float d = dp(40);
            float cx = r.centerX(), ay = r.top + dp(9);
            float acx = cx, acy = ay + d / 2f;

            // 圆形头像
            pFill.setStyle(Paint.Style.FILL);
            pFill.setColor(0xFF23234A);
            c.drawCircle(acx, acy, d / 2f, pFill);
            Bitmap bmp = avatars != null && i < avatars.length ? avatars[i] : null;
            if (bmp != null && !bmp.isRecycled()) {
                c.save();
                android.graphics.Path path = new android.graphics.Path();
                path.addCircle(acx, acy, d / 2f, android.graphics.Path.Direction.CW);
                c.clipPath(path);
                float sc = Math.max(d / (float) bmp.getWidth(), d / (float) bmp.getHeight());
                float dw = bmp.getWidth() * sc, dh = bmp.getHeight() * sc;
                // 必须用 src/dst 矩形版本：单参 drawBitmap 会按 bitmap 的 density 再放大一遍（xhdpi 上放 3 倍），
                // 圆心定位仍按原尺寸算，结果只露出图片左上角那一小块。
                RectF dstRect = new RectF(acx - dw / 2f, acy - dh / 2f, acx + dw / 2f, acy + dh / 2f);
                c.drawBitmap(bmp, null, dstRect, null);
                c.restore();
            } else {
                String em = emojis != null && i < emojis.length && emojis[i] != null && !emojis[i].isEmpty()
                        ? emojis[i] : "?";
                if (avatarColors != null && i < avatarColors.length) {
                    pFill.setColor(avatarColors[i] | 0xFF000000);
                    c.drawCircle(acx, acy, d / 2f, pFill);
                }
                pText.setTypeface(Typeface.DEFAULT);
                pText.setTextSize(d * 0.5f);
                pText.setColor(Color.WHITE);
                pText.setTextAlign(Paint.Align.CENTER);
                c.drawText(em, acx, acy + d * 0.18f, pText);
            }
            pStroke.setStyle(Paint.Style.STROKE);
            pStroke.setStrokeWidth(dp(1.2f));
            pStroke.setColor(0xFF7E7EBE);
            c.drawCircle(acx, acy, d / 2f, pStroke);

            // 名字 + 血量
            pText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            pText.setTextSize(nameSize);
            pText.setColor(0xFFFFFFFF);
            pText.setTextAlign(Paint.Align.CENTER);
            String label = ps[i].name + " " + Math.max(0, ps[i].hp) + "/" + ps[i].maxHp;
            c.drawText(label, r.centerX(), ay + d + dp(22), pText);
        }

        // 取消
        boolean cdown = pressed == -1;
        pFill.setStyle(Paint.Style.FILL);
        pFill.setColor(cdown ? 0xFF5C5C5C : 0xFF454545);
        c.drawRoundRect(cancelRect, dp(10), dp(10), pFill);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(dp(1.4f));
        pStroke.setColor(0xFF8A8A8A);
        c.drawRoundRect(cancelRect, dp(10), dp(10), pStroke);
        pText.setTypeface(Typeface.DEFAULT);
        pText.setTextSize(dp(16));
        pText.setColor(0xFFFFFFFF);
        pText.setTextAlign(Paint.Align.CENTER);
        c.drawText("取消", cancelRect.centerX(),
                cancelRect.centerY() + dp(5.6f), pText);
    }

    private int hit(float x, float y) {
        for (int i = 0; i < cardRects.size(); i++)
            if (cardRects.get(i).contains(x, y)) return i;
        if (cancelRect.contains(x, y)) return -1;
        return -2;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressed = hit(e.getX(), e.getY());
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                int h = hit(e.getX(), e.getY());
                if (h != pressed) { pressed = h; invalidate(); }
                return true;
            case MotionEvent.ACTION_UP:
                int up = hit(e.getX(), e.getY());
                pressed = -2;
                invalidate();
                if (up == -1) { pick.onCancel(); return true; }
                if (up >= 0) { pick.onPick(ps[up]); return true; }
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressed = -2;
                invalidate();
                return true;
        }
        return super.onTouchEvent(e);
    }
}
