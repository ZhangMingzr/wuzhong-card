package wz.card.com;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JRootPane;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * 实验室（PC 版）——和安卓同一套功能：
 *   整合包：自己画牌（贴图 + 名字 + 星级 + 数值 + 三十来项效果开关），能导入导出 .wzmod
 *   玩法规则：整合包级的起始血量 / 手牌上限加成 / 开局发牌 / 禁仓库
 *   底图 / 音效：换战场底图和出手音
 *   自定义玩法模式：人数、血量、手牌上限、牌库来源、回合掉血、突然死亡、AI 难度、禁某类牌
 */
public class LabPanel extends JPanel {

    private static final Color BG = new Color(0x0B, 0x0D, 0x12);
    private static final Color CARD = new Color(0x16, 0x1A, 0x24);
    private static final Color TEXT = new Color(0xF3, 0xF6, 0xFB);
    private static final Color DIM = new Color(0x9A, 0xA2, 0xB4);
    private static final Color FAINT = new Color(0x66, 0x6F, 0x80);
    private static final Color PURPLE = new Color(0x7C, 0x4D, 0xFF);
    private static final Color GREEN = new Color(0x27, 0xAE, 0x60);
    private static final Color GOLD = new Color(0xFF, 0xCE, 0x5A);

    /** 0 = 整合包列表，1 = 包内牌列表，2 = 我的模式 */
    private int view = 0;
    private String curPackId = "";

    private final JPanel body = new JPanel(new BorderLayout());
    private final JButton tabPacks = Ui.roundButton("整合包", new Color(0x24, 0x26, 0x3C));
    private final JButton tabModes = Ui.roundButton("我的模式", new Color(0x24, 0x26, 0x3C));

    LabPanel() {
        setBackground(BG);
        setLayout(new BorderLayout());

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.setBorder(BorderFactory.createEmptyBorder(10, 16, 6, 16));
        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.X_AXIS));
        JButton back = Ui.roundButton("< 返回", new Color(0x33, 0x33, 0x4D));
        back.setPreferredSize(new Dimension(100, 36));
        back.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { Main.showMenu(); }
        });
        left.add(back);
        left.add(Box.createHorizontalStrut(14));
        JLabel title = new JLabel("实验室  自定义模组");
        title.setForeground(TEXT);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 17f));
        left.add(title);
        left.add(Box.createHorizontalStrut(10));
        JLabel sub = new JLabel("自己画的牌、自己定的规则，开着就进对局");
        sub.setForeground(FAINT);
        sub.setFont(sub.getFont().deriveFont(11.5f));
        left.add(sub);
        left.add(Box.createHorizontalStrut(24));
        tabPacks.setPreferredSize(new Dimension(96, 32));
        tabModes.setPreferredSize(new Dimension(96, 32));
        tabPacks.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { view = 0; curPackId = ""; refresh(); }
        });
        tabModes.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { view = 2; refresh(); }
        });
        left.add(tabPacks);
        left.add(Box.createHorizontalStrut(8));
        left.add(tabModes);
        top.add(left, BorderLayout.WEST);
        add(top, BorderLayout.NORTH);

        body.setOpaque(false);
        add(body, BorderLayout.CENTER);
        refresh();
    }

    private void refresh() {
        paintTabs();
        body.removeAll();
        JPanel inner = (view == 0) ? packsView() : (view == 2 ? modesView() : packView());
        JPanel wrapTop = new JPanel(new BorderLayout());
        wrapTop.setOpaque(false);
        wrapTop.add(inner, BorderLayout.NORTH);
        JScrollPane sp = new JScrollPane(wrapTop);
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        sp.setBorder(null);
        sp.getVerticalScrollBar().setUnitIncrement(18);
        Ui.darkScroll(sp);
        body.add(sp, BorderLayout.CENTER);
        body.revalidate();
        body.repaint();
    }

    private void paintTabs() {
        style(tabPacks, view == 0 || view == 1);
        style(tabModes, view == 2);
    }

    private void style(JButton b, boolean on) {
        b.setBackground(on ? PURPLE : new Color(0x24, 0x26, 0x3C));
        b.setForeground(on ? Color.WHITE : DIM);
    }

    private static JPanel column() {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBorder(BorderFactory.createEmptyBorder(4, 18, 20, 18));
        return p;
    }

    private static JPanel card() {
        JPanel p = new JPanel();
        p.setBackground(CARD);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0xFF, 0xFF, 0xFF, 0x14)),
                BorderFactory.createEmptyBorder(10, 12, 12, 12)));
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        return p;
    }


    /** 弹窗里控件统一压成暗色（Metal 默认是浅灰，和实验室整体不搭） */
    static void themeDeep(Component c) {
        if (c instanceof JSpinner) {
            JSpinner s = (JSpinner) c;
            s.setOpaque(true);
            s.setBackground(new Color(0x0D, 0x12, 0x1A));
            s.setBorder(BorderFactory.createLineBorder(new Color(0xA9, 0xC6, 0xE8, 0x50)));
            JComponent ed = s.getEditor();
            if (ed instanceof JSpinner.DefaultEditor) {
                JTextField tf = ((JSpinner.DefaultEditor) ed).getTextField();
                tf.setBackground(new Color(0x0D, 0x12, 0x1A));
                tf.setForeground(TEXT);
                tf.setCaretColor(TEXT);
                tf.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 4));
            }
            for (Component k : s.getComponents()) {
                if (k instanceof JButton) {
                    JButton b = (JButton) k;
                    b.setBackground(new Color(0x24, 0x26, 0x3C));
                    b.setForeground(TEXT);
                    b.setBorder(BorderFactory.createLineBorder(new Color(0xA9, 0xC6, 0xE8, 0x40)));
                }
            }
        } else if (c instanceof JComboBox) {
            final JComboBox cb = (JComboBox) c;
            cb.setBackground(new Color(0x0D, 0x12, 0x1A));
            cb.setForeground(TEXT);
            cb.setBorder(BorderFactory.createLineBorder(new Color(0xA9, 0xC6, 0xE8, 0x50)));
            cb.setRenderer(new javax.swing.DefaultListCellRenderer() {
                public Component getListCellRendererComponent(JList list, Object v, int i, boolean sel, boolean focus) {
                    JLabel l = (JLabel) super.getListCellRendererComponent(list, v, i, sel, focus);
                    l.setBackground(sel ? PURPLE : new Color(0x0D, 0x12, 0x1A));
                    l.setForeground(sel ? Color.WHITE : TEXT);
                    l.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));
                    return l;
                }
            });
        } else if (c instanceof JTextField) {
            JTextField f = (JTextField) c;
            f.setBackground(new Color(0x0D, 0x12, 0x1A));
            f.setForeground(TEXT);
            f.setCaretColor(TEXT);
        } else if (c instanceof JCheckBox) {
            JCheckBox b = (JCheckBox) c;
            b.setOpaque(false);
            b.setForeground(TEXT);
        } else if (c instanceof JLabel) {
            JLabel l = (JLabel) c;
            // 只剩字没上色的默认标签（如弹窗里手写的“伤害类型”）
            Color f = l.getForeground();
            if (f == null || f.equals(javax.swing.UIManager.getColor("Label.foreground"))) l.setForeground(DIM);
            if (!l.isOpaque()) l.setOpaque(false);
        }
        if (c instanceof Container) {
            for (Component k : ((Container) c).getComponents()) themeDeep(k);
        }
    }

    private static JLabel lab(String s, float size, Color c, boolean bold) {
        JLabel l = new JLabel(s);
        l.setForeground(c);
        l.setFont(l.getFont().deriveFont(bold ? Font.BOLD : Font.PLAIN, size));
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    private static JLabel hint(String s) {
        JLabel l = new JLabel("<html><div style='width:860px'>" + s + "</div></html>");
        l.setForeground(FAINT);
        l.setFont(l.getFont().deriveFont(11.5f));
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    private static JButton pill(String text, Color bg, Color fg) {
        JButton b = new JButton(text);
        b.setBackground(bg);
        b.setForeground(fg);
        b.setFocusPainted(false);
        b.setBorder(BorderFactory.createLineBorder(new Color(0xFF, 0xFF, 0xFF, 0x28)));
        b.setFont(b.getFont().deriveFont(12f));
        b.setPreferredSize(new Dimension(Math.max(84, text.length() * 14 + 24), 32));
        return b;
    }

    // ================= 整合包列表 =================
    private JPanel packsView() {
        JPanel col = column();
        col.add(lab("整合包", 20, TEXT, true));
        col.add(Box.createVerticalStrut(4));
        col.add(hint("一个整合包就是一套自己画的牌。开关打开，这些牌会洗进对局牌堆；关掉或删掉，它们就从牌堆里退出去。"
                + "导出的 .wzmod 和安卓版互通，发给同学也能直接导入。"));
        col.add(Box.createVerticalStrut(10));

        JPanel bar = new JPanel();
        bar.setOpaque(false);
        bar.setLayout(new BoxLayout(bar, BoxLayout.X_AXIS));
        bar.setAlignmentX(Component.LEFT_ALIGNMENT);
        JButton add = pill("＋ 新建整合包", PURPLE, Color.WHITE);
        add.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                String n = ask("给整合包起个名字", "例如：我的神奇牌", "我的整合包");
                if (n == null) return;
                Mods.Pack p = Mods.newPack(n);
                curPackId = p.id;
                view = 1;
                refresh();
            }
        });
        bar.add(add);
        bar.add(Box.createHorizontalStrut(10));
        JButton imp = pill("导入 .wzmod", new Color(0x24, 0x26, 0x3C), TEXT);
        imp.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { doImport(); }
        });
        bar.add(imp);
        bar.add(Box.createHorizontalGlue());
        col.add(bar);
        col.add(Box.createVerticalStrut(6));
        JLabel cur = lab(currentModeLabel(), 11.5f, new Color(0x9F, 0xD0, 0xF0), false);
        col.add(cur);
        col.add(Box.createVerticalStrut(12));

        List<Mods.Pack> packs = Mods.packs();
        if (packs.isEmpty()) {
            JPanel e = card();
            e.add(hint("还没有整合包。点「新建整合包」开始画第一张牌。"));
            col.add(e);
            return col;
        }
        for (final Mods.Pack p : packs) {
            JPanel c = card();
            JPanel head = new JPanel();
            head.setOpaque(false);
            head.setLayout(new BoxLayout(head, BoxLayout.X_AXIS));
            head.setAlignmentX(Component.LEFT_ALIGNMENT);
            head.add(lab(p.name, 15, TEXT, true));
            head.add(Box.createHorizontalGlue());
            final JCheckBox on = new JCheckBox("启用", p.enabled);
            on.setOpaque(false);
            on.setForeground(p.enabled ? GREEN : FAINT);
            on.setFont(on.getFont().deriveFont(12f));
            on.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    p.enabled = on.isSelected();
                    Mods.save();
                    on.setForeground(on.isSelected() ? GREEN : FAINT);
                    Main.toast(on.isSelected() ? "「" + p.name + "」已加入对局" : "「" + p.name + "」已卸下");
                    refresh();
                }
            });
            head.add(on);
            c.add(head);
            c.add(Box.createVerticalStrut(3));
            String sub = p.cards.size() + " 张牌  " + (p.enabled ? "已启用" : "已关闭")
                    + (p.startHp > 0 ? "  起始 " + p.startHp + " 血" : "")
                    + (p.startHand > 0 ? "  开局 " + p.startHand + " 张" : "")
                    + (Mods.hasBg(p.id) ? "  有底图" : "") + (Mods.hasSfx(p.id) ? "  有音效" : "");
            c.add(lab(sub, 11, p.enabled ? GREEN : FAINT, false));
            c.add(Box.createVerticalStrut(8));

            JPanel ops = new JPanel();
            ops.setOpaque(false);
            ops.setLayout(new BoxLayout(ops, BoxLayout.X_AXIS));
            ops.setAlignmentX(Component.LEFT_ALIGNMENT);
            JButton edit = pill("编辑牌", new Color(0x3A, 0x2E, 0x66), new Color(0xCD, 0xBF, 0xFF));
            edit.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { curPackId = p.id; view = 1; refresh(); }
            });
            ops.add(edit);
            ops.add(Box.createHorizontalStrut(8));
            JButton exp = pill("导出", new Color(0x24, 0x26, 0x3C), TEXT);
            exp.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { doExport(p); }
            });
            ops.add(exp);
            ops.add(Box.createHorizontalStrut(8));
            JButton ren = pill("重命名", new Color(0x24, 0x26, 0x3C), TEXT);
            ren.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    String n = ask("改整合包名字", "新名字", p.name);
                    if (n == null || n.trim().isEmpty()) return;
                    p.name = n.trim();
                    Mods.save();
                    refresh();
                }
            });
            ops.add(ren);
            ops.add(Box.createHorizontalStrut(8));
            JButton del = pill("删除", new Color(0x3A, 0x24, 0x28), new Color(0xFF, 0xB0, 0xB0));
            del.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    if (Ui.option(LabPanel.this, "删除整合包",
                            "「" + p.name + "」和里面 " + p.cards.size() + " 张牌都会删掉，牌面图也一起清掉，删了找不回来。",
                            new String[]{"删除", "取消"}, 1) != 0) return;
                    Mods.deletePack(p);
                    refresh();
                }
            });
            ops.add(del);
            ops.add(Box.createHorizontalGlue());
            c.add(ops);
            col.add(c);
            col.add(Box.createVerticalStrut(8));
        }
        return col;
    }

    private String currentModeLabel() {
        Mods.Mode m = Mods.currentMode(null);
        return m == null ? "当前自定义模式：还没建（去「我的模式」建一个）"
                : "当前自定义模式：" + m.name + "（回主菜单的模式条点它才生效）";
    }

    // ================= 包内牌列表 =================
    private JPanel packView() {
        JPanel col = column();
        Mods.Pack p = Mods.byIdPack(curPackId);
        if (p == null) {
            view = 0;
            return packsView();
        }
        JPanel head = new JPanel();
        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.X_AXIS));
        head.setAlignmentX(Component.LEFT_ALIGNMENT);
        head.add(lab(p.name, 19, TEXT, true));
        head.add(Box.createHorizontalStrut(10));
        head.add(lab(p.cards.size() + " 张牌  " + (p.enabled ? "已启用" : "已关闭，不进对局"), 11.5f, DIM, false));
        head.add(Box.createHorizontalStrut(14));
        JButton back = pill("‹ 回整合包", new Color(0x24, 0x26, 0x3C), TEXT);
        back.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { view = 0; curPackId = ""; refresh(); }
        });
        head.add(back);
        col.add(head);
        col.add(Box.createVerticalStrut(10));

        JPanel bar = new JPanel();
        bar.setOpaque(false);
        bar.setLayout(new BoxLayout(bar, BoxLayout.X_AXIS));
        bar.setAlignmentX(Component.LEFT_ALIGNMENT);
        JButton add = pill("＋ 新建一张牌", PURPLE, Color.WHITE);
        add.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { newCard(p); }
        });
        bar.add(add);
        bar.add(Box.createHorizontalStrut(8));
        JButton rules = pill("玩法规则", new Color(0x24, 0x26, 0x3C), TEXT);
        rules.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { rulesDialog(p); }
        });
        bar.add(rules);
        bar.add(Box.createHorizontalStrut(8));
        JButton art = pill("底图 / 音效", new Color(0x24, 0x26, 0x3C), TEXT);
        art.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { artDialog(p); }
        });
        bar.add(art);
        bar.add(Box.createHorizontalStrut(8));
        JButton exp = pill("导出整合包", new Color(0x24, 0x26, 0x3C), TEXT);
        exp.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { doExport(p); }
        });
        bar.add(exp);
        col.add(bar);
        col.add(Box.createVerticalStrut(12));

        if (p.cards.isEmpty()) {
            JPanel e = card();
            e.add(hint("这个整合包还是空的。点「＋ 新建一张牌」，贴上牌面图、填好名字和数值就能用。"));
            col.add(e);
            return col;
        }

        JPanel grid = new JPanel(new GridLayout(0, 6, 10, 12));
        grid.setOpaque(false);
        grid.setAlignmentX(Component.LEFT_ALIGNMENT);
        grid.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
        for (final Mods.Card cd : new ArrayList<Mods.Card>(p.cards)) {
            grid.add(cardCell(p, cd));
        }
        col.add(grid);
        return col;
    }

    private JPanel cardCell(final Mods.Pack p, final Mods.Card cd) {
        JPanel cell = new JPanel();
        cell.setBackground(new Color(0x10, 0x14, 0x1C));
        cell.setLayout(new BoxLayout(cell, BoxLayout.Y_AXIS));
        cell.setBorder(BorderFactory.createLineBorder(new Color(0xFF, 0xFF, 0xFF, 0x18)));
        BufferedImage img = Mods.cardImage(cd.id);
        JLabel pic = new JLabel();
        pic.setAlignmentX(Component.CENTER_ALIGNMENT);
        if (img != null) {
            BufferedImage sc = new BufferedImage(150, 200, BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = sc.createGraphics();
            g.drawImage(img, 0, 0, 150, 200, null);
            g.dispose();
            pic.setIcon(new javax.swing.ImageIcon(sc));
        } else {
            pic.setText("无牌面图");
            pic.setForeground(FAINT);
            pic.setPreferredSize(new Dimension(150, 200));
            pic.setHorizontalAlignment(JLabel.CENTER);
        }
        pic.setBorder(BorderFactory.createEmptyBorder(6, 6, 2, 6));
        pic.setPreferredSize(new Dimension(162, 208));
        pic.setMinimumSize(new Dimension(162, 208));
        pic.setMaximumSize(new Dimension(162, 208));
        cell.add(pic);
        JLabel nm = new JLabel(cd.name);
        nm.setForeground(TEXT);
        nm.setFont(nm.getFont().deriveFont(12f));
        nm.setAlignmentX(Component.CENTER_ALIGNMENT);
        cell.add(nm);
        JLabel st = new JLabel(stars(cd.stars) + "  " + typeName(cd.type));
        st.setForeground(GOLD);
        st.setFont(st.getFont().deriveFont(10.5f));
        st.setAlignmentX(Component.CENTER_ALIGNMENT);
        cell.add(st);
        JLabel cp = new JLabel("一局 " + cd.copies + " 张  " + cd.stars * 10 + " 币");
        cp.setForeground(FAINT);
        cp.setFont(cp.getFont().deriveFont(10f));
        cp.setAlignmentX(Component.CENTER_ALIGNMENT);
        cell.add(cp);
        cell.add(Box.createVerticalStrut(4));
        Dimension cs = new Dimension(178, 296);
        cell.setPreferredSize(cs);
        cell.setMinimumSize(cs);
        cell.setMaximumSize(cs);
        cell.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
        cell.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) { new CardEditor(p, cd).show(); }
        });
        return cell;
    }

    private static String stars(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.max(1, n); i++) sb.append("★");
        return n <= 0 ? "0★" : sb.toString();
    }

    private static String typeName(String t) {
        if ("def".equals(t)) return "防御";
        if ("func".equals(t)) return "功能";
        return "攻击";
    }

    private void newCard(Mods.Pack p) {
        Mods.Card c = new Mods.Card();
        c.id = "mod_" + p.id + "_" + Long.toString(System.currentTimeMillis(), 36);
        c.name = "新牌";
        c.stars = 1;
        c.type = "attack";
        c.val = 1;
        c.copies = 2;
        new CardEditor(p, c).show();
    }

    // ================= 牌编辑器 =================
    private class CardEditor {
        private final Mods.Pack pack;
        private final Mods.Card card;
        private final JDialog dlg;

        private final JTextField nameF = field("");
        private final JSpinner starsS = new JSpinner(new SpinnerNumberModel(1, 0, 5, 1));
        private final JComboBox typeBox = new JComboBox(new String[]{"攻击牌", "防御牌", "功能牌"});
        private final JComboBox eleBox = new JComboBox(new String[]{"物理", "魔法", "真伤"});
        private final JSpinner valS = new JSpinner(new SpinnerNumberModel(1, 0, 99, 1));
        private final JSpinner copiesS = new JSpinner(new SpinnerNumberModel(2, 1, 6, 1));
        private final JTextField textF = field("");
        private final JLabel picLab = new JLabel();

        private final JCheckBox cSweep = box("扫走对方一张手牌");
        private final JCheckBox cDestroyHand = box("命中后打碎对方一张手牌");
        private final JCheckBox cSteal = box("命中后偷对方一张牌");
        private final JCheckBox cControl = box("命中后控制对方");
        private final JCheckBox cMultiHit = box("连打两次");
        private final JCheckBox cAllOthers = box("对除自己外所有人造成伤害");
        private final JCheckBox cAllInclusive = box("全场所有人（连自己一起打）");
        private final JCheckBox cHalf = box("伤害＝对方当前血的一半");
        private final JCheckBox cQuarter = box("伤害＝对方当前血的四分之一");
        private final JSpinner sweepN = spin(1, 1, 9);
        private final JSpinner aoeN = spin(0, 0, 9);
        private final JSpinner hitDrawN = spin(0, 0, 9);
        private final JSpinner ctrlN = spin(1, 0, 3);

        private final JCheckBox cBlockPhys = box("完全免疫物理伤害");
        private final JCheckBox cBlockMagic = box("完全免疫魔法伤害");
        private final JCheckBox cDisarm = box("被动：打碎来袭的牌");
        private final JCheckBox cDestroyOnDef = box("防御时把来袭的牌打碎");
        private final JCheckBox cReflectAll = box("把伤害原样弹回给对方");
        private final JCheckBox cTransferAll = box("把伤害转给自选的另一个人");
        private final JCheckBox cWolf = box("残血被动：直接斩杀来袭的人");
        private final JSpinner reflectN = spin(0, 0, 99);
        private final JSpinner reflectMagicN = spin(0, 0, 9);
        private final JSpinner physBlockN = spin(0, 0, 9);

        private final JCheckBox cInvincible = box("本回合免疫所有伤害");
        private final JCheckBox cAntiCtrl = box("本回合无法被控制");
        private final JCheckBox cKillOne = box("直接杀死一个人（防不住，自动算功能牌）");
        private final JCheckBox cSleep = box("这回合谁都不能打我");
        private final JCheckBox cStealCard = box("偷对方一张随机手牌");
        private final JCheckBox cTakeBack = box("拿回自己上一张打出的牌");
        private final JCheckBox cClearControl = box("化解自己身上所有控制");
        private final JCheckBox cHpScramble = box("把对方血量随机压到当前以下（防不住）");
        private final JSpinner healN = spin(0, 0, 99);
        private final JSpinner drawN = spin(0, 0, 9);
        private final JSpinner selfDodgeN = spin(0, 0, 5);
        private final JSpinner copyN = spin(0, 0, 3);
        private final JSpinner extraN = spin(0, 0, 3);
        private final JSpinner gasN = spin(0, 0, 9);
        private final JSpinner maxHpN = spin(0, 0, 99);
        private final JSpinner selfCtrlN = spin(0, 0, 3);

        CardEditor(Mods.Pack pack, Mods.Card card) {
            this.pack = pack;
            this.card = card;
            this.dlg = new JDialog(Main.frame, card.name == null ? "编辑牌" : "编辑牌  " + card.name, true);
            dlg.setSize(940, 720);
            dlg.setLocationRelativeTo(Main.frame);
            dlg.setLayout(new BorderLayout());
            dlg.getContentPane().setBackground(BG);

            nameF.setText(card.name);
            starsS.setValue(Math.max(0, Math.min(5, card.stars)));
            typeBox.setSelectedIndex("def".equals(card.type) ? 1 : ("func".equals(card.type) ? 2 : 0));
            eleBox.setSelectedIndex("magic".equals(card.ele) ? 1 : (("true".equals(card.ele) || card.trueDmg) ? 2 : 0));
            valS.setValue(Math.max(0, card.val));
            copiesS.setValue(Math.max(1, Math.min(6, card.copies)));
            textF.setText(card.text == null ? "" : card.text);
            cSweep.setSelected(card.sweep);
            cDestroyHand.setSelected(card.destroyHand);
            cSteal.setSelected(card.steal);
            cControl.setSelected(card.control);
            cMultiHit.setSelected(card.multiHit);
            cAllOthers.setSelected(card.allOthers);
            cAllInclusive.setSelected(card.allInclusive);
            cHalf.setSelected(card.half);
            cQuarter.setSelected(card.quarter);
            sweepN.setValue(Math.max(1, card.sweepCount));
            aoeN.setValue(Math.max(0, card.aoe));
            hitDrawN.setValue(Math.max(0, card.drawOnHit));
            ctrlN.setValue(Math.max(0, card.ctrlTurns));
            cBlockPhys.setSelected(card.blockPhys);
            cBlockMagic.setSelected(card.blockMagic);
            cDisarm.setSelected(card.disarm);
            cDestroyOnDef.setSelected(card.destroyOnDef);
            cReflectAll.setSelected(card.reflectAll);
            cTransferAll.setSelected(card.transferAll);
            cWolf.setSelected(card.wolfExecute);
            reflectN.setValue(Math.max(0, card.reflectVal));
            reflectMagicN.setValue(Math.max(0, card.reflectMagicVal));
            physBlockN.setValue(Math.max(0, card.physBlockVal));
            cInvincible.setSelected(card.invincible);
            cAntiCtrl.setSelected(card.antiCtrl);
            cKillOne.setSelected(card.killOne);
            cSleep.setSelected(card.sleep);
            cStealCard.setSelected(card.stealCard);
            cTakeBack.setSelected(card.takeBack);
            cClearControl.setSelected(card.clearControl);
            cHpScramble.setSelected(card.hpScramble);
            healN.setValue(Math.max(0, card.heal));
            drawN.setValue(Math.max(0, card.draw));
            selfDodgeN.setValue(Math.max(0, card.selfDodge));
            copyN.setValue(Math.max(0, card.copySkill));
            extraN.setValue(Math.max(0, card.extraPlays));
            gasN.setValue(Math.max(0, card.delayedGas));
            maxHpN.setValue(Math.max(0, card.maxHpSet));
            selfCtrlN.setValue(Math.max(0, card.selfCtrl));

            JPanel content = new JPanel();
            content.setBackground(BG);
            content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
            content.setBorder(BorderFactory.createEmptyBorder(10, 14, 14, 14));

            // 牌面 + 基础
            JPanel topRow = new JPanel(new BorderLayout(12, 0));
            topRow.setOpaque(false);
            topRow.setAlignmentX(Component.LEFT_ALIGNMENT);
            picLab.setPreferredSize(new Dimension(178, 236));
            picLab.setHorizontalAlignment(JLabel.CENTER);
            picLab.setVerticalAlignment(JLabel.CENTER);
            picLab.setVerticalTextPosition(JLabel.CENTER);
            picLab.setOpaque(true);
            picLab.setBackground(new Color(0x17, 0x19, 0x28));
            picLab.setBorder(BorderFactory.createDashedBorder(new Color(0x4E, 0x59, 0x74), 2, 5, 4, true));
            picLab.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
            picLab.setToolTipText("点这里选图；也可以把图拖进来，或者按 Ctrl+V 粘贴（竖版最好，自动裁成 3:4）");
            final JPopupMenu picMenu = new JPopupMenu() {
                protected void paintComponent(java.awt.Graphics g) {
                    java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
                    g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(new Color(0x1E, 0x21, 0x33));
                    g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
                    g2.setColor(new Color(0x46, 0x4F, 0x68));
                    g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
                    g2.dispose();
                }
            };
            picMenu.setOpaque(false);
            picMenu.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));
            JMenuItem miPaste = new JMenuItem("粘贴图片（Ctrl+V）");
            JMenuItem miPick = new JMenuItem("选一张图…");
            JMenuItem miLib = new JMenuItem("从牌库挑图…");
            for (JMenuItem mi : new JMenuItem[]{miPaste, miPick, miLib}) {
                mi.setOpaque(false);
                mi.setForeground(new Color(0xDC, 0xE3, 0xEE));
                mi.setFont(mi.getFont().deriveFont(12f));
                mi.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 14));
                mi.setPreferredSize(new Dimension(170, 30));
                picMenu.add(mi);
            }
            picMenu.setPopupSize(new Dimension(180, 100));
            miPaste.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { pasteFromClipboard(); }
            });
            miPick.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { pickImage(); }
            });
            miLib.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { pickFromLibrary(); }
            });
            picLab.addMouseListener(new MouseAdapter() {
                public void mouseClicked(MouseEvent e) {
                    if (SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger()) return;
                    pickImage();
                }

                public void mousePressed(MouseEvent e) { maybePopup(e); }

                public void mouseReleased(MouseEvent e) { maybePopup(e); }

                private void maybePopup(MouseEvent e) {
                    if (e.isPopupTrigger() || SwingUtilities.isRightMouseButton(e)) {
                        picMenu.show(picLab, e.getX(), e.getY());
                    }
                }
            });
            picLab.setTransferHandler(new PicDrop());
            paintPic();
            JPanel picCol = new JPanel();
            picCol.setOpaque(false);
            picCol.setLayout(new BoxLayout(picCol, BoxLayout.Y_AXIS));
            JPanel picBox = new JPanel(new BorderLayout());
            picBox.setOpaque(false);
            picBox.setPreferredSize(new Dimension(178, 236));
            picBox.setMinimumSize(new Dimension(178, 236));
            picBox.setMaximumSize(new Dimension(178, 236));
            picBox.setAlignmentX(Component.CENTER_ALIGNMENT);
            picBox.add(picLab, BorderLayout.CENTER);
            picCol.add(picBox);
            picCol.add(Box.createVerticalStrut(6));
            JButton fromLib = pill("从牌库挑图", new Color(0x24, 0x26, 0x3C), TEXT);
            fromLib.setAlignmentX(Component.CENTER_ALIGNMENT);
            fromLib.setPreferredSize(new Dimension(170, 30));
            fromLib.setMaximumSize(new Dimension(170, 30));
            fromLib.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { pickFromLibrary(); }
            });
            picCol.add(fromLib);
            topRow.add(picCol, BorderLayout.WEST);

            JPanel basic = new JPanel(new GridBagLayout());
            basic.setOpaque(false);
            GridBagConstraints gc = new GridBagConstraints();
            gc.insets = new Insets(4, 4, 4, 4);
            gc.fill = GridBagConstraints.HORIZONTAL;
            gc.weightx = 1;
            addRow(basic, gc, 0, "牌名", nameF);
            addRow(basic, gc, 1, "星级（0-5，0 星市场白送）", starsS);
            JPanel tRow = new JPanel();
            tRow.setOpaque(false);
            tRow.setLayout(new BoxLayout(tRow, BoxLayout.X_AXIS));
            typeBox.setPreferredSize(new Dimension(104, 26));
            eleBox.setPreferredSize(new Dimension(104, 26));
            tRow.add(typeBox);
            tRow.add(Box.createHorizontalStrut(10));
            tRow.add(new JLabel("伤害类型"));
            tRow.add(Box.createHorizontalStrut(4));
            tRow.add(eleBox);
            tRow.add(Box.createHorizontalGlue());
            gc.gridx = 1; gc.gridy = 2;
            basic.add(tRow, gc);
            gc.gridx = 0; gc.gridy = 2;
            basic.add(lab("类型 / 伤害类型", 11.5f, DIM, false), gc);
            addRow(basic, gc, 3, "数值（攻击=伤害 / 防御=格挡）", valS);
            addRow(basic, gc, 4, "一局里放几张（1-6）", copiesS);
            addRow(basic, gc, 5, "牌面效果说明", textF);
            topRow.add(basic, BorderLayout.CENTER);
            content.add(topRow);
            content.add(Box.createVerticalStrut(8));
            content.add(lab("市场价按星级自动算：星级 ×10 五中币，0 星就是 0 元白送。", 11, new Color(0x9F, 0xD0, 0xF0), false));
            content.add(Box.createVerticalStrut(8));

            // 三类效果
            content.add(group("攻击牌效果", new JCheckBox[]{cSweep, cDestroyHand, cSteal, cControl, cMultiHit,
                    cAllOthers, cAllInclusive, cHalf, cQuarter}));
            JPanel advA = new JPanel();
            advA.setOpaque(false);
            advA.setLayout(new BoxLayout(advA, BoxLayout.X_AXIS));
            advA.setAlignmentX(Component.LEFT_ALIGNMENT);
            advA.add(lab("扫走张数", 11.5f, DIM, false));
            advA.add(Box.createHorizontalStrut(4));
            advA.add(sweepN);
            advA.add(Box.createHorizontalStrut(12));
            advA.add(lab("分裂段数", 11.5f, DIM, false));
            advA.add(Box.createHorizontalStrut(4));
            advA.add(aoeN);
            advA.add(Box.createHorizontalStrut(12));
            advA.add(lab("命中摸牌", 11.5f, DIM, false));
            advA.add(Box.createHorizontalStrut(4));
            advA.add(hitDrawN);
            advA.add(Box.createHorizontalStrut(12));
            advA.add(lab("控制回合", 11.5f, DIM, false));
            advA.add(Box.createHorizontalStrut(4));
            advA.add(ctrlN);
            advA.add(Box.createHorizontalGlue());
            content.add(Box.createVerticalStrut(4));
            content.add(advA);
            content.add(Box.createVerticalStrut(8));

            content.add(group("防御牌效果", new JCheckBox[]{cBlockPhys, cBlockMagic, cDisarm, cDestroyOnDef,
                    cReflectAll, cTransferAll, cWolf}));
            JPanel advD = new JPanel();
            advD.setOpaque(false);
            advD.setLayout(new BoxLayout(advD, BoxLayout.X_AXIS));
            advD.setAlignmentX(Component.LEFT_ALIGNMENT);
            advD.add(lab("反打点数", 11.5f, DIM, false));
            advD.add(Box.createHorizontalStrut(4));
            advD.add(reflectN);
            advD.add(Box.createHorizontalStrut(12));
            advD.add(lab("挡魔法反打", 11.5f, DIM, false));
            advD.add(Box.createHorizontalStrut(4));
            advD.add(reflectMagicN);
            advD.add(Box.createHorizontalStrut(12));
            advD.add(lab("永久物防+N", 11.5f, DIM, false));
            advD.add(Box.createHorizontalStrut(4));
            advD.add(physBlockN);
            advD.add(Box.createHorizontalGlue());
            content.add(Box.createVerticalStrut(4));
            content.add(advD);
            content.add(Box.createVerticalStrut(8));

            content.add(group("功能牌效果", new JCheckBox[]{cInvincible, cAntiCtrl, cKillOne, cSleep,
                    cStealCard, cTakeBack, cClearControl, cHpScramble}));
            JPanel advF = new JPanel();
            advF.setOpaque(false);
            advF.setLayout(new BoxLayout(advF, BoxLayout.X_AXIS));
            advF.setAlignmentX(Component.LEFT_ALIGNMENT);
            advF.add(lab("回血", 11.5f, DIM, false));
            advF.add(Box.createHorizontalStrut(4));
            advF.add(healN);
            advF.add(Box.createHorizontalStrut(12));
            advF.add(lab("摸牌", 11.5f, DIM, false));
            advF.add(Box.createHorizontalStrut(4));
            advF.add(drawN);
            advF.add(Box.createHorizontalStrut(12));
            advF.add(lab("免伤回合", 11.5f, DIM, false));
            advF.add(Box.createHorizontalStrut(4));
            advF.add(selfDodgeN);
            advF.add(Box.createHorizontalStrut(12));
            advF.add(lab("复制几张", 11.5f, DIM, false));
            advF.add(Box.createHorizontalStrut(4));
            advF.add(copyN);
            advF.add(Box.createHorizontalGlue());
            content.add(Box.createVerticalStrut(4));
            content.add(advF);

            JPanel advF2 = new JPanel();
            advF2.setOpaque(false);
            advF2.setLayout(new BoxLayout(advF2, BoxLayout.X_AXIS));
            advF2.setAlignmentX(Component.LEFT_ALIGNMENT);
            advF2.add(lab("额外出牌", 11.5f, DIM, false));
            advF2.add(Box.createHorizontalStrut(4));
            advF2.add(extraN);
            advF2.add(Box.createHorizontalStrut(12));
            advF2.add(lab("延迟全场伤害", 11.5f, DIM, false));
            advF2.add(Box.createHorizontalStrut(4));
            advF2.add(gasN);
            advF2.add(Box.createHorizontalStrut(12));
            advF2.add(lab("血上限=N", 11.5f, DIM, false));
            advF2.add(Box.createHorizontalStrut(4));
            advF2.add(maxHpN);
            advF2.add(Box.createHorizontalStrut(12));
            advF2.add(lab("自控回合", 11.5f, DIM, false));
            advF2.add(Box.createHorizontalStrut(4));
            advF2.add(selfCtrlN);
            advF2.add(Box.createHorizontalGlue());
            content.add(Box.createVerticalStrut(4));
            content.add(advF2);

            cKillOne.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    if (cKillOne.isSelected()) typeBox.setSelectedIndex(2);
                }
            });

            themeDeep(content);
            JScrollPane sp = new JScrollPane(content);
            sp.setBorder(null);
            sp.getVerticalScrollBar().setUnitIncrement(18);
            sp.getViewport().setBackground(BG);
            Ui.darkScroll(sp);
            dlg.add(sp, BorderLayout.CENTER);
            JRootPane rp = dlg.getRootPane();
            rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
                    javax.swing.KeyStroke.getKeyStroke("control V"), "wz-paste-pic");
            rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
                    javax.swing.KeyStroke.getKeyStroke("ctrl V"), "wz-paste-pic");
            rp.getActionMap().put("wz-paste-pic", new javax.swing.AbstractAction() {
                public void actionPerformed(ActionEvent e) { pasteFromClipboard(); }
            });

            JPanel ops = new JPanel(new BorderLayout());
            ops.setBackground(new Color(0x10, 0x13, 0x1A));
            ops.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
            JPanel leftOps = new JPanel();
            leftOps.setOpaque(false);
            leftOps.setLayout(new BoxLayout(leftOps, BoxLayout.X_AXIS));
            JButton del = pill("删掉这张", new Color(0x3A, 0x24, 0x28), new Color(0xFF, 0xB0, 0xB0));
            del.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    pack.cards.remove(card);
                    Mods.save();
                    try { Mods.imgFile(pack.id, card.id).delete(); } catch (Throwable ignored) { }
                    Mods.dropCache(card.id);
                    Assets.dropCardCaches();
                    dlg.dispose();
                    refresh();
                }
            });
            leftOps.add(del);
            ops.add(leftOps, BorderLayout.WEST);
            JPanel rightOps = new JPanel();
            rightOps.setOpaque(false);
            rightOps.setLayout(new BoxLayout(rightOps, BoxLayout.X_AXIS));
            JButton cancel = pill("取消", new Color(0x24, 0x26, 0x3C), TEXT);
            cancel.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { dlg.dispose(); }
            });
            rightOps.add(cancel);
            rightOps.add(Box.createHorizontalStrut(8));
            JButton save = pill("保存这张牌", GREEN, Color.WHITE);
            save.setPreferredSize(new Dimension(120, 34));
            save.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { doSave(); }
            });
            rightOps.add(save);
            ops.add(rightOps, BorderLayout.EAST);
            dlg.add(ops, BorderLayout.SOUTH);
        }

        private void paintPic() {
            BufferedImage img = Mods.cardImage(card.id);
            if (img == null) img = Assets.card(card.id);   // 没自己的图就用同名牌面顶着看
            if (img == null) {
                picLab.setIcon(null);
                picLab.setText("<html><div style='text-align:center'>贴图粘贴或拖拽到此处<br>"
                        + "<font color='#8A94A6' size='3'>(也可以点一下选文件)</font></div></html>");
                picLab.setForeground(new Color(0xC8, 0xD4, 0xE2));
                picLab.setFont(picLab.getFont().deriveFont(12f));
            } else {
                BufferedImage sc = new BufferedImage(178, 236, BufferedImage.TYPE_INT_RGB);
                java.awt.Graphics2D g = sc.createGraphics();
                g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                        java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(img, 0, 0, 178, 236, null);
                g.dispose();
                picLab.setText(null);
                picLab.setIcon(new javax.swing.ImageIcon(sc));
            }
        }

        /** 直接从内置牌库（和安卓同一套图）里挑一张当这张牌的牌面 */
        private void pickFromLibrary() {
            final JDialog d = new JDialog(dlg, "从牌库挑牌面", true);
            d.setUndecorated(false);
            JPanel grid = new JPanel(new GridLayout(0, 8, 8, 10));
            grid.setBackground(BG);
            grid.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
            for (final CardDef def : CardLibrary.ALL) {
                if (def == null) continue;
                JLabel cell = new JLabel();
                cell.setPreferredSize(new Dimension(96, 134));
                cell.setHorizontalAlignment(JLabel.CENTER);
                cell.setVerticalAlignment(JLabel.TOP);
                cell.setForeground(TEXT);
                cell.setFont(cell.getFont().deriveFont(10f));
                javax.swing.ImageIcon ic = Assets.cardIcon(def.id, 96, 134);
                if (ic != null) cell.setIcon(ic);
                else cell.setText("<html><div style='width:88px'>" + def.name + "</div></html>");
                cell.setToolTipText(def.name);
                cell.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
                cell.addMouseListener(new MouseAdapter() {
                    public void mouseClicked(MouseEvent e) {
                        BufferedImage src = Assets.card(def.id);
                        if (src == null) { Main.toast("这张牌没有图"); return; }
                        try {
                            File tmp = File.createTempFile("wzpic", ".png");
                            javax.imageio.ImageIO.write(src, "png", tmp);
                            boolean ok = Mods.saveCardImage(pack.id, card.id, tmp);
                            tmp.delete();
                            if (!ok) { Main.toast("写入失败"); return; }
                            Mods.dropCache(card.id);
                            Assets.dropCardCaches();
                            paintPic();
                            d.dispose();
                            Main.toast("牌面已存进这张牌自己（不改动「" + def.name + "」原牌）");
                        } catch (Throwable t) {
                            Main.toast("取图失败，换一张试试");
                        }
                    }
                });
                grid.add(cell);
            }
            JScrollPane sp = new JScrollPane(grid);
            sp.setBorder(null);
            sp.getViewport().setBackground(BG);
            sp.getVerticalScrollBar().setUnitIncrement(24);
            Ui.darkScroll(sp);
            d.add(sp);
            d.setSize(900, 640);
            d.setLocationRelativeTo(dlg);
            d.setVisible(true);
        }

        /** 图片落到这张牌上（选文件、拖进来、粘贴都走这里） */
        private void applyImage(File f) {
            if (f == null || !f.isFile()) { Main.toast("这不像一张图"); return; }
            if (!Mods.saveCardImage(pack.id, card.id, f)) { Main.toast("这张图读不出来，换一张试试"); return; }
            Mods.dropCache(card.id);
            Assets.dropCardCaches();
            paintPic();
            Main.toast("牌面已更新（只存在这张牌上，原版不动）");
        }

        private void applyImage(BufferedImage img) {
            if (img == null) return;
            try {
                File tmp = File.createTempFile("wzpaste", ".png");
                javax.imageio.ImageIO.write(img, "png", tmp);
                applyImage(tmp);
                tmp.delete();
            } catch (Throwable t) {
                Main.toast("这张图存不下来，换一张试试");
            }
        }

        /** 从剪贴板里捞图：截图、复制的图片文件都吃 */
        private void pasteFromClipboard() {
            try {
                java.awt.datatransfer.Clipboard cb = java.awt.Toolkit.getDefaultToolkit().getSystemClipboard();
                java.awt.datatransfer.Transferable t = cb.getContents(null);
                if (t == null) { Main.toast("剪贴板里没有图"); return; }
                if (t.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.imageFlavor)) {
                    Object o = t.getTransferData(java.awt.datatransfer.DataFlavor.imageFlavor);
                    if (o instanceof BufferedImage) { applyImage((BufferedImage) o); return; }
                }
                if (t.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.javaFileListFlavor)) {
                    Object o = t.getTransferData(java.awt.datatransfer.DataFlavor.javaFileListFlavor);
                    if (o instanceof List && !((List) o).isEmpty()) {
                        Object f0 = ((List) o).get(0);
                        if (f0 instanceof File) { applyImage((File) f0); return; }
                    }
                }
                Main.toast("剪贴板里没有图");
            } catch (Throwable ex) {
                Main.toast("读剪贴板失败，换张图试试");
            }
        }

        /** 拖文件 / 拖图片进来 */
        private class PicDrop extends javax.swing.TransferHandler {
            public boolean canImport(TransferSupport s) {
                return s.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.javaFileListFlavor)
                        || s.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.imageFlavor);
            }

            public boolean importData(TransferSupport s) {
                try {
                    if (s.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.javaFileListFlavor)) {
                        Object o = s.getTransferable().getTransferData(java.awt.datatransfer.DataFlavor.javaFileListFlavor);
                        if (o instanceof List && !((List) o).isEmpty()) {
                            Object f0 = ((List) o).get(0);
                            if (f0 instanceof File) { applyImage((File) f0); return true; }
                        }
                    }
                    if (s.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.imageFlavor)) {
                        Object o = s.getTransferable().getTransferData(java.awt.datatransfer.DataFlavor.imageFlavor);
                        if (o instanceof BufferedImage) { applyImage((BufferedImage) o); return true; }
                    }
                } catch (Throwable ignored) { }
                return false;
            }
        }

        private void pickImage() {
            JFileChooser fc = new JFileChooser();
            fc.setDialogTitle("选这张牌的牌面图");
            fc.setFileFilter(new FileNameExtensionFilter("图片 (jpg/png/webp/bmp)", "jpg", "jpeg", "png", "webp", "bmp"));
            if (fc.showOpenDialog(dlg) != JFileChooser.APPROVE_OPTION) return;
            boolean ok = Mods.saveCardImage(pack.id, card.id, fc.getSelectedFile());
            if (!ok) { Main.toast("这张图读不出来，换一张试试"); return; }
            Mods.dropCache(card.id);
            Assets.dropCardCaches();
            paintPic();
            Main.toast("牌面已更新");
        }

        private void doSave() {
            String n = nameF.getText() == null ? "" : nameF.getText().trim();
            if (n.isEmpty()) { Main.toast("牌名不能空着"); return; }
            card.name = n;
            card.stars = (Integer) starsS.getValue();
            int ti = typeBox.getSelectedIndex();
            card.type = ti == 1 ? "def" : (ti == 2 ? "func" : "attack");
            int ei = eleBox.getSelectedIndex();
            card.ele = ei == 1 ? "magic" : (ei == 2 ? "true" : "phys");
            card.trueDmg = ei == 2;
            card.val = (Integer) valS.getValue();
            card.copies = (Integer) copiesS.getValue();
            card.text = textF.getText() == null ? "" : textF.getText().trim();
            card.sweep = cSweep.isSelected();
            card.destroyHand = cDestroyHand.isSelected();
            card.steal = cSteal.isSelected();
            card.control = cControl.isSelected();
            card.multiHit = cMultiHit.isSelected();
            card.allOthers = cAllOthers.isSelected();
            card.allInclusive = cAllInclusive.isSelected();
            card.half = cHalf.isSelected();
            card.quarter = cQuarter.isSelected();
            card.sweepCount = (Integer) sweepN.getValue();
            card.aoe = (Integer) aoeN.getValue();
            card.drawOnHit = (Integer) hitDrawN.getValue();
            card.ctrlTurns = (Integer) ctrlN.getValue();
            card.blockPhys = cBlockPhys.isSelected();
            card.blockMagic = cBlockMagic.isSelected();
            card.disarm = cDisarm.isSelected();
            card.destroyOnDef = cDestroyOnDef.isSelected();
            card.reflectAll = cReflectAll.isSelected();
            card.transferAll = cTransferAll.isSelected();
            card.wolfExecute = cWolf.isSelected();
            card.reflectVal = (Integer) reflectN.getValue();
            card.reflectMagicVal = (Integer) reflectMagicN.getValue();
            card.physBlockVal = (Integer) physBlockN.getValue();
            card.invincible = cInvincible.isSelected();
            card.antiCtrl = cAntiCtrl.isSelected();
            card.killOne = cKillOne.isSelected();
            card.sleep = cSleep.isSelected();
            card.stealCard = cStealCard.isSelected();
            card.takeBack = cTakeBack.isSelected();
            card.clearControl = cClearControl.isSelected();
            card.hpScramble = cHpScramble.isSelected();
            card.heal = (Integer) healN.getValue();
            card.draw = (Integer) drawN.getValue();
            card.selfDodge = (Integer) selfDodgeN.getValue();
            card.copySkill = (Integer) copyN.getValue();
            card.extraPlays = (Integer) extraN.getValue();
            card.delayedGas = (Integer) gasN.getValue();
            card.maxHpSet = (Integer) maxHpN.getValue();
            card.selfCtrl = (Integer) selfCtrlN.getValue();

            boolean exists = false;
            for (int i = 0; i < pack.cards.size(); i++) {
                if (pack.cards.get(i).id.equals(card.id)) { pack.cards.set(i, card); exists = true; break; }
            }
            if (!exists) pack.cards.add(card);
            Mods.save();
            Assets.dropCardCaches();
            Main.toast("已保存「" + card.name + "」");
            dlg.dispose();
            refresh();
        }

        void show() { dlg.setVisible(true); }
    }

    private static JTextField field(String v) {
        JTextField f = new JTextField(v);
        f.setBackground(new Color(0x0D, 0x12, 0x1A));
        f.setForeground(TEXT);
        f.setCaretColor(TEXT);
        f.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0xA9, 0xC6, 0xE8, 0x50)),
                BorderFactory.createEmptyBorder(3, 6, 3, 6)));
        return f;
    }

    private static JSpinner spin(int v, int min, int max) {
        JSpinner s = new JSpinner(new SpinnerNumberModel(Math.max(min, Math.min(max, v)), min, max, 1));
        s.setPreferredSize(new Dimension(64, 26));
        ((JSpinner.DefaultEditor) s.getEditor()).getTextField().setBackground(new Color(0x0D, 0x12, 0x1A));
        ((JSpinner.DefaultEditor) s.getEditor()).getTextField().setForeground(TEXT);
        return s;
    }

    private static JCheckBox box(String text) {
        JCheckBox b = new JCheckBox(text);
        b.setOpaque(false);
        b.setForeground(new Color(0xDC, 0xE4, 0xF2));
        b.setFont(b.getFont().deriveFont(12f));
        return b;
    }

    private static JPanel group(String title, JCheckBox[] boxes) {
        JPanel p = new JPanel(new GridLayout(0, 3, 6, 2));
        p.setOpaque(false);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(BorderFactory.createLineBorder(new Color(0xFF, 0xFF, 0xFF, 0x22)),
                        title, 0, 0, null, DIM),
                BorderFactory.createEmptyBorder(2, 6, 6, 6)));
        for (JCheckBox b : boxes) p.add(b);
        return p;
    }

    private static void addRow(JPanel g, GridBagConstraints gc, int row, String label, Component field) {
        gc.gridx = 0; gc.gridy = row; gc.weightx = 0;
        g.add(lab(label, 11.5f, new Color(0xBF, 0xC7, 0xD6), false), gc);
        gc.gridx = 1; gc.weightx = 1;
        g.add(field, gc);
    }

    private static String ask(String title, String hint, String def) {
        JTextField f = field(def);
        JPanel p = new JPanel(new BorderLayout(0, 6));
        p.setBackground(new Color(0x16, 0x1A, 0x24));
        p.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        p.add(lab(hint, 11.5f, DIM, false), BorderLayout.NORTH);
        p.add(f, BorderLayout.CENTER);
        Object[] opts = {"确定", "取消"};
        int r = javax.swing.JOptionPane.showOptionDialog(Main.frame, p, title,
                javax.swing.JOptionPane.DEFAULT_OPTION, javax.swing.JOptionPane.PLAIN_MESSAGE,
                null, opts, opts[0]);
        if (r != 0) return null;
        String s = f.getText();
        return s == null ? null : s.trim();
    }

    // ================= 玩法规则 =================
    private void rulesDialog(final Mods.Pack p) {
        final JDialog d = new JDialog(Main.frame, "玩法规则  " + p.name, true);
        d.setSize(560, 420);
        d.setLocationRelativeTo(Main.frame);
        JPanel pane = new JPanel();
        pane.setBackground(new Color(0x16, 0x1A, 0x24));
        pane.setLayout(new BoxLayout(pane, BoxLayout.Y_AXIS));
        pane.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        pane.add(hint("规则跟着整合包走：包开着、进「实验室／自定义」模式才生效，经典/极寒/三国这些标准模式不吃这套。联机对局也不认。"));
        pane.add(Box.createVerticalStrut(10));

        final JSpinner hp = spin(p.startHp, 0, 99);
        final JSpinner bonus = spin(p.handBonus, -9, 20);
        final JSpinner start = spin(p.startHand, 0, 30);
        final JCheckBox noStore = new JCheckBox("本局禁用仓库（开局不能从仓库取牌，牌也带不回）", p.noStore);
        noStore.setOpaque(false);
        noStore.setForeground(new Color(0xDC, 0xE4, 0xF2));

        JPanel g = new JPanel(new GridBagLayout());
        g.setOpaque(false);
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(4, 4, 4, 4);
        gc.fill = GridBagConstraints.HORIZONTAL;
        addRow(g, gc, 0, "所有人起始血量（0 = 模式默认）", hp);
        addRow(g, gc, 1, "每回合手牌上限 +N（-9 ~ +20）", bonus);
        addRow(g, gc, 2, "开局发几张牌（0 = 模式默认）", start);
        pane.add(g);
        pane.add(noStore);
        pane.add(Box.createVerticalStrut(10));
        JButton save = pill("保存规则", GREEN, Color.WHITE);
        save.setAlignmentX(Component.LEFT_ALIGNMENT);
        save.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                p.startHp = (Integer) hp.getValue();
                p.handBonus = (Integer) bonus.getValue();
                p.startHand = (Integer) start.getValue();
                p.noStore = noStore.isSelected();
                Mods.save();
                Main.toast("规则已保存");
                d.dispose();
                refresh();
            }
        });
        pane.add(save);
        d.setContentPane(pane);
        d.setVisible(true);
    }

    // ================= 底图 / 音效 =================
    private void artDialog(final Mods.Pack p) {
        final JDialog d = new JDialog(Main.frame, "底图 / 音效  " + p.name, true);
        d.setSize(760, 520);
        d.setLocationRelativeTo(Main.frame);
        JPanel pane = new JPanel();
        pane.setBackground(new Color(0x16, 0x1A, 0x24));
        pane.setLayout(new BoxLayout(pane, BoxLayout.Y_AXIS));
        pane.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

        pane.add(lab("战场底图（铺满整个战场，建议横版大图）", 12, DIM, false));
        final JLabel bgLab = new JLabel();
        bgLab.setPreferredSize(new Dimension(340, 190));
        bgLab.setHorizontalAlignment(JLabel.CENTER);
        bgLab.setBorder(BorderFactory.createLineBorder(new Color(0xFF, 0xFF, 0xFF, 0x22)));
        BufferedImage bg = Mods.hasBg(p.id) ? readImage(Mods.bgFile(p.id)) : null;
        if (bg != null) {
            BufferedImage sc = new BufferedImage(340, 190, BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = sc.createGraphics();
            g.drawImage(bg, 0, 0, 340, 190, null);
            g.dispose();
            bgLab.setIcon(new javax.swing.ImageIcon(sc));
        } else {
            bgLab.setText("还没设置");
            bgLab.setForeground(FAINT);
        }
        pane.add(bgLab);
        pane.add(Box.createVerticalStrut(6));

        JPanel bgBar = new JPanel();
        bgBar.setOpaque(false);
        bgBar.setLayout(new BoxLayout(bgBar, BoxLayout.X_AXIS));
        bgBar.setAlignmentX(Component.LEFT_ALIGNMENT);
        JButton pickBg = pill("选战场底图", new Color(0x24, 0x26, 0x3C), TEXT);
        pickBg.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                JFileChooser fc = new JFileChooser();
                fc.setFileFilter(new FileNameExtensionFilter("图片", "jpg", "jpeg", "png", "webp", "bmp"));
                if (fc.showOpenDialog(d) != JFileChooser.APPROVE_OPTION) return;
                if (Mods.savePackBg(p.id, fc.getSelectedFile())) {
                    Main.toast("战场底图已换");
                    d.dispose();
                    refresh();
                } else Main.toast("这张图读不出来");
            }
        });
        bgBar.add(pickBg);
        bgBar.add(Box.createHorizontalStrut(8));
        JButton clearBg = pill("清掉", new Color(0x24, 0x26, 0x3C), TEXT);
        clearBg.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                Mods.clearBg(p.id);
                d.dispose();
                refresh();
            }
        });
        bgBar.add(clearBg);
        bgBar.add(Box.createHorizontalGlue());
        pane.add(bgBar);

        pane.add(Box.createVerticalStrut(14));
        pane.add(lab("出手音效（每次有人出牌放一次，wav / mp3，2MB 内）", 12, DIM, false));
        boolean has = Mods.hasSfx(p.id);
        pane.add(lab(has ? "已设置：出牌会放这个音" : "还没设置，出牌播原来的打击音", 11.5f,
                has ? new Color(0x9B, 0xE5, 0x9B) : FAINT, false));
        pane.add(Box.createVerticalStrut(6));
        JPanel sBar = new JPanel();
        sBar.setOpaque(false);
        sBar.setLayout(new BoxLayout(sBar, BoxLayout.X_AXIS));
        sBar.setAlignmentX(Component.LEFT_ALIGNMENT);
        JButton pickSfx = pill("选音频", new Color(0x24, 0x26, 0x3C), TEXT);
        pickSfx.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                JFileChooser fc = new JFileChooser();
                fc.setFileFilter(new FileNameExtensionFilter("音频 (wav/mp3/ogg)", "wav", "mp3", "ogg", "m4a"));
                if (fc.showOpenDialog(d) != JFileChooser.APPROVE_OPTION) return;
                if (Mods.savePackSfx(p.id, fc.getSelectedFile())) {
                    Main.toast("出手音效已设置");
                    d.dispose();
                    refresh();
                } else Main.toast("这个音频读不出来（不要超过 2MB）");
            }
        });
        sBar.add(pickSfx);
        sBar.add(Box.createHorizontalStrut(8));
        JButton test = pill("试听", new Color(0x24, 0x26, 0x3C), TEXT);
        test.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                if (!Mods.hasSfx(p.id)) { Main.toast("还没选音频"); return; }
                Sfx.playFileOnce(Mods.sfxFile(p.id), 0.85f);
            }
        });
        sBar.add(test);
        sBar.add(Box.createHorizontalStrut(8));
        JButton clearSfx = pill("清掉", new Color(0x24, 0x26, 0x3C), TEXT);
        clearSfx.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                Mods.clearSfx(p.id);
                d.dispose();
                refresh();
            }
        });
        sBar.add(clearSfx);
        sBar.add(Box.createHorizontalGlue());
        pane.add(sBar);
        d.setContentPane(pane);
        d.setVisible(true);
    }

    private static BufferedImage readImage(File f) {
        try { return javax.imageio.ImageIO.read(f); } catch (Throwable t) { return null; }
    }

    // ================= 自定义玩法模式 =================
    private JPanel modesView() {
        JPanel col = column();
        col.add(lab("自定义玩法模式", 20, TEXT, true));
        col.add(Box.createVerticalStrut(4));
        col.add(hint("每个模式右边一个「上主菜单」开关：打开就在主菜单底部单独多出一格（建几个开几个，互不合并）；"
                + "关掉就从主菜单撤掉，模式本身还在。玩法模式页也按开关列出每个模式。"));
        col.add(Box.createVerticalStrut(10));
        JButton add = pill("＋ 新建一个模式", PURPLE, Color.WHITE);
        add.setAlignmentX(Component.LEFT_ALIGNMENT);
        add.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                Mods.Mode m = Mods.newMode("我的模式" + (Mods.modesList().size() + 1));
                Mods.setCurrentMode(m);
                new ModeEditor(m).show();
            }
        });
        col.add(add);
        col.add(Box.createVerticalStrut(12));

        Mods.Mode cur = Mods.currentMode(null);
        List<Mods.Mode> all = Mods.modesList();
        if (all.isEmpty()) {
            JPanel e = card();
            e.add(hint("还没建过模式。点上面的「新建一个模式」，人数、血量随便你填。"));
            col.add(e);
            return col;
        }
        for (final Mods.Mode m : all) {
            JPanel c = card();
            JPanel head = new JPanel();
            head.setOpaque(false);
            head.setLayout(new BoxLayout(head, BoxLayout.X_AXIS));
            head.setAlignmentX(Component.LEFT_ALIGNMENT);
            head.add(lab(m.name, 15, TEXT, true));
            if (cur != null && cur.id.equals(m.id)) {
                head.add(Box.createHorizontalStrut(8));
                head.add(lab("当前", 11.5f, new Color(0x7C, 0xFF, 0x9B), false));
            }
            head.add(Box.createHorizontalGlue());
            final JCheckBox vis = new JCheckBox("上主菜单", m.visible);
            vis.setOpaque(false);
            vis.setForeground(m.visible ? GREEN : FAINT);
            vis.setFont(vis.getFont().deriveFont(12f));
            vis.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    m.visible = vis.isSelected();
                    Mods.saveModes();
                    Main.toast(vis.isSelected() ? "「" + m.name + "」已加到主菜单" : "「" + m.name + "」已从主菜单撤掉");
                    refresh();
                }
            });
            head.add(vis);
            c.add(head);
            c.add(Box.createVerticalStrut(3));

            String src = m.packOnly ? "只用整合包" : "全部普通牌";
            String drain = m.drainEvery > 0 ? "每" + m.drainEvery + "回合全场-" + m.drainHp : "无回合事件";
            String extra = (m.dmgBonus != 0 ? "  伤害" + (m.dmgBonus > 0 ? "+" : "") + m.dmgBonus : "")
                    + (m.drawPerTurn > 0 ? "  每回合多摸" + m.drawPerTurn : "")
                    + (m.noRefill ? "  不补牌" : "")
                    + (m.suddenRound > 0 ? "  第" + m.suddenRound + "回合起每回合-" + m.suddenHp : "")
                    + "  AI" + (m.aiLevel == 3 ? "困难" : (m.aiLevel == 2 ? "普通" : "简单"));
            c.add(lab(m.players + " 人  每人 " + m.hp + " 血  手牌上限 " + m.handCap
                    + "  开局 " + m.startHand + " 张  " + src + "  " + drain
                    + (m.noStore ? "  禁仓库" : "") + extra, 11, DIM, false));
            c.add(Box.createVerticalStrut(8));

            JPanel ops = new JPanel();
            ops.setOpaque(false);
            ops.setLayout(new BoxLayout(ops, BoxLayout.X_AXIS));
            ops.setAlignmentX(Component.LEFT_ALIGNMENT);
            JButton edit = pill("编辑", new Color(0x24, 0x26, 0x3C), TEXT);
            edit.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { new ModeEditor(m).show(); }
            });
            ops.add(edit);
            ops.add(Box.createHorizontalStrut(8));
            JButton use = pill("设为当前", new Color(0x24, 0x26, 0x3C), TEXT);
            use.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    Mods.setCurrentMode(m);
                    Main.toast("当前模式改成「" + m.name + "」");
                    refresh();
                }
            });
            ops.add(use);
            ops.add(Box.createHorizontalStrut(8));
            JButton del = pill("删掉", new Color(0x3A, 0x24, 0x28), new Color(0xFF, 0xB0, 0xB0));
            del.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    if (Ui.option(LabPanel.this, "删掉模式", "「" + m.name + "」删掉就找不回来了。",
                            new String[]{"删除", "取消"}, 1) != 0) return;
                    Mods.deleteMode(m);
                    refresh();
                }
            });
            ops.add(del);
            ops.add(Box.createHorizontalGlue());
            c.add(ops);
            col.add(c);
            col.add(Box.createVerticalStrut(8));
        }
        return col;
    }

    private class ModeEditor {
        private final Mods.Mode m;
        private final JDialog dlg;
        private final JTextField nameF = field("");
        private final JSpinner playersS = spin(4, 2, 6);
        private final JSpinner hpS = spin(10, 1, 99);
        private final JSpinner capS = spin(10, 3, 100);
        private final JSpinner startS = spin(10, 1, 40);
        private final JComboBox srcBox = new JComboBox();
        private final JCheckBox noStore = box("本局禁用仓库");
        private final JSpinner everyS = spin(0, 0, 20);
        private final JSpinner drainHpS = spin(1, 1, 9);
        private final JSpinner suddenS = spin(0, 0, 50);
        private final JSpinner suddenHpS = spin(1, 1, 9);
        private final JComboBox aiBox = new JComboBox(new String[]{"简单", "普通", "困难"});
        private final JSpinner dmgS = spin(0, -3, 5);
        private final JSpinner physS = spin(0, 0, 9);
        private final JSpinner drawS = spin(0, 0, 5);
        private final JCheckBox noRefill = box("关闭自动补牌（手牌打光就真没牌了）");
        private final JCheckBox noDef = box("不放纯防御牌（谁也别想挡）");
        private final JCheckBox noCtrl = box("不放控制牌");
        private final JCheckBox noHeal = box("不放回血牌");
        private final JCheckBox noTrue = box("不放真伤牌（都能挡）");
        private final List<Mods.Pack> packList = new ArrayList<Mods.Pack>();

        ModeEditor(Mods.Mode m) {
            this.m = m;
            this.dlg = new JDialog(Main.frame, "编辑模式  " + m.name, true);
            dlg.setSize(760, 640);
            dlg.setLocationRelativeTo(Main.frame);

            nameF.setText(m.name);
            playersS.setValue(m.players);
            hpS.setValue(m.hp);
            capS.setValue(m.handCap);
            startS.setValue(m.startHand);
            srcBox.addItem("牌库：全部普通牌");
            packList.add(null);
            for (Mods.Pack p : Mods.packs()) {
                if (!p.enabled) continue;
                srcBox.addItem("牌库：只用整合包「" + p.name + "」");
                packList.add(p);
            }
            if (m.packOnly && m.packId != null && m.packId.length() > 0) {
                for (int i = 1; i < packList.size(); i++) {
                    if (packList.get(i) != null && packList.get(i).id.equals(m.packId)) srcBox.setSelectedIndex(i);
                }
            }
            noStore.setSelected(m.noStore);
            everyS.setValue(m.drainEvery);
            drainHpS.setValue(m.drainHp);
            suddenS.setValue(m.suddenRound);
            suddenHpS.setValue(m.suddenHp);
            aiBox.setSelectedIndex(Math.max(0, Math.min(2, m.aiLevel - 1)));
            dmgS.setValue(m.dmgBonus);
            physS.setValue(m.physBlockStart);
            drawS.setValue(m.drawPerTurn);
            noRefill.setSelected(m.noRefill);
            noDef.setSelected(m.noDef);
            noCtrl.setSelected(m.noControl);
            noHeal.setSelected(m.noHeal);
            noTrue.setSelected(m.noTrue);

            JPanel pane = new JPanel();
            pane.setBackground(BG);
            pane.setLayout(new BoxLayout(pane, BoxLayout.Y_AXIS));
            pane.setBorder(BorderFactory.createEmptyBorder(10, 14, 12, 14));

            JPanel g = new JPanel(new GridBagLayout());
            g.setOpaque(false);
            GridBagConstraints gc = new GridBagConstraints();
            gc.insets = new Insets(3, 4, 3, 4);
            gc.fill = GridBagConstraints.HORIZONTAL;
            addRow(g, gc, 0, "模式名字", nameF);
            addRow(g, gc, 1, "人数（2-6，含你自己）", playersS);
            addRow(g, gc, 2, "所有人起始血量（1-99）", hpS);
            addRow(g, gc, 3, "手牌上限", capS);
            addRow(g, gc, 4, "开局发牌张数", startS);
            gc.gridx = 0; gc.gridy = 5; gc.weightx = 0;
            g.add(lab("牌库", 11.5f, DIM, false), gc);
            gc.gridx = 1; gc.weightx = 1;
            g.add(srcBox, gc);
            addRow(g, gc, 6, "每几回合全场掉血（0 = 不要）", everyS);
            addRow(g, gc, 7, "每次掉几血", drainHpS);
            addRow(g, gc, 8, "第几回合起每回合掉血（0 = 不要）", suddenS);
            addRow(g, gc, 9, "突然死亡每次掉几血", suddenHpS);
            gc.gridx = 0; gc.gridy = 10; gc.weightx = 0;
            g.add(lab("AI 难度", 11.5f, DIM, false), gc);
            gc.gridx = 1; gc.weightx = 1;
            g.add(aiBox, gc);
            addRow(g, gc, 11, "全场伤害加成（-3 ~ +5）", dmgS);
            addRow(g, gc, 12, "开局自带物理防御", physS);
            addRow(g, gc, 13, "每回合多摸几张", drawS);
            pane.add(g);
            pane.add(Box.createVerticalStrut(6));
            pane.add(noStore);
            pane.add(noRefill);
            JPanel ban = new JPanel(new GridLayout(0, 3, 6, 2));
            ban.setOpaque(false);
            ban.setAlignmentX(Component.LEFT_ALIGNMENT);
            ban.add(noDef);
            ban.add(noCtrl);
            ban.add(noHeal);
            ban.add(noTrue);
            pane.add(ban);
            pane.add(Box.createVerticalStrut(8));

            JPanel ops = new JPanel();
            ops.setOpaque(false);
            ops.setLayout(new BoxLayout(ops, BoxLayout.X_AXIS));
            ops.setAlignmentX(Component.LEFT_ALIGNMENT);
            JButton save = pill("保存模式", GREEN, Color.WHITE);
            save.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { doSave(); }
            });
            ops.add(save);
            ops.add(Box.createHorizontalStrut(8));
            JButton cancel = pill("取消", new Color(0x24, 0x26, 0x3C), TEXT);
            cancel.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { dlg.dispose(); }
            });
            ops.add(cancel);
            ops.add(Box.createHorizontalGlue());
            pane.add(ops);

            themeDeep(pane);
            JScrollPane sp = new JScrollPane(pane);
            sp.setBorder(null);
            sp.getViewport().setBackground(BG);
            sp.getVerticalScrollBar().setUnitIncrement(18);
            Ui.darkScroll(sp);
            dlg.setContentPane(sp);
        }

        private void doSave() {
            String n = nameF.getText() == null ? "" : nameF.getText().trim();
            m.name = n.isEmpty() ? "我的模式" : n;
            m.players = (Integer) playersS.getValue();
            m.hp = (Integer) hpS.getValue();
            m.handCap = (Integer) capS.getValue();
            m.startHand = (Integer) startS.getValue();
            int si = srcBox.getSelectedIndex();
            Mods.Pack p = si > 0 && si < packList.size() ? packList.get(si) : null;
            m.packOnly = p != null;
            m.packId = p == null ? "" : p.id;
            m.noStore = noStore.isSelected();
            m.drainEvery = (Integer) everyS.getValue();
            m.drainHp = (Integer) drainHpS.getValue();
            m.suddenRound = (Integer) suddenS.getValue();
            m.suddenHp = (Integer) suddenHpS.getValue();
            m.aiLevel = aiBox.getSelectedIndex() + 1;
            m.dmgBonus = (Integer) dmgS.getValue();
            m.physBlockStart = (Integer) physS.getValue();
            m.drawPerTurn = (Integer) drawS.getValue();
            m.noRefill = noRefill.isSelected();
            m.noDef = noDef.isSelected();
            m.noControl = noCtrl.isSelected();
            m.noHeal = noHeal.isSelected();
            m.noTrue = noTrue.isSelected();
            Mods.saveModes();
            Mods.setCurrentMode(m);
            Store.setPref("wz_mode", "9");   // 存好就切到实验室这套规则
            Main.toast("模式已保存，回主菜单点「开始对战」就是这套规则");
            dlg.dispose();
            refresh();
        }

        void show() { dlg.setVisible(true); }
    }

    // ================= 导入 / 导出 =================
    private void doExport(Mods.Pack p) {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("导出整合包");
        fc.setSelectedFile(new File(safeName(p.name) + ".wzmod"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File out = fc.getSelectedFile();
        if (!out.getName().toLowerCase().endsWith(".wzmod")) out = new File(out.getAbsolutePath() + ".wzmod");
        if (Mods.exportPack(p, out)) {
            Ui.message(Main.frame, "导出完成",
                    "已导出到\n" + out.getAbsolutePath() + "\n\n这个文件发给同学，他在实验室点「导入 .wzmod」就能用。",
                    "知道了");
        } else {
            Main.toast("导出失败，换个目录试试");
        }
    }

    private void doImport() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("导入整合包（.wzmod / .zip）");
        fc.setFileFilter(new FileNameExtensionFilter("整合包 (.wzmod / .zip)", "wzmod", "zip"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Mods.Pack p = Mods.importPack(fc.getSelectedFile());
        if (p == null) { Ui.toast(Main.frame, "这不是整合包文件（.wzmod）"); return; }
        Ui.message(Main.frame, "导入成功", "已导入「" + p.name + "」，" + p.cards.size() + " 张牌。", "知道了");
        Assets.dropCardCaches();
        view = 1;
        curPackId = p.id;
        refresh();
    }

    private static String safeName(String s) {
        if (s == null || s.trim().isEmpty()) return "整合包";
        return s.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
    }
}