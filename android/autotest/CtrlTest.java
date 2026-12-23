import wz.card.com.*;
public class CtrlTest {
    public static void main(String[] a) {
        int dodged=0, taken=0;
        for(int t=0;t<200;t++){
            Game g = new Game();
            Player me = new Player("我", false, 0); me.hp=me.maxHp=10;
            Player ai = new Player("钢筋甲", true, 0); ai.hp=ai.maxHp=10;
            g.players.add(me); g.players.add(ai);
            GameEngine e = new GameEngine(g, new MH());
            ai.hand.add(CardLibrary.byId("baisuishan"));
            ai.hand.add(CardLibrary.byId("baisuishan"));
            CardDef ctrl = CardLibrary.byId("remote");
            e.resolveControl(me, ai, ctrl, ctrl.skills[0], new GameEngine.Callback(){ public void done(){} });
            if(ai.controlled) taken++; else dodged++;
        }
        System.out.println("200次: 闪掉="+dodged+" 被控="+taken);
    }
    static class MH implements GameEngine.EngineHost {
        public void log(String m){}
        public void render(){}
        public void post(Runnable r, long d){ r.run(); }
        public void pickTarget(GameEngine.TargetCallback cb){}
        public void askDefense(Player a, CardDef c, Skill s, int d, GameEngine.DefenseCallback cb){ cb.chosen(null,null); }
        public void askCopy(java.util.List<GameEngine.CopyChoice> l, int n, GameEngine.CopyCallback cb){}
        public void showPlay(Player o, CardDef c, boolean isDef){}
        public void clearBattle(){}
        public void floatDamage(Player x, int a){}
        public void onGameOver(boolean w, Player win){}
        public void sfx(String t){}
    }
}
