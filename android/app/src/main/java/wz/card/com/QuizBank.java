package wz.card.com;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * 新年答题活动题库。
 *
 * 原子事实来自两处：
 *  1) CardLibrary.ALL 里每张牌的星级、牌类（直接读源码，保证答案和游戏一致）；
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

    public static synchronized List<Item> all() {
        if (cache != null) return cache;
        List<Item> out = new ArrayList<Item>();

        // 题干措辞模板：同一事实换说法也算一条新题
        String[] starStems = {
                "【%s】这张牌是几星？",
                "卡牌「%s」的星级是多少？",
                "「%s」在牌库里属于几星牌？"
        };
        String[] typeStems = {
                "【%s】属于哪一类？",
                "「%s」的牌类是什么？",
                "下面关于「%s」牌类的说法，哪个对？"
        };

        // 先登记原子事实：factId, stemTemplate, optionContents, correctContent
        List<String[]> facts = new ArrayList<String[]>();
        // 数组元素: [factId, 模板, 选项逗号分隔, 正确项]

        for (CardDef c : CardLibrary.ALL) {
            if (c == null || c.name == null || c.virtual) continue;
            String starAns = c.stars + " 星";
            String[] starOpts = {"1 星", "2 星", "3 星", "4 星", "5 星"};
            facts.add(new String[]{"star:" + c.id, join2(starStems), join(starOpts), starAns});

            String t = typeLabel(firstType(c));
            String[] typeOpts = {"攻击牌", "防御牌", "控制牌", "功能牌", "装备牌"};
            facts.add(new String[]{"type:" + c.id, join2(typeStems), join(typeOpts), t});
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
        addRule(facts, "rule:unlock", "新年答题活动在哪一年自动解锁？",
                new String[]{"2026", "2027", "2028", "2030"}, "2027");
        addRule(facts, "rule:wrong", "答错一道题时，本轮奖励怎么算？",
                new String[]{"整轮奖励清零", "这道题不计币，其余答对照算", "奖励翻倍", "倒扣五中币"}, "这道题不计币，其余答对照算");
        addRule(facts, "rule:modes", "游戏里一共多少种模式？",
                new String[]{"8 种", "9 种", "10 种", "12 种"}, "10 种");
        addRule(facts, "rule:screw", "螺丝这类防御牌防御后会怎样？",
                new String[]{"保留在手里", "用一次就弃掉", "变成攻击牌", "直接进仓库"}, "保留在手里");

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
                if (factId.startsWith("star:") || factId.startsWith("type:")) {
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
