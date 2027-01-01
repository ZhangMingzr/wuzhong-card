package wz.card.com;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * 新年答题活动题库。
 *
 * 原子事实来自两处：
 *  1) CardLibrary.ALL 里每张牌的牌类、稀有度、攻击属性、模式归属（直接读源码，保证答案和游戏一致）；
 *  2) 已在对局里定稿的规则常识。
 *
 * 每个原子事实按「题干措辞变体 × 选项顺序变体」展开成多条互不相同的题，
 * 池规模目标 ≥10000；每条题有稳定 id，已答过的题会记进 prefs，开局优先抽没答过的，
 * 池耗尽后再清空记录允许重刷。判对错按选项内容比对，不依赖固定位置。
 */
public final class QuizBank {

    public static final int QUESTIONS_PER_ROUND = 10;
    public static final int COINS_PER_CORRECT = 10000;

    public static class Item {
        public String id;
        public String stem;
        public String[] options;
        public int answer; // 洗牌后的正确位置
    }

    private static List<Item> cache;

    private QuizBank() {}

    private static String typeLabel(String t) {
        if ("attack".equals(t)) return "攻击牌";
        if ("def".equals(t)) return "防御牌";
        if ("control".equals(t)) return "控制牌";
        if ("equip".equals(t)) return "装备牌";
        return "功能牌";
    }

    private static String firstType(CardDef c) {
        if (c.skills != null && c.skills.length > 0 && c.skills[0] != null) return c.skills[0].type;
        return "func";
    }

    /** 取第一张攻击技能的伤害属性 phys/magic；无攻击技能返回 null */
    private static String attackEle(CardDef c) {
        Skill s = attackSkill(c);
        return s == null ? null : s.ele;
    }

    private static Skill attackSkill(CardDef c) {
        if (c.skills == null) return null;
        for (Skill s : c.skills) if ("attack".equals(s.type)) return s;
        return null;
    }

    /** 从所有技能里找第一个带某非零标记的功能/装备技能 */
    private static Skill firstSkillWith(CardDef c, int kind) {
        if (c.skills == null) return null;
        for (Skill s : c.skills) {
            if (kind == 1 && s.heal > 0) return s;
            if (kind == 2 && s.draw > 0) return s;
            if (kind == 3 && "control".equals(s.type)) return s;
        }
        return null;
    }

    /** 生成正确值 + 邻近数值干扰项（1..12），返回纯数字选项数组 */
    private static String[] numOpts(int v) {        java.util.LinkedHashSet<Integer> set = new java.util.LinkedHashSet<Integer>();
        set.add(v);
        int[] offs = {-1, 1, -2, 2, -3, 3};
        for (int o : offs) {
            if (set.size() >= 4) break;
            int x = v + o;
            if (x >= 1 && x <= 12) set.add(x);
        }
        for (int x = 1; set.size() < 4; x++) set.add(x);
        List<String> r = new ArrayList<String>();
        for (int x : set) r.add(String.valueOf(x));
        return r.toArray(new String[0]);
    }

    /** 正确牌名 + 其他牌名干扰项，返回 4 个选项 */
    private static String[] otherCardNames(String excludeId, String correctName, Random rnd) {
        List<String> names = new ArrayList<String>();
        for (CardDef x : CardLibrary.ALL) {
            if (x == null || x.virtual || x.id.equals(excludeId)) continue;
            if (!names.contains(x.name)) names.add(x.name);
        }
        java.util.Collections.shuffle(names, rnd);
        List<String> r = new ArrayList<String>();
        r.add(correctName);
        for (String n : names) {
            if (r.size() >= 4) break;
            if (!n.equals(correctName)) r.add(n);
        }
        while (r.size() < 4) r.add("其他牌");
        return r.toArray(new String[0]);
    }

    public static synchronized List<Item> all() {
        if (cache != null) return cache;
        List<Item> out = new ArrayList<Item>();

        // 题干措辞模板：同一事实换说法也算一条新题
        String[] typeStems = {
                "【%s】属于哪一类？",
                "「%s」的牌类是什么？",
                "下面关于「%s」牌类的说法，哪个对？"
        };

        // 先登记原子事实：factId, stemTemplate, optionContents, correctContent
        List<String[]> facts = new ArrayList<String[]>();
        // 数组元素: [factId, 模板, 选项逗号分隔, 正确项]

        String[] rangedStems = {
                "河流战争里，「%s」属于哪一类？",
                "在河流战争中，「%s」能不能直接过河？"
        };
        String[] exclStems = {
                "「%s」主要在哪个模式里出现？",
                "卡牌「%s」的模式归属是？"
        };
        String[] eleStems = {
                "「%s」的攻击是什么伤害属性？",
                "卡牌「%s」造成的是哪一类伤害？"
        };
        String[] dmgValStems = {
                "「%s」命中后造成几点伤害？",
                "卡牌「%s」的攻击伤害是多少？"
        };
        String[] healValStems = {
                "「%s」能回复几点血量？",
                "打出「%s」后回多少血？"
        };
        String[] drawValStems = {
                "「%s」打出后能摸几张牌？",
                "卡牌「%s」打完补几张手牌？"
        };
        String[] ctrlTurnStems = {
                "「%s」控制目标几个回合？",
                "被「%s」控住要多久才能出牌？"
        };
        String[] tdmgStems = {
                "「%s」的攻击能不能被普通防御挡住？",
                "下面关于「%s」伤害的说法，哪个对？"
        };
        String[] gainStems = {
                "打出「%s」后会获得哪张牌？",
                "「%s」打完之后补到手里的是哪张？"
        };
        String[] aoeStems = {
                "「%s」的效果影响范围是？",
                "「%s」是只打一个人，还是打所有人？"
        };

        for (CardDef c : CardLibrary.ALL) {
            if (c == null || c.name == null || c.virtual) continue;

            String t = typeLabel(firstType(c));
            String[] typeOpts = {"攻击牌", "防御牌", "控制牌", "功能牌", "装备牌"};
            facts.add(new String[]{"type:" + c.id, join2(typeStems), join(typeOpts), t});

            String ele = attackEle(c);
            if (ele != null) {
                String eleAns = "magic".equals(ele) ? "魔法伤害" : "物理伤害";
                facts.add(new String[]{"ele:" + c.id, join2(eleStems), join(new String[]{"物理伤害", "魔法伤害"}), eleAns});
            }
            if (CardLibrary.isRanged(c)) {
                String[] rngOpts = {"远程攻击牌", "近战攻击牌"};
                facts.add(new String[]{"ranged:" + c.id, join2(rangedStems), join(rngOpts), "远程攻击牌"});
            }
            if (c.qinOnly) {
                String[] exclOpts = {"大秦模式专属牌", "三国模式专属牌", "通用牌"};
                facts.add(new String[]{"excl:" + c.id, join2(exclStems), join(exclOpts), "大秦模式专属牌"});
            }
            if (c.sgOnly) {
                String[] exclOpts = {"大秦模式专属牌", "三国模式专属牌", "通用牌"};
                facts.add(new String[]{"excl:" + c.id, join2(exclStems), join(exclOpts), "三国模式专属牌"});
            }

            Skill atk = attackSkill(c);
            if (atk != null && atk.val >= 1 && atk.val <= 10) {
                facts.add(new String[]{"dmgval:" + c.id, join2(dmgValStems), join(numOpts(atk.val)), String.valueOf(atk.val)});
            }

            Skill healS = firstSkillWith(c, 1);
            if (healS != null && healS.heal >= 1 && healS.heal <= 3) {
                facts.add(new String[]{"healval:" + c.id, join2(healValStems), join(numOpts(healS.heal)), String.valueOf(healS.heal)});
            }

            Skill drawS = firstSkillWith(c, 2);
            if (drawS != null && drawS.draw >= 1 && drawS.draw <= 5) {
                facts.add(new String[]{"drawval:" + c.id, join2(drawValStems), join(numOpts(drawS.draw)), String.valueOf(drawS.draw)});
            }

            Skill ctrlS = firstSkillWith(c, 3);
            if (ctrlS != null) {
                int turns = ctrlS.ctrlTurns <= 0 ? 1 : ctrlS.ctrlTurns;
                facts.add(new String[]{"ctrlturn:" + c.id, join2(ctrlTurnStems), join(numOpts(turns)), String.valueOf(turns)});
            }

            if (atk != null && atk.trueDmg) {
                facts.add(new String[]{"tdmg:" + c.id, join2(tdmgStems),
                        join(new String[]{"不能，是真伤，普通防御无效", "能，可以被普通防御抵消"}), "不能，是真伤，普通防御无效"});
            }

            // 获得哪张牌：打出后 gainCardId 指定的牌
            for (Skill s : c.skills) {
                if (s == null || s.gainCardId == null || s.gainCardId.isEmpty()) continue;
                CardDef g = CardLibrary.byId(s.gainCardId);
                if (g == null) continue;
                String[] gainOpts = otherCardNames(c.id, g.name, new Random(c.id.hashCode() * 131L));
                facts.add(new String[]{"gain:" + c.id, join2(gainStems), join(gainOpts), g.name});
                break;
            }

            // 单体还是全体
            boolean aoe = false;
            for (Skill s : c.skills) {
                if (s != null && (s.allOthers || s.allInclusive || s.ctrlAllOthers)) { aoe = true; break; }
            }
            facts.add(new String[]{"aoe:" + c.id, join2(aoeStems),
                    join(new String[]{"影响全体（多人）", "只影响单体目标"}),
                    aoe ? "影响全体（多人）" : "只影响单体目标"});
        }

        // 规则常识（答案均来自对局定稿口径，勿凭印象改）
        addRule(facts, "rule:hp", "开局每人初始血量是多少？",
                new String[]{"5 血", "10 血", "15 血", "20 血"}, "10 血");
        addRule(facts, "rule:hand", "开局每人初始手牌是几张？",
                new String[]{"5 张", "10 张", "15 张", "20 张"}, "10 张");
        addRule(facts, "rule:people", "一局对战可选多少人？",
                new String[]{"1~4 人", "2~6 人", "3~8 人", "1~6 人"}, "2~6 人");
        addRule(facts, "rule:crazy", "狂轰乱炸模式第几回合进入彻底疯狂？",
                new String[]{"第 5 回合", "第 8 回合", "第 10 回合", "第 12 回合"}, "第 10 回合");
        addRule(facts, "rule:shixin", "普通实心球直接把人打死的概率是？",
                new String[]{"1%", "5%", "10%", "25%"}, "1%");
        addRule(facts, "rule:jin", "防诈金鱼 APP 的效果是？",
                new String[]{"每回合回 1 血", "整局免负面", "免控一次", "每次摸一张"}, "整局免负面");
        addRule(facts, "rule:370", "身上挂着 370 安全卫士时，摸牌的限制是？",
                new String[]{"只能摸一星牌", "不能摸牌", "每回合掉 2 血", "要弃一张牌"}, "只能摸一星牌");
        addRule(facts, "rule:candy", "第一次吃糖会获得什么？",
                new String[]{"糖纸", "金币", "护盾", "什么都没有"}, "糖纸");
        addRule(facts, "rule:coins", "答对一道题可得多少五中币？",
                new String[]{"1000", "5000", "10000", "100000"}, "10000");
        addRule(facts, "rule:count", "一轮答题一共有多少道题？",
                new String[]{"5 道", "10 道", "15 道", "20 道"}, "10 道");
        addRule(facts, "rule:full", "10 道全对一共可得多少五中币？",
                new String[]{"10000", "50000", "100000", "200000"}, "100000");
        addRule(facts, "rule:ranged", "河流战争里能直接过河的是哪类牌？",
                new String[]{"近战牌", "远程牌", "防御牌", "装备牌"}, "远程牌");
        addRule(facts, "rule:globe", "地球仪的效果是？",
                new String[]{"免疫所有伤害三回合", "接下来一回合不受伤害", "反打受到的伤害", "摸两张牌"}, "接下来一回合不受伤害");
        addRule(facts, "rule:phys", "3 点物理伤害能不能被物理防御抵消？",
                new String[]{"可以，能被物防抵消", "不能，是真伤", "只能魔法挡", "随机抵消"}, "可以，能被物防抵消");
        addRule(facts, "rule:xiongnu", "大秦模式里匈奴的血上限是？",
                new String[]{"3", "5", "10", "15"}, "5");
        addRule(facts, "rule:revive", "大秦模式里匈奴的复活方式是？",
                new String[]{"不复活", "复活 1 次", "复活 3 次", "无限轮复活"}, "无限轮复活");
        addRule(facts, "rule:xiangyu", "秦军死后，农民军会变成谁？",
                new String[]{"刘邦", "项羽", "韩信", "虞姬"}, "项羽");
        addRule(facts, "rule:wrong", "答错一道题时，本轮奖励怎么算？",
                new String[]{"整轮奖励清零", "这道题不计币，其余答对照算", "奖励翻倍", "倒扣五中币"}, "这道题不计币，其余答对照算");
        addRule(facts, "rule:modes", "游戏里一共多少种模式？",
                new String[]{"8 种", "9 种", "10 种", "12 种"}, "10 种");
        addRule(facts, "rule:screw", "螺丝这类防御牌防御后会怎样？",
                new String[]{"保留在手里", "用一次就弃掉", "变成攻击牌", "直接进仓库"}, "保留在手里");
        addRule(facts, "rule:yuwen-hat", "语文老师的帽子给的物理防御有什么特点？",
                new String[]{"永久保留，受物理攻击也不消失", "抵消一次后就消失", "只挡魔法", "属于真实护盾"}, "永久保留，受物理攻击也不消失");
        addRule(facts, "rule:xiangyu-death", "楚汉局里项羽的血量降到多少会乌江自刎？",
                new String[]{"低于 3 点", "低于 1 点", "低于 5 点", "低于 10 点"}, "低于 3 点");
        addRule(facts, "rule:true-def", "真实伤害被普通物理防御碰到时会怎样？",
                new String[]{"挡不住，直接生效", "被抵消一半", "被完全抵消", "转化为魔法伤害"}, "挡不住，直接生效");
        addRule(facts, "rule:cold-sleep", "极寒模式里处于睡眠状态，能不能挨过寒冷？",
                new String[]{"不能，睡觉只免被攻击，不免寒冷", "能，睡着就不会冷", "能，睡眠期间免疫寒冷", "看概率扛住"}, "不能，睡觉只免被攻击，不免寒冷");

        // 玩法机制 / 奖励规则 / 阵营归属类
        addRule(facts, "rule:loot", "把对方打死后，击杀者能从死者身上拿走什么？",
                new String[]{"死者的全部手牌", "死者的全部装备", "手牌加装备都拿走", "弃牌堆里的牌"}, "死者的全部手牌");
        addRule(facts, "rule:loot-cond", "哪种情况击杀者不会舔死者的手牌？",
                new String[]{"死者是自杀、中毒、反伤或环境掉血等无明确凶手", "凶手明确且还活着", "死者是普通 AI", "死者还剩残血"}, "死者是自杀、中毒、反伤或环境掉血等无明确凶手");
        addRule(facts, "rule:tiger-target", "东北大林子虎这种中立野兽会攻击谁？",
                new String[]{"包括召唤者在内的所有人", "只打召唤者本人", "从不打召唤者", "只打对面 AI"}, "包括召唤者在内的所有人");
        addRule(facts, "rule:river-island", "河流战争里，跟自己同一岛上的人互相打牌会怎样？",
                new String[]{"不掉血（同岛友方）", "照常掉血", "直接被控", "反扣血"}, "不掉血（同岛友方）");
        addRule(facts, "rule:river-island2", "河流战争里，跨岛打到对方的牌造成什么？",
                new String[]{"正常掉血", "不掉血", "被抵消", "只控不打"}, "正常掉血");
        addRule(facts, "rule:market-coin", "五中币在市场上的买卖规则是？",
                new String[]{"只能卖出，不能购买", "只能购买，不能卖出", "既能买也能卖", "市场用不了五中币"}, "只能卖出，不能购买");
        addRule(facts, "rule:split-same", "光盘、粉笔这类分裂牌，两个攻击目标能不能选同一个人？",
                new String[]{"可以，可重复选同一目标", "不行，必须选两个人", "只能选同一队", "看概率"}, "可以，可重复选同一目标");
        addRule(facts, "rule:woodtable", "木桌子多选控制时，两回合控制能不能叠在同一个人身上？",
                new String[]{"可以，叠成两回合控制", "不行，必须控两个人", "只能控一回合", "叠不上，会覆盖"}, "可以，叠成两回合控制");
        addRule(facts, "rule:cold-wolf", "极寒模式里被抱起的狼下场后会怎样？",
                new String[]{"被冻死，打出后自己还得忍受伤害，等于白打", "平安打出，正常劈死对方", "立刻冻结对面", "变成装备保留"}, "被冻死，打出后自己还得忍受伤害，等于白打");
        addRule(facts, "rule:xiongnu-retreat", "大秦模式里匈奴出场后，撤退几个回合再满血回归？",
                new String[]{"1", "3", "5", "10"}, "3");
        addRule(facts, "rule:coexist", "正式版和测试版能不能装在同一台手机上？",
                new String[]{"可以，包名不同可共存", "不能，会互相覆盖", "只能留一个", "正式版能盖测试版"}, "可以，包名不同可共存");
        addRule(facts, "rule:summon-phys", "召唤生物 / 奖励牌的攻击属于什么性质？",
                new String[]{"普通物理伤害，能被防御", "真实伤害，防不住", "穿透伤害", "魔法伤害"}, "普通物理伤害，能被防御");
        addRule(facts, "rule:warm", "保暖装备在极寒模式里的作用是？",
                new String[]{"抵御极寒冷害（保暖）", "增加攻击力", "每回合回血", "额外摸一张牌"}, "抵御极寒冷害（保暖）");
        addRule(facts, "rule:hat-def", "屎一样的帽子给的物防属于哪一种？",
                new String[]{"普通防御，抵消后消失", "永久物防，一直保留", "真实护盾", "魔法免疫"}, "普通防御，抵消后消失");
        addRule(facts, "rule:chu-han-def", "大秦楚汉局里，秦军死后存活的玩家一方转为？",
                new String[]{"防守方（永久防+2、无加伤）", "进攻方（伤害+3）", "直接复活满血", "变成项羽"}, "防守方（永久防+2、无加伤）");
        addRule(facts, "rule:snow-carve", "雪雕给的防御属于哪一种？",
                new String[]{"普通物理防御，可被锹类牌铲走", "永久防御，一直保留", "魔法护盾", "真实伤害"}, "普通物理防御，可被锹类牌铲走");
        addRule(facts, "rule:summon-loot", "打死老虎这类召唤生物，能不能舔到它的手牌？",
                new String[]{"不能，召唤生物不掉手牌", "能，拿走全部手牌", "能，只拿一张", "看概率舔到"}, "不能，召唤生物不掉手牌");

        // 变体数：保证池规模 ≥10000；题干按模板轮换，选项按种子洗牌
        int factsSize = facts.size();
        int variants = Math.max(1, (10000 + factsSize - 1) / factsSize);

        for (int f = 0; f < facts.size(); f++) {
            String[] fact = facts.get(f);
            String factId = fact[0];
            String[] templates = splitTemplates(fact[1]);
            String[] opts = fact[2].split("\u0001");
            String correct = fact[3];

            for (int v = 0; v < variants; v++) {
                Random rnd = new Random(factId.hashCode() * 31L + v * 7L);
                List<String> optList = new ArrayList<String>();
                Collections.addAll(optList, opts);
                Collections.shuffle(optList, rnd);

                Item it = new Item();
                it.id = factId + "#v" + v;
                String tpl = templates[v % templates.length];
                it.stem = tpl; // 规则题模板里直接写死题干；牌题模板带 %s
                if (!factId.startsWith("rule:")) {
                    CardDef c = CardLibrary.byId(factId.substring(factId.indexOf(':') + 1));
                    if (c != null) it.stem = String.format(tpl, c.name);
                }
                it.options = optList.toArray(new String[0]);
                int ans = optList.indexOf(correct);
                it.answer = ans < 0 ? 0 : ans;
                out.add(it);
            }
        }

        cache = out;
        return cache;
    }

    /**
     * 按题型分组、轮转均衡抽题：一轮里规则/数值/辨析/给牌/范围等非分类题优先，
     * 纯归属识别（牌类/稀有度/模式/远近程）排在后面补，避免一整轮全是分类题。
     */
    public static List<Item> drawRound(int n, Set<String> answered) {
        List<Item> all = all();
        Map<String, List<Item>> buckets = new LinkedHashMap<String, List<Item>>();
        for (Item it : all) {
            if (answered != null && answered.contains(it.id)) continue;
            int colon = it.id.indexOf(':');
            String p = colon > 0 ? it.id.substring(0, colon) : "other";
            List<Item> b = buckets.get(p);
            if (b == null) { b = new ArrayList<Item>(); buckets.put(p, b); }
            b.add(it);
        }
        // 优先级：先出规则/数值/辨析/给牌/范围/属性，纯归属识别最后补
        String[] order = {"rule", "dmgval", "healval", "drawval", "ctrlturn",
                "tdmg", "gain", "aoe", "ele", "type", "excl", "ranged"};
        List<Item> round = new ArrayList<Item>();
        Random rnd = new Random();
        boolean any = true;
        while (round.size() < n && any) {
            any = false;
            for (String p : order) {
                List<Item> b = buckets.get(p);
                if (b == null || b.isEmpty()) continue;
                if (round.size() >= n) break;
                round.add(b.remove(rnd.nextInt(b.size())));
                any = true;
            }
        }
        // 兜底：order 里没列到的桶补齐
        for (List<Item> b : buckets.values()) {
            while (round.size() < n && !b.isEmpty()) round.add(b.remove(rnd.nextInt(b.size())));
        }
        Collections.shuffle(round, rnd);
        return round;
    }

    private static void addRule(List<String[]> facts, String id, String stem,
                                String[] options, String correct) {
        // 规则题模板就一条：直接用题干本身
        facts.add(new String[]{id, stem, join(options), correct});
    }

    private static String join(String[] arr) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.length; i++) {
            if (i > 0) sb.append('\u0001');
            sb.append(arr[i]);
        }
        return sb.toString();
    }

    private static String join2(String[] arr) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.length; i++) {
            if (i > 0) sb.append('\u0002');
            sb.append(arr[i]);
        }
        return sb.toString();
    }

    private static String[] splitTemplates(String one) {
        // 牌题传进来的是数组编码；规则题是单句。这里统一返回单元素数组兼容。
        if (one.indexOf('\u0002') >= 0) return one.split("\u0002");
        return new String[]{one};
    }
}
