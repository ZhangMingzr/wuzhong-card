package wz.card.com;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

/** 实验室里起一张「板凳」，看手牌是不是直接用了原牌面 */
public class LabArtShot {
    public static void main(String[] a) throws Exception {
        Mods.Pack p = Mods.newPack("同名牌测试");
        Mods.Card c = new Mods.Card();
        c.id = Mods.newId("mod_");
        c.name = "板凳"; c.type = "def"; c.stars = 2; c.val = 3; c.copies = 6; c.text = "测试";
        p.cards.add(c);
        Mods.Mode m = Mods.newMode("借图模式");
        m.players = 4; m.hp = 15; m.startHand = 6; m.packOnly = true; m.packId = p.id;
        Mods.save(); Mods.saveModes(); Mods.setCurrentMode(m);
        Store.setPref("wz_mode", "9");

        JFrame f = new JFrame("art");
        f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        f.add(new GamePanel(4, false));
        f.setSize(1280, 760);
        f.setLocation(0, 0);
        f.setVisible(true);
        Thread.sleep(9000);
        BufferedImage img = new Robot().createScreenCapture(new Rectangle(f.getBounds()));
        ImageIO.write(img, "png", new File("/home/user/Doubao/chats/38449319190660098/wuzhong-pc/ui-shot/lab-art.png"));
        System.out.println("shot ok");
        System.exit(0);
    }
}
