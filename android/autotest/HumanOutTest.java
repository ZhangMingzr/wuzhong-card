import wz.card.com.*;
import java.util.*;

/** 真人中途被打死后引擎继续跑：验证 onPlayerOut 只回调一次、不卡死、能正常结束 */
public class HumanOutTest {
    public static void main(String[] a) {
        int games=120, outCalled=0, dead=0, bad=0, hang=0;
        for (int g=0; g<games; g++) {
            Game game=new Game(); game.mode=g%5;
            int num=3+g%2;
            try{
                String[] names={"我","乙","丙","丁"};
                for(int i=0;i<num;i++) game.players.add(new Player(names[i], i!=0, 0xFF123456));
                game.deck=new AutoTest.GuardList("deck");
                game.discard=new AutoTest.GuardList("discard");
                for(Player p: game.players){ p.hand=new AutoTest.GuardList(p.name+".hand"); p.equips=new AutoTest.GuardList(p.name+".equips"); }
                game.buildDeck();
                for(Player p: game.players) game.drawCards(p,10);
                final LinkedList<Runnable> q=new LinkedList<Runnable>();
                final boolean[] over={false}; final Player[] w={null}; final int[] outs={0};
                GameEngine.EngineHost host=new AutoTest.MockHost(game,new Random(g),q,over,w){
                    public void onPlayerOut(Player p){ outs[0]++; }
                };
                GameEngine engine=new GameEngine(game,host);
                engine.aiLevel = g%2;
                engine.startTurn();
                int steps=0, passes=0;
                while(!over[0] && steps<100000){
                    if(q.isEmpty()){
                        if(passes<400){ engine.endTurnManual(); passes++; }
                        else break;
                    } else q.poll().run();
                    steps++;
                }
                Player me=game.players.get(0);
                if(me.dead) dead++;
                if(outs[0]>0) outCalled++;
                if(outs[0]>1){ bad++; System.out.println("#"+g+" onPlayerOut 重复 "+outs[0]+" 次"); }
                if(!over[0]){ hang++; if(hang<=3) System.out.println("#"+g+" 未结束 steps="+steps+" meDead="+me.dead); }
            }catch(Throwable e){
                bad++; System.out.println("#"+g+" 异常 "+e);
                StackTraceElement[] st=e.getStackTrace();
                for(int i=0;i<Math.min(3,st.length);i++) System.out.println("   "+st[i]);
            }
        }
        System.out.println("局数="+games+" 真人出局局数="+dead+" 回调过onPlayerOut="+outCalled+" 错误="+bad+" 未结束="+hang);
    }
}
