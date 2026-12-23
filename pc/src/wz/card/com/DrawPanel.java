package wz.card.com;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * 抽卡（PC 版）：和安卓同一套规则 ——
 * 每打完一局（训练场不算）攒 1 次，次数可叠加；抽到的牌直接进仓库。
 * 牌面从左边往右飘，中间橙色框停住的那张就是抽到的牌；可勾「跳过动画」，也可十连。
 */
public class DrawPanel {

    private static Sfx sfx;

    public static void show(Component parent) {
        if (sfx == null) {
            sfx = new Sfx();
            sfx.musicOn = false;
        }
        java.awt.Window owner = (parent == null) ? null : SwingUtilities.getWindowAncestor(parent);
        DrawDialog d = new DrawDialog(owner);
        d.setVisible(true);
    }

    static void sfx(String name, float vol) {
        try {
            if (sfx == null) return;
            sfx.soundOn = !"off".equals(Store.pref("wz_sound", "on"));   // 跟设置里的音效开关走
            if (sfx.soundOn) sfx.play(name, vol);
        } catch (Throwable ignored) { }
    }

    // ================= 抽卡弹窗 =================

    static class DrawDialog extends JDialog {
        private final JLabel countLab = new JLabel();
        private final JLabel resLab = new JLabel("牌从左边飘过，停在中间的就是你的");
        private final JLabel recentLab = new JLabel();
        private final JCheckBox skip = new JCheckBox("跳过动画");
        private final Ui.PaintedButton go = new Ui.PaintedButton("抽一张", new Color(0xE67E22), new Color(0x221000));
        private final Ui.PaintedButton ten = new Ui.PaintedButton("十连抽", new Color(0x33334D), Color.WHITE);
        private final Ui.PaintedButton close = new Ui.PaintedButton("\u00D7", new Color(0x2A2A44), Color.WHITE);
        private final DrawReel reel = new DrawReel();
        private boolean busy;

        DrawDialog(java.awt.Window owner) {
            super(owner, "抽卡", ModalityType.APPLICATION_MODAL);
            setUndecorated(true);
            reel.setCards(buildReel());
            JPanel card = new JPanel(new BorderLayout(0, 6));
            card.setBackground(new Color(0x0E1420));
            card.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(0x2A2A44), 1),
                    BorderFactory.createEmptyBorder(14, 16, 12, 16)));
            card.add(buildHead(), BorderLayout.NORTH);
            card.add(reel, BorderLayout.CENTER);
            card.add(buildFoot(), BorderLayout.SOUTH);
            setContentPane(card);
            setSize(780, 560);
            setLocationRelativeTo(null);
            addWindowListener(new WindowAdapter() {
                public void windowClosed(WindowEvent e) {
                    if (Main.menuPanel != null) Main.menuPanel.refresh();
                }
            });
            refreshBtns();
        }

        private JPanel buildHead() {
            JPanel head = new JPanel(new BorderLayout());
            head.setOpaque(false);
            JPanel col = new JPanel();
            col.setOpaque(false);
            col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));
            JLabel t = new JLabel("抽卡");
            t.setForeground(new Color(0xF3, 0xF6, 0xFB));
            t.setFont(t.getFont().deriveFont(Font.BOLD, 22f));
            JLabel sub = new JLabel("对局奖励攒的次数，抽到直接进仓库 · 停在中间那张就是你的 · 点牌面直接停");
            sub.setForeground(new Color(0x8E96A8));
            sub.setFont(sub.getFont().deriveFont(12f));
            col.add(t);
            col.add(Box.createVerticalStrut(3));
            col.add(sub);
            head.add(col, BorderLayout.CENTER);
            close.setPreferredSize(new Dimension(34, 30));
            JPanel cr = new JPanel();
            cr.setOpaque(false);
            cr.add(close);
            head.add(cr, BorderLayout.EAST);
            close.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { dispose(); }
            });
            return head;
        }

        private JPanel buildFoot() {
            JPanel foot = new JPanel();
            foot.setOpaque(false);
            foot.setLayout(new BoxLayout(foot, BoxLayout.Y_AXIS));

            JPanel opt = new JPanel(new BorderLayout());
            opt.setOpaque(false);
            skip.setOpaque(false);
            skip.setForeground(new Color(0xB4BCCD));
            skip.setFont(skip.getFont().deriveFont(12f));
            skip.setSelected(false);   // 默认不勾：先看动画
            opt.add(skip, BorderLayout.WEST);
            countLab.setForeground(new Color(0xFF, 0xCE, 0x6C));
            countLab.setFont(countLab.getFont().deriveFont(Font.BOLD, 13f));
            opt.add(countLab, BorderLayout.EAST);
            opt.setBorder(BorderFactory.createEmptyBorder(6, 4, 2, 4));
            foot.add(opt);

            resLab.setForeground(new Color(0x9AA2B4));
            resLab.setFont(resLab.getFont().deriveFont(13f));
            resLab.setHorizontalAlignment(JLabel.CENTER);
            resLab.setAlignmentX(Component.CENTER_ALIGNMENT);
            resLab.setBorder(BorderFactory.createEmptyBorder(6, 0, 2, 0));
            foot.add(resLab);

            recentLab.setForeground(new Color(0x6B7284));
            recentLab.setFont(recentLab.getFont().deriveFont(11f));
            recentLab.setHorizontalAlignment(JLabel.CENTER);
            recentLab.setAlignmentX(Component.CENTER_ALIGNMENT);
            recentLab.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
            foot.add(recentLab);

            JPanel btns = new JPanel();
            btns.setOpaque(false);
            btns.setLayout(new BoxLayout(btns, BoxLayout.X_AXIS));
            go.setPreferredSize(new Dimension(240, 48));
            ten.setPreferredSize(new Dimension(240, 48));
            JPanel l = new JPanel();
            l.setOpaque(false);
            l.add(go);
            JPanel r = new JPanel();
            r.setOpaque(false);
            r.add(ten);
            btns.add(l);
            btns.add(Box.createHorizontalGlue());
            btns.add(r);
            foot.add(btns);

            JPanel extra = new JPanel(new BorderLayout());
            extra.setOpaque(false);
            extra.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
            Ui.PaintedButton redeem = new Ui.PaintedButton("激活码兑换", new Color(0x1F3A2E), new Color(0x9AD8B0));
            redeem.setPreferredSize(new Dimension(120, 30));
            JPanel rj = new JPanel();
            rj.setOpaque(false);
            rj.add(redeem);
            extra.add(rj, BorderLayout.EAST);
            JLabel tip = new JLabel("训练场不算对局奖励");
            tip.setForeground(new Color(0x5C6272));
            tip.setFont(tip.getFont().deriveFont(11f));
            extra.add(tip, BorderLayout.WEST);
            foot.add(extra);

            go.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { doDraw(1); }
            });
            ten.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { doDraw(10); }
            });
            redeem.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    RedeemDialog rd = new RedeemDialog(DrawDialog.this);
                    rd.setVisible(true);
                    refreshBtns();
                }
            });
            return foot;
        }

        private void doDraw(int want) {
            if (busy) return;
            int left = Store.drawChances();
            if (left <= 0) {
                resLab.setForeground(new Color(0x9AA2B4));
                resLab.setText("没有抽卡次数了，去打一局（训练场不算）");
                return;
            }
            if (want >= 10 && left < 10) {
                resLab.setForeground(new Color(0x9AA2B4));
                resLab.setText("十连抽要 10 次，现在只有 " + left + " 次（每打一局攒 1 次）");
                return;
            }
            CardDef first = Store.randomDrawCard();
            if (first == null) return;
            List<CardDef> many = new ArrayList<CardDef>();
            final int count = Math.min(want, left);
            if (want >= 10) {
                for (int i = 0; i < 10; i++) {
                    CardDef d = Store.randomDrawCard();
                    if (d != null) many.add(d);
                }
                if (many.isEmpty()) return;
            }
            busy = true;
            refreshBtns();
            if (skip.isSelected()) {
                commit(first, count, many);
                busy = false;
                refreshBtns();
                return;
            }
            resLab.setForeground(new Color(0x9AA2B4));
            resLab.setText(want >= 10 ? "十连…（点一下牌面直接停）" : "牌在飞…（点一下牌面直接停）");
            reel.resume();
            reel.clearChosen();
            reel.spin(first, new DrawReel.Listener() {
                public void onResult(CardDef card) {
                    commit(card, count, many);
                    busy = false;
                    refreshBtns();
                }
            });
        }

        /** 结算一次抽卡：扣次数、进仓库、写记录、补轨道、播音效 */
        private void commit(CardDef first, int count, List<CardDef> many) {
            Store.addDrawChance(-count);
            List<CardDef> got = new ArrayList<CardDef>();
            if (many != null && !many.isEmpty()) got.addAll(many);
            else if (first != null) got.add(first);

            int best = 0;
            for (CardDef d : got) {
                if (d == null) continue;
                Store.addCard(d);
                Store.logDraw(d);
                if (d.stars > best) best = d.stars;
                if (d != first) reel.replaceCard(d.id, Store.randomDrawCard());
            }
            if (first != null) reel.replaceCard(first.id, Store.randomDrawCard());

            if (best >= 5) sfx("win", 1f);
            else if (best >= 4) sfx("kill1", 0.9f);
            else sfx("hit1", 0.55f);

            showResult(got);
        }

        private void showResult(List<CardDef> got) {
            if (got.isEmpty()) return;
            boolean gold = false;
            for (CardDef d : got) if (d.stars >= 4) gold = true;
            StringBuilder sb = new StringBuilder();
            if (got.size() == 1) {
                CardDef d = got.get(0);
                sb.append("抽到【").append(d.name).append("】").append(d.stars).append("\u2605，已进仓库");
            } else {
                // 十连结果太长：每 5 张换一行，避免一行挤出去被裁
                sb.append("<html><div style=\'text-align:center\'>十连：");
                for (int i = 0; i < got.size(); i++) {
                    if (i > 0) sb.append("、");
                    sb.append(got.get(i).name).append(got.get(i).stars).append("\u2605");
                    if ((i + 1) % 5 == 0 && i != got.size() - 1) sb.append("<br>");
                }
                sb.append("，全部进仓库</div></html>");
            }
            resLab.setForeground(gold ? new Color(0xFF, 0xCE, 0x6C) : new Color(0xE4E9F2));
            resLab.setText(sb.toString());
        }

        private void refreshBtns() {
            int n = Store.drawChances();
            countLab.setText("可抽 " + n + " 次");
            go.setEnabled(!busy && n > 0);
            ten.setEnabled(!busy && n >= 10);
            recentLab.setText(recentText());
            if (Main.menuPanel != null) Main.menuPanel.refresh();
        }

        private String recentText() {
            List<CardDef> rec = Store.recentDraws();
            if (rec.isEmpty()) return "还没有抽卡记录";
            StringBuilder sb = new StringBuilder("<html><div style=\'text-align:center\'>最近：");
            int n = Math.min(rec.size(), 8);
            for (int i = 0; i < n; i++) {
                if (i > 0) sb.append(" · ");
                sb.append(rec.get(i).name).append(rec.get(i).stars).append("\u2605");
                if ((i + 1) % 4 == 0 && i != n - 1) sb.append("<br>");
            }
            sb.append("</div></html>");
            return sb.toString();
        }
    }

    // ================= 激活码兑换 =================

    static class RedeemDialog extends JDialog {
        RedeemDialog(java.awt.Window owner) {
            super(owner, "激活码礼包", ModalityType.APPLICATION_MODAL);
            setUndecorated(true);
            JPanel card = new JPanel(new BorderLayout(0, 10));
            card.setBackground(new Color(0x0E1420));
            card.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(0x2A2A44), 1),
                    BorderFactory.createEmptyBorder(16, 18, 14, 18)));

            JLabel t = new JLabel("激活码礼包");
            t.setForeground(new Color(0xF3, 0xF6, 0xFB));
            t.setFont(t.getFont().deriveFont(Font.BOLD, 18f));
            card.add(t, BorderLayout.NORTH);

            JPanel mid = new JPanel();
            mid.setOpaque(false);
            mid.setLayout(new BoxLayout(mid, BoxLayout.Y_AXIS));
            JLabel d = new JLabel("输入官方发放的激活码，兑换五中币和稀有牌；每个号每种码只能领一次。");
            d.setForeground(new Color(0x8E96A8));
            d.setFont(d.getFont().deriveFont(12f));
            d.setAlignmentX(Component.LEFT_ALIGNMENT);
            mid.add(d);
            mid.add(Box.createVerticalStrut(8));

            final JTextField input = new JTextField();
            input.setPreferredSize(new Dimension(420, 34));
            input.setMaximumSize(new Dimension(420, 34));
            input.setBackground(new Color(0x18202E));
            input.setForeground(Color.WHITE);
            input.setCaretColor(Color.WHITE);
            input.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(0x2E3950), 1),
                    BorderFactory.createEmptyBorder(0, 10, 0, 10)));
            input.setAlignmentX(Component.LEFT_ALIGNMENT);
            mid.add(input);
            mid.add(Box.createVerticalStrut(8));

            final JLabel note = new JLabel(" ");
            note.setForeground(new Color(0x8E96A8));
            note.setFont(note.getFont().deriveFont(12f));
            note.setAlignmentX(Component.LEFT_ALIGNMENT);
            mid.add(note);
            card.add(mid, BorderLayout.CENTER);

            JPanel foot = new JPanel();
            foot.setOpaque(false);
            final Ui.PaintedButton ok = new Ui.PaintedButton("立即兑换", new Color(0xE67E22), new Color(0x221000));
            ok.setPreferredSize(new Dimension(110, 36));
            Ui.PaintedButton cancel = new Ui.PaintedButton("关闭", new Color(0x33334D), Color.WHITE);
            cancel.setPreferredSize(new Dimension(80, 36));
            foot.add(ok);
            foot.add(cancel);
            card.add(foot, BorderLayout.SOUTH);

            ok.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    RedemptionCodes.Result r = RedemptionCodes.redeem(input.getText());
                    note.setForeground(r.ok ? new Color(0x7BD8A0) : new Color(0xE86A6A));
                    note.setText("<html>" + r.message + "</html>");
                    if (r.ok) input.setText("");
                    if (Main.menuPanel != null) Main.menuPanel.refresh();
                }
            });
            cancel.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { dispose(); }
            });

            setContentPane(card);
            setSize(500, 250);
            setLocationRelativeTo(null);
        }
    }

    // ================= 牌面轨道 =================

    static class DrawReel extends JPanel implements MouseListener {

        interface Listener { void onResult(CardDef card); }

        private final List<CardDef> cards = new ArrayList<CardDef>();
        private double off = 0, speed = 520;
        private boolean spinning, hold;
        private long lastTick;
        private double animStart, animDelta;
        private long animDur = 1900, animT0;
        private int targetIdx = -1;
        private CardDef result;
        private Listener listener;

        DrawReel() {
            setOpaque(true);
            setBackground(new Color(0x080D14));
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            addMouseListener(this);
            Timer t = new Timer(25, new ActionListener() {
                public void actionPerformed(ActionEvent e) { tick(); }
            });
            t.start();
        }

        void setCards(List<CardDef> list) {
            cards.clear();
            if (list != null) cards.addAll(list);
            off = 0;
            repaint();
        }

        void replaceCard(String outId, CardDef in) {
            if (outId == null || in == null) return;
            for (int i = 0; i < cards.size(); i++) {
                CardDef d = cards.get(i);
                if (d != null && outId.equals(d.id)) {
                    cards.set(i, in);
                    repaint();
                    return;
                }
            }
        }

        void clearChosen() { result = null; repaint(); }

        void resume() { hold = false; lastTick = 0; repaint(); }

        void finishNow() {
            if (!spinning) return;
            off = animStart + animDelta;
            animT0 = System.currentTimeMillis() - animDur - 1;
        }

        void spin(CardDef card, Listener l) {
            if (cards.isEmpty() || spinning || card == null) {
                if (l != null) l.onResult(card);
                return;
            }
            int idx = -1;
            for (int i = 0; i < cards.size(); i++) {
                CardDef d = cards.get(i);
                if (d != null && card.id.equals(d.id)) { idx = i; break; }
            }
            if (idx < 0) { cards.add(card); idx = cards.size() - 1; }
            listener = l;
            result = null;
            targetIdx = idx;
            spinning = true;
            hold = false;

            double w = getWidth();
            if (w <= 0) w = 740;
            double cardH = cardH();
            double cardW = cardH * 0.715;
            double pitch = cardW * 1.16;
            double total = pitch * cards.size();
            double maxOff = Math.max(1, total);
            double want = (w - cardW) / 2 + pitch;
            double targetOff = mod(idx * pitch - want, maxOff);
            double o0 = mod(off, maxOff);
            double delta = mod(targetOff - o0, maxOff) + total * 2;   // 多转两圈

            animStart = off;
            animDelta = delta;
            animDur = 1900;
            animT0 = System.currentTimeMillis();
        }

        private void tick() {
            long now = System.currentTimeMillis();
            if (spinning) {
                double p = animDur <= 0 ? 1 : Math.min(1, (now - animT0) / (double) animDur);
                off = animStart + animDelta * ease(p);
                if (p >= 1) {
                    spinning = false;
                    hold = true;
                    lastTick = 0;
                    if (targetIdx >= 0 && targetIdx < cards.size()) {
                        result = cards.get(targetIdx);
                        Listener l = listener;
                        listener = null;
                        if (l != null) l.onResult(result);
                    }
                }
                repaint();
            } else if (!hold) {
                if (lastTick == 0) lastTick = now;
                double dt = Math.min(0.05, (now - lastTick) / 1000.0);
                lastTick = now;
                off += speed * dt;
                repaint();
            }
        }

        private static double mod(double a, double m) {
            double r = a % m;
            return r < 0 ? r + m : r;
        }

        private static double ease(double p) {
            double q = 1 - p;
            return 1 - q * q * q;
        }

        private double cardH() {
            return Math.max(110, getHeight() * 0.62);
        }

        private BufferedImage bmp(String id) {
            if (id == null) return null;
            try {
                return Assets.card("502jiaoshui".equals(id) ? "n502jiaoshui" : id);
            } catch (Throwable t) { return null; }
        }

        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0 || cards.isEmpty()) { g.dispose(); return; }

            double cardH = cardH();
            double cardW = cardH * 0.715;
            double pitch = cardW * 1.16;
            double total = pitch * cards.size();
            double top = (h - cardH) / 2;

            // 轨道线
            g.setColor(new Color(0xF0, 0x7A, 0x18, 0x66));
            g.setStroke(new BasicStroke(1f));
            g.drawLine(0, (int) (h / 2), w, (int) (h / 2));

            for (int i = 0; i < cards.size(); i++) {
                double x = mod(i * pitch - off, total) - pitch;
                if (x > w + pitch || x < -pitch * 2) continue;
                CardDef d = cards.get(i);
                BufferedImage img = bmp(d == null ? null : d.id);
                RoundRectangle2D rect = new RoundRectangle2D.Double(x, top, cardW, cardH, 8, 8);
                Graphics2D gc = (Graphics2D) g.create();
                gc.clip(rect);
                if (img != null) {
                    gc.drawImage(img, (int) Math.round(rect.getX()), (int) Math.round(rect.getY()),
                            (int) Math.round(cardW), (int) Math.round(cardH), null);
                } else {
                    gc.setColor(new Color(0x0B1A26));
                    gc.fill(rect);
                }
                gc.dispose();

                double cx = rect.getCenterX();
                boolean chosen = result != null && d != null && result.id.equals(d.id)
                        && Math.abs(cx - w / 2.0) < cardW * 0.6;
                if (chosen) {
                    int st = result.stars;
                    double k = st >= 5 ? 1.6 : (st >= 4 ? 1.2 : 1.0);
                    Color gc0 = st >= 5 ? new Color(0xFF, 0xE0, 0x8A)
                            : st >= 4 ? new Color(0xFF, 0xC4, 0x6B) : new Color(0xFF, 0xB4, 0x5C);
                    g.setColor(gc0);
                    RoundRectangle2D in = new RoundRectangle2D.Double(
                            rect.getX() + 1.5, rect.getY() + 1.5,
                            rect.getWidth() - 3, rect.getHeight() - 3, 7, 7);
                    g.setStroke(new BasicStroke((float) (2.5 * k)));
                    g.draw(in);
                    if (st >= 4) {
                        g.setStroke(new BasicStroke(1.2f));
                        g.draw(new RoundRectangle2D.Double(rect.getX() - 3, rect.getY() - 3,
                                rect.getWidth() + 6, rect.getHeight() + 6, 11, 11));
                    }
                } else {
                    g.setColor(new Color(0x78, 0xAA, 0xD2, 0x4D));
                    g.setStroke(new BasicStroke(1f));
                    g.draw(rect);
                }
            }

            // 中央选中框
            double fx = (w - cardW) / 2;
            g.setColor(new Color(0xFF, 0x7A, 0x18));
            g.setStroke(new BasicStroke(2f));
            RoundRectangle2D frame = new RoundRectangle2D.Double(fx - 6, top - 6, cardW + 12, cardH + 12, 11, 11);
            g.draw(frame);
            // 框下小三角
            double ay = top + cardH + 13, ax = w / 2.0, s2 = 7;
            java.awt.geom.Path2D.Double arrow = new java.awt.geom.Path2D.Double();
            arrow.moveTo(ax - s2, ay);
            arrow.lineTo(ax + s2, ay);
            arrow.lineTo(ax, ay + s2 * 1.15);
            arrow.closePath();
            g.fill(arrow);

            g.dispose();
        }

        public void mouseClicked(MouseEvent e) { finishNow(); }
        public void mousePressed(MouseEvent e) {}
        public void mouseReleased(MouseEvent e) {}
        public void mouseEntered(MouseEvent e) {}
        public void mouseExited(MouseEvent e) {}
    }

    /** 轨道上要飘的牌：每次开窗随机挑 22 张不同的 */
    static List<CardDef> buildReel() {
        List<CardDef> reel = new ArrayList<CardDef>();
        HashSet<String> seen = new HashSet<String>();
        int guard = 0;
        while (reel.size() < 22 && guard++ < 600) {
            CardDef d = Store.randomDrawCard();
            if (d == null) break;
            if (seen.add(d.id)) reel.add(d);
        }
        return reel;
    }
}
