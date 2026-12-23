package wz.card.com;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;

/**
 * 选择攻击目标浮层（PC）：和安卓 TargetPickerView 同一套数值，仿 1.5.1 正式版
 * 深色蒙版 + 黄色标题「选择攻击目标」+ 圆角目标卡（圆形头像 / 名字 血量）+ 底部「取消」
 * 目标超过三人时第四个换行，一行最多三个。
 *
 * 安卓那套写的是 dp，1080p 竖屏密度 3、横屏高度正好 720dp，
 * 这里按「窗口高度 / 720」当 1dp，保证和手机上的比例、间距一致。
 */
public class TargetPickerOverlay extends JComponent {

    public interface Pick {
        void onPick(Player p);
        void onCancel();
    }

    private static final int PER_ROW = 3;

    private final List<Player> players;
    private final Pick pick;
    private final List<Rectangle> cardRects = new ArrayList<Rectangle>();
    private final Rectangle cancelRect = new Rectangle();
    private int pressed = -2;

    public TargetPickerOverlay(List<Player> players, Pick pick) {
        this.players = players;
        this.pick = pick;
        setOpaque(false);
        addMouseListener(new java.awt.event.MouseAdapter() {
            public void mousePressed(java.awt.event.MouseEvent e) {
                pressed = hit(e.getX(), e.getY());
                repaint();
            }
            public void mouseReleased(java.awt.event.MouseEvent e) {
                int up = hit(e.getX(), e.getY());
                pressed = -2;
                repaint();
                if (up == -1) TargetPickerOverlay.this.pick.onCancel();
                else if (up >= 0) TargetPickerOverlay.this.pick.onPick(TargetPickerOverlay.this.players.get(up));
            }
        });
        addMouseMotionListener(new java.awt.event.MouseMotionAdapter() {
            public void mouseMoved(java.awt.event.MouseEvent e) {
                int h = hit(e.getX(), e.getY());
                if (h != pressed) { pressed = h; repaint(); }
            }
        });
    }

    /** 1dp = 窗口高度 / 720（安卓横屏 720dp），夹在 0.85~1.8 之间防太小太大 */
    private float s() {
        int h = getHeight();
        if (h <= 0) h = 680;
        float v = h / 720f;
        return Math.max(0.85f, Math.min(1.8f, v));
    }

    private int dp(float v) {
        return Math.round(v * s());
    }

    private void computeLayout() {
        cardRects.clear();
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        int n = players.size();
        float cw = dp(150), ch = dp(96);
        float gap = dp(14), gapY = dp(12);
        float avail = w - dp(20);
        if (PER_ROW * cw + (PER_ROW - 1) * gap > avail)
            cw = (avail - (PER_ROW - 1) * gap) / PER_ROW;
        int rows = (n + PER_ROW - 1) / PER_ROW;
        float blockH = rows * ch + (rows - 1) * gapY;
        float cancelH = dp(38);
        float titleGap = dp(52);
        float cancelGap = dp(30);
        float totalH = titleGap + blockH + cancelGap + cancelH;
        float top = (h - totalH) * 0.42f;
        float gridTop = top + titleGap;
        for (int i = 0; i < n; i++) {
            int row = i / PER_ROW, col = i % PER_ROW;
            int inRow = Math.min(PER_ROW, n - row * PER_ROW);
            float rowW = inRow * cw + (inRow - 1) * gap;
            float x0 = (w - rowW) / 2f + col * (cw + gap);
            float y0 = gridTop + row * (ch + gapY);
            cardRects.add(new Rectangle(Math.round(x0), Math.round(y0), Math.round(cw), Math.round(ch)));
        }
        float cwid = dp(116);
        int cy = Math.round(gridTop + blockH + cancelGap);
        cancelRect.setBounds(Math.round((w - cwid) / 2f), cy, Math.round(cwid), Math.round(cancelH));
    }

    private int hit(int x, int y) {
        computeLayout();
        for (int i = 0; i < cardRects.size(); i++)
            if (cardRects.get(i).contains(x, y)) return i;
        if (cancelRect.contains(x, y)) return -1;
        return -2;
    }

    @Override
    protected void paintComponent(Graphics g) {
        computeLayout();
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        // 0xB8000000 蒙版
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 184 / 255f));
        g2.setColor(Color.BLACK);
        g2.fillRect(0, 0, getWidth(), getHeight());
        g2.setComposite(AlphaComposite.SrcOver);

        // 标题：23dp bold 黄字，居中，带投影
        int titleSize = dp(23);
        float titleBase = cardRects.isEmpty() ? dp(46)
                : cardRects.get(0).y - dp(52) + titleSize;
        g2.setFont(new Font("Dialog", Font.BOLD, titleSize));
        FontMetrics fm = g2.getFontMetrics();
        String title = "选择攻击目标";
        int tx = (getWidth() - fm.stringWidth(title)) / 2;
        g2.setColor(new Color(0xC0000000, true));
        g2.drawString(title, tx, titleBase + dp(1));
        g2.setColor(new Color(0xFFF5E04A));
        g2.drawString(title, tx, titleBase);

        int nameSize = dp(15);
        for (int i = 0; i < cardRects.size(); i++) {
            Rectangle r = cardRects.get(i);
            Player p = players.get(i);
            boolean down = pressed == i;
            g2.setColor(down ? new Color(0xFF4B4B86) : new Color(0xFF3B3B66));
            g2.fillRoundRect(r.x, r.y, r.width, r.height, dp(12), dp(12));
            g2.setColor(down ? new Color(0xFF9C9CFF) : new Color(0xFF6B6BAB));
            g2.setStroke(new BasicStroke(dp(1.6f) <= 0 ? 1 : Math.max(1f, dp(1.6f))));
            g2.drawRoundRect(r.x, r.y, r.width, r.height, dp(12), dp(12));

            int d = dp(40);
            int acx = r.x + r.width / 2;
            int ay = r.y + dp(9);
            int acy = ay + d / 2;
            g2.setColor(new Color(0xFF23234A));
            g2.fillOval(acx - d / 2, acy - d / 2, d, d);
            BufferedImage bmp = avatarOf(p);
            if (bmp != null) {
                java.awt.Shape old = g2.getClip();
                g2.clip(new Ellipse2D.Float(acx - d / 2f, acy - d / 2f, d, d));
                double sc = Math.max(d / (double) bmp.getWidth(), d / (double) bmp.getHeight());
                int dw = (int) Math.ceil(bmp.getWidth() * sc), dh = (int) Math.ceil(bmp.getHeight() * sc);
                g2.drawImage(bmp, acx - dw / 2, acy - dh / 2, dw, dh, null);
                g2.setClip(old);
            } else {
                String em = p.avatarEmoji == null || p.avatarEmoji.isEmpty() ? "?" : p.avatarEmoji;
                g2.setColor(new Color(p.avatarColor | 0xFF000000));
                g2.fillOval(acx - d / 2, acy - d / 2, d, d);
                g2.setFont(new Font("Dialog", Font.PLAIN, Math.max(10, dp(20))));
                g2.setColor(Color.WHITE);
                FontMetrics e = g2.getFontMetrics();
                g2.drawString(em, acx - e.stringWidth(em) / 2,
                        acy + (e.getAscent() - e.getDescent()) / 2);
            }
            g2.setColor(new Color(0xFF7E7EBE));
            g2.setStroke(new BasicStroke(Math.max(1f, dp(1.2f))));
            g2.drawOval(acx - d / 2, acy - d / 2, d, d);

            g2.setFont(new Font("Dialog", Font.BOLD, nameSize));
            g2.setColor(Color.WHITE);
            String label = p.name + " " + Math.max(0, p.hp) + "/" + p.maxHp;
            FontMetrics lf = g2.getFontMetrics();
            g2.drawString(label, r.x + (r.width - lf.stringWidth(label)) / 2, ay + d + dp(22));
        }

        // 取消：116×38dp
        boolean cdown = pressed == -1;
        g2.setColor(cdown ? new Color(0xFF5C5C5C) : new Color(0xFF454545));
        g2.fillRoundRect(cancelRect.x, cancelRect.y, cancelRect.width, cancelRect.height, dp(10), dp(10));
        g2.setColor(new Color(0xFF8A8A8A));
        g2.setStroke(new BasicStroke(Math.max(1f, dp(1.4f))));
        g2.drawRoundRect(cancelRect.x, cancelRect.y, cancelRect.width, cancelRect.height, dp(10), dp(10));
        g2.setFont(new Font("Dialog", Font.PLAIN, dp(16)));
        g2.setColor(Color.WHITE);
        FontMetrics cf = g2.getFontMetrics();
        g2.drawString("取消", cancelRect.x + (cancelRect.width - cf.stringWidth("取消")) / 2,
                cancelRect.y + (cancelRect.height + cf.getAscent() - cf.getDescent()) / 2);
        g2.dispose();
    }

    private BufferedImage avatarOf(Player p) {
        if (p == null) return null;
        // 和安卓同口径：自选表情就画表情；AI / 大秦单位用 enemy_avatar 头像图
        if (p.isAI) return GamePanel.aiAvatarImage(p);
        if (p.avatarEmoji != null && !p.avatarEmoji.isEmpty()) return null;
        BufferedImage mine = Assets.image("/assets/wz_avatar.png");
        return mine != null ? mine : Assets.image("/assets/enemy_avatar.png");
    }
}
