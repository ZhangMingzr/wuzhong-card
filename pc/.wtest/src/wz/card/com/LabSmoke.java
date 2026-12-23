package wz.card.com;

import java.io.File;
import java.util.List;

/** 实验室（mode 9）冒烟：造整合包 + 自定义模式，跑局并检查导出导入 */
public class LabSmoke {

    static Mods.Card mk(String name, String type, String ele, int stars, int val, int copies) {
        Mods.Card c = new Mods.Card();
        c.name = name; c.type = type; c.ele = ele; c.stars = stars; c.val = val; c.copies = copies;
        c.text = "测试用 " + name;
        c.id = Mods.newId("mod_");
        return c;
    }

    public static void main(String[] a) {
        Mods.Mode m = Mods.newMode("测试自定义");
        m.players = 4; m.hp = 12; m.handCap = 8; m.startHand = 5;
        m.packOnly = true; m.drainEvery = 3; m.drainHp = 1; m.suddenRound = 6; m.suddenHp = 2;
        m.drawPerTurn = 1; m.aiLevel = 1;

        Mods.Pack p = Mods.newPack("测试包");
        p.cards.add(mk("测试火球", "attack", "phys", 3, 4, 4));
        p.cards.add(mk("测试真伤", "attack", "true", 4, 3, 3));
        p.cards.add(mk("测试群攻", "attack", "phys", 5, 2, 2));
        p.cards.add(mk("测试大盾", "def", "phys", 3, 4, 4));
        p.cards.add(mk("测试法盾", "def", "magic", 2, 3, 3));
        p.cards.add(mk("测试回血", "func", "phys", 2, 0, 3));
        Mods.Card heal = p.cards.get(5); heal.heal = 2; heal.draw = 1;
        Mods.Card aoe = p.cards.get(2); aoe.aoe = 2; aoe.ctrlTurns = 1;
        Mods.Card st = p.cards.get(1); st.steal = true; st.control = true;
        Mods.Card blk = p.cards.get(3); blk.reflectVal = 1;
        p.startHp = 14; p.startHand = 7; p.handBonus = 1; p.noStore = true;
        Mods.save();
        p = Mods.byIdPack(p.id);

        m.packId = p.id;
        Mods.saveModes();
        Mods.setCurrentMode(m);

        List<CardDef> deck = Mods.packDeck(null, p.id);
        System.out.println("包内牌堆 " + deck.size() + " 张，牌堆去重名：" + deck.get(0).name + "/" + deck.get(deck.size() - 1).name);
        List<CardDef> d9 = Mods.deckCards(null, 9);
        System.out.println("mode9 牌堆 " + d9.size() + " 张");
        System.out.println("当前模式 " + Mods.currentMode(null).name + " 手牌加成 " + Mods.ruleHandBonus(null)
                + " 起始血量 " + Mods.ruleStartHp(null) + " 开局手牌 " + Mods.ruleStartHand(null));

        // 自定义牌要能被 CardLibrary/Store 按 id 查到
        String cid = p.cards.get(0).id;
        System.out.println("byId 回退 CardLibrary=" + (CardLibrary.byId(cid) != null) + " Store=" + (Store.byId(cid) != null)
                + " 定义 " + (Mods.byId(cid) == null ? "-" : Mods.byId(cid).name)
                + " 自定义标记=" + (Mods.byId(cid) != null && Mods.byId(cid).custom));
        System.out.println("市场候选含自定义: " + containsName(Mods.marketCards(), "测试火球"));

        // 跑局
        SmokeAll.Host.LOG_ON = true;
        int per = a.length > 0 ? Integer.parseInt(a[0]) : 12;
        int ok = 0, bad = 0;
        for (int i = 0; i < per; i++) {
            try { SmokeAll.playOne(9); ok++; }
            catch (Throwable t) { bad++; System.out.println("崩: " + t); t.printStackTrace(System.out); }
        }
        System.out.println("mode9 跑了 " + ok + " 局，崩 " + bad);
        String[] names = {"测试火球", "测试真伤", "测试群攻", "测试大盾", "测试法盾", "测试回血"};
        for (String n : names) System.out.println("  出过「" + n + "」: " + count(n) + " 次");
        System.out.println("  日志共 " + SmokeAll.Host.LOGS.size() + " 行，样例: "
                + SmokeAll.Host.LOGS.get(Math.min(5, SmokeAll.Host.LOGS.size() - 1)));

        // 导出 / 导入
        try {
            File out = new File("/tmp/labtest.wzmod");
            boolean e = Mods.exportPack(p, out);
            if (!e) {
                try {
                    java.lang.reflect.Method mm = Mods.class.getDeclaredMethod("packToJson", Mods.Pack.class);
                    mm.setAccessible(true);
                    mm.invoke(null, p);
                } catch (Throwable t) { System.out.println("导出原因: " + (t.getCause() == null ? t : t.getCause())); }
            }
            Mods.Pack back = e ? Mods.importPack(out) : null;
            System.out.println("导出 " + e + " 导入 " + (back != null) + " 牌数 " + (back == null ? -1 : back.cards.size())
                    + " 首牌 " + (back == null ? "-" : back.cards.get(0).name));
            if (back != null) Mods.deletePack(back);
        } catch (Throwable t) { System.out.println("导入导出异常: " + t); }
    }

    static int count(String n) {
        int c = 0;
        for (String l : SmokeAll.Host.LOGS) if (l.contains(n)) c++;
        return c;
    }

    static boolean containsName(List<CardDef> l, String n) {
        for (CardDef d : l) if (n.equals(d.name)) return true;
        return false;
    }
}
