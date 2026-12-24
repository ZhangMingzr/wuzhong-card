package wz.card.com;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingConstants;

/**
 * 训练场（调试面板）。
 * 按钮、输入框全部自绘：深色底 + 白字，不吃系统 Look&Feel 的默认白底，避免出现「白框看不到字」。
 */
public class TrainingDialog {
    private final Game game;
    private final GameEngine engine;
    private final Runnable onChange;
    /** 面板上次滚到哪：改完血量/加完标签重建时接着看，不弹回最顶 */
    private int scrollY = 0;
    private JScrollPane scroll;

    TrainingDialog(Game game, GameEngine engine, Runnable onChange) {
        this.game = game;
        this.engine = engine;
        this.onChange = onChange;
    }

    /** 重建面板：先记住当前滚动位置，新面板起来再放回去 */
    private void reopen(JDialog old) {
        if (scroll != null) scrollY = scroll.getVerticalScrollBar().getValue();
        if (old != null) old.dispose();
        open(null);
    }

    void open(Component parent) {
        final JDialog dlg = new JDialog(Main.frame, "训练场（调试模式）", true);
        JPanel root = new JPanel();
        root.setBackground(new Color(0x0F0F1A));
        root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
        root.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 12, 10, 12));

        for (int idx = 0; idx < game.players.size(); idx++) {
            final Player p = game.players.get(idx);
            JPanel row = new JPanel();
            row.setBackground(new Color(0x25254A));
            row.setLayout(new BoxLayout(row, BoxLayout.Y_AXIS));
            row.setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 10, 8, 10));
            row.setMaximumSize(new Dimension(860, 300));
            row.setAlignmentX(Component.CENTER_ALIGNMENT);

            StringBuilder tags = new StringBuilder();
            if (p.virus > 0) tags.append(" [新冠]");
            if (p.dot > 0) tags.append(" [红笔" + p.dotVal + "]");
            if (p.sleep) tags.append(" [睡眠]");
            if (p.immunoMagic > 0) tags.append(" [魔免" + p.immunoMagic + "]");
            if (p.dodgeCount > 0) tags.append(" [闪避" + p.dodgeCount + "]");
            if (p.controlled) tags.append(" [被控]");
            JLabel title = new JLabel((p.isAI ? "[AI] " : "[你] ") + p.name + (p.dead ? "（已死）" : "")
                    + "  HP" + p.hp + "/" + p.maxHp + "  手牌" + p.hand.size() + tags);
            title.setForeground(Color.WHITE);
            title.setFont(title.getFont().deriveFont(Font.BOLD, 13f));
            title.setAlignmentX(Component.LEFT_ALIGNMENT);
            row.add(title);

            JPanel hpRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
            hpRow.setOpaque(false);
            hpRow.setAlignmentX(Component.LEFT_ALIGNMENT);
            final JTextField hpIn = input(String.valueOf(p.hp));
            hpRow.add(label("血"));
            hpRow.add(hpIn);
            final JTextField mxIn = input(String.valueOf(p.maxHp));
            hpRow.add(label("上限"));
            hpRow.add(mxIn);

            // 输入即生效：回车或失去焦点就设血/设上限，不再单独点「设血/设上限」按钮
            final String[] hpCommitted = { hpIn.getText().trim() };
            Runnable applyHp = new Runnable() { public void run() {
                String t = hpIn.getText().trim();
                if (t.equals(hpCommitted[0])) return;   // 值没变就跳过，避免回车/失焦重复提交
                hpCommitted[0] = t;
                try { p.hp = Math.max(-99, Math.min(p.maxHp, Integer.parseInt(t))); } catch (Exception ignored) { }
                onChange.run(); reopen(dlg);
            }};
            hpIn.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { applyHp.run(); }});
            hpIn.addFocusListener(new java.awt.event.FocusAdapter() {
                public void focusLost(java.awt.event.FocusEvent e) { applyHp.run(); }
            });

            final String[] mxCommitted = { mxIn.getText().trim() };
            Runnable applyMx = new Runnable() { public void run() {
                String t = mxIn.getText().trim();
                if (t.equals(mxCommitted[0])) return;
                mxCommitted[0] = t;
                try {
                    int v = Integer.parseInt(t);
                    if (v >= 1) { p.maxHp = v; if (p.hp > p.maxHp) p.hp = p.maxHp; }
                } catch (Exception ignored) { }
                onChange.run(); reopen(dlg);
            }};
            mxIn.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { applyMx.run(); }});
            mxIn.addFocusListener(new java.awt.event.FocusAdapter() {
                public void focusLost(java.awt.event.FocusEvent e) { applyMx.run(); }
            });
            row.add(hpRow);

            JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 2));
            btns.setOpaque(false);
            btns.setAlignmentX(Component.LEFT_ALIGNMENT);
            JButton add = btn("加牌", 0x3B3B66);
            add.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { tzPick(dlg, p); }
            });
            btns.add(add);
            JButton del = btn("删牌", 0x3B3B66);
            del.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    if (!p.hand.isEmpty()) game.addDiscard(p.hand.remove(p.hand.size() - 1));
                    onChange.run(); reopen(dlg);
                }
            });
            btns.add(del);
            JButton tagsBtn = btn("标签", 0x6A4FA8);
            tagsBtn.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { openTags(dlg, p); }
            });
            btns.add(tagsBtn);
            JButton rename = btn("改名", 0x4A5A8A);
            rename.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    String n = askInput("改名字（当前：" + p.name + "）", p.name);
                    if (n == null) return;
                    n = n.trim();
                    if (n.isEmpty()) { Ui.toast(Main.frame, "名字不能空着"); return; }
                    if (n.length() > 12) n = n.substring(0, 12);
                    p.name = n;
                    onChange.run(); reopen(dlg);
                }
            });
            btns.add(rename);
            JButton killAll = btn("杀死", 0xC0392B);
            killAll.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    p.dead = true; p.hp = 0;
                    onChange.run(); reopen(dlg);
                }
            });
            btns.add(killAll);
            row.add(btns);
            root.add(row);
            root.add(Box.createVerticalStrut(8));
        }

        JPanel foot = new JPanel(new java.awt.BorderLayout(10, 0));
        foot.setBackground(new Color(0x0F0F1A));
        foot.setMaximumSize(new Dimension(860, 40));
        foot.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel tip = new JLabel("AI 仍按普通逻辑行动；改完点关闭回对局");
        tip.setForeground(new Color(0x888888));
        foot.add(tip, java.awt.BorderLayout.WEST);
        JButton close = btn("关闭", 0xE9822D);
        close.setForeground(new Color(0x221000));
        close.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { dlg.dispose(); }
        });
        JPanel closeWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        closeWrap.setOpaque(false);
        closeWrap.add(close);
        foot.add(closeWrap, java.awt.BorderLayout.EAST);
        root.add(foot);

        JScrollPane sp = new JScrollPane(root);
        darkScroll(sp, new Color(0x0F0F1A));
        sp.setPreferredSize(new Dimension(880, 480));
        dlg.setContentPane(sp);
        dlg.pack();
        dlg.setLocationRelativeTo(Main.frame);
        scroll = sp;
        // 上次滚到哪就还停在哪
        sp.getViewport().setViewPosition(new java.awt.Point(0, scrollY));
        dlg.setVisible(true);
    }

    // ===== 标签面板（和安卓 2.3.7x 一致：21 项、回合可填、已激活可改可删） =====
    private static final String[] TAGS = {
            "新冠", "红笔", "睡觉", "被控", "滑飞", "免魔",
            "口罩防魔", "无敌", "闪避", "免控", "复活", "伪装",
            "雪人", "保暖", "集火", "滑倒", "屁", "防御+",
            "永久防御+", "伤害+", "伤害×2", "死亡"
    };

    private boolean tagOn(Player p, String tag) {
        if (tag.equals("新冠")) return p.virus > 0;
        if (tag.equals("红笔")) return p.dot > 0;
        if (tag.equals("睡觉")) return p.sleep;
        if (tag.equals("被控")) return p.controlled;
        if (tag.equals("滑飞")) return p.curseSlideLeft > 0;
        if (tag.equals("免魔")) return p.immunoMagic > 0;
        if (tag.equals("口罩防魔")) return p.maskMagic > 0;
        if (tag.equals("无敌")) return p.roundInvincible;
        if (tag.equals("闪避")) return p.dodgeCount > 0;
        if (tag.equals("免控")) return p.immuneControl;
        if (tag.equals("复活")) return p.deathsave;
        if (tag.equals("伪装")) return p.spyLeft > 0;
        if (tag.equals("雪人")) return p.snowmanLeft > 0;
        if (tag.equals("保暖")) return p.coldGuardLeft > 0;
        if (tag.equals("集火")) return p.hateTurnsLeft > 0;
        if (tag.equals("滑倒")) return p.slipLeft > 0;
        if (tag.equals("屁")) return p.reflectAllMagic > 0;
        if (tag.equals("防御+")) return p.physBlock > 0;
        if (tag.equals("永久防御+")) return p.permPhysBlock > 0;
        if (tag.equals("伤害+")) return p.bonusDmg > 0 || p.flatDmg > 0;
        if (tag.equals("伤害×2")) return p.dmgX2;
        if (tag.equals("死亡")) return p.dead;
        return false;
    }

    private String tagLabel(Player p, String tag) {
        if (tag.equals("被控") && p.controlled) return "被控" + Math.max(1, p.ctrlStacks);
        if (tag.equals("红笔") && p.dot > 0) return "红笔" + p.dot;
        if (tag.equals("滑飞") && p.curseSlideLeft > 0) return "滑飞" + p.curseSlideLeft;
        if (tag.equals("免魔") && p.immunoMagic > 0) return "免魔" + p.immunoMagic;
        if (tag.equals("口罩防魔") && p.maskMagic > 0) return "口罩" + p.maskMagic;
        if (tag.equals("伪装") && p.spyLeft > 0) return "伪装" + p.spyLeft;
        if (tag.equals("雪人") && p.snowmanLeft > 0) return "雪人" + p.snowmanLeft;
        if (tag.equals("保暖") && p.coldGuardLeft > 0) return "保暖" + p.coldGuardLeft;
        if (tag.equals("集火") && p.hateTurnsLeft > 0) return "集火" + p.hateTurnsLeft;
        if (tag.equals("防御+") && p.physBlock > 0) return "防御+" + p.physBlock;
        if (tag.equals("永久防御+") && p.permPhysBlock > 0) return "永久防御+" + p.permPhysBlock;
        if (tag.equals("伤害+")) {
            int v = p.bonusDmg + p.flatDmg;
            if (v > 0) return "伤害+" + v;
        }
        return tag;
    }

    private boolean tagHasTurns(String tag) {
        return tag.equals("红笔") || tag.equals("被控") || tag.equals("滑飞")
                || tag.equals("免魔") || tag.equals("口罩防魔") || tag.equals("伪装")
                || tag.equals("雪人") || tag.equals("保暖") || tag.equals("集火")
                || tag.equals("屁") || tag.equals("防御+") || tag.equals("永久防御+")
                || tag.equals("伤害+");
    }

    private String tagUnit(String tag) {
        if (tag.equals("防御+") || tag.equals("永久防御+")) return "防御值";
        if (tag.equals("伤害+")) return "伤害值";
        if (tag.equals("口罩防魔")) return "剩余次数";
        return "剩余回合";
    }

    private int tagTurns(Player p, String tag) {
        if (tag.equals("红笔")) return Math.max(1, p.dot);
        if (tag.equals("被控")) return Math.max(1, p.ctrlStacks);
        if (tag.equals("滑飞")) return Math.max(1, p.curseSlideLeft);
        if (tag.equals("免魔")) return Math.max(1, p.immunoMagic);
        if (tag.equals("口罩防魔")) return Math.max(1, p.maskMagic);
        if (tag.equals("伪装")) return Math.max(1, p.spyLeft);
        if (tag.equals("雪人")) return Math.max(1, p.snowmanLeft);
        if (tag.equals("保暖")) return Math.max(1, p.coldGuardLeft);
        if (tag.equals("集火")) return Math.max(1, p.hateTurnsLeft);
        if (tag.equals("屁")) return Math.max(1, p.reflectAllMagic);
        if (tag.equals("防御+")) return Math.max(1, p.physBlock);
        if (tag.equals("永久防御+")) return Math.max(1, p.permPhysBlock);
        if (tag.equals("伤害+")) return Math.max(1, p.bonusDmg + p.flatDmg);
        return 1;
    }

    private void setTurns(Player p, String tag, int v) {
        if (tag.equals("红笔")) {
            if (v <= 0) { p.dot = 0; p.dotVal = 0; } else { p.dot = v; p.dotVal = 1; }
            return;
        }
        if (tag.equals("被控")) {
            if (v <= 0) { p.controlled = false; p.ctrlStacks = 0; }
            else { p.controlled = true; p.ctrlStacks = v; p.controlSkipped = false; }
            return;
        }
        if (tag.equals("滑飞")) { p.curseSlideLeft = v; return; }
        if (tag.equals("免魔")) { p.immunoMagic = v; return; }
        if (tag.equals("口罩防魔")) { p.maskMagic = v; return; }
        if (tag.equals("伪装")) { p.spyLeft = v; return; }
        if (tag.equals("雪人")) { p.snowmanLeft = v; return; }
        if (tag.equals("保暖")) { p.coldGuardLeft = v; return; }
        if (tag.equals("集火")) {
            if (p.hateTarget == null) {
                for (Player o : game.players) if (o != p && !o.dead) { p.hateTarget = o; break; }
            }
            p.hateTurnsLeft = v;
            return;
        }
        if (tag.equals("屁")) { p.reflectAllMagic = v; return; }
        if (tag.equals("防御+")) { p.physBlock = v; return; }
        if (tag.equals("永久防御+")) { p.permPhysBlock = v; return; }
        if (tag.equals("伤害+")) { p.bonusDmg = v; p.flatDmg = 0; return; }
    }

    private void toggleTag(Player p, String tag, int turns) {
        if (tag.equals("新冠")) { p.virus = p.virus > 0 ? 0 : 1; return; }
        if (tag.equals("红笔")) {
            if (p.dot > 0) { p.dot = 0; p.dotVal = 0; } else { p.dot = turns; p.dotVal = 1; }
            return;
        }
        if (tag.equals("睡觉")) { p.sleep = !p.sleep; return; }
        if (tag.equals("被控")) {
            if (p.controlled) { p.controlled = false; p.ctrlStacks = 0; p.controlSkipped = false; }
            else { p.controlled = true; p.ctrlStacks = turns; p.controlSkipped = false; }
            return;
        }
        if (tag.equals("滑飞")) { p.curseSlideLeft = p.curseSlideLeft > 0 ? 0 : turns; return; }
        if (tag.equals("免魔")) { p.immunoMagic = p.immunoMagic > 0 ? 0 : turns; return; }
        if (tag.equals("口罩防魔")) { p.maskMagic = p.maskMagic > 0 ? 0 : 3; return; }
        if (tag.equals("无敌")) { p.roundInvincible = !p.roundInvincible; return; }
        if (tag.equals("闪避")) { p.dodgeCount = p.dodgeCount > 0 ? 0 : 1; return; }
        if (tag.equals("免控")) { p.immuneControl = !p.immuneControl; return; }
        if (tag.equals("复活")) { p.deathsave = !p.deathsave; return; }
        if (tag.equals("伪装")) { p.spyLeft = p.spyLeft > 0 ? 0 : turns; return; }
        if (tag.equals("雪人")) { p.snowmanLeft = p.snowmanLeft > 0 ? 0 : turns; return; }
        if (tag.equals("保暖")) { p.coldGuardLeft = p.coldGuardLeft > 0 ? 0 : turns; return; }
        if (tag.equals("集火")) {
            if (p.hateTurnsLeft > 0) { p.hateTurnsLeft = 0; p.hateTarget = null; }
            else {
                for (Player o : game.players) if (o != p && !o.dead) { p.hateTarget = o; break; }
                p.hateTurnsLeft = turns;
            }
            return;
        }
        if (tag.equals("滑倒")) { p.slipLeft = p.slipLeft > 0 ? 0 : 1; return; }
        if (tag.equals("屁")) { p.reflectAllMagic = p.reflectAllMagic > 0 ? 0 : turns; return; }
        if (tag.equals("防御+")) { p.physBlock = p.physBlock > 0 ? 0 : turns; return; }
        if (tag.equals("永久防御+")) { p.permPhysBlock = p.permPhysBlock > 0 ? 0 : turns; return; }
        if (tag.equals("伤害+")) {
            if (p.bonusDmg > 0 || p.flatDmg > 0) { p.bonusDmg = 0; p.flatDmg = 0; }
            else { p.bonusDmg = turns; }
            return;
        }
        if (tag.equals("伤害×2")) { p.dmgX2 = !p.dmgX2; return; }
        if (tag.equals("死亡")) {
            if (p.dead) { p.dead = false; p.hp = Math.max(1, p.maxHp); }
            else { p.dead = true; p.hp = 0; }
        }
    }

    private void clearAllTags(Player p) {
        p.virus = 0; p.dot = 0; p.dotVal = 0; p.sleep = false;
        p.immunoMagic = 0; p.headphoneMagic = 0; p.maskMagic = 0; p.reflectAllMagic = 0;
        p.roundInvincible = false; p.dodgeCount = 0; p.immuneControl = false; p.deathsave = false;
        p.controlled = false; p.ctrlStacks = 0; p.curseSlideLeft = 0; p.slipLeft = 0;
        p.spyLeft = 0; p.snowmanLeft = 0; p.coldGuardLeft = 0;
        p.physBlock = 0; p.permPhysBlock = 0; p.bonusDmg = 0; p.flatDmg = 0; p.dmgX2 = false;
        p.hateTurnsLeft = 0; p.hateTarget = null;
    }

    private void openTags(final JDialog owner, final Player p) {
        final JDialog dlg = new JDialog(Main.frame, "给 " + p.name + " 加/清标签", true);
        final JPanel page = new JPanel(new java.awt.BorderLayout(0, 6));
        page.setBackground(new Color(0x15152A));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 8));
        top.setBackground(new Color(0x15152A));
        top.add(label("回合数"));
        final JTextField turnsIn = input("3");
        turnsIn.setPreferredSize(new Dimension(48, 28));
        top.add(turnsIn);
        JLabel hint = new JLabel("被控 / 红笔 / 滑飞 / 免魔 / 伪装 / 雪人 / 保暖 / 集火 / 屁 按这个数");
        hint.setForeground(new Color(0x9AA7B4));
        top.add(hint);
        page.add(top, java.awt.BorderLayout.NORTH);

        final JPanel grid = new JPanel(new java.awt.GridLayout(0, 4, 5, 5));
        grid.setBackground(new Color(0x15152A));
        grid.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 12, 6, 12));

        final JPanel active = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 5));
        active.setBackground(new Color(0x15152A));
        JLabel actLab = new JLabel("已激活 · 点名字改数值，点 × 删掉");
        actLab.setForeground(new Color(0x7A8798));
        actLab.setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 12, 0, 12));

        JPanel center = new JPanel();
        center.setBackground(new Color(0x15152A));
        center.setLayout(new BoxLayout(center, BoxLayout.Y_AXIS));
        center.add(grid);
        center.add(actLab);
        center.add(active);
        JScrollPane sp = new JScrollPane(center);
        darkScroll(sp, new Color(0x15152A));
        page.add(sp, java.awt.BorderLayout.CENTER);

        final Runnable[] rb = new Runnable[1];
        rb[0] = new Runnable() {
            public void run() {
                // 重建前先记下滚到哪，重建完放回去，加完一个标签别弹回最顶
                final int keepY = sp.getVerticalScrollBar().getValue();
                grid.removeAll();
                int turns = 3;
                try { turns = Math.max(1, Integer.parseInt(turnsIn.getText().trim())); } catch (Exception ignored) { }
                final int t = turns;
                for (final String tag : TAGS) {
                    boolean on = tagOn(p, tag);
                    JButton b = btn(tagLabel(p, tag), on ? 0x2E7BC4 : 0x394456);
                    b.setPreferredSize(new Dimension(150, 32));
                    b.addActionListener(new ActionListener() {
                        public void actionPerformed(ActionEvent e) {
                            int tt = 3;
                            try { tt = Math.max(1, Integer.parseInt(turnsIn.getText().trim())); } catch (Exception ignored) { }
                            toggleTag(p, tag, tt);
                            rb[0].run();
                            onChange.run();
                        }
                    });
                    grid.add(b);
                }

                active.removeAll();
                boolean any = false;
                for (final String tag : TAGS) {
                    if (!tagOn(p, tag)) continue;
                    any = true;
                    JButton nm = btn(tagLabel(p, tag), 0x2E7BC4);
                    nm.setPreferredSize(new Dimension(Math.max(64, 18 + tagLabel(p, tag).length() * 14), 30));
                    nm.addActionListener(new ActionListener() {
                        public void actionPerformed(ActionEvent e) { editTurns(dlg, p, tag, rb[0]); }
                    });
                    JButton del = btn("×", 0x24446A);
                    del.setPreferredSize(new Dimension(34, 30));
                    del.addActionListener(new ActionListener() {
                        public void actionPerformed(ActionEvent e) {
                            toggleTag(p, tag, 1);
                            rb[0].run();
                            onChange.run();
                        }
                    });
                    active.add(nm);
                    active.add(del);
                }
                if (!any) {
                    JLabel none = new JLabel("（现在没有任何标签，点上面的格子加）");
                    none.setForeground(new Color(0x6A7686));
                    active.add(none);
                }
                active.revalidate();
                active.repaint();
                grid.revalidate();
                grid.repaint();
                javax.swing.SwingUtilities.invokeLater(new Runnable() {
                    public void run() {
                        if (keepY > 0) sp.getVerticalScrollBar().setValue(keepY);
                    }
                });
            }
        };
        rb[0].run();

        JPanel foot = new JPanel(new java.awt.BorderLayout(10, 0));
        foot.setBackground(new Color(0x15152A));
        foot.setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 12, 12, 12));
        JButton allClear = btn("全清", 0x4A5568);
        allClear.setPreferredSize(new Dimension(88, 34));
        allClear.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                clearAllTags(p);
                rb[0].run();
                onChange.run();
            }
        });
        JButton done = btn("完成", 0xE9822D);
        done.setForeground(new Color(0x221000));
        done.setPreferredSize(new Dimension(96, 34));
        done.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { dlg.dispose(); reopen(owner); }
        });
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        left.setOpaque(false);
        left.add(allClear);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        right.setOpaque(false);
        right.add(done);
        foot.add(left, java.awt.BorderLayout.WEST);
        foot.add(right, java.awt.BorderLayout.EAST);
        page.add(foot, java.awt.BorderLayout.SOUTH);

        dlg.setContentPane(page);
        dlg.setSize(520, 560);
        dlg.setLocationRelativeTo(Main.frame);
        dlg.setVisible(true);
    }

    /** 简单输入框：取消返回 null */
    private String askInput(String title, String init) {
        Object r = javax.swing.JOptionPane.showInputDialog(Main.frame, title, "输入",
                javax.swing.JOptionPane.PLAIN_MESSAGE, null, null, init);
        return r == null ? null : String.valueOf(r);
    }

    /** 已激活标签：改剩余回合 / 防御值 / 伤害值 */
    private void editTurns(final JDialog owner, final Player p, final String tag, final Runnable after) {
        if (!tagHasTurns(tag)) {
            Ui.toast(Main.frame, tag + " 只有开/关，没有回合数；要清就点 ×");
            return;
        }
        String now = tag.equals("防御+") ? "现在防御 +" + tagTurns(p, tag)
                : tag.equals("永久防御+") ? "现在永久防御 +" + tagTurns(p, tag)
                : tag.equals("伤害+") ? "现在伤害 +" + tagTurns(p, tag)
                : "现在剩 " + tagTurns(p, tag);
        String v = askInput("「" + tag + "」" + now + "，填新" + tagUnit(tag)
                + "（0 ~ 99，填 0 就是去掉）", String.valueOf(tagTurns(p, tag)));
        if (v == null) return;
        int val;
        try { val = Integer.parseInt(v.trim()); } catch (Exception e) { Ui.toast(Main.frame, "要填数字"); return; }
        if (val < 0 || val > 99) { Ui.toast(Main.frame, "填 0 到 99"); return; }
        setTurns(p, tag, val);
        after.run();
        onChange.run();
    }

    private void tzPick(final JDialog owner, final Player target) {
        final JDialog dlg = new JDialog(Main.frame, "选牌加给 " + target.name + "（点贴图加牌）", true);
        final JLabel count = new JLabel("当前手牌 " + target.hand.size() + " / " + Game.HAND_LIMIT);
        count.setForeground(new Color(0x9AA7B4));
        count.setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 12, 2, 12));
        JPanel grid = new JPanel(new java.awt.GridLayout(0, 6, 4, 4));
        grid.setBackground(new Color(0x15152A));
        java.util.List<CardDef> allDefs = new java.util.ArrayList<CardDef>();
        for (CardDef d : CardLibrary.ALL) if (d != null) allDefs.add(d);
        allDefs.addAll(Mods.activeDefs());   // 实验室自己画的牌也能加进手牌试效果
        for (final CardDef d : allDefs) {
            if (d == null) continue;
            JPanel cell = new JPanel();
            cell.setBackground(new Color(0x25254A));
            cell.setLayout(new BoxLayout(cell, BoxLayout.Y_AXIS));
            cell.add(new JLabel(Assets.cardIcon(d.id, 56, 72)));
            JLabel nm = new JLabel(d.name);
            nm.setForeground(Color.WHITE);
            nm.setFont(nm.getFont().deriveFont(10f));
            nm.setAlignmentX(Component.CENTER_ALIGNMENT);
            cell.add(nm);
            cell.addMouseListener(new MouseAdapter() {
                public void mouseClicked(MouseEvent e) {
                    if (target.hand.size() >= Game.HAND_LIMIT) return;
                    target.hand.add(d);
                    count.setText("当前手牌 " + target.hand.size() + " / " + Game.HAND_LIMIT);
                    onChange.run();
                }
            });
            grid.add(cell);
        }
        JScrollPane sp = new JScrollPane(grid);
        darkScroll(sp, new Color(0x15152A));
        sp.setPreferredSize(new Dimension(680, 430));

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 8));
        foot.setBackground(new Color(0x15152A));
        final JButton done = btn("完成", 0xE9822D);
        done.setForeground(new Color(0x221000));
        done.setPreferredSize(new Dimension(96, 34));
        done.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { dlg.dispose(); reopen(owner); }
        });
        foot.add(done);

        JPanel page = new JPanel(new java.awt.BorderLayout(0, 4));
        page.setBackground(new Color(0x15152A));
        page.add(count, java.awt.BorderLayout.NORTH);
        page.add(sp, java.awt.BorderLayout.CENTER);
        page.add(foot, java.awt.BorderLayout.SOUTH);
        dlg.setContentPane(page);
        dlg.pack();
        dlg.setLocationRelativeTo(Main.frame);
        dlg.setVisible(true);
    }

    /** 深色滚动条：细滑块 + 深色轨道，不出现系统白色滚动条。 */
    private void darkScroll(JScrollPane sp, Color bg) {
        sp.setBorder(null);
        sp.getViewport().setBackground(bg);
        sp.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        javax.swing.JScrollBar bar = sp.getVerticalScrollBar();
        bar.setUnitIncrement(18);
        bar.setUI(new DarkBar());
        bar.setPreferredSize(new Dimension(8, 0));
        bar.setBackground(bg);
    }

    private static class DarkBar extends javax.swing.plaf.basic.BasicScrollBarUI {
        protected void configureScrollBarColors() {
            thumbColor = new Color(0x3B3B66);
            trackColor = new Color(0x15152A);
        }
        protected JButton createDecreaseButton(int o) { return zero(); }
        protected JButton createIncreaseButton(int o) { return zero(); }
        private JButton zero() {
            JButton b = new JButton();
            b.setPreferredSize(new Dimension(0, 0));
            b.setMinimumSize(new Dimension(0, 0));
            b.setMaximumSize(new Dimension(0, 0));
            return b;
        }
        protected void paintTrack(Graphics g, javax.swing.JComponent c, java.awt.Rectangle r) {
            g.setColor(trackColor);
            g.fillRect(r.x, r.y, r.width, r.height);
        }
        protected void paintThumb(Graphics g, javax.swing.JComponent c, java.awt.Rectangle r) {
            if (r.isEmpty() || !scrollbar.isEnabled()) return;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(thumbColor);
            g2.fillRoundRect(r.x + 1, r.y + 2, Math.max(4, r.width - 2), Math.max(10, r.height - 4), 8, 8);
            g2.dispose();
        }
    }

    private JLabel label(String text) {
        JLabel l = new JLabel(text);
        l.setForeground(new Color(0xC9C9E0));
        return l;
    }

    /** 深色输入框：底 0x15152A、白字、细边框，不跟着系统主题变白底。 */
    private JTextField input(String value) {
        final JTextField f = new JTextField(value) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(0x15152A));
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
                g2.setColor(new Color(0x6B6BAB));
                g2.setStroke(new BasicStroke(1f));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        f.setOpaque(false);
        f.setForeground(Color.WHITE);
        f.setCaretColor(Color.WHITE);
        f.setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 8, 4, 8));
        f.setFont(f.getFont().deriveFont(13f));
        f.setPreferredSize(new Dimension(64, 28));
        f.setHorizontalAlignment(SwingConstants.CENTER);
        return f;
    }

    /** 自绘圆角按钮：底色/白字固定，不受系统 Look&Feel 影响。 */
    private JButton btn(String text, int rgb) {
        return new FlatButton(text, new Color(rgb));
    }

    private static class FlatButton extends JButton {
        private final Color base;
        private boolean hover, down;

        FlatButton(String text, Color base) {
            super(text);
            this.base = base;
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setForeground(Color.WHITE);
            setFont(getFont().deriveFont(Font.BOLD, 12.5f));
            setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
            java.awt.FontMetrics fm = getFontMetrics(getFont());
            int w = Math.max(64, fm.stringWidth(text) + 26);
            setPreferredSize(new Dimension(w, 28));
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
            Color c = down ? base.darker() : (hover ? base.brighter() : base);
            g2.setColor(c);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            g2.setColor(new Color(255, 255, 255, 60));
            g2.setStroke(new BasicStroke(1f));
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            g2.setFont(getFont());
            g2.setColor(getForeground());
            java.awt.FontMetrics fm = g2.getFontMetrics();
            String t = getText();
            g2.drawString(t, (getWidth() - fm.stringWidth(t)) / 2,
                    (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
            g2.dispose();
        }
    }

    private JButton toggleBtn(String text, final Runnable r) {
        JButton b = btn(text, 0x555577);
        b.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                r.run();
                onChange.run();
            }
        });
        return b;
    }
}
