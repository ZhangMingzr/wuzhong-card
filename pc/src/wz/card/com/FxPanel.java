package wz.card.com;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/** 特效层：飘雪 + 大风吹飞（落叶式）。 */
public class FxPanel extends JPanel {
    private static class Flake {
        float x, y, size, speed, phase, alpha;
    }
    private static class Fly {
        BufferedImage img;
        float startX, startY, tx, ty, phase, sway, lift, rot0, dir;
        long dur;
        long begin;
        int w, h;
    }

    private final List<Flake> flakes = new ArrayList<Flake>();
    private final List<Fly> flies = new ArrayList<Fly>();
    private final Random rng = new Random(20251106L);
    private boolean snow;
    private Timer timer;

    FxPanel() {
        setOpaque(false);
        timer = new Timer(40, new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent e) { tick(); }
        });
    }

    void setSnow(boolean on) {
        snow = on;
        if (on && !timer.isRunning()) timer.start();
        if (!on && flies.isEmpty()) timer.stop();
    }

    private void initFlakes() {
        flakes.clear();
        int n = Math.max(14, getWidth() / 22);
        for (int i = 0; i < n; i++) {
            Flake f = new Flake();
            f.x = rng.nextInt(Math.max(1, getWidth()));
            f.y = rng.nextInt(Math.max(1, getHeight()));
            f.size = 1.2f + rng.nextFloat() * 2.2f;
            f.speed = 0.8f + rng.nextFloat() * 1.4f;
            f.phase = rng.nextFloat() * (float) Math.PI * 2;
            f.alpha = 0.45f + rng.nextFloat() * 0.5f;
            flakes.add(f);
        }
    }

    @Override
    public void doLayout() {
        super.doLayout();
        if (snow && flakes.isEmpty()) initFlakes();
    }

    /** 吹飞：anchor 为起飞位置（与本层同坐标系）。 */
    void blow(Point anchor, java.util.List<CardDef> cards) {
        if (cards == null || cards.isEmpty()) return;
        Point base = anchor;
        int screenW = getWidth(), screenH = getHeight();
        long now = System.currentTimeMillis();
        for (int k = 0; k < cards.size(); k++) {
            CardDef c = cards.get(k);
            if (c == null) continue;
            BufferedImage bi = Assets.card(c.id);
            if (bi == null) continue;
            Fly fly = new Fly();
            fly.img = bi;
            fly.w = 52; fly.h = 76;
            fly.startX = base.x - fly.w / 2f + (k == 0 ? -26 : 22);
            fly.startY = base.y - fly.h / 2f + (k == 0 ? -8 : 10);
            fly.rot0 = cards.size() > 1 ? (k == 0 ? -16f : 18f) : 10f;
            fly.dir = (k % 2 == 0) ? -1f : 1f;
            fly.tx = screenW * (0.76f + 0.10f * (k % 2)) + 4;
            fly.ty = screenH * (0.74f + 0.10f * ((k + 1) % 2));
            fly.phase = k * 1.7f + 0.6f;
            fly.sway = 34 + k * 8;
            fly.lift = 66 + k * 14;
            fly.dur = 2100 + k * 220L;
            fly.begin = now;
            flies.add(fly);
        }
        if (!timer.isRunning()) timer.start();
    }

    private void tick() {
        if (snow) {
            for (Flake f : flakes) {
                f.y += f.speed;
                f.x += (float) Math.sin(f.phase) * 0.7f;
                f.phase += 0.045f;
                if (f.y > getHeight() + 12) {
                    f.x = rng.nextInt(Math.max(1, getWidth()));
                    f.y = -12f;
                }
            }
        }
        long now = System.currentTimeMillis();
        java.util.Iterator<Fly> it = flies.iterator();
        while (it.hasNext()) {
            Fly f = it.next();
            if (now - f.begin > f.dur + 80) it.remove();
        }
        if (!snow && flies.isEmpty()) timer.stop();
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

        if (snow) {
            g2.setColor(Color.WHITE);
            for (Flake f : flakes) {
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, f.alpha));
                g2.fillOval((int) f.x, (int) f.y, (int) f.size, (int) f.size);
            }
        }

        long now = System.currentTimeMillis();
        for (Fly f : flies) {
            float t = Math.min(1f, (now - f.begin) / (float) f.dur);
            float x, y, rot, alpha = 1f, sc = 1f;
            float fallEnd = 0.76f;
            if (t <= fallEnd) {
                float u = t / fallEnd;
                float e = 1f - (float) Math.pow(1f - u, 1.8f);
                x = f.startX + (f.tx - f.startX) * e
                        + (float) Math.sin(u * Math.PI * 2.6f + f.phase) * f.sway * (1f - u * 0.55f);
                y = f.startY + (f.ty - f.startY) * e
                        - (float) Math.sin(u * Math.PI) * f.lift;
                rot = f.rot0 + f.dir * 190f * e;
                sc = 1f - 0.045f * (float) Math.sin(u * Math.PI * 3.2f + f.phase);
            } else {
                float u = (t - fallEnd) / (1f - fallEnd);
                float e = u * u;
                x = f.tx + (getWidth() + f.w * 2.2f - f.tx) * e;
                y = f.ty + getHeight() * 0.34f * e;
                rot = f.rot0 + f.dir * (190f + 210f * e);
                alpha = 1f - 0.25f * e;
            }
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
            AffineTransform at = new AffineTransform();
            at.translate(x, y);
            at.rotate(Math.toRadians(rot));
            at.scale(sc, 1f);
            g2.drawImage(f.img, at, null);
        }
        g2.dispose();
    }
}
