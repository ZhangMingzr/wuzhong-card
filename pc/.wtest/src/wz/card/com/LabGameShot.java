package wz.card.com;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

/** 进一局实验室模式，截图确认自定义模式的牌堆和界面 */
public class LabGameShot {
    public static void main(String[] a) throws Exception {
        Store.setPref("wz_mode", "9");
        JFrame f = new JFrame("labgame");
        f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        GamePanel gp = new GamePanel(4, false);
        f.add(gp);
        f.setSize(1280, 760);
        f.setLocation(0, 0);
        f.setVisible(true);
        Thread.sleep(9000);
        BufferedImage img = new Robot().createScreenCapture(new Rectangle(f.getBounds()));
        File out = new File("/home/user/Doubao/chats/38449319190660098/wuzhong-pc/ui-shot/lab-game.png");
        ImageIO.write(img, "png", out);
        System.out.println("截图 " + out);
        System.exit(0);
    }
}
