package wz.card.com;

import java.awt.Color;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import javax.imageio.ImageIO;
import javax.swing.ImageIcon;

/** 资源加载：牌图、背景、图标（classpath 内 /assets/）。 */
public class Assets {
    private static final Map<String, BufferedImage> IMG = new HashMap<String, BufferedImage>();
    private static final Map<String, ImageIcon> ICON = new HashMap<String, ImageIcon>();

    public static BufferedImage image(String path) {
        BufferedImage b = IMG.get(path);
        if (b != null) return b;
        try {
            InputStream is = Assets.class.getResourceAsStream(path);
            if (is == null) return null;
            b = ImageIO.read(is);
            is.close();
        } catch (Exception e) { b = null; }
        IMG.put(path, b);
        return b;
    }

    /** 牌图：按 id 找，自动识别 png/jpg；实验室自定义牌直接读玩家自己传的图 */
    public static BufferedImage card(String id) {
        BufferedImage b = image("/assets/cards/" + id + ".png");
        if (b == null) b = image("/assets/cards/" + id + ".jpg");
        if (b == null) b = Mods.cardImage(id);
        // 实验室的牌只认自己贴的那张图：重名的牌各用各的，原版牌面一律不动
        return b;
    }

    /** 自定义牌换了牌面图之后，把缩略图缓存清掉，不然界面还是旧图 */
    public static void dropCardCaches() {
        IMG.clear();
        ICON.clear();
    }

    public static ImageIcon cardIcon(String id, int w, int h) {
        String key = id + "@" + w + "x" + h;
        ImageIcon ic = ICON.get(key);
        if (ic != null) return ic;
        BufferedImage b = card(id);
        if (b == null) return null;
        // 按原图比例等比缩放，居中放进 w×h，避免牌面被拉扁/压窄
        double src = b.getWidth() / (double) b.getHeight();
        double dst = w / (double) h;
        int tw = w, th = h;
        if (src > dst) th = Math.max(1, (int) Math.round(w / src));
        else tw = Math.max(1, (int) Math.round(h * src));
        BufferedImage out = new BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = out.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(b, (w - tw) / 2, (h - th) / 2, tw, th, null);
        g.dispose();
        ic = new ImageIcon(out);
        ICON.put(key, ic);
        return ic;
    }

    public static ImageIcon icon(String path, int w, int h) {
        String key = path + "@" + w + "x" + h;
        ImageIcon ic = ICON.get(key);
        if (ic != null) return ic;
        BufferedImage b = image(path);
        if (b == null) return null;
        ic = new ImageIcon(b.getScaledInstance(w, h, java.awt.Image.SCALE_SMOOTH));
        ICON.put(key, ic);
        return ic;
    }
}
