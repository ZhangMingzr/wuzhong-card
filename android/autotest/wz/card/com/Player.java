package wz.card.com;

import java.util.ArrayList;
import java.util.List;

/**
 * 玩家/AI 的运行时状态。
 */
public class Player {
    public String name;
    public int hp = 10;
    public int maxHp = 10;
    public List<CardDef> hand = new ArrayList<CardDef>();
    public List<CardDef> equips = new ArrayList<CardDef>();

    public int bonusDmg;
    public int ammo;
    public int extraPlays;        // 钉书器：剩余额外出牌次数
    public boolean bagged;       // 麻袋：被套住，需用攻击牌砍碎
    public CardDef lastPlayed;
    public CardDef prevPlayed;   // 上一张出的牌（钟表打出时，lastPlayed 已被钟表覆盖，回溯取这个）

    /** 统一记录出牌：先把当前 lastPlayed 存为 prevPlayed，再记新牌 */
    public void notePlayed(CardDef c) {
        this.prevPlayed = this.lastPlayed;
        this.lastPlayed = c;
    }

    public boolean controlled;
    public int ctrlStacks;
    public boolean controlSkipped;   // 被控后是否已跳过一次出牌（该轮保持控制，下轮恢复）

    public int virus;          // 新冠感染标记（每回合-1）
    public int dot;            // 红笔剩余回合
    public int dotVal;         // 红笔每回合伤害

    public boolean deathsave;
    public boolean ondraw;
    public int dodgeCount;
    public boolean sleep;
    public int immunoMagic;
    public int reflectAllMagic;

    public boolean isAI;
    public boolean isRemote;   // 联机：远程真人对手（回合由网络消息驱动，不跑本地 AI）
    public int netSlot = -1;   // 联机座位号（0=房主），用于消息路由
    public int avatarColor;
    public boolean dead;
    public String avatarEmoji;   // 玩家自选头像（emoji），AI为null用固定头像图

    public boolean immuneControl;
    public boolean roundInvincible;   // 地球仪：本回合免疫所有伤害
    public Player transferTarget;
    public Player shieldByTarget;
    public int physBlock;  // 校服/棉手套：抵消物理伤害次数（抵消后装备消失）

    // ===== 极寒模式状态 =====
    public int ownTurns;              // 自己已经过的回合数
    public final List<CardDef> frozen = new ArrayList<CardDef>();  // 被冻住的手牌（引用）
    public final List<CardDef> fresh = new ArrayList<CardDef>();   // 刚发到手的回血牌（冻着，下回合才能用）
    public int frozenLeft;            // 当前冻结还剩几回合
    public int atkStreak;             // 连续主动出牌回合数
    public boolean coldControl;       // 当前被控是"冻手"造成的（标签显示冻手而不是被控）
    public int snowmanLeft;           // 雪人剩余回合
    public int snowballStreak;        // 连续被同一人砸雪球次数
    public Player snowballSrc;        // 雪球来源
    public int coldGuardLeft;         // 扫帚/铁锹/热帖：免疫冻手被控剩余回合
    public boolean coldImmuneTurn;    // 本回合跑操免疫
    public int starveLeft;            // 寒冷掉血提示计数

    public Player(String name, boolean isAI, int avatarColor) {
        this.name = name;
        this.isAI = isAI;
        this.avatarColor = avatarColor;
    }
}
