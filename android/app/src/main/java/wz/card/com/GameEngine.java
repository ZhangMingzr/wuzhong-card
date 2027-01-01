package wz.card.com;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 游戏引擎：回合循环、攻击结算、防御、控制、功能、AI。
 * UI 交互通过 EngineHost 完成，引擎本身保持纯逻辑。
 */
public class GameEngine {

    public Game game;
    public EngineHost host;
    /** AI 难度：0=简单（老逻辑，狂轰乱炸疯狂后仍按回合制），1=普通（打分制，默认），2=困难（疯狂后一直连打不停） */
    public int aiLevel = 1;
    private Player aiChosenTarget;
    private boolean lastDefended;   // 本次攻击是否打出了防御牌（防御后不再被控/砸懵）
    private boolean lastDodged;     // 本次攻击是否被“完全躲开”（闪避牌躲掉，后续追加伤害一律不再打）
    private boolean fartJustSet;    // 大连汽水·屁刚放出来，这一张牌不计入它的3张消耗
    // 本次全体伤害（刺雷 AOE）中已经用防御牌挡下的玩家；随机炸死不再选中他们
    private final java.util.Set<Player> blastDefended = new java.util.HashSet<Player>();
    /** 伤害转移/反咬的嵌套层数：双方都有狼/鞋时不至于无限弹下去 */
    private int dmgRedirectDepth;
    // 开局火力分散：记录本圈（一轮）每个目标已被自由攻击选中的次数，避免多个 AI 开局集火同一人
    private final java.util.Map<Player, Integer> targetedThisRound = new java.util.HashMap<Player, Integer>();

    /** 三种复制硬盘：U盘 / 机械硬盘 / 固态硬盘 */
    private static final java.util.Set<String> DRIVE_IDS = new java.util.HashSet<String>(
            java.util.Arrays.asList("upan", "jixieyingpan", "yingshoutai"));
    private static boolean isDrive(CardDef c) { return c != null && DRIVE_IDS.contains(c.id); }

    /** 正在结算的攻击牌名，用于死亡文案“被谁用什么打死” */
    private String pendingWeapon;
    /** 正在结算的攻击是否为锹类（可铲走雪雕这类防具） */
    private boolean pendingShovel;
    /** 一包卫生纸：真人在界面上自选的负面（virus/ctrl/dot），AI 为空自动挑 */
    public String pendingClearNeg;
    /** 本次主动打出的牌（结算入口记录），afterPlay 据此处理 repeatPlay 等收尾 */
    private CardDef currentPlayCard;

    /** 狂轰乱炸·彻底疯狂阶段 */
    private boolean crazyChaos() { return game.mode == 4 && game.crazy; }
    /** 疯狂后变成主动攻击牌的牌：铁架子 / 桌凳 3 物理；掉色垫子 2 魔法，不再消化手牌 */
    private static final java.util.Set<String> CHAOS_ATTACK_IDS = new java.util.HashSet<String>(
            java.util.Arrays.asList("tiejiazi", "zhuozishangdengzi", "diaosedianzi"));
    private boolean chaosAttackCard(String id) { return id != null && CHAOS_ATTACK_IDS.contains(id); }
    /** 供界面层判断：疯狂阶段这张牌是否已变成主动攻击牌 */
    public boolean isChaosAttackCard(String id) { return crazyChaos() && chaosAttackCard(id); }
    /** 疯狂后各牌变成的主动攻击技能：垫子 2 魔法；铁架子 / 桌凳 3 物理 */
    private Skill chaosAttack(String id) {
        if ("diaosedianzi".equals(id)) {
            return new Skill("attack").val(2).ele("magic").text("疯狂：2魔法伤害");
        }
        return new Skill("attack").val(3).ele("phys").text("疯狂：3物理伤害");
    }

    /**
     * 长在桌子上的凳子分流：狂轰乱炸简单/普通、非疯狂阶段按 3 物理攻击牌；
     * 狂轰乱炸困难及其他模式仍按控制牌；彻底疯狂后由 chaosAttack 分支统一打 3 物理。
     */
    private boolean deskStoolAttackNow(String id) {
        return "zhuozishangdengzi".equals(id) && game.mode == 4 && !crazyChaos() && aiLevel != 2;
    }

    // ===== 联机弱同步 =====
    public boolean online = false;
    public NetSender sender;        // 发送一行 JSON（由 Activity 注入）
    // 等我方攻击远程对手时，对方回传的防御结果
    private Player pendDefAttacker, pendDefDefender;
    private CardDef pendDefCard;
    private Skill pendDefSkill;
    private int pendDefDmg;
    private String pendDefEle;
    private Callback pendDefCb;
    private boolean pendIsControl;   // 本次等待远程结果的是控制牌（而非伤害攻击）
    private int defToken = 0;   // 防止旧超时任务清掉新的等待
    // 大炮肥波：全员强制集火的全局目标与剩余回合数（按整轮结算，每转回发起者一圈算一回合）
    private Player globalHateTarget;
    private int globalHateTurns;
    private Player globalHateCaster;
    private Player turnPlayedOwner;   // 当前「本回合打出的牌」属于谁，换人时把上一手挪进 lastTurnPlayed
    /** 被广播控制器控住、还没解控的人：全清空时把《运动员进行曲》撤掉 */
    private final java.util.List<Player> broadcastControlled = new java.util.ArrayList<Player>();
    private boolean broadcastMusicOn;

    /** 三国：第 6 回合蜀吴同盟是否已宣告解除 */
    private boolean sgAllianceBroken;
    // 四楼大会议室：老师查岗到第几回合、闷热提示是否已播
    private int meetingCheckedRound;
    private boolean meetingHeatLogged;
    /** 闷热的 -1 一张牌只扣一次（粉笔两下打同一个人：2-1=1），这张牌结算完在 afterPlay 里清空 */
    private boolean heatCutThisPlay;
    // 大秦：秦始皇抓劳工修长城
    private Player wallWorker;        // 正在被抓去修长城的玩家
    private boolean wallBuilt;        // 长城是否已修好（秦军有墙）
    private boolean everBuilt;        // 长城是否修过（修过后被打爆要再抓人）
    private boolean chuHanStarted;    // 是否已进入楚汉阶段（秦军死后只切一次）
    private boolean qinErShiStarted;  // 是否已进入秦二世时期（第 12 回合秦始皇病死）
    private int qinRoundNo;           // 大秦回合数（所有单位各行动一次 = 1 回合）
    private int qinRoundActor = -1;   // 上一次行动者序号，用于判断回合是否走完一圈
    private int qinTurnCount;         // 开局至今回合计数

    // ===== 多人联机：座位路由 =====
    public int mySlot = 0;      // 我的座位号（房主=0）
    public int curSlot = 0;     // 当前回合座位号（全局权威顺序，按座位号循环）

    public interface NetSender { void send(String json); }

    /** 本地玩家在 players 列表里的索引 */
    public int indexOfSlot(int slot) {
        for (int i = 0; i < game.players.size(); i++) {
            Player p = game.players.get(i);
            if (p.netSlot == slot) return i;
        }
        return -1;
    }

    public Player playerBySlot(int slot) {
        int i = indexOfSlot(slot);
        return i >= 0 ? game.players.get(i) : null;
    }

    /** 下一个活着的座位（按实际座位号升序循环，掉线留下的空座位自动跳过） */
    public int nextAliveSlot(int from) {
        List<Integer> slots = new ArrayList<Integer>();
        for (Player p : game.players) {
            if (!p.dead && p.hp > 0 && p.netSlot >= 0) slots.add(p.netSlot);
        }
        if (slots.isEmpty()) return from;
        java.util.Collections.sort(slots);
        for (int s : slots) if (s > from) return s;
        return slots.get(0);
    }

    /** 联机：把 turnIdx 对齐到座位号对应的本地索引 */
    private void syncTurnToSlot(int slot) {
        curSlot = slot;
        int idx = indexOfSlot(slot);
        if (idx >= 0) game.turnIdx = idx;
    }

    /** 单机：从 from 之后按列表顺序找下一个活着的索引，绕一圈；死人/掉线座位直接跳过 */
    private int nextAliveIndex(int from) {
        int n = game.players.size();
        if (n == 0) return from;
        for (int step = 1; step <= n; step++) {
            int i = (from + step) % n;
            Player p = game.players.get(i);
            if (p != null && !p.dead && p.hp > 0) return i;
        }
        return from;
    }

    // 等待玩家选择的上下文
    public CardDef pendingCard;        // 已从手牌打出、等待选目标的牌
    public boolean pendingControl;     // 当前等待的是控制类
    public Player pendingAttacker;
    public Skill pendingSkill;
    public List<Player> pendingFuncTargets; // 多选控制牌（木桌子等）已选目标，允许重复选同一人

    public interface Callback { void done(); }

    /** 把 Callback 包装成 Runnable，用于 host.post */
    static Runnable wrap(final Callback cb) {
        return new Runnable() { public void run() { cb.done(); } };
    }
    public interface TargetCallback { void picked(Player target); void canceled(); }
    public interface DefenseCallback { void chosen(CardDef card, Skill skill); }

    public static class CopyChoice {
        public Player owner; public CardDef card; public Skill skill;
        public CopyChoice(Player o, CardDef c, Skill s) { owner = o; card = c; skill = s; }
    }
    public interface CopyCallback { void chosen(CopyChoice choice); void canceled(); }

    /** 手机点外卖：从整副牌里自己挑一张（card 为 null 表示没点成） */
    public interface PhoneOrderCallback { void picked(CardDef card); void canceled(); }

    /** 多选摸牌：从牌堆里自己挑 n 张（cards 为选中的牌，空列表表示取消） */
    public interface MultiPickCallback { void picked(List<CardDef> cards); void canceled(); }

    public interface EngineHost {
        void log(String msg);
        void render();
        void post(Runnable r, long delayMs);
        void pickTarget(TargetCallback cb);
        void askDefense(Player attacker, CardDef atkCard, Skill skill, int dmg, DefenseCallback cb);
        void askCopy(CardDef src, List<CopyChoice> choices, int remaining, CopyCallback cb);
        void showPlay(Player owner, CardDef card, boolean isDef);
        /** 河流战争：这张牌掉水里了（卡面下沉特效，默认不做事） */
        /** 路灯：把某人的手牌以卡面图片摊出来给玩家看（默认不做事） */
        default void showEnemyHand(Player p) { }
        /** 同上看手牌，带上出这张牌的名字（路灯 / 显卡），弹窗标题按牌名区分 */
        default void showEnemyHand(Player p, String source) { showEnemyHand(p, source, null); }
        /** 看完关闭后回调 onClose：看牌期间出牌流程暂停，关窗再继续 */
        default void showEnemyHand(Player p, String source, Runnable onClose) {
            showEnemyHand(p);
            if (onClose != null) onClose.run();
        }
        default void cardSunk(Player owner, CardDef card) { }
        void clearBattle();
        void floatDamage(Player target, int amount);
        /** 攻击命中命中反馈（受设置开关控制，默认关闭）：冲击圈/红闪/飘字/震动 */
        void hitImpact(Player attacker, Player target, int dmg);
        void onGameOver(boolean win, Player winner);
        /** 真人玩家中途被淘汰（场上还有其他人，没到最后结算） */
        void onPlayerOut(Player p);
        /** 短音效：hit/defend/kill/win/start */
        void sfx(String type);
        /** 操场草坪：某人的牌被大风吹飞，UI 从他的手牌位置播飞出特效 */
        void blowCardsAway(Player owner, java.util.List<CardDef> cards);
        /** 小苏打滑飞：牌先上战场显示；出牌动画开启时再播一段滑出屏幕边缘的特效 */
        void slideAway(Player owner, CardDef card);
        /** 狂轰乱炸：第 10 回合进入彻底疯狂（播音效、切 BGM） */
        void onCrazy();
        /** 广播控制器控住了人：BGM 切《运动员进行曲》；全部控制结束后恢复默认 BGM */
        default void bgmMarch(boolean on) { }
        /** 手机点外卖：把整副牌摊出来自己挑；默认实现直接算没点成，由引擎走兜底 */
        default void pickPhoneOrder(java.util.List<CardDef> pool, PhoneOrderCallback cb) { cb.canceled(); }
        /** 多选摸牌：把牌堆摊开自己挑 n 张；默认实现直接取消，由引擎走兜底 */
        default void pickNFromDeck(java.util.List<CardDef> pool, int n, MultiPickCallback cb) { cb.canceled(); }
        /** 糖纸扔出去：糖纸从出牌者飞到受击者身上，纸屑炸开 */
        default void chainThrow(Player from, Player to) { }
        /** 吃糖剥下糖纸：头像上飘一张糖纸 */
        default void wrapperGain(Player p) { }
        /** 舔包：死者手牌一张一张飞到凶手手上，凶手头上飘“舔到 N 张”（默认不做事） */
        default void lootCards(Player from, Player to, java.util.List<CardDef> cards) { }
    }

    /** 洞其中的屠：出牌时选定的目标，挣脱束缚后打他 */
    private final java.util.Map<Player, Player> rewardHitTarget =
            new java.util.HashMap<Player, Player>();

    public GameEngine(Game game, EngineHost host) {
        this.game = game;
        this.host = host;
        loadQin5();
    }

    // ===== 回合开始 =====
    /**
     * 联机：当前回合是不是"我"的座位。
     * 只有座位本人才有权把回合往下推（跳过死亡/被控等自动推进都由本人执行并广播），
     * 否则每个客户端都推一次，回合会错位。
     */
    private boolean isMyTurnSlot(Player p) {
        if (!online) return true;
        return p != null && p.netSlot == mySlot;
    }

    /** 残局续局：从磁盘快照读回后，直接把当前玩家接入回合流程，不再重跑回合开始的一次性效果 */
    public void resumeTurn() {
        if (game.gameOver) return;
        Player p = game.current();
        if (p == null) return;
        afterStartTurn(p);
    }

    public void startTurn() {
        if (game.gameOver) return;
        // 全场都没活人（全灭 AOE / 刺雷随机炸死所有人）：直接结算，别在 startTurn/nextTurn 之间来回递归
        if (game.alivePlayers().isEmpty()) {
            game.gameOver = true;
            if (online && sender != null) sender.send("{\"t\":\"gameover\",\"winner\":-1}");
            host.onGameOver(false, null);
            return;
        }
        if (game.turnIdx == 0) {
            targetedThisRound.clear();   // 新一圈，重置火力分散计数
            game.roundPlayed.clear();    // 新一圈：坏了的时钟只回看最近一回合
        }
        final Player p = game.current();
        if (p == null) return;
        // 防重复回合：同一次回合推进被 startTurn 走到两次（延迟队列重入、结束回合连点、联机 end 消息重发）时只认第一次。
        // 否则第二次会把"被控跳过"当成"控制已耗完"，解掉控制照常出牌——这就是"挂着被控标签还能出牌"的来源
        if (p.seenTurnSerial == game.turnSerial) {
            return;
        }
        p.seenTurnSerial = game.turnSerial;
        if (p.dead || p.hp <= 0) {
            p.dead = true;
            if (isMyTurnSlot(p)) nextTurn();
            return;
        }
        // 换人了：把刚才那一手记成「上一回合」，坏了的时钟第一张牌就出时往回翻用
        if (turnPlayedOwner != p) {
            game.lastTurnPlayed.clear();
            game.lastTurnPlayed.addAll(game.turnPlayed);
            game.turnPlayed.clear();
            turnPlayedOwner = p;
        }

        // 兵粮寸断：这个自己的回合不补牌、摸不了牌
        if (p.noDrawTurns > 0) {
            p.noDrawTurns--;
            p.skipRefillTurn = true;
            host.log(p.name + "身上还压着兵粮寸断，本回合不补牌、也摸不了牌");
        }
        // 肥波集火：转到发起者这一圈 = 过了一整回合，扣一回合；发起者没了就每回合自然衰减
        if (globalHateTurns > 0) {
            if (globalHateCaster == null || globalHateCaster.dead || p == globalHateCaster) {
                globalHateTurns--;
                if (globalHateTurns <= 0 || (globalHateTarget != null && globalHateTarget.dead)) {
                    globalHateTurns = 0;
                    globalHateTarget = null;
                    host.log("肥波集火解除了！");
                } else {
                    host.log("肥波集火还剩 " + globalHateTurns + " 回合");
                }
            }
        }
        // 被广播控制器控的人要是死了/被别的效果解了控，也要把进行曲撤掉
        checkBroadcastMusicEnd();
        // 回合开始清除一次性状态
        p.burst = 0;
        p.immuneControl = false;
        p.roundInvincible = false;   // 地球仪效果过了一回合消失
        p.transferTarget = null;
        p.shieldByTarget = null;
        newBatchTurnStart(p);
        // 五中红蓝校服：回合开始到期
        if (p.spyLeft > 0) {
            p.spyLeft--;
            if (p.spyLeft == 0) {
                host.log(p.name + "的校服被识破，伪装消失");
                if (p.spyWarm) {
                    p.spyWarm = false;
                    p.coldGuardLeft = 0;
                    host.log(p.name + "身上的保暖也跟着校服一起没了");
                }
            }
        }
        // 练肌肉的鲸博鱼：本回合起永久伤害 +1
        if (p.muscleArmed) {
            p.muscleArmed = false;
            p.bonusDmg += 1;
            p.muscleOn = true;
            host.log(p.name + "的鲸博鱼肌肉长成了，永久伤害 +1");
        }
        // 疫苗装备：回合开始清除所有负面效果
        if (p.immunoMagic > 0) {
            if (p.virus > 0 || p.dot > 0 || p.sleep || p.controlled) {
                host.log(p.name + "疫苗清除了身上所有负面状态！");
            }
            purgeNegatives(p);
        }

        // 回合开始效果（顺序执行，每个间隔500ms）
        final List<Runnable> effects = new ArrayList<Runnable>();
        if (game.pendingGas > 0) {
            final int gas = game.pendingGas;
            game.pendingGas = 0;
            effects.add(new Runnable() { public void run() {
                host.log("隔夜冰红茶的屁炸开了，对所有人造成" + gas + "点魔法伤害！");
                for (Player v : game.alivePlayers()) {
                    applyDamage(v, p, gas, "magic", true, new Callback() { public void done() {} });
                }
            }});
        }
        if (p.dot > 0) {
            effects.add(new Runnable() { public void run() {
                p.hp = Math.max(0, p.hp - (p.dotVal)); p.dot--;
                host.log(p.name + "红笔-" + p.dotVal);
                if (p.hp <= 0) {
                    p.hp = 0; p.dead = true;
                    p.deathKind = "dot"; p.deathBy = null; p.deathWeapon = null;
                    host.log(p.name + "被红笔耗倒了");
                }
            }});
        }
        if (p.virus > 0) {
            effects.add(new Runnable() { public void run() {
                // 睡觉只免疫"被攻击"，不免疫睡觉本身冻出来的病（极寒里睡觉感染新冠）
                p.hp = Math.max(0, p.hp - (1));
                host.log(p.name + "病毒发作-1");
                if (p.hp <= 0) {
                    p.hp = 0; p.dead = true;
                    p.deathKind = "virus"; p.deathBy = null; p.deathWeapon = null;
                    host.log(p.name + "被病毒拖垮了");
                }
            }});
        }
        if (p.immunoMagic > 0) {
            effects.add(new Runnable() { public void run() {
                p.immunoMagic--;
                if (p.immunoMagic > 0) host.log(p.name + "疫苗还剩" + p.immunoMagic + "回合");
                else {
                    CardDef vx = vaccineEquip(p);
                    if (vx != null) { p.equips.remove(vx); game.addDiscard(vx); }
                    host.log(p.name + "疫苗失效，装备消失了");
                }
            }});
        }
        if (p.headphoneMagic > 0) {
            effects.add(new Runnable() { public void run() {
                p.headphoneMagic--;
                if (p.headphoneMagic > 0) host.log(p.name + "的静音耳机还剩" + p.headphoneMagic + "回合");
                else {
                    CardDef hp = headphoneEquip(p);
                    if (hp != null) { p.equips.remove(hp); game.addDiscard(hp); }
                    host.log(p.name + "的静音耳机没电了，消失了！");
                }
            }});
        }
        // 大连汽水·屁：按回合算——放屁那一回合不扣，从下一回合开始每回合减 1，减到 0 散掉。
        // 中途别人打你、屁吸收伤害都不扣（原来吸收也扣，才会“放完一次就没了”）
        if (p.reflectAllMagic > 0) {
            effects.add(new Runnable() { public void run() {
                if (p.fartFresh) {
                    p.fartFresh = false;
                    host.log(p.name + "的屁还在（刚放出来这回合不扣），还剩" + p.reflectAllMagic + "回合");
                } else {
                    p.reflectAllMagic--;
                    if (p.reflectAllMagic > 0) host.log(p.name + "屁还剩" + p.reflectAllMagic + "回合");
                    else {
                        host.log(p.name + "屁放完了，之前被崩过的 AI 都记仇了！");
                        for (Player ai : game.players) {
                            if (ai.isAI && !ai.dead && ai.hp > 0 && ai != p) {
                                Integer h = ai.hate.get(p);
                                ai.hate.put(p, (h == null ? 0 : h) + 99);
                            }
                        }
                    }
                }
            }});
        }
        if (p.sleep) {
            effects.add(new Runnable() { public void run() {
                p.sleep = false;
                host.log(p.name + "醒了");
            }});
        }
        // 大桶冰红茶：只要手里有就开始三回合倒计时，喝不喝都会变成隔夜冰红茶
        if (p.teaTransformLeft <= 0 && handHasId(p, "datongbinghongcha")) {
            p.teaTransformLeft = 3;
        }
        if (p.teaTransformLeft > 0) {
            effects.add(new Runnable() { public void run() {
                p.teaTransformLeft--;
                if (p.teaTransformLeft <= 0) {
                    // 用隔夜冰红茶替换掉手里的大桶冰红茶
                    int teaIdx = -1;
                    for (int i = 0; i < p.hand.size(); i++) {
                        if ("datongbinghongcha".equals(p.hand.get(i).id)) { teaIdx = i; break; }
                    }
                    if (teaIdx >= 0) {
                        CardDef old = p.hand.remove(teaIdx);
                        game.addDiscard(old);
                    }
                    CardDef proto = CardLibrary.byId("geyebinghongcha");
                    if (proto != null) {
                        p.hand.add(new CardDef(proto.id, proto.name, proto.stars, proto.skills));
                        host.log(p.name + "的大桶冰红茶变成了隔夜冰红茶，加入手牌");
                    }
                } else {
                    host.log(p.name + "的大桶冰红茶还剩" + p.teaTransformLeft + "回合变身");
                }
            }});
        }
        if (p.curseSlideLeft > 0) {
            effects.add(new Runnable() { public void run() {
                p.curseSlideLeft--;
                if (p.curseSlideLeft <= 0) host.log(p.name + "身上的小苏打失效了");
                else host.log(p.name + "还被小苏打盯着，剩" + p.curseSlideLeft + "回合");
            }});
        }
        if (p.farmLeft > 0) {
            effects.add(new Runnable() { public void run() {
                p.farmLeft--;
                if (p.farmLeft <= 0) {
                    CardDef proto = CardLibrary.byId("licangcao");
                    if (proto != null) {
                        p.hand.add(new CardDef(proto.id, proto.name, proto.stars, proto.skills));
                        host.log(p.name + "种地收成：获得一张【" + proto.name + "】");
                    }
                    p.farmLeft = p.farmTurns;
                } else {
                    host.log(p.name + "的田还要" + p.farmLeft + "回合才收成");
                }
            }});
        }
        if (p.periodicDrawLeft > 0) {
            effects.add(new Runnable() { public void run() {
                p.periodicDrawLeft--;
                if (p.periodicDrawLeft <= 0) {
                    game.drawCards(p, p.periodicDrawCards);
                    host.log(p.name + "的大垃圾桶自动摸了" + p.periodicDrawCards + "张牌");
                    p.periodicDrawLeft = p.periodicDrawTurns;
                }
            }});
        }
        if (p.delayedStatusTurns > 0) {
            effects.add(new Runnable() { public void run() {
                p.delayedStatusTurns--;
                if (p.delayedStatusTurns <= 0) {
                    grantRandomStatus(p);
                    host.log(p.name + "的混口味饮料随机状态生效了！");
                } else {
                    host.log(p.name + "的饮料随机状态还剩" + p.delayedStatusTurns + "回合");
                }
            }});
        }
        if (game.mode == 5 && p.hungnu) {
            effects.add(new Runnable() { public void run() {
                p.hungnuPhaseTurns++;
                if (p.hungnuPhase == 0) {
                    if (p.hungnuPhaseTurns >= 3) {
                        p.hungnuPhase = 1; p.retreated = true; p.hungnuPhaseTurns = 0;
                        host.log("匈奴撤退休整，3 回合后满血回归");
                    }
                } else {
                    if (p.hungnuPhaseTurns >= 3) {
                        p.hungnuPhase = 0; p.retreated = false; p.hungnuPhaseTurns = 0;
                        p.hp = p.maxHp; p.dead = false;
                        host.log("匈奴满血回归战场！");
                    }
                }
            }});
        }
        if (game.mode == 7) {
            effects.add(new Runnable() { public void run() { sanGuoTurnStart(p); }});
        }
        if (game.mode == 1) {
            effects.add(new Runnable() { public void run() {
                for (int i = p.hand.size() - 1; i >= 0; i--) {
                    CardDef c = p.hand.get(i);
                    if (c == null || !SNOWBALL_ID.equals(c.id)) continue;
                    c.freezeLeft--;
                    if (c.freezeLeft <= 0) {
                        CardDef proto = CardLibrary.byId("xuekuai");
                        if (proto != null) {
                            // 雪球是叠在一起的（×N），冻的时候要按个数冻成 N 个雪块，不能缩成 1 个
                            int n = Math.max(1, c.snowCount);
                            for (int k = 0; k < n; k++) {
                                CardDef block = new CardDef(proto.id, proto.name, proto.stars, proto.skills);
                                if (k == 0) p.hand.set(i, block);
                                else p.hand.add(block);
                            }
                            host.log(p.name + "的" + n + "个雪球冻成了" + n + "个雪块！");
                        }
                    } else {
                        host.log(p.name + "的雪球还剩" + c.freezeLeft + "回合冻成雪块");
                    }
                }
            }});
        }

        // 通用回合计数：在场所有人各行动一次算 1 回合，绕回队首时回合数 +1（所有模式通用）
        {
            int curIdx = game.turnIdx;
            if (game.lastActorIdx < 0) game.fieldRound = 1;
            else if (curIdx <= game.lastActorIdx) game.fieldRound++;
            game.lastActorIdx = curIdx;
        }

        // 操场草坪：按「回合」触发——所有人各行动一次算 1 回合，
        // 玩家走完一圈回到队首时回合数 +1（第 3 回合大风、第 5 回合足球，第 15 回合两个都来）
        if (game.mode == 2) {
            final int round = game.fieldRound;
            if (round % 3 == 0) {
                effects.add(new Runnable() { public void run() { stadiumWind(round); }});
            }
            if (round % 5 == 0) {
                effects.add(new Runnable() { public void run() { stadiumBall(round); }});
            }
            if (round % 6 == 0) {
                effects.add(new Runnable() { public void run() { stadiumKing(round); }});
            }
        }

        // 排球场：同样按「回合」算。第 3、6、9…回合排球砸随机玩家 1 滴血；
        // 第 6、12、18…回合随机玩家被指派去捡球，强制被控一回合
        if (game.mode == 3) {
            final int round = game.fieldRound;
            if (round % 3 == 0) {
                effects.add(new Runnable() { public void run() { volleyHit(round); }});
            }
            if (round % 6 == 0) {
                effects.add(new Runnable() { public void run() { volleyFetch(round); }});
            }
        }

        // 狂轰乱炸：按「回合」算，第 10 回合后进入彻底疯狂
        if (game.mode == 4) {
            if (!game.crazy && game.fieldRound >= 10) {
                game.crazy = true;
                effects.add(new Runnable() { public void run() {
                    // 彻底疯狂：所有人身上的控制全部解除
                    for (Player p : game.players) {
                        p.controlled = false;
                        p.ctrlStacks = 0;
                        p.controlSkipped = false;
                        p.coldControl = false;
                        p.riverRiding = false;      // 到了岛／被解控就不再骑在鱼上
                    }
                    host.log("【狂轰乱炸·第" + game.fieldRound + "回合】彻底疯狂！所有人控制解除，随时可以出牌，无回合制，手牌上限 100 张");
                    host.onCrazy();
                }});
            }
        }

        // 四楼大会议室：按「回合」算，每 4 回合老师查岗（结算时查刚过去的那个回合），第 10 回合起闷热
        if (game.mode == 8) {
            final int round = game.fieldRound;
            if (round >= 10 && !meetingHeatLogged) {
                meetingHeatLogged = true;
                effects.add(new Runnable() { public void run() {
                    host.log("【大会议室·第" + round + "回合】人一多，空调又不开，会议室闷热起来——所有人攻击力 -1");
                }});
            }
            if (round > 1 && (round - 1) % 4 == 0 && meetingCheckedRound < round - 1) {
                meetingCheckedRound = round - 1;
                effects.add(new Runnable() { public void run() { meetingInspect(round - 1); }});
            }
        }

        // 自定义玩法模式：按「回合」算，每 N 回合全场掉血（自己也能填 0 关掉）
        if (game.mode == 9) {
            final int round = game.fieldRound;
            final Mods.Mode cm = Mods.currentMode(Mods.appCtx);
            if (cm != null) {
                if (cm.drainEvery > 0 && round % cm.drainEvery == 0) {
                    effects.add(new Runnable() { public void run() { customModeDrain(round, cm, cm.drainHp); }});
                }
                if (cm.suddenRound > 0 && round >= cm.suddenRound) {
                    effects.add(new Runnable() { public void run() { customModeDrain(round, cm, cm.suddenHp); }});
                }
                if (cm.drawPerTurn > 0) {
                    final Player meNow = p;
                    final int n = cm.drawPerTurn;
                    effects.add(new Runnable() { public void run() {
                        game.drawCards(meNow, n);
                        host.log(meNow.name + "按模式规则多摸了 " + n + " 张牌");
                    }});
                }
            }
        }

        runEffects(effects, new Callback() { public void done() { afterStartTurn(p); } });
    }

    /** 自制模式的回合事件：全场掉血（防御挡不住，属于环境伤害） */
    private void customModeDrain(final int round, final Mods.Mode cm, final int amt) {
        host.log("【自定义·第" + round + "回合】环境开始消耗体力，所有人掉 " + amt + " 血");
        for (Player q : game.players) {
            if (q == null || q.dead || q.hp <= 0) continue;
            q.hp = Math.max(0, q.hp - amt);
            host.floatDamage(q, amt);
            host.log(q.name + " -" + amt + " 血（剩 " + q.hp + "/" + q.maxHp + "）");
            if (q.hp <= 0) {
                q.dead = true;
                q.deathKind = "env"; q.deathBy = null; q.deathWeapon = "环境消耗体力";
                host.log(q.name + "被环境拖垮，出局");
            }
        }
        game.busy = true;
        host.render();
        checkWin();
    }

    /** 每 4 回合老师来查岗：刚过去的那个回合里没擦桌子的人，扣 2 血 + 控一回合 */
    private void meetingInspect(final int round) {
        host.log("【大会议室·第" + round + "回合结束】老师推门进来查岗了……");
        int hit = 0;
        for (Player q : game.players) {
            if (q == null || q.dead || q.hp <= 0) continue;
            if (q.wipedRound == round) {
                host.log(q.name + "刚刚擦过桌子，桌面干净，老师点点头走了");
                continue;
            }
            hit++;
            q.hp = Math.max(0, q.hp - (2));
            host.log("【查岗】" + q.name + "桌上还是灰的，被老师记了一笔：扣 2 血，控一回合");
            host.floatDamage(q, 2);
            if (q.hp <= 0) {
                q.hp = 0;
                q.dead = true;
                q.deathKind = "env"; q.deathBy = null; q.deathWeapon = "老师查岗";
                host.log(q.name + "被老师抓到没打扫，罚站到出局");
                continue;
            }
            q.controlled = true;
            q.coldControl = false;
            q.controlSkipped = false;
            q.ctrlStacks = Math.max(q.ctrlStacks + 1, 1);
            if (q.isRemote) sendControlTo(q, q.ctrlStacks, false);
        }
        if (hit == 0) host.log("全班都擦过桌子，这次没人被罚");
        game.busy = true;
        host.render();
        checkWin();
    }

    /**
     * 小苏打专属防御牌：手里有拖布先丢拖布；没有拖布就用抹布顶，抹布挡完脏成「屎一样的抹布」留在手里。
     * 返回用来挡的那张牌（没挡住返回 null）。
     */
    private CardDef takeSlideBlocker(Player p) {
        if (p == null || p.hand.isEmpty()) return null;
        int tuobuIdx = -1, mabuIdx = -1;
        for (int i = 0; i < p.hand.size(); i++) {
            CardDef c = p.hand.get(i);
            if (c == null) continue;
            if ("tuobu".equals(c.id) && tuobuIdx < 0) tuobuIdx = i;
            if ("mabu".equals(c.id) && mabuIdx < 0) mabuIdx = i;
        }
        if (tuobuIdx >= 0) {
            CardDef tb = p.hand.remove(tuobuIdx);
            game.addDiscard(tb);
            host.log("拖布挡住了小苏打");
            return tb;
        }
        if (mabuIdx >= 0) {
            CardDef m = p.hand.remove(mabuIdx);
            CardDef shit = CardLibrary.byId("shiyiyangdemabu");
            if (shit != null) {
                p.hand.add(new CardDef(shit.id, shit.name, shit.stars, shit.skills));
                host.log("抹布糊住了小苏打，自己脏成【屎一样的抹布】留在手里");
            } else {
                game.addDiscard(m);
                host.log("抹布挡住了小苏打");
            }
            return m;
        }
        return null;
    }

    /** 抹布擦桌子：一回合只能擦一次，擦满三次这张抹布变成屎一样的抹布 */
    private void meetingWipe(Player self, final CardDef card) {
        if (self.wipedRound == Math.max(1, game.fieldRound)) {
            // 这回合已经擦过：牌收回手里，不算次数
            if (card != null && self.hand.indexOf(card) < 0) self.hand.add(card);
            host.log(self.name + "这个回合已经擦过桌子了，先打牌吧");
            host.render();
            return;
        }
        if (card.copyRemain < 0) card.copyRemain = 3;
        self.wipedRound = Math.max(1, game.fieldRound);
        card.copyRemain--;
        host.log(self.name + "拿【" + card.name + "】把桌子擦干净了，老师这回查不出毛病");
        if (card.copyRemain <= 0) {
            int idx = self.hand.indexOf(card);
            CardDef shit = CardLibrary.byId("shiyiyangdemabu");
            if (shit != null) {
                CardDef inst = new CardDef(shit.id, shit.name, shit.stars, shit.skills);
                if (idx >= 0) self.hand.set(idx, inst);
                else self.hand.add(inst);
                host.log("这块抹布擦得又脏又烂，洗不出来了——变成了【屎一样的抹布】");
            } else if (idx < 0) {
                self.hand.add(card);
            }
        } else {
            // 还能继续擦：出牌时这张已经被从手牌移出去了，这里必须放回来，否则擦一次就少一张
            if (self.hand.indexOf(card) < 0) self.hand.add(card);
            host.log("这块【" + card.name + "】还能再擦" + card.copyRemain + "次");
        }
        host.render();
    }

    // ===== 操场草坪：天气事件 =====
    /** 每 3 回合一阵大风：随机一个人手上随机 2 张牌被吹飞（进弃牌堆） */
    private void stadiumWind(int round) {
        Player t = randomAlive();
        if (t == null) return;
        if (t.hand.isEmpty()) {
            host.log("【操场草坪·第" + round + "回合】刮起大风，但谁手里都没牌，什么也没吹走");
            return;
        }
        int n = Math.min(2, t.hand.size());
        StringBuilder names = new StringBuilder();
        java.util.List<CardDef> blown = new ArrayList<CardDef>();
        for (int i = 0; i < n; i++) {
            int idx = game.rng.nextInt(t.hand.size());
            CardDef c = t.hand.remove(idx);
            game.addDiscard(c);
            blown.add(c);
            if (names.length() > 0) names.append("、");
            names.append(c.name);
        }
        host.log("【操场草坪·第" + round + "回合】一阵大风刮过，把" + t.name + "的 " + n + " 张手牌吹飞了：" + names);
        refillIfNeeded(t);
        // 谁的牌被吹，就从谁的位置把牌贴图吹出屏幕
        if (host != null) host.blowCardsAway(t, blown);
    }

    /** 每 5 回合一个足球飞过来：随机砸一个人，固定 2 点伤害，不可防御 */
    private void stadiumBall(int round) {
        Player t = randomAlive();
        if (t == null) return;
        // 战场贴出足球牌（用足王球的贴图），再砸 1 点真伤
        CardDef ball = CardLibrary.byId("football");
        if (ball != null) host.showPlay(t, ball, false);
        int dmg = 1;
        t.hp = Math.max(0, t.hp - (dmg));
        host.log("【操场草坪·第" + round + "回合】足球飞过来正中" + t.name + "，-" + dmg + " 真伤（不可防御）");
        if (t.hp <= 0) {
            t.hp = 0;
            t.dead = true;
            t.deathKind = "env"; t.deathBy = null; t.deathWeapon = "足球";
            host.log(t.name + "被足球砸倒了");
        }
    }

    /** 每 6 回合足球王登场：随机砸一个人，固定 2 点真伤（不可防御、不吃护盾），战场贴出足球王 */
    private void stadiumKing(int round) {
        Player t = randomAlive();
        if (t == null) return;
        CardDef king = CardLibrary.byId("zuqiuwang");
        if (king != null) host.showPlay(t, king, false);
        int dmg = 2;
        t.hp = Math.max(0, t.hp - (dmg));
        host.log("【操场草坪·第" + round + "回合】足球王冲进场一脚爆射，正中" + t.name + "，-" + dmg + " 真伤（不可防御）");
        if (t.hp <= 0) {
            t.hp = 0;
            t.dead = true;
            t.deathKind = "env"; t.deathBy = null; t.deathWeapon = "足球王";
            host.log(t.name + "被足球王一脚闷倒");
        }
    }

    /** 极寒：铲车（红星）在冰面打滑，随机撞死一个活着的人，出牌人自己也在候选里 */
    private void slipCrash(Player who, boolean human) {
        java.util.List<Player> alive = game.alivePlayers();
        if (alive.isEmpty()) return;
        if (human) host.log("冰面太滑，铲车失控了——随机撞死一个人，自己也可能被撞");
        else host.log(who.name + "的铲车在冰面上打滑失控，随机撞死一个人（也可能撞到自己）");
        Player victim = alive.get(game.rng.nextInt(alive.size()));
        host.log("铲车撞上了" + victim.name + "，" + (victim == who ? "把自己也撞死了！" : "当场撞死！"));
        victim.hp = 0;
        victim.dead = true;
        victim.deathKind = "env"; victim.deathBy = null; victim.deathWeapon = "打滑的铲车";
        host.floatDamage(victim, 0);
        host.sfx("kill");
        checkWin();
    }

    private Player randomAlive() {
        List<Player> alive = game.alivePlayers();
        if (alive.isEmpty()) return null;
        return alive.get(game.rng.nextInt(alive.size()));
    }

    // ===== 排球场：场地事件 =====
    /** 每 3 回合排球飞过来：随机砸中一个人，-1 滴血（不可防御），战场贴出排球牌（与排王球是同一张牌） */
    private void volleyHit(int round) {
        Player t = randomAlive();
        if (t == null) return;
        CardDef ball = CardLibrary.byId("paiwangqiu");
        if (ball != null) host.showPlay(t, ball, false);
        t.hp = Math.max(0, t.hp - (1));
        host.log("【排球场·第" + round + "回合】排球飞过来正中" + t.name + "，-1 血（不可防御）");
        if (t.hp <= 0) {
            t.hp = 0;
            t.dead = true;
            t.deathKind = "env"; t.deathBy = null; t.deathWeapon = "排球";
            host.log(t.name + "被排球砸倒了");
        }
    }

    /** 每 6 回合：随机一个人被指派去捡球，强制被控一回合不能出牌 */
    private void volleyFetch(int round) {
        Player t = randomAlive();
        if (t == null) return;
        t.controlled = true;
        t.ctrlStacks = Math.max(1, t.ctrlStacks);
        t.coldControl = false;
        t.controlSkipped = false;
        host.log("【排球场·第" + round + "回合】" + t.name + "被指派去捡球，强制被控一回合不能出牌");
    }

    private void runEffects(final List<Runnable> effects, final Callback after) {
        if (effects.isEmpty()) { after.done(); return; }
        Runnable r = effects.remove(0);
        r.run();
        host.render();
        host.post(new Runnable() { public void run() {
            checkWin();
            if (game.gameOver) return;
            runEffects(effects, after);
        }}, 500);
    }

    /** 记下「这张牌本回合因为没生效退回手牌了」，AI 本回合不再挑它，避免卫生纸/钓钩尺互相让步死循环 */
    private void markReturned(Player p, String id) {
        if (p == null || id == null) return;
        p.returnedCardId = id;
        p.returnedIds.add(id);
    }

    /** 挑出 AI 当前能打出的手牌下标 */
    /** 三国锦囊有没有能点名的对手 */
    private boolean noValidSgTarget(Player p) {
        for (Player o : game.aliveOthers(p)) if (validTargetFor(p, o)) return false;
        return true;
    }

    private List<Integer> computeUsable(Player p) {
        List<Integer> usable = new ArrayList<Integer>();
        for (int i = 0; i < p.hand.size(); i++) {
            CardDef c = p.hand.get(i);
            if (c == null || c.skills.length == 0) continue;
            // 团刊是变卖物，无技能，不能主动出（只能留在手里带出卖钱）
            if ("tuankan".equals(c.id)) continue;
            // 奖状：禁止出牌，AI 也不许打，只能换一张
            if (cardUnplayable(c)) continue;
            // 挟天子以令诸侯：前 5 回合魏军不能主动打出（AI 同样遵守）
            if ("xietianzi".equals(c.id) && game.mode == 7 && "wei".equals(p.team) && game.fieldRound <= 5) continue;
            // 兵粮寸断/借刀杀人/控制牌：没有能点名的人才出（AI 也守着）
            if (game.mode == 7 && ("bingliangduan".equals(c.id) || "jiedaosharen".equals(c.id)) && noValidSgTarget(p)) continue;
            // 本回合已经因为「没生效」退回手牌的牌（卫生纸/钟表/战旗）：同一回合别再挑它，免得死循环
            if (p.returnedIds.contains(c.id)) continue;
            if (game.mode == 1 && isFrozenCard(p, c)) continue;
            if (game.mode == 1 && p.fresh.contains(c)) continue;
            if (game.mode == 1 && isColdDead(c)) continue;
            // 彻底疯狂：铁架子这类原本只有 def 技能的牌已经变成主动攻击牌，AI 也能出
            if (crazyChaos() && chaosAttackCard(c.id)) { usable.add(i); continue; }
            boolean hasNonDef = false, isHeal = false, isAtk = false;
            for (Skill s : c.skills) {
                // 擦桌子只在大会议室里算一个能用的动作，别的地方不弹这个选项
                if (s.wipeTable > 0 && (game.mode != 8 || p.wipedRound == Math.max(1, game.fieldRound))) continue;
                if (!"def".equals(s.type) && skillUsable(p, s) && !snowEquipBlocked(s)) hasNonDef = true;
                if (s.heal > 0) isHeal = true;
                if ("attack".equals(s.type)) isAtk = true;
            }
            if (p.hp >= p.maxHp && isHeal) continue;
            if (game.mode == 1 && p.snowmanLeft > 0 && isAtk && !hasNonDef) continue;
            if (hasNonDef) usable.add(i);
        }
        return usable;
    }

    /** 这张牌是不是一张能正常用的攻击牌（极寒下排除冻坏废牌） */
    private boolean usableAttack(Player p, CardDef c) {
        if (c == null || !c.hasAttack()) return false;
        if (game.mode == 1 && isColdDead(c)) return false;
        return true;
    }

    /** 手里没攻击牌时，补 3 张攻击牌（牌堆没有就把弃牌堆洗回再找），返回补了几张 */
    private int refillAttacks(Player p) {
        int refilled = 0;
        // 兵粮寸断 / 铲车刷子禁补 / 召唤生物：不走这条直接塞攻击牌的补牌路径（与 drawCards 同一道拦截）
        if (p == null || p.dead || p.hp <= 0 || p.beast) return 0;
        if (p.skipRefillTurn || p.noDrawTurns > 0) return 0;
        for (int k = 0; k < 3 && p.hand.size() < Game.HAND_LIMIT; k++) {
            int idx = pickAttackIndex(p, false);
            if (idx < 0) idx = pickAttackIndex(p, true);
            if (idx < 0 && !game.discard.isEmpty()) {
                for (CardDef c : game.discard) {
                    if (c != null && !c.virtual) game.deck.add(c);
                }
                game.discard.clear();
                game.shuffleDeck();
                idx = pickAttackIndex(p, false);
                if (idx < 0) idx = pickAttackIndex(p, true);
            }
            if (idx < 0) break;
            CardDef got = game.deck.remove(idx);
            game.stampMeetingCard(got);
            p.hand.add(got);
            refilled++;
        }
        if (refilled > 0) host.log(p.name + "没有攻击牌，自动补了 " + refilled + " 张攻击牌");
        return refilled;
    }

    /** 手里有没有攻击牌 */
    private boolean hasAttackCard(Player p) {
        for (CardDef c : p.hand) {
            if (c == null) continue;
            for (Skill s : c.skills) if ("attack".equals(s.type)) return true;
        }
        return false;
    }

    /** 即时补牌：手牌少于3张或手里没有攻击牌就补，不等自己回合 */
    private void refillIfNeeded(Player p) {
        if (p == null || p.dead || p.hp <= 0) return;
        if (p.beast) return;   // 召唤生物不补牌
        if (game.customNoRefill) return;   // 自制模式：关掉补牌，打光就是没牌了
        if (p.skipRefillTurn) return;   // 兵粮寸断：本回合不补牌
        if (!hasAttackCard(p)) refillAttacks(p);
        int cap = game.customHandCap > 0 ? game.customHandCap : 10 + Mods.ruleHandBonus(Mods.appCtx);
        if (p.hand.size() <= 3) {
            int need = cap - p.hand.size();
            if (need > 0) {
                game.drawCards(p, need);
                host.log(p.name + "手牌补到" + p.hand.size() + "张");
            }
        }
    }

    /** 全场即时补牌：不管是不是自己回合，谁手牌少于 3 张就马上补到 3 张；没攻击牌也立刻补 3 张攻击牌 */
    private void refillAll() {
        if (game.customNoRefill) return;
        for (Player q : game.players) {
            if (q == null || q.dead || q.hp <= 0) continue;
            if (q.beast) continue;   // 召唤生物不补牌
            if (q.skipRefillTurn) continue;
            if (!hasAttackCard(q)) refillAttacks(q);
            if (q.hand.size() <= 3) {
                int need = 10 - q.hand.size();
                if (need > 0 && q.hand.size() < Game.HAND_LIMIT) {
                    game.drawCards(q, need);
                    host.log(q.name + "手牌只剩" + (10 - need) + "张，补到" + q.hand.size() + "张");
                }
            }
        }
    }

    /** 狂轰乱炸补牌：疯狂前低于10张补到25；疯狂后低于100张补到100；只补四种牌、纯随机 */
    private void refillChaos(Player p) {
        if (p == null || p.dead || p.hp <= 0) return;
        int cap = game.crazy ? 100 : 25;
        int trigger = game.crazy ? 100 : 10;
        if (p.hand.size() >= trigger) return;
        List<String> ids = new ArrayList<String>(Game.CHAOS_CARDS);
        // 铁架子整局仅开局 2 张，补牌不再生成
        ids.remove("tiejiazi");
        while (p.hand.size() < cap) {
            String id = ids.get(game.rng.nextInt(ids.size()));
            CardDef proto = CardLibrary.byId(id);
            if (proto == null) break;
            p.hand.add(new CardDef(proto.id, proto.name, proto.stars, proto.skills));
        }
        host.log(p.name + "手牌补到" + p.hand.size() + "张");
    }

    /** 随机抽 n 张指定星级的可用牌（剔除虚拟/专属/自定义/变卖物），复制成实体实例 */
    private List<CardDef> randomBonusByStars(int stars, int n) {
        List<CardDef> pool = new ArrayList<CardDef>();
        for (CardDef c : CardLibrary.ALL) {
            if (c == null || c.stars != stars) continue;
            if (c.virtual || c.qinOnly || c.sgOnly || c.custom) continue;
            boolean sellOnly = false;
            for (Skill s : c.skills) {
                if (s != null && (s.unplayable || s.noDeckNoMarket)) { sellOnly = true; break; }
            }
            if (sellOnly) continue;
            pool.add(c);
        }
        java.util.Collections.shuffle(pool, game.rng);
        List<CardDef> out = new ArrayList<CardDef>();
        for (int i = 0; i < n && i < pool.size(); i++) {
            CardDef c = pool.get(i);
            out.add(new CardDef(c.id, c.name, c.stars, c.skills));
        }
        return out;
    }

    /** 从牌堆挑一张可用攻击牌：selfOnly=false 优先全局没人有的 id，true 时只避开自己已有 */
    private int pickAttackIndex(Player p, boolean selfOnly) {
        List<Integer> pool = new ArrayList<Integer>();
        for (int i = 0; i < game.deck.size(); i++) {
            CardDef c = game.deck.get(i);
            if (!usableAttack(p, c)) continue;
            if (selfOnly) { if (!handHasId(p, c.id)) pool.add(i); }
            else { if (!anyHandHasId(c.id)) pool.add(i); }
        }
        if (pool.isEmpty()) return -1;
        return pool.get(game.rng.nextInt(pool.size()));
    }

    private boolean handHasId(Player p, String id) {
        for (CardDef c : p.hand) if (c != null && id.equals(c.id)) return true;
        return false;
    }

    private boolean anyHandHasId(String id) {
        for (Player q : game.players) {
            if (q.dead || q.hp <= 0) continue;
            if (handHasId(q, id)) return true;
        }
        return false;
    }

    // 回合开始效果结算完：补牌、控制、进入行动
    private void afterStartTurn(final Player p) {
        checkWin();
        if (game.gameOver) return;
        if (p.dead) {
            // 大秦匈奴：阵亡进入撤退休整倒计时，3 回合后满血复活（无限复活）
            if (game.mode == 5 && p.hungnu) reviveHungnu(p);
            if (isMyTurnSlot(p)) nextTurn();
            return;
        }

        // 极寒模式：冻手轮换 / 雪人计时 / 寒冷掉血
        if (game.mode == 1) coldTurnStart(p);
        // 大秦：秦始皇抓劳工修长城
        qinWallTurn(p);
        // 大秦：第 12 回合秦始皇病死，秦军进入秦二世时期
        qinErShiTick();

        // 寒冷掉血可能把人打到 0 血：补判一次胜负，0 血不再进入出牌
        checkWin();
        if (game.gameOver) return;
        if (p.dead || p.hp <= 0) {
            p.dead = true;
            if (isMyTurnSlot(p)) nextTurn();
            return;
        }

        boolean hasAtk = false;
        for (CardDef c : p.hand) {
            for (Skill s : c.skills) {
                if ("attack".equals(s.type)) { hasAtk = true; break; }
            }
            if (hasAtk) break;
        }

        // 没攻击牌：补 3 张攻击牌进手（牌堆没有就从弃牌堆回收再补）
        if (!hasAtk) {
            refillAttacks(p);
            for (CardDef c : p.hand) if (c.hasAttack()) { hasAtk = true; break; }
        }

        // 有攻击牌且手牌<3：补到10
        if (hasAtk && p.hand.size() < 3) {
            int need = 10 - p.hand.size();
            game.drawCards(p, need);
            host.log(p.name + "手牌补到" + p.hand.size() + "张");
        }


        // 狂轰乱炸：按本模式规则补牌（疯狂前补到25，疯狂后补到100）
        if (game.mode == 4) refillChaos(p);

        // 鸿合系统管家：轮到自己出牌，手牌重置为10张，内容重新随机
        if (p.handReset) {
            for (CardDef c : p.hand) game.addDiscard(c);
            p.hand.clear();
            game.drawCards(p, 10);
            host.log(p.name + "的系统管家把手牌重置为10张");
        }

        // 被控处理：对齐 1.5.1 网页版的 controlledSkip 节奏（不在控人者回合扣层）：
        // 第一次到被控者自己回合 → 挂住控制、跳过本回合、不扣层；
        // 第二次到自己回合 → 还有多层就扣一层并继续跳过，层数耗尽才解除、本回合恢复出牌。
        // 即一层控制挂到控人者下一个回合打完/不出之后才解除，不会刚控完就秒解。
        if (p.controlled) {
            // 防无限续控兜底：连续跳过满 3 回合且层数耗尽，强制挣脱
            if (p.ctrlChain >= 3 && p.ctrlStacks <= 0) {
                releaseControl(p);
                p.immuneControl = true;
                host.log(p.name + "连续被控太久，忍无可忍挣脱了！本回合免疫控制");
                dumpBottle(p);
                finishControlRelease(p);
                // 挣脱成功：本回合照常出牌，继续往下走
            } else if (!p.controlSkipped) {
                // 第一次到自己回合：挂住，跳过本回合，控制继续挂着不扣层
                p.controlSkipped = true;
                p.ctrlChain++;
                host.log(p.name + "被控跳过出牌");
                game.busy = false;
                if (isMyTurnSlot(p)) host.post(new Runnable() { public void run() { nextTurn(); } }, 700);
                return;
            } else if (p.ctrlStacks > 1) {
                // 多层控制：扣掉一层，本轮继续跳过（跳过标记保持，下一轮按剩余层数继续扣/解除）
                p.ctrlStacks--;
                p.ctrlChain++;
                host.log(p.name + "又被控住，继续跳过出牌（还剩" + p.ctrlStacks + "层）");
                game.busy = false;
                if (isMyTurnSlot(p)) host.post(new Runnable() { public void run() { nextTurn(); } }, 700);
                return;
            } else {
                // 控制层数耗尽：解除，本回合恢复正常出牌
                releaseControl(p);
                finishControlRelease(p);
                host.log(p.name + "的控制结束，恢复了，可以正常出牌");
            }
        }

        // 大秦：秦军和其他人一样，每回合只有一张（连出只来自钉书器/胶棒）
        p.extraPlays = 0;
        p.returnedCardId = null;   // 新回合一到，上一轮退回手牌的牌可以再打
        p.returnedIds.clear();
        // 强力胶棒：粘住的效果在自己这一回合开始时生效（在秦军基础次数之上叠加）
        if (p.extraPlaysNext > 0) {
            p.extraPlays += p.extraPlaysNext;
            host.log("强力胶棒生效，" + p.name + "本回合可多出" + p.extraPlaysNext + "张牌（已粘住的次数一直累加）");
        }

        if (p.isRemote) {
            // 联机：远程真人回合，不跑本地 AI，等对方的 play / end 消息驱动
            game.busy = true;
            host.render();
            host.log("等待 " + p.name + " 行动...");
            broadcastState();
        } else if (p.isAI) {
            game.busy = true;
            host.render();
            host.log(p.name + "行动中...");
            host.post(new Runnable() { public void run() { aiTurn(p); } }, 700);
        } else {
            game.busy = false;
            host.render();
            host.log("你的回合——出牌或结束回合");
            broadcastState();
        }
    }

    /** 控制解除时的收尾：广播进行曲撤回、河流回岛、控后奖励、修长城完工 */
    private void releaseControl(Player p) {
        if (p == null) return;
        p.controlled = false;
        p.ctrlStacks = 0;
        p.coldControl = false;
        p.controlSkipped = false;
        p.ctrlChain = 0;
        p.ctrlBy = null;
    }

    /** 替扛/转移成功后：原被控者身上若正是本次攻击者上的控制，一并甩给替扛者，让原被控者解脱 */
    private void releaseControlIfFromAttacker(Player defender, Player attacker) {
        if (defender != null && defender.controlled && defender.ctrlBy == attacker) {
            releaseControl(defender);
            finishControlRelease(defender);
            host.log(defender.name + "的控制被甩给了别人，解脱了");
        }
    }

    private void finishControlRelease(Player p) {
        if (p == null) return;
        checkBroadcastMusicEnd();
        if (p.riverThrown) {
            p.riverThrown = false;
            host.log(p.name + "游回了自己的岛");
        } else if (p.riverRiding) {
            p.riverRiding = false;
            String where = (!p.riverMates.isEmpty() && p.riverMates.get(0) != null) ? p.riverMates.get(0).name + "的岛上" : "岛上";
            host.log(p.name + "从鲸博鱼背上下来，站在了" + where);
        }
        firePendingReward(p);
        // 修长城完工：秦军 +5 物理防御
        if (p == wallWorker) {
            Player q = qinPlayer();
            if (q != null && !q.dead && q.hp > 0) {
                q.physBlock += 5;
                host.log("长城修好，" + q.name + "物理防御+5！");
            }
            wallWorker = null;
            wallBuilt = true;
        }
    }

    // ===== 极寒模式 =====
    /** 保暖装备（免疫冻手被控 / 免疫寒冷掉血） */
    private static final java.util.Set<String> COLD_ARMOR = new java.util.HashSet<String>(
            java.util.Arrays.asList("saoba", "chaojisaozhou", "shisaozhou", "tieqiao",
                    "mianshoutao", "maozi", "kouzhao", "qixiaoxiaofu", "xiaofu", "xiaofu6", "bingliangtie",
                    "luobodixie", "suliaotiao", "shijiaoqiao",
                    // 两张铲车：极寒里装备铲雪后永久保暖
                    "chanche", "chanchehong"));

    /** 被极寒冻坏、出了没效果的牌（韩家老鼠/大炮肥波在极寒里和韩家小猫一样会冻死） */
    private static final java.util.Set<String> COLD_DEAD = new java.util.HashSet<String>(
            java.util.Arrays.asList("zhongbiao", "zhongbiaopro", "zhujieren", "fasheqi", "mugong", "guangbo",
                    "yingshoutai", "jixieyingpan", "upan", "nongfusanquan", "kongshuiping",
                    "tiaosheng", "zhujieshe", "shiyangdefengshan", "xiaofengshan",
                    "hanjialaoshu", "dapaofeibo",
                    // 2026-12-16 新批：极寒里各有一句报废文案
                    "tuolaji", "qiche", "diansanlun", "shouji", "wawayu", "wawayu2", "shengqidejingboyu"));

    /** 极寒模式下冻成冰的茶饮：主动打出变成 2 物理攻击牌，不能回血、不能当防御牌（仍可捏成雪球） */
    private static final java.util.Set<String> FROZEN_TEA = new java.util.HashSet<String>(
            java.util.Arrays.asList("datongbinghongcha", "math_tea", "fly_tea", "geyebinghongcha",
                    "mixuebingbingnaicha"));

    public boolean isFrozenTea(CardDef c) { return c != null && FROZEN_TEA.contains(c.id); }

    /** 冻成冰的茶饮攻击技能：2 物理伤害 */
    private Skill frozenTeaAttack(CardDef c) {
        return new Skill("attack").val(2).ele("phys").text(c.name + "冻成冰：造成2物理伤害");
    }

    private CardDef kouzhaoEquip(Player p) {
        if (p == null) return null;
        for (CardDef e : p.equips) {
            if (e == null) continue;
            for (Skill sk : e.skills) if ("kouzhaoArmor".equals(sk.eq)) return e;
        }
        return null;
    }

    /** 按装备 eq 找第一件对应装备（墨镜 mojingArmor / 跟我跑 genwopaoArmor） */
    private CardDef equipByEq(Player p, String eq) {
        if (p == null || p.equips == null) return null;
        for (CardDef e : p.equips) {
            if (e == null || e.skills == null) continue;
            for (Skill sk : e.skills) if (eq.equals(sk.eq)) return e;
        }
        return null;
    }

    /** 只消耗一件对应装备（可叠加：挡一次/反弹一次各掉一件），其余留在场上 */
    private void removeOneEquip(Player p, String eq) {
        if (p == null || p.equips == null) return;
        for (int i = p.equips.size() - 1; i >= 0; i--) {
            CardDef e = p.equips.get(i);
            if (e == null || e.skills == null) continue;
            boolean hit = false;
            for (Skill sk : e.skills) if (eq.equals(sk.eq)) { hit = true; break; }
            if (hit) { p.equips.remove(i); game.addDiscard(e); return; }
        }
    }

    /** 一件防具提供的物理防御值（physBlock1=1，physBlock2=装备值） */
    private int blockVal(CardDef ec) {
        if (ec == null || ec.skills == null) return 0;
        for (Skill sk : ec.skills) {
            if ("physBlock1".equals(sk.eq)) return 1;
            if ("physBlock2".equals(sk.eq)) return sk.physBlockVal > 0 ? sk.physBlockVal : 2;
            if ("shovelChanche".equals(sk.eq)) return 3;
        }
        return 0;
    }

    /** 装备不消失（equipPersist）：挨打后仍留在场上 */
    private boolean isPersistEquip(CardDef ec) {
        if (ec == null || ec.skills == null) return false;
        for (Skill sk : ec.skills) if (sk != null && sk.equipPersist) return true;
        return false;
    }

    private CardDef headphoneEquip(Player p) {
        if (p == null) return null;
        for (CardDef e : p.equips) {
            if (e == null) continue;
            for (Skill sk : e.skills) if ("headphoneMagic".equals(sk.eq)) return e;
        }
        return null;
    }

    private CardDef vaccineEquip(Player p) {
        if (p == null) return null;
        for (CardDef e : p.equips) {
            if (e == null) continue;
            for (Skill sk : e.skills) if ("immuno_magic".equals(sk.eq)) return e;
        }
        return null;
    }

    /** 清除自身所有负面状态（病毒/红笔/被控/睡觉等） */
    private void purgeNegatives(Player p) {
        if (p == null) return;
        p.virus = 0;
        p.dot = 0; p.dotVal = 0;
        p.controlled = false; p.ctrlStacks = 0; p.coldControl = false; p.ctrlChain = 0; p.ctrlBy = null;
        p.riverRiding = false;      // 控制没了＝已经到岛，不再骑在鱼上
        p.sleep = false;
    }

    private boolean hasKouzhaoEquip(Player p) { return kouzhaoEquip(p) != null; }

    private CardDef adminGuardEquip(Player p) {
        if (p == null) return null;
        for (CardDef e : p.equips) {
            if (e == null) continue;
            for (Skill sk : e.skills) if ("adminGuard".equals(sk.eq)) return e;
        }
        return null;
    }

    /** 给目标染上新冠：370安全卫士挡下这次新冠后消失，并摸回一张370；魔法防具也能免疫；否则才感染 */
    private void grantVirus(Player target, Player source) {
        if (target == null || target.dead || target.hp <= 0) return;
        if (target.virus > 0) return;
        // 防诈金鱼 APP：整局免除自己身上所有负面效果，新冠也被挡下
        if (target.immuneNegAll) {
            host.log(target.name + "有防诈金鱼 APP，免除了这次新冠！");
            return;
        }
        CardDef guard = adminGuardEquip(target);
        if (guard != null) {
            target.equips.remove(guard);
            game.addDiscard(guard);
            host.log(target.name + "的370安全卫士挡下了新冠，卫士被打掉进弃牌堆！只能靠正常摸牌（垃圾桶等摸牌牌）再摸回来，不会直接补发");
            return;
        }
        if (!trueDamageNow && (target.immunoMagic > 0 || target.headphoneMagic > 0 || target.maskMagic > 0
                || equipByEq(target, "mojingArmor") != null)) {
            host.log(target.name + "的魔法防具免疫了这次新冠感染！");
            if (equipByEq(target, "mojingArmor") != null) removeOneEquip(target, "mojingArmor");
            return;
        }
        target.virus = 1;
        host.log(target.name + "感染新冠！每回合-1血");
    }

    /** 口罩防魔永久生效 不按次数衰减 只有被别人打来的魔法伤害打中时 挡住这一下后口罩才脱落消失 */
    private void consumeMaskMagic(Player target, Player source) {
        if (target == null) return;
        if (source == null || source == target) return;   // 自己造成的魔法伤害不打掉口罩
        CardDef mask = kouzhaoEquip(target);
        if (mask == null) return;
        target.maskMagic = 0;
        target.equips.remove(mask);
        game.addDiscard(mask);
        host.log(target.name + "的口罩挡住了这一下魔法，口罩被打落消失了！");
    }

    public boolean hasColdArmor(Player p) {
        if (p.physBlock > 0) return true;
        if (p.coldGuardLeft > 0) return true;
        if (p.immuneColdArmed) return true;   // #27 屎一样的帽子：免疫极寒
        for (CardDef e : p.equips) {
            if (e != null && COLD_ARMOR.contains(e.id)) return true;
        }
        return false;
    }

    private boolean trueDamageNow = false;

    public boolean isFrozenCard(Player p, CardDef c) {
        if (p == null || c == null) return false;
        for (CardDef f : p.frozen) if (f == c) return true;
        return false;
    }

    public boolean isColdDead(CardDef c) {
        return c != null && COLD_DEAD.contains(c.id);
    }

    /** 一张牌是否带打飞（dodge）技能 */
    public boolean hasDodgeSkill(CardDef c) {
        if (c == null) return false;
        for (Skill s : c.skills) if ("def".equals(s.type) && "dodge".equals(s.defMode)) return true;
        return false;
    }

    /** 被套麻袋时：可用任意攻击牌砍碎，或打飞牌打飞 */
    public boolean canBagBreak(CardDef c) {
        return c != null && (c.hasAttack() || hasDodgeSkill(c));
    }

    /** 回合开始的极寒结算 */
    private void coldTurnStart(final Player p) {
        p.ownTurns++;
        boolean immune = p.coldImmuneTurn;   // 上回合跑了操
        p.coldImmuneTurn = false;
        p.fresh.clear();   // 上一回合发到手的回血牌解冻，可以用了
        if (p.coldGuardLeft > 0) p.coldGuardLeft--;
        if (p.snowToolTurns > 0) {
            p.snowToolTurns--;
            if (p.snowToolTurns <= 0) {
                for (int i = p.equips.size() - 1; i >= 0; i--) {
                    CardDef e = p.equips.get(i);
                    if (e != null && "shijiaoqiao".equals(e.id)) {
                        p.equips.remove(i);
                        game.addDiscard(e);
                        host.log(p.name + "的屎一样的锹扫完雪消失了！");
                        break;
                    }
                }
            }
        }

        // 清掉已经不在手牌里的冻结记录
        List<CardDef> still = new ArrayList<CardDef>();
        for (CardDef f : p.frozen) if (p.hand.contains(f)) still.add(f);
        p.frozen.clear();
        p.frozen.addAll(still);

        // 有保暖装备或跑了操：手牌不会被冻
        if (hasColdArmor(p) || immune) {
            if (!p.frozen.isEmpty()) {
                p.frozen.clear();
                host.log(p.name + "身上够暖和，手牌解冻了");
            }
            p.frozenLeft = 0;
        } else if (p.ownTurns >= 3) {
            if (p.frozenLeft <= 0) {
                freezeTwo(p);
            } else {
                p.frozenLeft--;
                if (p.frozenLeft <= 0) {
                    p.frozen.clear();
                    host.log(p.name + "冻住的两张手牌解冻了");
                    freezeTwo(p);
                }
            }
        }

        // 雪人计时
        if (p.snowmanLeft > 0) {
            p.snowmanLeft--;
            if (p.snowmanLeft <= 0) host.log(p.name + "身上的雪化了，变回正常玩家");
        }

        // 10 回合后寒冷掉血
        if (p.ownTurns > 10 && !hasColdArmor(p)) {
            p.hp = Math.max(0, p.hp - (1));
            host.log(p.name + "顶不住寒冷-1血");
            if (p.hp <= 0) {
                p.hp = 0; p.dead = true;
                p.deathKind = "env"; p.deathBy = null; p.deathWeapon = "寒冷冻伤";
            }
        }
    }

    private void freezeTwo(Player p) {
        List<CardDef> cand = new ArrayList<CardDef>();
        for (CardDef c : p.hand) if (!p.frozen.contains(c)) cand.add(c);
        int n = Math.min(2, cand.size());
        for (int i = 0; i < n; i++) {
            CardDef pick = cand.remove(game.rng.nextInt(cand.size()));
            p.frozen.add(pick);
        }
        p.frozenLeft = 2;
        for (CardDef f : p.frozen) {
            if (isDrive(f)) { host.sfx("win_hw_fail"); break; }   // 冻到硬盘/U盘：硬件连接失败音
        }
        if (n > 0) host.log(p.name + "被冻住 " + n + " 张手牌（不能主动也不能防御）");
    }

    public static final String SNOWBALL_ID = "xueqiu";

    /**
     * 极寒：把一张手牌捏成雪球，雪球牌加到手里（不出牌、不结束回合、不累加冻手计数）。
     * 雪球本身不能再捏成雪球；手里已有雪球时直接融合叠数。
     */
    public boolean makeSnowball(final Player p, final int handIdx) {
        if (game.mode != 1) return false;
        if (p.controlled) { host.log(p.name + "被控住了，不能主动捏雪球"); return false; }
        if (handIdx < 0 || handIdx >= p.hand.size()) return false;
        final CardDef card = p.hand.get(handIdx);
        if (card == null) return false;
        if (SNOWBALL_ID.equals(card.id)) {
            host.log("雪球不能再捏成雪球");
            return false;
        }
        if (isFrozenCard(p, card) || p.fresh.contains(card)) {
            host.log(p.name + "这张【" + card.name + "】冻着，捏不动");
            return false;
        }
        p.hand.remove(handIdx);
        game.addDiscard(card);
        host.log(p.name + "把【" + card.name + "】捏成了雪球");
        giveSnowball(p);
        host.render();
        return true;
    }

    /** 往手里加 1 个雪球；已有雪球则融合叠数 */
    private void giveSnowball(final Player p) {
        for (CardDef c : p.hand) {
            if (c != null && SNOWBALL_ID.equals(c.id)) {
                if (c.snowCount < 1) c.snowCount = 1;
                c.snowCount++;
                host.log(p.name + "的雪球融合了，现在 ×" + c.snowCount);
                return;
            }
        }
        CardDef base = CardLibrary.byId(SNOWBALL_ID);
        if (base == null) return;
        // 复制一份独立实例，避免叠数改到牌库里的公共定义
        CardDef sb = new CardDef(base.id, base.name, base.stars, base.skills);
        sb.snowCount = 1;
        p.hand.add(sb);
    }

    /** 极寒：扔手里的雪球（1 物理伤害，雪球牌叠数 −1；连续 3 次同一目标变雪人） */
    public void throwSnowball(final int handIdx) {
        final Player me = game.players.get(0);
        if (me.controlled) { host.log("你被控住了，不能主动出牌"); host.render(); return; }
        if (handIdx < 0 || handIdx >= me.hand.size()) return;
        final CardDef card = me.hand.get(handIdx);
        if (card == null || !SNOWBALL_ID.equals(card.id)) {
            // 兜底：不是雪球就先捏成雪球（不砸）
            makeSnowball(me, handIdx);
            return;
        }
        game.busy = true;
        host.pickTarget(new TargetCallback() {
            public void picked(final Player target) {
                // 消耗一个雪球（叠数减一，减完把牌移除；雪球是捏出来的，不回牌堆）
                int left = card.snowCount - 1;
                if (left > 0) {
                    card.snowCount = left;
                } else {
                    left = 0;
                    me.hand.remove(card);
                }
                host.showPlay(me, card, false);
                host.log(me.name + "把雪球砸向" + target.name + (left > 0 ? "（手里还剩 ×" + left + "）" : ""));
                Skill sb = new Skill("attack").val(1).ele("phys").text("雪球：1物理伤害");
                CardDef fake = CardDef.makeVirtual("雪球", sb);
                resolveAttack(me, target, fake, sb, new Callback() { public void done() {
                    // 连续 3 个雪球 → 雪人
                    if (target.snowmanLeft <= 0 && !target.dead) {
                        if (target.snowballSrc == me) target.snowballStreak++;
                        else { target.snowballSrc = me; target.snowballStreak = 1; }
                        if (target.snowballStreak >= 3 && !target.coldImmuneTurn) {
                            target.snowballStreak = 0;
                            target.snowmanLeft = 3;
                            host.log(target.name + "被砸成雪人了！不能攻击也不能防御，物理伤害×2，3回合后融化");
                        }
                    }
                    afterPlay(me);
                }});
            }
            public void canceled() {
                game.busy = false;
                host.clearBattle();
                host.render();
                host.log("取消扔雪球");
            }
        });
    }

    /** 新批牌各自的极寒报废文案：滑飞 / 打不着火 / 冻坏 / 冻关机 / 冻死 */
    private String coldWord(CardDef card) {
        if (card == null || card.skills == null) return null;
        for (Skill sk : card.skills) {
            if (sk.coldBreak == null) continue;
            if ("滑飞".equals(sk.coldBreak)) return "滑飞了";
            if ("打不着火".equals(sk.coldBreak)) return "打不着火了";
            if ("冻坏".equals(sk.coldBreak)) return "被冻坏了";
            if ("冻关机".equals(sk.coldBreak)) return "冻关机了";
            if ("冻死".equals(sk.coldBreak)) return "冻死了";
            return sk.coldBreak;
        }
        return null;
    }

    /** 极寒：这张牌被打出来时冻坏，没效果 */
    public void coldDeadPlay(final Player p, CardDef card) {
        // 极寒把钟表冻停：拨不回去了，当场变成「坏了的时钟」收回手里
        if ("zhongbiao".equals(card.id) || "zhongbiaopro".equals(card.id)) {
            host.showPlay(p, card, p.isAI);
            CardDef bad = CardLibrary.byId("huailedeshizhong");
            if (bad != null) {
                CardDef inst = new CardDef(bad.id, bad.name, bad.stars, bad.skills);
                p.hand.add(inst);
                host.log(card.name + "在极寒里冻得指针不走，拨不回去了——变成了【坏了的时钟】，收回手里");
            } else {
                game.addDiscard(card);
            }
            host.render();
            afterPlay(p);
            return;
        }
        game.addDiscard(card);
        host.showPlay(p, card, p.isAI);
        if (isDrive(card)) host.sfx("win_hw_fail");   // 极寒把硬盘/U盘冻坏：Windows 硬件连接失败音
        String cw = coldWord(card);
        if ("tiaosheng".equals(card.id)) {
            host.log(card.name + "被冻硬冻断了，打出去没有任何效果");
        } else if (cw != null) {
            host.log(card.name + "在极寒里" + cw + "，打出去没有任何效果");
        } else if ("zhujieshe".equals(card.id) || "hanjialaoshu".equals(card.id) || "dapaofeibo".equals(card.id)) {
            host.log(card.name + "被冻死了，打出去没有任何效果");
        } else {
            host.log(card.name + "被冻坏了，打出去没有任何效果");
        }
        afterPlay(p);
    }

    // ===== 下一回合 =====
    public void nextTurn() {
        if (game.paused) {
            host.post(new Runnable() { public void run() { nextTurn(); } }, 500);
            return;
        }
        checkWin();
        if (game.gameOver) return;
        // 换人前先给全场补齐：不是自己回合也该有牌（放在清兵粮标记之前，被兵粮的人不被补）
        refillAll();
        Player prev = game.current();
        if (prev != null) prev.skipRefillTurn = false;
        if (prev != null && prev.dodgeCount > 0) prev.dodgeCount--;
        // 联机：我结束回合 → 通知其他人（发送者座位由传输层带上）
        if (online && sender != null) {
            sender.send("{\"t\":\"end\"}");
        }
        if (online) {
            syncTurnToSlot(nextAliveSlot(curSlot));
        } else {
            // 单机步进直接跳到下一个活人，死人不再白占一轮（原来 +1%size 靠 startTurn 递归绕死人，多人连续死亡会空转）
            game.turnIdx = nextAliveIndex(game.turnIdx);
        }
        game.turnSerial++;
        startTurn();
    }

    // ===== 胜负判定 =====
    public void checkWin() {
        Player humanOut = null;
        // 先结算所有死亡标记（即使本局已 gameOver，AOE 同批击杀的后续玩家也要标记，避免血量0还挂着存活）
        for (Player p : game.players) {
            // 项羽：血被打到 3 点以下，自己抹脖子（乌江自刎），不再有复活机会
            if (p.xiangyu && p.hp > 0 && p.hp < 3) {
                p.deathKind = "self"; p.deathBy = null; p.deathWeapon = null;
                host.log("项羽只剩" + p.hp + "血，乌江自刎了！");
                p.hp = 0;
            }
            if (p.hp <= 0 && !p.dead) {
                // 大秦·楚汉：秦军还活着时，玩家/农民军各有一次满血复活（陈胜吴广时期）
                if (canKingRevive(p)) { reviveKing(p); continue; }
                p.dead = true;
                host.log(p.name + "出局了！");
                if (!p.isAI && !p.isRemote) humanOut = p;
            } else if (p.hp <= 0 && p.dead && !p.isAI && !p.isRemote && humanOut == null) {
                // 死亡在调用前就已标记（如刺雷随机炸死、AOE 直接置死），上面的分支不会再命中，
                // 这里仍要把真人出局事件补报，否则不弹观战/回主菜单、也不暂停，回合会继续空转
                humanOut = p;
            } else if (p.hp > 0 && p.dead && !game.gameOver) {
                // 血量回到正的：清掉残留的死亡标记，避免误判已出局（局已结算后冻结，不再复活出局者）
                p.dead = false;
                p.deathBy = null;
                p.deathWeapon = null;
                p.deathKind = null;
            }
        }
        // 三国：先看八王之乱打没打完，再看平时的一方独存
        if (game.mode == 7 && !game.gameOver) {
            if (game.bagongStarted) {
                int jinAlive = 0, zhuAlive = 0;
                for (Player p : game.players) {
                    if (p.dead || p.hp <= 0) continue;
                    if (p.jin) jinAlive++;
                    else if (p.zhuhou) zhuAlive++;
                }
                if (jinAlive == 0 || zhuAlive == 0) {
                    boolean jinWin = zhuAlive == 0;
                    Player rep = null;
                    for (Player p : game.players) {
                        if (p.dead || p.hp <= 0) continue;
                        if ((jinWin && p.jin) || (!jinWin && p.zhuhou)) { rep = p; break; }
                    }
                    game.gameOver = true;
                    host.log(jinWin ? "晋灭尽诸侯，八王之乱结束——晋胜！" : "诸侯联手打垮了晋，八王之乱结束——诸侯共同获胜！");
                    boolean meJin = !game.players.isEmpty() && game.players.get(0).jin;
                    host.onGameOver(jinWin ? meJin : !meJin, rep);
                    return;
                }
            } else {
                java.util.Set<String> teams = new java.util.HashSet<String>();
                for (Player p : game.players) {
                    if (p.hp > 0 && !p.dead && p.team != null) teams.add(p.team);
                }
                if (teams.size() <= 1) {
                    // 一方把另外两方全部消灭 → 不直接结束，进入八王之乱
                    startBagong();
                    checkWin();
                    return;
                }
            }
        }
        // 秦军倒下 → 进入楚汉：农民军变项羽，玩家变刘邦式防守方（只结算一次）
        if (game.mode == 5 && !chuHanStarted && !qinTeamAlive()) {
            Player qinDead = qinPlayer();
            if (qinDead != null && (qinDead.dead || qinDead.hp <= 0)) switchToChuHan();
        }
        if (game.gameOver) return;   // 已经判过了，别再弹一次结算
        List<Player> alive = game.alivePlayers();
        // 联机保护：如果一个远程真人都没解析进来，不判胜利（避免单人误弹“最后的赢家”）
        if (online) {
            int remoteAlive = 0;
            for (Player p : alive) if (p.isRemote) remoteAlive++;
            if (remoteAlive == 0 && alive.size() == 1) {
                host.log("等待其他联机玩家加入...");
                return;
            }
        }
        if (alive.size() <= 1) {
            game.gameOver = true;
            Player winner = alive.size() == 1 ? alive.get(0) : null;
            if (online && sender != null) {
                sender.send("{\"t\":\"gameover\",\"winner\":"
                        + (winner == null ? -1 : winner.netSlot) + "}");
            }
            host.onGameOver(winner != null && !winner.isAI && !winner.isRemote, winner);
            return;
        }
        // 大秦：匈奴只是野怪，不参与“人”的排名。场上只剩一个人（外加匈奴）就直接结算结束
        if (game.mode == 5 && !online) {
            Player lastMan = null;
            int realAlive = 0;
            for (Player p : alive) {
                if (p.hungnu) continue;
                realAlive++;
                lastMan = p;
            }
            if (realAlive <= 1) {
                game.gameOver = true;
                if (lastMan != null) host.log("场上只剩" + lastMan.name + "和匈奴，对局结束！");
                host.onGameOver(lastMan != null && !lastMan.isAI && !lastMan.isRemote, lastMan);
                return;
            }
        }
        // 多人局真人中途淘汰：让界面给“观战 / 返回主菜单”选择
        if (humanOut != null) host.onPlayerOut(humanOut);
    }

    // ===== 玩家主动结束回合（不出） =====
    public void endTurnManual() {
        if (game.busy || game.gameOver) return;
        if (game.turnIdx != 0) return;
        final Player me = game.players.get(0);
        if (me.dead || me.hp <= 0) return;
        game.busy = true;
        game.players.get(0).atkStreak = 0;   // 不出牌，连续出牌计数清零
        host.render();
        host.post(new Runnable() { public void run() { nextTurn(); } }, 600);
    }

    // 极寒：铲车直接滑飞，不选目标、不造成伤害、对方也不用防御
    public void slidePlay(final Player p, int handIdx) {
        if (p.controlled) { host.log(p.name + "被控住了，不能主动出牌"); return; }
        if (handIdx < 0 || handIdx >= p.hand.size()) return;
        CardDef card = p.hand.remove(handIdx);
        game.addDiscard(card);
        p.notePlayed(card);
        game.busy = true;
        host.showPlay(p, card, false);
        host.slideAway(p, card);
        host.log("铲车在冰面上直接滑飞了，没有造成伤害，对面也不用防御");
        host.render();
        afterPlay(p);
    }

    // 极寒：把扫帚/铁锹装备到战场（像校服一样挂着，一直扫雪）
    public void equipOnField(final Player p, int handIdx) {
        if (p.controlled) { host.log(p.name + "被控住了，不能主动装备"); return; }
        if (handIdx < 0 || handIdx >= p.hand.size()) return;
        CardDef card = p.hand.remove(handIdx);
        p.equips.add(card);
        p.notePlayed(card);
        game.busy = true;
        host.showPlay(p, card, false);
        host.log("把" + card.name + "装备在战场扫雪");
        host.render();
        afterPlay(p);
    }

    // ===== 出牌后处理：补牌 + 清场 + 下一回合 =====
    public void afterPlay(final Player p) {
        // 闷热 -1 是「每张牌只扣一次」，这张牌结算完就重置
        heatCutThisPlay = false;
        // 曲奇暴暴龙 2.0：本回合还能再打一次（在下方 extraPlays 检查前先给上）
        if (currentPlayCard != null && currentPlayCard.skills != null) {
            for (Skill s : currentPlayCard.skills) {
                if (s != null && s.repeatPlay) { p.extraPlays = Math.max(p.extraPlays, 1); break; }
            }
        }
        checkWin();
        if (game.gameOver) return;
        // 四不像「恶心」：被恶心的人打完这一张，标签就消失
        if (p.tauntBy != null) {
            p.tauntBy = null;
            host.log(p.name + "被四不像恶心的劲儿过去了，标签消失");
        }
        // 大连汽水·屁不在这里扣（按回合算，见回合开始）
        // 极寒：连续 3 回合主动出牌 → 下回合被控（冻手）
        if (game.mode == 1) {
            p.atkStreak++;
            if (p.atkStreak >= 3) {
                p.atkStreak = 0;
                if (!p.coldImmuneTurn && !hasColdArmor(p)) {
                    p.controlled = true;
                    p.ctrlStacks = Math.max(1, p.ctrlStacks);
                    p.controlSkipped = false;
                    p.coldControl = true;
                    host.log(p.name + "连续3回合出牌，手冻僵了，下回合被冻住不能出牌！");
                } else {
                    host.log(p.name + "身上够暖和，没被冻僵");
                }
            }
        }
        if (game.mode == 4) {
            refillChaos(p);
        } else {
            refillIfNeeded(p);
        }
        // 别人手牌被打飞/偷走/弃掉的，也在这一手结束时补回来，不用等他自己回合
        if (game.mode != 4) refillAll();
        // 狂轰乱炸·彻底疯狂：没有回合制，AI 也要连着打，而不是一张牌一轮
        if (game.mode == 4 && game.crazy && p.isAI && !p.dead && p.hp > 0) {
            // 简单档：AI 仍按回合制，打完这张就交给别人（玩家自己随便出不按回合制）
            // 普通档：连打 8 张停一下交给别人；困难档：一直出，不停
            if (aiLevel <= 0) {
                // 不连打，落到下方正常收尾走 nextTurn
            } else if (aiLevel <= 1) {
                if (p.burst >= 8) {
                    p.burst = 0;
                } else {
                    p.burst++;
                    game.busy = false;
                    host.clearBattle();
                    host.render();
                    host.post(new Runnable() { public void run() { aiTurn(p); } }, 240);
                    return;
                }
            } else {
                p.burst++;
                game.busy = false;
                host.clearBattle();
                host.render();
                host.post(new Runnable() { public void run() { aiTurn(p); } }, 240);
                return;
            }
        }
        // 额外出牌机会（钉书器 / 秦军三牌）：还可额外出一张牌，不进入下一人回合
        if (p.extraPlays > 0) {
            p.extraPlays--;
            if (p.extraPlays > 0) host.log(p.name + "还能多出一张牌（这张出完，后面还能再出" + p.extraPlays + "张）");
            else host.log(p.name + "还能多出一张牌（额外次数用完，这张出完就换人）");
            host.clearBattle();
            game.busy = false;
            host.render();
            if (p.isAI) host.post(new Runnable() { public void run() { aiTurn(p); } }, 700);
            return;
        }
        game.busy = true;
        host.render();
        host.post(new Runnable() { public void run() {
            host.clearBattle();
            host.render();
            host.post(new Runnable() { public void run() { nextTurn(); } }, 600);
        }}, 1500);
    }

    // ===== 玩家出牌 =====
    public void doPlayerPlay(final int handIdx, final int skillIdx) {
        final Player me = game.players.get(0);
        if (game.gameOver || me.dead || me.hp <= 0) { host.render(); return; }
        // 被控：不能主动出牌
        if (me.controlled) { host.log("你被控住了，不能主动出牌"); host.render(); return; }
        if (handIdx < 0 || handIdx >= me.hand.size()) return;
        CardDef peek = me.hand.get(handIdx);
        // 技能此刻用不了就先不让出（冰吨吨化解控制：没被控时动出来没意义）
        if (peek != null && skillIdx >= 0 && skillIdx < peek.skills.length
                && !skillUsable(me, peek.skills[skillIdx])) {
            host.log("没被控制，化解不了什么——化解控制只能在你被控时动出来");
            host.render();
            return;
        }
        if (peek != null && skillIdx >= 0 && skillIdx < peek.skills.length
                && snowEquipBlocked(peek.skills[skillIdx])) {
            host.log("扫雪工具只能在极寒模式装备到战场");
            host.render();
            return;
        }
        // 出牌即响的牌：鲸博鱼喷水、汽车打火、猫、老鼠、三种小苏打倒粉
        if (peek != null) {
            String playGrp = playVoiceGroup(peek.id);
            if (playGrp != null) host.sfx(playGrp);
        }
        // 挟天子以令诸侯：前 5 回合魏军不能主动打出
        if (peek != null && "xietianzi".equals(peek.id) && game.mode == 7
                && "wei".equals(me.team) && game.fieldRound <= 5) {
            host.log("挟天子以令诸侯：前 5 回合魏军还不能用（第 6 回合起才使得动）");
            host.render();
            return;
        }
        // 奖状：禁止出牌，点它就提示换一张，本回合还是你的，不换人
        if (peek != null && cardUnplayable(peek)) {
            host.log("你点了奖状，奖状不让出——换一张牌继续，本回合还是你的");
            host.render();
            return;
        }
        // 团刊是变卖物，无技能：不能打出去，只能留在手里带出卖钱
        if (peek != null && "tuankan".equals(peek.id)) {
            host.log("团刊是变卖物，不能打出去——留在手里，赢了能带出去卖100五中币");
            host.render();
            return;
        }
        // 河流战争：弓/发射器「架在岸边」是独立按钮（skillIdx = RIVER_MOUNT），只装备、不造成伤害
        if (game.mode == 6 && skillIdx == RIVER_MOUNT && isRiverLauncherCard(peek)) {
            CardDef mcard = me.hand.remove(handIdx);
            lastPlayedIdx = handIdx;
            me.notePlayed(mcard);
            game.busy = true;
            host.showPlay(me, mcard, false);
            mountRiverLauncher(me, mcard);
            host.log("你打出【" + mcard.name + "】：架在河岸边，近战牌可以顺着它打出去（它自己也能直接造成伤害）");
            host.render();
            afterPlay(me);
            return;
        }
        // 河流战争：鲸博鱼「骑着过河」——和普通喷水并列，二选一
        if (game.mode == 6 && skillIdx == RIVER_RIDE && "jingboyu".equals(peek.id)) {
            final CardDef rcard = me.hand.remove(handIdx);
            lastPlayedIdx = handIdx;
            me.notePlayed(rcard);
            game.busy = true;
            host.render();
            host.showPlay(me, rcard, false);
            host.sfx("dolphin");
            host.log("你打出【" + rcard.name + "】：骑着它过河");
            pendingCard = rcard;
            host.pickTarget(new TargetCallback() {
                public void picked(Player target) {
                    pendingCard = null;
                    game.addDiscard(rcard);
                    riverRideAcross(me, rcard, target);
                }
                public void canceled() {
                    me.hand.add(rcard); pendingCard = null;
                    game.busy = false; host.clearBattle(); host.render();
                    host.log("取消了出牌，牌退回手牌");
                }
            });
            return;
        }
        // 河流战争：生气的鲸博鱼「骑着过河」——过河之后它会生气，把人喷飞控 2 回合、落地摔 2 血
        if (game.mode == 6 && skillIdx == RIVER_RIDE && "shengqidejingboyu".equals(peek.id)) {
            final CardDef rcard = me.hand.remove(handIdx);
            lastPlayedIdx = handIdx;
            me.notePlayed(rcard);
            game.busy = true;
            host.render();
            host.showPlay(me, rcard, false);
            host.sfx("dolphin");
            host.log("你打出【" + rcard.name + "】：骑着它过河（它可不是好惹的）");
            pendingCard = rcard;
            host.pickTarget(new TargetCallback() {
                public void picked(Player target) {
                    pendingCard = null;
                    game.addDiscard(rcard);
                    riverRideAngryWhale(me, rcard, target);
                }
                public void canceled() {
                    me.hand.add(rcard); pendingCard = null;
                    game.busy = false; host.clearBattle(); host.render();
                    host.log("取消了出牌，牌退回手牌");
                }
            });
            return;
        }
        // 河流战争：哭泣的鲸鱼「掉水里撞人」——和它的普通技能并列，三选一
        if (game.mode == 6 && skillIdx == RIVER_CRY && "kuqidejingyu".equals(peek.id)) {
            final CardDef rcard = me.hand.remove(handIdx);
            lastPlayedIdx = handIdx;
            me.notePlayed(rcard);
            game.busy = true;
            host.render();
            host.showPlay(me, rcard, false);
            host.sfx("dolphin");
            game.addDiscard(rcard);
            riverCryWhale(me, rcard);
            return;
        }
        // 河流战争：韩家1.2屁「飞到别人岛上」——和普通喷气并列，二选一，自己摔2血
        if (game.mode == 6 && skillIdx == RIVER_FLY && "hanjia12pi".equals(peek.id)) {
            final CardDef fcard = me.hand.remove(handIdx);
            lastPlayedIdx = handIdx;
            me.notePlayed(fcard);
            game.busy = true;
            host.render();
            host.showPlay(me, fcard, false);
            host.log("你打出【" + fcard.name + "】：一屁把自己崩过河");
            pendingCard = fcard;
            host.pickTarget(new TargetCallback() {
                public void picked(Player target) {
                    pendingCard = null;
                    game.addDiscard(fcard);
                    riverFlyAcross(me, fcard, target);
                }
                public void canceled() {
                    me.hand.add(fcard); pendingCard = null;
                    game.busy = false; host.clearBattle(); host.render();
                    host.log("取消了出牌，牌退回手牌");
                }
            });
            return;
        }
        // 纯防御牌（背锅王、罗博的鞋这类）主动出没有任何效果，别让人白扔：留在手里，被打时再用
        // 例外：狂轰乱炸彻底疯狂时，铁架子/桌凳/垫子已经变成主动攻击牌，不再是防御牌
        if (!(crazyChaos() && chaosAttackCard(peek.id)) && "def".equals(peek.skills[skillIdx].type)) {
            host.log("【" + peek.name + "】是防御牌，被打的时候才能拿出来用");
            host.render();
            return;
        }
        lastPlayedIdx = handIdx;
        final CardDef card = me.hand.remove(handIdx);
        // 实验室模组：给整合包配了出手音效就放一下
        Mods.playPackSfx();
        final Skill skill = card.skills[skillIdx];
        me.notePlayed(card);
        if (card.disguised) { handleDisguise(me, card); return; }
        // 小苏打诅咒：被诅咒者主动打出的任何牌（含防御牌）都被滑飞；手里有拖布或抹布可挡一次
        if (me.curseSlideLeft > 0) {
            if (takeSlideBlocker(me) != null) {
                host.log("小苏打被挡下来了，这张牌没有被滑飞！");
            } else {
                host.showPlay(me, card, false);
                host.slideAway(me, card);
                game.addDiscard(card);
                host.log(me.name + "出的【" + card.name + "】被小苏打滑飞了！");
                afterPlay(me);
                return;
            }
        }
        game.busy = true;
        host.render();
        host.showPlay(me, card, false);
        host.log("你打出【" + card.name + "】：" + skill.text);

        // 河流战争：钓竿尺系列不再偷牌，改成钓鱼摸牌（钓瓶尺摸 3 张但自己被控一回合）
        if (game.mode == 6 && isRiverFishingRod(card)) {
            riverFish(me, card);
            game.addDiscard(card);
            host.render();
            afterPlay(me);
            return;
        }
        // 河流战争：扔不过河的牌直接掉水里
        if (game.mode == 6) {
            if (riverSinks(card, skill, me)) {
                game.addDiscard(card);
                host.cardSunk(me, card);
                host.log(riverSinkText(me, card));
                afterPlay(me);
                return;
            }
        }

        // 彻底疯狂：铁架子/桌凳 3 物理、垫子 2 魔法，主动攻击，不再走原效果，不弹防御
        // 狂轰乱炸简单/普通（非疯狂）：桌凳也按 3 物理攻击牌走
        if ((crazyChaos() && chaosAttackCard(card.id)) || deskStoolAttackNow(card.id)) {
            pendingCard = card;
            host.pickTarget(new TargetCallback() {
                public void picked(Player target) {
                    pendingCard = null;
                    resolveAttack(me, target, card, chaosAttack(card.id), new Callback() { public void done() { afterPlay(me); } });
                }
                public void canceled() {
                    me.hand.add(card); pendingCard = null;
                    game.busy = false; host.clearBattle(); host.render();
                    host.log("取消了出牌，牌退回手牌");
                }
            });
            return;
        }

        // 联机：非攻击牌（装备/功能/控制）对方看不到防御流程，单独广播展示一下
        if (online && sender != null && !"attack".equals(skill.type)) {
            org.json.JSONObject nm = new org.json.JSONObject();
            try {
                nm.put("t", "play");
                nm.put("cardId", card.id == null ? "" : card.id);
                nm.put("cardName", card.name == null ? "" : card.name);
                nm.put("dmg", 0);
                nm.put("ele", "none");
                nm.put("attacker", me.name);
                nm.put("needDef", false);
            } catch (Exception e) {}
            sender.send(nm.toString());
        }

        // ===== 极寒模式的特殊判定 =====
        if (game.mode == 1) {
            // 铲车：路面打滑，直接滑飞不造成伤害（选「装备铲雪」时不滑飞）
            if ("chanche".equals(card.id) && !"shovelChanche".equals(skill.eq)) {
                host.slideAway(me, card);
                game.addDiscard(card);
                host.log("极寒地滑，铲车直接滑飞了，没有造成伤害");
                afterPlay(me);
                return;
            }
            // 铲车（红星那张）：冰面打滑失控，随机撞死一个活着的人，连自己都算在内（选「装备铲雪」时不打滑）
            if ("chanchehong".equals(card.id) && !"shovelChanche".equals(skill.eq)) {
                game.addDiscard(card);
                host.sfx("chanche_red");
                slipCrash(me, true);
                afterPlay(me);
                return;
            }
            // 百岁山：冻成冰，改成主动攻击 2 物理伤害
            if ("baisuishan".equals(card.id)) {
                pendingCard = card;
                host.pickTarget(new TargetCallback() {
                    public void picked(Player target) {
                        pendingCard = null;
                        Skill s2 = new Skill("attack").val(2).ele("phys").text("百岁山冻成冰：2物理伤害");
                        resolveAttack(me, target, card, s2, new Callback() { public void done() { afterPlay(me); } });
                    }
                    public void canceled() {
                        me.hand.add(card); pendingCard = null;
                        game.busy = false; host.clearBattle(); host.render();
                        host.log("取消了出牌，牌退回手牌");
                    }
                });
                return;
            }
            // 茶饮（大桶冰红茶/数学老师的茶/苍蝇茶/隔夜冰红茶/蜜雪冰冰奶茶）：冻成冰，改成主动攻击 2 物理伤害，不回血、不防御
            if (isFrozenTea(card)) {
                host.log("【" + card.name + "】在极寒里冻硬了，只能当 2 物理攻击牌打，喝不了");
                pendingCard = card;
                host.pickTarget(new TargetCallback() {
                    public void picked(Player target) {
                        pendingCard = null;
                        resolveAttack(me, target, card, frozenTeaAttack(card), new Callback() { public void done() { afterPlay(me); } });
                    }
                    public void canceled() {
                        me.hand.add(card); pendingCard = null;
                        game.busy = false; host.clearBattle(); host.render();
                        host.log("取消了出牌，牌退回手牌");
                    }
                });
                return;
            }
            // 睡觉：极寒里睡一身病，感染新冠
            if ("sleep".equals(card.id)) {
                me.virus = Math.max(me.virus, 1);
                host.log("极寒里睡觉着凉了，感染新冠！");
            }
            // 跑操：热了身子，本回合不怕冻
            if ("paocao".equals(card.id)) {
                me.coldImmuneTurn = true;
                host.log("你跑了一圈操，身子热了，本回合不会被冻");
            }
        }

        if ("attack".equals(skill.type)) {
            if (skill.allInclusive) {
                resolveAttack(me, me, card, skill, new Callback() { public void done() { afterPlay(me); } });
                return;
            }
            if (skill.allOthers) {
                resolveAttack(me, me, card, skill, new Callback() { public void done() { afterPlay(me); } });
                return;
            }
            if (validTargetsFor(me).isEmpty()) {
                // 剩下的都是自己人：别弹空目标框，也别抛“取消了出牌”的假消息
                me.hand.add(card);
                pendingCard = null;
                game.busy = false;
                host.clearBattle();
                host.render();
                host.log("场上没有能打的目标（剩下的都是自己人），【" + card.name + "】退回手牌");
                return;
            }
            if (skill.aoe >= 2) {
                final List<Player> targets = new ArrayList<Player>();
                pendingCard = card; pendingSkill = skill; pendingAttacker = me;
                pickAoe(targets, skill.aoe, card, skill, me);
                return;
            }
            Player forcedAtk = forcedTargetFor(me);
            if (forcedAtk != null) {
                // 肥波集火中：不弹目标选择，直接强制打集火目标
                if (riverIslandMisses(me, card, skill, forcedAtk)) { sinkOffIsland(me, card); return; }
                resolveAttack(me, forcedAtk, card, skill, new Callback() { public void done() { afterPlay(me); } });
                return;
            }
            pendingCard = card;
            host.pickTarget(new TargetCallback() {
                public void picked(Player target) {
                    pendingCard = null;
                    if (riverIslandMisses(me, card, skill, target)) { sinkOffIsland(me, card); return; }
                    resolveAttack(me, target, card, skill, new Callback() { public void done() { afterPlay(me); } });
                }
                public void canceled() {
                    me.hand.add(card);
                    pendingCard = null;
                    game.busy = false;
                    host.clearBattle();
                    host.render();
                    host.log("取消了出牌，牌退回手牌");
                }
            });
        } else if ("control".equals(skill.type)) {
            Player forcedCtrl = forcedTargetFor(me);
            if (forcedCtrl != null) {
                resolveControl(me, forcedCtrl, card, skill, new Callback() { public void done() { afterPlay(me); } });
                return;
            }
            pendingCard = card;
            host.pickTarget(new TargetCallback() {
                public void picked(Player target) {
                    pendingCard = null;
                    resolveControl(me, target, card, skill, new Callback() { public void done() { afterPlay(me); } });
                }
                public void canceled() {
                    me.hand.add(card); pendingCard = null;
                    game.busy = false; host.clearBattle(); host.render();
                    host.log("取消了出牌，牌退回手牌");
                }
            });
        } else if ("equip".equals(skill.type)) {
            applyEquip(me, card, skill);
            host.post(new Runnable() { public void run() { afterPlay(me); } }, 800);
        } else if ("func".equals(skill.type)) {
            // 木桌子等多选控制牌：由玩家自己挑目标，可以重复选同一个人（控同一人等于叠更多回合）
            if (skill.ctrlAoeCount > 0) {
                pendingFuncTargets = new ArrayList<Player>();
                pickCtrlTargets(pendingFuncTargets, skill.ctrlAoeCount, card, skill, me);
                return;
            }
            // 洞其中的屠：被控之前先把「挣脱后打谁」定下来，别随机
            if (isTuzhuCard(card)) {
                final List<Player> others = game.aliveOthers(me);
                if (others.isEmpty()) {
                    resolveFunc(me, skill, card, new Callback() { public void done() { afterPlay(me); } });
                    return;
                }
                host.pickTarget(new TargetCallback() {
                    public void picked(Player target) {
                        rewardHitTarget.put(me, target);
                        host.log("选定了挣脱后要打的" + target.name);
                        resolveFunc(me, skill, card, new Callback() { public void done() { afterPlay(me); } });
                    }
                    public void canceled() {
                        me.hand.add(card); pendingCard = null;
                        game.busy = false; host.clearBattle(); host.render();
                        host.log("取消了出牌，牌退回手牌");
                    }
                });
                return;
            }
            resolveFunc(me, skill, card, new Callback() { public void done() { afterPlay(me); } });
        }
    }

    /** 洞其中的屠：挣脱束缚后打谁由出牌人自己选 */
    /** 防御牌统一摆到战场上显示：不管是挡攻击还是挡控制，玩家都要看得见用了哪张 */
    private void showDefenseCard(Player defender, CardDef defCard) {
        if (defender == null || defCard == null) return;
        host.showPlay(defender, defCard, true);   // 防御牌上战场
        host.render();
    }

    private boolean isTuzhuCard(CardDef card) {
        return card != null && "dongqizhongdetu".equals(card.id);
    }

    private void pickAoe(final List<Player> targets, final int need, final CardDef card,
                         final Skill skill, final Player me) {
        host.pickTarget(new TargetCallback() {
            public void picked(Player target) {
                // 分裂打两个人允许选同一个人（两记都砸在他身上）
                targets.add(target);
                if (targets.size() < need) {
                    pickAoe(targets, need, card, skill, me);
                } else {
                    pendingCard = null;
                    startAoeHits(me, card, skill, targets);
                }
            }
            public void canceled() {
                me.hand.add(card); pendingCard = null;
                game.busy = false; host.clearBattle(); host.render();
                host.log("取消了出牌，牌退回手牌");
            }
        });
    }

    /** 木桌子等多选控制牌：依次挑 N 个目标，允许重复选同一个人；挑完进 resolveFunc 结算 */
    private void pickCtrlTargets(final List<Player> targets, final int need, final CardDef card,
                                 final Skill skill, final Player me) {
        host.pickTarget(new TargetCallback() {
            public void picked(Player target) {
                targets.add(target);
                if (targets.size() < need) {
                    pickCtrlTargets(targets, need, card, skill, me);
                } else {
                    pendingCard = null;
                    resolveFunc(me, skill, card, new Callback() { public void done() { afterPlay(me); } });
                }
            }
            public void canceled() {
                me.hand.add(card); pendingCard = null; pendingFuncTargets = null;
                game.busy = false; host.clearBattle(); host.render();
                host.log("取消了出牌，牌退回手牌");
            }
        });
    }

    /** 一张分裂牌依次砸几个人：同一个虚拟牌按顺序打，打完再进下一步 */
    private void aoeHitSequential(final Player attacker, final List<Player> targets, final int idx,
                                  final CardDef atkCard, final Skill single, final Callback cb) {
        if (idx >= targets.size()) { cb.done(); return; }
        if (idx == 0) game.addDiscard(atkCard);
        final CardDef fake = CardDef.makeVirtual(atkCard.name, single);
        resolveAttack(attacker, targets.get(idx), fake, single, new Callback() { public void done() {
            host.post(new Runnable() { public void run() {
                aoeHitSequential(attacker, targets, idx + 1, atkCard, single, cb);
            }}, 350);
        }});
    }

    private void startAoeHits(final Player me, final CardDef card, Skill skill, final List<Player> targets) {
        game.addDiscard(card);
        final Skill single = copySingle(skill);
        final CardDef fake = CardDef.makeVirtual(card.name, single);
        final int[] i = {0};
        final Runnable[] hitNext = new Runnable[1];
        hitNext[0] = new Runnable() { public void run() {
            if (i[0] >= targets.size()) { afterPlay(me); return; }
            resolveAttack(me, targets.get(i[0]), fake, single, new Callback() { public void done() {
                i[0]++;
                host.post(hitNext[0], 400);
            }});
        }};
        hitNext[0].run();
    }

    private Skill copySingle(Skill s) {
        Skill n = new Skill(s.type);
        n.val = s.val; n.ele = s.ele; n.text = s.text;
        n.half = s.half; n.quarter = s.quarter; n.sweep = s.sweep; n.sweepCount = s.sweepCount;
        n.trueDmg = s.trueDmg; n.sweepAway = s.sweepAway;
        n.destroyHand = s.destroyHand; n.virus = s.virus;
        n.withControl = s.withControl; n.ctrlOnlyCold = s.ctrlOnlyCold; n.passiveDodge = s.passiveDodge;
        n.dot = s.dot;
        return n;
    }

    private void applyEquip(Player p, CardDef card, Skill skill) {
        if (snowEquipBlocked(skill)) {
            p.hand.add(card);
            host.log("扫雪工具只能在极寒模式装备到战场");
            return;
        }
        p.equips.add(card);
        if ("ondraw".equals(skill.eq)) { p.ondraw = true; p.ondrawDraw = skill.val > 1 ? skill.val : 1; }
        if ("perm_dmg_x2".equals(skill.eq)) {
            p.dmgX2 = true;
            host.log(p.name + "戴上了【" + card.name + "】：伤害×2");
        }
        if ("immune_ctrl".equals(skill.eq)) {
            p.immuneCtrlForever = true;
            p.immuneCtrlLeft = 0;
            p.immuneControl = true;
            p.warmCold = true;
            host.log(p.name + "戴上【" + card.name + "】：永久免控，还保暖；这件装备不会被打掉");
        }
        if ("immune_neg".equals(skill.eq)) {
            p.immuneNegAll = true;
            host.log(p.name + "开了【" + card.name + "】：这一局身上所有负面都免疫了");
        }
        if ("deathsave".equals(skill.eq)) p.deathsave = true;
        if ("reviveOnce".equals(skill.eq)) p.reviveReady = true;
        if ("bonusdmg".equals(skill.eq)) {
            p.bonusDmg += skill.val;
            if ("wuzhongqiqi".equals(card.id)) {
                p.wzFlagDmg += skill.val;   // 五中战旗那部分伤害：三中战旗抹不掉
                p.wzFlagSafe = true;        // 五中战旗的免死/免伤也抹不掉
            }
            // 五中战旗主动装备：只加永久伤害，不碰复活/免死；和木弓/废笔管的“下次攻击+1”弹药也分开
            host.log("【" + card.name + "】主动装备，永久伤害+" + skill.val + "，不会消失；不附带复活！");
        }
        if ("immuno_magic".equals(skill.eq)) {
            // 金山毒霸：免魔回合可叠加，再上一次就是续上 3 回合（场上只留一张疫苗装备牌）
            int before = p.immunoMagic;
            CardDef oldVx = vaccineEquip(p);
            if (oldVx != null && oldVx != card) { p.equips.remove(oldVx); game.addDiscard(oldVx); }
            p.immunoMagic += skill.turns;
            if (before > 0) host.log("免魔叠上了，一共还剩" + p.immunoMagic + "回合");
        }
        if ("headphoneMagic".equals(skill.eq)) p.headphoneMagic = skill.turns;
        if ("reflectAllMagic".equals(skill.eq)) { p.reflectAllMagic = skill.turns; p.fartFresh = false; p.fartJustSet = false; }
        if ("physBlock1".equals(skill.eq)) {
            // 语文老师的帽子：永久防具，不进可消耗的防御池，挨打也不掉
            if (skill.equipPersist) p.permPhysBlock += 1; else p.physBlock += 1;
        }
        if ("physBlock2".equals(skill.eq)) p.physBlock += skill.physBlockVal;
        if ("softRuler".equals(skill.eq)) {
            p.softRulerArmed = true;
            host.log(p.name + "装备了【软尺】：受伤越多伤害越高，加伤 = 累计受伤 ÷ 2");
        }
        if ("extraPlayBow".equals(skill.eq)) {
            p.extraPlaysNext += 1;
            host.log(p.name + "装备了【机械弓】：留在场上，每回合可多出 1 张牌");
        }
        if (skill.immuneCold) {
            p.immuneColdArmed = true;
            host.log(p.name + "戴上【" + card.name + "】：免疫极寒");
        }
        if ("shovelSnow3".equals(skill.eq)) p.snowToolTurns = 3;
        if ("shovelChanche".equals(skill.eq)) {
            // 铲车极寒里装备铲雪：保暖 +3 物理防御；铲车自带的 3 防被打空后铲车一起被打坏、保暖失效
            p.physBlock += 3;
            p.chancheBlock = 3;
            host.log("【" + card.name + "】铲雪铲出一条道：保暖，物理防御 +3；防御被打没铲车就报废");
        }
        if ("kouzhaoArmor".equals(skill.eq)) p.maskMagic = 1;
        host.log("【" + card.name + "】装备到" + p.name + "的场上");
    }

    // ===== AI 出牌 =====
    /** 极寒里的扫雪工具：当攻击/防御牌用，但先装备一个到战场 */
    private static boolean isSnowTool(String id) {
        return "saoba".equals(id) || "chaojisaozhou".equals(id)
                || "shisaozhou".equals(id) || "tieqiao".equals(id)
                || "suliaotiao".equals(id) || "shijiaoqiao".equals(id)
                || "chanche".equals(id) || "chanchehong".equals(id);
    }

    /** 真人/AI 可用的扫雪工具：伪装假锹不算 */
    public boolean isSnowToolCard(CardDef c) {
        return c != null && !c.disguised && isSnowTool(c.id);
    }

    /** 按装备 eq 找技能索引，找不到返回 -1 */
    public int equipSkillIndex(CardDef c, String eq) {
        if (c == null || c.skills == null) return -1;
        for (int i = 0; i < c.skills.length; i++) if (eq.equals(c.skills[i].eq)) return i;
        return -1;
    }

    private static boolean hasSnowTool(Player p) {
        if (p == null || p.equips == null) return false;
        for (CardDef e : p.equips) if (e != null && isSnowTool(e.id)) return true;
        return false;
    }

    /** #28 召唤生物：回合开始直接扑向一个活人，物理伤害 + 控制；自己不持有手牌、不能防御 */
    private void beastAct(final Player beast) {
        checkWin();
        if (game.gameOver) return;
        List<Player> os = game.aliveOthers(beast);
        if (os.isEmpty()) {
            host.post(new Runnable() { public void run() { nextTurn(); } }, 700);
            return;
        }
        final Player t = os.get(game.rng.nextInt(os.size()));
        host.log(beast.name + "扑向" + t.name + "！");
        applyDamage(t, beast, beast.beastAtk, "phys", false, new Callback() {
            public void done() {
                if (!t.dead && t.hp > 0 && beast.beastCtrl > 0) {
                    t.controlled = true; t.coldControl = false; t.controlSkipped = false;
                    t.ctrlStacks = Math.max(t.ctrlStacks + beast.beastCtrl, beast.beastCtrl);
                    host.log(t.name + "被" + beast.name + "按住，被控" + beast.beastCtrl + "回合！");
                }
                host.post(new Runnable() { public void run() { nextTurn(); } }, 700);
            }
        });
    }

    public void aiTurn(final Player p) {
        checkWin();
        if (game.gameOver) return;
        if (p.dead || p.hp <= 0) { p.dead = true; nextTurn(); return; }
        if (p.hungnu && p.retreated) { host.log(p.name + "正在撤退休整，跳过本回合"); nextTurn(); return; }
        // 兜底：被控 AI 即使被误触发也绝不能出牌，直接跳过本回合
        if (p.controlled) {
            host.log(p.name + "被控，跳过出牌");
            nextTurn(); return;
        }
        // #28 召唤生物：不出牌，回合开始直接扑向一个活人
        if (p.beast) { beastAct(p); return; }
        if (p.hand.isEmpty()) {
            host.post(new Runnable() { public void run() { nextTurn(); } }, 700);
            return;
        }
        // AI 兜底：手里没攻击牌也补 3 张攻击牌，和玩家一样
        boolean aiHasAtk = false;
        for (CardDef c : p.hand) if (c.hasAttack()) { aiHasAtk = true; break; }
        if (!aiHasAtk) refillAttacks(p);
        List<Player> others = game.aliveOthers(p);
        // 血少的排前面
        for (int i = 0; i < others.size(); i++) {
            for (int j = i + 1; j < others.size(); j++) {
                if (others.get(j).hp < others.get(i).hp) {
                    Player t = others.get(i); others.set(i, others.get(j)); others.set(j, t);
                }
            }
        }

        // 可用牌（带非def技能，且满血过滤回血；极寒冻住/雪人不能攻击的牌跳过）
        List<Integer> usable = computeUsable(p);
        if (usable.isEmpty()) {
            // 过滤后没可用牌：再补一轮攻击牌重新挑
            refillAttacks(p);
            usable = computeUsable(p);
        }
        if (usable.isEmpty()) {
            // 手里只有防御牌：和玩家一样直接结束回合
            p.atkStreak = 0;
            host.log(p.name + "没牌可出，结束回合");
            host.post(new Runnable() { public void run() { nextTurn(); } }, 700);
            return;
        }

        // 分类
        List<Integer> atks = new ArrayList<Integer>(), ctrls = new ArrayList<Integer>(),
                equips = new ArrayList<Integer>(), funcs = new ArrayList<Integer>(), heals = new ArrayList<Integer>();
        for (int i : usable) {
            CardDef c = p.hand.get(i);
            boolean a=false,ct=false,eq=false,fn=false,he=false;
            boolean tz = crazyChaos() && chaosAttackCard(c.id);
            // 极寒：冻成冰的茶饮按攻击牌看待，不再当回血/功能牌
            boolean frozenTea = game.mode == 1 && isFrozenTea(c);
            for (Skill s : c.skills) {
                if (!skillUsable(p, s) || snowEquipBlocked(s)) continue;
                if (frozenTea) { a=true; continue; }
                if ("attack".equals(s.type) || tz || deskStoolAttackNow(c.id)) a=true;
                if ("control".equals(s.type) && !deskStoolAttackNow(c.id)) ct=true;
                if ("equip".equals(s.type)) eq=true;
                if ("func".equals(s.type)) fn=true;
                if (s.heal>0) he=true;
            }
            if (a) atks.add(i);
            if (ct) ctrls.add(i);
            if (eq) equips.add(i);
            if (fn) funcs.add(i);
            if (he) heals.add(i);
        }

        // 河流战争：先把弓/发射器架上，再挑能过河的牌；会掉水的攻击牌留到最后才出
        List<Integer> riverSinkAtks = null;
        int riverMountIdx = -1;
        if (game.mode == 6) {
            if (!riverLauncher(p)) {
                for (int i : usable) {
                    CardDef c = p.hand.get(i);
                    if (c != null && ("mugong".equals(c.id) || "fasheqi".equals(c.id))) { riverMountIdx = i; break; }
                }
            }
            List<Integer> pass = new ArrayList<Integer>();
            List<Integer> sink = new ArrayList<Integer>();
            for (int i : atks) {
                CardDef c = p.hand.get(i);
                if (c != null && (isRiverWhale(c) || CardLibrary.isRanged(c) || riverLauncher(p))) pass.add(i);
                else sink.add(i);
            }
            atks = pass;
            riverSinkAtks = sink;
        }

        int chosenIdx = -1, si = -1;
        int minHp = others.isEmpty() ? 10 : others.get(0).hp;
        // 极寒：手里第一张扫雪工具（还没装备过时优先装备它）
        int snowIdx = -1;
        if (game.mode == 1) {
            for (int i : atks) {
                CardDef c = p.hand.get(i);
                if (c != null && !c.disguised && isSnowTool(c.id)) { snowIdx = i; break; }
            }
        }
        if (game.mode == 6 && riverMountIdx >= 0) {
            // 手里有弓/发射器又没架上：先架上，让近战牌能过河
            chosenIdx = riverMountIdx;
            si = RIVER_MOUNT;
        }
        // 大会议室：该擦桌子就擦，别等着被老师扣血
        if (game.mode == 8 && p.wipedRound != Math.max(1, game.fieldRound)) {
            boolean mustWipe = Math.max(1, game.fieldRound) % 4 == 0;
            for (int i : usable) {
                CardDef c = p.hand.get(i);
                if (c == null || !"mabu".equals(c.id)) continue;
                if (mustWipe || game.rng.nextDouble() < 0.45) {
                    chosenIdx = i;
                    si = 0;
                    for (int k = 0; k < c.skills.length; k++) {
                        if (c.skills[k].wipeTable > 0) { si = k; break; }
                    }
                    break;
                }
            }
        }
        if (chosenIdx < 0 && aiLevel > 0) {
            aiChosenTarget = null;
            int[] smart = smartPick(p, others, atks, ctrls, equips, funcs, heals, usable);
            if (smart[0] >= 0) { chosenIdx = smart[0]; si = Math.max(0, smart[1]); }
        }
        if (chosenIdx < 0) {
        if (p.hp <= 3 && !heals.isEmpty() && p.hp < p.maxHp) {
            chosenIdx = heals.get(game.rng.nextInt(heals.size()));
            si = pickSkillIndex(p, p.hand.get(chosenIdx), "heal");
        } else if (p.hp <= 5 && !equips.isEmpty() && p.equips.size() < 3) {
            chosenIdx = equips.get(game.rng.nextInt(equips.size()));
            si = pickSkillIndex(p, p.hand.get(chosenIdx), "equip");
        } else if (game.mode == 1 && !hasSnowTool(p) && snowIdx >= 0) {
            // 极寒：先装备一个扫雪工具保暖，之后其它扫雪工具拿来打人/防御
            chosenIdx = snowIdx;
            int ci = equipSkillIndex(p.hand.get(snowIdx), "shovelChanche");
            si = ci >= 0 ? ci : pickSkillIndex(p, p.hand.get(snowIdx), "attack");
        } else if (!others.isEmpty() && minHp <= 3 && !atks.isEmpty()) {
            chosenIdx = bestAttack(p, atks, minHp);
            si = pickSkillIndex(p, p.hand.get(chosenIdx), "attack");
        } else if (!atks.isEmpty() && game.rng.nextDouble() < 0.8) {
            chosenIdx = bestAttack(p, atks, minHp);
            si = pickSkillIndex(p, p.hand.get(chosenIdx), "attack");
        } else if (!equips.isEmpty() && p.equips.size() < 3) {
            chosenIdx = equips.get(game.rng.nextInt(equips.size()));
            si = pickSkillIndex(p, p.hand.get(chosenIdx), "equip");
        } else if (!funcs.isEmpty() && game.rng.nextDouble() < 0.5) {
            chosenIdx = funcs.get(game.rng.nextInt(funcs.size()));
            si = pickSkillIndex(p, p.hand.get(chosenIdx), "func");
        } else if (!ctrls.isEmpty() && game.rng.nextDouble() < 0.5) {
            chosenIdx = ctrls.get(game.rng.nextInt(ctrls.size()));
            si = pickSkillIndex(p, p.hand.get(chosenIdx), "control");
        } else {
            List<Integer> pool = (riverSinkAtks != null && !riverSinkAtks.isEmpty()) ? riverSinkAtks : usable;
            chosenIdx = pool.get(game.rng.nextInt(pool.size()));
            for (Skill s : p.hand.get(chosenIdx).skills) {
                if ("def".equals(s.type) || skillModeBlocked(s)) continue;
                si = java.util.Arrays.asList(p.hand.get(chosenIdx).skills).indexOf(s);
                break;
            }
        }

            if (si < 0) si = 0;
        }

        final CardDef card = p.hand.remove(chosenIdx);
        if (si == RIVER_MOUNT && isRiverLauncherCard(card)) {
            p.notePlayed(card);
            game.busy = true;
            host.showPlay(p, card, false);
            mountRiverLauncher(p, card);
            host.log(p.name + "把【" + card.name + "】架在了河岸边，近战牌可以顺着它打出去");
            host.render();
            afterPlay(p);
            return;
        }
        final Skill skill = card.skills[si];
        p.notePlayed(card);
        if (card.disguised) { handleDisguise(p, card); return; }
        // 彻底疯狂：铁架子/桌凳 3 物理、垫子 2 魔法，当攻击牌打；狂轰乱炸简单/普通非疯狂桌凳同理
        if ((crazyChaos() && chaosAttackCard(card.id)) || deskStoolAttackNow(card.id)) {
            host.showPlay(p, card, false);
            Player tgt = pickAiTarget(p, others);
            if (tgt == null) { afterPlay(p); return; }
            resolveAttack(p, tgt, card, chaosAttack(card.id), new Callback() { public void done() { afterPlay(p); } });
            return;
        }
        // 小苏打诅咒：和真人同一套规则，被诅咒者主动打出的任何牌（含防御牌）都被滑飞，手里有拖布或抹布可挡一次
        if (p.curseSlideLeft > 0) {
            if (takeSlideBlocker(p) != null) {
                host.log("小苏打被挡下来了，这张牌没有被滑飞！");
            } else {
                host.showPlay(p, card, false);
                host.slideAway(p, card);
                game.addDiscard(card);
                host.log(p.name + "出的【" + card.name + "】被小苏打滑飞了！");
                afterPlay(p);
                return;
            }
        }
        host.showPlay(p, card, false);
        host.log(p.name + "打出【" + card.name + "】");

        // 河流战争：还没上过岛的 AI 会优先骑鲸博鱼过河（上过岛就照常喷水）
        if (game.mode == 6 && "jingboyu".equals(card.id) && p.riverMates.isEmpty()) {
            host.sfx("dolphin");
            game.addDiscard(card);
            Player isl = pickAiTarget(p, others);
            if (isl == null) { afterPlay(p); return; }
            riverRideAcross(p, card, isl);
            return;
        }
        // 河流战争：钓竿尺系列改钓鱼摸牌（和真人同一套规则）
        if (game.mode == 6 && isRiverFishingRod(card)) {
            riverFish(p, card);
            game.addDiscard(card);
            host.render();
            afterPlay(p);
            return;
        }
        // 河流战争：扔不过河的牌直接掉水里
        if (game.mode == 6) {
            if (riverSinks(card, skill, p)) {
                game.addDiscard(card);
                host.cardSunk(p, card);
                host.log(riverSinkText(p, card));
                afterPlay(p);
                return;
            }
        }

        // 极寒：冻成冰的茶饮按 2 物理攻击牌打（不回血、不防御）
        if (game.mode == 1 && isFrozenTea(card)) {
            Player tgt = aiTargetOr(p, others);
            if (tgt == null) { afterPlay(p); return; }
            resolveAttack(p, tgt, card, frozenTeaAttack(card), new Callback() { public void done() { afterPlay(p); } });
            return;
        }

        if ("attack".equals(skill.type)) {
            // 极寒：铲车滑飞，不造成伤害
            if (game.mode == 1 && "chanche".equals(card.id)) {
                host.slideAway(p, card);
                game.addDiscard(card);
                host.log(p.name + "的铲车在冰面上直接滑飞，没有造成伤害");
                afterPlay(p);
                return;
            }
            // 极寒：铲车（红星那张）冰面打滑，随机撞死一个活着的人（含出牌人自己）
            if (game.mode == 1 && "chanchehong".equals(card.id)) {
                game.addDiscard(card);
                host.sfx("chanche_red");
                slipCrash(p, false);
                afterPlay(p);
                return;
            }
            // 极寒：扫雪工具先装备一个保暖；已经装备过就直接拿来打人
            if (game.mode == 1 && isSnowTool(card.id) && !hasSnowTool(p)) {
                int ei = equipSkillIndex(card, "shovelChanche");
                if (ei >= 0) {
                    applyEquip(p, card, card.skills[ei]);
                } else {
                    p.equips.add(card);
                    host.log(p.name + "把" + card.name + "装备在战场扫雪");
                }
                afterPlay(p);
                return;
            }
            Player tgt = aiTargetOr(p, others);
            if (tgt == null) { afterPlay(p); return; }
            if (riverIslandMisses(p, card, skill, tgt)) { sinkOffIsland(p, card); return; }
            final Player ft = tgt;
            resolveAttack(p, ft, card, skill, new Callback() { public void done() { afterPlay(p); } });
        } else if ("control".equals(skill.type)) {
            Player t = aiTargetOr(p, others);
            if (t == null) { afterPlay(p); return; }
            final Player fc = t;
            resolveControl(p, fc, card, skill, new Callback() { public void done() { afterPlay(p); } });
        } else if ("equip".equals(skill.type)) {
            applyEquip(p, card, skill);
            host.post(new Runnable() { public void run() { afterPlay(p); } }, 800);
        } else if ("func".equals(skill.type)) {
            resolveFunc(p, skill, card, new Callback() { public void done() { afterPlay(p); } });
        }
    }

    // ===== 河流战争（mode 6）=====

    /** 河流战争：「架在岸边」这个按钮用的专用出牌索引（不是卡牌技能） */
    public static final int RIVER_MOUNT = -1;
    /** 河流战争：鲸博鱼「骑着过河」的专用出牌索引 */
    public static final int RIVER_RIDE = -2;
    /** 河流战争：哭泣的鲸鱼「掉水里撞人」的专用出牌索引 */
    public static final int RIVER_CRY = -3;
    /** 河流战争：韩家1.2屁「飞到别人岛上」的专用出牌索引 */
    public static final int RIVER_FLY = -4;

    /** 河流战争：这张牌是不是能架在岸边的弓/发射器 */
    public boolean isRiverLauncherCard(CardDef c) {
        return c != null && ("mugong".equals(c.id) || "fasheqi".equals(c.id));
    }

    /** 河流战争：钓竿尺系列（河里不偷牌，改成钓鱼摸牌） */
    public boolean isRiverFishingRod(CardDef c) {
        if (c == null) return false;
        return "diaoganchi".equals(c.id) || "suliaodiaoganchi".equals(c.id)
                || "kaiyudiaoganchi".equals(c.id) || "diaopingchi".equals(c.id)
                || "bingdudiaoganchi".equals(c.id);
    }

    /** 河流战争：钓鱼——摸牌；钓瓶尺一竿三张，但收竿太猛自己被控一回合 */
    private void riverFish(Player p, CardDef card) {
        if ("diaopingchi".equals(card.id)) {
            game.drawCards(p, 3);
            host.log(p.name + "把【" + card.name + "】甩进河里，一竿钓上 3 张牌！收竿太猛，自己被控一回合");
            p.controlled = true; p.coldControl = false;
            p.ctrlStacks += 1; p.controlSkipped = false;
        } else {
            game.drawCards(p, 1);
            host.log(p.name + "把【" + card.name + "】甩进河里钓鱼，摸到 1 张牌");
        }
    }

    /** 河流战争：解除一个人的同岛关系（对方那侧也一并删掉） */
    private void removeRiverMates(Player p) {
        if (p == null || p.riverMates == null) return;
        for (Player m : new ArrayList<Player>(p.riverMates)) {
            if (m != null) m.riverMates.remove(p);
        }
        p.riverMates.clear();
    }

    /** 河流战争：两人同岛（互打都不掉水） */
    private void addRiverMate(Player a, Player b) {
        if (a == null || b == null || a == b) return;
        if (!a.riverMates.contains(b)) a.riverMates.add(b);
        if (!b.riverMates.contains(a)) b.riverMates.add(a);
    }

    /** 河流战争：骑【鲸博鱼】游到某人的岛上，自己被控一回合；之后两人互相打都不掉水 */
    private void riverRideAcross(Player p, CardDef card, Player target) {
        if (p == null || card == null || target == null) return;
        addRiverMate(p, target);
        p.riverRiding = true;
        p.controlled = true; p.coldControl = false;
        p.ctrlStacks += 1; p.controlSkipped = false;
        host.log(p.name + "骑上【" + card.name + "】游到了" + target.name + "的岛上，骑在鲸鱼上腾不出手，这一回合出不了牌");
        host.log("从下回合起，" + p.name + "隔水打" + target.name + "不掉水；打别人照样会把牌扔进水里");
        host.render();
        afterPlay(p);
    }

    /** 河流战争：生气的鲸博鱼——骑着过河，但过完它翻脸：把人喷飞控 2 回合，落地再摔 2 血（不可防、可致死） */
    private void riverRideAngryWhale(final Player p, final CardDef card, final Player target) {
        if (p == null || card == null || target == null) return;
        addRiverMate(p, target);
        p.riverRiding = false;
        p.riverThrown = false;
        p.controlled = true;
        p.coldControl = false;
        p.controlSkipped = false;
        p.ctrlStacks = Math.max(p.ctrlStacks + 2, 2);
        if (p.isRemote) sendControlTo(p, 2, false);
        host.sfx("dolphin");
        host.log(p.name + "骑着【" + card.name + "】过了河，可它突然生气，把" + p.name + "喷飞到半空——被控 2 回合！");
        host.log("从下回合起，" + p.name + "隔水打" + target.name + "不掉水；打别人照样会把牌扔进水里");
        host.log("（被控结束后会从半空摔下来，直接扣 2 血，防不住）");
        p.hp = Math.max(0, p.hp - (2));
        host.floatDamage(p, 2);
        host.sfx("hit");
        if (p.hp <= 0) {
            p.hp = 0; p.dead = true;
            p.deathKind = "self"; p.deathBy = null; p.deathWeapon = card.name;
            host.log(p.name + "摔下来摔得不轻，直接摔倒了");
        }
        host.render();
        afterPlay(p);
    }

    /** 河流战争：韩家1.2屁——自己摔 2 血，飞到别人岛上，之后跟那人同岛互打不掉水 */
    private void riverFlyAcross(Player p, CardDef card, Player target) {
        if (p == null || card == null || target == null) return;
        addRiverMate(p, target);
        p.riverRiding = false;
        p.riverThrown = false;
        p.hp = Math.max(0, p.hp - (2));
        host.floatDamage(p, 2);
        host.log(p.name + "的【" + card.name + "】一屁把自己崩到了" + target.name + "的岛上，摔掉 2 点血");
        host.log("从下回合起，" + p.name + "和" + target.name + "同岛，互打都不掉水；打别人照样会把牌扔进水里");
        if (p.hp <= 0) {
            p.hp = 0; p.dead = true;
            p.deathKind = "self"; p.deathBy = null; p.deathWeapon = null;
            host.log(p.name + "摔得太狠，直接摔倒了");
        }
        host.render();
        afterPlay(p);
    }

    /** 河流战争：哭泣的鲸鱼——自己掉水里扣 2 血、被控一回合，它随机撞一个人 2 点真伤 */
    private void riverCryWhale(final Player p, final CardDef card) {
        if (p == null || card == null) return;
        p.hp = Math.max(0, p.hp - (2));
        host.floatDamage(p, 2);
        host.log(p.name + "的【" + card.name + "】一哭就翻了，自己掉进水里磕掉 2 点血");
        if (p.hp <= 0) {
            p.hp = 0; p.dead = true;
            p.deathKind = "self"; p.deathBy = null; p.deathWeapon = card.name;
            host.log(p.name + "被自己的【" + card.name + "】带进水里淹倒了");
        }
        p.controlled = true; p.coldControl = false;
        p.ctrlStacks += 1; p.controlSkipped = false;
        List<Player> pool = new ArrayList<Player>();
        for (Player v : game.players) if (v != p && !v.dead && v.hp > 0) pool.add(v);
        if (pool.isEmpty()) {
            host.render();
            afterPlay(p);
            return;
        }
        final Player victim = pool.get(game.rng.nextInt(pool.size()));
        host.log("【" + card.name + "】乱撞，一头撞上了" + victim.name + "，2 点真伤挡不住");
        host.render();
        host.post(new Runnable() { public void run() {
            applyDamage(victim, p, 2, "true", false, new Callback() { public void done() {
                host.render();
                checkWin();
                afterPlay(p);
            }});
        } }, 500);
    }

    private boolean whaleRaging;

    /** 河流战争：骑在鲸博鱼背上挨打——它生气把骑手摔下来（再控一回合、摔 2 血），然后喷水呲打它的人 2 物理 */
    private void whaleRage(final Player rider, final Player attacker) {
        if (rider == null || attacker == null || whaleRaging) return;
        whaleRaging = true;
        try {
            rider.riverRiding = false;
            rider.riverThrown = true;
            removeRiverMates(rider);   // 被甩下来＝没到他岛上：同岛关系作废，双方都回到各自岛上
            host.log("【鲸博鱼】被打了，一生气把" + rider.name + "从背上摔了下去");
            rider.controlled = true; rider.coldControl = false;
            rider.ctrlStacks += 1; rider.controlSkipped = false;
            rider.hp = Math.max(0, rider.hp - (2));
            host.floatDamage(rider, 2);
            host.log(rider.name + "摔进水里磕掉 2 点血，还被甩得这一回合出不了牌");
            if (rider.hp <= 0) { rider.hp = 0; rider.dead = true; rider.deathKind = "self"; rider.deathBy = null; rider.deathWeapon = "鲸博鱼"; host.log(rider.name + "被鲸博鱼摔晕了"); }
            String who = (game.players.size() > 0 && attacker == game.players.get(0)) ? "你" : attacker.name;
            host.log("鲸博鱼喷水呲" + who);
            applyDamage(attacker, rider, 2, "phys", false, new Callback() { public void done() { checkWin(); } });
        } finally {
            whaleRaging = false;
        }
    }

    /** 河流战争：骑上岛之后，打别人＝隔着水扔，牌掉水里 */
    private boolean riverIslandMisses(Player p, CardDef card, Skill skill, Player target) {
        if (game.mode != 6 || p == null || card == null || skill == null) return false;
        if (p.riverMates.isEmpty()) return false;
        if (!"attack".equals(skill.type)) return false;
        if (isRiverWhale(card)) return false;
        if (CardLibrary.isRanged(card) || isRiverLauncherCard(card) || riverLauncher(p)) return false;
        if (skill.aoe >= 2) return false;
        return target == null || !p.riverMates.contains(target);
    }

    private void sinkOffIsland(Player p, CardDef card) {
        game.addDiscard(card);
        host.cardSunk(p, card);
        String who = (p != null && !p.riverMates.isEmpty()) ? p.riverMates.get(0).name : "岛上的人";
        host.log(p.name + "的【" + card.name + "】没冲着" + who + "去，隔着水够不着，掉进水里了");
        afterPlay(p);
    }

    /** 河流战争：鲸博鱼 / 哭泣的鲸鱼——它们本来就在河里，不管骑不骑着过河，自己的技能都不掉水 */
    private boolean isRiverWhale(CardDef c) {
        return c != null && ("jingboyu".equals(c.id) || "kuqidejingyu".equals(c.id)
                || "shengqidejingboyu".equals(c.id));
    }

    /** 河流战争：场上有没有架好的弓/发射器 */
    public boolean riverLauncher(Player p) {
        return hasEquipId(p, "mugong") || hasEquipId(p, "fasheqi");
    }

    /** 河流战争：把弓/发射器架到岸边（只装备，不造成伤害） */
    private void mountRiverLauncher(Player p, CardDef card) {
        if (p == null || card == null) return;
        p.equips.add(card);
    }

    /** 河流战争：隔着河也能用的控制牌（遥控器、广播、物理老师的小棍） */
    private boolean isRiverControlUsable(CardDef c) {
        if (c == null) return false;
        return "remote".equals(c.id) || "guangbo".equals(c.id) || "wuli_xiaogun".equals(c.id);
    }

    /** 河流战争：这张牌出了会不会白扔（掉水里＝进弃牌堆） */
    private boolean riverSinks(CardDef card, Skill skill, Player p) {
        if (game.mode != 6 || card == null || skill == null) return false;
        if (isRiverWhale(card)) return false;                 // 鲸博鱼/哭泣的鲸鱼本来就在河里，喷水、泪水、喷气都照常
        if (CardLibrary.isRanged(card)) return false;                        // 远程牌照常过河
        if (isRiverLauncherCard(card)) return false;          // 弓/发射器自己就能打，不架也能造成伤害
        if (isRiverFishingRod(card)) return false;            // 钓竿尺在河里改钓鱼，不会掉水
        if ("attack".equals(skill.type)) {
            if (p != null && !p.riverMates.isEmpty()) return false;    // 跟人同岛：改在选目标时判
            return !riverLauncher(p);                                  // 近战牌：没弓/发射器就扔不过河
        }
        if ("control".equals(skill.type)) return !isRiverControlUsable(card);   // 遥控器/广播/物理老师的小棍能控
        if (skill.copySkill > 0) return true;                 // U盘/机械硬盘/固态硬盘用不了
        if (skill.stealCard || skill.stealSelect) return true; // 钓竿尺系列偷不了牌
        return false;
    }

    private String riverSinkText(Player p, CardDef card) {
        if (card.skills != null) {
            for (Skill s : card.skills) {
                if ("control".equals(s.type) && !isRiverControlUsable(card))
                    return p.name + "的【" + card.name + "】距离太远够不到，掉进水里了";
            }
        }
        return p.name + "的【" + card.name + "】掉进水里了";
    }

    /** 该玩家是否正被肥波全员集火 */
    public boolean isHated(Player p) {
        return globalHateTurns > 0 && globalHateTarget == p && p != null && !p.dead;
    }
    /** 剩余集火回合数 */
    public int hateTurnsLeft() { return globalHateTurns; }

    /** 出牌时被强制集火的目标（无可强制返回 null） */
    public Player forcedTargetFor(Player self) { return forcedHateTarget(self); }

    private Player qinPlayer() {
        for (Player p : game.players) if ("qin".equals(p.team)) return p;
        return null;
    }

    /** 大秦匈奴阵亡：休整 3 回合后满血复活回归（无限复活） */
    private void reviveHungnu(Player p) {
        p.hungnuPhase = 1;
        p.retreated = true;
        p.hungnuPhaseTurns++;
        if (p.hungnuPhaseTurns >= 3) {
            p.hungnuPhase = 0;
            p.retreated = false;
            p.hungnuPhaseTurns = 0;
            p.hp = p.maxHp;
            p.dead = false;
            host.log("匈奴休整完毕，满血复活回归战场！");
        } else {
            host.log("匈奴阵亡休整中，还需 " + (3 - p.hungnuPhaseTurns) + " 回合复活");
        }
    }

    /** 大秦：开局三回合后秦始皇随机抓一名非匈奴玩家修长城（控 1 回合）；修完秦军 +5 物理防御；长城被打爆再抓一人 */
    private void qinWallTurn(Player p) {
        if (game.mode != 5) return;
        Player qin = qinPlayer();
        if (qin == null || qin.dead || qin.hp <= 0) return;
        qinTurnCount++;
        if (wallBuilt && qin.physBlock <= 0) {
            wallBuilt = false;
            host.log("长城被打爆了！" + qin.name + "要再抓一个人来修长城");
        }
        if (wallWorker != null && (wallWorker.dead || wallWorker.hp <= 0)) wallWorker = null;
        if (wallWorker != null) return;
        boolean due = !wallBuilt && (qinTurnCount >= 3 || everBuilt);
        if (!due) return;
        List<Player> cands = new ArrayList<Player>();
        for (Player o : game.players) {
            if (o == qin || o.dead || o.hp <= 0) continue;
            if (o.hungnu) continue;   // 匈奴不被抓
            if (o.revivedKing) continue;   // 复活过的人（陈胜吴广→霸王）秦军抓不动
            cands.add(o);
        }
        if (cands.isEmpty()) return;
        Player w = cands.get(game.rng.nextInt(cands.size()));
        w.controlled = true;
        w.ctrlStacks = 1;
        w.controlSkipped = false;
        w.coldControl = false;
        wallWorker = w;
        everBuilt = true;
        host.log(qin.name + "抓" + w.name + "去修长城，被控1回合！");
    }

    /** 大秦：所有单位各行动一次算 1 回合；到第 12 回合秦始皇病死，秦军换秦二世（攻击×2、防御-1） */
    void qinErShiTick() {   // 包内可见，便于单测
        if (game.mode != 5 || qinErShiStarted) return;
        int idx = game.turnIdx;
        if (qinRoundActor < 0) qinRoundNo = 1;
        else if (idx <= qinRoundActor) qinRoundNo++;
        qinRoundActor = idx;
        if (qinRoundNo < 12) return;
        Player qin = qinPlayer();
        if (qin == null || qin.dead || qin.hp <= 0) return;
        qinErShiStarted = true;
        qin.name = "秦二世";
        qin.dmgX2 = true;
        qin.physBlock = Math.max(0, qin.physBlock - 1);
        host.log("秦始皇嘎嘣一声病死了！秦军进入秦二世时期：攻击×2，防御-1");
    }

    /** 大秦状态存盘：修长城/楚汉/秦二世进度，随残局一起落盘 */
    public String saveQin5() {
        try {
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("wallIdx", wallWorker == null ? -1 : game.players.indexOf(wallWorker));
            o.put("wallBuilt", wallBuilt);
            o.put("everBuilt", everBuilt);
            o.put("qinTurnCount", qinTurnCount);
            o.put("chuHan", chuHanStarted);
            o.put("erShi", qinErShiStarted);
            o.put("roundNo", qinRoundNo);
            o.put("roundActor", qinRoundActor);
            return o.toString();
        } catch (Throwable t) { return null; }
    }

    private void loadQin5() {
        if (game == null || game.qin5 == null || game.qin5.length() == 0) return;
        try {
            org.json.JSONObject o = new org.json.JSONObject(game.qin5);
            int idx = o.optInt("wallIdx", -1);
            wallWorker = (idx >= 0 && idx < game.players.size()) ? game.players.get(idx) : null;
            wallBuilt = o.optBoolean("wallBuilt", false);
            everBuilt = o.optBoolean("everBuilt", false);
            qinTurnCount = o.optInt("qinTurnCount", 0);
            chuHanStarted = o.optBoolean("chuHan", false);
            qinErShiStarted = o.optBoolean("erShi", false);
            qinRoundNo = o.optInt("roundNo", 0);
            qinRoundActor = o.optInt("roundActor", -1);
        } catch (Throwable ignored) {}
    }

    /** 秦军是否还活着（大秦：死了队伍就解散） */
    public boolean qinAliveNow() { return qinTeamAlive(); }

    /** 当前能打到的人（去掉自己、出局的、规则不允许的） */
    private List<Player> validTargetsFor(Player self) {
        List<Player> out = new ArrayList<Player>();
        for (Player o : game.players) {
            if (o == self || o.dead || o.hp <= 0) continue;
            if (validTargetFor(self, o)) out.add(o);
        }
        return out;
    }

    private boolean qinTeamAlive() {
        for (Player p : game.players) {
            if ("qin".equals(p.team) && !p.dead && p.hp > 0) return true;
        }
        return false;
    }

    /** 大秦·楚汉：秦军未死时，玩家/农民军各有一次满血复活机会 */
    private boolean canKingRevive(Player p) {
        if (game.mode != 5 || online) return false;
        if (p == null || p.hungnu || p.xiangyu) return false;
        if (p.revivedKing) return false;
        if (!p.peasant && p.isAI) return false;   // 只有玩家本人和农民军有这次机会
        if (chuHanStarted) return false;          // 已经进入楚汉，机会作废
        return true;
    }

    /** 复活：满血、血上限×2、永久防御+1、伤害×2，并且从此不会被抓去修长城 */
    private void reviveKing(Player p) {
        p.dead = false;
        p.deathBy = null;
        p.deathWeapon = null;
        p.revivedKing = true;
        p.deathKind = null;
        p.maxHp *= 2;
        p.hp = p.maxHp;
        p.permPhysBlock += 1;
        p.dmgX2 = true;
        host.log(p.name + "倒下了又站了起来——复活！血上限×2（" + p.maxHp + "），永久防御+1，伤害×2，秦军再也抓不动他修长城");
    }

    /** 秦军死亡：陈胜吴广的时代结束，农民军变项羽，玩家转为防守方（复活期的加成被顶替） */
    private void switchToChuHan() {
        chuHanStarted = true;
        // 长城没人守了：清掉工地状态，并把当时被抓的劳工放回来
        wallBuilt = false;
        if (wallWorker != null) {
            if (wallWorker.controlled && !wallWorker.hungnu) {
                wallWorker.controlled = false;
                wallWorker.ctrlStacks = 0;
                wallWorker.controlSkipped = false;
                wallWorker = null;
            }
            wallWorker = null;
        }
        host.log("秦军倒了！陈胜吴广的时代结束，楚汉登场，各队解散各自为战");
        for (Player p : game.players) {
            if (p.hungnu || p.dead || p.hp <= 0) continue;
            if (p.peasant) {
                p.name = "项羽";
                p.xiangyu = true;
                p.dmgX2 = false;
                p.flatDmg = 3;
                p.permPhysBlock = 0;
                host.log("农民军改名项羽：伤害+3、没有防御加成；血被打到 3 点以下会乌江自刎");
            } else if (!p.isAI && "min".equals(p.team)) {
                p.dmgX2 = false;
                p.flatDmg = 0;
                p.permPhysBlock = 2;
                host.log("你转为刘邦一方：永久防御+2，没有攻击加成");
            }
        }
    }

    /** 大秦模式目标合法性：队友不可互攻；匈奴只打秦军；撤退中的匈奴不可被选；秦军存活前期先集火秦军 */
    public boolean validTargetFor(Player self, Player t) {
        if (t == null || t.dead || t.hp <= 0 || t == self) return false;
        // 四不像嘲讽：下次出牌只能打那个人
        if (self.tauntBy != null && self.tauntBy.hp > 0) return t == self.tauntBy;
        // 五中红蓝校服：伪装期间别人打不到他；他自己谁都能打
        if (self.spyLeft > 0) return true;
        if (t.spyLeft > 0) return false;
        // 三国：前 5 回合蜀吴同盟，彼此不能指定；八王之乱前 3 回合诸侯之间也不能互砍
        if (game.mode == 7) {
            if (sgAllyLock() && sgAllied(self, t)) return false;
            if (game.bagongStarted && self.zhuhou && t.zhuhou
                    && Math.max(1, game.fieldRound) < game.bagongStartRound + 3) return false;
            // 同阵营是队友：魏打不了魏、蜀打不了蜀、吴打不了吴（八王之乱后队伍解散，不受这条限制）
            if (!game.bagongStarted && self.team != null && self.team.equals(t.team)) return false;
            return true;
        }
        if (game.mode != 5) return true;
        if (t.retreated) return false;
        boolean qinAlive = qinTeamAlive();
        // 秦军死后所有队伍解散：谁都能打谁（玩家、项羽、钢金甲、火烈鸟、匈奴都算敌对）
        if (!qinAlive) return true;
        // 匈奴前期只打秦军
        if (self.hungnu) return "qin".equals(t.team);
        if ("qin".equals(self.team)) return true;
        // 秦军活着时，队友之间不互殴
        if (self.team != null && self.team.equals(t.team)) return false;
        // 其他单位前期只能打秦军或匈奴
        return "qin".equals(t.team) || t.hungnu;
    }

    // ===== 三国模式 =====

    /** 三国：伤害×2 的时间轴——1~5 回合三营都×2；第 6 回合蜀吴；7~10 回合蜀；11 回合起没有 */
    private boolean sgDmgX2(Player p) {
        if (p != null && p.jin) return true;   // 八王之乱：晋伤害常驻×2
        int r = Math.max(1, game.fieldRound);
        if (r <= 5) return true;
        if (r == 6) return "shu".equals(p.team) || "wu".equals(p.team);
        if (r <= 10) return "shu".equals(p.team);
        return false;
    }

    /** 三国：蜀吴是不是盟友关系 */
    private boolean sgAllied(Player a, Player b) {
        if (a == null || b == null) return false;
        boolean aShu = "shu".equals(a.team), aWu = "wu".equals(a.team);
        boolean bShu = "shu".equals(b.team), bWu = "wu".equals(b.team);
        return (aShu && bWu) || (aWu && bShu);
    }

    /** 三国：前 5 回合蜀吴同盟还在，双方不能互相指定 */
    public boolean sgAllyLock() {
        return game.mode == 7 && !game.bagongStarted && !sgAllianceBroken && Math.max(1, game.fieldRound) <= 5;
    }

    /**
     * 三国·八王之乱：一方统一后转「晋」，其余被灭的玩家以「诸侯」身份复活围攻晋。
     * 晋：血上限 +8、每回合回 1 血、伤害常驻×2；诸侯：血上限 +5（从 5 血起），前 3 回合诸侯之间不能互攻。
     */
    private void startBagong() {
        game.bagongStarted = true;
        game.bagongStartRound = Math.max(1, game.fieldRound);
        String jinTeam = null;
        for (Player p : game.players) {
            if (p.hp > 0 && !p.dead) { jinTeam = p.team; break; }
        }
        java.util.List<Player> zhu = new ArrayList<Player>();
        for (Player p : game.players) {
            if (jinTeam != null && jinTeam.equals(p.team)) {
                p.jin = true;
                p.zhuhou = false;
                p.team = "jin";
                p.maxHp = p.maxHp + 8;
                p.hp = p.maxHp;
            } else {
                p.jin = false;
                p.zhuhou = true;
                p.dead = false;
                p.maxHp = 10;         // 诸侯：血上限 +5
                p.hp = p.maxHp;
                p.controlled = false; p.ctrlStacks = 0; p.controlSkipped = false; p.ctrlBy = null;
                p.retreated = false;
                zhu.add(p);
            }
        }
        host.log("【八王之乱】" + sgTeamName(jinTeam) + "已统一天下，转为「晋」！其余 " + zhu.size() + " 人作为诸侯复活，围攻晋");
        host.log("晋：血上限+8、每回合回 1 血、伤害常驻×2；诸侯：血上限+5，前 3 回合诸侯之间不能互砍");
        for (Player p : zhu) p.hand.clear();
    }

    /** 三国：阵营回血（魏每回合+1；吴前 6 回合+1；满血不加），第 6 回合宣告同盟解除 */
    private void sanGuoTurnStart(Player p) {
        int r = Math.max(1, game.fieldRound);
        if (r >= 6 && !sgAllianceBroken) {
            sgAllianceBroken = true;
            host.log("第 6 回合：蜀吴同盟解除！从这一回合起，蜀军与吴军也能互相攻击");
        }
        boolean heal = p.jin || "wei".equals(p.team) || (!game.bagongStarted && "wu".equals(p.team) && r <= 6);
        if (!heal || p.hp >= p.maxHp) return;
        p.hp = Math.min(p.maxHp, p.hp + 1);
        host.log(p.name + "阵营加成：回血 +1（" + p.hp + "/" + p.maxHp + "）");
    }

    /** 三国：阵营中文名 */
    public static String sgTeamName(String team) {
        if ("shu".equals(team)) return "蜀军";
        if ("wei".equals(team)) return "魏军";
        if ("wu".equals(team)) return "吴军";
        if ("jin".equals(team)) return "晋";
        return "无人";
    }

    /** 供界面显示：当前是第几回合 */
    public int fieldRoundNow() { return Math.max(1, game.fieldRound); }

    /** 大炮肥波：全局集火目标（存活且不是自己时强制打他） */
    private Player forcedHateTarget(Player self) {
        if (globalHateTurns > 0 && globalHateTarget != null && !globalHateTarget.dead
                && globalHateTarget.hp > 0 && globalHateTarget != self) {
            return globalHateTarget;
        }
        return null;
    }

    private Player pickAiTarget(Player self, List<Player> others) {
        Player forced = forcedHateTarget(self);
        if (forced != null) return forced;
        if (others == null || others.isEmpty()) return null;
        // 大秦模式：先按分队/匈奴规则筛出合法目标
        List<Player> valid = new ArrayList<Player>();
        for (Player p : others) if (validTargetFor(self, p)) valid.add(p);
        if (valid.isEmpty()) return null;
        // 1) 有人被控（不能防御）就优先打他，优先挑被控里最残的
        Player ctl = null;
        for (Player p : valid) {
            if (p.controlled && !p.dead && p.hp > 0) {
                if (ctl == null || p.hp < ctl.hp) ctl = p;
            }
        }
        if (ctl != null) return ctl;
        // 2) 仇恨最高的人优先报仇（谁打过我先打谁）
        Player hated = null; int hateVal = 0;
        for (Player p : valid) {
            if (p.dead || p.hp <= 0) continue;
            Integer h = self.hate.get(p);
            int v = h == null ? 0 : h;
            if (v > hateVal) { hateVal = v; hated = p; }
        }
        if (hated != null && hateVal > 0) return hated;
        // 3) 无被控、无仇恨的自由选择：AI 优先在其他 AI 之间互打（保护真人不被开局集火），
        //    AI 全部出局时才打真人；同圈再按火力分散挑还没被打过的目标；残血可收割时仍 70% 优先收割
        Player weakest = valid.get(0);
        for (Player p : valid) if (p.hp < weakest.hp) weakest = p;
        if (weakest.hp <= 3 && game.rng.nextDouble() < 0.7) {
            markTargeted(weakest);
            return weakest;
        }
        List<Player> aiPool = new ArrayList<Player>();
        List<Player> humanPool = new ArrayList<Player>();
        for (Player p : valid) {
            if (p.dead || p.hp <= 0) continue;
            if (p.isAI) aiPool.add(p); else humanPool.add(p);
        }
        List<Player> base = aiPool.isEmpty() ? humanPool : aiPool;
        int minCount = Integer.MAX_VALUE;
        for (Player p : base) {
            int c = targetedThisRound.containsKey(p) ? targetedThisRound.get(p) : 0;
            if (c < minCount) minCount = c;
        }
        List<Player> pool = new ArrayList<Player>();
        for (Player p : base) {
            int c = targetedThisRound.containsKey(p) ? targetedThisRound.get(p) : 0;
            if (c == minCount) pool.add(p);
        }
        Player rnd = pool.get(game.rng.nextInt(pool.size()));
        markTargeted(rnd);
        return rnd;
    }

    /** 普通档 AI：优先用打分挑出的目标，失配再回退到老的目标逻辑 */
    private Player aiTargetOr(Player self, List<Player> others) {
        // 河流战争：跟人同岛就先打岛上的人（打别人牌会掉水）
        if (game.mode == 6 && !self.riverMates.isEmpty() && others != null) {
            for (Player mate : self.riverMates) {
                if (mate != null && others.contains(mate) && !mate.dead && mate.hp > 0 && validTargetFor(self, mate))
                    return mate;
            }
        }
        Player t = aiChosenTarget;
        if (t != null && !t.dead && t.hp > 0 && validTargetFor(self, t)) return t;
        return pickAiTarget(self, others);
    }

    /** 给某个伤害值挑目标：能斩杀 > 手牌/装备多 > 血少 */
    private Player bestTargetFor(Player self, List<Player> others, int dmg) {
        Player best = null;
        double bestScore = -1e9;
        for (Player t : others) {
            if (t == null || t.dead || t.hp <= 0) continue;
            if (!validTargetFor(self, t)) continue;
            double sc = (12 - Math.min(12, t.hp)) * 1.5;   // 血越少越优先
            sc += Math.min(10, t.hand.size()) * 1.1;        // 手牌多=威胁大
            sc += t.equips.size() * 2.5;
            if (t.hp <= 3) sc += 6;
            if (dmg >= t.hp) sc += 60;                      // 这一下能打死
            if (t.controlled) sc += 12;                     // 被控不能防
            if (sc > bestScore) { bestScore = sc; best = t; }
        }
        return best;
    }

    private boolean hasDefSkill(CardDef c) {
        if (c == null) return false;
        for (Skill s : c.skills) if ("def".equals(s.type)) return true;
        return false;
    }

    private int countDefCards(Player p) {
        int n = 0;
        for (CardDef c : p.hand) if (hasDefSkill(c)) n++;
        return n;
    }

    /**
     * 普通档 AI 出牌：每张能用的牌打一个分，取最高分。
     * 评分看的是「这一下能不能打死 / 对面威胁多大 / 自己缺不缺牌」，不再纯靠概率。
     */
    private int[] smartPick(Player p, List<Player> others,
                            List<Integer> atks, List<Integer> ctrls, List<Integer> equips,
                            List<Integer> funcs, List<Integer> heals, List<Integer> usable) {
        int bestIdx = -1, bestSi = -1;
        double bestScore = -1e9;
        Player bestTgt = null;
        for (int i : usable) {
            CardDef c = p.hand.get(i);
            if (c == null) continue;
            int si = -1;
            for (int k = 0; k < c.skills.length; k++) {
                Skill s = c.skills[k];
                if ("def".equals(s.type)) continue;
                if (!skillUsable(p, s) || snowEquipBlocked(s)) continue;
                si = k;
                break;
            }
            if (si < 0) continue;
            Skill s = c.skills[si];
            double score = 0;
            Player tgt = null;
            if ("attack".equals(s.type)) {
                int refHp = others.isEmpty() ? 5 : others.get(0).hp;
                int dmg = s.half ? Math.max(1, (int) Math.ceil(refHp / 2.0))
                                 : Math.max(1, s.val + p.bonusDmg);
                tgt = bestTargetFor(p, others, dmg);
                score += 8 + dmg * 2.5;
                if (tgt != null) {
                    if (dmg >= tgt.hp) score += 70;                 // 能斩杀
                    if (tgt.hp <= 3) score += 8;
                    score += Math.min(10, tgt.hand.size());
                    score += tgt.equips.size() * 3;
                }
                if (p.hp <= 3) score += 10;                          // 残血先手打死对面
                // 这张牌还兼着防御，又是自己最后一张防御牌、血不多：留着别打出去
                if (hasDefSkill(c) && countDefCards(p) <= 1 && p.hp <= 5) score -= 45;
            } else if ("control".equals(s.type)) {
                score += 18;
                if (p.hp <= 4) score += 12;                           // 残血拖回合
                tgt = bestTargetFor(p, others, 1);
                if (tgt != null) score += Math.min(8, tgt.hand.size() * 0.8);
            } else if ("equip".equals(s.type)) {
                score += p.equips.size() < 3 ? 14 : -25;
                if (p.hp <= 5) score += 15;
            } else if ("func".equals(s.type)) {
                score += 10;
                if (s.heal > 0) {
                    if (p.hp >= p.maxHp) score -= 60;                  // 满血不吃回血牌
                    else score += 12 + (p.maxHp - p.hp);
                }
                if (s.maxHpSet > 0) score += 16;
                if (s.draw > 0) score += 6;
            }
            score *= 0.85 + game.rng.nextDouble() * 0.3;               // ±15% 抖动，别每局一样
            if (score > bestScore) {
                bestScore = score;
                bestIdx = i;
                bestSi = si;
                bestTgt = tgt;
            }
        }
        if (bestIdx >= 0) aiChosenTarget = bestTgt;
        return new int[]{ bestIdx, bestSi };
    }

    private void markTargeted(Player p) {
        Integer c = targetedThisRound.get(p);
        targetedThisRound.put(p, c == null ? 1 : c + 1);
    }

    private int bestAttack(Player p, List<Integer> atks, int minEnemyHp) {
        int best = atks.get(0), bestDmg = -1;
        for (int i : atks) {
            int si = pickSkillIndex(p, p.hand.get(i), "attack");
            Skill s = p.hand.get(i).skills[si];
            int d = s.val;
            if (s.aoe > 0) d = 3;
            if (s.half) d = Math.max(1, (int) Math.ceil(minEnemyHp / 2.0));
            if (d > bestDmg) { bestDmg = d; best = i; }
        }
        return best;
    }

    /** 技能此刻能不能用：冰吨吨的「化解控制」只能在自己被控时动出来 */
    public static boolean skillUsable(Player p, Skill s) {
        if (s == null) return false;
        if (s.clearControl && (p == null || !p.controlled)) return false;
        return true;
    }

    /**
     * 技能在指定模式是否被模式专属规则屏蔽：非对应模式下，AI 不主动选、真人 UI 不弹按钮。
     * 覆盖：极寒专属追加（扫雪装备/铜线圈自滑倒）、三国锦囊专属技能、大会议室擦桌/给清洁道具。
     */
    static boolean skillModeBlocked(int mode, Skill s) {
        if (s == null) return true;
        // 扫雪装备（锹/扫帚/铲车挂战场扫雪）：仅极寒模式
        if ("shovelSnow3".equals(s.eq) || "shovelChanche".equals(s.eq)) return mode != 1;
        // 极寒专属追加技能（铜线圈脚下打滑自控等）
        if (s.coldOnly) return mode != 1;
        // 三国锦囊专属技能：仅三国模式
        if (s.sgNoDraw || s.sgBorrow || s.sgBurn || s.sgDraft || s.sgOath || s.sgNoWeiEarly) return mode != 7;
        // 大会议室专属：擦桌子 / 给清洁道具（抹布、马桶）
        if (s.wipeTable > 0 || s.giveCleaning) return mode != 8;
        return false;
    }

    private boolean skillModeBlocked(Skill s) { return skillModeBlocked(game.mode, s); }

    /** 扫雪装备（锹/扫帚挂战场扫雪）只能在极寒模式使用，其它模式不能装备到战场 */
    private boolean snowEquipBlocked(Skill s) { return skillModeBlocked(game.mode, s); }

    /** 供 UI 过滤：非对应模式下隐藏模式专属技能按钮 */
    public boolean skillModeBlockedSkill(Skill s) { return skillModeBlocked(game.mode, s); }

    /** 供 UI 过滤：擦桌子只在大会议室、而且本回合还没擦过时才给按钮 */
    public boolean wipeBlockedSkill(Player p, Skill s) {
        if (s == null || s.wipeTable <= 0) return false;
        if (game.mode != 8) return true;
        return p != null && p.wipedRound == Math.max(1, game.fieldRound);
    }

    private int pickSkillIndex(Player p, CardDef card, String want) {
        for (int i = 0; i < card.skills.length; i++) {
            Skill s = card.skills[i];
            if (!skillUsable(p, s) || skillModeBlocked(s)) continue;
            if ("heal".equals(want)) { if (s.heal > 0) return i; }
            else if (want.equals(s.type)) return i;
        }
        return 0;
    }

    // ===== 攻击结算 =====
    public void resolveAttack(final Player attacker, final Player defenderIn,
                              final CardDef atkCard, final Skill skillIn, final Callback cb) {
        currentPlayCard = atkCard;
        pendingKillMagic = false;   // 新的一次攻击：先清掉上一次可能残留的「听死」标记
        noteRound(atkCard);
        maybeSlip(attacker);
        // 五中红蓝校服：伪装期间别人打不到他
        if (defenderIn != null && defenderIn != attacker && defenderIn.spyLeft > 0) {
            host.log(defenderIn.name + "穿着校服混在敌方里，" + attacker.name + "扑了个空");
            game.addDiscard(atkCard);
            host.post(wrap(cb), 600); return;
        }
        // 大炮肥波：全员强制集火全局目标
        Player forced = forcedHateTarget(attacker);
        final Player defender = forced != null ? forced : defenderIn;
        pendingWeapon = atkCard == null ? null : atkCard.name;
        pendingShovel = skillIn != null && skillIn.shovel;
        if (forced != null) host.log("肥波集火：所有人强制攻击" + defender.name + "！");
        int dmg = skillIn.val;
        final String ele = skillIn.ele == null ? "phys" : skillIn.ele;
        if (skillIn.half) dmg = Math.max(1, (int) Math.floor(defender.hp / 2.0));
        dmg += attacker.bonusDmg + attacker.ammo;
        attacker.ammo = 0;
        // 自制模式：全场攻击加成（可以是负的，最低 0）
        if (game.mode == 9 && game.customDmgBonus != 0 && dmg > 0) {
            dmg = Math.max(0, dmg + game.customDmgBonus);
        }
        // 三国：阵营伤害×2（同一来源只乘一次）
        if (game.mode == 7 && sgDmgX2(attacker)) dmg *= 2;
        // 大秦·楚汉：复活期伤害×2、项羽固定 +3
        if (game.mode == 5) {
            if (attacker.dmgX2) dmg *= 2;
            dmg += attacker.flatDmg;
        }
        // 田瑞的帽子：其他模式也伤害×2
        if (attacker.dmgX2 && game.mode != 5) dmg *= 2;
        // 娃娃鱼：被缠住的人伤害 +N
        if (attacker.weakDmgUp > 0) dmg += attacker.weakDmgUp;
        // #12 软尺：累计受伤越多，加伤越高（加伤 = 累计受伤 ÷ 2）
        if (attacker.softRulerArmed) dmg += attacker.totalTakenDmg / 2;
        // 四楼大会议室：第 10 回合起会议室闷热，所有人攻击力 -1（同一张牌只扣一次）
        if (game.mode == 8 && game.fieldRound >= 10 && dmg > 0 && !heatCutThisPlay) {
            heatCutThisPlay = true;
            dmg = Math.max(0, dmg - 1);
            host.log("【闷热】会议室里闷得人发慌，这一下少打 1 点");
        }
        final int finalDmg = dmg;

        // 四楼大会议室：老师不定时查岗——动手有 25% 被当场发现，这次攻击作废、人被留下控一回合
        if (game.mode == 8 && defender != null && defender != attacker && "attack".equals(skillIn.type)
                && finalDmg > 0) {
            if (game.rng.nextInt(100) < 25) {
                game.addDiscard(atkCard);
                host.log("老师突然推门进来，正好撞见" + attacker.name + "动手——这次攻击作废，人还被留下来罚站！");
                attacker.controlled = true;
                attacker.coldControl = false;
                attacker.controlSkipped = false;
                attacker.ctrlStacks = Math.max(attacker.ctrlStacks + 1, 1);
                if (attacker.isRemote) sendControlTo(attacker, attacker.ctrlStacks, false);
                host.render();
                host.post(wrap(cb), 900);
                return;
            }
        }

        // 极寒：铁管屠龙刀结霜。这一下照砍，但砍完手粘在管子上，自己接下来两回合动不了
        if (game.mode == 1 && atkCard != null && "tietuguan".equals(atkCard.id)) {
            attacker.controlled = true;
            attacker.ctrlStacks = Math.max(attacker.ctrlStacks, 2);
            attacker.coldControl = false;
            attacker.controlSkipped = false;
            if (attacker.isRemote) sendControlTo(attacker, 2, false);
            host.log(attacker.name + "的【铁管屠龙刀】结了霜，砍完手粘在铁管上，接下来两回合拔不出来（被控 2 回合）");
        }

        // 睡觉：无法被攻击
        if (defender.sleep) {
            host.log(defender.name + "在睡觉，攻击无效！");
            game.addDiscard(atkCard);
            host.post(wrap(cb), 700); return;
        }
        // 极寒：韩家的小猫被冻死，不造成伤害（可选择团成雪球）
        if (game.mode == 1 && atkCard != null && "hanjiaxiaomao".equals(atkCard.id)) {
            host.log(attacker.name + "的【韩家的小猫】在极寒里冻死了，没有造成伤害！");
            game.addDiscard(atkCard);
            host.post(wrap(cb), 700); return;
        }
        // 疫苗/免疫魔法
        if (defender.immunoMagic > 0 && "magic".equals(ele)) {
            host.log(defender.name + "免疫了魔法攻击！");
            game.addDiscard(atkCard);
            host.post(wrap(cb), 700); return;
        }
        // 静音耳机：持续免疫魔法伤害（不防物理，不掉电）
        if (defender.headphoneMagic > 0 && "magic".equals(ele)) {
            host.log(defender.name + "的静音耳机挡住了魔法攻击！");
            game.addDiscard(atkCard);
            host.post(wrap(cb), 700); return;
        }
        // 装备在战场的口罩：魔法伤害直接免疫（不弹防御窗），口罩被这一下魔法打落后消失
        if ("magic".equals(ele) && hasKouzhaoEquip(defender)) {
            consumeMaskMagic(defender, attacker);
            game.addDiscard(atkCard);
            host.post(wrap(cb), 700); return;
        }
        // 墨镜：挡一次魔法伤害后掉一件，剩下的墨镜继续留场（不挡物理）
        if ("magic".equals(ele) && equipByEq(defender, "mojingArmor") != null) {
            removeOneEquip(defender, "mojingArmor");
            host.log(defender.name + "的墨镜挡住了这一下魔法，墨镜掉了！");
            game.addDiscard(atkCard);
            host.post(wrap(cb), 700); return;
        }
        // 韵律操持续免疫
        if (defender.dodgeCount > 0) {
            host.log(defender.name + "韵律操生效，免疫了伤害！还剩" + defender.dodgeCount + "回合");
            game.addDiscard(atkCard);
            host.post(wrap(cb), 700); return;
        }
        // 极寒：实心球被冻硬 —— 概率直接砸死 / 砸懵控一回合
        if (game.mode == 1 && ("shixinqiu".equals(atkCard.id) || "shixinqiu_pro".equals(atkCard.id))) {
            final boolean pro = "shixinqiu_pro".equals(atkCard.id);
            double killP = pro ? 0.05 : 0.01;
            double stunP = pro ? 0.35 : 0.20;
            double r = game.rng.nextDouble();
            if (r < killP) {
                game.addDiscard(atkCard);
                host.log((pro ? "实心球Pro" : "实心球") + "冻得梆硬，朝" + defender.name + "砸了过去！");
                // 直接砸死：按物理伤害结算，校服/棉手套等物理防具可以抵消
                applyDamage(defender, attacker, Math.max(1, defender.hp), "phys", false, cb);
                return;
            }
            if (r < killP + stunP) {
                host.log((pro ? "实心球Pro" : "实心球") + "砸得" + defender.name + "懵了！");
                promptDefense(defender, attacker, atkCard, skillIn, finalDmg, ele, new Callback() {
                    public void done() {
                        // 打出防御牌后不再被砸懵；只有硬吃才被控一回合
                        if (!lastDefended && !defender.dead && defender.hp > 0) {
                            defender.controlled = true;
                            defender.ctrlStacks = Math.max(1, defender.ctrlStacks);
                            defender.controlSkipped = false;
                            defender.coldControl = false;
                            host.log(defender.name + "被砸懵，控一回合！");
                            if (defender.isRemote) sendControlTo(defender, 1, false);
                        }
                        cb.done();
                    }
                });
                return;
            }
        }
        // allInclusive：对包括自己在内所有人
        if (skillIn.allInclusive) {
            final List<Player> os = new ArrayList<Player>();
            for (Player p : game.players) if (p.hp > 0) os.add(p);
            host.log(attacker.name + "打出【" + atkCard.name + "】，对所有人（包括自己）造成"
                    + finalDmg + ("magic".equals(ele) ? "魔法" : "物理") + "伤害！");
            blastAll(attacker, os, 0, finalDmg, ele, atkCard, skillIn, cb);
            return;
        }
        // allOthers：对除自己外所有人
        if (skillIn.allOthers) {
            final List<Player> os = new ArrayList<Player>();
            for (Player p : game.players) if (p != attacker && p.hp > 0) os.add(p);
            blastAll(attacker, os, 0, finalDmg, ele, atkCard, skillIn, cb);
            return;
        }
        // aoe（粉笔这类分裂牌）：打 skill.aoe 个不同的人，各吃一次单目标伤害
        if (skillIn.aoe > 0) {
            List<Player> ao = game.aliveOthers(attacker);
            if (ao.isEmpty()) { game.addDiscard(atkCard); host.post(wrap(cb), 500); return; }
            java.util.Collections.shuffle(ao, game.rng);
            List<Player> targets = new ArrayList<Player>();
            for (int i = 0; i < Math.min(skillIn.aoe, ao.size()); i++) targets.add(ao.get(i));
            StringBuilder names = new StringBuilder();
            for (Player t : targets) { if (names.length() > 0) names.append("、"); names.append(t.name); }
            host.log("分裂！【" + atkCard.name + "】打" + names);
            Skill single = copySingle(skillIn); single.aoe = 0;
            aoeHitSequential(attacker, targets, 0, atkCard, single, cb);
            return;
        }

        host.log(skillIn.killMagic
                ? attacker.name + "冲" + defender.name + "放出【" + atkCard.name + "】！挡不住就听死"
                : attacker.name + "打" + defender.name + "！伤害" + finalDmg + "（" + ("magic".equals(ele) ? "魔法" : "物理") + "）");

        // 被控无法防御（提前拦截，确保所有攻击路径都硬吃）
        if (defender.controlled) {
            host.log(defender.name + "被控无法防御！");
            if (skillIn.virus) grantVirus(defender, attacker);
            if (skillIn.dot != null) { defender.dot = skillIn.dot.turns; defender.dotVal = skillIn.dot.val; }
            game.addDiscard(atkCard);
            doDestroy(skillIn, defender);
            // 跑操音乐碰上被控的人（没法防御）：同样只报「听死」，不报数字
            if (skillIn.killMagic) pendingKillMagic = true;
            final int ctrlDmg = skillIn.killMagic ? Math.max(1, defender.hp) : finalDmg;
            applyDamage(defender, attacker, ctrlDmg, ele, false, new Callback() { public void done() {
                applyHitControl(defender, skillIn);
                applyHitExtras(attacker, defender, skillIn);
                cb.done();
            }});
            return;
        }

        // 真伤（足球 / 学生会的期间内所有伤害）
        if (skillIn.trueDmg || attacker.dmgTrueLeft > 0) {
            handleTrueDmg(attacker, defender, atkCard, skillIn, finalDmg, ele, cb);
            return;
        }
        // 实心球Pro：连击2次，第一次走防御流程，打中了才打第二次
        if (skillIn.multiHit > 1 && !defender.dead) {
            final int hpBefore = defender.hp;
            promptDefense(defender, attacker, atkCard, skillIn, finalDmg, ele, new Callback() { public void done() {
                // 只有第一次真打中了（hp减少了）才打第二次
                if (!defender.dead && defender.hp > 0 && defender.hp < hpBefore) {
                    int d2 = Math.max(1, (int) Math.floor(defender.hp / 2.0));
                    host.log(defender.name + "被连击第二次！");
                    applyDamage(defender, attacker, d2, ele, false, new Callback() { public void done() { cb.done(); } });
                } else cb.done();
            }});
            return;
        }
        // 长枪：概率破甲，本次防御无效
        if (skillIn.piercePct > 0 && game.rng.nextInt(100) < skillIn.piercePct) {
            lastDodged = false;
            final int pdodge = findDodgeIdx(defender);
            if (pdodge >= 0 && !defender.isRemote) {
                if (defender.isAI) {
                    CardDef dc = defender.hand.remove(pdodge);
                    Skill ds = null;
                    for (Skill x : dc.skills) if ("def".equals(x.type) && "dodge".equals(x.defMode)) { ds = x; break; }
                    if (ds != null) {
                        host.log("长枪破甲！但" + defender.name + "点出闪避躲开了");
                        lastDefended = true;
                        resolveDefense(attacker, defender, atkCard, skillIn, dc, ds, finalDmg, ele, new Callback() { public void done() { cb.done(); } });
                        return;
                    }
                    defender.hand.add(pdodge, dc);
                } else {
                    dodgeOnlyWindow = true;
                    host.log("长枪破甲！" + defender.name + "只有闪避牌能躲，别的防御都无效");
                    host.askDefense(attacker, atkCard, skillIn, finalDmg, new DefenseCallback() {
                        public void chosen(CardDef defCard, Skill defSkill) {
                            dodgeOnlyWindow = false;
                            if (defCard != null && defSkill != null && "dodge".equals(defSkill.defMode)) {
                                lastDefended = true;
                                defender.hand.remove(defCard);
                                resolveDefense(attacker, defender, atkCard, skillIn, defCard, defSkill, finalDmg, ele, new Callback() { public void done() { cb.done(); } });
                                return;
                            }
                            host.log("没躲，破甲伤害直接落在" + defender.name + "身上");
                            applyDamage(defender, attacker, finalDmg, ele, false, new Callback() { public void done() { cb.done(); } });
                        }
                    });
                    return;
                }
            }
            host.log("长枪破甲！" + defender.name + "的防御无效");
            applyDamage(defender, attacker, finalDmg, ele, false, new Callback() { public void done() { cb.done(); } });
            return;
        }
        // 小手板：先打 1 物理（可正常防御），防完再追加 2 魔法（这段防不住），最后控一回合
        if (skillIn.extraVal > 0 && !defender.dead) {
            final Skill first = copySingle(skillIn);
            first.withControl = false;   // 控制放到追加伤害之后再统一给，避免给两次
            first.extraVal = 0; first.extraEle = null;
            final int extra = skillIn.extraVal;
            final String eele = skillIn.extraEle == null ? "magic" : skillIn.extraEle;
            final Skill origin = skillIn;
            promptDefense(defender, attacker, atkCard, first, finalDmg, ele, new Callback() { public void done() {
                if (defender.dead || defender.hp <= 0) { cb.done(); return; }
                if (lastDodged) {
                    host.log(defender.name + "完全躲开了【" + atkCard.name + "】，后续的" + extra + "点伤害和控都没了");
                    cb.done(); return;
                }
                host.log("【" + atkCard.name + "】接着烧出" + extra + ("magic".equals(eele) ? "魔法" : "物理") + "伤害");
                applyDamage(defender, attacker, extra, eele, false, new Callback() { public void done() {
                    if (defender.dead || defender.hp <= 0) { cb.done(); return; }
                    applyHitControl(defender, origin);
                    cb.done();
                }});
            }});
            return;
        }

        // 普通：选防御
        promptDefense(defender, attacker, atkCard, skillIn, finalDmg, ele, cb);
    }

    private void blastAll(final Player attacker, final List<Player> os, final int k,
                          final int dmg, final String ele, final CardDef atkCard,
                          final Skill skillIn, final Callback cb) {
        if (k == 0) blastDefended.clear();
        if (k >= os.size()) {
            int kills = skillIn.randomKillCount > 0 ? skillIn.randomKillCount : (skillIn.randomKill ? 1 : 0);
            for (int i = 0; i < kills; i++) {
                if (game.gameOver) break;
                if (!applyRandomKill(attacker)) break;
            }
            host.post(wrap(cb), 500); return;
        }
        final Player v = os.get(k);
        // 对所有人（含自己）时，出牌者自己不能防御，直接吃伤害
        if (v == attacker) {
            host.log(attacker.name + "自己不能防御，直接承受伤害");
            applyDamage(v, attacker, dmg, ele, false, new Callback() { public void done() {
                host.render();
                host.post(new Runnable() { public void run() {
                    blastAll(attacker, os, k + 1, dmg, ele, atkCard, skillIn, cb);
                } }, 500);
            }});
            return;
        }
        // 全体伤害的每名其他受害者都能选防御牌抵挡，不再硬吃
        promptDefense(v, attacker, atkCard, skillIn, dmg, ele, new Callback() { public void done() {
            if (lastDefended) blastDefended.add(v);
            host.render();
            host.post(new Runnable() { public void run() {
                blastAll(attacker, os, k + 1, dmg, ele, atkCard, skillIn, cb);
            } }, 500);
        }});
    }

    // 伪装锹：打出时反噬自身2点
    private void handleDisguise(final Player p, final CardDef card) {
        host.showPlay(p, card, false);
        host.log("这是把屎一样的锹，砸了自己2血，竟然敢耍俺！");
        // 假铁锹不进弃牌堆，换成一张真的屎锹回归牌池，保证牌数不变、也不会越攒越多假锹
        CardDef real = CardLibrary.byId("shijiaoqiao");
        game.addDiscard(new CardDef(real.id, real.name, real.stars, real.skills));
        applyDamage(p, p, 2, "phys", false, new Callback() { public void done() { afterPlay(p); } });
    }

    // 屎一样的锹：生成一张外观是铁锹的伪装牌（独立副本，不改写原牌对象）
    private CardDef disguiseTrap() {
        CardDef tq = CardLibrary.byId("tieqiao");
        CardDef trap = new CardDef("tieqiao", "铁锹", tq.stars, tq.skills);
        trap.disguised = true;
        return trap;
    }

    // 屎一样的锹：种一张外观为铁锹的伪装牌到对方手牌
    // 打碎/扫走对方手牌
    private void doDestroy(Skill skill, Player defender) {
        int count = 0;
        boolean destroy = skill.destroyHand;
        if (destroy) count = 1;
        else if (skill.sweep) count = skill.sweepCount;
        String verb = destroy ? "被打碎了！" : "被扫走了！";
        if (count > 0 && !defender.hand.isEmpty()) {
            String w = pendingWeapon == null ? "" : pendingWeapon;
            if (destroy) {
                // 鞋刷子这类是「刷掉」，其余（足球王等）是「打碎」
                host.sfx(w.contains("刷") ? "sfx_brush1" : "sfx_break1");
            } else {
                host.sfx(skill.sweepCount > 1 ? "sfx_sweep2" : "sfx_sweep1");
            }
        }
        for (int i = 0; i < count && !defender.hand.isEmpty(); i++) {
            int ri = game.rng.nextInt(defender.hand.size());
            CardDef c = defender.hand.remove(ri);
            game.addDiscard(c);
            host.log(defender.name + "的【" + c.name + "】" + verb);
        }
        refillIfNeeded(defender);
    }

    // 刺雷：AOE 后随机炸死一人（含自己）。被炸的人若穿了物理防具，可挡住这次致命伤害、不被炸死；
    // 自己出的刺雷炸到自己只能受着，不能防御。
    private boolean applyRandomKill(Player attacker) {
        List<Player> alive = game.alivePlayers();
        if (alive.isEmpty()) return false;
        // 本次 AOE 已经用防御牌挡下的人，不再被随机炸死；只在硬吃了伤害的存活者里选
        List<Player> candidates = new ArrayList<Player>();
        for (Player p : alive) if (!blastDefended.contains(p)) candidates.add(p);
        if (candidates.isEmpty()) {
            host.log("刺雷的致命一击被众人防下，这次没人被炸死！");
            checkWin();
            return false;
        }
        Player victim = candidates.get(game.rng.nextInt(candidates.size()));
        boolean selfBlast = victim == attacker;
        // 大连汽水·屁：自己放着屁时被自己出的刺雷炸到——屁把致命一击吞掉，反手崩死全场，直接胜利
        if (selfBlast && victim.reflectAllMagic > 0) {
            host.log("刺雷在" + victim.name + "的屁里炸开！" + victim.name
                    + "自己一点没伤，屁反手把全场崩死，直接胜利！");
            for (Player p : game.alivePlayers()) {
                if (p == victim) continue;
                host.floatDamage(p, p.hp);
                p.hp = 0;
                p.dead = true;
                p.deathKind = "self"; p.deathBy = null; p.deathWeapon = "大连汽水·屁";
            }
            checkWin();
            return true;
        }
        // 物理防具格挡致命一击（出牌者自己除外）：消耗一件防具，保住性命
        if (!selfBlast && victim.physBlock > 0) {
            victim.physBlock -= 1;
            for (int i = victim.equips.size() - 1; i >= 0; i--) {
                CardDef ec = victim.equips.get(i);
                if (blockVal(ec) > 0) {
                    victim.equips.remove(i);
                    game.addDiscard(ec);
                    host.log(ec.name + "消失了！");
                    break;
                }
            }
            host.log(victim.name + "受到致命伤害，但被物理防具挡住，没被炸死！");
            checkWin();
            return false;
        }
        host.floatDamage(victim, victim.hp);
        if (selfBlast) {
            host.log("刺雷的致命伤害落在" + victim.name + "自己身上，自己出的刺雷只能受着！");
        } else {
            host.log("刺雷炸开，致命伤害随机炸死了" + victim.name + "！");
        }
        victim.hp = 0;
        victim.dead = true;
        if (selfBlast) {
            victim.deathKind = "self"; victim.deathBy = null; victim.deathWeapon = "刺雷";
        } else {
            victim.deathKind = "attack"; victim.deathBy = attacker == null ? null : attacker.name; victim.deathWeapon = "刺雷";
        }
        checkWin();
        return true;
    }

    // ===== 真伤（足球） =====
    /** 这次防御窗口只认闪避牌（真伤/破甲这种不给防御窗口的伤害） */
    public boolean dodgeOnlyWindow = false;

    /** 手里有没有能主动打出来闪避的牌（竹节人、跑操这种普通闪避；风扇/五中战旗有各自条件不算） */
    private int findDodgeIdx(final Player d) {
        if (d == null || d.controlled || crazyChaos()) return -1;
        if (game.mode == 1 && d.snowmanLeft > 0) return -1;
        if (d.curseSlideLeft > 0) return -1;
        for (int i = 0; i < d.hand.size(); i++) {
            CardDef c = d.hand.get(i);
            if (c == null) continue;
            if (game.mode == 1 && isFrozenCard(d, c)) continue;
            if (game.mode == 1 && isColdDead(c)) continue;
            for (Skill s : c.skills) {
                if (!"def".equals(s.type) || !"dodge".equals(s.defMode)) continue;
                if (s.sweepOnDef || s.lethalOnly || s.wolfExecute || "control".equals(s.eleBlock)) continue;
                return i;
            }
        }
        return -1;
    }

    private void handleTrueDmg(final Player attacker, final Player defender,
                               final CardDef atkCard, final Skill skillIn, final int dmg,
                               final String ele, final Callback cb) {
        // 真伤：不可防御，不弹任何窗口，闪避牌也躲不掉，直接硬吃
        lastDodged = false;
        host.log("真伤无法防御，硬吃！");
        host.sfx("truedmg");
        game.addDiscard(atkCard);
        doDestroy(skillIn, defender);
        trueDamageNow = true;
        try { applyDamage(defender, attacker, dmg, ele, false, new Callback() { public void done() {
            // 真伤牌自带的控（足球王：打完再控一回合）不能被漏掉
            if (!defender.dead && defender.hp > 0) {
                applyHitControl(defender, skillIn);
                applyHitExtras(attacker, defender, skillIn);
            }
            cb.done();
        }}); }
        finally { trueDamageNow = false; }
    }

    // ===== 联机：收到其他人消息 =====
    /** 某人出牌攻击。target==我的座位时弹防御选择，本地结算后回传挡了多少 */
    public void onRemotePlay(int fromSlot, String cardId, String cardName, int dmg, String ele,
                             boolean needDef, String attackerName, int target, String kind) {
        if (game.gameOver) return;
        final Player me = game.players.get(0);
        final Player attacker = playerBySlot(fromSlot);
        if (attacker == null || me.dead || me.hp <= 0) return;
        if (target >= 0 && target != mySlot) {
            // 不是打我：只把这一手摆在战场上让人看见，不弹防御
            CardDef showCard = new CardDef(cardId == null ? "net" : cardId,
                    cardName == null ? "出牌" : cardName, 1, new Skill[]{});
            showCard.virtual = true;
            host.clearBattle();
            host.showPlay(attacker, showCard, false);
            host.log(attacker.name + "打出【" + showCard.name + "】");
            host.render();
            return;
        }

        boolean isControl = "control".equals(kind);

        if (isControl) {
            // 联机收到对方控制牌：只能用闪避牌防，结果回传攻击方，被控状态在攻击方本地结算
            CardDef atkCard = new CardDef(cardId == null ? "net" : cardId,
                    cardName == null ? "远程控制" : cardName, 1,
                    new Skill[]{new Skill("control")});
            atkCard.virtual = true;
            Skill ctrlSkill = new Skill("control");
            host.clearBattle();
            host.showPlay(attacker, atkCard, false);
            host.log((attackerName == null ? attacker.name : attackerName) + "打出【" + atkCard.name + "】");
            game.busy = true;
            host.render();
            host.askDefense(attacker, atkCard, ctrlSkill, 0, new DefenseCallback() {
                public void chosen(CardDef defCard, Skill defSkill) {
                    boolean dodged = defCard != null && defSkill != null && "dodge".equals(defSkill.defMode);
                    int blocked = dodged ? 1 : 0;
                    if (dodged) {
                        int idx = me.hand.indexOf(defCard);
                        if (idx >= 0) me.hand.remove(idx);
                        showDefenseCard(me, defCard);
                        settleDodgeCard(me, defCard, defSkill);
                        host.log(me.name + "用【" + defCard.name + "】闪避了控制！");
                    } else {
                        host.log(me.name + "没闪避，将被控制");
                    }
                    if (sender != null) {
                        org.json.JSONObject m = new org.json.JSONObject();
                        try {
                            m.put("t", "def");
                            m.put("kind", "control");
                            m.put("block", blocked);
                            m.put("from", mySlot);
                            m.put("target", attacker.netSlot);
                        } catch (Exception e) {}
                        sender.send(m.toString());
                    }
                    game.busy = false;
                    host.render();
                }
            });
            return;
        }

        CardDef srcDef = CardLibrary.byId(cardId);
        CardDef atkCard;
        if (srcDef != null) {
            // 牌库对象是共享定义，必须复制一份再标记，否则会污染全局牌库
            atkCard = new CardDef(srcDef.id, srcDef.name, srcDef.stars,
                    new Skill[]{new Skill("attack").val(dmg).ele(ele == null ? "phys" : ele)});
        } else {
            atkCard = new CardDef(cardId == null ? "net" : cardId,
                    cardName == null ? "远程出牌" : cardName, 1,
                    new Skill[]{new Skill("attack").val(dmg).ele(ele == null ? "phys" : ele)});
        }
        atkCard.virtual = true;   // 远程占位牌不进牌堆回收
        pendingWeapon = atkCard.name;   // 联机端也要能写出“被谁用什么牌打死”
        Skill skillIn = new Skill("attack").val(dmg).ele(ele == null ? "phys" : ele);

        host.clearBattle();
        host.showPlay(attacker, atkCard, false);
        host.log((attackerName == null ? attacker.name : attackerName) + "打出【" + atkCard.name + "】");
        game.busy = true;
        host.render();

        if (!needDef || dmg <= 0) {
            game.busy = false;
            host.render();
            return;
        }

        final int hpBefore = me.hp;
        final String fele = ele == null ? "phys" : ele;
        promptDefense(me, attacker, atkCard, skillIn, dmg, fele, new Callback() { public void done() {
            // 用我方实际掉血量反推挡了多少（各分支都能兜住）
            int lost = hpBefore - me.hp;
            int blocked = dmg - lost;
            if (blocked < 0) blocked = 0;
            if (blocked > dmg) blocked = dmg;
            if (sender != null) {
                org.json.JSONObject m = new org.json.JSONObject();
                try {
                    m.put("t", "def");
                    m.put("block", blocked);
                    m.put("dmg", dmg);
                    m.put("noDef", lost >= dmg);
                    m.put("hp", me.hp);
                    m.put("from", mySlot);
                    m.put("target", attacker.netSlot);
                } catch (Exception e) {}
                sender.send(m.toString());
            }
            game.busy = false;
            host.render();
        }});
    }

    /** 某人回传的防御结果：本地按挡下的点数结算血量 */
    public void onRemoteDef(int block, int fromSlot) {
        if (pendDefCb == null) return;
        // 只认"正在等的那个座位"的防御结果，多人下避免张冠李戴
        if (pendDefDefender != null && pendDefDefender.netSlot != fromSlot) return;
        final Player attacker = pendDefAttacker, defender = pendDefDefender;
        final CardDef atkCard = pendDefCard;
        final Skill skillIn = pendDefSkill;
        final int dmg = pendDefDmg;
        final String ele = pendDefEle;
        final Callback cb = pendDefCb;
        final boolean wasControl = pendIsControl;
        pendDefCb = null; pendDefAttacker = null; pendDefDefender = null;
        pendDefCard = null; pendDefSkill = null; pendIsControl = false;

        lastDefended = block > 0;
        if (wasControl) {
            // 控制牌：闪避成功则控制被挡；否则由 applyControl 执行被控并自行弃牌
            if (block > 0) {
                host.log(defender.name + "闪避了控制！");
                game.addDiscard(atkCard);
                host.post(wrap(cb), 500);
            } else {
                applyControl(attacker, defender, atkCard, skillIn, cb);
            }
            return;
        }
        game.addDiscard(atkCard);
        final int remain = dmg - block;
        if (remain > 0) {
            // 没挡干净：附带效果 + 剩余伤害
            if (skillIn != null) {
                if (skillIn.virus) grantVirus(defender, attacker);
                if (skillIn.dot != null) { defender.dot = skillIn.dot.turns; defender.dotVal = skillIn.dot.val; }
                doDestroy(skillIn, defender);
            }
            host.log("对方挡了" + block + "点，还剩" + remain + "点打在身上");
            applyDamage(defender, attacker, remain, ele, false, new Callback() { public void done() {
                if (block == 0) applyHitControl(defender, skillIn);
                cb.done();
            }});
        } else {
            host.log(block > 0 ? "对方防住了这次攻击" : "攻击被化解");
            host.post(wrap(cb), 500);
        }
    }

    /** 某人结束回合：本地把回合推进到它的下一座位 */
    public void onRemoteEnd(int fromSlot) {
        if (game.gameOver) return;
        pendDefCb = null;
        pendIsControl = false;
        Player from = playerBySlot(fromSlot);
        if (from != null && from.dodgeCount > 0) from.dodgeCount--;
        syncTurnToSlot(nextAliveSlot(fromSlot));
        game.turnSerial++;
        // 换人前先给全场补齐：不是自己回合也该有牌，别让人被偷光/打光后干等到自己回合
        refillAll();
        startTurn();
    }

    /** 某人上报自己的血量与状态标签：只校正"他自己"的那一份，谁都不许改别人 */
    public void onRemoteState(int fromSlot, JSONObject o) {
        if (game.gameOver) return;
        Player p = playerBySlot(fromSlot);
        if (p == null || !p.isRemote) return;
        int hp = o.optInt("hp", -1);
        boolean changed = false;
        if (hp >= 0 && p.hp != hp) { p.hp = hp; changed = true; }
        JSONObject st = o.optJSONObject("st");
        if (st != null) {
            // 被控状态由攻击方本地结算（远程受害者自己并不感知被控），
            // 不能用受害者自报的状态把本地刚上的控制覆盖掉，否则刚控完标签就被清掉。
            p.deathsave = st.optBoolean("deathsave");
            p.bonusDmg = st.optInt("bonusDmg");
            p.virus = st.optInt("virus");
            p.dot = st.optInt("dot");
            p.dotVal = st.optInt("dotVal");
            p.reflectAllMagic = st.optInt("reflectAllMagic");
            p.dodgeCount = st.optInt("dodgeCount");
            p.roundInvincible = st.optBoolean("roundInvincible");
            p.headphoneMagic = st.optInt("headphoneMagic");
            p.maskMagic = st.optInt("maskMagic");
            p.snowmanLeft = st.optInt("snowmanLeft");
            p.coldGuardLeft = st.optInt("coldGuardLeft");
            p.curseSlideLeft = st.optInt("curseSlideLeft");
            p.delayedStatusTurns = st.optInt("delayedStatusTurns");
            p.retreated = st.optBoolean("retreated", p.retreated);
            // 装备标签：按 ID 重建轻量卡牌（只取名称展示）
            JSONArray eq = st.optJSONArray("eq");
            p.equips.clear();
            if (eq != null) {
                for (int i = 0; i < eq.length(); i++) {
                    CardDef src = CardLibrary.byId(eq.optString(i, ""));
                    if (src != null) p.equips.add(new CardDef(src.id, src.name, src.stars, src.skills));
                }
            }
            changed = true;
        }
        if (changed) {
            host.render();
            checkWin();
        }
    }

    /** 回合开始时每人上报自己的血量与状态标签，防止弱同步漂移 */
    private void broadcastState() {
        if (!online || sender == null) return;
        Player me = game.players.get(0);
        try {
            JSONObject j = new JSONObject();
            j.put("t", "state");
            j.put("hp", me.hp);
            j.put("slot", mySlot);
            JSONObject st = new JSONObject();
            st.put("controlled", me.controlled);
            st.put("ctrlStacks", me.ctrlStacks);
            st.put("coldControl", me.coldControl);
            st.put("deathsave", me.deathsave);
            st.put("bonusDmg", me.bonusDmg);
            st.put("virus", me.virus);
            st.put("dot", me.dot);
            st.put("dotVal", me.dotVal);
            st.put("reflectAllMagic", me.reflectAllMagic);
            st.put("dodgeCount", me.dodgeCount);
            st.put("roundInvincible", me.roundInvincible);
            st.put("headphoneMagic", me.headphoneMagic);
            st.put("maskMagic", me.maskMagic);
            st.put("snowmanLeft", me.snowmanLeft);
            st.put("coldGuardLeft", me.coldGuardLeft);
            st.put("curseSlideLeft", me.curseSlideLeft);
            st.put("delayedStatusTurns", me.delayedStatusTurns);
            st.put("retreated", me.retreated);
            JSONArray eq = new JSONArray();
            for (CardDef e : me.equips) eq.put(e.id);
            st.put("eq", eq);
            j.put("st", st);
            sender.send(j.toString());
        } catch (Throwable ignored) {}
    }

    /** 收到别人宣布的胜负：winner 是赢家座位（-1 表示同归于尽） */
    public void onRemoteGameOver(int winnerSlot) {
        if (game.gameOver) return;
        game.gameOver = true;
        Player winner = winnerSlot >= 0 ? playerBySlot(winnerSlot) : null;
        host.onGameOver(winner != null && !winner.isRemote, winner);
    }

    private Player remotePlayer() {
        for (Player p : game.players) if (p.isRemote) return p;
        return game.players.size() > 1 ? game.players.get(1) : null;
    }

    // ===== 防御选择 =====
    // 真人当前被攻击的上下文：复制防御牌时用
    private Player hdAttacker, hdDefender;
    private CardDef hdAtkCard;
    private Skill hdSkill;
    private int hdDmg;
    private int lastPlayedIdx = -1;
    private String hdEle;
    private Callback hdCb;

    private void promptDefense(final Player defender, final Player attacker,
                               final CardDef atkCard, final Skill skillIn, final int dmg,
                               final String ele, final Callback cb) {
        lastDefended = false;
        lastDodged = false;
        // 被控中的人无法防御，直接硬吃（与原版一致）
        if (defender.controlled) {
            host.log(defender.name + "被控无法防御！");
            noDefense(attacker, defender, atkCard, skillIn, dmg, ele, cb);
            return;
        }
        // 彻底疯狂：所有人不能防御，直接造成伤害，不弹防御界面
        if (crazyChaos()) {
            host.log(defender.name + "彻底疯狂，无法防御！");
            noDefense(attacker, defender, atkCard, skillIn, dmg, ele, cb);
            return;
        }
        // 极寒：雪人不能防御
        if (game.mode == 1 && defender.snowmanLeft > 0) {
            host.log(defender.name + "是雪人，不能防御！");
            noDefense(attacker, defender, atkCard, skillIn, dmg, ele, cb);
            return;
        }
        // 小苏打诅咒：被滑飞的人，防御牌也直接滑飞、挡不住；手里有拖布或抹布可挡一次
        if (defender.curseSlideLeft > 0) {
            if (takeSlideBlocker(defender) != null) {
                host.log(defender.name + "手里有清洁牌挡下了小苏打，这次可以正常防御！");
            } else {
                host.log(defender.name + "被小苏打滑飞，防御牌也挡不住，硬吃伤害！");
                noDefense(attacker, defender, atkCard, skillIn, dmg, ele, cb);
                return;
            }
        }
        if (defender.isRemote) {
            // 联机：防御交给对方真人决策，本地等他回传挡了多少
            if (online && sender != null) {
                pendDefAttacker = attacker; pendDefDefender = defender;
                pendDefCard = atkCard; pendDefSkill = skillIn;
                pendDefDmg = dmg; pendDefEle = ele; pendDefCb = cb;
                pendIsControl = false;
                host.log("等待 " + defender.name + " 选择防御...");
                org.json.JSONObject m = new org.json.JSONObject();
                try {
                    m.put("t", "play");
                    m.put("cardId", atkCard.id == null ? "" : atkCard.id);
                    m.put("cardName", atkCard.name == null ? "" : atkCard.name);
                    m.put("dmg", dmg);
                    m.put("ele", ele);
                    m.put("attacker", attacker.name);
                    m.put("from", attacker.netSlot);
                    m.put("target", defender.netSlot);
                    m.put("needDef", true);
                } catch (Exception e) {}
                sender.send(m.toString());
                // 对方超时不回也按未防御结算，避免整局卡死
                final int token = ++defToken;
                host.post(new Runnable() { public void run() {
                    if (token == defToken && pendDefCb != null) {
                        host.log("对方一直没响应，按没防御处理");
                        if (pendDefDefender != null) onRemoteDef(0, pendDefDefender.netSlot);
                    }
                }}, 15000);
                return;
            }
            noDefense(attacker, defender, atkCard, skillIn, dmg, ele, cb);
            return;
        }
        if (defender.isAI) {
            // AI 自动选防御牌
            int chosen = -1;
            boolean lethal = dmg >= defender.hp;
            List<Integer> valid = new ArrayList<Integer>();
            for (int i = 0; i < defender.hand.size(); i++) {
                CardDef c = defender.hand.get(i);
                if (c == null) continue;
                if (game.mode == 1 && isFrozenCard(defender, c)) continue;
                if (game.mode == 1 && isColdDead(c)) continue;
                boolean added = false;
                for (Skill s : c.skills) {
                    if (canAIUse(s, skillIn, ele) && (!s.lethalOnly || lethal)) { valid.add(i); added = true; break; }
                }
                // 被套麻袋：攻击牌砍碎 / 打飞牌打飞也算可选
                if (!added && defender.bagged && canBagBreak(c)) valid.add(i);
            }
            // 分三类：对应类型防御牌 / 反打 / 打飞（dodge）
            int typeIdx = -1, typeFull = -1, counterIdx = -1, dodgeIdx = -1;
            for (int i : valid) {
                CardDef c = defender.hand.get(i);
                Skill s = null;
                for (Skill x : c.skills) {
                    if ("def".equals(x.type) && canAIUse(x, skillIn, ele) && (!x.lethalOnly || lethal)) { s = x; break; }
                }
                if (s == null) {
                    for (Skill x : c.skills) {
                        if (!"equip".equals(x.type)) continue;
                        boolean magicGuard = "headphoneMagic".equals(x.eq) || "immuno_magic".equals(x.eq)
                                || "maskMagic".equals(x.eq) || "kouzhaoArmor".equals(x.eq) || "mojingArmor".equals(x.eq);
                        if (magicGuard && "magic".equals(ele)) { if (typeFull < 0) typeFull = i; continue; }
                        if ("genwopaoArmor".equals(x.eq) && typeFull < 0) typeFull = i;
                    }
                    continue;
                }
                if ("dodge".equals(s.defMode)) { if (dodgeIdx < 0) dodgeIdx = i; continue; }
                if (s.reflectPhys) { if (counterIdx < 0) counterIdx = i; continue; }
                // 普通格挡（防御+N）只防物理：没有元素限制但带格挡值的牌，不能拿来当魔法防御
                boolean sameType = (s.blockBoth || s.blockAllNonTrue || (s.eleBlock != null && s.eleBlock.equals(ele)))
                        || (s.defOnly != null && s.defOnly.equals(ele))
                        || (s.eleBlock == null && s.defOnly == null && s.dmg <= 0);
                if (!sameType) continue;
                if (typeIdx < 0) typeIdx = i;
                if (typeFull < 0 && (s.eleBlock != null || s.dmg >= dmg)) typeFull = i;
            }
            // AI 平时主动防；只有穿了校服/帽子这类一次性抵消 1 点物理的防具，
            // 且这次是 ≤1 点物理伤害、不被斩杀时，防具白挡不用再出手牌防御。
            boolean blockAbsorbs = "phys".equals(ele) && defender.physBlock > 0 && dmg <= 1 && !lethal;
            // 普通档：只有致命、或这一下超过自己半血、或是控制，才拿牌去挡；
            // 1~2 点小伤害能靠护具就用护具，没有就硬吃，把防御牌留到关键回合
            boolean worthDefend = lethal
                    || dmg * 2 >= Math.max(1, defender.hp)
                    || "control".equals(skillIn.type);
            if (aiLevel > 0 && !worthDefend && !blockAbsorbs) {
                // 小伤害不浪费牌：直接硬吃
                noDefense(attacker, defender, atkCard, skillIn, dmg, ele, cb);
                return;
            }
            if (!blockAbsorbs) {
                if (typeFull >= 0) chosen = typeFull;
                else if (typeIdx >= 0) chosen = typeIdx;
                else if (counterIdx >= 0) chosen = counterIdx;
                else if (dodgeIdx >= 0) chosen = dodgeIdx;
            }
            if (chosen < 0 && defender.bagged) {
                for (int i : valid) { if (canBagBreak(defender.hand.get(i))) { chosen = i; break; } }
            }
            if (chosen >= 0) {
                lastDefended = true;
                CardDef defCard = defender.hand.remove(chosen);
                Skill defSkill = findDefSkill(defCard, ele, skillIn);
                resolveDefense(attacker, defender, atkCard, skillIn, defCard, defSkill, dmg, ele, cb);
            } else {
                // 自己没防御牌：有 U盘/硬盘就复制别人的防御牌，否则硬吃
                aiCopyDefense(defender, attacker, atkCard, skillIn, dmg, ele, cb);
            }
        } else {
            hdAttacker = attacker; hdDefender = defender; hdAtkCard = atkCard;
            hdSkill = skillIn; hdDmg = dmg; hdEle = ele; hdCb = cb;
            host.askDefense(attacker, atkCard, skillIn, dmg, new DefenseCallback() { public void chosen(CardDef defCard, Skill defSkill) {
                if (defCard == null) {
                    noDefense(attacker, defender, atkCard, skillIn, dmg, ele, cb);
                } else {
                    lastDefended = true;
                    resolveDefense(attacker, defender, atkCard, skillIn, defCard, defSkill, dmg, ele, cb);
                }
            }});
        }
    }

    // 校牌/跟我跑：需要选第三人替扛
    /** 被打时用 U盘/机械硬盘/固态硬盘复制别人手里的防御牌，立刻拿来挡这次攻击 */
    public boolean humanCopyDefense(final int driveIdx) {
        if (hdCb == null || hdDefender == null) return false;
        final CardDef atkCard = hdAtkCard; final Skill atkSkill = hdSkill;
        final int dmg = hdDmg; final String ele = hdEle;
        final Callback cb = hdCb;
        final Player defender = hdDefender, attacker = hdAttacker;
        final CardDef drive = (driveIdx >= 0 && driveIdx < defender.hand.size()) ? defender.hand.get(driveIdx) : null;
        if (drive == null) return false;
        final List<CopyChoice> choices = collectDefCopyChoices(defender, atkSkill, ele, dmg);
        if (choices.isEmpty()) {
            host.log("别人手里没有可复制的防御牌，可以改点别的防御牌或点不出");
            reopenDefense();
            return false;
        }
        host.askCopy(drive, choices, 1, new CopyCallback() {
            public void chosen(CopyChoice ch) {
                hdCb = null;
                runCopiedDefense(defender, attacker, drive, driveIdx, ch, atkCard, atkSkill, dmg, ele, cb);
            }
            public void canceled() {
                if (isDrive(drive)) host.sfx("drive_fail");
                host.log("取消了复制防御，牌留在手里，可以改点别的防御牌或点不出");
                reopenDefense();
            }
        });
        return true;
    }

    /** 真人被套麻袋：防御界面用攻击牌砍碎 / 打飞牌打飞麻袋；破袋后这次攻击照常打到身上 */
    public boolean humanBagBreak(final int handIdx) {
        if (hdCb == null || hdDefender == null) return false;
        if (!hdDefender.bagged) return false;
        final Player defender = hdDefender, attacker = hdAttacker;
        final CardDef atkCard = hdAtkCard;
        final CardDef card = defender.hand.get(handIdx);
        if (card == null || !canBagBreak(card)) return false;
        defender.hand.remove(handIdx);
        defender.bagged = false;
        game.addDiscard(card);
        host.clearBattle();
        showDefenseCard(defender, card);
        if (card.hasAttack()) host.log(defender.name + "用【" + card.name + "】砍碎了麻袋！");
        else host.log(defender.name + "用【" + card.name + "】打飞了麻袋！");
        host.render();
        final Callback cb = hdCb;
        hdCb = null;
        noDefense(attacker, defender, atkCard, hdSkill, hdDmg, hdEle, cb);
        return true;
    }

    // 重新拉起防御选牌界面（复制防御失败/取消后，还能继续点别的牌或点不出）
    private void reopenDefense() {
        if (hdCb == null) { game.busy = false; host.render(); return; }
        host.askDefense(hdAttacker, hdAtkCard, hdSkill, hdDmg, new DefenseCallback() {
            public void chosen(CardDef defCard, Skill defSkill) {
                if (defCard == null) {
                    noDefense(hdAttacker, hdDefender, hdAtkCard, hdSkill, hdDmg, hdEle, hdCb);
                } else {
                    lastDefended = true;
                    resolveDefense(hdAttacker, hdDefender, hdAtkCard, hdSkill, defCard, defSkill, hdDmg, hdEle, hdCb);
                }
            }
        });
    }

    /** AI：自己没防御牌时，用 U盘/硬盘复制别人的防御牌 */
    private void aiCopyDefense(final Player defender, final Player attacker,
                               final CardDef atkCard, final Skill atkSkill, final int dmg,
                               final String ele, final Callback cb) {
        int driveIdx = -1;
        for (int i = 0; i < defender.hand.size(); i++) {
            CardDef c = defender.hand.get(i);
            if (c == null) continue;
            for (Skill s : c.skills) if (s.copySkill > 0) { driveIdx = i; break; }
            if (driveIdx >= 0) break;
        }
        if (driveIdx < 0) { noDefense(attacker, defender, atkCard, atkSkill, dmg, ele, cb); return; }
        final CardDef drive = defender.hand.get(driveIdx);
        List<CopyChoice> choices = collectDefCopyChoices(defender, atkSkill, ele, dmg);
        if (choices.isEmpty()) { noDefense(attacker, defender, atkCard, atkSkill, dmg, ele, cb); return; }
        CopyChoice pick = choices.get(0);
        for (CopyChoice ch : choices) {
            if (ch.skill.eleBlock != null || "dodge".equals(ch.skill.defMode) || ch.skill.dmg >= dmg) { pick = ch; break; }
        }
        final CopyChoice fp = pick; final int fi = driveIdx;
        runCopiedDefense(defender, attacker, drive, fi, fp, atkCard, atkSkill, dmg, ele, cb);
    }

    private List<CopyChoice> collectDefCopyChoices(Player defender, Skill atkSkill, String ele, int dmg) {
        List<CopyChoice> choices = new ArrayList<CopyChoice>();
        for (Player o : game.aliveOthers(defender)) {
            for (CardDef c : o.hand) {
                if (c == null) continue;
                for (Skill s : c.skills) {
                    if ("def".equals(s.type) && canAIUse(s, atkSkill, ele) && (!s.lethalOnly || dmg >= defender.hp))
                        choices.add(new CopyChoice(o, c, s));
                }
            }
        }
        return choices;
    }

    private void runCopiedDefense(final Player defender, final Player attacker, final CardDef drive,
                                  final int driveIdx, final CopyChoice ch, final CardDef atkCard,
                                  final Skill atkSkill, final int dmg, final String ele,
                                  final Callback cb) {
        // 消耗一次复制：满值来自牌库；剩 0 次弃牌，还有剩余就留手里
        int full = 1;
        for (Skill s : drive.skills) if (s.copySkill > 0) { full = s.copySkill; break; }
        dedupeHand(defender);   // 先把“同一张牌在手里出现两份”拆成独立实例，再按对象扣次数
        int base = drive.copyRemain > 0 ? drive.copyRemain : full;
        int remain = base - 1;
        // 按对象引用移出手牌：下标可能已经漂移，用下标会误删另一张同名牌、把同一张牌重复塞回手里
        defender.hand.remove(drive);
        drive.copyRemain = remain;
        if (remain <= 0) { drive.copyRemain = -1; game.addDiscard(drive); }
        else if (!defender.hand.contains(drive))
            defender.hand.add(Math.max(0, Math.min(driveIdx, defender.hand.size())), drive);
        dedupeHand(defender);
        host.log(defender.name + "用【" + drive.name + "】复制了" + ch.owner.name + "的防御牌【" + ch.card.name + "】");
        if (isDrive(drive)) host.sfx("drive_play");
        // 复制来的防御牌用被复制牌自己的贴图，免得战场上是一张没图的空牌
        CardDef fake = CardDef.makeVirtual("复制·" + ch.card.name, ch.skill);
        fake.id = ch.card.id;
        lastDefended = true;
        resolveDefense(attacker, defender, atkCard, atkSkill, fake, ch.skill, dmg, ele, cb);
    }

    // 攻击附带的状态（新冠、红笔）挂到真正吃这次攻击的人身上（转移牌转给谁就挂谁）
    private void applyStatusEffects(Player target, Skill skillIn) {
        if (target == null || skillIn == null) return;
        if (skillIn.virus) {
            grantVirus(target, null);
        }
        if (skillIn.dot != null) {
            target.dot = skillIn.dot.turns;
            target.dotVal = skillIn.dot.val;
            host.log(target.name + "被红笔标记！");
        }
    }

    /** 小苏打撒到一个人身上：接下来 N 回合出的牌全滑飞；极寒里自己冻手 */
    private void applyCurseSlide(Player self, Player t, Skill skill) {
        if (t == null) return;
        t.curseSlideLeft = Math.max(t.curseSlideLeft, skill.slideCurse);
        host.log(self.name + "撒了小苏打，" + t.name + "接下来" + skill.slideCurse + "回合出什么牌都被滑飞（只有拖布能挡，不可打飞）");
        if (game.mode == 1 && skill.coldSelfCtrl > 0) {
            self.controlled = true;
            self.coldControl = true;
            self.controlSkipped = false;
            self.ctrlStacks = Math.max(self.ctrlStacks + skill.coldSelfCtrl, skill.coldSelfCtrl);
            if (self.isRemote) sendControlTo(self, skill.coldSelfCtrl, true);
            host.log("极寒里撒小苏打，手全冻僵了——" + self.name + "自己被控" + skill.coldSelfCtrl + "回合");
        }
    }

    /** 田瑞的帽子：把伤害转给别人时，转出去的那份也 ×2 */
    private int transferDmg(Player defender, int dmg) {
        if (defender != null && defender.dmgX2 && game.mode != 5 && dmg > 0) return dmg * 2;
        return dmg;
    }

    /** 跑操音乐的「听死」转到别人头上：不看血量，目标直接听死 */
    private void applyKillMagic(final Player target, final Player source, final Callback cb) {
        if (target == null || target.hp <= 0) { cb.done(); return; }
        pendingKillMagic = true;
        applyDamage(target, source, Math.max(1, target.hp), "magic", false, cb);
    }

    private void transferOrShield(final Player attacker, final Player defender, final CardDef atkCard,
                                  final CardDef defCard, final Skill defSkill, final Skill atkSkill,
                                  final int dmg, final String ele, final Callback cb,
                                  final boolean isTransfer) {
        // 河流战争：英语小卷/跟我跑/校牌只挡不转，挡完被水冲走
        if (game.mode == 6) {
            game.addDiscard(atkCard); game.addDiscard(defCard);
            host.log(defender.name + "用【" + defCard.name + "】挡下了这一下（这一局不能转给别人），卷子被河水冲走了");
            host.post(wrap(cb), 600);
            return;
        }
        List<Player> candidates = game.aliveOthers(defender);
        final boolean killPass = atkSkill != null && atkSkill.killMagic;
        if (defender.isAI) {
            Player t = null;
            for (Player p : candidates) if (p != attacker) { t = p; break; }
            if (t == null && !candidates.isEmpty()) t = candidates.get(0);
            if (t == null) {
                game.addDiscard(atkCard); game.addDiscard(defCard);
                if (killPass) {
                    applyKillMagic(defender, attacker, cb);
                    return;
                }
                applyStatusEffects(defender, atkSkill);
                applyDamage(defender, attacker, dmg, ele, false, cb);
                return;
            }
            final Player ft = t;
            game.addDiscard(atkCard); game.addDiscard(defCard);
            if (killPass) {
                host.log(defender.name + "的" + defCard.name + "把【" + atkCard.name + "】的听死甩给了" + ft.name);
                applyKillMagic(ft, attacker, new Callback() {
                    public void done() { host.post(wrap(cb), 700); }
                });
                return;
            }
            final int tDmg = transferDmg(defender, dmg);
            if (tDmg != dmg) host.log("【田瑞的帽子】把转出去的伤害翻了倍：" + tDmg);
            applyStatusEffects(ft, atkSkill);
            passControlTo(attacker, ft, atkSkill);
            releaseControlIfFromAttacker(defender, attacker);
            applyDamage(ft, attacker, tDmg, ele, false, new Callback() {
                public void done() { host.post(wrap(cb), 700); }
            });
            return;
        }
        // 玩家：弹目标选择
        host.pickTarget(new TargetCallback() {
            public void picked(Player t) {
                game.addDiscard(atkCard); game.addDiscard(defCard);
                if (killPass) {
                    host.log(isTransfer ? (defender.name + "的" + defCard.name + "把【" + atkCard.name + "】的听死转给" + t.name)
                                        : (defender.name + "的" + defCard.name + "让" + t.name + "替自己听死"));
                    applyKillMagic(t, attacker, new Callback() {
                        public void done() { host.post(wrap(cb), 700); }
                    });
                    return;
                }
                host.log(isTransfer ? (defender.name + "的" + defCard.name + "把伤害转给" + t.name)
                                    : (defender.name + "的" + defCard.name + "让" + t.name + "扛伤"));
                // 新冠、红笔这类附带效果、还有控制，一起转给替扛的人
                final int tDmg = transferDmg(defender, dmg);
                if (tDmg != dmg) host.log("【田瑞的帽子】把转出去的伤害翻了倍：" + tDmg);
                applyStatusEffects(t, atkSkill);
                passControlTo(attacker, t, atkSkill);
                releaseControlIfFromAttacker(defender, attacker);
                applyDamage(t, attacker, tDmg, ele, false, new Callback() {
                    public void done() { host.post(wrap(cb), 700); }
                });
            }
            public void canceled() {
                // 取消：防御牌退回手牌，改硬吃
                defender.hand.add(defCard);
                noDefense(attacker, defender, atkCard, atkSkill, dmg, ele, cb);
            }
        });
    }

    private Skill findDefSkill(CardDef card, String ele, Skill atk) {
        for (Skill s : card.skills) {
            if ("def".equals(s.type) && canAIUse(s, atk, ele)) return s;
        }
        return card.skills[0];
    }

    /** dodge 牌的日志动词：传染病杀死，百岁山打飞，扇子/祥龙十八掌扇飞，鞭炮炸飞，其余（竹节人等）闪避 */
    private String dodgeVerb(CardDef c) {
        if (c == null) return "闪避";
        if ("chuanranbing".equals(c.id)) return "打飞";
        if ("baisuishan".equals(c.id)) return "打飞";
        if ("xiuzhengdai".equals(c.id) || "dianzixiangpi".equals(c.id)) return "抹除";
        if ("xiangpi".equals(c.id)) return "擦掉";
        if ("shanzi".equals(c.id) || "xianglong".equals(c.id) || "shanzipro".equals(c.id)) return "扇飞";
        if ("bianpao".equals(c.id)) return "炸飞";
        if ("futou".equals(c.id) || "tiejian".equals(c.id) || "kaiyangangchi".equals(c.id)
                || "xiaofengshan".equals(c.id) || "shiyangdefengshan".equals(c.id)) return "砍碎";
        return "闪避";
    }

    /** 闪避牌用掉一次：带复用次数（扇子 Pro 可用 2 次）的牌，次数没扣完退回手牌继续留着，扣完才进弃牌堆；其他闪避牌照旧弃掉 */
    private void settleDodgeCard(Player defender, CardDef defCard, Skill defSkill) {
        if (defCard == null) return;
        if (defSkill != null && defSkill.reuseUses > 0) {
            CardDef inst = defCard;
            if (CardLibrary.byId(inst.id) == inst) inst = new CardDef(inst.id, inst.name, inst.stars, inst.skills);
            if (inst.copyRemain < 0) inst.copyRemain = defSkill.reuseUses;
            inst.copyRemain--;
            if (inst.copyRemain > 0) {
                if (defender != null && defender.hand != null) defender.hand.add(inst);
                host.log(defender.name + "的【" + inst.name + "】还能扇飞 " + inst.copyRemain + " 次");
                return;
            }
            game.addDiscard(inst);
            return;
        }
        game.addDiscard(defCard);
    }

    private boolean canAIUse(Skill s, Skill atk, String ele) {
        if ("equip".equals(s.type)) {
            // 跟我跑被动翻出是转移伤害给自选第三人（同名字盖章），物理/魔法/控制都能转
            if ("genwopaoArmor".equals(s.eq)) return true;
            // 静音耳机/口罩/墨镜这类装备：被打魔法时可以直接翻出来挡
            boolean magicGuard = "headphoneMagic".equals(s.eq) || "immuno_magic".equals(s.eq)
                    || "maskMagic".equals(s.eq) || "kouzhaoArmor".equals(s.eq) || "mojingArmor".equals(s.eq);
            if (magicGuard) return "magic".equals(ele);
            return false;
        }
        if (!"def".equals(s.type)) return false;
        if (s.lethalOnly) return !"control".equals(atk.type); // 五中战旗：只挡致死伤害，不挡控制
        if (s.wolfExecute) return false; // 暴起的狼：纯被动反咬，不进手动防御选项
        if (s.controlAttackerOnDef) return "magic".equals(ele); // 禁止抽音：只收魔法
        if ("special_vaccine".equals(s.defMode)) return false;
        if ("dodge".equals(s.defMode)) {
            // 广播/冰吨吨这类只挡控制的闪避牌：控制来袭时可用，普通物理/魔法攻击不出
            if ("control".equals(s.eleBlock)) return "control".equals(atk.type);
            return true;
        }
        if (s.reflectPhys) {
            // 铁架子这种同时写了 eleBlock 的：只免疫那一种，魔法来袭时不该亮
            if (s.blockBoth) return true;
            if (s.blockBoth) return true;
        if (s.eleBlock != null) return s.eleBlock.equals(ele);
            return true;   // 军体拳 / 太极拳：免疫任何伤害，什么都能挡
        }
        if (s.blockAllNonTrue) return !(atk != null && atk.trueDmg); // 路障：除真伤外全挡
        if (s.destroyOnDef && !s.reflectPhys) return true;
        if (s.eleBlock != null) return s.eleBlock.equals(ele);
        if (s.defOnly != null) return s.defOnly.equals(ele);
        if (s.dismantle || s.transferAll || s.shieldBy) return true;
        if (atk != null && atk.killMagic) return true; // 跑操音乐：任何防御牌都能挡下这一下
        if (s.dmg > 0) return "phys".equals(ele);   // 普通格挡只防物理
        return true;
    }

    // 命中后额外效果：自己摸牌 / 偷对方手牌 / 大鼻涕纸概率传染新冠
    private void applyHitExtras(final Player attacker, final Player defender, Skill skill) {
        if (skill != null && skill.healIfHit > 0 && attacker.hp > 0) {
            int before = attacker.hp;
            attacker.hp = Math.min(attacker.maxHp, attacker.hp + skill.healIfHit);
            if (attacker.hp > before) host.log(attacker.name + "抽了一管血，自己回了 " + (attacker.hp - before) + " 血");
        }
        // 水盆：极寒里泼出去的水当场结冰，把对方冻住控 N 回合
        if (skill.freezeCold > 0 && game.mode == 1 && defender != null && !defender.dead && defender.hp > 0) {
            if (defender.immuneControl) {
                host.log(defender.name + "本回合无法被控，冰没冻住人");
            } else {
                defender.controlled = true;
                defender.coldControl = true;
                defender.controlSkipped = false;
                defender.ctrlStacks += skill.freezeCold;
                host.log("【水盆】一盆水泼出去在极寒里当场结冰，" + defender.name + "被冻在冰里 "
                        + skill.freezeCold + " 回合不能出牌");
                if (defender.isRemote) sendControlTo(defender, skill.freezeCold, true);
            }
        }
        if (skill.infectPct > 0 && defender != null && !defender.dead && defender.hp > 0) {
            if (game.rng.nextInt(100) < skill.infectPct) {
                if (defender.virus > 0) {
                    host.log("大鼻涕纸糊了一脸！" + defender.name + "本来就在咳，接着咳");
                } else {
                    grantVirus(defender, attacker);
                }
            } else {
                host.log("大鼻涕纸糊在" + defender.name + "衣服上了，没感染上");
            }
        }
        if (skill.snowman > 0) {
            defender.snowmanLeft = skill.snowman;
            host.log(defender.name + "被扬成了雪人！");
        }
        if (skill.drawOnHit > 0) {
            game.drawCards(attacker, skill.drawOnHit);
            host.log(attacker.name + "命中后摸了" + skill.drawOnHit + "张牌");
        }
        if (skill.steal) {
            // 打谁偷谁：偷的是这次被打中的人，不是随便挑一个对手
            Player t = defender;
            if (t == null || t.hand.isEmpty()) { host.log("对方没手牌可偷"); return; }
            if (adminGuardEquip(t) != null) { host.log(attacker.name + "没有管理员权限偷牌！"); return; }
            CardDef c = t.hand.remove(game.rng.nextInt(t.hand.size()));
            attacker.hand.add(c);
            host.log(attacker.name + "顺手偷走了" + t.name + "的【" + c.name + "】");
            refillIfNeeded(t);
        }
        // #15 钓尺尺：命中后 N% 概率尺子碎片反弹，反噬出牌者自己
        if (skill.reflectSelfPct > 0 && attacker != null && !attacker.dead && attacker.hp > 0
                && game.rng.nextInt(100) < skill.reflectSelfPct) {
            int self = Math.max(1, skill.val);
            host.log(attacker.name + "的【钓尺尺】尺子碎片反弹，反噬自己 " + self + " 点！");
            applyDamage(attacker, attacker, self, "phys", false, new Callback() { public void done() {} });
        }
    }

    /** 被转移/替扛时，控制效果也跟着落到替他扛的人身上 */
    private void passControlTo(Player attacker, Player t, Skill sk) {
        if (t == null || sk == null) return;
        if (sk.withControl) { applyHitControl(attacker, t, sk); return; }
        if ("control".equals(sk.type)) {
            int turns = sk.ctrlTurns > 0 ? sk.ctrlTurns : 1;
            if (t.immuneControl) { host.log(t.name + "本回合无法被控，控制无效！"); return; }
            t.controlled = true;
            t.ctrlStacks += turns;
            t.coldControl = false; t.controlSkipped = false;
            t.ctrlBy = attacker;
            host.log(t.name + "被控制！共" + t.ctrlStacks + "回合不能出牌");
            if (t.isRemote) sendControlTo(t, turns, false);
        }
    }

    // 攻击附带控制：只有硬吃（防御牌没挡住）才被控；免疫控制时无效
    private void applyHitControl(Player defender, Skill skill) {
        applyHitControl(null, defender, skill);
    }

    private void applyHitControl(Player attacker, Player defender, Skill skill) {
        if (skill == null || !skill.withControl) return;
        if (skill.ctrlOnlyCold && game.mode != 1) return; // 控制仅极寒模式生效，其他模式不带控制
        if (defender.immuneControl) host.log(defender.name + "本回合无法被控，控制无效！");
        else {
            // 附带控制同样叠加：已有控制回合数不累减；拍晕这类可以一次控多回合
            int turns = skill.ctrlTurns > 0 ? skill.ctrlTurns : 1;
            defender.controlled = true;
            defender.ctrlStacks += turns;
            defender.coldControl = false; defender.controlSkipped = false;
            defender.ctrlBy = attacker == null ? null : attacker;
            host.sfx("g:ctrl");
            host.log(defender.name + "被控" + defender.ctrlStacks + "回合不能出牌");
            if (defender.isRemote) sendControlTo(defender, turns, false);
        }
    }

    // 不防御：硬吃
    private void noDefense(final Player attacker, final Player defender, final CardDef atkCard,
                           final Skill skillIn, final int dmg, final String ele, final Callback cb) {
        game.addDiscard(atkCard);
        // 跑操音乐：没防御、也没免魔法防具兜着，就直接听死
        if (skillIn != null && skillIn.killMagic) {
            host.log(attacker.name + "的【" + atkCard.name + "】冲" + defender.name + "响起来了……");
            pendingKillMagic = true;
            applyDamage(defender, attacker, Math.max(1, defender.hp), "magic", false, new Callback() { public void done() {
                applyHitControl(defender, skillIn);
                applyHitExtras(attacker, defender, skillIn);
                cb.done();
            }});
            return;
        }
        if (skillIn.virus) grantVirus(defender, attacker);
        if (skillIn.dot != null) { defender.dot = skillIn.dot.turns; defender.dotVal = skillIn.dot.val; host.log(defender.name + "被红笔标记！"); }
        doDestroy(skillIn, defender);
        applyDamage(defender, attacker, dmg, ele, false, new Callback() { public void done() {
            applyHitControl(defender, skillIn);
            applyHitExtras(attacker, defender, skillIn);
            cb.done();
        }});
    }

    // 防御结算（处理各种防御类型）
    private void resolveDefense(final Player attacker, final Player defender, final CardDef atkCard,
                                final Skill skillIn, final CardDef defCard, final Skill defSkill,
                                final int dmg, final String ele, final Callback cb) {
        host.showPlay(defender, defCard, true);
        host.sfx(defendSfxType(defSkill));
        // 被动出的防御牌也记为上次出的牌，钟表可拿回
        defender.notePlayed(defCard);

        // 跑操音乐：转移/替扛类防御牌真的把「听死」甩给别人；其余防御牌挡下就完全没事
        if (skillIn != null && skillIn.killMagic) {
            pendingKillMagic = false;
            if (defSkill != null && (defSkill.transferAll || defSkill.shieldBy)) {
                transferOrShield(attacker, defender, atkCard, defCard, defSkill, skillIn, dmg, ele, cb,
                                 defSkill.transferAll);
                return;
            }
            if (defSkill != null && defSkill.randomTransfer) {
                List<Player> cands = game.aliveOthers(defender);
                game.addDiscard(atkCard);
                game.addDiscard(defCard);
                if (cands.isEmpty()) {
                    host.log(defender.name + "的【" + defCard.name + "】没别人可甩，听死还是落在自己头上");
                    applyKillMagic(defender, attacker, new Callback() { public void done() { host.post(wrap(cb), 700); } });
                    return;
                }
                final Player t = cands.get(game.rng.nextInt(cands.size()));
                host.log(defender.name + "的【" + defCard.name + "】把《" + atkCard.name + "》甩给了" + t.name);
                applyKillMagic(t, attacker, new Callback() { public void done() { host.post(wrap(cb), 700); } });
                return;
            }
            game.addDiscard(atkCard);
            game.addDiscard(defCard);
            host.log(defender.name + "用【" + defCard.name + "】挡下了【" + atkCard.name + "】，没被听死");
            host.post(wrap(cb), 500);
            return;
        }

        // 铁实心球（noBlock）：普通防御牌当场砸碎；路障这类全防牌拦得住，不砸碎
        if (skillIn != null && skillIn.noBlock && !(defSkill != null && defSkill.blockAllNonTrue)) {
            game.addDiscard(atkCard);
            game.addDiscard(defCard);
            host.log(defender.name + "的【" + defCard.name + "】被【" + atkCard.name + "】砸碎了，挡不住");
            doDestroy(skillIn, defender);
            applyDamage(defender, attacker, dmg, ele, false, new Callback() { public void done() {
                if (defender.hp <= 0) host.log(defender.name + "被砸死了");
                applyHitControl(defender, skillIn);
                applyHitExtras(attacker, defender, skillIn);
                host.post(wrap(cb), 500);
            }});
            return;
        }

        // 被套麻袋：攻击牌砍碎麻袋 / 打飞牌打飞麻袋；破袋后这次攻击照常打到身上
        if (defender.bagged && canBagBreak(defCard)) {
            defender.bagged = false;
            game.addDiscard(defCard);
            if (defCard.hasAttack()) host.log(defender.name + "用【" + defCard.name + "】砍碎了麻袋！");
            else host.log(defender.name + "用【" + defCard.name + "】打飞了麻袋！");
            noDefense(attacker, defender, atkCard, skillIn, dmg, ele, cb);
            return;
        }

        // 装备牌被动打出（静音耳机 / 口罩 / 疫苗 / 墨镜）：跟原版 1.5.1 一样只挡这一下，不进战场、直接进弃牌堆
        if ("equip".equals(defSkill.type)) {
            // 跟我跑被动翻出（没穿戴）：伤害转给自选的另一个人，同名字盖章；牌进弃牌堆
            if ("genwopaoArmor".equals(defSkill.eq)) {
                transferOrShield(attacker, defender, atkCard, defCard, defSkill, skillIn, dmg, ele, cb, true);
                return;
            }
            int block = "magic".equals(ele) ? dmg : Math.min(1, dmg);
            game.addDiscard(atkCard); game.addDiscard(defCard);
            if ("magic".equals(ele)) {
                host.log(defender.name + "用【" + defCard.name + "】挡住了这次魔法攻击！");
                if (skillIn.virus && defender.virus > 0) defender.virus = 0;
            } else {
                host.log(defender.name + "用【" + defCard.name + "】挡了" + block + "点物理伤害");
            }
            final int remaining = dmg - block;
            if (remaining > 0) {
                applyDamage(defender, attacker, remaining, ele, false, new Callback() { public void done() {
                    doDestroy(skillIn, defender);
                    if (block <= 0) applyHitControl(defender, skillIn);
                    applyHitExtras(attacker, defender, skillIn);
                    host.post(wrap(cb), 500);
                }});
            } else {
                host.log("攻击被化解");
                host.post(wrap(cb), 700);
            }
            return;
        }

        // 禁止抽音：被动收了这次魔法，反手控对方一回合
        if (defSkill.controlAttackerOnDef && "magic".equals(ele)) {
            host.log(defender.name + "用禁止抽音把这次魔法伤害收了，反手控住" + attacker.name + "一回合");
            game.addDiscard(atkCard); game.addDiscard(defCard);
            if (attacker.immuneControl) host.log(attacker.name + "本回合无法被控，控制无效！");
            else {
                attacker.controlled = true;
                attacker.ctrlStacks += 1;
                attacker.coldControl = false; attacker.controlSkipped = false;
                host.log(attacker.name + "被控" + attacker.ctrlStacks + "回合不能出牌");
                if (attacker.isRemote) sendControlTo(attacker, 1, false);
            }
            host.post(wrap(cb), 700); return;
        }
        // 螺丝刀拆解
        if (defSkill.dismantle) {
            host.log(defender.name + "用螺丝刀拆掉了" + attacker.name + "的【" + atkCard.name + "】！");
            game.addDiscard(atkCard); game.addDiscard(defCard);
            host.post(wrap(cb), 700); return;
        }
        // 暴起的狼：手动放出直接劈死来源（真伤，无视防御），但这次攻击的伤害照常落到自己身上
        if (defSkill.wolfExecute) {
            if (game.mode == 1) {
                // 极寒模式：狼被冻死，劈不出来；牌弃掉，这次伤害照常落到自己身上，等于白打
                host.log(defender.name + "的暴起的狼在极寒里被冻死了，劈不出来！");
                game.addDiscard(defCard);
                applyDamage(defender, attacker, dmg, ele, false, new Callback() { public void done() {
                    host.post(wrap(cb), 500);
                }});
                return;
            }
            host.log(defender.name + "放出暴起的狼，直接劈死" + attacker.name + "！");
            game.addDiscard(defCard);
            wolfExecuteKill(attacker, defender);
            applyDamage(defender, attacker, dmg, ele, false, new Callback() { public void done() {
                host.post(wrap(cb), 500);
            }});
            return;
        }
        // 疫苗应急：清除自身所有负面效果；魔法伤害直接免疫，物理挡不住
        if ("special_vaccine".equals(defSkill.defMode)) {
            purgeNegatives(defender);
            if ("magic".equals(ele)) {
                host.log(defender.name + "用疫苗免疫了魔法攻击，并清除了身上所有负面状态！");
                game.addDiscard(atkCard); game.addDiscard(defCard);
                host.post(wrap(cb), 700); return;
            }
            host.log(defender.name + "用疫苗清除了所有负面状态，但疫苗挡不住物理伤害！");
            game.addDiscard(atkCard); game.addDiscard(defCard);
            doDestroy(skillIn, defender);
            applyDamage(defender, attacker, dmg, ele, false, new Callback() { public void done() {
                host.post(wrap(cb), 500);
            }});
            return;
        }
        // 地球仪被动：本回合内不再受到伤害
        if (defSkill.roundInvincible) {
            defender.roundInvincible = true;
            host.log(defender.name + "打开地球仪，本回合内不会受到伤害！");
            game.addDiscard(atkCard); game.addDiscard(defCard);
            host.post(wrap(cb), 700); return;
        }
        // 开刃钢尺：被动砍碎对方一张手牌，挡住这次攻击
        if (defSkill.destroyOnDef && !defSkill.reflectPhys) {
            CardDef smashed = null;
            if (!attacker.hand.isEmpty()) {
                smashed = attacker.hand.remove(game.rng.nextInt(attacker.hand.size()));
                game.addDiscard(smashed);
            }
            if (smashed != null) host.log(defender.name + "用【" + defCard.name + "】砍碎了" + attacker.name + "的【" + smashed.name + "】！");
            else host.log(defender.name + "用【" + defCard.name + "】挡住了攻击，但对方没手牌可砍");
            refillIfNeeded(attacker);
            game.addDiscard(atkCard); game.addDiscard(defCard);
            host.post(wrap(cb), 700); return;
        }
        // 反打物理（军体拳/太极拳/铁架子）
        if (defSkill.reflectPhys && (defSkill.eleBlock == null || defSkill.eleBlock.equals(ele))) {
            int rv = defSkill.reflectVal > 0 ? defSkill.reflectVal : 1;
            host.log(defender.name + "用" + defCard.name + "免疫攻击，反打" + rv + "物理！");
            game.addDiscard(atkCard); game.addDiscard(defCard);
            if (defSkill.destroyOnDef && !attacker.hand.isEmpty()) {
                int di = game.rng.nextInt(attacker.hand.size());
                CardDef dc = attacker.hand.remove(di);
                game.addDiscard(dc);
                host.log(defender.name + "用军体拳打碎了" + attacker.name + "的【" + dc.name + "】！");
                refillIfNeeded(attacker);
            }
            final int frv = rv;
            host.post(new Runnable() { public void run() {
                applyDamage(attacker, defender, frv, "phys", false, cb);
            }}, 700);
            return;
        }
        // 校牌转移
        if (defSkill.transferAll) {
            transferOrShield(attacker, defender, atkCard, defCard, defSkill, skillIn, dmg, ele, cb, true);
            return;
        }
        // 罗博的鞋：伤害转给除自己以外的随机一个人
        if (defSkill.randomTransfer) {
            List<Player> cands = game.aliveOthers(defender);
            game.addDiscard(atkCard); game.addDiscard(defCard);
            if (cands.isEmpty()) {
                applyStatusEffects(defender, skillIn);
                applyDamage(defender, attacker, dmg, ele, false, new Callback() { public void done() { host.post(wrap(cb), 700); } });
                return;
            }
            final Player t = cands.get(game.rng.nextInt(cands.size()));
            host.log(defender.name + "的罗博的鞋把伤害甩给了" + t.name);
            final int tDmg = transferDmg(defender, dmg);
            if (tDmg != dmg) host.log("【田瑞的帽子】把转出去的伤害翻了倍：" + tDmg);
            applyStatusEffects(t, skillIn);
            applyDamage(t, attacker, tDmg, ele, false, new Callback() { public void done() { host.post(wrap(cb), 700); } });
            return;
        }
        // 跟我跑
        if (defSkill.shieldBy) {
            transferOrShield(attacker, defender, atkCard, defCard, defSkill, skillIn, dmg, ele, cb, false);
            return;
        }
        // dodge 闪避
        if ("dodge".equals(defSkill.defMode)) {
            lastDodged = true;
            // 风扇被动：吹飞对方一张手牌
            if (defSkill.sweepOnDef) {
                CardDef blown = null;
                if (!attacker.hand.isEmpty()) {
                    blown = attacker.hand.remove(game.rng.nextInt(attacker.hand.size()));
                    game.addDiscard(blown);
                }
                if (blown != null) host.log(defender.name + "用【" + defCard.name + "】吹飞了" + attacker.name + "的【" + blown.name + "】！");
                else host.log(defender.name + "用【" + defCard.name + "】挡住了攻击，但对方没手牌可吹");
                refillIfNeeded(attacker);
                game.addDiscard(atkCard); game.addDiscard(defCard);
                host.post(wrap(cb), 700); return;
            }
            if ("yunlu".equals(defCard.id)) {
                defender.dodgeCount = 3;
                host.log(defender.name + "韵律操！本回合和接下来2回合免疫对方伤害");
                game.addDiscard(atkCard); game.addDiscard(defCard);
                host.post(wrap(cb), 700); return;
            } else if ("wuzhongqiqi".equals(defCard.id)) {
                // 被动防御只免疫这次致死伤害，不附加永久+1、不复活；永久+1是另一个主动装备技能
                defender.wzFlagSafe = true;   // 五中战旗挡过致命伤：免死效果三中战旗抹不掉
                host.log(defender.name + "在致命一击前打出【五中战旗】，只挡这次伤害，不加伤害、不复活！");
                game.addDiscard(atkCard); game.addDiscard(defCard);
                host.post(wrap(cb), 700); return;
            } else {
                String v = dodgeVerb(defCard);
                if ("砍碎".equals(v)) {
                    host.log(defender.name + "用【" + defCard.name + "】砍碎了来袭的牌，攻击被挡掉！");
                } else {
                    String obj = "杀死".equals(v) ? "对方" : "攻击";
                    host.log(defender.name + "用【" + defCard.name + "】" + v + "了" + obj + "！");
                }
                if (skillIn.virus && defender.virus > 0) { defender.virus = 0; }
                game.addDiscard(atkCard); settleDodgeCard(defender, defCard, defSkill);
                host.post(wrap(cb), 700); return;
            }
        }

        // 计算格挡量
        int block = 0; boolean blocked = false;
        if (defSkill.blockAllNonTrue && !(skillIn != null && skillIn.trueDmg)) {
            block = dmg; blocked = true;
            host.log(defender.name + "的【" + defCard.name + "】把这一下全挡了！");
        } else if (defSkill.blockBoth) { block = dmg; blocked = true; host.log(defender.name + "的【组合防爆盾】把这一下全挡了！"); }
        else if (defSkill.eleBlock != null) {
            if (defSkill.eleBlock.equals(ele)) { block = dmg; blocked = true; host.log(defender.name + "免疫了" + ("magic".equals(ele)?"魔法":"物理") + "攻击！"); }
            else host.log(defender.name + "的防具挡不住" + ("magic".equals(ele)?"魔法":"物理") + "伤害！");
        } else if (defSkill.defOnly != null) {
            if (defSkill.defOnly.equals(ele)) {
                block = Math.min(defSkill.dmg, dmg);
                host.log(defCard.name + "挡了" + block + "点" + ("phys".equals(ele) ? "物理" : "魔法") + "伤害");
            }
        } else if (!"phys".equals(ele) && defSkill.dmg > 0) {
            // 普通格挡（防御+N）只防物理：魔法伤害照打，格挡值不作数
            host.log(defCard.name + "是物理格挡，挡不住魔法伤害！");
        } else {
            block = Math.min(defSkill.dmg, dmg);
            host.log(defender.name + "挡了" + block + "点");
        }
        game.addDiscard(atkCard); game.addDiscard(defCard);
        // 空气清新剂：免疫魔法后反打
        if (defSkill.reflectMagicVal > 0 && "magic".equals(ele) && block > 0) {
            host.log(defender.name + "反打" + defSkill.reflectMagicVal + "点伤害！");
            applyDamage(attacker, defender, defSkill.reflectMagicVal, "magic", false, new Callback() { public void done() {} });
        }
        final int remaining = dmg - block;
        final boolean actuallyBlocked = block > 0;
        if (remaining > 0) {
            applyDamage(defender, attacker, remaining, ele, false, new Callback() { public void done() {
                doDestroy(skillIn, defender);
                // 防御牌真正挡住了才不被控；挡了 0 点等于没防，附带控制照常生效
                if (!actuallyBlocked) applyHitControl(defender, skillIn);
                applyHitExtras(attacker, defender, skillIn);
                host.post(wrap(cb), 500);
            }});
        } else {
            host.log("攻击被化解");
            // 完全挡住时，攻击附带的“消对方手牌”也不该生效（挡下来了就不算打中）
            host.post(wrap(cb), 700);
        }
    }

    // ===== 伤害结算 =====
    /** 跑操音乐：这一下是「听死」，不报伤害数字，没被挡就必死 */
    private boolean pendingKillMagic;

    /** 出牌即响的牌按 id 给分组；没专属音返回 null */
    private static String playVoiceGroup(String id) {
        if (id == null) return null;
        if ("jingboyu".equals(id) || "lianjiroudejingboyu".equals(id)) return "g:whale";
        if ("shengqidejingboyu".equals(id)) return "g:whale_angry";
        if ("qiche".equals(id)) return "g:qiche";
        if ("hanjiaxiaomao".equals(id)) return "g:cat";
        if ("hanjialaoshu".equals(id)) return "g:mouse";
        if ("shiyongxiaosuda".equals(id) || "chaojixiaosuda".equals(id) || "sanzhuangxiaosuda".equals(id)) return "g:suda";
        // 拖拉机 / 屎一样的铲车：共用同一组载具引擎音，出牌即响，造不造成伤害都放
        if ("tuolaji".equals(id) || "chanche".equals(id)) return "g:jiajia";
        return null;
    }

    /** 按「本次伤害用的牌名」挑专属命中音分组；没有专属音返回 null 走通用物理/魔法音 */
    private static String weaponSfxGroup(String weapon) {
        if (weapon == null || weapon.isEmpty()) return null;
        if (weapon.contains("鞭炮")) return "g:bianpao";
        if (weapon.contains("汽水")) return "g:qishui";          // 大连汽水·屁 / 大连汽水·炸
        if (weapon.contains("手雷")) return "g:shoulei";          // 玉面手雷王
        if (weapon.contains("足球") || weapon.contains("足王")) return "g:ball_hit";
        if (weapon.contains("暴起的狼") || weapon.equals("狼")) return "g:wolf";
        if (weapon.contains("铁水杯")) return "g:tieshui";
        return null;
    }

    /** 元素判定：魔法伤害走魔法命中音，其余走物理命中音 */
    private static boolean magicEle(String ele) { return "magic".equals(ele); }

    /** 防御音三分：闪避 / 转移替扛反弹（软防）/ 其余硬挡（格挡） */
    private static String defendSfxType(Skill defSkill) {
        if (defSkill == null) return "defend_block";
        if ("dodge".equals(defSkill.defMode) || defSkill.passiveDodge) return "defend_dodge";
        if (defSkill.transferAll || defSkill.shieldBy || defSkill.randomTransfer
                || defSkill.reflect || defSkill.reflectPhys) return "defend_soft";
        return "defend_block";
    }

    public void applyDamage(final Player target, final Player source, int rawDmg, String ele,
                            boolean isAOE, final Callback cb) {
        final boolean killNow = pendingKillMagic;
        pendingKillMagic = false;
        if (rawDmg <= 0) { cb.done(); return; }
        // 本次伤害用的是哪张牌：进了这个方法就取走，中途被挡掉也不会把牌名留给后面的毒伤/反伤
        final String weaponNow = pendingWeapon;
        final boolean wasShovel = pendingShovel;
        pendingWeapon = null;
        pendingShovel = false;
        // 锹类攻击：雪雕被铲走，它提供的普通物理防御一并失效
        if (wasShovel && target != null && hasEquipId(target, "xuediao")) {
            CardDef xd = null;
            for (CardDef e : target.equips) if (e != null && "xuediao".equals(e.id)) { xd = e; break; }
            removeEquip(target, "xuediao");
            if (xd != null) {
                for (Skill sk : xd.skills) if ("equip".equals(sk.type)) { clearEquipBuff(target, sk); break; }
            }
            host.log(target.name + "的【雪雕】被锹铲走了，防御失效！");
            host.render();
        }
        // 河流战争：还骑在鲸博鱼背上就挨打——它翻脸把骑手摔下去，再喷水呲打人的那个
        // 只有"还在往岛上骑"（被鱼拖着的那一回合）才会被甩下来；到了岛就不触发
        if (game.mode == 6 && target != null && target.riverRiding && target.controlled
                && source != null && source != target) {
            whaleRage(target, source);
        }

        // 尺子碎片：挡下这次伤害并原样弹回去，碎片立刻碎掉（放最前面，任何伤害路径都要经过这里）
        if (hasEquipId(target, "chizisuipian") && source != null && source != target && rawDmg > 0) {
            removeEquip(target, "chizisuipian");
            host.log(target.name + "的尺子碎片反弹了" + rawDmg + "点伤害给" + source.name + "，碎片碎了！");
            host.render();
            applyDamage(source, target, rawDmg, ele, false, new Callback() { public void done() {} });
            cb.done();
            return;
        }

        // 跟我跑：受伤害没防住时，原样反弹给打你的人一次，跑完掉一件（可叠加，剩下的继续留场）
        if (equipByEq(target, "genwopaoArmor") != null && source != null && source != target && rawDmg > 0) {
            removeOneEquip(target, "genwopaoArmor");
            host.log(target.name + "的跟我跑把" + rawDmg + "点伤害反弹回给" + source.name + "，跟我跑掉了！");
            host.render();
            applyDamage(source, target, rawDmg, ele, false, new Callback() { public void done() {} });
            cb.done();
            return;
        }

        // 大连汽水·屁：任何伤害（物理/魔法/真伤/群伤/致命）都免疫，转成魔法打给除自己外所有人
        if (target.reflectAllMagic > 0) {
            host.log(target.name + "的大连汽水·屁" + (isAOE ? "把群伤" : "把伤害")
                    + "转成魔法打给所有人，自己一点没受伤！");
            List<Player> others = new ArrayList<Player>();
            for (Player p : game.players) if (p != target && p.hp > 0) others.add(p);
            for (Player o : others) {
                // 双方都放着屁：屁对屁互相抵消，谁也不受伤害
                if (o.reflectAllMagic > 0) {
                    host.log(o.name + "也放着屁，屁对屁互相抵消，没受伤害！");
                    continue;
                }
                // 370安全卫士：屁属于魔法伤害，同样无限免疫
                if (adminGuardEquip(o) != null) {
                    host.log(o.name + "的370安全卫士挡住了大连汽水的屁！");
                    continue;
                }
                applyDamage(o, source, rawDmg, "magic", true, new Callback() { public void done() {} });
            }
            cb.done();
            return;
        }

        // 罗博的鞋：免疫这次伤害，按规则甩给别人，鞋随后消失
        if (hasEquipId(target, "luobodixie")) {
            removeEquip(target, "luobodixie");
            List<Player> cands = game.aliveOthers(target);
            if (cands.isEmpty()) { cb.done(); return; }
            Player t = null;
            // 1) 伤害能斩杀的低血量玩家：转给最残的那个
            Player killable = null;
            for (Player p : cands) {
                if (rawDmg >= p.hp && (killable == null || p.hp < killable.hp)) killable = p;
            }
            if (killable != null) t = killable;
            // 2) 斩不了：还给攻击者；攻击者不在就给仇恨值最高的人
            if (t == null && source != null && source != target && source.hp > 0 && !source.dead) t = source;
            if (t == null) {
                int hateVal = -1;
                for (Player p : cands) {
                    Integer h = target.hate.get(p);
                    int v = h == null ? 0 : h;
                    if (v > hateVal) { hateVal = v; t = p; }
                }
            }
            if (t == null) t = cands.get(game.rng.nextInt(cands.size()));
            if (dmgRedirectDepth >= 3) {
                host.log(target.name + "的罗博的鞋转不动了，这一下自己吃");
            } else {
                host.log(target.name + "的罗博的鞋把伤害甩给了" + t.name);
                dmgRedirectDepth++;
                // 跑操音乐的听死也跟着甩过去，别变成普通伤害
                if (killNow) pendingKillMagic = true;
                try { applyDamage(t, source, rawDmg, ele, false, cb); } finally { dmgRedirectDepth--; }
                return;
            }
        }

        // 地球仪：本回合免疫所有伤害
        if (target.roundInvincible) {
            host.log(target.name + "处于无视伤害状态，这次伤害被挡掉！");
            cb.done();
            return;
        }

        // 暴起的狼（被动防御牌，留在手牌）：受到大于3点伤害时直接劈死来源（真伤，无视防御，一击必死）
        // 极寒模式：狼被冻死，劈不出来，反咬失效
        if (game.mode != 1 && hasHandId(target, "baoqidelang") && source != null && source != target && rawDmg > 3
                && dmgRedirectDepth < 3) {
            host.log(target.name + "的暴起的狼被激怒，直接劈死" + source.name + "！");
            wolfExecuteKill(source, target);
        }

        // 370安全卫士：魔法伤害无限挡（不消耗、不消失）
        if (!trueDamageNow && "magic".equals(ele) && adminGuardEquip(target) != null) {
            host.log(target.name + "的370安全卫士挡住了魔法伤害！");
            cb.done();
            return;
        }

        // 疫苗/免疫魔法装备：魔法气体（大连汽水·屁、隔夜冰红茶）也能被魔法防具挡住
        if (!trueDamageNow && target.immunoMagic > 0 && "magic".equals(ele)) {
            host.log(target.name + "的疫苗免疫了魔法伤害！");
            cb.done();
            return;
        }
        // 静音耳机：兜底路径同样免疫魔法，物理不掉电
        if (!trueDamageNow && target.headphoneMagic > 0 && "magic".equals(ele)) {
            host.log(target.name + "的静音耳机挡住了魔法伤害！");
            cb.done();
            return;
        }

        // 装备在战场的口罩：魔法全免（兜底路径），被魔法打中才脱落，物理抵消1点
        if (!trueDamageNow && hasKouzhaoEquip(target)) {
            if ("magic".equals(ele)) {
                consumeMaskMagic(target, source);
                cb.done(); return;
            }
            if ("phys".equals(ele) && rawDmg > 0) {
                rawDmg = Math.max(0, rawDmg - 1);
                host.log(target.name + "的口罩抵消了1点物理伤害！");
            }
        }
        // 墨镜兜底：魔法伤害免疫一次，掉一件；物理不挡
        if (!trueDamageNow && "magic".equals(ele) && equipByEq(target, "mojingArmor") != null) {
            removeOneEquip(target, "mojingArmor");
            host.log(target.name + "的墨镜挡住了这一下魔法，墨镜掉了！");
            cb.done(); return;
        }
        // 极寒：雪人受到物理伤害×2
        if (game.mode == 1 && target.snowmanLeft > 0 && "phys".equals(ele)) {
            rawDmg = rawDmg * 2;
            host.log(target.name + "是雪人，物理伤害翻倍！");
        }

        // 大秦·楚汉：永久物理防御（受攻击也永不减少），先于防具结算
        if (!trueDamageNow && "phys".equals(ele) && target.permPhysBlock > 0 && rawDmg > 0) {
            int absorbed = Math.min(target.permPhysBlock, rawDmg);
            rawDmg -= absorbed;
            host.log(target.name + "永久防御+" + target.permPhysBlock + " 抵消了" + absorbed + "点物理伤害！");
        }

        // 校服/防具：多件防御值叠加，防御+N 抵消 N 点物理伤害
        if (!trueDamageNow && "phys".equals(ele) && target.physBlock > 0 && rawDmg > 0) {
            int absorbed = Math.min(target.physBlock, rawDmg);
            rawDmg -= absorbed;
            target.physBlock -= absorbed;
            host.log(target.name + "防御+" + (target.physBlock + absorbed) + " 抵消了" + absorbed + "点物理伤害！");
            // 按吸收点数扣除对应防具装备
            int left = absorbed;
            for (int i = target.equips.size() - 1; i >= 0 && left > 0; i--) {
                CardDef ec = target.equips.get(i);
                int val = blockVal(ec);
                if (val <= 0) continue;
                if (isPersistEquip(ec)) continue;   // 永久防具不消失
                boolean isTruck = "chanche".equals(ec.id) || "chanchehong".equals(ec.id);
                int remain = isTruck ? target.chancheBlock : val;
                if (remain <= left) {
                    target.equips.remove(i);
                    game.addDiscard(ec);
                    left -= remain;
                    if (isTruck) {
                        target.chancheBlock = 0;
                        host.log(ec.name + "被打坏了，铲雪保暖也失效了！");
                    } else {
                        host.log(ec.name + "消失了！");
                    }
                } else {
                    if (isTruck) target.chancheBlock -= left;
                    left = 0;
                }
            }
            recomputeImmuneCold(target);
        }

        if (killNow) {
            // 跑操音乐：没被挡住就直接听死，不写伤害数字，不看血量多少
            target.hp = 0;
            host.hitImpact(source, target, 1);
            host.sfx("kill");
            host.log((source == null || source == target ? "" : source.name + "把") + target.name + "听死了！");
        } else {
            target.hp = Math.max(0, target.hp - (rawDmg));
            if (rawDmg > 0) target.totalTakenDmg += rawDmg;   // #12 软尺：累计受伤（加伤 = 累计受伤 ÷ 2）
            host.floatDamage(target, rawDmg);
            if (rawDmg > 0) host.hitImpact(source, target, rawDmg);
            boolean lethalHit = target.hp <= 0;
            if (lethalHit) {
                host.sfx("kill");
            } else if (trueDamageNow) {
                // 真伤音已在 handleTrueDmg 里播过，这里不重复
            } else {
                String cardGrp = weaponSfxGroup(weaponNow);
                host.sfx(cardGrp != null ? cardGrp : (magicEle(ele) ? "hit_magic" : "hit_phys"));
            }
            host.log(target.name + "受" + rawDmg + "伤害！剩" + Math.max(0, target.hp) + "血");
        }
        // 项羽血被打到 3 点以下立刻乌江自刎（不等下一次结算检查）
        if (target.xiangyu && target.hp > 0 && target.hp < 3) {
            host.log("项羽只剩" + target.hp + "血，当场乌江自刎了！");
            target.hp = 0;
            target.deathKind = "self"; target.deathBy = null; target.deathWeapon = null;
        }
        // 记录仇恨：谁成功对我造成伤害，我优先找谁报仇
        if (source != null && source != target && rawDmg > 0 && !target.dead) {
            Integer h = target.hate.get(source);
            target.hate.put(source, (h == null ? 0 : h) + rawDmg);
        }

        // 竹节蛇 / 黄金竹节蛇：被攻击摸牌，摸完装备卸下消失
        if (target.ondraw) {
            int onDrawN = target.ondrawDraw > 1 ? target.ondrawDraw : 1;
            CardDef snakeEquip = ondrawEquip(target);
            boolean persist = snakeEquip != null && hasPersist(snakeEquip);
            if (persist) {
                game.drawCards(target, onDrawN);
                host.log(target.name + "的【" + snakeEquip.name + "】触发摸" + onDrawN + "张牌，装备留在身上");
            } else {
                target.ondraw = false;
                target.ondrawDraw = 0;
                removeOndrawEquip(target);
                game.drawCards(target, onDrawN);
                String snakeName = snakeEquip != null ? snakeEquip.name : "竹节蛇";
                host.log(target.name + "的【" + snakeName + "】触发摸" + onDrawN + "张牌后消失！");
            }
            host.render();
        }
        // 司母戒顶：这一局第一次死满血复活（血上限不变）
        if (target.hp <= 0 && target.reviveReady && !game.gameOver) {
            target.reviveReady = false;
            target.hp = target.maxHp;
            target.dead = false;
            target.deathBy = null;
            target.deathWeapon = null;
            target.deathKind = null;
            host.log("【司母戒顶】顶住了！" + target.name + "满血复活（" + target.hp + "/" + target.maxHp + "）");
        }
        // 五中战旗复活（免死一次）：局已结算结束后不再让迟到的复活把出局者拉回，避免结算时场上又冒出活人
        if (target.hp <= 0 && target.deathsave && !game.gameOver) {
            target.deathsave = false;
            target.hp = 1;
            target.dead = false;
            target.deathBy = null;
            target.deathWeapon = null;
            target.deathKind = null;
            host.log(target.name + "复活！剩1血");
        }
        // 记下致命一击的来源，出局时好写“被谁用什么打死”
        // 只认别人打的：自己炸自己 / 中毒 / 反伤这类没有明确凶手的，清空旧记录，避免结算时张冠李戴
        if (target.hp <= 0) {
            if (source != null && source != target) {
                target.deathBy = source.name;
                target.deathWeapon = weaponNow;
                target.deathKind = "attack";
                boolean killerAlive = !source.dead && source.hp > 0;
                // #28 召唤生物被打死：击杀者获得既定奖励牌（城南老虎），外加额外掉落的五星牌
                if (target.beast && target.beastRewardId != null && killerAlive) {
                    CardDef rp = CardLibrary.byId(target.beastRewardId);
                    if (rp != null) {
                        source.hand.add(new CardDef(rp.id, rp.name, rp.stars, rp.skills));
                        host.log(source.name + "打死了" + target.name + "，获得一只【" + rp.name + "】！");
                    }
                    if (target.beastBonusCount > 0) {
                        List<CardDef> bonus = randomBonusByStars(target.beastBonusStars, target.beastBonusCount);
                        for (CardDef b : bonus) source.hand.add(b);
                        if (!bonus.isEmpty()) host.log(target.name + " 掉落 " + bonus.size() + " 张五星牌，被 " + source.name + " 捡走！");
                    }
                } else if (!target.beast && killerAlive && !target.hand.isEmpty()) {
                    // 舔包：凶手把死者全部手牌拿走（召唤生物没有手牌，不舔）
                    int n = target.hand.size();
                    List<CardDef> looted = new ArrayList<CardDef>();
                    for (int i = n - 1; i >= 0; i--) looted.add(target.hand.remove(i));
                    source.hand.addAll(looted);
                    host.lootCards(target, source, looted);
                    host.log(source.name + " 打死 " + target.name + "，舔走全部手牌（" + n + " 张）！");
                }
            } else {
                target.deathBy = null;
                target.deathWeapon = null;
                target.deathKind = null;
            }
        }
        // 致命一击的 kill 音效已在上面播放；立即结算死亡（避免血量0还能出牌）
        checkWin();
        cb.done();
    }

    private boolean hasEquipId(Player p, String id) {
        if (p == null || p.equips == null) return false;
        for (CardDef e : p.equips) if (e != null && id.equals(e.id)) return true;
        return false;
    }

    /** 暴起的狼：直接劈死目标（真伤，绕过防具/免伤，伤害取当前血量；最多嵌套 3 层防自爆） */
    private void wolfExecuteKill(final Player victim, final Player source) {
        if (victim == null || victim.dead || victim.hp <= 0) return;
        if (dmgRedirectDepth >= 3) return;
        dmgRedirectDepth++;
        boolean oldTrue = trueDamageNow;
        trueDamageNow = true;
        try {
            applyDamage(victim, source, Math.max(1, victim.hp), "phys", false,
                    new Callback() { public void done() { } });
            if (victim.dead || victim.hp <= 0) victim.deathKind = "wolf";
        } finally {
            trueDamageNow = oldTrue;
            dmgRedirectDepth--;
        }
    }

    private boolean hasHandId(Player p, String id) {
        if (p == null || p.hand == null) return false;
        for (CardDef e : p.hand) if (e != null && id.equals(e.id)) return true;
        return false;
    }

    private void removeEquip(Player p, String id) {
        for (int i = p.equips.size() - 1; i >= 0; i--) {
            if (p.equips.get(i).id.equals(id)) {
                CardDef c = p.equips.remove(i);
                game.addDiscard(c);   // 装备消耗后进弃牌堆，不能丢
            }
        }
    }

    // ===== 控制结算 =====
    public void resolveControl(final Player attacker, final Player targetIn, final CardDef atkCard,
                               final Skill skill, final Callback cb) {
        currentPlayCard = atkCard;
        noteRound(atkCard);
        maybeSlip(attacker);
        // 极寒模式：铜线圈子打滑脱手，百分百捆不住人，出牌人自己滑倒被控一回合（被动，不占技能选项）
        if (skill.slipHp > 0 && game.mode == 1) {
            game.addDiscard(atkCard);
            attacker.controlled = true;
            attacker.ctrlStacks = Math.max(attacker.ctrlStacks + 1, 1);
            attacker.coldControl = false;
            attacker.controlSkipped = false;
            if (attacker.isRemote) sendControlTo(attacker, 1, false);
            host.log("【极寒】" + attacker.name + "脚下一滑，铜线圈子脱手摔在地上，自己把自己控了一回合");
            host.render();
            host.post(wrap(cb), 700); return;
        }
        // 铜线圈子：25% 线断了，控制失败、自己还被电
        if (skill.ctrlBreakPct > 0 && targetIn != null && !targetIn.immuneControl
                && game.rng.nextInt(100) < skill.ctrlBreakPct) {
            game.addDiscard(atkCard);
            host.log("线圈断了！" + attacker.name + "没捆住" + targetIn.name + "，自己还被电掉" + skill.ctrlBreakSelfDmg + "点血");
            loseHpDirect(attacker, skill.ctrlBreakSelfDmg, "铜线圈子漏电");
            checkWin();
            host.post(wrap(cb), 700); return;
        }
        // 五中红蓝校服：伪装期间别人控不了他
        if (targetIn != null && targetIn != attacker && targetIn.spyLeft > 0) {
            host.log(targetIn.name + "穿着校服混在敌方里，" + attacker.name + "找不到人，控制落空");
            game.addDiscard(atkCard);
            host.post(wrap(cb), 600); return;
        }
        // 大炮肥波：强制集火全局目标
        Player forced = forcedHateTarget(attacker);
        final Player target = forced != null ? forced : targetIn;
        // 已免疫控制（跑操等）：直接免疫，不弹防御窗
        if (target.immuneControl) {
            applyControl(attacker, target, atkCard, skill, cb);
            return;
        }
        // 联机：控制远程真人对手，防御（闪避）交给对方决策，本地等回传，不在自己这边弹防御窗
        if (target.isRemote && online && sender != null) {
            pendIsControl = true;
            pendDefAttacker = attacker; pendDefDefender = target;
            pendDefCard = atkCard; pendDefSkill = skill; pendDefCb = cb;
            host.log("等待 " + target.name + " 闪避控制...");
            org.json.JSONObject m = new org.json.JSONObject();
            try {
                m.put("t", "play");
                m.put("kind", "control");
                m.put("cardId", atkCard.id == null ? "" : atkCard.id);
                m.put("cardName", atkCard.name == null ? "" : atkCard.name);
                m.put("dmg", 0);
                m.put("ele", "phys");
                m.put("attacker", attacker.name);
                m.put("from", attacker.netSlot);
                m.put("target", target.netSlot);
                m.put("needDef", true);
            } catch (Exception e) {}
            sender.send(m.toString());
            final int token = ++defToken;
            host.post(new Runnable() { public void run() {
                if (token == defToken && pendDefCb != null) {
                    host.log("对方一直没响应，按没闪避处理");
                    if (pendDefDefender != null) onRemoteDef(0, pendDefDefender.netSlot);
                }
            }}, 15000);
            return;
        }
        // 玩家被控制：弹防御窗（只能dodge）；已经被控的人不能再防御/闪避
        if (target.controlled) {
            host.log(target.name + "被控住了，无法闪避控制！");
            applyControl(attacker, target, atkCard, skill, cb);
        } else if (!target.isAI) {
            host.askDefense(attacker, atkCard, skill, 0, new DefenseCallback() { public void chosen(CardDef defCard, Skill defSkill) {
                // #21 万能锁：只有万能开钥匙能解，其他防御牌一律挡不住
                if (skill.lockOnlyKey) {
                    if (defCard != null && "wannengkaiyaoshi".equals(defCard.id)) {
                        int idx = target.hand.indexOf(defCard);
                        if (idx >= 0) target.hand.remove(idx);
                        showDefenseCard(target, defCard);
                        game.addDiscard(atkCard); game.addDiscard(defCard);
                        host.log(target.name + "用万能开钥匙解开了" + attacker.name + "的万能锁！");
                        host.post(wrap(cb), 700);
                        return;
                    }
                    host.log(target.name + "的防御挡不住万能锁，只有万能开钥匙能解！");
                    applyControl(attacker, target, atkCard, skill, cb);
                    return;
                }
                // 螺丝刀拆解：把来袭的控制牌直接拆掉，控制随牌一起作废（原来漏了这一支，卡拆了但人还是被控）
                if (defCard != null && defSkill != null && defSkill.dismantle) {
                    int idx = target.hand.indexOf(defCard);
                    if (idx >= 0) target.hand.remove(idx);
                    showDefenseCard(target, defCard);
                    host.log(target.name + "用【" + defCard.name + "】拆掉了" + attacker.name + "的【" + atkCard.name + "】，控制被挡掉！");
                    game.addDiscard(atkCard); game.addDiscard(defCard);
                    host.post(wrap(cb), 700);
                    return;
                }
                if (defCard != null && defSkill != null && (defSkill.shieldBy || defSkill.transferAll)) {
                    // 跟我跑 / 校牌：连控制一起转给别人
                    int idx = target.hand.indexOf(defCard);
                    if (idx >= 0) target.hand.remove(idx);
                    showDefenseCard(target, defCard);
                    transferOrShield(attacker, target, atkCard, defCard, defSkill, skill, 0, "phys", cb, defSkill.transferAll);
                    return;
                }
                if (defCard != null && defSkill != null && "dodge".equals(defSkill.defMode)) {
                    int idx = target.hand.indexOf(defCard);
                    if (idx >= 0) target.hand.remove(idx);
                    showDefenseCard(target, defCard);
                    game.addDiscard(atkCard); settleDodgeCard(target, defCard, defSkill);
                    String vd = dodgeVerb(defCard);
                    if ("砍碎".equals(vd)) host.log(target.name + "用【" + defCard.name + "】砍碎了来袭的牌，控制被挡掉！");
                    else host.log(target.name + "用【" + defCard.name + "】" + vd + ("杀死".equals(vd) ? "了对方" : "") + "，控制被挡掉！");
                    host.post(wrap(cb), 700);
                } else {
                    applyControl(attacker, target, atkCard, skill, cb);
                }
            }});
        } else {
            // AI：70%用dodge
            CardDef dodge = null; int dodgeIdx = -1; Skill dodgeSkill = null;
            for (int i = 0; i < target.hand.size(); i++) {
                CardDef c = target.hand.get(i);
                if (game.mode == 1 && isColdDead(c)) continue;   // 极寒冻坏的牌挡不住，AI 不拿它防
                for (Skill s : c.skills) {
                    if ("def".equals(s.type) && "dodge".equals(s.defMode)) { dodge = c; dodgeIdx = i; dodgeSkill = s; break; }
                }
                if (dodge != null) break;
            }
            if (dodge != null && game.rng.nextDouble() < 0.7) {
                target.hand.remove(dodgeIdx);
                showDefenseCard(target, dodge);   // 防御牌要上战场显示出来
                game.addDiscard(atkCard); settleDodgeCard(target, dodge, dodgeSkill);
                String vx = dodgeVerb(dodge);
                if ("砍碎".equals(vx)) host.log(target.name + "用【" + dodge.name + "】砍碎了来袭的牌，控制被挡掉！");
                else host.log(target.name + "用【" + dodge.name + "】" + vx + ("杀死".equals(vx) ? "了对方" : "") + "，控制被挡掉！");
                host.post(wrap(cb), 700);
            } else {
                // AI 也可能用「跟我跑/校牌」把控制转给别人
                CardDef shield = null;
                for (int si2 = 0; si2 < target.hand.size() && shield == null; si2++) {
                    CardDef hc = target.hand.get(si2);
                    for (Skill s2 : hc.skills) {
                        if ("def".equals(s2.type) && (s2.shieldBy || s2.transferAll)) { shield = hc; break; }
                    }
                }
                if (shield != null && game.rng.nextDouble() < 0.5) {
                    target.hand.remove(shield);
                    showDefenseCard(target, shield);
                    Skill ds = shield.skills[0];
                    for (Skill ss : shield.skills) if ("def".equals(ss.type)) { ds = ss; break; }
                    transferOrShield(attacker, target, atkCard, shield, ds, skill, 0, "phys", cb, ds.transferAll);
                } else {
                    applyControl(attacker, target, atkCard, skill, cb);
                }
            }
        }
    }

    private void applyControl(Player attacker, Player target, CardDef atkCard, Skill skill, Callback cb) {
        game.addDiscard(atkCard);
        // 路灯：只有出牌的人自己是玩家时才摊他的对手手牌；看牌弹窗开着时流程暂停，关窗再继续
        final boolean lampBlocking = atkCard != null && "ludeng".equals(atkCard.id)
                && attacker != null && !attacker.isAI && attacker != target;
        if (atkCard != null && "ludeng".equals(atkCard.id)) {
            host.log("【路灯】照亮了" + target.name + "的手牌");
        }
        if (target.immuneControl) {
            host.log(target.name + "本回合无法被控，控制无效！");
        } else {
            int turns = skill.ctrlTurns > 0 ? skill.ctrlTurns : 1;
            target.controlled = true; target.coldControl = false;
            target.ctrlBy = attacker;
            // 多张控制牌控同一人：控制回合数叠加；新一层控制刷新连续忍耐计数，不算被无限续控
            target.ctrlStacks += turns;
            target.ctrlChain = 0;
            target.controlSkipped = false;
            if (skill.rewardAfterCtrl != null) {
                target.pendingReward = skill.rewardAfterCtrl;
                target.rewardPool = skill.toolRoomPool;
            }
            host.log(target.name + "被控制！共" + target.ctrlStacks + "回合不能出牌");
            if (target.isRemote) sendControlTo(target, turns, false);
            // 战损尺：控制的同时抽走对方一张手牌
            if (skill != null && skill.stealCard) doStealCard(attacker, target, skill);
        }
        if (lampBlocking) {
            host.showEnemyHand(target, "路灯", new Runnable() {
                public void run() { host.post(wrap(cb), 700); }
            });
        } else {
            host.post(wrap(cb), 700);
        }
    }

    /** 联机：把"被控"状态单向推给远程受害者本人，否则他本地不知道自己被控，照常出牌/防御 */
    private void sendControlTo(Player target, int stacks, boolean cold) {
        if (!online || sender == null || target == null || target.netSlot < 0) return;
        try {
            org.json.JSONObject m = new org.json.JSONObject();
            m.put("t", "ctrl");
            m.put("from", mySlot);
            m.put("target", target.netSlot);
            m.put("stacks", Math.max(1, stacks));
            m.put("cold", cold);
            sender.send(m.toString());
        } catch (Throwable ignored) {}
    }

    /** 联机：收到攻击方发来的"你被控了"，在本地自己身上挂上控制标记 */
    public void onRemoteControl(int fromSlot, int targetSlot, int stacks, boolean cold) {
        if (game.gameOver) return;
        if (targetSlot != mySlot) return;
        Player me = game.players.get(0);
        if (me == null || me.dead || me.hp <= 0) return;
        me.controlled = true;
        me.ctrlStacks = Math.max(me.ctrlStacks, Math.max(1, stacks));
        me.controlSkipped = false;
        me.coldControl = cold;
        host.log(me.name + "被远程控制！" + me.ctrlStacks + "回合不能出牌");
        host.render();
    }

    /**
     * 随机状态：头上能挂的标签全在池子里（新冠、防御+、永久防御+、复活、伤害+、伤害×2、
     * 免魔、口罩防魔、静音耳机、闪避、免控、无敌、伪装、滑倒、滑飞、红笔、屁、被控、睡觉）。
     * 保暖只从扫帚/铁锹/热帖/红蓝校服来，面包吃不出来了。
     * 强制选目标那一类（恶心/集火）不进池子，否则出牌时判定会被别人牵着走。
     * 西瓜面包、混口味饮料共用这一个池子。
     */
    private void grantRandomStatus(Player p) {
        int r = game.rng.nextInt(20);
        switch (r) {
            case 0:
                p.virus = 1;
                host.log(p.name + "染上了新冠！");
                break;
            case 1:
                p.physBlock += 1;
                host.log(p.name + "获得防御+" + p.physBlock + "！");
                break;
            case 2:
                p.permPhysBlock += 1;
                host.log(p.name + "获得永久防御+" + p.permPhysBlock + "！");
                break;
            case 3:
                p.deathsave = true;
                host.log(p.name + "获得复活一次！");
                break;
            case 4:
                p.bonusDmg += 1;
                host.log(p.name + "获得伤害+" + p.bonusDmg + "！");
                break;
            case 5:
                p.flatDmg += 1;
                host.log(p.name + "获得伤害+" + (p.bonusDmg + p.flatDmg) + "！");
                break;
            case 6:
                p.dmgX2 = true;
                host.log(p.name + "获得伤害×2！");
                break;
            case 7:
                p.immunoMagic += 3;
                host.log(p.name + "获得免魔" + p.immunoMagic + "！");
                break;
            case 8:
                p.headphoneMagic += 3;
                host.log(p.name + "获得免魔" + p.headphoneMagic + "（静音耳机）！");
                break;
            case 9:
                p.maskMagic = 1;
                host.log(p.name + "获得口罩防魔！");
                break;
            case 10:
                p.dodgeCount += 1;
                host.log(p.name + "获得闪避！");
                break;
            case 11:
                p.immuneControl = true;
                host.log(p.name + "获得免控！");
                break;
            case 12:
                p.roundInvincible = true;
                host.log(p.name + "获得无敌（这一回合免伤）！");
                break;
            case 13:
                p.spyLeft += 2;
                host.log(p.name + "获得伪装" + p.spyLeft + "！");
                break;
            case 14:
                p.slipLeft += 2;
                host.log(p.name + "获得滑倒" + p.slipLeft + "！");
                break;
            case 15:
                p.curseSlideLeft += 2;
                host.log(p.name + "获得滑飞" + p.curseSlideLeft + "！");
                break;
            case 16:
                p.dot = 3; p.dotVal = 1;
                host.log(p.name + "获得红笔" + p.dot + "！");
                break;
            case 17:
                p.reflectAllMagic += 1;
                host.log(p.name + "获得屁" + p.reflectAllMagic + "（魔法反弹）！");
                break;
            case 18:
                p.controlled = true; p.coldControl = false;
                p.ctrlStacks += 1; p.controlSkipped = false;
                host.log(p.name + "被自己控住" + p.ctrlStacks + "回合，下一回合不能出牌！");
                break;
            default:
                p.sleep = true;
                host.log(p.name + "睡着了！");
                break;
        }
    }

    /** 被控结束后触发的延迟奖励 */
    /** 钓瓶尺：解控结束后把瓶子里的牌倒进手牌 */
    private void dumpBottle(Player p) {
        if (p == null || p.bottleCards.isEmpty()) return;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < p.bottleCards.size(); i++) {
            CardDef c = p.bottleCards.get(i);
            p.hand.add(c);
            if (i > 0) sb.append(" ");
            sb.append("【").append(c.name).append("】");
        }
        int n = p.bottleCards.size();
        p.bottleCards.clear();
        host.log(p.name + "解开控制，把瓶子倒过来，倒出" + n + "张牌：" + sb);
    }

    private void firePendingReward(Player p) {
        dumpBottle(p);
        if (p.pendingReward == null) return;
        String rw = p.pendingReward;
        p.pendingReward = null;
        if ("juan".equals(rw)) {
            String cid = game.rng.nextBoolean() ? "kaohaoyingyuxiaojuan" : "yingyu";
            CardDef proto = CardLibrary.byId(cid);
            if (proto != null) {
                p.hand.add(new CardDef(proto.id, proto.name, proto.stars, proto.skills));
                host.log(p.name + "获得了【" + proto.name + "】");
            }
        } else if ("toolroom".equals(rw)) {
            List<String> pool = new ArrayList<String>();
            if (p.rewardPool != null) for (String s : p.rewardPool.split(",")) if (CardLibrary.byId(s.trim()) != null) pool.add(s.trim());
            p.rewardPool = null;
            if (!pool.isEmpty()) {
                String cid = pool.get(game.rng.nextInt(pool.size()));
                CardDef proto = CardLibrary.byId(cid);
                p.hand.add(new CardDef(proto.id, proto.name, proto.stars, proto.skills));
                host.log(p.name + "从工具房摸出了【" + proto.name + "】");
            }
        } else if ("tuzhu".equals(rw)) {
            List<Player> os = game.aliveOthers(p);
            if (!os.isEmpty()) {
                Player t = rewardHitTarget.remove(p);
                if (t == null || t.dead || t.hp <= 0) t = os.get(game.rng.nextInt(os.size()));
                host.log(p.name + "挣脱束缚，对" + t.name + "造成3点真伤！");
                applyDamage(t, p, 3, "phys", false, new Callback() { public void done() {} });
            }
        } else if ("stool3".equals(rw)) {
            // #20 米奇妙妙屋：被关的人控满三回合结束后，获得 3 张长在桌子上的凳子
            CardDef proto = CardLibrary.byId("zhuozishangdengzi");
            if (proto != null) {
                for (int i = 0; i < 3; i++) p.hand.add(new CardDef(proto.id, proto.name, proto.stars, proto.skills));
                host.log(p.name + "从米奇妙妙屋出来，获得 3 张【" + proto.name + "】");
            }
        } else if ("jiangtaixin".equals(rw)) {
            // 讲台（旧）以旧换新：自己控一回合，被控结束后才发一张新的讲台
            CardDef proto = CardLibrary.byId("jiangtaixin");
            if (proto != null) {
                p.hand.add(new CardDef(proto.id, proto.name, proto.stars, proto.skills));
                host.log(p.name + "以旧换新换到了【" + proto.name + "】");
            }
        }
    }

    // ===== 功能牌 =====
    private void applyQinFunc(Player self, Player t, Skill skill, CardDef usedCard) {
        if (skill.sgNoDraw) {
            t.noDrawTurns = 1;
            host.log(self.name + "打出【兵粮寸断】：" + t.name + "下个自己的回合不补牌、也摸不了牌");
        }
        if (skill.sgBorrow) {
            // 逼 t 立刻砍另一个人（真伤，防不住）；前 5 回合不能逼蜀吴互砍
            List<Player> cand = new ArrayList<Player>();
            for (Player o : game.alivePlayers()) {
                if (o == self || o == t) continue;
                if (game.mode == 7 && sgAllyLock() && sgAllied(t, o)) continue;
                // 三国：别逼人砍自己队友（魏砍魏、蜀砍蜀、吴砍吴）
                if (game.mode == 7 && !game.bagongStarted && t.team != null && t.team.equals(o.team)) continue;
                cand.add(o);
            }
            if (cand.isEmpty()) {
                if (!t.hand.isEmpty()) {
                    CardDef c = t.hand.remove(game.rng.nextInt(t.hand.size()));
                    game.addDiscard(c);
                    host.log(t.name + "没人可砍，只能弃掉一张【" + c.name + "】");
                } else host.log(t.name + "没人可砍，手里也没牌可弃");
            } else {
                Player v = cand.get(game.rng.nextInt(cand.size()));
                host.log(self.name + "打出【借刀杀人】：逼" + t.name + "去砍" + v.name + "！");
                applyDamage(v, t, 2, "phys", true, new Callback() { public void done() {} });
            }
        }
        if (skill.forceDiscard > 0) {
            for (int i = 0; i < skill.forceDiscard && !t.hand.isEmpty(); i++) {
                int idx = game.rng.nextInt(t.hand.size());
                CardDef c = t.hand.remove(idx);
                game.addDiscard(c);
                host.log(t.name + "的【" + c.name + "】被强制弃掉");
            }
            refillIfNeeded(t);
        }
        if (skill.swapHand) {
            // 半两钱：拿对方一张手牌（自选目标），同时把自己手里另一张手牌交出去；
            // 不拿刚打出的这张半两钱去换，避免"自己换自己"
            List<Integer> mine = new ArrayList<Integer>();
            for (int i = 0; i < self.hand.size(); i++) {
                CardDef c = self.hand.get(i);
                if (c == null || c == usedCard) continue;
                mine.add(i);
            }
            if (!mine.isEmpty() && !t.hand.isEmpty()) {
                int si = mine.get(game.rng.nextInt(mine.size()));
                int ti = game.rng.nextInt(t.hand.size());
                CardDef a = self.hand.remove(si);
                CardDef b = t.hand.remove(ti);
                self.hand.add(b);
                t.hand.add(a);
                host.log(self.name + "用【" + a.name + "】换走了" + t.name + "的【" + b.name + "】");
            } else if (mine.isEmpty()) {
                host.log(self.name + "手里没有别的牌可以拿去换");
            } else {
                host.log(t.name + "没有手牌可换");
            }
        }
    }

    /** 打出后获得指定牌（可多张 + 第二张），进自己手牌 */
    private void gainCards(Player self, Skill skill) {
        if (skill.gainCardId != null) {
            CardDef proto = CardLibrary.byId(skill.gainCardId);
            int n = Math.max(1, skill.gainCardCount);
            if (proto != null) {
                for (int i = 0; i < n; i++) {
                    self.hand.add(new CardDef(proto.id, proto.name, proto.stars, proto.skills));
                }
                host.log(self.name + "获得" + n + "张【" + proto.name + "】");
            }
        }
        if (skill.gainCardId2 != null) {
            CardDef proto2 = CardLibrary.byId(skill.gainCardId2);
            if (proto2 != null) {
                self.hand.add(new CardDef(proto2.id, proto2.name, proto2.stars, proto2.skills));
                host.log(self.name + "获得一张【" + proto2.name + "】");
            }
        }
    }

    private void doStealCard(Player self, Player t, Skill skill) {
        if (adminGuardEquip(t) != null) {
            host.log(t.name + "有370安全卫士，偷不走他的牌");
        } else if (!t.hand.isEmpty()) {
            int want = Math.max(1, skill.stealCount);
            if (skill.bottleSteal) {
                // 钓瓶尺：偷来的牌先塞进瓶子，自己被控这一回合结束时才倒进手里
                StringBuilder got = new StringBuilder();
                int cnt = 0;
                for (int i = 0; i < want && !t.hand.isEmpty(); i++) {
                    CardDef c = t.hand.remove(game.rng.nextInt(t.hand.size()));
                    self.bottleCards.add(c);
                    if (cnt > 0) got.append(" ");
                    got.append("【").append(c.name).append("】");
                    cnt++;
                }
                if (cnt == 0) host.log(t.name + "没手牌可偷");
                else {
                    host.log(self.name + "从" + t.name + "手里钩走" + got + "塞进瓶子，解控后才能倒出来");
                    refillIfNeeded(t);
                }
            } else {
                int idx = game.rng.nextInt(t.hand.size());
                CardDef c = t.hand.remove(idx);
                self.hand.add(c);
                host.log(self.name + "钩走了" + t.name + "的【" + c.name + "】");
                refillIfNeeded(t);
            }
        } else host.log(t.name + "没手牌可偷");
        // 病毒钓竿尺：偷牌和传染是两件事，偷不到牌也照样传新冠
        if (skill.virus) { grantVirus(t, self); }
    }

    public void resolveFunc(final Player self, final Skill skill, final CardDef usedCard,
                            final Callback cb) {
        currentPlayCard = usedCard;
        noteRound(usedCard);
        maybeSlip(self);
        boolean periodicEquipped = false;
        // 冰吨吨的化解控制：只有被控时才能动出来
        if (skill.clearControl && !self.controlled) {
            host.log(self.name + "没被控制，化解控制用不上，牌放回手里");
            if (usedCard != null) self.hand.add(usedCard);
            cb.done();
            return;
        }
        // 复制技能由 doCopySkill 自己管理弃牌/退回
        if (skill.copySkill > 0) {
            boolean fix = game == null || game.copyFix;
            CardDef inst = usedCard;
            boolean fresh = inst == null || inst.copyRemain < 0;
            // 极寒：笔记本电脑冻得只剩一格电，最多复制 1 个技能
            int copyCap = skill.copySkill;
            if (game != null && game.mode == 1 && inst != null && "bijibendiannao".equals(inst.id)) {
                copyCap = 1;
                host.log("极寒里【笔记本电脑】冻得只剩一格电，最多复制 1 个技能");
            }
            if (inst != null && fresh && CardLibrary.byId(inst.id) == inst) {
                // 只有牌库公共定义被直接塞进手牌时才复制实例，避免剩余次数写回牌库污染所有同名牌
                inst = new CardDef(usedCard.id, usedCard.name, usedCard.stars, usedCard.skills);
            }
            if (!fix) {
                // 特性模式（关闭修复）：每次出手都按满值算，不保留上一轮剩下的次数
                if (inst != null) inst.copyRemain = copyCap;
                fresh = true;
            } else if (fresh && inst != null) {
                inst.copyRemain = copyCap;
            }
            int left = inst == null ? skill.copySkill : Math.max(0, inst.copyRemain);
            if (inst != null) {
                host.log(fresh ? ("这张【" + inst.name + "】可复制" + left + "次") 
                               : ("这张【" + inst.name + "】还剩" + left + "次可复制"));
            }
            if (skill.drawAfterCopy > 0) {
                game.drawCards(self, skill.drawAfterCopy);
                host.log(self.name + "顺手从电脑里摸了" + skill.drawAfterCopy + "张牌");
            }
            doCopySkill(self, left, inst, cb);
            return;
        }
        // 2026-11-30 扫描稿新牌
        if (applyNewBatchFunc(self, skill, usedCard, cb)) return;
        // 回血牌：满血时不能用，退回手牌（虚拟牌无实体可退）
        if (skill.heal > 0 && self.hp >= self.maxHp) {
            host.log("已经满血了，用不了回血牌，牌退回手牌");
            if (usedCard != null) self.hand.add(usedCard);
            cb.done(); return;
        }

        // 一回合不受伤害：必须排在摸牌前面，否则「喷气」这类既无敌又摸牌的牌永远只摸牌
        if (skill.roundInvincible) {
            self.roundInvincible = true;
            host.log(self.name + "接下来一回合不受伤害！");
        } else if (skill.selfDodge > 0) {
            self.dodgeCount = skill.selfDodge;
            host.log(self.name + "韵律操！接下来" + skill.selfDodge + "回合免疫所有伤害");
        } else if (skill.ammo > 0) {
            self.ammo += skill.ammo;
            host.log("下次攻击+1");
        } else if (skill.sleep) {
            self.sleep = true;
            host.log(self.name + "睡着了，本回合不会被攻击");
        } else if (skill.immuneControl) {
            self.immuneControl = true;
            host.log(self.name + "本回合无法被控！");
        }
        // 糖果：回血 + 可吃多次（剩余次数同硬盘）；中奖返牌只在第一次吃时判定；每次概率被老师发现
        if (skill.candyUses > 0) {
            int amt = Math.max(1, skill.heal);
            self.hp = Math.min(self.maxHp, self.hp + amt);
            if (self.hp > 0) self.dead = false;
            boolean tea = skill.transformTea;
            host.log(self.name + (tea ? "喝了大桶冰红茶" : "吃了糖") + "，回" + amt + "血，现在" + self.hp + "/" + self.maxHp);
            revertMuscleOnHeal(self);
            if (tea) self.teaTransformLeft = 3;
            if (usedCard != null) {
                if (usedCard.copyRemain < 0) usedCard.copyRemain = skill.candyUses;
                boolean firstBite = usedCard.copyRemain >= skill.candyUses;
                // 大样糖 / 小样糖：只有第一次吃这一张时剥下一张【糖纸】，之后再吃就不再给了
                if (firstBite && !tea) {
                    CardDef tzProto = CardLibrary.byId("tangzhi");
                    if (tzProto != null) {
                        self.hand.add(new CardDef(tzProto.id, tzProto.name, tzProto.stars, tzProto.skills));
                        host.log(self.name + "把【" + usedCard.name + "】的糖纸剥了下来，收进手里（这张糖只给这一次）");
                        try { host.wrapperGain(self); } catch (Throwable ignored) {}
                    }
                }
                if (skill.candyCtrlPct > 0 && game.rng.nextInt(100) < skill.candyCtrlPct) {
                    self.controlled = true;
                    self.ctrlStacks = Math.max(1, self.ctrlStacks);
                    self.controlSkipped = false;
                    host.log(self.name + "被老师发现，被控一回合！");
                }
                usedCard.copyRemain--;
                if (usedCard.copyRemain <= 0) {
                    game.addDiscard(usedCard);
                    host.log(self.name + "的【" + usedCard.name + "】" + (tea ? "喝完了" : "吃完了"));
                } else {
                    self.hand.add(usedCard);
                    host.log(self.name + "的【" + usedCard.name + "】还能" + (tea ? "喝" : "吃") + usedCard.copyRemain + (tea ? "口" : "次"));
                }
            }
            cb.done(); return;
        } else if (skill.transformTea) {
            int amt = skill.heal;
            self.hp = Math.min(self.maxHp, self.hp + amt);
            if (self.hp > 0) self.dead = false;
            self.teaTransformLeft = 3;
            host.log(self.name + "喝了大桶冰红茶，回" + amt + "血，3回合后变成隔夜冰红茶进手牌");
            revertMuscleOnHeal(self);
        } else if (skill.slideCurse > 0) {
            List<Player> os = game.aliveOthers(self);
            if (os.isEmpty()) {
                if (usedCard != null) game.addDiscard(usedCard);
                cb.done(); return;
            }
            // 真人自己挑撒谁；AI / 联机远端随机撒
            if (!self.isAI && !self.isRemote) {
                host.pickTarget(new TargetCallback() {
                    public void picked(Player t) {
                        applyCurseSlide(self, t, skill);
                        if (usedCard != null) game.addDiscard(usedCard);
                        cb.done();
                    }
                    public void canceled() {
                        if (usedCard != null) self.hand.add(usedCard);
                        game.busy = false;
                        host.clearBattle();
                        host.render();
                        host.log("取消撒小苏打，牌退回手牌");
                    }
                });
                return;
            }
            applyCurseSlide(self, os.get(game.rng.nextInt(os.size())), skill);
        } else if (skill.sweepAway) {
            List<Player> os = game.aliveOthers(self);
            if (!os.isEmpty()) {
                Player t = os.get(game.rng.nextInt(os.size()));
                if (!t.hand.isEmpty()) {
                    CardDef c = t.hand.remove(game.rng.nextInt(t.hand.size()));
                    game.addDiscard(c);
                    String verb = usedCard != null && "shanzipro".equals(usedCard.id) ? "扇飞了" : "扫走了";
                    host.log(self.name + verb + t.name + "的【" + c.name + "】");
                    refillIfNeeded(t);
                } else host.log(t.name + "没手牌可扫");
            }
        } else if (skill.sweepHand) {
            List<Player> os = game.aliveOthers(self);
            if (!os.isEmpty()) {
                Player t = os.get(game.rng.nextInt(os.size()));
                if (!t.hand.isEmpty()) {
                    CardDef c = t.hand.remove(game.rng.nextInt(t.hand.size()));
                    game.addDiscard(c);
                    host.log(self.name + "吹飞了" + t.name + "的【" + c.name + "】");
                    refillIfNeeded(t);
                } else host.log(t.name + "没手牌可吹");
            }
        } else if (skill.sgBurn) {
            // 火烧连营：除吴军外全体真伤，回合越后越疼
            int r = game.mode == 7 ? Math.max(1, game.fieldRound) : 1;
            int burn = r <= 5 ? 1 : (r <= 10 ? 2 : 3);
            host.log(self.name + "打出【火烧连营】：除吴军外全体受 " + burn + " 点真伤（第 " + r + " 回合）");
            for (Player o : game.alivePlayers()) {
                if (o == self) continue;
                if (game.mode == 7 && "wu".equals(o.team)) { host.log(o.name + "是吴军，火烧连营伤不到他"); continue; }
                applyDamage(o, self, burn, "phys", true, new Callback() { public void done() {} });
            }
        } else if (skill.sgDraft) {
            // 三顾茅庐：抽 2 张专属牌，留 1 张、另 1 张放回牌堆
            List<CardDef> two = new ArrayList<CardDef>();
            for (int i = 0; i < 2; i++) {
                if (game.deck.isEmpty()) break;
                two.add(game.deck.remove(game.rng.nextInt(game.deck.size())));
            }
            if (two.isEmpty()) {
                host.log("牌堆空了，三顾茅庐没请到人");
            } else {
                CardDef keep = two.get(0);
                for (CardDef cd : two) if (cd.stars > keep.stars) keep = cd;
                two.remove(keep);
                self.hand.add(keep);
                for (CardDef back : two) game.deck.add(back);
                host.log(self.name + "打出【三顾茅庐】：请到【" + keep.name + "】" + (two.isEmpty() ? "" : "，另一张放回牌堆"));
                // 前 5 回合蜀吴同盟期打出：盟友多拿 1 张
                if (game.mode == 7 && sgAllyLock()) {
                    for (Player a : game.alivePlayers()) {
                        if (a == self || !sgAllied(self, a)) continue;
                        game.drawCards(a, 1);
                        host.log("同盟加成：" + a.name + "跟着多拿了 1 张牌");
                        break;
                    }
                }
            }
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return;
        } else if (skill.sgOath) {
            // 桃园结义：复活阵亡蜀将；没人阵亡就自己回满、上限 +2
            Player fall = null;
            for (Player o : game.players) {
                if (o == self) continue;
                if (!"shu".equals(o.team)) continue;
                if (o.dead || o.hp <= 0) { fall = o; break; }
            }
            if (fall != null) {
                fall.dead = false;
                fall.maxHp = Math.max(fall.maxHp, 15);
                fall.hp = fall.maxHp;
                fall.controlled = false; fall.ctrlStacks = 0; fall.controlSkipped = false;
                host.log(self.name + "打出【桃园结义】：" + fall.name + "满血归队（" + fall.hp + "/" + fall.maxHp + "）");
            } else {
                self.maxHp += 2;
                self.hp = self.maxHp;
                host.log(self.name + "打出【桃园结义】：蜀军已齐，自己血上限 +2 并回满（" + self.hp + "/" + self.maxHp + "）");
            }
            if (game.mode == 7 && sgAllyLock()) {
                for (Player a : game.alivePlayers()) {
                    if (a == self || !sgAllied(self, a)) continue;
                    game.drawCards(a, 1);
                    host.log("同盟加成：" + a.name + "跟着摸了 1 张牌");
                    break;
                }
            }
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return;
        } else if (skill.hpScramble) {
            List<Player> os = game.aliveOthers(self);
            if (!os.isEmpty()) {
                Player t = os.get(game.rng.nextInt(os.size()));
                if (t.hp > 1) {
                    int nh = 1 + game.rng.nextInt(t.hp - 1);
                    host.log("高极尺子：" + t.name + "血量从" + t.hp + "变成" + nh);
                    t.hp = nh;
                } else host.log(t.name + "血量已经最低，降不动");
            }
        }
        if (skill.farmTurns > 0) {
            self.farmTurns = skill.farmTurns;
            self.farmLeft = skill.farmTurns;
            host.log(self.name + "开始种地：每" + skill.farmTurns + "回合自己收一张【米粮草】");
        }
        if (skill.draw > 0) {
            // 自选摸牌（没电钟表）：真人从当前牌堆摊开自己挑；AI / 取消仍走随机摸
            if (skill.pickFromDeck && !self.isAI) {
                if (game.deck.isEmpty()) {
                    game.drawCards(self, skill.draw);
                    host.log(self.name + "摸了" + skill.draw + "张牌");
                } else {
                    host.pickNFromDeck(game.deck, skill.draw, new MultiPickCallback() {
                        public void picked(List<CardDef> cards) {
                            int n = 0;
                    for (CardDef c : cards) {
                        if (self.hand.size() >= Game.HAND_LIMIT) break;
                        game.deck.remove(c);
                        self.hand.add(c);
                        n++;
                    }
                    host.log(self.name + "自选摸了 " + n + " 张牌");
                    cb.done();
                        }
                        public void canceled() {
                            game.drawCards(self, skill.draw);
                            host.log(self.name + "摸了" + skill.draw + "张牌");
                            cb.done();
                        }
                    });
                }
            } else {
                game.drawCards(self, skill.draw);
                host.log(self.name + "摸了" + skill.draw + "张牌");
            }
            // 垃圾桶的新设定：翻完垃圾还顺手翻出一个垃圾桶盖，一起进手牌
            if (usedCard != null && "lajitong".equals(usedCard.id)) {
                CardDef lid = CardLibrary.byId("lajitonggai");
                if (lid != null) {
                    self.hand.add(new CardDef(lid.id, lid.name, lid.stars, lid.skills));
                    host.log(self.name + "顺手从垃圾桶里翻出一个【垃圾桶盖】");
                }
            }
        } else if (skill.heal > 0 && skill.candyDrawPct == 0 && skill.candyUses == 0 && !skill.transformTea && skill.slideCurse == 0) {
            int amt = skill.heal >= 99 ? self.maxHp - self.hp : skill.heal;
            boolean qinNoFood = game.mode == 5 && !self.peasant && self.hp > self.maxHp - 5;
            if (qinNoFood) {
                host.log(self.name + "缺粮：血量还充裕，吃不下食物");
            } else {
                if (game.mode == 5) amt *= 2;   // 民以食为天：食物效果×2
                int before = self.hp;
                self.hp = Math.min(self.maxHp, self.hp + amt);
                if (self.hp > 0) self.dead = false;
                if (self.hp > before) host.floatDamage(self, -(self.hp - before));
                host.log(self.name + "回了" + amt + "血，现在" + self.hp + "/" + self.maxHp);
                // 练肌肉的鲸博鱼：用回自己血的牌会胖回去，加攻撤回
                revertMuscleOnHeal(self);
            }
            // 一车面包人：概率吃撑，扣自己血并被控
            if (skill.crashPct > 0 && game.rng.nextInt(100) < skill.crashPct) {
                self.hp = Math.max(0, self.hp - (skill.crashHp));
                self.controlled = true;
                self.ctrlStacks = Math.max(skill.crashCtrl, self.ctrlStacks);
                self.controlSkipped = false;
                host.log(self.name + "吃撑了！-" + skill.crashHp + "血，并被控" + skill.crashCtrl + "回合！");
                if (self.hp <= 0) {
                    self.hp = 0; self.dead = true;
                    self.deathKind = "self"; self.deathBy = null;
                    self.deathWeapon = usedCard != null ? usedCard.name : null;
                }
            }
            // 蜜雪冰冰奶茶：80% 被老师发现，挨一顿好爽皮尺（2 物理 + 抽飞一张手牌）
            if (skill.milkTeaPct > 0 && game.rng.nextInt(100) < skill.milkTeaPct) {
                host.log(self.name + "喝奶茶被老师发现了，挨一顿好爽皮尺！");
                if (!self.hand.isEmpty()) {
                    CardDef lost = self.hand.remove(game.rng.nextInt(self.hand.size()));
                    game.addDiscard(lost);
                    host.log("一张手牌被抽飞：【" + lost.name + "】");
                }
                applyDamage(self, self, 2, "phys", false, new Callback() { public void done() {} });
            }
        } else if (skill.forceDiscard > 0 || skill.swapHand || skill.sgNoDraw || skill.sgBorrow) {
            List<Player> os = game.aliveOthers(self);
            final List<Player> valid = new ArrayList<Player>();
            for (Player o : os) if (validTargetFor(self, o)) valid.add(o);
            if (valid.isEmpty()) {
                // 没有可作用的对象：牌退回手牌，本回合还能出别的牌
                if (usedCard != null) self.hand.add(usedCard);
                host.log("没有可以交换手牌的对象，牌退回手牌");
                cb.done();
                return;
            } else if (!self.isAI) {
                host.pickTarget(new TargetCallback() {
                    public void picked(Player t) {
                        applyQinFunc(self, t, skill, usedCard);
                        if (usedCard != null) game.addDiscard(usedCard);
                        cb.done();
                    }
                    public void canceled() {
                        if (usedCard != null) self.hand.add(usedCard);
                        game.busy = false;
                        host.clearBattle();
                        host.render();
                        host.log("取消了出牌，牌退回手牌");
                    }
                });
                return;
            } else {
                Player t = valid.get(game.rng.nextInt(valid.size()));
                applyQinFunc(self, t, skill, usedCard);
                // 交换手牌 / 强制弃牌即这张牌的全部效果，结算完直接收尾，不再串到卖牌/摸牌分支
                if (usedCard != null) game.addDiscard(usedCard);
                cb.done();
                return;
            }
        } else if (skill.stealCard) {
            List<Player> os = game.aliveOthers(self);
            if (os.isEmpty()) {
                // 无可偷对象
            } else if (skill.stealSelect && !self.isAI) {
                host.pickTarget(new TargetCallback() {
                    public void picked(Player t) {
                        doStealCard(self, t, skill);
                        // 真人自选偷牌是异步的，动手完了这里补上「自己被控」的效果
                        if (skill.selfCtrl > 0) {
                            self.controlled = true; self.coldControl = false;
                            self.ctrlStacks += skill.selfCtrl; self.controlSkipped = false;
                            host.log(self.name + "自己被控" + skill.selfCtrl + "回合");
                        }
                        if (usedCard != null) game.addDiscard(usedCard);
                        cb.done();
                    }
                    public void canceled() {
                        if (usedCard != null) self.hand.add(usedCard);
                        game.busy = false;
                        host.clearBattle();
                        host.render();
                        host.log("取消了偷牌，牌退回手牌");
                    }
                });
                return;
            } else {
                Player t = os.get(game.rng.nextInt(os.size()));
                doStealCard(self, t, skill);
            }
        } else if (skill.maxHpSet > 0) {
            self.maxHp = skill.maxHpSet;
            if (self.hp > self.maxHp) self.hp = self.maxHp;
            host.log(self.name + "血上限变为" + self.maxHp + "（不回血）");
        } else if (skill.hateTurns > 0) {
            List<Player> os = game.aliveOthers(self);
            if (os.isEmpty()) {
                host.log("没有可集火的对象");
            } else if (self.isAI) {
                Player t = os.get(game.rng.nextInt(os.size()));
                globalHateTarget = t;
                globalHateTurns = skill.hateTurns;
                globalHateCaster = self;
                host.log(self.name + "拉出大炮肥波，" + skill.hateTurns + "回合内所有人强制集火" + t.name + "！");
            } else {
                final int turns = skill.hateTurns;
                host.pickTarget(new TargetCallback() {
                    public void picked(Player t) {
                        globalHateTarget = t;
                        globalHateTurns = turns;
                        globalHateCaster = self;
                        host.log(self.name + "拉出大炮肥波，" + turns + "回合内所有人强制集火" + t.name + "！");
                        if (usedCard != null) game.addDiscard(usedCard);
                        cb.done();
                    }
                    public void canceled() {
                        if (usedCard != null) self.hand.add(usedCard);
                        game.busy = false;
                        host.clearBattle();
                        host.render();
                        host.log("取消了集火，牌退回手牌");
                    }
                });
                return;
            }
        } else if (skill.infectAll) {
            for (Player o : game.aliveOthers(self)) {
                grantVirus(o, self);
                host.log(o.name + "被银山毒爸传染了新冠！");
            }
            self.immunoMagic = Math.max(self.immunoMagic, skill.selfImmunoMagic);
            host.log(self.name + "免疫魔法伤害" + skill.selfImmunoMagic + "回合！");
        } else if (skill.handReset) {
            self.handReset = true;
            host.log(self.name + "挂上了系统管家：每次轮到自己出牌，手牌重置为10张");
        } else if (skill.outdoorBin) {
            // 室外垃圾桶的「不可回收」是独立技能：只弃牌，不摸牌
            List<Player> os = game.aliveOthers(self);
            if (os.isEmpty()) {
                discardRandomN(self, 3);
                host.log("没有别人在场，从自己手里弃掉3张");
            } else if (self.isAI) {
                if (game.rng.nextBoolean()) {
                    discardRandomN(self, 3);
                    host.log(self.name + "把3张牌扔进了不可回收");
                } else {
                    Player t = os.get(game.rng.nextInt(os.size()));
                    discardRandomN(t, 3);
                    host.log(self.name + "把" + t.name + "的3张牌扔进了不可回收");
                }
            } else {
                // 真人：先选弃谁的；点空白取消就是弃自己的3张
                host.pickTarget(new TargetCallback() {
                    public void picked(Player t) {
                        discardRandomN(t, 3);
                        host.log("【室外垃圾桶】把" + t.name + "的3张牌扔进了不可回收");
                        if (usedCard != null) game.addDiscard(usedCard);
                        host.render();
                        cb.done();
                    }
                    public void canceled() {
                        discardRandomN(self, 3);
                        host.log("【室外垃圾桶】把3张牌扔进了不可回收（弃的是自己的）");
                        if (usedCard != null) game.addDiscard(usedCard);
                        host.clearBattle();
                        host.render();
                        cb.done();
                    }
                });
                return;
            }
        }
        // 随机标签与回血可同时生效：独立判断，不并入上面的功能牌互斥链
        if (skill.randomStatus) {
            if (skill.delayedRandomStatus) {
                self.delayedStatusTurns = 2;
                host.log(self.name + "喝了混口味饮料，两回合后给自己随机一个状态！");
            } else {
                grantRandomStatus(self);
            }
        }
        // ===== 2026-12-16 新批 53 张 =====
        if (skill.ctrlAllOthers) {
            int turns = skill.ctrlTurns > 0 ? skill.ctrlTurns : 1;
            String nm = usedCard == null ? "控场" : usedCard.name;
            boolean gotAnyone = false;
            for (Player t : game.aliveOthers(self)) {
                if (t.immuneControl || t.immuneCtrlLeft > 0 || t.immuneNegAll) {
                    host.log(t.name + "免疫控制，【" + nm + "】控不住他");
                    continue;
                }
                t.controlled = true; t.coldControl = false; t.controlSkipped = false;
                t.ctrlStacks = Math.max(t.ctrlStacks + turns, turns);
                host.log("【" + nm + "】：" + t.name + "被控" + turns + "回合不能出牌");
                if (t.isRemote) sendControlTo(t, turns, false);
                gotAnyone = true;
                if (usedCard != null && "guangbokongzhiqi".equals(usedCard.id)
                        && !broadcastControlled.contains(t)) broadcastControlled.add(t);
            }
            // 广播控制器控到人（哪怕只控住一个）：全场背景音乐切成《运动员进行曲》
            if (gotAnyone && usedCard != null && "guangbokongzhiqi".equals(usedCard.id) && !broadcastMusicOn) {
                broadcastMusicOn = true;
                host.bgmMarch(true);
                host.log("广播开始播《运动员进行曲》——被控的人还没缓过来，音乐就不停");
            }
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return;
        }
        // #8 木桌子：控 N 个活人一回合
        if (skill.ctrlAoeCount > 0) {
            int turns = skill.ctrlTurns > 0 ? skill.ctrlTurns : 1;
            String nmAoe = usedCard == null ? "控场" : usedCard.name;
            List<Player> targets = new ArrayList<Player>();
            if (pendingFuncTargets != null && !pendingFuncTargets.isEmpty()) {
                // 玩家已选目标（允许重复选同一人）
                targets.addAll(pendingFuncTargets);
            } else {
                // AI / 兜底：随机挑未免疫控制的活人
                List<Player> os = new ArrayList<Player>();
                for (Player t : game.aliveOthers(self)) {
                    if (t.immuneControl || t.immuneCtrlLeft > 0 || t.immuneNegAll) {
                        host.log(t.name + "免疫控制，【" + nmAoe + "】控不住他");
                        continue;
                    }
                    os.add(t);
                }
                java.util.Collections.shuffle(os, game.rng);
                for (int i = 0; i < Math.min(skill.ctrlAoeCount, os.size()); i++) targets.add(os.get(i));
            }
            for (Player t : targets) {
                if (t == null || t.dead || t.hp <= 0) continue;
                if (t.immuneControl || t.immuneCtrlLeft > 0 || t.immuneNegAll) {
                    host.log(t.name + "免疫控制，【" + nmAoe + "】控不住他");
                    continue;
                }
                t.controlled = true; t.coldControl = false; t.controlSkipped = false;
                t.ctrlStacks = Math.max(t.ctrlStacks + turns, turns);
                host.log(self.name + "用木桌子压住" + t.name + "，被控" + turns + "回合不能出牌");
                if (t.isRemote) sendControlTo(t, turns, false);
            }
 pendingFuncTargets = null;
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return;
        }
        if (skill.immuneCtrlTurns > 0) {
            self.immuneCtrlLeft = Math.max(self.immuneCtrlLeft, skill.immuneCtrlTurns);
            self.immuneControl = true;
            host.log(self.name + "接下来" + skill.immuneCtrlTurns + "回合免疫控制");
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return;
        }
        if (skill.reviveOnce) {
            self.reviveReady = true;
            host.log(self.name + "挂上了【司母戒顶】：这一局第一次死会满血复活");
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return;
        }
        if (skill.dmgTrueTurns > 0) {
            self.dmgTrueLeft = Math.max(self.dmgTrueLeft, skill.dmgTrueTurns);
            host.log(self.name + "进了学生会：" + skill.dmgTrueTurns + "回合内他打出的伤害全变真伤");
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return;
        }
        if (skill.noiseTurns > 0) {
            self.noiseLeft = skill.noiseTurns;
            self.noiseDmg = skill.noiseDmg;
            self.noiseDraw = skill.noiseDraw;
            if (skill.noiseDraw > 0) game.drawCards(self, skill.noiseDraw);
            host.log("【哇哇鱼】叫起来了：接下来" + skill.noiseTurns + "回合每回合对所有人 "
                    + skill.noiseDmg + " 点魔法，并摸 " + skill.noiseDraw + " 张");
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return;
        }
        if (skill.clearAllNeg) {
            clearAllNegative(self);
            self.immuneControl = true;
            self.roundInvincible = true;
            host.log(self.name + "的【哇哇鱼】把身上所有负面全吼掉了：这一回合免伤也免控");
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return;
        }
        if (skill.peekHand) {
            List<Player> os = game.aliveOthers(self);
            if (os.isEmpty()) {
                host.log("场上没别人，显卡没得看");
                if (usedCard != null) game.addDiscard(usedCard);
                cb.done(); return;
            }
            if (self.isAI) {
                Player t = os.get(game.rng.nextInt(os.size()));
                host.log(self.name + "用【显卡】看了" + t.name + "的手牌");
                if (usedCard != null) game.addDiscard(usedCard);
                cb.done(); return;
            }
            // 真人：自选看谁的手牌；看牌弹窗开着时出牌流程暂停，关窗再继续
            host.pickTarget(new TargetCallback() {
                public void picked(Player t) {
                    host.log(self.name + "用【显卡】看了" + t.name + "的手牌");
                    host.showEnemyHand(t, "显卡", new Runnable() {
                        public void run() {
                            if (usedCard != null) game.addDiscard(usedCard);
                            cb.done();
                        }
                    });
                }
                public void canceled() {
                    if (usedCard != null) self.hand.add(usedCard);
                    game.busy = false;
                    host.clearBattle();
                    host.render();
                    host.log("取消看牌，牌退回手牌");
                    cb.done();
                }
            });
            return;
        }
        if (skill.buyDelayed) {
            final boolean isPhone = usedCard != null && "shouji".equals(usedCard.id);
            final int turns = skill.buyDelayTurns > 0 ? skill.buyDelayTurns : 3;
            // 真人用【手机】点外卖：把牌库整个摊出来（带贴图、能搜），自己点一张
            if (isPhone && !self.isAI) {
                List<CardDef> pool = new ArrayList<CardDef>();
                for (CardDef d : CardLibrary.ALL) {
                    if (d == null || d.virtual) continue;
                    pool.add(d);
                }
                host.pickPhoneOrder(pool, new PhoneOrderCallback() {
                    public void picked(CardDef card) {
                        if (card == null) {
                            // 没点成：手机还回手里，不浪费
                            if (usedCard != null) self.hand.add(usedCard);
                            host.log(self.name + "收起手机，这顿没点，【手机】回到手牌");
                            host.render();
                            cb.done();
                            return;
                        }
                        self.pendingCardId = card.id;
                        self.pendingCardTurns = turns;
                        self.pendingFailPct = 0;
                        self.pendingFromPhone = true;
                        host.sfx("dianwaimai_ok");
                        host.log(self.name + "掏出【手机】点外卖成功！" + turns + " 回合后送来【" + card.name + "】");
                        if (usedCard != null) game.addDiscard(usedCard);
                        cb.done();
                    }
                    public void canceled() { picked(null); }
                });
                return;
            }
            List<CardDef> cands = new ArrayList<CardDef>();
            for (int i = 0; i < 3 && !game.deck.isEmpty(); i++) {
                cands.add(game.deck.remove(game.rng.nextInt(game.deck.size())));
            }
            if (!cands.isEmpty()) {
                CardDef best = cands.get(0);
                for (CardDef cd : cands) if (cd.stars > best.stars) best = cd;
                self.pendingCardId = best.id;
                self.pendingCardTurns = skill.buyDelayTurns > 0 ? skill.buyDelayTurns : 3;
                self.pendingFailPct = 0;
                self.pendingFromPhone = "shouji".equals(usedCard != null ? usedCard.id : "");
                if (isPhone) {
                    host.sfx("dianwaimai_ok");
                    host.log(self.name + "掏出【手机】点外卖成功！" + self.pendingCardTurns + " 回合后送来【" + best.name + "】");
                } else {
                    host.log(self.name + "用【手机】点了外卖：" + self.pendingCardTurns + " 回合后送来【" + best.name + "】");
                }
                for (CardDef cd : cands) if (cd != best) game.deck.add(cd);
            } else host.log("牌堆空了，外卖点不着");
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return;
        }
        if (skill.chainTurns > 0) {
            final List<Player> os = game.aliveOthers(self);
            if (os.isEmpty()) {
                host.log("没有可扔糖纸的人");
                if (usedCard != null) game.addDiscard(usedCard);
                cb.done(); return;
            } else if (self.isAI) {
                Player t = os.get(game.rng.nextInt(os.size()));
                applyChain(self, t, skill.chainTurns);
                if (usedCard != null) game.addDiscard(usedCard);
                cb.done(); return;
            } else {
                host.pickTarget(new TargetCallback() {
                    public void picked(Player t) {
                        applyChain(self, t, skill.chainTurns);
                        if (usedCard != null) game.addDiscard(usedCard);
                        cb.done();
                    }
                    public void canceled() {
                        if (usedCard != null) self.hand.add(usedCard);
                        game.busy = false;
                        host.clearBattle();
                        host.render();
                        host.log("取消扔糖纸，牌退回手牌");
                    }
                });
                return;
            }
        }
        if (skill.ctrlTargetTurns > 0) {
            final List<Player> os = game.aliveOthers(self);
            if (os.isEmpty()) {
                host.log("没有可穿棉套的人");
                if (usedCard != null) game.addDiscard(usedCard);
                cb.done(); return;
            } else if (self.isAI) {
                Player t = os.get(game.rng.nextInt(os.size()));
                applySnowCoat(self, t, skill.ctrlTargetTurns, skill.thenTransformId);
                if (usedCard != null) game.addDiscard(usedCard);
                cb.done(); return;
            } else {
                host.pickTarget(new TargetCallback() {
                    public void picked(Player t) {
                        applySnowCoat(self, t, skill.ctrlTargetTurns, skill.thenTransformId);
                        if (usedCard != null) game.addDiscard(usedCard);
                        cb.done();
                    }
                    public void canceled() {
                        if (usedCard != null) self.hand.add(usedCard);
                        game.busy = false;
                        host.clearBattle();
                        host.render();
                        host.log("取消穿棉套，牌退回手牌");
                    }
                });
                return;
            }
        }
        if (skill.stealBuff) {
            final List<Player> os = game.aliveOthers(self);
            List<Player> valid = new ArrayList<Player>();
            for (Player o : os) if (validTargetFor(self, o)) valid.add(o);
            if (valid.isEmpty()) {
                if (usedCard != null) self.hand.add(usedCard);
                host.log("没有可钩的人，钓钩尺退回手牌");
                cb.done(); return;
            } else if (self.isAI) {
                Player t = valid.get(game.rng.nextInt(valid.size()));
                if (!stealOneBuff(self, t) && usedCard != null) {
                    self.hand.add(usedCard);
                    markReturned(self, usedCard.id);
                    self.extraPlays = Math.max(self.extraPlays, 1);
                } else if (usedCard != null) game.addDiscard(usedCard);
                cb.done(); return;
            } else {
                host.pickTarget(new TargetCallback() {
                    public void picked(Player t) {
                        if (!stealOneBuff(self, t) && usedCard != null) {
                            self.hand.add(usedCard);
                            markReturned(self, usedCard.id);
                            self.extraPlays = Math.max(self.extraPlays, 1);
                        } else if (usedCard != null) game.addDiscard(usedCard);
                        cb.done();
                    }
                    public void canceled() {
                        if (usedCard != null) self.hand.add(usedCard);
                        game.busy = false;
                        host.clearBattle();
                        host.render();
                        host.log("取消钓钩尺，牌退回手牌");
                    }
                });
                return;
            }
        }
        if (skill.weakDmgUp > 0) {
            List<Player> os = game.aliveOthers(self);
            List<Player> valid = new ArrayList<Player>();
            for (Player o : os) if (validTargetFor(self, o)) valid.add(o);
            if (!valid.isEmpty()) {
                Player t = valid.get(self.isAI ? game.rng.nextInt(valid.size()) : 0);
                t.weakDmgUp += skill.weakDmgUp;
                host.log(self.name + "的【娃娃鱼】缠住了" + t.name + "：他造成的伤害永久 +" + t.weakDmgUp);
            } else host.log("没有能缠的人");
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return;
        }
        if (skill.delayGainId != null) {
            self.pendingCardId = skill.delayGainId;
            self.pendingCardTurns = skill.delayGainTurns > 0 ? skill.delayGainTurns : 1;
            self.pendingFailPct = skill.delayGainFailPct;
            self.pendingCtrl = skill.delayGainCtrl;
            CardDef g = CardLibrary.byId(skill.delayGainId);
            host.log(self.name + "把小抄塞进袖子：" + self.pendingCardTurns + " 回合后能换到【"
                    + (g == null ? "一张好卷" : g.name) + "】" + (skill.delayGainFailPct > 0 ? "（被老师发现就全没了）" : ""));
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return;
        }
        if (skill.choiceHealDmg) {
            if (self.hp < self.maxHp) {
                int amt = Math.min(skill.heal > 0 ? skill.heal : 3, self.maxHp - self.hp);
                self.hp += amt;
                host.log(self.name + "选了回血：+" + amt + "（现在" + self.hp + "/" + self.maxHp + "）");
            } else {
                self.bonusDmg += (skill.permDmgUp > 0 ? skill.permDmgUp : 1);
                host.log(self.name + "选了加伤害：永久伤害 +" + (skill.permDmgUp > 0 ? skill.permDmgUp : 1));
            }
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return;
        }
        // 锄头·种地：每 N 回合自己收一张【米粮草】（和大垃圾桶的随机摸牌两套逻辑）
        if (skill.farmTurns > 0) {
            self.farmTurns = skill.farmTurns;
            self.farmLeft = skill.farmTurns;
            host.log(self.name + "开始种地，每" + skill.farmTurns + "回合收一张【米粮草】");
        }
        // 大垃圾桶：摸5张后装备到战场，每 N 回合自动摸 M 张
        if (skill.periodicDrawTurns > 0 && usedCard != null) {
            self.equips.add(usedCard);
            self.periodicDrawLeft = skill.periodicDrawTurns;
            self.periodicDrawTurns = skill.periodicDrawTurns;
            self.periodicDrawCards = skill.periodicDrawCards;
            host.log("【" + usedCard.name + "】出场留在" + self.name + "战场上，每" + skill.periodicDrawTurns + "回合再摸" + skill.periodicDrawCards + "张");
            periodicEquipped = true;
        }
        // 打出后自己被控 N 回合，被控结束再发奖励
        if (skill.selfCtrl > 0) {
            self.controlled = true; self.coldControl = false;
            self.ctrlStacks += skill.selfCtrl; self.controlSkipped = false;
            if (skill.rewardAfterCtrl != null) {
                self.pendingReward = skill.rewardAfterCtrl;
                self.rewardPool = skill.toolRoomPool;
            }
            host.log(self.name + "自己被控" + skill.selfCtrl + "回合" + (skill.rewardAfterCtrl != null ? "，结束后触发奖励" : ""));
        }
        if (skill.takeBack) {
            // 取上一张牌：此时 lastPlayed 已被钟表本身覆盖，真正的上一张在 prevPlayed
            CardDef want = self.prevPlayed;
            if (want == null) {
                // 钟表是本局第一张出的牌，没有上一张可回溯：钟表退回手牌，本回合还能再出一张别的牌，不换人
                host.log(self.name + "还没有出过牌，没有可拿回的，钟表退回手牌，还能再出一张");
                if (usedCard != null) self.hand.add(usedCard);
                if (usedCard != null) markReturned(self, usedCard.id);
                self.extraPlays = Math.max(self.extraPlays, 1);
                cb.done(); return;
            } else if (want == usedCard) {
                host.log("没有可拿回的上一张牌");
            } else if (game.discard.contains(want) || game.deck.contains(want) || self.equips.contains(want)) {
                // 掉水里冲走的牌也是「出过的牌」，必须能拿回；
                // 弃牌堆洗回牌堆之后（牌堆循环）也要认，否则会出现「明明出过却拿不回来」
                if (game.discard.contains(want)) game.discard.remove(want);
                else if (game.deck.contains(want)) game.deck.remove(want);
                else self.equips.remove(want);
                self.hand.add(want);
                host.log(self.name + "拿回了上次出的【" + want.name + "】");
            } else {
                host.log("上次出的【" + want.name + "】已经不在牌局里了，拿不回来");
            }
        } else if (skill.extraPlays > 0 && usedCard != null && "qianglijiaobang".equals(usedCard.id)) {
            // 强力胶棒（粘住）：粘一次累加一次，从下个自己回合开始按累加后的次数多出牌，累计不丢
            self.extraPlaysNext += skill.extraPlays;
            host.log(self.name + "用强力胶棒把自己粘住，已粘住" + self.extraPlaysNext + "张，下个自己回合起每回合多出" + self.extraPlaysNext + "张牌");
        } else if (skill.extraPlays > 0) {
            self.extraPlays += skill.extraPlays;
            host.log(self.name + "装好钉书器，本回合还能多出" + skill.extraPlays + "张牌");
        } else if (skill.delayedGas > 0) {
            game.pendingGas = skill.delayedGas;
            host.log(self.name + "喝了隔夜冰红茶，下回合对所有人造成" + skill.delayedGas + "点魔法伤害");
        } else if (skill.sell > 0) {
            // 变卖物只剩团刊（方孔半两钱已改成 2 物理攻击牌）
            host.log("团刊是变卖物，带出对局后可在市场卖" + skill.sell + "五中币");
        } else if (skill.clearControl) {
            self.controlled = false;
            self.ctrlStacks = 0;
            self.controlSkipped = false;
            dumpBottle(self);
            self.riverRiding = false;      // 解控了＝已经到岛
            host.log(self.name + "化解了所有控制");
        } else if (skill.takeBackAny) {
            CardDef got = null;
            // 先从弃牌堆拿一张（自己或敌人用过的都在里面）
            for (int i = game.discard.size() - 1; i >= 0; i--) {
                CardDef d = game.discard.get(i);
                if (d == usedCard) continue;
                got = d; break;
            }
            if (got == null) {
                List<Player> os = game.aliveOthers(self);
                java.util.Collections.shuffle(os, game.rng);
                Player takenFrom = null;
                for (Player o : os) {
                    if (!o.hand.isEmpty()) { got = o.hand.remove(game.rng.nextInt(o.hand.size())); takenFrom = o; break; }
                }
                if (takenFrom != null) refillIfNeeded(takenFrom);
            }
            if (got != null) {
                game.discard.remove(got);
                self.hand.add(got);
                host.log(self.name + "拿回了一张用过的【" + got.name + "】");
            } else host.log("没有可拿回的牌");
        } else if (skill.bag) {
            final List<Player> os = game.aliveOthers(self);
            if (os.isEmpty()) {
                host.log("没有可套的对象");
            } else if (self.isAI) {
                Player t = os.get(game.rng.nextInt(os.size()));
                t.bagged = true;
                host.log(t.name + "被装进麻袋，下次被打时可用攻击牌砍碎或打飞牌打飞");
            } else {
                // 真人出麻袋：自己选要套谁
                host.pickTarget(new TargetCallback() {
                    public void picked(Player t) {
                        t.bagged = true;
                        host.log(t.name + "被装进麻袋，下次被打时可用攻击牌砍碎或打飞牌打飞");
                        if (usedCard != null) game.addDiscard(usedCard);
                        cb.done();
                    }
                    public void canceled() {
                        if (usedCard != null) self.hand.add(usedCard);
                        game.busy = false;
                        host.clearBattle();
                        host.render();
                        host.log("取消了套麻袋，牌退回手牌");
                    }
                });
                return;
            }
        } else if (skill.disguise) {
            final List<Player> os = game.aliveOthers(self);
            if (os.isEmpty()) {
                host.log("没有可下手的对象");
                if (usedCard != null) game.addDiscard(usedCard);
                cb.done();
            } else if (self.isAI) {
                // AI 随机种
                if (usedCard != null) game.addDiscard(usedCard);
                Player t = os.get(game.rng.nextInt(os.size()));
                t.hand.add(disguiseTrap());
                host.log(t.name + "拿到了一张铁锹");
                cb.done();
            } else {
                // 真人：自己选把伪装锹种给谁
                host.pickTarget(new TargetCallback() {
                    public void picked(Player t) {
                        if (usedCard != null) game.addDiscard(usedCard);
                        t.hand.add(disguiseTrap());
                        host.log(t.name + "拿到了一张铁锹");
                        cb.done();
                    }
                    public void canceled() {
                        self.hand.add(usedCard);
                        game.busy = false;
                        host.clearBattle();
                        host.render();
                        host.log("取消了，屎锹退回手牌");
                    }
                });
            }
            return;
        }
        // 可复用 N 次的功能牌（扇子 Pro）：出手后留在手里，剩余次数扣到 0 才进弃牌堆；
        // 剩余次数复用硬盘/糖果的 copyRemain 字段，手牌角标直接显示「剩N」
        if (usedCard != null && skill.reuseUses > 0) {
            CardDef reuseInst = usedCard;
            if (CardLibrary.byId(reuseInst.id) == reuseInst) {
                reuseInst = new CardDef(reuseInst.id, reuseInst.name, reuseInst.stars, reuseInst.skills);
            }
            if (reuseInst.copyRemain < 0) reuseInst.copyRemain = skill.reuseUses;
            reuseInst.copyRemain--;
            if (reuseInst.copyRemain > 0) {
                self.hand.add(reuseInst);
                host.log(self.name + "的【" + reuseInst.name + "】还能扇飞 " + reuseInst.copyRemain + " 次");
            } else {
                game.addDiscard(reuseInst);
            }
            cb.done();
            return;
        }
        // #1/#4/#9：打出后获得指定牌（附加效果，挂在 func 技能上）；召唤生物牌的 gainCardId 是死亡奖励，不在此发
        if (!skill.beastSummon && (skill.gainCardId != null || skill.gainCardId2 != null)) gainCards(self, skill);
        if (usedCard != null && !periodicEquipped) game.addDiscard(usedCard);
        cb.done();
    }


    // ===== 2026-11-30 扫描稿批次 =====
    /** 禁止出牌的牌（奖状）：点了只能换一张，不结束回合、不换人 */
    public static boolean cardUnplayable(CardDef c) {
        if (c == null) return false;
        for (Skill s : c.skills) if (s.unplayable) return true;
        return false;
    }

    /** 记一笔“这一圈谁打出了什么牌”，坏了的时钟要用 */
    private void noteRound(CardDef c) {
        if (c == null || c.virtual) return;
        if (game.roundPlayed.size() > 400) game.roundPlayed.remove(0);
        game.roundPlayed.add(c);
        game.turnPlayed.add(c);
    }

    /** 新批次功能牌的总入口：处理掉了就返回 true（弃牌和 cb 都在里面收尾） */
    private boolean applyNewBatchFunc(final Player self, final Skill skill, final CardDef usedCard, final Callback cb) {
        // 抹布擦桌子：大会议室里全靠它躲老师查岗
        if (skill.wipeTable > 0) {
            if (game.mode != 8) {
                host.log("擦桌子只有大会议室里才有用，这块抹布先收着");
                if (usedCard != null) self.hand.add(usedCard);
                cb.done(); return true;
            }
            meetingWipe(self, usedCard);
            cb.done(); return true;
        }
        // 马桶：掏出来 4 张抹布和一个水盆，直接进手牌
        if (skill.giveCleaning) {
            CardDef mabu = CardLibrary.byId("mabu");
            CardDef shuipen = CardLibrary.byId("shuipen");
            int n = 0;
            if (mabu != null) for (int k = 0; k < 4; k++) {
                CardDef inst = new CardDef(mabu.id, mabu.name, mabu.stars, mabu.skills);
                if (game.mode == 8) inst.copyRemain = 3;
                self.hand.add(inst); n++;
            }
            if (shuipen != null) {
                self.hand.add(new CardDef(shuipen.id, shuipen.name, shuipen.stars, shuipen.skills));
                n++;
            }
            host.log(self.name + "掀开马桶盖，掏出来4张抹布和一个水盆，全塞进手里");
            if (usedCard != null) game.addDiscard(usedCard);
            host.render();
            cb.done(); return true;
        }
        // 坏了的时钟：收回最近一圈全场打出的牌
        if (skill.takeRoundCards) {
            // 这一回合自己第一个出牌：手上还没有本回合打出的牌，就往上一回合翻；
            // 开局第一张就出它 → 前面根本没有回合可翻，牌退回手里
            boolean firstThisTurn = true;
            for (CardDef c : game.turnPlayed) if (c != usedCard) { firstThisTurn = false; break; }
            List<CardDef> pool = firstThisTurn ? game.lastTurnPlayed : game.turnPlayed;
            List<CardDef> got = new ArrayList<CardDef>();
            for (CardDef c : pool) if (c != usedCard) got.add(c);
            if (got.isEmpty()) {
                if (usedCard != null) {
                    self.hand.add(usedCard);
                    markReturned(self, usedCard.id);
                }
                self.extraPlays = Math.max(self.extraPlays, 1);   // 退回手里还能再出一张
                if (firstThisTurn) {
                    host.log("刚开局还没上一回合可翻——【坏了的时钟】拨不动，退回手里，本回合还能再出一张");
                } else {
                    host.log("这一回合谁都没出牌，坏了的时钟空转，退回手里，本回合还能再出一张");
                }
                cb.done(); return true;
            }
            StringBuilder names = new StringBuilder();
            for (CardDef c : got) {
                if (names.length() > 0) names.append("、");
                names.append("【").append(c.name).append("】");
                self.hand.add(new CardDef(c.id, c.name, c.stars, c.skills));
            }
            if (self.hand.size() > Game.HAND_LIMIT) {
                while (self.hand.size() > Game.HAND_LIMIT) game.addDiscard(self.hand.remove(0));
            }
            host.log(self.name + "拨回坏了的时钟，把上一回合的" + got.size() + "张牌收进手里：" + names);
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return true;
        }
        // 屎一样的垃圾桶：摸 n 张，自己感染新冠
        if (skill.selfVirus) {
            int n = Math.max(1, skill.draw);
            game.drawCards(self, n);
            String got = self.hand.isEmpty() ? "一张牌" : "【" + self.hand.get(self.hand.size() - 1).name + "】";
            host.log(self.name + "从屎一样的垃圾桶里翻出" + got + "，顺带感染了新冠");
            self.virus = Math.max(self.virus, 1);
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return true;
        }
        // 五中红蓝校服：伪装成敌方
        if (skill.spyRounds > 0) {
            self.spyLeft = skill.spyRounds;
            host.log(self.name + "穿上五中红蓝校服，伪装成敌方，" + skill.spyRounds + "回合内别人动不了他");
            if (game.mode == 1) {
                // 极寒：红蓝校服厚实，伪装的这几回合顺带保暖，伪装一散保暖跟着散
                self.coldGuardLeft = Math.max(self.coldGuardLeft, skill.spyRounds);
                self.spyWarm = true;
                host.log(self.name + "穿着红蓝校服在极寒里扛冻，保暖" + self.coldGuardLeft + "！");
            }
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return true;
        }
        // CD驱动器：有光盘就摸1张，没光盘就掏一张光盘
        if (skill.cdDrive) {
            CardDef cd = null;
            for (CardDef c : self.hand) if (c != null && "guangpan".equals(c.id)) { cd = c; break; }
            if (cd != null) {
                self.hand.remove(cd);
                game.addDiscard(cd);
                game.drawCards(self, 1);
                String got = self.hand.isEmpty() ? "" : "，摸到【" + self.hand.get(self.hand.size() - 1).name + "】";
                host.log(self.name + "把光盘塞进 CD 驱动器" + got);
            } else {
                CardDef proto = CardLibrary.byId("guangpan");
                if (proto != null) self.hand.add(new CardDef(proto.id, proto.name, proto.stars, proto.skills));
                host.log(self.name + "从 CD 驱动器里掏出一张光盘");
            }
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return true;
        }
        // 钟表 Pro：拿回上次和上上次打出的牌
        if (skill.takeBack2) {
            List<CardDef> wants = new ArrayList<CardDef>();
            if (self.prevPlayed != null && self.prevPlayed != usedCard) wants.add(self.prevPlayed);
            if (self.lastPlayed != null && self.lastPlayed != usedCard && self.lastPlayed != self.prevPlayed) wants.add(self.lastPlayed);
            // 兜底：从弃牌堆里由近到远找两张不是本牌的
            for (int i = game.discard.size() - 1; i >= 0 && wants.size() < 2; i--) {
                CardDef d = game.discard.get(i);
                if (d == usedCard || wants.contains(d)) continue;
                wants.add(d);
            }
            if (wants.isEmpty()) {
                host.log(self.name + "还没出过牌，钟表 Pro 没东西可拿，退回手牌，还能再出一张");
                if (usedCard != null) self.hand.add(usedCard);
                if (usedCard != null) markReturned(self, usedCard.id);
                self.extraPlays = Math.max(self.extraPlays, 1);
                cb.done(); return true;
            }
            StringBuilder names = new StringBuilder();
            for (CardDef w : wants) {
                if (game.discard.contains(w)) game.discard.remove(w);
                else if (game.deck.contains(w)) game.deck.remove(w);
                else self.equips.remove(w);
                self.hand.add(w);
                if (names.length() > 0) names.append("和");
                names.append("【").append(w.name).append("】");
            }
            host.log(self.name + "拨回钟表 Pro，拿回" + names);
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return true;
        }
        // 档案袋：只摸一张，且必须三星以上
        if (skill.drawStar3) {
            int seen = 0; CardDef got = null;
            for (int i = 0; i < 60; i++) {
                int before = self.hand.size();
                game.drawCards(self, 1);
                if (self.hand.size() <= before) break;   // 牌都翻完了
                seen++;
                CardDef d = self.hand.remove(self.hand.size() - 1);
                if (d.stars >= 3) { got = d; break; }
                game.addDiscard(d);
            }
            if (got != null) {
                self.hand.add(got);
                host.log(self.name + "在档案袋里翻到第" + seen + "张，摸出三星以上的【" + got.name + "】");
            } else {
                game.drawCards(self, 1);
                host.log(self.name + "在档案袋里翻了半天没翻到三星以上的牌，只好随便拿了一张");
            }
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return true;
        }
        // 磨尺碗：永久伤害 +1
        if (skill.permDmgUp > 0) {
            self.bonusDmg += skill.permDmgUp;
            host.log(self.name + "在磨尺碗上把尺子开了刃，永久伤害 +" + skill.permDmgUp);
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return true;
        }
        // 语文老师的帽子：永久物理防御 +1
        if (skill.permPhysBlockUp > 0) {
            self.permPhysBlock += skill.permPhysBlockUp;
            host.log(self.name + "戴上语文老师的帽子，永久物理防御 +" + skill.permPhysBlockUp);
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return true;
        }
        // 练肌肉的鲸博鱼：下回合起永久伤害 +1
        if (skill.muscleDmg > 0) {
            self.muscleArmed = true;
            host.log(self.name + "的鲸博鱼练出肌肉，下回合起永久伤害 +" + skill.muscleDmg);
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return true;
        }
        // 一包卫生纸：清掉自己一个自选负面，再捏一张大鼻涕纸
        if (skill.clearOneNeg) {
            String pick = self.isAI ? null : pendingClearNeg;
            pendingClearNeg = null;
            if (pick == null) {
                if (self.virus > 0) pick = "virus";
                else if (self.controlled || self.ctrlStacks > 0) pick = "ctrl";
                else if (self.dot > 0) pick = "dot";
            }
            String what = null;
            if ("virus".equals(pick) && self.virus > 0) { self.virus = 0; what = "新冠感染"; }
            else if ("ctrl".equals(pick) && (self.controlled || self.ctrlStacks > 0)) {
                self.controlled = false; self.ctrlStacks = 0; self.controlSkipped = false; self.coldControl = false; self.ctrlBy = null;
                what = "被控";
            } else if ("dot".equals(pick) && self.dot > 0) { self.dot = 0; self.dotVal = 0; what = "中毒掉血"; }
            if (what == null) {
                // 身上没负面（或者自己选了不擦）：捏不出鼻涕纸，一包卫生纸退回手牌，本回合还能再出一张
                host.log(self.name + "身上没负面，擤不出鼻涕——【一包卫生纸】退回手牌，还能再出一张");
                if (usedCard != null) self.hand.add(usedCard);
                markReturned(self, "yibaoweishengzhi");
                self.extraPlays = Math.max(self.extraPlays, 1);
                cb.done(); return true;
            }
            host.log(self.name + "擤了把鼻涕，清掉了" + what + "，还捏出一张大鼻涕纸");
            CardDef proto = CardLibrary.byId(skill.gainCardId == null ? "dabitizhi" : skill.gainCardId);
            if (proto != null) self.hand.add(new CardDef(proto.id, proto.name, proto.stars, proto.skills));
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return true;
        }
        // 奖状：禁止出牌（正常进不来，兜底退回手牌，不换人）
        if (skill.unplayable) {
            host.log(self.name + "想打奖状，奖状不让出——换一张牌继续");
            if (usedCard != null) self.hand.add(usedCard);
            if (self.isAI) { /* AI 兜底：换牌由 AI 主循环处理 */ }
            cb.done(); return true;
        }
        // 三中战旗：消除对方一个增益 / 四不像：嘲讽 / 铲车：直接铲死 —— 都要选人
        if (skill.removeBuff || skill.taunt || skill.killDirect) {
            if (usedCard != null && "chanchehong".equals(usedCard.id)) host.sfx("chanche_red");
            final List<Player> os = new ArrayList<Player>();
            for (Player o : game.aliveOthers(self)) if (validTargetFor(self, o)) os.add(o);
            if (os.isEmpty()) {
                host.log("场上没有能下手的人，【" + (usedCard == null ? "这张牌" : usedCard.name) + "】退回手牌");
                if (usedCard != null) self.hand.add(usedCard);
                cb.done(); return true;
            }
            final Skill sk = skill;
            final CardDef uc = usedCard;
            final Runnable act = new Runnable() { public void run() {
                java.util.Collections.shuffle(os, game.rng);
                Player first = os.get(0);
                if (sk.removeBuff) {
                    // AI 挑人：优先挑身上真有增益的，别举空旗
                    for (Player o : os) if (hasBuff(o)) { first = o; break; }
                }
                final Player t = first;
                if (sk.killDirect) {
                    CardDef lz = findRoadblock(t);
                    if (lz != null) {
                        t.hand.remove(lz);
                        game.addDiscard(lz);
                        if (uc != null) game.addDiscard(uc);
                        host.log(t.name + "把【" + lz.name + "】横在路上一挡：" + self.name + "的铲车过不来，铲了个空！");
                        cb.done();
                        return;
                    }
                    if (uc != null) game.addDiscard(uc);
                    host.log(self.name + "的铲车直接把" + t.name + "铲死，防都防不住");
                    host.sfx("kill");
                    doKillDirect(self, t, "铲车", cb);
                    return;
                }
                if (sk.removeBuff) {
                    if (uc != null) game.addDiscard(uc);
                    String removed = removeOneBuff(t);
                    if (BUFF_LOCKED.equals(removed)) host.log("三中战旗抹除失败，三中排名没有五中高");
                    else if (removed != null) host.log(self.name + "举起三中战旗，抹掉了" + t.name + "的" + removed);
                    else host.log(t.name + "身上没增益，三中战旗白举了");
                    cb.done(); return;
                }
                // 四不像：嘲讽
                if (uc != null) game.addDiscard(uc);
                t.tauntBy = self;
                host.log(self.name + "抱出四不像恶心了" + t.name + "，" + t.name + "下次出牌只能打" + self.name);
                cb.done();
            }};
            if (self.isAI) { act.run(); return true; }
            host.pickTarget(new TargetCallback() {
                public void picked(Player target) {
                    final Player t = target;
                    if (sk.killDirect) {
                        CardDef rb = findRoadblock(t);
                        if (rb != null) {
                            t.hand.remove(rb);
                            game.addDiscard(rb);
                            if (usedCard != null) game.addDiscard(usedCard);
                            host.log(t.name + "甩出【路障】把铲车拦下，没被铲死");
                            host.sfx("defend");
                            host.post(wrap(cb), 500);
                            return;
                        }
                        if (usedCard != null) game.addDiscard(usedCard);
                        host.log(self.name + "的铲车直接把" + t.name + "铲死，防都防不住");
                        host.sfx("kill");
                        doKillDirect(self, t, "铲车", cb);
                        return;
                    }
                    if (sk.removeBuff) {
                        String removed = removeOneBuff(t);
                        if (BUFF_LOCKED.equals(removed)) {
                            // 五中战旗的增益抹不掉：旗子照样出掉，白举
                            if (usedCard != null) game.addDiscard(usedCard);
                            host.log("三中战旗抹除失败，三中排名没有五中高");
                        } else if (removed != null) {
                            if (usedCard != null) game.addDiscard(usedCard);
                            host.log(self.name + "举起三中战旗，抹掉了" + t.name + "的" + removed);
                        } else {
                            // 对方身上没增益：战旗收回手牌，回合还是自己的，接着出下一张
                            if (usedCard != null) self.hand.add(usedCard);
                            if (usedCard != null) markReturned(self, usedCard.id);
                            self.extraPlays = Math.max(self.extraPlays, 1);
                            host.log(t.name + "身上没增益，三中战旗退回手牌，" + self.name + "还能再出一张");
                        }
                        cb.done(); return;
                    }
                    if (usedCard != null) game.addDiscard(usedCard);
                    t.tauntBy = self;
                    host.log(self.name + "抱出四不像恶心了" + t.name + "，" + t.name + "下次出牌只能打" + self.name);
                    cb.done();
                }
                public void canceled() {
                    if (usedCard != null) self.hand.add(usedCard);
                    game.busy = false; host.clearBattle(); host.render();
                    host.log("取消了，牌退回手牌");
                }
            });
            return true;
        }

        // #18 请假条：百万撤离，收走全场手牌（含自己），直接判胜
        if (skill.winDirect) {
            for (Player o : game.alivePlayers()) {
                for (CardDef c : o.hand) {
                    if (c == null || c.virtual) continue;
                    self.hand.add(c);
                }
                o.hand.clear();
            }
            host.log(self.name + "打出【请假条】：百万撤离，带走所有人（含自己）的牌，直接获胜！");
            if (usedCard != null) game.addDiscard(usedCard);
            game.gameOver = true;
            host.onGameOver(!self.isAI && !self.isRemote, self);
            cb.done(); return true;
        }

        // #28 东北大林子虎：召唤一个只会攻击的生物单位
        if (skill.beastSummon) {
            Player beast = new Player("东北大林子虎", true, 0xE67E22);
            beast.beast = true;
            beast.hp = skill.beastHp;
            beast.maxHp = skill.beastHp;
            beast.permPhysBlock = skill.beastPhysBlock;
            beast.beastAtk = skill.beastAtk;
            beast.beastCtrl = skill.beastCtrl;
            beast.beastRewardId = skill.gainCardId;
            beast.beastBonusStars = skill.beastBonusStars;
            beast.beastBonusCount = skill.beastBonusCount;
            game.players.add(beast);
            host.log(self.name + "召唤出东北大林子虎！15 血、2 永久物防，不能出牌只会攻击，打 8 物理并控 5 回合");
            if (usedCard != null) game.addDiscard(usedCard);
            cb.done(); return true;
        }

        // #26 铲车刷子：刷光目标全部手牌，目标接下来 N 回合不能补牌
        if (skill.sweepAllHand) {
            List<Player> os2 = new ArrayList<Player>();
            for (Player o : game.aliveOthers(self)) if (validTargetFor(self, o)) os2.add(o);
            if (os2.isEmpty()) {
                host.log("场上没有可下手的人，【铲车刷子】退回手牌");
                if (usedCard != null) self.hand.add(usedCard);
                cb.done(); return true;
            }
            final int ban = skill.banRefillTurns;
            final Runnable act = new Runnable() { public void run() {
                java.util.Collections.shuffle(os2, game.rng);
                Player t = os2.get(0);
                int n = t.hand.size();
                for (int i = n - 1; i >= 0; i--) {
                    CardDef c = t.hand.remove(i);
                    game.addDiscard(c);
                }
                t.noDrawTurns = Math.max(t.noDrawTurns, ban);
                t.skipRefillTurn = true;
                host.log(self.name + "用铲车刷子刷光了" + t.name + "的全部手牌（" + n + " 张），接下来 " + ban + " 回合不能补牌");
                if (usedCard != null) game.addDiscard(usedCard);
                cb.done();
            }};
            if (self.isAI) { act.run(); return true; }
            host.pickTarget(new TargetCallback() {
                public void picked(Player target) {
                    java.util.Collections.shuffle(os2, game.rng);
                    Player t = target;
                    int n = t.hand.size();
                    for (int i = n - 1; i >= 0; i--) {
                        CardDef c = t.hand.remove(i);
                        game.addDiscard(c);
                    }
                    t.noDrawTurns = Math.max(t.noDrawTurns, ban);
                    t.skipRefillTurn = true;
                    host.log(self.name + "用铲车刷子刷光了" + t.name + "的全部手牌（" + n + " 张），接下来 " + ban + " 回合不能补牌");
                    if (usedCard != null) game.addDiscard(usedCard);
                    cb.done();
                }
                public void canceled() {
                    if (usedCard != null) self.hand.add(usedCard);
                    game.busy = false; host.clearBattle(); host.render();
                    host.log("取消了，牌退回手牌");
                }
            });
            return true;
        }
        return false;
    }

    /** 铲车：直接铲死，不走防御，也不吃永久防御 */
    private void doKillDirect(final Player self, final Player t, String weapon, final Callback cb) {
        if (t == null || t.dead) { cb.done(); return; }
        t.hp = 0;
        t.deathBy = self == null ? null : self.name;
        t.deathWeapon = weapon;
        t.deathKind = "kill";
        host.floatDamage(t, 99);
        host.render();
        checkWin();
        host.post(wrap(cb), 500);
    }

    /** 消除目标身上一个增益，返回被消掉的名字（没有就返回 null） */
    /** 判断身上有没有三中战旗能抹掉的增益（和 removeOneBuff 同一套口径，不改状态） */
    private boolean hasBuff(Player t) {
        if (t == null) return false;
        return t.permPhysBlock > 0 || t.physBlock > 0 || t.dodgeCount > 0 || t.immuneControl
                || t.headphoneMagic > 0 || t.immunoMagic > 0 || t.dmgX2
                || t.flatDmg > 0 || t.bonusDmg > 0 || t.spyLeft > 0;
    }

    private static final String BUFF_LOCKED = "@wuzhongqiqi";

    private String removeOneBuff(Player t) {
        if (t.permPhysBlock > 0) { t.permPhysBlock = 0; return "永久物理防御"; }
        if (t.physBlock > 0) { int v = t.physBlock; t.physBlock = 0; return "防御" + v; }
        // 五中战旗带来的免伤/免死：三中战旗抹不掉，跳过继续找别的增益
        if (t.dodgeCount > 0 && !t.wzFlagSafe) { t.dodgeCount = 0; return "免疫伤害状态"; }
        if (t.immuneControl) { t.immuneControl = false; return "免控状态"; }
        if (t.headphoneMagic > 0) { t.headphoneMagic = 0; return "静音耳机"; }
        if (t.immunoMagic > 0) { int v = t.immunoMagic; t.immunoMagic = 0; return "免魔" + v; }
        if (t.dmgX2) { t.dmgX2 = false; return "伤害翻倍"; }
        if (t.flatDmg > 0) { int v = t.flatDmg; t.flatDmg = 0; return "固定加伤" + v; }
        if (t.bonusDmg > 0) {
            // 五中战旗给的永久伤害抹不掉：只剩这一份时直接判失败
            int others = t.bonusDmg - t.wzFlagDmg;
            if (others <= 0) return BUFF_LOCKED;
            t.bonusDmg = t.wzFlagDmg;
            return "加伤" + others;
        }
        if (t.spyLeft > 0) { t.spyLeft = 0; return "校服伪装"; }
        return null;
    }

    /** 练肌肉的鲸博鱼：自己用回自己血的牌 → 胖回去，它加的那 1 点伤害撤回（别的加伤牌不受影响） */
    private void revertMuscleOnHeal(Player self) {
        if (self == null) return;
        if (self.muscleArmed) {
            self.muscleArmed = false;
            host.log(self.name + "用了回血牌，鲸博鱼还没练成就胖回去了");
        } else if (self.muscleOn) {
            self.muscleOn = false;
            self.bonusDmg = Math.max(0, self.bonusDmg - 1);
            host.log(self.name + "用了回血牌，鲸博鱼胖回去了，加攻没了");
        }
    }

    /** 铜线圈子极寒追加：踩上去的人下次出牌先摔 1 血 */
    private void maybeSlip(Player p) {
        if (p == null || p.slipLeft <= 0 || p.dead) return;
        int v = p.slipLeft;
        p.slipLeft = 0;
        host.log("【极寒】" + p.name + "踩到铜线圈子滑倒，摔了" + v + "点血");
        loseHpDirect(p, v, "铜线圈子滑倒");
        checkWin();
    }

    /** 2026-11-30 扫描稿：铜线圈子断了 / 极寒滑倒 这类确定性掉血 */
    private void loseHpDirect(Player p, int v, String why) {
        if (p == null || p.dead || v <= 0) return;
        p.hp = Math.max(0, p.hp - (v));
        host.floatDamage(p, v);
        if (p.hp <= 0) {
            p.hp = 0; p.dead = true;
            p.deathKind = "env"; p.deathBy = null; p.deathWeapon = why;
            host.log(p.name + "被" + why + "耗倒了");
        }
    }

    /** 随机弃掉一名玩家手里 N 张牌（进弃牌堆） */
    private void discardRandomN(Player p, int n) {
        for (int i = 0; i < n && !p.hand.isEmpty(); i++) {
            CardDef c = p.hand.remove(game.rng.nextInt(p.hand.size()));
            game.addDiscard(c);
            host.log(p.name + "弃掉了【" + c.name + "】");
        }
        refillIfNeeded(p);
    }

    /** 手牌去重：同一张牌对象被误塞进手里两次时，把后出现的那份换成独立副本，
     *  否则“固态硬盘用一次，其它几张跟着一起变剩2”这种串次数的问题还会冒出来 */
    private void dedupeHand(final Player p) {
        if (p == null) return;
        java.util.Set<CardDef> seen =
                java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<CardDef, Boolean>());
        for (int i = 0; i < p.hand.size(); i++) {
            CardDef c = p.hand.get(i);
            if (c == null) continue;
            if (seen.add(c)) continue;
            CardDef copy = new CardDef(c.id, c.name, c.stars, c.skills);
            copy.copyRemain = c.copyRemain;
            copy.snowCount = c.snowCount;
            copy.freezeLeft = c.freezeLeft;
            copy.disguised = c.disguised;
            copy.virtual = c.virtual;
            p.hand.set(i, copy);
        }
    }

    // ===== 复制技能 =====
    private int copyFull(CardDef c) {
        if (c != null) for (Skill s : c.skills) if (s.copySkill > 0) return s.copySkill;
        return 3;
    }

    private void doCopySkill(final Player self, final int n, final CardDef usedCard, final Callback cb) {
        boolean fix = game == null || game.copyFix;
        // 剩余次数写回手上的独立实例：取消退回后再出牌，按剩余次数继续，不重置回满
        if (usedCard != null) usedCard.copyRemain = n;
        // 复制次数用完：只在这里弃一次牌
        if (n <= 0) { game.addDiscard(usedCard); cb.done(); return; }

        final List<CopyChoice> choices = new ArrayList<CopyChoice>();
        for (Player o : game.aliveOthers(self)) {
            for (CardDef c : o.hand) {
                if (c == null || "tuankan".equals(c.id) || "jiangzhuang".equals(c.id)) continue;   // 团刊/奖状是变卖物，不能被复制
                for (Skill s : c.skills) {
                    if (s.copySkill > 0) continue;
                    if ("attack".equals(s.type) || "control".equals(s.type)
                            || ("func".equals(s.type) && !s.dismantle && !s.immuneControl
                                && !s.transferAll && !s.shieldBy)) {
                        choices.add(new CopyChoice(o, c, s));
                    }
                }
            }
        }
        // 没有可复制的技能：牌退回手牌（不丢弃）
        if (choices.isEmpty()) {
            if (usedCard != null) {
                if (!fix) usedCard.copyRemain = copyFull(usedCard); // 特性模式：退回即重置回满
                self.hand.add(Math.max(0, Math.min(lastPlayedIdx, self.hand.size())), usedCard);
            }
            host.log("没有可复制的技能，卡牌退回手牌");
            cb.done(); return;
        }
        if (self.isAI) {
            CopyChoice ch = choices.get(0);
            applyCopiedSkill(self, ch, n, usedCard, cb);
            return;
        }
        host.askCopy(usedCard, choices, n, new CopyCallback() {
            public void chosen(CopyChoice ch) {
                applyCopiedSkill(self, ch, n, usedCard, cb);
            }
            public void canceled() {
                if (isDrive(usedCard)) host.sfx("drive_fail");
                if (usedCard != null) {
                    usedCard.copyRemain = fix ? n : copyFull(usedCard);
                    self.hand.add(Math.max(0, Math.min(lastPlayedIdx, self.hand.size())), usedCard);
                }
                game.busy = false; host.render();
                host.log("已取消复制，" + (usedCard == null ? "" : "【" + usedCard.name + "】还剩" + usedCard.copyRemain + "次可复制，")
                        + "你可以继续出别的牌或点不出");
            }
        });
    }

    private void applyCopiedSkill(final Player self, final CopyChoice ch, final int n,
                                  final CardDef usedCard, final Callback finalCb) {
        final Skill skill = ch.skill;
        // 战场上先摆着「拿来复制的硬盘/U盘」（出牌时已上战场），再把它复制到的那张牌也摆出来
        if (ch.card != null) host.showPlay(self, ch.card, false);
        if (isDrive(usedCard)) host.sfx("drive_play");
        // 一次复制效果处理完后进入下一次复制（次数 −1）
        final Callback next = new Callback() { public void done() {
            doCopySkill(self, n - 1, usedCard, finalCb);
        }};
        // 复制到伪装假锹：拿过来仍是假锹，打出砸自己 2 血
        if (ch.card != null && ch.card.disguised) {
            CardDef trap = disguiseTrap();
            host.showPlay(self, trap, false);
            host.log("这是把屎一样的锹，砸了自己2血，竟然敢耍俺！");
            CardDef real = CardLibrary.byId("shijiaoqiao");
            game.addDiscard(new CardDef(real.id, real.name, real.stars, real.skills));
            applyDamage(self, self, 2, "phys", false, next);
            return;
        }
        final List<Player> os = game.aliveOthers(self);
        if ("attack".equals(skill.type)) {
            if (os.isEmpty()) { finalCb.done(); return; }
            final CardDef fake = CardDef.makeVirtual("复制", skill);
            // AI 或 AOE/全体类复制牌沿用自动选目标；普通单体攻击让玩家自己选人
            if (self.isAI || skill.allInclusive || skill.allOthers || skill.aoe >= 2) {
                Player t = os.get(game.rng.nextInt(os.size()));
                resolveAttack(self, t, fake, skill, next);
                return;
            }
            host.pickTarget(new TargetCallback() {
                public void picked(Player target) {
                    resolveAttack(self, target, fake, skill, next);
                }
                public void canceled() {
                    host.log("已取消选择目标，本次复制不消耗次数");
                    doCopySkill(self, n, usedCard, finalCb);
                }
            });
        } else if ("control".equals(skill.type)) {
            if (os.isEmpty()) { finalCb.done(); return; }
            final CardDef fake = CardDef.makeVirtual("复制", skill);
            if (self.isAI) {
                resolveControl(self, os.get(0), fake, skill, next);
                return;
            }
            host.pickTarget(new TargetCallback() {
                public void picked(Player target) {
                    resolveControl(self, target, fake, skill, next);
                }
                public void canceled() {
                    host.log("已取消选择目标，本次复制不消耗次数");
                    doCopySkill(self, n, usedCard, finalCb);
                }
            });
        } else {
            resolveFunc(self, skill, null, next);
        }
    }





    // ===== 2026-12-16 新批 53 张：辅助逻辑 =====

    /** 广播控制器：被控的人全解控了就把《运动员进行曲》撤掉，恢复默认背景音乐 */
    private void checkBroadcastMusicEnd() {
        if (!broadcastMusicOn) return;
        for (int i = broadcastControlled.size() - 1; i >= 0; i--) {
            Player t = broadcastControlled.get(i);
            if (t == null || t.dead || !t.controlled || t.ctrlStacks <= 0) broadcastControlled.remove(i);
        }
        if (broadcastControlled.isEmpty()) {
            broadcastMusicOn = false;
            host.bgmMarch(false);
            host.log("广播控制器控的人都缓过来了，《运动员进行曲》停，背景音乐切回来");
        }
    }

    /** 自己是回合开始：免控计时、真伤期间、噪音、糖纸连锁、棉套解冻、延迟到手的牌 */
    private void newBatchTurnStart(final Player p) {
        if (p.immuneNegAll || p.immuneCtrlForever) p.immuneControl = true;
        if (p.immuneCtrlLeft > 0) {
            p.immuneCtrlLeft--;
            if (p.immuneCtrlLeft > 0) {
                p.immuneControl = true;
                host.log(p.name + "还挂着【广播控制器】，剩 " + p.immuneCtrlLeft + " 回合免控");
            } else if (!p.immuneCtrlForever && !p.immuneNegAll) {
                p.immuneControl = false;
                host.log(p.name + "的【广播控制器】效果过去了，可以被控了");
            }
        }
        if (p.dmgTrueLeft > 0) {
            p.dmgTrueLeft--;
            if (p.dmgTrueLeft == 0) host.log(p.name + "的学生会效应结束了，伤害恢复普通");
        }
        if (p.noiseLeft > 0) {
            p.noiseLeft--;
            int dmg = p.noiseDmg > 0 ? p.noiseDmg : 2;
            host.log("【哇哇鱼】的噪音还在响：" + p.name + "对所有人造成 " + dmg + " 魔法");
            for (Player o : game.alivePlayers()) {
                if (o == p || o.dead) continue;
                applyDamage(o, p, dmg, "magic", true, new Callback() { public void done() {} });
            }
            if (p.noiseDraw > 0) game.drawCards(p, p.noiseDraw);
        }
        if (p.chainLeft > 0) chainTick(p);
        if (p.snowCoatLeft > 0) {
            p.snowCoatLeft--;
            if (p.snowCoatLeft == 0) {
                CardDef mt = CardLibrary.byId("mianshoutao");
                if (mt != null) {
                    p.hand.add(new CardDef(mt.id, mt.name, mt.stars, mt.skills));
                    host.log(p.name + "身上的雪化完了，棉套变成一张普通的【棉套】进手牌");
                }
            }
        }
        if (p.pendingCardTurns > 0) {
            p.pendingCardTurns--;
            if (p.pendingCardTurns == 0) deliverPending(p);
        }
    }

    /** 糖纸 / 手机 / 小抄 延迟到手 */
    private void deliverPending(Player p) {
        String id = p.pendingCardId;
        p.pendingCardId = null;
        p.pendingFromPhone = false;
        int fail = p.pendingFailPct;
        int ctrl = p.pendingCtrl;
        p.pendingFailPct = 0;
        p.pendingCtrl = 0;
        if (id == null) return;
        CardDef proto = CardLibrary.byId(id);
        if (proto == null) return;
        if (fail > 0 && game.rng.nextInt(100) < fail) {
            p.controlled = true;
            p.coldControl = false;
            p.controlSkipped = false;
            p.ctrlStacks = Math.max(p.ctrlStacks + (ctrl > 0 ? ctrl : 2), ctrl > 0 ? ctrl : 2);
            if (p.isRemote) sendControlTo(p, ctrl > 0 ? ctrl : 2, false);
            host.log("小抄被老师发现了！【" + proto.name + "】没收，" + p.name + "被控" + (ctrl > 0 ? ctrl : 2) + "回合");
            return;
        }
        p.hand.add(new CardDef(proto.id, proto.name, proto.stars, proto.skills));
        boolean byPhone = p.pendingFromPhone;
        p.pendingFromPhone = false;
        if (byPhone) {
            host.log("外卖到了！" + p.name + "拿到【" + proto.name + "】");
        } else {
            host.log(p.name + "到手了：【" + proto.name + "】");
        }
        host.render();
    }

    /** 糖纸：扔给谁 */
    private void applyChain(Player self, Player t, int turns) {
        t.chainLeft = turns;
        t.chainBy = self;
        host.log(self.name + "把【糖纸】扔给" + t.name + "：老师全家桶连打 " + turns + " 回合（用防御牌能反弹回去）");
        try { host.chainThrow(self, t); } catch (Throwable ignored) {}
    }

    /** 糖纸：老师全家桶一轮一轮打（每回合按顺序上一张战场牌） */
    private void chainTick(final Player victim) {
        victim.chainLeft--;
        int step = 7 - Math.max(0, victim.chainLeft);   // 1..7
        String[][] seq = {
                {"zhansunchi", "2", "phys", "战损尺"},
                {"xiaoshouban", "1", "phys", "小手板"},
                {"yingyuqiangun", "2", "phys", "英语老师的小棍"},
                {"taihegun", "1", "phys", "钛合金小手棍"},
                {"fly_tea", "2", "magic", "苍蝇茶"},
                {"yuwenlaoshidemaozi", "2", "phys", "语文老师的帽子"},
                {"wuli_xiaogun", "0", "ctrl", "物理老师的小棍"}
        };
        int i = Math.min(seq.length - 1, Math.max(0, step - 1));
        String cid = seq[i][0];
        int dmg = Integer.parseInt(seq[i][1]);
        String ele = seq[i][2];
        CardDef def = CardLibrary.byId(cid);
        // 对方手上只要有防御牌，就把这一顿反弹回扔糖纸的人（打完一张防御牌）
        CardDef guard = findAnyDefense(victim);
        if (guard != null && victim.chainBy != null && victim.chainBy != victim) {
            Player back = victim.chainBy;
            victim.hand.remove(guard);
            game.addDiscard(guard);
            host.log(victim.name + "掏出【" + guard.name + "】把老师全家桶原封不动反弹了回去！");
            victim.chainLeft = 0;
            victim.chainBy = null;
            back.chainLeft = 7;
            back.chainBy = back;
            host.render();
            return;
        }
        if (def != null) {
            host.showPlay(victim, def, false);
            host.sfx("hit");
        }
        String nm = seq[i][3];
        if ("ctrl".equals(ele)) {
            victim.controlled = true;
            victim.coldControl = false;
            victim.controlSkipped = false;
            victim.ctrlStacks = Math.max(victim.ctrlStacks + 1, 1);
            host.log("老师全家桶第 7 下：【" + nm + "】抽下来，" + victim.name + "被控 1 回合（防不住）");
        } else {
            host.log("老师全家桶第 " + step + " 下：【" + nm + "】打在" + victim.name + "身上，" + dmg + " 点伤害");
            applyDamage(victim, victim.chainBy == null ? victim : victim.chainBy, dmg, ele, false,
                    new Callback() { public void done() { checkWin(); } });
        }
        if (victim.chainLeft <= 0) {
            victim.chainBy = null;
            host.log("老师全家桶打完了，" + victim.name + "这顿总算过去了");
        }
        host.render();
    }

    /** 手上随便一张防御牌（糖纸反弹用） */
    private CardDef findAnyDefense(Player p) {
        for (CardDef c : p.hand) {
            for (Skill s : c.skills) if ("def".equals(s.type)) return c;
        }
        return null;
    }

    /** 装雪的棉套：控住 + 到点解冻变棉套 */
    private void applySnowCoat(Player self, Player t, int turns, String backId) {
        int n = turns > 0 ? turns : 3;
        if (t.immuneControl || t.immuneCtrlLeft > 0 || t.immuneNegAll) {
            host.log(t.name + "免疫控制，棉套穿不上");
            return;
        }
        t.controlled = true;
        t.coldControl = false;
        t.controlSkipped = false;
        t.ctrlStacks = Math.max(t.ctrlStacks + n, n);
        t.snowCoatLeft = n;
        host.log(self.name + "给" + t.name + "裹上了【装雪的棉套】：控 " + n + " 回合，雪化完就变回普通棉套");
        if (t.isRemote) sendControlTo(t, n, false);
        host.render();
    }

    /** 钓钩尺：偷一个增益过来；没增益就返回 false（牌退回手牌） */
    private boolean stealOneBuff(Player self, Player t) {
        if (t.dmgX2) {
            t.dmgX2 = false; self.dmgX2 = true;
            host.log(self.name + "用【钓钩尺】把" + t.name + "的伤害×2钩了过来！");
            return true;
        }
        if (t.bonusDmg > 0) {
            int v = t.bonusDmg; t.bonusDmg = 0; self.bonusDmg += v;
            host.log(self.name + "用【钓钩尺】钩走了" + t.name + "的伤害 +" + v);
            return true;
        }
        if (t.flatDmg > 0) {
            int v = t.flatDmg; t.flatDmg = 0; self.flatDmg += v;
            host.log(self.name + "用【钓钩尺】钩走了" + t.name + "的固定加伤 +" + v);
            return true;
        }
        if (t.permPhysBlock > 0) {
            int v = t.permPhysBlock; t.permPhysBlock = 0; self.permPhysBlock += v;
            host.log(self.name + "用【钓钩尺】钩走了" + t.name + "的永久物防 " + v);
            return true;
        }
        if (t.physBlock > 0) {
            int v = t.physBlock; t.physBlock = 0; self.physBlock += v;
            host.log(self.name + "用【钓钩尺】钩走了" + t.name + "的物防 " + v);
            return true;
        }
        if (t.immunoMagic > 0 || t.headphoneMagic > 0) {
            int v = t.immunoMagic + t.headphoneMagic;
            t.immunoMagic = 0; t.headphoneMagic = 0; self.immunoMagic += v;
            host.log(self.name + "用【钓钩尺】钩走了" + t.name + "的免魔 " + v + " 回合");
            return true;
        }
        if (t.immuneCtrlLeft > 0) {
            int v = t.immuneCtrlLeft; t.immuneCtrlLeft = 0; t.immuneControl = false;
            self.immuneCtrlLeft = Math.max(self.immuneCtrlLeft, v);
            host.log(self.name + "用【钓钩尺】钩走了" + t.name + "的免控");
            return true;
        }
        if (t.ammo > 0) {
            int v = t.ammo; t.ammo = 0; self.ammo += v;
            host.log(self.name + "用【钓钩尺】钩走了" + t.name + "的弹药 " + v);
            return true;
        }
        // 挂在身上的装备也算增益：370安全卫士、免魔口罩/耳机、跟我跑、反弹甲、物防装这些都要能钩走
        if (stealEquipBuff(self, t)) return true;
        host.log(t.name + "身上没有增益，钩了个空");
        return false;
    }

    /** 钓钩尺：从对方场上挑一件增益装备搬到自身上，并把挂在对方身上的数值一并撤掉 */
    private boolean stealEquipBuff(Player self, Player t) {
        if (t.equips == null || t.equips.isEmpty()) return false;
        for (int i = 0; i < t.equips.size(); i++) {
            CardDef e = t.equips.get(i);
            if (e == null) continue;
            Skill es = null;
            for (Skill sk : e.skills) if ("equip".equals(sk.type)) { es = sk; break; }
            if (es == null) continue;
            // 免死/复活类的不是「增益」而是保命件，五中战旗也不动，避免牵出复活与免伤口径
            if ("reviveOnce".equals(es.eq) || "deathsave".equals(es.eq) || "wuzhongqiqi".equals(e.id)) continue;
            t.equips.remove(i);
            clearEquipBuff(t, es);
            applyEquip(self, e, es);
            host.log(self.name + "用【钓钩尺】把" + t.name + "的【" + e.name + "】钩了过来");
            return true;
        }
        return false;
    }

    /** 装备被打坏/拿走后，重算极寒保暖：身上还有任意保暖装备才算保暖，否则保暖失效 */
    private void recomputeImmuneCold(Player p) {
        if (p == null) return;
        for (CardDef ec : p.equips) {
            if (ec == null || ec.skills == null) continue;
            for (Skill sk : ec.skills) if (sk != null && sk.immuneCold) { p.immuneColdArmed = true; return; }
        }
        p.immuneColdArmed = false;
    }

    /** 把某件装备挂在原主身上的效果撤掉（装备牌本身已经被钩走） */
    private void clearEquipBuff(Player p, Skill sk) {
        if (p == null || sk == null) return;
        String eq = sk.eq;
        if (eq == null) return;
        if ("ondraw".equals(eq)) p.ondraw = false;
        else if ("perm_dmg_x2".equals(eq)) p.dmgX2 = false;
        else if ("immune_ctrl".equals(eq)) { p.immuneCtrlForever = false; p.immuneControl = false; p.warmCold = false; }
        else if ("immune_neg".equals(eq)) p.immuneNegAll = false;
        else if ("bonusdmg".equals(eq)) {
            p.bonusDmg = Math.max(0, p.bonusDmg - sk.val);
            p.wzFlagDmg = Math.max(0, p.wzFlagDmg - sk.val);
        } else if ("immuno_magic".equals(eq)) p.immunoMagic = Math.max(0, p.immunoMagic - sk.turns);
        else if ("headphoneMagic".equals(eq)) p.headphoneMagic = 0;
        else if ("reflectAllMagic".equals(eq)) p.reflectAllMagic = 0;
        else if ("physBlock1".equals(eq)) {
            if (sk.equipPersist) p.permPhysBlock = Math.max(0, p.permPhysBlock - 1);
            else p.physBlock = Math.max(0, p.physBlock - 1);
        } else if ("physBlock2".equals(eq)) p.physBlock = Math.max(0, p.physBlock - (sk.physBlockVal > 0 ? sk.physBlockVal : 2));
        else if ("shovelSnow3".equals(eq)) p.snowToolTurns = 0;
        else if ("shovelChanche".equals(eq)) { p.physBlock = Math.max(0, p.physBlock - 3); p.chancheBlock = 0; }
        else if ("kouzhaoArmor".equals(eq)) p.maskMagic = 0;
        if (sk.immuneCold) recomputeImmuneCold(p);
    }

    /** 哇哇鱼被动：把身上所有负面清掉 */
    private void clearAllNegative(Player p) {
        p.controlled = false;
        p.ctrlStacks = 0;
        p.ctrlBy = null;
        p.controlSkipped = false;
        p.virus = 0;
        p.dot = 0;
        p.dotVal = 0;
        p.curseSlideLeft = 0;
        p.slipLeft = 0;
        p.snowmanLeft = 0;
        p.bagged = false;
        p.hateTurnsLeft = 0;
        p.tauntBy = null;
        p.weakDmgUp = 0;
        p.chainLeft = 0;
        p.chainBy = null;
    }

    /** 手上有没有【路障】（带路障才不怕载具铲死） */
    private CardDef findRoadblock(Player p) {
        for (CardDef c : p.hand) if ("luzhang".equals(c.id)) return c;
        return null;
    }

    /** 身上挂着的那件 ondraw 装备（竹节蛇 / 黄金竹节蛇） */
    private CardDef ondrawEquip(Player p) {
        for (CardDef e : p.equips) {
            if (e == null || e.skills == null) continue;
            for (Skill sk : e.skills) if (sk != null && "ondraw".equals(sk.eq)) return e;
        }
        return null;
    }

    /** 这件装备是不是「装备后不消失」 */
    private boolean hasPersist(CardDef e) {
        if (e == null || e.skills == null) return false;
        for (Skill sk : e.skills) if (sk != null && sk.equipPersist) return true;
        return false;
    }

    /** 把 ondraw 那件装备拿下来（竹节蛇 / 黄金竹节蛇） */
    private void removeOndrawEquip(Player p) {
        CardDef rm = null;
        for (CardDef e : p.equips) {
            for (Skill sk : e.skills) if ("ondraw".equals(sk.eq)) { rm = e; break; }
            if (rm != null) break;
        }
        if (rm != null) { p.equips.remove(rm); game.addDiscard(rm); }
    }
}
