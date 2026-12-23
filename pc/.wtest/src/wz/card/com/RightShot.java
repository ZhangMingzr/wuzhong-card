package wz.card.com;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;

/** 右键图片区弹出菜单截图 */
public class RightShot {
    static JLabel target;

    static void walk(Component c) {
        if (c instanceof JLabel) {
            JLabel l = (JLabel) c;
            if (l.getText() != null && l.getText().contains("贴图")) target = l;
        }
        if (c instanceof Container) for (Component k : ((Container) c).getComponents()) walk(k);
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

        JFrame f = new JFrame("right");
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

        for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible()) walk(w);
        System.out.println("牌位: " + (target != null) + " " + (target == null ? "" : target.getLocationOnScreen()));
        if (target == null) System.exit(1);

        final JLabel lab = target;
        SwingUtilities.invokeAndWait(new Runnable() {
            public void run() {
                java.awt.Point pt = lab.getLocationOnScreen();
                int ex = 70, ey = 90;
                MouseEvent me = new MouseEvent(lab, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(),
                        java.awt.event.InputEvent.META_DOWN_MASK, ex, ey, 1, true, MouseEvent.BUTTON3);
                for (java.awt.event.MouseListener ml : lab.getMouseListeners()) ml.mousePressed(me);
            }
        });
        Thread.sleep(900);
        BufferedImage shot = new Robot().createScreenCapture(new Rectangle(f.getBounds()));
        ImageIO.write(shot, "png", new File("/home/user/Doubao/chats/38449319190660098/wuzhong-pc/ui-shot/lab-right.png"));
        System.out.println("截图完成");
        System.exit(0);
    }
}
