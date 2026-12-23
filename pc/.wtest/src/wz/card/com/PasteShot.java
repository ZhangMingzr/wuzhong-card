package wz.card.com;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.*;
import java.awt.image.BufferedImage;
import java.io.File;

/** 验证 Ctrl+V 把剪贴板图片贴到牌上，并截牌编辑器 */
public class PasteShot {
    public static void main(String[] a) throws Exception {
        Mods.Mode m = Mods.newMode("我的玩法A");
        m.visible = true;
        Mods.Pack p = Mods.newPack("周五小卖部");
        Mods.Card c = new Mods.Card();
        c.id = Mods.newId("mod_");
        c.name = "泡泡糖围攻"; c.type = "attack"; c.stars = 3; c.val = 4; c.copies = 2; c.text = "测试说明";
        p.cards.add(c);
        Mods.save(); Mods.saveModes(); Mods.setCurrentMode(m);

        JFrame f = new JFrame("paste");
        f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        LabPanel lp = new LabPanel();
        f.add(lp);
        f.setSize(1280, 800);
        f.setLocation(0, 0);
        f.setVisible(true);
        Thread.sleep(1500);

        Class<?> ce = null;
        for (Class<?> k : LabPanel.class.getDeclaredClasses()) if (k.getSimpleName().equals("CardEditor")) ce = k;
        java.lang.reflect.Constructor<?> cc = ce.getDeclaredConstructor(LabPanel.class, Mods.Pack.class, Mods.Card.class);
        cc.setAccessible(true);
        final Object ed = cc.newInstance(lp, p, c);
        final java.lang.reflect.Method sm = ed.getClass().getDeclaredMethod("show");
        sm.setAccessible(true);
        Thread t = new Thread(new Runnable() {
            public void run() { try { sm.invoke(ed); } catch (Exception ex) { ex.printStackTrace(); } }
        });
        t.setDaemon(true); t.start();
        Thread.sleep(1500);

        // 剪贴板放一张竖版彩图
        BufferedImage img = new BufferedImage(600, 800, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setPaint(new GradientPaint(0, 0, new Color(0x2B, 0x59, 0xC8), 600, 800, new Color(0xE8, 0x4A, 0x7A)));
        g.fillRect(0, 0, 600, 800);
        g.setColor(Color.WHITE); g.setFont(new Font("Dialog", Font.BOLD, 60));
        g.drawString("粘贴测试", 150, 420);
        g.dispose();
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.Transferable() {
            public DataFlavor[] getTransferDataFlavors() { return new DataFlavor[]{DataFlavor.imageFlavor}; }
            public boolean isDataFlavorSupported(DataFlavor f) { return DataFlavor.imageFlavor.equals(f); }
            public Object getTransferData(DataFlavor f) { return img; }
        }, null);
        Thread.sleep(400);

        // 触发弹窗里的 Ctrl+V 动作
        JDialog dlg = null;
        for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible()) dlg = (JDialog) w;
        final JDialog fd = dlg;
        SwingUtilities.invokeAndWait(new Runnable() {
            public void run() {
                Action act = fd.getRootPane().getActionMap().get("wz-paste-pic");
                System.out.println("动作找到: " + (act != null));
                if (act != null) act.actionPerformed(new java.awt.event.ActionEvent(fd, 0, "paste"));
            }
        });
        Thread.sleep(1200);
        System.out.println("牌上有图了: " + (Mods.cardImage(c.id) != null));

        BufferedImage shot = new Robot().createScreenCapture(new Rectangle(f.getBounds()));
        ImageIO.write(shot, "png", new File("/home/user/Doubao/chats/38449319190660098/wuzhong-pc/ui-shot/lab-paste.png"));
        System.out.println("截图完成");
        System.exit(0);
    }
}
