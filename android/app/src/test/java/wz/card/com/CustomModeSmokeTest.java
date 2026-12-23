package wz.card.com;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** 自定义玩法模式压测：牌堆来源、人数/血量、手牌上限、回合掉血都要按设置生效 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class CustomModeSmokeTest {

    private Mods.Mode makeMode(boolean packOnly) {
        android.content.Context c = RuntimeEnvironment.getApplication();
        Mods.appCtx = c;
        // 清掉旧数据，保证测试独立
        for (Mods.Mode m : new ArrayList<Mods.Mode>(Mods.modes(c))) Mods.deleteMode(c, m);
        for (Mods.Pack p : new ArrayList<Mods.Pack>(Mods.packs(c))) Mods.deletePack(c, p);

        Mods.Pack pack = Mods.newPack(c, "测试包");
        for (int i = 0; i < 3; i++) {
            Mods.Card cd = new Mods.Card();
            cd.id = "mod_" + pack.id + "_t" + i;
            cd.name = "测试牌" + i;
            cd.type = i == 0 ? "attack" : (i == 1 ? "def" : "func");
            cd.val = 2;
            cd.copies = 4;
            cd.heal = i == 2 ? 1 : 0;
            pack.cards.add(cd);
        }
        Mods.save(c);

        Mods.Mode m = Mods.newMode(c, "压测模式");
        m.players = 3;
        m.hp = 12;
        m.handCap = 16;
        m.startHand = 10;
        m.packOnly = packOnly;
        m.packId = pack.id;
        m.drainEvery = 2;
        m.drainHp = 1;
        Mods.saveModes(c);
        Mods.setCurrentMode(c, m);
        return m;
    }

    private void playOne(int seed, Mods.Mode cm, List<String> findings) {
        Game g = new Game();
        g.mode = 9;
        g.rng = new Random(seed);
        g.customHandCap = cm.handCap;
        g.buildDeck();
        if (g.deck.isEmpty()) findings.add("牌堆是空的 seed=" + seed);
        if (cm.packOnly) {
            for (CardDef d : g.deck) {
                if (!d.id.startsWith("mod_")) findings.add("只用整合包时混进了内置牌 " + d.id + " seed=" + seed);
            }
        }
        for (int i = 0; i < cm.players; i++) {
            Player p = new Player("AI" + i, true, i);
            p.hp = cm.hp;
            p.maxHp = cm.hp;
            g.players.add(p);
        }
        for (Player p : g.players) g.drawCards(p, cm.startHand);
        g.turnIdx = 0;

        MeetingSmokeTest.H h = new MeetingSmokeTest.H(g, new Random(seed));
        GameEngine e = new GameEngine(g, h);
        try { e.startTurn(); } catch (Throwable t) {
            findings.add("开局异常 seed=" + seed + " : " + t);
            return;
        }
        int steps = 0;
        boolean sawDrain = false;
        while (!g.gameOver && !h.q.isEmpty() && steps < 8000) {
            Runnable rn = h.q.poll();
            try { rn.run(); } catch (Throwable t) {
                findings.add("执行异常 seed=" + seed + " step=" + steps + " : " + t);
                break;
            }
            steps++;
            for (String m : h.logs) if (m != null && m.indexOf("环境开始消耗体力") >= 0) sawDrain = true;
        }
        if (steps >= 8000) findings.add("超步数没结束 seed=" + seed);
        if (cm.drainEvery > 0 && !sawDrain && steps > 40) findings.add("没跑到回合掉血 seed=" + seed);
        for (Player p : g.players) {
            if (p.hp > p.maxHp) findings.add("血量超上限 seed=" + seed + " " + p.name);
            if (!p.dead && p.hp <= 0) findings.add("血量<=0未判死 seed=" + seed + " " + p.name);
        }
    }

    @Test
    public void runsWithCustomRules() {
        Mods.Mode cm = makeMode(false);
        List<String> findings = new ArrayList<String>();
        for (int i = 0; i < 25; i++) playOne(3000 + i, cm, findings);
        System.out.println("自定义模式压测问题数：" + findings.size());
        assertTrue("自定义模式压测发现问题：\n" + String.join("\n", findings), findings.isEmpty());
    }

    @Test
    public void advancedRulesRunClean() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        Mods.Mode cm = makeMode(false);
        cm.noRefill = true;
        cm.drawPerTurn = 2;
        cm.suddenRound = 5;
        cm.suddenHp = 2;
        cm.dmgBonus = -2;
        cm.physBlockStart = 2;
        cm.aiLevel = 3;
        cm.noDef = true;
        cm.noControl = true;
        cm.noHeal = true;
        cm.noTrue = true;
        Mods.saveModes(c);
        Mods.setCurrentMode(c, cm);
        List<String> findings = new ArrayList<String>();
        for (int i = 0; i < 25; i++) playOne(6000 + i, cm, findings);
        System.out.println("进阶规则压测问题数：" + findings.size());
        assertTrue("进阶规则压测发现问题：\n" + String.join("\n", findings), findings.isEmpty());
    }

    @Test
    public void packOnlyDeckUsesPackCards() {
        Mods.Mode cm = makeMode(true);
        Game g = new Game();
        g.mode = 9;
        g.rng = new Random(7);
        g.buildDeck();
        assertEquals("3 种牌 × 4 张 = 12 张", 12, g.deck.size());
        for (CardDef d : g.deck) assertTrue(d.id.startsWith("mod_"));
    }
}