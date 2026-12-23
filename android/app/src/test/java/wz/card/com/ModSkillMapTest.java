package wz.card.com;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** 实验室模组：新加的那些效果要真的落到 Skill 上，不能只存在表单里 */
public class ModSkillMapTest {

    @Test
    public void attackExtraFieldsMapToSkill() {
        Mods.Card c = new Mods.Card();
        c.id = "mod_t_a";
        c.name = "测试攻击";
        c.type = "attack";
        c.ele = "phys";
        c.val = 2;
        c.sweep = true;
        c.sweepCount = 3;
        c.aoe = 2;
        c.allInclusive = true;
        c.drawOnHit = 2;
        c.half = true;
        c.ctrlTurns = 2;

        CardDef d = Mods.toDef(c);
        assertNotNull(d);
        Skill s = d.skills[0];
        assertEquals("attack", s.type);
        assertTrue(s.sweep);
        assertEquals(3, s.sweepCount);
        assertEquals(2, s.aoe);
        assertTrue(s.allInclusive);
        assertEquals(2, s.drawOnHit);
        assertTrue(s.half);
        assertTrue("控几回合要顺带打开控制", s.withControl);
        assertEquals(2, s.ctrlTurns);
    }

    @Test
    public void defExtraFieldsMapToSkill() {
        Mods.Card c = new Mods.Card();
        c.id = "mod_t_d";
        c.name = "测试防御";
        c.type = "def";
        c.val = 2;
        c.reflectMagicVal = 3;
        c.destroyOnDef = true;
        c.reflectAll = true;
        c.transferAll = true;
        c.wolfExecute = true;

        Skill s = Mods.toDef(c).skills[0];
        assertEquals("def", s.type);
        assertEquals(3, s.reflectMagicVal);
        assertTrue(s.destroyOnDef);
        assertTrue(s.reflect);
        assertTrue(s.transferAll);
        assertTrue(s.wolfExecute);
    }

    @Test
    public void equipDefenseBecomesEquipSkill() {
        Mods.Card c = new Mods.Card();
        c.id = "mod_t_e";
        c.name = "测试装备";
        c.type = "def";
        c.physBlockVal = 2;

        Skill s = Mods.toDef(c).skills[0];
        assertEquals("equip", s.type);
        assertEquals("physBlock2", s.eq);
        assertEquals(2, s.physBlockVal);
    }

    @Test
    public void funcExtraFieldsMapToSkill() {
        Mods.Card c = new Mods.Card();
        c.id = "mod_t_f";
        c.name = "测试功能";
        c.type = "func";
        c.sleep = true;
        c.selfDodge = 2;
        c.copySkill = 1;
        c.stealCard = true;
        c.takeBack = true;
        c.extraPlays = 1;
        c.delayedGas = 2;
        c.clearControl = true;
        c.hpScramble = true;
        c.maxHpSet = 20;
        c.selfCtrl = 1;

        Skill s = Mods.toDef(c).skills[0];
        assertEquals("func", s.type);
        assertTrue(s.sleep);
        assertEquals(2, s.selfDodge);
        assertEquals(1, s.copySkill);
        assertTrue(s.stealCard);
        assertTrue(s.takeBack);
        assertEquals(1, s.extraPlays);
        assertEquals(2, s.delayedGas);
        assertTrue(s.clearControl);
        assertTrue(s.hpScramble);
        assertEquals(20, s.maxHpSet);
        assertEquals(1, s.selfCtrl);
    }
}