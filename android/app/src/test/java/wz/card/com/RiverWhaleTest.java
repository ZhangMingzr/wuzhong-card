package wz.card.com;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.lang.reflect.Method;
import java.util.Random;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** 河流战争：鲸博鱼/哭泣的鲸鱼不骑过河，自己的技能也不能掉水；主菜单专属牌只在自家模式出现 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class RiverWhaleTest {

    private boolean sinks(String id) throws Exception {
        Mods.appCtx = RuntimeEnvironment.getApplication();
        Game g = new Game();
        g.mode = 6;
        g.rng = new Random(1);
        Player p = new Player("我", false, 0);
        Player o = new Player("对手", true, 1);
        g.players.add(p);
        g.players.add(o);
        GameEngine e = new GameEngine(g, new MeetingSmokeTest.H(g, new Random(1)));
        CardDef def = null;
        for (CardDef d : CardLibrary.ALL) if (d.id.equals(id)) { def = d; break; }
        assertTrue("找不到牌 " + id, def != null);
        Skill sk = null;
        for (Skill s : def.skills) if (!"def".equals(s.type)) { sk = s; break; }
        assertTrue("牌没有可用技能 " + id, sk != null);
        Method m = GameEngine.class.getDeclaredMethod("riverSinks", CardDef.class, Skill.class, Player.class);
        m.setAccessible(true);
        return (Boolean) m.invoke(e, def, sk, p);
    }

    @Test
    public void whalesNeverSink() throws Exception {
        assertFalse("鲸博鱼喷水不该掉水", sinks("jingboyu"));
        assertFalse("哭泣的鲸鱼泪水不该掉水", sinks("kuqidejingyu"));
        assertFalse("练肌肉的鲸博鱼不该掉水", sinks("lianjiroudejingboyu"));
        assertTrue("普通近战牌还是该掉水", sinks("yizi"));
    }

    @Test
    public void menuPoolKeepsExclusiveCardsInOwnMode() {
        Mods.appCtx = RuntimeEnvironment.getApplication();
        for (CardDef d : CardLibrary.ALL) {
            if (d.virtual) continue;
            if (d.qinOnly) {
                assertTrue("大秦牌应出现在大秦", MainActivity.showInMenuPool(d, 5));
                assertFalse("大秦牌不该出现在三国", MainActivity.showInMenuPool(d, 7));
                assertFalse("大秦牌不该出现在普通模式", MainActivity.showInMenuPool(d, 0));
            }
            if (d.sgOnly) {
                assertTrue("三国牌应出现在三国", MainActivity.showInMenuPool(d, 7));
                assertFalse("三国牌不该出现在大秦", MainActivity.showInMenuPool(d, 5));
                assertFalse("三国牌不该出现在普通模式", MainActivity.showInMenuPool(d, 1));
            }
            if (!d.qinOnly && !d.sgOnly && !"tuankan".equals(d.id)) {
                assertTrue("普通牌应出现在普通模式", MainActivity.showInMenuPool(d, 0));
            }
        }
    }
}
