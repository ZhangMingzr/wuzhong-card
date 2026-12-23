package wz.card.com;

import org.junit.Test;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import static org.junit.Assert.assertTrue;

/**
 * 2026-12-16 新批 53 张牌压测：把新牌硬塞进双方手里，跑常规/极寒/河流/三国/大秦各模式，
 * 查崩溃、卡死、血量死亡不一致、控制计数残留、手牌超上限。
 */
public class StressNewBatchTest {

    static final int TOTAL = 600;

    static final String[] NEW_IDS = {
            "qingtongjue", "quqibaobaolong2", "xianka", "xueshenghui", "simujieding",
            "guangbokongzhiqi", "shiyiyangdeshanzi", "mingzigaizhang", "shubao", "xiaojingyushuaipao",
            "luntai", "xiaochao", "zhuangxuedemiantao", "diaogouchi", "zhengguan", "bandeng",
            "miehuoqi", "qixiaoxiaoqi", "shiyiyangdecilei", "jingyinerjipro", "xianglongzhapian",
            "paizhuozi", "sibangxiechoushui", "men", "jiaodai", "shanzipro", "liuzhongzhanqi",
            "shengqidejingboyu", "tieshixinqiu", "tianruidemaozi", "xiangpao", "chengnanlaohu",
            "huangjinzhujieshe", "chaojizhifeiji", "zhifeiji", "fenkeng", "mixuebingbingnaicha",
            "tangzhi", "luzhang", "zuhefangbaodun", "shiyiyangdepaocaoyinyue", "chaojimianshoutao",
            "cileipro", "shouji", "fangzhajinyuapp", "wawayu", "meidianzhongbiao", "wawayu2",
            "tuolaji", "qiche", "chaojixiaosuda", "diansanlun", "sanzhuangxiaosuda"
    };

    final List<String> findings = new ArrayList<String>();

    static class H implements GameEngine.EngineHost {
        final Game g;
        final Random r;
        final Deque<Runnable> q = new ArrayDeque<Runnable>();
        final List<String> logs = new ArrayList<String>();

        H(Game g, Random r) { this.g = g; this.r = r; }

        public void log(String m) { logs.add(m); }
        public void render() {}
        public void post(Runnable rn, long d) { q.add(rn); }

        public void pickTarget(GameEngine.TargetCallback cb) {
            List<Player> os = g.aliveOthers(g.current());
            if (os.isEmpty()) cb.canceled();
            else cb.picked(os.get(r.nextInt(os.size())));
        }
        public void askDefense(Player a, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb) {
            cb.chosen(null, null);
        }
        public void askCopy(CardDef src, List<GameEngine.CopyChoice> ch, int rem, GameEngine.CopyCallback cb) {
            cb.canceled();
        }
        public void showPlay(Player o, CardDef c, boolean isDef) {}
        public void clearBattle() {}
        public void floatDamage(Player t, int a) {}
        public void hitImpact(Player a, Player t, int d) {}
        public void onGameOver(boolean win, Player w) {}
        public void onPlayerOut(Player p) {}
        public void sfx(String t) {}
        public void blowCardsAway(Player o, List<CardDef> cs) {}
        public void slideAway(Player o, CardDef c) {}
        public void onCrazy() {}
    }

    private static void addCard(Player p, String id, int n) {
        CardDef proto = CardLibrary.byId(id);
        if (proto == null) return;
        for (int k = 0; k < n; k++) p.hand.add(new CardDef(proto.id, proto.name, proto.stars, proto.skills));
    }

    private void playOne(int mode, int seed, int playerCount) {
        Game g = new Game();
        g.mode = mode;
        g.rng = new Random(seed);
        g.buildDeck();
        Random r = new Random(seed);
        for (int i = 0; i < playerCount; i++) g.players.add(new Player("P" + i, true, i));
        // 大秦模式的单位由引擎自己铺，其他模式直接发牌
        if (mode != 5) {
            for (Player p : g.players) g.drawCards(p, 6);
            for (Player p : g.players) {
                for (int k = 0; k < 10; k++) {
                    addCard(p, NEW_IDS[r.nextInt(NEW_IDS.length)], 1);
                }
            }
        }
        g.turnIdx = 0;
        H h = new H(g, r);
        GameEngine e = new GameEngine(g, h);
        e.online = false;
        try {
            e.startTurn();
        } catch (Throwable t) {
            findings.add("开局异常 mode=" + mode + " seed=" + seed + " : " + t);
            return;
        }
        int steps = 0;
        while (!g.gameOver && !h.q.isEmpty() && steps < 2000) {
            Runnable rn = h.q.poll();
            try {
                rn.run();
            } catch (Throwable t) {
                findings.add("执行异常 mode=" + mode + " seed=" + seed + " step=" + steps + " : " + t);
                break;
            }
            steps++;
        }
        if (!g.gameOver) {
            findings.add("卡死/未结束 mode=" + mode + " seed=" + seed + " steps=" + steps);
        }
        for (Player p : g.players) {
            if (p.dead && p.hp > 0) findings.add("死亡标记与血量不一致 mode=" + mode + " seed=" + seed + " " + p.name);
            if (!p.dead && p.hp <= 0) findings.add("血量<=0 未判死亡 mode=" + mode + " seed=" + seed + " " + p.name);
            if (p.ctrlStacks < 0) findings.add("控制计数为负 mode=" + mode + " seed=" + seed + " " + p.name);
            if (!p.controlled && p.ctrlStacks > 0) findings.add("控制标记已清但计数残留 mode=" + mode + " seed=" + seed + " " + p.name);
            if (p.hand.size() > Game.HAND_LIMIT) findings.add("手牌超上限 mode=" + mode + " seed=" + seed + " " + p.name);
            if (p.hand.contains(null)) findings.add("手牌含空牌 mode=" + mode + " seed=" + seed);
        }
    }

    @Test
    public void run600NewCards() {
        int[] modes = {0, 1, 6, 7};
        for (int i = 0; i < TOTAL; i++) {
            int mode = modes[i % modes.length];
            int seed = 700000 + i;
            int n = 2 + (seed % 5);
            playOne(mode, seed, n);
        }
        System.out.println("新批压测：" + TOTAL + " 局，问题 " + findings.size() + " 条");
        for (String f : findings) System.out.println("  - " + f);
        assertTrue("发现 " + findings.size() + " 个问题：\n" + String.join("\n", findings), findings.isEmpty());
    }
}