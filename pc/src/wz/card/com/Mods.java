package wz.card.com;

import org.json.JSONArray;
import org.json.JSONObject;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/**
 * 实验室 · 自定义模组（整合包）——PC 版，和安卓同一套数据结构、同一个 .wzmod 格式。
 *
 * 每个整合包 = <存档目录>/mods/<packId>/ 目录：
 *   pack.json    包名、开关、规则、里面的牌（名字/星级/类型/数值/效果/张数）
 *   <cardId>.jpg 玩家自己传的牌面
 *   bg.jpg       战场底图（可选）
 *   sfx.mp3      出手音效（可选，wav/mp3 都行）
 *
 * 启用的整合包会把牌接进引擎：Game.buildDeck 追加、CardLibrary.byId 能查到、
 * 市场能买、图鉴能看、训练场能加，卡面直接用玩家上传的图。
 */
public final class Mods {

    /** 兼容安卓签名（那边塞 Context）；PC 端不用，留着给引擎照原样调 */
    public static Object appCtx = null;
    static final boolean DEBUG = Boolean.getBoolean("wz.mod.debug");

    private static final String ROOT = "mods";
    private static final String INDEX = "index.json";
    private static final String MODES_FILE = "modes.json";

    public static final class Card {
        public String id = "";
        public String name = "";
        public String text = "";
        /** attack / def / func */
        public String type = "attack";
        /** phys / magic / true，仅攻击牌用 */
        public String ele = "phys";
        public int stars = 1;
        /** 攻击=伤害值，防御=格挡点，功能=无意义 */
        public int val = 1;
        public int copies = 2;
        /** 安卓端预留；PC 这边市场价按星级算 */
        public int price = 0;

        // 攻击附加
        public boolean trueDmg;
        public boolean sweep;
        public boolean destroyHand;
        public boolean steal;
        public boolean control;
        public boolean multiHit;
        public boolean allOthers;

        // 防御附加
        public boolean blockPhys;
        public boolean blockMagic;
        public int reflectVal = 0;
        public boolean disarm;

        // 功能
        public int heal = 0;
        public int draw = 0;
        public boolean invincible;
        public boolean antiCtrl;
        public boolean killOne;

        // 攻击进阶
        public int sweepCount = 1;
        public int aoe = 0;
        public boolean allInclusive;
        public int drawOnHit = 0;
        public boolean half;
        public boolean quarter;
        public int ctrlTurns = 0;

        // 防御进阶
        public int reflectMagicVal = 0;
        public boolean destroyOnDef;
        public boolean reflectAll;
        public boolean keepDef;
        public boolean transferAll;
        public int physBlockVal = 0;
        public boolean wolfExecute;

        // 功能进阶
        public boolean sleep;
        public int selfDodge = 0;
        public int copySkill = 0;
        public boolean stealCard;
        public boolean takeBack;
        public int extraPlays = 0;
        public int delayedGas = 0;
        public boolean clearControl;
        public boolean hpScramble;
        public int maxHpSet = 0;
        public int selfCtrl = 0;
    }

    public static final class Pack {
        public String id = "";
        public String name = "";
        public boolean enabled = true;
        public List<Card> cards = new ArrayList<Card>();

        /** 整合包级玩法规则（只在自定义模式生效，0 = 用模式默认） */
        public int startHp = 0;
        public int handBonus = 0;
        public int startHand = 0;
        public boolean noStore;
    }

    /** 自定义玩法模式：人数、血量、牌库、回合事件都由玩家自己定 */
    public static final class Mode {
        public String id = "";
        public String name = "我的模式";
        public int players = 4;
        public int hp = 10;
        public int handCap = 10;
        public int startHand = 10;
        public boolean packOnly;
        public String packId = "";
        public boolean noStore;
        public int drainEvery = 0;
        public int drainHp = 1;
        public int suddenRound = 0;
        public int suddenHp = 1;

        public int aiLevel = 1;
        public int dmgBonus = 0;
        public int physBlockStart = 0;
        public int drawPerTurn = 0;
        public boolean noRefill;
        public boolean noDef;
        public boolean noControl;
        public boolean noHeal;
        public boolean noTrue;
        public boolean visible = true;
    }

    private static List<Mode> modes;
    private static List<Pack> packs;
    private static final Map<String, BufferedImage> IMG_CACHE = new HashMap<String, BufferedImage>();

    private Mods() { }

    // ================= 目录 =================
    public static File root() {
        File f = new File(Store.dataDir(), ROOT);
        if (!f.exists()) f.mkdirs();
        return f;
    }

    public static File packDir(String packId) {
        File f = new File(root(), packId);
        if (!f.exists()) f.mkdirs();
        return f;
    }

    public static File imgFile(String packId, String cardId) {
        return new File(packDir(packId), cardId + ".jpg");
    }

    public static File bgFile(String packId) { return new File(packDir(packId), "bg.jpg"); }

    public static File sfxFile(String packId) { return new File(packDir(packId), "sfx.mp3"); }

    public static String newId(String prefix) {
        return prefix + Long.toString(System.currentTimeMillis(), 36)
                + Integer.toString((int) (Math.random() * 1296), 36);
    }

    // ================= 读写 =================
    private static File modesFile() { return new File(root(), MODES_FILE); }

    public static synchronized List<Mode> modesList() {
        if (modes != null) return modes;
        modes = new ArrayList<Mode>();
        File f = modesFile();
        if (!f.isFile()) return modes;
        try {
            JSONObject o = new JSONObject(readText(f));
            JSONArray arr = o.optJSONArray("modes");
            if (arr == null) return modes;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject mo = arr.optJSONObject(i);
                if (mo == null) continue;
                Mode m = new Mode();
                m.id = mo.optString("id", newId("g"));
                m.name = mo.optString("name", "我的模式");
                m.players = Math.max(2, Math.min(6, mo.optInt("players", 4)));
                m.hp = Math.max(1, Math.min(99, mo.optInt("hp", 10)));
                m.handCap = Math.max(3, Math.min(100, mo.optInt("handCap", 10)));
                m.startHand = Math.max(1, Math.min(40, mo.optInt("startHand", 10)));
                m.packOnly = mo.optBoolean("packOnly", false);
                m.packId = mo.optString("packId", "");
                m.noStore = mo.optBoolean("noStore", false);
                m.drainEvery = Math.max(0, Math.min(20, mo.optInt("drainEvery", 0)));
                m.drainHp = Math.max(1, Math.min(9, mo.optInt("drainHp", 1)));
                m.suddenRound = Math.max(0, Math.min(50, mo.optInt("suddenRound", 0)));
                m.suddenHp = Math.max(1, Math.min(9, mo.optInt("suddenHp", 1)));
                m.aiLevel = Math.max(1, Math.min(3, mo.optInt("aiLevel", 1)));
                m.dmgBonus = Math.max(-3, Math.min(5, mo.optInt("dmgBonus", 0)));
                m.physBlockStart = Math.max(0, Math.min(9, mo.optInt("physBlockStart", 0)));
                m.drawPerTurn = Math.max(0, Math.min(5, mo.optInt("drawPerTurn", 0)));
                m.noRefill = mo.optBoolean("noRefill", false);
                m.noDef = mo.optBoolean("noDef", false);
                m.noControl = mo.optBoolean("noControl", false);
                m.noHeal = mo.optBoolean("noHeal", false);
                m.noTrue = mo.optBoolean("noTrue", false);
                m.visible = mo.optBoolean("visible", true);
                modes.add(m);
            }
        } catch (Throwable ignored) { }
        return modes;
    }

    public static synchronized void saveModes() {
        if (modes == null) return;
        try {
            JSONObject o = new JSONObject();
            JSONArray arr = new JSONArray();
            for (Mode m : modes) {
                JSONObject mo = new JSONObject();
                mo.put("id", m.id);
                mo.put("name", m.name);
                mo.put("players", m.players);
                mo.put("hp", m.hp);
                mo.put("handCap", m.handCap);
                mo.put("startHand", m.startHand);
                mo.put("packOnly", m.packOnly);
                mo.put("packId", m.packId);
                mo.put("noStore", m.noStore);
                mo.put("drainEvery", m.drainEvery);
                mo.put("drainHp", m.drainHp);
                mo.put("suddenRound", m.suddenRound);
                mo.put("suddenHp", m.suddenHp);
                mo.put("aiLevel", m.aiLevel);
                mo.put("dmgBonus", m.dmgBonus);
                mo.put("physBlockStart", m.physBlockStart);
                mo.put("drawPerTurn", m.drawPerTurn);
                mo.put("noRefill", m.noRefill);
                mo.put("noDef", m.noDef);
                mo.put("noControl", m.noControl);
                mo.put("noHeal", m.noHeal);
                mo.put("noTrue", m.noTrue);
                mo.put("visible", m.visible);
                arr.put(mo);
            }
            o.put("modes", arr);
            writeText(modesFile(), o.toString());
        } catch (Throwable ignored) { }
    }

    public static Mode newMode(String name) {
        Mode m = new Mode();
        m.id = newId("g");
        m.name = name;
        modesList().add(0, m);
        saveModes();
        return m;
    }

    public static void deleteMode(Mode m) {
        modesList().remove(m);
        saveModes();
    }

    public static Mode modeById(String id) {
        if (id == null) return null;
        for (Mode m : modesList()) if (id.equals(m.id)) return m;
        return null;
    }

    /** 主菜单选了「实验室／自定义」时用的那套规则 */
    public static Mode currentMode(Object ctx) {
        String id = Store.pref("wz_custom_mode", "");
        Mode m = modeById(id);
        if (m != null) return m;
        List<Mode> all = modesList();
        return all.isEmpty() ? null : all.get(0);
    }

    public static List<Mode> visibleModes() {
        List<Mode> out = new ArrayList<Mode>();
        for (Mode m : modesList()) if (m.visible) out.add(m);
        return out;
    }

    public static void setCurrentMode(Mode m) {
        if (m == null) return;
        Store.setPref("wz_custom_mode", m.id);
    }

    // ================= 整合包 =================
    public static synchronized List<Pack> packs() {
        if (packs != null) return packs;
        packs = new ArrayList<Pack>();
        File idx = new File(root(), INDEX);
        if (!idx.isFile()) return packs;
        try {
            JSONObject o = new JSONObject(readText(idx));
            JSONArray arr = o.optJSONArray("packs");
            if (arr == null) return packs;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject po = arr.optJSONObject(i);
                if (po == null) continue;
                packs.add(packFromJson(po));
            }
        } catch (Throwable ignored) { }
        return packs;
    }

    /** 引擎里的旧签名（带 Context）：统一转给无参版本 */
    public static List<Pack> packs(Object ctx) { return packs(); }

    public static synchronized void save() {
        if (packs == null) return;
        try {
            JSONObject o = new JSONObject();
            JSONArray arr = new JSONArray();
            for (Pack p : packs) arr.put(packToJson(p));
            o.put("packs", arr);
            writeText(new File(root(), INDEX), o.toString());
        } catch (Throwable ignored) { }
    }

    public static Pack byIdPack(Object ctx, String packId) { return byIdPack(packId); }

    public static Pack byIdPack(String packId) {
        if (packId == null) return null;
        for (Pack p : packs()) if (p.id.equals(packId)) return p;
        return null;
    }

    public static Pack newPack(String name) {
        Pack p = new Pack();
        p.id = newId("m");
        p.name = name;
        p.enabled = true;
        packs().add(0, p);
        packDir(p.id);
        save();
        return p;
    }

    public static void deletePack(Pack p) {
        if (p == null) return;
        packs().remove(p);
        try { deleteDir(packDir(p.id)); } catch (Throwable ignored) { }
        save();
    }

    private static void deleteDir(File f) {
        if (f == null || !f.exists()) return;
        File[] fs = f.listFiles();
        if (fs != null) for (File x : fs) deleteDir(x);
        f.delete();
    }

    private static JSONObject packToJson(Pack p) throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", p.id);
        o.put("name", p.name);
        o.put("enabled", p.enabled);
        o.put("startHp", p.startHp);
        o.put("handBonus", p.handBonus);
        o.put("startHand", p.startHand);
        o.put("noStore", p.noStore);
        JSONArray arr = new JSONArray();
        for (Card c : p.cards) arr.put(cardToJson(c));
        o.put("cards", arr);
        return o;
    }

    private static Pack packFromJson(JSONObject o) {
        Pack p = new Pack();
        p.id = o.optString("id", newId("m"));
        p.name = o.optString("name", "未命名整合包");
        p.enabled = o.optBoolean("enabled", true);
        p.startHp = Math.max(0, o.optInt("startHp", 0));
        p.handBonus = Math.max(-9, Math.min(20, o.optInt("handBonus", 0)));
        p.startHand = Math.max(0, Math.min(30, o.optInt("startHand", 0)));
        p.noStore = o.optBoolean("noStore", false);
        JSONArray arr = o.optJSONArray("cards");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject co = arr.optJSONObject(i);
                if (co != null) p.cards.add(cardFromJson(co));
            }
        }
        return p;
    }

    private static JSONObject cardToJson(Card c) throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", c.id);
        o.put("name", c.name);
        o.put("text", c.text);
        o.put("type", c.type);
        o.put("ele", c.ele);
        o.put("stars", c.stars);
        o.put("val", c.val);
        o.put("copies", c.copies);
        o.put("price", c.price);
        o.put("trueDmg", c.trueDmg);
        o.put("sweep", c.sweep);
        o.put("destroyHand", c.destroyHand);
        o.put("steal", c.steal);
        o.put("control", c.control);
        o.put("multiHit", c.multiHit);
        o.put("allOthers", c.allOthers);
        o.put("blockPhys", c.blockPhys);
        o.put("blockMagic", c.blockMagic);
        o.put("reflectVal", c.reflectVal);
        o.put("disarm", c.disarm);
        o.put("heal", c.heal);
        o.put("draw", c.draw);
        o.put("invincible", c.invincible);
        o.put("antiCtrl", c.antiCtrl);
        o.put("killOne", c.killOne);
        o.put("sweepCount", c.sweepCount);
        o.put("aoe", c.aoe);
        o.put("allInclusive", c.allInclusive);
        o.put("drawOnHit", c.drawOnHit);
        o.put("half", c.half);
        o.put("quarter", c.quarter);
        o.put("ctrlTurns", c.ctrlTurns);
        o.put("reflectMagicVal", c.reflectMagicVal);
        o.put("destroyOnDef", c.destroyOnDef);
        o.put("reflectAll", c.reflectAll);
        o.put("keepDef", c.keepDef);
        o.put("transferAll", c.transferAll);
        o.put("physBlockVal", c.physBlockVal);
        o.put("wolfExecute", c.wolfExecute);
        o.put("sleep", c.sleep);
        o.put("selfDodge", c.selfDodge);
        o.put("copySkill", c.copySkill);
        o.put("stealCard", c.stealCard);
        o.put("takeBack", c.takeBack);
        o.put("extraPlays", c.extraPlays);
        o.put("delayedGas", c.delayedGas);
        o.put("clearControl", c.clearControl);
        o.put("hpScramble", c.hpScramble);
        o.put("maxHpSet", c.maxHpSet);
        o.put("selfCtrl", c.selfCtrl);
        return o;
    }

    private static Card cardFromJson(JSONObject o) {
        Card c = new Card();
        c.id = o.optString("id", newId("c"));
        c.name = o.optString("name", "自定义牌");
        c.text = o.optString("text", "");
        c.type = o.optString("type", "attack");
        c.ele = o.optString("ele", "phys");
        c.stars = o.optInt("stars", 1);
        c.val = o.optInt("val", 1);
        c.copies = Math.max(1, Math.min(6, o.optInt("copies", 2)));
        c.price = Math.max(0, o.optInt("price", 0));
        c.trueDmg = o.optBoolean("trueDmg", false);
        c.sweep = o.optBoolean("sweep", false);
        c.destroyHand = o.optBoolean("destroyHand", false);
        c.steal = o.optBoolean("steal", false);
        c.control = o.optBoolean("control", false);
        c.multiHit = o.optBoolean("multiHit", false);
        c.allOthers = o.optBoolean("allOthers", false);
        c.blockPhys = o.optBoolean("blockPhys", false);
        c.blockMagic = o.optBoolean("blockMagic", false);
        c.reflectVal = o.optInt("reflectVal", 0);
        c.disarm = o.optBoolean("disarm", false);
        c.heal = o.optInt("heal", 0);
        c.draw = o.optInt("draw", 0);
        c.invincible = o.optBoolean("invincible", false);
        c.antiCtrl = o.optBoolean("antiCtrl", false);
        c.killOne = o.optBoolean("killOne", false);
        c.sweepCount = Math.max(1, Math.min(9, o.optInt("sweepCount", 1)));
        c.aoe = Math.max(0, Math.min(9, o.optInt("aoe", 0)));
        c.allInclusive = o.optBoolean("allInclusive", false);
        c.drawOnHit = Math.max(0, Math.min(9, o.optInt("drawOnHit", 0)));
        c.half = o.optBoolean("half", false);
        c.quarter = o.optBoolean("quarter", false);
        c.ctrlTurns = Math.max(0, Math.min(3, o.optInt("ctrlTurns", 0)));
        c.reflectMagicVal = Math.max(0, Math.min(9, o.optInt("reflectMagicVal", 0)));
        c.destroyOnDef = o.optBoolean("destroyOnDef", false);
        c.reflectAll = o.optBoolean("reflectAll", false);
        c.keepDef = o.optBoolean("keepDef", false);
        c.transferAll = o.optBoolean("transferAll", false);
        c.physBlockVal = Math.max(0, Math.min(9, o.optInt("physBlockVal", 0)));
        c.wolfExecute = o.optBoolean("wolfExecute", false);
        c.sleep = o.optBoolean("sleep", false);
        c.selfDodge = Math.max(0, Math.min(5, o.optInt("selfDodge", 0)));
        c.copySkill = Math.max(0, Math.min(3, o.optInt("copySkill", 0)));
        c.stealCard = o.optBoolean("stealCard", false);
        c.takeBack = o.optBoolean("takeBack", false);
        c.extraPlays = Math.max(0, Math.min(3, o.optInt("extraPlays", 0)));
        c.delayedGas = Math.max(0, Math.min(9, o.optInt("delayedGas", 0)));
        c.clearControl = o.optBoolean("clearControl", false);
        c.hpScramble = o.optBoolean("hpScramble", false);
        c.maxHpSet = Math.max(0, Math.min(99, o.optInt("maxHpSet", 0)));
        c.selfCtrl = Math.max(0, Math.min(3, o.optInt("selfCtrl", 0)));
        return c;
    }

    private static String readText(File f) throws Exception {
        FileInputStream in = new FileInputStream(f);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return new String(bo.toByteArray(), "UTF-8");
    }

    private static void writeText(File f, String s) throws Exception {
        FileOutputStream out = new FileOutputStream(f);
        out.write(s.getBytes("UTF-8"));
        out.close();
    }

    // ================= 引擎接入 =================
    /** 把模组牌变成一个真正的 CardDef（引擎只认它） */
    public static CardDef toDef(Card c) {
        if (c == null) return null;
        Skill s;
        if (!c.killOne && "def".equals(c.type)) {
            s = new Skill("def").text(c.text);
            if (c.blockPhys) {
                s.setBlock(99);
                s.setEleBlock("phys");
            } else if (c.blockMagic) {
                s.setBlock(99);
                s.setEleBlock("magic");
            } else {
                s.setBlock(Math.max(1, c.val));
            }
            if (c.reflectVal > 0) s.setReflectPhys(c.reflectVal, false);
            if (c.disarm) s.setDismantle();
            if (c.reflectMagicVal > 0) s.reflectMagicVal = c.reflectMagicVal;
            if (c.destroyOnDef) s.destroyOnDef = true;
            if (c.reflectAll) s.reflect = true;
            if (c.keepDef) s.keepDef = true;
            if (c.transferAll) s.transferAll = true;
            if (c.physBlockVal > 0) {
                // 装备型：挂到战场后永久 +N 物防（和「装象」同一条逻辑）
                s.type = "equip";
                s.eq = "physBlock2";
                s.physBlockVal = c.physBlockVal;
                s.text = (c.text == null || c.text.length() == 0) ? "装备后永久 +" + c.physBlockVal + " 物理防御" : c.text;
            }
            if (c.wolfExecute) s.wolfExecute = true;
        } else if (c.killOne || "func".equals(c.type)) {
            // 「直接杀死一个人」只按功能牌结算：牌型选错（默认攻击牌）也照样生效
            s = new Skill("func").text(c.text);
            if (c.heal > 0) s.setHeal(c.heal);
            if (c.draw > 0) s.setDraw(c.draw);
            if (c.invincible) s.setRoundInvincible();
            if (c.antiCtrl) s.setImmuneControl();
            if (c.killOne) s.setKillDirect();
            if (c.sleep) s.sleep = true;
            if (c.selfDodge > 0) s.selfDodge = c.selfDodge;
            if (c.copySkill > 0) s.copySkill = c.copySkill;
            if (c.stealCard) s.stealCard = true;
            if (c.takeBack) s.takeBack = true;
            if (c.extraPlays > 0) s.extraPlays = c.extraPlays;
            if (c.delayedGas > 0) s.delayedGas = c.delayedGas;
            if (c.clearControl) s.clearControl = true;
            if (c.hpScramble) s.hpScramble = true;
            if (c.maxHpSet > 0) s.maxHpSet = c.maxHpSet;
            if (c.selfCtrl > 0) s.selfCtrl = c.selfCtrl;
        } else {
            s = new Skill("attack").val(Math.max(0, c.val)).ele(c.ele).text(c.text);
            // 真伤：无视一切防御；不能走 setTrueDmg()，那个会顺带把「打碎手牌」也打开
            if ("true".equals(c.ele)) {
                s.ele = "phys";
                s.trueDmg = true;
            }
            if (c.trueDmg) s.trueDmg = true;
            if (c.sweep) s.setSweep();
            if (c.destroyHand) s.setDestroyHand();
            if (c.steal) s.setSteal();
            if (c.control) s.setWithControl();
            if (c.multiHit) s.setMultiHit(2);
            if (c.allOthers) s.setAllOthers();
            if (c.sweep && c.sweepCount > 1) { s.sweep = true; s.sweepCount = c.sweepCount; }
            if (c.aoe > 0) s.aoe = c.aoe;
            if (c.allInclusive) s.allInclusive = true;
            if (c.drawOnHit > 0) s.drawOnHit = c.drawOnHit;
            if (c.half) s.half = true;
            if (c.quarter) s.quarter = true;
            if (c.ctrlTurns > 0) { s.withControl = true; s.ctrlTurns = c.ctrlTurns; }
        }
        CardDef d = new CardDef(c.id, c.name, c.stars, new Skill[]{s});
        d.custom = true;
        return d;
    }

    /** 当前启用的模组里的全部牌 */
    public static List<CardDef> activeDefs() {
        List<CardDef> out = new ArrayList<CardDef>();
        for (Pack p : packs()) {
            if (!p.enabled) continue;
            for (Card cd : p.cards) {
                CardDef d = toDef(cd);
                if (d != null) out.add(d);
            }
        }
        return out;
    }

    public static List<CardDef> activeDefs(Object ctx) { return activeDefs(); }

    /** 只用某个整合包时的牌堆（每张按设定张数复制） */
    public static List<CardDef> packDeck(Object ctx, String packId) {
        List<CardDef> out = new ArrayList<CardDef>();
        Pack p = byIdPack(packId);
        if (p == null) return out;
        for (Card cd : p.cards) {
            CardDef base = toDef(cd);
            if (base == null) continue;
            int n = Math.max(1, Math.min(6, cd.copies));
            for (int i = 0; i < n; i++) out.add(new CardDef(base.id, base.name, base.stars, base.skills));
        }
        return out;
    }

    /** 给牌堆复制实例（每张牌独立对象，和内置牌一致） */
    public static List<CardDef> deckCards(Object ctx, int mode) {
        List<CardDef> out = new ArrayList<CardDef>();
        if (mode == 4 || mode == 5) return out;   // 狂轰乱炸 / 大秦：模组不进
        for (Pack p : packs()) {
            if (!p.enabled) continue;
            for (Card cd : p.cards) {
                CardDef base = toDef(cd);
                if (base == null) continue;
                int n = Math.max(1, Math.min(6, cd.copies));
                for (int i = 0; i < n; i++) {
                    CardDef inst = new CardDef(base.id, base.name, base.stars, base.skills);
                    inst.custom = true;
                    out.add(inst);
                }
            }
        }
        return out;
    }

    /** 按 id 找回模组牌（复制、日志、图鉴、残局都可能拿 id 反查） */
    public static CardDef byId(String id) {
        if (id == null || !id.startsWith("mod_")) return null;
        for (Pack p : packs()) {
            if (!p.enabled) continue;
            for (Card cd : p.cards) {
                if (cd.id.equals(id)) return toDef(cd);
            }
        }
        return null;
    }

    public static Card findCard(String id) {
        if (id == null) return null;
        for (Pack p : packs()) for (Card cd : p.cards) if (cd.id.equals(id)) return cd;
        return null;
    }

    public static String packIdOfCard(String cardId) {
        if (cardId == null) return "";
        for (Pack p : packs()) for (Card cd : p.cards) if (cd.id.equals(cardId)) return p.id;
        return "";
    }

    public static boolean packEnabledOf(String cardId) {
        String pid = packIdOfCard(cardId);
        if (pid.length() == 0) return false;
        Pack p = byIdPack(pid);
        return p != null && p.enabled;
    }

    // ================= 贴图 =================
    public static BufferedImage cardImage(String cardId) {
        if (cardId == null || !cardId.startsWith("mod_")) return null;
        BufferedImage b = IMG_CACHE.get(cardId);
        if (b != null) return b;
        String pid = packIdOfCard(cardId);
        if (pid.length() == 0) return null;
        File f = imgFile(pid, cardId);
        if (!f.isFile()) return null;
        try { b = ImageIO.read(f); } catch (Throwable t) { b = null; }
        if (b != null) IMG_CACHE.put(cardId, b);
        return b;
    }

    public static void dropCache(String cardId) { IMG_CACHE.remove(cardId); }

    /** 从文件选中的图存成卡面：统一裁成 3:4 的竖版，最长边 720 */
    public static boolean saveCardImage(String packId, String cardId, File src) {
        try {
            BufferedImage raw = ImageIO.read(src);
            if (raw == null) return false;
            BufferedImage out = centerCrop(raw, 3, 4, 720);
            File f = imgFile(packId, cardId);
            writeJpeg(out, f, 0.88f);
            dropCache(cardId);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static BufferedImage centerCrop(BufferedImage src, int rw, int rh, int maxSide) {
        int w = src.getWidth(), h = src.getHeight();
        double target = (double) rw / rh;
        int cw = w, ch = h;
        if ((double) w / h > target) cw = (int) (h * target);
        else ch = (int) (w / target);
        int x = Math.max(0, (w - cw) / 2), y = Math.max(0, (h - ch) / 2);
        cw = Math.max(1, Math.min(cw, w - x));
        ch = Math.max(1, Math.min(ch, h - y));
        BufferedImage crop = src.getSubimage(x, y, cw, ch);
        int side = Math.max(crop.getWidth(), crop.getHeight());
        if (side <= maxSide) return copyOf(crop);
        double k = maxSide / (double) side;
        int tw = Math.max(1, (int) Math.round(crop.getWidth() * k));
        int th = Math.max(1, (int) Math.round(crop.getHeight() * k));
        BufferedImage small = new BufferedImage(tw, th, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = small.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(crop, 0, 0, tw, th, null);
        g.dispose();
        return small;
    }

    private static BufferedImage copyOf(BufferedImage src) {
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    private static void writeJpeg(BufferedImage img, File f, float q) throws Exception {
        BufferedImage rgb = img;
        if (img.getType() != BufferedImage.TYPE_INT_RGB) rgb = copyOf(img);
        ImageWriter w = ImageIO.getImageWritersByFormatName("jpeg").next();
        ImageWriteParam p = w.getDefaultWriteParam();
        p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        p.setCompressionQuality(q);
        ImageOutputStream ios = ImageIO.createImageOutputStream(f);
        w.setOutput(ios);
        w.write(null, new IIOImage(rgb, null, null), p);
        ios.close();
        w.dispose();
    }

    /** 自定义牌的市场标价：星级 ×10，0 星就是 0 元（免费） */
    public static int priceOf(String cardId) {
        Card c = findCard(cardId);
        if (c == null) return 0;
        return Math.max(0, c.stars) * 10;
    }

    /** 所有上架了的自定义牌（市场里卖的那批） */
    public static List<CardDef> marketCards() { return activeDefs(); }

    // ================= 整合包级玩法规则（只对自定义模式单机生效） =================
    public static int ruleStartHp(Object ctx) {
        for (Pack p : packs()) if (p.enabled && p.startHp > 0) return Math.min(99, p.startHp);
        return 0;
    }

    public static int ruleHandBonus(Object ctx) {
        int n = 0;
        for (Pack p : packs()) if (p.enabled) n += p.handBonus;
        return Math.max(-9, Math.min(20, n));
    }

    public static int ruleStartHand(Object ctx) {
        for (Pack p : packs()) if (p.enabled && p.startHand > 0) return Math.min(30, p.startHand);
        return 0;
    }

    public static boolean ruleNoStore(Object ctx) {
        for (Pack p : packs()) if (p.enabled && p.noStore) return true;
        return false;
    }

    // ================= 整合包美术 / 音效 =================
    public static boolean hasBg(String packId) { return bgFile(packId).isFile(); }

    public static boolean hasSfx(String packId) { return sfxFile(packId).isFile(); }

    /** 存战场底图：压到 1280 宽、JPEG 82 */
    public static boolean savePackBg(String packId, File src) {
        try {
            BufferedImage raw = ImageIO.read(src);
            if (raw == null) return false;
            BufferedImage out = raw;
            if (raw.getWidth() > 1280) {
                double k = 1280.0 / raw.getWidth();
                int tw = 1280, th = Math.max(1, (int) Math.round(raw.getHeight() * k));
                out = new BufferedImage(tw, th, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = out.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(raw, 0, 0, tw, th, null);
                g.dispose();
            }
            writeJpeg(out, bgFile(packId), 0.82f);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 存出手音效：原样拷过来（wav/mp3/ogg 都行），限 2MB */
    public static boolean savePackSfx(String packId, File src) {
        try {
            InputStream in = new FileInputStream(src);
            File tmp = new File(packDir(packId), "sfx.tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            byte[] buf = new byte[8192];
            int n, total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > 2 * 1024 * 1024) break;
                out.write(buf, 0, n);
            }
            out.close();
            in.close();
            if (total <= 0) { tmp.delete(); return false; }
            File dst = sfxFile(packId);
            if (dst.exists()) dst.delete();
            return tmp.renameTo(dst);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void clearBg(String packId) { try { bgFile(packId).delete(); } catch (Throwable ignored) { } }

    public static void clearSfx(String packId) { try { sfxFile(packId).delete(); } catch (Throwable ignored) { } }

    /** 当前启用整合包里的战场底图（第一个带图的包生效） */
    public static BufferedImage packBg() {
        for (Pack p : packs()) {
            if (!p.enabled) continue;
            File f = bgFile(p.id);
            if (!f.isFile()) continue;
            try {
                BufferedImage b = ImageIO.read(f);
                if (b != null) return b;
            } catch (Throwable ignored) { }
        }
        return null;
    }

    /** 出手音效：玩家给整合包配了自己喜欢的音，就在每次出牌时放一下 */
    public static void playPackSfx() {
        File f = null;
        for (Pack p : packs()) {
            if (!p.enabled) continue;
            File x = sfxFile(p.id);
            if (x.isFile()) { f = x; break; }
        }
        if (f == null) return;
        Sfx.playFileOnce(f, 0.85f);
    }

    // ================= 导出 / 导入（.wzmod 就是改了名的 zip：pack.json + 图片） =================
    public static boolean exportPack(Pack p, File out) {
        try {
            OutputStream os = new FileOutputStream(out);
            ZipOutputStream z = new ZipOutputStream(os);
            z.putNextEntry(new ZipEntry("pack.json"));
            JSONObject o = packToJson(p);
            z.write(o.toString().getBytes("UTF-8"));
            z.closeEntry();
            for (Card cd : p.cards) {
                File f = imgFile(p.id, cd.id);
                if (!f.isFile()) continue;
                z.putNextEntry(new ZipEntry(cd.id + ".jpg"));
                copyInto(f, z);
                z.closeEntry();
            }
            File bg = bgFile(p.id);
            if (bg.isFile()) {
                z.putNextEntry(new ZipEntry("__bg.jpg"));
                copyInto(bg, z);
                z.closeEntry();
            }
            File sfx = sfxFile(p.id);
            if (sfx.isFile()) {
                z.putNextEntry(new ZipEntry("__sfx.mp3"));
                copyInto(sfx, z);
                z.closeEntry();
            }
            z.finish();
            z.close();
            os.close();
            return true;
        } catch (Throwable t) {
            if (DEBUG) t.printStackTrace();
            return false;
        }
    }

    private static void copyInto(File f, OutputStream os) throws Exception {
        FileInputStream in = new FileInputStream(f);
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
        in.close();
    }

    public static Pack importPack(File file) {
        try {
            Pack p = null;
            Map<String, byte[]> imgs = new HashMap<String, byte[]>();
            byte[] bgData = null;
            byte[] sfxData = null;
            ZipInputStream z = new ZipInputStream(new FileInputStream(file));
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = z.read(buf)) > 0) bo.write(buf, 0, n);
                String nm = e.getName();
                String low = nm.toLowerCase();
                if (low.endsWith("pack.json")) {
                    p = packFromJson(new JSONObject(new String(bo.toByteArray(), "UTF-8")));
                } else if (low.endsWith("__sfx.mp3") || low.endsWith("__sfx.wav")
                        || low.endsWith("__sfx.ogg") || low.endsWith("__sfx.m4a")) {
                    sfxData = bo.toByteArray();
                } else if (low.endsWith(".jpg") || low.endsWith(".png")) {
                    String base = nm.substring(nm.lastIndexOf('/') + 1);
                    base = base.substring(0, base.lastIndexOf('.'));
                    if ("__bg".equals(base)) bgData = bo.toByteArray();
                    else imgs.put(base, bo.toByteArray());
                }
                z.closeEntry();
            }
            z.close();
            if (p == null) return null;
            // 重新分配 id，避免和本机已有的包/牌撞车
            p.id = newId("m");
            if (p.cards == null) p.cards = new ArrayList<Card>();
            packDir(p.id);
            for (Card cd : p.cards) {
                String oldCardId = cd.id;
                cd.id = "mod_" + p.id + "_" + Integer.toString((int) (Math.random() * 100000), 36);
                byte[] data = imgs.get(oldCardId);
                if (data != null) {
                    FileOutputStream out = new FileOutputStream(imgFile(p.id, cd.id));
                    out.write(data);
                    out.close();
                }
            }
            packs().add(0, p);
            save();
            try {
                if (bgData != null) {
                    FileOutputStream out = new FileOutputStream(bgFile(p.id));
                    out.write(bgData);
                    out.close();
                }
                if (sfxData != null) {
                    FileOutputStream out = new FileOutputStream(sfxFile(p.id));
                    out.write(sfxData);
                    out.close();
                }
            } catch (Throwable ignored) { }
            return p;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 整合包被外部改过（导入/删除）时让缓存重新读一遍 */
    public static synchronized void invalidate() {
        packs = null;
        modes = null;
        IMG_CACHE.clear();
    }

    /** 只重载整合包（模式缓存不动） */
    public static synchronized void reloadPacks() {
        packs = null;
        IMG_CACHE.clear();
    }
}