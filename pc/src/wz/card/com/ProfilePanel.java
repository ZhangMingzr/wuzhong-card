package wz.card.com;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextField;

/** 个人中心（PC 版）：昵称、段位、生涯数据、最近战绩、币与抽卡次数。 */
public class ProfilePanel extends JPanel {

    private static final Color BG = new Color(0x0B0D12);
    private static final Color PANEL = new Color(0x14171F);
    private static final Color TEXT = new Color(0xF3F6FB);
    private static final Color DIM = new Color(0x9AA2B4);
    private static final Color GOLD = new Color(0xFF, 0xD4, 0x79);

    ProfilePanel() {
        setLayout(new BorderLayout(0, 12));
        setBackground(BG);
        setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));
        add(buildTop(), BorderLayout.NORTH);
        add(buildBody(), BorderLayout.CENTER);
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
        JLabel t = new JLabel("个人中心");
        t.setForeground(TEXT);
        t.setFont(t.getFont().deriveFont(Font.BOLD, 20f));
        JLabel sub = new JLabel("PROFILE");
        sub.setForeground(new Color(0x6E7A8E));
        sub.setFont(sub.getFont().deriveFont(10f));
        mid.add(t);
        mid.add(sub);
        top.add(mid, BorderLayout.CENTER);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        right.setOpaque(false);
        Ui.PaintedButton acct = new Ui.PaintedButton("账号与数据", new Color(0x33334D), Color.WHITE);
        acct.setPreferredSize(new Dimension(110, 30));
        acct.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { Main.showAccount(); }
        });
        right.add(acct);
        top.add(right, BorderLayout.EAST);
        return top;
    }

    private JPanel buildBody() {
        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));

        Accounts.Acc acc = null;
        try { acc = Accounts.current(); } catch (Throwable ignored) { }
        String name = Store.pref("wz_name", "");
        if (name == null || name.trim().isEmpty()) name = acc == null ? "玩家" : acc.name;

        // 昵称行
        JPanel nameRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        nameRow.setOpaque(false);
        JLabel nm = new JLabel(name);
        nm.setForeground(TEXT);
        nm.setFont(nm.getFont().deriveFont(Font.BOLD, 22f));
        nameRow.add(nm);
        Ui.PaintedButton ren = new Ui.PaintedButton("改名", new Color(0x2A2A44), new Color(0x9DB6D8));
        ren.setPreferredSize(new Dimension(64, 28));
        ren.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { rename(); }
        });
        nameRow.add(ren);
        if (acc != null) {
            JLabel id = new JLabel("账号 ID " + acc.id);
            id.setForeground(new Color(0x7F8B9E));
            id.setFont(id.getFont().deriveFont(10f));
            nameRow.add(id);
        }
        nameRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        nameRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        nameRow.setPreferredSize(new Dimension(600, 40));
        body.add(nameRow);
        body.add(Box.createVerticalStrut(12));

        // 段位卡
        JPanel rank = card();
        rank.setLayout(new BoxLayout(rank, BoxLayout.Y_AXIS));
        JLabel rt = new JLabel("段位");
        rt.setForeground(DIM);
        rt.setFont(rt.getFont().deriveFont(10f));
        rank.add(rt);
        JLabel rn = new JLabel(Rank.tierName());
        rn.setForeground(GOLD);
        rn.setFont(rn.getFont().deriveFont(Font.BOLD, 24f));
        rank.add(rn);
        JProgressBar bar = new JProgressBar(0, 100);
        bar.setValue(Rank.progress(Rank.points()));
        bar.setStringPainted(false);
        bar.setForeground(new Color(0xE9, 0x8A, 0x2D));
        bar.setBackground(new Color(0x22, 0x24, 0x2E));
        bar.setBorderPainted(false);
        bar.setMaximumSize(new Dimension(420, 12));
        bar.setPreferredSize(new Dimension(420, 12));
        bar.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel rp = new JLabel("当前 " + Rank.points() + " 分" +
                (Rank.isMax() ? "（已到顶段）" : " · 距下一段还差 " + Rank.toNext(Rank.points()) + " 分"));
        rp.setForeground(DIM);
        rp.setFont(rp.getFont().deriveFont(11f));
        rank.add(Box.createVerticalStrut(4));
        rank.add(bar);
        rank.add(Box.createVerticalStrut(4));
        rank.add(rp);
        rank.setAlignmentX(Component.LEFT_ALIGNMENT);
        rank.setMaximumSize(new Dimension(Integer.MAX_VALUE, 126));
        body.add(rank);
        body.add(Box.createVerticalStrut(10));

        // 生涯
        JPanel life = card();
        life.setLayout(new BoxLayout(life, BoxLayout.Y_AXIS));
        JLabel lt = new JLabel("生涯");
        lt.setForeground(TEXT);
        lt.setFont(lt.getFont().deriveFont(Font.BOLD, 14f));
        life.add(lt);
        JLabel lv = new JLabel("总对局 " + Stats.games() + " · 胜场 " + Stats.wins()
                + " · 冠军 " + Stats.champ() + " · 胜率 " + Stats.rate() + "% · 建号第 " + Stats.days() + " 天");
        lv.setForeground(DIM);
        lv.setFont(lv.getFont().deriveFont(12f));
        life.add(Box.createVerticalStrut(4));
        life.add(lv);

        List<String[]> rec = Stats.recent();
        if (!rec.isEmpty()) {
            life.add(Box.createVerticalStrut(8));
            JLabel rl = new JLabel("最近战绩");
            rl.setForeground(DIM);
            rl.setFont(rl.getFont().deriveFont(11f));
            life.add(rl);
            for (int i = 0; i < rec.size() && i < 5; i++) {
                String[] row = rec.get(i);
                JLabel line = new JLabel("· " + row[0] + "  " + row[1] + "  " + (row.length > 2 ? row[2] : ""));
                line.setForeground(new Color(0xC8, 0xCE, 0xDA));
                line.setFont(line.getFont().deriveFont(11f));
                life.add(line);
            }
        }
        life.setAlignmentX(Component.LEFT_ALIGNMENT);
        int lh = 78 + Math.min(5, rec.size()) * 18;
        life.setMaximumSize(new Dimension(Integer.MAX_VALUE, lh));
        body.add(life);
        body.add(Box.createVerticalStrut(10));

        // 资产
        JPanel wallet = card();
        wallet.setLayout(new FlowLayout(FlowLayout.LEFT, 22, 6));
        wallet.add(stat("五中币", String.valueOf(Store.coins()), new Color(0xFF, 0xCE, 0x6C)));
        wallet.add(stat("可抽卡", Store.drawChances() + " 次", new Color(0x9A, 0xD8, 0xB0)));
        wallet.add(stat("仓库牌", "普通 " + Store.totalCount() + " 张 · 大秦 " + Store.totalCount(true) + " 张", TEXT));
        wallet.setAlignmentX(Component.LEFT_ALIGNMENT);
        wallet.setMaximumSize(new Dimension(Integer.MAX_VALUE, 76));
        body.add(wallet);

        body.add(Box.createVerticalGlue());
        JScrollPane sc = new JScrollPane(body);
        sc.setBorder(null);
        sc.getViewport().setBackground(BG);
        sc.getVerticalScrollBar().setUnitIncrement(24);
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.add(sc, BorderLayout.CENTER);
        return wrap;
    }

    private static JPanel card() {
        JPanel p = new JPanel();
        p.setBackground(PANEL);
        p.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        return p;
    }

    private static JPanel stat(String label, String value, Color c) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        JLabel v = new JLabel(value);
        v.setForeground(c);
        v.setFont(v.getFont().deriveFont(Font.BOLD, 16f));
        JLabel l = new JLabel(label);
        l.setForeground(DIM);
        l.setFont(l.getFont().deriveFont(10f));
        p.add(v);
        p.add(l);
        return p;
    }

    private void rename() {
        final JTextField input = new JTextField(Store.pref("wz_name", ""));
        input.setPreferredSize(new Dimension(220, 30));
        int r = javax.swing.JOptionPane.showConfirmDialog(this, input, "改个名字", javax.swing.JOptionPane.OK_CANCEL_OPTION);
        if (r != javax.swing.JOptionPane.OK_OPTION) return;
        String v = input.getText() == null ? "" : input.getText().trim();
        if (v.isEmpty()) return;
        Store.setPref("wz_name", v);
        try { Accounts.rename(Accounts.currentId(), v); } catch (Throwable ignored) { }
        Main.showProfile();
    }
}
