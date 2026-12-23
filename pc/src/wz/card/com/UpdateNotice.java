package wz.card.com;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Properties;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

public class UpdateNotice {
    private static final String NOTICE_KEY = "2.3.170";
    private static final String PREF_SEEN = "notice_seen";
    private static final String[] TITLES = new String[]{
            "卖牌：一键「最大」",
            "卖牌不再弹回最顶",
            "卖空的牌立刻消失",
            "垃圾桶：摸3张再翻出垃圾桶盖",
            "删掉「没防御牌补防御牌」",
            "牌堆防御比例照旧",
            "跑操音乐听死",
            "广播控制器换新音乐",
            "烈焰鸟、蓝精灵、铁管生有自己的头像",
            "超级棉手套：只能拿团刊换"
    };
    private static final String[] DETAILS = new String[]{
            "市场卖牌页数量那一行，加号右边多了个橙色「最大」按钮，一下按仓库持有全填上（买牌那边是按余额能买多少张），不用再一下下点加号；数量上限从 99 提到 999。",
            "卖完牌、点一张牌看详情、买牌、仓库提取，位置都自己记着，不再弹回最顶。切买牌/卖牌/仓库、换筛选、改排序、改搜索词时才回最上，那时候列表内容本来就换了。",
            "卖到 0 张的牌当场从列表里消失，不留灰格、不占位置，卖完选中接在原来那一格上；列表不会因此跳回最顶，还停在你刚翻到的那一屏。",
            "【垃圾桶】翻垃圾摸 3 张牌，之后顺手再从桶里翻出一个【垃圾桶盖】一起进手牌，这是明写的新设定，日志会写「某某顺手从垃圾桶里翻出一个【垃圾桶盖】」；牌面说明也改成了这句。",
            "「手里一张防御牌都没有就补一张」这条兜底整个删掉：开局发几张就是几张，不再拿最后一张换防御牌；回合开始不补；挨打、牌被扫走、被大风吹之后也不补。手里有没有防御，全看自己摸到什么、留下什么。",
            "牌堆防御牌不够四成就补到四成，这条还在，管的是整副牌堆，不往手里塞牌。狂轰乱炸、大秦、三国不套这条；四楼大会议室只能用那十一种清洁牌，防御只到三成七，也是原样。",
            "屎一样的跑操音乐不再显示 99 伤害，日志直接写「把某某听死」；对面出防御牌挡下就完全没事，不防不管多少血都是必死。被控没法防御的人同样只听死。",
            "广播控制器把人控住时放的那首《运动员进行曲》换成新版了，还是原来那套节奏和歌词，音质更整、能循环播满全场。",
            "烈焰鸟、铁管生、蓝精灵三个 AI 各用自己那张单独头像，其余 AI 还是默认小人。",
            "【超级棉手套】市场里五中币买不到，只能拿 1 个【团刊】换 1 张，兑换时不花五中币；仓库里没团刊就换不动，按钮会写「仓库里没有团刊」。卖出去固定 95 五中币，不按星级折算。牌面说明也改成了这句。"
    };
    private static final Color BG_CARD = new Color(20, 23, 29);
    private static final Color CARD_LINE = new Color(255, 255, 255, 48);
    private static final Color TEXT = new Color(242, 246, 255);
    private static final Color DIM = new Color(138, 148, 166);
    private static final Color BODY = new Color(174, 182, 198);
    private static final Color TITLE2 = new Color(230, 237, 246);
    private static final Color ORANGE = new Color(240, 122, 24);
    private static final Color GOLD = new Color(255, 206, 108);
    private static final Color CARD_BG2 = new Color(255, 255, 255, 14);
    private static final Color CARD_LINE2 = new Color(255, 255, 255, 26);

    private static File noticeFile() {
        File file = new File(System.getProperty("user.home"), ".wuzhong");
        if (!file.exists()) {
            file.mkdirs();
        }
        return new File(file, "notice.properties");
    }

    private static String seenMark() {
        Properties properties = new Properties();
        File file = UpdateNotice.noticeFile();
        try {
            if (!file.exists()) {
                return "";
            }
            try (FileInputStream fileInputStream = new FileInputStream(file);){
                properties.load(fileInputStream);
            }
            return properties.getProperty(PREF_SEEN, "");
        }
        catch (Throwable throwable) {
            return "";
        }
    }

    private static void markSeen() {
        try {
            Properties properties = new Properties();
            properties.setProperty(PREF_SEEN, NOTICE_KEY);
            try (FileOutputStream fileOutputStream = new FileOutputStream(UpdateNotice.noticeFile());){
                properties.store(fileOutputStream, "wuzhong notice");
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
    }

    public static void showIfNeeded(Window window) {
        try {
            if (NOTICE_KEY.equals(UpdateNotice.seenMark())) {
                return;
            }
            UpdateNotice.show(window);
        }
        catch (Throwable throwable) {
            // empty catch block
        }
    }

    private static BufferedImage snapshot(Window window) {
        try {
            if (!(window instanceof Component)) {
                return null;
            }
            Window window2 = window;
            int n = window2.getWidth();
            int n2 = window2.getHeight();
            if (n <= 0 || n2 <= 0) {
                return null;
            }
            BufferedImage bufferedImage = new BufferedImage(n, n2, 1);
            Graphics2D graphics2D = bufferedImage.createGraphics();
            window2.printAll(graphics2D);
            graphics2D.dispose();
            return bufferedImage;
        }
        catch (Throwable throwable) {
            return null;
        }
    }

    private static Font f(int n, boolean bl) {
        String[] stringArray;
        for (String string : stringArray = new String[]{"Microsoft YaHei", "Noto Sans CJK SC", "WenQuanYi Micro Hei", "SimSun"}) {
            Font font = new Font(string, bl ? 1 : 0, n);
            if (font.getFamily().equals("Dialog")) continue;
            return font;
        }
        return new Font("Dialog", bl ? 1 : 0, n);
    }

    private static void show(Window window) {
        final JDialog jDialog = new JDialog(window, "\u66f4\u65b0\u516c\u544a", Dialog.ModalityType.APPLICATION_MODAL);
        jDialog.setUndecorated(true);
        Dimension dimension = Toolkit.getDefaultToolkit().getScreenSize();
        int n = window != null && window.getWidth() > 200 ? window.getWidth() : dimension.width;
        int n2 = window != null && window.getHeight() > 200 ? window.getHeight() : dimension.height;
        int n3 = Math.min(700, Math.max(500, (int)((float)n * 0.64f)));
        int n4 = Math.min(650, Math.max(420, n2 - 34));
        final BufferedImage bufferedImage = UpdateNotice.snapshot(window);
        JPanel jPanel = new JPanel((LayoutManager)new GridBagLayout()){

            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D graphics2D = (Graphics2D)graphics.create();
                if (bufferedImage != null) {
                    graphics2D.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    graphics2D.drawImage(bufferedImage, 0, 0, this.getWidth(), this.getHeight(), null);
                } else {
                    graphics2D.setColor(new Color(15, 15, 26));
                    graphics2D.fillRect(0, 0, this.getWidth(), this.getHeight());
                }
                graphics2D.dispose();
            }
        };
        jPanel.setOpaque(true);
        JPanel jPanel2 = new JPanel(new BorderLayout());
        jPanel2.setBackground(BG_CARD);
        jPanel2.setPreferredSize(new Dimension(n3, n4));
        jPanel2.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(CARD_LINE, 1), BorderFactory.createEmptyBorder(16, 20, 14, 20)));
        JPanel jPanel3 = new JPanel(new BorderLayout());
        jPanel3.setOpaque(false);
        jPanel3.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
        JPanel jPanel4 = new JPanel();
        jPanel4.setOpaque(false);
        jPanel4.setLayout(new BoxLayout(jPanel4, 1));
        JLabel jLabel = new JLabel("\u66f4\u65b0\u516c\u544a");
        jLabel.setForeground(TEXT);
        jLabel.setFont(UpdateNotice.f(19, true));
        jLabel.setAlignmentX(0.0f);
        JLabel jLabel2 = new JLabel("\u7535\u8111\u7248 " + Main.VERSION + " \u00b7 \u672c\u6b21\u66f4\u65b0\u5185\u5bb9");
        jLabel2.setForeground(DIM);
        jLabel2.setFont(UpdateNotice.f(11, false));
        jLabel2.setAlignmentX(0.0f);
        jPanel4.add(jLabel);
        jPanel4.add(Box.createVerticalStrut(3));
        jPanel4.add(jLabel2);
        jPanel3.add((Component)jPanel4, "West");
        JPanel jPanel5 = new JPanel();
        jPanel5.setOpaque(false);
        jPanel5.setLayout(new BoxLayout(jPanel5, 0));
        JLabel jLabel3 = new JLabel(" v" + Main.VERSION + " ");
        jLabel3.setForeground(GOLD);
        jLabel3.setFont(UpdateNotice.f(10, false));
        jLabel3.setOpaque(true);
        jLabel3.setBackground(new Color(255, 206, 108, 36));
        jLabel3.setBorder(BorderFactory.createLineBorder(new Color(255, 206, 108, 102)));
        jPanel5.add(jLabel3);
        jPanel5.add(Box.createHorizontalStrut(10));
        jPanel5.add(UpdateNotice.closeChip(jDialog));
        jPanel3.add((Component)jPanel5, "East");
        jPanel2.add((Component)jPanel3, "North");
        int n5 = n3 - 44;
        int n6 = n5 - 46;
        JPanel jPanel6 = new JPanel();
        jPanel6.setOpaque(false);
        jPanel6.setLayout(new BoxLayout(jPanel6, 1));
        jPanel6.setBorder(BorderFactory.createEmptyBorder(12, 0, 6, 0));
        for (int i = 0; i < TITLES.length; ++i) {
            jPanel6.add(UpdateNotice.item(i, n6, n5));
            if (i == TITLES.length - 1) continue;
            jPanel6.add(Box.createVerticalStrut(6));
        }
        JScrollPane jScrollPane = new JScrollPane(jPanel6);
        jScrollPane.setOpaque(false);
        jScrollPane.getViewport().setOpaque(false);
        jScrollPane.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(255, 255, 255, 28)));
        jScrollPane.setHorizontalScrollBarPolicy(31);
        jScrollPane.getVerticalScrollBar().setUnitIncrement(20);
        jScrollPane.getVerticalScrollBar().setPreferredSize(new Dimension(8, 0));
        jScrollPane.getVerticalScrollBar().setBackground(new Color(17, 19, 24));
        jPanel2.add((Component)jScrollPane, "Center");
        JPanel jPanel7 = new JPanel(new BorderLayout(0, 8));
        jPanel7.setOpaque(false);
        JLabel jLabel4 = new JLabel("\u8fd9\u4e2a\u516c\u544a\u53ea\u5728\u66f4\u65b0\u540e\u7b2c\u4e00\u6b21\u6253\u5f00\u65f6\u51fa\u73b0\uff0c\u5173\u6389\u540e\u4e0d\u518d\u5f39\u51fa\u3002");
        jLabel4.setForeground(new Color(110, 122, 142));
        jLabel4.setFont(UpdateNotice.f(9, false));
        jPanel7.add((Component)jLabel4, "North");
        JComponent jComponent = new JComponent(){

            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D graphics2D = (Graphics2D)graphics.create();
                graphics2D.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                graphics2D.setColor(ORANGE);
                graphics2D.fillRoundRect(0, 0, this.getWidth(), this.getHeight(), 12, 12);
                graphics2D.setColor(Color.WHITE);
                graphics2D.setFont(UpdateNotice.f(13, true));
                FontMetrics fontMetrics = graphics2D.getFontMetrics();
                graphics2D.drawString("\u77e5\u9053\u4e86", (this.getWidth() - fontMetrics.stringWidth("\u77e5\u9053\u4e86")) / 2, (this.getHeight() + fontMetrics.getAscent() - fontMetrics.getDescent()) / 2);
                graphics2D.dispose();
            }
        };
        jComponent.setPreferredSize(new Dimension(240, 42));
        jComponent.setMinimumSize(new Dimension(240, 42));
        jComponent.setCursor(new Cursor(12));
        MouseAdapter mouseAdapter = new MouseAdapter(){

            @Override
            public void mouseClicked(MouseEvent mouseEvent) {
                UpdateNotice.finish(jDialog);
            }
        };
        jComponent.addMouseListener(mouseAdapter);
        JPanel jPanel8 = new JPanel(new FlowLayout(1, 0, 0));
        jPanel8.setOpaque(false);
        jPanel8.add(jComponent);
        jPanel7.add((Component)jPanel8, "South");
        jPanel2.add((Component)jPanel7, "South");
        JPanel jPanel9 = new JPanel(new BorderLayout()){

            @Override
            protected void paintComponent(Graphics graphics) {
                int n;
                Graphics2D graphics2D = (Graphics2D)graphics.create();
                graphics2D.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                for (int i = n = 10; i >= 1; --i) {
                    int n2 = 7 + (n - i) * 2;
                    graphics2D.setColor(new Color(0, 0, 0, n2));
                    graphics2D.fillRoundRect(-i, -i + 2, this.getWidth() + i * 2, this.getHeight() + i * 2, 18 + i, 18 + i);
                }
                graphics2D.dispose();
                super.paintComponent(graphics);
            }
        };
        jPanel9.setOpaque(false);
        jPanel9.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
        jPanel9.setPreferredSize(new Dimension(n3, n4));
        jPanel9.add((Component)jPanel2, "Center");
        jPanel2.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(255, 255, 255, 36), 1), BorderFactory.createEmptyBorder(16, 20, 14, 20)));
        jPanel.add(jPanel9);
        jDialog.setContentPane(jPanel);
        jDialog.setSize(n, n2);
        if (window != null) {
            jDialog.setLocation(window.getX(), window.getY());
        } else {
            jDialog.setLocationRelativeTo(null);
        }
        jDialog.setVisible(true);
    }

    private static void finish(JDialog jDialog) {
        UpdateNotice.markSeen();
        jDialog.dispose();
    }

    private static JComponent closeChip(final JDialog jDialog) {
        JComponent jComponent = new JComponent(){

            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D graphics2D = (Graphics2D)graphics.create();
                graphics2D.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                graphics2D.setColor(new Color(255, 255, 255, 24));
                graphics2D.fillRoundRect(0, 0, this.getWidth(), this.getHeight(), 14, 14);
                graphics2D.setColor(new Color(255, 255, 255, 51));
                graphics2D.drawRoundRect(0, 0, this.getWidth() - 1, this.getHeight() - 1, 14, 14);
                graphics2D.setColor(TEXT);
                graphics2D.setFont(UpdateNotice.f(15, false));
                FontMetrics fontMetrics = graphics2D.getFontMetrics();
                graphics2D.drawString("\u00d7", (this.getWidth() - fontMetrics.stringWidth("\u00d7")) / 2, (this.getHeight() + fontMetrics.getAscent() - fontMetrics.getDescent()) / 2);
                graphics2D.dispose();
            }
        };
        jComponent.setPreferredSize(new Dimension(28, 28));
        jComponent.setMaximumSize(new Dimension(28, 28));
        jComponent.setCursor(new Cursor(12));
        jComponent.addMouseListener(new MouseAdapter(){

            @Override
            public void mouseClicked(MouseEvent mouseEvent) {
                UpdateNotice.finish(jDialog);
            }
        });
        return jComponent;
    }

    private static JComponent item(int n, int n2, int n3) {
        JPanel jPanel = new JPanel();
        jPanel.setLayout(new BoxLayout(jPanel, 1));
        jPanel.setOpaque(true);
        jPanel.setBackground(CARD_BG2);
        jPanel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(CARD_LINE2), BorderFactory.createEmptyBorder(7, 10, 8, 10)));
        JPanel jPanel2 = new JPanel();
        jPanel2.setOpaque(false);
        jPanel2.setLayout(new BoxLayout(jPanel2, 0));
        JLabel jLabel = new JLabel(String.valueOf(n + 1));
        jLabel.setOpaque(true);
        jLabel.setBackground(ORANGE);
        jLabel.setForeground(new Color(17, 21, 28));
        jLabel.setFont(UpdateNotice.f(10, true));
        jLabel.setHorizontalAlignment(0);
        jLabel.setPreferredSize(new Dimension(18, 18));
        jLabel.setMaximumSize(new Dimension(18, 18));
        jLabel.setMinimumSize(new Dimension(18, 18));
        jPanel2.add(jLabel);
        jPanel2.add(Box.createHorizontalStrut(8));
        JLabel jLabel2 = new JLabel(TITLES[n]);
        jLabel2.setForeground(TITLE2);
        jLabel2.setFont(UpdateNotice.f(12, true));
        jPanel2.add(jLabel2);
        jPanel2.add(Box.createHorizontalGlue());
        jPanel2.setMaximumSize(new Dimension(n3, 20));
        jPanel2.setPreferredSize(new Dimension(n3, 20));
        jPanel.add(jPanel2);
        JTextArea jTextArea = new JTextArea(DETAILS[n]);
        jTextArea.setEditable(false);
        jTextArea.setOpaque(false);
        jTextArea.setLineWrap(true);
        jTextArea.setWrapStyleWord(true);
        jTextArea.setForeground(BODY);
        jTextArea.setFont(UpdateNotice.f(10, false));
        jTextArea.setBorder(BorderFactory.createEmptyBorder(4, 26, 0, 0));
        jTextArea.setSize(new Dimension(n2, Short.MAX_VALUE));
        int n4 = jTextArea.getPreferredSize().height;
        jTextArea.setPreferredSize(new Dimension(n3, n4));
        jTextArea.setMaximumSize(new Dimension(n3, n4));
        jTextArea.setMinimumSize(new Dimension(n3, n4));
        jPanel.add(jTextArea);
        int n5 = 27 + n4 + 8;
        jPanel.setPreferredSize(new Dimension(n3, n5));
        jPanel.setMaximumSize(new Dimension(n3, n5));
        jPanel.setMinimumSize(new Dimension(n3, n5));
        jPanel.setAlignmentX(0.0f);
        return jPanel;
    }
}
