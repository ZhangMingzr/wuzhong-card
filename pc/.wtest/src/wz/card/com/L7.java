package wz.card.com;
import java.util.*;
public class L7 {
    public static void main(String[] a) throws Exception {
        Game g = new Game(); g.mode = 7; g.buildDeck();
        Player me = new Player("我", true, 0xFFE94560); me.team="shu"; me.maxHp=15; me.hp=10;
        g.players.add(me);
        String[][] rs = {{"关兴","shu"},{"曹操","wei"},{"夏侯惇","wei"},{"孙权","wu"},{"周瑜","wu"}};
        for (String[] r : rs) { Player u=new Player(r[0],true,0xFF2980B9); u.team=r[1]; u.maxHp=15; u.hp="wei".equals(r[1])?15:10; g.players.add(u); }
        for (Player p : g.players) g.dealOpeningHand(p,10);
        final List<String> L = new ArrayList<String>();
        GameEngine.EngineHost h = new GameEngine.EngineHost(){
            public void log(String m){L.add(m);} public void render(){}
            public void post(Runnable r,long d){r.run();}
            public void pickTarget(GameEngine.TargetCallback cb){ Player m=g.current(); List<Player> os=g.aliveOthers(m); if(os.isEmpty()){cb.canceled();return;} cb.picked(os.get(0)); }
            public void askDefense(Player x, CardDef c, Skill s, int d, GameEngine.DefenseCallback cb){cb.chosen(null,null);}
            public void askCopy(CardDef s, List<GameEngine.CopyChoice> c, int r, GameEngine.CopyCallback cb){cb.canceled();}
            public void showPlay(Player o, CardDef c, boolean b){} public void showEnemyHand(Player p){}
            public void showEnemyHand(Player p, String s){} public void cardSunk(Player o, CardDef c){}
            public void clearBattle(){} public void floatDamage(Player t,int n){} public void hitImpact(Player x,Player y,int n){}
            public void onGameOver(boolean w, Player p){} public void onPlayerOut(Player p){ L.add(">>> onPlayerOut "+p.name); } public void sfx(String t){}
            public void blowCardsAway(Player o,List<CardDef> c){} public void slideAway(Player o,CardDef c){}
            public void onCrazy(){} public void bgmMarch(boolean b){}
            public void pickPhoneOrder(List<CardDef> p, GameEngine.PhoneOrderCallback cb){cb.canceled();}
        };
        GameEngine e = new GameEngine(g,h); e.aiLevel=1;
        g.turnIdx=0; e.startTurn();
        for(int k=0;k<80 && !g.gameOver;k++) e.nextTurn();
        for(String s:L) System.out.println("| "+s);
    }
}
