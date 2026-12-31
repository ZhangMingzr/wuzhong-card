package wz.card.com;

import java.util.ArrayList;
import java.util.List;

/**
 * 玩家/AI 的运行时状态。
 */
public class Player {
    public String name;
    public int hp = 10;
    public int maxHp = 10;
    public List<CardDef> hand = new ArrayList<CardDef>();
    public List<CardDef> equips = new ArrayList<CardDef>();

    public int bonusDmg;
    /** 其中来自五中战旗主动装备的那部分（三中战旗抹不掉） */
    public int wzFlagDmg;
    /** 身上挂着五中战旗的免死/免伤（三中战旗连复活都抹不掉） */
    public boolean wzFlagSafe;
    public int ammo;
    public int extraPlays;        // 本回合剩余额外出牌次数（钉书器 / 秦军连出）
    public int extraPlaysNext;    // 强力胶棒：已粘住的累计次数，从下个自己回合起每回合多出这么多张
    public String returnedCardId; // 本回合退回手牌的牌（卫生纸/钟表/战旗）：AI 别再挑它，防止一回合里反复打同一张
    /** 本回合所有退回手牌的牌（同一回合里交替打两张退回来的牌会死循环，AI 一律避开） */
    public java.util.Set<String> returnedIds = new java.util.HashSet<String>();
    public boolean bagged;       // 麻袋：被套住，需用攻击牌砍碎
    public CardDef lastPlayed;
    public CardDef prevPlayed;   // 上一张出的牌（钟表打出时，lastPlayed 已被钟表覆盖，回溯取这个）

    /** 统一记录出牌：先把当前 lastPlayed 存为 prevPlayed，再记新牌 */
    /** 大连汽水·屁：刚放出来这一张不计入消耗 / 上次已结算过的牌（防止同一张牌重复扣） */
    public boolean fartJustSet;
    public boolean fartFresh;   // 刚放出来这一回合不扣
    public CardDef fartMark;

    public void notePlayed(CardDef c) {
        this.prevPlayed = this.lastPlayed;
        this.lastPlayed = c;
    }

    public boolean controlled;
    /** 河流战争：跟我同在一座岛上的人（互相打不掉水；骑鲸博鱼过去后双方都记上，可多人同岛） */
    public java.util.List<Player> riverMates = new java.util.ArrayList<Player>();
    /** 河流战争：此刻是不是还骑在鲸博鱼背上（这期间挨打会被它摔下来） */
    public boolean riverRiding;
    /** 河流战争：被鲸博鱼摔下去过，控制结束后算游回自己的岛 */
    public boolean riverThrown;
    public int ctrlStacks;
    public int ctrlChain; // 连续被控跳过的回合数，满3回合强制挣脱
    public boolean controlSkipped;   // 被控后是否已跳过一次出牌（该轮保持控制，下轮恢复）
    /** 控他的人：控制回合数按这个人的回合过完扣层；null 表示环境/自挂控制，按自己回合扣 */
    public Player ctrlBy;
    /** 已经处理过哪一次回合推进（game.turnSerial）：防同一回合被重复 startTurn 而跳过控制判定 */
    public int seenTurnSerial = -1;

    public int virus;          // 新冠感染标记（每回合-1）
    public int dot;            // 红笔剩余回合
    public int dotVal;         // 红笔每回合伤害

    public boolean deathsave;
    public boolean ondraw;
    public int dodgeCount;
    public boolean sleep;
    public int immunoMagic;
    /** 静音耳机：剩余回合数（持续免疫魔法，不防物理，回合数到了没电消失） */
    public int headphoneMagic;
    /** 战场上的口罩：大于0表示口罩在 永久免疫魔法 只有被别人打来的魔法打中才脱落变0 */
    public int maskMagic;
    public int reflectAllMagic;

    public boolean isAI;
    public boolean isRemote;   // 联机：远程真人对手（回合由网络消息驱动，不跑本地 AI）
    public int netSlot = -1;   // 联机座位号（0=房主），用于消息路由
    public int avatarColor;
    public boolean dead;
    public String avatarEmoji;   // 玩家自选头像（emoji），AI为null用固定头像图
    /** 训练场给 AI 换的相册头像：存的是 filesDir 里的文件名，null 表示用默认头像图 */
    public String avatarPhoto;

    public boolean immuneControl;
    public boolean roundInvincible;   // 地球仪：本回合免疫所有伤害
    public Player transferTarget;
    public Player shieldByTarget;
    /** 仇恨值：谁成功打过我，我下回合优先打谁 */
    public final java.util.Map<Player,Integer> hate = new java.util.HashMap<Player,Integer>();
    public int physBlock;  // 校服/棉手套：抵消物理伤害次数（抵消后装备消失）
    public int chancheBlock; // 铲车装备剩余防（自带 3 点，打空才报废；不与其它防具混用）

    // 新牌扩展状态
    public int curseSlideLeft;   // 小苏打诅咒剩余回合
    public final java.util.List<CardDef> bottleCards = new java.util.ArrayList<>(); // 钓瓶尺塞进瓶子的牌，解控后倒进手牌
    public int wipedRound;       // 大会议室：上次擦桌子是在第几回合（0=还没擦过）
    public int teaTransformLeft; // 大桶冰红茶变身倒计时（到 0 变隔夜冰红茶进手牌）

    // 新批次扩展状态
    public String pendingReward;      // 被控结束后触发的奖励：juan/toolroom/tuzhu
    public String rewardPool;         // 工具房奖励牌 id 池
    public Player hateTarget;         // 大炮肥波集火目标
    public int hateTurnsLeft;
    public int periodicDrawLeft;      // 大垃圾桶周期摸牌倒计时
    public int periodicDrawCards;
    public int periodicDrawTurns;     // 大垃圾桶周期回合数
    public int farmLeft;              // 锄头种地：距离下次收粮草还剩几回合
    public int farmTurns;             // 锄头种地：每几回合收一次
    public boolean handReset;         // 鸿合管家：自己回合开始把手牌重置到 10 张
    public int delayedStatusTurns;    // 混味饮料：延迟几回合后给自己随机状态

    // ===== 2026-11-30 扫描稿批次状态 =====
    public int spyLeft;               // 五中红蓝校服：伪装成敌方剩余回合（期间别人打不到他）
    public boolean spyWarm;           // 五中红蓝校服：极寒模式里顺带给的保暖，伪装一结束就跟着没
    public int slipLeft;              // 铜线圈子：下次出牌滑倒摔血次数
    public boolean muscleArmed;       // 练肌肉的鲸博鱼：本回合练了，下回合生效
    public boolean muscleOn;          // 练肌肉的鲸博鱼：加攻已生效（用回血牌会胖回去）
    public Player tauntBy;            // 四不像：下一次出牌只能打这个人

    // ===== 极寒模式状态 =====
    public int ownTurns;              // 自己已经过的回合数
    public final List<CardDef> frozen = new ArrayList<CardDef>();  // 被冻住的手牌（引用）
    public final List<CardDef> fresh = new ArrayList<CardDef>();   // 刚发到手的回血牌（冻着，下回合才能用）
    public int frozenLeft;            // 当前冻结还剩几回合
    public int atkStreak;             // 连续主动出牌回合数
    public int burst;                 // 狂轰乱炸疯狂阶段：本次连着出了几张（限流用）
    public String deathBy;            // 致命一击是谁打的（出局文案用）
    public String deathWeapon;        // 致命一击用的什么牌
    public String deathKind;          // 死法：attack / dot / virus / self / kill / wolf / env（结算文案按这个走）
    public boolean coldControl;       // 当前被控是"冻手"造成的（标签显示冻手而不是被控）
    public int snowmanLeft;           // 雪人剩余回合
    public int snowballStreak;        // 连续被同一人砸雪球次数
    public Player snowballSrc;        // 雪球来源
    public int coldGuardLeft;         // 扫帚/铁锹/热帖：免疫冻手被控剩余回合
    public int snowToolTurns;         // 屎一样的锹：扫雪保暖剩余回合
    public boolean coldImmuneTurn;    // 本回合跑操免疫
    public int starveLeft;            // 寒冷掉血提示计数

    // ===== 大秦模式状态 =====
    public String team;               // 分队：jin（钢金甲+火烈鸟）/ min（玩家+农民军）/ qin（秦军）/ xiongnu（匈奴）
    public boolean hungnu;            // 是否为匈奴单位
    public boolean beast;             // #28 召唤生物（东北大林子虎）：不能出牌只会攻击
    public int beastAtk;              // 野兽每回合物理伤害
    public int beastCtrl;             // 野兽命中后控制回合数
    public String beastRewardId;       // 野兽被打死时，击杀者获得的牌 id
    public int beastBonusStars;        // 野兽被打死额外掉落牌星级
    public int beastBonusCount;        // 野兽被打死额外掉落张数
    public boolean peasant;           // 是否为农民军（大秦：唯一不受缺粮限制的单位）
    public boolean retreated;         // 匈奴已撤退（头像变灰）
    public boolean jin;
    /** 兵粮寸断：下个自己回合不补牌、不能摸牌 */
    public int noDrawTurns;
    public boolean skipRefillTurn;               // 三国·八王之乱：统一方转成的「晋」
    public boolean zhuhou;            // 三国·八王之乱：复活参战的「诸侯」
    public int hungnuPhaseTurns;      // 匈奴当前阶段（出场/撤退）已过回合数
    public int hungnuPhase;           // 0=出场作战，1=撤退休整
    // 大秦·楚汉（陈胜吴广→项羽刘邦）
    public boolean revivedKing;       // 已经用过“满血复活一次”的机会（复活后不再被抓修长城）
    public int permPhysBlock;         // 永久物理防御：每下都抵消，且被打不会减少
    public boolean dmgX2;             // 伤害永久×2
    public int flatDmg;               // 固定加伤（项羽 +3）
    public boolean xiangyu;           // 秦军死后由农民军变身而来，血低于 3 自刎乌江

    // ===== 2026-12-16 新批 53 张状态 =====
    public int immuneCtrlLeft;        // 广播控制器：接下来几回合都免控（回合开始自动续上）
    public boolean immuneCtrlForever; // 超级棉手套：装备在身就永久免控（不走回合倒计时）
    public boolean immuneNegAll;      // 防诈金鱼 APP：整局免掉自己身上所有负面
    public int dmgTrueLeft;           // 学生会的：接下来几回合自己造成的伤害全变真伤
    public int noiseLeft;             // 哇哇鱼噪音剩余回合
    public int noiseDmg;              // 噪音每回合伤害
    public int noiseDraw;             // 噪音每回合摸牌
    public int chainLeft;             // 糖纸：老师全家桶还剩几回合
    public Player chainBy;            // 糖纸是谁扔的（反弹时打回去）
    public int pendingCardTurns;
    public boolean pendingFromPhone;   // 这张延迟到手的牌是【手机】点外卖点的（送达时要播提示音）      // 小抄 / 手机：还有几回合到手
    public String pendingCardId;      // 到手的牌
    public int pendingFailPct;        // 小抄：被老师发现的概率
    public int pendingCtrl;           // 小抄：被抓后控几回合
    public boolean warmCold;          // 田瑞的帽子 / 超级棉手套：极寒里保暖
    public int weakDmgUp;             // 娃娃鱼：自己造成的伤害永久 +N
    public boolean reviveReady;       // 司母戒顶：还能复活一次
    public int snowCoatLeft;          // 装雪的棉套：还剩几回合解冻
    public int ondrawDraw;            // 被攻击时摸几张（竹节蛇 1 / 黄金竹节蛇 2）
    public int totalTakenDmg;          // #12 软尺：本局累计受到的伤害（加伤 = 累计受伤 ÷ 2）
    public boolean softRulerArmed;     // #12 软尺已装备
    public boolean immuneColdArmed;    // #27 帽子：免疫极寒

    public Player(String name, boolean isAI, int avatarColor) {
        this.name = name;
        this.isAI = isAI;
        this.avatarColor = avatarColor;
    }
}
