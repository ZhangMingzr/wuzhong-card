package wz.card.com;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Map;

import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

/** 仓库取牌对话框（4 列网格）。 */
public class WarehouseDialog {
    interface Picker { void picked(String sid); }

    private final Map<String, Integer> wh;
    private final Picker picker;
    /** 上次关窗口时滚到哪：取完牌再开接着看，不弹回最顶 */
    private static int lastScrollY = 0;
    private JScrollPane lastSp;

    WarehouseDialog(Map<String, Integer> wh, Picker picker) {
        this.wh = wh;
        this.picker = picker;
    }

    void open(Component parent) {
        JDialog dlg = new JDialog(Main.frame, "我的仓库（点牌取出，手牌不设上限）", true);

        JPanel grid = new JPanel(new java.awt.GridLayout(0, 4, 6, 6));
        grid.setBackground(new Color(0x15152A));
        final ArrayList<String> ids = new ArrayList<String>(wh.keySet());
        for (final String sid : ids) {
            CardDef d = Store.byId(sid);
            if (d == null) continue;
            JPanel cell = new JPanel(new FlowLayout(FlowLayout.CENTER, 2, 4));
            cell.setBackground(new Color(0x25254A));
            JLabel img = new JLabel(Assets.cardIcon(sid, 64, 82));
            cell.add(img);
            JLabel nm = new JLabel(d.name + " ×" + wh.get(sid));
            nm.setForeground(Color.WHITE);
            nm.setFont(nm.getFont().deriveFont(10f));
            cell.add(nm);
            cell.setPreferredSize(new Dimension(100, 140));
            cell.addMouseListener(new MouseAdapter() {
                public void mouseClicked(MouseEvent e) {
                    picker.picked(sid);
                    if (lastSp != null) lastScrollY = lastSp.getVerticalScrollBar().getValue();
                    dlg.dispose();
                }
            });
            grid.add(cell);
        }
        JScrollPane sp = new JScrollPane(grid);
        lastSp = sp;
        sp.getViewport().setBackground(new Color(0x15152A));
        sp.setPreferredSize(new Dimension(520, 420));
        dlg.setContentPane(sp);
        dlg.pack();
        dlg.setLocationRelativeTo(Main.frame);
        // 上次滚到哪就还停在哪
        sp.getViewport().setViewPosition(new java.awt.Point(0, lastScrollY));
        dlg.addWindowListener(new java.awt.event.WindowAdapter() {
            public void windowClosed(java.awt.event.WindowEvent e) {
                lastScrollY = sp.getVerticalScrollBar().getValue();
            }
        });
        dlg.setVisible(true);
    }
}
