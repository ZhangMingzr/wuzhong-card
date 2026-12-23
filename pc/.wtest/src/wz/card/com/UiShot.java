package wz.card.com;
import javax.swing.*;
public class UiShot {
    public static void main(String[] a) throws Exception {
        int mode = a.length > 0 ? Integer.parseInt(a[0]) : 8;
        Store.setPref("wz_mode", String.valueOf(mode));
        JFrame f = new JFrame("Shot");
        f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        GamePanel gp = new GamePanel(4, false);
        f.add(gp);
        f.setSize(1280, 760);
        f.setVisible(true);
        Thread.sleep(9000);
        System.out.println("panel ok mode=" + mode + " players=" + gp.getComponentCount());
        f.dispose();
        System.exit(0);
    }
}
