package wz.card.com;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;

/**
 * 好友页（电脑版）：加好友、看在线状态、邀请进房、处理申请、最近一起玩。
 */
public class FriendsPanel extends JPanel implements PeerBus.Listener {

    public interface Hook {
        /** 把好友拉进我现在的房间 */
        void invite(Friends.F f);

        /** 加入对方的房间 */
        void join(String code);
    }

    private static final Color BG = new Color(0x0F, 0x0F, 0x1A);
    private static final Color ROW = new Color(0x17, 0x18, 0x28);
    private static final Color TEXT = new Color(0xEA, 0xF0, 0xFA);
    private static final Color SUB = new Color(0x8A, 0x94, 0xA6);
    private static final Color LINE = new Color(0x22, 0x24, 0x36);
    private static final Color GREEN = new Color(0x3D, 0xC1, 0x6E);
    private static final Color BLUE = new Color(0x4A, 0x9B, 0xE0);
    private static final Color ORANGE = new Color(0xE0, 0x7A, 0x1F);
    private static final Color GREY = new Color(0x5A, 0x60, 0x72);
    private static final Color ACC = new Color(0xE9, 0x45, 0x60);

    private final Hook hook;
    private final JPanel col = new JPanel();
    private final JTextField idBox = new JTextField();
    private final JLabel connLabel = new JLabel("连接中…");

    public FriendsPanel(Hook h) {
        this.hook = h;
        setBackground(BG);
        setLayout(new BorderLayout());

        // ===== 顶栏 =====
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.setBorder(BorderFactory.createEmptyBorder(12, 16, 8, 18));
        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.X_AXIS));
        JLabel back = new JLabel("‹", SwingConstants.CENTER);
        back.setFont(back.getFont().deriveFont(Font.PLAIN, 24f));
        back.setForeground(TEXT);
        back.setPreferredSize(new Dimension(26, 34));
        back.setMinimumSize(new Dimension(26, 34));
        back.setMaximumSize(new Dimension(26, 34));
        back.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        back.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) { if (hook != null) hookInviteBack(); }
        });
        left.add(back);
        left.add(Box.createRigidArea(new Dimension(6, 0)));
        JPanel tc = new JPanel();
        tc.setOpaque(false);
        tc.setLayout(new BoxLayout(tc, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("好友");
        title.setForeground(TEXT);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 19f));
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        String me = Accounts.currentId();
        JLabel myId = new JLabel("我的 ID " + me + "  ·  点一下复制，发给对方就能加你");
        myId.setForeground(SUB);
        myId.setFont(myId.getFont().deriveFont(12f));
        myId.setAlignmentX(Component.LEFT_ALIGNMENT);
        myId.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        myId.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) { copy(Accounts.currentId()); }
        });
        tc.add(title);
        tc.add(Box.createVerticalStrut(2));
        tc.add(myId);
        left.add(tc);
        top.add(left, BorderLayout.WEST);
        connLabel.setForeground(SUB);
        connLabel.setFont(connLabel.getFont().deriveFont(12f));
        top.add(connLabel, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);

        col.setOpaque(false);
        col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));
        col.setBorder(BorderFactory.createEmptyBorder(4, 16, 18, 16));
        JScrollPane sc = new JScrollPane(col);
        sc.setBorder(null);
        sc.setOpaque(false);
        sc.getViewport().setOpaque(false);
        sc.getVerticalScrollBar().setUnitIncrement(20);
        add(sc, BorderLayout.CENTER);

        PeerBus.get().setPanel(this);
        rebuild();
    }

    private void hookInviteBack() {
        if (hook instanceof BackHook) ((BackHook) hook).back();
    }

    /** 想返回联机主页的页面实现它 */
    public interface BackHook {
        void back();
    }

    private void copy(String s) {
        try { Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(s), null); } catch (Throwable ignored) { }
        Main.toast("已复制账号 ID：" + s);
    }

    // ===== 列表重建 =====
    public void rebuild() {
        col.removeAll();

        // 加好友
        JPanel addRow = new JPanel(new BorderLayout(8, 0));
        addRow.setOpaque(false);
        addRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        addRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        idBox.setBackground(new Color(0x1B, 0x1D, 0x2C));
        idBox.setForeground(TEXT);
        idBox.setCaretColor(TEXT);
        idBox.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(LINE, 1), BorderFactory.createEmptyBorder(6, 10, 6, 10)));
        idBox.setToolTipText("对方的好友 ID，形如 PC-1A262533 或 WZ-C413E6");
        idBox.putClientProperty("hint", Boolean.TRUE);
        idBox.setText("输入对方的好友 ID 发申请");
        idBox.setForeground(SUB);
        idBox.addFocusListener(new FocusAdapter() {
            public void focusGained(FocusEvent e) {
                if (Boolean.TRUE.equals(idBox.getClientProperty("hint"))) {
                    idBox.setText("");
                    idBox.setForeground(TEXT);
                    idBox.putClientProperty("hint", Boolean.FALSE);
                }
            }
        });
        addRow.add(idBox, BorderLayout.CENTER);
        addRow.add(pill("发申请", ORANGE, new Runnable() {
            public void run() { doAdd(); }
        }), BorderLayout.EAST);
        col.add(addRow);
        col.add(Box.createVerticalStrut(12));

        // 申请
        List<Friends.F> reqs = Friends.reqs();
        if (!reqs.isEmpty()) {
            col.add(section("好友申请（" + reqs.size() + "）"));
            for (final Friends.F f : reqs) {
                col.add(row(f.name.length() > 0 ? f.name : f.id, f.id + "  想加你为好友", ORANGE,
                        new Btn("同意", GREEN, new Runnable() {
                            public void run() {
                                Friends.add(f.id, f.name);
                                Friends.removeReq(f.id);
                                PeerBus.get().sendAccept(f.id);
                                PeerBus.get().watch(f.id);
                                Main.toast("已同意 " + (f.name.length() > 0 ? f.name : f.id) + " 的好友申请");
                                rebuild();
                            }
                        }),
                        new Btn("忽略", GREY, new Runnable() {
                            public void run() {
                                Friends.removeReq(f.id);
                                rebuild();
                            }
                        })));
                col.add(Box.createVerticalStrut(6));
            }
            col.add(Box.createVerticalStrut(8));
        }

        // 好友
        List<Friends.F> fs = Friends.list();
        col.add(section("我的好友（" + fs.size() + "）"));
        if (fs.isEmpty()) {
            col.add(empty("还没有好友。把上面的 ID 发给朋友，或者让他加你。"));
        } else {
            for (final Friends.F f : fs) {
                final PeerBus.Pres p = PeerBus.get().presOf(f.id);
                String st;
                Color dot;
                if (p.state == 2) { st = "在 " + p.room + " 号房 · " + modeName(p.mode); dot = BLUE; }
                else if (p.state == 1) { st = "在线"; dot = GREEN; }
                else { st = "离线"; dot = GREY; }
                String sub = (f.note != null && f.note.length() > 0 ? f.note + "  ·  " : "") + f.id + "  ·  " + st;
                java.util.ArrayList<Btn> btns = new java.util.ArrayList<Btn>();
                if (p.state == 2 && p.room.length() > 0) {
                    btns.add(new Btn("加入房间", BLUE, new Runnable() {
                        public void run() { if (hook != null) hook.join(p.room); }
                    }));
                }
                btns.add(new Btn("拉进房间", ORANGE, new Runnable() {
                    public void run() { if (hook != null) hook.invite(f); }
                }));
                btns.add(new Btn("备注", GREY, new Runnable() {
                    public void run() {
                        String v = JOptionPane.showInputDialog(FriendsPanel.this, "给 " + f.name + " 写个备注：", f.note);
                        if (v != null) {
                            Friends.setNote(f.id, v.trim());
                            rebuild();
                        }
                    }
                }));
                btns.add(new Btn("删除", new Color(0x8E, 0x33, 0x3D), new Runnable() {
                    public void run() {
                        Friends.remove(f.id);
                        rebuild();
                    }
                }));
                col.add(row(f.name.length() > 0 ? f.name : f.id, sub, dot, btns.toArray(new Btn[0])));
                col.add(Box.createVerticalStrut(6));
            }
        }

        col.add(Box.createVerticalStrut(8));

        // 最近一起玩
        List<Friends.F> rc = Friends.recent();
        if (!rc.isEmpty()) {
            col.add(section("最近一起玩（" + rc.size() + "）"));
            for (final Friends.F f : rc) {
                col.add(row(f.name.length() > 0 ? f.name : f.id, f.id, GREY,
                        new Btn("加好友", ORANGE, new Runnable() {
                            public void run() {
                                PeerBus.get().sendRequest(f.id);
                                Main.toast("已向 " + (f.name.length() > 0 ? f.name : f.id) + " 发出好友申请");
                            }
                        })));
                col.add(Box.createVerticalStrut(6));
            }
        }

        col.add(Box.createVerticalGlue());
        col.revalidate();
        col.repaint();
        updateConn();
    }

    private void updateConn() {
        boolean ok = PeerBus.get().isConnected();
        connLabel.setText(ok ? "好友服务已连接" : "好友服务未连接（检查网络）");
        connLabel.setForeground(ok ? new Color(0x59, 0xA8, 0x7B) : new Color(0xC2, 0x6A, 0x6A));
    }

    private void doAdd() {
        if (Boolean.TRUE.equals(idBox.getClientProperty("hint"))) {
            Main.toast("先输入对方的好友 ID");
            return;
        }
        String id = idBox.getText() == null ? "" : idBox.getText().trim();
        if (id.length() < 3) {
            Main.toast("这个 ID 看着不对，形如 PC-1A262533 或 WZ-C413E6");
            return;
        }
        if (id.equalsIgnoreCase(Accounts.currentId())) {
            Main.toast("这是你自己的 ID");
            return;
        }
        if (Friends.isFriend(id)) {
            Main.toast("你们已经是好友了");
            return;
        }
        PeerBus.get().sendRequest(id);
        Main.toast("申请已发出，等对方同意");
        idBox.setText("输入对方的好友 ID 发申请");
        idBox.setForeground(SUB);
        idBox.putClientProperty("hint", Boolean.TRUE);
    }

    static String modeName(int m) {
        String[] n = {"经典", "极寒", "操场草坪", "排球场", "狂轰乱炸", "大秦", "河流战争"};
        return m >= 0 && m < n.length ? n[m] : "经典";
    }

    // ===== 组件 =====
    private JComponent section(String t) {
        JLabel l = new JLabel(t);
        l.setForeground(SUB);
        l.setFont(l.getFont().deriveFont(Font.BOLD, 12f));
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        l.setBorder(BorderFactory.createEmptyBorder(2, 0, 8, 0));
        return l;
    }

    private JComponent empty(String t) {
        JLabel l = new JLabel(t);
        l.setForeground(new Color(0x6A, 0x72, 0x84));
        l.setFont(l.getFont().deriveFont(12f));
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        l.setBorder(BorderFactory.createEmptyBorder(6, 2, 10, 0));
        return l;
    }

    static class Btn {
        String text;
        Color color;
        Runnable run;

        Btn(String t, Color c, Runnable r) {
            text = t;
            color = c;
            run = r;
        }
    }

    private JComponent pill(final String text, final Color color, final Runnable run) {
        final int w = Math.max(78, text.length() * 14 + 24);
        JComponent c = new JComponent() {
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(color);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
                g.setColor(Color.WHITE);
                g.setFont(getFont().deriveFont(Font.BOLD, 12f));
                java.awt.FontMetrics fm = g.getFontMetrics();
                g.drawString(text, (getWidth() - fm.stringWidth(text)) / 2,
                        (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
                g.dispose();
            }
        };
        c.setPreferredSize(new Dimension(w, 32));
        c.setMinimumSize(new Dimension(w, 32));
        c.setMaximumSize(new Dimension(w, 32));
        c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        c.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) { if (run != null) run.run(); }
        });
        return c;
    }

    /** 一行：状态点 + 名字 + 副标题 + 右侧若干小按钮 */
    private JComponent row(String title, String sub, Color dot, Btn... btns) {
        JPanel r = new JPanel(new BorderLayout(10, 0));
        r.setOpaque(true);
        r.setBackground(ROW);
        r.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(LINE, 1), BorderFactory.createEmptyBorder(9, 10, 9, 10)));
        r.setAlignmentX(Component.LEFT_ALIGNMENT);
        r.setMaximumSize(new Dimension(Integer.MAX_VALUE, 62));

        JComponent dotC = new JComponent() {
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(dot);
                g.fillOval(4, 4, 10, 10);
                g.dispose();
            }
        };
        dotC.setPreferredSize(new Dimension(18, 18));
        JPanel left = new JPanel(new BorderLayout());
        left.setOpaque(false);
        JPanel tc = new JPanel();
        tc.setOpaque(false);
        tc.setLayout(new BoxLayout(tc, BoxLayout.Y_AXIS));
        JLabel t1 = new JLabel(title);
        t1.setForeground(TEXT);
        t1.setFont(t1.getFont().deriveFont(Font.BOLD, 13f));
        t1.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel t2 = new JLabel(sub);
        t2.setForeground(SUB);
        t2.setFont(t2.getFont().deriveFont(11.5f));
        t2.setAlignmentX(Component.LEFT_ALIGNMENT);
        tc.add(t1);
        tc.add(Box.createVerticalStrut(2));
        tc.add(t2);
        left.add(dotC, BorderLayout.WEST);
        left.add(tc, BorderLayout.CENTER);
        r.add(left, BorderLayout.CENTER);

        if (btns.length > 0) {
            JPanel right = new JPanel();
            right.setOpaque(false);
            right.setLayout(new BoxLayout(right, BoxLayout.X_AXIS));
            for (Btn b : btns) {
                right.add(pill(b.text, b.color, b.run));
                right.add(Box.createHorizontalStrut(6));
            }
            r.add(right, BorderLayout.EAST);
        }
        return r;
    }

    // ===== PeerBus 回调 =====
    public void onPresence(String id, String name, int state, String room, int mode) { rebuild(); }

    public void onRequest(String id, String name) {
        Main.toast((name.length() > 0 ? name : id) + " 想加你为好友");
        rebuild();
    }

    public void onAccepted(String id, String name) {
        Main.toast((name.length() > 0 ? name : id) + " 通过了你的好友申请");
        rebuild();
    }

    public void onInvite(String id, String name, String code, int mode) {
        // 邀请弹窗由 Main 统一处理，这里只在页面上提示
        rebuild();
    }

    public void onConn(boolean ok) { updateConn(); }
}
