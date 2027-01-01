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
    public boolean ctrlOnlyCold;  // 附带控制仅在极寒模式生效，其他模式不带控制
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
    public boolean lethalOnly;   // 五中战旗：只在这次伤害会致死时才能被动出
    public boolean randomTransfer; // 罗博的鞋：伤害转给随机另一个人

    // 功能类
    public int heal;             // 回血（99=回满）
    public int draw;             // 摸牌数
    public int ammo;             // 弹药+1
    public boolean sleep;        // 此回合无法被攻击
    public boolean immuneControl;// 本回合无法被控
    public boolean roundInvincible; // 地球仪：本回合免疫所有伤害
    public int selfDodge;         // 运绿操：主动出，接下来 N 回合免疫所有伤害
    public int ctrlTurns;        // 控制回合数（默认1）
    public int copySkill;        // 复制技能次数
    public boolean stealCard;    // 偷对方随机手牌
    public boolean stealSelect;  // 偷牌目标由真人自选（AI 仍随机）
    public int stealCount = 1;   // 偷几张（钓瓶尺一次偷 3 张）
    public boolean bottleSteal;  // 偷来的牌先进瓶子，解控后才倒进手牌
    public boolean takeBack;    // 钟表：拿回自己上次出的牌（主动/被动都算）
    public int extraPlays;      // 钉书器：额外出牌次数
    public int delayedGas;      // 隔夜冰红茶：下回合全体魔法伤害
    public int sell;            // 团刊：固定出售价
    public boolean clearControl;// 冰吨吨：化解自己所有控制
    public boolean takeBackAny; // 502胶水：拿回自己或敌人用过的牌
    public boolean bag;         // 麻袋：把目标装进麻袋
    public boolean disguise;    // 屎一样的锹：种一张伪装牌

    // 新牌扩展
    public boolean randomKill;   // 刺雷：AOE 后随机炸死一人（含自己）
    public int slideCurse;       // 小苏打：诅咒回合数，对方出牌被滑飞
    public boolean hpScramble;   // 高极尺子：对方血量随机降到当前以下，不可挡
    public boolean sweepHand;    // 小风扇：吹飞对方一张手牌（功能牌，弃掉）
    public boolean sweepAway;   // 扫帚：扫走对方一张手牌（功能牌，弃掉，文案区别于吹飞）
    public int physBlockVal;     // 猪鼻子：+N 物理防御（装备）
    public boolean transformTea; // 大桶冰红茶：3 回合后变隔夜冰红茶进手牌
    public int candyDrawPct;     // 糖果：中奖返牌概率（%）
    public int candyCtrlPct;     // 糖果：自己被控概率（%）
    public int candyUses;         // 糖果：可吃次数（复用 copyRemain 显示剩余）
    public int crashPct;          // 一车面包人：吃撑概率（%）
    public int crashHp;           // 吃撑扣自己血
    public int crashCtrl;         // 吃撑被控回合数
    public boolean sweepOnDef;    // 风扇：被动防御时吹飞对方一张手牌

    // 新批次扩展
    public int selfCtrl;          // 功能牌：打出后自己被控 N 回合
    public String rewardAfterCtrl; // 自己被控结束后触发的奖励：juan/toolroom/tuzhu
    public String toolRoomPool;   // 工具房结束后可摸的牌 id 池（逗号分隔）
    public int hateTurns;         // 大炮肥波：所有人集火指定目标 N 回合
    public int maxHpSet;          // 班级战旗：把自己血上限设为 N
    public boolean randomStatus;  // 西瓜面包/饮料：随机加一个状态
    public boolean delayedRandomStatus; // 混味饮料：延迟两回合再随机给自己
    public boolean reflectOnce;   // 尺子碎片：反弹一次伤害后消失
    public boolean wolfExecute;   // 暴起的狼：被动斩杀
    public int periodicDrawTurns; // 大垃圾桶：每 N 回合自动摸牌
    public int periodicDrawCards;
    public int farmTurns;     // 锄头·种地：每 N 回合收一张粮草
    public boolean handReset;     // 鸿合管家：轮到自己把手牌重置到 10 张
    public boolean infectAll;     // 银山毒爸：让除自己外所有人感染新冠
    public int selfImmunoMagic;   // 银山毒爸：自己免疫魔法 N 回合
    public int snowman;           // 满雪的锹：把目标扬成雪人 N 回合
    public boolean outdoorBin;    // 室外垃圾桶：摸3 / 弃牌分支
    public int forceDiscard;      // 空城计：强制对方弃 N 张手牌（不可防）
    public boolean swapHand;      // 半两钱：交换对方一张手牌
    public int piercePct;         // 长枪：N% 概率破甲，本次防御无效

    // 新批次扩展（2026-11-30 扫描稿）
    public boolean takeRoundCards;   // 坏了的时钟：收回最近一回合全场打出的牌
    public boolean selfVirus;        // 屎一样的垃圾桶：摸牌后自己感染新冠
    public int spyRounds;            // 五中红蓝校服：伪装成敌方 N 回合
    public boolean cdDrive;          // CD驱动器：有光盘就摸牌，没光盘就掏一张光盘
    public int ctrlBreakPct;         // 铜线圈子：N% 概率线断了
    public int ctrlBreakSelfDmg;     // 线断了自己被电掉的血
    public int slipHp;               // 铜线圈子极寒追加：出牌人自己滑倒，自控一回合（>0 即该自控滑倒技能）
    public boolean takeBack2;        // 钟表Pro：拿回上次和上上次的牌
    public boolean drawStar3;        // 档案袋：只摸一张，且必须三星以上
    public int drawAfterCopy;        // 笔记本电脑：复制之后额外摸牌
    public boolean removeBuff;       // 三中战旗：消除对方一个增益
    public int permDmgUp;            // 磨尺碗：永久伤害+N
    public int permPhysBlockUp;      // 语文老师的帽子：永久物理防御+N
    public boolean taunt;            // 四不像：强制对方下次只能打自己
    public int muscleDmg;            // 练肌肉的鲸博鱼：下回合起永久伤害+N
    public boolean killDirect;       // 铲车（红星）：直接铲死，防不住
    public boolean unplayable;       // 奖状：禁止出牌
    public boolean clearOneNeg;      // 一包卫生纸：清掉自己一个自选负面
    public String gainCardId;        // 清完负面后获得的牌
    public int gainCardCount;        // 获得指定牌的数量（#1/#4/#9/#20）
    public String gainCardId2;        // 获得的第二张牌（#9 橡皮）
    public int infectPct;            // 大鼻涕纸：命中后 N% 概率让对方感染新冠
    public int extraVal;             // 小手板：主伤害之后再追加一段伤害（防不住）
    public String extraEle;          // 追加伤害的元素
    public boolean controlAttackerOnDef; // 禁止抽音：被动免疫魔法并控对方一回合
    public boolean coldOnly;         // 只有极寒模式才拿得到的技能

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
    public Skill setCtrlOnlyCold() { this.ctrlOnlyCold = true; return this; }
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
    public Skill setLethalOnly() { this.lethalOnly = true; return this; }

    // 功能
    public Skill setHeal(int n) { this.heal = n; return this; }
    public Skill setDraw(int n) { this.draw = n; return this; }
    public Skill setAmmo(int n) { this.ammo = n; return this; }
    public Skill setSleep() { this.sleep = true; return this; }
    public Skill setImmuneControl() { this.immuneControl = true; return this; }
    public Skill setRoundInvincible() { this.roundInvincible = true; return this; }
    public Skill setSelfDodge(int n) { this.selfDodge = n; return this; }
    public Skill setCtrlTurns(int n) { this.ctrlTurns = n; return this; }
    public Skill setCopySkill(int n) { this.copySkill = n; return this; }
    public Skill setStealCard() { this.stealCard = true; return this; }
    public Skill setStealSelect() { this.stealSelect = true; return this; }
    public Skill setStealCount(int n) { this.stealCount = n; return this; }
    public Skill setBottleSteal() { this.bottleSteal = true; return this; }
    public Skill setTakeBack() { this.takeBack = true; return this; }
    public Skill setExtraPlays(int n) { this.extraPlays = n; return this; }
    public Skill setDelayedGas(int n) { this.delayedGas = n; return this; }
    public Skill setSell(int n) { this.sell = n; return this; }
    public Skill setClearControl() { this.clearControl = true; return this; }
    public Skill setTakeBackAny() { this.takeBackAny = true; return this; }
    public Skill setBag() { this.bag = true; return this; }
    public Skill setDisguise() { this.disguise = true; return this; }

    public Skill setRandomKill() { this.randomKill = true; return this; }
    public Skill setSlideCurse(int n) { this.slideCurse = n; return this; }
    public Skill setHpScramble() { this.hpScramble = true; return this; }
    public Skill setSweepHand() { this.sweepHand = true; return this; }
    public Skill setSweepAway() { this.sweepAway = true; return this; }
    public Skill setPhysBlockVal(int n) { this.physBlockVal = n; return this; }
    public Skill setTransformTea() { this.transformTea = true; return this; }
    public Skill setCandy(int drawPct, int ctrlPct) { this.candyDrawPct = drawPct; this.candyCtrlPct = ctrlPct; return this; }
    public Skill setCandyUses(int n) { this.candyUses = n; return this; }

    public Skill setCrash(int pct, int hp, int ctrl) {
        this.crashPct = pct; this.crashHp = hp; this.crashCtrl = ctrl; return this;
    }
    public Skill setSweepOnDef() { this.sweepOnDef = true; return this; }
    public Skill setSelfCtrl(int n) { this.selfCtrl = n; return this; }
    public Skill setRewardAfterCtrl(String r) { this.rewardAfterCtrl = r; return this; }
    public Skill setToolRoomPool(String ids) { this.toolRoomPool = ids; return this; }
    public Skill setHateTurns(int n) { this.hateTurns = n; return this; }
    public Skill setMaxHpSet(int n) { this.maxHpSet = n; return this; }
    public Skill setRandomStatus() { this.randomStatus = true; return this; }
    public Skill setDelayedRandomStatus() { this.delayedRandomStatus = true; return this; }
    public Skill setReflectOnce() { this.reflectOnce = true; return this; }
    public Skill setWolfExecute() { this.wolfExecute = true; return this; }
    public Skill setPeriodicDraw(int turns, int cards) { this.periodicDrawTurns = turns; this.periodicDrawCards = cards; return this; }

    /** 锄头·种地：每 N 回合自己收一张粮草牌 */
    public Skill setFarm(int turns) { this.farmTurns = turns; return this; }
    public Skill setHandReset() { this.handReset = true; return this; }
    public Skill setInfectAll() { this.infectAll = true; return this; }
    public Skill setSelfImmunoMagic(int n) { this.selfImmunoMagic = n; return this; }
    public Skill setSnowman(int n) { this.snowman = n; return this; }
    public Skill setOutdoorBin() { this.outdoorBin = true; return this; }
    public Skill setForceDiscard(int n) { this.forceDiscard = n; return this; }
    public Skill setSwapHand() { this.swapHand = true; return this; }
    public Skill setPiercePct(int p) { this.piercePct = p; return this; }

    /** 被动防御时砍碎对方一张手牌（不反打） */
    public Skill setDestroyHandOnDef() { this.destroyOnDef = true; return this; }

    // ===== 2026-11-30 扫描稿批次 =====
    public Skill setTakeRoundCards() { this.takeRoundCards = true; return this; }
    public Skill setSelfVirus() { this.selfVirus = true; return this; }
    public Skill setSpyRounds(int n) { this.spyRounds = n; return this; }
    public Skill setCdDrive() { this.cdDrive = true; return this; }
    public Skill setCtrlBreak(int pct, int selfDmg) { this.ctrlBreakPct = pct; this.ctrlBreakSelfDmg = selfDmg; return this; }
    public Skill setSlipHp(int n) { this.slipHp = n; return this; }
    public Skill setTakeBack2() { this.takeBack2 = true; return this; }
    public Skill setDrawStar3() { this.drawStar3 = true; return this; }
    public Skill setDrawAfterCopy(int n) { this.drawAfterCopy = n; return this; }
    public Skill setRemoveBuff() { this.removeBuff = true; return this; }
    public Skill setPermDmgUp(int n) { this.permDmgUp = n; return this; }
    public Skill setPermPhysBlockUp(int n) { this.permPhysBlockUp = n; return this; }
    public Skill setTaunt() { this.taunt = true; return this; }
    public Skill setMuscleDmg(int n) { this.muscleDmg = n; return this; }
    public Skill setKillDirect() { this.killDirect = true; return this; }
    public Skill setUnplayable() { this.unplayable = true; return this; }
    public Skill setClearOneNeg(String gainId) { this.clearOneNeg = true; this.gainCardId = gainId; return this; }
    public Skill setInfectPct(int pct) { this.infectPct = pct; return this; }
    public Skill setExtraHit(int val, String ele) { this.extraVal = val; this.extraEle = ele; return this; }
    public Skill setControlAttackerOnDef() { this.controlAttackerOnDef = true; return this; }
    public Skill setColdOnly() { this.coldOnly = true; return this; }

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

    // ===== 三国锦囊 =====
    public boolean sgNoDraw;     // 兵粮寸断：目标下回合不能摸牌/补牌
    public boolean sgBorrow;     // 借刀杀人：逼目标立刻砍另一个人
    public boolean sgBurn;       // 火烧连营：除吴军外全体真伤，按回合加成
    public boolean sgDraft;      // 三顾茅庐：抽2选1入手
    public boolean sgOath;       // 桃园结义：复活阵亡蜀将 / 自己回满加上限
    public boolean sgNoWeiEarly; // 前5回合魏军不能主动打出

    public Skill setSgNoDraw() { this.sgNoDraw = true; return this; }
    public Skill setSgBorrow() { this.sgBorrow = true; return this; }
    public Skill setSgBurn() { this.sgBurn = true; return this; }
    public Skill setSgDraft() { this.sgDraft = true; return this; }
    public Skill setSgOath() { this.sgOath = true; return this; }
    public Skill setSgNoWeiEarly() { this.sgNoWeiEarly = true; return this; }

    // ===== 四楼大会议室（清洁系列） =====
    public int wipeTable;        // 抹布：擦桌子，这张牌还能擦几次
    public boolean giveCleaning; // 马桶：给 4 张抹布 + 1 个水盆
    public int freezeCold;       // 水盆：极寒里结冰冻住，控 N 回合

    public Skill setWipeTable(int n) { this.wipeTable = n; return this; }
    public Skill setGiveCleaning() { this.giveCleaning = true; return this; }
    public Skill setFreezeCold(int n) { this.freezeCold = n; return this; }

    // ===== 2026-12-16 新批 53 张（手绘稿「新牌 2026-12-14」） =====
    public boolean noBlock;        // 伤害不可防：对方不能点防御牌
    public boolean repeatPlay;     // 曲奇暴暴龙：这张牌本回合还能再打一次
    public int dmgTrueTurns;       // 学生会的：N 回合内自己造成的伤害全变真伤
    public boolean ctrlAllOthers;  // 拍桌子/六中战旗：控除自己外所有人
    public int immuneCtrlTurns;    // 广播控制器：N 回合免疫控制
    public boolean reviveOnce;     // 司母戒顶：本局首次死亡满血复活一次
    public boolean blockBoth;      // 组合防爆盾：物理魔法全免
    public boolean blockVehicle;   // 路障：免所有载具伤害
    public boolean blockAllNonTrue; // 路障：除真伤外全挡（物/魔/载具/红星铲车/铁实心球）
    public boolean killMagic;      // 跑操音乐：致命魔法（免魔法的防具能挡）
    public int randomKillCount;    // 刺雷 Pro：AOE 后随机炸死 N 人（含自己）
    public boolean equipPersist;   // 装备不消失（田瑞的帽子 / 超级棉手套）
    public int permDmgMul;         // 田瑞的帽子：伤害永久 ×N
    public boolean equipImmuneCtrl;// 超级棉手套：永久免控
    public String coldBreak;       // 极寒里报废的文案（滑飞/打不着火/冻坏/冻关机/冻死）
    public String coldTurnId;      // 极寒例外：变成造成 2 物理的攻击牌（蜜雪冰冰奶茶）
    public int coldSelfCtrl;       // 极寒里自己用会冻手：被控 N 回合
    public String delayGainId;     // 小抄：N 回合后得到这张牌
    public int delayGainTurns;
    public int delayGainFailPct;   // 被老师发现的概率
    public int delayGainCtrl;      // 被抓后控 N 回合
    public int ctrlTargetTurns;    // 装雪的棉套：控目标 N 回合
    public String thenTransformId; // 解冻后变成这张牌
    public boolean stealBuff;      // 钓钩尺：偷走对方身上的增益
    public boolean returnIfNoBuff; // 没偷到就退回手牌、不消耗
    public int healIfHit;          // 针管：命中才给自己回血
    public int noiseTurns;         // 哇哇鱼：N 回合噪音
    public int noiseDmg;
    public int noiseDraw;
    public boolean clearAllNeg;    // 哇哇鱼被动：解掉自己身上所有负面 1 回合
    public boolean buyDelayed;     // 手机：点外卖，自选一张牌延迟到手
    public int buyDelayTurns;
    public boolean immuneAllNeg;   // 防诈金鱼 APP：整局免掉自己身上所有负面
    public int weakDmgUp;          // 娃娃鱼：对方伤害永久 +N
    public int chainTurns;         // 糖纸：老师全家桶连锁回合数
    public int milkTeaPct;         // 蜜雪冰冰奶茶：被老师抓到的概率
    public boolean peekHand;       // 显卡：看别人一次手牌
    public boolean pickFromDeck;   // 没电钟表：自选摸哪 3 张
    public int reuseUses;          // 扇子 Pro：可用几次（被动闪避 2 次，留在手里到次数用完；主动复用牌同用此字段）
    public boolean choiceHealDmg;  // 六中战旗：二选一（回 3 血 / 伤害永久 +1）

    // ===== 2026-12-31 手写稿 29 张新牌 =====
    public int ctrlAoeCount;       // 控制 AOE 人数（#8 木桌子控2人）
    public boolean lockOnlyKey;    // #21 万能锁：仅万能开钥匙可防/解
    public int reflectSelfPct;     // #15 钓尺尺：N% 概率反弹给自己
    public boolean sweepAllHand;   // #26 铲车刷子：刷光对方全部手牌
    public int banRefillTurns;      // #26 对方接下来 N 回合不能补牌
    public int randomSellMin;      // #17 五中币：随机卖价下限
    public int randomSellMax;
    public boolean sellRandom;
    public boolean beastSummon;    // #28 召唤生物标记
    public int beastHp; public int beastPhysBlock; public int beastAtk; public int beastCtrl;
    public int beastBonusStars;    // 野兽被打死额外掉落的牌星级（0=不掉）
    public int beastBonusCount;     // 额外掉落张数
    public boolean extraPlayBow;   // #14 机械弓：装备不消失，每回合多1张
    public boolean immuneCold;      // #27 免疫极寒
    public boolean softRuler;       // #12 软尺：累计受伤÷2加伤
    public boolean noDeckNoMarket; // #7 不进牌堆/市场
    public boolean winDirect;      // #18 请假条：收走全场手牌后直接判胜
    public boolean shovel;         // 锹类攻击：可铲走雪雕这类可被锹清除的防具

    public Skill setNoBlock() { this.noBlock = true; return this; }
    public Skill setRepeatPlay() { this.repeatPlay = true; return this; }
    public Skill setDmgTrueTurns(int n) { this.dmgTrueTurns = n; return this; }
    public Skill setCtrlAllOthers() { this.ctrlAllOthers = true; return this; }
    public Skill setImmuneCtrlTurns(int n) { this.immuneCtrlTurns = n; return this; }
    public Skill setReviveOnce() { this.reviveOnce = true; return this; }
    public Skill setBlockBoth() { this.blockBoth = true; return this; }
    public Skill setBlockVehicle() { this.blockVehicle = true; return this; }
    public Skill setBlockAllNonTrue() { this.blockAllNonTrue = true; return this; }
    public Skill setKillMagic() { this.killMagic = true; return this; }
    public Skill setRandomKillCount(int n) { this.randomKillCount = n; return this; }
    public Skill setEquipPersist() { this.equipPersist = true; return this; }
    public Skill setPermDmgMul(int n) { this.permDmgMul = n; return this; }
    public Skill setEquipImmuneCtrl() { this.equipImmuneCtrl = true; return this; }
    public Skill setColdBreak(String word) { this.coldBreak = word; return this; }
    public Skill setColdTurn(String id) { this.coldTurnId = id; return this; }
    public Skill setColdSelfCtrl(int n) { this.coldSelfCtrl = n; return this; }
    public Skill setDelayGain(String id, int turns, int failPct, int ctrl) {
        this.delayGainId = id; this.delayGainTurns = turns; this.delayGainFailPct = failPct; this.delayGainCtrl = ctrl; return this;
    }
    public Skill setCtrlTargetTurns(int n) { this.ctrlTargetTurns = n; return this; }
    public Skill setThenTransform(String id) { this.thenTransformId = id; return this; }
    public Skill setStealBuff() { this.stealBuff = true; this.returnIfNoBuff = true; return this; }
    public Skill setHealIfHit(int n) { this.healIfHit = n; return this; }
    public Skill setNoise(int turns, int dmg, int draw) { this.noiseTurns = turns; this.noiseDmg = dmg; this.noiseDraw = draw; return this; }
    public Skill setClearAllNeg() { this.clearAllNeg = true; return this; }
    public Skill setBuyDelayed(int turns) { this.buyDelayed = true; this.buyDelayTurns = turns; return this; }
    public Skill setImmuneAllNeg() { this.immuneAllNeg = true; return this; }
    public Skill setWeakDmgUp(int n) { this.weakDmgUp = n; return this; }
    public Skill setChain(int turns) { this.chainTurns = turns; return this; }
    public Skill setMilkTeaPct(int pct) { this.milkTeaPct = pct; return this; }
    public Skill setPeekHand() { this.peekHand = true; return this; }
    public Skill setPickFromDeck() { this.pickFromDeck = true; return this; }
    public Skill setReuse(int n) { this.reuseUses = n; return this; }
    public Skill setChoiceHealDmg() { this.choiceHealDmg = true; return this; }

    public Skill setGainCard(String id, int n) { this.gainCardId = id; this.gainCardCount = n; return this; }
    public Skill setGainCard2(String id2) { this.gainCardId2 = id2; return this; }
    public Skill setCtrlAoe(int n) { this.ctrlAoeCount = n; return this; }
    public Skill setLockOnlyKey() { this.lockOnlyKey = true; return this; }
    public Skill setReflectSelfPct(int p) { this.reflectSelfPct = p; return this; }
    public Skill setSweepAllHand() { this.sweepAllHand = true; return this; }
    public Skill setBanRefillTurns(int n) { this.banRefillTurns = n; return this; }
    public Skill setRandomSell(int min, int max) { this.sellRandom = true; this.randomSellMin = min; this.randomSellMax = max; return this; }
    public Skill setBeast(String id, int hp, int physBlock, int atk, int ctrl) {
        this.beastSummon = true; this.gainCardId = id; this.beastHp = hp; this.beastPhysBlock = physBlock;
        this.beastAtk = atk; this.beastCtrl = ctrl; return this;
    }
    /** 野兽被打死时，除既定奖励牌外，再随机掉 N 张指定星级的可用牌 */
    public Skill setBeastBonus(int stars, int count) { this.beastBonusStars = stars; this.beastBonusCount = count; return this; }
    public Skill setExtraPlayBow() { this.extraPlayBow = true; return this; }
    public Skill setImmuneCold() { this.immuneCold = true; return this; }
    public Skill setSoftRuler() { this.softRuler = true; return this; }
    public Skill setNoDeckNoMarket() { this.noDeckNoMarket = true; return this; }
    public Skill setWinDirect() { this.winDirect = true; return this; }
    public Skill setShovel() { this.shovel = true; return this; }}
