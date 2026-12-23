import wz.card.com.*;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.*;

/**
 * 全AI自动对战测试：跑大量对局，验证不卡死、能正常分出胜负、牌数守恒。
 */
public class AutoTest {

    static int totalGames = 0;
    static int finishedGames = 0;
    static int errorGames = 0;
    static int maxSteps = 0;
    static List<String> errors = new ArrayList<String>();

    public static void main(String[] args) throws Exception {
        int runs = 200;
        int[] playerCounts = {2, 3, 4};
        Random rng = new Random(42);

        for (int g = 0; g < runs; g++) {
            int num = playerCounts[g % 3];
            totalGames++;
            runOneGame(num, rng, g);
        }

        System.out.println("========== 测试结果 ==========");
        System.out.println("总对局数: " + totalGames);
        System.out.println("正常结束: " + finishedGames);
        System.out.println("异常/卡死: " + errorGames);
        System.out.println("单局最大步数: " + maxSteps);
        if (!errors.isEmpty()) {
            System.out.println("--- 错误明细（前10条）---");
            for (int i = 0; i < Math.min(10, errors.size()); i++)
                System.out.println(errors.get(i));
        }
        System.out.println(errorGames == 0 ? "全部通过，无卡死" : "存在问题，需修复");
    }

    static void runOneGame(int num, Random rng, int gameIdx) {
        Game game = new Game();
        try {
            String[] names = {"甲", "乙", "丙", "丁"};
            for (int i = 0; i < num; i++) {
                game.players.add(new Player(names[i], true, 0xFF123456));
            }
            // 先安装监控List（捕获 add(null)），再 buildDeck 填牌
            game.deck = new GuardList("deck");
            game.discard = new GuardList("discard");
            for (Player p : game.players) {
                p.hand = new GuardList(p.name + ".hand");
                p.equips = new GuardList(p.name + ".equips");
            }
            game.buildDeck();
            // 牌堆刚建好、还没抽牌：记录真实总牌数和每个 id 的份数（普通牌2张、稀有牌1张）
            final int expectedTotal = game.deck.size();
            final Map<String, Integer> expectedLoc = new HashMap<String, Integer>();
            countLocations(game.deck, expectedLoc);
            for (Player p : game.players) game.drawCards(p, 10);
            game.turnIdx = rng.nextInt(game.players.size());

            final LinkedList<Runnable> queue = new LinkedList<Runnable>();
            final boolean[] over = {false};
            final Player[] winner = {null};

            GameEngine.EngineHost host = new MockHost(game, rng, queue, over, winner);
            GameEngine engine = new GameEngine(game, host);

            engine.startTurn();

            int steps = 0;
            int limit = 200000;
            String nullAt = null;
            while (!over[0] && steps < limit && !queue.isEmpty()) {
                Runnable r = queue.poll();
                r.run();
                steps++;
                if (nullAt == null) {
                    String found = findNull(game);
                    if (found != null) nullAt = "步数=" + steps + " 位置=" + found;
                }
            }
            if (steps > maxSteps) maxSteps = steps;

            if (!over[0]) {
                errorGames++;
                String qdesc = "";
                for (Runnable rr : queue) qdesc += "\n   " + rr.getClass().getName();
                String state = " deck=" + game.deck.size() + " discard=" + game.discard.size();
                for (Player p : game.players)
                    state += "\n   " + p.name + " hp=" + p.hp + " hand=" + p.hand.size()
                            + " equips=" + p.equips.size() + " dead=" + p.dead;
                errors.add("对局#" + gameIdx + "(" + num + "人) 卡死" + qdesc + state);
                return;
            }

            // 校验：只有一个存活
            int alive = 0;
            for (Player p : game.players) if (p.hp > 0) alive++;
            if (alive != 1) {
                errorGames++;
                errors.add("对局#" + gameIdx + " 结束时存活人数=" + alive + "（应为1）");
                return;
            }

            // 牌数守恒：牌堆+所有手牌+弃牌+装备 = 建堆时的总牌数
            int counted = game.deck.size() + game.discard.size();
            for (Player p : game.players) {
                counted += p.hand.size() + p.equips.size();
            }

            // 诊断1：虚拟牌是否泄漏到真集合
            int leak = countVirtual(game.deck) + countVirtual(game.discard);
            for (Player p : game.players) leak += countVirtual(p.hand) + countVirtual(p.equips);

            // 诊断2：每个 id 的最终份数应与建堆时一致（普通2、稀有1）
            Map<String, Integer> locCount = new HashMap<String, Integer>();
            countLocations(game.deck, locCount); countLocations(game.discard, locCount);
            int dupLocations = 0;
            for (Player p : game.players) {
                countLocations(p.hand, locCount); countLocations(p.equips, locCount);
            }
            for (Map.Entry<String, Integer> e : expectedLoc.entrySet()) {
                Integer got = locCount.get(e.getKey());
                if (got == null || got.intValue() != e.getValue().intValue()) dupLocations++;
            }
            // 收集缺失/重复的id详情
            StringBuilder bad = new StringBuilder();
            for (String id : allIds()) {
                Integer exp = expectedLoc.get(id);
                Integer k = locCount.get(id);
                int v = k == null ? 0 : k;
                int e = exp == null ? 0 : exp;
                if (v != e) bad.append(id).append("=").append(v).append("/").append(e).append(" ");
            }

            if (leak > 0 || counted != expectedTotal || dupLocations > 0) {
                errorGames++;
                errors.add("对局#" + gameIdx + " 守恒: counted=" + counted + "/" + expectedTotal
                        + " 虚拟泄漏=" + leak + " 位置异常牌=" + dupLocations
                        + " 异常[" + bad + "]"
                        + " [deck=" + game.deck.size() + " discard=" + game.discard.size()
                        + " 各类hand/equip=" + (counted - game.deck.size() - game.discard.size()) + "]");
                return;
            }

            finishedGames++;
        } catch (Exception e) {
            errorGames++;
            StringWriter sw = new StringWriter();
            e.printStackTrace(new PrintWriter(sw));
            String stack = sw.toString();
            // 只保留前几行
            String[] lines = stack.split("\n");
            StringBuilder sb = new StringBuilder("对局#" + gameIdx + " 异常: " + e);
            sb.append(" findNull=").append(findNull(game));
            for (int pi = 0; pi < game.players.size(); pi++) {
                Player pp = game.players.get(pi);
                if (pp.hand.contains(null)) sb.append("\n  ").append(pp.name).append(" hand=").append(pp.hand);
            }
            for (int k = 0; k < Math.min(4, lines.length); k++) sb.append("\n  ").append(lines[k].trim());
            errors.add(sb.toString());
        }
    }

    static List<String> allIds() {
        List<String> r = new ArrayList<String>();
        for (CardDef c : CardLibrary.ALL) r.add(c.id);
        return r;
    }

    static String findNull(Game game) {
        if (game.deck.contains(null)) return "deck";
        if (game.discard.contains(null)) return "discard";
        for (int i = 0; i < game.players.size(); i++) {
            Player p = game.players.get(i);
            if (p.hand.contains(null)) return "player" + i + ".hand";
            if (p.equips.contains(null)) return "player" + i + ".equips";
        }
        return null;
    }

    static int countVirtual(List<CardDef> list) {
        int n = 0;
        for (CardDef c : list) if (c != null && c.virtual) n++;
        return n;
    }

    static void countLocations(List<CardDef> list, Map<String, Integer> map) {
        for (CardDef c : list) {
            if (c == null || c.virtual) continue;
            Integer k = map.get(c.id);
            map.put(c.id, k == null ? 1 : k + 1);
        }
    }

    static class GuardList extends ArrayList<CardDef> {
        String tag;
        GuardList(String tag) { this.tag = tag; }
        public boolean add(CardDef c) {
            if (c == null) {
                throw new RuntimeException("!!add(null) 到 " + tag, new Throwable("源头"));
            }
            return super.add(c);
        }
        public void add(int idx, CardDef c) {
            if (c == null) throw new RuntimeException("!!add(null," + idx + ") 到 " + tag, new Throwable("源头"));
            super.add(idx, c);
        }
        public boolean addAll(java.util.Collection<? extends CardDef> col) {
            for (CardDef c : col) add(c);
            return true;
        }
    }

    static class MockHost implements GameEngine.EngineHost {
        Game game; Random rng; LinkedList<Runnable> queue;
        boolean[] over; Player[] winner;
        MockHost(Game g, Random r, LinkedList<Runnable> q, boolean[] o, Player[] w) {
            game = g; rng = r; queue = q; over = o; winner = w;
        }
        public void log(String msg) { }
        public void render() { }
        public void post(Runnable r, long delay) { queue.add(r); }
        public void pickTarget(GameEngine.TargetCallback cb) {
            List<Player> os = game.aliveOthers(game.players.get(0));
            if (os.isEmpty()) cb.canceled();
            else cb.picked(os.get(rng.nextInt(os.size())));
        }
        public void askDefense(Player at, CardDef ac, Skill ask, int dmg,
                               GameEngine.DefenseCallback cb) {
            // 全AI不会走到这里，兜底随机
            if (rng.nextBoolean()) cb.chosen(null, null);
            else cb.chosen(null, null);
        }
        public void askCopy(CardDef src, List<GameEngine.CopyChoice> choices, int rem,
                            GameEngine.CopyCallback cb) {
            if (choices.isEmpty()) cb.canceled();
            else cb.chosen(choices.get(rng.nextInt(choices.size())));
        }
        public void showPlay(Player o, CardDef c, boolean isDef) { }
        public void clearBattle() { }
        public void floatDamage(Player t, int a) { }
        public void sfx(String type) { }
        public void onGameOver(boolean win, Player w) {
            over[0] = true; winner[0] = w;
        }
        public void onPlayerOut(Player p) { }
        public void blowCardsAway(Player owner, java.util.List<CardDef> cards) { }
        public void onCrazy() { }
        public void slideAway(Player owner, CardDef card) { }
        public void hitImpact(Player attacker, Player target, int dmg) { }
    }
}
