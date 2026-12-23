package wz.card.com;
import java.util.ArrayList;
import java.util.List;

/** 真伤不弹防御窗验证：askDefense 调用次数必须为 0 */
public class TrueDmgNoDef {
    static int defCalls = 0;
    static class H implements GameEngine.EngineHost {
        Game game; H(Game g){game=g;}
        public void log(String m){}
        public void render(){}
        public void post(Runnable r, long d){ r.run(); }
        public void pickTarget(GameEngine.TargetCallback cb){ cb.picked(game.players.get(1)); }
        public void askDefense(Player a, CardDef c, Skill s, int d, GameEngine.DefenseCallback cb){
            defCalls++; cb.chosen(null, null);
        }
        public void askCopy(CardDef src, List<GameEngine.CopyChoice> ch, int r, GameEngine.CopyCallback cb){ cb.canceled(); }
        public void showPlay(Player o, CardDef c, boolean isDef){}
        public void showEnemyHand(Player p){}
        public void showEnemyHand(Player p, String s){}
        public void cardSunk(Player o, CardDef c){}
        public void clearBattle(){}
        public void floatDamage(Player t, int a){}
        public void hitImpact(Player a, Player t, int d){}
        public void onGameOver(boolean w, Player win){}
        public void onPlayerOut(Player p){}
        public void sfx(String t){}
        public void blowCardsAway(Player o, List<CardDef> c){}
        public void slideAway(Player o, CardDef c){}
        public void onCrazy(){}
        public void bgmMarch(boolean on){}
        public void pickPhoneOrder(List<CardDef> p, GameEngine.PhoneOrderCallback cb){ cb.canceled(); }
    }
    public static void main(String[] a){
        Game g = new Game(); g.mode=0; g.buildDeck();
        g.players.add(new Player("P0",false,0xFF2980B9));
        g.players.add(new Player("P1",false,0xFFE74C3C));
        for (Player p: g.players){ p.hp=30; p.maxHp=30; }
        H h = new H(g);
        GameEngine e = new GameEngine(g,h);
        CardDef football = CardLibrary.byId("football");
        System.out.println("真伤牌="+football.id+" trueDmg="+football.skills[0].trueDmg);
        e.resolveAttack(g.players.get(0), g.players.get(1), football, football.skills[0], new GameEngine.Callback(){ public void done(){} });
        System.out.println("防御窗调用次数="+defCalls+"  P1血="+g.players.get(1).hp);
        System.out.println(defCalls==0 ? "PASS 真伤不弹防御窗" : "FAIL 真伤弹了防御窗");
    }
}
