package wz.card.com;

import java.util.ArrayList;
import java.util.List;

/** 检查每张牌都有牌面，以及实验室里同名牌能借到原图 */
public class ArtCheck {
    public static void main(String[] a) {
        List<String> miss = new ArrayList<String>();
        int n = 0;
        for (CardDef d : CardLibrary.ALL) {
            if (d == null) continue;
            n++;
            if (Assets.card(d.id) == null) miss.add(d.id + "/" + d.name);
        }
        System.out.println("内置牌 " + n + " 张，缺图 " + miss.size() + " 张 " + miss);

        Mods.Pack p = Mods.newPack("借图测试");
        Mods.Card c = new Mods.Card();
        c.id = Mods.newId("mod_");
        c.name = "板凳";
        c.type = "def"; c.stars = 2; c.val = 3; c.copies = 2;
        p.cards.add(c);
        Mods.save();
        System.out.println("自定义牌借到图: " + (Assets.card(c.id) != null) + "（按名找 板凳）");

        Mods.Card c2 = new Mods.Card();
        c2.id = Mods.newId("mod_");
        c2.name = "根本不存在的牌";
        p.cards.add(c2);
        Mods.save();
        System.out.println("完全没图的牌返回: " + Assets.card(c2.id));
    }
}
