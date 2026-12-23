package wz.card.com;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * 一局游戏的全部状态。
 */
public class Game {
    public List<CardDef> deck = new ArrayList<CardDef>();
    public List<CardDef> discard = new ArrayList<CardDef>();
    public List<Player> players = new ArrayList<Player>();
    public int turnIdx;
    public boolean busy;
    public boolean gameOver;
    public boolean paused;
    public boolean training;
    public int mode = 0;   // 0=经典，1=极寒，2=操场草坪
    /** 硬盘/U盘复制次数修复开关：true=取消退回后保留剩余次数（不可无限复制）；false=旧 bug 行为（取消后重置回满，可无限复制） */
    public boolean copyFix = true;
    public int fieldRound = 0;   // 操场草坪：轮数（在场所有人各行动一次算 1 轮）
    public int lastActorIdx = -1;  // 上一个行动的人在 players 里的下标，用来判断是否翻到新的一轮
    public int pendingGas;        // 隔夜冰红茶：下回合开始时全体受的魔法伤害
    public Random rng = new Random();

    /** 手牌无上限（大数限制防溢出） */
    public static final int HAND_LIMIT = 999;
    public void buildDeck() {
        deck.clear();
        // 好牌（低概率）只放1张，普通牌放2张，降低好牌出现率
        java.util.Set<String> rare = new java.util.HashSet<String>(java.util.Arrays.asList(
            "xinguan", "van", "tietuguan", "chanche", "chaojisaozhou", "tuankan"));
        for (CardDef d : CardLibrary.ALL) {
            // 每张实体牌都用独立实例：同一张牌在牌堆里放两份，也必须是两个互不影响的对象
            // （否则复制牌的剩余次数、极寒冻结的按对象判定会互相串）
            deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
            if (!rare.contains(d.id)) deck.add(new CardDef(d.id, d.name, d.stars, d.skills));
        }
        Collections.shuffle(deck, rng);
    }

    public void shuffleDeck() {
        Collections.shuffle(deck, rng);
    }

    /** 统一弃牌入口：虚拟牌不进弃牌堆 */
    public void addDiscard(CardDef c) {
        if (c == null || c.virtual) return;
        discard.add(c);
    }

    public void drawCards(Player p, int n) {
        for (int i = 0; i < n; i++) {
            if (p.hand.size() >= HAND_LIMIT) break;
            if (deck.isEmpty()) {
                if (discard.isEmpty()) break;
                for (CardDef c : discard) {
                    if (c != null && !c.virtual) deck.add(c);
                }
                discard.clear();
                shuffleDeck();
            }
            p.hand.add(deck.remove(deck.size() - 1));
            // 极寒：回血牌刚发到手被冻住，下一回合才能用
            if (mode == 1) {
                CardDef d = p.hand.get(p.hand.size() - 1);
                boolean heal = false;
                for (Skill s : d.skills) if (s.heal > 0) heal = true;
                if (heal) p.fresh.add(d);
            }
        }
    }

    public List<Player> alivePlayers() {
        List<Player> r = new ArrayList<Player>();
        for (Player p : players) if (!p.dead && p.hp > 0) r.add(p);
        return r;
    }

    public List<Player> aliveOthers(Player p) {
        List<Player> r = alivePlayers();
        r.remove(p);
        return r;
    }

    public Player current() {
        return players.get(turnIdx);
    }
}
