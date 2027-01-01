package wz.card.com;

import org.junit.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** 题库自检：题量充足，每题题干非空、选项至少 2 个、正确位置有效；星级题必须已移除。 */
public class QuizBankTest {

    @Test
    public void bankOk() {
        List<QuizBank.Item> all = QuizBank.all();
        assertTrue("题库不能为空", all.size() > 100);
        int rule = 0, card = 0;
        Map<String, Integer> byPrefix = new HashMap<String, Integer>();
        for (QuizBank.Item it : all) {
            assertNotNull(it.id);
        assertNotNull(it.stem);
        assertTrue("题干非空: " + it.id, it.stem.trim().length() > 0);
        assertTrue("选项至少 2 个: " + it.id, it.options.length >= 2);
        assertTrue("正确位置有效: " + it.id, it.answer >= 0 && it.answer < it.options.length);
        String p = it.id.substring(0, it.id.indexOf(':'));
        byPrefix.put(p, byPrefix.getOrDefault(p, 0) + 1);
        if (it.id.startsWith("rule:")) rule++; else card++;
        }
        System.out.println("题库总数=" + all.size() + " 规则题=" + rule + " 牌题=" + card + " 前缀=" + byPrefix);
        // 抽 3 轮看题型是否混合
        for (int k = 0; k < 3; k++) {
            List<QuizBank.Item> r = QuizBank.drawRound(10, new java.util.HashSet<String>());
            StringBuilder sb = new StringBuilder();
            for (QuizBank.Item it : r) {
                String p = it.id.substring(0, it.id.indexOf(':'));
                sb.append(p).append(',');
            }
            System.out.println("第" + k + "轮题型: " + sb);
        }
        for (QuizBank.Item it : all) {
            if (it.id.startsWith("gain:")) { System.out.println("GAIN 样例: " + it.stem + " | 正确=" + it.options[it.answer]); break; }
        }
        for (QuizBank.Item it : all) {
            if (it.id.startsWith("aoe:")) { System.out.println("AOE 样例: " + it.stem + " | 正确=" + it.options[it.answer]); break; }
        }
        assertTrue("规则题与牌题都要有", rule > 0 && card > 0);
        assertTrue("星级题必须已移除", !byPrefix.containsKey("star"));
        assertTrue("要有攻击属性题", byPrefix.containsKey("ele"));
        assertTrue("要有给牌题", byPrefix.containsKey("gain"));
        assertTrue("要有范围题", byPrefix.containsKey("aoe"));
    }
}
