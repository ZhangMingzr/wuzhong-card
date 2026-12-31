package wz.card.com;

/**
 * 卡牌定义（不可变）。手牌、牌堆、弃牌堆都持有此定义的引用。
 */
public class CardDef {
    public String id;
    public String name;
    public int stars;
    public Skill[] skills;
    /** 虚拟牌：复制技能等临时产生，不进弃牌堆、不参与牌数守恒 */
    public boolean virtual;
    /** 雪球叠数：捏出来的雪球会融合进手里已有的雪球，这里记录总个数（其它牌恒为1） */
    public int snowCount = 1;
    /** 复制牌剩余可复制次数：-1 表示未初始化（取技能默认 copySkill）；只记在手上的独立实例上 */
    public int copyRemain = -1;
    /** 雪球在手里的冻结倒计时：归 0 冻成雪块（其它牌不用） */
    public int freezeLeft = 3;
    /** 屎一样的锹：外观是铁锹的伪装牌，打出时反噬自身 */
    public boolean disguised;
    /** 大秦模式专属牌：其他模式牌堆/市场不出现，大秦胜利后存进大秦专属仓库（可卖） */
    public boolean qinOnly;
    /** 三国模式专属锦囊：其他模式牌堆/市场不出现 */
    public boolean sgOnly;
    /** 远程攻击牌：扔出去/射出去的牌（河流战争里不会被水冲走） */
    public boolean ranged;
    /** 红星牌：卡面标红星，市场可买，一颗星 150 五中币（发牌时概率较低） */
    public boolean redStar;
    /** 实验室自定义模组牌：卡面用玩家上传的图，不进市场/仓库/图鉴 */
    public boolean custom;
    /** 背景介绍（叙事说明，不参与玩法）：图鉴/市场详情里展示一行小字 */
    public String lore;

    public CardDef lore(String s) { this.lore = s; return this; }

    public CardDef(String id, String name, int stars, Skill[] skills) {
        this.id = id;
        this.name = name;
        this.stars = stars;
        this.skills = skills;
    }

    /** 创建一张虚拟牌（承载临时技能） */
    public static CardDef makeVirtual(String name, Skill skill) {
        CardDef c = new CardDef("__virtual__", name, 0, new Skill[]{skill});
        c.virtual = true;
        return c;
    }

    /** 找到该卡牌上第一个非防御技能（用于判断是否攻击牌等） */
    public Skill firstNonDef() {
        for (Skill s : skills) {
            if (!"def".equals(s.type)) return s;
        }
        return null;
    }

    public boolean hasAttack() {
        for (Skill s : skills) {
            if ("attack".equals(s.type)) return true;
        }
        return false;
    }
}
