import wz.card.com.*;
public class CtrlTest3 {
    static boolean defendedWhileControlled = false;
    public static void main(String[] a) {
        Game g = new Game();
        Player me = new Player("我", false, 0); me.hp=me.maxHp=10;
        Player ai = new Player("钢筋甲", true, 0); ai.hp=ai.maxHp=10;
        Player other = new Player("小红", true, 0); other.hp=other.maxHp=10;
        g.players.add(me); g.players.add(ai); g.players.add(other);
        GameEngine e = new GameEngine(g, new MH());
        ai.hand.add(CardLibrary.byId("baisuishan"));
        // 直接控2回合
        ai.controlled = true; ai.ctrlStacks = 2;
        System.out.println("被控2回合，期间小红攻击他4次：");
        for (int i=0;i<4;i++){
            CardDef atk = CardLibrary.byId("xiaogangchi");
            System.out.println("--- 第"+(i+1)+"次攻击, controlled="+ai.controlled+" ctrlStacks="+ai.ctrlStacks+" 手牌="+ai.hand.size());
            e.resolveAttack(other, ai, atk, atk.skills[0], new GameEngine.Callback(){ public void done(){} });
            // 模拟nextTurn递减
            if (ai.controlled && ai.ctrlStacks>0) { ai.ctrlStacks--; System.out.println("  (轮到他跳过, ctrlStacks->"+ai.ctrlStacks+")"); }
            else if (ai.controlled) { ai.controlled=false; System.out.println("  (恢复!)"); }
        }
    }
    static class MH implements GameEngine.EngineHost {
        public void log(String m){ System.out.println("  LOG: " + m); }
        public void render(){}
        public void post(Runnable r, long d){ r.run(); }
        public void pickTarget(GameEngine.TargetCallback cb){}
        public void askDefense(Player atk, CardDef c, Skill s, int dmg, GameEngine.DefenseCallback cb){
            System.out.println("  !!! askDefense被调用了! attacker="+atk.name);
            defendedWhileControlled = true;
            cb.chosen(null,null);
        }
        public void askCopy(java.util.List<GameEngine.CopyChoice> l, int n, GameEngine.CopyCallback cb){}
        public void showPlay(Player o, CardDef c, boolean isDef){}
        public void clearBattle(){}
        public void floatDamage(Player t, int a){}
        public void onGameOver(boolean w, Player win){}
        public void sfx(String t){}
    }
}
