package wz.card.com;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.*;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;

/** 点右键菜单里的「粘贴图片」验证落图 */
public class MenuPaste {
    static JLabel target;
    static void walk(Component c) {
        if (c instanceof JLabel) {
            JLabel l = (JLabel) c;
            if (l.getText() != null && l.getText().contains("贴图")) target = l;
        }
        if (c instanceof Container) for (Component k : ((Container) c).getComponents()) walk(k);
    }

    public static void main(String[] a) throws Exception {
        Mods.Mode m = Mods.newMode("我的玩法A"); m.visible = true;
        Mods.Pack p = Mods.newPack("周五小卖部");
        Mods.Card c = new Mods.Card();
        c.id = Mods.newId("mod_"); c.name = "泡泡糖围攻"; c.type = "attack"; c.stars = 3; c.val = 4; c.copies = 2; c.text = "全场每人挨 4 点物理";
        p.cards.add(c); Mods.save(); Mods.saveModes(); Mods.setCurrentMode(m);

        JFrame f = new JFrame("mp");
        f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        LabPanel lp = new LabPanel();
        f.add(lp); f.setSize(1100, 700); f.setVisible(true);
        Thread.sleep(1000);

        Class<?> ce = null;
        for (Class<?> k : LabPanel.class.getDeclaredClasses()) if (k.getSimpleName().equals("CardEditor")) ce = k;
        java.lang.reflect.Constructor<?> cc = ce.getDeclaredConstructor(LabPanel.class, Mods.Pack.class, Mods.Card.class);
        cc.setAccessible(true);
        final Object ed = cc.newInstance(lp, p, c);
        final java.lang.reflect.Method sm = ed.getClass().getDeclaredMethod("show");
        sm.setAccessible(true);
        Thread th = new Thread(new Runnable() { public void run() { try { sm.invoke(ed); } catch (Exception e) { } } });
        th.setDaemon(true); th.start();
        Thread.sleep(1500);

        for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible()) walk(w);
        final JLabel lab = target;

        BufferedImage img = new BufferedImage(300, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(0x1F, 0x8A, 0x5A)); g.fillRect(0, 0, 300, 400);
        g.setColor(Color.WHITE); g.setFont(new Font("Dialog", Font.BOLD, 40)); g.drawString("右键粘贴", 60, 210);
        g.dispose();
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new Transferable() {
            public DataFlavor[] getTransferDataFlavors() { return new DataFlavor[]{DataFlavor.imageFlavor}; }
            public boolean isDataFlavorSupported(DataFlavor fl) { return DataFlavor.imageFlavor.equals(fl); }
            public Object getTransferData(DataFlavor fl) { return img; }
        }, null);

        SwingUtilities.invokeAndWait(new Runnable() {
            public void run() {
                MouseEvent me = new MouseEvent(lab, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(),
                        java.awt.event.InputEvent.META_DOWN_MASK, 60, 60, 1, true, MouseEvent.BUTTON3);
                for (java.awt.event.MouseListener ml : lab.getMouseListeners()) ml.mousePressed(me);
            }
        });
        Thread.sleep(700);
        JPopupMenu pop = null;
        for (java.awt.event.MouseListener ml : lab.getMouseListeners()) {
            for (java.lang.reflect.Field fl : ml.getClass().getDeclaredFields()) {
                if (fl.getType() == JPopupMenu.class) { fl.setAccessible(true); pop = (JPopupMenu) fl.get(ml); }
            }
        }
        System.out.println("拿到菜单 " + (pop != null) + (pop == null ? "" : " 项数 " + pop.getComponentCount()));
        MenuElement[] path = new MenuElement[0];
        if (pop != null) {
            final JMenuItem it = (JMenuItem) pop.getComponent(0);
            System.out.println("第一项文字 " + it.getText());
            SwingUtilities.invokeAndWait(new Runnable() { public void run() { it.doClick(30); } });
        }
        System.out.println("菜单路径长度 " + path.length);
        for (MenuElement me : path) System.out.println("  " + me.getClass().getSimpleName());
        if (path.length >= 2 && path[1] instanceof JMenuItem) {
            final JMenuItem it = (JMenuItem) path[1];
            System.out.println("第一项文字 " + it.getText());
            SwingUtilities.invokeAndWait(new Runnable() { public void run() { it.doClick(30); } });
        }
        Thread.sleep(1200);
        System.out.println("右键粘贴后牌上有图 " + (Mods.cardImage(c.id) != null));
        System.exit(0);
    }
}
