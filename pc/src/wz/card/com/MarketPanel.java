package wz.card.com;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.SwingUtilities;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * 市场（PC 版，与安卓交易行同一套布局）：
 * 顶栏 买牌/卖牌/仓库 · 左分类栏（仓库普通/大秦、分类计数、星级、价格带）· 中间网格 · 右详情（数量、买/卖）。
 */
public class MarketPanel extends JPanel {

    static final Color BG = new Color(0x0B0F16);
    static final Color PANEL = new Color(0x111823);
    static final Color PANEL2 = new Color(0x18202E);
    static final Color STROKE = new Color(0x2A3547);
    static final Color TEXT = new Color(0xF2F5FA);
    static final Color DIM = new Color(0x93A0B4);
    static final Color GOLD = new Color(0xF5C065);
    static final Color ORANGE = new Color(0xF07A18);
    static final Color GREEN = new Color(0x37C46B);
    static final Color RED = new Color(0xE94560);

    private static final String[] CAT_NAMES = {"全部", "攻击", "防御", "其他", "新牌"};
    private static final String[] SORT_NAMES = {"默认", "价格升", "价格降", "星级"};
    private static final String[] BAND_NAMES = {"全", "\u226420", "21-40", ">40"};
    private static final String[] STAR_NAMES = {"全", "1\u2605", "2\u2605", "3\u2605", "4\u2605", "5\u2605"};
    private static final String[] MARKET_HIDDEN = {"xueqiu", "xuekuai", "bingliuzi", "jiangzhuang", "tuankan"};

    private static final String[] NEW_IDS = {
        "diaosedianzi", "n502jiaoshui", "dingshuqi", "yikailvdougao", "hanjiaxiaomao",
        "suliaodiaoganchi", "beiguowang", "maozi", "madai", "zhuozishangdengzi",
        "mudengzi", "yashua", "shijiaoqiao", "kongqiqingxinji", "jingboyu",
        "kaohaoyingyuxiaojuan", "banjixiangweishe", "hanjia12pi", "geyebinghongcha",
        "bingdundun", "luobodixie", "tuankan", "kuqidejingyu", "diechi"
    };

    private int tab = 0;              // 0 买牌 1 卖牌 2 仓库
    private boolean qinWare = false;  // 仓库普通 / 大秦
    private int cat = 0, starFilter = 0, band = 0, sortMode = 0;
    private String kw = "";
    private CardDef sel;
    private int qty = 1;
    private boolean qtyGuard = false;
    /** 买卖完重建网格时保住原来的滚动位置，别弹回最顶 */
    private boolean keepGridScroll = false;
    /** 卖空的牌从列表消失时，选中位挪到它原来的位置附近，别跳回第一张 */
    private int pendingSelIndex = -1;

    private final List<CardDef> baseList = new ArrayList<CardDef>();
    private final List<CardDef> viewList = new ArrayList<CardDef>();
    /** 卖空的牌先在卖牌列表里留灰位，切页签/换筛选再消失（和安卓同口径） */
    private final java.util.LinkedHashMap<String, Integer> soldOutKeep =
            new java.util.LinkedHashMap<String, Integer>();
    /** 列表内容签名：一变就清掉灰位 */
    private String listSig;
    /** 当前详情这张牌是不是「只能拿团刊换」（换一张要几个团刊，0 表示正常用五中币买） */
    private int qtyTradeIn = 0;
    private final Map<String, Integer> whCounts = new LinkedHashMap<String, Integer>();

    static class ScrollPanel extends JPanel implements javax.swing.Scrollable {
        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public int getScrollableUnitIncrement(java.awt.Rectangle r, int o, int d) { return 18; }
        public int getScrollableBlockIncrement(java.awt.Rectangle r, int o, int d) { return 60; }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() { return false; }
    }

    private final JPanel rail = new ScrollPanel();
    private final JPanel grid = new JPanel(new GridLayout(0, 5, 8, 8));
    private JScrollPane gridSp;
    private final JPanel detail = new JPanel();
    private final JLabel coinLab = new JLabel();
    private final JLabel countLab = new JLabel();
    private final JTextField search = new JTextField();
    private final Chip[] tabChips = new Chip[3];
    private Chip dailyChip;

    MarketPanel() {
        setBackground(BG);
        setLayout(new BorderLayout());
        add(buildTop(), BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(10, 0));
        body.setOpaque(false);
        body.setBorder(BorderFactory.createEmptyBorder(6, 10, 10, 10));

        rail.setLayout(new BoxLayout(rail, BoxLayout.Y_AXIS));
        rail.setBackground(PANEL);
        rail.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        JScrollPane railSp = new JScrollPane(rail);
        railSp.setBorder(BorderFactory.createLineBorder(STROKE));
        railSp.getViewport().setBackground(PANEL);
        railSp.setPreferredSize(new Dimension(236, 400));
        railSp.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_NEVER);
        railSp.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        body.add(railSp, BorderLayout.WEST);

        JPanel center = new JPanel(new BorderLayout(0, 4));
        center.setBackground(new Color(0x0E131C));
        center.setBorder(BorderFactory.createLineBorder(STROKE));
        center.add(buildCenterHead(), BorderLayout.NORTH);

        grid.setOpaque(false);
        JPanel gridWrap = new JPanel(new BorderLayout());
        gridWrap.setOpaque(false);
        gridWrap.add(grid, BorderLayout.NORTH);
        gridSp = new JScrollPane(gridWrap);
        gridSp.setBorder(null);
        gridSp.getViewport().setOpaque(false);
        gridSp.setOpaque(false);
        gridSp.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        center.add(gridSp, BorderLayout.CENTER);

        countLab.setForeground(DIM);
        countLab.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 11));
        countLab.setBorder(BorderFactory.createEmptyBorder(3, 8, 8, 8));
        center.add(countLab, BorderLayout.SOUTH);
        body.add(center, BorderLayout.CENTER);

        detail.setLayout(new BoxLayout(detail, BoxLayout.Y_AXIS));
        detail.setBackground(PANEL);
        detail.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        JScrollPane detailSp = new JScrollPane(detail);
        detailSp.setBorder(BorderFactory.createLineBorder(STROKE));
        detailSp.getViewport().setBackground(PANEL);
        detailSp.setPreferredSize(new Dimension(330, 400));
        detailSp.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        body.add(detailSp, BorderLayout.EAST);

        add(body, BorderLayout.CENTER);
        refreshAll();
    }

    // ================= 顶栏 =================

    private JPanel buildTop() {
        JPanel top = new JPanel(new BorderLayout());
        top.setBackground(BG);
        top.setBorder(BorderFactory.createEmptyBorder(8, 10, 6, 12));

        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.X_AXIS));

        Chip back = new Chip("\u2039", 34, 32, false, new Runnable() {
            public void run() { Main.showMenu(); }
        });
        left.add(back);
        left.add(Box.createHorizontalStrut(6));

        JPanel tcol = new JPanel();
        tcol.setOpaque(false);
        tcol.setLayout(new BoxLayout(tcol, BoxLayout.Y_AXIS));
        JLabel t1 = new JLabel("市场");
        t1.setForeground(TEXT);
        t1.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 17));
        JLabel t2 = new JLabel("交易行 · 挂单买牌");
        t2.setForeground(DIM);
        t2.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 10));
        tcol.add(t1);
        tcol.add(t2);
        tcol.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 0));
        left.add(tcol);
        top.add(left, BorderLayout.WEST);

        JPanel right = new JPanel();
        right.setOpaque(false);
        right.setLayout(new BoxLayout(right, BoxLayout.X_AXIS));
        String[] tn = {"买牌", "卖牌", "仓库"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            Chip c = new Chip(tn[i], 56, 28, false, new Runnable() {
                public void run() { setTab(idx); }
            });
            c.tabIndex = i;
            tabChips[i] = c;
            right.add(c);
            right.add(Box.createHorizontalStrut(5));
        }
        right.add(Box.createHorizontalStrut(6));

        dailyChip = new Chip("每日礼包", 78, 28, false, new Runnable() {
            public void run() { claimDaily(); }
        });
        right.add(dailyChip);
        right.add(Box.createHorizontalStrut(8));

        coinLab.setForeground(GOLD);
        coinLab.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 12));
        right.add(coinLab);
        top.add(right, BorderLayout.EAST);
        return top;
    }

    private JPanel buildCenterHead() {
        JPanel head = new JPanel(new BorderLayout(8, 0));
        head.setOpaque(false);
        head.setBorder(BorderFactory.createEmptyBorder(6, 6, 4, 6));

        JPanel sorts = new JPanel();
        sorts.setOpaque(false);
        sorts.setLayout(new BoxLayout(sorts, BoxLayout.X_AXIS));
        for (int i = 0; i < SORT_NAMES.length; i++) {
            final int idx = i;
            Chip c = new Chip(SORT_NAMES[i], 54, 26, false, new Runnable() {
                public void run() { sortMode = idx; refreshAll(); }
            });
            c.sortIndex = i;
            sorts.add(c);
            sorts.add(Box.createHorizontalStrut(4));
        }
        head.add(sorts, BorderLayout.WEST);

        search.setBackground(PANEL2);
        search.setForeground(TEXT);
        search.setCaretColor(TEXT);
        search.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(STROKE),
                BorderFactory.createEmptyBorder(0, 8, 0, 8)));
        search.setPreferredSize(new Dimension(160, 26));
        search.setToolTipText("搜索牌名");
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { onKw(); }
            public void removeUpdate(DocumentEvent e) { onKw(); }
            public void changedUpdate(DocumentEvent e) { onKw(); }
        });
        head.add(search, BorderLayout.CENTER);
        return head;
    }

    private void onKw() {
        kw = search.getText() == null ? "" : search.getText().trim().toLowerCase();
        applyFilters();
        bindGrid();
    }

    private void setTab(int idx) {
        if (tab == idx) return;
        tab = idx;
        qinWare = false;
        sel = null;
        qty = 1;
        refreshAll();
    }

    // ================= 左栏 =================

    private void buildRail() {
        rail.removeAll();
        if (tab != 0) {
            rail.add(railHeader("仓库"));
            JPanel whRow = new JPanel(new GridLayout(1, 2, 4, 0));
            whRow.setOpaque(false);
            whRow.setPreferredSize(new Dimension(212, 26));
            whRow.setMinimumSize(new Dimension(212, 26));
            whRow.setMaximumSize(new Dimension(212, 26));
            whRow.setAlignmentX(0.0f);
            final Chip normal = new Chip("普通", 80, 24, !qinWare, new Runnable() {
                public void run() {
                    if (!qinWare) return;
                    qinWare = false; sel = null; qty = 1; refreshAll();
                }
            });
            final Chip qin = new Chip("大秦", 80, 24, qinWare, new Runnable() {
                public void run() {
                    if (qinWare) return;
                    qinWare = true; sel = null; qty = 1; refreshAll();
                }
            });
            whRow.add(normal);
            whRow.add(qin);
            rail.add(whRow);
        }

        rail.add(railHeader("分类"));
        for (int i = 0; i < CAT_NAMES.length; i++) {
            rail.add(new RailItem(CAT_NAMES[i], catCount(i), cat == i, i));
        }

        rail.add(railHeader("星级"));
        JPanel stars = new JPanel(new GridLayout(1, 6, 3, 0));
        stars.setOpaque(false);
        stars.setPreferredSize(new Dimension(212, 24));
        stars.setMinimumSize(new Dimension(212, 24));
        stars.setMaximumSize(new Dimension(212, 24));
        stars.setAlignmentX(0.0f);
        for (int i = 0; i < STAR_NAMES.length; i++) {
            final int idx = i;
            Chip c = new Chip(STAR_NAMES[i], 30, 22, false, new Runnable() {
                public void run() { starFilter = idx; sel = null; refreshAll(); }
            });
            c.starIndex = i;
            stars.add(c);
        }
        rail.add(stars);

        rail.add(railHeader("价格"));
        JPanel bands = new JPanel(new GridLayout(1, 4, 4, 0));
        bands.setOpaque(false);
        bands.setPreferredSize(new Dimension(212, 26));
        bands.setMinimumSize(new Dimension(212, 26));
        bands.setMaximumSize(new Dimension(212, 26));
        bands.setAlignmentX(0.0f);
        for (int i = 0; i < BAND_NAMES.length; i++) {
            final int idx = i;
            Chip c = new Chip(BAND_NAMES[i], 42, 24, false, new Runnable() {
                public void run() { band = idx; sel = null; refreshAll(); }
            });
            c.bandIndex = i;
            bands.add(c);
        }
        rail.add(bands);

        if (tab == 1) {
            rail.add(Box.createVerticalStrut(10));
            Chip sale = new Chip("批量转卖", 172, 28, false, new Runnable() {
                public void run() { trySellSelected(); }
            });
            rail.add(sale);
        }
        rail.add(Box.createVerticalGlue());
        rail.revalidate();
        rail.repaint();
    }

    private JPanel railHeader(String text) {
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        JLabel l = new JLabel(text);
        l.setForeground(new Color(0x6C7686));
        l.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 10));
        p.add(l, BorderLayout.WEST);
        p.setBorder(BorderFactory.createEmptyBorder(8, 2, 3, 0));
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        p.setAlignmentX(0.0f);
        return p;
    }

    /** 分类行：名字 + 数量，选中橙色描边 */
    class RailItem extends JComponent {
        private final String label;
        private final int count, index;

        RailItem(String label, int count, boolean on, int index) {
            this.label = label;
            this.count = count;
            this.index = index;
            setPreferredSize(new Dimension(212, 28));
            setMinimumSize(new Dimension(212, 28));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
            setAlignmentX(0.0f);
            setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                public void mouseClicked(MouseEvent e) { cat = RailItem.this.index; sel = null; refreshAll(); }
            });
        }

        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight() - 3;
            boolean on = index == cat;
            if (on) {
                g.setColor(new Color(0xF0, 0x7A, 0x18, 0x33));
                g.fillRoundRect(0, 1, w, h, 6, 6);
                g.setColor(new Color(0xF0, 0x7A, 0x18, 0x99));
                g.setStroke(new BasicStroke(1f));
                g.drawRoundRect(0, 1, w - 1, h - 1, 6, 6);
            }
            g.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 12));
            g.setColor(on ? new Color(0xFF, 0xD9, 0xAE) : TEXT);
            g.drawString(label, 8, 19);
            String cs = String.valueOf(count);
            g.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 10));
            g.setColor(on ? GOLD : DIM);
            g.drawString(cs, w - 10 - g.getFontMetrics().stringWidth(cs), 19);
            g.dispose();
        }
    }

    /** 小 chip（tab / 排序 / 星级 / 价格 / 动作） */
    class Chip extends JComponent {
        private String text;
        private final int w, h;
        private final boolean on;
        Runnable click;
        int tabIndex = -1, sortIndex = -1, starIndex = -1, bandIndex = -1;

        Chip(String text, int w, int h, boolean on, Runnable click) {
            this.text = text;
            this.w = w;
            this.h = h;
            this.on = on;
            this.click = click;
            setPreferredSize(new Dimension(w, h));
            setMinimumSize(new Dimension(w, h));
            setMaximumSize(new Dimension(w, h));
            setAlignmentY(0.5f);
            if (click != null) setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                public void mouseClicked(MouseEvent e) {
                    if (Chip.this.click != null) Chip.this.click.run();
                }
            });
        }

        void setStretch() {
            setMaximumSize(new Dimension(Integer.MAX_VALUE, h));
        }

        void setText(String t) {
            if (t == null || t.equals(text)) return;
            text = t;
            repaint();
        }

        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            boolean active = on;
            if (tabIndex >= 0) active = tabIndex == tab;
            if (sortIndex >= 0) active = sortIndex == sortMode;
            if (starIndex >= 0) active = starIndex == starFilter;
            if (bandIndex >= 0) active = bandIndex == band;
            g.setColor(active ? ORANGE : PANEL2);
            g.fillRoundRect(0, 0, w, h, 6, 6);
            g.setColor(active ? new Color(0xFF, 0xC4, 0x8A) : STROKE);
            g.setStroke(new BasicStroke(1f));
            g.drawRoundRect(0, 0, w - 1, h - 1, 6, 6);
            g.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 11));
            g.setColor(active ? new Color(0x22, 0x10, 0x00) : TEXT);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(text, (w - fm.stringWidth(text)) / 2, (h + fm.getAscent() - fm.getDescent()) / 2);
            g.dispose();
        }
    }

    // ================= 数据 =================

    private boolean hiddenFromMarket(CardDef d) {
        if (d == null) return true;
        if (d.qinOnly) return true;
        if (d.virtual) return true;
        for (String h : MARKET_HIDDEN) if (h.equals(d.id)) return true;
        return false;
    }

    private boolean isNewCard(String id) {
        if (id == null) return false;
        for (String n : NEW_IDS) if (n.equals(id)) return true;
        return false;
    }

    private boolean defOnly(CardDef d) {
        boolean any = false;
        for (Skill s : d.skills) {
            if (!"def".equals(s.type)) return false;
            any = true;
        }
        return any;
    }

    private boolean inCat(CardDef d, int idx) {
        if (idx == 0) return true;
        if (idx == 1) return d.hasAttack();
        if (idx == 2) return defOnly(d);
        if (idx == 3) return !d.hasAttack() && !defOnly(d);
        return isNewCard(d.id);
    }

    private int catCount(int idx) {
        int n = 0;
        for (CardDef d : baseList) if (inCat(d, idx)) n++;
        return n;
    }

    private void refreshAll() {
        for (int i = 0; i < 3; i++) tabChips[i].repaint();
        coinLab.setText("五中币 " + Store.coins());
        boolean claimed = Store.dailyClaimedToday();
        dailyChip.setText(claimed ? "已领取" : "每日礼包");

        String sig = tab + "|" + qinWare + "|" + cat + "|" + starFilter + "|" + band + "|" + sortMode
                + "|" + (kw == null ? "" : kw);
        if (!sig.equals(listSig)) { soldOutKeep.clear(); listSig = sig; }

        baseList.clear();
        whCounts.clear();
        if (tab == 0) {
            for (String nid : NEW_IDS) {
                CardDef d = Store.byId(nid);
                if (d == null || d.virtual) continue;
                if (hiddenFromMarket(d)) continue;
                baseList.add(d);
            }
            for (CardDef d : CardLibrary.ALL) {
                if (d == null || d.virtual) continue;
                if (isNewCard(d.id)) continue;
                if (hiddenFromMarket(d)) continue;
                baseList.add(d);
            }
            // 实验室整合包里自己画的牌：包开着才上架，价格按星级 ×10
            for (CardDef d : Mods.marketCards()) {
                if (d == null) continue;
                baseList.add(d);
            }
        } else {
            for (Map.Entry<String, Integer> e : Store.warehouse(qinWare).entrySet()) {
                CardDef d = Store.byId(e.getKey());
                if (d == null) continue;
                baseList.add(d);
                whCounts.put(d.id, e.getValue());
            }
        }

        buildRail();
        applyFilters();

        if (sel != null) {
            boolean still = false;
            for (CardDef d : viewList) if (d.id.equals(sel.id)) { still = true; break; }
            if (!still) sel = null;
        }
        // 卖空的那张牌从列表里没了：接住它原来的位置，别让选中跳回第一张
        if (sel == null && pendingSelIndex >= 0 && !viewList.isEmpty()) {
            int i = Math.min(pendingSelIndex, viewList.size() - 1);
            if (i < 0) i = 0;
            sel = viewList.get(i);
        }
        pendingSelIndex = -1;
        if (sel == null && !viewList.isEmpty()) sel = viewList.get(0);

        bindGrid();
        buildDetail();
    }

    private void applyFilters() {
        viewList.clear();
        for (CardDef d : baseList) {
            if (!inCat(d, cat)) continue;
            if (starFilter != 0 && d.stars != starFilter) continue;
            int price = tab == 0 ? Store.marketPrice(d) : Store.sellPrice(d);
            if (band == 1 && price > 20) continue;
            if (band == 2 && (price < 21 || price > 40)) continue;
            if (band == 3 && price <= 40) continue;
            if (kw.length() > 0 && (d.name == null || !d.name.toLowerCase().contains(kw))) continue;
            viewList.add(d);
        }
        if (sortMode == 3) {
            java.util.Collections.sort(viewList, new java.util.Comparator<CardDef>() {
                public int compare(CardDef a, CardDef b) { return b.stars - a.stars; }
            });
        } else if (sortMode == 1 || sortMode == 2) {
            final int dir = sortMode == 1 ? 1 : -1;
            final boolean shop = tab == 0;
            java.util.Collections.sort(viewList, new java.util.Comparator<CardDef>() {
                public int compare(CardDef a, CardDef b) {
                    int pa = shop ? Store.marketPrice(a) : Store.sellPrice(a);
                    int pb = shop ? Store.marketPrice(b) : Store.sellPrice(b);
                    return (pa - pb) * dir;
                }
            });
        }
    }

    private void bindGrid() {
        final boolean keep = keepGridScroll && gridSp != null;
        final java.awt.Point oldPos = keep ? gridSp.getViewport().getViewPosition() : null;
        keepGridScroll = false;
        grid.removeAll();
        for (CardDef d : viewList) grid.add(new MarketCard(d));
        grid.revalidate();
        grid.repaint();
        if (keep) {
            final JScrollPane sp = gridSp;
            final int oy = oldPos.y;
            Runnable restore = new Runnable() {
                public void run() {
                    java.awt.Rectangle vr = sp.getViewport().getViewRect();
                    int limit = Math.max(0, grid.getPreferredSize().height - vr.height);
                    int y = Math.min(oy, limit);
                    if (y < 0) y = 0;
                    sp.getViewport().setViewPosition(new java.awt.Point(0, y));
                }
            };
            SwingUtilities.invokeLater(restore);
            // 布局还没跑完时第一次会落空，等布局完再补一次
            javax.swing.Timer fix = new javax.swing.Timer(70, new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent e) { restore.run(); }
            });
            fix.setRepeats(false);
            fix.start();
        }
        countLab.setText("共 " + viewList.size() + " 张 · 点牌看右侧详情");
    }

    /** 网格里的一张牌：图 + 名字 + 价格，选中橙框；新牌右上角「新」，仓库牌左下角 ×N */
    class MarketCard extends JComponent {
        private final CardDef d;

        MarketCard(CardDef d) {
            this.d = d;
            setPreferredSize(new Dimension(132, 188));
            setMinimumSize(new Dimension(132, 188));
            setMaximumSize(new Dimension(132, 188));
            setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                public void mouseClicked(MouseEvent e) {
                    sel = MarketCard.this.d;
                    qty = 1;
                    keepGridScroll = true;   // 点牌只换选中框，别把网格弹回最顶
                    bindGrid();
                    buildDetail();
                }
            });
        }

        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            int w = getWidth(), h = getHeight();
            boolean on = sel != null && sel.id.equals(d.id);
            g.setColor(on ? new Color(0xF0, 0x7A, 0x18, 0x33) : new Color(0xFF, 0xFF, 0xFF, 0x14));
            g.fillRoundRect(0, 0, w, h, 8, 8);
            g.setColor(on ? ORANGE : new Color(0xFF, 0xFF, 0xFF, 0x1A));
            g.setStroke(new BasicStroke(on ? 2f : 1f));
            g.drawRoundRect(1, 1, w - 2, h - 2, 8, 8);

            java.awt.image.BufferedImage img = Assets.card(d.id);
            int iw = 98, ih = 122;
            int ix = (w - iw) / 2, iy = 10;
            if (img != null) g.drawImage(img, ix, iy, iw, ih, null);

            if (tab == 0 && isNewCard(d.id)) {
                g.setColor(new Color(0xE9, 0x45, 0x60));
                g.fillRoundRect(ix + iw - 22, iy, 22, 15, 4, 4);
                g.setColor(Color.WHITE);
                g.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 9));
                g.drawString("新", ix + iw - 17, iy + 11);
            }
            if (tab != 0) {
                Integer c = whCounts.get(d.id);
                if (c != null && c > 1) {
                    String t = "×" + c;
                    g.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 10));
                    FontMetrics fm = g.getFontMetrics();
                    int bw = fm.stringWidth(t) + 8;
                    g.setColor(new Color(0, 0, 0, 205));
                    g.fillRoundRect(ix, iy + ih - 17, bw, 16, 5, 5);
                    g.setColor(Color.WHITE);
                    g.drawString(t, ix + 4, iy + ih - 5);
                }
            }

            g.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 12));
            g.setColor(TEXT);
            FontMetrics fm = g.getFontMetrics();
            String nm = d.name == null ? "" : d.name;
            if (fm.stringWidth(nm) > w - 10) {
                while (nm.length() > 1 && fm.stringWidth(nm + "…") > w - 10) nm = nm.substring(0, nm.length() - 1);
                nm = nm + "…";
            }
            g.drawString(nm, (w - fm.stringWidth(nm)) / 2, iy + ih + 18);

            g.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 11));
            int need = tab == 0 ? Store.tradeInNeed(d) : 0;
            String price = need > 0 ? ("团刊×" + need)
                    : (tab == 0 ? Store.marketPrice(d) : Store.sellPrice(d)) + " 币";
            g.setColor(need > 0 ? new Color(0x9F, 0xD0, 0xF0) : (tab == 0 ? GOLD : new Color(0x7B, 0xD8, 0x8F)));
            fm = g.getFontMetrics();
            g.drawString(price, (w - fm.stringWidth(price)) / 2, iy + ih + 36);
            g.dispose();
        }
    }

    // ================= 右侧详情 =================

    private void buildDetail() {
        detail.removeAll();
        if (sel == null) {
            JLabel tip = new JLabel("<html><div style='text-align:center;width:250px'>"
                    + (tab == 2 ? (qinWare ? "大秦仓库里还没有牌<br>大秦模式胜利后带回的牌会存在这里"
                    : "普通仓库里还没有牌<br>打完对局或买牌后会出现")
                    : "点中间的牌<br>查看价格和效果")
                    + "</div></html>");
            tip.setForeground(DIM);
            tip.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 12));
            tip.setAlignmentX(0.5f);
            detail.add(Box.createVerticalStrut(60));
            detail.add(tip);
            detail.revalidate();
            detail.repaint();
            return;
        }

        final CardDef d = sel;
        JPanel imgWrap = new JPanel(new BorderLayout());
        imgWrap.setBackground(new Color(0x0A, 0x0E, 0x15));
        imgWrap.setBorder(BorderFactory.createLineBorder(new Color(0xFF, 0xFF, 0xFF, 0x20)));
        javax.swing.ImageIcon ic = Assets.cardIcon(d.id, 210, 268);
        JLabel bigImg = new JLabel(ic);
        bigImg.setHorizontalAlignment(JLabel.CENTER);
        imgWrap.add(bigImg, BorderLayout.CENTER);
        imgWrap.setPreferredSize(new Dimension(266, 262));
        imgWrap.setMaximumSize(new Dimension(300, 262));
        imgWrap.setAlignmentX(0.0f);
        detail.add(imgWrap);
        detail.add(Box.createVerticalStrut(8));

        JLabel nm = new JLabel(d.name);
        nm.setForeground(TEXT);
        nm.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 15));
        nm.setAlignmentX(0.0f);
        detail.add(nm);

        JLabel st = new JLabel(stars(d.stars));
        st.setForeground(GOLD);
        st.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 11));
        st.setAlignmentX(0.0f);
        detail.add(st);

        JPanel tags = new JPanel();
        tags.setOpaque(false);
        tags.setLayout(new BoxLayout(tags, BoxLayout.X_AXIS));
        tags.setAlignmentX(0.0f);
        tags.setMaximumSize(new Dimension(300, 24));
        tags.add(chipLabel(typeName(d), ORANGE));
        if (isNewCard(d.id)) { tags.add(Box.createHorizontalStrut(4)); tags.add(chipLabel("新上架", RED)); }
        detail.add(tags);
        detail.add(Box.createVerticalStrut(6));

        StringBuilder eff = new StringBuilder("<html><div style='width:250px'>");
        for (Skill s : d.skills) {
            if (s == null || s.text == null || s.text.length() == 0) continue;
            eff.append("· ").append(s.text).append("<br>");
        }
        eff.append("</div></html>");
        JLabel desc = new JLabel(eff.toString());
        desc.setForeground(new Color(0xAE, 0xB6, 0xC6));
        desc.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 11));
        desc.setAlignmentX(0.0f);
        detail.add(desc);
        detail.add(Box.createVerticalStrut(8));

        JPanel div = new JPanel();
        div.setBackground(STROKE);
        div.setMaximumSize(new Dimension(300, 1));
        div.setPreferredSize(new Dimension(280, 1));
        div.setAlignmentX(0.0f);
        detail.add(div);
        detail.add(Box.createVerticalStrut(8));

        qtyTradeIn = 0;
        if (tab == 0 && Store.tradeInNeed(d) > 0) {
            // 超级棉手套这类：五中币买不到，只能拿团刊换
            int need = Store.tradeInNeed(d);
            qtyTradeIn = need;
            int haveTk = Store.tradeInHave(d);
            detail.add(kv("单价", "五中币买不到", DIM));
            detail.add(kv("兑换价", need + " 张团刊", new Color(0x9F, 0xD0, 0xF0)));
            detail.add(kv("已拥有", Store.countOf(d.id) + " 张", DIM));
            detail.add(kv("仓库团刊", haveTk + " 张", haveTk >= need ? TEXT : new Color(0xE9, 0x85, 0x7A)));
            detail.add(Box.createVerticalStrut(6));
            detail.add(qtyRow(true, need, "兑换"));
            detail.add(Box.createVerticalStrut(6));
            detail.add(actionBtn(haveTk >= need ? ("兑换 · " + need * safeQty() + " 团刊")
                            : "仓库里没有团刊",
                    haveTk >= need ? new Color(0x2F, 0x6F, 0xA3) : PANEL2, Color.WHITE,
                    new Runnable() { public void run() { doBuy(d, need); } }));
        } else if (tab == 0) {
            int unit = Store.marketPrice(d);
            detail.add(kv("单价", unit + " 五中币", GOLD));
            detail.add(kv("在售", "充足", TEXT));
            detail.add(kv("已拥有", Store.countOf(d.id) + " 张", DIM));
            detail.add(Box.createVerticalStrut(6));
            detail.add(qtyRow(true, unit, "购买"));
            detail.add(Box.createVerticalStrut(6));
            detail.add(actionBtn("购买 · " + unit * safeQty() + " 币", ORANGE, new Color(0x22, 0x10, 0x00),
                    new Runnable() { public void run() { doBuy(d, unit); } }));
        } else {
            final int have = Store.countOf(d.id, qinWare);
            int unit = Store.sellPrice(d);
            detail.add(kv("出售单价", unit + " 五中币", new Color(0x7B, 0xD8, 0x8F)));
            detail.add(kv("仓库持有", have + " 张", TEXT));
            detail.add(Box.createVerticalStrut(6));
            if (tab == 1 && have > 0) {
                detail.add(qtyRow(false, unit, "出售"));
                detail.add(Box.createVerticalStrut(6));
                detail.add(actionBtn("出售 · " + unit * safeQty() + " 币", GREEN, Color.WHITE,
                        new Runnable() { public void run() { doSell(d, unit); } }));
            } else {
                JLabel hint = new JLabel(tab == 2 ? "仓库模式仅查看，切到「卖牌」可以出手" : "仓库里没有这张了");
                hint.setForeground(DIM);
                hint.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 11));
                hint.setAlignmentX(0.0f);
                detail.add(hint);
            }
        }

        detail.add(Box.createVerticalGlue());
        detail.revalidate();
        detail.repaint();
    }

    private String stars(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append("\u2605");
        return sb.toString();
    }

    private String typeName(CardDef d) {
        if (d.qinOnly) return "大秦专属";
        if (d.hasAttack()) return "攻击牌";
        if (defOnly(d)) return "防御牌";
        return "功能牌";
    }

    private JLabel chipLabel(String text, Color c) {
        JLabel l = new JLabel(" " + text + " ");
        l.setOpaque(true);
        l.setBackground(new Color(c.getRed(), c.getGreen(), c.getBlue(), 0x33));
        l.setForeground(c);
        l.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 10));
        l.setBorder(BorderFactory.createLineBorder(new Color(c.getRed(), c.getGreen(), c.getBlue(), 0x99)));
        return l;
    }

    private JPanel kv(String k, String v, Color vc) {
        JPanel row = new JPanel(new BorderLayout());
        row.setOpaque(false);
        row.setMaximumSize(new Dimension(300, 22));
        row.setAlignmentX(0.0f);
        JLabel kl = new JLabel(k);
        kl.setForeground(DIM);
        kl.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 11));
        JLabel vl = new JLabel(v);
        vl.setForeground(vc);
        vl.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 12));
        row.add(kl, BorderLayout.WEST);
        row.add(vl, BorderLayout.EAST);
        return row;
    }

    /** 当前选中牌在网格里的位置，找不到返回 -1 */
    private int indexOfSel() {
        if (sel == null) return -1;
        for (int i = 0; i < viewList.size(); i++) {
            if (viewList.get(i).id.equals(sel.id)) return i;
        }
        return -1;
    }

    private int safeQty() {
        return qty < 1 ? 1 : qty;
    }

    /** 数量行：可直接输入，也能点 - / + */
    private JPanel qtyRow(final boolean buy, final int unit, final String verb) {
        JPanel row = new JPanel(new BorderLayout(6, 0));
        row.setOpaque(false);
        row.setMaximumSize(new Dimension(300, 34));
        row.setAlignmentX(0.0f);

        JLabel lab = new JLabel("数量");
        lab.setForeground(DIM);
        lab.setFont(new Font("Noto Sans CJK SC", Font.PLAIN, 11));
        row.add(lab, BorderLayout.WEST);

        JPanel mid = new JPanel();
        mid.setOpaque(false);
        mid.setLayout(new BoxLayout(mid, BoxLayout.X_AXIS));
        mid.setAlignmentY(0.5f);

        final JTextField num = new JTextField(String.valueOf(safeQty()));
        num.setHorizontalAlignment(JTextField.CENTER);
        num.setBackground(new Color(0x0A, 0x0E, 0x15));
        num.setForeground(TEXT);
        num.setCaretColor(TEXT);
        num.setBorder(BorderFactory.createLineBorder(STROKE));
        num.setPreferredSize(new Dimension(64, 28));
        num.setMaximumSize(new Dimension(64, 28));
        num.setMinimumSize(new Dimension(64, 28));

        Chip minus = new Chip("-", 30, 28, false, new Runnable() {
            public void run() { stepQty(num, -1, unit, buy, verb); }
        });
        Chip plus = new Chip("+", 30, 28, false, new Runnable() {
            public void run() { stepQty(num, 1, unit, buy, verb); }
        });
        num.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { parseQty(num, unit, buy, verb); }
            public void removeUpdate(DocumentEvent e) { parseQty(num, unit, buy, verb); }
            public void changedUpdate(DocumentEvent e) { parseQty(num, unit, buy, verb); }
        });

        // 一键填满：卖牌=仓库持有全卖、买牌=按余额能买多少
        Chip maxBtn = new Chip("最大", 44, 28, false, new Runnable() {
            public void run() {
                setQty(maxQty(unit, buy), unit, buy);
                rewriteQty(num, qty);
                rebuildActionText(unit, verb);
            }
        });

        mid.add(minus);
        mid.add(Box.createHorizontalStrut(4));
        mid.add(num);
        mid.add(Box.createHorizontalStrut(4));
        mid.add(plus);
        mid.add(Box.createHorizontalStrut(4));
        mid.add(maxBtn);
        row.add(mid, BorderLayout.EAST);
        return row;
    }

    /** 数量框输入：超过「买得起 / 仓库存量」就夹到上限，并把框里的数字改成真值 */
    private void parseQty(JTextField box, int unit, boolean buy, String verb) {
        if (qtyGuard) return;
        String t = box.getText().trim();
        if (t.length() == 0) return;
        int v;
        try { v = Integer.parseInt(t); } catch (Exception e) {
            rewriteQty(box, safeQty());
            rebuildActionText(unit, verb);
            return;
        }
        if (v < 1) v = 1;
        setQty(v, unit, buy);
        rebuildActionText(unit, verb);
        if (!t.equals(String.valueOf(qty))) {
            // 输入超过上限：数字夹到真值，并把框里的字改回去。
            // 不能在 DocumentListener 里直接 setText（Document 会抛 "mutate in notification" 并把监听卡死），
            // 挪到下一个事件里改。
            final JTextField b = box;
            final int real = qty;
            SwingUtilities.invokeLater(new Runnable() {
                public void run() {
                    if (qtyGuard) return;
                    rewriteQty(b, real);
                }
            });
        }
    }

    /** 回写输入框但不触发自己的监听 */
    private void rewriteQty(JTextField box, int v) {
        qtyGuard = true;
        try {
            box.setText(String.valueOf(v));
            box.setCaretPosition(box.getText().length());
        } catch (Exception ignore) {
        } finally {
            qtyGuard = false;
        }
    }

    /** 点 - / + */
    private void stepQty(JTextField box, int d, int unit, boolean buy, String verb) {
        setQty(qty + d, unit, buy);
        rewriteQty(box, qty);
        rebuildActionText(unit, verb);
    }

    /** 本张牌最多能买/能卖多少张 */
    private int maxQty(int unit, boolean buy) {
        int max;
        if (buy && qtyTradeIn > 0) {
            max = Math.max(1, Store.tradeInHave(sel) / Math.max(1, qtyTradeIn));
        } else if (buy) {
            int u = Math.max(1, unit);
            max = Math.max(1, Store.coins() / u);
        } else {
            max = Math.max(1, sel == null ? 1 : Store.countOf(sel.id, qinWare));
        }
        if (max > 999) max = 999;
        return max;
    }

    /** 数量变了：就地改买卖按钮上的金额（整块详情重建会丢输入焦点） */
    private void rebuildActionText(int unit, String verb) {
        for (Component c : detail.getComponents()) {
            if (!(c instanceof JComponent)) continue;
            Object o = ((JComponent) c).getClientProperty("txt");
            if (o instanceof String[]) {
                ((String[]) o)[0] = verb + " · " + (unit * safeQty())
                        + (qtyTradeIn > 0 ? " 团刊" : " 币");
                c.repaint();
            }
        }
    }

    private void setQty(int v, int unit, boolean buy) {
        int max = maxQty(unit, buy);
        qty = v < 1 ? 1 : (v > max ? max : v);
    }

    private JComponent actionBtn(String text, Color bg, Color fg, final Runnable act) {
        final String[] cur = {text};
        JComponent b = new JComponent() {
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(bg);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
                g.setFont(new Font("Noto Sans CJK SC", Font.BOLD, 13));
                FontMetrics fm = g.getFontMetrics();
                String t = cur[0];
                g.setColor(fg);
                g.drawString(t, (getWidth() - fm.stringWidth(t)) / 2,
                        (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
                g.dispose();
            }
        };
        b.setPreferredSize(new Dimension(280, 46));
        b.setMaximumSize(new Dimension(300, 46));
        b.setMinimumSize(new Dimension(200, 46));
        b.setAlignmentX(0.0f);
        b.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
        b.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) { act.run(); }
        });
        b.putClientProperty("txt", cur);
        return b;
    }

    // ================= 买卖 =================

    private void doBuy(CardDef d, int unit) {
        int need = Store.tradeInNeed(d);
        if (need > 0) {
            // 只能用团刊换：不花五中币，扣团刊
            String tkId = Store.tradeInCardId(d);
            int haveTk = Store.tradeInHave(d);
            int can = haveTk / need;
            if (can < 1) {
                Ui.toast(this, "仓库里没有团刊，这牌只能用团刊换（对局赢了能带一张出来）");
                return;
            }
            int q = Math.min(safeQty(), can);
            int got = 0;
            for (int i = 0; i < q; i++) {
                if (!Store.removeOne(tkId)) break;
                Store.addCard(d);
                got++;
            }
            Ui.toast(this, "用 " + (got * need) + " 张团刊换了 " + got + " 张「" + d.name + "」");
            qty = 1;
            keepGridScroll = true;
            pendingSelIndex = indexOfSel();
            refreshAll();
            return;
        }
        int q = safeQty();
        int cost = unit * q;
        if (Store.coins() < cost || !Store.spendCoins(cost)) {
            Ui.toast(this, "五中币不够");
            return;
        }
        for (int i = 0; i < q; i++) Store.addCard(d);
        Ui.toast(this, "买下 " + q + " 张「" + d.name + "」，花 " + cost + " 五中币");
        qty = 1;
        keepGridScroll = true;
        pendingSelIndex = indexOfSel();
        refreshAll();
    }

    private void doSell(CardDef d, int unit) {
        int q = safeQty();
        int have = Store.countOf(d.id, qinWare);
        if (q > have) q = have;
        int sold = 0;
        for (int i = 0; i < q; i++) {
            if (!Store.removeOne(d.id, qinWare)) break;
            sold++;
        }
        if (sold == 0) {
            Ui.toast(this, "仓库里没有这张了");
            keepGridScroll = true;
            pendingSelIndex = indexOfSel();
            refreshAll();
            return;
        }
        Store.addCoins(unit * sold);
        Ui.toast(this, "卖掉 " + sold + " 张 " + d.name + "，+" + unit * sold + " 五中币");
        qty = 1;
        // 卖完别把列表弹回最顶，选中停在原地（这张卖空了就接它原来那格）
        keepGridScroll = true;
        pendingSelIndex = indexOfSel();
        refreshAll();
    }

    private void claimDaily() {
        if (Store.dailyClaimedToday()) {
            Ui.toast(this, "今天已经领过啦，明天再来");
            return;
        }
        CardDef d = Store.randomDailyCard();
        if (d == null) {
            Ui.toast(this, "今天的礼包暂时没有可领的牌");
            return;
        }
        Store.addCard(d);
        Store.markDailyClaimed();
        Ui.toast(this, "每日礼包：抽到「" + d.name + "」，已放入仓库");
        refreshAll();
    }

    /** 批量转卖：勾选要卖的牌，对当前仓库生效 */
    private void trySellSelected() {
        final Map<String, Integer> wh = Store.warehouse(qinWare);
        if (wh.isEmpty()) {
            Ui.toast(this, qinWare ? "大秦仓库是空的，大秦模式胜利带回的牌会存在这里" : "仓库是空的，没有可卖的牌");
            return;
        }
        final List<String> ids = new ArrayList<String>();
        final List<JCheckBox> boxes = new ArrayList<JCheckBox>();
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        for (Map.Entry<String, Integer> e : wh.entrySet()) {
            CardDef d = Store.byId(e.getKey());
            if (d == null) continue;
            int cnt = e.getValue() == null ? 1 : e.getValue();
            ids.add(d.id);
            JCheckBox cb = new JCheckBox(d.name + " ×" + cnt + "　单价 " + Store.sellPrice(d) + " 币", true);
            cb.setForeground(Color.WHITE);
            cb.setOpaque(false);
            boxes.add(cb);
            p.add(cb);
        }
        JScrollPane sp = new JScrollPane(p);
        sp.getViewport().setBackground(new Color(0x15152A));
        sp.setPreferredSize(new Dimension(380, 320));
        String[] opts = {"转卖选中", "全选/全不选", "取消"};
        int r = javax.swing.JOptionPane.showOptionDialog(this, sp,
                "选择要转卖的牌（取消勾选的留在仓库）",
                javax.swing.JOptionPane.OK_CANCEL_OPTION,
                javax.swing.JOptionPane.PLAIN_MESSAGE, null, opts, opts[2]);
        if (r == 1) {
            boolean anyOff = false;
            for (JCheckBox b : boxes) if (!b.isSelected()) anyOff = true;
            for (JCheckBox b : boxes) b.setSelected(anyOff);
            trySellSelected();
            return;
        }
        if (r != 0) return;

        Map<String, Integer> remain = new LinkedHashMap<String, Integer>();
        int soldCards = 0, earned = 0;
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            int cnt = wh.get(id) == null ? 1 : wh.get(id);
            if (!boxes.get(i).isSelected()) {
                remain.put(id, cnt);
                continue;
            }
            CardDef d = Store.byId(id);
            if (d == null) continue;
            soldCards += cnt;
            earned += Store.sellPrice(d) * cnt;
        }
        if (soldCards == 0) {
            Ui.toast(this, "没有选中任何牌");
            return;
        }
        Store.saveWarehouse(remain, qinWare);
        Store.addCoins(earned);
        Ui.toast(this, "转卖 " + soldCards + " 张，+" + earned + " 五中币");
        keepGridScroll = true;   // 转卖完也停在原地，别弹回最顶
        pendingSelIndex = -1;
        sel = null;
        refreshAll();
    }
}
