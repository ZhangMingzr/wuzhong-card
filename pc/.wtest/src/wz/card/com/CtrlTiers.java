package wz.card.com;
import java.util.*;
/** 控制层数=跳过回合数：1层跳1次、2层跳2次、3层跳3次，跳完标签立刻消失 */
public class CtrlTiers {
    static final List<String> L = new ArrayList<String>();
    static class Host implements GameEngine.EngineHost {
        Game g; Host(Game x){g=x;}
        public void log(String m){L.add(m);} public void render(){}
        public void post(Runnable r,long d){r.run();}
        public void pickTarget(GameEngine.TargetCallback cb){cb.canceled();}
        public void askDefense(Player a,CardDef c,Skill s,int d,GameEngine.DefenseCallback cb){cb.chosen(null,null);}
        public void askCopy(CardDef s,List<GameEngine.CopyChoice> c,int r,GameEngine.CopyCallback cb){cb.canceled();}
        public void showPlay(Player o,CardDef c,boolean b){} public void showEnemyHand(Player p){}
        public void showEnemyHand(Player p,String s){} public void cardSunk(Player o,CardDef c){}
        public void clearBattle(){} public void floatDamage(Player t,int n){} public void hitImpact(Player x,Player y,int n){}
        public void onGameOver(boolean w,Player p){} public void onPlayerOut(Player p){} public void sfx(String t){}
        public void blowCardsAway(Player o,List<CardDef> c){} public void slideAway(Player o,CardDef c){}
        public void onCrazy(){} public void bgmMarch(boolean b){}
        public void pickPhoneOrder(List<CardDef> p,GameEngine.PhoneOrderCallback cb){cb.canceled();}
    }
    public static void main(String[] a){
        int bad=0;
        for(int stacks=1; stacks<=3; stacks++){
            for(int trial=0; trial<20; trial++){
                L.clear();
                Game g=new Game(); g.mode=0; g.buildDeck();
                Player me=new Player("我",false,0xFFE94560);
                Player ai=new Player("钢金甲",true,0xFF2980B9);
                g.players.add(me); g.players.add(ai);
                g.dealOpeningHand(me,10); g.dealOpeningHand(ai,10);
                GameEngine e=new GameEngine(g,new Host(g)); e.aiLevel=0;
                g.turnIdx=0; e.startTurn();
                // 只留一张牌，避免 AI 一出手就打一堆牌搅乱日志
                while(ai.hand.size()>1) ai.hand.remove(ai.hand.size()-1);
                ai.controlled=true; ai.ctrlStacks=stacks; ai.controlSkipped=false; ai.coldControl=false;
                // 轮流转，直到 AI 的 controlled 变 false
                int guard=0;
                while(ai.controlled && guard++<20){ e.nextTurn(); if(!ai.controlled) break; e.nextTurn(); }
                int skip=0; for(String s:L) if(s.contains("被控跳过")) skip++;
                if(skip!=stacks){ bad++; System.out.println("FAIL "+stacks+"层跳了"+skip+"次"); }
                if(ai.controlled||ai.ctrlStacks!=0){ bad++; System.out.println("FAIL "+stacks+"层结束后仍被控"); }
            }
        }
        System.out.println(bad==0?"CtrlTiers PASS（1/2/3 层分别只跳 1/2/3 回合，跳完立即解除）":"CtrlTiers FAIL "+bad);
    }
}
