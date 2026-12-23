package wz.card.com;
import javax.swing.*;
public class PanelTest2 {
    public static void main(String[] a) throws Exception {
        JFrame f = new JFrame("PT");
        f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        GamePanel gp = new GamePanel(4, false);
        f.add(gp);
        f.setSize(1100, 700);
        f.setVisible(true);
        Thread.sleep(7000);
        System.out.println("panel ok");
    }
}
