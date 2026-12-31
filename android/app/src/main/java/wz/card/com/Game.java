package wz.card.com;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * 一局游戏的全部状态。
 */
public class Game {
    /** 三国·八王之乱：是否已进入终局、从第几回合进入（随残局存盘） */
    public boolean bagongStarted;
    public int bagongStartRound;
    /** 大秦模式的引擎状态快照（修长城/楚汉/秦二世），随残局一起存盘 */
    public String qin5;
    public List<CardDef> deck = new ArrayList<CardDef>();
    public List<CardDef> discard = new ArrayList<CardDef>();
    /** 最近一圈（每个活着的单位各行动一次）里全场实际打出去过的牌，坏了的时钟要用 */
    public List<CardDef> roundPlayed = new ArrayList<CardDef>();
    /** 本回合（当前这个玩家这一手）打出的牌 / 上一回合打出的牌：坏了的时钟拨回用 */
    public List<CardDef> turnPlayed = new ArrayList<CardDef>();
    public List<CardDef> lastTurnPlayed = new ArrayList<CardDef>();
    public List<Player> players = new ArrayList<Player>();
    public int turnIdx;
    /** 回合推进流水号：每推进一次 +1，用来识别"同一回合被重复 startTurn" */
    public int turnSerial;
    public boolean busy;
    public boolean gameOver;
    public boolean paused;
    public boolean training;
    /** 联机对局关掉实验室模组牌：对方手机没有这些牌，会认不出来 */
    public boolean allowMods = true;
    public int mode = 0;   // 0=经典，1=极寒，2=操场草坪，3=排球场，4=狂轰乱炸
    /** 狂轰乱炸：10 回合后进入彻底疯狂（无回合制、手牌上限100） */
    public boolean crazy;
    /** 硬盘/U盘复制次数修复开关：true=取消退回后保留剩余次数（不可无限复制）；false=旧 bug 行为（取消后重置回满，可无限复制） */
    public boolean copyFix = true;
    public int fieldRound = 0;   // 操场草坪：轮数（在场所有人各行动一次算 1 轮）
    public int lastActorIdx = -1;  // 上一个行动的人在 players 里的下标，用来判断是否翻到新的一轮
    public int pendingGas;
    /** 自定义模式的手牌上限（0 = 按默认 10 + 模组加成） */
    public int customHandCap;
    /** 自定义模式：全场攻击伤害加成 */
    public int customDmgBonus;
    /** 自定义模式：关掉自动补牌 */
    public boolean customNoRefill;        // 隔夜冰红茶：下回合开始时全体受的魔法伤害
    public long rngSeed = System.nanoTime();
    public Random rng = new Random(rngSeed);

    /** 手牌无上限（大数限制防溢出） */
    public static final int HAND_LIMIT = 999;
    /** 狂轰乱炸牌库：木凳子 / 铁架子 / 掉色的垫子 / 长在桌子上的凳子 */
    public static final java.util.Set<String> CHAOS_CARDS = new java.util.HashSet<String>(
            java.util.Arrays.asList("mudengzi", "tiejiazi", "diaosedianzi", "zhuozishangdengzi"));

    /** 四楼大会议室牌库：只有这十一种 */
    public static final java.util.Set<String> MEETING_CARDS = new java.util.HashSet<String>(
            java.util.Arrays.asList("mabu", "shiyiyangdemabu", "xieshuazi", "shuipen", "matong",
                    "yizi", "shiyongxiaosuda", "zhuozi", "tuobu", "fenfen", "fenbitou"));

    public void buildDeck() {
        deck.clear();
        // 铁实心球：一局只有 1% 概率发到，整局最多一张（各模式统一口径）
        boolean giveTieBall = rng.nextDouble() < 0.01;
        // 屎一样的跑操音乐：一局只有 2.5% 概率发到，整局最多一张（各模式统一口径）
        boolean givePaocao = rng.nextDouble() < 0.025;
        if (mode == 9) {
            // 自定义模式：默认用全部普通牌；选了「只用我的整合包」就只放那个包的牌
            Mods.Mode cm = Mods.currentMode(Mods.appCtx);
            boolean packOnly = cm != null && cm.packOnly && cm.packId != null && cm.packId.length() > 0;
            boolean noDef = cm != null && cm.noDef;
            boolean noControl = cm != null && cm.noControl;
            boolean noHeal = cm != null && cm.noHeal;
            boolean noTrue = cm != null && cm.noTrue;
            if (!packOnly) {
                for (CardDef d : CardLibrary.ALL) {
                    if (d.custom) continue;
                    if (!deckAllowed(d)) continue;
                    if ("tieshixinqiu".equals(d.id)) {
                        // 自定义模式原本每张放 2 份，铁实心球只发 1 张
                        if (giveTieBall) deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
                        continue;
                    }
                    if ("shiyiyangdepaocaoyinyue".equals(d.id)) {
                        // 跑操音乐：2.5% 概率才发到，整局最多一张
                        if (givePaocao) deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
                        continue;
                    }
                    if (noDef && isPureDefenseCard(d)) continue;
                    if (noControl && hasControlSkill(d)) continue;
                    if (noHeal && hasHealSkill(d)) continue;
                    if (noTrue && hasTrueDmg(d)) continue;
                    deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
                    deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
                }
            }
            if (cm != null) {
                customDmgBonus = cm.dmgBonus;
                customNoRefill = cm.noRefill;
            }
            if (cm != null && cm.packId != null && cm.packId.length() > 0) {
                for (CardDef d : Mods.packDeck(Mods.appCtx, cm.packId)) {
                    if (noDef && isPureDefenseCard(d)) continue;
                    if (noControl && hasControlSkill(d)) continue;
                    if (noHeal && hasHealSkill(d)) continue;
                    if (noTrue && hasTrueDmg(d)) continue;
                    deck.add(d);
                }
            }
            if (deck.isEmpty()) {
                // 兜底：包里一张牌都没有时也别开局空牌堆
                for (CardDef d : CardLibrary.ALL) {
                    if (d.custom || !deckAllowed(d)) continue;
                    deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
                }
            }
            // 「只用我的整合包」时不往里掺标准牌，牌堆就该只有包里的牌
            if (!noDef && !packOnly) ensureDefenseRatio();
            Collections.shuffle(deck, rng);
            return;
        }
        if (mode == 8) {
            // 四楼大会议室：清洁用品牌库，抹布多放（要靠它擦桌子）
            for (CardDef d : CardLibrary.ALL) {
                if (!deckAllowed(d)) continue;
                int copies = meetingCopies(d.id);
                for (int k = 0; k < copies; k++) {
                    deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
                }
            }
            Collections.shuffle(deck, rng);
            return;
        }
        if (mode == 4) {
            // 狂轰乱炸：牌堆只放这四种牌；铁架子整局只有开局发的 2 张，不进牌堆、补牌也不再生成
            for (CardDef d : CardLibrary.ALL) {
                if (!CHAOS_CARDS.contains(d.id)) continue;
                int copies = "tiejiazi".equals(d.id) ? 0 : 40;
                for (int k = 0; k < copies; k++) {
                    deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
                }
            }
            Collections.shuffle(deck, rng);
            return;
        }
        if (mode == 7) {
            // 三国模式：牌库就是大秦那套专属牌，去掉「大秦律法」，每种放 8 张（六人局手牌消耗快）
            for (CardDef d : CardLibrary.ALL) {
                if (!deckAllowed(d)) continue;
                if ("chanchehong".equals(d.id)) continue;   // 红星铲车不进三国牌堆
                int copies = d.sgOnly ? sgCopies(d.id) : 8;
                for (int k = 0; k < copies; k++) {
                    deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
                }
            }
            Collections.shuffle(deck, rng);
            return;
        }
        // 好牌（低概率）只放1张，普通牌放2张，降低好牌出现率
        java.util.Set<String> rare = new java.util.HashSet<String>(java.util.Arrays.asList(
            "xinguan", "van", "tietuguan", "chanche", "chaojisaozhou", "tuankan", "hanjiaxiaomao", "cilei",
            "huailedeshizhong", "wuzhonghonglanxiaofu", "zhongbiaopro", "xiangpi", "bijibendiannao",
            "zuqiuwang", "jiangzhuang", "chanchehong"));
        // 红星铲车：发牌只有 1% 概率发到，整局最多一张；市场仍可买，一颗星 150 五中币
        boolean giveRedChanche = rng.nextDouble() < 0.01;
        // 城南老虎：一局只有 5% 概率发到，整局最多一张（市场仍可买）
        boolean giveChengnan = rng.nextDouble() < 0.05;
        // 五年中考 / 请假条：5 星红星，一局只有 0.1% 概率发到，整局最多一张（市场仍可买）
        boolean giveRed5 = rng.nextDouble() < 0.001;
        for (CardDef d : CardLibrary.ALL) {
            if (!deckAllowed(d)) continue;
            if ("chanchehong".equals(d.id)) {
                if (giveRedChanche) deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
                continue;
            }
            // 城南老虎：5% 概率才发到，否则这局牌堆里没有
            if ("chengnanlaohu".equals(d.id)) {
                if (giveChengnan) deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
                continue;
            }
            // 五年中考 / 请假条：0.1% 概率才发到，否则这局牌堆里没有
            if ("wunianzhongkao".equals(d.id) || "qingjiatiao".equals(d.id)) {
                if (giveRed5) deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
                continue;
            }
            // 铁实心球：1% 概率才发到，否则这局牌堆里没有
            if ("tieshixinqiu".equals(d.id)) {
                if (giveTieBall) deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
                continue;
            }
            // 跑操音乐：2.5% 概率才发到，否则这局牌堆里没有
            if ("shiyiyangdepaocaoyinyue".equals(d.id)) {
                if (givePaocao) deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
                continue;
            }
            // 每张实体牌都用独立实例：同一张牌在牌堆里放两份，也必须是两个互不影响的对象
            // （否则复制牌的剩余次数、极寒冻结的按对象判定会互相串）
            deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
            if (!rare.contains(d.id)) deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
            // 纯防御牌（只有防御技能、没法主动打人）多放两份：一局里能摸到的防御牌多一点，但不至于满手都是
            if (!rare.contains(d.id) && isPureDefenseCard(d)) {
                deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
                deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
            }
        }
        // 实验室：启用的整合包里的自定义牌也进牌堆（每张按设置张数）；联机对局不放
        if (allowMods) deck.addAll(Mods.deckCards(Mods.appCtx, mode));
        ensureKeyDefenseCopies();
        ensureDefenseRatio();
        Collections.shuffle(deck, rng);
    }

    /** 带控制的牌（打中后控人） */
    private boolean hasControlSkill(CardDef d) {
        if (d == null || d.skills == null) return false;
        for (Skill s : d.skills) if (s.withControl || s.control || "control".equals(s.type)) return true;
        return false;
    }

    /** 带回血的牌 */
    private boolean hasHealSkill(CardDef d) {
        if (d == null || d.skills == null) return false;
        for (Skill s : d.skills) if (s.heal > 0) return true;
        return false;
    }

    /** 真伤牌 */
    private boolean hasTrueDmg(CardDef d) {
        if (d == null || d.skills == null) return false;
        for (Skill s : d.skills) if (s.trueDmg) return true;
        return false;
    }

    /** 这张牌带不带防御（能用来挡伤害）：防御技能，或挂上去一直挡伤害的防御型装备 */
    public static boolean hasDefense(CardDef d) {
        if (d == null || d.skills == null) return false;
        for (Skill s : d.skills) {
            if ("def".equals(s.type)) return true;
            if ("equip".equals(s.type) && isDefensiveEquip(s)) return true;
        }
        return false;
    }

    /** 防御型装备：口罩、静音耳机、疫苗、护具、盾、永久防御、免控这类，挂上去就是挡伤害用 */
    private static boolean isDefensiveEquip(Skill s) {
        if (s == null || s.eq == null) return false;
        String e = s.eq;
        return "headphoneMagic".equals(e) || "kouzhaoArmor".equals(e) || "immuno_magic".equals(e)
                || "physBlock1".equals(e) || "physBlock2".equals(e) || "adminGuard".equals(e)
                || "transferBoot".equals(e) || "immune_ctrl".equals(e) || "immune_neg".equals(e);
    }

    /** 关键防御牌保底：口罩、静音耳机、垃圾桶盖、美国队长的盾，每局至少各 3 张，
     *  免得 40% 防御牌全靠杂牌凑数，玩家一局都摸不到这几张实用防具 */
    private void ensureKeyDefenseCopies() {
        String[] key = {"kouzhao", "jingyin", "lajitonggai", "meiguodun"};
        for (String id : key) {
            CardDef def = CardLibrary.byId(id);
            if (def == null || !deckAllowed(def)) continue;
            int have = 0;
            for (CardDef c : deck) if (id.equals(c.id)) have++;
            while (have < 3) {
                deck.add(new CardDef(def.id, def.name, def.stars, def.skills));
                have++;
            }
        }
    }

    /**
     * 一局内的防御牌必须高于 40%：牌堆里防御牌不够就往里补纯防御牌的副本，
     * 避免整局“只会打人、挨打没牌防”。狂轰乱炸没有防御牌、大秦只放专属牌，这两种模式不动。
     */
    private void ensureDefenseRatio() {
        if (mode == 4 || mode == 5 || mode == 7) return;
        int total = deck.size();
        if (total == 0) return;
        int def = 0;
        for (CardDef c : deck) if (hasDefense(c)) def++;
        if (def * 10 > total * 4) return;   // 已高于 40%
        java.util.List<CardDef> pool = new ArrayList<CardDef>();
        java.util.List<CardDef> pure = new ArrayList<CardDef>();
        for (CardDef d : CardLibrary.ALL) {
            if (!deckAllowed(d) || d.custom) continue;
            if (!hasDefense(d)) continue;
            pool.add(d);
            if (isPureDefenseCard(d)) pure.add(d);
        }
        if (pool.isEmpty()) return;
        // 补牌顺序：先补纯被动防御牌（口罩、静音耳机、垃圾桶盖、修正带、橡皮这类只剩防御的），
        // 不够再补带攻击的防御牌（美国队长的盾这类）；两组都打乱，不能每次都只补牌库里排前面那几张
        java.util.List<CardDef> order = new ArrayList<CardDef>(pure);
        java.util.List<CardDef> rest = new ArrayList<CardDef>(pool);
        rest.removeAll(pure);
        Collections.shuffle(order, rng);
        Collections.shuffle(rest, rng);
        order.addAll(rest);
        if (order.isEmpty()) return;
        int i = 0, guard = 0;
        while (def * 10 <= total * 4 && guard++ < 600) {
            CardDef d = order.get(i++ % order.size());
            deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
            total++;
            def++;
        }
    }

    /** 开局发牌：按张数直接发。不再"没防御就塞一张"——用户定过口径，手里有没有防御牌全看自己摸到什么 */
    public void dealOpeningHand(Player p, int n) {
        drawCards(p, n);
    }

    /** 纯防御牌：一张也主动打不出去（没有攻击技能、没有主动功能技能），只剩防御用：
     *  修正带、橡皮、垃圾桶盖、口罩、静音耳机、太极拳这类 */
    private boolean isPureDefenseCard(CardDef d) {
        if (d == null || d.skills == null || d.skills.length == 0) return false;
        if (d.hasAttack()) return false;
        for (Skill s : d.skills) {
            if ("def".equals(s.type)) continue;
            if ("equip".equals(s.type) && isDefensiveEquip(s)) continue;
            return false;   // 带主动功能（控制/摸牌/回血/复制）的不算纯防御
        }
        return hasDefense(d);
    }

    /** 牌堆准入：雪块永不进牌堆（只能由雪球冻成）；雪球/冰溜子仅极寒模式出现；狂轰乱炸只放四种牌；大秦只放专属牌 */
    private boolean deckAllowed(CardDef d) {
        // 虚拟牌（冻硬的蜜雪冰冰奶茶这类）只能由规则当场生成，永远不进牌堆
        if (d.virtual) return false;
        // 吸卧白板：任何模式都发不到、市场买不了，仅大会议室胜利奖励
        if (d.skills != null) for (Skill s : d.skills) if (s != null && s.noDeckNoMarket) return false;
        if (mode == 4) return CHAOS_CARDS.contains(d.id);
        if (mode == 8) return MEETING_CARDS.contains(d.id);
        if (mode == 5) return d.qinOnly;
        // 三国：大秦专属牌去掉「大秦律法」+ 三国专属锦囊
        if (mode == 7) return (d.qinOnly && !"daqinlvfa".equals(d.id)) || d.sgOnly;
        if (d.custom) return true;
        if (d.qinOnly) return false;
        if (d.sgOnly) return false;
        if ("xuekuai".equals(d.id)) return false;
        if (mode != 1 && ("xueqiu".equals(d.id) || "bingliuzi".equals(d.id) || "manxuedeqiao".equals(d.id))) return false;
        return true;
    }

    /** 大会议室牌库张数：抹布要够擦桌子，纯攻击牌少一点 */
    private int meetingCopies(String id) {
        if ("mabu".equals(id)) return 16;
        if ("xieshuazi".equals(id)) return 8;
        if ("yizi".equals(id)) return 10;
        if ("fenbitou".equals(id)) return 10;
        if ("tuobu".equals(id)) return 8;
        if ("fenfen".equals(id)) return 8;
        if ("shuipen".equals(id)) return 6;
        if ("shiyiyangdemabu".equals(id)) return 5;
        if ("matong".equals(id)) return 5;
        if ("shiyongxiaosuda".equals(id)) return 5;
        if ("zhuozi".equals(id)) return 5;
        return 4;
    }

    /** 三国锦囊在牌堆里的张数：解场/弃牌多放几张，改变战局的大招只放 1 张 */
    private int sgCopies(String id) {
        if ("bingliangduan".equals(id)) return 6;
        if ("guohechaiqiao".equals(id)) return 6;
        if ("kongzhipai".equals(id)) return 4;
        if ("jiedaosharen".equals(id)) return 4;
        if ("xietianzi".equals(id)) return 3;
        if ("huoshaolianying".equals(id)) return 2;
        if ("sanguimaolu".equals(id)) return 2;
        if ("baguazhen".equals(id)) return 4;
        return 1;   // taoyuanjieyi：每局 1 张
    }

    public void shuffleDeck() {
        Collections.shuffle(deck, rng);
    }

    /** 统一弃牌入口：虚拟牌不进弃牌堆 */
    public void addDiscard(CardDef c) {
        if (c == null || c.virtual) return;
        if (discard.contains(c)) return;
        discard.add(c);
    }

    public void drawCards(Player p, int n) {
        if (p != null && (p.skipRefillTurn || p.noDrawTurns > 0 || p.beast)) return;   // 兵粮寸断 / 铲车刷子 / 召唤生物：摸不了牌
        for (int i = 0; i < n; i++) {
            if (p.hand.size() >= HAND_LIMIT) break;
            if (deck.isEmpty()) {
                if (mode == 5 || mode == 7) {
                    // 大秦只有 12 种专属牌，牌堆一循环原来会整堆回收弃牌堆；而米粮草是唯一回血牌、
                    // 每回合都被打出去，回收几次牌堆就变成一叠粮草，谁补牌都是粮草。
                    // 所以大秦牌堆循环时重发一副标准牌，保证每种牌都还有。
                    rebuildQinDeck();
                    if (deck.isEmpty()) break;
                } else {
                    if (discard.isEmpty()) break;
                    for (CardDef c : discard) {
                        if (c != null && !c.virtual) deck.add(c);
                    }
                    discard.clear();
                    shuffleDeck();
                }
            }
            int idx = pickUniqueIndex(p);
            if (idx < 0 && onlyOneStarDraw(p)) {
                // 身上挂着安全卫士：牌堆里一星牌摸完了，就把弃牌堆洗回来再找一次
                recycleDiscard();
                idx = pickUniqueIndex(p);
            }
            if (idx < 0) break;
            CardDef drawn = deck.remove(idx);
            stampMeetingCard(drawn);
            p.hand.add(drawn);
            // 极寒：回血牌刚发到手被冻住，下一回合才能用
            if (mode == 1) {
                boolean heal = false;
                for (Skill s : drawn.skills) if (s.heal > 0) heal = true;
                if (heal) p.fresh.add(drawn);
            }
        }
    }

    /** 大会议室：抹布摸到手就是「还能擦3次」，牌面右上角标剩几次 */
    public void stampMeetingCard(CardDef c) {
        if (mode == 8 && c != null && "mabu".equals(c.id) && c.copyRemain < 0) c.copyRemain = 3;
    }

    /** 抽牌选牌（四档，且都随机挑，不再固定摸牌堆最后一张）：
     * 1) 全场没人持有、自己也没有的 id；
     * 2) 自己没有的 id（别人手里有也行——大秦只有 24 张牌，6 个人分，硬要求"全场没人有"会把摸牌钉死在同一张上）；
     * 3) 自己手里同名牌份数最少的 id（避免一手全是米粮草）；
     * 4) 实在没得挑就随机。
     * 团刊只发给真人，AI 手牌里不出现。
     */
    /** 安全卫士（360/370）：身上还挂着它就本局只能摸到一星牌 */
    public boolean onlyOneStarDraw(Player p) {
        if (p == null || p.equips == null) return false;
        for (CardDef e : p.equips) {
            if (e == null || e.skills == null) continue;
            for (Skill sk : e.skills) if ("adminGuard".equals(sk.eq)) return true;
        }
        return false;
    }

    /** 把弃牌堆洗回牌堆（摸牌用） */
    private void recycleDiscard() {
        if (discard.isEmpty()) return;
        for (CardDef c : discard) if (c != null && !c.virtual) deck.add(c);
        discard.clear();
        shuffleDeck();
    }

    private int pickUniqueIndex(Player p) {
        boolean oneStar = onlyOneStarDraw(p);
        List<Integer> unseen = new ArrayList<Integer>();
        List<Integer> selfNew = new ArrayList<Integer>();
        List<Integer> fewest = new ArrayList<Integer>();
        List<Integer> any = new ArrayList<Integer>();
        int minCopies = Integer.MAX_VALUE;
        for (int i = 0; i < deck.size(); i++) {
            CardDef c = deck.get(i);
            if (c == null || c.virtual) continue;
            if (oneStar && c.stars > 1) continue;      // 安全卫士：只能摸一星牌
            if (p.isAI && ("tuankan".equals(c.id) || "jiangzhuang".equals(c.id))) continue;
            any.add(i);
            int copies = countInHand(p, c.id);
            if (copies == 0) {
                selfNew.add(i);
                if (!anyHandHas(c.id)) unseen.add(i);
            }
            if (copies < minCopies) { minCopies = copies; fewest.clear(); }
            if (copies == minCopies) fewest.add(i);
        }
        if (!unseen.isEmpty()) return unseen.get(rng.nextInt(unseen.size()));
        if (!selfNew.isEmpty()) return selfNew.get(rng.nextInt(selfNew.size()));
        if (!fewest.isEmpty()) return fewest.get(rng.nextInt(fewest.size()));
        if (!any.isEmpty()) return any.get(rng.nextInt(any.size()));
        return -1;
    }

    /** 大秦：重发一副标准专属牌（每种 2 张），打乱后放回牌堆 */
    private void rebuildQinDeck() {
        deck.clear();
        int copies = mode == 7 ? 8 : 2;
        for (CardDef d : CardLibrary.ALL) {
            if (!deckAllowed(d)) continue;
            if ("chanchehong".equals(d.id)) continue;
            int n = mode == 7 ? (d.sgOnly ? sgCopies(d.id) : 8) : copies;
            for (int k = 0; k < n; k++) {
                deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
            }
        }
        Collections.shuffle(deck, rng);
    }

    /** 某人手里某张牌有几份 */
    private int countInHand(Player p, String id) {
        int n = 0;
        for (CardDef c : p.hand) if (c != null && id.equals(c.id)) n++;
        return n;
    }

    private boolean handHas(Player p, String id) {
        for (CardDef c : p.hand) if (c != null && id.equals(c.id)) return true;
        return false;
    }

    private boolean anyHandHas(String id) {
        for (Player q : players) {
            if (q.dead || q.hp <= 0) continue;
            if (handHas(q, id)) return true;
        }
        return false;
    }

    public List<Player> alivePlayers() {
        List<Player> r = new ArrayList<Player>();
        for (Player p : players) if (!p.dead && p.hp > 0) r.add(p);
        return r;
    }

    public List<Player> aliveOthers(Player p) {
        List<Player> r = alivePlayers();
        r.remove(p);
        return r;
    }

    public Player current() {
        return players.get(turnIdx);
    }
}
