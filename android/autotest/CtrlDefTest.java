import wz.card.com.*;
public class CtrlDefTest {
    public static void main(String[] a) {
        Game g = new Game();
        Player me = new Player("我", false, 0); me.hp=me.maxHp=10;
        Player ai = new Player("钢筋甲", true, 0); ai.hp=ai.maxHp=10;
        Player other = new Player("小红", true, 0); other.hp=other.maxHp=10;
        g.players.add(me); g.players.add(ai); g.players.add(other);
        GameEngine e = new GameEngine(g, new MH());
        ai.hand.add(CardLibrary.byId("baisuishan"));  // 百岁山
        ai.controlled = true; ai.ctrlStacks = 2;  // 被控2回合
        // 小红攻击钢筋甲（普通攻击牌）
        CardDef atk = CardLibrary.byId("xiaogangchi");
        System.out.println("钢筋甲 controlled=" + ai.controlled + " ctrlStacks=" + ai.ctrlStacks);
        System.out.println("攻击前钢筋甲手牌数=" + ai.hand.size());
        e.resolveAttack(other, ai, atk, atk.skills[0], new GameEngine.Callback(){ public void done(){} });
        System.out.println("攻击后钢筋甲手牌数=" + ai.hand.size() + " 血=" + ai.hp);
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
