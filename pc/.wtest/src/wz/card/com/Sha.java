package wz.card.com;
import java.util.*;
public class Sha {
    static final List<String> L = new ArrayList<String>();
    static Player meRef;
    public static void main(String[] a) {
        for (String id : new String[]{"shabao","shabaopro"}) {
            L.clear();
            Game g = new Game(); g.mode=0; g.buildDeck();
            Player me = new Player("我", false, 0xFFE94560);
            Player ai = new Player("钢金甲", true, 0xFF2980B9);
            g.players.add(me); g.players.add(ai);
            g.dealOpeningHand(me,10); ai.hand.clear();
            CardDef sb = CardLibrary.byId(id);
            for (int k = 0; k < 10; k++) ai.hand.add(new CardDef(sb.id, sb.name, sb.stars, sb.skills));
            meRef = me;
            GameEngine.EngineHost h = new GameEngine.EngineHost(){
                public void log(String m){L.add(m);} public void render(){}
                public void post(Runnable r,long d){r.run();}
                public void pickTarget(GameEngine.TargetCallback cb){cb.picked(meRef);}
                public void askDefense(Player x, CardDef c, Skill s, int d, GameEngine.DefenseCallback cb){cb.chosen(null,null);}
                public void askCopy(CardDef s, List<GameEngine.CopyChoice> c, int r, GameEngine.CopyCallback cb){cb.canceled();}
                public void showPlay(Player o, CardDef c, boolean b){} public void showEnemyHand(Player p){}
                public void showEnemyHand(Player p, String s){} public void cardSunk(Player o, CardDef c){}
                public void clearBattle(){} public void floatDamage(Player t,int n){} public void hitImpact(Player x,Player y,int n){}
                public void onGameOver(boolean w, Player p){} public void onPlayerOut(Player p){} public void sfx(String t){}
                public void blowCardsAway(Player o,List<CardDef> c){} public void slideAway(Player o,CardDef c){}
                public void onCrazy(){} public void bgmMarch(boolean b){}
                public void pickPhoneOrder(List<CardDef> p, GameEngine.PhoneOrderCallback cb){cb.canceled();}
            };
            GameEngine e = new GameEngine(g, h); e.aiLevel=0;
            g.turnIdx = 1;
            e.startTurn();
            System.out.println("==== "+id+" 打出后日志 ====");
            for (String s:L) System.out.println("  | "+s);
            System.out.println("  我血 "+me.hp+"（10 起）");
        }
    }
}
