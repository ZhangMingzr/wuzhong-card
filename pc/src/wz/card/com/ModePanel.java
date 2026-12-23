package wz.card.com;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

/** 玩法模式选择。 */
public class ModePanel extends JPanel {

    ModePanel() {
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
        JLabel title = new JLabel("玩法模式");
        title.setForeground(Color.WHITE);
        title.setFont(title.getFont().deriveFont(18f));
        top.add(Box.createHorizontalStrut(40));
        top.add(title);
        add(top, BorderLayout.NORTH);

        JPanel list = new JPanel();
        list.setOpaque(false);
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 24, 16, 24));

        int cur = parseInt(Store.pref("wz_mode", "0"));
        list.add(card(0, "经典模式", "原版规则：正常发牌、正常出牌，没有极寒效果", cur == 0));
        list.add(card(1, "极寒模式",
                "开局2回合后随机冻住2张手牌（不能出不能防）；连续3回合主动出牌会被冻僵；"
                + "任意牌可捏成雪球，砸1物理伤害，连砸3次变雪人；雪人不能攻击防御、受物理伤害×2，3回合后融化；"
                + "钟表/竹节人/发射器/木弓/广播/硬盘/U盘/农夫三拳/空水瓶被冻坏，出了没效果；"
                + "百岁山冻成冰改为主动攻击2物理伤害，铲车直接滑飞；睡觉会着凉感染新冠；"
                + "10回合后每回合-1血，棉手套、校服、口罩可免疫。", cur == 1));
        list.add(card(2, "操场草坪",
                "战场是学校绿色的足球场，所有卡牌都能正常使用。"
                + "按「回合」算：所有人各行动一次算1回合（我出完牌→他出完牌→再轮到我，这一圈=1回合）。"
                + "第3、6、9…回合刮大风：随机一个人的随机2张手牌被吹飞进弃牌堆；"
                + "第5、10、15…回合一个足球飞过来：随机砸一个人，-1真伤，不可防御、不吃护盾，战场贴出足球牌；"
                + "第15回合这类大风和足球同时来。", cur == 2));

        list.add(card(3, "排球场",
                "战场是排球场地，所有卡牌都能正常使用。"
                + "按「回合」算：所有人各行动一次算1回合。"
                + "第3、6、9…回合排球飞过来：随机砸一个人，-1真伤，不可防御，战场贴出排球牌；"
                + "第6、12、18…回合随机指派一人去捡球，被强制控制一回合（不能出牌也不能防御），"
                + "正好赶上被集火就很危险。", cur == 3));

        list.add(card(4, "狂轰乱炸",
                "本局禁用仓库，牌库只有木凳子、铁架子、掉色垫子、长在桌子上的凳子四种。"
                + "每人 50 血，手牌上限 25，低于 10 自动补满 25。"
                + "第10回合起「彻底疯狂」：全员解控、不能防御、手牌补满 100，"
                + "桌凳与铁架子变成 3 物理攻击、垫子变成 2 魔法攻击，不再走原来的效果。", cur == 4));

        list.add(card(5, "大秦模式（停止维护）",
                "固定六人单机局：你（10/15 血）+ 农民军，对面钢金甲、火烈鸟，中间秦军 50 血，"
                + "匈奴 5 血打完撤退 3 回合再满血回来。牌库只发 12 张大秦专属牌，仓库只用大秦专属仓库。"
                + "秦军会抓人修长城，秦军死后进楚汉阶段（农民军变项羽、你转防守）。"
                + "本模式是安卓版口径，只在单机生效，不能联机。", cur == 5));

        list.add(card(6, "河流战争",
                "每个人待在自己的小岛上，中间隔着一条河。"
                + "近战攻击牌扔不过河：打出去没伤害，直接掉水里沉掉；只有远程牌能直接打到人。"
                + "木弓、发射器可以「架在岸边」，架上之后近战牌顺着它就能射过河。"
                + "鲸博鱼能骑着过河、哭泣的鲸鱼能掉水里撞人、韩家1.2屁能崩到别人岛上；"
                + "遥控器之外的控制牌、U盘/硬盘这一局没用，钓竿尺改成甩进河里钓鱼摸牌。", cur == 6));

        list.add(card(7, "三国模式",
                "队友之间不互打，专打对面阵营。专属牌只在本模式出现（如八卦阵：免疫伤害并反打 2 物理）。"
                + "水墨国风主菜单、古战场底图。四人与AI混战，谁活到最后谁赢。", cur == 7));

        list.add(card(8, "四楼大会议室",
                "战场是四楼大会议室：闷热环境牌、抹布、水盆、马桶、椅子这些清洁系列牌上桌，"
                + "抹布能擦走上桌的效果，闷热牌每张只生效一次。", cur == 8));

        list.add(card(9, "实验室（自定义玩法）",
                "自带玩法参数的自定义局：人数、血量、手牌上限、开局发牌、牌库来源、"
                + "突然死亡回合与掉血量、AI 难度、全场伤害加成、开局物防、每回合多摸牌，"
                + "还能禁掉纯防御、控制、回血、真伤牌。PC 端这一版先按「全部普通牌 + 无模组」跑。", cur == 9));

        // 实验室里打开开关的自定义模式，在这里也各占一张卡
        Mods.Mode curCustom = Mods.currentMode(null);
        for (final Mods.Mode cm : Mods.visibleModes()) {
            boolean sel = cur == 9 && curCustom != null && cm.id.equals(curCustom.id);
            JPanel cc = card(9, cm.name + "（自定义玩法）",
                    cm.players + " 人  每人 " + cm.hp + " 血  手牌上限 " + cm.handCap
                    + "  开局 " + cm.startHand + " 张  " + (cm.packOnly ? "只用整合包" : "全部普通牌")
                    + (cm.drainEvery > 0 ? "  每" + cm.drainEvery + "回合全场-" + cm.drainHp : "")
                    + (cm.suddenRound > 0 ? "  第" + cm.suddenRound + "回合起每回合-" + cm.suddenHp : "")
                    + "；想改规则就去实验室「我的模式」。", sel);
            cc.addMouseListener(new java.awt.event.MouseAdapter() {
                public void mouseClicked(java.awt.event.MouseEvent e) {
                    Mods.setCurrentMode(cm);
                    Store.setPref("wz_mode", "9");
                    Main.showMenu();
                }
            });
            list.add(cc);
        }

        JLabel tip = new JLabel("选好模式后，回主菜单点「开始对战」就是这套规则");
        tip.setForeground(new Color(0x888899));
        tip.setFont(tip.getFont().deriveFont(12f));
        tip.setAlignmentX(CENTER_ALIGNMENT);
        list.add(tip);

        JScrollPane sp = new JScrollPane(list);
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        sp.setBorder(null);
        add(sp, BorderLayout.CENTER);
    }

    private static int parseInt(String s) {
        try { return Integer.parseInt(s); } catch (Exception e) { return 0; }
    }

    /** 三国：点模式时先挑阵营（蜀/魏/吴），存进设置，开局建队按这个走 */
    private void pickMode(final int mode) {
        if (mode == 7) {
            String cur = Store.pref("wz_sg_team", "shu");
            String[] opts = {"蜀（10 血，上限 15）", "魏（15 血满血）", "吴（10 血，上限 15）"};
            int idx = "wei".equals(cur) ? 1 : ("wu".equals(cur) ? 2 : 0);
            Object sel = javax.swing.JOptionPane.showInputDialog(this,
                    "三国模式：你要带哪一方？\n队友和对手会按阵营自动配齐。",
                    "选阵营", javax.swing.JOptionPane.QUESTION_MESSAGE, null, opts, opts[idx]);
            if (sel == null) return;   // 取消就不换模式
            String v = sel.toString();
            Store.setPref("wz_sg_team", v.startsWith("魏") ? "wei" : (v.startsWith("吴") ? "wu" : "shu"));
        }
        Store.setPref("wz_mode", String.valueOf(mode));
    }

    private JPanel card(final int mode, String name, String desc, boolean selected) {
        JPanel c = new JPanel();
        c.setBackground(selected ? new Color(0x1E3A5F) : new Color(0x1E1E38));
        c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS));
        c.setBorder(javax.swing.BorderFactory.createEmptyBorder(12, 14, 12, 14));
        c.setMaximumSize(new Dimension(900, 400));
        c.setAlignmentX(CENTER_ALIGNMENT);

        JPanel head = new JPanel();
        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.X_AXIS));
        JLabel nm = new JLabel(name);
        nm.setForeground(Color.WHITE);
        nm.setFont(nm.getFont().deriveFont(16f));
        head.add(nm);
        head.add(Box.createHorizontalGlue());
        JLabel st = new JLabel(selected ? "✔ 已选" : "选择");
        st.setForeground(selected ? new Color(0x7BD88F) : new Color(0xFFD60A));
        head.add(st);
        c.add(head);

        JLabel de = new JLabel("<html><body style='font-size:12px;color:#BFC0D0'>"
                + desc.replaceAll("；", "；<br>") + "</body></html>");
        de.setAlignmentX(LEFT_ALIGNMENT);
        c.add(Box.createVerticalStrut(6));
        c.add(de);

        c.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent e) {
                pickMode(mode);
                JDialog d = (JDialog) javax.swing.SwingUtilities.getWindowAncestor(ModePanel.this);
                Main.showMenu();
            }
        });
        // 整卡可点：同时放一个透明按钮兜底
        JButton pick = new JButton();
        pick.setOpaque(false);
        pick.setContentAreaFilled(false);
        pick.setBorderPainted(false);
        pick.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                pickMode(mode);
                Main.showMenu();
            }
        });
        c.add(pick);
        javax.swing.Box.createVerticalStrut(8);
        return c;
    }
}
