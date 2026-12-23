package wz.card.com;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * 战斗打击特效层（和安卓同一套手感）：
 *   出牌飞向战场、命中冲击圈 + 红闪、伤害/回血飘字、防御护罩。
 * 全部在一个透明层上画，不拦鼠标；设置里「战斗特效」一关就整层不画。
 */
public class BeatFx extends JPanel {

    private static class Fly {
        BufferedImage img;
        float x, y, x0, y0, x1, y1;
        long begin, dur;
        int w0, h0, w1, h1;
        float arc;
    }

    private static class Ring {
        float x, y, r0, r1;
        long begin, dur;
        Color color;
        float flash;
    }

    private static class FloatText {
        float x, y;
        long begin, dur;
        String text;
        Color color;
        float size;
    }

    private static class Guard {
        Rectangle rect;
        long begin, dur;
    }

    private final List<Fly> flies = new ArrayList<Fly>();
    private final List<Ring> rings = new ArrayList<Ring>();
    private final List<FloatText> texts = new ArrayList<FloatText>();
    private final List<Guard> guards = new ArrayList<Guard>();
    private final Timer timer;

    BeatFx() {
        setOpaque(false);
        setFocusable(false);
        timer = new Timer(15, new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent e) { tick(); }
        });
    }

    private boolean on() {
        return !"false".equals(Store.pref("wz_fx", "true"));
    }

    private void ensureRunning() {
        if (!timer.isRunning() && on()) timer.start();
    }

    /** 出牌：牌面从来源（手牌/头像）飞向战场落点，飞行途中逐步放大 */
    void fly(BufferedImage img, Point from, Rectangle to) {
        if (!on() || img == null) return;
        Fly f = new Fly();
        f.img = img;
        f.x0 = from.x; f.y0 = from.y;
        f.x1 = to.x + to.width / 2f; f.y1 = to.y + to.height / 2f;
        f.w0 = Math.max(26, to.width / 3);
        f.h0 = Math.max(34, to.height / 3);
        f.w1 = to.width; f.h1 = to.height;
        f.begin = System.currentTimeMillis();
        f.dur = 260;
        f.arc = -Math.max(30, Math.abs(f.x1 - f.x0) * 0.14f);
        f.x = f.x0; f.y = f.y0;
        flies.add(f);
        ensureRunning();
    }

    /** 命中：冲击圈扩散 + 一圈红闪 */
    void impact(Point center, Color color) {
        if (!on()) return;
        Ring r = new Ring();
        r.x = center.x; r.y = center.y;
        r.r0 = 8; r.r1 = 62;
        r.begin = System.currentTimeMillis();
        r.dur = 330;
        r.color = color == null ? new Color(0xFF5252) : color;
        r.flash = 1f;
        rings.add(r);
        ensureRunning();
    }

    /** 伤害 / 回血飘字 */
    void floatText(Point at, String text, Color color, float size) {
        if (!on() || text == null) return;
        FloatText t = new FloatText();
        t.x = at.x; t.y = at.y;
        t.text = text;
        t.color = color == null ? new Color(0xFF5252) : color;
        t.size = size;
        t.begin = System.currentTimeMillis();
        t.dur = 900;
        texts.add(t);
        ensureRunning();
    }

    /** 防御护罩：在战场牌外面罩一层光罩 */
    void guard(Rectangle rect) {
        if (!on() || rect == null) return;
        Guard g = new Guard();
        g.rect = rect;
        g.begin = System.currentTimeMillis();
        g.dur = 620;
        guards.add(g);
        ensureRunning();
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (int i = flies.size() - 1; i >= 0; i--) if (now - flies.get(i).begin > flies.get(i).dur) flies.remove(i);
        for (int i = rings.size() - 1; i >= 0; i--) if (now - rings.get(i).begin > rings.get(i).dur) rings.remove(i);
        for (int i = texts.size() - 1; i >= 0; i--) if (now - texts.get(i).begin > texts.get(i).dur) texts.remove(i);
        for (int i = guards.size() - 1; i >= 0; i--) if (now - guards.get(i).begin > guards.get(i).dur) guards.remove(i);
        repaint();
        if (flies.isEmpty() && rings.isEmpty() && texts.isEmpty() && guards.isEmpty()) timer.stop();
    }

    @Override
    protected void paintComponent(Graphics g) {
        if (!on()) return;
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        long now = System.currentTimeMillis();

        for (Guard gd : guards) {
            float p = (now - gd.begin) / (float) gd.dur;
            float a = Math.max(0f, 1f - p);
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a * 0.85f));
            g2.setColor(new Color(0x6FB6FF));
            g2.setStroke(new BasicStroke(3f));
            Rectangle r = gd.rect;
            int grow = (int) (p * 8);
            g2.drawRoundRect(r.x - grow, r.y - grow, r.width + grow * 2, r.height + grow * 2, 10, 10);
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a * 0.18f));
            g2.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10);
        }

        for (Fly f : flies) {
            float p = Math.min(1f, (now - f.begin) / (float) f.dur);
            float e = 1f - (float) Math.pow(1f - p, 2.2);   // 先快后慢
            float x = f.x0 + (f.x1 - f.x0) * e;
            float y = f.y0 + (f.y1 - f.y0) * e + (float) Math.sin(e * Math.PI) * f.arc;
            int w = (int) (f.w0 + (f.w1 - f.w0) * e);
            int h = (int) (f.h0 + (f.h1 - f.h0) * e);
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 1f));
            g2.setColor(new Color(0, 0, 0, 120));
            g2.fillRoundRect((int) x - w / 2 + 3, (int) y - h / 2 + 5, w, h, 8, 8);
            g2.drawImage(f.img, (int) x - w / 2, (int) y - h / 2, w, h, null);
            g2.setColor(new Color(255, 138, 61, (int) (160 * (1 - p))));
            g2.setStroke(new BasicStroke(2f));
            g2.drawRoundRect((int) x - w / 2, (int) y - h / 2, w, h, 8, 8);
        }

        for (Ring r : rings) {
            float p = Math.min(1f, (now - r.begin) / (float) r.dur);
            float rad = r.r0 + (r.r1 - r.r0) * p;
            float a = Math.max(0f, 1f - p);
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a * 0.95f));
            g2.setColor(r.color);
            g2.setStroke(new BasicStroke(3.2f));
            g2.drawOval((int) (r.x - rad), (int) (r.y - rad), (int) (rad * 2), (int) (rad * 2));
            // 红闪：开头 40% 时间内整片淡红
            if (p < 0.4f) {
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (0.4f - p) * 0.5f));
                g2.setColor(new Color(255, 60, 60));
                g2.fillOval((int) (r.x - rad * 1.4f), (int) (r.y - rad * 1.4f),
                        (int) (rad * 2.8f), (int) (rad * 2.8f));
            }
        }

        for (FloatText t : texts) {
            float p = Math.min(1f, (now - t.begin) / (float) t.dur);
            float a = p < 0.75f ? 1f : (1f - p) / 0.25f;
            int dy = (int) (-46 * p);
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, a)));
            Font f = getFont() == null ? new Font("SansSerif", Font.BOLD, 20)
                    : getFont().deriveFont(Font.BOLD, t.size);
            g2.setFont(f);
            String s = t.text;
            int tw = g2.getFontMetrics().stringWidth(s);
            int x = (int) t.x - tw / 2;
            int y = (int) t.y + dy;
            g2.setColor(new Color(0, 0, 0, 170));
            g2.drawString(s, x + 2, y + 2);
            g2.setColor(t.color);
            g2.drawString(s, x, y);
        }
        g2.dispose();
    }
}
