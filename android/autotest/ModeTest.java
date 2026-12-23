import wz.card.com.*;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.*;

/** 各模式全 AI 跑通性测试：只看异常/卡死，不校验牌数守恒（复制类牌会故意加牌） */
public class ModeTest {
    static int ok=0, bad=0, timeout=0;
    static List<String> errs = new ArrayList<String>();
    public static void main(String[] a) {
        for (int mode=0; mode<=5; mode++) {
            int runs = mode==5?24:30;
            for (int g=0; g<runs; g++) {
                int num = mode==5?6:(2+g%3);
                run(mode, num, g);
            }
        }
        System.out.println("完成="+ok+" 异常="+bad+" 卡死="+timeout);
        for (int i=0;i<Math.min(12,errs.size());i++) System.out.println(errs.get(i));
    }
    static void run(int mode,int num,int idx){
        Game game=new Game(); game.mode=mode;
        if(mode==4) game.crazy = (idx%2==0);
        try{
            String[] names={"玩家","乙","丙","丁","戊","己"};
            for(int i=0;i<num;i++){
                Player p=new Player(names[i], true, 0xFF123456);
                game.players.add(p);
            }
            game.deck=new AutoTest.GuardList("deck");
            game.discard=new AutoTest.GuardList("discard");
            for(Player p: game.players){ p.hand=new AutoTest.GuardList(p.name+".hand"); p.equips=new AutoTest.GuardList(p.name+".equips"); }
            game.buildDeck();
            for(Player p: game.players) game.drawCards(p,10);
            final LinkedList<Runnable> q=new LinkedList<Runnable>();
            final boolean[] over={false}; final Player[] w={null};
            GameEngine.EngineHost host=new AutoTest.MockHost(game,new Random(idx*7+mode),q,over,w);
            GameEngine engine=new GameEngine(game,host);
            engine.aiLevel = (idx%3==0)?0:1;
            engine.startTurn();
            int steps=0;
            while(!over[0] && steps<120000 && !q.isEmpty()){ q.poll().run(); steps++; }
            if(!over[0]){ timeout++; errs.add("mode="+mode+" n="+num+" 卡死 steps="+steps); return; }
            ok++;
        }catch(Throwable e){
            bad++; StringWriter sw=new StringWriter(); e.printStackTrace(new PrintWriter(sw));
            String[] ls=sw.toString().split("\n");
            StringBuilder sb=new StringBuilder("mode="+mode+" n="+num+" #"+idx+" 异常: "+e);
            for(int i=0;i<Math.min(5,ls.length);i++) sb.append("\n  ").append(ls[i].trim());
            errs.add(sb.toString());
        }
    }
}
