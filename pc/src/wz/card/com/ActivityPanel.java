package wz.card.com;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

/**
 * 活动中心（PC 版，对齐安卓同一套）：左侧三个分类 —— 新号福利 / 对局奖励 / 激活码礼包。
 * 抽卡放在「对局奖励」里：显示攒的次数，点按钮开抽卡窗。
 */
public class ActivityPanel extends JPanel {

    private static final Color BG = new Color(0x0B0D12);
    private static final Color CARD = new Color(0x14171F);
    private static final Color RAIL = new Color(0x16212E);
    private static final Color TEXT = new Color(0xF3F6FB);
    private static final Color DIM = new Color(0x9AA2B4);
    private static final Color GOLD = new Color(0xFF, 0xCE, 0x6C);

    private static final String[] CATS = {"新号福利", "对局奖励", "激活码礼包"};
    private static final String[] SUBS = {"注册送 1000 五中币", "打一局攒 1 次抽卡", "兑换五中币和稀有牌"};

    private final JPanel catsBox = new JPanel();
    private final JPanel content = new JPanel();
    private final JPanel[] rows = new JPanel[CATS.length];
    private int cur;

    ActivityPanel() {
        setLayout(new BorderLayout(0, 12));
        setBackground(BG);
        setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));
        add(buildTop(), BorderLayout.NORTH);

        catsBox.setLayout(new BoxLayout(catsBox, BoxLayout.Y_AXIS));
        catsBox.setBackground(RAIL);
        catsBox.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x22, 0xA9, 0xC6, 0xE8), 1),
                BorderFactory.createEmptyBorder(6, 6, 6, 6)));
        catsBox.setPreferredSize(new Dimension(208, 9999));
        JPanel catsWrap = new JPanel(new BorderLayout());
        catsWrap.setOpaque(false);
        catsWrap.add(catsBox, BorderLayout.CENTER);
        add(catsWrap, BorderLayout.WEST);

        for (int i = 0; i < CATS.length; i++) {
            final int idx = i;
            JPanel row = new JPanel(new BorderLayout());
            row.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
            JPanel col = new JPanel();
            col.setOpaque(false);
            col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));
            JLabel t = new JLabel(CATS[i]);
            t.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 14));
            JLabel s = new JLabel(SUBS[i]);
            s.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 10));
            col.add(t);
            col.add(s);
            JPanel bar = new JPanel();
            bar.setPreferredSize(new Dimension(4, 34));
            row.add(bar, BorderLayout.WEST);
            row.add(col, BorderLayout.CENTER);
            row.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 56));
            row.addMouseListener(new java.awt.event.MouseAdapter() {
                public void mouseClicked(java.awt.event.MouseEvent e) { showCat(idx); }
            });
            rows[i] = row;
            catsBox.add(row);
            catsBox.add(Box.createVerticalStrut(2));
        }

        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setOpaque(false);
        content.setBorder(BorderFactory.createEmptyBorder(0, 16, 0, 0));
        add(content, BorderLayout.CENTER);
        showCat(0);
    }

    private JPanel buildTop() {
        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.X_AXIS));
        top.setOpaque(false);
        Ui.PaintedButton back = new Ui.PaintedButton("\u2039 返回", new Color(0x33334D), Color.WHITE);
        back.setPreferredSize(new Dimension(84, 32));
        back.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { Main.showMenu(); }
        });
        top.add(back);
        top.add(Box.createHorizontalStrut(14));

        JPanel mid = new JPanel();
        mid.setOpaque(false);
        mid.setLayout(new BoxLayout(mid, BoxLayout.Y_AXIS));
        JLabel t = new JLabel("活动中心");
        t.setForeground(TEXT);
        t.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 20));
        JLabel sub = new JLabel("新号福利 · 对局奖励 · 激活码礼包");
        sub.setForeground(DIM);
        sub.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 11));
        mid.add(t);
        mid.add(sub);
        mid.setAlignmentY(0.5f);
        mid.setOpaque(false);
        top.add(mid);
        top.add(Box.createHorizontalGlue());

        JLabel cnt = new JLabel("可抽 " + Store.drawChances() + " 次");
        cnt.setForeground(GOLD);
        cnt.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 13));
        cnt.setAlignmentY(0.5f);
        top.add(cnt);
        return top;
    }

    private void showCat(int idx) {
        cur = idx;
        for (int i = 0; i < rows.length; i++) {
            JPanel row = rows[i];
            boolean sel = i == idx;
            row.setBackground(sel ? new Color(0x232837) : RAIL);
            row.setOpaque(true);
            ((JPanel) row.getComponent(0)).setBackground(
                    sel ? new Color(0xF0, 0x7A, 0x18) : RAIL);
            ((JPanel) row.getComponent(0)).setOpaque(true);
            JPanel col = (JPanel) row.getComponent(1);
            ((JLabel) col.getComponent(0)).setForeground(sel ? TEXT : new Color(0xB6BDCC));
            ((JLabel) col.getComponent(1)).setForeground(sel ? GOLD : new Color(0x5C6272));
        }
        content.removeAll();
        if (idx == 0) content.add(paneGift());
        else if (idx == 1) content.add(paneDraw());
        else content.add(paneRedeem());
        content.revalidate();
        content.repaint();
        revalidate();
        repaint();
    }

    private JPanel paneShell() {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBackground(CARD);
        p.setBorder(BorderFactory.createEmptyBorder(22, 22, 22, 22));
        return p;
    }

    private void center(JPanel p, java.awt.Component c) {
        if (c instanceof javax.swing.JComponent) {
            ((javax.swing.JComponent) c).setAlignmentX(0.5f);
            ((javax.swing.JComponent) c).setMaximumSize(c.getPreferredSize());
        }
        p.add(c);
    }

    private JComponentGift giftIcon() {
        return new JComponentGift();
    }

    /** 66×66 金色礼盒图标（自己画，不依赖素材） */
    static class JComponentGift extends javax.swing.JComponent {
        JComponentGift() { setPreferredSize(new Dimension(66, 66)); setOpaque(false); }

        protected void paintComponent(java.awt.Graphics g0) {
            java.awt.Graphics2D g = (java.awt.Graphics2D) g0;
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                    java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            // 光晕
            g.setColor(new Color(255, 206, 108, 26));
            g.fillOval(2, 4, 62, 62);
            // 盒身
            g.setColor(new Color(0xF0, 0x8A, 0x22));
            g.fillRoundRect(13, 28, 40, 28, 6, 6);
            // 盒盖
            g.setColor(new Color(0xFF, 0xB0, 0x4A));
            g.fillRoundRect(9, 20, 48, 12, 5, 5);
            // 竖丝带
            g.setColor(new Color(0xFF, 0xE0, 0x9E));
            g.fillRect(31, 20, 4, 36);
            // 蝴蝶结
            g.setColor(new Color(0xFF, 0xD8, 0x7A));
            g.fillOval(21, 8, 12, 11);
            g.fillOval(33, 8, 12, 11);
            g.fillOval(29, 12, 8, 8);
        }
    }

    // ===== 新号福利 =====
    private JPanel paneGift() {
        JPanel p = paneShell();
        p.add(Box.createVerticalGlue());
        boolean claimed = "true".equals(Store.pref("wz_gift_claimed", "false"));

        center(p, giftIcon());
        p.add(Box.createVerticalStrut(8));

        JLabel t1 = new JLabel("新号注册送");
        t1.setForeground(TEXT);
        t1.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 15));
        center(p, t1);

        JLabel t2 = new JLabel("1000 五中币");
        t2.setForeground(GOLD);
        t2.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 30));
        center(p, t2);
        p.add(Box.createVerticalStrut(6));

        JLabel note = new JLabel(claimed ? "你已经领过啦，这个号只能领一次。" : "奖励直接到账，一个号只发一次。");
        note.setForeground(DIM);
        note.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 11));
        center(p, note);
        p.add(Box.createVerticalStrut(14));

        final JPanel foot = new JPanel();
        foot.setOpaque(false);
        if (claimed) {
            foot.removeAll();
            Ui.PaintedButton done = new Ui.PaintedButton("已领取", new Color(0x2C3340), new Color(0x8A93A4));
            done.setPreferredSize(new Dimension(220, 44));
            done.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { Ui.toast(ActivityPanel.this, "这个号已经领过啦"); }
            });
            foot.add(done);
        } else {
            Ui.PaintedButton claim = new Ui.PaintedButton("立即领取 1000 五中币", new Color(0xE67E22), new Color(0x221000));
            claim.setPreferredSize(new Dimension(240, 44));
            claim.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    Store.setPref("wz_gift_claimed", "true");
                    Store.addCoins(1000);
                    Ui.toast(ActivityPanel.this, "已到账 1000 五中币！");
                    showCat(0);     // 领完不关窗，直接换成「已领取」
                    if (Main.menuPanel != null) Main.menuPanel.refresh();
                }
            });
            foot.add(claim);
        }
        center(p, foot);
        p.add(Box.createVerticalGlue());
        return p;
    }

    // ===== 对局奖励（抽卡）=====
    private JPanel paneDraw() {
        JPanel p = paneShell();
        p.add(Box.createVerticalGlue());

        JLabel t = new JLabel("对局奖励");
        t.setForeground(TEXT);
        t.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 15));
        center(p, t);

        JLabel desc = new JLabel("<html><div style='text-align:center;width:380px'>不管输赢，每打完一局（训练场不算）就攒 1 次抽卡；"
                + "<br>次数可以叠加，攒几次抽几次，抽到的牌直接进仓库。</div></html>");
        desc.setForeground(DIM);
        desc.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 11));
        center(p, desc);
        p.add(Box.createVerticalStrut(10));

        JLabel n = new JLabel("当前可抽 " + Store.drawChances() + " 次");
        n.setForeground(GOLD);
        n.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 26));
        center(p, n);
        p.add(Box.createVerticalStrut(10));

        Ui.PaintedButton draw = new Ui.PaintedButton("抽一张牌", new Color(0xE67E22), new Color(0x221000));
        draw.setPreferredSize(new Dimension(240, 46));
        draw.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                if (Store.drawChances() <= 0) {
                    Ui.toast(ActivityPanel.this, "还没有抽卡次数，先去打一局（训练场不算）");
                    return;
                }
                DrawPanel.show(ActivityPanel.this);
                showCat(1);
            }
        });
        JPanel dr = new JPanel();
        dr.setOpaque(false);
        dr.add(draw);
        center(p, dr);
        p.add(Box.createVerticalStrut(12));

        List<CardDef> rec = Store.recentDraws();
        JLabel recent = new JLabel(recentText(rec));
        recent.setForeground(new Color(0x6B7284));
        recent.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 11));
        center(p, recent);
        p.add(Box.createVerticalGlue());
        return p;
    }

    private String recentText(List<CardDef> rec) {
        if (rec.isEmpty()) return "还没有抽卡记录";
        StringBuilder sb = new StringBuilder("<html><div style='text-align:center'>最近：");
        int n = Math.min(rec.size(), 8);
        for (int i = 0; i < n; i++) {
            if (i > 0 && i % 4 != 0) sb.append(" · ");
            sb.append(rec.get(i).name).append(rec.get(i).stars).append("\u2605");
            if ((i + 1) % 4 == 0 && i != n - 1) sb.append("<br>");
        }
        sb.append("</div></html>");
        return sb.toString();
    }

    // ===== 激活码礼包 =====
    private JPanel paneRedeem() {
        JPanel p = paneShell();
        p.add(Box.createVerticalGlue());
        JLabel t = new JLabel("激活码礼包");
        t.setForeground(TEXT);
        t.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 15));
        center(p, t);

        JLabel desc = new JLabel("<html><div style='text-align:center;width:380px'>输入官方发放的激活码，兑换五中币和稀有牌；"
                + "<br>每个号每种码只能领一次。</div></html>");
        desc.setForeground(DIM);
        desc.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 11));
        center(p, desc);
        p.add(Box.createVerticalStrut(10));

        final JTextField input = new JTextField();
        input.setPreferredSize(new Dimension(360, 36));
        input.setMaximumSize(new Dimension(360, 36));
        input.setBackground(new Color(0x18202E));
        input.setForeground(Color.WHITE);
        input.setCaretColor(Color.WHITE);
        input.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x2E3950), 1),
                BorderFactory.createEmptyBorder(0, 10, 0, 10)));
        JPanel ir = new JPanel();
        ir.setOpaque(false);
        ir.add(input);
        center(p, ir);
        p.add(Box.createVerticalStrut(8));

        final JLabel note = new JLabel(" ");
        note.setForeground(DIM);
        note.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 12));
        center(p, note);
        p.add(Box.createVerticalStrut(10));

        Ui.PaintedButton ok = new Ui.PaintedButton("立即兑换", new Color(0xE67E22), new Color(0x221000));
        ok.setPreferredSize(new Dimension(180, 44));
        ok.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                RedemptionCodes.Result r = RedemptionCodes.redeem(input.getText());
                note.setForeground(r.ok ? new Color(0x7BD8A0) : new Color(0xE86A6A));
                note.setText("<html>" + r.message + "</html>");
                if (r.ok) {
                    input.setText("");
                    if (Main.menuPanel != null) Main.menuPanel.refresh();
                }
            }
        });
        JPanel br = new JPanel();
        br.setOpaque(false);
        br.add(ok);
        center(p, br);
        p.add(Box.createVerticalGlue());
        return p;
    }
}
