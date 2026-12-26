package wz.card.com;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

/** 新牌规回归：小苏打双技能拆分；大桶冰红茶三口回血 + 抡人攻击。 */
public class CardRuleTest {

    private static int countId(List<CardDef> hand, String id) {
        int n = 0;
        for (CardDef c : hand) if (c != null && id.equals(c.id)) n++;
        return n;
    }

    @Test
    public void sodaSplitEatAndSprinkle() {
        CardDef soda = CardLibrary.byId("shiyongxiaosuda");
        assertNotNull(soda);
        assertEquals("小苏打应有吃/撒两个技能", 2, soda.skills.length);

        Skill eat = null, sprinkle = null;
        for (Skill s : soda.skills) {
            if (s.heal > 0) eat = s;
            if (s.slideCurse > 0) sprinkle = s;
        }
        assertNotNull("吃技能：回1血", eat);
        assertEquals(1, eat.heal);
        assertEquals("吃技能不带滑飞", 0, eat.slideCurse);

        assertNotNull("撒技能：滑飞3回合", sprinkle);
        assertEquals(3, sprinkle.slideCurse);
        assertEquals("撒技能不再自己回血", 0, sprinkle.heal);
    }

    @Test
    public void bigTeaThreeSipsAndSmackAttack() {
        CardDef tea = CardLibrary.byId("datongbinghongcha");
        assertNotNull(tea);
        assertEquals("大桶冰红茶应有喝/抡人两个技能", 2, tea.skills.length);

        Skill drink = null, smack = null;
        for (Skill s : tea.skills) {
            if ("func".equals(s.type)) drink = s;
            if ("attack".equals(s.type)) smack = s;
        }
        assertNotNull(drink);
        assertEquals("每口回3血", 3, drink.heal);
        assertEquals("可喝三口", 3, drink.candyUses);
        assertTrue("三回合后变隔夜冰红茶", drink.transformTea);

        assertNotNull(smack);
        assertEquals(2, smack.val);
        assertEquals("phys", smack.ele);
        assertTrue("二技能是抡人（不是抢人）", smack.text.contains("抡人"));
    }

    @Test
    public void guangpanSplitsToTwoPhys() {
        CardDef gp = CardLibrary.byId("guangpan");
        assertNotNull(gp);
        Skill split = null;
        for (Skill s : gp.skills) if ("attack".equals(s.type) && s.aoe == 2) split = s;
        assertNotNull("光盘二技能分裂打两人", split);
        assertEquals("phys", split.ele);
        assertEquals(1, split.val);
    }

    @Test
    public void frozenTeaCardsExist() {
        for (String id : new String[]{"datongbinghongcha", "math_tea", "fly_tea", "geyebinghongcha"}) {
            assertNotNull(id + " 应在牌库", CardLibrary.byId(id));
        }
    }

    @Test
    public void sweepAwayVsBlowFlags() {
        CardDef broom = CardLibrary.byId("shisaozhou");
        assertNotNull(broom);
        Skill bs = broom.skills[0];
        assertTrue("扫帚是扫走，不是吹飞", bs.sweepAway);
        assertFalse("扫帚不挂吹飞标记", bs.sweepHand);

        for (String id : new String[]{"xiaofengshan", "shiyangdefengshan"}) {
            CardDef fan = CardLibrary.byId(id);
            assertNotNull(fan);
            for (Skill s : fan.skills) {
                if ("func".equals(s.type)) {
                    assertTrue(id + " 风扇是吹飞", s.sweepHand);
                    assertFalse(id + " 风扇不是扫走", s.sweepAway);
                }
            }
        }
    }

    @Test
    public void randomStatusBreadImmediateDrinkDelayed() {
        CardDef bread = CardLibrary.byId("xiguamianbao");
        Skill bs = null;
        for (Skill s : bread.skills) if (s.randomStatus) bs = s;
        assertNotNull(bs);
        assertFalse("西瓜面包随机标签立即生效，不延迟", bs.delayedRandomStatus);

        CardDef drink = CardLibrary.byId("hunweiyinliao");
        Skill ds = null;
        for (Skill s : drink.skills) if (s.randomStatus) ds = s;
        assertNotNull(ds);
        assertTrue("混味饮料随机标签延迟两回合", ds.delayedRandomStatus);

        Game g = new Game();
        g.mode = 0;
        Player self = new Player("我", false, 0);
        self.hp = 5; self.maxHp = 10;
        g.players.add(self);

        final List<String> logs = new java.util.ArrayList<String>();
        GameEngine.EngineHost host = new GameEngine.EngineHost() {
            public void log(String m) { logs.add(m); }
            public void render() {}
            public void post(Runnable r, long d) { r.run(); }
            public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(self); }
            public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
            public void askCopy(CardDef src, java.util.List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
            public void showPlay(Player o, CardDef c, boolean isDef) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int a) {}
            public void hitImpact(Player a, Player t, int d) {}
            public void onGameOver(boolean win, Player w) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
            public void blowCardsAway(Player o, java.util.List<CardDef> cs) {}
            public void slideAway(Player o, CardDef c) {}
            public void onCrazy() {}
        };
        GameEngine e = new GameEngine(g, host);
        e.resolveFunc(self, drink.skills[0], drink, new GameEngine.Callback() { public void done() {} });

        assertEquals("饮料先回血2", 7, self.hp);
        assertEquals("饮料挂两回合延迟倒计时", 2, self.delayedStatusTurns);
        assertEquals("出牌当下不立刻染新冠", 0, self.virus);
        assertEquals("出牌当下不立刻加防御", 0, self.physBlock);
        assertFalse("出牌当下不立刻给复活", self.deathsave);
    }

    @Test
    public void cursedDefenderDefenseSlidesAway() throws Exception {
        Game g = new Game();
        g.mode = 0;
        Player attacker = new Player("攻", false, 0);
        Player defender = new Player("守", true, 1);
        defender.hp = 10; defender.maxHp = 10;
        defender.curseSlideLeft = 3;
        g.players.add(attacker);
        g.players.add(defender);

        final List<String> logs = new java.util.ArrayList<String>();
        GameEngine.EngineHost host = new GameEngine.EngineHost() {
            public void log(String m) { logs.add(m); }
            public void render() {}
            public void post(Runnable r, long d) { r.run(); }
            public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(defender); }
            public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
            public void askCopy(CardDef src, java.util.List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
            public void showPlay(Player o, CardDef c, boolean isDef) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int a) {}
            public void hitImpact(Player a, Player t, int d) {}
            public void onGameOver(boolean win, Player w) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
            public void blowCardsAway(Player o, java.util.List<CardDef> cs) {}
            public void slideAway(Player o, CardDef c) {}
            public void onCrazy() {}
        };
        GameEngine e = new GameEngine(g, host);

        CardDef atk = CardLibrary.byId("zhujieren");
        Skill atkSkill = null;
        for (Skill s : atk.skills) if ("attack".equals(s.type)) atkSkill = s;
        assertNotNull(atkSkill);

        java.lang.reflect.Method m = GameEngine.class.getDeclaredMethod(
                "promptDefense", Player.class, Player.class, CardDef.class, Skill.class,
                int.class, String.class, GameEngine.Callback.class);
        m.setAccessible(true);
        m.invoke(e, defender, attacker, atk, atkSkill, 2, "phys", new GameEngine.Callback() { public void done() {} });

        assertTrue("诅咒下防御挡不住，应硬吃伤害", defender.hp < 10);
        assertTrue(logs.toString().contains("滑飞"));
    }

    @Test
    public void cursedDefenderTuobuBlocksAttackNotTurn() throws Exception {
        Game g = new Game();
        g.mode = 0;
        Player attacker = new Player("攻", false, 0);
        Player defender = new Player("守", true, 1);
        defender.hp = 10; defender.maxHp = 10;
        defender.curseSlideLeft = 3;
        CardDef tb = CardLibrary.byId("tuobu");
        defender.hand.add(new CardDef(tb.id, tb.name, tb.stars, tb.skills));
        g.players.add(attacker);
        g.players.add(defender);

        GameEngine.EngineHost host = new GameEngine.EngineHost() {
            public void log(String m) {}
            public void render() {}
            public void post(Runnable r, long d) { r.run(); }
            public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(defender); }
            public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
            public void askCopy(CardDef src, java.util.List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
            public void showPlay(Player o, CardDef c, boolean isDef) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int a) {}
            public void hitImpact(Player a, Player t, int d) {}
            public void onGameOver(boolean win, Player w) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
            public void blowCardsAway(Player o, java.util.List<CardDef> cs) {}
            public void slideAway(Player o, CardDef c) {}
            public void onCrazy() {}
        };
        GameEngine e = new GameEngine(g, host);

        CardDef atk = CardLibrary.byId("zhujieren");
        Skill atkSkill = null;
        for (Skill s : atk.skills) if ("attack".equals(s.type)) atkSkill = s;

        java.lang.reflect.Method m = GameEngine.class.getDeclaredMethod(
                "promptDefense", Player.class, Player.class, CardDef.class, Skill.class,
                int.class, String.class, GameEngine.Callback.class);
        m.setAccessible(true);
        m.invoke(e, defender, attacker, atk, atkSkill, 1, "phys", new GameEngine.Callback() { public void done() {} });

        // 小苏打按回合算：拖布只挡这一次攻击，不额外消耗诅咒回合
        assertEquals("拖布挡攻击，诅咒回合数不动", 3, defender.curseSlideLeft);
    }

    @Test
    public void adminGuardDiscardedNotHandedBack() throws Exception {
        Game g = new Game();
        g.mode = 0;
        Player self = new Player("我", false, 0);
        Player foe = new Player("对手", true, 1);
        g.players.add(self);
        g.players.add(foe);

        final List<String> logs = new java.util.ArrayList<String>();
        GameEngine.EngineHost host = new GameEngine.EngineHost() {
            public void log(String m) { logs.add(m); }
            public void render() {}
            public void post(Runnable r, long d) { r.run(); }
            public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(foe); }
            public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
            public void askCopy(CardDef src, java.util.List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
            public void showPlay(Player o, CardDef c, boolean isDef) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int a) {}
            public void hitImpact(Player a, Player t, int d) {}
            public void onGameOver(boolean win, Player w) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
            public void blowCardsAway(Player o, java.util.List<CardDef> cs) {}
            public void slideAway(Player o, CardDef c) {}
            public void onCrazy() {}
        };
        GameEngine e = new GameEngine(g, host);

        CardDef guard = new CardDef("anquanweishi", "370安全卫士", 2, CardLibrary.byId("anquanweishi").skills);
        foe.equips.add(guard);

        java.lang.reflect.Method m = GameEngine.class.getDeclaredMethod("grantVirus", Player.class, Player.class);
        m.setAccessible(true);
        m.invoke(e, foe, self);

        assertTrue("卫士被新冠打掉后应离开装备", foe.equips.isEmpty());
        boolean inDiscard = false;
        for (CardDef c : g.discard) if ("anquanweishi".equals(c.id)) inDiscard = true;
        assertTrue("卫士应进弃牌堆，可再被摸牌摸回", inDiscard);
        for (CardDef c : foe.hand) assertNotEquals("不应直接补发一张卫士回手牌", "anquanweishi", c.id);
    }

    @Test
    public void broomSweepLogsAwayNotBlow() {
        Game g = new Game();
        g.mode = 0;
        Player self = new Player("我", false, 0);
        Player foe = new Player("对手", true, 1);
        foe.hand.add(new CardDef("mudengzi", "木凳子", 1, new Skill[]{}));
        g.players.add(self);
        g.players.add(foe);

        final List<String> logs = new java.util.ArrayList<String>();
        GameEngine.EngineHost host = new GameEngine.EngineHost() {
            public void log(String m) { logs.add(m); }
            public void render() {}
            public void post(Runnable r, long d) { r.run(); }
            public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(foe); }
            public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
            public void askCopy(CardDef src, java.util.List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
            public void showPlay(Player o, CardDef c, boolean isDef) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int a) {}
            public void hitImpact(Player a, Player t, int d) {}
            public void onGameOver(boolean win, Player w) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
            public void blowCardsAway(Player o, java.util.List<CardDef> cs) {}
            public void slideAway(Player o, CardDef c) {}
            public void onCrazy() {}
        };
        GameEngine e = new GameEngine(g, host);

        CardDef broom = CardLibrary.byId("shisaozhou");
        e.resolveFunc(self, broom.skills[0], broom, new GameEngine.Callback() { public void done() {} });

        String joined = logs.toString();
        assertTrue("日志应为扫走：" + joined, joined.contains("扫走"));
        assertFalse("扫帚日志不应写成吹飞：" + joined, joined.contains("吹飞"));
    }

    @Test
    public void feiboGlobalHateForcesAllAttackTarget() throws Exception {
        Game g = new Game();
        g.mode = 0;
        Player hater = new Player("拉仇恨", false, 0);
        Player target = new Player("集火目标", true, 1);
        Player other = new Player("其他人", true, 2);
        target.hp = 10; target.maxHp = 10;
        other.hp = 10; other.maxHp = 10;
        g.players.add(hater);
        g.players.add(target);
        g.players.add(other);

        GameEngine.EngineHost host = new GameEngine.EngineHost() {
            public void log(String m) {}
            public void render() {}
            public void post(Runnable r, long d) { r.run(); }
            public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(target); }
            public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
            public void askCopy(CardDef src, java.util.List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
            public void showPlay(Player o, CardDef c, boolean isDef) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int a) {}
            public void hitImpact(Player a, Player t, int d) {}
            public void onGameOver(boolean win, Player w) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
            public void blowCardsAway(Player o, java.util.List<CardDef> cs) {}
            public void slideAway(Player o, CardDef c) {}
            public void onCrazy() {}
        };
        GameEngine e = new GameEngine(g, host);

        CardDef feibo = CardLibrary.byId("dapaofeibo");
        e.resolveFunc(hater, feibo.skills[0], feibo, new GameEngine.Callback() { public void done() {} });

        java.lang.reflect.Field tgt = GameEngine.class.getDeclaredField("globalHateTarget");
        tgt.setAccessible(true);
        java.lang.reflect.Field turns = GameEngine.class.getDeclaredField("globalHateTurns");
        turns.setAccessible(true);
        assertEquals("肥波集火目标应为被选中者", target, tgt.get(e));
        assertEquals("集火持续3回合", 3, turns.getInt(e));

        java.lang.reflect.Method forced = GameEngine.class.getDeclaredMethod("forcedHateTarget", Player.class);
        forced.setAccessible(true);
        assertEquals("其他玩家也被强制指向集火目标", target, forced.invoke(e, other));
    }

    @Test
    public void stealCardSelectOnlyOnTwoNewRods() {
        CardDef ping = CardLibrary.byId("diaopingchi");
        CardDef virus = CardLibrary.byId("bingdudiaoganchi");
        CardDef oldRod = CardLibrary.byId("diaoganchi");
        assertNotNull(ping);
        assertNotNull(virus);
        assertNotNull(oldRod);
        assertTrue("钓瓶尺偷牌目标自选", ping.skills[0].stealSelect);
        assertTrue("病毒钓竿尺偷牌目标自选", virus.skills[0].stealSelect);
        assertFalse("旧钓竿尺仍是随机偷", oldRod.skills[0].stealSelect);
    }

    @Test
    public void qinModeTargetRules() {
        Game g = new Game();
        g.mode = 5;
        Player me = new Player("玩家", false, 0); me.team = "min"; me.hp = 10; me.maxHp = 15;
        Player peasant = new Player("农民军", true, 1); peasant.team = "min"; peasant.hp = 10; peasant.maxHp = 10;
        Player jin = new Player("钢金甲", true, 2); jin.team = "jin"; jin.hp = 10; jin.maxHp = 15;
        Player qin = new Player("秦军", true, 3); qin.team = "qin"; qin.hp = 15; qin.maxHp = 20;
        Player hungnu = new Player("匈奴", true, 4); hungnu.team = "xiongnu"; hungnu.hungnu = true; hungnu.hp = 5; hungnu.maxHp = 5;
        g.players.add(me); g.players.add(peasant); g.players.add(jin); g.players.add(qin); g.players.add(hungnu);

        GameEngine.EngineHost host = new GameEngine.EngineHost() {
            public void log(String m) {}
            public void render() {}
            public void post(Runnable r, long d) { r.run(); }
            public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(me); }
            public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
            public void askCopy(CardDef src, java.util.List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
            public void showPlay(Player o, CardDef c, boolean isDef) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int a) {}
            public void hitImpact(Player a, Player t, int d) {}
            public void onGameOver(boolean win, Player w) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
            public void blowCardsAway(Player o, java.util.List<CardDef> cs) {}
            public void slideAway(Player o, CardDef c) {}
            public void onCrazy() {}
        };
        GameEngine e = new GameEngine(g, host);

        // 同队不可互攻
        assertFalse(e.validTargetFor(me, peasant));
        // 匈奴只打秦军
        assertTrue(e.validTargetFor(hungnu, qin));
        assertFalse(e.validTargetFor(hungnu, jin));
        // 秦军存活前期：非秦军先集火秦军；匈奴在场上也可被打，但不能打另一队
        assertTrue(e.validTargetFor(me, qin));
        assertTrue(e.validTargetFor(me, hungnu));
        assertFalse(e.validTargetFor(me, jin));

        // 秦军死后：所有队伍解散，min 可打 jin，连原来的队友农民军也能打
        qin.dead = true; qin.hp = 0;
        assertTrue(e.validTargetFor(me, jin));
        assertTrue(e.validTargetFor(me, peasant));
    }

    /** 大秦：场上只剩一个人 + 匈奴（匈奴不算人）就直接结算结束 */
    @Test
    public void qinModeSettlesWithOnlyOneHumanLeft() {
        Game g = new Game();
        g.mode = 5;
        Player me = new Player("玩家", false, 0); me.team = "min"; me.hp = 10; me.maxHp = 15;
        Player jin = new Player("钢金甲", true, 1); jin.team = "jin"; jin.hp = 0; jin.maxHp = 15;
        Player qin = new Player("秦军", true, 2); qin.team = "qin"; qin.hp = 0; qin.maxHp = 50;
        Player hungnu = new Player("匈奴", true, 3); hungnu.team = "xiongnu";
        hungnu.hungnu = true; hungnu.hp = 5; hungnu.maxHp = 5;
        g.players.add(me); g.players.add(jin); g.players.add(qin); g.players.add(hungnu);

        final Player[] over = new Player[1];
        GameEngine.EngineHost host = new GameEngine.EngineHost() {
            public void log(String m) {}
            public void render() {}
            public void post(Runnable r, long d) { r.run(); }
            public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(me); }
            public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
            public void askCopy(CardDef src, java.util.List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
            public void showPlay(Player o, CardDef c, boolean isDef) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int a) {}
            public void hitImpact(Player a, Player t, int d) {}
            public void onGameOver(boolean win, Player w) { over[0] = w; }
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
            public void blowCardsAway(Player o, java.util.List<CardDef> cs) {}
            public void slideAway(Player o, CardDef c) {}
            public void onCrazy() {}
        };
        GameEngine e = new GameEngine(g, host);

        e.checkWin();
        assertTrue(g.gameOver);
        assertSame(me, over[0]);
    }

    /** 大秦·楚汉：玩家/农民军秦军死前满血复活一次 → 血上限×2、永久防御+1、伤害×2、免抓劳工 */
    @Test
    public void kingRevivesOnceBeforeQinDies() {
        Game g = new Game();
        g.mode = 5;
        Player me = new Player("玩家", false, 0); me.team = "min"; me.hp = 0; me.maxHp = 15;
        Player peasant = new Player("农民军", true, 1); peasant.team = "min"; peasant.peasant = true;
        peasant.hp = 0; peasant.maxHp = 10;
        Player qin = new Player("秦军", true, 2); qin.team = "qin"; qin.hp = 40; qin.maxHp = 50;
        g.players.add(me); g.players.add(peasant); g.players.add(qin);

        GameEngine e = new GameEngine(g, quietHost(me));

        e.checkWin();
        assertFalse(me.dead);
        assertEquals(30, me.maxHp);
        assertEquals(30, me.hp);
        assertEquals(1, me.permPhysBlock);
        assertTrue(me.dmgX2);
        assertTrue(me.revivedKing);
        assertFalse(peasant.dead);
        assertEquals(20, peasant.hp);
        assertTrue(peasant.revivedKing);

        // 第二次倒下不再复活
        me.hp = 0;
        e.checkWin();
        assertTrue(me.dead);
    }

    /** 秦军死后进入楚汉：农民军变项羽（伤害+3、无防御），玩家永久防御+2、无加伤 */
    @Test
    public void qinDeathSwitchesToChuHan() {
        Game g = new Game();
        g.mode = 5;
        Player me = new Player("玩家", false, 0); me.team = "min"; me.hp = 20; me.maxHp = 30;
        me.revivedKing = true; me.dmgX2 = true; me.permPhysBlock = 1;
        Player peasant = new Player("农民军", true, 1); peasant.team = "min"; peasant.peasant = true;
        peasant.hp = 20; peasant.maxHp = 20; peasant.revivedKing = true;
        peasant.dmgX2 = true; peasant.permPhysBlock = 1;
        Player qin = new Player("秦军", true, 2); qin.team = "qin"; qin.hp = 0; qin.maxHp = 50;
        Player jin = new Player("钢金甲", true, 3); jin.team = "jin"; jin.hp = 10; jin.maxHp = 15;
        g.players.add(me); g.players.add(peasant); g.players.add(qin); g.players.add(jin);

        GameEngine e = new GameEngine(g, quietHost(me));
        e.checkWin();

        assertEquals("项羽", peasant.name);
        assertTrue(peasant.xiangyu);
        assertEquals(3, peasant.flatDmg);
        assertFalse(peasant.dmgX2);        // 顶替掉复活的伤害×2
        assertEquals(0, peasant.permPhysBlock);   // 项羽没有防御加成

        assertEquals(2, me.permPhysBlock); // 玩家：复活 +1 被 +2 顶替
        assertFalse(me.dmgX2);
        assertEquals(0, me.flatDmg);
        assertEquals("钢金甲", jin.name);
    }

    /** 项羽血被打到 3 点以下 → 乌江自刎出局 */
    @Test
    public void xiangyuSuicidesBelowThreeHp() {
        Game g = new Game();
        g.mode = 5;
        Player me = new Player("玩家", false, 0); me.team = "min"; me.hp = 10; me.maxHp = 15;
        Player xiangyu = new Player("项羽", true, 1); xiangyu.team = "min"; xiangyu.peasant = true;
        xiangyu.xiangyu = true; xiangyu.flatDmg = 3; xiangyu.hp = 2; xiangyu.maxHp = 20;
        Player qin = new Player("秦军", true, 2); qin.team = "qin"; qin.hp = 0; qin.maxHp = 50;
        g.players.add(me); g.players.add(xiangyu); g.players.add(qin);

        GameEngine e = new GameEngine(g, quietHost(me));
        e.checkWin();
        assertEquals(0, xiangyu.hp);
        assertTrue(xiangyu.dead);
    }

    /** 永久物理防御每下都抵消，而且不会被打掉 */
    @Test
    public void permPhysBlockNeverBreaks() {
        Game g = new Game();
        g.mode = 5;
        Player me = new Player("玩家", false, 0); me.team = "min"; me.hp = 20; me.maxHp = 20;
        me.permPhysBlock = 2;
        Player qin = new Player("秦军", true, 1); qin.team = "qin"; qin.hp = 50; qin.maxHp = 50;
        g.players.add(me); g.players.add(qin);

        final int[] done = {0};
        GameEngine e = new GameEngine(g, quietHost(me));
        e.applyDamage(me, qin, 5, "phys", false, new GameEngine.Callback() {
            public void done() { done[0]++; }
        });
        assertEquals(17, me.hp);          // 5 - 2 = 3 点伤害
        assertEquals(2, me.permPhysBlock); // 防御没被打掉
    }

    /** 秦军死后所有队伍解散：原来同队的也能互打（含匈奴） */
    @Test
    public void teamsDissolveWhenQinDies() {
        Game g = new Game();
        g.mode = 5;
        Player me = new Player("玩家", false, 0); me.team = "min"; me.hp = 10; me.maxHp = 15;
        Player xiangyu = new Player("项羽", true, 1); xiangyu.team = "min"; xiangyu.peasant = true;
        xiangyu.xiangyu = true; xiangyu.hp = 20; xiangyu.maxHp = 20;
        Player jin = new Player("钢金甲", true, 2); jin.team = "jin"; jin.hp = 10; jin.maxHp = 15;
        Player qin = new Player("秦军", true, 3); qin.team = "qin"; qin.hp = 0; qin.maxHp = 50;
        Player hungnu = new Player("匈奴", true, 4); hungnu.team = "xiongnu";
        hungnu.hungnu = true; hungnu.hp = 5; hungnu.maxHp = 5;
        g.players.add(me); g.players.add(xiangyu); g.players.add(jin); g.players.add(qin); g.players.add(hungnu);

        GameEngine e = new GameEngine(g, quietHost(me));
        // 秦军已死 → 队伍解散，同队、匈奴都能打
        assertTrue(e.validTargetFor(me, xiangyu));
        assertTrue(e.validTargetFor(me, jin));
        assertTrue(e.validTargetFor(hungnu, me));
        assertTrue(e.validTargetFor(jin, xiangyu));
        assertFalse(e.validTargetFor(me, me));
    }

    /** 锄头二技能「种地」：每 3 回合自己收一张【米粮草】，不是随机摸牌 */
    @Test
    public void chutouFarmGivesFoodCardEveryThreeTurns() {
        Game g = new Game();
        g.mode = 5;
        Player me = new Player("玩家", false, 0); me.team = "min"; me.hp = 10; me.maxHp = 15;
        Player qin = new Player("秦军", true, 1); qin.team = "qin"; qin.hp = 50; qin.maxHp = 50;
        g.players.add(me); g.players.add(qin);
        me.farmTurns = 3; me.farmLeft = 3;

        GameEngine e = new GameEngine(g, quietHost(me));
        for (int i = 0; i < 3; i++) { g.turnIdx = 0; e.startTurn(); }
        int food3 = countId(me.hand, "licangcao");
        assertEquals("种地三个回合应收到一张米粮草", 1, food3);
        for (int i = 0; i < 3; i++) { g.turnIdx = 0; e.startTurn(); }
        int food6 = countId(me.hand, "licangcao");
        assertEquals("再过三个回合再收一张，粮草是每3回合固定给牌不是随机摸牌", 2, food6);
    }

    /** 第 12 回合秦始皇病死：秦军换秦二世，攻击×2、防御-1 */
    @Test
    public void qinBecomesErShiAtRoundTwelve() {
        Game g = new Game();
        g.mode = 5;
        Player me = new Player("玩家", false, 0); me.team = "min"; me.hp = 10; me.maxHp = 15;
        Player qin = new Player("秦军", true, 1); qin.team = "qin"; qin.hp = 50; qin.maxHp = 50;
        qin.physBlock = 7;
        g.players.add(me); g.players.add(qin);

        GameEngine e = new GameEngine(g, quietHost(me));
        // 只走了 6 个回合（36 次行动），还不切
        for (int i = 0; i < 36; i++) { g.turnIdx = i % 6; e.qinErShiTick(); }
        assertEquals("秦军", qin.name);
        assertFalse(qin.dmgX2);

        // 走满 12 个回合
        for (int i = 36; i < 72; i++) { g.turnIdx = i % 6; e.qinErShiTick(); }
        assertEquals("秦二世", qin.name);
        assertTrue(qin.dmgX2);          // 攻击×2
        assertEquals(6, qin.physBlock); // 防御-1
        // 只切一次，后面不再重复扣防御
        for (int i = 72; i < 100; i++) { g.turnIdx = i % 6; e.qinErShiTick(); }
        assertEquals(6, qin.physBlock);
    }

    private GameEngine.EngineHost quietHost(final Player me) {
        return new GameEngine.EngineHost() {
            public void log(String m) {}
            public void render() {}
            public void post(Runnable r, long d) { r.run(); }
            public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(me); }
            public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
            public void askCopy(CardDef src, java.util.List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
            public void showPlay(Player o, CardDef c, boolean isDef) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int a) {}
            public void hitImpact(Player a, Player t, int d) {}
            public void onGameOver(boolean win, Player w) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
            public void blowCardsAway(Player o, java.util.List<CardDef> cs) {}
            public void slideAway(Player o, CardDef c) {}
            public void onCrazy() {}
        };
    }

    @Test
    public void feiboHateCountsRounds() throws Exception {
        Game g = new Game();
        g.mode = 0;
        Player hater = new Player("拉仇恨", false, 0);
        Player target = new Player("集火目标", false, 1);
        hater.hp = 10; hater.maxHp = 10; target.hp = 10; target.maxHp = 10;
        g.players.add(hater); g.players.add(target);

        GameEngine.EngineHost host = new GameEngine.EngineHost() {
            public void log(String m) {}
            public void render() {}
            public void post(Runnable r, long d) { r.run(); }
            public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(target); }
            public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
            public void askCopy(CardDef src, java.util.List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
            public void showPlay(Player o, CardDef c, boolean isDef) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int a) {}
            public void hitImpact(Player a, Player t, int d) {}
            public void onGameOver(boolean win, Player w) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
            public void blowCardsAway(Player o, java.util.List<CardDef> cs) {}
            public void slideAway(Player o, CardDef c) {}
            public void onCrazy() {}
        };
        GameEngine e = new GameEngine(g, host);

        CardDef feibo = CardLibrary.byId("dapaofeibo");
        e.resolveFunc(hater, feibo.skills[0], feibo, new GameEngine.Callback() { public void done() {} });

        java.lang.reflect.Field turns = GameEngine.class.getDeclaredField("globalHateTurns");
        turns.setAccessible(true);
        java.lang.reflect.Field tgt = GameEngine.class.getDeclaredField("globalHateTarget");
        tgt.setAccessible(true);
        assertEquals("打出肥波后 3 回合集火", 3, turns.getInt(e));

        // 不是发起者的回合不扣：集火目标是别人也要被强制打完这一圈
        g.turnIdx = 1;
        e.startTurn();
        assertEquals("别的玩家回合不扣回合数", 3, turns.getInt(e));

        // 转回发起者 = 过了一整回合，扣一回合
        g.turnIdx = 0;
        e.startTurn();
        assertEquals(2, turns.getInt(e));
        g.turnIdx = 0;
        e.startTurn();
        assertEquals(1, turns.getInt(e));
        g.turnIdx = 0;
        e.startTurn();
        assertEquals("三个整回合后集火解除", 0, turns.getInt(e));
        assertNull("集火目标清空", tgt.get(e));
    }

    @Test
    public void brokenClockRewindsPreviousTurn() {
        Game g = new Game();
        g.mode = 0;
        Player me = new Player("我", false, 0);
        Player prev = new Player("上一家", false, 1);
        me.hp = 10; me.maxHp = 10; prev.hp = 10; prev.maxHp = 10;
        g.players.add(me); g.players.add(prev);
        g.buildDeck();

        GameEngine.EngineHost host = new GameEngine.EngineHost() {
            public void log(String m) {}
            public void render() {}
            public void post(Runnable r, long d) { r.run(); }
            public void pickTarget(GameEngine.TargetCallback cb) { cb.canceled(); }
            public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
            public void askCopy(CardDef src, java.util.List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
            public void showPlay(Player o, CardDef c, boolean isDef) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int a) {}
            public void hitImpact(Player a, Player t, int d) {}
            public void onGameOver(boolean win, Player w) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
            public void blowCardsAway(Player o, java.util.List<CardDef> cs) {}
            public void slideAway(Player o, CardDef c) {}
            public void onCrazy() {}
        };
        GameEngine e = new GameEngine(g, host);
        CardDef proto = CardLibrary.byId("huailedeshizhong");
        Skill clockSkill = null;
        for (Skill sk : proto.skills) if (sk.takeRoundCards) clockSkill = sk;
        assertNotNull(clockSkill);

        // 开局第一张就出它：没有上一回合可翻，退回手牌
        g.turnIdx = 0;
        e.startTurn();
        int before = countId(me.hand, "huailedeshizhong");
        CardDef c0 = new CardDef(proto.id, proto.name, proto.stars, proto.skills);
        me.hand.add(c0);
        me.hand.remove(c0);   // 出牌时先离开手牌，再结算
        e.resolveFunc(me, clockSkill, c0, new GameEngine.Callback() { public void done() {} });
        assertEquals("开局第一张：时钟退回手里", before + 1, countId(me.hand, "huailedeshizhong"));

        // 上一家出一张卫生纸，再轮到我；此回合第一张出时钟 → 翻上一回合那张
        g.turnIdx = 1;
        e.startTurn();
        CardDef wei = CardLibrary.byId("yibaoweishengzhi");
        CardDef weiInst = new CardDef(wei.id, wei.name, wei.stars, wei.skills);
        prev.hand.add(weiInst);
        prev.hand.remove(weiInst);
        e.resolveFunc(prev, wei.skills[0], weiInst, new GameEngine.Callback() { public void done() {} });
        assertEquals("上一家的牌记进了本回合", 1, g.turnPlayed.size());

        g.turnIdx = 0;
        e.startTurn();
        assertEquals("换手后上一回合只剩那一张", 1, g.lastTurnPlayed.size());
        int weiBefore = countId(me.hand, "yibaoweishengzhi");
        CardDef c1 = new CardDef(proto.id, proto.name, proto.stars, proto.skills);
        me.hand.add(c1);
        me.hand.remove(c1);
        e.resolveFunc(me, clockSkill, c1, new GameEngine.Callback() { public void done() {} });
        assertEquals("第一张出时钟：把上一回合的卫生纸收进手里", weiBefore + 1, countId(me.hand, "yibaoweishengzhi"));
    }

    @Test
    public void qinPlaysOnlyOneCardPerTurn() {
        Game g = new Game();
        g.mode = 5;
        g.rng = new java.util.Random(1);
        g.buildDeck();
        Player me = new Player("玩家", false, 0); me.team = "min"; me.hp = 10; me.maxHp = 15;
        Player jin = new Player("钢金甲", true, 1); jin.team = "jin"; jin.hp = 10; jin.maxHp = 15;
        Player qin = new Player("秦军", true, 2); qin.team = "qin"; qin.hp = 50; qin.maxHp = 50;
        Player peasant = new Player("农民军", true, 3); peasant.team = "min"; peasant.hp = 10; peasant.maxHp = 10;
        Player hungnu = new Player("匈奴", true, 4); hungnu.team = "xiongnu"; hungnu.hungnu = true; hungnu.hp = 5; hungnu.maxHp = 5;
        g.players.add(me); g.players.add(jin); g.players.add(qin); g.players.add(peasant); g.players.add(hungnu);

        final java.util.ArrayDeque<Runnable> q = new java.util.ArrayDeque<Runnable>();
        GameEngine.EngineHost host = new GameEngine.EngineHost() {
            public void log(String m) {}
            public void render() {}
            public void post(Runnable r, long d) { q.add(r); }
            public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(qin); }
            public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
            public void askCopy(CardDef src, java.util.List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
            public void showPlay(Player o, CardDef c, boolean isDef) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int a) {}
            public void hitImpact(Player a, Player t, int d) {}
            public void onGameOver(boolean win, Player w) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
            public void blowCardsAway(Player o, java.util.List<CardDef> cs) {}
            public void slideAway(Player o, CardDef c) {}
            public void onCrazy() {}
        };
        GameEngine e = new GameEngine(g, host);
        e.online = false;

        g.turnIdx = g.players.indexOf(qin);
        e.startTurn();
        assertEquals("秦军和其他人一样，每回合只能出一张牌", 0, qin.extraPlays);
    }

    @Test
    public void staplerNowGlueNextTurnSeparateCode() {
        Game g = new Game();
        g.mode = 0;
        Player self = new Player("我", false, 0);
        self.hp = 10; self.maxHp = 10;
        g.players.add(self);
        final List<String> logs = new java.util.ArrayList<String>();
        GameEngine.EngineHost host = new GameEngine.EngineHost() {
            public void log(String m) { logs.add(m); }
            public void render() {}
            public void post(Runnable r, long d) { r.run(); }
            public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(self); }
            public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
            public void askCopy(CardDef src, java.util.List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
            public void showPlay(Player o, CardDef c, boolean isDef) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int a) {}
            public void hitImpact(Player a, Player t, int d) {}
            public void onGameOver(boolean win, Player w) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
            public void blowCardsAway(Player o, java.util.List<CardDef> cs) {}
            public void slideAway(Player o, CardDef c) {}
            public void onCrazy() {}
        };
        GameEngine e = new GameEngine(g, host);

        // 钉书器：本回合立即可多出 3 张
        CardDef stapler = CardLibrary.byId("dingshuqi");
        CardDef sCard = new CardDef(stapler.id, stapler.name, stapler.stars, stapler.skills);
        e.resolveFunc(self, stapler.skills[0], sCard, new GameEngine.Callback() { public void done() {} });
        assertEquals("钉书器本回合立即可多出3张", 3, self.extraPlays);
        assertEquals("钉书器不影响下回合", 0, self.extraPlaysNext);

        // 强力胶棒：不是同一套代码，只加下回合 1 张
        self.extraPlays = 0;
        CardDef glue = CardLibrary.byId("qianglijiaobang");
        CardDef gCard = new CardDef(glue.id, glue.name, glue.stars, glue.skills);
        e.resolveFunc(self, glue.skills[0], gCard, new GameEngine.Callback() { public void done() {} });
        assertEquals("强力胶棒本回合不生效", 0, self.extraPlays);
        assertEquals("强力胶棒给下回合 1 次机会", 1, self.extraPlaysNext);
        assertTrue("日志应提强力胶棒而不是钉书器", logs.toString().contains("强力胶棒"));
    }

    @Test
    public void banliangqianIsTwoPhysDamage() {
        CardDef ban = CardLibrary.byId("fangkongbanliangqian");
        assertNotNull(ban);
        assertEquals(5, ban.stars);
        assertEquals("attack", ban.skills[0].type);
        assertEquals(2, ban.skills[0].val);
        assertEquals("phys", ban.skills[0].ele);
        assertEquals("半两钱只有一个攻击技能", 1, ban.skills.length);
    }

    /** 叠加 3 层控制：应跳满控制回合才自然解除，不能被防续控机制提前挣脱 */
    @Test
    public void stackedControlHoldsUntilStacksRunOut() throws Exception {
        Game g = new Game();
        g.mode = 4;
        g.crazy = false;
        g.rng = new java.util.Random(1);
        g.buildDeck();
        Player me = new Player("玩家", false, 0); me.hp = 20; me.maxHp = 20;
        Player foe = new Player("AI", true, 1); foe.hp = 20; foe.maxHp = 20;
        g.players.add(me); g.players.add(foe);

        final java.util.ArrayDeque<Runnable> q = new java.util.ArrayDeque<Runnable>();
        GameEngine.EngineHost host = new GameEngine.EngineHost() {
            public void log(String m) {}
            public void render() {}
            public void post(Runnable r, long d) { q.add(r); }
            public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(me); }
            public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
            public void askCopy(CardDef src, java.util.List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
            public void showPlay(Player o, CardDef c, boolean isDef) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int a) {}
            public void hitImpact(Player a, Player t, int d) {}
            public void onGameOver(boolean win, Player w) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
            public void blowCardsAway(Player o, java.util.List<CardDef> cs) {}
            public void slideAway(Player o, CardDef c) {}
            public void onCrazy() {}
        };
        GameEngine e = new GameEngine(g, host);
        e.online = false;

        foe.controlled = true; foe.ctrlStacks = 3; foe.controlSkipped = false; foe.coldControl = false;
        java.lang.reflect.Method after = GameEngine.class.getDeclaredMethod("afterStartTurn", Player.class);
        after.setAccessible(true);

        int releaseTurn = -1;
        for (int t = 1; t <= 5; t++) {
            g.turnIdx = 1;
            after.invoke(e, foe);
            q.clear();
            if (!foe.controlled) { releaseTurn = t; break; }
        }
        assertEquals("3 层控制应跳满后才解除（对齐原版口径：3 层跳 4 回合）", 4, releaseTurn);
        assertFalse("解除前不应触发挣脱免疫", foe.immuneControl);
    }

    @Test
    public void deskStoolEasyNormalAttacksThreePhys() throws Exception {
        Game g = new Game();
        g.mode = 4;
        g.crazy = false;
        g.rng = new java.util.Random(1);
        g.buildDeck();
        Player me = new Player("玩家", false, 0); me.hp = 20; me.maxHp = 20;
        Player foe = new Player("AI", true, 1); foe.hp = 20; foe.maxHp = 20;
        g.players.add(me); g.players.add(foe);

        final java.util.ArrayDeque<Runnable> q = new java.util.ArrayDeque<Runnable>();
        GameEngine.EngineHost host = new GameEngine.EngineHost() {
            public void log(String m) {}
            public void render() {}
            public void post(Runnable r, long d) { q.add(r); }
            public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(foe); }
            public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
            public void askCopy(CardDef src, java.util.List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
            public void showPlay(Player o, CardDef c, boolean isDef) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int a) {}
            public void hitImpact(Player a, Player t, int d) {}
            public void onGameOver(boolean win, Player w) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
            public void blowCardsAway(Player o, java.util.List<CardDef> cs) {}
            public void slideAway(Player o, CardDef c) {}
            public void onCrazy() {}
        };
        GameEngine e = new GameEngine(g, host);
        e.online = false;
        e.aiLevel = 0; // 简单：桌凳按 3 物理攻击

        CardDef dz = CardLibrary.byId("zhuozishangdengzi");
        Skill atk = new Skill("attack").val(3).ele("phys").text("造成3物理伤害");
        e.resolveAttack(me, foe, new CardDef(dz.id, dz.name, dz.stars, dz.skills), atk,
                new GameEngine.Callback() { public void done() {} });
        for (int i = 0; i < 60 && !q.isEmpty(); i++) q.poll().run();
        assertEquals("简单/普通桌凳应造成3物理伤害", 17, foe.hp);
    }

    @Test
    public void deskStoolControlOnHardAndOtherMode() throws Exception {
        Game g = new Game();
        g.mode = 4;
        g.crazy = false;
        g.rng = new java.util.Random(1);
        g.buildDeck();
        Player me = new Player("玩家", false, 0); me.hp = 20; me.maxHp = 20;
        Player foe = new Player("AI", true, 1); foe.hp = 20; foe.maxHp = 20;
        g.players.add(me); g.players.add(foe);

        final java.util.ArrayDeque<Runnable> q = new java.util.ArrayDeque<Runnable>();
        GameEngine.EngineHost host = new GameEngine.EngineHost() {
            public void log(String m) {}
            public void render() {}
            public void post(Runnable r, long d) { q.add(r); }
            public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(foe); }
            public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
            public void askCopy(CardDef src, java.util.List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
            public void showPlay(Player o, CardDef c, boolean isDef) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int a) {}
            public void hitImpact(Player a, Player t, int d) {}
            public void onGameOver(boolean win, Player w) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
            public void blowCardsAway(Player o, java.util.List<CardDef> cs) {}
            public void slideAway(Player o, CardDef c) {}
            public void onCrazy() {}
        };
        GameEngine e = new GameEngine(g, host);
        e.online = false;
        e.aiLevel = 2; // 困难：桌凳仍是控人

        CardDef dz = CardLibrary.byId("zhuozishangdengzi");
        Skill ctrl = null;
        for (Skill s : dz.skills) if ("control".equals(s.type)) ctrl = s;
        assertNotNull(ctrl);

        e.resolveControl(me, foe, new CardDef(dz.id, dz.name, dz.stars, dz.skills), ctrl,
                new GameEngine.Callback() { public void done() {} });
        assertTrue("困难桌凳应把 AI 控住", foe.controlled);
    }

    @Test
    public void hungnuRevivesAfterThreeTurns() throws Exception {
        Game g = new Game();
        g.mode = 5;
        g.rng = new java.util.Random(1);
        g.buildDeck();
        Player qin = new Player("秦军", true, 0); qin.team = "qin"; qin.hp = 50; qin.maxHp = 50;
        Player hungnu = new Player("匈奴", true, 1); hungnu.team = "xiongnu"; hungnu.hungnu = true;
        hungnu.hp = 0; hungnu.maxHp = 5; hungnu.dead = true;
        g.players.add(qin); g.players.add(hungnu);
        for (int i = 2; i < 6; i++) { Player o = new Player("友" + i, true, i); o.hp = 10; o.maxHp = 10; g.players.add(o); }

        final java.util.ArrayDeque<Runnable> q = new java.util.ArrayDeque<Runnable>();
        GameEngine.EngineHost host = new GameEngine.EngineHost() {
            public void log(String m) {}
            public void render() {}
            public void post(Runnable r, long d) { q.add(r); }
            public void pickTarget(GameEngine.TargetCallback cb) { cb.picked(qin); }
            public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) { cb.chosen(null, null); }
            public void askCopy(CardDef src, java.util.List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) { cb.canceled(); }
            public void showPlay(Player o, CardDef c, boolean isDef) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int a) {}
            public void hitImpact(Player a, Player t, int d) {}
            public void onGameOver(boolean win, Player w) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
            public void blowCardsAway(Player o, java.util.List<CardDef> cs) {}
            public void slideAway(Player o, CardDef c) {}
            public void onCrazy() {}
        };
        GameEngine e = new GameEngine(g, host);
        e.online = false;

        java.lang.reflect.Method m = GameEngine.class.getDeclaredMethod("afterStartTurn", Player.class);
        m.setAccessible(true);
        m.invoke(e, hungnu);
        assertTrue("第1回合仍阵亡休整", hungnu.dead);
        m.invoke(e, hungnu);
        assertTrue("第2回合仍阵亡休整", hungnu.dead);
        m.invoke(e, hungnu);
        assertFalse("第3回合满血复活", hungnu.dead);
        assertEquals(5, hungnu.hp);
    }
}
