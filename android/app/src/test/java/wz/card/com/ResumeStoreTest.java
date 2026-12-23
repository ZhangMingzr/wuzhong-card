package wz.card.com;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** 残局存档：按模式隔离、落盘/读回字段一致、打完清档。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ResumeStoreTest {

    private Context ctx() {
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    private Game makeGame(int mode) {
        Game g = new Game();
        g.mode = mode;
        g.turnIdx = 2;
        g.fieldRound = 1;
        g.lastActorIdx = 0;
        g.pendingGas = 3;
        g.crazy = true;
        g.copyFix = false;

        Player me = new Player("我", false, 0xFFE94560);
        me.hp = 7; me.maxHp = 12;
        me.virus = 2; me.dot = 3; me.dotVal = 1;
        me.curseSlideLeft = 2; me.teaTransformLeft = 1;
        CardDef proto = CardLibrary.byId("shiyongxiaosuda");
        if (proto != null) {
            CardDef c = new CardDef(proto.id, proto.name, proto.stars, proto.skills);
            c.copyRemain = 4;
            me.hand.add(c);
        }
        g.players.add(me);

        Player ai = new Player("钢筋甲", true, 0xFF16A085);
        ai.hp = 9; ai.maxHp = 10;
        g.players.add(ai);

        // 全量保留：仇恨 / 转移引用 / 上一张牌 / 多出一张 / 种子
        me.hate.put(ai, 5);
        me.transferTarget = ai;
        me.extraPlays = 1;
        if (!me.hand.isEmpty()) {
            CardDef played = new CardDef(me.hand.get(0).id, me.hand.get(0).name,
                    me.hand.get(0).stars, me.hand.get(0).skills);
            me.prevPlayed = played;
        }
        g.rngSeed = 123456789L;
        return g;
    }

    @Test
    public void saveLoadRoundTripPreservesState() {
        Context c = ctx();
        ResumeStore.clear(c, 3);
        Game g = makeGame(3);
        ResumeStore.save(c, g);

        assertTrue("排球场模式应有残局", ResumeStore.hasResume(c, 3));
        assertFalse("经典模式不应有排球场的残局", ResumeStore.hasResume(c, 0));

        Game back = ResumeStore.load(c, 3);
        assertNotNull("读回的残局不能为 null", back);
        assertEquals(3, back.mode);
        assertEquals(2, back.turnIdx);
        assertEquals(1, back.fieldRound);
        assertEquals(0, back.lastActorIdx);
        assertEquals(3, back.pendingGas);
        assertTrue(back.crazy);
        assertFalse(back.copyFix);
        assertEquals(2, back.players.size());

        Player me = back.players.get(0);
        assertEquals("我", me.name);
        assertEquals(7, me.hp);
        assertEquals(12, me.maxHp);
        assertEquals(2, me.virus);
        assertEquals(3, me.dot);
        assertEquals(1, me.dotVal);
        assertEquals(2, me.curseSlideLeft);
        assertEquals(1, me.teaTransformLeft);
        assertEquals(1, me.hand.size());
        assertEquals(4, me.hand.get(0).copyRemain);

        Player ai = back.players.get(1);
        assertTrue(ai.isAI);
        assertEquals(9, ai.hp);
        assertEquals("全量保留：仇恨值必须读回", Integer.valueOf(5), me.hate.get(ai));
        assertEquals("全量保留：转移目标引用必须重建", ai, me.transferTarget);
        assertEquals(1, me.extraPlays);
        assertNotNull("上一张牌必须保留", me.prevPlayed);
        assertEquals(123456789L, back.rngSeed);
    }

    @Test
    public void modeMismatchLoadReturnsNull() {
        Context c = ctx();
        ResumeStore.clear(c, 3);
        ResumeStore.save(c, makeGame(3));
        assertNull("模式不一致时必须读不到残局", ResumeStore.load(c, 1));
    }

    @Test
    public void clearRemovesResume() {
        Context c = ctx();
        ResumeStore.clear(c, 4);
        ResumeStore.save(c, makeGame(4));
        assertTrue(ResumeStore.hasResume(c, 4));
        ResumeStore.clear(c, 4);
        assertFalse(ResumeStore.hasResume(c, 4));
    }

    @Test
    public void finishedGameIsNotSaved() {
        Context c = ctx();
        ResumeStore.clear(c, 0);
        Game g = makeGame(0);
        g.gameOver = true;
        ResumeStore.save(c, g);
        assertFalse("已结束对局不应落盘残局", ResumeStore.hasResume(c, 0));
    }
}
