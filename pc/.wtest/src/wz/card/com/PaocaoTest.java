package wz.card.com;

import java.lang.reflect.Method;

/** 跑操音乐：1) 任何防御牌都能挡 2) 每局 2.5% 概率发到且最多 1 张 */
public class PaocaoTest {

    static boolean canAIUse(GameEngine e, Skill s, Skill atk, String ele) throws Exception {
        Method m = GameEngine.class.getDeclaredMethod("canAIUse", Skill.class, Skill.class, String.class);
        m.setAccessible(true);
        return (Boolean) m.invoke(e, s, atk, ele);
    }

    public static void main(String[] a) throws Exception {
        Game g = new Game();
        g.mode = 0;
        g.players.add(new Player("P0", false, 0xFF2980B9));
        g.players.add(new Player("P1", false, 0xFFE74C3C));
        GameEngine e = new GameEngine(g, new GameEngine.EngineHost() {
            public void log(String msg) {}
            public void render() {}
            public void post(Runnable r, long d) { r.run(); }
            public void pickTarget(GameEngine.TargetCallback cb) {}
            public void askDefense(Player at, CardDef c, Skill s, int d, GameEngine.DefenseCallback cb) {}
            public void askCopy(CardDef src, java.util.List<GameEngine.CopyChoice> ch, int r, GameEngine.CopyCallback cb) {}
            public void showPlay(Player o, CardDef c, boolean isDef) {}
            public void showEnemyHand(Player p) {}
            public void showEnemyHand(Player p, String s) {}
            public void cardSunk(Player o, CardDef c) {}
            public void clearBattle() {}
            public void floatDamage(Player t, int amt) {}
            public void hitImpact(Player a, Player t, int d) {}
            public void onGameOver(boolean w, Player win) {}
            public void onPlayerOut(Player p) {}
            public void sfx(String t) {}
            public void blowCardsAway(Player o, java.util.List<CardDef> c) {}
            public void slideAway(Player o, CardDef c) {}
            public void onCrazy() {}
            public void bgmMarch(boolean on) {}
            public void pickPhoneOrder(java.util.List<CardDef> p, GameEngine.PhoneOrderCallback cb) {}
        });

        CardDef paocao = CardLibrary.byId("shiyiyangdepaocaoyinyue");
        Skill atkKill = paocao.skills[0];
        // 普通物理格挡牌（dmg>0、无 eleBlock）：魔法来袭平时不亮
        CardDef grille = null;
        for (CardDef c : CardLibrary.ALL) {
            if (c.skills == null || c.skills.length == 0) continue;
            Skill s = c.skills[0];
            if ("def".equals(s.type) && s.dmg > 0 && s.eleBlock == null && s.defOnly == null && !"dodge".equals(s.defMode)
                    && !s.reflectPhys && !s.dismantle && !s.transferAll && !s.shieldBy && s.defMode == null) { grille = c; break; }
        }
        System.out.println("普通格挡牌=" + (grille == null ? "缺" : grille.id + "/" + grille.name));
        if (grille != null) {
            Skill gs = grille.skills[0];
            Skill normalMagic = new Skill("attack"); normalMagic.val = 3; normalMagic.ele = "magic";
            System.out.println("[普通魔法攻击] 普通格挡牌可防=" + canAIUse(e, gs, normalMagic, "magic") + "（期望 false）");
            System.out.println("[跑操音乐] 普通格挡牌可防=" + canAIUse(e, gs, atkKill, "magic") + "（期望 true）");
        }
        // 路障
        Skill lz = CardLibrary.byId("luzhang").skills[0];
        System.out.println("[跑操音乐] 路障可防=" + canAIUse(e, lz, atkKill, "magic") + "（期望 true）");
        // 免魔法防具
        CardDef jingyin = CardLibrary.byId("jingyin");
        if (jingyin != null) System.out.println("[跑操音乐] 静音耳机可防=" + canAIUse(e, jingyin.skills[0], atkKill, "magic") + "（期望 true）");

        // 概率：建 4000 次牌堆
        int hit = 0, multi = 0, maxCnt = 0;
        for (int t = 0; t < 4000; t++) {
            Game gg = new Game(); gg.mode = 0; gg.buildDeck();
            int n = 0;
            for (CardDef c : gg.deck) if ("shiyiyangdepaocaoyinyue".equals(c.id)) n++;
            if (n > 0) hit++;
            if (n > 1) multi++;
            maxCnt = Math.max(maxCnt, n);
        }
        System.out.printf("4000 局里出现跑操音乐 %d 次 = %.2f%%（期望 2.5%%），单局最多 %d 张，超 1 张的局=%d%n",
                hit, 100.0 * hit / 4000, maxCnt, multi);
    }
}
