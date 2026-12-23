package wz.card.com;

/** 统计铁实心球进牌堆的局数比例（验证 1% 口径） */
public class TieBallRate {
    public static void main(String[] a) {
        int n = a.length > 0 ? Integer.parseInt(a[0]) : 5000;
        int[] modes = {0, 1, 3, 6, 9};
        for (int m : modes) {
            int hit = 0;
            for (int i = 0; i < n; i++) {
                Game g = new Game();
                g.mode = m;
                g.buildDeck();
                int cnt = 0;
                for (CardDef c : g.deck) if ("tieshixinqiu".equals(c.id)) cnt++;
                if (cnt > 0) hit++;
                if (cnt > 1) throw new IllegalStateException("一张局里出现多张：" + cnt);
            }
            System.out.printf("模式 %d：%d/%d = %.2f%%%n", m, hit, n, 100.0 * hit / n);
        }
    }
}
