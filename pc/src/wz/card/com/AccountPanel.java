package wz.card.com;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.filechooser.FileNameExtensionFilter;

/** 账号与数据：多账号切换、删除、加密导出导入。 */
public class AccountPanel extends JPanel {

    private final JPanel list = new JPanel();

    // 账号操作音效（和安卓一致）：登录类 win_logon，退出类 win_shutdown，出错 win_error
    private static void ding(String name) {
        if ("off".equals(Store.pref("wz_sound", "on"))) return;
        try { new Sfx().play(name, 1f); } catch (Throwable ignored) { }
    }

    AccountPanel() {
        setBackground(new Color(0x0F0F1A));
        setLayout(new BorderLayout());

        JPanel top = new JPanel();
        top.setOpaque(false);
        JButton back = Ui.roundButton("< 返回", new Color(0x33334D));
        back.setPreferredSize(new Dimension(110, 40));
        back.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { Main.showMenu(); }
        });
        top.add(back);
        JLabel title = new JLabel("账号与数据");
        title.setForeground(Color.WHITE);
        title.setFont(title.getFont().deriveFont(18f));
        top.add(Box.createHorizontalStrut(40));
        top.add(title);
        add(top, BorderLayout.NORTH);

        list.setOpaque(false);
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setBorder(BorderFactory.createEmptyBorder(6, 24, 6, 24));
        JScrollPane sp = new JScrollPane(list);
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        sp.setBorder(null);
        add(sp, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new java.awt.GridLayout(1, 3, 10, 0));
        bottom.setOpaque(false);
        bottom.setBorder(BorderFactory.createEmptyBorder(6, 20, 14, 20));
        JButton create = Ui.roundButton("新建账号", new Color(0x2E86C1));
        JButton export = Ui.roundButton("导出备份", new Color(0x2C3E50));
        JButton imp = Ui.roundButton("导入备份", new Color(0x2C3E50));
        create.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { createAccount(); } });
        export.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { doExport(); } });
        imp.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { doImport(); } });
        for (JButton b : new JButton[]{create, export, imp}) {
            b.setPreferredSize(new Dimension(110, 42));
            b.setMinimumSize(new Dimension(80, 42));
            bottom.add(b);
        }
        add(bottom, BorderLayout.SOUTH);
        refresh();
    }

    private void refresh() {
        list.removeAll();
        List<Accounts.Acc> all = Accounts.list();
        String cur = Accounts.currentId();
        for (final Accounts.Acc a : all) {
            JPanel row = new JPanel();
            row.setOpaque(true);
            boolean isCur = a.id.equals(cur);
            row.setBackground(isCur ? new Color(0x1E3A5F) : new Color(0x1E1E38));
            row.setLayout(new BorderLayout(8, 0));
            row.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
            row.setMaximumSize(new Dimension(1000, 62));
            row.setAlignmentX(CENTER_ALIGNMENT);

            JLabel n = new JLabel("<html><body style='color:#E6EDF6;font-size:14px'>" + a.name
                    + (isCur ? "　·　当前" : "") + "<br><span style='color:#6E7A8E;font-size:11px'>" + a.id
                    + "</span></body></html>");
            row.add(n, BorderLayout.CENTER);
            JPanel acts = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 8, 0));
            acts.setOpaque(false);

            if (isCur) {
                JButton here = Ui.roundButton("当前使用", new Color(0x2A2B40));
                here.setPreferredSize(new Dimension(92, 32));
                here.setEnabled(false);
                acts.add(here);
            } else {
                JButton sw = Ui.roundButton("切换", new Color(0x2E7BC4));
                sw.setPreferredSize(new Dimension(80, 32));
                sw.addActionListener(new ActionListener() {
                    public void actionPerformed(ActionEvent e) {
                        Accounts.switchTo(a.id);
                        ding("win_logon");
                        Main.showMenu();
                    }
                });
                acts.add(sw);
            }
            JButton del = Ui.roundButton("删除", new Color(0x7B2D2D));
            del.setPreferredSize(new Dimension(80, 32));
            del.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { delete(a); }
            });
            acts.add(del);
            row.add(acts, BorderLayout.EAST);
            list.add(row);
            list.add(Box.createVerticalStrut(8));
        }
        JLabel tip = new JLabel("<html><body style='color:#888899;font-size:12px'>"
                + "每个账号的五中币、仓库各算各的；导入是新增账号，不会覆盖本机账号；本机至少保留一个账号。</body></html>");
        tip.setAlignmentX(CENTER_ALIGNMENT);
        list.add(Box.createVerticalStrut(4));
        list.add(tip);
        list.revalidate();
        list.repaint();
    }

    private void createAccount() {
        JTextField name = new JTextField();
        Object[] msg = {"昵称（最多 12 字）", name};
        int r = JOptionPane.showConfirmDialog(this, msg, "新建账号", JOptionPane.OK_CANCEL_OPTION);
        if (r != JOptionPane.OK_OPTION) return;
        String n = name.getText().trim();
        if (n.length() == 0) { JOptionPane.showMessageDialog(this, "起个昵称"); return; }
        String id = Accounts.create(n, "");
        Store.setPref("wz_name", n.length() > 12 ? n.substring(0, 12) : n);
        Store.setPref("wz_welcome_done", "true");
        ding("win_logon");
        JOptionPane.showMessageDialog(this, "账号已创建并切换过去");
        Main.showMenu();
    }

    private void delete(final Accounts.Acc a) {
        List<Accounts.Acc> all = Accounts.list();
        if (all.size() <= 1) {
            // 唯一账号：允许清空，清完回到「先选一个账号」引导页
            int r0 = JOptionPane.showConfirmDialog(this,
                    "这是本机唯一的账号。\n删掉它，五中币、仓库、战绩、卡牌会一起清空，然后回到「先选一个账号」的引导页。\n\n确定要清空吗？",
                    "清空账号 · " + a.name, JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
            if (r0 != JOptionPane.OK_OPTION) return;
            Accounts.create("我的账号", "");
            Accounts.delete(a.id);
            try { Store.setPref("wz_name", ""); Store.setPref("wz_welcome_done", "false"); } catch (Throwable ignored) { }
            ding("win_shutdown");
            Main.showWelcome();
            return;
        }
        int r = JOptionPane.showConfirmDialog(this,
                "删除「" + a.name + "」？\n这个账号的五中币、仓库、昵称会一起删掉，找不回来。",
                "删除账号", JOptionPane.OK_CANCEL_OPTION);
        if (r != JOptionPane.OK_OPTION) return;
        boolean isCur = a.id.equals(Accounts.currentId());
        if (!Accounts.delete(a.id)) { ding("win_error"); JOptionPane.showMessageDialog(this, "至少要留一个账号"); return; }
        if (isCur) { ding("win_shutdown"); Main.showMenu(); } else refresh();
    }

    private void doExport() {
        Accounts.Acc a = Accounts.current();
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File("五中装备牌账号-" + a.name + ".zip"));
        fc.setFileFilter(new FileNameExtensionFilter("账号包 (*.zip)", "zip"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File f = fc.getSelectedFile();
        if (!f.getName().toLowerCase().endsWith(".zip")) f = new File(f.getAbsolutePath() + ".zip");
        try {
            AccSync.exportPlain(f);
            JOptionPane.showMessageDialog(this, "已导出：\n" + f.getAbsolutePath()
                    + "\n\n没有密码，换电脑时直接导入就能用。");
        } catch (Exception e) {
            ding("win_error");
            JOptionPane.showMessageDialog(this, "导出失败：" + e);
        }
    }

    private void doImport() {
        JFileChooser fc = new JFileChooser();
        fc.setFileFilter(new FileNameExtensionFilter("账号包 (*.zip)", "zip"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        final File f = fc.getSelectedFile();
        AccSync.Res res = AccSync.importZip(f, "");
        if (res.needPwd) {
            JPasswordField p1 = new JPasswordField();
            int r = JOptionPane.showConfirmDialog(this, p1,
                    "这是老版本的加密账号包，输入当时设的密码：", JOptionPane.OK_CANCEL_OPTION);
            if (r != JOptionPane.OK_OPTION) return;
            res = AccSync.importZip(f, new String(p1.getPassword()));
        }
        ding(res.ok ? "win_logon" : "win_error");
        JOptionPane.showMessageDialog(this, res.message, res.ok ? "导入成功" : "导入失败",
                res.ok ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.ERROR_MESSAGE);
        if (res.ok) { refresh(); Main.menuPanel.refresh(); }
    }
}
