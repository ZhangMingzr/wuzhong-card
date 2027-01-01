package wz.card.com;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * 模式专属技能过滤回归：非对应模式下 AI 不主动选、真人按钮不弹。
 * 覆盖扫雪装备 / 极寒追加 / 三国锦囊 / 大会议室擦桌·给清洁，通用技能在任何模式都不能被误挡。
 */
public class SkillModeBlockTest {

    private Skill skillById(String cardId, int skillIdx) {
        CardDef c = CardLibrary.byId(cardId);
        assertNotNull("牌存在: " + cardId, c);
        assertTrue("技能下标越界: " + cardId, skillIdx < c.skills.length);
        return c.skills[skillIdx];
    }

    @Test
    public void snowEquipOnlyInColdMode() {
        Skill chanche = skillById("chanche", 1);          // equip shovelChanche
        Skill shovelSnow = skillById("shijiaoqiao", 0);   // equip shovelSnow3
        for (Skill s : new Skill[]{chanche, shovelSnow}) {
            assertTrue("扫雪装备只在极寒(mode 1)可用", GameEngine.skillModeBlocked(1, s) == false);
            assertTrue("扫雪装备在其他模式被屏蔽", GameEngine.skillModeBlocked(0, s));
            assertTrue("扫雪装备在三国/会议室也被屏蔽", GameEngine.skillModeBlocked(7, s));
        }
    }

    @Test
    public void copperSlipIsSingleSkill() {
        CardDef c = CardLibrary.byId("tongxianquanzi");
        assertNotNull("牌存在: tongxianquanzi", c);
        assertEquals("铜线圈子只保留一个技能（滑倒不是可选技能）", 1, c.skills.length);
        Skill s = c.skills[0];
        assertTrue("带极寒滑倒标记 slipHp", s.slipHp > 0);
        assertFalse("普通模式不屏蔽，正常捆人", GameEngine.skillModeBlocked(0, s));
        assertFalse("极寒模式不屏蔽，可打出后自动滑倒", GameEngine.skillModeBlocked(1, s));
    }

    @Test
    public void sgSkillsOnlyInSanguoMode() {
        // 兵粮寸断 sgNoDraw / 借刀杀人 sgBorrow / 火烧连营 sgBurn / 三顾茅庐 sgDraft / 桃园结义 sgOath / 挟天子 sgNoWeiEarly
        String[] ids = {"bingliangduan", "jiedaosharen", "huoshaolianying", "sanguimaolu", "taoyuanjieyi", "xietianzi"};
        for (String id : ids) {
            CardDef c = CardLibrary.byId(id);
            assertNotNull("锦囊存在: " + id, c);
            Skill s = c.skills[0];
            assertTrue("三国技能在三国(mode 7)可用: " + id, GameEngine.skillModeBlocked(7, s) == false);
            assertTrue("三国技能在普通模式屏蔽: " + id, GameEngine.skillModeBlocked(0, s));
            assertTrue("三国技能在极寒模式屏蔽: " + id, GameEngine.skillModeBlocked(1, s));
        }
    }

    @Test
    public void meetingSkillsOnlyInMeetingMode() {
        Skill wipe = skillById("mabu", 2);                // wipeTable 擦桌子
        Skill clean = skillById("matong", 0);             // giveCleaning 给清洁道具
        for (Skill s : new Skill[]{wipe, clean}) {
            assertTrue("会议室技能在会议室(mode 8)可用", GameEngine.skillModeBlocked(8, s) == false);
            assertTrue("会议室技能在普通模式屏蔽", GameEngine.skillModeBlocked(0, s));
            assertTrue("会议室技能在极寒模式屏蔽", GameEngine.skillModeBlocked(1, s));
        }
    }

    @Test
    public void genericSkillsNeverBlocked() {
        // 遍历全牌库：除上述专属标记外，普通攻击/防御/功能/控制技能在任何模式都不被屏蔽
        int checked = 0;
        for (CardDef c : CardLibrary.ALL) {
            if (c == null || c.virtual || c.skills == null) continue;
            for (Skill s : c.skills) {
                if (s == null) continue;
                boolean modeSpecific = s.coldOnly
                        || s.sgNoDraw || s.sgBorrow || s.sgBurn || s.sgDraft || s.sgOath || s.sgNoWeiEarly
                        || s.wipeTable > 0 || s.giveCleaning
                        || "shovelSnow3".equals(s.eq) || "shovelChanche".equals(s.eq);
                if (modeSpecific) continue;
                for (int m = 0; m <= 9; m++) {
                    assertTrue("通用技能不应被屏蔽: " + c.name + " / " + s.text,
                            GameEngine.skillModeBlocked(m, s) == false);
                }
                checked++;
            }
        }
        assertTrue("至少抽查一批通用技能", checked > 200);
    }
}
