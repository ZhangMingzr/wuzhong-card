package wz.card.com;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FlowLayout;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;
import java.awt.geom.AffineTransform;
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
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JTextField;
import javax.swing.SwingConstants;

/**
 * 主菜单（横屏，对齐安卓定稿版）：
 * 整张模式背景图 + 上/下压暗，左上校徽标题，右上玩家条（头像 / 名字 / 五中币），
 * 左侧功能列，底部模式条，右下橙色「开始对战」，中间摆几张手绘牌。
 */
public class MenuPanel extends JPanel implements MouseListener, MouseMotionListener {

    /** 与安卓 MODE_NAMES 对齐（7 个模式，含大秦与河流战争） */
    static final String[] MODES = {"经典", "极寒", "操场草坪", "排球场", "狂轰乱炸", "大秦", "河流战争",
            "三国", "四楼大会议室", "实验室"};
    private static final String[] MODE_BG = {"menu_bg_classic", "menu_bg_snow", "menu_bg_grass",
            "menu_bg_volley", "menu_bg_chaos", "menu_bg_qin", "river_menu",
            "menu_bg_sanguo", "menu_bg_meeting", "menu_bg_classic"};
    private static final String[] ROWS = {"训练场", "联机对战", "活动", "市场", "图鉴", "实验室", "个人中心", "设置"};

    /** 每个模式在中间摆的三张牌，跟背景搭配 */
    // 主菜单中间扇形展示的牌（电脑屏大，每个模式摆 7 张小牌）
    private static final String[][] FAN = {
        {"zhujieren", "mudengzi", "xiaofu", "baisuishan", "bingdundun", "chanche", "yashua"},
        {"baisuishan", "bingdundun", "chanche", "zhujieren", "mudengzi", "xiaofu", "yashua"},
        {"paowangqiu", "zhujieren", "yashua", "baisuishan", "bingdundun", "chanche", "paiqiu"},
        {"paiqiu", "zhujieren", "mudengzi", "xiaofu", "baisuishan", "yashua", "paowangqiu"},
        {"mudengzi", "zhuozishangdengzi", "diaosedianzi", "zhujieren", "xiaofu", "fangkongbanliangqian", "chutou"},
        {"fangkongbanliangqian", "chutou", "tiejian", "zhujieren", "mudengzi", "xiaofu", "baisuishan"},
        {"mugong", "fasheqi", "jingboyu", "zhujieren", "mudengzi", "xiaofu", "baisuishan"},
        {"baguazhen", "guohechaiqiao", "zhujieren", "xiaofu", "baisuishan", "bingdundun", "chanche"},
        {"mabu", "shuipen", "matong", "yizi", "zhuozi", "shiyongxiaosuda", "xieshuazi"},
        {"zhujieren", "mudengzi", "xiaofu", "baisuishan", "bingdundun", "chanche", "yashua"},
    };

    private static final Color TEXT = new Color(0xF3, 0xF6, 0xFB);
    private static final Color SUB = new Color(0x9A, 0xA2, 0xB4);

    private BufferedImage bg;
    private int bgMode = -1;
    private int hoverRow = -1, hoverTab = -1;
    private boolean hoverStart = false;

    private final Sfx msfx = new Sfx();

    private RoundRectangle2D[] rowRects = new RoundRectangle2D[0];
    private RoundRectangle2D[] tabRects = new RoundRectangle2D[0];
    private RoundRectangle2D startRect = new RoundRectangle2D.Double();
    private RoundRectangle2D pillRect = new RoundRectangle2D.Double();

    MenuPanel() {
        setOpaque(true);
        setBackground(new Color(0x0B, 0x0D, 0x12));
        setLayout(null);
        addMouseListener(this);
        addMouseMotionListener(this);
        startMenuMusic();
    }

    void refresh() { repaint(); }

    /** 主菜单背景音乐：跟着设置里的音乐开关走 */
    void startMenuMusic() {
        boolean on = !"off".equals(Store.pref("wz_music", "on"));
        msfx.musicOn = on;
        if (on) msfx.startBgm("bgm"); else msfx.stopBgm();
    }

    void stopMenuMusic() { msfx.stopBgm(); }

    /** 底部模式条：10 个固定模式 + 实验室里打开开关的自定义模式各占一格 */
    static String[] tabLabels() {
        List<Mods.Mode> vm = Mods.visibleModes();
        String[] out = new String[MODES.length + vm.size()];
        for (int i = 0; i < MODES.length; i++) out[i] = MODES[i];
        for (int i = 0; i < vm.size(); i++) out[MODES.length + i] = vm.get(i).name;
        return out;
    }

    /** 第 i 格对应哪个模式（自定义格统一按实验室 9） */
    static int tabMode(int i) { return i < MODES.length ? i : 9; }

    /** 第 i 格对应的自定义模式（固定格返回 null） */
    static Mods.Mode tabCustom(int i) {
        List<Mods.Mode> vm = Mods.visibleModes();
        int k = i - MODES.length;
        return (k >= 0 && k < vm.size()) ? vm.get(k) : null;
    }

    private int curMode() {
        int m = parseInt(Store.pref("wz_mode", "0"));
        return Math.max(0, Math.min(MODES.length - 1, m));
    }

    private BufferedImage bgFor(int mode) {
        if (mode == bgMode && bg != null) return bg;
        bg = Assets.image("/assets/" + MODE_BG[mode] + ".jpg");
        bgMode = mode;
        return bg;
    }

    // ===== 布局：按 1080×680 等比缩放 =====
    private double s() { return Math.max(0.7, getHeight() / 680.0); }

    private void layoutRects() {
        double s = s();
        int w = getWidth(), h = getHeight();

        int colX = (int) Math.round(22 * s);
        int colW = (int) Math.round(206 * s);
        int rowH = (int) Math.round(46 * s);
        int gap = (int) Math.round(9 * s);
        int y = (int) Math.round(84 * s);
        List<RoundRectangle2D> rs = new ArrayList<RoundRectangle2D>();
        for (int i = 0; i < ROWS.length; i++) {
            rs.add(new RoundRectangle2D.Double(colX, y, colW, rowH, 12 * s, 12 * s));
            y += rowH + gap;
        }
        rowRects = rs.toArray(new RoundRectangle2D[0]);

        int tabY = h - (int) Math.round(58 * s);
        int tabX = (int) Math.round(20 * s);
        int tabRight = (int) Math.round(214 * s);
        int tabGap = (int) Math.round(7 * s);
        int tabCount = tabLabels().length;
        int tabW = Math.max(52, (w - tabX - tabRight - tabGap * (tabCount - 1)) / Math.max(1, tabCount));
        int tabH = (int) Math.round(40 * s);
        List<RoundRectangle2D> ts = new ArrayList<RoundRectangle2D>();
        int tx = tabX;
        for (int i = 0; i < tabCount; i++) {
            ts.add(new RoundRectangle2D.Double(tx, tabY, tabW, tabH, 10 * s, 10 * s));
            tx += tabW + tabGap;
        }
        tabRects = ts.toArray(new RoundRectangle2D[0]);

        int sw = (int) Math.round(176 * s), sh = (int) Math.round(56 * s);
        startRect = new RoundRectangle2D.Double(w - Math.round(22 * s) - sw, h - Math.round(24 * s) - sh,
                sw, sh, 12 * s, 12 * s);

        int pw = (int) Math.round(252 * s), ph = (int) Math.round(40 * s);
        pillRect = new RoundRectangle2D.Double(w - Math.round(20 * s) - pw, Math.round(12 * s),
                pw, ph, ph / 2.0, ph / 2.0);
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

        int w = getWidth(), h = getHeight();
        double s = s();
        int mode = curMode();
        layoutRects();

        BufferedImage b = bgFor(mode);
        if (b != null) {
            double sc = Math.max(w / (double) b.getWidth(), h / (double) b.getHeight());
            int bw = (int) Math.round(b.getWidth() * sc), bh = (int) Math.round(b.getHeight() * sc);
            g.drawImage(b, (w - bw) / 2, (h - bh) / 2, bw, bh, null);
        }

        int topH = (int) (150 * s), botH = (int) (190 * s);
        g.setPaint(new GradientPaint(0, 0, new Color(5, 7, 11, 205), 0, topH, new Color(5, 7, 11, 0)));
        g.fillRect(0, 0, w, topH);
        g.setPaint(new GradientPaint(0, h - botH, new Color(5, 7, 11, 0), 0, h, new Color(5, 7, 11, 215)));
        g.fillRect(0, h - botH, w, botH);

        drawFan(g, mode, s);

        // 左上：校徽 + 标题
        int lx = (int) (22 * s), ly = (int) (14 * s), ls = (int) (30 * s);
        BufferedImage ic = Assets.image("/assets/app_icon.png");
        if (ic != null) g.drawImage(ic, lx, ly, ls, ls, null);
        else {
            g.setColor(new Color(0xE9, 0x45, 0x60));
            g.fillRoundRect(lx, ly, ls, ls, 8, 8);
        }
        g.setFont(font(Font.BOLD, 22 * s));
        g.setColor(new Color(0, 0, 0, 150));
        g.drawString("五中装备牌", lx + ls + (int) (11 * s), ly + (int) (ls * 0.8) + 2);
        g.setColor(TEXT);
        g.drawString("五中装备牌", lx + ls + (int) (10 * s), ly + (int) (ls * 0.8));

        drawPlayerPill(g, s);

        // 左侧功能列
        for (int i = 0; i < rowRects.length; i++) {
            boolean hov = (i == hoverRow);
            g.setColor(hov ? new Color(30, 34, 48, 232) : new Color(14, 16, 24, 200));
            g.fill(rowRects[i]);
            g.setColor(new Color(255, 255, 255, hov ? 62 : 26));
            g.setStroke(new BasicStroke((float) Math.max(1, s)));
            g.draw(rowRects[i]);
            int iy = (int) rowRects[i].getCenterY();
            drawRowIcon(g, ROWS[i], (int) rowRects[i].getX() + (int) (18 * s), iy, s);
            g.setFont(font(Font.PLAIN, 14 * s));
            g.setColor(TEXT);
            g.drawString(ROWS[i], (int) rowRects[i].getX() + (int) (36 * s), iy + (int) (5 * s));
            if ("市场".equals(ROWS[i])) {
                String c = String.valueOf(Store.coins());
                g.setFont(font(Font.BOLD, 11 * s));
                g.setColor(new Color(0xFF, 0xCE, 0x6C));
                g.drawString(c, (int) (rowRects[i].getMaxX() - 12 * s - g.getFontMetrics().stringWidth(c)),
                        iy + (int) (4 * s));
            }
            if ("活动".equals(ROWS[i])) {
                int n = Store.drawChances();
                if (n > 0) {
                    String c = n + " 次";
                    g.setFont(font(Font.BOLD, 11 * s));
                    g.setColor(new Color(0x9A, 0xD8, 0xB0));
                    g.drawString(c, (int) (rowRects[i].getMaxX() - 12 * s - g.getFontMetrics().stringWidth(c)),
                            iy + (int) (4 * s));
                }
            }
        }

        // 底部模式条
        String[] tabNames = tabLabels();
        Mods.Mode curCustom = Mods.currentMode(null);
        for (int i = 0; i < tabRects.length; i++) {
            Mods.Mode cvm = tabCustom(i);
            boolean sel = cvm != null
                    ? (mode == 9 && curCustom != null && cvm.id.equals(curCustom.id))
                    : (i == mode);
            boolean hov = (i == hoverTab);
            g.setColor(sel ? new Color(233, 69, 96, 238) : new Color(14, 16, 24, hov ? 228 : 185));
            g.fill(tabRects[i]);
            g.setColor(sel ? new Color(255, 255, 255, 95) : new Color(255, 255, 255, hov ? 58 : 24));
            g.setStroke(new BasicStroke((float) Math.max(1, s)));
            g.draw(tabRects[i]);
            g.setFont(font(sel ? Font.BOLD : Font.PLAIN, 12 * s));
            g.setColor(sel ? Color.WHITE : SUB);
            FontMetrics fm = g.getFontMetrics();
            String t = i < tabNames.length ? tabNames[i] : "";
            if (fm.stringWidth(t) > tabRects[i].getWidth() - 8) {
                while (t.length() > 1 && fm.stringWidth(t + "…") > tabRects[i].getWidth() - 8) {
                    t = t.substring(0, t.length() - 1);
                }
                t = t + "…";
            }
            g.drawString(t, (int) (tabRects[i].getCenterX() - fm.stringWidth(t) / 2.0),
                    (int) (tabRects[i].getCenterY() + fm.getAscent() * 0.36));
        }

        // 右下开始对战
        g.setPaint(new GradientPaint(0, (float) startRect.getY(), new Color(0xFF, 0x9C, 0x3E),
                0, (float) startRect.getMaxY(), new Color(0xE9, 0x58, 0x08)));
        g.fill(startRect);
        g.setColor(new Color(255, 205, 150, hoverStart ? 225 : 160));
        g.setStroke(new BasicStroke((float) Math.max(1, s)));
        g.draw(startRect);
        int cx = (int) startRect.getCenterX(), cy = (int) startRect.getCenterY();
        g.setFont(font(Font.BOLD, 19 * s));
        g.setColor(new Color(0x22, 0x10, 0x00));
        FontMetrics f2 = g.getFontMetrics();
        String st = "开始对战";
        g.drawString(st, cx - f2.stringWidth(st) / 2, cy + (int) (2 * s));
        g.setFont(font(Font.PLAIN, 9 * s));
        FontMetrics f3 = g.getFontMetrics();
        g.drawString("START", cx - f3.stringWidth("START") / 2, cy + (int) (19 * s));

        // 版本号
        g.setFont(font(Font.PLAIN, 10 * s));
        g.setColor(new Color(0xE0, 0xE4, 0xEE, 150));
        g.drawString("v" + displayVersion(), (int) (24 * s), h - (int) (7 * s));

        g.dispose();
    }

    /** 中间三张手绘牌，中间正、两边各歪一点 */
    private void drawFan(Graphics2D g, int mode, double s) {
        String[] ids = FAN[Math.max(0, Math.min(FAN.length - 1, mode))];
        int h = getHeight(), w = getWidth();
        double sc = Math.max(w / 1300.0, h / 760.0);   // 屏越大牌阵越铺得开
        int cx = (int) (w * 0.575);
        int cy = (int) (h * 0.50);
        int ch = (int) Math.min(h * 0.27, 176 * s * Math.min(1.18, sc));
        int n = ids.length;
        // 两侧先画、中间最后画，保证中间那张压在最上面
        int[] seq = new int[n];
        int mid = (n - 1) / 2;
        int p = 0;
        seq[p++] = mid;
        for (int d = 1; d <= mid + 1 && p < n; d++) {
            if (mid + d < n) seq[p++] = mid + d;
            if (p < n && mid - d >= 0) seq[p++] = mid - d;
        }
        double step = 360.0 / n;
        for (int q = 0; q < n; q++) {
            int i = seq[q];
            BufferedImage b = Assets.card(ids[i]);
            if (b == null) continue;
            int cw = (int) Math.round(ch * (b.getWidth() / (double) b.getHeight()));
            double ang = (i - mid) * Math.min(9.0, step * 0.85);
            double dx = (i - mid) * ch * 0.63;
            double dy = Math.abs(i - mid) * ch * 0.055 - ch * 0.06;
            AffineTransform old = g.getTransform();
            g.translate(cx + dx, cy + dy);
            g.rotate(Math.toRadians(ang));
            g.setColor(new Color(0, 0, 0, 110));
            g.fillRoundRect(-cw / 2 + 4, -ch / 2 + 6, cw, ch, 10, 10);
            g.drawImage(b, -cw / 2, -ch / 2, cw, ch, null);
            g.setColor(new Color(0, 0, 0, 26));
            g.fillRoundRect(-cw / 2, -ch / 2, cw, ch, 9, 9);
            g.setTransform(old);
        }
    }

    private void drawPlayerPill(Graphics2D g, double s) {
        g.setColor(new Color(10, 12, 18, 205));
        g.fill(pillRect);
        g.setColor(new Color(255, 255, 255, 28));
        g.setStroke(new BasicStroke((float) Math.max(1, s)));
        g.draw(pillRect);

        int ph = (int) pillRect.getHeight();
        int av = ph - (int) (10 * s);
        int ax = (int) pillRect.getX() + (int) (5 * s);
        int ay = (int) (pillRect.getCenterY() - av / 2.0);
        g.setColor(new Color(0x3C, 0x44, 0x56));
        g.fillOval(ax, ay, av, av);
        // 传了照片就画照片，没传画名字首字（桌面端没有表情字体时表情会变成豆腐块）
        BufferedImage myAv = Store.avatarImage();
        if (myAv != null) {
            java.awt.Shape oldClip = g.getClip();
            g.setClip(new java.awt.geom.Ellipse2D.Float(ax, ay, av, av));
            g.drawImage(myAv, ax, ay, av, av, null);
            g.setClip(oldClip);
        } else {
            String initial = playerName().substring(0, 1);
            g.setFont(font(Font.BOLD, av * 0.5));
            FontMetrics efm = g.getFontMetrics();
            g.setColor(Color.WHITE);
            g.drawString(initial, ax + (av - efm.stringWidth(initial)) / 2,
                    ay + av / 2 + (int) (efm.getAscent() * 0.36) - (int) (1 * s));
        }
        g.setColor(new Color(255, 255, 255, 60));
        g.drawOval(ax, ay, av, av);

        int tx = ax + av + (int) (9 * s);
        g.setFont(font(Font.BOLD, 13 * s));
        g.setColor(TEXT);
        g.drawString(playerName(), tx, (int) pillRect.getCenterY() + (int) (5 * s));

        BufferedImage coin = Assets.image("/assets/biz_coin.png");
        String c = String.valueOf(Store.coins());
        g.setFont(font(Font.BOLD, 13 * s));
        int cw = g.getFontMetrics().stringWidth(c);
        int co = (int) (16 * s);
        int coinX = (int) (pillRect.getMaxX() - 14 * s - cw - 4 * s - co);
        int cy2 = (int) (pillRect.getCenterY() - co / 2.0);
        if (coin != null) g.drawImage(coin, coinX, cy2, co, co, null);
        g.setColor(new Color(0xFF, 0xCE, 0x6C));
        g.drawString(c, coinX + co + (int) (4 * s), (int) pillRect.getCenterY() + (int) (5 * s));
    }

    /** 左侧功能列图标，几何图形画，不依赖表情字体 */
    private void drawRowIcon(Graphics2D g, String row, int cx, int cy, double s) {
        int r = (int) (7 * s);
        int i;
        if ("训练场".equals(row)) i = 0;
        else if ("联机对战".equals(row)) i = 5;
        else if ("活动".equals(row)) i = 1;
        else if ("市场".equals(row)) i = 2;
        else if ("图鉴".equals(row)) i = 3;
        else if ("实验室".equals(row)) i = 7;
        else if ("个人中心".equals(row)) i = 4;
        else i = 6;
        g.setStroke(new BasicStroke((float) Math.max(1.3, 1.7 * s), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (i) {
            case 7:
                // 实验室：烧瓶
                g.setColor(new Color(0xB4, 0x8C, 0xFF));
                g.drawLine(cx - r / 2, cy - r, cx + r / 2, cy - r);
                g.drawLine(cx - r / 3, cy - r + 1, cx - r * 3 / 4, cy + r);
                g.drawLine(cx + r / 3, cy - r + 1, cx + r * 3 / 4, cy + r);
                g.drawLine(cx - r * 3 / 4, cy + r, cx + r * 3 / 4, cy + r);
                break;
            case 0:
                g.setColor(new Color(0xFF, 0xB3, 0x4D));
                g.drawOval(cx - r, cy - r, r * 2, r * 2);
                g.fillOval(cx - r / 3, cy - r / 3, r * 2 / 3, r * 2 / 3);
                break;
            case 1:
                // 活动：礼盒
                g.setColor(new Color(0xF0, 0x8A, 0x22));
                g.fillRoundRect(cx - 6, cy - 1, 13, 11, 3, 3);
                g.setColor(new Color(0xFF, 0xB0, 0x4A));
                g.fillRoundRect(cx - 7, cy - 6, 15, 6, 3, 3);
                g.setColor(new Color(0xFF, 0xE2, 0xA6));
                g.fillRect(cx - 1, cy - 6, 3, 16);
                break;
            case 2:
                g.setColor(new Color(0xFF, 0xCE, 0x6C));
                g.drawRect(cx - r, cy - r + 1, r * 2, r * 2 - 2);
                g.drawLine(cx - r, cy - r / 2, cx + r, cy - r / 2);
                break;
            case 3:
                // 图鉴：合起来的书
                g.setColor(new Color(0x8C, 0xC6, 0xF0));
                g.drawRoundRect(cx - r, cy - r, r * 2, r * 2, 3, 3);
                g.drawLine(cx, cy - r + 1, cx, cy + r - 1);
                g.drawLine(cx - r + 2, cy - r + 4, cx - 2, cy - r + 4);
                g.drawLine(cx + 2, cy - r + 4, cx + r - 2, cy - r + 4);
                break;
            case 5:
                // 联机：两台设备连着线
                g.setColor(new Color(0x7F, 0xC8, 0xFF));
                g.drawRoundRect(cx - r - 1, cy - r, r, r * 2, 2, 2);
                g.drawRoundRect(cx + 1, cy - r, r, r * 2, 2, 2);
                g.setColor(new Color(0xFF, 0xB3, 0x4D));
                g.drawLine(cx - 1, cy, cx + 1, cy);
                break;
            case 4:
                g.setColor(new Color(0x9A, 0xD8, 0xB0));
                g.drawOval(cx - r / 2, cy - r, r, r);
                g.drawArc(cx - r, cy + r / 10, r * 2, (int) (r * 1.6), 0, 180);
                break;
            default:
                g.setColor(new Color(0xC8, 0xCC, 0xD8));
                g.drawOval(cx - r * 3 / 5, cy - r * 3 / 5, r * 6 / 5, r * 6 / 5);
                g.drawLine(cx, cy - r, cx, cy - r * 3 / 5);
                g.drawLine(cx, cy + r * 3 / 5, cx, cy + r);
                g.drawLine(cx - r, cy, cx - r * 3 / 5, cy);
                g.drawLine(cx + r * 3 / 5, cy, cx + r, cy);
                break;
        }
    }

    private Font font(int style, double size) {
        Font base = getFont() != null ? getFont() : new JLabel().getFont();
        return base.deriveFont(style, (float) Math.max(9, size));
    }

    private static String playerName() {
        String n = Store.pref("wz_name", "");
        return (n == null || n.trim().length() == 0) ? "玩家" : n.trim();
    }

    /** Linux 包可用 -Dwz.version 覆盖版本号（jar 共用，版本各自独立） */
    private static String displayVersion() {
        String v = System.getProperty("wz.version");
        return (v == null || v.trim().length() == 0) ? Main.VERSION : v.trim();
    }

    private static int parseInt(String s) {
        try { return Integer.parseInt(s); } catch (Exception e) { return 0; }
    }

    // ===== 交互 =====
    public void mouseClicked(MouseEvent e) {
        if (startRect.contains(e.getPoint())) { startBattle(false); return; }
        for (int i = 0; i < tabRects.length; i++) {
            if (!tabRects[i].contains(e.getPoint())) continue;
            Mods.Mode cvm = tabCustom(i);
            if (cvm != null) Mods.setCurrentMode(cvm);
            Store.setPref("wz_mode", String.valueOf(tabMode(i)));
            repaint();
            return;
        }
        for (int i = 0; i < rowRects.length; i++) {
            if (!rowRects[i].contains(e.getPoint())) continue;
            switch (i) {
                case 0: numPick(true); break;
                case 1: Main.showLobby(); break;   // 入口不拦，能不能联在房间里按模式说话
                case 2: Main.showActivity(); break;
                case 3: Main.showMarket(); break;
                case 4: Main.showCodex(); break;
                case 5: Main.showLab(); break;
                case 6: Main.showProfile(); break;
                default: showSettingsDialog(); break;
            }
            return;
        }
    }

    public void mouseMoved(MouseEvent e) {
        int oldRow = hoverRow, oldTab = hoverTab;
        boolean oldStart = hoverStart;
        hoverRow = -1; hoverTab = -1;
        hoverStart = startRect.contains(e.getPoint());
        for (int i = 0; i < rowRects.length; i++) if (rowRects[i].contains(e.getPoint())) hoverRow = i;
        for (int i = 0; i < tabRects.length; i++) if (tabRects[i].contains(e.getPoint())) hoverTab = i;
        if (oldRow != hoverRow || oldTab != hoverTab || oldStart != hoverStart) {
            setCursor(java.awt.Cursor.getPredefinedCursor(
                    (hoverRow >= 0 || hoverTab >= 0 || hoverStart)
                            ? java.awt.Cursor.HAND_CURSOR : java.awt.Cursor.DEFAULT_CURSOR));
            repaint();
        }
    }

    public void mouseExited(MouseEvent e) {
        if (hoverRow >= 0 || hoverTab >= 0 || hoverStart) {
            hoverRow = -1; hoverTab = -1; hoverStart = false;
            setCursor(java.awt.Cursor.getDefaultCursor());
            repaint();
        }
    }

    public void mousePressed(MouseEvent e) {}
    public void mouseReleased(MouseEvent e) {}
    public void mouseEntered(MouseEvent e) {}
    public void mouseDragged(MouseEvent e) {}

    /** 开始对战：当前模式有没打完的残局，先问「接着打 / 新游戏」 */
    private void startBattle(final boolean trainMode) {
        final int m = curMode();
        if (!trainMode && ResumeStore.hasResume(m)) { resumePick(m, trainMode); return; }
        numPick(trainMode);
    }

    private void resumePick(final int mode, final boolean trainMode) {
        final JDialog dlg = new JDialog(Main.frame, "开始对战", true);
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBackground(new Color(0x0F0F1A));
        p.setBorder(BorderFactory.createEmptyBorder(14, 18, 16, 18));

        JLabel tip = new JLabel("发现上局没打完的" + MODES[mode] + "残局");
        tip.setForeground(new Color(0xFFCE6C));
        tip.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 14));
        tip.setAlignmentX(Component.CENTER_ALIGNMENT);
        p.add(tip);
        p.add(Box.createVerticalStrut(6));

        JLabel sub = new JLabel("接着打就从上次的地方继续；新游戏会把这局残局清掉");
        sub.setForeground(new Color(0x9AA2B4));
        sub.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 11));
        sub.setAlignmentX(Component.CENTER_ALIGNMENT);
        p.add(sub);
        p.add(Box.createVerticalStrut(12));

        JButton again = Ui.roundButton("接着打残局", new Color(0x2E86DE));
        again.setAlignmentX(Component.CENTER_ALIGNMENT);
        again.setMaximumSize(new Dimension(300, 42));
        again.setPreferredSize(new Dimension(300, 42));
        again.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                dlg.dispose();
                Game g = ResumeStore.load(mode);
                if (g == null) {
                    javax.swing.JOptionPane.showMessageDialog(Main.frame, "这局残局读不出来了，只能开新的一局。");
                    ResumeStore.clear(mode);
                    numPick(trainMode);
                    return;
                }
                Main.showGame(g);
            }
        });
        p.add(again);
        p.add(Box.createVerticalStrut(8));

        JButton fresh = Ui.roundButton("新游戏", new Color(0x33334D));
        fresh.setAlignmentX(Component.CENTER_ALIGNMENT);
        fresh.setMaximumSize(new Dimension(300, 42));
        fresh.setPreferredSize(new Dimension(300, 42));
        fresh.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                dlg.dispose();
                ResumeStore.clear(mode);
                numPick(trainMode);
            }
        });
        p.add(fresh);

        dlg.setContentPane(p);
        dlg.setSize(340, 210);
        dlg.setLocationRelativeTo(Main.frame);
        dlg.setVisible(true);
    }

    private void numPick(final boolean trainMode) {
        final boolean fixedSix = curMode() == 5;   // 大秦：固定六人，不能选人数
        final String[] items = fixedSix
                ? new String[]{"6 人对战（大秦固定）"}
                : new String[]{"2 人对战", "3 人对战", "4 人对战", "5 人对战", "6 人对战"};
        final int[] nums = fixedSix ? new int[]{6} : new int[]{2, 3, 4, 5, 6};
        final JDialog dlg = new JDialog(Main.frame, "开始对战", true);
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBackground(new Color(0x0F0F1A));
        p.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        JLabel tip = new JLabel("当前模式：" + MODES[curMode()] + (trainMode ? "  ·  训练场" : ""));
        tip.setForeground(new Color(0xFFCE6C));
        tip.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 13));
        tip.setAlignmentX(Component.CENTER_ALIGNMENT);
        p.add(tip);
        p.add(Box.createVerticalStrut(10));

        // ===== AI 难度（三档，随局生效） =====
        JLabel lvLab = new JLabel("AI 难度");
        lvLab.setForeground(new Color(0x9AA2B4));
        lvLab.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 12));
        lvLab.setAlignmentX(Component.CENTER_ALIGNMENT);
        p.add(lvLab);
        p.add(Box.createVerticalStrut(5));

        final int curLv = parseInt(Store.pref("wz_ai_level", "1"));
        final String[] lvNames = {"简单", "普通", "困难"};
        final JButton[] lvBtns = new JButton[3];
        JPanel lvRow = new JPanel();
        lvRow.setOpaque(false);
        lvRow.setLayout(new BoxLayout(lvRow, BoxLayout.X_AXIS));
        lvRow.setAlignmentX(Component.CENTER_ALIGNMENT);
        lvRow.setMaximumSize(new Dimension(300, 40));
        for (int i = 0; i < 3; i++) {
            final int fi = i;
            JButton b = Ui.roundButton(lvNames[i], i == curLv ? new Color(0x2E86DE) : new Color(0x33334D));
            b.setPreferredSize(new Dimension(92, 36));
            b.setMaximumSize(new Dimension(92, 36));
            b.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    Store.setPref("wz_ai_level", String.valueOf(fi));
                    for (int k = 0; k < 3; k++) btnsColor(lvBtns[k], k == fi);
                }
            });
            lvBtns[i] = b;
            lvRow.add(b);
            if (i < 2) lvRow.add(Box.createHorizontalStrut(6));
        }
        p.add(lvRow);
        p.add(Box.createVerticalStrut(12));

        JLabel numLab = new JLabel("对战人数");
        numLab.setForeground(new Color(0x9AA2B4));
        numLab.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 12));
        numLab.setAlignmentX(Component.CENTER_ALIGNMENT);
        p.add(numLab);
        p.add(Box.createVerticalStrut(6));

        for (int i = 0; i < items.length; i++) {
            final int fi = i;
            JButton b = Ui.roundButton(items[i], new Color(0x33334D));
            b.setAlignmentX(Component.CENTER_ALIGNMENT);
            b.setMaximumSize(new Dimension(260, 42));
            b.setPreferredSize(new Dimension(260, 42));
            b.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    dlg.dispose();
                    Store.setPref("wz_num", String.valueOf(nums[fi]));
                    Main.showGame(nums[fi], trainMode);
                }
            });
            p.add(b);
            p.add(Box.createVerticalStrut(6));
        }

        dlg.setContentPane(p);
        dlg.setSize(340, Math.max(190, 430 - (5 - items.length) * 48));
        dlg.setLocationRelativeTo(Main.frame);
        dlg.setVisible(true);
    }

    private static void btnsColor(JButton b, boolean on) {
        b.setBackground(on ? new Color(0x2E86DE) : new Color(0x33334D));
    }

    /** 设置弹窗：主菜单和局内暂停都用这一份，口径一致 */
    static void showSettingsDialog() {
        final JDialog dlg = new JDialog(Main.frame, "设置", true);
        final int W = 440;
        final Color BG = new Color(0x0F0F1A);
        final Color SUB = new Color(0x9AA2B4);

        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBackground(BG);
        p.setBorder(javax.swing.BorderFactory.createEmptyBorder(14, 18, 16, 18));

        p.add(section("名字", SUB));
        final JTextField input = new JTextField(Store.pref("wz_name", ""));
        input.setBackground(new Color(0x15152A));
        input.setForeground(Color.WHITE);
        input.setCaretColor(Color.WHITE);
        input.setFont(input.getFont().deriveFont(14f));
        input.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                javax.swing.BorderFactory.createLineBorder(new Color(0x3B3B66)),
                javax.swing.BorderFactory.createEmptyBorder(6, 10, 6, 10)));
        p.add(full(input, 34, W));

        p.add(section("头像", SUB));
        final String[] emojis = {"\uD83D\uDE00","\uD83D\uDE0E","\uD83E\uDD16","\uD83D\uDC7B",
                "\uD83D\uDC31","\uD83D\uDC3C","\uD83E\uDD8A","\uD83D\uDC38",
                "\uD83E\uDD81","\uD83D\uDC32","\uD83D\uDC7D","\uD83C\uDF83"};
        final String curAvatar = Store.pref("wz_avatar", "\uD83D\uDE00");
        JPanel avRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        avRow.setOpaque(false);
        final List<JButton> avBtns = new ArrayList<JButton>();
        final Color[] tones = {new Color(0xFFD166), new Color(0xF4A261), new Color(0x8ECAE6),
                new Color(0xB5E48C), new Color(0xF1C0E8), new Color(0xCDB4DB),
                new Color(0xFFADAD), new Color(0xA8DADC), new Color(0xFFE066),
                new Color(0x9BF6FF), new Color(0xCAFFBF), new Color(0xFFC6FF)};
        for (int i = 0; i < emojis.length; i++) {
            final int fi = i;
            FaceButton b = new FaceButton(tones[i % tones.length]);
            b.putClientProperty("sel", Boolean.valueOf(emojis[i].equals(curAvatar)));
            b.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    Store.setPref("wz_avatar", emojis[fi]);
                    for (int k = 0; k < avBtns.size(); k++) {
                        avBtns.get(k).putClientProperty("sel", Boolean.valueOf(k == fi));
                        avBtns.get(k).repaint();
                    }
                }
            });
            avBtns.add(b);
            avRow.add(b);
        }
        p.add(full(avRow, 36, W));

        // 相册头像：选文件 / 拖进来 / Ctrl+V 粘贴，三种都走同一个裁切
        final boolean[] over = {false};
        final JPanel dropBox = new JPanel() {
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth(), h = getHeight();
                g2.setColor(over[0] ? new Color(0x1C2A44) : new Color(0x141428));
                g2.fillRoundRect(0, 0, w, h, 12, 12);
                g2.setColor(over[0] ? new Color(0x5AA9FF) : new Color(0x3B3B66));
                g2.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f,
                        new float[]{5f, 4f}, 0f));
                g2.drawRoundRect(1, 1, w - 2, h - 2, 12, 12);
                int cy = h / 2, r = 19;
                BufferedImage ph = Store.avatarImage();
                if (ph != null) {
                    java.awt.Shape old = g2.getClip();
                    g2.setClip(new java.awt.geom.Ellipse2D.Float(16, cy - r, r * 2, r * 2));
                    g2.drawImage(ph, 16, cy - r, r * 2, r * 2, null);
                    g2.setClip(old);
                    g2.setColor(new Color(0x8FC8FF));
                    g2.setStroke(new BasicStroke(2f));
                    g2.drawOval(16, cy - r, r * 2, r * 2);
                } else {
                    g2.setColor(new Color(0x2A2A44));
                    g2.fillOval(16, cy - r, r * 2, r * 2);
                    g2.setColor(new Color(0x6C7186));
                    g2.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 10));
                    FontMetrics fm0 = g2.getFontMetrics();
                    String t0 = "照片";
                    g2.drawString(t0, 16 + r - fm0.stringWidth(t0) / 2, cy + 4);
                }
                g2.setColor(Color.WHITE);
                g2.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 13));
                String l1;
                if (over[0]) l1 = "松手就换成这张";
                else if (Store.avatarFile().isFile()) l1 = "已经是照片头像了，再拖一张就换";
                else l1 = "把图片文件拖到这里，或按 Ctrl+V 粘贴";
                g2.drawString(l1, 64, cy - 3);
                g2.setColor(new Color(0x9AA2B4));
                g2.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 11));
                g2.drawString("支持 png / jpg / bmp / gif；自动居中裁成正方形，只存本机", 64, cy + 16);
                g2.dispose();
            }
        };
        dropBox.setOpaque(false);
        dropBox.setPreferredSize(new Dimension(W - 36, 76));
        dropBox.setMinimumSize(new Dimension(W - 36, 76));
        dropBox.setMaximumSize(new Dimension(W - 36, 76));
        dropBox.setAlignmentX(Component.CENTER_ALIGNMENT);

        final JButton pickImg = new JButton(Store.avatarFile().isFile() ? "换一张照片" : "用照片当头像");
        pickImg.setBackground(new Color(0x222233));
        pickImg.setForeground(Color.WHITE);
        pickImg.setFocusPainted(false);

        final JButton clearImg = new JButton("恢复表情头像");
        clearImg.setBackground(new Color(0x222233));
        clearImg.setForeground(Color.WHITE);
        clearImg.setFocusPainted(false);

        final Runnable afterPhoto = new Runnable() {
            public void run() {
                pickImg.setText(Store.avatarFile().isFile() ? "换一张照片" : "用照片当头像");
                dropBox.repaint();
                if (Main.menuPanel != null) Main.menuPanel.repaint();
            }
        };

        pickImg.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                javax.swing.JFileChooser fc = new javax.swing.JFileChooser();
                fc.setDialogTitle("选一张照片当头像");
                fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
                        "图片 (png/jpg/jpeg/bmp/gif)", "png", "jpg", "jpeg", "bmp", "gif"));
                if (fc.showOpenDialog(null) != javax.swing.JFileChooser.APPROVE_OPTION) return;
                try {
                    Store.setAvatarImage(fc.getSelectedFile());
                    afterPhoto.run();
                    javax.swing.JOptionPane.showMessageDialog(null, "头像已换好，开局就能看到。");
                } catch (Exception ex) {
                    javax.swing.JOptionPane.showMessageDialog(null, "这张图读不了：" + ex.getMessage());
                }
            }
        });
        clearImg.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                Store.clearAvatarImage();
                afterPhoto.run();
            }
        });

        JPanel imgRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        imgRow.setOpaque(false);
        imgRow.add(pickImg);
        imgRow.add(clearImg);
        p.add(full(imgRow, 36, W));

        new java.awt.dnd.DropTarget(dropBox, java.awt.dnd.DnDConstants.ACTION_COPY,
                new java.awt.dnd.DropTargetAdapter() {
                    public void dragEnter(java.awt.dnd.DropTargetDragEvent e) { over[0] = true; dropBox.repaint(); }
                    public void dragOver(java.awt.dnd.DropTargetDragEvent e) { over[0] = true; }
                    public void dragExit(java.awt.dnd.DropTargetEvent e) { over[0] = false; dropBox.repaint(); }
                    public void drop(java.awt.dnd.DropTargetDropEvent e) {
                        over[0] = false;
                        dropBox.repaint();
                        e.acceptDrop(java.awt.dnd.DnDConstants.ACTION_COPY);
                        boolean ok = takePhoto(e.getTransferable());
                        e.dropComplete(ok);
                        if (ok) afterPhoto.run();
                    }
                });
        // Ctrl+V：剪贴板里有截图或复制的图，直接贴（焦点在输入框时不抢）
        dlg.getRootPane().registerKeyboardAction(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                if (takePhoto(java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().getContents(null))) {
                    afterPhoto.run();
                }
            }
        }, javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_V,
                java.awt.Toolkit.getDefaultToolkit().getMenuShortcutKeyMask()),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        // 焦点在名字输入框时也认：剪贴板有图就贴图，没有就照常粘贴文字
        input.getInputMap(JComponent.WHEN_FOCUSED).put(javax.swing.KeyStroke.getKeyStroke(
                java.awt.event.KeyEvent.VK_V, java.awt.Toolkit.getDefaultToolkit().getMenuShortcutKeyMask()),
                "wzPasteImg");
        input.getActionMap().put("wzPasteImg", new javax.swing.AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                if (takePhoto(java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().getContents(null))) {
                    afterPhoto.run();
                } else {
                    input.paste();
                }
            }
        });
        p.add(full(dropBox, 76, W));
        p.add(note("照片会居中裁成圆形，只留在本机，不上传。拖进来的图片不用先存文件。", SUB));


        p.add(section("声音", SUB));
        final boolean musicOn = !"off".equals(Store.pref("wz_music", "on"));
        final boolean sfxOn = !"off".equals(Store.pref("wz_sound", "on"));

        // iOS 风格拨动开关（和安卓同一套外观：蓝开 / 灰关 / 白钮）
        Ui.Toggle musicTg = new Ui.Toggle(musicOn);
        musicTg.setOnToggle(new Ui.OnToggle() {
            public void changed(boolean on) {
                Store.setPref("wz_music", on ? "on" : "off");
                if (!on) {
                    Sfx probeStop = new Sfx();
                    probeStop.stopBgm();
                }
                if (Main.menuPanel != null) Main.menuPanel.startMenuMusic();
            }
        });
        p.add(full(switchRow("背景音乐", musicTg), 38, W));

        Ui.Toggle sfxTg = new Ui.Toggle(sfxOn);
        sfxTg.setOnToggle(new Ui.OnToggle() {
            public void changed(boolean on) { Store.setPref("wz_sound", on ? "on" : "off"); }
        });
        p.add(full(switchRow("音效", sfxTg), 38, W));

        p.add(section("操作", SUB));
        final boolean kbOn = "true".equals(Store.pref("wz_keyboard", "false"));
        Ui.Toggle kbTg = new Ui.Toggle(kbOn);
        kbTg.setOnToggle(new Ui.OnToggle() {
            public void changed(boolean on) { Store.setPref("wz_keyboard", on ? "true" : "false"); }
        });
        p.add(full(switchRow("键盘模式", kbTg), 38, W));
        p.add(note("W/S、\u2191/\u2193 上下选手牌；A/D、\u2190/\u2192 左右选手牌", SUB));
        p.add(note("数字键 1~9 选对应位置手牌；空格/Enter 确认出牌/防御；ESC 取消/不防/不出；R 重新开始；T 训练场；Q 仓库；P 暂停", SUB));

        p.add(section("规则修复", SUB));
        final boolean copyFixOn = !"false".equals(Store.pref("wz_copy_fix", "true"));
        Ui.Toggle copyTg = new Ui.Toggle(copyFixOn);
        copyTg.setOnToggle(new Ui.OnToggle() {
            public void changed(boolean on) { Store.setPref("wz_copy_fix", on ? "true" : "false"); }
        });
        p.add(full(switchRow("硬盘无限复制修复", copyTg), 38, W));

        // 战斗特效：一个开关管全部战斗表现（和安卓同一套）
        p.add(section("战斗表现", SUB));
        final boolean fxOn = !"false".equals(Store.pref("wz_fx", "true"));
        Ui.Toggle fxTg = new Ui.Toggle(fxOn);
        fxTg.setOnToggle(new Ui.OnToggle() {
            public void changed(boolean on) { Store.setPref("wz_fx", on ? "true" : "false"); }
        });
        p.add(full(switchRow("战斗特效", fxTg), 38, W));
        p.add(note("出牌从手里飞到战场、命中冲击圈与红闪、伤害和回血飘字、防御护罩。默认打开，觉得卡就关掉。", SUB));

        // 局内手牌大小（70% ~ 130%），带实时预览
        p.add(section("手牌大小", SUB));
        final JLabel sizeLab = new JLabel();
        sizeLab.setForeground(new Color(0xCCCCDD));
        p.add(full(sizeLab, 20, W));
        final JSlider sizeBar = new JSlider(70, 130, readScale("wz_card_scale"));
        Ui.darkSlider(sizeBar);
        sizeBar.setOpaque(false);
        sizeBar.setForeground(new Color(0xCCCCDD));
        p.add(full(sizeBar, 30, W));
        final JLabel sizePreview = new JLabel();
        sizePreview.setHorizontalAlignment(SwingConstants.CENTER);
        p.add(full(sizePreview, 120, W));

        // 战场牌大小独立调节，不跟手牌联动
        p.add(section("战场牌大小", SUB));
        final JLabel battleLab = new JLabel();
        battleLab.setForeground(new Color(0xCCCCDD));
        p.add(full(battleLab, 20, W));
        final JSlider battleBar = new JSlider(70, 130, readScale("wz_battle_scale"));
        Ui.darkSlider(battleBar);
        battleBar.setOpaque(false);
        battleBar.setForeground(new Color(0xCCCCDD));
        p.add(full(battleBar, 30, W));
        final JLabel battlePrev = new JLabel();
        battlePrev.setHorizontalAlignment(SwingConstants.CENTER);
        p.add(full(battlePrev, 120, W));

        final Runnable refreshPreview = new Runnable() {
            public void run() {
                int scale = sizeBar.getValue();
                sizeLab.setText("手牌 " + scale + "%");
                int h = Math.round(96f * scale / 100f);
                int w = Math.round(h * 100f / 146f);
                sizePreview.setIcon(Assets.cardIcon("mudengzi", w, h));
                Store.setPref("wz_card_scale", String.valueOf(scale));

                int v = battleBar.getValue();
                battleLab.setText("战场牌 " + v + "%");
                int bh = Math.round(96f * v / 100f);
                int bw = Math.round(bh * 100f / 146f);
                battlePrev.setIcon(Assets.cardIcon("mudengzi", bw, bh));
                Store.setPref("wz_battle_scale", String.valueOf(v));
            }
        };
        sizeBar.addChangeListener(new javax.swing.event.ChangeListener() {
            public void stateChanged(javax.swing.event.ChangeEvent e) { refreshPreview.run(); }
        });
        battleBar.addChangeListener(new javax.swing.event.ChangeListener() {
            public void stateChanged(javax.swing.event.ChangeEvent e) { refreshPreview.run(); }
        });
        refreshPreview.run();

        JButton save = full(Ui.roundButton("保存", new Color(0xE9822D)), 44, W);
        save.setForeground(new Color(0x221000));
        save.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                Store.setPref("wz_name", input.getText().trim());
                dlg.dispose();
            }
        });
        p.add(Box.createVerticalStrut(12));
        p.add(save);

        JScrollPane sc = new JScrollPane(p);
        sc.setBorder(null);
        sc.getViewport().setBackground(BG);
        sc.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        sc.getVerticalScrollBar().setUnitIncrement(18);
        sc.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        sc.setHorizontalScrollBar(null);
        sc.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        Ui.darkScroll(sc);
        sc.getVerticalScrollBar().setPreferredSize(new java.awt.Dimension(8, 0));
        dlg.setContentPane(sc);
        dlg.setSize(500, 700);
        dlg.setLocationRelativeTo(Main.frame);
        dlg.setVisible(true);
    }


    /** 头像选择：自绘彩色圆脸，不依赖 emoji 字体（否则 Windows 上会显示成方框/点） */
    static class FaceButton extends JButton {
        private final Color tone;
        FaceButton(Color tone) {
            this.tone = tone;
            setPreferredSize(new Dimension(34, 34));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            boolean on = Boolean.TRUE.equals(getClientProperty("sel"));
            g2.setColor(on ? new Color(0xE94560) : new Color(0x24243A));
            g2.fillRoundRect(0, 0, w - 1, h - 1, 10, 10);
            int cx = w / 2, cy = h / 2 + 1;
            g2.setColor(tone);
            g2.fillOval(cx - 9, cy - 9, 18, 18);
            g2.setColor(new Color(0x14141F));
            g2.fillOval(cx - 5, cy - 4, 3, 4);
            g2.fillOval(cx + 2, cy - 4, 3, 4);
            g2.setStroke(new BasicStroke(1.4f));
            g2.drawArc(cx - 5, cy + 1, 10, 7, 200, 140);
            g2.dispose();
        }
    }

    private static int readScale(String key) {
        int v = 100;
        try { v = Integer.parseInt(Store.pref(key, "100")); } catch (Exception e) { }
        return Math.max(70, Math.min(130, v));
    }

    /** 旧实现（已移到选人数弹窗）：AI 难度三档 */
    private static JPanel aiLevelRowUnused() {
        final int lv = parseInt(Store.pref("wz_ai_level", "1"));
        final JPanel row = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 8, 4));
        row.setOpaque(false);
        final String[] names = {"简单", "普通", "困难"};
        final JButton[] btns = new JButton[3];
        for (int i = 0; i < 3; i++) {
            final int fi = i;
            JButton b = Ui.roundButton(names[i], i == lv ? new Color(0x2E86DE) : new Color(0x33334D));
            b.setPreferredSize(new Dimension(96, 32));
            b.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    Store.setPref("wz_ai_level", String.valueOf(fi));
                    for (int k = 0; k < 3; k++) btns[k].setBackground(k == fi ? new Color(0x2E86DE) : new Color(0x33334D));
                }
            });
            btns[i] = b;
            row.add(b);
        }
        return row;
    }

    /** 拖放 / 剪贴板取图：先试文件列表（拖进来的文件、资源管理器复制），再试位图（截图） */
    private static boolean takePhoto(java.awt.datatransfer.Transferable t) {
        if (t == null) return false;
        try {
            if (t.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.javaFileListFlavor)) {
                Object o = t.getTransferData(java.awt.datatransfer.DataFlavor.javaFileListFlavor);
                if (o instanceof List) {
                    for (Object it : (List) o) {
                        if (!(it instanceof java.io.File)) continue;
                        java.io.File f = (java.io.File) it;
                        try {
                            if (javax.imageio.ImageIO.read(f) != null) {
                                Store.setAvatarImage(f);
                                return true;
                            }
                        } catch (Exception ignore) { }
                    }
                }
            }
            if (t.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.imageFlavor)) {
                Object o = t.getTransferData(java.awt.datatransfer.DataFlavor.imageFlavor);
                if (o instanceof java.awt.Image) {
                    java.awt.Image im = (java.awt.Image) o;
                    int w = im.getWidth(null), h = im.getHeight(null);
                    if (w > 0 && h > 0) {
                        BufferedImage bi = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                        Graphics2D gg = bi.createGraphics();
                        gg.drawImage(im, 0, 0, null);
                        gg.dispose();
                        Store.setAvatarImage(bi);
                        return true;
                    }
                }
            }
        } catch (Exception ex) {
            // 剪贴板里不是图，忽略
        }
        return false;
    }

    private static JLabel section(String text, Color color) {
        JLabel l = new JLabel(text);
        l.setForeground(color);
        l.setFont(l.getFont().deriveFont(12f));
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        l.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 2, 4, 0));
        return l;
    }

    private static JLabel note(String text, Color color) {
        JLabel l = new JLabel("<html><body style='width:356px;font-size:11px;color:#888899'>" + text + "</body></html>");
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    /** 固定宽高的整行组件，BoxLayout 里不会再乱拉伸 */
    /** 一行「标签 + 右侧拨动开关」 */
    private static JPanel switchRow(String label, JComponent tg) {
        JPanel row = new JPanel(new java.awt.BorderLayout());
        row.setOpaque(false);
        JLabel lb = new JLabel(label);
        lb.setForeground(new Color(0xE6, 0xEA, 0xF2));
        lb.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 13));
        row.add(lb, java.awt.BorderLayout.WEST);
        JPanel right = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 0, 2));
        right.setOpaque(false);
        right.add(tg);
        row.add(right, java.awt.BorderLayout.EAST);
        return row;
    }

    private static <T extends JComponent> T full(T c, int h, int w) {
        c.setPreferredSize(new Dimension(w, h));
        c.setMaximumSize(new Dimension(w, h));
        c.setMinimumSize(new Dimension(0, h));
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        return c;
    }

}
