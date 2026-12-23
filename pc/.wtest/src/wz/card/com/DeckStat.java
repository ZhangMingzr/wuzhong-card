package wz.card.com;
import java.util.*;
public class DeckStat {
    public static void main(String[] a) {
        Game g = new Game();
        g.mode = 0;
        g.buildDeck();
        Map<String,Integer> cnt = new TreeMap<String,Integer>();
        int def = 0;
        List<String> defIds = new ArrayList<String>();
        for (CardDef c : g.deck) {
            cnt.put(c.id, cnt.containsKey(c.id) ? cnt.get(c.id)+1 : 1);
            if (Game.hasDefense(c)) { def++; defIds.add(c.id); }
        }
        System.out.println("牌堆总数=" + g.deck.size() + " 防御牌=" + def + " 占比=" + (100.0*def/g.deck.size()) + "%");
        String[] want = {"kouzhao","jingyin","lajitonggai","meiguodun","xiaopai","baisuishan","chuanranbing","book","xiuzhengdai","xiangpi"};
        for (String w : want) System.out.println("  " + w + " = " + (cnt.containsKey(w)?cnt.get(w):0));
        // 30 次重建，看这几张是否稳定出现
        int miss[] = new int[want.length];
        for (int t=0;t<30;t++){
            Game gg = new Game(); gg.mode=0; gg.buildDeck();
            Set<String> ids = new HashSet<String>();
            for (CardDef c : gg.deck) ids.add(c.id);
            for (int i=0;i<want.length;i++) if(!ids.contains(want[i])) miss[i]++;
        }
        System.out.print("30 次建牌堆里缺哪几张：");
        for (int i=0;i<want.length;i++) if(miss[i]>0) System.out.print(want[i]+"×"+miss[i]+" ");
        System.out.println();
        // 防御牌构成统计
        Map<String,Integer> dc = new TreeMap<String,Integer>();
        for (String id : defIds) dc.put(id, dc.containsKey(id)?dc.get(id)+1:1);
        System.out.println("防御牌构成：" + dc);
    }
}
