import wz.card.com.*;
import java.util.*;
import java.lang.reflect.*;

/** 装备牌被动防御随机压测：随机攻方/伤害/元素/病毒，校验血量、牌去向、控制、死因、回调次数 */
public class EquipDefFuzz {
    static int bad=0;
    public static void main(String[] a) throws Exception {
        String[] ids={"jingyin","kouzhao","vaccine"};
        Random r=new Random(20261129);
        for(int i=0;i<600;i++){
            String id=ids[r.nextInt(ids.length)];
            CardDef proto=CardLibrary.byId(id);
            if(proto==null){ System.out.println("缺牌 "+id); bad++; continue; }
            int dmg=r.nextInt(6); String ele=r.nextBoolean()?"magic":"phys";
            run(proto,id,dmg,ele,r.nextInt(3)>0, r.nextInt(10)<3, i);
        }
        // 耳机/疫苗 对物理不该可选（选择层），但直调也不能崩
        System.out.println("完成 600 例 异常="+bad);
    }
    static void run(CardDef proto,String id,int dmg,String ele,boolean virus,boolean lethal,int idx) throws Exception {
        Game g=new Game();
        Player me=new Player("我",false,0xFF111111);
        Player ai=new Player("对手",true,0xFF222222);
        me.hand=new ArrayList<CardDef>(); me.equips=new ArrayList<CardDef>();
        ai.hand=new ArrayList<CardDef>(); ai.equips=new ArrayList<CardDef>();
        g.players.add(me); g.players.add(ai);
        me.hp = lethal? 1 : 10;
        if(virus) me.virus=1;
        CardDef def=new CardDef(proto.id,proto.name,proto.stars,proto.skills);
        Skill defSkill=null; for(Skill s:def.skills) if("equip".equals(s.type)){defSkill=s;break;}
        Skill askill=new Skill("attack").val(dmg).ele(ele);
        if(virus) askill.setVirus();
        CardDef atk=new CardDef("xiaogangchi","小钢尺",3,new Skill[]{askill});
        final LinkedList<Runnable> q=new LinkedList<Runnable>();
        boolean[] over={false}; Player[] w={null};
        AutoTest.MockHost host=new AutoTest.MockHost(g,new Random(1),q,over,w);
        GameEngine e=new GameEngine(g,host);
        // 手牌留足攻击牌、牌堆垫牌，避免补牌把弃牌堆洗回去
        for(CardDef c: CardLibrary.ALL){ if(c.skills!=null&&c.skills.length>0&&"attack".equals(c.skills[0].type)){ for(int k=0;k<3;k++) me.hand.add(c); for(int k=0;k<6;k++) g.deck.add(c); break; } }
        Method m=GameEngine.class.getDeclaredMethod("resolveDefense", Player.class, Player.class,
                CardDef.class, Skill.class, CardDef.class, Skill.class, int.class, String.class, GameEngine.Callback.class);
        m.setAccessible(true);
        final int[] done={0};
        GameEngine.Callback cb=new GameEngine.Callback(){ public void done(){ done[0]++; } };
        Field pw=GameEngine.class.getDeclaredField("pendingWeapon"); pw.setAccessible(true); pw.set(e,"小钢尺");
        try{ m.invoke(e, ai, me, atk, askill, def, defSkill, dmg, ele, cb); }
        catch(Exception ex){ System.out.println("异常 "+id+"/"+ele+"/"+dmg+" "+ex.getCause()); bad++; return; }
        while(!q.isEmpty()) q.poll().run();
        int expectDef = "magic".equals(ele) ? dmg : Math.min(1,dmg);
        int expLost = Math.max(0, dmg-expectDef);
        int lost = (lethal?1:10) - me.hp;
        boolean ok = true;
        if(lost != expLost) ok=false;
        if(me.equips.contains(def)) ok=false;
        if(me.hand.contains(def)) ok=false;
        if(g.discard.contains(def)==false && !g.deck.contains(def)) ok=false; // 被回收洗回牌堆也算正常
        if(virus && "magic".equals(ele) && me.virus!=0){ ok=false; System.out.println("   dbg askillVirus="+askill.virus+" defSkill="+(defSkill==null?"null":defSkill.type+"_"+defSkill.eq)+" elePassed="+ele); }
        if(done[0]!=1) ok=false;
        if(lethal && expLost>0){ if(!me.dead) ok=false; if(me.deathBy==null||!me.deathBy.equals("对手")) ok=false; if(me.deathWeapon==null||!me.deathWeapon.equals("小钢尺")) ok=false; }
        if(!ok){ bad++; System.out.println("FAIL #"+idx+" "+id+"/"+ele+"/dmg="+dmg+" lost="+lost+"/"+expLost+" equip="+me.equips.contains(def)+" hand="+me.hand.contains(def)+" virus="+me.virus+" dead="+me.dead+" by="+me.deathBy+" wpn="+me.deathWeapon+" cb="+done[0]); }
    }
}
