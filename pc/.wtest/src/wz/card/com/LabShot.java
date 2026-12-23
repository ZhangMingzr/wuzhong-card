package wz.card.com;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import javax.imageio.ImageIO;

/** 实验室界面截图：整合包列表、牌格、牌编辑器、我的模式 */
public class LabShot {
    static JFrame f;

    static void shot(String name, int w, int h, long wait) throws Exception {
        f.setSize(w, h);
        f.validate();
        Thread.sleep(wait);
        Robot r = new Robot();
        Rectangle rr = new Rectangle(f.getX(), f.getY(), f.getWidth(), f.getHeight());
        File out = new File("/home/user/Doubao/chats/38449319190660098/wuzhong-pc/ui-shot/" + name + ".png");
        out.getParentFile().mkdirs();
        ImageIO.write(r.createScreenCapture(rr), "png", out);
        System.out.println("截图 " + out + " " + w + "x" + h);
    }

    public static void main(String[] a) throws Exception {
        // 造数据：一个包 3 张牌 + 一个可见自定义模式
        Mods.Mode m = Mods.newMode("我的玩法A");
        m.players = 4; m.hp = 15; m.handCap = 9; m.startHand = 6; m.packOnly = true;
        Mods.Pack p = Mods.newPack("周五小卖部");
        for (String n : new String[]{"泡泡糖围攻", "课桌加锁", "广播体操"}) {
            Mods.Card c = new Mods.Card();
            c.id = Mods.newId("mod_");
            c.name = n; c.type = n.startsWith("课桌") ? "def" : "attack";
            c.stars = 3; c.val = 4; c.copies = 2; c.text = "测试说明";
            p.cards.add(c);
        }
        Mods.save();
        m.packId = p.id;
        Mods.saveModes();
        Mods.setCurrentMode(m);

        f = new JFrame("Lab");
        f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        LabPanel lp = new LabPanel();
        f.add(lp);
        f.setSize(1280, 800);
        f.setLocation(0, 0);
        f.setVisible(true);
        shot("lab-packs", 1280, 800, 2200);

        java.lang.reflect.Field vf = LabPanel.class.getDeclaredField("view");
        vf.setAccessible(true);
        java.lang.reflect.Field pf = LabPanel.class.getDeclaredField("curPackId");
        pf.setAccessible(true);
        java.lang.reflect.Method rf = LabPanel.class.getDeclaredMethod("refresh");
        rf.setAccessible(true);
        vf.set(lp, 1);
        pf.set(lp, p.id);
        rf.invoke(lp);
        shot("lab-cards", 1280, 800, 1500);

        // 打开牌编辑器
        Class<?> ce = null;
        for (Class<?> k : LabPanel.class.getDeclaredClasses()) if (k.getSimpleName().equals("CardEditor")) ce = k;
        java.lang.reflect.Constructor<?> cc = ce.getDeclaredConstructor(LabPanel.class, Mods.Pack.class, Mods.Card.class);
        cc.setAccessible(true);
        Object ed = cc.newInstance(lp, p, p.cards.get(0));
        java.lang.reflect.Method sm = ed.getClass().getDeclaredMethod("show");
        sm.setAccessible(true);
        final Object edf = ed;
        final java.lang.reflect.Method smf = sm;
        Thread th = new Thread(new Runnable() {
            public void run() {
                try { smf.invoke(edf); } catch (Exception ex) { ex.printStackTrace(); }
            }
        });
        th.setDaemon(true);
        th.start();
        shot("lab-editor", 1280, 800, 1800);
        for (java.awt.Window w : java.awt.Window.getWindows()) if (w instanceof JDialog) w.dispose();
        Thread.sleep(400);

        vf.set(lp, 2);
        rf.invoke(lp);
        shot("lab-modes", 1280, 800, 1500);
        System.out.println("done");
        System.exit(0);
    }
}
