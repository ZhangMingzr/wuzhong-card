package wz.card.com;

import org.junit.Test;
import java.lang.reflect.Field;
import static org.junit.Assert.*;

/** 新批 53 张必须全部存在于牌库，市场置顶表里不能有拼错的 id。 */
public class MarketNewBatchTest {

    @Test
    public void everyPinnedIdExists() throws Exception {
        Field f = MarketActivity.class.getDeclaredField("NEW_IDS");
        f.setAccessible(true);
        String[] ids = (String[]) f.get(null);
        assertEquals("新批应为 53 张", 53, ids.length);
        for (String id : ids) {
            CardDef d = CardLibrary.byId(id);
            assertNotNull("市场置顶的 id 在牌库里找不到：" + id, d);
            assertFalse("虚拟牌不该上市场：" + id, d.virtual);
        }
    }

    /** 上批清洁系列 6 张继续置顶、继续挂「新上架」，不能因为出新批就撤掉。 */
    @Test
    public void prevBatchStaysPinned() throws Exception {
        Field f = MarketActivity.class.getDeclaredField("PREV_IDS");
        f.setAccessible(true);
        String[] ids = (String[]) f.get(null);
        assertEquals("上批清洁系列应为 6 张", 6, ids.length);
        for (String id : ids) {
            CardDef d = CardLibrary.byId(id);
            assertNotNull("上批置顶的 id 在牌库里找不到：" + id, d);
            assertFalse("虚拟牌不该上市场：" + id, d.virtual);
        }
    }
}
