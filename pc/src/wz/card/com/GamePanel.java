package wz.card.com;

import java.awt.BorderLayout;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.TexturePaint;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import javax.swing.AbstractAction;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/** 对局主界面（EngineHost 的 Swing 实现）。 */
public class GamePanel extends JLayeredPane implements GameEngine.EngineHost {
    private final boolean webSkin;
    private Game game = new Game();
    /** 待恢复的残局：Main.showGame(Game) 先塞到这里，构造里读走 */
    static Game pendingResume;
    private final GameEngine engine;
    private final boolean trainMode;
    /** 本局禁用仓库（狂轰乱炸 / 三国 / 自定义模式禁仓库） */
    private boolean noWare;
    private final Sfx sfx = new Sfx();
    private final FxPanel fx = new FxPanel();
    private final BeatFx beat = new BeatFx();   // 打击特效：飞牌/冲击圈/飘字/护罩

    private JPanel playersBox;
    private JPanel battleBox;
    private LogView logView;
    private JComponent logScroll;
    private JPanel handBox;
    private JButton passBtn;
    private JButton trainBtn;
    private boolean outDlgShown;
    /** 对局奖励的抽卡次数：一局只发 1 次，出局时先发，结算不再重复 */
    private boolean drawRewardGiven;

    // 防御状态
    private GameEngine.DefenseCallback defenseCb;
    private Skill defenseAtkSkill;
    private String defenseAtkEle;
    private int defenseDmg;
    private boolean defenseIsControl;

    // 键盘选中
    private int kbSelectedHand = -1;
    private int killIdx = 0;

    /** 本局从仓库取出的牌（不回仓库） */
    private final List<String> fromWarehouse = new ArrayList<String>();

    private JPanel base;
    private JPanel webTop;
    private WebHpBar webMyBar;
    private JLabel webPrompt;
    private final java.util.Map<Player, JProgressBar> webAiBars = new java.util.HashMap<Player, JProgressBar>();

    // ===== 联机 =====
    private Net net;
    private int mySlot = 0;
    private boolean onlineMode = false;

    Net netRef() { return net; }

    /** 联机开局：名单里的座位号就是网络座位，自己排第一个（引擎里 players.get(0) 恒为"我"） */
    /** 局里其他人记进「最近一起玩」，好友页能一键加 */
    private static void rememberTeammates(String rosterText) {
        try {
            // 名单是 {"s":0,"name":"..","avatar":"..","id":".."} 的数组文本，按正则扫一遍就够
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("\\{[^{}]*\"name\":\"([^\"]*)\"[^{}]*\"id\":\"([^\"]*)\"[^{}]*\\}")
                    .matcher(rosterText == null ? "" : rosterText);
            while (m.find()) {
                String name = m.group(1);
                String id = m.group(2);
                if (id.length() > 0 && !id.equalsIgnoreCase(Accounts.currentId())) Friends.addRecent(id, name);
            }
            // 也兼容 id 写在 name 前面的情况
            java.util.regex.Matcher m2 = java.util.regex.Pattern
                    .compile("\\{[^{}]*\"id\":\"([^\"]*)\"[^{}]*\"name\":\"([^\"]*)\"[^{}]*\\}")
                    .matcher(rosterText == null ? "" : rosterText);
            while (m2.find()) {
                String id = m2.group(1);
                if (id.length() > 0 && !id.equalsIgnoreCase(Accounts.currentId())) Friends.addRecent(id, m2.group(2));
            }
        } catch (Throwable ignored) { }
    }

    GamePanel(Net net, int mySlot, String rosterText, int mode) {
        this.net = net;
        this.mySlot = mySlot;
        this.onlineMode = true;
        this.trainMode = false;
        this.webSkin = false;

        // 名单文本（和手机同格式的 JSON 数组）：座位 → 名字
        java.util.Map<Integer, String> rosterMap = Net.parseRosterMap(rosterText);
        rememberTeammates(rosterText);
        String myName = rosterMap.containsKey(mySlot) ? rosterMap.get(mySlot) : "";
        if (myName == null || myName.trim().isEmpty()) myName = Store.pref("wz_name", "我");

        game.mode = mode;
        game.copyFix = true;       // 联机必须开复制次数修复，不能退回无限复制的老 bug
        game.buildDeck();

        int[] colors = {0xFFE94560, 0xFF16A085, 0xFF2980B9, 0xFF8E44AD, 0xFFE67E22, 0xFFC0392B};
        Player me = new Player(myName, false, 0xFFE94560);
        me.avatarEmoji = Store.pref("wz_avatar", "😀");
        me.netSlot = mySlot;
        game.players.add(me);
        java.util.List<Integer> slots = new ArrayList<Integer>(rosterMap.keySet());
        java.util.Collections.sort(slots);
        for (int slot : slots) {
            if (slot == mySlot) continue;
            String nm = rosterMap.get(slot);
            Player p = new Player(nm == null || nm.trim().isEmpty() ? ("玩家" + slot) : nm,
                    false, colors[Math.abs(slot) % colors.length]);
            p.isRemote = true;
            p.netSlot = slot;
            p.avatarEmoji = null;
            game.players.add(p);
        }
        for (Player p : game.players) game.drawCards(p, 10);

        engine = new GameEngine(game, this);
        try { engine.aiLevel = Integer.parseInt(Store.pref("wz_ai_level", "1")); } catch (Exception e2) { engine.aiLevel = 1; }
        engine.online = true;
        engine.mySlot = mySlot;
        engine.curSlot = 0;
        engine.sender = net;
        game.turnIdx = engine.indexOfSlot(0) >= 0 ? engine.indexOfSlot(0) : 0;

        sfx.soundOn = !"off".equals(Store.pref("wz_sound", "on"));
        sfx.musicOn = !"off".equals(Store.pref("wz_music", "on"));

        buildUi();
        bindKeys();

        // 联机掉线提示：房主关房 / 网络断了，对局里也要给一句人话，不然只剩卡住
        if (net != null) {
            Timer linkTimer = new Timer(2500, null);
            linkTimer.addActionListener(new ActionListener() {
                private boolean warned = false;
                public void actionPerformed(ActionEvent e) {
                    if (warned || net == null) return;
                    if (net.isClosed()) {
                        warned = true;
                        log("【联机】连接断了：房主关掉了房间或者网络中断，这一局打不下去了");
                        Ui.message(GamePanel.this, "联机断了",
                                "房主关掉了房间，或者网络中断。\n这一局打不下去了，退出后重新开/进一个房间。", "知道了");
                    }
                }
            });
            linkTimer.setRepeats(true);
            linkTimer.start();
        }
        log((net != null && net.isCloud() ? "【联机】公网房间 " + net.roomCode() + "，座位号 " : "【联机】局域网对局，座位号 ")
                + mySlot + "，共 " + game.players.size() + " 人。房主先手。");
        engine.startTurn();
        sfx.play("start_sfx", 1f);
        final String bgmName = (game.mode == 6) ? "river_bgm" : "bgm";
        Timer bgmTimer = new Timer(2000, new ActionListener() {
            public void actionPerformed(ActionEvent e) { sfx.startBgm(bgmName); }
        });
        bgmTimer.setRepeats(false);
        bgmTimer.start();
    }

    /** 收到别人的一手（已经在 Swing 线程里） */
    void onNetMsg(int f, org.json.JSONObject d) {
        if (engine == null || d == null) return;
        String t = d.optString("t", "");
        try {
            if ("play".equals(t)) {
                engine.onRemotePlay(f, d.optString("cardId", ""), d.optString("cardName", ""),
                        d.optInt("dmg", 0), d.optString("ele", "phys"), d.optBoolean("needDef", false),
                        d.optString("attacker", "对手"), d.optInt("target", -1), d.optString("kind", ""));
                render();
            } else if ("def".equals(t)) {
                engine.onRemoteDef(d.optInt("block", 0), f);
            } else if ("end".equals(t)) {
                engine.onRemoteEnd(f);
            } else if ("state".equals(t)) {
                engine.onRemoteState(f, d);
            } else if ("gameover".equals(t)) {
                engine.onRemoteGameOver(d.optInt("winner", -1));
            } else if ("ctrl".equals(t)) {
                engine.onRemoteControl(f, d.optInt("target", -1), d.optInt("stacks", 1), d.optBoolean("cold", false));
            }
        } catch (Throwable ignored) { }
    }

    GamePanel(int num, boolean trainMode) {
        this.trainMode = trainMode;
        Game restored = pendingResume;
        pendingResume = null;
        if (restored != null) {
            // 残局续局：状态已从磁盘读回，不再重建牌堆与玩家
            game = restored;
            this.webSkin = false;
            engine = new GameEngine(game, this);
            try { engine.aiLevel = Integer.parseInt(Store.pref("wz_ai_level", "1")); } catch (Exception e2) { engine.aiLevel = 1; }
            sfx.soundOn = !"off".equals(Store.pref("wz_sound", "on"));
            sfx.musicOn = !"off".equals(Store.pref("wz_music", "on"));
            buildUi();
            bindKeys();
            log("【残局】接着上局继续，轮到 " + (game.current() == null ? "?" : game.current().name) + " 出牌");
            engine.resumeTurn();
            sfx.play("start_sfx", 1f);
            final String bm = (game.mode == 6) ? "river_bgm" : "bgm";
            Timer bt = new Timer(2000, new ActionListener() {
                public void actionPerformed(ActionEvent e) { sfx.startBgm(bm); }
            });
            bt.setRepeats(false);
            bt.start();
            startResumeTimer();
            return;
        }
        String myName = Store.pref("wz_name", "");
        if (myName == null || myName.trim().isEmpty()) myName = "我";
        this.webSkin = false;   // 网页版 1.5.1 战场已下线，仅保留原生战场
        game.mode = parseInt(Store.pref("wz_mode", "0"));
        game.copyFix = !"false".equals(Store.pref("wz_copy_fix", "true"));
        // 实验室自定义模式：人数按实验室里那套设置来（2-6 人），牌堆也按它的规则组
        final Mods.Mode cm = (game.mode == 9) ? Mods.currentMode(null) : null;
        if (cm != null) num = Math.max(2, Math.min(6, cm.players));
        game.buildDeck();

        Player me = new Player(myName, false, 0xFFE94560);
        me.avatarEmoji = Store.pref("wz_avatar", "😀");
        game.players.add(me);
        String[] aiNames = {"钢筋甲", "蓝精灵", "小红", "烈焰鸟", "铁管生"};
        int[] aiColors = {0xFF16A085, 0xFF2980B9, 0xFF8E44AD, 0xFFE67E22, 0xFFC0392B};
        if (game.mode == 5) {
            // 大秦模式：六个单位，血量与分队固定（与安卓版同一口径）
            me.team = "min"; me.hp = 10; me.maxHp = 15;
            String[] qinNames = {"钢金甲", "火烈鸟", "秦军", "农民军", "匈奴"};
            String[] qinTeams = {"jin", "jin", "qin", "min", "xiongnu"};
            int[] qinHp = {10, 10, 50, 10, 5};
            int[] qinMax = {15, 15, 50, 10, 5};
            for (int i = 0; i < qinNames.length; i++) {
                Player u = new Player(qinNames[i], true, aiColors[i]);
                u.team = qinTeams[i];
                u.hp = qinHp[i]; u.maxHp = qinMax[i];
                u.hungnu = "xiongnu".equals(qinTeams[i]);
                u.peasant = "农民军".equals(qinNames[i]);
                game.players.add(u);
            }
        } else if (game.mode == 7) {
            // 三国：六人三方，玩家阵营在选模式时定（默认蜀）；魏 15 血满血，蜀/吴 10 血（上限 15）
            String myTeam = Store.pref("wz_sg_team", "shu");
            if (!("shu".equals(myTeam) || "wei".equals(myTeam) || "wu".equals(myTeam))) myTeam = "shu";
            me.team = myTeam;
            me.maxHp = 15;
            me.hp = "wei".equals(myTeam) ? 15 : 10;
            String[][] roster = {
                    {"关兴", "shu"}, {"张飞", "shu"},
                    {"曹操", "wei"}, {"夏侯惇", "wei"},
                    {"孙权", "wu"}, {"周瑜", "wu"}
            };
            int needShu, needWei, needWu;
            if ("shu".equals(myTeam)) { needShu = 1; needWei = 2; needWu = 2; }
            else if ("wei".equals(myTeam)) { needShu = 2; needWei = 1; needWu = 2; }
            else { needShu = 2; needWei = 2; needWu = 1; }
            int ci = 0;
            for (String[] r : roster) {
                boolean use = ("shu".equals(r[1]) && needShu > 0)
                        || ("wei".equals(r[1]) && needWei > 0)
                        || ("wu".equals(r[1]) && needWu > 0);
                if (!use) continue;
                if ("shu".equals(r[1])) needShu--; else if ("wei".equals(r[1])) needWei--; else needWu--;
                Player u = new Player(r[0], true, aiColors[ci % aiColors.length]);
                ci++;
                u.team = r[1];
                u.maxHp = 15;
                u.hp = "wei".equals(r[1]) ? 15 : 10;
                game.players.add(u);
            }
        } else {
            for (int i = 0; i < num - 1; i++) {
                Player ai = new Player(aiNames[i], true, aiColors[i]);
                // AI 不带表情，走 enemy_avatar 头像图（和安卓一致）
                game.players.add(ai);
            }
        }
        if (game.mode == 4) {
            // 狂轰乱炸（安卓口径）：50 血，开局 15 木凳子 + 5 掉色垫子 + 3 桌上凳子，铁架子整局只 2 张
            for (Player p : game.players) {
                p.hp = 50; p.maxHp = 50;
                addChaosCards(p, "mudengzi", 15);
                addChaosCards(p, "diaosedianzi", 5);
                addChaosCards(p, "zhuozishangdengzi", 3);
            }
            java.util.List<Integer> order = new java.util.ArrayList<Integer>();
            for (int pi = 0; pi < game.players.size(); pi++) order.add(pi);
            java.util.Collections.shuffle(order, game.rng);
            int tieLeft = 2;
            for (int idx : order) {
                if (tieLeft <= 0) break;
                addChaosCards(game.players.get(idx), "tiejiazi", 1);
                tieLeft--;
            }
            if (tieLeft > 0 && !game.players.isEmpty()) addChaosCards(game.players.get(0), "tiejiazi", tieLeft);
        } else {
            for (Player p : game.players) game.dealOpeningHand(p, 10);
        }

        // 自定义玩法模式：血量、开局手牌、禁仓库按模式设置覆盖
        if (game.mode == 9) {
            if (cm != null) {
                for (Player p : game.players) {
                    p.maxHp = cm.hp; p.hp = cm.hp;
                    p.physBlock = cm.physBlockStart;
                }
                if (cm.startHand > 0) {
                    for (Player p : game.players) {
                        int need = cm.startHand - p.hand.size();
                        if (need > 0) game.drawCards(p, need);
                    }
                }
                if (cm.noStore) noWare = true;
                game.customHandCap = cm.handCap;
                log("【自定义模式】" + cm.name + " · " + cm.players + " 人 · 每人 " + cm.hp + " 血 · 手牌上限 " + cm.handCap);
                if (cm.drainEvery > 0) log("每 " + cm.drainEvery + " 回合全场掉 " + cm.drainHp + " 血");
                if (cm.suddenRound > 0) log("第 " + cm.suddenRound + " 回合起每回合掉 " + cm.suddenHp + " 血");
                if (cm.dmgBonus != 0) log("全场攻击伤害 " + (cm.dmgBonus > 0 ? "+" : "") + cm.dmgBonus);
            } else {
                log("实验室里还没有自定义模式——先去实验室建一个，再回主菜单选「实验室」");
            }
            // 整合包玩法规则：只在自定义模式生效，别串到经典/极寒/三国这些标准模式
            int rhp = Mods.ruleStartHp(null);
            if (rhp > 0) {
                for (Player p : game.players) { p.maxHp = rhp; p.hp = rhp; }
                log("【模组规则】所有人起始血量 " + rhp);
            }
            int rsh = Mods.ruleStartHand(null);
            if (rsh > 0) {
                for (Player p : game.players) {
                    int need = rsh - p.hand.size();
                    if (need > 0) game.drawCards(p, need);
                }
                log("【模组规则】开局手牌 " + rsh + " 张");
            }
            if (Mods.ruleNoStore(null)) noWare = true;
        }

        if (game.mode == 1) {
            CardDef src = CardLibrary.byId("mianshoutao");
            if (src != null) {
                for (Player p : game.players) {
                    p.equips.add(new CardDef(src.id, src.name, src.stars, src.skills));
                    p.physBlock += 1;
                }
            }
        }
        game.turnIdx = game.rng.nextInt(game.players.size());
        engine = new GameEngine(game, this);
        try { engine.aiLevel = Integer.parseInt(Store.pref("wz_ai_level", "1")); } catch (Exception e2) { engine.aiLevel = 1; }
        if (cm != null) engine.aiLevel = Math.max(1, Math.min(3, cm.aiLevel));

        sfx.soundOn = !"off".equals(Store.pref("wz_sound", "on"));
        sfx.musicOn = !"off".equals(Store.pref("wz_music", "on"));

        buildUi();
        bindKeys();

        if (game.mode == 1) log("【极寒模式】手牌会被冻住，任意牌可捏成雪球（雪球进手牌，不结束回合），连续3回合出牌会被冻僵");
        if (game.mode == 2) log("【操场草坪】全部卡牌都能用；按「回合」算（所有人各出一次算1回合）：每3回合大风吹飞某人2张手牌，每5回合足球砸人1点真伤（不可防御，战场贴出足球牌）");
        if (sfx.usingFallback()) log("提示：Java 没拿到声卡，已改用系统播放器；设置里点「试听音效」可确认发声情况");
        if (game.mode == 6) log("【河流战争】中间隔着一条河：近战攻击牌扔不过去（出了没伤害、直接掉水里），只有远程牌能直接打人；木弓和发射器能架在岸边，架上之后近战牌就能顺着射过去；遥控器之外的控制牌、U盘/硬盘这一局都没用，钓竿尺改成甩进河里钓鱼摸牌");
        engine.startTurn();
        sfx.play("start_sfx", 1f);
        final String bgmName = (game.mode == 6) ? "river_bgm" : "bgm";
        Timer bgmTimer = new Timer(2000, new ActionListener() {
            public void actionPerformed(ActionEvent e) { sfx.startBgm(bgmName); }
        });
        bgmTimer.setRepeats(false);
        bgmTimer.start();
        if (trainMode) openTraining();
        startResumeTimer();
    }

    /** 单机对局每 4 秒把残局写盘；训练场/联机不存，打完了就清掉 */
    private void startResumeTimer() {
        if (trainMode || netRef() != null) return;
        javax.swing.Timer t = new javax.swing.Timer(4000, new ActionListener() {
            public void actionPerformed(ActionEvent e) { persistResume(); }
        });
        t.setRepeats(true);
        t.start();
        resumeTimer = t;
    }

    private javax.swing.Timer resumeTimer;

    void persistResume() {
        if (trainMode || game == null) return;
        if (netRef() != null) return;
        if (game.gameOver) { ResumeStore.clear(game.mode); return; }
        if (engine != null) game.qin5 = engine.saveQin5();
        ResumeStore.save(game);
    }

    private static int parseInt(String s) {
        try { return Integer.parseInt(s); } catch (Exception e) { return 0; }
    }

    // ===== 网页版 1.5.1 老战场布局（数值照抄原版 CSS） =====
    private void buildWebUi() {
        base = new JPanel(new BorderLayout());
        base.setBackground(new Color(0x0F0F1E));

        // .top-bar：padding 6 10，180deg 渐变
        JPanel topBar = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setPaint(new java.awt.GradientPaint(0, 0, new Color(0x1A1A3E),
                        0, Math.max(1, getHeight()), new Color(0x0F0F1E)));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.dispose();
            }
        };
        topBar.setOpaque(false);
        topBar.setBorder(javax.swing.BorderFactory.createEmptyBorder(6, 10, 6, 10));
        webTop = new JPanel(new BorderLayout(10, 0));
        webTop.setOpaque(false);
        topBar.add(webTop, BorderLayout.CENTER);
        base.add(topBar, BorderLayout.NORTH);

        // #table：战场居中 + 「— 战场 —」 + 单行日志
        JPanel table = new JPanel();
        table.setOpaque(false);
        table.setLayout(new BoxLayout(table, BoxLayout.Y_AXIS));
        battleBox = new JPanel(new FlowLayout(FlowLayout.CENTER, 40, 0));
        battleBox.setOpaque(false);
        int battleH = Math.round(110 * battleScale() / 100f);
        battleBox.setPreferredSize(new Dimension(100, battleH));
        battleBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, battleH));
        table.add(Box.createVerticalGlue());
        table.add(battleBox);
        JLabel battleLabel = new JLabel("— 战场 —");
        battleLabel.setForeground(new Color(0x555555));
        battleLabel.setFont(battleLabel.getFont().deriveFont(12f));
        battleLabel.setAlignmentX(CENTER_ALIGNMENT);
        table.add(battleLabel);
        webPrompt = new JLabel(" ");
        webPrompt.setForeground(new Color(0xAAAAAA));
        webPrompt.setFont(webPrompt.getFont().deriveFont(13f));
        webPrompt.setAlignmentX(CENTER_ALIGNMENT);
        table.add(webPrompt);
        table.add(Box.createVerticalStrut(4));
        base.add(table, BorderLayout.CENTER);

        // .bottom-bar：padding 6 10，0deg 渐变
        JPanel bottom = new JPanel() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setPaint(new java.awt.GradientPaint(0, getHeight(), new Color(0x1A1A3E),
                        0, 0, new Color(0x0F0F1E)));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.dispose();
            }
        };
        bottom.setOpaque(false);
        bottom.setBorder(javax.swing.BorderFactory.createEmptyBorder(6, 10, 6, 10));
        bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));

        JPanel myRow = new JPanel(new BorderLayout(8, 0));
        myRow.setOpaque(false);
        JPanel myLeft = new JPanel(new BorderLayout(8, 0));
        myLeft.setOpaque(false);
        JPanel avWrap = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        avWrap.setOpaque(false);
        avWrap.add(webAvatarOf(game.players.get(0), true));
        myLeft.add(avWrap, BorderLayout.WEST);
        JPanel myInfo = new JPanel();
        myInfo.setOpaque(false);
        myInfo.setLayout(new BoxLayout(myInfo, BoxLayout.Y_AXIS));
        JLabel myName = new JLabel("<html><b>" + game.players.get(0).name
                + "</b> <span style='color:#ff6b6b'>" + Math.max(0, game.players.get(0).hp)
                + "/" + game.players.get(0).maxHp + "</span></html>");
        myName.setForeground(Color.WHITE);
        myName.setFont(myName.getFont().deriveFont(java.awt.Font.BOLD, 13f));
        myInfo.add(myName);
        webMyBar = new WebHpBar(game.players.get(0).maxHp, Math.max(0, game.players.get(0).hp));
        webMyBar.setPreferredSize(new Dimension(400, 12));
        webMyBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 12));
        JPanel myBarWrap = new JPanel(new BorderLayout());
        myBarWrap.setOpaque(false);
        myBarWrap.setBorder(javax.swing.BorderFactory.createEmptyBorder(2, 0, 0, 0));
        myBarWrap.add(webMyBar, BorderLayout.CENTER);
        myInfo.add(myBarWrap);
        myLeft.add(myInfo, BorderLayout.CENTER);
        myRow.add(myLeft, BorderLayout.CENTER);

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        btnRow.setOpaque(false);
        passBtn = webBtn("不出", 0x8E44AD);
        passBtn.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                if (defenseCb != null) { chooseNoDefense(); return; }
                engine.endTurnManual();
            }
        });
        btnRow.add(passBtn);
        JButton pauseBtn = webBtn("暂停", 0x666666);
        pauseBtn.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { showPauseMenu(); }
        });
        btnRow.add(pauseBtn);
        JButton setBtn = webBtn("设置", 0x4488CC);
        setBtn.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { showPauseMenu(); }
        });
        btnRow.add(setBtn);
        myRow.add(btnRow, BorderLayout.EAST);
        bottom.add(myRow);

        // #hand gap 6、min-height 140
        handBox = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        handBox.setOpaque(false);
        JScrollPane handScroll = new JScrollPane(handBox);
        handScroll.setOpaque(false);
        handScroll.getViewport().setOpaque(false);
        handScroll.setBorder(null);
        handScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        handScroll.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_NEVER);
        Ui.darkScroll(handScroll);
        handScroll.setPreferredSize(new Dimension(100, 150));
        JPanel handWrap = new JPanel(new BorderLayout());
        handWrap.setOpaque(false);
        handWrap.setBorder(javax.swing.BorderFactory.createEmptyBorder(6, 0, 0, 0));
        handWrap.add(handScroll, BorderLayout.CENTER);
        bottom.add(handWrap);

        JLabel ver = new JLabel("v1.5.1");
        ver.setForeground(new Color(0x888888));
        ver.setFont(ver.getFont().deriveFont(11f));
        bottom.add(ver);
        base.add(bottom, BorderLayout.SOUTH);

        add(base, JLayeredPane.DEFAULT_LAYER);
        fx.setOpaque(false);
        fx.setSnow(game.mode == 1);
        add(fx, JLayeredPane.PALETTE_LAYER);
        beat.setOpaque(false);
        add(beat, JLayeredPane.PALETTE_LAYER);
    }

    private JButton webBtn(String text, int bg) {
        JButton b = new JButton(text);
        b.setFont(b.getFont().deriveFont(13f));
        b.setForeground(Color.WHITE);
        b.setBackground(new Color(bg));
        b.setOpaque(true);
        b.setBorderPainted(false);
        b.setFocusPainted(false);
        b.setMargin(new java.awt.Insets(6, 14, 6, 14));
        return b;
    }

    /** .avatar：38×38 圆形，AI 用 enemy_avatar，我方用自定义头像 */
    static class WebAvatar extends JComponent {
        private final BufferedImage img;
        private final int bg;
        private final String emoji;
        WebAvatar(BufferedImage image, int bgColor, String fallback) {
            this.img = image; this.bg = bgColor; this.emoji = fallback;
            setPreferredSize(new Dimension(38, 38));
            setMinimumSize(new Dimension(38, 38));
            setMaximumSize(new Dimension(38, 38));
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                    java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            g2.setColor(new Color(bg));
            g2.fillOval(0, 0, w, h);
            if (img != null) {
                g2.setClip(new java.awt.geom.Ellipse2D.Float(0, 0, w, h));
                double sc = Math.max(w / (double) img.getWidth(), h / (double) img.getHeight());
                int dw = (int) Math.ceil(img.getWidth() * sc), dh = (int) Math.ceil(img.getHeight() * sc);
                g2.drawImage(img, (w - dw) / 2, 0, dw, dh, null);
            } else if (emoji != null) {
                g2.setClip(null);
                g2.setFont(new java.awt.Font("Dialog", java.awt.Font.BOLD, 16));
                java.awt.FontMetrics fm = g2.getFontMetrics();
                g2.setColor(Color.WHITE);
                g2.drawString(emoji, (w - fm.stringWidth(emoji)) / 2,
                        (h + fm.getAscent() - fm.getDescent()) / 2);
            }
            g2.dispose();
        }
    }

    /** .hp-wrap 12px：#333 圆角 6 + 红渐变 + 9px 居中白字 */
    static class WebHpBar extends JComponent {
        private int max, val;
        WebHpBar(int max, int val) {
            this.max = Math.max(1, max);
            this.val = Math.max(0, val);
        }
        void setHp(int max, int val) {
            this.max = Math.max(1, max);
            this.val = Math.max(0, val);
            repaint();
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                    java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            g2.setColor(new Color(0x333333));
            g2.fillRoundRect(0, 0, w, h, h, h);
            int fw = (int) (w * (val / (double) max));
            if (fw > 0) {
                g2.setPaint(new java.awt.GradientPaint(0, 0, new Color(0xE94560),
                        Math.max(1, fw), 0, new Color(0xFF6B6B)));
                g2.fillRoundRect(0, 0, fw, h, h, h);
            }
            g2.setFont(new java.awt.Font("Dialog", java.awt.Font.PLAIN, 9));
            java.awt.FontMetrics fm = g2.getFontMetrics();
            String t = Math.max(0, val) + "/" + max;
            g2.setColor(Color.WHITE);
            g2.drawString(t, (w - fm.stringWidth(t)) / 2, (h + fm.getAscent() - fm.getDescent()) / 2);
            g2.dispose();
        }
    }

    /** 指定 AI 用自己那张头像图：烈焰鸟、铁管生各自一张，其余 AI 仍用默认小人 */
    public static BufferedImage aiAvatarImage(Player p) {
        if (p != null && p.isAI) {
            String key = "烈焰鸟".equals(p.name) ? "lieyanniao"
                    : ("铁管生".equals(p.name) ? "tieguansheng"
                    : ("蓝精灵".equals(p.name) ? "lanjingling" : null));
            if (key != null) {
                BufferedImage own = Assets.image("/assets/av_" + key + ".png");
                if (own != null) return own;
            }
        }
        return Assets.image("/assets/enemy_avatar.png");
    }

    private WebAvatar webAvatarOf(Player p, boolean me) {
        BufferedImage bmp = me ? Assets.image("/assets/wz_avatar.png") : aiAvatarImage(p);
        String emoji = (p.avatarEmoji == null || p.avatarEmoji.isEmpty()) ? (me ? "你" : "?") : p.avatarEmoji;
        return new WebAvatar(bmp, me ? 0xE94560 : 0x16A085, emoji);
    }

    /** .ai-box：player-row（头像 + 名字/血条）+ enemy-back（卡背） */
    private JPanel webAiPanel(final Player p) {
        JPanel pnl = new JPanel();
        pnl.setOpaque(false);
        pnl.setLayout(new BoxLayout(pnl, BoxLayout.Y_AXIS));
        pnl.setPreferredSize(new Dimension(220, 64));
        pnl.setMaximumSize(new Dimension(220, 70));

        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        row.setOpaque(false);
        row.setAlignmentX(LEFT_ALIGNMENT);
        row.add(webAvatarOf(p, false));

        JPanel info = new JPanel();
        info.setOpaque(false);
        info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
        info.setPreferredSize(new Dimension(150, 40));
        JLabel nm = new JLabel(p.dead ? "<html><b>" + p.name + "</b> 出局</html>"
                : "<html><b>" + p.name + "</b> <span style='color:#ff6b6b'>"
                  + Math.max(0, p.hp) + "/" + p.maxHp + "</span></html>");
        nm.setForeground(p.dead ? new Color(0x666666) : Color.WHITE);
        nm.setFont(nm.getFont().deriveFont(java.awt.Font.BOLD, 13f));
        info.add(nm);
        if (!p.dead) {
            WebHpBar bar = new WebHpBar(p.maxHp, Math.max(0, p.hp));
            bar.setPreferredSize(new Dimension(150, 12));
            bar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 12));
            JPanel wrap = new JPanel(new BorderLayout());
            wrap.setOpaque(false);
            wrap.setBorder(javax.swing.BorderFactory.createEmptyBorder(2, 0, 0, 0));
            wrap.add(bar, BorderLayout.CENTER);
            wrap.setAlignmentX(LEFT_ALIGNMENT);
            info.add(wrap);
        }
        row.add(info);
        pnl.add(row);

        if (!p.dead) {
            JPanel backs = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 1));
            backs.setOpaque(false);
            backs.setAlignmentX(LEFT_ALIGNMENT);
            for (int i = 0; i < p.hand.size(); i++) backs.add(new CardBack(16, 24));
            pnl.add(backs);
        }
        return pnl;
    }

    /** 网页版 1.5.1 的紫色卡背：16×24、2px 圆角、3px 斜纹、1px 红边 */
    static class CardBack extends JComponent {
        CardBack(int w, int h) {
            setPreferredSize(new Dimension(w, h));
            setMinimumSize(new Dimension(w, h));
            setMaximumSize(new Dimension(w, h));
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                    java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            java.awt.geom.RoundRectangle2D.Float rr = new java.awt.geom.RoundRectangle2D.Float(
                    0.5f, 0.5f, w - 1f, h - 1f, 4f, 4f);
            g2.setColor(new Color(0x533483));
            g2.fill(rr);
            g2.setClip(rr);
            g2.setColor(new Color(0x6A4499));
            for (int x = -h; x < w + h; x += 6) {
                g2.fillPolygon(new int[]{x, x + 3, x + 3 + h, x + h},
                        new int[]{0, 0, h, h}, 4);
            }
            g2.setClip(null);
            g2.setColor(new Color(0xE94560));
            g2.setStroke(new java.awt.BasicStroke(1f));
            g2.draw(rr);
            g2.dispose();
        }
    }

    private void renderWebPlayers() {
        webTop.removeAll();
        java.util.List<Player> ais = new ArrayList<Player>();
        for (int i = 1; i < game.players.size(); i++) ais.add(game.players.get(i));
        if (ais.size() == 1) {
            webTop.add(webAiPanel(ais.get(0)), BorderLayout.WEST);
        } else if (ais.size() == 2) {
            webTop.add(webAiPanel(ais.get(0)), BorderLayout.WEST);
            webTop.add(webAiPanel(ais.get(1)), BorderLayout.EAST);
        } else {
            webTop.add(webAiPanel(ais.get(0)), BorderLayout.WEST);
            webTop.add(webAiPanel(ais.get(1)), BorderLayout.CENTER);
            webTop.add(webAiPanel(ais.get(2)), BorderLayout.EAST);
        }
        Player me = game.players.get(0);
        webMyBar.setHp(me.maxHp, Math.max(0, me.hp));
        webTop.revalidate();
        webTop.repaint();
    }

    // ===== 布局 =====
    private void buildUi() {
        if (webSkin) { buildWebUi(); return; }
        base = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                if (game.mode == 2) {
                    super.paintComponent(g);
                    drawGrass(g);
                } else if (game.mode == 5) {
                    super.paintComponent(g);
                    drawQin(g);
                } else if (game.mode == 6) {
                    super.paintComponent(g);
                    drawRiver(g);
                } else if (game.mode == 1) {
                    drawSnowBg(g);
                } else {
                    super.paintComponent(g);
                    if (webSkin) {
                        Graphics2D g2 = (Graphics2D) g.create();
                        g2.setPaint(new java.awt.GradientPaint(0, 0, new Color(0x1A1A3E),
                                0, 70, new Color(0x0F0F1E)));
                        g2.fillRect(0, 0, getWidth(), 70);
                        g2.dispose();
                    }
                }
            }
        };
        base.setBackground(webSkin ? new Color(0x0F0F1E) : new Color(0x0F0F1A));

        playersBox = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        playersBox.setOpaque(false);
        base.add(playersBox, BorderLayout.NORTH);

        // 中部：战场 + 日志
        battleBox = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 8));
        battleBox.setOpaque(false);
        JScrollPane battleScroll = new JScrollPane(battleBox);
        battleScroll.setOpaque(false);
        battleScroll.getViewport().setOpaque(false);
        battleScroll.setBorder(null);
        battleScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        battleScroll.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_NEVER);
        Ui.darkScroll(battleScroll);

        logView = new LogView();
        logView.setFont(logView.getFont().deriveFont(12f));
        if (game.mode == 1 || game.mode == 2) {
            logView.setBackground(game.mode == 2 ? new Color(0x10, 0x24, 0x10) : new Color(0x10, 0x20, 0x2F));
            logView.setForeground(game.mode == 2 ? new Color(0xEAFBEA) : new Color(0xEAF4FF));
        } else if (webSkin) {
            logView.setBackground(new Color(0x0F0F1E));
            logView.setForeground(new Color(0xAAAAAA));
        } else {
            logView.setBackground(new Color(0x15152A));
            logView.setForeground(new Color(0xB8B8CC));
        }
        // 直接放面板，不经 JScrollPane：viewport 会把 view 左移几像素，导致首字被裁
        JPanel logHolder = new JPanel(new BorderLayout());
        logHolder.setOpaque(true);
        logHolder.setBackground(logView.getBackground());
        logHolder.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 0, 0));
        logHolder.add(logView, BorderLayout.CENTER);
        logScroll = logHolder;
        // 战场垫一层深色圆角台面，避免一大片死黑
        BufferedImage modBg = (game.mode == 9) ? Mods.packBg() : null;
        final BufferedImage fieldBg = modBg != null ? modBg : Assets.image("/assets/" + fieldBgName(game.mode) + ".jpg");
        JPanel battleWrap = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                        java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                        java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                java.awt.geom.RoundRectangle2D clip =
                        new java.awt.geom.RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 16, 16);
                g2.setClip(clip);
                if (fieldBg != null) {
                    double sc = Math.max(getWidth() / (double) fieldBg.getWidth(),
                            getHeight() / (double) fieldBg.getHeight());
                    int bw = (int) Math.round(fieldBg.getWidth() * sc);
                    int bh = (int) Math.round(fieldBg.getHeight() * sc);
                    g2.drawImage(fieldBg, (getWidth() - bw) / 2, (getHeight() - bh) / 2, bw, bh, null);
                    g2.setColor(new Color(8, 10, 18, 150));   // 压暗，牌面才醒目
                    g2.fillRect(0, 0, getWidth(), getHeight());
                } else {
                    g2.setColor(new Color(0x14, 0x15, 0x24));
                    g2.fillRect(0, 0, getWidth(), getHeight());
                }
                g2.setClip(null);
                g2.setColor(new Color(0xFF, 0xFF, 0xFF, 22));
                g2.setStroke(new BasicStroke(1f));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
                g2.dispose();
            }
        };
        battleWrap.setOpaque(false);
        battleWrap.setBorder(javax.swing.BorderFactory.createEmptyBorder(6, 8, 6, 8));
        battleWrap.add(battleScroll, BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, battleWrap, logScroll);
        split.setResizeWeight(0.72);
        split.setBorder(null);
        split.setOpaque(false);
        split.setBackground(webSkin ? new Color(0x0F0F1E) : new Color(0x0F0F1A));
        split.setDividerSize(0);
        base.add(split, BorderLayout.CENTER);

        // 底部：按钮 + 手牌
        JPanel south = new JPanel();
        south.setOpaque(false);
        south.setLayout(new BoxLayout(south, BoxLayout.Y_AXIS));

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        btnRow.setOpaque(false);
        passBtn = smallBtn("不出(ESC)");
        passBtn.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                if (defenseCb != null) { chooseNoDefense(); return; }
                engine.endTurnManual();
            }
        });
        btnRow.add(passBtn);
        JButton whBtn = smallBtn("仓库(Q)");
        whBtn.setBackground(new Color(0xD4A017));
        whBtn.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { openWarehouse(); }
        });
        if (trainMode) whBtn.setVisible(false);
        btnRow.add(whBtn);
        JButton pauseBtn = smallBtn("暂停(P)");
        pauseBtn.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { showPauseMenu(); }
        });
        btnRow.add(pauseBtn);
        trainBtn = smallBtn("训练场(T)");
        trainBtn.setBackground(new Color(0xE67E22));
        trainBtn.setVisible(trainMode);
        trainBtn.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { openTraining(); }
        });
        btnRow.add(trainBtn);
        south.add(btnRow);

        handBox = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        handBox.setOpaque(false);
        JScrollPane handScroll = new JScrollPane(handBox);
        handScroll.setOpaque(false);
        handScroll.getViewport().setOpaque(false);
        handScroll.setBorder(null);
        handScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        handScroll.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_NEVER);
        Ui.darkScroll(handScroll);
        handScroll.setPreferredSize(new Dimension(100, 112));
        south.add(handScroll);
        base.add(south, BorderLayout.SOUTH);

        add(base, JLayeredPane.DEFAULT_LAYER);
        fx.setOpaque(false);
        fx.setSnow(game.mode == 1);
        add(fx, JLayeredPane.PALETTE_LAYER);
    }

    private void drawSnowBg(Graphics g) {
        int w = getWidth(), h = getHeight();
        Graphics2D g2 = (Graphics2D) g;
        // 天空
        java.awt.GradientPaint sky = new java.awt.GradientPaint(0, 0, new Color(0x6FA8CE),
                0, h * 0.58f, new Color(0xD6E8F5));
        g2.setPaint(sky);
        g2.fillRect(0, 0, w, (int) (h * 0.58f));
        // 雪层
        java.awt.GradientPaint ground = new java.awt.GradientPaint(0, h * 0.5f, new Color(0xF4FAFF),
                0, h, new Color(0xC9DEEE));
        g2.setPaint(ground);
        g2.fillRect(0, (int) (h * 0.5f), w, (int) (h * 0.5f));
        // 雪堆起伏
        g2.setColor(new Color(255, 255, 255, 204));
        g2.fillOval((int) (-w * 0.15), (int) (h * 0.47), (int) (w * 0.7), (int) (h * 0.15));
        g2.fillOval((int) (w * 0.4), (int) (h * 0.49), (int) (w * 0.75), (int) (h * 0.14));
    }

    private void drawQin(Graphics g) {
        BufferedImage bg = Assets.image("/assets/qin_bg.jpg");
        if (bg == null) {
            g.setColor(new Color(0x5B4630));
            g.fillRect(0, 0, getWidth(), getHeight());
            return;
        }
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        int w = getWidth(), h = getHeight();
        double src = bg.getWidth() / (double) bg.getHeight();
        double dst = w / (double) h;
        int tw = w, th = h, x = 0, y = 0;
        if (src > dst) { tw = (int) Math.round(h * src); x = (w - tw) / 2; }
        else { th = (int) Math.round(w / src); y = (h - th) / 2; }
        g2.drawImage(bg, x, y, tw, th, null);
        g2.setColor(new Color(0, 0, 0, 40));
        g2.fillRect(0, 0, w, h);
    }

    /** 河流战争：夜里那张河景铺满，解码失败退回深青底 */
    private void drawRiver(Graphics g) {
        BufferedImage bg = Assets.image("/assets/river_field.jpg");
        if (bg == null) {
            g.setColor(new Color(0x0B2430));
            g.fillRect(0, 0, getWidth(), getHeight());
            return;
        }
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        int w = getWidth(), h = getHeight();
        double src = bg.getWidth() / (double) bg.getHeight();
        double dst = w / (double) h;
        int tw = w, th = h, x = 0, y = 0;
        if (src > dst) { tw = (int) Math.round(h * src); x = (w - tw) / 2; }
        else { th = (int) Math.round(w / src); y = (h - th) / 2; }
        g2.drawImage(bg, x, y, tw, th, null);
        g2.setColor(new Color(0, 0, 0, 46));
        g2.fillRect(0, 0, w, h);
    }

    private void drawGrass(Graphics g) {        BufferedImage grass = Assets.image("/assets/grass_bg.jpg");        if (grass == null) {
            g.setColor(new Color(0x4B9040));
            g.fillRect(0, 0, getWidth(), getHeight());
            return;
        }
        Graphics2D g2 = (Graphics2D) g;
        g2.setPaint(new TexturePaint(grass, new Rectangle2D.Float(0, 0, grass.getWidth(), grass.getHeight())));
        g2.fillRect(0, 0, getWidth(), getHeight());
        // 压暗
        g2.setColor(new Color(0, 0, 0, 48));
        g2.fillRect(0, 0, getWidth(), getHeight());
    }

    @Override
    public void doLayout() {
        if (base != null) base.setBounds(0, 0, getWidth(), getHeight());
        fx.setBounds(0, 0, getWidth(), getHeight());
        beat.setBounds(0, 0, getWidth(), getHeight());
        super.doLayout();
    }

    // ===== 渲染 =====
    public void render() {
        if (webSkin) { renderWebPlayers(); renderHand(); return; }
        renderPlayers();
        renderHand();
    }

    /**
     * 座位头像（和安卓同一套口径）：
     * 自选了表情 → 底色方块 + 表情；没有表情（AI / 大秦单位）→ enemy_avatar 头像图。
     */
    /** base64(64×64 png) → 图片，失败返回 null */
    static BufferedImage decodeB64(String b64) {
        if (b64 == null || b64.isEmpty()) return null;
        try {
            byte[] raw = java.util.Base64.getDecoder().decode(b64);
            return javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(raw));
        } catch (Throwable e) {
            return null;
        }
    }

    /** 圆形头像（相册照片统一走这里） */
    static JComponent roundAvatar(final BufferedImage pic, final Color ring) {
        JComponent av = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                        java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                int d = Math.min(getWidth(), getHeight()) - 2;
                int x = (getWidth() - d) / 2, y = (getHeight() - d) / 2;
                g2.setClip(new java.awt.geom.Ellipse2D.Float(x, y, d, d));
                g2.drawImage(pic, x, y, d, d, null);
                g2.setClip(null);
                g2.setColor(ring);
                g2.setStroke(new BasicStroke(1.6f));
                g2.drawOval(x, y, d, d);
                g2.dispose();
            }
        };
        av.setOpaque(false);
        av.setPreferredSize(new Dimension(34, 34));
        av.setMaximumSize(new Dimension(34, 34));
        av.setMinimumSize(new Dimension(34, 34));
        av.setAlignmentX(CENTER_ALIGNMENT);
        return av;
    }

    private JComponent avatarView(final Player p) {
        // 联机：手机/电脑那边传过来的相册照片（avatarImg base64），画成圆头像
        if (p.isRemote && net != null && p.netSlot >= 0) {
            final BufferedImage remote = decodeB64(net.avatarImgOf(p.netSlot));
            if (remote != null) return roundAvatar(remote, new Color(0x8FC8FF));
        }
        // 自己 + 选了相册照片 → 直接画圆头像（和安卓口径一致，AI 仍用原版头像图）
        if (!p.isAI && !p.isRemote) {
            final BufferedImage mine = Store.avatarImage();
            if (mine != null) {
                JComponent av = new JComponent() {
                    @Override protected void paintComponent(Graphics g) {
                        Graphics2D g2 = (Graphics2D) g.create();
                        g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                                java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                        int d = Math.min(getWidth(), getHeight()) - 2;
                        int x = (getWidth() - d) / 2, y = (getHeight() - d) / 2;
                        g2.setClip(new java.awt.geom.Ellipse2D.Float(x, y, d, d));
                        g2.drawImage(mine, x, y, d, d, null);
                        g2.setClip(null);
                        g2.setColor(new Color(0x8FC8FF));
                        g2.setStroke(new BasicStroke(1.6f));
                        g2.drawOval(x, y, d, d);
                        g2.dispose();
                    }
                };
                av.setOpaque(false);
                av.setPreferredSize(new Dimension(34, 34));
                av.setMaximumSize(new Dimension(34, 34));
                av.setMinimumSize(new Dimension(34, 34));
                av.setAlignmentX(CENTER_ALIGNMENT);
                return av;
            }
        }
        final boolean hasEmoji = p.avatarEmoji != null && !p.avatarEmoji.isEmpty();
        final BufferedImage img = hasEmoji ? null : aiAvatarImage(p);
        if (img == null) {
            // 自绘头像块：底色 + 白脸（不依赖 emoji 字体，任何机器都不会出现豆腐块）
            final Color base = new Color(p.avatarColor);
            JComponent av = new JComponent() {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                            java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                    int w = getWidth(), h = getHeight();
                    int d = Math.min(w, h) - 2;
                    int x = (w - d) / 2, y = (h - d) / 2;
                    g2.setColor(base);
                    g2.fillRoundRect(x, y, d, d, 9, 9);
                    g2.setColor(new Color(255, 255, 255, 60));
                    g2.setStroke(new BasicStroke(1f));
                    g2.drawRoundRect(x, y, d, d, 9, 9);
                    g2.setColor(new Color(0xFF, 0xFF, 0xFF, 225));
                    int ex = d / 5;
                    int ey = d / 3;
                    g2.fillOval(x + d / 2 - ex - d / 8, y + ey, Math.max(3, d / 8), Math.max(3, d / 8));
                    g2.fillOval(x + d / 2 + d / 8, y + ey, Math.max(3, d / 8), Math.max(3, d / 8));
                    g2.setStroke(new BasicStroke(Math.max(1.4f, d / 18f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.drawArc(x + d / 5, y + d / 2 - d / 12, d - d * 2 / 5, d / 3, 200, 140);
                    g2.dispose();
                }
            };
            av.setOpaque(false);
            av.setPreferredSize(new Dimension(34, 34));
            av.setMaximumSize(new Dimension(34, 34));
            av.setMinimumSize(new Dimension(34, 34));
            av.setAlignmentX(CENTER_ALIGNMENT);
            return av;
        }
        JComponent av = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                        java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                double sc = Math.min(getWidth() / (double) img.getWidth(),
                        getHeight() / (double) img.getHeight());
                int dw = (int) Math.round(img.getWidth() * sc);
                int dh = (int) Math.round(img.getHeight() * sc);
                g2.drawImage(img, (getWidth() - dw) / 2, (getHeight() - dh) / 2, dw, dh, null);
                g2.dispose();
            }
        };
        av.setOpaque(false);
        av.setPreferredSize(new Dimension(32, 32));
        av.setMaximumSize(new Dimension(32, 32));
        av.setMinimumSize(new Dimension(32, 32));
        av.setAlignmentX(CENTER_ALIGNMENT);
        return av;
    }

    private void renderPlayers() {
        playersBox.removeAll();
        for (Player p : game.players) {
            JPanel panel = new JPanel();
            panel.setOpaque(false);
            panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));

            // 轮到谁出牌，就给他的头像外面套一个圆角橙框（和手机版口径一致）
            final boolean isTurn = !game.gameOver && !p.dead && p == game.current();
            JComponent avComp = avatarView(p);
            JComponent avBox = new JComponent() {
                @Override protected void paintComponent(Graphics g) {
                    if (!isTurn) return;
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                            java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                    int w = getWidth(), h = getHeight();
                    g2.setColor(new Color(0xFF, 0xB0, 0x38, 0x22));
                    g2.fillRoundRect(1, 1, w - 2, h - 2, 9, 9);
                    g2.setColor(new Color(0xFFB038));
                    g2.setStroke(new BasicStroke(2f));
                    g2.drawRoundRect(2, 2, w - 5, h - 5, 8, 8);
                    g2.dispose();
                }
            };
            avBox.setLayout(null);
            avBox.setOpaque(false);
            Dimension avD = avComp.getPreferredSize();
            int ax = Math.max(0, (46 - avD.width) / 2), ay = Math.max(0, (46 - avD.height) / 2);
            avComp.setBounds(ax, ay, avD.width, avD.height);
            avBox.add(avComp);
            avBox.setPreferredSize(new Dimension(46, 46));
            avBox.setMaximumSize(new Dimension(46, 46));
            avBox.setMinimumSize(new Dimension(46, 46));
            avBox.setAlignmentX(CENTER_ALIGNMENT);
            panel.add(avBox);

            JLabel nm = new JLabel(p.name);
            nm.setForeground(Color.WHITE);
            nm.setFont(nm.getFont().deriveFont(12f));
            nm.setAlignmentX(CENTER_ALIGNMENT);
            panel.add(nm);

            // 血条：自己蓝 / 队友绿 / 敌人红（自绘，别用系统蓝条）
            final Player meRef = game.players.isEmpty() ? null : game.players.get(0);
            final Color hpColor;
            if (p == meRef) hpColor = new Color(0x3F, 0xA9, 0xF5);
            else if (p.team != null && meRef != null && meRef.team != null && p.team.equals(meRef.team))
                hpColor = new Color(0x2E, 0xCC, 0x71);
            else hpColor = new Color(0xE9, 0x45, 0x60);
            final int hpNow = Math.max(0, p.hp), hpMax = Math.max(1, p.maxHp);
            JComponent bar = new JComponent() {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                            java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                    int w = getWidth(), h = getHeight();
                    g2.setColor(p.dead ? new Color(0x2A, 0x2A, 0x36) : new Color(0x1B, 0x1C, 0x2B));
                    g2.fillRoundRect(0, 0, w, h, h, h);
                    float ratio = Math.max(0f, Math.min(1f, hpNow / (float) hpMax));
                    int bw = (int) Math.round((w - 2) * ratio);
                    if (bw > 0) {
                        g2.setColor(p.dead ? new Color(0x44, 0x44, 0x52) : hpColor);
                        g2.fillRoundRect(1, 1, Math.max(2, bw), h - 2, h - 2, h - 2);
                        g2.setColor(new Color(255, 255, 255, 46));
                        g2.fillRoundRect(1, 1, Math.max(2, bw), Math.max(1, (h - 2) / 2), h - 2, h - 2);
                    }
                    g2.setColor(new Color(255, 255, 255, 26));
                    g2.drawRoundRect(0, 0, w - 1, h - 1, h, h);
                    g2.dispose();
                }
            };
            bar.setPreferredSize(new Dimension(72, 9));
            bar.setMaximumSize(new Dimension(72, 9));
            bar.setMinimumSize(new Dimension(72, 9));
            bar.setAlignmentX(CENTER_ALIGNMENT);
            panel.add(bar);

            JLabel hp = new JLabel(Math.max(0, p.hp) + "/" + p.maxHp);
            hp.setForeground(hpColor);
            hp.setFont(hp.getFont().deriveFont(10f));
            hp.setAlignmentX(CENTER_ALIGNMENT);
            panel.add(hp);

            if (p.controlled) addTag(panel, (p.coldControl ? "冻手" : "被控") + (p.ctrlStacks > 0 ? p.ctrlStacks + "回合" : ""), new Color(0xE94560));
            if (p.deathsave) addTag(panel, "复活", new Color(0x27AE60));
            if (p.bonusDmg > 0) addTag(panel, "伤害+" + p.bonusDmg, new Color(0xF1C40F));
            if (p.virus > 0) addTag(panel, "病毒", new Color(0x8E44AD));
            if (p.dot > 0) addTag(panel, "红笔" + p.dot, new Color(0xE67E22));
            if (p.reflectAllMagic > 0) addTag(panel, "屁" + p.reflectAllMagic, new Color(0x9B59B6));
            if (p.dodgeCount > 0) addTag(panel, "闪避", new Color(0x3498DB));
            if (p.roundInvincible) addTag(panel, "无敌", new Color(0x1ABC9C));
            if (p.headphoneMagic > 0) addTag(panel, "耳机魔免" + p.headphoneMagic, new Color(0x2980B9));
            if (p.maskMagic > 0) addTag(panel, "口罩防魔" + p.maskMagic, new Color(0x16A085));
            if (game.mode == 1) {
                if (p.snowmanLeft > 0) addTag(panel, "雪人" + p.snowmanLeft, new Color(0x5DADE2));
                if (p.coldGuardLeft > 0) addTag(panel, "保暖" + p.coldGuardLeft, new Color(0xF39C12));
            }
            for (CardDef eq : p.equips) {
                if ("qishui".equals(eq.id)) continue;
                if ("wuzhongqiqi".equals(eq.id)) continue; // 五中战旗只显示"复活"
                addTag(panel, eq.name, new Color(0x2ECC71));
            }
            panel.putClientProperty("player", p);
            playersBox.add(panel);
        }
        playersBox.revalidate();
        playersBox.repaint();
    }

    private void addTag(JPanel panel, String text, Color color) {
        JLabel t = new JLabel(text);
        t.setOpaque(true);
        t.setBackground(color);
        t.setForeground(Color.WHITE);
        t.setFont(t.getFont().deriveFont(10f));
        t.setAlignmentX(CENTER_ALIGNMENT);
        panel.add(t);
    }

    /** 局内牌大小（70%~130%），设置里可调 */
    static int cardScale() {
        try { return Math.max(70, Math.min(130, Integer.parseInt(Store.pref("wz_card_scale", "100")))); }
        catch (Exception e) { return 100; }
    }

    /** 战场牌大小独立调节（70%~130%），与手牌分开 */
    static int battleScale() {
        try { return Math.max(70, Math.min(130, Integer.parseInt(Store.pref("wz_battle_scale", "100")))); }
        catch (Exception e) { return 100; }
    }

    private void renderHand() {
        handBox.removeAll();
        final Player me = game.players.get(0);
        if (kbSelectedHand >= me.hand.size()) kbSelectedHand = me.hand.size() - 1;
        boolean defenseMode = defenseCb != null;
        boolean meAlive = !me.dead && me.hp > 0;
        boolean myTurn = meAlive && !defenseMode && game.turnIdx == 0 && !game.busy && !game.gameOver;
        boolean kbOn = "true".equals(Store.pref("wz_keyboard", "false"));

        for (int i = 0; i < me.hand.size(); i++) {
            final CardDef card = me.hand.get(i);
            final int idx = i;
            boolean canDef = false;
            if (defenseMode && meAlive && !engine.isFrozenCard(me, card) && !me.fresh.contains(card)) {
                boolean isCopyDrive = false;
                for (Skill cs : card.skills) if (cs.copySkill > 0) isCopyDrive = true;
                if (isCopyDrive) canDef = true;
                else for (Skill s : card.skills)
                    if (canPlayerUse(s, defenseAtkSkill, defenseAtkEle, defenseIsControl)) { canDef = true; break; }
            }
            final boolean enabled = myTurn || canDef;
            final boolean defCard = canDef;

            JPanel cell = new JPanel(null);
            cell.setOpaque(false);
            int cw = webSkin ? 100 : 64, chh = webSkin ? 142 : 104;
            if (!webSkin) {
                float cs = cardScale() / 100f;
                cw = Math.round(cw * cs); chh = Math.round(chh * cs);
            }
            cell.setPreferredSize(new Dimension(cw, chh));
            int iw = webSkin ? 104 : Math.round(72 * cardScale() / 100f);
            int ih = webSkin ? 138 : Math.round(92 * cardScale() / 100f);
            ImageIcon ic = Assets.cardIcon(card.id, iw, ih);
            int ix = webSkin ? 6 : 3, iy = webSkin ? 3 : 6;
            int iwB = webSkin ? 88 : Math.round(58 * cardScale() / 100f);
            int ihB = webSkin ? 130 : Math.round(84 * cardScale() / 100f);
            JLabel iv = new JLabel(ic);
            iv.setBounds(ix, iy, iwB, ihB);
            if (!enabled) iv.setEnabled(false);
            cell.add(iv);
            if (ic == null) {
                // 没牌面图的牌（实验室新起的名字、还没贴图）：至少把名字写在牌位上，别空一格
                JLabel nm = new JLabel("<html><div style='text-align:center;width:" + (iwB - 4) + "px'>"
                        + (card.name == null ? "" : card.name) + "</div></html>");
                nm.setForeground(new Color(0xE6, 0xED, 0xF6));
                nm.setFont(nm.getFont().deriveFont(webSkin ? 10f : 8f));
                nm.setHorizontalAlignment(JLabel.CENTER);
                nm.setBounds(ix, iy + ihB / 3, iwB, ihB / 2);
                cell.add(nm);
            }

            if (game.mode == 1 && (engine.isFrozenCard(me, card) || me.fresh.contains(card))) {
                JLabel snow = new JLabel("❄");
                snow.setForeground(Color.WHITE);
                snow.setBounds(40, 4, 22, 22);
                cell.add(snow);
            }
            if ("xueqiu".equals(card.id) && card.snowCount > 1) {
                JLabel cnt = new JLabel("×" + card.snowCount);
                cnt.setForeground(new Color(0x7FE0FF));
                cnt.setBounds(38, 4, 24, 18);
                cell.add(cnt);
            }
            if (card.copyRemain >= 0) {
                JLabel cpy = new JLabel("剩" + card.copyRemain);
                cpy.setForeground(new Color(0xFFD60A));
                cpy.setBounds(34, 4, 28, 16);
                cell.add(cpy);
            }
            if (kbOn && i < 9) {
                JLabel num = new JLabel(String.valueOf(i + 1));
                num.setOpaque(true);
                num.setBackground(new Color(0xE94560));
                num.setForeground(Color.WHITE);
                num.setHorizontalAlignment(JLabel.CENTER);
                num.setBounds(5, 8, 18, 18);
                cell.add(num);
            }
            if (kbOn && i == kbSelectedHand) {
                cell.setBorder(javax.swing.BorderFactory.createLineBorder(new Color(0xFFD60A), 3));
            }
            cell.addMouseListener(new java.awt.event.MouseAdapter() {
                public void mouseClicked(java.awt.event.MouseEvent e) {
                    if (defCard) onDefenseClick(idx);
                    else if (enabled) onHandClick(idx);
                }
            });
            handBox.add(cell);
        }
        handBox.revalidate();
        handBox.repaint();
    }

    // ===== 手牌交互 =====
    private void onHandClick(final int idx) {
        final Player me = game.players.get(0);
        if (game.gameOver || me.dead || me.hp <= 0) { Ui.toast(this, "你已经出局了"); return; }
        final CardDef card = me.hand.get(idx);
        if (game.mode == 1 && "chanche".equals(card.id)) { engine.slidePlay(me, idx); return; }
        if (game.mode == 1 && engine.isFrozenCard(me, card)) { Ui.toast(this, "这张【" + card.name + "】被冻住了，这回合出不了"); return; }
        if (game.mode == 1 && me.fresh.contains(card)) { Ui.toast(this, "这张【" + card.name + "】刚发到手还冻着，下回合才能用"); return; }
        if (game.mode == 1 && me.snowmanLeft > 0) {
            if (card.hasAttack()) { Ui.toast(this, "你现在是雪人，不能攻击"); return; }
        }
        List<Skill> skills = new ArrayList<Skill>();
        for (Skill s : card.skills) if (!"def".equals(s.type) && GameEngine.skillUsable(me, s) && !engine.snowEquipBlockedSkill(s)) skills.add(s);
        if (skills.isEmpty()) {
            Ui.toast(this, onlyClearControl(card) ? "冰吨吨的化解控制只能在你被控时动出来" : "防御牌只能在被打时出");
            return;
        }
        if (game.mode == 1 && "xueqiu".equals(card.id)) { engine.throwSnowball(idx); return; }
        if (game.mode == 1 && engine.isSnowToolCard(card)) {
            String[] items = {"装备在战场（扫雪保暖）", "当攻击牌打出", "捏成雪球（放进手牌）"};
            int w = Ui.listDialog(this, card.name, items, true);
            if (w == 0) { engine.equipOnField(me, idx); return; }
            if (w == 2) { engine.makeSnowball(me, idx); return; }
            if (w == 1) playSelected(idx);
            return;
        }
        if (game.mode == 1) {
            String[] items = {"出牌", "捏成雪球（放进手牌）"};
            int w = Ui.listDialog(this, card.name, items, true);
            if (w == 1) { engine.makeSnowball(me, idx); return; }
            if (w == 0) playSelected(idx);
            return;
        }
        // 河流战争：钓竿尺系列不偷牌，改成钓鱼摸牌——先把新效果说清楚再出
        if (game.mode == 6 && engine.isRiverFishingRod(card)) {
            int fsi = 0;
            for (int k = 0; k < card.skills.length; k++) {
                if (!"def".equals(card.skills[k].type)) { fsi = k; break; }
            }
            String opt = "diaopingchi".equals(card.id)
                    ? "甩进河里钓鱼：摸 3 张牌（自己被控一回合）"
                    : "甩进河里钓鱼：摸 1 张牌";
            int w = Ui.listDialog(this, card.name + "（河流战争）", new String[]{opt}, true);
            if (w == 0) engine.doPlayerPlay(idx, fsi);
            return;
        }
        // 河流战争：鲸博鱼「骑鱼过河」、哭泣的鲸鱼「掉水撞人」、韩家1.2屁「飞岛」和原技能并列
        if (game.mode == 6 && ("jingboyu".equals(card.id) || "kuqidejingyu".equals(card.id)
                || "hanjia12pi".equals(card.id))) {
            List<String> texts = new ArrayList<String>();
            List<Integer> sis = new ArrayList<Integer>();
            if ("jingboyu".equals(card.id)) {
                texts.add("骑着过河：自选一个人游到他岛上（这一回合出不了牌，之后打他不掉水）");
                sis.add(GameEngine.RIVER_RIDE);
            } else if ("hanjia12pi".equals(card.id)) {
                texts.add("飞到别人岛上：自选一个人飞过去，自己摔 2 血（之后打他不掉水）");
                sis.add(GameEngine.RIVER_FLY);
            } else {
                texts.add("掉水里撞人：自己 -2 血、被控一回合，随机撞一个人 2 点真伤");
                sis.add(GameEngine.RIVER_CRY);
            }
            for (int k = 0; k < card.skills.length; k++) {
                Skill sk = card.skills[k];
                if ("def".equals(sk.type)) continue;
                if (!GameEngine.skillUsable(me, sk) || engine.snowEquipBlockedSkill(sk)) continue;
                texts.add(sk.text);
                sis.add(k);
            }
            int w = Ui.listDialog(this, card.name, texts.toArray(new String[0]), true);
            if (w >= 0) engine.doPlayerPlay(idx, sis.get(w));
            return;
        }
        // 河流战争：木弓/发射器拆成两个选项——「架在岸边」只装备，另一个直接造成伤害
        if (game.mode == 6 && engine.isRiverLauncherCard(card)) {
            List<String> texts = new ArrayList<String>();
            List<Integer> sis = new ArrayList<Integer>();
            if (!engine.riverLauncher(me)) {
                texts.add("架在河岸边（装备在战场，近战牌顺着它打出去）");
                sis.add(GameEngine.RIVER_MOUNT);
            }
            for (int k = 0; k < card.skills.length; k++) {
                Skill sk = card.skills[k];
                if ("def".equals(sk.type)) continue;
                if (!GameEngine.skillUsable(me, sk) || engine.snowEquipBlockedSkill(sk)) continue;
                texts.add(sk.text);
                sis.add(k);
            }
            int w = Ui.listDialog(this, card.name, texts.toArray(new String[0]), true);
            if (w >= 0) engine.doPlayerPlay(idx, sis.get(w));
            return;
        }
        playSelected(idx);
    }

    /** 这张牌除了防御以外只有「化解控制」一个技能（冰吨吨） */
    private boolean onlyClearControl(CardDef card) {
        if (card == null) return false;
        boolean has = false;
        for (Skill s : card.skills) {
            if ("def".equals(s.type)) continue;
            if (!s.clearControl) return false;
            has = true;
        }
        return has;
    }

    private void playSelected(final int idx) {
        final Player me = game.players.get(0);
        final CardDef card = me.hand.get(idx);
        // 团刊是变卖物，无技能：不能主动出，只能留在手里带出卖钱
        if ("tuankan".equals(card.id)) {
            Ui.toast(this, "团刊是变卖物，打不出去——留在手里，赢了能带出去卖100五中币");
            return;
        }
        if (game.mode == 1 && engine.isColdDead(card)) {
            me.hand.remove(idx);
            engine.coldDeadPlay(me, card);
            return;
        }
        List<Skill> skills = new ArrayList<Skill>();
        for (Skill s : card.skills) if (!"def".equals(s.type) && GameEngine.skillUsable(me, s) && !engine.snowEquipBlockedSkill(s)) skills.add(s);
        if (skills.isEmpty()) {
            Ui.toast(this, onlyClearControl(card) ? "冰吨吨的化解控制只能在你被控时动出来" : "防御牌只能在被打时出");
            return;
        }
        if (skills.size() <= 1) {
            int si = java.util.Arrays.asList(card.skills).indexOf(skills.get(0));
            engine.doPlayerPlay(idx, si);
            return;
        }
        String[] names = new String[skills.size()];
        for (int i = 0; i < skills.size(); i++) names[i] = skills.get(i).text;
        int w = Ui.listDialog(this, "选择技能", names, true);
        if (w < 0) return;
        Skill sk = null;
        int which = w;
        for (Skill s : card.skills) if (!"def".equals(s.type)) {
            if (which == 0) { sk = s; break; }
            which--;
        }
        int si = java.util.Arrays.asList(card.skills).indexOf(sk);
        engine.doPlayerPlay(idx, si);
    }


    /** 自绘日志面板：按宽度自动折行，永远从底部长起，杜绝 JTextArea 首字被裁 */
    static class LogView extends JPanel {
        private final java.util.ArrayList<String> raw = new java.util.ArrayList<String>();
        private final java.util.ArrayList<String> rows = new java.util.ArrayList<String>();
        private int fromBottom = 0;

        LogView() {
            setOpaque(true);
            addComponentListener(new java.awt.event.ComponentAdapter() {
                @Override public void componentResized(java.awt.event.ComponentEvent e) {
                    reflow(); repaint();
                }
            });
            addMouseWheelListener(new java.awt.event.MouseWheelListener() {
                public void mouseWheelMoved(java.awt.event.MouseWheelEvent e) {
                    int lh = Math.max(12, getFontMetrics(getFont()).getHeight());
                    int fit = Math.max(1, (getHeight() - 8) / lh);
                    int max = Math.max(0, rows.size() - fit);
                    fromBottom = Math.max(0, Math.min(max, fromBottom + e.getWheelRotation() * 3));
                    repaint();
                }
            });
        }

        void append(String s) {
            raw.add(s == null ? "" : s);
            if (raw.size() > 400) raw.subList(0, raw.size() - 400).clear();
            reflow();
            fromBottom = 0;
            repaint();
        }

        void clearAll() {
            raw.clear(); rows.clear(); fromBottom = 0; repaint();
        }

        private void reflow() {
            rows.clear();
            java.awt.FontMetrics fm = getFontMetrics(getFont());
            int maxW = Math.max(40, getWidth() - 34);
            for (int k = 0; k < raw.size(); k++) {
                String line = raw.get(k);
                if (line.length() == 0) { rows.add(""); continue; }
                StringBuilder cur = new StringBuilder();
                for (int i = 0; i < line.length(); i++) {
                    char c = line.charAt(i);
                    cur.append(c);
                    if (fm.stringWidth(cur.toString()) > maxW) {
                        // 本行超宽：去掉最后一个字，换行
                        cur.setLength(cur.length() - 1);
                        rows.add(cur.toString());
                        cur = new StringBuilder();
                        cur.append(c);
                    }
                }
                rows.add(cur.toString());
            }
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setColor(getBackground());
            g2.fillRect(0, 0, getWidth(), getHeight());
            g2.setFont(getFont());
            g2.setColor(getForeground());
            java.awt.FontMetrics fm = g2.getFontMetrics();
            int lh = fm.getHeight();
            int fit = Math.max(1, (getHeight() - 8) / lh);
            int end = Math.max(0, rows.size() - fromBottom);
            int start = Math.max(0, end - fit);
            int y = 4 + fm.getAscent();
            for (int i = start; i < end; i++) {
                g2.drawString(rows.get(i), 10, y);
                y += lh;
            }
            g2.dispose();
        }
    }

    // ===== Host：日志/延迟 =====
    public void log(final String msg) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                if (webSkin) {
                    // 网页版 1.5.1：战场下方只显示最新一行
                    webPrompt.setText(msg);
                    return;
                }
                logView.append(msg);
            }
        });
    }

    public void post(final Runnable r, long delayMs) {
        final Timer t = new Timer((int) delayMs, null);
        t.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                if (game.paused) { t.restart(); return; }
                t.stop();
                r.run();
            }
        });
        t.setRepeats(false);
        t.start();
    }

    // ===== Host：战场 =====
    public void showPlay(Player owner, CardDef card, boolean isDef) {
        int bs = battleScale();
        int bw = Math.round(56 * bs / 100f), bh = Math.round(72 * bs / 100f);
        ImageIcon ic = Assets.cardIcon(card.id, bw, bh);
        JLabel l = new JLabel(ic);
        if (webSkin) {
            // 网页版 1.5.1：战场牌带描边，攻击红、防御绿，四周留白
            l.setOpaque(true);
            l.setBackground(Color.BLACK);
            l.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                    javax.swing.BorderFactory.createLineBorder(
                            new Color(isDef ? 0x2ECC71 : 0xE94560), 2),
                    javax.swing.BorderFactory.createEmptyBorder(3, 4, 3, 4)));
        } else {
            l.setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 6, 4, 6));
        }
        battleBox.add(l);
        battleBox.revalidate();
        // 打击特效：牌面从手牌（或出牌者头像）飞到战场落点；防御牌再罩一层护罩
        final boolean defNow = isDef;
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                if (battleBox == null) return;
                Point target;
                Point origin;
                if (owner != null && !owner.isAI && !owner.isRemote) {
                    target = SwingUtilities.convertPoint(handBox, handBox.getWidth() / 2,
                            Math.max(0, handBox.getHeight() / 2), GamePanel.this);
                    origin = handFlyOrigin();
                } else {
                    target = SwingUtilities.convertPoint(battleBox, battleBox.getWidth() / 2,
                            Math.max(0, battleBox.getHeight() / 2), GamePanel.this);
                    Point pc = playerCenter(owner);
                    origin = pc == null ? handFlyOrigin() : pc;
                }
                Rectangle box = new Rectangle(target.x - bw / 2, target.y - bh / 2, bw, bh);
                beat.fly(Assets.card(card.id), origin, box);
                if (defNow) beat.guard(box);
            }
        });
    }

    public void clearBattle() {
        battleBox.removeAll();
        battleBox.revalidate();
    }

    /** 攻击命中反馈：跟随战斗特效总开关（和安卓一致） */
    public void hitImpact(final Player attacker, final Player target, final int dmg) {
        if ("false".equals(Store.pref("wz_fx", "true"))) return;
        if (dmg <= 0) return;
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                Point at = playerCenter(target);
                if (at == null) at = new Point(getWidth() / 2, getHeight() / 3);
                beat.impact(at, new Color(0xFF5252));
            }
        });
    }

    public void floatDamage(final Player target, final int amount) {
        if (amount == 0) return;
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                Point at = playerCenter(target);
                if (at == null) at = new Point(getWidth() / 2, getHeight() / 3);
                if (amount > 0) {
                    beat.impact(at, new Color(0xFF5252));
                    beat.floatText(at, "-" + amount, new Color(0xFF5252), 24f);
                } else {
                    beat.floatText(at, "+" + (-amount), new Color(0x63D68B), 24f);
                }
            }
        });
    }

    /** 玩家（头像条）中心点：飘字/冲击圈都打在头像上，眼睛不用来回找 */
    Point playerCenter(Player p) {
        if (p == null || playersBox == null) return null;
        for (Component c : playersBox.getComponents()) {
            if (c instanceof JComponent && p.equals(((JComponent) c).getClientProperty("player"))) {
                Point pt = SwingUtilities.convertPoint(c, c.getWidth() / 2, c.getHeight() / 2, this);
                return pt;
            }
        }
        return null;
    }

    /** 手牌条的出牌点：飞牌的起点 */
    Point handFlyOrigin() {
        if (handBox == null) return new Point(getWidth() / 2, getHeight() - 80);
        Point pt = SwingUtilities.convertPoint(handBox, handBox.getWidth() / 2, 10, this);
        return pt;
    }

    public void blowCardsAway(final Player owner, final List<CardDef> cards) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                Point anchor;
                if (owner != null && !owner.isAI && !owner.isRemote) {
                    anchor = handBox.getLocation();
                    anchor.y += handBox.getHeight() / 2;
                    anchor.x += 60;
                } else {
                    for (Component c : playersBox.getComponents()) {
                        if (c instanceof JPanel && owner.equals(((JPanel) c).getClientProperty("player"))) {
                            anchor = c.getLocation();
                            anchor.x += c.getWidth() / 2;
                            anchor.y += c.getHeight() / 2;
                            break;
                        }
                    }
                    anchor = playersBox.getLocation();
                }
                fx.blow(anchor, cards);
            }
        });
    }

    /** 河流战争：牌扔不过河，卡面从战场往下沉进水里 */
    public void cardSunk(Player owner, CardDef card) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                BufferedImage img = Assets.card(card.id);
                if (img == null) return;
                int h = Math.max(72, getHeight() / 7);
                int w = (int) Math.round(h * (img.getWidth() / (double) img.getHeight()));
                SinkView v = new SinkView(img, w, h);
                int x = (getWidth() - w) / 2;
                int y = (int) (getHeight() * 0.30);
                v.setBounds(x, y, w, h + (int) (getHeight() * 0.30));
                add(v, JLayeredPane.MODAL_LAYER);
                moveToFront(v);
                v.play();
            }
        });
    }

    /** 小苏打滑飞：牌先出现在战场，再横向滑出屏幕边缘，边滑边淡 */
    public void slideAway(Player owner, CardDef card) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                BufferedImage img = Assets.card(card.id);
                if (img == null) return;
                int h = Math.max(72, getHeight() / 7);
                int w = (int) Math.round(h * (img.getWidth() / (double) img.getHeight()));
                final SlideView v = new SlideView(img, w, h, Math.random() < 0.5 ? -1 : 1);
                int x = (getWidth() - w) / 2;
                int y = (int) (getHeight() * 0.32);
                v.setBounds(x, y, w, h);
                add(v, JLayeredPane.MODAL_LAYER);
                moveToFront(v);
                v.play();
            }
        });
    }

    /** 滑飞特效：卡面从中间横着飞出屏幕，淡出后自己摘掉 */
    static class SlideView extends JComponent {
        private final BufferedImage img;
        private final int w, h, dir;
        private float p = 0f;

        SlideView(BufferedImage img, int w, int h, int dir) {
            this.img = img; this.w = w; this.h = h; this.dir = dir;
            setOpaque(false);
        }

        void play() {
            final Timer t = new Timer(16, null);
            t.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    p = Math.min(1f, p + 16f / 520f);
                    setLocation(getX() + dir * Math.max(6, (int) (28 * (1 - p) + 6)), getY());
                    repaint();
                    if (p >= 1f || getX() < -w - 50 || getX() > getParent().getWidth() + 50) {
                        t.stop();
                        java.awt.Container parent = getParent();
                        if (parent != null) { parent.remove(SlideView.this); parent.repaint(); }
                    }
                }
            });
            t.start();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                    java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER,
                    Math.max(0f, 1f - p)));
            g2.rotate(dir * 0.12 * p, w / 2.0, h / 2.0);
            g2.drawImage(img, 0, 0, w, h, null);
            g2.dispose();
        }
    }

    /** 下沉特效：卡面一边往下走一边淡出，最后自己从面板上摘掉 */
    static class SinkView extends JComponent {
        private final BufferedImage img;
        private final int w, h;
        private float p = 0f;

        SinkView(BufferedImage img, int w, int h) {
            this.img = img; this.w = w; this.h = h;
            setOpaque(false);
        }

        void play() {
            final Timer t = new Timer(16, null);
            t.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    p = Math.min(1f, p + 16f / 650f);
                    repaint();
                    if (p >= 1f) {
                        t.stop();
                        java.awt.Container parent = getParent();
                        if (parent != null) { parent.remove(SinkView.this); parent.repaint(); }
                    }
                }
            });
            t.start();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                    java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            int travel = Math.max(1, getHeight() - h);
            int y = (int) (p * travel);
            float a = Math.max(0f, 1f - p * 1.05f);
            g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, a));
            // 水下压暗，像沉下去
            g2.drawImage(img, 0, y, w, h, null);
            g2.setColor(new Color(6, 40, 60, (int) (110 * p)));
            g2.fillRect(0, y, w, h);
            // 水花
            if (p < 0.45f) {
                g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER,
                        (0.45f - p) * 2f));
                g2.setColor(new Color(0xBFE9FF));
                g2.setStroke(new java.awt.BasicStroke(2f));
                int rr = (int) (Math.max(w, h) * (0.35f + p));
                g2.drawOval(-rr / 2 + w / 2, y - rr / 3 + h / 2, rr, rr / 2);
            }
            g2.dispose();
        }
    }

    /** 狂轰乱炸开局直接塞指定张数的牌 */
    private void addChaosCards(Player p, String id, int count) {
        CardDef src = CardLibrary.byId(id);
        if (src == null) return;
        for (int i = 0; i < count; i++) {
            p.hand.add(new CardDef(src.id, src.name, src.stars, src.skills));
        }
    }

    // ===== Host：狂轰乱炸进疯狂 =====
    public void onCrazy() {
        sfx.play("crazy_sfx", 1f);
        // 背景音乐切成狂轰乱炸专属 BGM（和安卓一致，音乐关着就不切）
        if (!"off".equals(Store.pref("wz_music", "on"))) sfx.startBgm("chaos_bgm");
    }

    // ===== Host：广播控制器控人，切《运动员进行曲》；全解控再切回来 =====
    private boolean marchOn;
    @Override
    public void bgmMarch(final boolean on) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                if (on) {
                    if (marchOn) return;
                    marchOn = true;
                    sfx.stopBgm();
                    sfx.startBgm("yundongyuanjinxingqu");
                } else {
                    if (!marchOn) return;
                    marchOn = false;
                    sfx.stopBgm();
                    if (!"off".equals(Store.pref("wz_music", "on")))
                        sfx.startBgm(game.mode == 6 ? "river_bgm" : "bgm");
                }
            }
        });
    }

    // ===== Host：音效 =====
    public void sfx(String type) {        if ("hit".equals(type)) sfx.play(Math.random() < 0.5 ? "hit1" : "hit2", 1f);
        else if ("defend".equals(type)) sfx.play("defend_sfx", 0.8f);
        else if ("kill".equals(type)) {
            killIdx = (killIdx % 5) + 1;
            sfx.play("kill" + killIdx, 1f);
        } else if ("win".equals(type)) sfx.play("win", 1f);
        else if ("start".equals(type)) sfx.play("start_sfx", 1f);
        else if ("dolphin".equals(type)) sfx.play("dolphin_sfx", 0.95f);
        else if ("spade".equals(type)) sfx.play("spade_sfx", 1f);
        else if ("chanche_red".equals(type)) sfx.play("chanche_red_sfx", 1f);
        else if ("win_hw_fail".equals(type)) sfx.play("win_hw_fail", 1f);
        else if ("drive_fail".equals(type)) sfx.play("drive_fail", 1f);
        else if ("drive_play".equals(type)) sfx.play("drive_play", 1f);
        else if ("dianwaimai_ok".equals(type)) sfx.play("dianwaimai_ok", 1f);
    }

    // ===== Host：目标选择 =====
    public void pickTarget(final GameEngine.TargetCallback cb) {
        final java.util.List<Player> others = new java.util.ArrayList<Player>();
        Player me = game.players.get(0);
        for (Player o : game.aliveOthers(me))
            if (engine == null || engine.validTargetFor(me, o)) others.add(o);
        if (others.isEmpty()) { cb.canceled(); return; }
        if (others.size() == 1) { cb.picked(others.get(0)); return; }   // 只剩一个能打的，直接打
        showTargetPicker(others, cb);
    }

    /** 仿 1.5.1 的选目标浮层（挂在玻璃窗上，盖住整局界面） */
    private void showTargetPicker(final java.util.List<Player> others, final GameEngine.TargetCallback cb) {
        javax.swing.JRootPane rp = javax.swing.SwingUtilities.getRootPane(this);
        if (rp == null) {
            String[] names = new String[others.size()];
            for (int i = 0; i < others.size(); i++)
                names[i] = others.get(i).name + " " + others.get(i).hp + "/" + others.get(i).maxHp;
            int w = Ui.listDialog(this, "选择目标", names, true);
            if (w < 0) cb.canceled(); else cb.picked(others.get(w));
            return;
        }
        closeTargetPicker();
        TargetPickerOverlay ov = new TargetPickerOverlay(others, new TargetPickerOverlay.Pick() {
            public void onPick(Player p) { closeTargetPicker(); cb.picked(p); }
            public void onCancel() { closeTargetPicker(); cb.canceled(); }
        });
        targetOverlay = ov;
        rp.setGlassPane(ov);
        ov.setVisible(true);
        ov.requestFocusInWindow();
    }

    private TargetPickerOverlay targetOverlay;

    private void closeTargetPicker() {
        if (targetOverlay == null) return;
        targetOverlay.setVisible(false);
        javax.swing.JRootPane rp = javax.swing.SwingUtilities.getRootPane(this);
        if (rp != null) rp.setGlassPane(new javax.swing.JPanel());
        targetOverlay = null;
    }

    // ===== Host：防御 =====
    public void askDefense(final Player attacker, final CardDef atkCard, final Skill atkSkill,
                          int dmg, final GameEngine.DefenseCallback cb) {
        String atkEle = atkSkill.ele == null ? "phys" : atkSkill.ele;
        // 狂轰乱炸·彻底疯狂：全员不能防御，直接吃伤害
        if (game.mode == 4 && game.crazy) { cb.chosen(null, null); return; }
        defenseCb = cb;
        defenseAtkSkill = atkSkill;
        defenseAtkEle = atkEle;
        defenseDmg = dmg;
        defenseIsControl = "control".equals(atkSkill.type);
        String title = defenseIsControl
                ? attacker.name + "控你！点高亮打飞/炸飞/扇飞闪避，或点\"不防\""
                : atkSkill != null && atkSkill.killMagic
                ? attacker.name + "放出【" + atkCard.name + "】！挡不住就被听死，点高亮防御牌，或点\"不防\""
                : attacker.name + "打你！伤害" + dmg + "（" + ("magic".equals(atkEle) ? "魔法" : "物理") + "）点高亮防御牌，或点\"不防\"";
        log(title);
        passBtn.setText("不防(ESC)");
        render();
    }

    private void onDefenseClick(int idx) {
        if (defenseCb == null) return;
        Player me = game.players.get(0);
        if (me.dead || me.hp <= 0) return;
        CardDef card = me.hand.get(idx);
        if (game.mode == 1 && engine.isFrozenCard(me, card)) { Ui.toast(this, "这张牌被冻住了，不能拿来防御"); return; }
        if (game.mode == 1 && me.fresh.contains(card)) { Ui.toast(this, "这张回血牌刚发到手还冻着，不能拿来防御"); return; }
        if (game.mode == 1 && me.snowmanLeft > 0) { Ui.toast(this, "你是雪人，不能防御"); return; }
        boolean isCopyDrive = false;
        for (Skill s : card.skills) if (s.copySkill > 0) { isCopyDrive = true; break; }
        if (isCopyDrive) {
            boolean started = engine.humanCopyDefense(idx);
            if (!started) { Ui.toast(this, "别人手里没有可复制的防御牌"); return; }
            defenseCb = null;
            return;
        }
        Skill chosen = null;
        for (Skill s : card.skills) if (canPlayerUse(s, defenseAtkSkill, defenseAtkEle, defenseIsControl)) { chosen = s; break; }
        if (chosen == null) { Ui.toast(this, "这张牌不能防"); return; }
        GameEngine.DefenseCallback cb = defenseCb;
        defenseCb = null;
        me.hand.remove(idx);
        passBtn.setText("不出(ESC)");
        render();
        cb.chosen(card, chosen);
    }

    private void chooseNoDefense() {
        if (defenseCb == null) return;
        GameEngine.DefenseCallback cb = defenseCb;
        defenseCb = null;
        passBtn.setText("不出(ESC)");
        render();
        cb.chosen(null, null);
    }

    private boolean canPlayerUse(Skill s, Skill atk, String atkEle, boolean isControl) {
        // 装备牌（静音耳机、口罩、疫苗…）：主动能装备，被打时也能直接打出来防这一下
        if ("equip".equals(s.type)) {
            if (isControl) return false;
            if ("headphoneMagic".equals(s.eq) || "immuno_magic".equals(s.eq) || "maskMagic".equals(s.eq)) {
                return "magic".equals(atkEle);
            }
            if ("kouzhaoArmor".equals(s.eq)) return true;
            return false;
        }
        if (!"def".equals(s.type)) return false;
        if (s.lethalOnly) return !isControl && defenseDmg >= game.players.get(0).hp; // 五中战旗：只在会致死时才能出
        if (s.wolfExecute) return !isControl && defenseDmg >= 3; // 暴起的狼：只在对方伤害≥3 时才能被动放出
        if (s.controlAttackerOnDef) return !isControl && "magic".equals(atkEle); // 禁止抽音：只在对方是魔法伤害时点亮
        if ("special_vaccine".equals(s.defMode)) return "magic".equals(atkEle);
        if ("dodge".equals(s.defMode)) {
            if ("control".equals(s.eleBlock)) return isControl;
            return !atk.trueDmg;
        }
        if (s.dismantle || s.transferAll || s.shieldBy) return true;
        if (isControl) return false;
        // 跑操音乐：魔法伤害，任何防御牌都能挡下这一下（防住就不被听死）
        if (atk != null && atk.killMagic) return true;
        if (s.destroyOnDef && !s.reflectPhys) return true;
        if (s.reflectPhys) return true;
        if (s.eleBlock != null) return s.eleBlock.equals(atkEle);
        if (s.defOnly != null) return s.defOnly.equals(atkEle);
        if (s.dmg > 0) return "phys".equals(atkEle);
        return true;
    }

    // ===== Host：复制 =====
    public void askCopy(final CardDef src, final List<GameEngine.CopyChoice> choices, int remaining,
                        final GameEngine.CopyCallback cb) {
        String[] names = new String[choices.size()];
        for (int i = 0; i < choices.size(); i++) {
            GameEngine.CopyChoice ch = choices.get(i);
            names[i] = ch.owner.name + "·" + ch.card.name + "：" + ch.skill.text;
        }
        String title = (src == null || src.name == null ? "复制" : src.name + " · 复制") + "（剩" + remaining + "次）";
        int w = Ui.listDialog(this, title, names, true);
        if (w < 0) cb.canceled(); else cb.chosen(choices.get(w));
    }

    // ===== Host：结束 =====
    public void onGameOver(final boolean win, Player winner) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                if (win) sfx("win");
                sfx.stopBgm();
                String extra = "";
                if (!trainMode) {
                    if (win) {
                        int base = Store.winReward(game.players.size());
                        int reward = game.mode == 0 ? base : base * 2;
                        Store.addCoins(reward);
                        Player me = game.players.get(0);
                        List<String> skip = new ArrayList<String>(fromWarehouse);
                        int brought = 0;
                        for (CardDef cd : noWare ? new ArrayList<CardDef>() : me.hand) {
                            if (cd == null || cd.virtual) continue;
                            int hit = skip.indexOf(cd.id);
                            if (hit >= 0) { skip.remove(hit); continue; }
                            Store.addCard(cd, game.mode == 5);
                            brought++;
                        }
                        boolean qinWh = game.mode == 5;
                        extra = "\n+" + reward + " 五中币" + (game.mode == 0 ? "" : "（玩法模式双倍）")
                                + "\n带回" + (qinWh ? "大秦" : "") + "仓库 " + brought + " 张牌"
                                + (fromWarehouse.size() > 0 ? "（取出的 " + fromWarehouse.size() + " 张不回仓库）" : "");
                    } else {
                        extra = "\n本局没有获得五中币，手牌丢失";
                    }
                } else {
                    extra = "\n（训练场：不发五中币，不带牌）";
                }
                // 对局奖励：训练场以外，不管输赢都攒 1 次抽卡（出局时已经发过就不再发）
                if (!trainMode) {
                    boolean fresh = grantDrawRewardOnce();
                    extra = extra + (fresh
                            ? "\n对局奖励：+1 次抽卡（现有 " + Store.drawChances() + " 次）"
                            : "\n对局奖励：出局时已发放（现有 " + Store.drawChances() + " 次）");
                }
                // 段位结算（玩法模式双倍、简单档减半、含新手期与掉段保护）
                String rankLine = "";
                if (!trainMode) {
                    try {
                        int aiLv = parseInt(Store.pref("wz_ai_level", "1"));
                        Rank.Result rk = Rank.settle(win, win ? 1 : 0, game.players.size(), game.mode, aiLv);
                        rankLine = "\n段位 " + (rk.tierAfter > rk.tierBefore
                                ? Rank.TIERS[rk.tierBefore] + " → " + Rank.TIERS[rk.tierAfter]
                                : Rank.TIERS[rk.tierAfter])
                                + "（" + (rk.delta > 0 ? "+" + rk.delta : (rk.delta == 0 ? "±0" : String.valueOf(rk.delta)))
                                + " 分，当前 " + rk.after + " 分）";
                        if (rk.protectedLoss) rankLine += rk.newcomer ? "\n（新手期，本局不扣分）" : "\n（掉段保护，本局不扣分）";
                        if (rk.tierAfter > rk.tierBefore) rankLine += "\n（升段！掉段保护已刷新）";
                        // 升段弹层（和安卓同一套动画），关闭后再出结算框
                        if (rk.tierAfter > rk.tierBefore) {
                            try { new RankUpOverlay(Rank.TIERS[rk.tierAfter]).showModal(); } catch (Throwable ignored) { }
                        }
                        rankLine += "\n距下一段还差 " + Rank.toNext(rk.after) + " 分";
                    } catch (Throwable ignored) { }
                    // 生涯数据：总对局/胜场/冠军/最近战绩
                    try {
                        Stats.record(modeName(game.mode), game.players.size(), win, win ? 1 : 0);
                    } catch (Throwable ignored) { }
                }
                String cause = win ? "" : deathCause();
                Ui.message(GamePanel.this, win ? "胜利！" : "失败...",
                        (win ? "你是最后的赢家！"
                                : "你被淘汰了" + (cause.isEmpty() ? "" : "\n死因：" + cause)) + extra + rankLine
                                + "\n\n当前五中币 " + Store.coins() + " · 可抽 " + Store.drawChances() + " 次",
                        "回主菜单");
                persistResume();
                Main.showMenu();
            }
        });
    }

    /** 战场台面用的背景图（跟主菜单同族，但不带华山那套标题感） */
    static String fieldBgName(int m) {
        switch (m) {
            case 1: return "menu_bg_snow";
            case 2: return "grass_bg";
            case 3: return "menu_bg_volley";
            case 4: return "menu_bg_chaos";
            case 5: return "qin_bg";
            case 6: return "river_field";
            case 7: return "sanguo_bg";
            case 8: return "meeting_bg";
            default: return "menu_bg_classic";
        }
    }

    /** 模式名（生涯战绩里显示） */
    static String modeName(int m) {
        switch (m) {
            case 1: return "极寒";
            case 2: return "操场草坪";
            case 3: return "排球场";
            case 4: return "狂轰乱炸";
            case 5: return "大秦";
            case 6: return "河流战争";
            case 7: return "三国";
            case 8: return "四楼大会议室";
            case 9: return "实验室";
            default: return "经典";
        }
    }

    /** 对局奖励：训练场以外，一局只发 1 次抽卡；发过就返回 false */
    private boolean grantDrawRewardOnce() {
        if (trainMode) return false;
        if (drawRewardGiven) return false;
        drawRewardGiven = true;
        Store.addDrawChance(1);
        return true;
    }

    /** 自己出局时的死因文案（和安卓同一套口径，不再一律「用某张牌砍死」） */
    private String deathCause() {
        if (game == null || game.players.isEmpty()) return "";
        Player me = game.players.get(0);
        if (me == null || !me.dead) return "";
        String kind = me.deathKind;
        String who = me.deathBy;
        String wep = me.deathWeapon;
        if ("dot".equals(kind)) return "红笔一直掉血，把你耗倒了";
        if ("virus".equals(kind)) return "新冠没治好，把你拖垮了";
        if ("env".equals(kind)) return wep != null ? "被【" + wep + "】耗倒了" : "被环境拖垮了";
        if ("self".equals(kind)) return wep != null ? "被自己的【" + wep + "】带倒了" : "自己把自己作死了";
        if ("wolf".equals(kind)) return (who == null ? "" : who + " 的") + "暴起的狼直接把你劈死了";
        if ("kill".equals(kind)) {
            return (who == null ? "" : who + " ") + (wep == null ? "把你铲死了" : "用【" + wep + "】把你铲死了");
        }
        if (who != null && wep != null) return who + " 用【" + wep + "】把你打死了";
        if (who != null) return who + " 把你打死了";
        if (wep != null) return "【" + wep + "】把你打死了";
        return "";
    }

    public void onPlayerOut(final Player p) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                if (outDlgShown) return;
                outDlgShown = true;
                // 选择观战/返回主菜单期间先暂停，其他人不再继续打，点了观战才恢复
                game.paused = true;
                sfx.pauseBgm();
                final String cause = deathCause();
                repaint();   // 留场当前战场这一帧，横幅半透明压在上面
                // 先在战场中央亮出死因横幅，留场看清是怎么没的，停顿后再弹选择框
                showDeathBanner(cause);
                Timer delay = new Timer(1600, new ActionListener() {
                    public void actionPerformed(ActionEvent e) {
                        removeDeathBanner();
                        boolean rewardNow = grantDrawRewardOnce();
                        String[] opts = {"返回主菜单", "观战"};
                        int r = Ui.option(GamePanel.this, "你被淘汰了",
                                (cause.isEmpty() ? "" : "死因：" + cause + "。\n\n")
                                        + (rewardNow
                                            ? "对局奖励已到账：+1 次抽卡（现有 " + Store.drawChances()
                                              + " 次），现在就能直接回主菜单去抽，不用看完这一局。\n\n"
                                            : "")
                                        + "场上还有其他玩家，要留下观战看完，还是回主菜单？", opts, 1);
                        if (r == 0) { persistResume(); Main.showMenu(); return; }
                        game.paused = false;
                        repaint();
                        sfx.resumeBgm();
                    }
                });
                delay.setRepeats(false);
                delay.start();
            }
        });
    }

    private JPanel deathBanner;   // 出局停场期间显示的死因横幅

    /** 死亡停场横幅：压暗战场但不盖住战场帧，中央亮出死因，供延迟弹选择框前看清 */
    private void showDeathBanner(String cause) {
        removeDeathBanner();
        JPanel scrim = new JPanel(new BorderLayout());
        scrim.setBackground(new Color(0x99060E18, true));
        JPanel box = new JPanel();
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setOpaque(true);
        box.setBackground(new Color(0xFF2A1418));
        box.setBorder(javax.swing.BorderFactory.createEmptyBorder(20, 26, 22, 26));
        JLabel title = new JLabel("你被淘汰了", javax.swing.SwingConstants.CENTER);
        title.setForeground(new Color(0xFFFF6B6B));
        title.setFont(title.getFont().deriveFont(java.awt.Font.BOLD, 20f));
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        box.add(title);
        if (cause != null && cause.length() > 0) {
            JLabel c = new JLabel("死因：" + cause, javax.swing.SwingConstants.CENTER);
            c.setForeground(new Color(0xFFFFC4C4));
            c.setAlignmentX(Component.CENTER_ALIGNMENT);
            c.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 0, 0, 0));
            box.add(c);
        }
        JLabel tip = new JLabel("看清怎么没的，稍后可选观战或回主菜单", javax.swing.SwingConstants.CENTER);
        tip.setForeground(new Color(0xFF9FA9BC));
        tip.setAlignmentX(Component.CENTER_ALIGNMENT);
        tip.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 0, 0, 0));
        box.add(tip);
        scrim.add(box, BorderLayout.CENTER);
        add(scrim, JLayeredPane.MODAL_LAYER);
        moveToFront(scrim);
        deathBanner = scrim;
        repaint();
    }

    private void removeDeathBanner() {
        if (deathBanner != null) {
            remove(deathBanner);
            deathBanner = null;
            repaint();
        }
    }

    // ===== 暂停 =====
    private void showPauseMenu() {
        game.paused = true;
        sfx.pauseBgm();
        String[] opts = {"继续", "设置", "回主菜单"};
        int r = Ui.option(this, "暂停", "游戏已暂停，可以继续、改设置或者退出本局。", opts, 0);
        if (r == 1) { showGameSettings(); return; }
        if (r == 2) { persistResume(); Main.showMenu(); return; }
        game.paused = false;
        sfx.resumeBgm();
    }

    /** 暂停里的设置：直接开主菜单那份设置弹窗，关掉再回到暂停菜单 */
    private void showGameSettings() {
        MenuPanel.showSettingsDialog();
        // 设置里改的开关立刻作用到这一局：关音效=之后不出声，关音乐=立刻停 BGM
        boolean soundNow = !"off".equals(Store.pref("wz_sound", "on"));
        boolean musicNow = !"off".equals(Store.pref("wz_music", "on"));
        sfx.soundOn = soundNow;
        if (sfx.musicOn != musicNow) {
            sfx.musicOn = musicNow;
            if (!musicNow) sfx.stopBgm();
            else sfx.startBgm(game.mode == 6 ? "river_bgm" : "bgm");
        }
        showPauseMenu();
    }

    // ===== 仓库 =====
    private void openWarehouse() {
        if (trainMode) { Ui.toast(this, "训练场不能提取仓库牌"); return; }
        if (game.mode == 4 || game.mode == 7 || noWare) {
            Ui.toast(this, modeName(game.mode) + "本局禁用仓库，牌也带不回仓库");
            return;
        }
        Player me = game.players.get(0);
        boolean qinWh = game.mode == 5;   // 大秦局只开大秦专属仓库
        java.util.Map<String, Integer> wh = Store.warehouse(qinWh);
        if (wh.isEmpty()) {
            Ui.toast(this, qinWh ? "大秦仓库是空的，大秦模式胜利带回的牌会存在这里"
                    : "仓库是空的，回主菜单去市场买牌");
            return;
        }
        boolean meAlive = !me.dead && me.hp > 0;
        boolean allow = meAlive && (defenseCb != null || (game.turnIdx == 0 && !game.busy && !game.gameOver));
        if (!allow) { Ui.toast(this, "等你的回合或被攻击时再取牌"); return; }
        if (me.hand.size() >= Game.HAND_LIMIT) { Ui.toast(this, "手牌已满"); return; }

        WarehouseDialog dlg = new WarehouseDialog(wh, new WarehouseDialog.Picker() {
            public void picked(String sid) {
                CardDef card = Store.byId(sid);
                if (card == null) return;
                if (!Store.removeOne(card.id, qinWh)) { Ui.toast(GamePanel.this, "仓库里没有这张了"); return; }
                me.hand.add(card);
                fromWarehouse.add(card.id);
                Ui.toast(GamePanel.this, "取出【" + card.name + "】，这张出库后不再回仓库");
                if (defenseCb != null) log("从仓库取出【" + card.name + "】，可以拿来防御");
                render();
            }
        });
        dlg.open(this);
    }

    // ===== 训练场 =====
    private void openTraining() {
        game.paused = true;
        TrainingDialog dlg = new TrainingDialog(game, engine, new Runnable() {
            public void run() { render(); }
        });
        dlg.open(this);
        game.paused = false;
    }

    private JButton smallBtn(String text) {
        JButton b = new JButton(text);
        b.setForeground(Color.WHITE);
        b.setBackground(new Color(0x555577));
        b.setFocusPainted(false);
        b.setBorder(javax.swing.BorderFactory.createEmptyBorder(6, 12, 6, 12));
        return b;
    }

    // ===== 键盘 =====
    private void bindKey(int key, String name, final int kind, final int num) {
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key, 0), name);
        getActionMap().put(name, new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                if (!"true".equals(Store.pref("wz_keyboard", "false"))) return;
                handleKey(kind, num);
            }
        });
    }

    private void bindKeys() {
        for (int i = 0; i < 9; i++) bindKey('1' + i, "kbNum" + i, 1, i);
        bindKey(java.awt.event.KeyEvent.VK_SPACE, "kbSpace", 2, 0);
        bindKey(java.awt.event.KeyEvent.VK_ENTER, "kbEnter", 2, 0);
        bindKey(java.awt.event.KeyEvent.VK_ESCAPE, "kbEsc", 3, 0);
        bindKey(java.awt.event.KeyEvent.VK_LEFT, "kbLeft", 4, -1);
        bindKey(java.awt.event.KeyEvent.VK_RIGHT, "kbRight", 4, 1);
        bindKey(java.awt.event.KeyEvent.VK_A, "kbA", 4, -1);
        bindKey(java.awt.event.KeyEvent.VK_D, "kbD", 4, 1);
        bindKey(java.awt.event.KeyEvent.VK_UP, "kbUp", 5, -1);
        bindKey(java.awt.event.KeyEvent.VK_DOWN, "kbDown", 5, 1);
        bindKey(java.awt.event.KeyEvent.VK_W, "kbW", 5, -1);
        bindKey(java.awt.event.KeyEvent.VK_S, "kbS", 5, 1);
        bindKey(java.awt.event.KeyEvent.VK_R, "kbR", 6, 0);
        bindKey(java.awt.event.KeyEvent.VK_T, "kbT", 7, 0);
        bindKey(java.awt.event.KeyEvent.VK_Q, "kbQ", 8, 0);
        bindKey(java.awt.event.KeyEvent.VK_P, "kbP", 9, 0);
    }

    private void handleKey(int kind, int num) {
        Player me = game.players.get(0);
        switch (kind) {
            case 1:
                if (num < me.hand.size()) {
                    kbSelectedHand = num;
                    if (defenseCb != null) onDefenseClick(num); else onHandClick(num);
                }
                break;
            case 2:
                if (defenseCb != null) {
                    if (kbSelectedHand >= 0 && kbSelectedHand < me.hand.size()) onDefenseClick(kbSelectedHand);
                    else Ui.toast(this, "先选防御牌，按ESC不防");
                } else {
                    if (kbSelectedHand >= 0 && kbSelectedHand < me.hand.size()) onHandClick(kbSelectedHand);
                    else engine.endTurnManual();
                }
                break;
            case 3:
                if (defenseCb != null) chooseNoDefense(); else engine.endTurnManual();
                break;
            case 4:
                if (me.hand.isEmpty()) break;
                kbSelectedHand += num;
                if (kbSelectedHand < 0) kbSelectedHand = me.hand.size() - 1;
                if (kbSelectedHand >= me.hand.size()) kbSelectedHand = 0;
                renderHand();
                break;
            case 5:
                if (me.hand.isEmpty()) break;
                kbSelectedHand += num;
                if (kbSelectedHand < 0) kbSelectedHand = me.hand.size() - 1;
                if (kbSelectedHand >= me.hand.size()) kbSelectedHand = 0;
                renderHand();
                break;
            case 6:
                persistResume();
                Main.showMenu();
                break;
            case 7:
                if (trainMode) openTraining();
                break;
            case 8:
                openWarehouse();
                break;
            case 9:
                showPauseMenu();
                break;
        }
    }
}
