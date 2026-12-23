package wz.card.com;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Random;

import static org.junit.Assert.assertTrue;

/** 模组牌「直接杀死一个人」必须真的打死人 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class KillOneModTest {

    private int runFor(String type) {
        Mods.Card c = new Mods.Card();
        c.id = "mod_x_kill"; c.name = "测试铲子"; c.type = type;
        c.text = "直接铲死一个人"; c.killOne = true; c.val = 1;
        CardDef def = Mods.toDef(c);
        Game g = new Game();
        g.mode = 0; g.rng = new Random(7); g.buildDeck();
        for (int i = 0; i < 3; i++) {
            Player p = new Player("P" + i, i != 0, i);
            p.hp = 10; p.maxHp = 10;
            g.players.add(p);
        }
        Player me = g.players.get(0);
        me.hand.add(new CardDef(def.id, def.name, def.stars, def.skills));
        MeetingSmokeTest.H h = new MeetingSmokeTest.H(g, new Random(7));
        GameEngine e = new GameEngine(g, h);
        g.turnIdx = 0; g.busy = false;
        e.doPlayerPlay(me.hand.size() - 1, 0);
        Runnable r = h.q.poll();
        if (r != null) r.run();
        int dead = 0;
        for (Player p : g.players) if (p.dead || p.hp <= 0) dead++;
        System.out.println("TYPE=" + type + " dead=" + dead + " logs=" + h.logs);
        return dead;
    }

    @Test
    public void killOneWorksInEveryType() {
        for (String t : new String[]{"func", "attack", "def"}) {
            assertTrue("牌型 " + t + " 勾了直接杀人却没打死人", runFor(t) >= 1);
        }
    }

    @Test
    public void killOneWorks() {
        Mods.Card c = new Mods.Card();
        c.id = "mod_x_kill";
        c.name = "测试铲子";
        c.type = "func";
        c.text = "直接铲死一个人";
        c.killOne = true;
        CardDef def = Mods.toDef(c);
        System.out.println("SKILL type=" + def.skills[0].type + " killDirect=" + def.skills[0].killDirect
                + " text=" + def.skills[0].text);

        Game g = new Game();
        g.mode = 0;
        g.rng = new Random(7);
        g.buildDeck();
        for (int i = 0; i < 3; i++) {
            Player p = new Player("P" + i, i != 0, i);
            p.hp = 10; p.maxHp = 10;
            g.players.add(p);
        }
        Player me = g.players.get(0);
        CardDef inst = new CardDef(def.id, def.name, def.stars, def.skills);
        me.hand.add(inst);

        MeetingSmokeTest.H h = new MeetingSmokeTest.H(g, new Random(7));
        GameEngine e = new GameEngine(g, h);
        g.turnIdx = 0;
        g.busy = false;
        e.doPlayerPlay(me.hand.size() - 1, 0);
        h.q.poll().run();
        int dead = 0;
        for (Player p : g.players) if (p.dead || p.hp <= 0) dead++;
        System.out.println("LOGS: " + h.logs);
        assertTrue("模组牌铲死没生效，dead=" + dead + " logs=" + h.logs, dead >= 1);
        assertTrue("吃掉了这张牌没进弃牌堆", g.discard.contains(inst) || !me.hand.contains(inst));
    }
}
