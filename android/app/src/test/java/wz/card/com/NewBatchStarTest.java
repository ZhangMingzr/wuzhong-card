package wz.card.com;

import org.junit.Test;
import static org.junit.Assert.*;

/** 新批 53 张的星级口径（2026-12-17 用户口述定稿），防止后面改牌时被顺手改掉。 */
public class NewBatchStarTest {

    private static final Object[] TABLE = {
        "qingtongjue", 5, "quqibaobaolong2", 5, "xianka", 4, "xueshenghui", 5,
        "simujieding", 5, "guangbokongzhiqi", 5, "shiyiyangdeshanzi", 5, "mingzigaizhang", 4,
        "shubao", 4, "xiaojingyushuaipao", 1, "luntai", 4, "xiaochao", 3,
        "zhuangxuedemiantao", 5, "diaogouchi", 4, "zhengguan", 4, "bandeng", 2,
        "miehuoqi", 3, "qixiaoxiaoqi", 3, "shiyiyangdecilei", 4, "jingyinerjipro", 4,
        "xianglongzhapian", 5, "paizhuozi", 5, "sibangxiechoushui", 4, "men", 3,
        "jiaodai", 3, "shanzipro", 4, "liuzhongzhanqi", 5, "shengqidejingboyu", 4,
        "tieshixinqiu", 5, "tianruidemaozi", 5, "xiangpao", 2, "chengnanlaohu", 4,
        "huangjinzhujieshe", 3, "chaojizhifeiji", 3, "zhifeiji", 1, "fenkeng", 4,
        "mixuebingbingnaicha", 2, "tangzhi", 3, "luzhang", 4, "zuhefangbaodun", 5,
        "shiyiyangdepaocaoyinyue", 5, "chaojimianshoutao", 5, "cileipro", 5, "shouji", 5,
        "fangzhajinyuapp", 3, "wawayu", 0, "meidianzhongbiao", 3, "wawayu2", 5,
        "tuolaji", 3, "qiche", 4, "chaojixiaosuda", 5, "diansanlun", 2,
        "sanzhuangxiaosuda", 3
    };

    @Test
    public void starTableMatchesVerdict() {
        assertEquals("表里应是 53 张", 53, TABLE.length / 2);
        for (int i = 0; i < TABLE.length; i += 2) {
            String id = (String) TABLE[i];
            int stars = (Integer) TABLE[i + 1];
            CardDef d = CardLibrary.byId(id);
            assertNotNull("牌库里找不到：" + id, d);
            assertEquals("【" + d.name + "】星级不对", stars, d.stars);
        }
    }

    /** 零星牌市场价 0（娃娃鱼），不能出现负数价 */
    @Test
    public void zeroStarIsFree() {
        CardDef d = CardLibrary.byId("wawayu");
        assertEquals(0, d.stars);
        assertEquals(0, Store.marketPrice(d));
        assertEquals(0, Store.sellPrice(d));
    }
}