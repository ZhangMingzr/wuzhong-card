package wz.card.com;

/**
 * 技能定义：一个技能的全部效果字段。
 * 字段命名与原网页版保持一致，方便对照。
 */
public class Skill {
    public String type;          // attack / def / control / func / equip
    public int val;              // 攻击伤害 / 治疗量
    public String ele;           // phys / magic
    public String text;          // 卡牌上手写的效果文字

    // 攻击类特殊效果
    public boolean half;         // 伤害=对方当前血量一半
    public boolean quarter;      // 伤害=对方当前血量四分之一（实心球Pro）
    public int multiHit = 1;     // 打几次（实心球Pro=2）
    public boolean sweep;        // 扫走对方手牌
    public int sweepCount = 1;   // 扫走几张
    public int aoe;              // 分裂次数（粉笔=2）
    public boolean allOthers;    // 对除自己外所有人造成伤害
    public boolean allInclusive; // 对包括自己在内的所有人造成伤害
    public boolean trueDmg;      // 真伤：普通防御无效
    public boolean destroyHand;  // 打碎对方一张手牌
    public boolean virus;        // 新冠感染
    public boolean withControl;  // 命中后附带控制
    public boolean control;      // 命中后控制
    public boolean steal;        // 命中后偷牌
    public boolean passiveDodge; // 被动闪避
    public Dot dot;              // 红笔持续伤害
    public int drawOnHit;        // 命中后自己摸牌数（韩家1.2屁）
    public int reflectMagicVal;  // 魔法被免疫后反打数值（空气清新剂）

    // 防御类
    public String defMode;       // dodge / special_vaccine
    public int dmg;              // 格挡点数（99=免疫）
    public String eleBlock;      // 免疫某系：phys / magic
    public String defOnly;       // 只能挡某系
    public boolean reflectPhys;  // 反打物理
    public int reflectVal;       // 反打数值
    public boolean destroyOnDef; // 防御时打碎对方牌
    public boolean reflect;      // 反弹全部伤害
    public boolean dismantle;    // 拆掉对方打出的牌
    public boolean transferAll;  // 伤害全部转给自选的人
    public boolean shieldBy;     // 选一个人替你扛
    public boolean keepDef;      // 螺丝：防御牌保留
    public boolean randomTransfer; // 罗博的鞋：伤害转给随机另一个人

    // 功能类
    public int heal;             // 回血（99=回满）
    public int draw;             // 摸牌数
    public int ammo;             // 弹药+1
    public boolean sleep;        // 此回合无法被攻击
    public boolean immuneControl;// 本回合无法被控
    public boolean roundInvincible; // 地球仪：本回合免疫所有伤害
    public int ctrlTurns;        // 控制回合数（默认1）
    public int copySkill;        // 复制技能次数
    public boolean stealCard;    // 偷对方随机手牌
    public boolean takeBack;    // 钟表：拿回自己上次出的牌（主动/被动都算）
    public int extraPlays;      // 钉书器：额外出牌次数
    public int delayedGas;      // 隔夜冰红茶：下回合全体魔法伤害
    public int sell;            // 团刊：固定出售价
    public boolean clearControl;// 冰吨吨：化解自己所有控制
    public boolean takeBackAny; // 502胶水：拿回自己或敌人用过的牌
    public boolean bag;         // 麻袋：把目标装进麻袋
    public boolean disguise;    // 屎一样的锹：种一张伪装牌

    // 装备类
    public String eq;            // ondraw / deathsave / bonusdmg / immuno_magic / reflectAllMagic
    public int turns;            // 持续回合数

    public static class Dot {
        public int val;
        public int turns;
        public Dot(int v, int t) { val = v; turns = t; }
    }

    // ===== 链式构造辅助方法 =====
    public Skill(String type) { this.type = type; }

    public Skill ele(String e) { this.ele = e; return this; }
    public Skill val(int v) { this.val = v; return this; }
    public Skill text(String t) { this.text = t; return this; }

    // 攻击/通用
    public Skill setHalf() { this.half = true; return this; }
    public Skill setQuarter() { this.quarter = true; return this; }
    public Skill setSweep() { this.sweep = true; return this; }
    public Skill setSweepCount(int n) { this.sweep = true; this.sweepCount = n; return this; }
    public Skill setMultiHit(int n) { this.multiHit = n; return this; }
    public Skill setAoe(int n) { this.aoe = n; return this; }
    public Skill setAllOthers() { this.allOthers = true; return this; }
    public Skill setAllInclusive() { this.allInclusive = true; return this; }
    public Skill setTrueDmg() { this.trueDmg = true; this.destroyHand = true; return this; }
    public Skill setVirus() { this.virus = true; return this; }
    public Skill setWithControl() { this.withControl = true; return this; }
    public Skill setHitControlSteal() { this.control = true; this.steal = true; return this; }
    public Skill setSteal() { this.steal = true; return this; }
    public Skill setDestroyHand() { this.destroyHand = true; return this; }
    public Skill setDrawOnHit(int n) { this.drawOnHit = n; return this; }
    public Skill setReflectMagic(int n) { this.reflectMagicVal = n; return this; }
    public Skill setPassiveDodge() { this.passiveDodge = true; return this; }
    public Skill setDot(int v, int t) { this.dot = new Dot(v, t); return this; }

    // 防御
    public Skill setDodge() { this.defMode = "dodge"; return this; }
    public Skill setSpecialVaccine() { this.defMode = "special_vaccine"; return this; }
    public Skill setBlock(int n) { this.dmg = n; return this; }
    public Skill setEleBlock(String e) { this.eleBlock = e; return this; }
    public Skill setDefOnly(String e) { this.defOnly = e; return this; }
    public Skill setReflectPhys(int rv, boolean destroy) {
        this.reflectPhys = true; this.reflectVal = rv; this.destroyOnDef = destroy; return this;
    }
    public Skill setDismantle() { this.dismantle = true; return this; }
    public Skill setTransferAll() { this.transferAll = true; return this; }
    public Skill setShieldBy() { this.shieldBy = true; return this; }
    public Skill setRandomTransfer() { this.randomTransfer = true; return this; }
    public Skill setKeepDef() { this.keepDef = true; return this; }

    // 功能
    public Skill setHeal(int n) { this.heal = n; return this; }
    public Skill setDraw(int n) { this.draw = n; return this; }
    public Skill setAmmo(int n) { this.ammo = n; return this; }
    public Skill setSleep() { this.sleep = true; return this; }
    public Skill setImmuneControl() { this.immuneControl = true; return this; }
    public Skill setRoundInvincible() { this.roundInvincible = true; return this; }
    public Skill setCtrlTurns(int n) { this.ctrlTurns = n; return this; }
    public Skill setCopySkill(int n) { this.copySkill = n; return this; }
    public Skill setStealCard() { this.stealCard = true; return this; }
    public Skill setTakeBack() { this.takeBack = true; return this; }
    public Skill setExtraPlays(int n) { this.extraPlays = n; return this; }
    public Skill setDelayedGas(int n) { this.delayedGas = n; return this; }
    public Skill setSell(int n) { this.sell = n; return this; }
    public Skill setClearControl() { this.clearControl = true; return this; }
    public Skill setTakeBackAny() { this.takeBackAny = true; return this; }
    public Skill setBag() { this.bag = true; return this; }
    public Skill setDisguise() { this.disguise = true; return this; }

    // 装备
    public Skill setTurns(int n) { this.turns = n; return this; }
    public Skill setVal2(int n) { this.val = n; return this; }

    // 攻击
    static Skill atk(int val, String ele, String text) {
        Skill s = new Skill("attack");
        s.val = val; s.ele = ele; s.text = text;
        return s;
    }
    // 防御
    static Skill def(String text) {
        Skill s = new Skill("def");
        s.text = text;
        return s;
    }
    // 控制
    static Skill ctrl(String text) {
        Skill s = new Skill("control");
        s.text = text;
        return s;
    }
    // 功能
    static Skill func(String text) {
        Skill s = new Skill("func");
        s.text = text;
        return s;
    }
    // 装备
    static Skill equip(String eq, String text) {
        Skill s = new Skill("equip");
        s.eq = eq; s.text = text;
        return s;
    }
}
