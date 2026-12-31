package wz.card.com;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 单机残局存档：按玩法模式各存一份快照，退出/后台被杀后可从主菜单「打残局」接着打。
 * 联机对局不保存；已结束的对局不保留残局。
 * 快照尽量全量保留运行时状态（含仇恨、转移/护盾/雪球来源引用、上一张/上两张牌、冻结/新牌列表、随机种子）。
 */
public class ResumeStore {

    private static final String DIR = "wz_resume";

    private static File file(Context ctx, int mode) {
        File dir = new File(ctx.getFilesDir(), DIR + "_" + AccountManager.currentId(ctx));
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, "resume_" + mode + ".json");
    }

    public static boolean hasResume(Context ctx, int mode) {
        try {
            File f = file(ctx, mode);
            return f.exists() && f.length() > 0;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void clear(Context ctx, int mode) {
        try {
            File f = file(ctx, mode);
            if (f.exists()) f.delete();
        } catch (Throwable ignored) {}
    }

    /** 保存当前单机对局快照（已结束/联机时不写）。 */
    public static void save(Context ctx, Game g) {
        if (ctx == null || g == null || g.gameOver) return;
        try {
            JSONObject root = new JSONObject();
            root.put("mode", g.mode);
            root.put("turnIdx", g.turnIdx);
            root.put("fieldRound", g.fieldRound);
            root.put("lastActorIdx", g.lastActorIdx);
            root.put("pendingGas", g.pendingGas);
            root.put("crazy", g.crazy);
            root.put("copyFix", g.copyFix);
            root.put("training", g.training);
            root.put("paused", g.paused);
            root.put("rngSeed", g.rngSeed);
            root.put("qin5", g.qin5 == null ? "" : g.qin5);
            root.put("allowMods", g.allowMods);
            root.put("bagongStarted", g.bagongStarted);
            root.put("bagongStartRound", g.bagongStartRound);
            root.put("customDmgBonus", g.customDmgBonus);
            root.put("customHandCap", g.customHandCap);
            root.put("customNoRefill", g.customNoRefill);
            root.put("roundPlayed", cardsToJson(g.roundPlayed));
            root.put("turnPlayed", cardsToJson(g.turnPlayed));
            root.put("lastTurnPlayed", cardsToJson(g.lastTurnPlayed));
            root.put("bagongStarted", g.bagongStarted);
            root.put("bagongStartRound", g.bagongStartRound);
            root.put("deck", cardsToJson(g.deck));
            root.put("discard", cardsToJson(g.discard));
            JSONArray pa = new JSONArray();
            for (Player p : g.players) pa.put(playerToJson(g, p));
            root.put("players", pa);

            File f = file(ctx, g.mode);
            FileOutputStream fos = new FileOutputStream(f);
            fos.write(root.toString().getBytes(Charset.forName("UTF-8")));
            fos.flush();
            fos.close();
        } catch (Throwable ignored) {}
    }

    /** 读回某模式的残局；无效/损坏返回 null。 */
    public static Game load(Context ctx, int mode) {
        try {
            File f = file(ctx, mode);
            if (!f.exists()) return null;
            FileInputStream fis = new FileInputStream(f);
            byte[] buf = new byte[(int) f.length()];
            int read = 0;
            while (read < buf.length) {
                int n = fis.read(buf, read, buf.length - read);
                if (n < 0) break;
                read += n;
            }
            fis.close();
            JSONObject root = new JSONObject(new String(buf, 0, read, "UTF-8"));
            if (root.optInt("mode", -1) != mode) return null;

            Game g = new Game();
            g.mode = root.optInt("mode", mode);
            g.turnIdx = root.optInt("turnIdx", 0);
            g.fieldRound = root.optInt("fieldRound", 0);
            g.lastActorIdx = root.optInt("lastActorIdx", -1);
            g.pendingGas = root.optInt("pendingGas", 0);
            g.crazy = root.optBoolean("crazy", false);
            g.copyFix = root.optBoolean("copyFix", true);
            g.training = root.optBoolean("training", false);
            g.paused = root.optBoolean("paused", false);
            g.rngSeed = root.optLong("rngSeed", System.nanoTime());
            g.qin5 = root.optString("qin5", "");
            g.allowMods = root.optBoolean("allowMods", true);
            g.bagongStarted = root.optBoolean("bagongStarted", false);
            g.bagongStartRound = root.optInt("bagongStartRound", 0);
            g.customDmgBonus = root.optInt("customDmgBonus", 0);
            g.customHandCap = root.optInt("customHandCap", 0);
            g.customNoRefill = root.optBoolean("customNoRefill", false);
            g.roundPlayed.addAll(cardsFromJson(root.optJSONArray("roundPlayed")));
            g.turnPlayed.addAll(cardsFromJson(root.optJSONArray("turnPlayed")));
            g.lastTurnPlayed.addAll(cardsFromJson(root.optJSONArray("lastTurnPlayed")));
            g.bagongStarted = root.optBoolean("bagongStarted", false);
            g.bagongStartRound = root.optInt("bagongStartRound", 0);
            g.rng = new Random(g.rngSeed);
            g.deck = cardsFromJson(root.optJSONArray("deck"));
            g.discard = cardsFromJson(root.optJSONArray("discard"));

            JSONArray pa = root.optJSONArray("players");
            if (pa == null || pa.length() == 0) return null;
            List<Player> restored = new ArrayList<Player>();
            for (int i = 0; i < pa.length(); i++) {
                JSONObject po = pa.optJSONObject(i);
                if (po == null) continue;
                restored.add(playerFromJson(po));
            }
            g.players.addAll(restored);
            if (g.players.isEmpty()) return null;

            // 第二遍：按玩家下标重建引用（转移目标 / 护盾目标 / 雪球来源 / 仇恨表）
            for (int i = 0; i < restored.size(); i++) {
                JSONObject po = pa.optJSONObject(i);
                Player p = restored.get(i);
                if (po == null) continue;
                p.transferTarget = refPlayer(restored, po.optInt("tTransfer", -1));
                p.shieldByTarget = refPlayer(restored, po.optInt("tShield", -1));
                p.snowballSrc = refPlayer(restored, po.optInt("tSnow", -1));
                p.chainBy = refPlayer(restored, po.optInt("tChain", -1));
                p.hateTarget = refPlayer(restored, po.optInt("tHate", -1));
                p.tauntBy = refPlayer(restored, po.optInt("tTaunt", -1));
                // 已经不在被控状态（=到了岛上），就别再留着"骑在鱼上"
                if (p.riverRiding && !p.controlled) p.riverRiding = false;
                JSONArray rmates = po.optJSONArray("riverMates");
                if (rmates != null) {
                    for (int k = 0; k < rmates.length(); k++) {
                        Player m = refPlayer(restored, rmates.optInt(k, -1));
                        if (m != null && m != p && !p.riverMates.contains(m)) p.riverMates.add(m);
                    }
                }
                JSONArray hate = po.optJSONArray("hate");
                if (hate != null) {
                    for (int k = 0; k < hate.length(); k++) {
                        JSONObject ho = hate.optJSONObject(k);
                        if (ho == null) continue;
                        Player t = refPlayer(restored, ho.optInt("t", -1));
                        if (t != null) p.hate.put(t, ho.optInt("v", 0));
                    }
                }
            }
            return g;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Player refPlayer(List<Player> all, int idx) {
        if (idx < 0 || idx >= all.size()) return null;
        return all.get(idx);
    }

    // ===== 卡牌 =====

    private static JSONArray cardsToJson(List<CardDef> cards) throws org.json.JSONException {
        JSONArray arr = new JSONArray();
        if (cards == null) return arr;
        for (CardDef c : cards) {
            JSONObject o = cardToJson(c);
            if (o != null) arr.put(o);
        }
        return arr;
    }

    private static JSONObject cardToJson(CardDef c) throws org.json.JSONException {
        if (c == null || c.virtual) return null;
        JSONObject o = new JSONObject();
        o.put("id", c.id);
        o.put("cr", c.copyRemain);
        o.put("sc", c.snowCount);
        o.put("fl", c.freezeLeft);
        o.put("dg", c.disguised);
        return o;
    }

    private static List<CardDef> cardsFromJson(JSONArray arr) {
        List<CardDef> list = new ArrayList<CardDef>();
        if (arr == null) return list;
        for (int i = 0; i < arr.length(); i++) {
            CardDef c = cardFromJson(arr.optJSONObject(i));
            if (c != null) list.add(c);
        }
        return list;
    }

    private static CardDef cardFromJson(JSONObject o) {
        if (o == null) return null;
        CardDef c = cloneById(o.optString("id", ""));
        if (c == null) return null;
        c.copyRemain = o.optInt("cr", -1);
        c.snowCount = o.optInt("sc", 1);
        c.freezeLeft = o.optInt("fl", 3);
        c.disguised = o.optBoolean("dg", false);
        return c;
    }

    private static CardDef cloneById(String id) {
        CardDef proto = CardLibrary.byId(id);
        if (proto == null) return null;
        return new CardDef(proto.id, proto.name, proto.stars, proto.skills);
    }

    // ===== 玩家 =====

    private static int idxOf(List<Player> all, Player t) {
        if (t == null) return -1;
        return all.indexOf(t);
    }

    private static JSONObject playerToJson(Game g, Player p) throws org.json.JSONException {
        JSONObject o = new JSONObject();
        o.put("name", p.name);
        o.put("hp", p.hp);
        o.put("maxHp", p.maxHp);
        o.put("isAI", p.isAI);
        o.put("isRemote", p.isRemote);
        o.put("avatarColor", p.avatarColor);
        o.put("avatarEmoji", p.avatarEmoji == null ? "" : p.avatarEmoji);
        o.put("netSlot", p.netSlot);
        o.put("dead", p.dead);
        o.put("team", p.team == null ? "" : p.team);
        o.put("hungnu", p.hungnu);
        o.put("beast", p.beast);
        o.put("beastAtk", p.beastAtk);
        o.put("beastCtrl", p.beastCtrl);
        o.put("beastRewardId", p.beastRewardId == null ? "" : p.beastRewardId);
        o.put("peasant", p.peasant);
        o.put("retreated", p.retreated);
        o.put("jin", p.jin);
        o.put("zhuhou", p.zhuhou);
        o.put("hungnuPhaseTurns", p.hungnuPhaseTurns);
        o.put("hungnuPhase", p.hungnuPhase);

        o.put("controlled", p.controlled);
        o.put("ctrlStacks", p.ctrlStacks);
        o.put("controlSkipped", p.controlSkipped);
        o.put("coldControl", p.coldControl);
        o.put("virus", p.virus);
        o.put("dot", p.dot);
        o.put("dotVal", p.dotVal);
        o.put("deathsave", p.deathsave);
        o.put("ondraw", p.ondraw);
        o.put("dodgeCount", p.dodgeCount);
        o.put("sleep", p.sleep);
        o.put("immunoMagic", p.immunoMagic);
        o.put("headphoneMagic", p.headphoneMagic);
        o.put("maskMagic", p.maskMagic);
        o.put("reflectAllMagic", p.reflectAllMagic);
        o.put("immuneControl", p.immuneControl);
        o.put("ctrlChain", p.ctrlChain);
        o.put("roundInvincible", p.roundInvincible);
        o.put("physBlock", p.physBlock);
        o.put("revivedKing", p.revivedKing);
        o.put("permPhysBlock", p.permPhysBlock);
        o.put("dmgX2", p.dmgX2);
        o.put("flatDmg", p.flatDmg);
        o.put("xiangyu", p.xiangyu);
        o.put("farmLeft", p.farmLeft);
        o.put("farmTurns", p.farmTurns);
        o.put("periodicDrawLeft", p.periodicDrawLeft);
        o.put("periodicDrawTurns", p.periodicDrawTurns);
        o.put("periodicDrawCards", p.periodicDrawCards);
        o.put("bonusDmg", p.bonusDmg);
        o.put("totalTakenDmg", p.totalTakenDmg);
        o.put("softRulerArmed", p.softRulerArmed);
        o.put("immuneColdArmed", p.immuneColdArmed);
        o.put("ammo", p.ammo);
        o.put("extraPlays", p.extraPlays);
        o.put("bagged", p.bagged);
        o.put("curseSlideLeft", p.curseSlideLeft);
        o.put("teaTransformLeft", p.teaTransformLeft);
        o.put("delayedStatusTurns", p.delayedStatusTurns);

        o.put("ownTurns", p.ownTurns);
        o.put("frozenLeft", p.frozenLeft);
        o.put("atkStreak", p.atkStreak);
        o.put("snowmanLeft", p.snowmanLeft);
        o.put("snowballStreak", p.snowballStreak);
        o.put("coldGuardLeft", p.coldGuardLeft);
        o.put("snowToolTurns", p.snowToolTurns);
        o.put("coldImmuneTurn", p.coldImmuneTurn);
        o.put("starveLeft", p.starveLeft);

        // 新批牌/新模式的持续状态：续局不能丢
        o.put("immuneCtrlLeft", p.immuneCtrlLeft);
        o.put("immuneCtrlForever", p.immuneCtrlForever);
        o.put("immuneNegAll", p.immuneNegAll);
        o.put("dmgTrueLeft", p.dmgTrueLeft);
        o.put("noiseLeft", p.noiseLeft);
        o.put("noiseDmg", p.noiseDmg);
        o.put("noiseDraw", p.noiseDraw);
        o.put("chainLeft", p.chainLeft);
        o.put("tChain", idxOf(g.players, p.chainBy));
        o.put("pendingCardTurns", p.pendingCardTurns);
        o.put("pendingCardId", p.pendingCardId == null ? "" : p.pendingCardId);
        o.put("pendingFailPct", p.pendingFailPct);
        o.put("pendingCtrl", p.pendingCtrl);
        o.put("pendingFromPhone", p.pendingFromPhone);
        o.put("warmCold", p.warmCold);
        o.put("weakDmgUp", p.weakDmgUp);
        o.put("reviveReady", p.reviveReady);
        o.put("snowCoatLeft", p.snowCoatLeft);
        o.put("ondrawDraw", p.ondrawDraw);
        o.put("wipedRound", p.wipedRound);
        o.put("pendingReward", p.pendingReward == null ? "" : p.pendingReward);
        o.put("rewardPool", p.rewardPool == null ? "" : p.rewardPool);
        o.put("tHate", idxOf(g.players, p.hateTarget));
        o.put("hateTurnsLeft", p.hateTurnsLeft);
        o.put("handReset", p.handReset);
        o.put("spyLeft", p.spyLeft);
        o.put("spyWarm", p.spyWarm);
        o.put("slipLeft", p.slipLeft);
        o.put("muscleArmed", p.muscleArmed);
        o.put("muscleOn", p.muscleOn);
        o.put("tTaunt", idxOf(g.players, p.tauntBy));
        o.put("burst", p.burst);
        o.put("extraPlaysNext", p.extraPlaysNext);
        o.put("noDrawTurns", p.noDrawTurns);
        o.put("skipRefillTurn", p.skipRefillTurn);
        o.put("zhuhou", p.zhuhou);
        o.put("jin", p.jin);
        o.put("wzFlagDmg", p.wzFlagDmg);
        o.put("wzFlagSafe", p.wzFlagSafe);
        o.put("bottleCards", cardsToJson(p.bottleCards));

        // 玩家引用：按下标存，恢复时第二遍重建
        o.put("tTransfer", idxOf(g.players, p.transferTarget));
        // 河流战争：同岛关系（按玩家下标存）、骑鱼中、被鲸鱼甩下来过
        JSONArray mates = new JSONArray();
        if (p.riverMates != null) {
            for (int mi = 0; mi < p.riverMates.size(); mi++) {
                int idx = idxOf(g.players, p.riverMates.get(mi));
                if (idx >= 0) mates.put(idx);
            }
        }
        o.put("riverMates", mates);
        o.put("riverRiding", p.riverRiding);
        o.put("riverThrown", p.riverThrown);
        o.put("tShield", idxOf(g.players, p.shieldByTarget));
        o.put("tSnow", idxOf(g.players, p.snowballSrc));

        JSONArray hate = new JSONArray();
        if (p.hate != null) {
            for (java.util.Map.Entry<Player, Integer> e : p.hate.entrySet()) {
                JSONObject ho = new JSONObject();
                ho.put("t", idxOf(g.players, e.getKey()));
                ho.put("v", e.getValue() == null ? 0 : e.getValue());
                hate.put(ho);
            }
        }
        o.put("hate", hate);

        o.put("hand", cardsToJson(p.hand));
        o.put("bottle", cardsToJson(p.bottleCards));
        o.put("equips", cardsToJson(p.equips));
        o.put("frozen", cardsToJson(p.frozen));
        o.put("fresh", cardsToJson(p.fresh));
        JSONObject last = cardToJson(p.lastPlayed);
        if (last != null) o.put("lastPlayed", last);
        JSONObject prev = cardToJson(p.prevPlayed);
        if (prev != null) o.put("prevPlayed", prev);
        return o;
    }

    private static Player playerFromJson(JSONObject o) {
        Player p = new Player(o.optString("name", "玩家"), o.optBoolean("isAI", false),
                o.optInt("avatarColor", 0));
        p.hp = o.optInt("hp", 10);
        p.maxHp = o.optInt("maxHp", 10);
        p.isRemote = o.optBoolean("isRemote", false);
        p.avatarEmoji = o.optString("avatarEmoji", "");
        p.netSlot = o.optInt("netSlot", -1);
        p.dead = o.optBoolean("dead", false);
        p.team = o.optString("team", "");
        p.hungnu = o.optBoolean("hungnu", false);
        p.beast = o.optBoolean("beast", false);
        p.beastAtk = o.optInt("beastAtk", 0);
        p.beastCtrl = o.optInt("beastCtrl", 0);
        String brw = o.optString("beastRewardId", "");
        p.beastRewardId = brw.isEmpty() ? null : brw;
        p.peasant = o.optBoolean("peasant", false);
        p.retreated = o.optBoolean("retreated", false);
        p.jin = o.optBoolean("jin", false);
        p.zhuhou = o.optBoolean("zhuhou", false);
        p.hungnuPhaseTurns = o.optInt("hungnuPhaseTurns", 0);
        p.hungnuPhase = o.optInt("hungnuPhase", 0);

        p.controlled = o.optBoolean("controlled", false);
        p.ctrlStacks = o.optInt("ctrlStacks", 0);
        p.controlSkipped = o.optBoolean("controlSkipped", false);
        p.riverRiding = o.optBoolean("riverRiding", false);
        p.riverThrown = o.optBoolean("riverThrown", false);
        p.coldControl = o.optBoolean("coldControl", false);
        p.virus = o.optInt("virus", 0);
        p.dot = o.optInt("dot", 0);
        p.dotVal = o.optInt("dotVal", 0);
        p.deathsave = o.optBoolean("deathsave", false);
        p.ondraw = o.optBoolean("ondraw", false);
        p.dodgeCount = o.optInt("dodgeCount", 0);
        p.sleep = o.optBoolean("sleep", false);
        p.immunoMagic = o.optInt("immunoMagic", 0);
        p.headphoneMagic = o.optInt("headphoneMagic", 0);
        p.maskMagic = o.optInt("maskMagic", 0);
        p.reflectAllMagic = o.optInt("reflectAllMagic", 0);
        p.immuneControl = o.optBoolean("immuneControl", false);
        p.ctrlChain = o.optInt("ctrlChain", 0);
        p.roundInvincible = o.optBoolean("roundInvincible", false);
        p.physBlock = o.optInt("physBlock", 0);
        p.revivedKing = o.optBoolean("revivedKing", false);
        p.permPhysBlock = o.optInt("permPhysBlock", 0);
        p.dmgX2 = o.optBoolean("dmgX2", false);
        p.flatDmg = o.optInt("flatDmg", 0);
        p.xiangyu = o.optBoolean("xiangyu", false);
        p.farmLeft = o.optInt("farmLeft", 0);
        p.farmTurns = o.optInt("farmTurns", 0);
        p.periodicDrawLeft = o.optInt("periodicDrawLeft", 0);
        p.periodicDrawTurns = o.optInt("periodicDrawTurns", 0);
        p.periodicDrawCards = o.optInt("periodicDrawCards", 0);
        p.bonusDmg = o.optInt("bonusDmg", 0);
        p.totalTakenDmg = o.optInt("totalTakenDmg", 0);
        p.softRulerArmed = o.optBoolean("softRulerArmed", false);
        p.immuneColdArmed = o.optBoolean("immuneColdArmed", false);
        p.ammo = o.optInt("ammo", 0);
        p.extraPlays = o.optInt("extraPlays", 0);
        p.bagged = o.optBoolean("bagged", false);
        p.curseSlideLeft = o.optInt("curseSlideLeft", 0);
        p.teaTransformLeft = o.optInt("teaTransformLeft", 0);
        p.delayedStatusTurns = o.optInt("delayedStatusTurns", 0);

        p.ownTurns = o.optInt("ownTurns", 0);
        p.frozenLeft = o.optInt("frozenLeft", 0);
        p.atkStreak = o.optInt("atkStreak", 0);
        p.snowmanLeft = o.optInt("snowmanLeft", 0);
        p.snowballStreak = o.optInt("snowballStreak", 0);
        p.coldGuardLeft = o.optInt("coldGuardLeft", 0);
        p.snowToolTurns = o.optInt("snowToolTurns", 0);
        p.coldImmuneTurn = o.optBoolean("coldImmuneTurn", false);
        p.starveLeft = o.optInt("starveLeft", 0);

        p.immuneCtrlLeft = o.optInt("immuneCtrlLeft", 0);
        p.immuneCtrlForever = o.optBoolean("immuneCtrlForever", false);
        p.immuneNegAll = o.optBoolean("immuneNegAll", false);
        p.dmgTrueLeft = o.optInt("dmgTrueLeft", 0);
        p.noiseLeft = o.optInt("noiseLeft", 0);
        p.noiseDmg = o.optInt("noiseDmg", 0);
        p.noiseDraw = o.optInt("noiseDraw", 0);
        p.chainLeft = o.optInt("chainLeft", 0);
        p.pendingCardTurns = o.optInt("pendingCardTurns", 0);
        p.pendingCardId = o.optString("pendingCardId", "");
        p.pendingFailPct = o.optInt("pendingFailPct", 0);
        p.pendingCtrl = o.optInt("pendingCtrl", 0);
        p.pendingFromPhone = o.optBoolean("pendingFromPhone", false);
        p.warmCold = o.optBoolean("warmCold", false);
        p.weakDmgUp = o.optInt("weakDmgUp", 0);
        p.reviveReady = o.optBoolean("reviveReady", false);
        p.snowCoatLeft = o.optInt("snowCoatLeft", 0);
        p.ondrawDraw = o.optInt("ondrawDraw", 0);
        p.wipedRound = o.optInt("wipedRound", 0);
        p.pendingReward = o.optString("pendingReward", "");
        p.rewardPool = o.optString("rewardPool", "");
        p.hateTurnsLeft = o.optInt("hateTurnsLeft", 0);
        p.handReset = o.optBoolean("handReset", false);
        p.spyLeft = o.optInt("spyLeft", 0);
        p.spyWarm = o.optBoolean("spyWarm", false);
        p.slipLeft = o.optInt("slipLeft", 0);
        p.muscleArmed = o.optBoolean("muscleArmed", false);
        p.muscleOn = o.optBoolean("muscleOn", false);
        p.burst = o.optInt("burst", 0);
        p.extraPlaysNext = o.optInt("extraPlaysNext", 0);
        p.noDrawTurns = o.optInt("noDrawTurns", 0);
        p.skipRefillTurn = o.optBoolean("skipRefillTurn", false);
        p.zhuhou = o.optBoolean("zhuhou", false);
        p.jin = o.optBoolean("jin", false);
        p.wzFlagDmg = o.optInt("wzFlagDmg", 0);
        p.wzFlagSafe = o.optBoolean("wzFlagSafe", false);
        p.bottleCards.clear(); p.bottleCards.addAll(cardsFromJson(o.optJSONArray("bottleCards")));

        p.hand = cardsFromJson(o.optJSONArray("hand"));
        p.bottleCards.clear(); p.bottleCards.addAll(cardsFromJson(o.optJSONArray("bottle")));
        p.equips = cardsFromJson(o.optJSONArray("equips"));
        p.frozen.clear(); p.frozen.addAll(cardsFromJson(o.optJSONArray("frozen")));
        p.fresh.clear(); p.fresh.addAll(cardsFromJson(o.optJSONArray("fresh")));
        p.lastPlayed = cardFromJson(o.optJSONObject("lastPlayed"));
        p.prevPlayed = cardFromJson(o.optJSONObject("prevPlayed"));
        return p;
    }
}
