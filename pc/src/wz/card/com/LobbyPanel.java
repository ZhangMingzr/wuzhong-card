package wz.card.com;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/**
 * 联机大厅（电脑版）——界面与手机 LobbyActivity 完全一致：
 * 首页四个入口（局域网建房 / 局域网加入 / 公网建房 / 公网加入），
 * 建房页（房间名、人数、模式、仓库开关），加入页（扫房间 / 填 IP / 填 6 位房间号），
 * 房间页（成员列表 + 开始对战）。局域网和公网共用一套报文。
 */
public class LobbyPanel extends JPanel implements Net.Listener {

    private static final Color BG = new Color(0x0F, 0x0F, 0x1A);
    private static final Color ROW = new Color(0x17, 0x18, 0x28);
    private static final Color ROW_HI = new Color(0x22, 0x24, 0x3A);
    private static final Color TEXT = new Color(0xEA, 0xF0, 0xFA);
    private static final Color SUB = new Color(0x8A, 0x94, 0xA6);
    private static final Color LINE = new Color(0x22, 0x24, 0x36);
    private static final Color GREEN = new Color(0x2F, 0xA3, 0x5A);
    private static final Color BLUE = new Color(0x2F, 0x7F, 0xBF);
    private static final Color ORANGE = new Color(0xE0, 0x7A, 0x1F);
    private static final Color PURPLE = new Color(0x7E, 0x5B, 0xC4);
    private static final Color ACC = new Color(0xE9, 0x45, 0x60);

    private static final String[] MODE_NAMES = {"经典", "极寒", "操场草坪", "排球场", "狂轰乱炸", "大秦", "河流战争",
            "三国", "四楼大会议室", "实验室"};

    /** 能联机的模式：大秦、三国、实验室是单机专属 */
    private static boolean onlineOk(int m) {
        return m != 5 && m != 7 && m != 9;
    }

    private Net net;
    private final JPanel content = new JPanel();
    private final JLabel statusLabel = new JLabel(" ");
    private final JLabel subTitle = new JLabel("局域网 / 公网 · 最多 6 人");

    private int myMax = 6;
    private int myMode = 0;
    private boolean noWare = false;
    private boolean cloud = false;
    private String view = "main";
    private JPanel topBar;
    private JScrollPane mainScroll;
    private FriendsPanel friendsPage;
    private Map<Integer, String> lastPeers = new LinkedHashMap<Integer, String>();
    private String lastCode = "";

    public LobbyPanel() {
        setBackground(BG);
        setLayout(new BorderLayout());

        // ===== 顶部（和手机同布局：‹ 返回 + 标题 + 副标题） =====
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.setBorder(BorderFactory.createEmptyBorder(12, 16, 8, 18));

        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.X_AXIS));

        JLabel back = new JLabel("‹", javax.swing.SwingConstants.CENTER);
        back.setFont(back.getFont().deriveFont(Font.PLAIN, 24f));
        back.setForeground(TEXT);
        back.setPreferredSize(new Dimension(26, 34));
        back.setMinimumSize(new Dimension(26, 34));
        back.setMaximumSize(new Dimension(26, 34));
        back.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        back.setAlignmentY(Component.CENTER_ALIGNMENT);
        back.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { onBack(); }
        });
        left.add(back);
        left.add(Box.createRigidArea(new Dimension(6, 0)));

        JPanel tcol = new JPanel();
        tcol.setOpaque(false);
        tcol.setAlignmentY(Component.CENTER_ALIGNMENT);
        tcol.setLayout(new BoxLayout(tcol, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("联机对战");
        title.setForeground(TEXT);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 19f));
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        subTitle.setForeground(SUB);
        subTitle.setFont(subTitle.getFont().deriveFont(12f));
        subTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        tcol.add(title);
        tcol.add(Box.createVerticalStrut(2));
        tcol.add(subTitle);
        left.add(tcol);
        top.add(left, BorderLayout.WEST);

        statusLabel.setForeground(SUB);
        statusLabel.setFont(statusLabel.getFont().deriveFont(12f));
        JPanel east = new JPanel();
        east.setOpaque(false);
        east.setLayout(new BoxLayout(east, BoxLayout.X_AXIS));
        JLabel friendBtn = new JLabel("好友");
        friendBtn.setForeground(TEXT);
        friendBtn.setFont(friendBtn.getFont().deriveFont(Font.BOLD, 12.5f));
        friendBtn.setOpaque(true);
        friendBtn.setBackground(new Color(0x22, 0x24, 0x3A));
        friendBtn.setBorder(BorderFactory.createEmptyBorder(6, 14, 6, 14));
        friendBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        friendBtn.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { showFriends(); }
        });
        east.add(friendBtn);
        east.add(Box.createRigidArea(new Dimension(12, 0)));
        east.add(statusLabel);
        top.add(east, BorderLayout.EAST);
        topBar = top;
        add(top, BorderLayout.NORTH);

        content.setOpaque(false);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBorder(BorderFactory.createEmptyBorder(6, 16, 18, 16));
        JScrollPane sc = new JScrollPane(content);
        sc.setBorder(null);
        sc.setOpaque(false);
        sc.getViewport().setOpaque(false);
        sc.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        Ui.darkScroll(sc);
        mainScroll = sc;
        add(sc, BorderLayout.CENTER);

        showMain();
    }

    // ===================== 通用小件 =====================
    private static JLabel text(String s, float size, Color c, boolean bold) {
        JLabel l = new JLabel(s);
        l.setForeground(c);
        l.setFont(l.getFont().deriveFont(bold ? Font.BOLD : Font.PLAIN, size));
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    private static Component gap(int h) { return Box.createRigidArea(new Dimension(0, h)); }

    /** 圆点：和手机 entryRow 的彩色图标一个意思 */
    private static JComponent dot(final Color c) {
        JComponent p = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 46));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 16, 16);
                g2.setColor(c);
                int s = 12;
                g2.fillOval((getWidth() - s) / 2, (getHeight() - s) / 2, s, s);
                g2.dispose();
            }
        };
        p.setPreferredSize(new Dimension(36, 36));
        p.setMinimumSize(new Dimension(36, 36));
        p.setMaximumSize(new Dimension(36, 36));
        return p;
    }

    /** 入口行：卡片 + 圆点 + 主标题/副标题 + › */
    private JComponent entryRow(Color tone, final String title, final String sub, final Runnable onClick) {
        final JPanel row = new JPanel(new BorderLayout(12, 0)) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getBackground());
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
                g2.setColor(LINE);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
                g2.dispose();
            }
        };
        row.setOpaque(false);
        row.setBackground(ROW);
        row.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 14));
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 62));
        row.setPreferredSize(new Dimension(100, 62));
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        row.add(dot(tone), BorderLayout.WEST);

        JPanel mid = new JPanel();
        mid.setOpaque(false);
        mid.setLayout(new BoxLayout(mid, BoxLayout.Y_AXIS));
        JLabel t = new JLabel(title);
        t.setForeground(TEXT);
        t.setFont(t.getFont().deriveFont(Font.BOLD, 15f));
        t.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel s2 = new JLabel(sub);
        s2.setForeground(SUB);
        s2.setFont(s2.getFont().deriveFont(11.5f));
        s2.setAlignmentX(Component.LEFT_ALIGNMENT);
        mid.add(t);
        mid.add(Box.createRigidArea(new Dimension(0, 2)));
        mid.add(s2);
        row.add(mid, BorderLayout.CENTER);

        JLabel arrow = new JLabel("›");
        arrow.setForeground(new Color(0x5A, 0x62, 0x76));
        arrow.setFont(arrow.getFont().deriveFont(Font.PLAIN, 20f));
        row.add(arrow, BorderLayout.EAST);

        row.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) { row.setBackground(ROW_HI); row.repaint(); }
            @Override public void mouseExited(MouseEvent e) { row.setBackground(ROW); row.repaint(); }
            @Override public void mouseClicked(MouseEvent e) { onClick.run(); }
        });
        return row;
    }

    private JComponent field(String label, JTextField tf) {
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setAlignmentX(Component.LEFT_ALIGNMENT);
        box.add(text(label, 12.5f, SUB, false));
        box.add(gap(4));
        tf.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        tf.setPreferredSize(new Dimension(260, 34));
        tf.setBackground(new Color(0x12, 0x13, 0x20));
        tf.setForeground(TEXT);
        tf.setCaretColor(TEXT);
        tf.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(LINE), BorderFactory.createEmptyBorder(4, 8, 4, 8)));
        tf.setAlignmentX(Component.LEFT_ALIGNMENT);
        box.add(tf);
        box.add(gap(10));
        return box;
    }

    private static void widen(JComponent c) {
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height == 0 ? 40 : c.getPreferredSize().height));
    }

    private static void switchView(JPanel c) {
        c.revalidate();
        c.repaint();
    }

    // ===================== 首页 =====================
    // ===================== 好友页 =====================
    private void showFriends() {
        view = "friends";
        if (friendsPage == null) {
            class H implements FriendsPanel.Hook, FriendsPanel.BackHook {
                public void invite(Friends.F f) { inviteFriend(f); }
                public void join(String codeIn) { joinCloudByCode(codeIn); }
                public void back() { hideFriends(); showMain(); }
            }
            friendsPage = new FriendsPanel(new H());
            add(friendsPage, BorderLayout.CENTER);
        }
        if (topBar != null) topBar.setVisible(false);
        if (mainScroll != null) mainScroll.setVisible(false);
        friendsPage.setVisible(true);
        friendsPage.rebuild();
        revalidate();
        repaint();
    }

    private void hideFriends() {
        if (friendsPage != null) friendsPage.setVisible(false);
        if (topBar != null) topBar.setVisible(true);
        if (mainScroll != null) mainScroll.setVisible(true);
        revalidate();
        repaint();
    }

    /** 好友点「加入房间」 */
    public void joinCloudByCode(String code) {
        if (code == null || code.trim().length() == 0) return;
        hideFriends();
        cloud = true;
        joinCloud(code);
    }

    /** 把好友拉进我现在这个公网房 */
    void inviteFriend(Friends.F f) {
        if (net == null || !net.isCloud() || net.roomCode() == null || net.roomCode().length() == 0) {
            Ui.message(this, "还没开房", "先把「公网建房」开起来，再把房间号发给好友；开好房后这里就能一键拉人。", "好");
            return;
        }
        PeerBus.get().sendInvite(f.id, net.roomCode(), myMode);
        Main.toast("已邀请 " + (f.name == null || f.name.length() == 0 ? f.id : f.name)
                + " 进房间 " + net.roomCode());
    }

    private void showMain() {
        view = "main";
        hideFriends();
        content.removeAll();
        subTitle.setText("局域网 / 公网 · 最多 6 人");

        JLabel tip = new JLabel("局域网：要连同一个 WiFi；公网：不用同一 WiFi，建房后把 6 位房间号发给同学");
        tip.setForeground(SUB);
        tip.setFont(tip.getFont().deriveFont(11.5f));
        tip.setAlignmentX(Component.LEFT_ALIGNMENT);
        tip.setBorder(BorderFactory.createEmptyBorder(0, 2, 12, 2));
        content.add(tip);

        content.add(entryRow(GREEN, "局域网建房", "同一个 WiFi，自动广播房间", new Runnable() {
            public void run() { cloud = false; showHostCreate(); }
        }));
        content.add(gap(10));
        content.add(entryRow(BLUE, "局域网加入", "搜索附近房间直接进", new Runnable() {
            public void run() { cloud = false; showJoinLan(); }
        }));
        content.add(gap(10));
        content.add(entryRow(ORANGE, "公网建房", "最多 6 人，生成 6 位房间号", new Runnable() {
            public void run() { cloud = true; showHostCreate(); }
        }));
        content.add(gap(10));
        content.add(entryRow(PURPLE, "公网加入", "输入房间号，跨网络也能进", new Runnable() {
            public void run() { cloud = true; showJoinCloud(); }
        }));
        switchView(content);
    }

    private void onBack() {
        if ("friends".equals(view)) {
            hideFriends();
            showMain();
            return;
        }
        if ("main".equals(view)) {
            leave();
            Main.showMenu();
        } else {
            if (!"room".equals(view)) leave();
            showMain();
        }
    }

    // ===================== 建房 =====================
    private void showHostCreate() {
        view = "create";
        content.removeAll();
        subTitle.setText(cloud ? "公网建房 · 生成 6 位房间号" : "局域网建房 · 同一个 WiFi");

        final JTextField nameIn = new JTextField(meName() + "的房间");
        content.add(field("房间名：", nameIn));

        // 人数
        final JButton numBtn = Ui.roundButton("人数：" + myMax + " 人", new Color(0x24, 0x26, 0x3C));
        numBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        numBtn.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                myMax = myMax >= 6 ? 2 : myMax + 1;
                numBtn.setText("人数：" + myMax + " 人");
            }
        });
        widen(numBtn);
        content.add(numBtn);
        content.add(gap(10));

        // 模式
        final JButton modeBtn = Ui.roundButton("模式：" + modeName(myMode), new Color(0x24, 0x26, 0x3C));
        modeBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        modeBtn.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                int next = myMode;
                for (int i = 0; i < MODE_NAMES.length; i++) {
                    next = (next + 1) % MODE_NAMES.length;
                    if (onlineOk(next)) break;   // 大秦/三国/实验室是单机专属，跳过
                }
                myMode = next;
                modeBtn.setText("模式：" + modeName(myMode));
            }
        });
        widen(modeBtn);
        content.add(modeBtn);
        content.add(gap(10));

        // 仓库
        final JButton wareBtn = Ui.roundButton("仓库：" + (noWare ? "禁用" : "允许"), new Color(0x24, 0x26, 0x3C));
        wareBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        wareBtn.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                noWare = !noWare;
                wareBtn.setText("仓库：" + (noWare ? "禁用" : "允许"));
            }
        });
        widen(wareBtn);
        content.add(wareBtn);
        content.add(gap(16));

        JButton ok = Ui.roundButton(cloud ? "开公网房间" : "开局域网房间", cloud ? ORANGE : GREEN);
        ok.setAlignmentX(Component.LEFT_ALIGNMENT);
        ok.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                startHost(nameIn.getText());
            }
        });
        widen(ok);
        content.add(ok);

        if (!cloud) {
            content.add(gap(14));
            content.add(text("本机局域网地址：" + Net.localIp(), 12f, SUB, false));
            content.add(text("手机联机界面填这个 IP，或者点「扫描房间」也能扫到。", 11.5f, SUB, false));
        }
        switchView(content);
    }

    private static String modeName(int m) {
        return (m >= 0 && m < MODE_NAMES.length) ? MODE_NAMES[m] : ("模式" + m);
    }

    private void startHost(String roomName) {
        leave();
        myMode = 0;
        try {
            if (cloud) {
                net = Net.startCloudHost(meName(), meAvatar(), this);
                statusLabel.setText("正在连接公网…");
                lastCode = net.roomCode();
                showRoom(lastCode);
            } else {
                net = Net.startHost(meName(), meAvatar(), this);
                lastCode = "";
                showRoom("");
                statusLabel.setText("房间已开好，等同学进来");
            }
        } catch (Exception ex) {
            Ui.message(this, "开房失败", "端口 " + Net.PORT + " 被占用了（可能已经开着一个房间，或者别的软件占了）。\n"
                    + "把上一个房间关掉再试。\n\n" + ex.getMessage(), "知道了");
            showMain();
        }
    }

    // ===================== 局域网加入 =====================
    private void showJoinLan() {
        view = "joinlan";
        content.removeAll();
        subTitle.setText("局域网加入 · 同一个 WiFi");

        final JButton scan = Ui.roundButton("扫描附近的房间", BLUE);
        scan.setAlignmentX(Component.LEFT_ALIGNMENT);
        final JPanel found = new JPanel();
        found.setOpaque(false);
        found.setLayout(new BoxLayout(found, BoxLayout.Y_AXIS));
        found.setAlignmentX(Component.LEFT_ALIGNMENT);
        scan.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                scan.setEnabled(false);
                scan.setText("扫描中…");
                found.removeAll();
                found.add(text("正在扫，大概两秒…", 12f, SUB, false));
                switchView(found);
                new Thread(new Runnable() {
                    public void run() {
                        final List<String> res = Net.discover(1600);
                        SwingUtilities.invokeLater(new Runnable() {
                            public void run() {
                                scan.setEnabled(true);
                                scan.setText("扫描附近的房间");
                                fillFound(found, res);
                            }
                        });
                    }
                }).start();
            }
        });
        widen(scan);
        content.add(scan);
        content.add(gap(12));

        final JTextField ip = new JTextField("192.168.1.");
        content.add(field("或者直接填房主的 IP：", ip));
        JButton join = Ui.roundButton("进这个房间", new Color(0x22, 0x8B, 0x4A));
        join.setAlignmentX(Component.LEFT_ALIGNMENT);
        join.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { joinLan(ip.getText()); }
        });
        widen(join);
        content.add(join);
        content.add(gap(14));
        content.add(text("扫到的房间：", 12f, SUB, false));
        found.add(text("还没扫描", 12f, SUB, false));
        content.add(found);
        switchView(content);
    }

    private void fillFound(JPanel box, List<String> res) {
        box.removeAll();
        if (res == null || res.isEmpty()) {
            box.add(text("没扫到（房主可能还没开房，或被路由器拦了广播；直接填 IP 也行）", 12f, SUB, false));
        } else {
            for (final String line : res) {
                String[] parts = line.split("\\|");
                final String ip = parts.length > 0 ? parts[0] : "";
                String who = parts.length > 1 ? parts[1] : "玩家";
                String cnt = parts.length > 2 ? parts[2] : "1";
                final JPanel row = new JPanel(new BorderLayout(10, 0));
                row.setBackground(ROW);
                row.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
                row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
                row.setAlignmentX(Component.LEFT_ALIGNMENT);
                row.add(text(ip + "  ·  房主 " + who + "  ·  " + cnt + " 人", 13f, TEXT, false), BorderLayout.CENTER);
                JButton b = Ui.roundButton("进去", GREEN);
                b.addActionListener(new ActionListener() {
                    public void actionPerformed(ActionEvent e) { joinLan(ip); }
                });
                row.add(b, BorderLayout.EAST);
                box.add(row);
                box.add(gap(6));
            }
        }
        switchView(box);
    }

    private void joinLan(String ipIn) {
        final String ip = ipIn == null ? "" : ipIn.trim();
        if (ip.isEmpty() || ip.endsWith(".")) {
            Ui.message(this, "填个地址", "填房主那边显示的地址，例如 192.168.1.8\n或者先点「扫描附近的房间」。", "好");
            return;
        }
        leave();
        statusLabel.setText("正在连 " + ip + " …");
        try {
            net = Net.join(ip, meName(), meAvatar(), this);
            showRoom("");
            int n = lastPeers.size();
            statusLabel.setText(n > 1 ? ("已进房间：" + n + " 个人") : "已连上，等房主开始");
        } catch (Exception ex) {
            statusLabel.setText(" ");
            Ui.message(this, "连不上", "没连上 " + ip + ":" + Net.PORT + "\n"
                    + "① 两台设备是否在同一个 WiFi ② 房主是否已经开了房间\n"
                    + "③ 房主电脑的防火墙可能挡住了 Java（第一次运行要点「允许访问」）\n\n" + ex.getMessage(), "知道了");
        }
    }

    // ===================== 公网加入 =====================
    private void showJoinCloud() {
        view = "joincloud";
        content.removeAll();
        subTitle.setText("公网加入 · 输入 6 位房间号");

        final JTextField code = new JTextField("");
        code.setFont(code.getFont().deriveFont(Font.BOLD, 18f));
        content.add(field("房间号（6 位，字母数字）：", code));
        JButton go = Ui.roundButton("进这个房间", PURPLE);
        go.setAlignmentX(Component.LEFT_ALIGNMENT);
        go.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { joinCloud(code.getText()); }
        });
        widen(go);
        content.add(go);
        content.add(gap(14));
        content.add(text("跨网络也能进：房主在「公网建房」里拿到 6 位号，发给你就行。", 11.5f, SUB, false));
        content.add(text("第一次连公网要等两三秒，连上后会自动进房间。", 11.5f, SUB, false));
        switchView(content);
    }

    private void joinCloud(String codeIn) {
        String code = codeIn == null ? "" : codeIn.trim().toUpperCase();
        if (code.length() < 4) {
            Ui.message(this, "房间号不对", "房间号是 6 位字母数字，比如 7K3M9Q。\n找房主再要一次。", "好");
            return;
        }
        leave();
        net = Net.connectCloud(code, meName(), meAvatar(), this);
        lastCode = code;
        statusLabel.setText("正在连公网房间 " + code + " …");
        showRoom(code);
    }

    // ===================== 房间页 =====================
    private final JPanel memberBox = new JPanel();

    private void showRoom(final String code) {
        view = "room";
        content.removeAll();
        subTitle.setText(cloud ? "公网房间 · 跨网络" : "局域网房间 · 同一个 WiFi");

        memberBox.setOpaque(false);
        memberBox.setLayout(new BoxLayout(memberBox, BoxLayout.Y_AXIS));
        memberBox.setAlignmentX(Component.LEFT_ALIGNMENT);

        if (cloud) {
            JPanel codeCard = new JPanel();
            codeCard.setBackground(new Color(0x1A, 0x1B, 0x2C));
            codeCard.setLayout(new BoxLayout(codeCard, BoxLayout.Y_AXIS));
            codeCard.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
            codeCard.setAlignmentX(Component.LEFT_ALIGNMENT);
            codeCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 96));
            JLabel cl = new JLabel("房间号");
            cl.setForeground(SUB);
            cl.setFont(cl.getFont().deriveFont(11.5f));
            cl.setAlignmentX(Component.LEFT_ALIGNMENT);
            JLabel cc = new JLabel(code == null || code.isEmpty() ? "…" : code);
            cc.setForeground(new Color(0xFFCE6C));
            cc.setFont(cc.getFont().deriveFont(Font.BOLD, 30f));
            cc.setAlignmentX(Component.LEFT_ALIGNMENT);
            JLabel ct = new JLabel("把这个号发给同学，他们在「公网加入」里输进去就能进来");
            ct.setForeground(SUB);
            ct.setFont(ct.getFont().deriveFont(11.5f));
            ct.setAlignmentX(Component.LEFT_ALIGNMENT);
            codeCard.add(cl);
            codeCard.add(cc);
            codeCard.add(ct);
            content.add(codeCard);
            content.add(gap(12));
        } else {
            content.add(text("房主地址：" + Net.localIp() + "   手机在「局域网加入」里扫一下或填这个地址", 12.5f, SUB, false));
            content.add(gap(12));
        }

        content.add(text("房间里的人", 13f, TEXT, true));
        content.add(gap(8));
        content.add(memberBox);
        refreshMembers(null);
        content.add(gap(14));

        JButton start = Ui.roundButton("开始对战", ACC);
        start.setAlignmentX(Component.LEFT_ALIGNMENT);
        start.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { hostStart(); }
        });
        widen(start);
        if ("room".equals(view) && net != null && net.isHost()) content.add(start);

        JButton leaveBtn = Ui.roundButton("退出房间", new Color(0x24, 0x26, 0x3C));
        leaveBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        leaveBtn.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { leave(); showMain(); }
        });
        content.add(gap(8));
        widen(leaveBtn);
        content.add(leaveBtn);
        switchView(content);
    }

    private void hostStart() {
        if (net == null || !net.isHost()) return;
        if (!onlineOk(myMode)) {
            Ui.message(this, "这个模式联不了机", modeName(myMode) + "是单机专属，换经典 / 极寒 / 操场 / 排球场 / 狂轰乱炸 / 河流 / 大会议室再开房。", "知道了");
            return;
        }
        net.startGame(myMode);
        Main.showOnlineGame(net, 0, net.rosterStr(), myMode);
    }

    private void leave() {
        if (net != null) { net.stop(); net = null; }
        lastPeers = new LinkedHashMap<Integer, String>();
        PeerBus.get().setState(1, "", 0);
    }

    private String meName() {
        String name = Store.pref("wz_name", "");
        if (name == null || name.trim().isEmpty()) {
            try {
                Accounts.Acc a = Accounts.current();
                if (a != null && a.name != null && a.name.trim().length() > 0) return a.name.trim();
            } catch (Throwable ignored) { }
            return "玩家";
        }
        return name.trim();
    }

    private String meAvatar() {
        return Store.pref("wz_avatar", "😀");
    }

    // ===================== 回调 =====================
    public void onPeers(Map<Integer, String> peers) {
        lastPeers = peers == null ? new LinkedHashMap<Integer, String>() : peers;
        if ("room".equals(view)) {
            refreshMembers(lastPeers);
            if (net != null && net.isHost()) {
                int n = lastPeers.size();
                statusLabel.setText(n <= 1 ? "还差人，至少两个人才能打"
                        : ("房间里 " + n + " 个人，可以开始了（最多 " + myMax + " 人）"));
            }
        }
    }

    private void refreshMembers(Map<Integer, String> peers) {
        memberBox.removeAll();
        Map<Integer, String> m = peers == null ? lastPeers : peers;
        if (m == null || m.isEmpty()) {
            memberBox.add(text("还没有人进来", 12f, SUB, false));
        } else {
            for (Map.Entry<Integer, String> en : m.entrySet()) {
                JPanel row = new JPanel(new BorderLayout(10, 0));
                row.setBackground(ROW);
                row.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
                row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
                row.setAlignmentX(Component.LEFT_ALIGNMENT);
                boolean isHostRow = en.getKey() == 0;
                JLabel name = new JLabel((isHostRow ? "房主 · " : ("玩家" + en.getKey() + " · ")) + en.getValue());
                name.setForeground(isHostRow ? new Color(0xFFCE6C) : TEXT);
                name.setFont(name.getFont().deriveFont(13f));
                row.add(name, BorderLayout.CENTER);
                memberBox.add(row);
                memberBox.add(gap(6));
            }
        }
        switchView(memberBox);
    }

    public void onStart(final int mySlot, final String rosterStr, final int modeIn) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() { Main.showOnlineGame(net, mySlot, rosterStr, modeIn); }
        });
    }

    public void onMsg(int fromSlot, org.json.JSONObject d) {
        // 大厅阶段的对局消息忽略
    }

    public void onClosed(String reason) {
        if (reason == null || reason.isEmpty()) return;
        statusLabel.setText(reason);
        if ("room".equals(view)) {
            Ui.message(this, "断开了", reason + "\n重新开一个房间，或者重新连一次。", "知道了");
        }
    }

    public void onCloudReady(String code, boolean host, int mySlot, int modeIn, String rosterStr) {
        myMode = modeIn;
        lastCode = code;
        PeerBus.get().setState(2, code, modeIn);   // 好友列表里显示「在 XXXXXX 号房」
        final int n = Net.parseRosterMap(rosterStr).size();
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                statusLabel.setText(host ? "公网房间已开好，等同学进来" : "已进公网房间");
                if ("room".equals(view)) showRoom(lastCode);
            }
        });
    }
}
