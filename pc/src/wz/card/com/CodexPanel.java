package wz.card.com;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;

/** 图鉴（PC 版）：全部卡牌、星级与技能说明，可按经典/大秦筛选，点牌看详情。 */
public class CodexPanel extends JPanel {

    private static final Color BG = new Color(0x0B0D12);
    private static final Color CARD = new Color(0x14171F);
    private static final Color TEXT = new Color(0xF3F6FB);
    private static final Color DIM = new Color(0x9AA2B4);

    private final JPanel grid = new JPanel();
    private final JLabel countLab = new JLabel();
    private int tab;   // 0 全部 1 经典 2 大秦

    CodexPanel() {
        setLayout(new BorderLayout(0, 10));
        setBackground(BG);
        setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));
        add(buildTop(), BorderLayout.NORTH);

        grid.setBackground(BG);
        grid.setLayout(new GridLayout(0, 6, 10, 12));
        JScrollPane sc = new JScrollPane(grid);
        sc.setBorder(null);
        sc.getVerticalScrollBar().setUnitIncrement(28);
        sc.getViewport().setBackground(BG);
        add(sc, BorderLayout.CENTER);
        refresh();
    }

    private JPanel buildTop() {
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);

        Ui.PaintedButton back = new Ui.PaintedButton("\u2039 返回", new Color(0x33334D), Color.WHITE);
        back.setPreferredSize(new Dimension(84, 32));
        back.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { Main.showMenu(); }
        });
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        left.setOpaque(false);
        left.add(back);
        top.add(left, BorderLayout.WEST);

        JPanel mid = new JPanel();
        mid.setOpaque(false);
        mid.setLayout(new BoxLayout(mid, BoxLayout.Y_AXIS));
        JLabel t = new JLabel("图鉴");
        t.setForeground(TEXT);
        t.setFont(t.getFont().deriveFont(Font.BOLD, 20f));
        JLabel sub = new JLabel("全部卡牌 · 星级与技能说明");
        sub.setForeground(DIM);
        sub.setFont(sub.getFont().deriveFont(11f));
        mid.add(t);
        mid.add(sub);
        top.add(mid, BorderLayout.CENTER);

        JPanel right = new JPanel();
        right.setOpaque(false);
        right.setLayout(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        String[] names = {"全部", "经典", "大秦"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            Ui.PaintedButton b = new Ui.PaintedButton(names[i],
                    i == 0 ? new Color(0xE67E22) : new Color(0x2A2A44),
                    i == 0 ? new Color(0x221000) : Color.WHITE);
            b.setPreferredSize(new Dimension(66, 30));
            b.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { tab = idx; refresh(); }
            });
            right.add(b);
        }
        countLab.setForeground(DIM);
        countLab.setFont(countLab.getFont().deriveFont(11f));
        right.add(countLab);
        top.add(right, BorderLayout.EAST);
        return top;
    }

    private void refresh() {
        grid.removeAll();
        List<CardDef> list = new ArrayList<CardDef>();
        for (CardDef d : CardLibrary.ALL) {
            if (d == null || d.virtual) continue;
            if (tab == 1 && d.qinOnly) continue;
            if (tab == 2 && !d.qinOnly) continue;
            list.add(d);
        }
        // 实验室里自己画的牌也能在图鉴里看到（只在「全部」页）
        if (tab == 0) list.addAll(Mods.activeDefs());
        countLab.setText("共 " + list.size() + " 张");
        for (final CardDef d : list) {
            grid.add(cardCell(d));
        }
        grid.revalidate();
        grid.repaint();
    }

    private JPanel cardCell(final CardDef d) {
        JPanel cell = new JPanel();
        cell.setLayout(new BoxLayout(cell, BoxLayout.Y_AXIS));
        cell.setBackground(CARD);
        cell.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JButton img = new JButton();
        ImageIcon ic = Assets.cardIcon("502jiaoshui".equals(d.id) ? "n502jiaoshui" : d.id, 118, 166);
        if (ic != null) img.setIcon(ic);
        else img.setText("无图");
        img.setBackground(new Color(0x0B1A26));
        img.setBorderPainted(false);
        img.setFocusPainted(false);
        img.setPreferredSize(new Dimension(118, 166));
        img.setAlignmentX(Component.CENTER_ALIGNMENT);
        img.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { showDetail(d); }
        });
        cell.add(img);
        cell.add(Box.createVerticalStrut(5));

        JLabel nm = new JLabel(d.name + "  " + d.stars + "\u2605");
        nm.setForeground(d.stars >= 4 ? new Color(0xFF, 0xCE, 0x6C) : TEXT);
        nm.setFont(nm.getFont().deriveFont(Font.BOLD, 12f));
        nm.setAlignmentX(Component.CENTER_ALIGNMENT);
        cell.add(nm);
        if (d.qinOnly) {
            JLabel tag = new JLabel("大秦");
            tag.setForeground(new Color(0x9A, 0xD8, 0xB0));
            tag.setFont(tag.getFont().deriveFont(10f));
            tag.setAlignmentX(Component.CENTER_ALIGNMENT);
            cell.add(tag);
        }
        return cell;
    }

    private void showDetail(CardDef d) {
        StringBuilder sb = new StringBuilder();
        sb.append(d.name).append("  ").append(d.stars).append("\u2605");
        if (d.redStar) sb.append("  （红星稀有）");
        sb.append("\n\n");
        if (d.skills != null) {
            for (Skill s : d.skills) {
                if (s == null) continue;
                sb.append("· ").append(s.text == null ? "" : s.text).append("\n");
            }
        }
        Ui.message(this, "卡牌详情", sb.toString(), "知道了");
    }
}
