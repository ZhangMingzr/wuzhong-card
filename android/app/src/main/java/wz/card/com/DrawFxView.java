package wz.card.com;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 抽卡特效：牌面从屏幕左边往右一直飘，中间一个橙色选中框，减速停下后
 * 停在框里那张就是抽到的牌（结果由调用方先定，动画只是把它转到中间）。
 */
public class DrawFxView extends View {

    public interface Listener {
        void onResult(CardDef card);
    }

    private final List<CardDef> cards = new ArrayList<CardDef>();
    private final Map<String, Bitmap> cache = new HashMap<String, Bitmap>();

    private final Paint pCard = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pFrame = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pRail = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path clip = new Path();

    private float off = 0f;
    private float speed = 520f;          // px/s
    private boolean spinning = false;    // 正在减速定格
    private boolean hold = false;        // 停下后不再滚，等下一次抽
    private long lastMs = 0L;

    private float animStart = 0f, animDelta = 0f;
    private long animDur = 1900L, animT0 = 0L;
    private int targetIdx = -1;
    private CardDef result = null;
    private Listener listener;
    private long spinDur = 1900L;

    public DrawFxView(Context c) {
        super(c);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        pCard.setFilterBitmap(true);
        pBorder.setStyle(Paint.Style.STROKE);
        pBorder.setStrokeWidth(dp(1f));
        pBorder.setColor(0x4D78AAD2);
        pFrame.setStyle(Paint.Style.STROKE);
        pFrame.setStrokeWidth(dp(2f));
        pFrame.setColor(0xFFF07A18);
        pGlow.setStyle(Paint.Style.STROKE);
        pGlow.setStrokeWidth(dp(2.5f));
        pGlow.setColor(0xFFFFB45C);
        pRail.setColor(0x66F07A18);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    /** 轨道上要飘的牌（一般给 20 来张随机牌，抽到的那张会自动补进去） */
    public void setCards(List<CardDef> list) {
        cards.clear();
        if (list != null) cards.addAll(list);
        off = 0f;
        invalidate();
    }

    public boolean spinning() {
        return spinning;
    }

    /** 单次转动的时长（毫秒） */
    public void setSpinDuration(long ms) {
        if (ms > 300L) spinDur = ms;
    }

    /** 点一下直接停：立刻跳到终点了 */
    public void finishNow() {
        if (!spinning) return;
        off = animStart + animDelta;
        animT0 = SystemClock.uptimeMillis() - spinDur - 1L;
        postInvalidateOnAnimation();
    }

    /** 抽走一张后补一张新的进来（换掉同 id 的那张） */
    public void replaceCard(String outId, CardDef in) {
        if (outId == null || in == null) return;
        for (int i = 0; i < cards.size(); i++) {
            CardDef d = cards.get(i);
            if (d != null && outId.equals(d.id)) {
                cards.set(i, in);
                invalidate();
                return;
            }
        }
    }

    /** 把 card 转到中间停住，停稳后回调 */
    public void spin(CardDef card, Listener l) {
        if (cards.isEmpty() || spinning) return;
        int idx = -1;
        for (int i = 0; i < cards.size(); i++) {
            CardDef d = cards.get(i);
            if (d != null && card != null && d.id.equals(card.id)) { idx = i; break; }
        }
        if (idx < 0) {
            cards.add(card);
            idx = cards.size() - 1;
        }
        listener = l;
        result = null;
        targetIdx = idx;
        spinning = true;
        hold = false;

        float w = getWidth();
        if (w <= 0) w = getResources().getDisplayMetrics().widthPixels;
        float cardH = cardH();
        float cardW = cardH * 0.715f;
        float pitch = cardW * 1.16f;
        float total = pitch * cards.size();

        float maxOff = Math.max(1f, total);
        float want = (w - cardW) / 2f + pitch;                 // 让卡片左边缘落在正中
        float targetOff = mod(idx * pitch - want, maxOff);
        float o0 = mod(off, maxOff);
        float delta = mod(targetOff - o0, maxOff) + total * 2f;  // 多转两圈

        animStart = off;
        animDelta = delta;
        animDur = spinDur;
        animT0 = SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    }

    /** 让 targetIdx 那张牌正好落在中间时需要的滚动量（用当前实际宽度算，避免差半张/一张） */
    private float centeredOff(float w) {
        if (cards.isEmpty()) return off;
        float cW = cardH() * 0.715f;
        float pit = cW * 1.16f;
        float tot = Math.max(1f, pit * cards.size());
        float want = (w - cW) / 2f + pit;
        int idx = (targetIdx >= 0 && targetIdx < cards.size()) ? targetIdx : 0;
        float o = mod(idx * pit - want, tot);
        // 保留原来的圈数，画面不瞬移
        float base = off - mod(off, tot);
        return base + o;
    }

    private static float mod(float a, float m) {
        float r = a % m;
        return r < 0 ? r + m : r;
    }

    private static float easeOutCubic(float p) {
        float q = 1f - p;
        return 1f - q * q * q;
    }

    private float cardH() {
        return Math.max(dp(96), getHeight() * 0.60f);
    }

    private Bitmap bmp(String id) {
        if (id == null) return null;
        Bitmap b = cache.get(id);
        if (b != null) return b;
        try {
            String name = "502jiaoshui".equals(id) ? "n502jiaoshui" : ("naichabing".equals(id) ? "mixuebingbingnaicha" : id);
            int res = getResources().getIdentifier(name, "drawable", getContext().getPackageName());
            if (res != 0) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inPreferredConfig = Bitmap.Config.ARGB_8888;
                b = BitmapFactory.decodeResource(getResources(), res, o);
            } else {
                b = Mods.bitmap(getContext(), id);
            }
        } catch (Throwable ignored) {
        }
        if (b != null) cache.put(id, b);
        return b;
    }

    @Override
    protected void onDraw(Canvas cv) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        long now = SystemClock.uptimeMillis();
        if (spinning) {
            float p = animDur <= 0 ? 1f : Math.min(1f, (now - animT0) / (float) animDur);
            off = animStart + animDelta * easeOutCubic(p);
            if (p >= 1f) {
                spinning = false;
                hold = true;
                lastMs = 0L;
                off = centeredOff(w);   // 按实际宽度把目标牌精确对到中间，防止差一张
                if (targetIdx >= 0 && targetIdx < cards.size()) {
                    result = cards.get(targetIdx);
                    if (listener != null) listener.onResult(result);
                }
            }
        } else if (!hold) {
            if (lastMs == 0L) lastMs = now;
            float dt = Math.min(0.05f, (now - lastMs) / 1000f);
            lastMs = now;
            off += speed * dt;
        } else {
            lastMs = 0L;
            off = centeredOff(w);   // 停住后每帧按当前宽度重新对中（弹窗尺寸变了也不会错位）
        }

        float cardH = cardH();
        float cardW = cardH * 0.715f;
        float pitch = cardW * 1.16f;
        float total = pitch * cards.size();
        float top = (h - cardH) / 2f;

        // 轨道线
        cv.drawLine(0, h / 2f, w, h / 2f, pRail);

        for (int i = 0; i < cards.size(); i++) {
            float x = mod(i * pitch - off, total) - pitch;
            if (x > w + pitch || x < -pitch * 2f) continue;
            CardDef d = cards.get(i);
            Bitmap b = bmp(d == null ? null : d.id);
            rect.set(x, top, x + cardW, top + cardH);

            float cx = (rect.left + rect.right) / 2f, cy = (rect.top + rect.bottom) / 2f;
            clip.reset();
            clip.addRoundRect(rect, dp(8), dp(8), Path.Direction.CW);
            cv.save();
            cv.clipPath(clip);
            if (b != null) {
                cv.drawBitmap(b, null, rect, pCard);
            } else {
                pCard.setColor(0xFF0B1A26);
                cv.drawRect(rect, pCard);
                pCard.setColor(0xFF16283A);
            }
            cv.restore();

            // 卡片描边（选中那张给橙色双描边）
            boolean chosen = result != null && d != null && d.id.equals(result.id)
                    && Math.abs(cx - w / 2f) < cardW * 0.6f;
            if (chosen) {
                int st = result == null ? 0 : result.stars;
                float k = st >= 5 ? 1.6f : (st >= 4 ? 1.2f : 1f);
                pGlow.setStrokeWidth(dp(2.5f * k));
                pGlow.setColor(st >= 5 ? 0xFFFFE08A : (st >= 4 ? 0xFFFFC46B : 0xFFFFB45C));
                rect.inset(dp(1.5f), dp(1.5f));
                cv.drawRoundRect(rect, dp(8), dp(8), pGlow);
                rect.inset(-dp(1.5f), -dp(1.5f));
                if (st >= 4) {
                    rect.inset(-dp(3f), -dp(3f));
                    pGlow.setStrokeWidth(dp(1.2f));
                    cv.drawRoundRect(rect, dp(10), dp(10), pGlow);
                    rect.inset(dp(3f), dp(3f));
                }
                pGlow.setStrokeWidth(dp(2.5f));
            } else {
                cv.drawRoundRect(rect, dp(8), dp(8), pBorder);
            }
        }

        // 中央选中框
        float fx = (w - cardW) / 2f;
        rect.set(fx, top, fx + cardW, top + cardH);
        float inset = dp(6);
        rect.inset(-inset, -inset);
        cv.drawRoundRect(rect, dp(11), dp(11), pFrame);

        // 框下小三角
        Path arrow = new Path();
        float ay = rect.bottom + dp(7), ax = w / 2f, s = dp(7);
        arrow.moveTo(ax - s, ay);
        arrow.lineTo(ax + s, ay);
        arrow.lineTo(ax, ay + s * 1.15f);
        arrow.close();
        pFrame.setStyle(Paint.Style.FILL);
        cv.drawPath(arrow, pFrame);
        pFrame.setStyle(Paint.Style.STROKE);

        if (spinning || !hold) postInvalidateOnAnimation();
    }

    /** 停下后想让它重新滚起来（下一次抽之前调用） */
    public void resume() {
        hold = false;
        lastMs = 0L;
        postInvalidateOnAnimation();
    }

    public void clearChosen() {
        result = null;
        invalidate();
    }
}
