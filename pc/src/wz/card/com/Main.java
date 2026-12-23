package wz.card.com;

import java.awt.AlphaComposite;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;

public class Main {
    private static boolean noticeChecked = false;
    public static final String VERSION = "2.3.170-pc";
    static JFrame frame;
    static JPanel root;
    static CardLayout cards;
    static MenuPanel menuPanel;
    static WelcomePanel welcomePanel;
    static GamePanel gamePanel;
    static LobbyPanel lobbyPanel;

    public static void main(String[] stringArray) {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        }
        catch (Exception exception) {
            // empty catch block
        }
        String[] stringArray2 = new String[]{"Microsoft YaHei", "Noto Sans CJK SC", "WenQuanYi Micro Hei", "SimSun", "AR PL UMing CN"};
        Font font = new Font("Dialog", 0, 13);
        for (String string : stringArray2) {
            Font font2 = new Font(string, 0, 13);
            if (font2.getFamily().equals("Dialog")) continue;
            font = font2;
            break;
        }
        UIManager.put("defaultFont", font);
        SwingUtilities.invokeLater(new Runnable(){

            @Override
            public void run() {
                Cloneable cloneable;
                frame = new JFrame("\u4e94\u4e2d\u88c5\u5907\u724c");
                frame.setDefaultCloseOperation(3);
                frame.addWindowListener(new WindowAdapter(){

                    @Override
                    public void windowClosing(WindowEvent windowEvent) {
                        try {
                            if (gamePanel != null) {
                                gamePanel.persistResume();
                            }
                        }
                        catch (Throwable throwable) {
                            // empty catch block
                        }
                    }
                });
                try {
                    cloneable = new ArrayList();
                    BufferedImage bufferedImage = Assets.image("/assets/app_icon.png");
                    if (bufferedImage != null) {
                        for (int n : new int[]{16, 24, 32, 48, 64, 128, 256}) {
                            ((ArrayList)cloneable).add(bufferedImage.getScaledInstance(n, n, 4));
                        }
                        frame.setIconImages((List<? extends Image>)((Object)cloneable));
                    }
                }
                catch (Exception exception) {
                    // empty catch block
                }
                frame.setBackground(new Color(986906));
                cards = new CardLayout();
                root = new JPanel(cards);
                root.setBackground(new Color(986906));
                menuPanel = new MenuPanel();
                root.add((Component)menuPanel, "menu");
                welcomePanel = new WelcomePanel();
                root.add((Component)welcomePanel, "welcome");
                frame.setContentPane(root);
                cloneable = Toolkit.getDefaultToolkit().getScreenSize();
                int n = Math.min(1080, Math.round((float)((Dimension)cloneable).width * 0.92f));
                int n2 = Math.min(680, Math.round((float)((Dimension)cloneable).height * 0.88f));
                frame.setSize(Math.max(900, n), Math.max(560, n2));
                frame.setMinimumSize(new Dimension(900, 560));
                frame.setLocationRelativeTo(null);
                Main.showSplashThen(frame);
            }
        });
    }

    static void showSplashThen(final JFrame jFrame) {
        final JWindow jWindow = new JWindow();
        JPanel jPanel = new JPanel(){

            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D graphics2D = (Graphics2D)graphics.create();
                graphics2D.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                graphics2D.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                graphics2D.setColor(new Color(13, 14, 24));
                graphics2D.fillRect(0, 0, this.getWidth(), this.getHeight());
                BufferedImage bufferedImage = Assets.image("/assets/menu_bg_classic.jpg");
                if (bufferedImage != null) {
                    graphics2D.setComposite(AlphaComposite.getInstance(3, 0.22f));
                    graphics2D.drawImage(bufferedImage, 0, 0, this.getWidth(), this.getHeight(), null);
                    graphics2D.setComposite(AlphaComposite.SrcOver);
                }
                graphics2D.setColor(new Color(233, 69, 96));
                graphics2D.fillRoundRect(this.getWidth() / 2 - 30, 46, 60, 60, 16, 16);
                graphics2D.setColor(Color.WHITE);
                graphics2D.setFont(new Font("Dialog", 1, 26));
                String string = "\u4e94";
                FontMetrics fontMetrics = graphics2D.getFontMetrics();
                graphics2D.drawString(string, this.getWidth() / 2 - fontMetrics.stringWidth(string) / 2, 88);
                graphics2D.setColor(new Color(242, 246, 255));
                graphics2D.setFont(new Font("Dialog", 1, 26));
                String string2 = "\u4e94\u4e2d\u88c5\u5907\u724c";
                FontMetrics fontMetrics2 = graphics2D.getFontMetrics();
                graphics2D.drawString(string2, this.getWidth() / 2 - fontMetrics2.stringWidth(string2) / 2, 150);
                graphics2D.setColor(new Color(138, 148, 166));
                graphics2D.setFont(new Font("Dialog", 0, 12));
                String string3 = "\u8bb7\u6cb3\u4e94\u4e2d \u00b7 \u5361\u724c\u5bf9\u6218\u3000v" + VERSION;
                FontMetrics fontMetrics3 = graphics2D.getFontMetrics();
                graphics2D.drawString(string3, this.getWidth() / 2 - fontMetrics3.stringWidth(string3) / 2, 176);
                graphics2D.dispose();
            }
        };
        jPanel.setPreferredSize(new Dimension(460, 220));
        jWindow.setContentPane(jPanel);
        jWindow.pack();
        jWindow.setLocationRelativeTo(null);
        jWindow.setVisible(true);
        jPanel.addMouseListener(new MouseAdapter(){

            @Override
            public void mouseClicked(MouseEvent mouseEvent) {
                jWindow.dispose();
                jFrame.setVisible(true);
                if (WelcomePanel.needWelcome()) {
                    cards.show(root, "welcome");
                } else {
                    Main.maybeNotice();
                }
            }
        });
        Timer timer = new Timer(900, new ActionListener(){

            @Override
            public void actionPerformed(ActionEvent actionEvent) {
                ((Timer)actionEvent.getSource()).stop();
                if (jWindow.isVisible()) {
                    jWindow.dispose();
                }
                jFrame.setVisible(true);
                if (WelcomePanel.needWelcome()) {
                    cards.show(root, "welcome");
                } else {
                    Main.maybeNotice();
                }
            }
        });
        timer.setRepeats(false);
        timer.start();
    }

    static void maybeNotice() {
        if (noticeChecked) {
            return;
        }
        Main.startPeers();
        noticeChecked = true;
        SwingUtilities.invokeLater(new Runnable(){

            @Override
            public void run() {
                UpdateNotice.showIfNeeded(frame);
            }
        });
    }

    public static void showWelcome() {
        if (gamePanel != null) {
            root.remove(gamePanel);
            gamePanel = null;
        }
        if (menuPanel != null) {
            menuPanel.stopMenuMusic();
        }
        cards.show(root, "welcome");
        frame.setTitle("\u4e94\u4e2d\u88c5\u5907\u724c");
    }

    public static void showMenu() {
        if (gamePanel != null) {
            Net net = gamePanel.netRef();
            if (net != null) {
                net.stop();
            }
            root.remove(gamePanel);
            gamePanel = null;
        }
        menuPanel.refresh();
        cards.show(root, "menu");
        PeerBus.get().setState(1, "", 0);
        Main.maybeNotice();
        menuPanel.startMenuMusic();
        frame.setTitle("\u4e94\u4e2d\u88c5\u5907\u724c");
    }

    public static void showGame(int n, boolean bl) {
        if (menuPanel != null) {
            menuPanel.stopMenuMusic();
        }
        gamePanel = new GamePanel(n, bl);
        root.add((Component)gamePanel, "game");
        cards.show(root, "game");
        frame.setTitle("\u4e94\u4e2d\u88c5\u5907\u724c \u00b7 \u5bf9\u5c40");
    }

    public static void showGame(Game game) {
        if (menuPanel != null) {
            menuPanel.stopMenuMusic();
        }
        if (gamePanel != null) {
            root.remove(gamePanel);
            gamePanel = null;
        }
        GamePanel.pendingResume = game;
        gamePanel = new GamePanel(1, false);
        root.add((Component)gamePanel, "game");
        cards.show(root, "game");
        frame.setTitle("\u4e94\u4e2d\u88c5\u5907\u724c \u00b7 \u5bf9\u5c40\uff08\u6b8b\u5c40\uff09");
    }

    public static void showOnlineGame(Net net, int n, String string, int n2) {
        if (menuPanel != null) {
            menuPanel.stopMenuMusic();
        }
        if (gamePanel != null) {
            Net net2 = gamePanel.netRef();
            root.remove(gamePanel);
            gamePanel = null;
            if (net2 != null && net2 != net) {
                net2.stop();
            }
        }
        gamePanel = new GamePanel(net, n, string, n2);
        root.add((Component)gamePanel, "game");
        cards.show(root, "game");
        frame.setTitle("\u4e94\u4e2d\u88c5\u5907\u724c \u00b7 \u8054\u673a\u5bf9\u5c40");
    }

    public static void showLobby() {
        LobbyPanel lobbyPanel;
        if (menuPanel != null) {
            menuPanel.stopMenuMusic();
        }
        Main.lobbyPanel = lobbyPanel = new LobbyPanel();
        root.add((Component)lobbyPanel, "lobby");
        cards.show(root, "lobby");
        frame.setTitle("\u4e94\u4e2d\u88c5\u5907\u724c \u00b7 \u8054\u673a\u5bf9\u6218");
    }

    public static void showLobbyJoin(final String string) {
        Main.showLobby();
        final LobbyPanel lobbyPanel = Main.lobbyPanel;
        if (lobbyPanel != null && string != null && string.length() > 0) {
            SwingUtilities.invokeLater(new Runnable(){

                @Override
                public void run() {
                    lobbyPanel.joinCloudByCode(string);
                }
            });
        }
    }

    public static void showDraw() {
        DrawPanel.show(frame);
        menuPanel.refresh();
    }

    public static void showActivity() {
        if (menuPanel != null) {
            menuPanel.stopMenuMusic();
        }
        ActivityPanel activityPanel = new ActivityPanel();
        root.add((Component)activityPanel, "activity");
        cards.show(root, "activity");
    }

    public static void showCodex() {
        if (menuPanel != null) {
            menuPanel.stopMenuMusic();
        }
        CodexPanel codexPanel = new CodexPanel();
        root.add((Component)codexPanel, "codex");
        cards.show(root, "codex");
    }

    public static void showProfile() {
        if (menuPanel != null) {
            menuPanel.stopMenuMusic();
        }
        ProfilePanel profilePanel = new ProfilePanel();
        root.add((Component)profilePanel, "profile");
        cards.show(root, "profile");
    }

    public static void showMarket() {
        if (menuPanel != null) {
            menuPanel.stopMenuMusic();
        }
        MarketPanel marketPanel = new MarketPanel();
        root.add((Component)marketPanel, "market");
        cards.show(root, "market");
    }

    public static void showAccount() {
        if (menuPanel != null) {
            menuPanel.stopMenuMusic();
        }
        AccountPanel accountPanel = new AccountPanel();
        root.add((Component)accountPanel, "account");
        cards.show(root, "account");
    }

    public static void showLab() {
        if (menuPanel != null) {
            menuPanel.stopMenuMusic();
        }
        LabPanel labPanel = new LabPanel();
        root.add((Component)labPanel, "lab");
        cards.show(root, "lab");
    }

    public static void showMode() {
        if (menuPanel != null) {
            menuPanel.stopMenuMusic();
        }
        ModePanel modePanel = new ModePanel();
        root.add((Component)modePanel, "mode");
        cards.show(root, "mode");
    }

    public static void toast(String string) {
        try {
            if (frame == null || string == null || string.length() == 0) {
                return;
            }
            final JWindow jWindow = new JWindow(frame);
            final String string2 = string;
            JPanel jPanel = new JPanel(){

                @Override
                protected void paintComponent(Graphics graphics) {
                    Graphics2D graphics2D = (Graphics2D)graphics.create();
                    graphics2D.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    graphics2D.setColor(new Color(34, 38, 51));
                    graphics2D.fillRoundRect(0, 0, this.getWidth(), this.getHeight(), 12, 12);
                    graphics2D.setColor(new Color(58, 64, 82));
                    graphics2D.drawRoundRect(0, 0, this.getWidth() - 1, this.getHeight() - 1, 12, 12);
                    graphics2D.setColor(new Color(232, 238, 248));
                    graphics2D.setFont(this.getFont().deriveFont(12.5f));
                    FontMetrics fontMetrics = graphics2D.getFontMetrics();
                    graphics2D.drawString(string2, (this.getWidth() - fontMetrics.stringWidth(string2)) / 2, (this.getHeight() + fontMetrics.getAscent() - fontMetrics.getDescent()) / 2);
                    graphics2D.dispose();
                }
            };
            jPanel.setOpaque(false);
            FontMetrics fontMetrics = jPanel.getFontMetrics(jPanel.getFont().deriveFont(12.5f));
            int n = fontMetrics.stringWidth(string) + 34;
            int n2 = 38;
            jPanel.setPreferredSize(new Dimension(n, n2));
            jWindow.setContentPane(jPanel);
            jWindow.pack();
            jWindow.setLocation(frame.getX() + (frame.getWidth() - n) / 2, frame.getY() + frame.getHeight() - n2 - 46);
            jWindow.setAlwaysOnTop(true);
            jWindow.setVisible(true);
            Timer timer = new Timer(2000, new ActionListener(){

                @Override
                public void actionPerformed(ActionEvent actionEvent) {
                    jWindow.dispose();
                }
            });
            timer.setRepeats(false);
            timer.start();
        }
        catch (Throwable throwable) {
            // empty catch block
        }
    }

    static void showInvite(String string, String string2, final String string3, int n) {
        String string4 = string2 == null || string2.length() == 0 ? string : string2;
        final JDialog jDialog = new JDialog(frame, "\u597d\u53cb\u9080\u8bf7", true);
        jDialog.setUndecorated(true);
        JPanel jPanel = new JPanel();
        jPanel.setBackground(new Color(20, 23, 29));
        jPanel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(255, 255, 255, 48), 1), BorderFactory.createEmptyBorder(18, 22, 16, 22)));
        jPanel.setLayout(new BoxLayout(jPanel, 1));
        JLabel jLabel = new JLabel("\u597d\u53cb\u9080\u8bf7");
        jLabel.setForeground(new Color(242, 246, 255));
        jLabel.setFont(jLabel.getFont().deriveFont(1, 17.0f));
        jLabel.setAlignmentX(0.0f);
        JLabel jLabel2 = new JLabel("<html><body style='width:300px'>" + string4 + " \u558a\u4f60\u4e00\u8d77\u6253\u724c\uff0c\u623f\u95f4\u53f7 <b>" + string3 + "</b>\uff08" + FriendsPanel.modeName(n) + "\uff09</body></html>");
        jLabel2.setForeground(new Color(174, 182, 198));
        jLabel2.setFont(jLabel2.getFont().deriveFont(12.5f));
        jLabel2.setAlignmentX(0.0f);
        jLabel2.setBorder(BorderFactory.createEmptyBorder(10, 0, 16, 0));
        jPanel.add(jLabel);
        jPanel.add(jLabel2);
        JPanel jPanel2 = new JPanel();
        jPanel2.setOpaque(false);
        jPanel2.setLayout(new BoxLayout(jPanel2, 0));
        jPanel2.setAlignmentX(0.0f);
        UiButton uiButton = new UiButton("\u8fdb\u4ed6\u7684\u623f", new Color(240, 122, 24), new Runnable(){

            @Override
            public void run() {
                jDialog.dispose();
                Main.showLobbyJoin(string3);
            }
        });
        UiButton uiButton2 = new UiButton("\u5148\u4e0d\u53bb", new Color(51, 56, 72), new Runnable(){

            @Override
            public void run() {
                jDialog.dispose();
            }
        });
        jPanel2.add(uiButton);
        jPanel2.add(Box.createHorizontalStrut(10));
        jPanel2.add(uiButton2);
        jPanel.add(jPanel2);
        jDialog.setContentPane(jPanel);
        jDialog.pack();
        jDialog.setLocationRelativeTo(frame);
        jDialog.setVisible(true);
    }

    static void startPeers() {
        try {
            String string = Accounts.currentId();
            if (string == null || string.length() == 0) {
                return;
            }
            String string2 = "";
            Accounts.Acc acc = Accounts.current();
            if (acc != null && acc.name != null) {
                string2 = acc.name;
            }
            PeerBus peerBus = PeerBus.get();
            peerBus.start(string, string2);
            peerBus.setListener(new PeerBus.Listener(){

                @Override
                public void onPresence(String string, String string2, int n, String string3, int n2) {
                }

                @Override
                public void onRequest(String string, String string2) {
                    Main.toast((string2 == null || string2.length() == 0 ? string : string2) + " \u60f3\u52a0\u4f60\u4e3a\u597d\u53cb \u00b7 \u8054\u673a\u5bf9\u6218 \u2192 \u597d\u53cb");
                }

                @Override
                public void onAccepted(String string, String string2) {
                    Main.toast((string2 == null || string2.length() == 0 ? string : string2) + " \u901a\u8fc7\u4e86\u4f60\u7684\u597d\u53cb\u7533\u8bf7");
                }

                @Override
                public void onInvite(String string, String string2, String string3, int n) {
                    Main.showInvite(string, string2, string3, n);
                }

                @Override
                public void onConn(boolean bl) {
                }
            });
        }
        catch (Throwable throwable) {
            // empty catch block
        }
    }

    static class UiButton
    extends JComponent {
        private final String text;
        private final Color color;
        private final Runnable run;

        UiButton(String string, Color color, Runnable runnable) {
            this.text = string;
            this.color = color;
            this.run = runnable;
            int n = Math.max(96, string.length() * 15 + 28);
            this.setPreferredSize(new Dimension(n, 34));
            this.setMaximumSize(new Dimension(n, 34));
            this.setCursor(Cursor.getPredefinedCursor(12));
            this.addMouseListener(new MouseAdapter(){

                @Override
                public void mouseClicked(MouseEvent mouseEvent) {
                    if (run != null) {
                        run.run();
                    }
                }
            });
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D graphics2D = (Graphics2D)graphics.create();
            graphics2D.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics2D.setColor(this.color);
            graphics2D.fillRoundRect(0, 0, this.getWidth(), this.getHeight(), 11, 11);
            graphics2D.setColor(Color.WHITE);
            graphics2D.setFont(this.getFont().deriveFont(1, 12.5f));
            FontMetrics fontMetrics = graphics2D.getFontMetrics();
            graphics2D.drawString(this.text, (this.getWidth() - fontMetrics.stringWidth(this.text)) / 2, (this.getHeight() + fontMetrics.getAscent() - fontMetrics.getDescent()) / 2);
            graphics2D.dispose();
        }
    }
}
