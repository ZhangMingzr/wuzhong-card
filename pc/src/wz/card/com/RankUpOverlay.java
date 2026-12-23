package wz.card.com;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.Timer;

/**
 * 段位晋升弹层（和安卓同一套：全屏压暗 + 光柱 + 段位名从下往上浮）。
 * 点一下就跳过，1.9 秒自己收。
 */
public class RankUpOverlay extends JDialog {

    private final String tierAfter;
    private final long begin = System.currentTimeMillis();
    private final long dur = 1900;
    private final JComponent canvas;
    private final Timer timer;

    RankUpOverlay(String tierAfter) {
        super((java.awt.Frame) null, true);
        this.tierAfter = tierAfter == null ? "" : tierAfter;
        setUndecorated(true);
        setBackground(new Color(0, 0, 0, 0));
        java.awt.Dimension scr = Toolkit.getDefaultToolkit().getScreenSize();
        setBounds(0, 0, scr.width, scr.height);

        canvas = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                paintOverlay(g, getWidth(), getHeight());
            }
        };
        canvas.setOpaque(false);
        canvas.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { close(); }
        });
        setContentPane(canvas);

        timer = new Timer(16, new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                long t = System.currentTimeMillis() - begin;
                if (t > dur) { close(); return; }
                canvas.repaint();
            }
        });
    }

    private void close() {
        timer.stop();
        dispose();
    }

    void showModal() {
        timer.start();
        setVisible(true);
    }

    private void paintOverlay(Graphics g, int w, int h) {
        long t = System.currentTimeMillis() - begin;
        float p = Math.min(1f, t / (float) dur);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // 压暗（先浓后淡）
        float dark = p < 0.15f ? p / 0.15f : (p > 0.85f ? (1f - p) / 0.15f : 1f);
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, dark) * 0.82f));
        g2.setColor(new Color(0x05060E));
        g2.fillRect(0, 0, w, h);

        int cx = w / 2, cy = h / 2;
        // 背后光柱
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, dark) * 0.5f));
        for (int i = 6; i >= 1; i--) {
            g2.setColor(new Color(255, 196, 92, 16));
            g2.fillOval(cx - i * 90, cy - i * 60, i * 180, i * 120);
        }

        // 文字上浮
        float rise = (1f - (float) Math.pow(1f - Math.min(1f, p / 0.45f), 2.0));
        int dy = (int) ((1 - rise) * 60);
        float ta = Math.max(0f, Math.min(1f, p < 0.1f ? p / 0.1f : (p > 0.9f ? (1f - p) / 0.1f : 1f)));

        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, ta));
        g2.setColor(new Color(0xFFD980));
        g2.setFont(new Font("SansSerif", Font.BOLD, 30));
        drawCentered(g2, "段 位 晋 升", cx, cy - 86 + dy);

        g2.setFont(new Font("SansSerif", Font.BOLD, 54));
        g2.setColor(Color.WHITE);
        drawCentered(g2, tierAfter, cx, cy - 10 + dy);

        // 下划线
        int lw = 260;
        g2.setColor(new Color(0xFFD980));
        g2.setStroke(new BasicStroke(2.4f));
        g2.drawLine(cx - lw / 2, cy + 30 + dy, cx + lw / 2, cy + 30 + dy);
        g2.drawLine(cx - lw / 2, cy + 36 + dy, cx + lw / 2, cy + 36 + dy);

        g2.setFont(new Font("SansSerif", Font.PLAIN, 15));
        g2.setColor(new Color(0xC8CBE0));
        drawCentered(g2, "掉段保护已刷新 · 点一下继续", cx, cy + 82 + dy);
        g2.dispose();
    }

    private void drawCentered(Graphics2D g2, String s, int cx, int y) {
        int w = g2.getFontMetrics().stringWidth(s);
        g2.drawString(s, cx - w / 2, y);
    }
}
