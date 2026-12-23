package wz.card.com;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

/** 截「贴图粘贴或拖拽到此处」的空牌位，再截一张贴好图的 */
public class DropShot {
    static void walk(Component c, int d) {
        if (c instanceof JLabel) {
            JLabel l = (JLabel) c;
            if (l.getText() != null && l.getText().contains("贴图")) {
                System.out.println("找到牌位 label 位置 " + l.getLocationOnScreen() + " 尺寸 " + l.getSize());
            }
        }
        if (c instanceof Container) for (Component k : ((Container) c).getComponents()) walk(k, d + 1);
    }

    public static void main(String[] a) throws Exception {
        Mods.Mode m = Mods.newMode("我的玩法A");
        m.visible = true;
        Mods.Pack p = Mods.newPack("周五小卖部");
        Mods.Card c = new Mods.Card();
        c.id = Mods.newId("mod_");
        c.name = "泡泡糖围攻"; c.type = "attack"; c.stars = 3; c.val = 4; c.copies = 2; c.text = "全场每人挨 4 点物理";
        p.cards.add(c);
        Mods.save(); Mods.saveModes(); Mods.setCurrentMode(m);

        JFrame f = new JFrame("drop");
        f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        LabPanel lp = new LabPanel();
        f.add(lp);
        f.setSize(1280, 800);
        f.setLocation(0, 0);
        f.setVisible(true);
        Thread.sleep(1200);

        Class<?> ce = null;
        for (Class<?> k : LabPanel.class.getDeclaredClasses()) if (k.getSimpleName().equals("CardEditor")) ce = k;
        java.lang.reflect.Constructor<?> cc = ce.getDeclaredConstructor(LabPanel.class, Mods.Pack.class, Mods.Card.class);
        cc.setAccessible(true);
        final Object ed = cc.newInstance(lp, p, c);
        final java.lang.reflect.Method sm = ed.getClass().getDeclaredMethod("show");
        sm.setAccessible(true);
        Thread th = new Thread(new Runnable() { public void run() { try { sm.invoke(ed); } catch (Exception e) { } } });
        th.setDaemon(true); th.start();
        Thread.sleep(1800);

        for (Window w : Window.getWindows()) {
            if (w instanceof JDialog) {
                walk(w, 0);
            }
        }
        BufferedImage shot = new Robot().createScreenCapture(new Rectangle(f.getBounds()));
        File out1 = new File("/home/user/Doubao/chats/38449319190660098/wuzhong-pc/ui-shot/lab-drop.png");
        ImageIO.write(shot, "png", out1);

        // 裁一张图位特写
        ImageIO.write(shot.getSubimage(230, 95, 700, 250), "png",
                new File("/home/user/Doubao/chats/38449319190660098/wuzhong-pc/ui-shot/lab-drop-zoom.png"));
        System.out.println("截图完成 " + out1);
        System.exit(0);
    }
}
