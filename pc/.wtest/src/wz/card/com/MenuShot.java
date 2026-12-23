package wz.card.com;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

/** 主菜单截图：确认「实验室」这行和自定义模式格 */
public class MenuShot {
    public static void main(String[] a) throws Exception {
        Mods.Mode m = Mods.newMode("我的玩法A");
        m.players = 4; m.hp = 15; m.handCap = 9; m.startHand = 6;
        m.visible = true;
        Mods.saveModes();
        Mods.setCurrentMode(m);
        Store.setPref("wz_mode", "9");
        Store.setPref("wz_update_notice", "9");

        JFrame f = new JFrame("menu");
        f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        MenuPanel mp = new MenuPanel();
        f.setContentPane(mp);
        f.setSize(1280, 720);
        f.setLocation(0, 0);
        f.setVisible(true);
        Thread.sleep(2500);
        BufferedImage img = new Robot().createScreenCapture(new Rectangle(f.getBounds()));
        File out = new File("/home/user/Doubao/chats/38449319190660098/wuzhong-pc/ui-shot/menu-lab.png");
        ImageIO.write(img, "png", out);
        System.out.println("截图 " + out + " tabs=" + MenuPanel.tabLabels().length);
        System.exit(0);
    }
}
