package wz.card.com;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** 题库自检：题量充足，每题题干非空、选项至少 2 个、正确位置有效。 */
public class QuizBankTest {

    @Test
    public void bankOk() {
        List<QuizBank.Item> all = QuizBank.all();
        assertTrue("题库不能为空", all.size() > 100);
        int rule = 0, card = 0;
        for (QuizBank.Item it : all) {
            assertNotNull(it.id);
        assertNotNull(it.stem);
        assertTrue("题干非空: " + it.id, it.stem.trim().length() > 0);
        assertTrue("选项至少 2 个: " + it.id, it.options.length >= 2);
        assertTrue("正确位置有效: " + it.id, it.answer >= 0 && it.answer < it.options.length);
        if (it.id.startsWith("rule:")) rule++; else card++;
        }
        System.out.println("题库总数=" + all.size() + " 规则题=" + rule + " 牌题=" + card);
        assertTrue("规则题与牌题都要有", rule > 0 && card > 0);
    }
}
