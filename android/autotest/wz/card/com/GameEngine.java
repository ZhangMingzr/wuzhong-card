package wz.card.com;

import java.util.ArrayList;
import java.util.List;

/**
 * 游戏引擎：回合循环、攻击结算、防御、控制、功能、AI。
 * UI 交互通过 EngineHost 完成，引擎本身保持纯逻辑。
 */
public class GameEngine {

    public Game game;
    public EngineHost host;
    private boolean lastDefended;   // 本次攻击是否打出了防御牌（防御后不再被控/砸懵）

    // 等待玩家选择的上下文
    public CardDef pendingCard;        // 已从手牌打出、等待选目标的牌
    public boolean pendingControl;     // 当前等待的是控制类
    public Player pendingAttacker;
    public Skill pendingSkill;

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

    public interface EngineHost {
        void log(String msg);
        void render();
        void post(Runnable r, long delayMs);
        void pickTarget(TargetCallback cb);
        void askDefense(Player attacker, CardDef atkCard, Skill skill, int dmg, DefenseCallback cb);
        void askCopy(List<CopyChoice> choices, int remaining, CopyCallback cb);
        void showPlay(Player owner, CardDef card, boolean isDef);
        void clearBattle();
        void floatDamage(Player target, int amount);
        void onGameOver(boolean win, Player winner);
        /** 真人玩家中途被淘汰（场上还有其他人，没到最后结算） */
        void onPlayerOut(Player p);
        /** 短音效：hit/defend/kill/win/start */
        void sfx(String type);
    }

    public GameEngine(Game game, EngineHost host) {
        this.game = game;
        this.host = host;
    }

    // ===== 回合开始 =====
    public void startTurn() {
        if (game.gameOver) return;
        final Player p = game.current();
        if (p.dead || p.hp <= 0) { p.dead = true; nextTurn(); return; }

        // 回合开始清除一次性状态
        p.immuneControl = false;
        p.roundInvincible = false;   // 地球仪效果过了一回合消失
        p.transferTarget = null;
        p.shieldByTarget = null;
        // 疫苗装备：回合开始清除所有负面效果
        if (p.immunoMagic > 0) {
            if (p.virus > 0 || p.dot > 0 || p.sleep || p.controlled) {
                host.log(p.name + "疫苗清除了身上所有负面状态！");
            }
            p.virus = 0;
            p.dot = 0; p.dotVal = 0;
            p.sleep = false;
            p.controlled = false; p.ctrlStacks = 0;
        }

        // 回合开始效果（顺序执行，每个间隔500ms）
        final List<Runnable> effects = new ArrayList<Runnable>();
        if (p.dot > 0) {
            effects.add(new Runnable() { public void run() {
                p.hp -= p.dotVal; p.dot--;
                host.log(p.name + "红笔-" + p.dotVal);
            }});
        }
        if (p.virus > 0) {
            effects.add(new Runnable() { public void run() {
                if (p.sleep) {
                    host.log(p.name + "在睡觉，新冠被免疫！");
                } else {
                    p.hp -= 1;
                    host.log(p.name + "病毒发作-1");
                }
            }});
        }
        if (p.immunoMagic > 0) {
            effects.add(new Runnable() { public void run() {
                p.immunoMagic--;
                if (p.immunoMagic > 0) host.log(p.name + "疫苗还剩" + p.immunoMagic + "回合");
                else host.log(p.name + "疫苗失效");
            }});
        }
        if (p.reflectAllMagic > 0) {
            effects.add(new Runnable() { public void run() {
                p.reflectAllMagic--;
                if (p.reflectAllMagic > 0) host.log(p.name + "屁还剩" + p.reflectAllMagic + "回合");
                else host.log(p.name + "屁放完了");
            }});
        }
        if (p.sleep) {
            effects.add(new Runnable() { public void run() {
                p.sleep = false;
                host.log(p.name + "醒了");
            }});
        }

        runEffects(effects, new Callback() { public void done() { afterStartTurn(p); } });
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

    /** 挑出 AI 当前能打出的手牌下标 */
    private List<Integer> computeUsable(Player p) {
        List<Integer> usable = new ArrayList<Integer>();
        for (int i = 0; i < p.hand.size(); i++) {
            CardDef c = p.hand.get(i);
            if (c == null || c.skills.length == 0) continue;
            if (game.mode == 1 && isFrozenCard(p, c)) continue;
            if (game.mode == 1 && p.fresh.contains(c)) continue;
            if (game.mode == 1 && isColdDead(c)) continue;
            boolean hasNonDef = false, isHeal = false, isAtk = false;
            for (Skill s : c.skills) {
                if (!"def".equals(s.type)) hasNonDef = true;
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
        for (int k = 0; k < 3 && p.hand.size() < Game.HAND_LIMIT; k++) {
            int idx = -1;
            for (int i = 0; i < game.deck.size(); i++) {
                if (usableAttack(p, game.deck.get(i))) { idx = i; break; }
            }
            if (idx < 0 && !game.discard.isEmpty()) {
                for (CardDef c : game.discard) {
                    if (c != null && !c.virtual) game.deck.add(c);
                }
                game.discard.clear();
                game.shuffleDeck();
                for (int i = 0; i < game.deck.size(); i++) {
                    if (usableAttack(p, game.deck.get(i))) { idx = i; break; }
                }
            }
            if (idx < 0) break;
            p.hand.add(game.deck.remove(idx));
            refilled++;
        }
        if (refilled > 0) host.log(p.name + "没有攻击牌，自动补了 " + refilled + " 张攻击牌");
        return refilled;
    }

    // 回合开始效果结算完：补牌、控制、进入行动
    private void afterStartTurn(final Player p) {
        checkWin();
        if (game.gameOver) return;
        if (p.dead) { nextTurn(); return; }

        // 极寒模式：冻手轮换 / 雪人计时 / 寒冷掉血
        if (game.mode == 1) coldTurnStart(p);

        // 寒冷掉血可能把人打到 0 血：补判一次胜负，0 血不再进入出牌
        checkWin();
        if (game.gameOver) return;
        if (p.dead || p.hp <= 0) { p.dead = true; nextTurn(); return; }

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

        // 被控处理：ctrlStacks=还要跳过的回合数；跳过期间被攻击无法防御
        if (p.controlled) {
            if (p.ctrlStacks > 0) {
                p.ctrlStacks--;
                host.log(p.name + "被控跳过出牌（本回合被控，被打无法防御）");
                game.busy = false;
                host.post(new Runnable() { public void run() { nextTurn(); } }, 700);
                return;
            } else {
                p.controlled = false;
                p.controlSkipped = false;
                host.log(p.name + "恢复了，可以正常出牌");
            }
        }

        if (p.isAI) {
            game.busy = true;
            host.render();
            host.log(p.name + "行动中...");
            host.post(new Runnable() { public void run() { aiTurn(p); } }, 700);
        } else {
            game.busy = false;
            host.render();
            host.log("你的回合——出牌或结束回合");
        }
    }

    // ===== 极寒模式 =====
    /** 保暖装备（免疫冻手被控 / 免疫寒冷掉血） */
    private static final java.util.Set<String> COLD_ARMOR = new java.util.HashSet<String>(
            java.util.Arrays.asList("saoba", "chaojisaozhou", "shisaozhou", "tieqiao",
                    "mianshoutao", "kouzhao", "qixiaoxiaofu", "xiaofu", "xiaofu6", "bingliangtie"));

    /** 被极寒冻坏、出了没效果的牌 */
    private static final java.util.Set<String> COLD_DEAD = new java.util.HashSet<String>(
            java.util.Arrays.asList("zhongbiao", "zhujieren", "fasheqi", "mugong", "guangbo",
                    "yingshoutai", "jixieyingpan", "upan", "nongfusanquan", "kongshuiping",
                    "tiaosheng", "zhujieshe"));

    public boolean hasColdArmor(Player p) {
        if (p.physBlock > 0) return true;
        if (p.coldGuardLeft > 0) return true;
        for (CardDef e : p.equips) {
            if (e != null && COLD_ARMOR.contains(e.id)) return true;
        }
        return false;
    }

    public boolean isFrozenCard(Player p, CardDef c) {
        if (p == null || c == null) return false;
        for (CardDef f : p.frozen) if (f == c) return true;
        return false;
    }

    public boolean isColdDead(CardDef c) {
        return c != null && COLD_DEAD.contains(c.id);
    }

    /** 回合开始的极寒结算 */
    private void coldTurnStart(final Player p) {
        p.ownTurns++;
        boolean immune = p.coldImmuneTurn;   // 上回合跑了操
        p.coldImmuneTurn = false;
        p.fresh.clear();   // 上一回合发到手的回血牌解冻，可以用了
        if (p.coldGuardLeft > 0) p.coldGuardLeft--;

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
            p.hp -= 1;
            host.log(p.name + "顶不住寒冷-1血");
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
        if (n > 0) host.log(p.name + "被冻住 " + n + " 张手牌（不能主动也不能防御）");
    }

    public static final String SNOWBALL_ID = "xueqiu";

    /**
     * 极寒：把一张手牌捏成雪球，雪球牌加到手里（不出牌、不结束回合、不累加冻手计数）。
     * 雪球本身不能再捏成雪球；手里已有雪球时直接融合叠数。
     */
    public boolean makeSnowball(final Player p, final int handIdx) {
        if (game.mode != 1) return false;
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

    /** 极寒：这张牌被打出来时冻坏，没效果 */
    public void coldDeadPlay(final Player p, CardDef card) {
        game.addDiscard(card);
        host.showPlay(p, card, p.isAI);
        if ("tiaosheng".equals(card.id)) {
            host.log(card.name + "被冻硬冻断了，打出去没有任何效果");
        } else if ("zhujieshe".equals(card.id)) {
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
        Player prev = game.current();
        if (prev.dodgeCount > 0) prev.dodgeCount--;
        game.turnIdx = (game.turnIdx + 1) % game.players.size();
        startTurn();
    }

    // ===== 胜负判定 =====
    public void checkWin() {
        Player humanOut = null;
        for (Player p : game.players) {
            if (p.hp <= 0 && !p.dead) {
                p.dead = true;
                host.log(p.name + "出局了！");
                if (!p.isAI) humanOut = p;
            } else if (p.hp > 0 && p.dead) {
                // 血量回到正的：清掉残留的死亡标记，避免误判已出局
                p.dead = false;
            }
        }
        List<Player> alive = game.alivePlayers();
        if (alive.size() <= 1) {
            game.gameOver = true;
            Player winner = alive.size() == 1 ? alive.get(0) : null;
            host.onGameOver(winner != null && !winner.isAI, winner);
            return;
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
        if (handIdx < 0 || handIdx >= p.hand.size()) return;
        CardDef card = p.hand.remove(handIdx);
        game.addDiscard(card);
        p.notePlayed(card);
        game.busy = true;
        host.showPlay(p, card, false);
        host.log("铲车在冰面上直接滑飞了，没有造成伤害，对面也不用防御");
        host.render();
        afterPlay(p);
    }

    // 极寒：把扫帚/铁锹装备到战场（像校服一样挂着，一直扫雪）
    public void equipOnField(final Player p, int handIdx) {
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
        checkWin();
        if (game.gameOver) return;
        // 极寒：连续 3 回合主动出牌 → 下回合被控（冻手）
        if (game.mode == 1) {
            p.atkStreak++;
            if (p.atkStreak >= 3) {
                p.atkStreak = 0;
                if (!p.coldImmuneTurn && !hasColdArmor(p)) {
                    p.controlled = true;
                    p.ctrlStacks = 1;
                    p.coldControl = true;
                    host.log(p.name + "连续3回合出牌，手冻僵了，下回合被冻住不能出牌！");
                } else {
                    host.log(p.name + "身上够暖和，没被冻僵");
                }
            }
        }
        if (p.hand.size() < 4) {
            game.drawCards(p, 10 - p.hand.size());
            host.log(p.name + "补牌到" + p.hand.size() + "张");
        }
        game.busy = true;
        host.render();
        host.post(new Runnable() { public void run() {
            host.clearBattle();
            host.render();
            host.post(new Runnable() { public void run() { nextTurn(); } }, 600);
        }}, 900);
    }

    // ===== 玩家出牌 =====
    public void doPlayerPlay(final int handIdx, final int skillIdx) {
        final Player me = game.players.get(0);
        if (game.gameOver || me.dead || me.hp <= 0) { host.render(); return; }
        if (handIdx < 0 || handIdx >= me.hand.size()) return;
        final CardDef card = me.hand.remove(handIdx);
        final Skill skill = card.skills[skillIdx];
        me.notePlayed(card);
        game.busy = true;
        host.render();
        host.showPlay(me, card, false);
        host.log("你打出【" + card.name + "】：" + skill.text);

        // ===== 极寒模式的特殊判定 =====
        if (game.mode == 1) {
            // 铲车：路面打滑，直接滑飞不造成伤害
            if ("chanche".equals(card.id)) {
                game.addDiscard(card);
                host.log("极寒地滑，铲车直接滑飞了，没有造成伤害");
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
            if (skill.aoe >= 2) {
                final List<Player> targets = new ArrayList<Player>();
                pendingCard = card; pendingSkill = skill; pendingAttacker = me;
                pickAoe(targets, skill.aoe, card, skill, me);
                return;
            }
            pendingCard = card;
            host.pickTarget(new TargetCallback() {
                public void picked(Player target) {
                    pendingCard = null;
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
            resolveFunc(me, skill, card, new Callback() { public void done() { afterPlay(me); } });
        }
    }

    private void pickAoe(final List<Player> targets, final int need, final CardDef card,
                         final Skill skill, final Player me) {
        host.pickTarget(new TargetCallback() {
            public void picked(Player target) {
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
        n.half = s.half; n.quarter = s.quarter; n.sweep = s.sweep; n.trueDmg = s.trueDmg;
        n.destroyHand = s.destroyHand; n.virus = s.virus;
        n.withControl = s.withControl; n.passiveDodge = s.passiveDodge;
        n.dot = s.dot;
        return n;
    }

    private void applyEquip(Player p, CardDef card, Skill skill) {
        p.equips.add(card);
        if ("ondraw".equals(skill.eq)) p.ondraw = true;
        if ("deathsave".equals(skill.eq)) p.deathsave = true;
        if ("bonusdmg".equals(skill.eq)) p.bonusDmg += skill.val;
        if ("immuno_magic".equals(skill.eq)) p.immunoMagic = skill.turns;
        if ("reflectAllMagic".equals(skill.eq)) p.reflectAllMagic = skill.turns;
        if ("physBlock1".equals(skill.eq)) p.physBlock += 1;
        host.log("【" + card.name + "】装备到" + p.name + "的场上");
    }

    // ===== AI 出牌 =====
    public void aiTurn(final Player p) {
        checkWin();
        if (game.gameOver) return;
        if (p.dead || p.hp <= 0) { p.dead = true; nextTurn(); return; }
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
            for (Skill s : c.skills) {
                if ("attack".equals(s.type)) a=true;
                if ("control".equals(s.type)) ct=true;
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

        int chosenIdx = -1, si = -1;
        int minHp = others.isEmpty() ? 10 : others.get(0).hp;

        if (p.hp <= 3 && !heals.isEmpty() && p.hp < p.maxHp) {
            chosenIdx = heals.get(game.rng.nextInt(heals.size()));
            si = pickSkillIndex(p.hand.get(chosenIdx), "heal");
        } else if (p.hp <= 5 && !equips.isEmpty() && p.equips.size() < 3) {
            chosenIdx = equips.get(game.rng.nextInt(equips.size()));
            si = pickSkillIndex(p.hand.get(chosenIdx), "equip");
        } else if (!others.isEmpty() && minHp <= 3 && !atks.isEmpty()) {
            chosenIdx = bestAttack(p, atks, minHp);
            si = pickSkillIndex(p.hand.get(chosenIdx), "attack");
        } else if (!atks.isEmpty() && game.rng.nextDouble() < 0.8) {
            chosenIdx = bestAttack(p, atks, minHp);
            si = pickSkillIndex(p.hand.get(chosenIdx), "attack");
        } else if (!equips.isEmpty() && p.equips.size() < 3) {
            chosenIdx = equips.get(game.rng.nextInt(equips.size()));
            si = pickSkillIndex(p.hand.get(chosenIdx), "equip");
        } else if (!funcs.isEmpty() && game.rng.nextDouble() < 0.5) {
            chosenIdx = funcs.get(game.rng.nextInt(funcs.size()));
            si = pickSkillIndex(p.hand.get(chosenIdx), "func");
        } else if (!ctrls.isEmpty() && game.rng.nextDouble() < 0.5) {
            chosenIdx = ctrls.get(game.rng.nextInt(ctrls.size()));
            si = pickSkillIndex(p.hand.get(chosenIdx), "control");
        } else {
            chosenIdx = usable.get(game.rng.nextInt(usable.size()));
            for (Skill s : p.hand.get(chosenIdx).skills) {
                if (!"def".equals(s.type)) { si = java.util.Arrays.asList(p.hand.get(chosenIdx).skills).indexOf(s); break; }
            }
            if (si < 0) si = 0;
        }

        final CardDef card = p.hand.remove(chosenIdx);
        final Skill skill = card.skills[si];
        p.notePlayed(card);
        host.showPlay(p, card, false);
        host.log(p.name + "打出【" + card.name + "】");

        if ("attack".equals(skill.type)) {
            // 极寒：铲车滑飞，不造成伤害
            if (game.mode == 1 && "chanche".equals(card.id)) {
                game.addDiscard(card);
                host.log(p.name + "的铲车在冰面上直接滑飞，没有造成伤害");
                afterPlay(p);
                return;
            }
            // 极寒：扫帚/铁锹直接装备在战场，不攻击
            if (game.mode == 1 && ("saoba".equals(card.id) || "chaojisaozhou".equals(card.id)
                    || "shisaozhou".equals(card.id) || "tieqiao".equals(card.id))) {
                p.equips.add(card);
                host.log(p.name + "把" + card.name + "装备在战场扫雪");
                afterPlay(p);
                return;
            }
            Player tgt = pickAiTarget(p, others);
            if (tgt == null) { afterPlay(p); return; }
            final Player ft = tgt;
            resolveAttack(p, ft, card, skill, new Callback() { public void done() { afterPlay(p); } });
        } else if ("control".equals(skill.type)) {
            Player t = pickAiTarget(p, others);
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

    private Player pickAiTarget(Player self, List<Player> others) {
        if (others == null || others.isEmpty()) return null;
        // 残血可收割时70%盯最残的，否则随机选，避免所有AI集火同一个人
        Player weakest = others.get(0);
        boolean canFinish = weakest.hp <= 3;
        if (canFinish && game.rng.nextDouble() < 0.7) return weakest;
        return others.get(game.rng.nextInt(others.size()));
    }

    private int bestAttack(Player p, List<Integer> atks, int minEnemyHp) {
        int best = atks.get(0), bestDmg = -1;
        for (int i : atks) {
            int si = pickSkillIndex(p.hand.get(i), "attack");
            Skill s = p.hand.get(i).skills[si];
            int d = s.val;
            if (s.aoe > 0) d = 3;
            if (s.half) d = Math.max(1, (int) Math.ceil(minEnemyHp / 2.0));
            if (d > bestDmg) { bestDmg = d; best = i; }
        }
        return best;
    }

    private int pickSkillIndex(CardDef card, String want) {
        for (int i = 0; i < card.skills.length; i++) {
            Skill s = card.skills[i];
            if ("heal".equals(want)) { if (s.heal > 0) return i; }
            else if (want.equals(s.type)) return i;
        }
        return 0;
    }

    // ===== 攻击结算 =====
    public void resolveAttack(final Player attacker, final Player defender,
                              final CardDef atkCard, final Skill skillIn, final Callback cb) {
        int dmg = skillIn.val;
        final String ele = skillIn.ele == null ? "phys" : skillIn.ele;
        if (skillIn.half) dmg = Math.max(1, (int) Math.floor(defender.hp / 2.0));
        dmg += attacker.bonusDmg + attacker.ammo;
        attacker.ammo = 0;
        final int finalDmg = dmg;

        // 睡觉：无法被攻击
        if (defender.sleep) {
            host.log(defender.name + "在睡觉，攻击无效！");
            game.addDiscard(atkCard);
            host.post(wrap(cb), 700); return;
        }
        // 疫苗/免疫魔法
        if (defender.immunoMagic > 0 && "magic".equals(ele)) {
            host.log(defender.name + "免疫了魔法攻击！");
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
                            defender.ctrlStacks = 1;
                            defender.coldControl = false;
                            host.log(defender.name + "被砸懵，控一回合！");
                        }
                        cb.done();
                    }
                });
                return;
            }
        }
        // allInclusive：对包括自己在内所有人
        if (skillIn.allInclusive) {
            game.addDiscard(atkCard);
            final List<Player> os = new ArrayList<Player>();
            for (Player p : game.players) if (p.hp > 0) os.add(p);
            host.log(attacker.name + "引爆锂电池，对所有人（包括自己）造成" + finalDmg + "魔法伤害！");
            blastAll(attacker, os, 0, finalDmg, ele, cb);
            return;
        }
        // allOthers：对除自己外所有人
        if (skillIn.allOthers) {
            game.addDiscard(atkCard);
            final List<Player> os = new ArrayList<Player>();
            for (Player p : game.players) if (p != attacker && p.hp > 0) os.add(p);
            blastAll(attacker, os, 0, finalDmg, ele, cb);
            return;
        }
        // aoe：随机一人（AI打出aoe牌时，含aoe:2粉笔，随机选一个目标）
        if (skillIn.aoe > 0) {
            List<Player> ao = game.aliveOthers(attacker);
            if (ao.isEmpty()) { game.addDiscard(atkCard); host.post(wrap(cb), 500); return; }
            Player t = ao.get(game.rng.nextInt(ao.size()));
            host.log("随机爆炸！选中" + t.name);
            Skill single = copySingle(skillIn); single.aoe = 0;
            resolveAttack(attacker, t, atkCard, single, cb);
            return;
        }

        host.log(attacker.name + "打" + defender.name + "！伤害" + finalDmg + "（" + ("magic".equals(ele) ? "魔法" : "物理") + "）");

        // 被控无法防御（提前拦截，确保所有攻击路径都硬吃）
        if (defender.controlled) {
            host.log(defender.name + "被控无法防御！");
            if (skillIn.virus) defender.virus = 1;
            if (skillIn.dot != null) { defender.dot = skillIn.dot.turns; defender.dotVal = skillIn.dot.val; }
            game.addDiscard(atkCard);
            doDestroy(skillIn, defender);
            applyDamage(defender, attacker, finalDmg, ele, false, cb);
            return;
        }

        // 真伤（足球）
        if (skillIn.trueDmg) {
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
        // 普通：选防御
        promptDefense(defender, attacker, atkCard, skillIn, finalDmg, ele, cb);
    }

    private void blastAll(final Player attacker, final List<Player> os, final int k,
                          final int dmg, final String ele, final Callback cb) {
        if (k >= os.size()) { host.post(wrap(cb), 500); return; }
        applyDamage(os.get(k), attacker, dmg, ele, true, new Callback() { public void done() {
            host.render();
            host.post(new Runnable() { public void run() { blastAll(attacker, os, k + 1, dmg, ele, cb); } }, 500);
        }});
    }

    // 打碎/扫走对方手牌
    private void doDestroy(Skill skill, Player defender) {
        int count = 0;
        if (skill.destroyHand) count = 1;
        else if (skill.sweep) count = skill.sweepCount;
        for (int i = 0; i < count && !defender.hand.isEmpty(); i++) {
            int ri = game.rng.nextInt(defender.hand.size());
            CardDef c = defender.hand.remove(ri);
            game.addDiscard(c);
            host.log(defender.name + "的【" + c.name + "】被扫走了！");
        }
    }

    // ===== 真伤（足球） =====
    private void handleTrueDmg(final Player attacker, final Player defender,
                               final CardDef atkCard, final Skill skillIn, final int dmg,
                               final String ele, final Callback cb) {
        // 找手里的 dodge / 反打物理牌
        int dodgeIdx = -1; CardDef dodgeCard = null; Skill dodgeSkill = null;
        for (int di = 0; di < defender.hand.size(); di++) {
            CardDef c = defender.hand.get(di);
            if (c == null) continue;
            for (Skill s : c.skills) {
                if ("def".equals(s.type) && ("dodge".equals(s.defMode) || s.reflectPhys)) {
                    dodgeIdx = di; dodgeCard = c; dodgeSkill = s; break;
                }
            }
            if (dodgeCard != null) break;
        }

        if (defender.isAI) {
            boolean lethal = dmg >= defender.hp;
            if (dodgeCard != null && (lethal || game.rng.nextDouble() < 0.5)) {
                defender.hand.remove(dodgeIdx);
                host.showPlay(defender, dodgeCard, true);
                defender.notePlayed(dodgeCard);
                game.addDiscard(atkCard); game.addDiscard(dodgeCard);
                host.log(defender.name + "用" + dodgeCard.name + "闪避了足球真伤！");
                host.post(wrap(cb), 700);
            } else {
                game.addDiscard(atkCard);
                doDestroy(skillIn, defender);
                applyDamage(defender, attacker, dmg, ele, false, cb);
            }
            return;
        }

        // 玩家：弹窗问要不要闪
        if (dodgeCard == null) {
            game.addDiscard(atkCard);
            doDestroy(skillIn, defender);
            applyDamage(defender, attacker, dmg, ele, false, cb);
            return;
        }
        host.askDefense(attacker, atkCard, skillIn, dmg, new DefenseCallback() { public void chosen(CardDef defCard, Skill defSkill) {
            if (defCard != null && defSkill != null && "dodge".equals(defSkill.defMode)) {
                int idx = defender.hand.indexOf(defCard);
                if (idx >= 0) defender.hand.remove(idx);
                host.showPlay(defender, defCard, true);
                defender.notePlayed(defCard);
                game.addDiscard(atkCard); game.addDiscard(defCard);
                host.log(defender.name + "用" + defCard.name + "闪避了真伤！");
                host.post(wrap(cb), 700);
            } else {
                // 硬吃
                game.addDiscard(atkCard);
                doDestroy(skillIn, defender);
                applyDamage(defender, attacker, dmg, ele, false, cb);
            }
        }});
    }

    // ===== 防御选择 =====
    private void promptDefense(final Player defender, final Player attacker,
                               final CardDef atkCard, final Skill skillIn, final int dmg,
                               final String ele, final Callback cb) {
        lastDefended = false;
        // 被控中的人无法防御，直接硬吃（与原版一致）
        if (defender.controlled) {
            host.log(defender.name + "被控无法防御！");
            noDefense(attacker, defender, atkCard, skillIn, dmg, ele, cb);
            return;
        }
        // 极寒：雪人不能防御
        if (game.mode == 1 && defender.snowmanLeft > 0) {
            host.log(defender.name + "是雪人，不能防御！");
            noDefense(attacker, defender, atkCard, skillIn, dmg, ele, cb);
            return;
        }
        if (defender.isAI) {
            // AI 自动选防御牌
            int chosen = -1; Skill chosenSkill = null;
            List<Integer> valid = new ArrayList<Integer>();
            for (int i = 0; i < defender.hand.size(); i++) {
                CardDef c = defender.hand.get(i);
                if (c == null) continue;
                if (game.mode == 1 && isFrozenCard(defender, c)) continue;
                for (Skill s : c.skills) {
                    if (canAIUse(s, skillIn, ele)) { valid.add(i); chosenSkill = s; break; }
                }
            }
            boolean lethal = dmg >= defender.hp;
            if (!valid.isEmpty()) {
                // 优先完全格挡/dodge
                int full = -1; Skill fs = null;
                for (int i : valid) {
                    CardDef c = defender.hand.get(i);
                    for (Skill s : c.skills) {
                        if ("def".equals(s.type) && ("dodge".equals(s.defMode) || s.eleBlock != null
                                || s.reflectPhys || s.dmg >= dmg)) { full = i; fs = s; break; }
                    }
                    if (full >= 0) break;
                }
                if (lethal || defender.hp <= 5 || full >= 0) { chosen = full >= 0 ? full : valid.get(0); }
                else if (game.rng.nextDouble() < 0.4) { chosen = valid.get(game.rng.nextInt(valid.size())); }
            }
            if (chosen >= 0) {
                lastDefended = true;
                CardDef defCard = defender.hand.remove(chosen);
                Skill defSkill = findDefSkill(defCard, ele, skillIn);
                resolveDefense(attacker, defender, atkCard, skillIn, defCard, defSkill, dmg, ele, cb);
            } else {
                noDefense(attacker, defender, atkCard, skillIn, dmg, ele, cb);
            }
        } else {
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
    private void transferOrShield(final Player attacker, final Player defender, final CardDef atkCard,
                                  final CardDef defCard, final Skill defSkill, final Skill atkSkill,
                                  final int dmg, final String ele, final Callback cb,
                                  final boolean isTransfer) {
        List<Player> candidates = game.aliveOthers(defender);
        if (defender.isAI) {
            Player t = null;
            for (Player p : candidates) if (p != attacker) { t = p; break; }
            if (t == null && !candidates.isEmpty()) t = candidates.get(0);
            if (t == null) {
                game.addDiscard(atkCard); game.addDiscard(defCard);
                applyDamage(defender, attacker, dmg, ele, false, cb);
                return;
            }
            final Player ft = t;
            game.addDiscard(atkCard); game.addDiscard(defCard);
            applyDamage(ft, attacker, dmg, ele, false, new Callback() {
                public void done() { host.post(wrap(cb), 700); }
            });
            return;
        }
        // 玩家：弹目标选择
        host.pickTarget(new TargetCallback() {
            public void picked(Player t) {
                game.addDiscard(atkCard); game.addDiscard(defCard);
                host.log(isTransfer ? (defender.name + "的校牌把伤害转给" + t.name)
                                    : (defender.name + "的跟我跑让" + t.name + "扛伤"));
                applyDamage(t, attacker, dmg, ele, false, new Callback() {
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

    private boolean canAIUse(Skill s, Skill atk, String ele) {
        if (!"def".equals(s.type)) return false;
        if ("special_vaccine".equals(s.defMode)) return false;
        if ("dodge".equals(s.defMode)) return true;
        if (s.reflectPhys) return true;
        if (s.eleBlock != null) return s.eleBlock.equals(ele);
        if (s.defOnly != null) return s.defOnly.equals(ele);
        if (s.dismantle || s.transferAll || s.shieldBy) return true;
        if (s.dmg > 0) return "phys".equals(ele);   // 普通格挡只防物理
        return true;
    }

    // 不防御：硬吃
    private void noDefense(final Player attacker, final Player defender, final CardDef atkCard,
                           final Skill skillIn, final int dmg, final String ele, final Callback cb) {
        game.addDiscard(atkCard);
        if (skillIn.virus) { defender.virus = 1; host.log(defender.name + "感染新冠！每回合-1血"); }
        if (skillIn.dot != null) { defender.dot = skillIn.dot.turns; defender.dotVal = skillIn.dot.val; host.log(defender.name + "被红笔标记！"); }
        doDestroy(skillIn, defender);
        applyDamage(defender, attacker, dmg, ele, false, new Callback() { public void done() {
            if (skillIn.withControl) {
                if (defender.immuneControl) host.log(defender.name + "本回合无法被控，控制无效！");
                else { defender.controlled = true; defender.ctrlStacks = 1; defender.coldControl = false; defender.controlSkipped = false; }
            }
            cb.done();
        }});
    }

    // 防御结算（处理各种防御类型）
    private void resolveDefense(final Player attacker, final Player defender, final CardDef atkCard,
                                final Skill skillIn, final CardDef defCard, final Skill defSkill,
                                final int dmg, final String ele, final Callback cb) {
        host.showPlay(defender, defCard, true);
        host.sfx("defend");
        // 被动出的防御牌也记为上次出的牌，钟表可拿回
        defender.notePlayed(defCard);

        // 螺丝刀拆解
        if (defSkill.dismantle) {
            host.log(defender.name + "用螺丝刀拆掉了" + attacker.name + "的【" + atkCard.name + "】！");
            game.addDiscard(atkCard); game.addDiscard(defCard);
            host.post(wrap(cb), 700); return;
        }
        // 疫苗应急：只清病毒，不挡物理/魔法伤害，攻击照常打到防御者
        if ("special_vaccine".equals(defSkill.defMode)) {
            defender.virus = 0;
            host.log(defender.name + "用疫苗清除了身上的病毒，但没能挡住这次攻击！");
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
        // 反打物理（军体拳/太极拳）
        if (defSkill.reflectPhys) {
            int rv = defSkill.reflectVal > 0 ? defSkill.reflectVal : 1;
            host.log(defender.name + "用" + defCard.name + "免疫攻击，反打" + rv + "物理！");
            game.addDiscard(atkCard); game.addDiscard(defCard);
            if (defSkill.destroyOnDef && !attacker.hand.isEmpty()) {
                int di = game.rng.nextInt(attacker.hand.size());
                CardDef dc = attacker.hand.remove(di);
                game.addDiscard(dc);
                host.log(defender.name + "用军体拳打碎了" + attacker.name + "的【" + dc.name + "】！");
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
        // 跟我跑
        if (defSkill.shieldBy) {
            transferOrShield(attacker, defender, atkCard, defCard, defSkill, skillIn, dmg, ele, cb, false);
            return;
        }
        // dodge 闪避
        if ("dodge".equals(defSkill.defMode)) {
            if ("yunlu".equals(defCard.id)) {
                defender.dodgeCount = 3;
                host.log(defender.name + "韵律操！本回合和接下来2回合免疫对方伤害");
            } else {
                host.log(defender.name + "完全闪避了攻击！");
                if (skillIn.virus && defender.virus > 0) { defender.virus = 0; }
                game.addDiscard(atkCard); game.addDiscard(defCard);
                host.post(wrap(cb), 700); return;
            }
        }

        // 计算格挡量
        int block = 0; boolean blocked = false;
        if (defSkill.eleBlock != null) {
            if (defSkill.eleBlock.equals(ele)) { block = dmg; blocked = true; host.log(defender.name + "免疫了" + ("magic".equals(ele)?"魔法":"物理") + "攻击！"); }
            else host.log(defender.name + "的防具挡不住" + ("magic".equals(ele)?"魔法":"物理") + "伤害！");
        } else if (defSkill.defOnly != null) {
            if (defSkill.defOnly.equals(ele)) block = Math.min(defSkill.dmg, dmg);
        } else {
            block = Math.min(defSkill.dmg, dmg);
            host.log(defender.name + "挡了" + block + "点");
        }
        game.addDiscard(atkCard); game.addDiscard(defCard);
        final int remaining = dmg - block;
        if (remaining > 0) {
            applyDamage(defender, attacker, remaining, ele, false, new Callback() { public void done() {
                doDestroy(skillIn, defender);
                // 打出了防御牌：附带的被控/砸懵一律无效（只有硬吃才会被控）
                host.post(wrap(cb), 500);
            }});
        } else {
            host.log("攻击被化解");
            doDestroy(skillIn, defender);
            host.post(wrap(cb), 700);
        }
    }

    // ===== 伤害结算 =====
    public void applyDamage(final Player target, final Player source, int rawDmg, String ele,
                            boolean isAOE, final Callback cb) {
        if (rawDmg <= 0) { cb.done(); return; }

        // 大连汽水·屁：伤害转魔法打除目标外所有人
        if (target.reflectAllMagic > 0 && !isAOE) {
            host.log(target.name + "的大连汽水·屁把伤害转成魔法打给所有人！");
            List<Player> others = new ArrayList<Player>();
            for (Player p : game.players) if (p != target && p.hp > 0) others.add(p);
            target.reflectAllMagic--;
            for (Player o : others) applyDamage(o, source, rawDmg, "magic", true, new Callback() { public void done() {} });
            cb.done();
            return;
        }

        // 地球仪：本回合免疫所有伤害
        if (target.roundInvincible) {
            host.log(target.name + "的地球仪挡掉了所有伤害！");
            cb.done();
            return;
        }

        // 极寒：雪人受到物理伤害×2
        if (game.mode == 1 && target.snowmanLeft > 0 && "phys".equals(ele)) {
            rawDmg = rawDmg * 2;
            host.log(target.name + "是雪人，物理伤害翻倍！");
        }

        // 校服/棉手套：抵消1点物理伤害然后装备消失
        if ("phys".equals(ele) && target.physBlock > 0) {
            target.physBlock--;
            rawDmg = Math.max(0, rawDmg - 1);
            host.log(target.name + "的校服抵消了1点物理伤害！");
            // 移除一件physBlock装备
            for (int i = target.equips.size()-1; i >= 0; i--) {
                CardDef ec = target.equips.get(i);
                if (ec.skills.length > 0 && "physBlock1".equals(ec.skills[0].eq)) {
                    target.equips.remove(i);
                    game.addDiscard(ec);
                    host.log(ec.name + "消失了！");
                    break;
                }
            }
        }

        target.hp -= rawDmg;
        host.floatDamage(target, rawDmg);
        host.sfx("hit");
        host.log(target.name + "受" + rawDmg + "伤害！剩" + Math.max(0, target.hp) + "血");

        // 竹节蛇：被攻击摸一张
        if (target.ondraw) {
            target.ondraw = false;
            removeEquip(target, "zhujieshe");
            game.drawCards(target, 1);
            host.log(target.name + "的竹节蛇触发摸一张牌后消失！");
            host.render();
        }
        // 五中战旗复活
        if (target.hp <= 0 && target.deathsave) {
            target.deathsave = false;
            removeEquip(target, "wuzhongqiqi");
            target.hp = 1;
            host.log(target.name + "的五中战旗复活！剩1血");
        }
        // 任何人被打死都播死亡音效，并立即结算死亡（避免血量0还能出牌）
        if (target.hp <= 0) host.sfx("kill");
        checkWin();
        cb.done();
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
    public void resolveControl(final Player attacker, final Player target, final CardDef atkCard,
                               final Skill skill, final Callback cb) {
        // 玩家被控制：弹防御窗（只能dodge）
        if (!target.isAI) {
            host.askDefense(attacker, atkCard, skill, 0, new DefenseCallback() { public void chosen(CardDef defCard, Skill defSkill) {
                if (defCard != null && defSkill != null && "dodge".equals(defSkill.defMode)) {
                    int idx = target.hand.indexOf(defCard);
                    if (idx >= 0) target.hand.remove(idx);
                    host.showPlay(target, defCard, true);
                    game.addDiscard(atkCard); game.addDiscard(defCard);
                    host.log(target.name + "用【" + defCard.name + "】闪避，控制被挡掉！");
                    host.post(wrap(cb), 700);
                } else {
                    applyControl(attacker, target, atkCard, skill, cb);
                }
            }});
        } else {
            // AI：70%用dodge
            CardDef dodge = null; int dodgeIdx = -1;
            for (int i = 0; i < target.hand.size(); i++) {
                CardDef c = target.hand.get(i);
                for (Skill s : c.skills) {
                    if ("def".equals(s.type) && "dodge".equals(s.defMode)) { dodge = c; dodgeIdx = i; break; }
                }
                if (dodge != null) break;
            }
            if (dodge != null && game.rng.nextDouble() < 0.7) {
                target.hand.remove(dodgeIdx);
                game.addDiscard(atkCard); game.addDiscard(dodge);
                host.log(target.name + "用【" + dodge.name + "】闪避，控制被挡掉！");
                host.post(wrap(cb), 700);
            } else {
                applyControl(attacker, target, atkCard, skill, cb);
            }
        }
    }

    private void applyControl(Player attacker, Player target, CardDef atkCard, Skill skill, Callback cb) {
        game.addDiscard(atkCard);
        if (target.immuneControl) {
            host.log(target.name + "本回合无法被控，控制无效！");
        } else {
            int turns = skill.ctrlTurns > 0 ? skill.ctrlTurns : 1;
            target.controlled = true; target.coldControl = false;
            target.ctrlStacks = turns;
            target.controlSkipped = false;
            host.log(target.name + "被控制！" + turns + "回合不能出牌");
        }
        host.post(wrap(cb), 700);
    }

    // ===== 功能牌 =====
    public void resolveFunc(final Player self, final Skill skill, final CardDef usedCard,
                            final Callback cb) {
        // 复制技能由 doCopySkill 自己管理弃牌/退回
        if (skill.copySkill > 0) {
            doCopySkill(self, skill.copySkill, usedCard, cb);
            return;
        }
        // 回血牌：满血时不能用，退回手牌（虚拟牌无实体可退）
        if (skill.heal > 0 && self.hp >= self.maxHp) {
            host.log("已经满血了，用不了回血牌，牌退回手牌");
            if (usedCard != null) self.hand.add(usedCard);
            cb.done(); return;
        }

        if (skill.ammo > 0) {
            self.ammo += skill.ammo;
            host.log("下次攻击+1");
        } else if (skill.draw > 0) {
            game.drawCards(self, skill.draw);
            host.log(self.name + "摸了" + skill.draw + "张牌");
        } else if (skill.heal > 0) {
            int amt = skill.heal >= 99 ? self.maxHp - self.hp : skill.heal;
            self.hp = Math.min(self.maxHp, self.hp + amt);
            if (self.hp > 0) self.dead = false;
            host.log(self.name + "回了" + amt + "血，现在" + self.hp + "/" + self.maxHp);
        } else if (skill.sleep) {
            self.sleep = true;
            host.log(self.name + "睡着了，本回合不会被攻击");
        } else if (skill.immuneControl) {
            self.immuneControl = true;
            host.log(self.name + "本回合无法被控！");
        } else if (skill.roundInvincible) {
            self.roundInvincible = true;
            host.log(self.name + "打开地球仪，接下来一回合不受伤害！");
        } else if (skill.stealCard) {
            List<Player> os = game.aliveOthers(self);
            if (!os.isEmpty()) {
                Player t = os.get(game.rng.nextInt(os.size()));
                if (!t.hand.isEmpty()) {
                    int idx = game.rng.nextInt(t.hand.size());
                    CardDef c = t.hand.remove(idx);
                    self.hand.add(c);
                    host.log(self.name + "钩走了" + t.name + "的【" + c.name + "】");
                } else host.log(t.name + "没手牌可偷");
            }
        } else if (skill.takeBack) {
            // 取上一张牌：此时 lastPlayed 已被钟表本身覆盖，真正的上一张在 prevPlayed
            CardDef want = self.prevPlayed;
            if (want == null) {
                host.log("还没有出过牌，没有可拿回的");
            } else if (want == usedCard) {
                host.log("没有可拿回的上一张牌");
            } else if (game.discard.contains(want)) {
                game.discard.remove(want);
                self.hand.add(want);
                host.log(self.name + "拿回了上次出的【" + want.name + "】");
            } else {
                host.log("上次出的【" + want.name + "】不在弃牌堆，拿不回来");
            }
        }
        if (usedCard != null) game.addDiscard(usedCard);
        cb.done();
    }

    // ===== 复制技能 =====
    private void doCopySkill(final Player self, final int n, final CardDef usedCard, final Callback cb) {
        // 复制次数用完：只在这里弃一次牌
        if (n <= 0) { game.addDiscard(usedCard); cb.done(); return; }

        final List<CopyChoice> choices = new ArrayList<CopyChoice>();
        for (Player o : game.aliveOthers(self)) {
            for (CardDef c : o.hand) {
                if (c == null) continue;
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
            if (usedCard != null) self.hand.add(usedCard);
            host.log("没有可复制的技能，卡牌退回手牌");
            cb.done(); return;
        }
        if (self.isAI) {
            CopyChoice ch = choices.get(0);
            applyCopiedSkill(self, ch.skill, new Callback() { public void done() {
                doCopySkill(self, n - 1, usedCard, cb);
            }});
            return;
        }
        host.askCopy(choices, n, new CopyCallback() {
            public void chosen(CopyChoice ch) {
                applyCopiedSkill(self, ch.skill, new Callback() { public void done() {
                    doCopySkill(self, n - 1, usedCard, cb);
                }});
            }
            public void canceled() {
                if (usedCard != null) self.hand.add(usedCard);
                game.busy = false; host.render();
                host.log("已取消复制，你可以继续出别的牌或点不出");
            }
        });
    }

    private void applyCopiedSkill(final Player self, final Skill skill, final Callback cb) {
        if ("attack".equals(skill.type)) {
            List<Player> os = game.aliveOthers(self);
            if (os.isEmpty()) { cb.done(); return; }
            Player t = os.get(game.rng.nextInt(os.size()));
            CardDef fake = CardDef.makeVirtual("复制", skill);
            resolveAttack(self, t, fake, skill, cb);
        } else if ("control".equals(skill.type)) {
            List<Player> os = game.aliveOthers(self);
            if (os.isEmpty()) { cb.done(); return; }
            CardDef fake = CardDef.makeVirtual("复制", skill);
            resolveControl(self, os.get(0), fake, skill, cb);
        } else {
            resolveFunc(self, skill, null, cb);
        }
    }




}
