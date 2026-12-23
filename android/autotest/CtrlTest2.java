import wz.card.com.*;
public class CtrlTest2 {
    public static void main(String[] a) {
        Game g = new Game();
        Player me = new Player("我", false, 0); me.hp=me.maxHp=10;
        Player ai = new Player("钢筋甲", true, 0); ai.hp=ai.maxHp=10;
        Player other = new Player("小红", true, 0); other.hp=other.maxHp=10;
        g.players.add(me); g.players.add(ai); g.players.add(other);
        GameEngine e = new GameEngine(g, new MH());
        ai.hand.add(CardLibrary.byId("baisuishan"));  // 百岁山在AI手里
        // 用小棍控AI
        CardDef gun = CardLibrary.byId("wuli_xiaogun");
        System.out.println("=== 用小棍控钢筋甲 ===");
        e.resolveControl(me, ai, gun, gun.skills[0], new GameEngine.Callback(){ public void done(){} });
        System.out.println("控制后: controlled=" + ai.controlled + " ctrlStacks=" + ai.ctrlStacks + " 手牌=" + ai.hand.size());
        System.out.println("=== 小红攻击钢筋甲 ===");
        CardDef atk = CardLibrary.byId("xiaogangchi");
        e.resolveAttack(other, ai, atk, atk.skills[0], new GameEngine.Callback(){ public void done(){} });
        System.out.println("攻击后: controlled=" + ai.controlled + " 手牌=" + ai.hand.size() + " 血=" + ai.hp);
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
