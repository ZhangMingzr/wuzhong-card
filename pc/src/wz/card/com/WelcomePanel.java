package wz.card.com;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;

/**
 * 第一次进来的账号引导页（对齐手机 WelcomeActivity）：
 * 左边是「先选一个账号」的说明，右边两张卡：注册新账号 / 登录已有账号。
 * 只在「没打过任何一局、也没设过名字」的干净机器上出现一次，之后不再拦。
 */
public class WelcomePanel extends JPanel implements MouseListener, MouseMotionListener {

    private static final Color BG = new Color(0x0B0C14);
    private static final Color TEXT = new Color(0xF2F6FF);
    private static final Color SUB = new Color(0x9AA2B4);
    private static final Color DIM = new Color(0x6C7186);
    private static final Color BLUE = new Color(0x2F7FD6);
    private static final Color CARD = new Color(0x14151F);

    private float s = 1f;
    private Rectangle regCard, loginCard, regBtn, loginBtn;
    private boolean hoverReg, hoverLogin;

    WelcomePanel() {
        setOpaque(true);
        setBackground(BG);
        addMouseListener(this);
        addMouseMotionListener(this);
        setCursor(java.awt.Cursor.getDefaultCursor());
    }

    // ===================== 什么时候拦 =====================

    /** 全新机器（没名字、没钱、没仓库、没战绩，也没记过已引导）才走引导页 */
    static boolean needWelcome() {
        if ("true".equals(Store.pref("wz_welcome_done", "false"))) return false;
        String nm = Store.pref("wz_name", "");
        boolean blankName = nm == null || nm.trim().length() == 0 || "我的账号".equals(nm.trim());
        boolean noMoney = false;
        try { noMoney = Store.coins() == 0; } catch (Throwable ignored) { noMoney = true; }
        boolean noWare = Store.pref("wz_warehouse", "").length() == 0
                && Store.pref("wz_warehouse_qin", "").length() == 0;
        boolean noGames = true;
        try { noGames = Stats.games() == 0; } catch (Throwable ignored) { }
        return blankName && noMoney && noWare && noGames;
    }

    private static void markDone() {
        Store.setPref("wz_welcome_done", "true");
    }

    // ===================== 绘制 =====================

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int w = getWidth(), h = getHeight();
        s = Math.min(w / 1080f, h / 680f);

        g2.setPaint(new GradientPaint(0, 0, new Color(0x0E1018), w, h, new Color(0x0A0B12)));
        g2.fillRect(0, 0, w, h);
        BufferedImage bg = Assets.image("/assets/menu_bg_classic.jpg");
        if (bg != null) {
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.16f));
            g2.drawImage(bg, 0, 0, w, h, null);
            g2.setComposite(AlphaComposite.SrcOver);
        }

        int pad = px(54);
        // ===== 顶部：校徽 + 名字 =====
        int logo = px(58), lx = pad, ly = px(34);
        BufferedImage icon = Assets.image("/assets/app_icon.png");
        if (icon != null) {
            java.awt.Shape old = g2.getClip();
            g2.setClip(new RoundRectangle2D.Float(lx, ly, logo, logo, px(14), px(14)));
            g2.drawImage(icon, lx, ly, logo, logo, null);
            g2.setClip(old);
            g2.setColor(new Color(0x4A4A6E));
            g2.setStroke(new BasicStroke(Math.max(1f, s)));
            g2.drawRoundRect(lx, ly, logo, logo, px(14), px(14));
        }
        int tx = lx + logo + px(16);
        g2.setColor(TEXT);
        g2.setFont(font(Font.BOLD, 30));
        g2.drawString("五中装备牌", tx, ly + px(34));
        g2.setColor(new Color(0x7F8AA0));
        g2.setFont(font(Font.PLAIN, 10));
        g2.drawString("W U Z H O N G   E Q U I P M E N T   C A R D S", tx + px(2), ly + px(51));
        g2.setColor(SUB);
        g2.setFont(font(Font.PLAIN, 12));
        g2.drawString("讷河五中 · 卡牌对战", tx + px(2), ly + px(70));

        // 右上：版本号胶囊
        String ver = "v" + Main.VERSION;
        g2.setFont(font(Font.PLAIN, 11));
        FontMetrics vf = g2.getFontMetrics();
        int vw = vf.stringWidth(ver) + px(22), vh = px(24);
        int vx = w - pad - vw, vy = px(38);
        g2.setColor(new Color(0x1A1B26));
        g2.fillRoundRect(vx, vy, vw, vh, vh, vh);
        g2.setColor(DIM);
        g2.drawString(ver, vx + px(11), vy + vh / 2 + px(4));

        // ===== 左列 =====
        int colX = pad;
        int y = py(196);
        g2.setColor(new Color(0xA0A8B8));
        g2.setFont(font(Font.PLAIN, 19));
        g2.drawString("第一次进来，", colX, y);

        y += py(54);
        g2.setColor(TEXT);
        g2.setFont(font(Font.BOLD, 44));
        g2.drawString("先选一个账号", colX, y);

        y += py(34);
        g2.setColor(SUB);
        g2.setFont(font(Font.PLAIN, 13));
        String[] lines = {
                "账号数据只保存在这台电脑里，",
                "不联网、不上传服务器。换电脑时，",
                "用导出的压缩包把数据搬过去。"
        };
        for (String ln : lines) {
            g2.drawString(ln, colX, y);
            y += py(21);
        }

        // 账号 ID 提示框
        y += py(10);
        String idTip = "账号 ID 形如 PC-C413E6，注册后自动生成";
        g2.setFont(font(Font.PLAIN, 11.5f));
        FontMetrics fm = g2.getFontMetrics();
        int bw = Math.min(px(392), fm.stringWidth(idTip) + px(24)), bh = py(31);
        g2.setColor(new Color(0x151623));
        g2.fillRoundRect(colX, y, bw, bh, px(8), px(8));
        g2.setColor(new Color(0x2E3048));
        g2.setStroke(new BasicStroke(Math.max(1f, s)));
        g2.drawRoundRect(colX, y, bw, bh, px(8), px(8));
        g2.setColor(new Color(0x8A93A8));
        g2.drawString(idTip, colX + px(12), y + bh / 2 + px(4));

        // 底部两步
        int sy = h - px(96);
        g2.setFont(font(Font.PLAIN, 12.5f));
        g2.setColor(SUB);
        g2.drawString("① 注册：取个昵称，30 秒开打", colX, sy);
        g2.drawString("② 登录：选本机账号接着玩", colX, sy + py(23));
        g2.setColor(new Color(0x5A6070));
        g2.setFont(font(Font.PLAIN, 10.5f));
        g2.drawString("账号数据只保存在本机 · 不上传服务器 · 换电脑用导出的压缩包搬过去",
                colX, h - px(22));

        // ===== 右列两张卡 =====
        int cx = w - pad - px(548), cw = px(548);
        int c1y = py(150), c1h = py(238);
        regCard = new Rectangle(cx, c1y, cw, c1h);
        int c2y = c1y + c1h + py(20), c2h = py(210);
        loginCard = new Rectangle(cx, c2y, cw, c2h);

        drawRegisterCard(g2, regCard);
        drawLoginCard(g2, loginCard);
        g2.dispose();
    }

    private void drawRegisterCard(Graphics2D g2, Rectangle r) {
        // 蓝色渐变卡
        g2.setPaint(new GradientPaint(r.x, r.y, new Color(0x2E7BC4), r.x + r.width, r.y + r.height,
                new Color(0x2463A8)));
        g2.fillRoundRect(r.x, r.y, r.width, r.height, px(16), px(16));
        g2.setColor(new Color(0x7FC0FF, true));
        g2.setColor(new Color(0x7FC0FF));
        g2.setStroke(new BasicStroke(Math.max(1f, s * 1.6f)));
        g2.drawRoundRect(r.x, r.y, r.width, r.height, px(16), px(16));

        // 圆形 + 号
        int d = px(46), ix = r.x + px(26), iy = r.y + px(22);
        g2.setColor(new Color(0xFFFFFF));
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.22f));
        g2.fillOval(ix, iy, d, d);
        g2.setComposite(AlphaComposite.SrcOver);
        g2.setColor(new Color(0xEAF4FF));
        g2.setStroke(new BasicStroke(Math.max(2f, s * 2.2f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.drawOval(ix, iy, d, d);
        int mx = ix + d / 2, my = iy + d / 2, arm = d / 5;
        g2.drawLine(mx - arm, my, mx + arm, my);
        g2.drawLine(mx, my - arm, mx, my + arm);

        g2.setColor(Color.WHITE);
        g2.setFont(font(Font.BOLD, 22));
        g2.drawString("注册新账号", ix + d + px(16), iy + px(26));
        g2.setColor(new Color(0xD6E8FF));
        g2.setFont(font(Font.PLAIN, 12.5f));
        g2.drawString("第一次玩？取个昵称就能开打。", ix + d + px(16), iy + px(46));

        // 推荐新玩家胶囊
        String tip = "推荐新玩家";
        g2.setFont(font(Font.PLAIN, 11));
        FontMetrics fm = g2.getFontMetrics();
        int tw = fm.stringWidth(tip) + px(20), th = py(22);
        int tx2 = ix + d + px(16), ty2 = iy + px(56);
        g2.setColor(new Color(0xFFFFFF));
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.18f));
        g2.fillRoundRect(tx2, ty2, tw, th, th, th);
        g2.setComposite(AlphaComposite.SrcOver);
        g2.setColor(new Color(0xEAF4FF));
        g2.drawString(tip, tx2 + px(10), ty2 + th / 2 + px(4));

        // 大按钮
        regBtn = new Rectangle(r.x + px(26), r.y + r.height - px(74), r.width - px(52), py(50));
        g2.setColor(new Color(0xFFFFFF));
        g2.fillRoundRect(regBtn.x, regBtn.y, regBtn.width, regBtn.height, regBtn.height, regBtn.height);
        g2.setColor(new Color(0x1B4E7A));
        g2.setFont(font(Font.BOLD, 17));
        String btxt = "创建账号 →";
        FontMetrics bf = g2.getFontMetrics();
        g2.drawString(btxt, regBtn.x + (regBtn.width - bf.stringWidth(btxt)) / 2,
                regBtn.y + regBtn.height / 2 + px(6));
    }

    private void drawLoginCard(Graphics2D g2, Rectangle r) {
        g2.setColor(CARD);
        g2.fillRoundRect(r.x, r.y, r.width, r.height, px(16), px(16));
        g2.setColor(hoverLogin ? new Color(0x4A4A6E) : new Color(0x33354A));
        g2.setStroke(new BasicStroke(Math.max(1f, s * 1.4f)));
        g2.drawRoundRect(r.x, r.y, r.width, r.height, px(16), px(16));

        int d = px(46), ix = r.x + px(26), iy = r.y + px(22);
        g2.setColor(new Color(0x242536));
        g2.fillOval(ix, iy, d, d);
        g2.setColor(new Color(0x9BB4D4));
        g2.setStroke(new BasicStroke(Math.max(2f, s * 2f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.drawOval(ix, iy, d, d);
        int mx = ix + d / 2, my = iy + d / 2, arm = d / 5;
        g2.drawLine(mx - arm, my, mx + arm, my);
        g2.drawLine(mx + arm - px(4), my, mx + arm, my);   // 箭头（保持简洁）
        g2.drawLine(mx + arm - px(5), my - px(5), mx + arm, my);
        g2.drawLine(mx + arm - px(5), my + px(5), mx + arm, my);

        g2.setColor(TEXT);
        g2.setFont(font(Font.BOLD, 22));
        g2.drawString("登录已有账号", ix + d + px(16), iy + px(26));
        g2.setColor(SUB);
        g2.setFont(font(Font.PLAIN, 12.5f));
        g2.drawString("选一个本机账号，接着玩。", ix + d + px(16), iy + px(46));

        List<Accounts.Acc> all = usableAccounts();
        g2.setFont(font(Font.PLAIN, 11.5f));
        String desc;
        if (all.isEmpty()) {
            desc = "本机还没有账号";
            g2.setColor(new Color(0x6C7186));
        } else {
            StringBuilder sb = new StringBuilder("本机有 " + all.size() + " 个账号：");
            for (int i = 0; i < all.size() && i < 3; i++) {
                if (i > 0) sb.append(" / ");
                sb.append(all.get(i).name);
            }
            if (all.size() > 3) sb.append(" 等");
            desc = sb.toString();
            g2.setColor(new Color(0x8FA0BA));
        }
        g2.drawString(desc, ix + d + px(16), iy + px(66));

        loginBtn = new Rectangle(r.x + px(26), r.y + r.height - px(70), r.width - px(52), py(46));
        boolean can = !all.isEmpty();
        g2.setColor(can ? (hoverLogin ? new Color(0x3E86D8) : new Color(0x2F7FD6)) : new Color(0x22233A));
        g2.fillRoundRect(loginBtn.x, loginBtn.y, loginBtn.width, loginBtn.height,
                loginBtn.height, loginBtn.height);
        g2.setColor(can ? Color.WHITE : new Color(0x5A6070));
        g2.setFont(font(Font.BOLD, 16));
        String btxt = "选择账号登录 →";
        FontMetrics bf = g2.getFontMetrics();
        g2.drawString(btxt, loginBtn.x + (loginBtn.width - bf.stringWidth(btxt)) / 2,
                loginBtn.y + loginBtn.height / 2 + px(6));
    }

    /** 能登录的账号：系统建的空壳（没改过名、也没数据）不算 */
    private static List<Accounts.Acc> usableAccounts() {
        List<Accounts.Acc> out = new ArrayList<Accounts.Acc>();
        for (Accounts.Acc a : Accounts.list()) {
            boolean blank = a.name == null || a.name.trim().length() == 0 || "我的账号".equals(a.name.trim());
            if (!blank) out.add(a);
        }
        if (out.isEmpty()) {
            List<Accounts.Acc> all = Accounts.list();
            if (all.size() > 1) out.addAll(all);
        }
        return out;
    }

    private Font font(int style, float size) {
        return new Font("Noto Sans CJK SC", style, Math.max(9, Math.round(size * s)));
    }

    private int px(int v) { return Math.round(v * s); }
    private int py(int v) { return Math.round(v * s); }

    // ===================== 交互 =====================

    public void mouseClicked(MouseEvent e) {
        if (regCard != null && regCard.contains(e.getPoint())) { showRegisterDialog(); return; }
        if (loginCard != null && loginCard.contains(e.getPoint())) {
            if (usableAccounts().isEmpty()) return;
            showLoginDialog();
        }
    }

    public void mouseMoved(MouseEvent e) {
        boolean r = regCard != null && regCard.contains(e.getPoint());
        boolean l = loginCard != null && loginCard.contains(e.getPoint());
        if (r != hoverReg || l != hoverLogin) {
            hoverReg = r;
            hoverLogin = l;
            setCursor(java.awt.Cursor.getPredefinedCursor(
                    (r || l) ? java.awt.Cursor.HAND_CURSOR : java.awt.Cursor.DEFAULT_CURSOR));
            repaint();
        }
    }

    public void mousePressed(MouseEvent e) {}
    public void mouseReleased(MouseEvent e) {}
    public void mouseEntered(MouseEvent e) {}
    public void mouseExited(MouseEvent e) {
        if (hoverReg || hoverLogin) { hoverReg = false; hoverLogin = false; repaint(); }
    }
    public void mouseDragged(MouseEvent e) {}

    // ===================== 注册 =====================

    private void showRegisterDialog() {
        final JDialog dlg = new JDialog(Main.frame, "注册新账号", true);
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBackground(new Color(0x0F0F1A));
        p.setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));

        JLabel t1 = new JLabel("取个昵称");
        t1.setForeground(new Color(0xFFCE6C));
        t1.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 15));
        t1.setAlignmentX(Component.CENTER_ALIGNMENT);
        p.add(t1);
        p.add(Box.createVerticalStrut(4));
        JLabel t2 = new JLabel("最多 12 个字，开局后还能在设置里改");
        t2.setForeground(new Color(0x9AA2B4));
        t2.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 11));
        t2.setAlignmentX(Component.CENTER_ALIGNMENT);
        p.add(t2);
        p.add(Box.createVerticalStrut(12));

        final JTextField input = new JTextField("");
        input.setBackground(new Color(0x15152A));
        input.setForeground(Color.WHITE);
        input.setCaretColor(Color.WHITE);
        input.setFont(input.getFont().deriveFont(15f));
        input.setMaximumSize(new Dimension(320, 40));
        input.setPreferredSize(new Dimension(320, 40));
        input.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x3B3B66)),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        input.setAlignmentX(Component.CENTER_ALIGNMENT);
        p.add(input);
        p.add(Box.createVerticalStrut(14));

        JButton ok = Ui.roundButton("创建账号并开打", new Color(0x2E86DE));
        ok.setAlignmentX(Component.CENTER_ALIGNMENT);
        ok.setMaximumSize(new Dimension(320, 44));
        ok.setPreferredSize(new Dimension(320, 44));
        final JDialog d0 = dlg;
        ok.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                String nm = input.getText() == null ? "" : input.getText().trim();
                if (nm.length() == 0) nm = "五中玩家";
                if (nm.length() > 12) nm = nm.substring(0, 12);
                List<Accounts.Acc> all = Accounts.list();
                if (all.size() == 1) {
                    // 只有一个系统建的空账号，直接把它变成正式账号
                    Accounts.rename(all.get(0).id, nm);
                    Accounts.switchTo(all.get(0).id);
                } else {
                    Accounts.create(nm, "");
                }
                Store.setPref("wz_name", nm);
                markDone();
                d0.dispose();
                Main.showMenu();
            }
        });
        p.add(ok);
        p.add(Box.createVerticalStrut(8));

        JButton cancel = Ui.roundButton("再看看", new Color(0x33334D));
        cancel.setAlignmentX(Component.CENTER_ALIGNMENT);
        cancel.setMaximumSize(new Dimension(320, 40));
        cancel.setPreferredSize(new Dimension(320, 40));
        cancel.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { d0.dispose(); }
        });
        p.add(cancel);

        dlg.setContentPane(p);
        dlg.setSize(380, 300);
        dlg.setLocationRelativeTo(Main.frame);
        dlg.setVisible(true);
    }

    // ===================== 登录 =====================

    private void showLoginDialog() {
        final JDialog dlg = new JDialog(Main.frame, "选择账号登录", true);
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBackground(new Color(0x0F0F1A));
        p.setBorder(BorderFactory.createEmptyBorder(14, 18, 16, 18));

        JLabel tip = new JLabel("选一个本机账号，接着玩");
        tip.setForeground(new Color(0xFFCE6C));
        tip.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 14));
        tip.setAlignmentX(Component.CENTER_ALIGNMENT);
        p.add(tip);
        p.add(Box.createVerticalStrut(10));

        final List<Accounts.Acc> all = new ArrayList<Accounts.Acc>(usableAccounts());
        final JDialog d0 = dlg;
        for (int i = 0; i < all.size(); i++) {
            final Accounts.Acc a = all.get(i);
            String label = a.name + "   ·   " + a.id + (a.hasPassword() ? "   🔒" : "");
            JButton b = Ui.roundButton(label, a.id.equals(Accounts.currentId())
                    ? new Color(0x2E86DE) : new Color(0x22233A));
            b.setAlignmentX(Component.CENTER_ALIGNMENT);
            b.setMaximumSize(new Dimension(400, 40));
            b.setPreferredSize(new Dimension(400, 40));
            b.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    Accounts.switchTo(a.id);
                    markDone();
                    d0.dispose();
                    Main.showMenu();
                }
            });
            p.add(b);
            p.add(Box.createVerticalStrut(7));
        }

        dlg.setContentPane(p);
        dlg.setSize(440, 130 + all.size() * 50);
        dlg.setLocationRelativeTo(Main.frame);
        dlg.setVisible(true);
    }
}
