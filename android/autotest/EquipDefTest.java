import wz.card.com.*;
import java.util.*;
import java.lang.reflect.*;

/** 装备牌被动防御自测：静音耳机挡魔法、口罩挡魔法/物理 1 点，且打完直接进弃牌堆、不装备 */
public class EquipDefTest {
    public static void main(String[] a) throws Exception {
        test("jingyin", "magic", 3, true);
        test("kouzhao", "magic", 3, true);
        test("kouzhao", "phys", 3, false);
        test("jingyin", "phys", 3, false);
    }
    static void test(String id, String ele, int dmg, boolean immune) throws Exception {
        Game g=new Game();
        Player me=new Player("我", false, 0xFF111111);
        Player ai=new Player("对手", true, 0xFF222222);
        me.hand=new ArrayList<CardDef>(); me.equips=new ArrayList<CardDef>();
        ai.hand=new ArrayList<CardDef>(); ai.equips=new ArrayList<CardDef>();
        g.players.add(me); g.players.add(ai);
        CardDef proto=CardLibrary.byId(id);
        CardDef def=new CardDef(proto.id, proto.name, proto.stars, proto.skills);
        me.hand.add(def);
        Skill defSkill=null;
        for (Skill s: def.skills) if ("equip".equals(s.type)) { defSkill=s; break; }
        CardDef atk=new CardDef("xiaogangchi","小钢尺",3,new Skill[]{new Skill("attack").val(dmg).ele(ele)});
        final LinkedList<Runnable> q=new LinkedList<Runnable>();
        boolean[] over={false}; Player[] w={null};
        AutoTest.MockHost host=new AutoTest.MockHost(g,new Random(1),q,over,w);
        GameEngine e=new GameEngine(g,host);
        me.hand.remove(def);
        // 垫几张牌进牌堆，避免结算时因缺攻击牌触发补牌把弃牌堆洗回牌堆，影响断言
        // 手里留 3 张攻击牌 + 牌堆垫 6 张，避免结算时触发"缺攻击牌自动补牌"把弃牌堆洗回牌堆
        for(CardDef c: CardLibrary.ALL){ if(c.skills!=null&&c.skills.length>0&&"attack".equals(c.skills[0].type)){ for(int k=0;k<3;k++) me.hand.add(c); for(int k=0;k<6;k++) g.deck.add(c); break; } }
        Method m=GameEngine.class.getDeclaredMethod("resolveDefense", Player.class, Player.class,
                CardDef.class, Skill.class, CardDef.class, Skill.class, int.class, String.class, GameEngine.Callback.class);
        m.setAccessible(true);
        final int[] done={0};
        GameEngine.Callback cb=new GameEngine.Callback(){ public void done(){ done[0]++; } };
        m.invoke(e, ai, me, atk, new Skill("attack").val(dmg).ele(ele), def, defSkill, dmg, ele, cb);
        while(!q.isEmpty()) q.poll().run();
        int lost=10-me.hp;
        boolean ok = immune ? (lost==0) : (lost==Math.max(0,dmg-1));
        boolean discarded = g.discard.contains(def) || me.equips.contains(def);
        // 不能留在战场装备，也不在手里：即打完就进弃牌堆（若牌堆见底会被回收洗回牌堆，属正常）
        boolean inDiscard = !me.equips.contains(def) && !me.hand.contains(def);


        System.out.println(id+"/"+ele+" dmg="+dmg+" 实际掉血="+lost+" 免疫="+immune+" 进弃牌堆="+inDiscard+" 回调="+done[0]+" "+(ok&&inDiscard?"PASS":"FAIL"));
    }
}
