package wz.card.com;
import javax.swing.*;
public class PanelTest3 {
    public static void main(String[] a) throws Exception {
        final JFrame f = new JFrame("PT3");
        SwingUtilities.invokeAndWait(new Runnable() { public void run() {
            f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            GamePanel gp = new GamePanel(4, false);
            f.add(gp);
            f.setSize(1110, 720);
            f.setVisible(true);
            f.setAlwaysOnTop(true);
        }});
        Thread.sleep(5000);
        System.out.println("panel ok");
    }
}
