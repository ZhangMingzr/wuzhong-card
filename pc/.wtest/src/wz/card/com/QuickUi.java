package wz.card.com;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

/** 快速确认市场 / 图鉴能显示实验室自定义牌，不崩 */
public class QuickUi {
    public static void main(String[] a) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {
            public void run() {
                try {
                    JFrame f = new JFrame("q");
                    f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
                    f.setLayout(new CardLayout());
                    MarketPanel m = new MarketPanel();
                    CodexPanel c = new CodexPanel();
                    f.add(m, "m");
                    f.add(c, "c");
                    f.setSize(1280, 800);
                    f.setLocation(0, 0);
                    f.setVisible(true);
                    Thread.sleep(2500);
                    BufferedImage img = new Robot().createScreenCapture(new Rectangle(f.getBounds()));
                    ImageIO.write(img, "png", new File("/home/user/Doubao/chats/38449319190660098/wuzhong-pc/ui-shot/market-lab.png"));
                    System.out.println("market ok");
                    ((CardLayout) f.getContentPane().getLayout()).show(f.getContentPane(), "c");
                    f.revalidate();
                    Thread.sleep(2000);
                    BufferedImage img2 = new Robot().createScreenCapture(new Rectangle(f.getBounds()));
                    ImageIO.write(img2, "png", new File("/home/user/Doubao/chats/38449319190660098/wuzhong-pc/ui-shot/codex-lab.png"));
                    System.out.println("codex ok");
                    System.exit(0);
                } catch (Throwable t) { t.printStackTrace(); System.exit(2); }
            }
        });
    }
}
