package wz.card.com;
import java.util.ArrayList; import java.util.List;

/** 实战：AI 放跑操音乐，玩家用普通格挡牌挡，验证不被听死 */
public class PaocaoReal {
    static final List<String> LOGS = new ArrayList<String>();
    static class H implements GameEngine.EngineHost {
        Game game; H(Game g){game=g;}
        public void log(String m){ LOGS.add(m); }
        public void render(){}
        public void post(Runnable r, long d){ r.run(); }
        public void pickTarget(GameEngine.TargetCallback cb){ cb.picked(game.players.get(1)); }
        public void askDefense(Player at, CardDef c, Skill s, int d, GameEngine.DefenseCallback cb){
            Player me = game.players.get(1);
            for (CardDef hc : me.hand) {
                for (Skill hs : hc.skills) if ("def".equals(hs.type) && hs.dmg > 0) { cb.chosen(hc, hs); return; }
            }
            cb.chosen(null, null);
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
        Game g = new Game(); g.mode = 0; g.buildDeck();
        g.players.add(new Player("P0", false, 0xFF2980B9));
        g.players.add(new Player("P1", false, 0xFFE74C3C));
        for (Player p : g.players) { p.hp = 30; p.maxHp = 30; }
        CardDef guard = CardLibrary.byId("wannengkaiyaoshi");
        g.players.get(1).hand.add(new CardDef(guard.id, guard.name, guard.stars, guard.skills));
        H h = new H(g);
        GameEngine e = new GameEngine(g, h);
        CardDef paocao = CardLibrary.byId("shiyiyangdepaocaoyinyue");
        e.resolveAttack(g.players.get(0), g.players.get(1), paocao, paocao.skills[0], new GameEngine.Callback(){ public void done(){} });
        System.out.println("P1 血=" + g.players.get(1).hp + " dead=" + g.players.get(1).dead);
        for (String l : LOGS) System.out.println("   " + l);
        System.out.println((g.players.get(1).hp == 30 && !g.players.get(1).dead) ? "PASS 普通格挡牌挡住了听死" : "FAIL 还是被听死");
    }
}
