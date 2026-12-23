package wz.card.com;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;

/** 验证：实验室重名牌不共用图，原版牌面不动 */
public class ArtIsolate {
    public static void main(String[] a) throws Exception {
        String baseId = null;
        for (CardDef d : CardLibrary.ALL) if ("板凳".equals(d.name)) baseId = d.id;
        System.out.println("原版板凳 id=" + baseId);
        BufferedImage before = Assets.card(baseId);
        System.out.println("原版有图 " + (before != null) + " 尺寸 " + (before == null ? "-" : before.getWidth() + "x" + before.getHeight()));

        Mods.Pack p = Mods.newPack("隔离测试");
        Mods.Card c1 = new Mods.Card();
        c1.id = Mods.newId("mod_"); c1.name = "板凳"; c1.type = "def"; c1.stars = 2; c1.val = 3; c1.copies = 2;
        Mods.Card c2 = new Mods.Card();
        c2.id = Mods.newId("mod_"); c2.name = "板凳"; c2.type = "attack"; c2.stars = 3; c2.val = 5; c2.copies = 2;
        p.cards.add(c1); p.cards.add(c2);
        Mods.save();
        System.out.println("两张同名牌没贴图: " + Assets.card(c1.id) + " / " + Assets.card(c2.id));

        // 只给第一张贴一张红图
        BufferedImage red = new BufferedImage(300, 400, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = red.createGraphics();
        g.setColor(Color.RED); g.fillRect(0, 0, 300, 400); g.dispose();
        File tmp = File.createTempFile("red", ".png");
        javax.imageio.ImageIO.write(red, "png", tmp);
        System.out.println("存图 " + Mods.saveCardImage(p.id, c1.id, tmp));
        Assets.dropCardCaches();
        BufferedImage a1 = Assets.card(c1.id), a2 = Assets.card(c2.id);
        System.out.println("第一张有自己图 " + (a1 != null) + " 第二张仍无 " + (a2 == null));
        BufferedImage after = Assets.card(baseId);
        System.out.println("原版板凳没变 " + (after != null && after.getWidth() == before.getWidth() && after.getHeight() == before.getHeight()));
    }
}
