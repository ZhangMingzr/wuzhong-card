import wz.card.com.*;
public class CtrlTest4 {
    public static void main(String[] a) {
        Game g = new Game();
        Player me = new Player("我", false, 0); me.hp=me.maxHp=10;
        Player ai = new Player("钢筋甲", true, 0); ai.hp=ai.maxHp=10;
        g.players.add(me); g.players.add(ai);
        GameEngine e = new GameEngine(g, new MH());
        CardDef gun = CardLibrary.byId("wuli_xiaogun");
        System.out.println("小棍技能ctrlTurns=" + gun.skills[0].ctrlTurns + " type=" + gun.skills[0].type);
        // 手动applyControl
        e.applyControl(me, ai, gun, gun.skills[0], new GameEngine.Callback(){ public void done(){} });
        System.out.println("applyControl后: controlled=" + ai.controlled + " ctrlStacks=" + ai.ctrlStacks);
    }
    static class MH implements GameEngine.EngineHost {
        public void log(String m){ System.out.println("LOG: " + m); }
        public void render(){}
        public void post(Runnable r, long d){ r.run(); }
        public void pickTarget(GameEngine.TargetCallback cb){}
        public void askDefense(Player atk, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb){ cb.chosen(null,null); }
        public void askCopy(java.util.List<GameEngine.CopyChoice> l, int n, GameEngine.CopyCallback cb){}
        public void showPlay(Player o, CardDef c, boolean isDef){}
        public void clearBattle(){}
        public void floatDamage(Player t, int a){}
        public void onGameOver(boolean w, Player win){}
        public void sfx(String t){}
    }
}
