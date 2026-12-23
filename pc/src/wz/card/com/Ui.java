package wz.card.com;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.JLabel;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

/** UI 小工具：圆角按钮、弹窗、toast。 */
public class Ui {

    public static JButton roundButton(String text, Color color) {
        final RoundedButton b = new RoundedButton(text, color);
        b.setForeground(Color.WHITE);
        b.setFocusPainted(false);
        b.setBorderPainted(false);
        b.setContentAreaFilled(false);
        b.setPreferredSize(new Dimension(160, 46));
        return b;
    }

    public static class RoundedButton extends JButton {
        private Color base;
        private boolean hover;

        RoundedButton(String text, Color c) {
            super(text);
            this.base = c;
            addMouseListener(new MouseAdapter() {
                public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                public void mouseExited(MouseEvent e) { hover = false; repaint(); }
            });
        }

        public void setBase(Color c) { base = c; repaint(); }

        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(hover ? base.brighter() : base);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 16, 16);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** 短暂提示（右下角小窗）。 */
    /** 滚动条统一换成暗色细条，别让系统灰白条破坏整体 */
    public static void darkScroll(javax.swing.JScrollPane sp) {
        if (sp == null) return;
        Color track = new Color(0x14, 0x15, 0x24);
        sp.setBorder(null);
        sp.setBackground(track);
        if (sp.getViewport() != null) sp.getViewport().setOpaque(false);
        styleBar(sp.getVerticalScrollBar(), track);
        styleBar(sp.getHorizontalScrollBar(), track);
    }

    private static void styleBar(javax.swing.JScrollBar b, final Color track) {
        if (b == null) return;
        b.setOpaque(false);
        b.setUnitIncrement(18);
        b.setPreferredSize(new Dimension(
                b.getOrientation() == javax.swing.JScrollBar.VERTICAL ? 8 : 8,
                b.getOrientation() == javax.swing.JScrollBar.VERTICAL ? 0 : 8));
        b.setUI(new javax.swing.plaf.basic.BasicScrollBarUI() {
            @Override protected void configureScrollBarColors() { }
            @Override protected javax.swing.JButton createDecreaseButton(int o) { return zeroButton(); }
            @Override protected javax.swing.JButton createIncreaseButton(int o) { return zeroButton(); }
            private javax.swing.JButton zeroButton() {
                javax.swing.JButton bt = new javax.swing.JButton();
                bt.setPreferredSize(new Dimension(0, 0));
                bt.setMinimumSize(new Dimension(0, 0));
                bt.setMaximumSize(new Dimension(0, 0));
                return bt;
            }
            @Override protected void paintTrack(java.awt.Graphics g, javax.swing.JComponent c, java.awt.Rectangle r) {
                g.setColor(track);
                g.fillRect(r.x, r.y, r.width, r.height);
            }
            @Override protected void paintThumb(java.awt.Graphics g, javax.swing.JComponent c, java.awt.Rectangle r) {
                if (r.isEmpty() || !scrollbar.isEnabled()) return;
                java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
                g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                        java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(isDragging || isThumbRollover() ? new Color(0x4A, 0x4F, 0x6A) : new Color(0x33, 0x36, 0x4E));
                int arc = Math.min(r.width, r.height);
                g2.fillRoundRect(r.x + 1, r.y + 1, Math.max(3, r.width - 2), Math.max(3, r.height - 2), arc, arc);
                g2.dispose();
            }
        });
    }

    public static void toast(final Component parent, final String msg) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                JOptionPane pane = new JOptionPane(msg, JOptionPane.PLAIN_MESSAGE);
                final JDialog d = pane.createDialog(parent, "提示");
                javax.swing.Timer t = new javax.swing.Timer(1400, new java.awt.event.ActionListener() {
                    public void actionPerformed(java.awt.event.ActionEvent e) { d.dispose(); }
                });
                t.setRepeats(false);
                t.start();
                d.setLocationRelativeTo(null);
                d.setVisible(true);
            }
        });
    }

    /** 深色结算/提示弹窗：正文自动换行完整显示，确认按钮短，靠右。 */
    public static void message(Component parent, String title, String body, String okText) {
        final JDialog d = new JDialog(javax.swing.SwingUtilities.getWindowAncestor(parent), title,
                java.awt.Dialog.ModalityType.APPLICATION_MODAL);
        d.setUndecorated(true);
        JPanel card = new JPanel(new java.awt.BorderLayout(0, 10));
        card.setBackground(new Color(0x14141F));
        card.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                javax.swing.BorderFactory.createLineBorder(new Color(0x2A2A44), 1),
                javax.swing.BorderFactory.createEmptyBorder(16, 20, 12, 20)));

        JLabel t = new JLabel(title);
        t.setForeground(Color.WHITE);
        t.setFont(t.getFont().deriveFont(java.awt.Font.BOLD, 20f));
        card.add(t, java.awt.BorderLayout.NORTH);

        JTextArea ta = new JTextArea(body);
        ta.setEditable(false);
        ta.setLineWrap(true);
        ta.setWrapStyleWord(false);
        ta.setOpaque(false);
        ta.setForeground(new Color(0xD8DCE6));
        ta.setFont(ta.getFont().deriveFont(14f));
        int width = 520;
        ta.setSize(width - 40, Short.MAX_VALUE);
        int h = ta.getPreferredSize().height;
        ta.setPreferredSize(new Dimension(width - 40, Math.max(60, h + 8)));
        card.add(ta, java.awt.BorderLayout.CENTER);

        JPanel foot = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 0, 0));
        foot.setOpaque(false);
        JButton ok = new JButton(okText == null ? "好" : okText);
        ok.setFont(ok.getFont().deriveFont(14f));
        ok.setForeground(Color.WHITE);
        ok.setBackground(new Color(0xE67E22));
        ok.setOpaque(true);
        ok.setBorderPainted(false);
        ok.setFocusPainted(false);
        ok.setPreferredSize(new Dimension(96, 34));
        ok.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent e) { d.dispose(); }
        });
        foot.add(ok);
        card.add(foot, java.awt.BorderLayout.SOUTH);

        d.setContentPane(card);
        d.pack();
        d.setLocationRelativeTo(null);
        d.setVisible(true);
    }

    /** 深色多按钮弹窗：返回按钮下标，关掉返回 -1（和 JOptionPane.showOptionDialog 同义）。 */
    public static int option(Component parent, String title, String body, String[] opts, int defIdx) {
        final int[] res = {-1};
        final JDialog d = new JDialog(SwingUtilities.getWindowAncestor(parent), title,
                java.awt.Dialog.ModalityType.APPLICATION_MODAL);
        d.setUndecorated(true);
        JPanel card = new JPanel(new java.awt.BorderLayout(0, 12));
        card.setBackground(new Color(0x14141F));
        card.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                javax.swing.BorderFactory.createLineBorder(new Color(0x2A2A44), 1),
                javax.swing.BorderFactory.createEmptyBorder(16, 22, 14, 22)));

        JLabel t = new JLabel(title);
        t.setForeground(Color.WHITE);
        t.setFont(t.getFont().deriveFont(java.awt.Font.BOLD, 19f));
        card.add(t, java.awt.BorderLayout.NORTH);

        JTextArea ta = new JTextArea(body == null ? "" : body);
        ta.setEditable(false);
        ta.setLineWrap(true);
        ta.setWrapStyleWord(true);
        ta.setOpaque(false);
        ta.setForeground(new Color(0xD8DCE6));
        ta.setFont(ta.getFont().deriveFont(14f));
        int width = 460;
        ta.setSize(width - 44, Short.MAX_VALUE);
        ta.setPreferredSize(new Dimension(width - 44, Math.max(48, ta.getPreferredSize().height + 6)));
        card.add(ta, java.awt.BorderLayout.CENTER);

        JPanel foot = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 10, 0));
        foot.setOpaque(false);
        JButton defBtn = null;
        for (int i = 0; i < opts.length; i++) {
            final int idx = i;
            final JButton b = new PaintedButton(opts[i], i == defIdx ? new Color(0xE67E22)
                    : new Color(0x33334D), i == defIdx ? new Color(0x221000) : Color.WHITE);
            b.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent e) { res[0] = idx; d.dispose(); }
            });
            foot.add(b);
            if (i == defIdx) defBtn = b;
        }
        card.add(foot, java.awt.BorderLayout.SOUTH);

        d.setContentPane(card);
        d.pack();
        if (defBtn != null) d.getRootPane().setDefaultButton(defBtn);
        d.setLocationRelativeTo(null);
        d.setVisible(true);
        return res[0];
    }

    /** 自绘圆角按钮：底色/字色固定，不受系统皮肤影响。 */
    public static class PaintedButton extends JButton {
        private final Color base;
        private boolean hover, down;

        public PaintedButton(String text, Color base, Color fg) {
            super(text);
            this.base = base;
            setForeground(fg);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setFont(getFont().deriveFont(java.awt.Font.BOLD, 13f));
            setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
            java.awt.FontMetrics fm = getFontMetrics(getFont());
            setPreferredSize(new Dimension(Math.max(88, fm.stringWidth(text) + 30), 34));
            addMouseListener(new MouseAdapter() {
                public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                public void mouseExited(MouseEvent e) { hover = false; down = false; repaint(); }
                public void mousePressed(MouseEvent e) { down = true; repaint(); }
                public void mouseReleased(MouseEvent e) { down = false; repaint(); }
            });
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setColor(down ? base.darker() : (hover ? base.brighter() : base));
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
            g2.setFont(getFont());
            g2.setColor(getForeground());
            java.awt.FontMetrics fm = g2.getFontMetrics();
            String txt = getText();
            g2.drawString(txt, (getWidth() - fm.stringWidth(txt)) / 2,
                    (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
            g2.dispose();
        }
    }


    // ===== iOS 风格拨动开关（和安卓 UiKit.Toggle 同一套外观：蓝开/灰关/白钮 + 150ms 动画）=====

    public interface OnToggle { void changed(boolean on); }

    public static class Toggle extends JComponent {
        private static final Color OFF = new Color(0x3A, 0x3F, 0x47);
        private static final Color ON = new Color(0x0A, 0x84, 0xFF);

        private boolean checked;
        private double anim;
        private long animT0;
        private double animFrom;
        private javax.swing.Timer timer;
        private OnToggle cb;

        public Toggle(boolean init) {
            checked = init;
            anim = init ? 1 : 0;
            setPreferredSize(new Dimension(56, 32));
            setMinimumSize(new Dimension(56, 32));
            setMaximumSize(new Dimension(56, 32));
            setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
            setToolTipText(init ? "开" : "关");
            addMouseListener(new MouseAdapter() {
                public void mouseClicked(MouseEvent e) { toggle(); }
            });
        }

        public boolean isChecked() { return checked; }

        public void setChecked(boolean on) { setChecked(on, true); }

        public void setChecked(boolean on, boolean animate) {
            if (checked == on) return;
            checked = on;
            if (animate) animateTo(on ? 1 : 0); else { anim = on ? 1 : 0; repaint(); }
        }

        public void setOnToggle(OnToggle l) { cb = l; }
        /** 静默设置，不触发回调 */
        public void setCheckedSilently(boolean on) {
            checked = on;
            anim = on ? 1 : 0;
            repaint();
        }

        private void toggle() {
            checked = !checked;
            setToolTipText(checked ? "开" : "关");
            animateTo(checked ? 1 : 0);
            if (cb != null) cb.changed(checked);
        }

        private void animateTo(int to) {
            animFrom = anim;
            animT0 = System.currentTimeMillis();
            if (timer == null) {
                timer = new javax.swing.Timer(15, new ActionListener() {
                    public void actionPerformed(ActionEvent e) { tick(); }
                });
            }
            timer.start();
        }

        private void tick() {
            double p = Math.min(1, (System.currentTimeMillis() - animT0) / 150.0);
            double e = 1 - (1 - p) * (1 - p);
            double target = checked ? 1 : 0;
            anim = animFrom + (target - animFrom) * e;
            repaint();
            if (p >= 1) {
                anim = target;
                if (timer != null) timer.stop();
            }
        }

        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            double r = h / 2.0;
            g.setColor(mix(OFF, ON, anim));
            g.fill(new java.awt.geom.RoundRectangle2D.Double(0, 0, w, h, r, r));
            double kd = h - 4;
            double left = 2 + (w - 4 - kd) * anim;
            double top = (h - kd) / 2.0;
            double cx = left + kd / 2, cy = top + kd / 2;
            g.setColor(new Color(0, 0, 0, 0x33));
            g.fillOval((int) Math.round(cx - kd / 2), (int) Math.round(cy - kd / 2 + 1.5),
                    (int) Math.round(kd), (int) Math.round(kd));
            g.setColor(Color.WHITE);
            g.fillOval((int) Math.round(cx - kd / 2), (int) Math.round(cy - kd / 2),
                    (int) Math.round(kd), (int) Math.round(kd));
            g.setColor(new Color(0, 0, 0, 0x22));
            g.setStroke(new BasicStroke(1f));
            g.drawOval((int) Math.round(cx - kd / 2), (int) Math.round(cy - kd / 2),
                    (int) Math.round(kd), (int) Math.round(kd));
            g.dispose();
        }

        private static Color mix(Color a, Color b, double t) {
            if (t < 0) t = 0;
            if (t > 1) t = 1;
            return new Color(
                    (int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                    (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                    (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
        }
    }

    /** 列表选择对话框；返回选中下标，取消返回 -1。 */    public static int listDialog(Component parent, String title, String[] items, boolean canCancel) {
        if (canCancel) {
            return JOptionPane.showOptionDialog(parent, items, title,
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE, null, null, null);
        }
        return JOptionPane.showOptionDialog(parent, items, title,
                JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, null, null);
    }

    /** 暗色滑块：Metal 默认的浅色轨道在深色设置页里像一道白条 */
    public static void darkSlider(javax.swing.JSlider sl) {
        if (sl == null) return;
        sl.setOpaque(false);
        sl.setForeground(new Color(0xE94560));
        sl.setUI(new javax.swing.plaf.basic.BasicSliderUI(sl) {
            @Override public void paintTrack(java.awt.Graphics g) {
                java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
                g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                        java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(0x2A2A3E));
                g2.fillRoundRect(trackRect.x, trackRect.y + trackRect.height / 2 - 2,
                        trackRect.width, 4, 4, 4);
                g2.setColor(new Color(0xE94560));
                int w = thumbRect.x + thumbRect.width / 2 - trackRect.x;
                g2.fillRoundRect(trackRect.x, trackRect.y + trackRect.height / 2 - 2,
                        Math.max(4, w), 4, 4, 4);
                g2.dispose();
            }
            @Override public void paintThumb(java.awt.Graphics g) {
                java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
                g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                        java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(0xFFFFFF));
                g2.fillOval(thumbRect.x + thumbRect.width / 2 - 7,
                        thumbRect.y + thumbRect.height / 2 - 7, 14, 14);
                g2.setColor(new Color(0xE94560));
                g2.fillOval(thumbRect.x + thumbRect.width / 2 - 5,
                        thumbRect.y + thumbRect.height / 2 - 5, 10, 10);
                g2.dispose();
            }
            @Override public void paintFocus(java.awt.Graphics g) { }
            @Override protected void calculateThumbSize() {
                super.calculateThumbSize();
                thumbRect.setSize(18, 18);
            }
        });
        sl.setPreferredSize(null);
    }
}
