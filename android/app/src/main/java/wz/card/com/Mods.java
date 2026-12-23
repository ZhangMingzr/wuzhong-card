package wz.card.com;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.ThumbnailUtils;

import org.json.JSONArray;
import org.json.JSONObject;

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

/**
 * 实验室 · 自定义模组（整合包）。
 *
 * 每个整合包 = files/mods/<packId>/ 目录：
 *   pack.json   包名、开关、里面的牌（名字/星级/类型/数值/效果/张数）
 *   <cardId>.jpg 玩家从相册传的牌面
 *
 * 启用的整合包会把牌接进引擎：Game.buildDeck 追加、CardLibrary.byId 能查到、
 * 训练场「加牌」列表里也能选到，卡面直接用玩家上传的图。
 */
public class Mods {

    /** 由 Activity 在启动时塞进来（引擎/渲染要用 Context 读文件） */
    public static Context appCtx;

    private static final String ROOT = "mods";
    private static final String INDEX = "index.json";

    public static class Card {
        public String id = "";
        public String name = "";
        public String text = "";
        /** attack / def / func */
        public String type = "attack";
        /** phys / magic，仅攻击牌用 */
        public String ele = "phys";
        public int stars = 1;
        /** 攻击=伤害值，防御=格挡点，功能=无意义 */
        public int val = 1;
        public int copies = 2;
        /** 上架到市场的价格（五中币）；0 = 不上架 */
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

        // ===== 扩充：攻击 =====
        public int sweepCount = 1;      // 扫走几张（配 sweep）
        public int aoe = 0;             // 分裂成几段打（粉笔=2）
        public boolean allInclusive;    // 全场所有人（含自己）
        public int drawOnHit = 0;       // 命中后自己摸几张
        public boolean half;            // 伤害=对方当前血量一半
        public boolean quarter;         // 伤害=对方当前血量四分之一
        public int ctrlTurns = 0;       // 控制几回合（配 control）

        // ===== 扩充：防御 =====
        public int reflectMagicVal = 0; // 挡下魔法后反打几点
        public boolean destroyOnDef;    // 防御时打碎对方打出的牌
        public boolean reflectAll;      // 把伤害原样弹回去
        public boolean keepDef;         // 防御牌用完留在手里
        public boolean transferAll;     // 把伤害转给自选的人
        public int physBlockVal = 0;    // 装备：永久 +N 物理防御
        public boolean wolfExecute;     // 被动：残血时直接斩杀来袭者

        // ===== 扩充：功能 =====
        public boolean sleep;           // 本回合谁都不能打我
        public int selfDodge = 0;       // 接下来 N 回合免疫所有伤害
        public int copySkill = 0;       // 复制上一张牌的效果几次
        public boolean stealCard;       // 偷对方一张随机手牌
        public boolean takeBack;        // 拿回自己上一张打出的牌
        public int extraPlays = 0;      // 本回合额外出几张
        public int delayedGas = 0;      // 下回合全场吃几点魔法伤害
        public boolean clearControl;    // 化解自己身上所有控制
        public boolean hpScramble;      // 对方血量随机降到当前以下（挡不住）
        public int maxHpSet = 0;        // 装备：把自己血上限改成 N
        public int selfCtrl = 0;        // 打出后自己被控 N 回合

        public boolean hasImg(Context c, String packId) {
            return imgFile(c, packId, id).exists();
        }
    }

    public static class Pack {
        public String id = "";
        public String name = "";
        public boolean enabled = true;
        public List<Card> cards = new ArrayList<Card>();

        // ===== 整合包级玩法规则（只对单机生效，0 = 用模式默认） =====
        public int startHp = 0;        // 所有人起始血量（上限同值）
        public int handBonus = 0;      // 每回合手牌上限 +N（默认 10 张）
        public int startHand = 0;      // 开局发牌张数（0 = 模式默认）
        public boolean noStore;        // 本局禁用仓库
    }

    /** 自定义玩法模式：人数、血量、牌库、回合事件都由玩家自己定 */
    public static class Mode {
        public String id = "";
        public String name = "我的模式";
        public int players = 4;        // 2-6 人（含自己）
        public int hp = 10;            // 所有人起始血量
        public int handCap = 10;       // 手牌上限
        public int startHand = 10;     // 开局发牌
        public boolean packOnly;       // 牌库只用某个整合包
        public String packId = "";     // packOnly 时用哪个包
        public boolean noStore;        // 禁用仓库
        public int drainEvery = 0;     // 每 N 回合全场掉血（0=关）
        public int drainHp = 1;        // 每次掉几血
        public int suddenRound = 0;    // 第 N 回合起每回合都掉血（0=关）
        public int suddenHp = 1;       // 突然死亡每次掉几血

        public int aiLevel = 1;        // AI 难度 1 简单 / 2 普通 / 3 困难
        public int dmgBonus = 0;       // 全场攻击伤害加成（-3 ~ +5）
        public int physBlockStart = 0; // 每人开局自带物理防御
        public int drawPerTurn = 0;    // 每回合开始额外摸几张
        public boolean noRefill;       // 关掉自动补牌（打光就没了）
        public boolean noDef;          // 牌堆不放纯防御牌
        public boolean noControl;      // 牌堆不放控制牌
        public boolean noHeal;         // 牌堆不放回血牌
        public boolean noTrue;         // 牌堆不放真伤牌
        public boolean visible = true; // 在主菜单单独占一格：开了才显示
    }

    private static List<Mode> modes;
    private static final String MODES_FILE = "modes.json";

    private static File modesFile(Context c) {
        return new File(root(c), MODES_FILE);
    }

    public static synchronized List<Mode> modes(Context c) {
        if (modes != null) return modes;
        modes = new ArrayList<Mode>();
        if (c == null) return modes;
        File f = modesFile(c);
        if (!f.exists()) return modes;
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

    public static synchronized void saveModes(Context c) {
        if (c == null || modes == null) return;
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
            writeText(modesFile(c), o.toString());
        } catch (Throwable ignored) { }
    }

    public static Mode newMode(Context c, String name) {
        Mode m = new Mode();
        m.id = newId("g");
        m.name = name;
        modes(c).add(0, m);
        saveModes(c);
        return m;
    }

    public static void deleteMode(Context c, Mode m) {
        modes(c).remove(m);
        saveModes(c);
    }

    public static Mode modeById(Context c, String id) {
        for (Mode m : modes(c)) if (m.id.equals(id)) return m;
        return null;
    }

    /** 当前选中的自定义模式（主菜单选了「自定义」时用这套规则） */
    public static Mode currentMode(Context c) {
        if (c == null) return null;
        String id = c.getSharedPreferences("wz_prefs", 0).getString("wz_custom_mode", "");
        Mode m = modeById(c, id);
        if (m != null) return m;
        List<Mode> all = modes(c);
        return all.isEmpty() ? null : all.get(0);
    }

    /** 主菜单要显示的那些自定义模式（每个模式一个开关，开了就在主菜单单独占一格） */
    public static List<Mode> visibleModes(Context c) {
        List<Mode> out = new ArrayList<Mode>();
        for (Mode m : modes(c)) if (m.visible) out.add(m);
        return out;
    }

    /** 老的总开关，保留接口不再使用 */
    public static boolean customModeVisible(Context c) {
        return c.getSharedPreferences("wz_prefs", 0).getBoolean("wz_custom_mode_on", true);
    }

    public static void setCustomModeVisible(Context c, boolean on) {
        c.getSharedPreferences("wz_prefs", 0).edit().putBoolean("wz_custom_mode_on", on).apply();
    }

    public static void setCurrentMode(Context c, Mode m) {
        if (c == null || m == null) return;
        c.getSharedPreferences("wz_prefs", 0).edit().putString("wz_custom_mode", m.id).apply();
    }

    /** 只用某个整合包时的牌堆（每个整合包一张牌按设定张数复制） */
    public static List<CardDef> packDeck(Context c, String packId) {
        List<CardDef> out = new ArrayList<CardDef>();
        if (c == null) return out;
        Pack p = byIdPack(c, packId);
        if (p == null) return out;
        for (Card cd : p.cards) {
            CardDef base = toDef(cd);
            if (base == null) continue;
            int n = Math.max(1, Math.min(6, cd.copies));
            for (int i = 0; i < n; i++) out.add(new CardDef(base.id, base.name, base.stars, base.skills));
        }
        return out;
    }

    private static List<Pack> packs;

    private static final Map<String, Bitmap> IMG_CACHE = new HashMap<String, Bitmap>();

    /** 导入账号包后调用：清掉内存缓存，从磁盘目录重新加载整合包与自定义模式 */
    public static synchronized void reload() {
        packs = null;
        modes = null;
        IMG_CACHE.clear();
    }

    // ===== 目录 =====
    public static File root(Context c) {
        File f = new File(c.getFilesDir(), ROOT);
        if (!f.exists()) f.mkdirs();
        return f;
    }

    public static File packDir(Context c, String packId) {
        File f = new File(root(c), packId);
        if (!f.exists()) f.mkdirs();
        return f;
    }

    public static File imgFile(Context c, String packId, String cardId) {
        return new File(packDir(c, packId), cardId + ".jpg");
    }

    public static String newId(String prefix) {
        return prefix + Long.toString(System.currentTimeMillis(), 36)
                + Integer.toString((int) (Math.random() * 1296), 36);
    }

    // ===== 读写 =====
    public static synchronized List<Pack> packs(Context c) {
        if (packs != null) return packs;
        packs = new ArrayList<Pack>();
        if (c == null) return packs;
        File idx = new File(root(c), INDEX);
        if (!idx.exists()) return packs;
        try {
            String s = readText(idx);
            JSONObject o = new JSONObject(s);
            JSONArray arr = o.optJSONArray("packs");
            if (arr == null) return packs;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject po = arr.optJSONObject(i);
                if (po == null) continue;
                packs.add(packFromJson(po));
            }
        } catch (Throwable ignored) {
        }
        return packs;
    }

    public static synchronized void save(Context c) {
        if (c == null || packs == null) return;
        try {
            JSONObject o = new JSONObject();
            JSONArray arr = new JSONArray();
            for (Pack p : packs) arr.put(packToJson(p));
            o.put("packs", arr);
            writeText(new File(root(c), INDEX), o.toString());
        } catch (Throwable ignored) {
        }
    }

    public static Pack byIdPack(Context c, String packId) {
        for (Pack p : packs(c)) if (p.id.equals(packId)) return p;
        return null;
    }

    public static Pack newPack(Context c, String name) {
        Pack p = new Pack();
        p.id = newId("m");
        p.name = name;
        p.enabled = true;
        packs(c).add(0, p);
        packDir(c, p.id);
        save(c);
        return p;
    }

    public static void deletePack(Context c, Pack p) {
        packs(c).remove(p);
        try { deleteDir(packDir(c, p.id)); } catch (Throwable ignored) { }
        save(c);
    }

    private static void deleteDir(File f) {
        if (f == null || !f.exists()) return;
        File[] fs = f.listFiles();
        if (fs != null) for (File x : fs) deleteDir(x);
        f.delete();
    }

    // ===== JSON =====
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

    // ===== 引擎接入 =====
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
            // 真伤：无视一切防御；注意不能走 setTrueDmg()，那个会顺带把「打碎手牌」也打开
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
    public static List<CardDef> activeDefs(Context c) {
        List<CardDef> out = new ArrayList<CardDef>();
        if (c == null) return out;
        for (Pack p : packs(c)) {
            if (!p.enabled) continue;
            for (Card cd : p.cards) {
                CardDef d = toDef(cd);
                if (d != null) out.add(d);
            }
        }
        return out;
    }

    /** 给牌堆复制实例（每张牌独立对象，和内置牌一致） */
    public static List<CardDef> deckCards(Context c, int mode) {
        List<CardDef> out = new ArrayList<CardDef>();
        if (mode == 4 || mode == 5) return out; // 狂轰乱炸 / 大秦：模组不进
        if (c == null) return out;
        for (Pack p : packs(c)) {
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

    /** 按 id 找回模组牌（复制、日志、图鉴都可能拿 id 反查） */
    public static CardDef byId(String id) {
        if (id == null || !id.startsWith("mod_")) return null;
        Context c = appCtx;
        if (c == null) return null;
        for (Pack p : packs(c)) {
            for (Card cd : p.cards) {
                if (cd.id.equals(id)) return toDef(cd);
            }
        }
        return null;
    }

    public static Card findCard(String id) {
        Context c = appCtx;
        if (c == null || id == null) return null;
        for (Pack p : packs(c)) for (Card cd : p.cards) if (cd.id.equals(id)) return cd;
        return null;
    }

    public static String packIdOfCard(String cardId) {
        Context c = appCtx;
        if (c == null || cardId == null) return "";
        for (Pack p : packs(c)) for (Card cd : p.cards) if (cd.id.equals(cardId)) return p.id;
        return "";
    }

    /** 这张自定义牌所属整合包是否开着（没开 = 不参与任何牌堆与市场） */
    public static boolean packEnabledOf(String cardId) {
        Context c = appCtx;
        if (c == null || cardId == null) return false;
        String pid = packIdOfCard(cardId);
        if (pid.length() == 0) return false;
        for (Pack p : packs(c)) if (p.id.equals(pid)) return p.enabled;
        return false;
    }

    // ===== 贴图 =====
    public static Bitmap bitmap(Context c, String cardId) {
        if (c == null || cardId == null || !cardId.startsWith("mod_")) return null;
        Bitmap b = IMG_CACHE.get(cardId);
        if (b != null) return b;
        String pid = packIdOfCard(cardId);
        if (pid.length() == 0) return null;
        File f = imgFile(c, pid, cardId);
        if (!f.exists()) return null;
        try {
            b = BitmapFactory.decodeFile(f.getAbsolutePath());
        } catch (Throwable ignored) {
            b = null;
        }
        if (b != null) IMG_CACHE.put(cardId, b);
        return b;
    }

    public static void dropCache(String cardId) {
        IMG_CACHE.remove(cardId);
    }

    /** 从相册选中的图存成卡面：统一裁成 3:4 的竖版，最长边 720 */
    public static boolean saveCardImage(Context c, String packId, String cardId, InputStream in) {
        try {
            Bitmap src = BitmapFactory.decodeStream(in);
            if (src == null) return false;
            Bitmap scaled = centerCrop(src, 3, 4, 720);
            File f = imgFile(c, packId, cardId);
            FileOutputStream out = new FileOutputStream(f);
            scaled.compress(Bitmap.CompressFormat.JPEG, 88, out);
            out.close();
            dropCache(cardId);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Bitmap centerCrop(Bitmap src, int rw, int rh, int maxSide) {
        int w = src.getWidth(), h = src.getHeight();
        double target = (double) rw / rh;
        int cw = w, ch = h;
        if ((double) w / h > target) {
            cw = (int) (h * target);
        } else {
            ch = (int) (w / target);
        }
        int x = (w - cw) / 2, y = (h - ch) / 2;
        Bitmap crop = Bitmap.createBitmap(src, Math.max(0, x), Math.max(0, y),
                Math.max(1, cw), Math.max(1, ch));
        int side = Math.max(crop.getWidth(), crop.getHeight());
        if (side > maxSide) {
            float k = (float) maxSide / side;
            Bitmap small = Bitmap.createScaledBitmap(crop,
                    Math.max(1, (int) (crop.getWidth() * k)),
                    Math.max(1, (int) (crop.getHeight() * k)), true);
            return small;
        }
        return crop;
    }

    /** 自定义牌的市场标价：星级 ×10，0 星就是 0 元（免费） */
    public static int priceOf(String cardId) {
        Card c = findCard(cardId);
        if (c == null) return 0;
        return Math.max(0, c.stars) * 10;
    }

    /** 所有上架了的自定义牌（市场里卖的那批） */
    public static List<CardDef> marketCards(Context ctx) {
        List<CardDef> out = new ArrayList<CardDef>();
        if (ctx == null) return out;
        for (Pack p : packs(ctx)) {
            if (!p.enabled) continue;   // 整合包关掉，货架上也一起收起来
            for (Card cd : p.cards) {
                CardDef d = toDef(cd);
                if (d != null) out.add(d);
            }
        }
        return out;
    }

    // ===== 整合包级玩法规则（单机生效；联机不认，免得两边规则不一样） =====
    public static int ruleStartHp(Context c) {
        if (c == null) return 0;
        for (Pack p : packs(c)) if (p.enabled && p.startHp > 0) return Math.min(99, p.startHp);
        return 0;
    }

    public static int ruleHandBonus(Context c) {
        if (c == null) return 0;
        int n = 0;
        for (Pack p : packs(c)) if (p.enabled) n += p.handBonus;
        return Math.max(-9, Math.min(20, n));
    }

    public static int ruleStartHand(Context c) {
        if (c == null) return 0;
        for (Pack p : packs(c)) if (p.enabled && p.startHand > 0) return Math.min(30, p.startHand);
        return 0;
    }

    public static boolean ruleNoStore(Context c) {
        if (c == null) return false;
        for (Pack p : packs(c)) if (p.enabled && p.noStore) return true;
        return false;
    }

    // ===== 整合包美术 / 音效 =====
    public static File bgFile(Context c, String packId) {
        return new File(packDir(c, packId), "bg.jpg");
    }

    public static File sfxFile(Context c, String packId) {
        return new File(packDir(c, packId), "sfx.mp3");
    }

    public static boolean hasBg(Context c, String packId) {
        return bgFile(c, packId).exists();
    }

    public static boolean hasSfx(Context c, String packId) {
        return sfxFile(c, packId).exists();
    }

    /** 存战场底图：统一压到 1280 宽、JPEG 82，别把客户端撑大 */
    public static boolean savePackBg(Context c, String packId, InputStream in) {
        try {
            Bitmap src = BitmapFactory.decodeStream(in);
            if (src == null) return false;
            int maxW = 1280;
            Bitmap outBmp = src;
            if (src.getWidth() > maxW) {
                float k = (float) maxW / src.getWidth();
                outBmp = Bitmap.createScaledBitmap(src,
                        maxW, Math.max(1, (int) (src.getHeight() * k)), true);
            }
            File f = bgFile(c, packId);
            FileOutputStream out = new FileOutputStream(f);
            outBmp.compress(Bitmap.CompressFormat.JPEG, 82, out);
            out.close();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 存出手音效：原样拷过来（mp3/ogg/wav 都行），限 2MB */
    public static boolean savePackSfx(Context c, String packId, InputStream in) {
        try {
            File f = sfxFile(c, packId);
            FileOutputStream out = new FileOutputStream(f);
            byte[] buf = new byte[8192];
            int n; int total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > 2 * 1024 * 1024) break;
                out.write(buf, 0, n);
            }
            out.close();
            return total > 0;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void clearBg(Context c, String packId) {
        try { bgFile(c, packId).delete(); } catch (Throwable ignored) { }
    }

    public static void clearSfx(Context c, String packId) {
        try { sfxFile(c, packId).delete(); } catch (Throwable ignored) { }
    }

    /** 当前启用整合包里的战场底图（第一个带图的包生效） */
    public static Bitmap packBg(Context c) {
        if (c == null) return null;
        for (Pack p : packs(c)) {
            if (!p.enabled) continue;
            File f = bgFile(c, p.id);
            if (!f.exists()) continue;
            try {
                Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
                if (b != null) return b;
            } catch (Throwable ignored) { }
        }
        return null;
    }

    private static android.media.MediaPlayer SFX_MP;

    /** 出手音效：玩家给整合包配了自己喜欢的音，就在每次出牌时放一下 */
    public static void playPackSfx() {
        Context c = appCtx;
        if (c == null) return;
        File f = null;
        for (Pack p : packs(c)) {
            if (!p.enabled) continue;
            File x = sfxFile(c, p.id);
            if (x.exists()) { f = x; break; }
        }
        if (f == null) return;
        try {
            if (SFX_MP != null) {
                try { SFX_MP.release(); } catch (Throwable ignored) { }
                SFX_MP = null;
            }
            android.media.MediaPlayer mp = new android.media.MediaPlayer();
            mp.setDataSource(f.getAbsolutePath());
            mp.prepare();
            mp.start();
            SFX_MP = mp;
            mp.setOnCompletionListener(new android.media.MediaPlayer.OnCompletionListener() {
                public void onCompletion(android.media.MediaPlayer m) {
                    try { m.release(); } catch (Throwable ignored) { }
                    if (SFX_MP == m) SFX_MP = null;
                }
            });
        } catch (Throwable ignored) { }
    }

    // ===== 导出 / 导入（.wzmod 就是改了名的 zip：pack.json + 图片） =====
    public static boolean exportPack(Context c, Pack p, OutputStream os) {
        try {
            ZipOutputStream z = new ZipOutputStream(os);
            z.putNextEntry(new ZipEntry("pack.json"));
            JSONObject o = packToJson(p);
            z.write(o.toString().getBytes("UTF-8"));
            z.closeEntry();
            for (Card cd : p.cards) {
                File f = imgFile(c, p.id, cd.id);
                if (!f.exists()) continue;
                z.putNextEntry(new ZipEntry(cd.id + ".jpg"));
                FileInputStream in = new FileInputStream(f);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) z.write(buf, 0, n);
                in.close();
                z.closeEntry();
            }
            // 战场底图 / 出手音效一起打进包里，换台手机导入也能带走
            File bg = bgFile(c, p.id);
            if (bg.exists()) {
                z.putNextEntry(new ZipEntry("__bg.jpg"));
                FileInputStream in = new FileInputStream(bg);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) z.write(buf, 0, n);
                in.close();
                z.closeEntry();
            }
            File sfx = sfxFile(c, p.id);
            if (sfx.exists()) {
                z.putNextEntry(new ZipEntry("__sfx.mp3"));
                FileInputStream in = new FileInputStream(sfx);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) z.write(buf, 0, n);
                in.close();
                z.closeEntry();
            }
            z.finish();
            z.close();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static Pack importPack(Context c, InputStream is) {
        try {
            Pack p = null;
            Map<String, byte[]> imgs = new HashMap<String, byte[]>();
            byte[] bgData = null;
            byte[] sfxData = null;
            ZipInputStream z = new ZipInputStream(is);
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = z.read(buf)) > 0) bo.write(buf, 0, n);
                String nm = e.getName();
                String low = nm.toLowerCase();
                if (nm.endsWith("pack.json")) {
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
            String oldPackId = p.id;
            p.id = newId("m");
            p.cards = p.cards == null ? new ArrayList<Card>() : p.cards;
            packDir(c, p.id);
            for (Card cd : p.cards) {
                String oldCardId = cd.id;
                cd.id = "mod_" + p.id + "_" + Integer.toString((int) (Math.random() * 100000), 36);
                byte[] data = imgs.get(oldCardId);
                if (data != null) {
                    FileOutputStream out = new FileOutputStream(imgFile(c, p.id, cd.id));
                    out.write(data);
                    out.close();
                }
            }
            packs(c).add(0, p);
            save(c);
            try {
                if (bgData != null) {
                    FileOutputStream out = new FileOutputStream(bgFile(c, p.id));
                    out.write(bgData); out.close();
                }
                if (sfxData != null) {
                    FileOutputStream out = new FileOutputStream(sfxFile(c, p.id));
                    out.write(sfxData); out.close();
                }
            } catch (Throwable ignored) { }
            return p;
        } catch (Throwable t) {
            return null;
        }
    }
}
