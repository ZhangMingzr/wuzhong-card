package wz.card.com;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class GameActivity extends Activity implements GameEngine.EngineHost {

    private Game game;
    private GameEngine engine;
    // 防御模式：被打时在手牌区点def牌
    private GameEngine.DefenseCallback defenseCb;
    private Skill defenseAtkSkill;    private String defenseAtkEle;
    private int defenseDmg;           // 本次挨打的伤害值（暴起的狼 只在≥3 时能出）
    private boolean defenseIsControl;
    private Button passBtn;
    private Button trainBtn;
    private boolean outDlgShown;   // 中途淘汰弹窗只弹一次
    private boolean drawRewardGiven;   // 本局对局奖励（+1 次抽卡）是否已发
    private boolean spectating;    // 中途淘汰后选择观战
    private Handler handler = new Handler();
    private SnowView snowView;

    private SoundPool soundPool;
    private Map<String, Integer> sfxIds = new HashMap<String, Integer>();
    // 正在播放的短音效流：切后台时一并停掉，避免长音效（铲车引擎音等）在后台继续响
    private final java.util.List<Integer> activeSfx = new java.util.ArrayList<Integer>();
    // playRaw 临时 MediaPlayer 引用：切后台时停止释放
    private final java.util.List<MediaPlayer> rawMps = new java.util.ArrayList<MediaPlayer>();
    private MediaPlayer bgm;
    // 对局 BGM 是否已做过首次淡入：复用实例续播不再渐入，避免每次回前台都渐强
    private boolean bgmFadedIn = false;
    // 切后台/暂停前记录的播放位置（ms），回来接着放，不重头播
    private int bgmPos = 0;
    private int marchPos = 0;
    private boolean soundOn = true;
    /** 新版音效：关掉就退回原来那几声响（hit1/hit2、defend_sfx） */
    private boolean sfxNewOn = true;
    private int oldHitRot = 0;
    private boolean musicOn = true;

    // 联机模式（本轮骨架：对手先以 AI 兜底跑通流程，远程驱动在后续联调阶段接入）
    private boolean onlineMode = false;
    private String onlineRole = "host";
    private boolean noWare = false;   // 房主禁用本局仓库
    private Button wareBtn;           // 局内「仓库」键：禁用模式改成灰态显示，不再直接藏掉
    private final java.util.Map<Integer, android.graphics.Bitmap> remoteAvatarBmps = new java.util.HashMap<Integer, android.graphics.Bitmap>();
    private NetManager net;
    // 切屏/重建时保留对局，避免重置
    private static Game sGame = null;
    private static GameEngine sEngine = null;
    private static boolean sTrainMode = false;
    // 重建时还原日志文本与当前战场牌
    private static String sLogText = "";
    private static final List<CardDef> sBattleCards = new ArrayList<CardDef>();
    private boolean restoredGame = false;
    private boolean pausedByBackground = false;
    private boolean activityDestroyed = false;

    private LinearLayout playersBox;
    private android.widget.TextView roundLabel;
    private LinearLayout battleBox;
    private int handCardW, handCardH, handStripH, battleCardW, battleCardH;
    private int battleAreaMaxH = 0;               // 战场区出现过的最大可用高度（目标尺寸参考，当帧放不下仍按真实空间缩）
    private LinearLayout handBox;
    private android.widget.FrameLayout fxLayer;   // 飞牌特效层（透明、不拦触摸）
    private SinkFxView sinkFx;                    // 河流战争：卡牌掉水下沉特效层
    private android.widget.FrameLayout rootFrame;  // 整局根容器（选目标浮层挂在这上面）
    private ScrollView logScroll;                 // 战场下方的小战报（可往上滑看以前）
    private LinearLayout logBox;
    private final java.util.List<TextView> logRows = new java.util.ArrayList<TextView>();
    private static final int LOG_MAX_ROWS = 30;
    /** 日志条高度：两行多一点，省下来的高度全给战场牌 */
    private int LOG_H;

    private final List<View> playerPanels = new ArrayList<View>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Mods.appCtx = getApplicationContext();
        Fullscreen.apply(this);
        try {
            onCreateInner(savedInstanceState);
        } catch (Throwable t) {
            showCrashScreen("进入对局失败", t);
        }
    }

    /** 崩溃不闪退：把堆栈直接画在屏幕上，用户截图即可定位 */
    private void showCrashScreen(String title, Throwable t) {
        try {
            java.io.StringWriter sw = new java.io.StringWriter();
            java.io.PrintWriter pw = new java.io.PrintWriter(sw);
            t.printStackTrace(pw);
            pw.flush();
            String msg = sw.toString();
            if (msg.length() > 1400) msg = msg.substring(0, 1400) + "\n...";
            try {
                getSharedPreferences("wz_crash", MODE_PRIVATE).edit()
                        .putString("last", title + "\n" + msg).commit();
            } catch (Throwable ignored) {}
            TextView tv = new TextView(this);
            tv.setText(title + "\n\n" + msg + "\n\n（把这一屏截图发给开发者）");
            tv.setTextColor(0xFFFF6666);
            tv.setTextSize(11);
            tv.setBackgroundColor(0xFF000000);
            tv.setPadding(dp(12), dp(12), dp(12), dp(12));
            ScrollView sv = new ScrollView(this);
            sv.addView(tv);
            setContentView(sv);
        } catch (Throwable ignored) {}
    }

    private void onCreateInner(Bundle savedInstanceState) {
        LOG_H = dp(40);   // 战场下方固定「— 战场 —」战报条

        SharedPreferences sp = AccountManager.prefs(GameActivity.this, "wz_prefs");
        soundOn = !"off".equals(sp.getString("wz_sound", "on"));
        sfxNewOn = sp.getBoolean("wz_sfx_new", true);
        musicOn = !"off".equals(sp.getString("wz_music", "on"));
        initAudio();

        onlineMode = getIntent().getBooleanExtra("online", false);
        // 联机：按实际连上的人建局（2/3/4 人真人对打，不再补 AI）
        String rosterJson = getIntent().getStringExtra("roster");
        // 传参丢了就用大厅留下的快照兜底，避免进局后一个对手都没有
        if (onlineMode && (rosterJson == null || rosterJson.trim().isEmpty() || "[]".equals(rosterJson.trim()))) {
            if (LobbyActivity.sRoster != null && !"[]".equals(LobbyActivity.sRoster.trim())) {
                rosterJson = LobbyActivity.sRoster;
            }
        }
        int mySlot = getIntent().getIntExtra("my_slot", 0);
        int numExtra = onlineMode ? onlinePlayerCount(rosterJson) : getIntent().getIntExtra("num", 4);
        // 大秦模式无论从哪里进来（含训练场、旧残局参数）都只能是六单位，忽略外部人数
        if (!onlineMode && MainActivity.modeOf(this) == 5) numExtra = 6;
        // 自定义模式：人数按实验室里那套模式的设置来（2-6 人）
        if (!onlineMode && MainActivity.modeOf(this) == 9) {
            Mods.Mode cm0 = Mods.currentMode(this);
            if (cm0 != null) numExtra = Math.max(2, Math.min(6, cm0.players));
        }
        final int num = numExtra;
        String myName = sp.getString(MainActivity.KEY_NAME, "");
        if (myName == null || myName.trim().isEmpty()) myName = "我";

        onlineRole = getIntent().getStringExtra("role");
        if (onlineRole == null) onlineRole = "host";
        final int roomMode = getIntent().getIntExtra("mode", MainActivity.modeOf(this));

        boolean fresh = getIntent().getBooleanExtra("fresh", false);
        // 训练场标记：每次进入都按本次启动参数重读，避免上一次训练场的标记残留到普通对局
        sTrainMode = getIntent().getBooleanExtra("open_train", false);
        noWare = getIntent().getBooleanExtra("no_ware", false);
        outDlgShown = false;
        drawRewardGiven = false;
        // Activity被销毁重建（savedInstanceState非空）时忽略fresh，继续原对局
        boolean rebuilding = savedInstanceState != null;
        boolean canRestore = (rebuilding || !fresh) && sGame != null && !sGame.gameOver;

        // 磁盘残局续局：主菜单「打残局」进入，按所选模式读回上次没打完的单机对局
        boolean resumeFromDisk = getIntent().getBooleanExtra("resume", false);
        Game diskGame = null;
        if (resumeFromDisk && !onlineMode) {
            int rm = getIntent().getIntExtra("mode", MainActivity.modeOf(this));
            diskGame = ResumeStore.load(this, rm);
        }

        boolean fromDisk = false;
        if (canRestore) {
            // 恢复已有对局（切屏/重建）
            restoredGame = true;
            game = sGame;
            engine = sEngine != null ? sEngine : new GameEngine(game, this);
            engine.aiLevel = AccountManager.prefs(GameActivity.this, "wz_prefs").getInt("wz_ai_level", 1);
            engine.host = this;
            engine.game = game;
            game.paused = false;
            // 恢复局面时如果自己已经出局，奖励按「已发放」处理，避免重复给
            Player me0 = game.players.size() > 0 ? game.players.get(0) : null;
            drawRewardGiven = me0 != null && me0.dead;
            if (game.busy) {
                game.busy = false;
                Player cur = game.current();
                if (cur != null && cur.isAI && !cur.dead) {
                    final Player fcur = cur;
                    handler.postDelayed(new Runnable() { public void run() { engine.aiTurn(fcur); } }, 600);
                }
            }
        } else if (diskGame != null) {
            // 读回磁盘残局：复用快照里的玩家/手牌/牌堆/状态，不重新发牌
            fromDisk = true;
            restoredGame = true;
            game = diskGame;
            engine = new GameEngine(game, this);
            engine.aiLevel = AccountManager.prefs(GameActivity.this, "wz_prefs").getInt("wz_ai_level", 1);
            if (!onlineMode && game.mode == 9) {
                Mods.Mode cmAi = Mods.currentMode(this);
                if (cmAi != null) engine.aiLevel = cmAi.aiLevel;
            }
            engine.host = this;
            engine.game = game;
            game.paused = false;
            game.busy = false;
            sGame = game;
            sEngine = engine;
            fromWarehouse.clear();
        } else {
            game = new Game();
            sLogText = "";
            sBattleCards.clear();
            game.mode = onlineMode ? roomMode : MainActivity.modeOf(this);
            // 联机对局强制开启复制次数修复，不能退回无限复制的旧 bug 行为；单机沿用设置
            game.copyFix = onlineMode || sp.getBoolean("wz_copy_fix", true);
            game.allowMods = !onlineMode; // 联机双方模组不一定一样，猜不出对方牌就不放
            game.buildDeck();
            Player me = new Player(myName, false, 0xFFE94560);
            me.avatarEmoji = sp.getString("wz_avatar", "😀");
            me.netSlot = mySlot;
            game.players.add(me);
            if (onlineMode) {
                // 真人座位按 roster 顺序排在我后面，每人一个 isRemote
                addOnlinePlayers(rosterJson, mySlot, myName, sp.getString("wz_avatar", "😀"));
            } else if (game.mode == 7) {
                // 三国模式：六人三方对局，阵营由玩家自选（蜀/魏/吴）；魏 15 血满血、蜀/吴 10 血（上限 15）
                String myTeam = getIntent().getStringExtra("sg_team");
                if (myTeam == null || !(myTeam.equals("shu") || myTeam.equals("wei") || myTeam.equals("wu"))) myTeam = "shu";
                me.team = myTeam;
                me.maxHp = 15;
                me.hp = myTeam.equals("wei") ? 15 : 10;
                noWare = true;   // 三国用的是大秦专属牌库，本局不从仓库取牌
                // 各阵营两人：玩家占自己阵营一个位，队友取该阵营第一个名将，其余阵营各出两人
                String[][] roster = {
                    {"关兴", "shu"}, {"张飞", "shu"},
                    {"曹操", "wei"}, {"夏侯惇", "wei"},
                    {"孙权", "wu"}, {"周瑜", "wu"}
                };
                int[] sgColors = {0xFFE67E22, 0xFFC0392B, 0xFF8E44AD, 0xFF2980B9, 0xFF16A085};
                int needShu = 0, needWei = 0, needWu = 0;
                if (myTeam.equals("shu")) { needShu = 1; needWei = 2; needWu = 2; }
                else if (myTeam.equals("wei")) { needShu = 2; needWei = 1; needWu = 2; }
                else { needShu = 2; needWei = 2; needWu = 1; }
                int ci = 0;
                for (String[] r : roster) {
                    int need = r[1].equals("shu") ? needShu : r[1].equals("wei") ? needWei : needWu;
                    if (need <= 0) continue;
                    if (r[1].equals("shu")) needShu--; else if (r[1].equals("wei")) needWei--; else needWu--;
                    Player u = new Player(r[0], true, sgColors[ci % sgColors.length]);
                    ci++;
                    u.team = r[1];
                    u.maxHp = 15;
                    u.hp = r[1].equals("wei") ? 15 : 10;
                    game.players.add(u);
                }
            } else if (game.mode == 5) {
                // 大秦模式：六单位预设血量与分队
                me.team = "min"; me.hp = 10; me.maxHp = 15;
                int[] qinColors = {0xFF16A085, 0xFFE67E22, 0xFFC0392B, 0xFF2980B9, 0xFF8E44AD};
                String[][] qinUnits = {
                    {"钢金甲", "jin", "10", "15", "0"},
                    {"火烈鸟", "jin", "10", "15", "0"},
                    {"秦军", "qin", "50", "50", "0"},
                    {"农民军", "min", "10", "10", "0"},
                    {"匈奴", "xiongnu", "5", "5", "1"}
                };
                for (int i = 0; i < qinUnits.length; i++) {
                    Player u = new Player(qinUnits[i][0], true, qinColors[i]);
                    u.team = qinUnits[i][1];
                    u.hp = Integer.parseInt(qinUnits[i][2]);
                    u.maxHp = Integer.parseInt(qinUnits[i][3]);
                    u.hungnu = "1".equals(qinUnits[i][4]);
                    u.peasant = "农民军".equals(qinUnits[i][0]);
                    game.players.add(u);
                }
            } else {
                String[] aiNames = {"钢筋甲", "蓝精灵", "小红", "烈焰鸟", "铁管生"};
                int[] aiColors = {0xFF16A085, 0xFF2980B9, 0xFF8E44AD, 0xFFE67E22, 0xFFC0392B};
                for (int i = 0; i < num - 1; i++) {
                    Player opp = new Player(aiNames[i], true, aiColors[i]);
                    game.players.add(opp);
                }
            }
            if (game.mode == 4) {
                // 狂轰乱炸：50 血、禁用仓库，开局 15 木凳子 + 5 掉色垫子 + 3 桌上凳子；铁架子整局仅 2 张，随机分给两名玩家（单人训练则都给首位）
                noWare = true;
                for (Player p : game.players) {
                    p.hp = 50; p.maxHp = 50;
                    addChaosCards(p, "mudengzi", 15);
                    addChaosCards(p, "diaosedianzi", 5);
                    addChaosCards(p, "zhuozishangdengzi", 3);
                }
                java.util.List<Integer> order = new java.util.ArrayList<Integer>();
                for (int pi = 0; pi < game.players.size(); pi++) order.add(pi);
                Collections.shuffle(order, game.rng);
                int tieLeft = 2;
                for (int idx : order) {
                    if (tieLeft <= 0) break;
                    addChaosCards(game.players.get(idx), "tiejiazi", 1);
                    tieLeft--;
                }
                // 单人训练时剩下的铁架子也给首位玩家，保证整局共 2 张
                if (tieLeft > 0 && !game.players.isEmpty()) {
                    addChaosCards(game.players.get(0), "tiejiazi", tieLeft);
                }
            } else {
                // 大秦模式有自己的专属仓库：本局能从大秦仓库取牌，胜利带回的牌也只进大秦仓库
                for (Player p : game.players) game.dealOpeningHand(p, 10);
            }
            // 自定义玩法模式：血量、开局手牌、禁仓库按模式设置覆盖
            if (!onlineMode && game.mode == 9) {
                Mods.Mode cm = Mods.currentMode(this);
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
                } else {
                    log("实验室里还没有自定义模式——先去实验室建一个，再回主菜单选「自定义」");
                }
            }
            // 实验室整合包玩法规则：只在「自定义玩法模式」里生效，别串到经典/极寒/三国这些标准模式
            if (!onlineMode && game.mode == 9) {
                int rhp = Mods.ruleStartHp(this);
                if (rhp > 0) {
                    for (Player p : game.players) { p.maxHp = rhp; p.hp = rhp; }
                    log("【模组规则】所有人起始血量 " + rhp);
                }
                int rsh = Mods.ruleStartHand(this);
                if (rsh > 0) {
                    for (Player p : game.players) {
                        int need = rsh - p.hand.size();
                        if (need > 0) game.drawCards(p, need);
                    }
                    log("【模组规则】开局手牌 " + rsh + " 张");
                }
                if (Mods.ruleNoStore(this)) noWare = true;
            }
            // 极寒：开局每人发一件棉手套装备（保暖 + 抵消1点物理），降低难度
            if (game.mode == 1) {
                CardDef src = CardLibrary.byId("mianshoutao");
                if (src != null) {
                    for (Player p : game.players) {
                        CardDef mittens = new CardDef(src.id, src.name, src.stars, src.skills);
                        p.equips.add(mittens);
                        p.physBlock += 1;
                    }
                }
            }
            if (onlineMode) {
                // 联机：房主（座位0）先手，所有端都按座位号对齐同一回合
                game.turnIdx = 0;
            } else {
                game.turnIdx = game.rng.nextInt(game.players.size());
            }

            // 训练场 AI 头像只改本局，不写盘：下次进训练场恢复默认（和改 AI 名称一样）
            if (!onlineMode) {
                for (Player p : game.players) {
                    if (!p.isAI) continue;
                    p.avatarPhoto = null;
                }
            }

            engine = new GameEngine(game, this);
            engine.aiLevel = AccountManager.prefs(GameActivity.this, "wz_prefs").getInt("wz_ai_level", 1);
            engine.online = onlineMode;
            engine.mySlot = mySlot;
            engine.curSlot = 0;
            if (onlineMode) {
                engine.curSlot = 0;
                game.turnIdx = engine.indexOfSlot(0) >= 0 ? engine.indexOfSlot(0) : 0;
            }
            sGame = game;
            sEngine = engine;
            fromWarehouse.clear();
        }

        buildUi();
        // 入场：淡入 + 轻微放大，接着从主菜单淡出过来，别硬切
        try {
            View content = findViewById(android.R.id.content);
            if (content != null) {
                content.setAlpha(0f);
                content.setScaleX(0.985f);
                content.setScaleY(0.985f);
                content.animate().alpha(1f).scaleX(1f).scaleY(1f)
                        .setDuration(280)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator())
                        .start();
            }
        } catch (Throwable ignored) {}
        setupNet();
        // 训练场按钮只在训练场显示
        if (trainBtn != null) trainBtn.setVisibility(sTrainMode ? View.VISIBLE : View.GONE);
        if (canRestore || restoredGame) {
            if (sTrainMode && trainBtn != null) trainBtn.setVisibility(View.VISIBLE);
            // 还原后台/重建前的日志文本与战场牌（静态保留，进度不丢、画面也不重置）
            if (sLogText != null && !sLogText.isEmpty()) {
                for (String line : sLogText.split("\n")) {
                    if (line != null && line.length() > 0) appendLogRow(line);
                }
            }
            List<CardDef> savedBattle = new ArrayList<CardDef>(sBattleCards);
            sBattleCards.clear();
            for (CardDef c : savedBattle) showPlay(null, c, false);
            render();
            if (fromDisk) {
                // 磁盘残局续局：接上当前玩家的回合，避免进来后无人驱动、按钮全卡死
                final GameEngine e = engine;
                handler.postDelayed(new Runnable() { public void run() { e.resumeTurn(); } }, 500);
            }
            return;
        }
        // 联机却没解析出对手：不进对局，避免一进来就误判胜利。把成员表留在日志里方便定位
        if (onlineMode && game.players.size() < 2) {
            int rosterLen = -1;
            try { rosterLen = new org.json.JSONArray(rosterJson == null ? "[]" : rosterJson).length(); } catch (Exception ignored) {}
            String diag = "roster=" + rosterJson + "\n成员条数=" + rosterLen + " · 我的座位=" + mySlot
                    + " · 已解析玩家=" + game.players.size();
            log("联机诊断：" + diag);
            UiKit.message(this, "没连上其他玩家", diag + "\n\n请回到大厅重新加入房间后再开局。",
                    "回大厅", new Runnable() { public void run() { finish(); } },
                    null, null, false);
            return;
        }
        engine.startTurn();
        if (onlineMode && game.players.size() > 1) {
            StringBuilder sb = new StringBuilder();
            for (Player p : game.players) {
                if (p == game.players.get(0)) continue;
                if (sb.length() > 0) sb.append("、");
                sb.append(p.name);
            }
            log("联机玩家：" + sb.toString() + " · " + (game.mode == 1 ? "极寒" : game.mode == 2 ? "操场草坪" : game.mode == 3 ? "排球场" : game.mode == 4 ? "狂轰乱炸" : game.mode == 6 ? "河流战争" : game.mode == 7 ? "三国" : game.mode == 8 ? "大会议室" : "经典") + "地图");
        }
        if (game.mode == 1) log("【极寒模式】手牌会被冻住，任意牌可捏成雪球（雪球进手牌，不结束回合），连续3回合出牌会被冻僵");
        if (game.mode == 6) log("【河流战争】中间隔着一条河：近战攻击牌扔不过去（出了没伤害、直接掉水里），只有远程牌能直接打人；木弓和发射器能架在岸边，架上之后近战牌就能顺着射过去；遥控器之外的控制牌、U盘/硬盘、钓竿尺这一局都没用");
        if (game.mode == 2) log("【操场草坪】全部卡牌都能用；按「回合」算（所有人各出一次算1回合，我出完→他出完→再轮到我=1回合）：每3回合大风吹飞某人2张手牌，每5回合飞来个足球砸人1点真伤、每6回合足球王进场砸人2点真伤（都不可防御，战场会贴出对应牌）");
        if (game.mode == 7) {
            Player sgMe = game.players.get(0);
            log("【三国模式】你的阵营：" + GameEngine.sgTeamName(sgMe.team) + "（魏 15 血，蜀/吴 10 血）");
            for (Player p2 : game.players) {
                if (p2 == sgMe) continue;
                log("  " + GameEngine.sgTeamName(p2.team) + "：" + p2.name + "（" + p2.hp + " 血）");
            }
            log("魏 15 血满血，蜀/吴 10 血（上限都是 15）；魏每回合回 1 血，吴前 6 回合每回合回 1 血");
            log("1~5 回合三营伤害×2、蜀吴同盟互不攻击；第 6 回合蜀吴伤害×2 并宣告同盟解除；7~10 回合只有蜀军×2；11 回合起无加成");
            log("三国牌库＝大秦专属牌去掉大秦律法；手牌少于 3 张补到 10 张；一方两人全灭，剩下一方统一天下");
        }
        if (game.mode == 3) log("【排球场】无牌限制，全部卡牌都能用；按「回合」算：每3回合排球飞来砸中随机玩家1滴血（不可防御，战场贴出排球牌），每6回合随机一人被指派去捡球、强制被控一回合");
        if (game.mode == 4) log("【狂轰乱炸】本局禁用仓库，牌库只有木凳子/铁架子/掉色垫子/桌上凳子；每人50血，手牌上限25、低于10补满25；第10回合后彻底疯狂：全员解控、不能防御也不弹防御界面，随时出牌无回合制，手牌上限100、低于100随机补满100；疯狂后铁架子/垫子变攻击牌（铁架子3物理、垫子2魔法），不再走原效果；桌凳简单/普通非疯狂打3物理、困难仍控人，疯狂后桌凳也3物理");
        // 主菜单训练场入口：进入后直接打开调试面板，并显示对局内训练场按钮
        if (getIntent().getBooleanExtra("open_train", false)) {
            if (trainBtn != null) trainBtn.setVisibility(View.VISIBLE);
            openTraining();
        }
        // 开局音效：每开一局新对局播一次；续局/重建不重复播
        if (soundOn && !restoredGame) {
            try {
                playRaw(R.raw.start_sfx, 1f);
            } catch (Exception ignored) {}
        }
    }

    private void initAudio() {
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        soundPool = new SoundPool(6, AudioManager.STREAM_MUSIC, 0);
        // 物理/魔法命中各 4 版，防御分格挡/软防/闪避各 3 版
        sfxIds.put("old_hit1", soundPool.load(this, R.raw.hit1, 1));
        sfxIds.put("old_hit2", soundPool.load(this, R.raw.hit2, 1));
        sfxIds.put("old_defend", soundPool.load(this, R.raw.defend_sfx, 1));
        sfxIds.put("hit_phys1", soundPool.load(this, R.raw.hit_phys1, 1));
        sfxIds.put("hit_phys2", soundPool.load(this, R.raw.hit_phys2, 1));
        sfxIds.put("hit_phys3", soundPool.load(this, R.raw.hit_phys3, 1));
        sfxIds.put("hit_phys4", soundPool.load(this, R.raw.hit_phys4, 1));
        sfxIds.put("hit_magic1", soundPool.load(this, R.raw.hit_magic1, 1));
        sfxIds.put("hit_magic2", soundPool.load(this, R.raw.hit_magic2, 1));
        sfxIds.put("hit_magic3", soundPool.load(this, R.raw.hit_magic3, 1));
        sfxIds.put("hit_magic4", soundPool.load(this, R.raw.hit_magic4, 1));
        sfxIds.put("defend_block1", soundPool.load(this, R.raw.defend_block1, 1));
        sfxIds.put("defend_block2", soundPool.load(this, R.raw.defend_block2, 1));
        sfxIds.put("defend_block3", soundPool.load(this, R.raw.defend_block3, 1));
        sfxIds.put("defend_soft1", soundPool.load(this, R.raw.defend_soft1, 1));
        sfxIds.put("defend_soft2", soundPool.load(this, R.raw.defend_soft2, 1));
        sfxIds.put("defend_soft3", soundPool.load(this, R.raw.defend_soft3, 1));
        sfxIds.put("defend_dodge1", soundPool.load(this, R.raw.defend_dodge1, 1));
        sfxIds.put("defend_dodge2", soundPool.load(this, R.raw.defend_dodge2, 1));
        sfxIds.put("defend_dodge3", soundPool.load(this, R.raw.defend_dodge3, 1));
        sfxIds.put("sfx_truedmg1", soundPool.load(this, R.raw.sfx_truedmg1, 1));
        sfxIds.put("sfx_truedmg2", soundPool.load(this, R.raw.sfx_truedmg2, 1));
        sfxIds.put("sfx_truedmg3", soundPool.load(this, R.raw.sfx_truedmg3, 1));
        sfxIds.put("sfx_ball_hit1", soundPool.load(this, R.raw.sfx_ball_hit1, 1));
        sfxIds.put("sfx_ball_hit2", soundPool.load(this, R.raw.sfx_ball_hit2, 1));
        sfxIds.put("sfx_ball_hit3", soundPool.load(this, R.raw.sfx_ball_hit3, 1));
        sfxIds.put("sfx_ball_hit4", soundPool.load(this, R.raw.sfx_ball_hit4, 1));
        sfxIds.put("sfx_whale1", soundPool.load(this, R.raw.sfx_whale1, 1));
        sfxIds.put("sfx_whale2", soundPool.load(this, R.raw.sfx_whale2, 1));
        sfxIds.put("sfx_whale_angry1", soundPool.load(this, R.raw.sfx_whale_angry1, 1));
        sfxIds.put("sfx_whale_angry2", soundPool.load(this, R.raw.sfx_whale_angry2, 1));
        sfxIds.put("sfx_tieshui1", soundPool.load(this, R.raw.sfx_tieshui1, 1));
        sfxIds.put("sfx_tieshui2", soundPool.load(this, R.raw.sfx_tieshui2, 1));
        sfxIds.put("sfx_suda1", soundPool.load(this, R.raw.sfx_suda1, 1));
        sfxIds.put("sfx_suda2", soundPool.load(this, R.raw.sfx_suda2, 1));
        sfxIds.put("sfx_football1", soundPool.load(this, R.raw.sfx_football1, 1));
        sfxIds.put("sfx_football2", soundPool.load(this, R.raw.sfx_football2, 1));
        sfxIds.put("sfx_zuqiuwang1", soundPool.load(this, R.raw.sfx_zuqiuwang1, 1));
        sfxIds.put("sfx_zuqiuwang2", soundPool.load(this, R.raw.sfx_zuqiuwang2, 1));
        sfxIds.put("sfx_wolf1", soundPool.load(this, R.raw.sfx_wolf1, 1));
        sfxIds.put("sfx_wolf2", soundPool.load(this, R.raw.sfx_wolf2, 1));
        sfxIds.put("sfx_qiche1", soundPool.load(this, R.raw.sfx_qiche1, 1));
        sfxIds.put("sfx_qiche2", soundPool.load(this, R.raw.sfx_qiche2, 1));
        sfxIds.put("sfx_cat1", soundPool.load(this, R.raw.sfx_cat1, 1));
        sfxIds.put("sfx_cat2", soundPool.load(this, R.raw.sfx_cat2, 1));
        sfxIds.put("sfx_mouse1", soundPool.load(this, R.raw.sfx_mouse1, 1));
        sfxIds.put("sfx_mouse2", soundPool.load(this, R.raw.sfx_mouse2, 1));
        sfxIds.put("sfx_break1", soundPool.load(this, R.raw.sfx_break1, 1));
        sfxIds.put("sfx_sweep1", soundPool.load(this, R.raw.sfx_sweep1, 1));
        sfxIds.put("sfx_sweep2", soundPool.load(this, R.raw.sfx_sweep2, 1));
        sfxIds.put("sfx_brush1", soundPool.load(this, R.raw.sfx_brush1, 1));
        sfxIds.put("sfx_brush2", soundPool.load(this, R.raw.sfx_brush2, 1));
        sfxIds.put("sfx_qishui1", soundPool.load(this, R.raw.sfx_qishui1, 1));
        sfxIds.put("sfx_qishui2", soundPool.load(this, R.raw.sfx_qishui2, 1));
        sfxIds.put("sfx_bianpao1", soundPool.load(this, R.raw.sfx_bianpao1, 1));
        sfxIds.put("sfx_bianpao2", soundPool.load(this, R.raw.sfx_bianpao2, 1));
        sfxIds.put("sfx_shoulei1", soundPool.load(this, R.raw.sfx_shoulei1, 1));
        sfxIds.put("sfx_shoulei2", soundPool.load(this, R.raw.sfx_shoulei2, 1));
        sfxIds.put("sfx_shoulei3", soundPool.load(this, R.raw.sfx_shoulei3, 1));
        sfxIds.put("sfx_ctrl1", soundPool.load(this, R.raw.sfx_ctrl1, 1));
        sfxIds.put("sfx_ctrl2", soundPool.load(this, R.raw.sfx_ctrl2, 1));
        sfxIds.put("sfx_ctrl3", soundPool.load(this, R.raw.sfx_ctrl3, 1));
        sfxIds.put("kill1", soundPool.load(this, R.raw.kill1, 1));
        sfxIds.put("kill2", soundPool.load(this, R.raw.kill2, 1));
        sfxIds.put("kill3", soundPool.load(this, R.raw.kill3, 1));
        sfxIds.put("kill4", soundPool.load(this, R.raw.kill4, 1));
        sfxIds.put("kill5", soundPool.load(this, R.raw.kill5, 1));
        sfxIds.put("win", soundPool.load(this, R.raw.win, 1));
        sfxIds.put("start", soundPool.load(this, R.raw.start_sfx, 1));
        sfxIds.put("crazy", soundPool.load(this, R.raw.crazy_sfx, 1));
        sfxIds.put("drive_play", soundPool.load(this, R.raw.drive_play, 1));
        sfxIds.put("drive_fail", soundPool.load(this, R.raw.drive_fail, 1));
        sfxIds.put("dolphin", soundPool.load(this, R.raw.dolphin_sfx, 1));
        sfxIds.put("win_error", soundPool.load(this, R.raw.win_error, 1));
        sfxIds.put("spade", soundPool.load(this, R.raw.spade_sfx, 1));
        sfxIds.put("chanche_red", soundPool.load(this, R.raw.chanche_red_sfx, 1));
        if (musicOn) {
            // 注意：这里 game 还没建好（initAudio 在 onCreateInner 最前面调用），
            // 只能从 Intent/偏好里取模式，绝不能直接摸 game.mode，否则进对局即空指针
            int m = getIntent().getIntExtra("mode", -2);
            if (m == -2) {
                try { m = MainActivity.modeOf(GameActivity.this); } catch (Throwable ignored) { m = 0; }
            }
            bgm = MediaPlayer.create(this, m == 6 ? R.raw.river_bgm : R.raw.bgm);
            if (bgm != null) { bgm.setLooping(true); bgm.setVolume(0f, 0f); }
            bgmFadedIn = false;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (snowView != null) { snowView.paused = false; snowView.invalidate(); }
        boolean autoPaused = pausedByBackground;
        pausedByBackground = false;
        if (marchOn && !autoPaused) {
            resumeMarchBgm();
        }
        if (musicOn && !autoPaused) {
            // 恢复的对局不用等开局音效，立刻起BGM；新开对局等2秒
            int delay = restoredGame ? 0 : 2000;
            try {
                handler.postDelayed(new Runnable() { public void run() {
                    // 延迟期间若已回主菜单销毁，绝不能再把播放器拉起来
                    if (activityDestroyed) return;
                    ensureBgmPlaying();
                } }, delay);
            } catch (Exception ignored) {}
        }
        // 从后台切回来：保持暂停，弹暂停菜单等玩家点继续
        if (autoPaused) {
            handler.post(new Runnable() { public void run() { showPauseMenu(); } });
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // 切后台自动暂停：冻结AI与所有动作
        if (game != null && !game.gameOver) {
            pausedByBackground = !game.paused;
            game.paused = true;
        }
        // 切后台时落盘保存单机残局，进程被杀也能从主菜单续局
        persistResume();
        snapshotBgmPos();
        snapshotMarchPos();
        if (bgm != null) {
            try { bgm.pause(); } catch (Exception ignored) {}
        }
        if (marchBgm != null) {
            try { marchBgm.pause(); } catch (Exception ignored) {}
        }
        // 切后台：停掉正在播的短音效（含铲车引擎音），不要在后台继续响
        if (soundPool != null) {
            for (Integer sid : activeSfx) {
                try { soundPool.stop(sid.intValue()); } catch (Throwable ignored) {}
            }
        }
        activeSfx.clear();
        for (MediaPlayer mp : rawMps) {
            try { mp.stop(); mp.release(); } catch (Throwable ignored) {}
        }
        rawMps.clear();
        if (snowView != null) { snowView.paused = true; }
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // 转屏/分屏不重建Activity，只重建界面，对局继续
        buildUi();
        if (sTrainMode && trainBtn != null) trainBtn.setVisibility(View.VISIBLE);
        render();
    }

    /** 成员表里实际有几个人（没有 roster 时按 2 人兜底） */
    private int onlinePlayerCount(String rosterJson) {
        try {
            int n = new org.json.JSONArray(rosterJson == null ? "[]" : rosterJson).length();
            if (n >= 2 && n <= 6) return n;
        } catch (Exception ignored) {}
        return 2;
    }

    /** 按成员表把其他真人排进 players（座位号升序，自己永远在 0 号位） */
    private void addOnlinePlayers(String rosterJson, int mySlot, String myName, String myAvatar) {
        int[] colors = {0xFF16A085, 0xFF2980B9, 0xFF8E44AD, 0xFFD35400, 0xFFC0392B, 0xFF27AE60};
        try {
            org.json.JSONArray arr = new org.json.JSONArray(rosterJson == null ? "[]" : rosterJson);
            // 先收集其他人的座位，按座位号排序保证各端顺序一致
            java.util.List<Integer> slots = new java.util.ArrayList<Integer>();
            for (int i = 0; i < arr.length(); i++) {
                int s = arr.getJSONObject(i).optInt("s", i);
                if (s != mySlot) slots.add(s);
            }
            java.util.Collections.sort(slots);
            for (int i = 0; i < slots.size(); i++) {
                int s = slots.get(i);
                String nm = null, av = null;
                for (int k = 0; k < arr.length(); k++) {
                    org.json.JSONObject o = arr.getJSONObject(k);
                    if (o.optInt("s", k) == s) {
                        nm = o.optString("name", "");
                        av = o.optString("avatar", "");
                        break;
                    }
                }
                if (nm == null || nm.trim().isEmpty()) nm = "玩家" + (s + 1);
                Player opp = new Player(nm, false, colors[i % colors.length]);
                opp.isRemote = true;
                opp.netSlot = s;
                if (av != null && !av.isEmpty()) opp.avatarEmoji = av;
                game.players.add(opp);
            }
            // 成员表里只剩自己（开局包/成员表瞬间不同步）：兜底补一名远程对手，避免被误判成单人局弹出回大厅
            if (slots.isEmpty()) {
                Player opp = new Player("对手", false, colors[0]);
                opp.isRemote = true;
                opp.netSlot = mySlot == 0 ? 1 : 0;
                game.players.add(opp);
            }
        } catch (Exception e) {
            Player opp = new Player("对手", false, 0xFF16A085);
            opp.isRemote = true;
            opp.netSlot = mySlot == 0 ? 1 : 0;
            game.players.add(opp);
        }
    }

    /** 狂轰乱炸：给玩家手牌里加 n 张指定牌（独立实例） */
    private void addChaosCards(Player p, String id, int n) {
        CardDef proto = CardLibrary.byId(id);
        if (proto == null) return;
        for (int k = 0; k < n; k++) {
            p.hand.add(new CardDef(proto.id, proto.name, proto.stars, proto.skills));
        }
    }

    private void setupNet() {        if (!onlineMode) return;
        net = NetManager.get(handler, new NetManager.Listener() {
            public void onStatus(String msg) {}
            public void onHostFound(String n, String a, String r, int m, int mode, int c, String ip) {}
            public void onConnected(boolean h, int slot, String r, int m, int mode, String roster) {}
            public void onRoster(String rosterJson) {}
            public void onStartGame() {}
            public void onMsg(int fromSlot, String json) { handleNetMsg(fromSlot, json); }
            public void onMemberLeft(int slot) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (isFinishing() || game == null || game.gameOver) return;
                        Player p = engine != null ? engine.playerBySlot(slot) : null;
                        String nm = p != null ? p.name : "有玩家";
                        log(nm + "掉线了，按出局处理");
                        if (p != null && !p.dead) { p.hp = 0; p.dead = true; }
                        if (engine != null) engine.checkWin();
                        render();
                    }
                });
            }
            public void onDisconnected() {
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (isFinishing() || game == null || game.gameOver) return;
                        UiKit.message(GameActivity.this, "连接断开", "房主/玩家退出了联机",
                                "回主菜单", new Runnable() { public void run() { finish(); } },
                                null, null, false);
                    }
                });
            }
        });
        // 把网络出口注入引擎，引擎里的远程回合/防御都靠它收发
        if (engine != null) {
            engine.online = true;
            engine.sender = new GameEngine.NetSender() {
                public void send(String json) { if (net != null) net.send(json); }
            };
        }
    }

    /** 对局网络消息分发：play / def / end / state / gameover，都带发送者座位 */
    private void handleNetMsg(final int fromSlot, final String raw) {
        runOnUiThread(new Runnable() {
            public void run() {
                if (engine == null || game == null || isFinishing()) return;
                try {
                    org.json.JSONObject o = new org.json.JSONObject(raw);
                    String t = o.optString("t", "");
                    if ("play".equals(t)) {
                        engine.onRemotePlay(fromSlot, o.optString("cardId", ""), o.optString("cardName", ""),
                                o.optInt("dmg", 0), o.optString("ele", "phys"),
                                o.optBoolean("needDef", false), o.optString("attacker", ""),
                                o.optInt("target", -1), o.optString("kind", ""));
                    } else if ("def".equals(t)) {
                        engine.onRemoteDef(o.optInt("block", 0), fromSlot);
                    } else if ("end".equals(t)) {
                        engine.onRemoteEnd(fromSlot);
                    } else if ("ctrl".equals(t)) {
                        engine.onRemoteControl(fromSlot, o.optInt("target", -1),
                                o.optInt("stacks", 1), o.optBoolean("cold", false));
                    } else if ("state".equals(t)) {
                        engine.onRemoteState(fromSlot, o);
                    } else if ("gameover".equals(t)) {
                        engine.onRemoteGameOver(o.optInt("winner", fromSlot));
                    }
                } catch (Exception e) {
                    // 非 JSON 的旧版本消息忽略
                }
            }
        });
    }

    protected void onDestroy() {
        super.onDestroy();
        activityDestroyed = true;
        if (onlineMode && net != null) net.stop();
        // 先撤掉所有延迟任务，防止延迟的 start 在播放器释放后又把它拉起来
        try { handler.removeCallbacksAndMessages(null); } catch (Exception ignored) {}
        stopAllBgm();
        if (soundPool != null) { try { soundPool.release(); } catch (Exception ignored) {} }
        persistResume();
    }

    /** 单机残局落盘/清理：联机/训练场不存；对局已结束则清掉对应模式的残局 */
    private void persistResume() {
        if (onlineMode || sTrainMode) return;
        if (game == null) return;
        if (game.gameOver) { ResumeStore.clear(this, game.mode); return; }
        if (engine != null) game.qin5 = engine.saveQin5();
        ResumeStore.save(this, game);
    }

    // ===== UI 搭建 =====
    private void computeCardSizes() {
        int screenPx = getResources().getDisplayMetrics().heightPixels;
        float density = getResources().getDisplayMetrics().density;
        int availDp = (int) (screenPx / density);
        // 手牌条最高 200dp，占屏幕 22%，比例对齐网页 1.5.1（牌宽:高 = 100:142）
        handStripH = Math.min(dp(200), (int) (availDp * 0.22f * density + 0.5f));
        float cardScale = AccountManager.prefs(GameActivity.this, "wz_prefs").getInt("wz_card_scale", 100) / 100f;
        int baseHandH = handStripH - dp(12);
        handCardH = Math.min(dp(170), Math.round(baseHandH * cardScale));
        handCardW = Math.max(dp(92), (int) (handCardH * 100f / 142f + 0.5f));
        // 战场牌尺寸独立于手牌：基准高度 120dp，单独用 wz_battle_scale 调节
        float battleScale = AccountManager.prefs(GameActivity.this, "wz_prefs")
                .getInt("wz_battle_scale", 100) / 100f;
        battleCardH = Math.round(dp(120) * battleScale);
        if (battleCardH < dp(60)) battleCardH = dp(60);
        battleCardW = Math.max(dp(42), (int) (battleCardH * 100f / 146f + 0.5f));
    }

    private void buildUi() {
        computeCardSizes();
        android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
        rootFrame = frame;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        if (game.mode == 1) {
            // 极寒：雪原冬天底色（上浅蓝雾、下深蓝雪原 + 飘雪白点）
            root.setBackgroundDrawable(new SnowBg());
        } else if (game.mode == 2) {
            // 操场草坪：真实草地照片铺满（解码失败退回纯绿底，绝不崩）
            android.graphics.Bitmap grass = null;
            try {
                grass = android.graphics.BitmapFactory.decodeResource(getResources(), R.drawable.grass_bg);
            } catch (Throwable ignored) { }
            if (grass != null) root.setBackgroundDrawable(new FieldBg(grass));
            else root.setBackgroundColor(0xFF4B9040);
        } else if (game.mode == 3) {
            // 排球场：手绘球场贴图铺满（解码失败退回纯蓝底，绝不崩）
            android.graphics.Bitmap court = null;
            try {
                court = android.graphics.BitmapFactory.decodeResource(getResources(), R.drawable.volley_bg);
            } catch (Throwable ignored) { }
            if (court != null) root.setBackgroundDrawable(new FieldBg(court));
            else root.setBackgroundColor(0xFF2E6FA8);
        } else if (game.mode == 4) {
            // 狂轰乱炸：学校仓库贴图铺满（解码失败退回纯灰底，绝不崩）
            android.graphics.Bitmap store = null;
            try {
                store = android.graphics.BitmapFactory.decodeResource(getResources(), R.drawable.warehouse_bg);
            } catch (Throwable ignored) { }
            if (store != null) root.setBackgroundDrawable(new FieldBg(store));
            else root.setBackgroundColor(0xFF4A463E);
        } else if (game.mode == 7) {
            // 三国：古战场实拍图铺满（解码失败退回灰蓝底，绝不崩）
            android.graphics.Bitmap sg = null;
            try {
                sg = android.graphics.BitmapFactory.decodeResource(getResources(), R.drawable.sanguo_bg);
            } catch (Throwable ignored) { }
            if (sg != null) root.setBackgroundDrawable(new FieldBg(sg));
            else root.setBackgroundColor(0xFF2B2A26);
        } else if (game.mode == 8) {
            // 大会议室：白天开灯的会议室照片铺满（解码失败退回米灰底，绝不崩）
            android.graphics.Bitmap meet = null;
            try {
                meet = android.graphics.BitmapFactory.decodeResource(getResources(), R.drawable.meeting_bg);
            } catch (Throwable ignored) { }
            if (meet != null) root.setBackgroundDrawable(new FieldBg(meet));
            else root.setBackgroundColor(0xFFB9B4AA);
        } else if (game.mode == 5) {
            // 大秦：长城贴图铺满（解码失败退回纯青底，绝不崩）
            android.graphics.Bitmap qin = null;
            try {
                qin = android.graphics.BitmapFactory.decodeResource(getResources(), R.drawable.qin_bg);
            } catch (Throwable ignored) { }
            if (qin != null) root.setBackgroundDrawable(new FieldBg(qin));
            else root.setBackgroundColor(0xFF2C3E2A);
        } else if (game.mode == 6) {
            // 河流战争：夜里那张河景铺满（解码失败退回深青底，绝不崩）
            android.graphics.Bitmap river = null;
            try {
                river = android.graphics.BitmapFactory.decodeResource(getResources(), R.drawable.river_field);
            } catch (Throwable ignored) { }
            if (river != null) root.setBackgroundDrawable(new FieldBg(river));
            else root.setBackgroundColor(0xFF10202A);
        } else {
            root.setBackgroundColor(0xFF0F0F1A);
        }

        // 实验室整合包自定义战场底图：有就盖掉模式默认底（联机不认，免得两边画面不一样）
        if (!onlineMode) {
            android.graphics.Bitmap modBg = Mods.packBg(this);
            if (modBg != null) root.setBackgroundDrawable(new FieldBg(modBg));
        }

        // 顶部玩家区（外层 FrameLayout，右上角挂当前回合数）
        android.widget.FrameLayout topBar = new android.widget.FrameLayout(this);
        playersBox = new LinearLayout(this);
        playersBox.setOrientation(LinearLayout.HORIZONTAL);
        playersBox.setPadding(dp(8), dp(4), dp(8), dp(2));
        topBar.addView(playersBox, new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.START | Gravity.TOP));
        roundLabel = UiKit.text(this, "", 12f, 0xFFE6EDF6, true);
        android.widget.FrameLayout.LayoutParams rlp = new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.TOP);
        rlp.setMargins(0, dp(6), dp(12), 0);
        topBar.addView(roundLabel, rlp);
        root.addView(topBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // ===== 战场区：占满中间整块，牌从左往右铺；牌下方一行日志，整体垂直居中 =====
        final LinearLayout battleArea = new LinearLayout(this);
        battleArea.setOrientation(LinearLayout.VERTICAL);
        battleArea.setGravity(Gravity.CENTER);
        HorizontalScrollView battleScroll = new HorizontalScrollView(this);
        battleBox = new LinearLayout(this);
        battleBox.setOrientation(LinearLayout.HORIZONTAL);
        // 水平垂直都居中：牌少时正好在战场中间，多了才需要横滑
        battleBox.setGravity(Gravity.CENTER);
        battleBox.setMinimumHeight(battleCardH);
        battleScroll.setFillViewport(true);
        battleScroll.setHorizontalScrollBarEnabled(false);
        battleScroll.addView(battleBox, new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
        // 牌行占满日志上方整块，牌垂直居中显示
        battleArea.addView(battleScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LOG_H = dp(40);
        {
            LinearLayout statusBar = new LinearLayout(this);
            statusBar.setOrientation(LinearLayout.VERTICAL);
            statusBar.setGravity(Gravity.CENTER_HORIZONTAL);
            statusBar.setPadding(dp(10), dp(1), dp(10), dp(4));

            TextView tip = new TextView(this);
            tip.setText("— 战场 —");
            tip.setTextSize(8);
            tip.setTextColor(0x59FFFFFF);
            tip.setGravity(Gravity.CENTER);
            statusBar.addView(tip, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(12)));

            logScroll = new ScrollView(this);
            logScroll.setVerticalScrollBarEnabled(false);
            logScroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
            android.graphics.drawable.GradientDrawable lgb =
                    new android.graphics.drawable.GradientDrawable();
            lgb.setColor(0x9910141E);
            lgb.setCornerRadius(dp(8));
            lgb.setStroke(dp(1), 0x16FFFFFF);
            logScroll.setBackground(lgb);

            logBox = new LinearLayout(this);
            logBox.setOrientation(LinearLayout.VERTICAL);
            logBox.setPadding(dp(8), dp(3), dp(8), dp(3));
            logScroll.addView(logBox, new ScrollView.LayoutParams(
                    ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
            statusBar.addView(logScroll, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

            battleArea.addView(statusBar, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LOG_H));
        }
        root.addView(battleArea, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f));

        // 布局完成后按战场区真实高度兜底：牌高超过可用空间就等比缩到放得下，任何手机比例都不切牌。
        // 关键：只用“曾经得到过的最大可用高度”来算，牌才不会因为后面增益行变多、日志变长把战场区挤窄，
        // 打一张被缩一点、再打一张又被缩一点，越打越小。
        battleArea.getViewTreeObserver().addOnGlobalLayoutListener(
                new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                    public void onGlobalLayout() {
                        int areaH = battleArea.getHeight() - LOG_H;
                        if (areaH <= 0) return;
                        if (areaH > battleAreaMaxH) battleAreaMaxH = areaH;
                        // 历史最大高度只作目标参考；当帧真放不下（多标签把对手区撑高、战场被挤矮）时，
                        // 牌必须跟着当帧真实空间缩，否则下半被战场区裁掉；空间恢复后会自动长回目标尺寸。
                        clampBattleToArea(Math.min(battleAreaMaxH, areaH));
                    }
                });

        // 底部按钮行
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.RIGHT);
        Button pass = smallBtn("不出(ESC)");
        passBtn = pass;
        pass.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (defenseCb != null) { chooseNoDefense(); return; }
                engine.endTurnManual();
            }
        });
        btnRow.addView(pass);
        Button whBtn = smallBtn("仓库(Q)", 0xFFC6902A);
        wareBtn = whBtn;
        whBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (sTrainMode || noWare) {
                    toast(sTrainMode ? "训练场不打仓库" : "本局禁用仓库");
                    return;
                }
                openWarehouse();
            }
        });
        // 禁用仓库的模式（大秦 / 狂轰乱炸 / 训练场 / 房主禁用）里直接不显示这个键
        if (sTrainMode || noWare) whBtn.setVisibility(View.GONE);
        btnRow.addView(whBtn);
        Button pause = smallBtn("暂停(P)");
        pause.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showPauseMenu(); }
        });
        btnRow.addView(pause);
        Button train = smallBtn("训练场(T)", 0xFFD96B1E);
        trainBtn = train;
        train.setVisibility(View.GONE); // 普通对局隐藏调试按钮，仅T键可调出
        train.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openTraining(); }
        });
        btnRow.addView(train);
        root.addView(btnRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // 手牌（横向滚动）
        HorizontalScrollView handScroll = new HorizontalScrollView(this);
        handBox = new LinearLayout(this);
        handBox.setPadding(dp(6), dp(4), dp(6), dp(8));
        handBox.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                handCardH + dp(12)));
        handScroll.addView(handBox, new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT));
        handScroll.setMinimumHeight(0);
        // 手牌条按牌高自适应高度，放大后不被上下截断；剩余空间留给中间战场区
        LinearLayout handWrap = new LinearLayout(this);
        handWrap.setOrientation(LinearLayout.VERTICAL);
        handWrap.addView(handScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(handWrap, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        frame.addView(root, new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
        // 极寒：动态飘雪层（不拦截点击）
        if (game.mode == 1) {
            snowView = new SnowView(this);
            snowView.setClickable(false);
            int snowH = (int) (getResources().getDisplayMetrics().heightPixels * 0.58f);
            android.widget.FrameLayout.LayoutParams slp =
                    new android.widget.FrameLayout.LayoutParams(
                            android.widget.FrameLayout.LayoutParams.MATCH_PARENT, snowH);
            slp.gravity = Gravity.TOP;
            frame.addView(snowView, slp);
        }
        // 飞牌特效层：透明覆盖全屏，牌被大风吹飞时在这里画
        fxLayer = new android.widget.FrameLayout(this);
        fxLayer.setClickable(false);
        fxLayer.setFocusable(false);
        frame.addView(fxLayer, new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
        // 河流战争：掉水下沉特效层（在飞牌层之上，不拦点击）
        if (game.mode == 6) {
            sinkFx = new SinkFxView(this);
            sinkFx.setClickable(false);
            sinkFx.setFocusable(false);
            frame.addView(sinkFx, new android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
        }
        setContentView(frame);
    }

    // ===== 渲染 =====
    @Override
    public void render() {
        if (passBtn != null) passBtn.setText(defenseCb != null ? "不防(ESC)" : "不出(ESC)");
        if (roundLabel != null && engine != null) {
            roundLabel.setText("第 " + engine.fieldRoundNow() + " 回合");
        }
        // 仓库键：禁用模式 / 本人已出局时隐藏，不露出一个点了没用的入口
        if (wareBtn != null) {
            Player me0 = game.players.isEmpty() ? null : game.players.get(0);
            boolean alive = me0 != null && !me0.dead && me0.hp > 0;
            wareBtn.setVisibility((sTrainMode || noWare || !alive) ? View.GONE : View.VISIBLE);
        }
        renderPlayers();
        renderHand();
    }

    /** 当前出牌人的头像框：方形（圆角）橙色描边 + 淡橙底 */
    private android.graphics.drawable.Drawable turnRing() {
        android.graphics.drawable.GradientDrawable ring = new android.graphics.drawable.GradientDrawable();
        ring.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        ring.setCornerRadius(dp(6));
        ring.setColor(0x22FFB038);
        ring.setStroke(dp(2), 0xFFFFB038);
        return ring;
    }

    private void renderPlayers() {
        playersBox.removeAllViews();
        final Player me = game.players.get(0);
        // 新被控的人补一次紫色定身标记（视图每帧重建，标记走特效层才不会被清掉）
        for (final Player p : game.players) {
            boolean ctrl = p.controlled;
            if (ctrl && !ctrlMarked.contains(p)) {
                ctrlMarked.add(p);
                handler.postDelayed(new Runnable() {
                    public void run() {
                        try { if (fxOn()) playControlMark(playerAnchor(p)); } catch (Throwable ignored) {}
                    }
                }, 90);
            } else if (!ctrl) {
                ctrlMarked.remove(p);
            }
        }
        for (Player p : game.players) {
            // 大秦：匈奴撤退/不在场时隐藏头像与血条
            if (p.hungnu && (p.retreated || p.dead || p.hp <= 0)) continue;
            LinearLayout panel = new LinearLayout(this);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setPadding(dp(6), dp(2), dp(6), dp(2));
            panel.setGravity(Gravity.CENTER_HORIZONTAL);

            View avView;
            int avSize = 34;
            if (p == game.players.get(0) && AccountManager.prefs(this, MainActivity.PREFS)
                    .getBoolean("wz_avatar_img", false) && AccountManager.avatarFile(this).exists()) {
                ImageView av = new ImageView(this);
                android.graphics.Bitmap bmp = null;
                try {
                    bmp = android.graphics.BitmapFactory.decodeFile(AccountManager.avatarFile(this).getAbsolutePath());
                } catch (Exception ignored) {}
                if (bmp != null) av.setImageBitmap(bmp);
                avView = av;
            } else if (remoteAvatarBmp(p) != null) {
                ImageView av = new ImageView(this);
                av.setImageBitmap(remoteAvatarBmp(p));
                avView = av;
            } else if (p.avatarEmoji != null && !p.avatarEmoji.isEmpty()) {
                TextView av = new TextView(this);
                av.setText(p.avatarEmoji);
                av.setTextSize(18);
                av.setGravity(Gravity.CENTER);
                av.setBackgroundColor(p.avatarColor);
                avView = av;
            } else {
                ImageView av = new ImageView(this);
                av.setImageDrawable(getAvatar(p));
                avView = av;
                avSize = 32;
            }
            // 轮到谁出牌，就给他的头像外面套一个圈
            FrameLayout avBox = new FrameLayout(this);
            avBox.addView(avView, new FrameLayout.LayoutParams(dp(avSize), dp(avSize), Gravity.CENTER));
            if (!game.gameOver && p == game.current()) avBox.setBackground(turnRing());
            panel.addView(avBox, new LinearLayout.LayoutParams(dp(46), dp(46)));

            TextView nm = new TextView(this);
            nm.setText(p.name);
            nm.setTextColor(0xFFFFFFFF);
            nm.setTextSize(12);
            nm.setSingleLine(true);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            nm.setMaxWidth(dp(110));
            nm.setGravity(Gravity.CENTER);
            panel.addView(nm);

            int barColor;
            if (game.mode == 5) {
                if (p == me) barColor = 0xFF3498DB;                       // 自己：蓝
                else if (p.team != null && p.team.equals(me.team)
                        && (engine == null || engine.qinAliveNow())) barColor = 0xFF27AE60; // 队友：绿（秦军死后队伍解散就不再是队友）
                else barColor = 0xFFE94560;                              // 敌人：红
            } else if (game.mode == 7) {
                // 三国：自己蓝、同盟绿（同盟解除后也按敌对算红）、敌人红
                boolean allied = p.team != null && me.team != null && !p.team.equals(me.team)
                        && (("shu".equals(p.team) && "wu".equals(me.team))
                            || ("wu".equals(p.team) && "shu".equals(me.team)));
                if (p == me) barColor = 0xFF3498DB;
                else if (allied && (engine == null || engine.sgAllyLock())) barColor = 0xFF27AE60;
                else barColor = 0xFFE94560;
            } else if (game.mode == 6) {
                // 河流战争：自己蓝，同岛（队友）绿，跨岛红
                boolean mate = p != me && me != null && me.riverMates != null && me.riverMates.contains(p);
                if (p == me) barColor = 0xFF3498DB;
                else if (mate) barColor = 0xFF27AE60;
                else barColor = 0xFFE94560;
            } else {
                barColor = 0xFFE94560;
            }
            ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            if (android.os.Build.VERSION.SDK_INT >= 21) {
                bar.setProgressTintList(android.content.res.ColorStateList.valueOf(barColor));
                bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF333333));
            }
            bar.setMax(p.maxHp);
            bar.setProgress(Math.max(0, p.hp));
            panel.addView(bar, new LinearLayout.LayoutParams(dp(56), dp(10)));

            TextView hp = new TextView(this);
            hp.setText(Math.max(0, p.hp) + "/" + p.maxHp);
            hp.setTextColor(barColor);
            hp.setTextSize(10);
            hp.setGravity(Gravity.CENTER);
            panel.addView(hp);

            if (game.mode == 7) {
                if (p.jin) addTag(panel, "晋", 0xFFF1C40F);
                else if (p.zhuhou) addTag(panel, "诸侯", 0xFF8E44AD);
                else if (p.team != null) {
                    int tc = "shu".equals(p.team) ? 0xFF27AE60 : "wei".equals(p.team) ? 0xFF2980B9 : 0xFFC0392B;
                    addTag(panel, GameEngine.sgTeamName(p.team).replace("军", ""), tc);
                }
            }
            if (p.controlled) addTag(panel, (p.coldControl ? "冻手" : "被控") + (p.ctrlStacks > 0 ? p.ctrlStacks + "回合" : ""), 0xFFE94560);
            if (p.curseSlideLeft > 0) addTag(panel, "滑飞" + p.curseSlideLeft, 0xFF8E44AD);
            if (p.deathsave) addTag(panel, "复活", 0xFF27AE60);
            if (p.bonusDmg > 0) addTag(panel, "伤害+" + p.bonusDmg, 0xFFF1C40F);
            if (p.virus > 0) addTag(panel, "病毒", 0xFF8E44AD);
            if (engine != null && engine.isHated(p)) addTag(panel, "集火" + engine.hateTurnsLeft(), 0xFFFF5722);
            if (p.dot > 0) addTag(panel, "红笔" + p.dot, 0xFFE67E22);
            if (p.reflectAllMagic > 0) addTag(panel, "屁" + p.reflectAllMagic, 0xFF9B59B6);
            if (p.dodgeCount > 0) addTag(panel, "闪避", 0xFF3498DB);
            if (p.roundInvincible) addTag(panel, "无敌", 0xFF1ABC9C);
            if (p.immunoMagic > 0) addTag(panel, "免魔" + p.immunoMagic, 0xFF2E86C1);
            if (p.headphoneMagic > 0) addTag(panel, "免魔" + p.headphoneMagic, 0xFF2980B9);
            if (p.maskMagic > 0) addTag(panel, "口罩防魔", 0xFF16A085);
            // 极寒模式标签：被冻的手牌有冰块视觉，不再额外挂"冻手"标签
            if (game.mode == 1) {
                if (p.snowmanLeft > 0) addTag(panel, "雪人" + p.snowmanLeft, 0xFF5DADE2);
                // 保暖不挂标签：校服的保暖看场上装备，扫帚/铁锹/红蓝校服的保暖靠技能卡面说明
            }
            // 装备标签（大连汽水·屁只显示"屁"状态标签；五中战旗只显示"复活"，不再挂装备名）
            // 多个扫雪工具/铲车合并成一个标签，逐个挂名太占位置
            boolean hasSnowTool = false, hasTruck = false;
            for (CardDef eq : p.equips) {
                if ("qishui".equals(eq.id)) continue;
                if ("wuzhongqiqi".equals(eq.id)) continue;
                if (isPhysBlockEquip(eq)) continue;   // 防具统一合并成"防御+N"标签
                if ("chanche".equals(eq.id) || "chanchehong".equals(eq.id)) { hasTruck = true; continue; }
                if (engine.isSnowToolCard(eq)) { hasSnowTool = true; continue; }
                addTag(panel, eq.name, 0xFF2ECC71);
            }
            if (hasSnowTool) addTag(panel, "扫雪", 0xFF2ECC71);
            if (hasTruck) addTag(panel, "铲雪", 0xFF2ECC71);
            if (p.physBlock > 0) addTag(panel, "防御+" + p.physBlock, 0xFF2ECC71);
            // 大秦·楚汉：加成必须看得见，不然玩家不知道自己是 ×2 还是 +3
            if (p.permPhysBlock > 0) addTag(panel, "永久防御+" + p.permPhysBlock, 0xFF16A085);
            if (p.dmgX2) addTag(panel, "伤害×2", 0xFFE67E22);
            if (p.flatDmg > 0) addTag(panel, "伤害+" + p.flatDmg, 0xFFF1C40F);
            if (p.revivedKing) addTag(panel, "复活", 0xFF27AE60);
            // 2026-11-30 新牌状态标签
            if (p.spyLeft > 0) addTag(panel, "伪装" + p.spyLeft, 0xFF9B59B6);
            if (p.slipLeft > 0) addTag(panel, "滑倒" + p.slipLeft, 0xFFE67E22);
            if (p.muscleArmed) addTag(panel, "练肌肉", 0xFFF1C40F);   // 练完了只显示「伤害+N」，不再单独挂标签
            if (p.tauntBy != null && p.tauntBy.hp > 0) addTag(panel, "恶心", 0xFFFF7043);
            if (p.sleep) addTag(panel, "睡觉", 0xFF3498DB);
            if (p.immuneControl) addTag(panel, "免控", 0xFF27AE60);

            panel.setTag(p);
            playersBox.addView(panel);
        }
    }

    /** 防具装备（校服/帽子/棉手套等）：标签合并成"防御+N"，不逐个挂名 */
    private boolean isPhysBlockEquip(CardDef eq) {
        if (eq == null || eq.skills == null) return false;
        for (Skill sk : eq.skills) {
            if ("physBlock1".equals(sk.eq) || "physBlock2".equals(sk.eq)) return true;
        }
        return false;
    }

    private void addTag(LinearLayout panel, String text, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(8);
        t.setBackgroundColor(color);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(dp(2), 0, dp(2), 0);
        panel.addView(t);
    }

    private void renderHand() {
        handBox.removeAllViews();
        final Player me = game.players.get(0);
        // 自己已经出局：手牌收起来，换成观战条，战场保持原样（暂停时不推进）
        if (me != null && (me.dead || me.hp <= 0)) {
            int left = 0;
            for (Player p : game.players) if (p != me && !p.dead && p.hp > 0) left++;
            TextView out = new TextView(this);
            out.setText(spectating
                    ? "观战中 · 场上还剩 " + left + " 人"
                    : "你已出局 · 场上还剩 " + left + " 人");
            out.setTextSize(14);
            out.setTextColor(spectating ? 0xFF8FD6FF : 0xFFFF8080);
            out.setGravity(Gravity.CENTER_VERTICAL);
            out.setPadding(dp(10), 0, dp(10), 0);
            handBox.addView(out, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, handCardH + dp(8)));
            return;
        }
        if (kbSelectedHand >= me.hand.size()) kbSelectedHand = me.hand.size() - 1;
        if (kbSelectedHand < 0) kbSelectedHand = -1;
        boolean defenseMode = defenseCb != null;
        boolean meAlive = me != null && !me.dead && me.hp > 0;
        boolean freePlay = game.mode == 4 && game.crazy;
        boolean myTurn = meAlive && !defenseMode && !game.gameOver && !me.controlled && (freePlay || (!game.busy && game.turnIdx == 0));
        for (int i = 0; i < me.hand.size(); i++) {
            final CardDef card = me.hand.get(i);
            final int idx = i;
            android.widget.FrameLayout fl = new android.widget.FrameLayout(this);
            ImageView iv = new ImageView(this);
            loadCard(iv, card.id);
            iv.setAdjustViewBounds(true);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            // 宽度跟随图片真实比例（高度定死），牌与牌之间只留 2dp 间隙，没有多余空白
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    handCardW, handCardH);
            lp.setMargins(dp(1), 0, dp(1), 0);
            fl.setLayoutParams(lp);
            // 防御模式：可防御的牌高亮，其他灰
            boolean canDef = false;
            if (defenseMode && meAlive && !engine.isFrozenCard(me, card) && !me.fresh.contains(card)) {
                boolean isCopyDrive = false;
                for (Skill s : card.skills) if (s.copySkill > 0) isCopyDrive = true;
                if (isCopyDrive) canDef = true;
                else for (Skill s : card.skills) if (canPlayerUse(s, defenseAtkSkill, defenseAtkEle, defenseIsControl)) { canDef = true; break; }
                // 被套麻袋：攻击牌砍碎 / 打飞牌打飞也高亮可选
                if (!canDef && me.bagged && engine.canBagBreak(card)) canDef = true;
            }
            iv.setAlpha((myTurn || canDef) ? 1f : 0.35f);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
            fl.addView(iv);
            // 极寒：被冻住的手牌加蓝色"冻"标记
            if (game.mode == 1 && (engine.isFrozenCard(me, card) || me.fresh.contains(card))) {
                // 半透明冰块覆盖：整张牌盖一层冰，能看清牌面
                View ice = new View(this);
                android.graphics.drawable.GradientDrawable gd =
                        new android.graphics.drawable.GradientDrawable();
                gd.setColors(new int[]{0x66BFE9FF, 0x44A8DCFF, 0x77CFF3FF});
                gd.setOrientation(android.graphics.drawable.GradientDrawable.Orientation.TL_BR);
                gd.setStroke(dp(2), 0xAAEAF9FF);
                gd.setCornerRadius(dp(4));
                ice.setBackground(gd);
                ice.setLayoutParams(new android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
                fl.addView(ice);

                // 冰晶边角：右上角小雪花，标明这牌冻住了
                android.widget.TextView snow = new android.widget.TextView(this);
                snow.setText("❄");
                snow.setTextColor(0xFFFFFFFF);
                snow.setTextSize(13);
                snow.setGravity(Gravity.TOP | Gravity.END);
                snow.setShadowLayer(2f, 0f, 0f, 0xFF1E6FA8);
                android.widget.FrameLayout.LayoutParams slp =
                        new android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.MATCH_PARENT);
                snow.setLayoutParams(slp);
                fl.addView(snow);
            }
            // 雪球叠数角标（捏出来的雪球融合在一起，显示 ×N）
            if ("xueqiu".equals(card.id) && card.snowCount > 1) {
                android.widget.TextView cnt = new android.widget.TextView(this);
                cnt.setText("×" + card.snowCount);
                cnt.setTextColor(0xFF7FE0FF);
                cnt.setTextSize(12);
                cnt.setGravity(Gravity.TOP | Gravity.END);
                cnt.setShadowLayer(2f, 0f, 0f, 0xFF0B2A3A);
                android.widget.FrameLayout.LayoutParams clp =
                        new android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.MATCH_PARENT);
                cnt.setLayoutParams(clp);
                fl.addView(cnt);
            }
            // 复制牌剩余次数角标（机械硬盘/固态硬盘/U盘：用过一部分后显示「剩N」）
            if (card.copyRemain >= 0) {
                android.widget.TextView cpy = new android.widget.TextView(this);
                cpy.setText("剩" + card.copyRemain);
                cpy.setTextColor(0xFFFFD60A);
                cpy.setTextSize(11);
                cpy.setGravity(Gravity.TOP | Gravity.END);
                cpy.setShadowLayer(2f, 0f, 0f, 0xFF3A2A00);
                android.widget.FrameLayout.LayoutParams ylp =
                        new android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.MATCH_PARENT);
                cpy.setLayoutParams(ylp);
                fl.addView(cpy);
            }
            // 键盘模式：牌角标数字
            boolean kbOn = AccountManager.prefs(GameActivity.this, "wz_prefs").getBoolean("wz_keyboard", false);
            if (kbOn && i < 9) {
                android.widget.TextView num = new android.widget.TextView(this);
                num.setText(String.valueOf(i + 1));
                num.setTextColor(0xFFFFFFFF);
                num.setTextSize(13);
                num.setGravity(Gravity.CENTER);
                android.widget.FrameLayout.LayoutParams nlp = new android.widget.FrameLayout.LayoutParams(dp(18), dp(18));
                nlp.leftMargin = dp(2); nlp.topMargin = dp(2);
                num.setLayoutParams(nlp);
                num.setBackgroundColor(0xFFE94560);
                fl.addView(num);
            }
            // 键盘模式：当前选中牌黄色高亮边框
            if (kbOn && i == kbSelectedHand) {
                android.graphics.drawable.GradientDrawable border = new android.graphics.drawable.GradientDrawable();
                border.setStroke(dp(3), 0xFFFFD60A);
                border.setColor(0x33FFD60A);
                fl.setBackground(border);
            }
            if (myTurn) {
                fl.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { onHandClick(idx); }
                });
            } else if (canDef) {
                fl.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { onDefenseClick(idx); }
                });
            }
            handBox.addView(fl);
        }
    }

    private void onHandClick(final int idx) {
        final Player me = game.players.get(0);
        if (game.gameOver || me.dead || me.hp <= 0) { toast("你已经出局了"); return; }
        if (me.controlled) { toast("你被控住了，不能主动出牌"); return; }
        final CardDef card = me.hand.get(idx);
        // 团刊是变卖物，无技能：不能主动出，只能留在手里带出卖钱
        if ("tuankan".equals(card.id)) {
            toast("团刊是变卖物，打不出去——留在手里，赢了能带出去卖100五中币");
            return;
        }
        // 极寒：被冻住的手牌不能主动出
        if (game.mode == 1 && engine.isFrozenCard(me, card)) {
            toast("这张【" + card.name + "】被冻住了，这回合出不了");
            return;
        }
        // 极寒：刚发到手的回血牌还冻着
        if (game.mode == 1 && me.fresh.contains(card)) {
            toast("这张【" + card.name + "】刚发到手还冻着，下回合才能用");
            return;
        }
        // 极寒：雪人不能攻击
        if (game.mode == 1 && me.snowmanLeft > 0) {
            boolean hasAtkSkill = false;
            for (Skill s : card.skills) if ("attack".equals(s.type)) hasAtkSkill = true;
            if (hasAtkSkill) { toast("你现在是雪人，不能攻击"); return; }
        }
        // 收集此刻能用的非def技能（冰吨吨的化解控制只能在被控时用）
        List<Skill> skills = new ArrayList<Skill>();
        // 彻底疯狂：铁架子/桌凳/垫子变成攻击牌，直接打出，不再走原效果
        if (game.mode == 4 && game.crazy && engine.isChaosAttackCard(card.id)) {
            engine.doPlayerPlay(idx, 0);
            return;
        }
        for (Skill s : card.skills) if (!"def".equals(s.type) && GameEngine.skillUsable(me, s) && !engine.skillModeBlockedSkill(s) && !engine.wipeBlockedSkill(me, s)) skills.add(s);
        // 纯防御牌 / 条件没满足：主动点不动
        if (skills.isEmpty()) {
            toast(onlyClearControl(card) ? "冰吨吨的化解控制只能在你被控时动出来" : "防御牌只能在被打时出");
            return;
        }
        // 河流战争：钓竿尺系列不再偷牌，改成钓鱼摸牌——先把新效果说清楚再出
        if (game.mode == 6 && engine.isRiverFishingRod(card)) {
            final int fsi;
            int tmp = 0;
            for (int k = 0; k < card.skills.length; k++) {
                if (!"def".equals(card.skills[k].type)) { tmp = k; break; }
            }
            fsi = tmp;
            String opt = "diaopingchi".equals(card.id)
                    ? "甩进河里钓鱼：摸 3 张牌（自己被控一回合）"
                    : "甩进河里钓鱼：摸 1 张牌";
            UiKit.choice(this, card.name + "（河流战争）", "选择一个动作",
                    new String[]{ opt },
                    new UiKit.OnChoice() {
                        public void onChoice(int which) { engine.doPlayerPlay(idx, fsi); }
                    }, null);
            return;
        }
        // 河流战争：鲸博鱼 / 哭泣的鲸鱼 / 韩家1.2屁 在原本技能之外多一个「过河」选项，选一个用
        if (game.mode == 6 && ("jingboyu".equals(card.id) || "kuqidejingyu".equals(card.id) || "hanjia12pi".equals(card.id))) {
            final List<String> optTexts = new ArrayList<String>();
            final List<Integer> optSi = new ArrayList<Integer>();
            if ("jingboyu".equals(card.id)) {
                optTexts.add("骑着过河：自选一个人游到他岛上（自己这一回合出不了牌，之后打他不掉水）");
                optSi.add(GameEngine.RIVER_RIDE);
            } else if ("hanjia12pi".equals(card.id)) {
                optTexts.add("飞到别人岛上：自选一个人飞过去，自己摔 2 点血（之后打他不掉水）");
                optSi.add(GameEngine.RIVER_FLY);
            } else {
                optTexts.add("掉水里撞人：自己 -2 血、被控一回合，随机撞一个人 2 点真伤");
                optSi.add(GameEngine.RIVER_CRY);
            }
            for (int k = 0; k < card.skills.length; k++) {
                Skill sk = card.skills[k];
                if ("def".equals(sk.type) || "equip".equals(sk.type)) continue;
                if (!GameEngine.skillUsable(me, sk) || engine.skillModeBlockedSkill(sk)
                        || engine.wipeBlockedSkill(me, sk)) continue;
                optTexts.add(sk.text);
                optSi.add(k);
            }
            UiKit.choice(this, card.name, "选一个动作", optTexts.toArray(new String[0]),
                    new UiKit.OnChoice() {
                        public void onChoice(int which) { engine.doPlayerPlay(idx, optSi.get(which)); }
                    }, null);
            return;
        }
        // 河流战争：木弓/发射器 拆成两个按钮——「架在岸边」只装备，另一个按钮直接造成伤害（不架也能打）
        if (game.mode == 6 && engine.isRiverLauncherCard(card)) {
            final List<String> optTexts = new ArrayList<String>();
            final List<Integer> optSi = new ArrayList<Integer>();
            if (!engine.riverLauncher(me)) {
                optTexts.add("架在河岸边（装备在战场）");
                optSi.add(GameEngine.RIVER_MOUNT);
            }
            for (int k = 0; k < card.skills.length; k++) {
                Skill sk = card.skills[k];
                if ("def".equals(sk.type) || "equip".equals(sk.type)) continue;
                if (!GameEngine.skillUsable(me, sk) || engine.skillModeBlockedSkill(sk)
                        || engine.wipeBlockedSkill(me, sk)) continue;
                optTexts.add(sk.text);
                optSi.add(k);
            }
            UiKit.choice(this, card.name, "选一个动作", optTexts.toArray(new String[0]),
                    new UiKit.OnChoice() {
                        public void onChoice(int which) { engine.doPlayerPlay(idx, optSi.get(which)); }
                    }, null);
            return;
        }
        // 极寒：雪球牌直接砸出去（1 物理伤害）
        if (game.mode == 1 && "xueqiu".equals(card.id)) {
            engine.throwSnowball(idx);
            return;
        }
        // 极寒：扫帚/铁锹/铲车 可以装备在战场，也可以当攻击牌打
        if (game.mode == 1 && engine.isSnowToolCard(card)) {
            boolean isTruck = "chanche".equals(card.id) || "chanchehong".equals(card.id);
            String equipLabel = isTruck ? "装备在战场（铲雪保暖）" : "装备在战场（扫雪保暖）";
            UiKit.choice(this, card.name, "选择这张牌的用法",
                    new String[]{ equipLabel, "当攻击牌打出", "捏成雪球（放进手牌）" },
                    new UiKit.OnChoice() {
                        public void onChoice(int which) {
                            if (which == 2) { engine.makeSnowball(me, idx); return; }
                            if (which == 0) {
                                int ei = engine.equipSkillIndex(card, "shovelChanche");
                                if (ei >= 0) { engine.doPlayerPlay(idx, ei); return; }
                                engine.equipOnField(me, idx); return;
                            }
                            playSelected(idx);
                        }
                    }, null);
            return;
        }
        // 极寒：任何牌都能捏成雪球（雪球进手牌，不结束回合，可以接着出别的牌）
        if (game.mode == 1) {
            UiKit.choice(this, card.name, "选择这张牌的用法",
                    new String[]{ "直接出牌", "捏成雪球（放进手牌）" },
                    new UiKit.OnChoice() {
                        public void onChoice(int which) {
                            if (which == 1) { engine.makeSnowball(me, idx); return; }
                            playSelected(idx);
                        }
                    }, null);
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
        // 极寒：被冻坏的废牌，出了没效果
        if (game.mode == 1 && engine.isColdDead(card)) {
            me.hand.remove(idx);
            engine.coldDeadPlay(me, card);
            return;
        }
        // 一包卫生纸：先让玩家自选清哪个负面，再出牌
        boolean wsPaper = false;
        for (Skill s : card.skills) if (s.clearOneNeg) wsPaper = true;
        if (wsPaper) {
            final List<String> ops = new ArrayList<String>();
            final List<String> keys = new ArrayList<String>();
            if (me.virus > 0) { ops.add("清掉新冠感染（不再每回合掉血）"); keys.add("virus"); }
            if (me.controlled || me.ctrlStacks > 0) { ops.add("清掉被控/睡眠（立刻能动）"); keys.add("ctrl"); }
            if (me.dot > 0) { ops.add("清掉中毒持续掉血"); keys.add("dot"); }
            ops.add("不清（一包卫生纸回到手牌，还能再出一张）");
            keys.add("");
            if (ops.size() == 1) {
                engine.pendingClearNeg = "";
                engine.doPlayerPlay(idx, 0);
                return;
            }
            UiKit.choice(this, card.name, "清掉哪一个负面？", ops.toArray(new String[0]),
                new UiKit.OnChoice() {
                    public void onChoice(int which) {
                        engine.pendingClearNeg = keys.get(which);
                        engine.doPlayerPlay(idx, 0);
                    }
                }, null);
            return;
        }
        // 主动动作（攻击/功能/控制）与装备动作分开：当攻击牌打出时直接走主动技能，
        // 不再把「装备铲雪」之类的装备技能混进动作选择里再弹一次。纯装备牌仍走装备路径。
        List<Skill> active = new ArrayList<Skill>();
        List<Skill> equips = new ArrayList<Skill>();
        for (Skill s : card.skills) {
            if ("def".equals(s.type)) continue;
            if (!GameEngine.skillUsable(me, s) || engine.skillModeBlockedSkill(s) || engine.wipeBlockedSkill(me, s)) continue;
            if ("equip".equals(s.type)) equips.add(s); else active.add(s);
        }
        List<Skill> skills = active.isEmpty() ? equips : active;
        if (skills.isEmpty()) {
            toast(onlyClearControl(card) ? "冰吨吨的化解控制只能在你被控时动出来" : "防御牌只能在被打时出");
            return;
        }
        if (skills.size() <= 1) {
            int si = java.util.Arrays.asList(card.skills).indexOf(skills.get(0));
            engine.doPlayerPlay(idx, si);
            return;
        }
        String[] names = new String[skills.size()];
        for (int i = 0; i < skills.size(); i++) names[i] = skills.get(i).text;
        UiKit.choice(this, "选择技能", card.name, names,
            new UiKit.OnChoice() {
                public void onChoice(int which) {
                    Skill sk = skills.get(which);
                    int si = java.util.Arrays.asList(card.skills).indexOf(sk);
                    engine.doPlayerPlay(idx, si);
                }
            }, null);
    }

    /** 小战报：每条一行，最新的在最下面，旧的压暗；手指往上滑能看之前发生的事 */
    private void appendLogRow(String msg) {
        if (logBox == null || msg == null || msg.length() == 0) return;
        int tone = logTone(msg);

        TextView tv = new TextView(this);
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder("▍ ");
        sb.setSpan(new android.text.style.ForegroundColorSpan(tone), 0, 1,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append(msg);
        tv.setText(sb);
        tv.setTextSize(10);
        tv.setTextColor(0xFFE8EEF9);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(2), dp(1), dp(2), dp(1));
        tv.setMaxLines(2);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        logBox.addView(tv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        for (TextView old : logRows) old.setAlpha(0.6f);
        logRows.add(tv);
        while (logRows.size() > LOG_MAX_ROWS) {
            TextView dead = logRows.remove(0);
            logBox.removeView(dead);
        }
        logScroll.post(new Runnable() {
            public void run() { logScroll.fullScroll(View.FOCUS_DOWN); }
        });
    }

    /** 按关键词给战报上色：伤害红、防御蓝、回血绿、控制紫、出局深红、系统灰 */
    private int logTone(String m) {
        if (m.contains("出局") || m.contains("阵亡")) return 0xFFFF5C5C;
        if (m.contains("伤害") || m.contains("掉") || m.contains("扣") || m.contains("打中")
                || m.contains("点到") || m.contains("失去")) return 0xFFFF8B6B;
        if (m.contains("防御") || m.contains("挡") || m.contains("免疫") || m.contains("闪避")
                || m.contains("反弹")) return 0xFF6FB6FF;
        if (m.contains("回血") || m.contains("恢复") || m.contains("治疗") || m.contains("回复"))
            return 0xFF63D68B;
        if (m.contains("被控") || m.contains("冻结") || m.contains("冻僵") || m.contains("控制")
                || m.contains("无法出牌")) return 0xFFC39BFF;
        if (m.contains("【") || m.contains("回合") || m.contains("开始") || m.contains("结束"))
            return 0xFF8E99AC;
        return 0xFFB9C4D6;
    }

    // ===== Host：日志 =====
    @Override
    public void log(final String raw) {
        final String msg = raw;
        runOnUiThread(new Runnable() {
            public void run() {
                appendLogRow(msg);
                sLogText += msg + "\n";
                if (logScroll != null) {
                    logScroll.post(new Runnable() {
                        public void run() { logScroll.fullScroll(View.FOCUS_DOWN); }
                    });
                }
            }
        });
    }

    @Override
    public void post(final Runnable r, long delayMs) {
        handler.postDelayed(new Runnable() {
            public void run() {
                if (game != null && game.paused) {
                    handler.postDelayed(this, 800);  // 暂停中：挂起，稍后重试
                    return;
                }
                r.run();
            }
        }, delayMs);
    }

    /** 按战场区真实高度兜底：目标牌高超过可用空间就缩到放得下，并同步已显示的牌 */
    private void clampBattleToArea(int areaH) {
        if (areaH <= 0) return;
        float bscale = AccountManager.prefs(GameActivity.this, "wz_prefs")
                .getInt("wz_battle_scale", 100) / 100f;
        int wantH = Math.round(dp(120) * bscale);
        int maxH = areaH - dp(8);
        // 空间够（或这次测量明显是布局还没稳定给的小值）就按设置的目标尺寸来，
        // 牌只能因为真的放不下才缩，而且缩过一次之后空间恢复会自动长回去——不会越打越小
        if (maxH >= wantH) { applyBattleCardH(wantH); return; }
        if (maxH < dp(60)) return;   // 测量异常/空间极小：宁可不缩，也不把战场牌缩成小方块
        int newH = Math.min(wantH, maxH);
        // 目标本来就比下限小（用户自己把战场牌调小）就照用户的来
        if (wantH >= dp(96)) newH = Math.max(newH, Math.min(dp(96), maxH));
        applyBattleCardH(newH);
    }

    /** 把战场牌统一改成 newH 高：已显示的牌位一起重排，牌本身不裁不拉 */
    private void applyBattleCardH(int newH) {
        if (newH == battleCardH) return;
        battleCardH = newH;
        battleCardW = Math.max(dp(42), Math.round(newH * 100f / 146f));
        if (battleBox != null) battleBox.setMinimumHeight(battleCardH);
        for (int i = 0; i < battleBox.getChildCount(); i++) {
            View v = battleBox.getChildAt(i);
            ImageView iv = null;
            if (v instanceof ImageView) {
                iv = (ImageView) v;
            } else if (v instanceof FrameLayout && ((FrameLayout) v).getChildCount() > 0
                    && ((FrameLayout) v).getChildAt(0) instanceof ImageView) {
                iv = (ImageView) ((FrameLayout) v).getChildAt(0);
            }
            if (iv == null) continue;
            int w = battleCardW;
            android.graphics.drawable.Drawable d = iv.getDrawable();
            if (d != null && d.getIntrinsicHeight() > 0 && d.getIntrinsicWidth() > 0) {
                w = Math.round(battleCardH * d.getIntrinsicWidth() / (float) d.getIntrinsicHeight());
            }
            if (v instanceof FrameLayout) {
                // 外层 cell 保持整行高度，只改里面牌的大小和 cell 宽度，错位空间不被压掉
                FrameLayout cell = (FrameLayout) v;
                android.view.ViewGroup.LayoutParams cp = cell.getLayoutParams();
                cp.width = w + dp(16);
                cell.setLayoutParams(cp);
                android.view.ViewGroup.LayoutParams ip = iv.getLayoutParams();
                ip.width = w; ip.height = battleCardH;
                iv.setLayoutParams(ip);
            } else {
                android.view.ViewGroup.LayoutParams vp = v.getLayoutParams();
                vp.width = w; vp.height = battleCardH;
                v.setLayoutParams(vp);
            }
        }
    }

    // ===== Host：河流战争掉水 =====
    @Override
    public void cardSunk(Player owner, CardDef card) {
        if (game.mode != 6 || sinkFx == null) return;
        final String id = card.id;
        runOnUiThread(new Runnable() {
            public void run() {
                try { sinkFx.play(id); } catch (Throwable ignored) { }
            }
        });
    }

    // ===== Host：战场 =====
    @Override
    public void showPlay(Player owner, CardDef card, boolean isDef) {
        ImageView iv = new ImageView(this);
        loadCard(iv, card.id); // 实验室自定义牌这里直接用玩家上传的图
        iv.setAdjustViewBounds(true);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        // 横向滚动容器给的宽度约束是“不限”，不能靠 WRAP/adjustViewBounds；
        // 直接按牌图真实比例精确算宽，用固定宽高，View 框贴合比例、不挤方
        int w = battleCardW;
        android.graphics.drawable.Drawable d = iv.getDrawable();
        if (d != null && d.getIntrinsicHeight() > 0 && d.getIntrinsicWidth() > 0) {
            w = Math.round(battleCardH * d.getIntrinsicWidth() / (float) d.getIntrinsicHeight());
        }
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xFF2B3A4A);
        bg.setCornerRadius(dp(6));
        iv.setBackground(bg);
        final int cardW = Math.max(dp(30), w);
        // 拟物托座：牌下面垫一块带厚度的底座（上沿高光、下沿厚边、投影），牌像放在桌上而不是贴图
        android.widget.FrameLayout cell = new android.widget.FrameLayout(this);
        android.graphics.drawable.GradientDrawable seatBg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF33465C, 0xFF16202C});
        seatBg.setCornerRadius(dp(8));
        seatBg.setStroke(dp(1), 0x55BFD8F0);
        cell.setBackground(seatBg);
        cell.setPadding(dp(2), dp(1), dp(2), dp(3));
        cell.setClipToPadding(false);
        if (android.os.Build.VERSION.SDK_INT >= 21) cell.setElevation(dp(4));
        cell.addView(iv, new android.widget.FrameLayout.LayoutParams(cardW, battleCardH));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                cardW + dp(4), battleCardH + dp(4));
        lp.setMargins(dp(10), dp(2), dp(10), dp(2));
        iv.setTag(Integer.valueOf(cardW));
        cell.setTag(Integer.valueOf(cardW));
        battleBox.addView(cell, lp);
        sBattleCards.add(card);
        fitBattleRow();
        if (playFxOn() && owner != null) {
            try { playCardFly(owner, card, cell); } catch (Throwable ignored) {}
        }
        // 拖拉机、屎一样的铲车共用同一个载具音效：出牌就响，打没打出伤害、牌有没有被滑飞都照放
        if (card != null && ("tuolaji".equals(card.id) || "chanche".equals(card.id))) {
            try { sfx("spade"); } catch (Throwable ignored) {}
        }
        if (isDef && fxOn() && owner != null) {
            try { playShieldRing(owner, defKindOf(card)); } catch (Throwable ignored) {}
        }
        // 装备穿戴：牌位一圈金环收紧 + 轻上扬，跟伤害飘字区分开（等布局完成再取坐标）
        if (fxOn() && owner != null && hasEquip(card)) {
            handler.postDelayed(new Runnable() {
                public void run() { try { playEquipRing(iv); } catch (Throwable ignored) {} }
            }, 80);
        }
    }

    /**
     * 战场牌排一行会越出屏幕（秦军一回合出三张最明显，第 2、3 张直接排到屏幕外）。
     * 这里把整行压进可视宽度，并滚到最新一张，保证牌永远在屏幕里。
     */
    private void fitBattleRow() {
        battleBox.post(new Runnable() {
            public void run() {
                if (battleBox == null || battleBox.getChildCount() == 0) return;
                // 牌按设置的大小显示，宽度不够就横向滚动到最新一张，绝不为了塞下而缩小
                android.view.ViewParent par = battleBox.getParent();
                if (par instanceof android.widget.HorizontalScrollView) {
                    android.widget.HorizontalScrollView hs = (android.widget.HorizontalScrollView) par;
                    if (battleBox.getWidth() > hs.getWidth()) {
                        hs.smoothScrollTo(battleBox.getWidth(), 0);
                    }
                }
            }
        });
    }

    @Override
    public void clearBattle() {
        battleBox.removeAllViews();
        sBattleCards.clear();
    }

    /** 操场草坪：牌被大风吹飞——从被吹者位置飞出屏幕 */
    @Override
    public void blowCardsAway(final Player owner, final java.util.List<CardDef> cards) {
        if (cards == null || cards.isEmpty()) return;
        runOnUiThread(new Runnable() {
            public void run() {
                if (fxLayer == null) return;
                try { flyCards(owner, cards); } catch (Throwable ignored) { }
            }
        });
    }

    /** 小苏打滑飞：出牌动画开启时，牌从出手位置加速滑出屏幕边缘 */
    @Override
    public void slideAway(final Player owner, final CardDef card) {
        if (!playFxOn()) return;
        runOnUiThread(new Runnable() {
            public void run() {
                if (fxLayer == null || card == null) return;
                try { playSlideOff(owner, card); } catch (Throwable ignored) { }
            }
        });
    }

    private void playSlideOff(Player owner, CardDef card) {
        int[] base = new int[2];
        fxLayer.getLocationInWindow(base);
        View src = playerAnchor(owner);
        int[] sp = new int[2];
        src.getLocationInWindow(sp);
        float sw = Math.max(dp(40), src.getWidth());
        float sh = Math.max(dp(28), src.getHeight());
        final float sx = sp[0] - base[0] + sw / 2f;
        final float sy = sp[1] - base[1] + sh / 2f;

        final int pw = battleCardW, ph = battleCardH;
        final int screenW = getResources().getDisplayMetrics().widthPixels;

        final ImageView phantom = new ImageView(this);
        loadCard(phantom, card.id);
        phantom.setScaleType(ImageView.ScaleType.CENTER_CROP);
        android.graphics.drawable.GradientDrawable pbg = new android.graphics.drawable.GradientDrawable();
        pbg.setColor(0xFF2B3A4A);
        pbg.setCornerRadius(dp(6));
        phantom.setBackground(pbg);
        phantom.setLayoutParams(new android.widget.FrameLayout.LayoutParams(pw, ph));
        phantom.setClickable(false);

        final float x0 = sx - pw / 2f;
        final float y0 = sy - ph / 2f;
        phantom.setX(x0);
        phantom.setY(y0);
        phantom.setRotation(-10f);
        fxLayer.addView(phantom);

        final float exitX = screenW + pw;
        final float exitY = y0 + dp(30);
        android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(560);
        va.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(android.animation.ValueAnimator a) {
                float t = (float) a.getAnimatedValue();
                float e = t * t; // 加速滑出
                phantom.setX(x0 + (exitX - x0) * e);
                phantom.setY(y0 + (exitY - y0) * e);
                phantom.setRotation(-10f + 22f * e);
                if (t > 0.7f) phantom.setAlpha(1f - (t - 0.7f) / 0.3f);
            }
        });
        va.start();
        handler.postDelayed(new Runnable() {
            public void run() { fxLayer.removeView(phantom); }
        }, 620);
    }

    private void flyCards(Player owner, java.util.List<CardDef> cards) {
        int[] base = new int[2];
        fxLayer.getLocationInWindow(base);
        View src = playerAnchor(owner);
        int[] sp = new int[2];
        src.getLocationInWindow(sp);
        float sw = Math.max(dp(40), src.getWidth());
        float sh = Math.max(dp(28), src.getHeight());
        float sx = sp[0] - base[0] + sw / 2f;
        float sy = sp[1] - base[1] + sh / 2f;

        final int w = dp(52), h = dp(76);
        final int screenW = getResources().getDisplayMetrics().widthPixels;
        final int screenH = getResources().getDisplayMetrics().heightPixels;

        for (int k = 0; k < cards.size(); k++) {
            final CardDef c = cards.get(k);
            if (c == null) continue;
            final ImageView iv = new ImageView(this);
            loadCard(iv, c.id);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(w, h);
            iv.setLayoutParams(lp);
            final float startX = sx - w / 2f + (k == 0 ? -dp(26) : dp(22));
            final float startY = sy - h / 2f + (k == 0 ? -dp(8) : dp(10));
            iv.setX(startX);
            iv.setY(startY);
            final float rot0 = cards.size() > 1 ? (k == 0 ? -16f : 18f) : 10f;
            iv.setRotation(rot0);
            iv.setAlpha(1f);
            iv.setClickable(false);
            fxLayer.addView(iv);

            // 落叶式漂移：先被风掀起、左右摇摆着慢慢往下飘，飘到右下角附近再滑出屏幕
            final float dir = (k % 2 == 0) ? -1f : 1f;
            final float tx = screenW * (0.76f + 0.10f * (k % 2)) + dp(4);
            final float ty = screenH * (0.74f + 0.10f * ((k + 1) % 2));
            final float phase = (float) (k * 1.7f) + 0.6f;
            final float sway = dp(34) + k * dp(8);
            final float lift = dp(66) + k * dp(14);
            final long dur = 2100 + k * 220L;

            android.animation.ValueAnimator va =
                    android.animation.ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(dur);
            va.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(android.animation.ValueAnimator a) {
                    float t = (float) a.getAnimatedValue();
                    float fallEnd = 0.76f;
                    if (t <= fallEnd) {
                        // 飘落段：缓出下坠 + 正弦摇摆 + 抛物线般的上飘再落
                        float u = t / fallEnd;
                        float e = 1f - (float) Math.pow(1f - u, 1.8f);
                        float x = startX + (tx - startX) * e
                                + (float) Math.sin(u * Math.PI * 2.6f + phase) * sway * (1f - u * 0.55f);
                        float y = startY + (ty - startY) * e
                                - (float) Math.sin(u * Math.PI) * lift;
                        iv.setX(x);
                        iv.setY(y);
                        iv.setRotation(rot0 + dir * 190f * e);
                        float sc = 1f - 0.045f * (float) Math.sin(u * Math.PI * 3.2f + phase);
                        iv.setScaleX(sc);
                        iv.setScaleY(1f);
                    } else {
                        // 收尾：从右下角附近加速滑出屏幕
                        float u = (t - fallEnd) / (1f - fallEnd);
                        float e = u * u;
                        iv.setX(tx + (screenW + w * 2.2f - tx) * e);
                        iv.setY(ty + screenH * 0.34f * e);
                        iv.setRotation(rot0 + dir * (190f + 210f * e));
                        iv.setAlpha(1f - 0.25f * e);
                    }
                }
            });
            va.start();

            handler.postDelayed(new Runnable() {
                public void run() { fxLayer.removeView(iv); }
            }, dur + 80);
        }
    }

    /** 起飞位置：自己的牌从手牌区飞，别人的从他在顶部玩家栏的位置飞 */
    private View playerAnchor(Player owner) {
        if (owner != null && !owner.isAI && !owner.isRemote && handBox != null
                && handBox.getWidth() > 0) {
            return handBox;
        }
        if (playersBox != null) {
            for (int i = 0; i < playersBox.getChildCount(); i++) {
                View ch = playersBox.getChildAt(i);
                if (ch.getTag() == owner) return ch;
            }
        }
        return playersBox != null ? playersBox : fxLayer;
    }

    private int fxLive = 0;
    /** 已经被打过一次定身标记的人，避免每帧重复播 */
    private final java.util.HashSet<Player> ctrlMarked = new java.util.HashSet<>();

    /** 伤害/回血飘字：负数=回血（绿 +N），正数=受伤（红 -N），大伤害字号更大 */
    @Override
    public void floatDamage(final Player target, final int amount) {
        if (!fxOn() || amount == 0) return;
        final boolean heal = amount < 0;
        final int val = Math.abs(amount);
        // 字号档位：轻 1.0 / 中 1.2 / 重 1.5 / 回血 1.15
        final float sc = heal ? 1.15f : (val >= 5 ? 1.5f : val >= 3 ? 1.2f : 1.0f);
        runOnUiThread(new Runnable() {
            public void run() {
                if (heal) {
                    showFloatText(target, "+" + val, 0xFF5FE08A, sc);
                    try { playHealDots(playerAnchor(target)); } catch (Throwable ignored) {}
                } else showFloatText(target, "-" + val, 0xFFFF6B52, sc);
            }
        });
    }

    private void showFloatText(Player p, String text, int color, float scale) {
        showFloatTextAt(playerAnchor(p), text, color, scale);
    }

    private void showFloatTextAt(View anchor, String text, int color, float scale) {
        if (fxLayer == null || fxLive >= 6) return;
        int[] base = new int[2];
        fxLayer.getLocationInWindow(base);
        float cx = fxLayer.getWidth() / 2f;
        float cy = fxLayer.getHeight() / 3f;
        if (anchor != null && anchor.getWidth() > 0) {
            int[] loc = new int[2];
            anchor.getLocationInWindow(loc);
            cx = loc[0] - base[0] + anchor.getWidth() / 2f;
            cy = loc[1] - base[1] + anchor.getHeight() / 2f;
        }
        final android.widget.TextView tv = new android.widget.TextView(this);
        tv.setText(text);
        tv.setTextSize(17 * scale);
        tv.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        tv.setTextColor(color);
        tv.setShadowLayer(dp(3), 0, dp(1), 0xCC000000);
        tv.setGravity(Gravity.CENTER);
        int w = dp(96), h = dp(44);
        tv.setLayoutParams(new android.widget.FrameLayout.LayoutParams(w, h));
        tv.setX(cx - w / 2f);
        tv.setY(cy - h / 2f);
        tv.setClickable(false);
        // 入场弹跳：0.7 → 1.15 → 1.0，先弹一下再上浮
        tv.setScaleX(0.7f);
        tv.setScaleY(0.7f);
        fxLayer.addView(tv);
        fxLive++;
        tv.animate().scaleX(1.15f).scaleY(1.15f).setDuration(70).withEndAction(new Runnable() {
            public void run() {
                tv.animate().scaleX(1f).scaleY(1f).setDuration(70).start();
            }
        }).start();
        tv.animate().setStartDelay(120).translationY(-dp(44)).alpha(0f).setDuration(500)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        handler.postDelayed(new Runnable() {
            public void run() {
                fxLive = Math.max(0, fxLive - 1);
                try { fxLayer.removeView(tv); } catch (Throwable ignored) {}
            }
        }, 660);
    }

    /** 防御类型：0 格挡 / 1 软防 / 2 闪避 */
    private int defKindOf(CardDef card) {
        if (card == null) return 0;
        for (Skill s : card.skills) {
            if (!"def".equals(s.type)) continue;
            if ("dodge".equals(s.defMode)) return 2;
            if (s.dmg > 0 || s.eleBlock != null || s.defOnly != null) return 0;
        }
        return 1;
    }

    /** 防御护罩：格挡=蓝白盾环+火星，软防=灰蓝波纹内收，闪避=侧身让位+残影+Miss */
    private void playShieldRing(Player p, int kind) {
        if (fxLayer == null) return;
        int[] base = new int[2];
        fxLayer.getLocationInWindow(base);
        float cx = fxLayer.getWidth() / 2f;
        float cy = fxLayer.getHeight() / 3f;
        View anchor = playerAnchor(p);
        if (anchor != null && anchor.getWidth() > 0) {
            int[] loc = new int[2];
            anchor.getLocationInWindow(loc);
            cx = loc[0] - base[0] + anchor.getWidth() / 2f;
            cy = loc[1] - base[1] + anchor.getHeight() / 2f;
        }

        if (kind == 2) {
            // 闪避：目标侧身让开 + 残影淡出 + 蓝色 Miss
            if (anchor != null) {
                try {
                    anchor.animate().translationX(dp(18)).setDuration(90).withEndAction(new Runnable() {
                        public void run() {
                            anchor.animate().translationX(0f).setDuration(140).start();
                        }
                    }).start();
                } catch (Throwable ignored) {}
            }
            int gw = dp(64), gh = dp(48);
            View ghost = new View(this);
            android.graphics.drawable.GradientDrawable gb = new android.graphics.drawable.GradientDrawable();
            gb.setCornerRadius(dp(8));
            gb.setColor(0x3A8AC6FF);
            ghost.setBackground(gb);
            ghost.setLayoutParams(new android.widget.FrameLayout.LayoutParams(gw, gh));
            ghost.setX(cx - gw / 2f);
            ghost.setY(cy - gh / 2f);
            ghost.setAlpha(0.55f);
            ghost.setClickable(false);
            fxLayer.addView(ghost);
            ghost.animate().x(cx - gw / 2f + dp(22)).alpha(0f).setDuration(260).start();
            handler.postDelayed(new Runnable() { public void run() {
                try { fxLayer.removeView(ghost); } catch (Throwable ignored) {}
            } }, 300);
            showFloatTextAt(anchor, "Miss", 0xFF6FB6FF, 1.15f);
            return;
        }

        final boolean block = kind == 0;
        final int size = dp(block ? 80 : 96);
        final View ring = new View(this);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        if (block) {
            bg.setStroke(dp(4), 0xEEEAF4FF);
            bg.setColor(0x3390C4FF);
        } else {
            bg.setStroke(dp(2), 0xBB7E93AD);
            bg.setColor(0x1A7E93AD);
        }
        ring.setBackground(bg);
        ring.setLayoutParams(new android.widget.FrameLayout.LayoutParams(size, size));
        ring.setX(cx - size / 2f);
        ring.setY(cy - size / 2f);
        ring.setClickable(false);
        fxLayer.addView(ring);

        if (block) {
            // 格挡：盾环快胀后收回，四角火星向外溅
            ring.setScaleX(0.5f); ring.setScaleY(0.5f); ring.setAlpha(1f);
            ring.animate().scaleX(1.18f).scaleY(1.18f).alpha(0f).setDuration(260)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
            handler.postDelayed(new Runnable() { public void run() {
                try { fxLayer.removeView(ring); } catch (Throwable ignored) {}
            } }, 300);
            for (int i = 0; i < 5; i++) {
                final double ang = Math.toRadians(-90 + i * 45 + (i % 2 == 0 ? 12 : -12));
                final View spark = new View(this);
                android.graphics.drawable.GradientDrawable sb = new android.graphics.drawable.GradientDrawable();
                sb.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                sb.setColor(i % 2 == 0 ? 0xFFFFE6A8 : 0xFFFFF2CC);
                spark.setBackground(sb);
                int ss = dp(4);
                spark.setLayoutParams(new android.widget.FrameLayout.LayoutParams(ss, ss));
                spark.setX(cx - ss / 2f);
                spark.setY(cy - ss / 2f);
                spark.setAlpha(1f);
                spark.setClickable(false);
                fxLayer.addView(spark);
                spark.animate().x(cx - ss / 2f + (float) (Math.cos(ang) * dp(46)))
                        .y(cy - ss / 2f + (float) (Math.sin(ang) * dp(46)))
                        .alpha(0f).setDuration(240)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
                handler.postDelayed(new Runnable() { public void run() {
                    try { fxLayer.removeView(spark); } catch (Throwable ignored) {}
                } }, 270);
            }
        } else {
            // 软防：波纹从外向内收，收完淡掉（不弹开，表现"卸掉力道"）
            ring.setScaleX(1.22f); ring.setScaleY(1.22f); ring.setAlpha(0.95f);
            ring.animate().scaleX(0.86f).scaleY(0.86f).alpha(0f).setDuration(300)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
            handler.postDelayed(new Runnable() { public void run() {
                try { fxLayer.removeView(ring); } catch (Throwable ignored) {}
            } }, 340);
        }
    }

    /** 这张牌是不是装备/穿戴类 */
    private boolean hasEquip(CardDef card) {
        if (card == null) return false;
        for (Skill s : card.skills) if ("equip".equals(s.type)) return true;
        return false;
    }

    /** 装备穿戴：一圈金环由外向内收紧，同时牌位轻上扬再落定 */
    private void playEquipRing(final View card) {
        if (fxLayer == null || card == null || card.getWidth() <= 0) return;
        int[] base = new int[2];
        fxLayer.getLocationInWindow(base);
        int[] loc = new int[2];
        card.getLocationInWindow(loc);
        float cx = loc[0] - base[0] + card.getWidth() / 2f;
        float cy = loc[1] - base[1] + card.getHeight() / 2f;
        int size = Math.max(dp(56), Math.round(Math.max(card.getWidth(), card.getHeight()) * 1.35f));
        final View ring = new View(this);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        bg.setStroke(dp(3), 0xFFF5C86B);
        bg.setColor(0x00FFFFFF);
        ring.setBackground(bg);
        ring.setLayoutParams(new android.widget.FrameLayout.LayoutParams(size, size));
        ring.setX(cx - size / 2f);
        ring.setY(cy - size / 2f);
        ring.setScaleX(1.35f);
        ring.setScaleY(1.35f);
        ring.setAlpha(0.95f);
        ring.setClickable(false);
        fxLayer.addView(ring);
        ring.animate().scaleX(1f).scaleY(1f).alpha(0f).setDuration(300)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        handler.postDelayed(new Runnable() {
            public void run() { try { fxLayer.removeView(ring); } catch (Throwable ignored) {} }
        }, 330);
        try {
            card.animate().translationY(-dp(6)).setDuration(100).withEndAction(new Runnable() {
                public void run() { card.animate().translationY(0f).setDuration(130).start(); }
            }).start();
        } catch (Throwable ignored) {}
    }

    /** 回血：绿色光点自下滑上浮并淡出，配合 +N 飘字 */
    private void playHealDots(View anchor) {
        if (fxLayer == null) return;
        int[] base = new int[2];
        fxLayer.getLocationInWindow(base);
        float cx = fxLayer.getWidth() / 2f, cy = fxLayer.getHeight() / 3f;
        if (anchor != null && anchor.getWidth() > 0) {
            int[] loc = new int[2];
            anchor.getLocationInWindow(loc);
            cx = loc[0] - base[0] + anchor.getWidth() / 2f;
            cy = loc[1] - base[1] + anchor.getHeight() * 0.7f;
        }
        for (int i = 0; i < 4; i++) {
            final View dot = new View(this);
            android.graphics.drawable.GradientDrawable db = new android.graphics.drawable.GradientDrawable();
            db.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            db.setColor(0xFF5FE08A);
            dot.setBackground(db);
            int ds = dp(5);
            dot.setLayoutParams(new android.widget.FrameLayout.LayoutParams(ds, ds));
            float ox = ((i % 2 == 0) ? -1 : 1) * dp(6 + i * 4);
            dot.setX(cx - ds / 2f + ox);
            dot.setY(cy - ds / 2f);
            dot.setAlpha(0.9f);
            dot.setClickable(false);
            fxLayer.addView(dot);
            dot.animate().y(cy - dp(34 + i * 6) - ds / 2f).alpha(0f)
                    .setStartDelay(i * 45L).setDuration(420)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
            handler.postDelayed(new Runnable() {
                public void run() { try { fxLayer.removeView(dot); } catch (Throwable ignored) {} }
            }, 520);
        }
    }

    /** 被控：坐位蒙一层紫灰 + 紫环 + 两条定身横杠，一眼看出这人动不了 */
    private void playControlMark(View anchor) {
        if (fxLayer == null || anchor == null || anchor.getWidth() <= 0) return;
        int[] base = new int[2];
        fxLayer.getLocationInWindow(base);
        int[] loc = new int[2];
        anchor.getLocationInWindow(loc);
        final float cx = loc[0] - base[0] + anchor.getWidth() / 2f;
        final float cy = loc[1] - base[1] + anchor.getHeight() / 2f;
        final int w = anchor.getWidth(), h = anchor.getHeight();
        final View layer = new View(this);
        android.graphics.drawable.GradientDrawable lb = new android.graphics.drawable.GradientDrawable();
        lb.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        lb.setColor(0x449B7BDA);
        lb.setStroke(dp(3), 0xCC9B7BDA);
        layer.setBackground(lb);
        int size = Math.max(w, h) + dp(18);
        layer.setLayoutParams(new android.widget.FrameLayout.LayoutParams(size, size));
        layer.setX(cx - size / 2f);
        layer.setY(cy - size / 2f);
        layer.setScaleX(0.8f); layer.setScaleY(0.8f);
        layer.setAlpha(0f);
        layer.setClickable(false);
        fxLayer.addView(layer);
        layer.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(180).start();
        // 1.4s 后收回，靠状态标签继续提示「被控」
        handler.postDelayed(new Runnable() {
            public void run() {
                layer.animate().scaleX(1.25f).scaleY(1.25f).alpha(0f).setDuration(260).start();
                handler.postDelayed(new Runnable() { public void run() {
                    try { fxLayer.removeView(layer); } catch (Throwable ignored) {}
                } }, 300);
            }
        }, 1400);
        // 两条横杠：像被绑住
        for (int i = 0; i < 2; i++) {
            final View bar = new View(this);
            android.graphics.drawable.GradientDrawable bb = new android.graphics.drawable.GradientDrawable();
            bb.setCornerRadius(dp(2));
            bb.setColor(0xDD9B7BDA);
            bar.setBackground(bb);
            bar.setLayoutParams(new android.widget.FrameLayout.LayoutParams(dp(34), dp(3)));
            bar.setX(cx - dp(17));
            bar.setY(cy + (i == 0 ? -dp(7) : dp(5)));
            bar.setAlpha(0.95f);
            bar.setClickable(false);
            fxLayer.addView(bar);
            handler.postDelayed(new Runnable() { public void run() {
                try { fxLayer.removeView(bar); } catch (Throwable ignored) {}
            } }, 1700);
        }
    }


    private int killIdx = 0;
    /** 音效分组：同组随机轮播，避免同一张牌每次都一样 */
    private static final java.util.HashMap<String, String[]> SFX_GROUPS = new java.util.HashMap<String, String[]>();
    static {
        SFX_GROUPS.put("whale", new String[]{"sfx_whale1", "sfx_whale2"});
        SFX_GROUPS.put("whale_angry", new String[]{"sfx_whale_angry1", "sfx_whale_angry2"});
        SFX_GROUPS.put("qiche", new String[]{"sfx_qiche1", "sfx_qiche2"});
        SFX_GROUPS.put("cat", new String[]{"sfx_cat1", "sfx_cat2"});
        SFX_GROUPS.put("mouse", new String[]{"sfx_mouse1", "sfx_mouse2"});
        SFX_GROUPS.put("suda", new String[]{"sfx_suda1", "sfx_suda2"});
        SFX_GROUPS.put("tieshui", new String[]{"sfx_tieshui1", "sfx_tieshui2"});
        SFX_GROUPS.put("football", new String[]{"sfx_football1", "sfx_football2"});
        SFX_GROUPS.put("zuqiuwang", new String[]{"sfx_zuqiuwang1", "sfx_zuqiuwang2"});
        SFX_GROUPS.put("ball_hit", new String[]{"sfx_ball_hit1", "sfx_ball_hit2", "sfx_ball_hit3", "sfx_ball_hit4"});
        SFX_GROUPS.put("wolf", new String[]{"sfx_wolf1", "sfx_wolf2"});
        SFX_GROUPS.put("brush", new String[]{"sfx_brush1", "sfx_brush2"});
        SFX_GROUPS.put("qishui", new String[]{"sfx_qishui1", "sfx_qishui2"});
        SFX_GROUPS.put("bianpao", new String[]{"sfx_bianpao1", "sfx_bianpao2"});
        SFX_GROUPS.put("shoulei", new String[]{"sfx_shoulei1", "sfx_shoulei2", "sfx_shoulei3"});
        SFX_GROUPS.put("ctrl", new String[]{"sfx_ctrl1", "sfx_ctrl2", "sfx_ctrl3"});
        // 拖拉机 / 屎一样的铲车共用同一组载具引擎音（素材就绪后替换为专用发动音）
        SFX_GROUPS.put("jiajia", new String[]{"sfx_qiche1", "sfx_qiche2"});
    }
    /** 命中/受击音效轮播序号：同类多版轮流播，连打时不会一直重复同一个 */
    private int hitRot = 0;
    private int defRot = 0;

    /** 路灯 / 显卡：把对方一手牌以卡面图片直接摊在屏幕上（标题按出牌名区分） */
    @Override
    public void showEnemyHand(final Player p) { showEnemyHand(p, "路灯", null); }

    @Override
    public void showEnemyHand(final Player p, final String source) { showEnemyHand(p, source, null); }

    @Override
    public void showEnemyHand(final Player p, final String source, final Runnable onClose) {
        if (p == null || rootFrame == null) { if (onClose != null) onClose.run(); return; }
        // 只摊对手的牌：自己或 AI 的手牌不弹
        if (!p.isAI && !game.players.isEmpty() && p == game.players.get(0)) {
            if (onClose != null) onClose.run(); return;
        }
        final android.widget.FrameLayout layer = new android.widget.FrameLayout(this);
        layer.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT));

        android.view.View scrim = new android.view.View(this);
        scrim.setBackgroundColor(0xCC060E18);
        layer.addView(scrim, new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF13324C, 0xFF0A1826});
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), 0xFF5DADE2);
        box.setBackground(bg);
        box.setPadding(dp(16), dp(12), dp(16), dp(14));

        TextView title = new TextView(this);
        boolean lamp = source == null || "路灯".equals(source);
        title.setText(lamp ? ("路灯照亮 · " + p.name + " 的手牌")
                : (source + " · 偷看 " + p.name + " 的手牌"));
        title.setTextColor(0xFFFFC46B);
        title.setTextSize(15f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        box.addView(title);

        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(10), 0, dp(6));
        boolean any = false;
        for (CardDef c : p.hand) {
            if (c == null) continue;
            any = true;
            ImageView iv = new ImageView(this);
            loadCard(iv, c.id);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(72), dp(104));
            ilp.rightMargin = dp(8);
            iv.setLayoutParams(ilp);
            row.addView(iv);
        }
        if (!any) {
            TextView empty = new TextView(this);
            empty.setText("对方手上没牌");
            empty.setTextColor(0xFFE8F2FA);
            empty.setTextSize(13f);
            empty.setPadding(0, dp(14), 0, dp(14));
            row.addView(empty);
        }
        hs.addView(row);
        box.addView(hs);

        TextView tip = new TextView(this);
        tip.setText(lamp ? "控他 1 回合 · 看完点关闭" : "只看不控 · 看完点关闭");
        tip.setTextColor(0xFF9FD0F0);
        tip.setTextSize(11f);
        box.addView(tip);

        // 关闭按钮：看完才继续出牌流程，避免看牌时回合/AI 自己往下走
        android.widget.TextView closeBtn = UiKit.primary(this, "关闭");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        clp.topMargin = dp(10);
        closeBtn.setLayoutParams(clp);
        box.addView(closeBtn);

        android.widget.FrameLayout.LayoutParams blp = new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.CENTER;
        blp.leftMargin = dp(16);
        blp.rightMargin = dp(16);
        layer.addView(box, blp);

        final boolean[] done = {false};
        final Runnable kill = new Runnable() {
            public void run() {
                if (done[0]) return;
                done[0] = true;
                if (layer.getParent() != null) rootFrame.removeView(layer);
                if (onClose != null) onClose.run();
            }
        };
        closeBtn.setOnClickListener(new android.view.View.OnClickListener() {
            public void onClick(android.view.View v) { kill.run(); }
        });
        box.setOnClickListener(new android.view.View.OnClickListener() {
            public void onClick(android.view.View v) { /* 点卡片区域不关窗，避免误触 */ }
        });
        layer.setOnClickListener(new android.view.View.OnClickListener() {
            public void onClick(android.view.View v) { kill.run(); }
        });
        box.setScaleX(0.92f); box.setScaleY(0.92f); box.setAlpha(0f);
        rootFrame.addView(layer);
        layer.setAlpha(0f);
        layer.animate().alpha(1f).setDuration(140).start();
        box.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(180).start();
    }

    public void sfx(String type) {
        if (!soundOn || soundPool == null) return;
        if (!sfxNewOn) {
            // 新版音效关掉：只用原来那三声，专属音一律不出声（跟老版本听感一致）
            if ("hit".equals(type) || "hit_phys".equals(type) || "hit_magic".equals(type)
                    || "truedmg".equals(type) || (type != null && type.startsWith("g:"))) {
                Integer o = sfxIds.get("old_hit" + (1 + oldHitRot % 2));
                oldHitRot++;
                if (o != null) playSound(o, 1f);
                return;
            }
            if ("defend".equals(type) || "defend_block".equals(type)) {
                Integer o = sfxIds.get("old_defend");
                if (o != null) playSound(o, 0.8f);
                return;
            }
            if ("defend_soft".equals(type) || "defend_dodge".equals(type)) {
                Integer o = sfxIds.get("old_defend");
                if (o != null) playSound(o, 0.8f);
                return;
            }
            if (type != null && type.startsWith("sfx_")) return;
        }
        Integer id = null; float vol = 1f;
        if ("hit".equals(type) || "hit_phys".equals(type)) {
            id = sfxIds.get("hit_phys" + (1 + hitRot % 4));
            hitRot++;
            vol = 1f;
        } else if ("hit_magic".equals(type)) {
            id = sfxIds.get("hit_magic" + (1 + hitRot % 4));
            hitRot++;
            vol = 1f;
        } else if ("defend".equals(type) || "defend_block".equals(type)) {
            id = sfxIds.get("defend_block" + (1 + defRot % 3));
            defRot++;
            vol = 0.8f;
        } else if ("defend_soft".equals(type)) {
            id = sfxIds.get("defend_soft" + (1 + defRot % 3));
            defRot++;
            vol = 0.8f;
        } else if ("defend_dodge".equals(type)) {
            id = sfxIds.get("defend_dodge" + (1 + defRot % 3));
            defRot++;
            vol = 0.8f;
        } else if ("truedmg".equals(type)) {
            id = sfxIds.get("sfx_truedmg" + (1 + hitRot % 3));
            hitRot++;
            vol = 1f;
        } else if (type != null && type.startsWith("g:")) {
            // 分组播放：同组多版随机挑一个，避免同一张牌每次都一模一样
            String[] pool = SFX_GROUPS.get(type.substring(2));
            if (pool != null && pool.length > 0) {
                id = sfxIds.get(pool[(int) (Math.random() * pool.length)]);
            }
            vol = 1f;
        } else if (type != null && type.startsWith("sfx_") && sfxIds.containsKey(type)) {
            id = sfxIds.get(type);
            vol = 1f;
        } else if ("kill".equals(type)) {
            killIdx = (killIdx % 5) + 1;
            id = sfxIds.get("kill" + killIdx);
            vol = 1f;
        } else if ("win".equals(type)) {
            id = sfxIds.get("win");
            vol = 1f;
        } else if ("start".equals(type)) {
            id = sfxIds.get("start");
            vol = 0.8f;
        } else if ("crazy".equals(type)) {
            id = sfxIds.get("crazy");
            vol = 1f;
        } else if ("drive_play".equals(type)) {
            id = sfxIds.get("drive_play");
            vol = 1f;
        } else if ("dolphin".equals(type)) {
            id = sfxIds.get("dolphin");
            vol = 0.95f;
        } else if ("drive_fail".equals(type)) {
            id = sfxIds.get("drive_fail");
            vol = 1f;
        } else if ("spade".equals(type)) {
            id = sfxIds.get("spade");
            vol = 1f;
        } else if ("chanche_red".equals(type)) {
            id = sfxIds.get("chanche_red");
            vol = 1f;
        } else if ("win_error".equals(type)) {
            id = sfxIds.get("win_error");
            vol = 0.95f;
        } else if ("win_hw_fail".equals(type)) {
            playRaw(R.raw.win_hw_fail, 1f);
            return;
        } else if ("dianwaimai_ok".equals(type)) {
            if (soundOn) playRaw(R.raw.dianwaimai_ok, 0.95f);
            return;
        }
        if (id != null) playSound(id, vol);
    }

    /** 播放一条 SoundPool 短音效，并登记流号供切后台时统一停止 */
    private void playSound(int soundId, float vol) {
        if (soundPool == null) return;
        try {
            int sid = soundPool.play(soundId, vol, vol, 1, 0, 1f);
            activeSfx.add(Integer.valueOf(sid));
        } catch (Throwable ignored) {}
    }

    /** 直接播一条 raw 音频（不经 SoundPool，避免某些机型解码失败导致没声） */
    public void playRaw(int res, float vol) {
        try {
            final MediaPlayer mp = MediaPlayer.create(this, res);
            if (mp == null) return;
            mp.setVolume(vol, vol);
            rawMps.add(mp);
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                public void onCompletion(MediaPlayer m) {
                    try { m.release(); } catch (Throwable ignored) {}
                    rawMps.remove(m);
                }
            });
            mp.start();
        } catch (Throwable ignored) {
        }
    }

    private boolean chaosBgmOn = false;

    // ===== 广播控制器：控住人时切《运动员进行曲》，全解控再切回来 =====
    private MediaPlayer marchBgm;
    private boolean marchOn;

    /** 统一停掉所有对局音乐：普通BGM和运动员进行曲都停止释放并置空，保证回主菜单后不再响 */
    private void stopAllBgm() {
        if (bgm != null) {
            try { bgm.stop(); } catch (Exception ignored) {}
            try { bgm.release(); } catch (Exception ignored) {}
            bgm = null;
        }
        if (marchBgm != null) {
            try { marchBgm.stop(); } catch (Exception ignored) {}
            try { marchBgm.release(); } catch (Exception ignored) {}
            marchBgm = null;
        }
        marchOn = false;
    }

    /** 当前对局应使用的循环 BGM 资源：疯狂段 / 排球模式 / 普通 */
    private int currentBgmRes() {
        if (chaosBgmOn) return R.raw.chaos_bgm;
        if (game != null && game.mode == 6) return R.raw.river_bgm;
        return R.raw.bgm;
    }

    /** 记录暂停前的 BGM 播放位置，供回来接着放 */
    private void snapshotBgmPos() {
        try { if (bgm != null) bgmPos = bgm.getCurrentPosition(); } catch (Throwable ignored) {}
    }
    private void snapshotMarchPos() {
        try { if (marchBgm != null) marchPos = marchBgm.getCurrentPosition(); } catch (Throwable ignored) {}
    }

    /** 对局 BGM 淡入：0 音量起步，400ms 内渐到 0.5（仅新实例/首次起播调用） */
    private void fadeInBgm(final MediaPlayer target) {
        if (target == null) return;
        try { target.setVolume(0f, 0f); } catch (Throwable ignored) {}
        final MediaPlayer mp = target;
        final int steps = 6;
        final long stepMs = 400 / steps;
        for (int i = 1; i <= steps; i++) {
            final float v = 0.5f * i / steps;
            handler.postDelayed(new Runnable() {
                public void run() { if (mp != null) try { mp.setVolume(v, v); } catch (Throwable ignored) {} }
            }, stepMs * i);
        }
    }

    /** 退出对局：普通 BGM 与进行曲先淡出约 300ms，再真正 finish，避免戛然而止 */
    private void fadeOutBgmThenFinish() {
        final MediaPlayer b = bgm;
        final MediaPlayer m = marchBgm;
        final int steps = 6;
        final long stepMs = 300 / steps;
        for (int i = 1; i <= steps; i++) {
            final float v = 0.5f * (1 - (float) i / steps);
            handler.postDelayed(new Runnable() {
                public void run() {
                    if (b != null) try { b.setVolume(v, v); } catch (Throwable ignored) {}
                    if (m != null) try { m.setVolume(v, v); } catch (Throwable ignored) {}
                }
            }, stepMs * i);
        }
        handler.postDelayed(new Runnable() {
            public void run() { GameActivity.super.finish(); }
        }, 320);
    }

    @Override
    public void finish() {
        fadeOutBgmThenFinish();
    }

    /** 续播普通 BGM：优先复用旧实例从暂停位置接着放；实例失效才重建并回到记录位置 */
    private void resumeBgm() {
        if (activityDestroyed || !musicOn) return;
        if (game != null && game.gameOver) return;
        MediaPlayer mp = bgm;
        if (mp == null) {
            mp = MediaPlayer.create(getApplicationContext(), currentBgmRes());
            if (mp != null) {
                mp.setLooping(true);
                mp.setVolume(0f, 0f);
                if (bgmPos > 0) mp.seekTo(bgmPos);
                mp.start();
                fadeInBgm(mp);
                bgmFadedIn = true;
            }
            bgm = mp;
            return;
        }
        try {
            if (bgmPos > 0) mp.seekTo(bgmPos);
            mp.start();
            if (!bgmFadedIn) { fadeInBgm(mp); bgmFadedIn = true; }
        } catch (Throwable t) {
            try { mp.release(); } catch (Throwable ignored) {}
            mp = MediaPlayer.create(getApplicationContext(), currentBgmRes());
            if (mp != null) {
                mp.setLooping(true);
                mp.setVolume(0f, 0f);
                if (bgmPos > 0) mp.seekTo(bgmPos);
                mp.start();
                fadeInBgm(mp);
                bgmFadedIn = true;
            }
            bgm = mp;
        }
    }

    /** 续播运动员进行曲：优先复用旧实例从暂停位置接着放；实例失效才重建并回到记录位置 */
    private void resumeMarchBgm() {
        if (activityDestroyed) return;
        MediaPlayer mp = marchBgm;
        if (mp == null) {
            mp = MediaPlayer.create(getApplicationContext(), R.raw.yundongyuanjinxingqu);
            if (mp != null) {
                mp.setLooping(true);
                mp.setVolume(0.5f, 0.5f);
                if (marchPos > 0) mp.seekTo(marchPos);
                mp.start();
            }
            marchBgm = mp;
            return;
        }
        try {
            if (marchPos > 0) mp.seekTo(marchPos);
            mp.start();
        } catch (Throwable t) {
            try { mp.release(); } catch (Throwable ignored) {}
            mp = MediaPlayer.create(getApplicationContext(), R.raw.yundongyuanjinxingqu);
            if (mp != null) {
                mp.setLooping(true);
                mp.setVolume(0.5f, 0.5f);
                if (marchPos > 0) mp.seekTo(marchPos);
                mp.start();
            }
            marchBgm = mp;
        }
    }

    /** 确保循环 BGM 在播：接着上次位置续播 */
    private void ensureBgmPlaying() {
        resumeBgm();
    }

    @Override
    public void bgmMarch(final boolean on) {
        handler.post(new Runnable() { public void run() {
            if (activityDestroyed) return;
            try {
                if (on) {
                    if (marchOn) return;
                    marchOn = true;
                    // 当前背景音乐暂停（不销毁，回来接着放）
                    snapshotBgmPos();
                    if (bgm != null) { try { bgm.pause(); } catch (Exception ignored) {} }
                    marchPos = 0;
                    marchBgm = MediaPlayer.create(getApplicationContext(), R.raw.yundongyuanjinxingqu);
                    if (marchBgm != null) {
                        marchBgm.setLooping(true);
                        marchBgm.setVolume(0.5f, 0.5f);
                        marchBgm.start();
                    }
                } else {
                    if (!marchOn) return;
                    marchOn = false;
                    if (marchBgm != null) {
                        try { marchBgm.stop(); } catch (Exception ignored) {}
                        try { marchBgm.release(); } catch (Exception ignored) {}
                        marchBgm = null;
                    }
                    marchPos = 0;
                    // 控结束了：背景音乐接着上次位置放
                    ensureBgmPlaying();
                }
            } catch (Exception ignored) {}
        }});
    }

    // ===== 战斗特效总开关（默认打开）=====
    private boolean fxOn() {
        return AccountManager.prefs(GameActivity.this, "wz_prefs").getBoolean("wz_fx", true);
    }

    private boolean strongHitFxOn() {
        return fxOn();
    }

    @Override
    public void hitImpact(Player attacker, Player target, int dmg) {
        if (!strongHitFxOn()) return;
        runOnUiThread(new Runnable() {
            public void run() {
                try { playHitImpact(target, dmg); } catch (Throwable ignored) {}
            }
        });
    }

    private void playHitImpact(Player target, int dmg) {
        if (fxLayer == null) return;
        int[] base = new int[2];
        fxLayer.getLocationInWindow(base);
        View anchor = playerAnchor(target);
        int ax = base[0], ay = base[1], aw = fxLayer.getWidth(), ah = fxLayer.getHeight();
        if (anchor != null && anchor.getWidth() > 0) {
            int[] p = new int[2];
            anchor.getLocationInWindow(p);
            ax = p[0] - base[0] + anchor.getWidth() / 2;
            ay = p[1] - base[1] + anchor.getHeight() / 2;
        } else {
            ax = aw / 2; ay = ah / 3;
        }

        // 伤害分档：轻 <3 / 中 3-4 / 重 ≥5，爆点尺寸、颜色、震动依次加强
        boolean heavy = dmg >= 5;
        boolean mid = dmg >= 3 && dmg < 5;
        int ring = dp(heavy ? 104 : mid ? 84 : 64);
        int ringColor = heavy ? 0xFFFFCE6C : 0xCCE74C3C;
        int fillColor = heavy ? 0x55E74C3C : 0x33E74C3C;

        // 1) 受击后坐：座位朝下方一沉再弹回
        if (anchor != null) {
            try {
                final float dy = dp(heavy ? 10 : 7);
                anchor.animate().translationY(dy).setDuration(70).withEndAction(new Runnable() {
                    public void run() {
                        anchor.animate().translationY(0f).setDuration(120).start();
                    }
                }).start();
            } catch (Throwable ignored) {}
        }

        // 2) 冲击爆点：中心白闪打底 + 彩色放射圈，快速展开后淡出
        View ringView = new View(this);
        android.graphics.drawable.GradientDrawable ringBg = new android.graphics.drawable.GradientDrawable();
        ringBg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        ringBg.setStroke(dp(heavy ? 5 : 3), ringColor);
        ringBg.setColor(fillColor);
        ringView.setBackground(ringBg);
        android.widget.FrameLayout.LayoutParams ringLp = new android.widget.FrameLayout.LayoutParams(ring, ring);
        ringView.setLayoutParams(ringLp);
        ringView.setX(ax - ring / 2f);
        ringView.setY(ay - ring / 2f);
        ringView.setScaleX(0.3f); ringView.setScaleY(0.3f);
        ringView.setAlpha(0f);
        ringView.setClickable(false);
        fxLayer.addView(ringView);
        android.animation.ValueAnimator ringAnim = android.animation.ValueAnimator.ofFloat(0f, 1f);
        ringAnim.setDuration(heavy ? 300 : 240);
        ringAnim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(android.animation.ValueAnimator a) {
                float t = (float) a.getAnimatedValue();
                ringView.setScaleX(0.3f + 1.1f * t);
                ringView.setScaleY(0.3f + 1.1f * t);
                ringView.setAlpha(1f - t);
            }
        });
        ringAnim.start();
        handler.postDelayed(new Runnable() { public void run() { fxLayer.removeView(ringView); } }, 360);

        // 3) 首帧白闪：1~2 帧亮白快速退掉，再接红色受击蒙版
        int fw = Math.max(dp(90), anchor != null ? anchor.getWidth() : dp(120));
        int fh = Math.max(dp(50), anchor != null ? anchor.getHeight() : dp(70));
        View white = new View(this);
        android.graphics.drawable.GradientDrawable wb = new android.graphics.drawable.GradientDrawable();
        wb.setCornerRadius(dp(12));
        wb.setColor(0x66FFFFFF);
        white.setBackground(wb);
        white.setLayoutParams(new android.widget.FrameLayout.LayoutParams(fw, fh));
        white.setX(ax - fw / 2f);
        white.setY(ay - fh / 2f);
        white.setAlpha(0.6f);
        white.setClickable(false);
        fxLayer.addView(white);
        white.animate().alpha(0f).setDuration(80).start();
        handler.postDelayed(new Runnable() { public void run() { fxLayer.removeView(white); } }, 100);

        // 4) 受击红闪：快速淡出
        View flash = new View(this);
        android.graphics.drawable.GradientDrawable flashBg = new android.graphics.drawable.GradientDrawable();
        flashBg.setCornerRadius(dp(12));
        flashBg.setColor(0x55E74C3C);
        flash.setBackground(flashBg);
        flash.setLayoutParams(new android.widget.FrameLayout.LayoutParams(fw, fh));
        flash.setX(ax - fw / 2f);
        flash.setY(ay - fh / 2f);
        flash.setAlpha(0.8f);
        flash.setClickable(false);
        fxLayer.addView(flash);
        android.animation.ValueAnimator flashAnim = android.animation.ValueAnimator.ofFloat(0.8f, 0f);
        flashAnim.setDuration(heavy ? 260 : 220);
        flashAnim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(android.animation.ValueAnimator a) {
                flash.setAlpha((float) a.getAnimatedValue());
            }
        });
        flashAnim.start();
        handler.postDelayed(new Runnable() { public void run() { fxLayer.removeView(flash); } }, 300);

        // 5) 减血飘字统一走 floatDamage()，这里不再重复画，避免一屏两个数字

        // 6) 震动按档：轻打不震 / 中 30ms / 重 60ms 两段（短顿 + 回弹）
        if (dmg < 3) return;
        try {
            Object vib = getSystemService(VIBRATOR_SERVICE);
            if (vib instanceof android.os.Vibrator) {
                android.os.Vibrator v = (android.os.Vibrator) vib;
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    if (heavy) {
                        v.vibrate(android.os.VibrationEffect.createWaveform(
                                new long[]{0, 30, 40, 30}, new int[]{0, 255, 0, 140}, -1));
                    } else {
                        v.vibrate(android.os.VibrationEffect.createOneShot(30, android.os.VibrationEffect.DEFAULT_AMPLITUDE));
                    }
                } else {
                    v.vibrate(heavy ? 60 : 30);
                }
            }
        } catch (Throwable ignored) {}
    }

    // ===== 出牌动画（跟随同一个总开关）=====
    private boolean playFxOn() {
        return fxOn();
    }

    // ===== 糖纸：扔出去 + 吃糖剥纸 =====

    /** 糖纸扔给别人：糖纸从他手里飞过去，落到受击方炸成一把纸屑，人跟着一晃 */
    @Override
    public void chainThrow(final Player from, final Player to) {
        if (!fxOn()) return;
        runOnUiThread(new Runnable() {
            public void run() {
                try { playChainThrow(from, to); } catch (Throwable ignored) {}
            }
        });
    }

    private void playChainThrow(final Player from, final Player to) {
        if (fxLayer == null) return;
        final int[] base = new int[2];
        fxLayer.getLocationInWindow(base);
        View sa = playerAnchor(from);
        View ta = playerAnchor(to);
        if (sa == null || ta == null) return;
        int[] sp = new int[2];
        int[] tp = new int[2];
        sa.getLocationInWindow(sp);
        ta.getLocationInWindow(tp);
        final float sx = sp[0] - base[0] + sa.getWidth() / 2f;
        final float sy = sp[1] - base[1] + sa.getHeight() / 2f;
        final float tx = tp[0] - base[0] + ta.getWidth() / 2f;
        final float ty = tp[1] - base[1] + ta.getHeight() / 2f;

        final int cw = dp(30), ch = dp(40);
        final ImageView paper = new ImageView(this);
        loadCard(paper, "tangzhi");
        paper.setScaleType(ImageView.ScaleType.CENTER_CROP);
        paper.setLayoutParams(new android.widget.FrameLayout.LayoutParams(cw, ch));
        paper.setX(sx - cw / 2f);
        paper.setY(sy - ch / 2f);
        paper.setAlpha(0f);
        paper.setClickable(false);
        fxLayer.addView(paper);
        paper.animate().alpha(1f).setDuration(90).start();

        android.animation.ValueAnimator fly = android.animation.ValueAnimator.ofFloat(0f, 1f);
        fly.setDuration(430);
        fly.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(android.animation.ValueAnimator a) {
                float t = (float) a.getAnimatedValue();
                float x = sx + (tx - sx) * t;
                // 抛物线：先抬高一点再落到对方头上
                float y = sy + (ty - sy) * t - dp(38) * (float) Math.sin(Math.PI * t);
                paper.setX(x - cw / 2f);
                paper.setY(y - ch / 2f);
                // 纸片一路翻着飘过去
                paper.setRotation(-16f * (float) Math.sin(Math.PI * t * 3));
                paper.setScaleX(1.2f - 0.3f * t);
                paper.setScaleY(1.2f - 0.3f * t);
            }
        });
        fly.addListener(new android.animation.AnimatorListenerAdapter() {
            public void onAnimationEnd(android.animation.Animator a) {
                paper.animate().alpha(0f).setDuration(110).start();
                handler.postDelayed(new Runnable() {
                    public void run() { if (fxLayer != null) fxLayer.removeView(paper); }
                }, 130);
                burstWrapperBits(tx, ty);
                // 受击方被糊一脸：左右晃一下
                try {
                    ta.animate().translationX(dp(7)).setDuration(55).withEndAction(new Runnable() {
                        public void run() {
                            ta.animate().translationX(-dp(6)).setDuration(55).withEndAction(new Runnable() {
                                public void run() {
                                    ta.animate().translationX(0f).setDuration(80).start();
                                }
                            }).start();
                        }
                    }).start();
                } catch (Throwable ignored) {}
                // 一层暖白闪光压在受击者身上
                View warm = new View(GameActivity.this);
                android.graphics.drawable.GradientDrawable wb = new android.graphics.drawable.GradientDrawable();
                wb.setCornerRadius(dp(12));
                wb.setColor(0x66FFE3A8);
                warm.setBackground(wb);
                int fw = Math.max(dp(92), ta.getWidth());
                int fh = Math.max(dp(52), ta.getHeight());
                warm.setLayoutParams(new android.widget.FrameLayout.LayoutParams(fw, fh));
                warm.setX(tx - fw / 2f);
                warm.setY(ty - fh / 2f);
                warm.setAlpha(0.8f);
                warm.setClickable(false);
                fxLayer.addView(warm);
                warm.animate().alpha(0f).setDuration(230).start();
                handler.postDelayed(new Runnable() {
                    public void run() { if (fxLayer != null) fxLayer.removeView(warm); }
                }, 260);
            }
        });
        fly.start();
    }

    /** 舔包：死者手牌一张一张抛物线飞到凶手手上，凶手头上飘“舔到 N 张” */
    @Override
    public void lootCards(final Player from, final Player to, final java.util.List<CardDef> cards) {
        if (!fxOn() || cards == null || cards.isEmpty()) return;
        runOnUiThread(new Runnable() {
            public void run() {
                try { playLoot(from, to, cards); } catch (Throwable ignored) {}
            }
        });
    }

    private void playLoot(final Player from, final Player to, final java.util.List<CardDef> cards) {
        if (fxLayer == null) return;
        View sa = playerAnchor(from);
        View ta = playerAnchor(to);
        if (sa == null || ta == null) return;
        int[] base = new int[2];
        fxLayer.getLocationInWindow(base);
        int[] sp = new int[2];
        int[] tp = new int[2];
        sa.getLocationInWindow(sp);
        ta.getLocationInWindow(tp);
        final float sx = sp[0] - base[0] + sa.getWidth() / 2f;
        final float sy = sp[1] - base[1] + sa.getHeight() / 2f;
        final float tx = tp[0] - base[0] + ta.getWidth() / 2f;
        final float ty = tp[1] - base[1] + ta.getHeight() / 2f;
        final int cw = dp(34), ch = dp(46);
        int idx = 0;
        for (final CardDef c : cards) {
            if (c == null) continue;
            final int k = idx++;
            final ImageView iv = new ImageView(this);
            loadCard(iv, c.id);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setLayoutParams(new android.widget.FrameLayout.LayoutParams(cw, ch));
            iv.setX(sx - cw / 2f);
            iv.setY(sy - ch / 2f);
            iv.setRotation(k % 2 == 0 ? -12f : 12f);
            iv.setClickable(false);
            fxLayer.addView(iv);
            final long dur = 420 + k * 90L;
            final float rise = dp(46);
            android.animation.ValueAnimator fly = android.animation.ValueAnimator.ofFloat(0f, 1f);
            fly.setDuration(dur);
            fly.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(android.animation.ValueAnimator a) {
                    float t = (float) a.getAnimatedValue();
                    float x = sx + (tx - sx) * t;
                    // 抛物线：先上拱一段，再落到凶手手上
                    float y = sy + (ty - sy) * t - rise * 4f * t * (1f - t);
                    iv.setX(x - cw / 2f);
                    iv.setY(y - ch / 2f);
                    iv.setRotation(iv.getRotation() + (k % 2 == 0 ? 1.5f : -1.5f));
                    if (t > 0.75f) iv.setAlpha(1f - (t - 0.75f) / 0.25f);
                }
            });
            fly.addListener(new android.animation.AnimatorListenerAdapter() {
                public void onAnimationEnd(android.animation.Animator animation) {
                    if (fxLayer != null) try { fxLayer.removeView(iv); } catch (Throwable ignored) {}
                }
            });
            fly.start();
        }
        showFloatText(to, "舔到 " + cards.size() + " 张", 0xFFFFC64A, 1.15f);
    }

    /** 糖纸落点炸开的碎纸：一片片翻着往下掉 */
    private void burstWrapperBits(float cx, float cy) {
        if (fxLayer == null) return;
        java.util.Random rnd = new java.util.Random();
        for (int i = 0; i < 8; i++) {
            final View bit = new View(this);
            android.graphics.drawable.GradientDrawable b = new android.graphics.drawable.GradientDrawable();
            b.setCornerRadius(dp(1));
            b.setColor(i % 2 == 0 ? 0xFFFFF4DE : 0xFFFFD98A);
            bit.setBackground(b);
            final int bw = dp(8), bh = dp(5);
            bit.setLayoutParams(new android.widget.FrameLayout.LayoutParams(bw, bh));
            bit.setX(cx - bw / 2f);
            bit.setY(cy - bh / 2f);
            bit.setClickable(false);
            fxLayer.addView(bit);
            final float ang = (float) (rnd.nextDouble() * Math.PI * 2);
            final float dist = dp(16 + rnd.nextInt(22));
            final float spin = 160f + rnd.nextInt(180);
            android.animation.ValueAnimator v = android.animation.ValueAnimator.ofFloat(0f, 1f);
            v.setDuration(300 + rnd.nextInt(120));
            v.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(android.animation.ValueAnimator a) {
                    float t = (float) a.getAnimatedValue();
                    bit.setX(cx - bw / 2f + (float) Math.cos(ang) * dist * t);
                    bit.setY(cy - bh / 2f + (float) Math.sin(ang) * dist * t + dp(18) * t * t);
                    bit.setRotation(spin * t);
                    bit.setAlpha(1f - t);
                }
            });
            v.start();
            handler.postDelayed(new Runnable() {
                public void run() { if (fxLayer != null) fxLayer.removeView(bit); }
            }, 460);
        }
    }

    /** 吃糖剥下糖纸：头像上飘一层金色「＋糖纸」，外面收一圈金环 */
    @Override
    public void wrapperGain(final Player p) {
        if (!fxOn()) return;
        runOnUiThread(new Runnable() {
            public void run() {
                try {
                    View anchor = playerAnchor(p);
                    showFloatTextAt(anchor, "＋糖纸", 0xFFFFC64A, 1.1f);
                    playGoldRing(anchor);
                } catch (Throwable ignored) {}
            }
        });
    }

    private void playGoldRing(View anchor) {
        if (fxLayer == null || anchor == null || anchor.getWidth() <= 0) return;
        int[] base = new int[2];
        fxLayer.getLocationInWindow(base);
        int[] loc = new int[2];
        anchor.getLocationInWindow(loc);
        final float cx = loc[0] - base[0] + anchor.getWidth() / 2f;
        final float cy = loc[1] - base[1] + anchor.getHeight() / 2f;
        final int size = Math.max(anchor.getWidth(), anchor.getHeight()) + dp(16);
        View ring = new View(this);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        bg.setColor(0x22FFC64A);
        bg.setStroke(dp(2), 0xDDFFC64A);
        ring.setBackground(bg);
        ring.setLayoutParams(new android.widget.FrameLayout.LayoutParams(size, size));
        ring.setX(cx - size / 2f);
        ring.setY(cy - size / 2f);
        ring.setScaleX(1.35f);
        ring.setScaleY(1.35f);
        ring.setAlpha(0f);
        ring.setClickable(false);
        fxLayer.addView(ring);
        ring.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).start();
        handler.postDelayed(new Runnable() {
            public void run() {
                if (fxLayer == null) return;
                ring.animate().alpha(0f).setDuration(220).start();
                handler.postDelayed(new Runnable() {
                    public void run() { if (fxLayer != null) fxLayer.removeView(ring); }
                }, 240);
            }
        }, 260);
    }

    private void playCardFly(final Player owner, final CardDef card, final View target) {
        runOnUiThread(new Runnable() {
            public void run() {
                if (fxLayer == null) return;
                try {
                    final int[] base = new int[2];
                    fxLayer.getLocationInWindow(base);
                    View src = playerAnchor(owner);
                    int[] sp = new int[2];
                    src.getLocationInWindow(sp);
                    float sw = Math.max(dp(40), src.getWidth());
                    float sh = Math.max(dp(28), src.getHeight());
                    final float sx = sp[0] - base[0] + sw / 2f;
                    final float sy = sp[1] - base[1] + sh / 2f;

                    // 等目标牌完成布局再取落点
                    target.post(new Runnable() {
                        public void run() {
                            if (fxLayer == null) return;
                            // 秦军连出时上一张战场牌可能已被清掉，目标 View 已脱离窗口：
                            // 这时取到的坐标是脏值，牌会飞向屏幕外。直接跳过动画，牌本身照常显示。
                            if (target.getParent() == null || target.getWindowToken() == null) return;
                            int[] tp = new int[2];
                            target.getLocationInWindow(tp);
                            float tw = target.getWidth() > 0 ? target.getWidth() : battleCardW;
                            float th = target.getHeight() > 0 ? target.getHeight() : battleCardH;
                            final float tx = tp[0] - base[0] + tw / 2f;
                            final float ty = tp[1] - base[1] + th / 2f;
                            // 落点兜底：始终夹在特效层可见范围内，绝不飞出屏幕
                            int fw = fxLayer.getWidth(), fh = fxLayer.getHeight();
                            if (fw <= 0) fw = getResources().getDisplayMetrics().widthPixels;
                            if (fh <= 0) fh = getResources().getDisplayMetrics().heightPixels;
                            final float cx = Math.max(dp(24), Math.min(fw - dp(24), tx));
                            final float cy = Math.max(dp(24), Math.min(fh - dp(24), ty));

                            final int pw = Math.max(dp(30), Math.round(tw));
                            final int ph = Math.max(dp(40), Math.round(th));

                            final ImageView phantom = new ImageView(GameActivity.this);
                            loadCard(phantom, card.id);
                            phantom.setScaleType(ImageView.ScaleType.CENTER_CROP);
                            android.graphics.drawable.GradientDrawable pbg = new android.graphics.drawable.GradientDrawable();
                            pbg.setColor(0xFF2B3A4A);
                            pbg.setCornerRadius(dp(6));
                            phantom.setBackground(pbg);
                            phantom.setLayoutParams(new android.widget.FrameLayout.LayoutParams(pw, ph));
                            phantom.setClickable(false);

                            // 牌型底色光效
                            int glow = glowColor(card);
                            final View halo = new View(GameActivity.this);
                            android.graphics.drawable.GradientDrawable hbg = new android.graphics.drawable.GradientDrawable();
                            hbg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                            hbg.setColor(glow);
                            halo.setBackground(hbg);
                            int hw = pw + dp(16);
                            halo.setLayoutParams(new android.widget.FrameLayout.LayoutParams(hw, hw));
                            halo.setAlpha(0.35f);
                            halo.setClickable(false);

                            fxLayer.addView(halo);
                            fxLayer.addView(phantom);

                            final float x0 = sx - pw / 2f;
                            final float y0 = sy - ph / 2f;
                            final float x1 = cx - pw / 2f;
                            final float y1 = cy - ph / 2f;
                            phantom.setX(x0);
                            phantom.setY(y0);
                            halo.setX(cx - hw / 2f);
                            halo.setY(cy - hw / 2f);
                            phantom.setRotation(8f);

                            // 拖尾：飞行途中留 3 枚淡影，近距离不铺，远了才看得出“真飞过去”
                            final android.view.View[] trail = new android.view.View[3];
                            final float dist0 = (float) Math.hypot(x1 - x0, y1 - y0);
                            final boolean useTrail = dist0 > dp(120);

                            android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(0f, 1f);
                            // 飞行时长按距离分档：近 320ms / 远 420ms
                            va.setDuration(dist0 > dp(260) ? 420 : dist0 > dp(120) ? 380 : 320);
                            va.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                                public void onAnimationUpdate(android.animation.ValueAnimator a) {
                                    float t = (float) a.getAnimatedValue();
                                    if (t < 0.22f) {
                                        // 起手后拉：先往回缩一点再射出（anticipate）
                                        float u = t / 0.22f;
                                        float back = (float) Math.sin(u * Math.PI) * dp(10);
                                        phantom.setX(x0 + (x0 - x1) * 0.04f * (float) Math.sin(u * Math.PI));
                                        phantom.setY(y0 + back);
                                        phantom.setScaleX(1f + 0.05f * u);
                                        phantom.setScaleY(1f + 0.05f * u);
                                        phantom.setRotation(8f * (1f - u));
                                    } else {
                                        // 飞行 + 落点挤压回弹
                                        float u = (t - 0.22f) / 0.78f;
                                        float ease = 1f - (float) Math.pow(1f - u, 1.6f);
                                        float arc = (float) Math.sin(u * Math.PI) * dp(30);
                                        phantom.setX(x0 + (x1 - x0) * ease);
                                        phantom.setY(y0 + (y1 - y0) * ease - arc);
                                        phantom.setRotation(8f * (1f - ease));
                                        float bounce;
                                        if (u < 0.7f) bounce = 1f + 0.12f * (u / 0.7f);
                                        else if (u < 0.9f) bounce = 1.12f - 0.18f * ((u - 0.7f) / 0.2f);
                                        else bounce = 0.94f + 0.06f * ((u - 0.9f) / 0.1f);
                                        phantom.setScaleX(bounce);
                                        phantom.setScaleY(bounce);
                                        // 每隔一段距离留一枚拖尾淡影
                                        if (useTrail && u > 0.2f && u < 0.82f) {
                                            int idx = u < 0.42f ? 0 : u < 0.62f ? 1 : 2;
                                            if (trail[idx] == null) {
                                                View g = new View(GameActivity.this);
                                                android.graphics.drawable.GradientDrawable gb =
                                                        new android.graphics.drawable.GradientDrawable();
                                                gb.setCornerRadius(dp(6));
                                                gb.setColor(glowColor(card) & 0x00FFFFFF | 0x33000000);
                                                g.setBackground(gb);
                                                g.setLayoutParams(new android.widget.FrameLayout.LayoutParams(pw, ph));
                                                g.setX(phantom.getX());
                                                g.setY(phantom.getY());
                                                g.setAlpha(0.28f);
                                                g.setClickable(false);
                                                fxLayer.addView(g);
                                                fxLayer.bringChildToFront(phantom);
                                                fxLayer.bringChildToFront(halo);
                                                g.animate().alpha(0f).setDuration(180).start();
                                                final View gv = g;
                                                handler.postDelayed(new Runnable() {
                                                    public void run() {
                                                        try { fxLayer.removeView(gv); } catch (Throwable ignored) {}
                                                    }
                                                }, 200);
                                                trail[idx] = g;
                                            }
                                        }
                                    }
                                    if (t > 0.86f) phantom.setAlpha(1f - (t - 0.86f) / 0.14f);
                                    halo.setAlpha(0.35f * (1f - t * 0.7f));
                                }
                            });
                            va.start();
                            handler.postDelayed(new Runnable() {
                                public void run() {
                                    fxLayer.removeView(phantom);
                                    fxLayer.removeView(halo);
                                }
                            }, 520);
                        }
                    });
                } catch (Throwable ignored) {}
            }
        });
    }

    private int glowColor(CardDef card) {
        Skill s = card.firstNonDef();
        String type = s == null ? "func" : s.type;
        if ("attack".equals(type)) return 0x55E74C3C;
        if ("def".equals(type)) return 0x553498DB;
        if ("control".equals(type)) return 0x558E9AAF;
        return 0x55F1C40F; // func / equip
    }


    /** 狂轰乱炸进入彻底疯狂：短音效只播一次，随后 BGM 切到疯狂长曲并循环 */
    @Override
    public void onCrazy() {
        handler.post(new Runnable() { public void run() {
            if (chaosBgmOn) return;
            chaosBgmOn = true;
            sfx("crazy");
            switchToChaosBgm();
        }});
    }

    private void switchToChaosBgm() {
        if (!musicOn) return;
        try {
            bgmPos = 0;
            if (bgm != null) {
                try { bgm.stop(); } catch (Exception ignored) {}
                try { bgm.release(); } catch (Exception ignored) {}
                bgm = null;
            }
            bgm = MediaPlayer.create(this, R.raw.chaos_bgm);
            if (bgm != null) {
                bgm.setLooping(true);
                bgm.setVolume(0f, 0f);
                bgm.start();
                fadeInBgm(bgm);
                bgmFadedIn = true;
            }
        } catch (Exception ignored) {}
    }

    // ===== Host：目标选择 =====
    @Override
    public void pickTarget(final GameEngine.TargetCallback cb) {
        final List<Player> all = game.aliveOthers(game.players.get(0));
        final List<Player> others = new java.util.ArrayList<Player>();
        Player me0 = game.players.get(0);
        for (Player o : all) if (engine == null || engine.validTargetFor(me0, o)) others.add(o);
        if (others.isEmpty()) { cb.canceled(); return; }
        // 场上只剩一个能打的人：不弹选择框，直接打他（贴脸残局不再多一步点选）
        if (others.size() == 1) {
            final Player only = others.get(0);
            log("场上只剩 " + only.name + " 能打，直接出牌");
            new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
                public void run() { cb.picked(only); }
            });
            return;
        }
        showTargetPicker(others, cb);
    }

    /** 仿 1.5.1 的选目标浮层：蒙版 + 黄色标题 + 目标卡（超过三人换行）+ 取消 */
    private void showTargetPicker(final List<Player> others, final GameEngine.TargetCallback cb) {
        if (rootFrame == null) { cb.canceled(); return; }
        final Player[] ps = others.toArray(new Player[0]);
        android.graphics.Bitmap[] bmps = new android.graphics.Bitmap[ps.length];
        String[] emos = new String[ps.length];
        int[] cols = new int[ps.length];
        for (int i = 0; i < ps.length; i++) {
            Player p = ps[i];
            bmps[i] = avatarBitmapOf(p);
            emos[i] = p.avatarEmoji;
            cols[i] = p.avatarColor;
        }
        final TargetPickerView overlay = new TargetPickerView(this, ps, bmps, emos, cols,
                new TargetPickerView.Pick() {
                    public void onPick(Player p) {
                        closeTargetPicker();
                        cb.picked(p);
                    }
                    public void onCancel() {
                        closeTargetPicker();
                        cb.canceled();
                    }
                });
        targetOverlay = overlay;
        rootFrame.addView(overlay, new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
        overlay.bringToFront();
    }

    private TargetPickerView targetOverlay;

    private void closeTargetPicker() {
        if (targetOverlay == null) return;
        try { if (rootFrame != null) rootFrame.removeView(targetOverlay); } catch (Exception ignored) {}
        targetOverlay = null;
    }

    /** 目标卡上的圆形头像位图：自己=相册头像，联机=对方头像，AI=默认小人 */
    private android.graphics.Bitmap avatarBitmapOf(Player p) {
        try {
            if (p == game.players.get(0) && AccountManager.prefs(this, MainActivity.PREFS)
                    .getBoolean("wz_avatar_img", false) && AccountManager.avatarFile(this).exists()) {
                return android.graphics.BitmapFactory.decodeFile(
                        AccountManager.avatarFile(this).getAbsolutePath());
            }
            android.graphics.Bitmap r = remoteAvatarBmp(p);
            if (r != null) return r;
            // 训练场给 AI 换过的相册头像
            if (p.avatarPhoto != null) {
                android.graphics.Bitmap mine = AvatarImg.loadAiPhoto(this, p.avatarPhoto);
                if (mine != null) return mine;
            }
            android.graphics.drawable.Drawable d = getResources().getDrawable(
                    drawableId(aiAvatarRes(p)));
            if (d instanceof android.graphics.drawable.BitmapDrawable) {
                return ((android.graphics.drawable.BitmapDrawable) d).getBitmap();
            }
        } catch (Throwable ignored) {}
        return null;
    }

    // ===== Host：防御选择 =====
    @Override
    public void askDefense(final Player attacker, final CardDef atkCard, final Skill atkSkill,
                          int dmg, final GameEngine.DefenseCallback cb) {
        final Player me = game.players.get(0);
        // 被控：不能防御，直接按不防处理，不弹防御界面
        if (me.controlled) {
            log(me.name + "被控住了，无法防御！");
            cb.chosen(null, null);
            return;
        }
        String atkEle = atkSkill.ele == null ? "phys" : atkSkill.ele;
        final boolean isControl = "control".equals(atkSkill.type);
        // 进入防御模式：手牌区def牌可点
        defenseCb = cb;
        defenseAtkSkill = atkSkill;
        defenseAtkEle = atkEle;
        defenseIsControl = isControl;
        defenseDmg = dmg;
        String title = engine.dodgeOnlyWindow
                ? (attacker.name + "打你真伤！只有闪避牌（竹节人这类）能完全躲开，或点右下角\"不防\"")
                : isControl
                ? (attacker.name + "控你！点高亮打飞/炸飞/扇飞闪避，或点右下角\"不防\"")
                : atkSkill != null && atkSkill.killMagic
                ? (attacker.name + "放出【" + atkCard.name + "】！挡不住就被听死，点高亮防御牌，或点右下角\"不防\"")
                : (attacker.name + "打你！伤害" + dmg + "（" + ("magic".equals(atkEle) ? "魔法" : "物理") + "）点高亮防御牌，或点右下角\"不防\"");
        log(title);
        if (passBtn != null) passBtn.setText("不防(ESC)");
        render();
    }

    private void onDefenseClick(int idx) {
        if (defenseCb == null) return;
        final Player me = game.players.get(0);
        if (me.controlled) { toast("你被控住了，不能防御"); return; }
        if (me.dead || me.hp <= 0) return;
        CardDef card = me.hand.get(idx);
        if (game.mode == 1 && engine.isFrozenCard(me, card)) { toast("这张牌被冻住了，不能拿来防御"); return; }
        if (game.mode == 1 && engine.isColdDead(card)) {
            // 极寒冻坏的牌：可以点出来，但挡不住，按报废弃掉，来袭的控制/伤害照常生效
            GameEngine.DefenseCallback cb = defenseCb;
            defenseCb = null;
            me.hand.remove(idx);
            game.addDiscard(card);
            toast("这张【" + card.name + "】在极寒里冻坏了，挡不住！");
            if (passBtn != null) passBtn.setText("不出(ESC)");
            render();
            if (cb != null) cb.chosen(null, null);
            return;
        }
        boolean isCopyDrive = false;
        for (Skill s : card.skills) if (s.copySkill > 0) { isCopyDrive = true; break; }
        if (isCopyDrive) {
            // 先交给引擎：没有可复制的防御牌时防御界面要保持，不能把回调清掉（否则整局卡死）
            boolean started = engine.humanCopyDefense(idx);
            if (!started) { toast("别人手里没有可复制的防御牌"); return; }
            defenseCb = null;
            if (passBtn != null) passBtn.setText("不出(ESC)");
            render();
            return;
        }
        if (game.mode == 1 && me.fresh.contains(card)) { toast("这张回血牌刚发到手还冻着，不能拿来防御"); return; }
        if (engine.dodgeOnlyWindow) {
            boolean isDodge = false;
            for (Skill s : card.skills)
                if ("def".equals(s.type) && "dodge".equals(s.defMode) && !s.sweepOnDef && !s.lethalOnly && !s.wolfExecute) isDodge = true;
            if (!isDodge) { toast("这是真伤，格挡/免疫/打飞都挡不住，只有闪避牌能完全躲开"); return; }
        }
        if (game.mode == 1 && me.snowmanLeft > 0) { toast("你是雪人，不能防御"); return; }
        Skill chosen = null;
        for (Skill s : card.skills) if (canPlayerUse(s, defenseAtkSkill, defenseAtkEle, defenseIsControl)) { chosen = s; break; }
        // 被套麻袋：普通防御技能不匹配时，攻击牌砍碎 / 打飞牌打飞麻袋
        if (chosen == null && me.bagged && engine.canBagBreak(card)) {
            boolean broke = engine.humanBagBreak(idx);
            if (broke) {
                defenseCb = null;
                if (passBtn != null) passBtn.setText("不出(ESC)");
                render();
            } else { toast("这张牌破不了麻袋"); }
            return;
        }
        if (chosen == null) { toast("这张牌不能防"); return; }
        GameEngine.DefenseCallback cb = defenseCb;
        defenseCb = null;
        me.hand.remove(idx);
        if (passBtn != null) passBtn.setText("不出(ESC)");
        render();
        cb.chosen(card, chosen);
    }

    private void chooseNoDefense() {
        if (defenseCb == null) return;
        GameEngine.DefenseCallback cb = defenseCb;
        defenseCb = null;
        if (passBtn != null) passBtn.setText("不出(ESC)");
        render();
        cb.chosen(null, null);
    }

    private boolean canPlayerUse(Skill s, Skill atk, String atkEle, boolean isControl) {
        // 真伤/破甲窗口：只认闪避牌，格挡、免疫、打飞一律不亮
        if (engine.dodgeOnlyWindow) {
            return "def".equals(s.type) && "dodge".equals(s.defMode)
                    && !s.sweepOnDef && !s.lethalOnly && !s.wolfExecute && !"control".equals(s.eleBlock);
        }
        // 装备牌（静音耳机、口罩、疫苗…）：主动能装备，被打时也能直接打出来防这一下
        if ("equip".equals(s.type)) {
            // 跟我跑被动翻出是把伤害转给自选第三人，控制也能一起转，不拦控制
            if ("genwopaoArmor".equals(s.eq)) return true;
            if (isControl) return false;
            if ("headphoneMagic".equals(s.eq) || "immuno_magic".equals(s.eq) || "maskMagic".equals(s.eq)) {
                return "magic".equals(atkEle);
            }
            if ("kouzhaoArmor".equals(s.eq)) return true; // 口罩：挡魔法，也抵消1点物理
            if ("mojingArmor".equals(s.eq)) return "magic".equals(atkEle); // 墨镜：被动翻出挡一次魔法，用完弃牌堆
            return false;
        }
        if (!"def".equals(s.type)) return false;
        if (s.lethalOnly) return !isControl && defenseDmg >= game.players.get(0).hp; // 五中战旗：只在会致死时才能出
        if (s.wolfExecute) return !isControl && defenseDmg >= 3; // 暴起的狼：只在对方伤害≥3 时才能被动放出
        if (s.controlAttackerOnDef) return !isControl && "magic".equals(atkEle); // 禁止抽音：只在对方是魔法伤害时点亮
        if ("special_vaccine".equals(s.defMode)) return "magic".equals(atkEle); // 疫苗应急只防魔法/新冠
        if ("dodge".equals(s.defMode)) {
            if ("control".equals(s.eleBlock)) return isControl; // 跑操：只能在被控时挡控制，不能闪避攻击
            return !atk.trueDmg;
        }
        if (s.dismantle || s.transferAll || s.shieldBy) return true;  // 跟我跑/校牌：控制也能转给别人
        if (isControl) return false;               // 其余控制只能dodge
        // 跑操音乐：魔法伤害，任何防御牌都能挡下这一下（防住就不被听死）
        if (atk != null && atk.killMagic) return true;
        if (s.destroyOnDef && !s.reflectPhys) return true;  // 钢尺：防御时砍碎对方手牌
        if (s.reflectPhys) return true;
        if (s.eleBlock != null) return s.eleBlock.equals(atkEle);
        if (s.defOnly != null) return s.defOnly.equals(atkEle);
        if (s.dismantle || s.transferAll || s.shieldBy) return true;
        if (s.dmg > 0) return "phys".equals(atkEle);  // 普通格挡只防物理
        return true;
    }

    // ===== Host：复制选择 =====
    @Override
    public void askCopy(final CardDef src, final List<GameEngine.CopyChoice> choices, int remaining,
                        final GameEngine.CopyCallback cb) {
        String[] names = new String[choices.size()];
        for (int i = 0; i < choices.size(); i++) {
            GameEngine.CopyChoice ch = choices.get(i);
            names[i] = ch.owner.name + "·" + ch.card.name + "：" + ch.skill.text;
        }
        String title = (src == null || src.name == null ? "复制" : src.name + " · 复制")
                + "（剩" + remaining + "次）";
        UiKit.choice(this, title, "选择一张牌复制它的技能", names,
                new UiKit.OnChoice() {
                    public void onChoice(int which) { cb.chosen(choices.get(which)); }
                },
                new Runnable() { public void run() { cb.canceled(); } });
    }

    // ===== Host：游戏结束 =====
    /** 自己出局时的死因文案：按死法分门别类，不再一律「用某张牌砍死」 */
    private String deathCause() {
        try {
            if (game == null || game.players.isEmpty()) return "";
            Player me = game.players.get(0);
            if (me == null || !me.dead) return "";
            String kind = me.deathKind;
            String who = me.deathBy;
            String wep = me.deathWeapon;
            if ("dot".equals(kind)) return "红笔一直掉血，把你耗倒了";
            if ("virus".equals(kind)) return "新冠没治好，把你拖垮了";
            if ("env".equals(kind)) return wep != null ? "被【" + wep + "】耗倒了" : "被环境拖垮了";
            if ("self".equals(kind)) {
                return wep != null ? "被自己的【" + wep + "】带倒了" : "自己把自己作死了";
            }
            if ("wolf".equals(kind)) {
                return (who == null ? "" : who + " 的") + "暴起的狼直接把你劈死了";
            }
            if ("kill".equals(kind)) {
                return (who == null ? "" : who + " ") + (wep == null ? "把你铲死了" : "用【" + wep + "】把你铲死了");
            }
            if (who != null && wep != null) return who + " 用【" + wep + "】把你打死了";
            if (who != null) return who + " 把你打死了";
            if (wep != null) return "【" + wep + "】把你打死了";
        } catch (Throwable ignored) {}
        return "";
    }

    /** 结算文案：死因单独一行标红，方便一眼看到自己是怎么没的 */
    private CharSequence settlementText(String head, String extra) {
        SpannableStringBuilder b = new SpannableStringBuilder(head);
        String cause = deathCause();
        if (cause.length() > 0) {
            int st = b.length();
            b.append("\n死因：").append(cause);
            b.setSpan(new ForegroundColorSpan(0xFFFF6B6B), st, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            b.setSpan(new StyleSpan(Typeface.BOLD), st + 1, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        b.append(extra);
        return b;
    }

    @Override
    public void onGameOver(final boolean win, Player winner) {
        runOnUiThread(new Runnable() {
            public void run() {
                if (win) { sfx("win"); }
                // 对局结束立刻停掉所有音乐（含运动员进行曲），与电脑版同口径
                stopAllBgm();
                // 对局打完：清掉该模式的单机残局，不再提供续局
                if (!onlineMode && game != null) ResumeStore.clear(GameActivity.this, game.mode);

                // 结算：训练场不发币、不带牌
                String extra = "";
                int myRank = 0;
                if (!sTrainMode && game.mode == 5) {
                    // 大秦：按剩余血量排名次，1/2/3/4 名对应 200/80/40/30 五中币；胜利后整手牌进大秦专属仓库
                    List<Player> rank = new ArrayList<Player>(game.players);
                    java.util.Collections.sort(rank, new java.util.Comparator<Player>() {
                        public int compare(Player a, Player b) { return Integer.compare(b.hp, a.hp); }
                    });
                    Player me0 = game.players.get(0);
                    int rankPos = 1;
                    for (int i = 0; i < rank.size(); i++) { if (rank.get(i) == me0) { rankPos = i + 1; break; } }
                    int reward = rankPos == 1 ? 200 : rankPos == 2 ? 80 : rankPos == 3 ? 40 : 30;
                    myRank = rankPos;
                    Store.addCoins(GameActivity.this, reward);
                    int brought = 0;
                    if (win) {
                        List<String> skip = new ArrayList<String>(fromWarehouse);
                        for (CardDef cd : me0.hand) {
                            if (cd == null || cd.virtual) continue;
                            int hit = -1;
                            for (int i = 0; i < skip.size(); i++) {
                                if (skip.get(i).equals(cd.id)) { hit = i; break; }
                            }
                            if (hit >= 0) { skip.remove(hit); continue; }
                            Store.addCard(GameActivity.this, cd, true);   // 大秦专属仓库
                            brought++;
                        }
                    }
                    extra = "\n大秦名次：第" + rankPos + "名\n+" + reward + " 五中币"
                        + (win ? (brought > 0 ? "\n带回大秦仓库 " + brought + " 张牌" : "\n大秦仓库没有新增牌")
                               : "\n本局未获胜，手牌没带回");
                } else if (!sTrainMode && game.mode == 7) {
                    // 三国：牌库是大秦专属牌，带不进普通仓库；赢了按玩法模式双倍发五中币
                    if (win) {
                        int reward = Store.winReward(game.players.size()) * 2;
                        Store.addCoins(GameActivity.this, reward);
                        extra = "\n+" + reward + " 五中币（三国统一，玩法模式双倍）"
                            + "\n三国用的牌池是大秦专属牌，本局手牌不带回仓库";
                    } else {
                        extra = "\n本局没有获得五中币，手牌丢失";
                    }
                } else if (!sTrainMode) {
                    if (win) {
                        // 经典：2人5币、3人10币、4人15币；极寒/操场草坪等玩法模式双倍
                        int base = Store.winReward(game.players.size());
                        int reward = game.mode == 0 ? base : base * 2;
                        Store.addCoins(GameActivity.this, reward);
                        // 大会议室（mode 8）胜利：奖励一台吸卧白板
                        boolean gotXw = false;
                        if (game.mode == 8) {
                            CardDef xw = CardLibrary.byId("xiwobaiban");
                            if (xw != null) {
                                Store.addCard(GameActivity.this, xw);
                                gotXw = true;
                            }
                        }
                        // 手牌带回仓库（从仓库取出的牌出库后不回仓库）
                        Player me = game.players.get(0);
                        List<String> skip = new ArrayList<String>(fromWarehouse);
                        int brought = 0;
                        for (CardDef cd : me.hand) {
                            if (cd == null || cd.virtual) continue;
                            int hit = -1;
                            for (int i = 0; i < skip.size(); i++) {
                                if (skip.get(i).equals(cd.id)) { hit = i; break; }
                            }
                            if (hit >= 0) { skip.remove(hit); continue; }
                            Store.addCard(GameActivity.this, cd);
                            brought++;
                        }
                        extra = "\n+" + reward + " 五中币" + (game.mode == 0 ? "" : "（玩法模式双倍）")
                            + "\n带回仓库 " + brought + " 张牌"
                            + (fromWarehouse.size() > 0 ? "（取出的 " + fromWarehouse.size() + " 张不回仓库）" : "")
                            + (gotXw ? "\n奖励：大会议室获胜，获得【吸卧白板】一台" : "");
                    } else {
                        extra = "\n本局没有获得五中币，手牌丢失";
                    }
                } else {
                    extra = "\n（训练场：不发五中币，不带牌）";
                }

                // 对局奖励：训练场以外，不管输赢都攒 1 次抽卡（中途出局时已经发过就不再发）
                if (!sTrainMode) {
                    boolean fresh = grantDrawRewardOnce();
                    extra = extra + (fresh
                            ? "\n对局奖励：+1 次抽卡（现有 " + Store.drawChances(GameActivity.this) + " 次）"
                            : "\n对局奖励：出局时已发放（现有 " + Store.drawChances(GameActivity.this) + " 次）");
                }

                // 段位结算（玩法模式双倍、简单档减半、含保护）
                Rank.Result rk = null;
                if (!sTrainMode && game != null) {
                    try {
                        int aiLv = AccountManager.prefs(GameActivity.this, "wz_prefs")
                                .getInt("wz_ai_level", 1);
                        rk = Rank.settle(GameActivity.this, win,
                                myRank > 0 ? myRank : (win ? 1 : 0),
                                game.players.size(), game.mode, aiLv);
                    } catch (Throwable ignored) {}
                }

                // 生涯数据：总对局/胜场/冠军/最近战绩
                if (!sTrainMode && game != null) {
                    try {
                        String mn = game.mode == 0 ? "经典" : game.mode == 1 ? "极寒"
                                : game.mode == 2 ? "操场草坪" : game.mode == 3 ? "排球场"
                                : game.mode == 4 ? "狂轰乱炸" : game.mode == 6 ? "河流战争"
                                : game.mode == 8 ? "大会议室" : game.mode == 7 ? "三国" : "大秦";
                        Stats.record(GameActivity.this, mn, game.players.size(), win,
                                myRank > 0 ? myRank : (win ? 1 : 0));
                    } catch (Throwable ignored) {}
                }

                String rankLine = "";
                if (sTrainMode) {
                    rankLine = "\n\n训练场：不结算段位，不加分不掉分";
                }
                if (rk != null) {
                    rankLine = "\n\n段位 " + Rank.TIERS[rk.tierAfter] + "  "
                            + (rk.delta > 0 ? "+" : "") + rk.delta + " 分"
                            + (rk.doubled ? "（玩法模式 ×2）" : "");
                    if (rk.tierAfter > rk.tierBefore) {
                        rankLine += "\n★ 升段！进入 " + Rank.TIERS[rk.tierAfter];
                    } else if (rk.tierAfter < rk.tierBefore) {
                        rankLine += "\n掉段，回到 " + Rank.TIERS[rk.tierAfter];
                    }
                    if (rk.protectedLoss) {
                        rankLine += rk.newcomer ? "\n（新手期，本局不扣分）" : "\n（掉段保护，本局不扣分）";
                    }
                    rankLine += "\n当前积分 " + rk.after + " · 距下一段还差 " + Rank.toNext(rk.after) + " 分";
                }

                UiKit.message(GameActivity.this, win ? "胜利！" : "失败...",
                        settlementText(win ? "你是最后的赢家！" : "你被淘汰了",
                                extra + "\n当前五中币 " + Store.coins(GameActivity.this) + rankLine),
                        "回主菜单", new Runnable() { public void run() { finish(); } },
                        null, null, false);
            }
        });
    }

    /** 对局奖励：训练场以外，一局只发 1 次抽卡；发过就返回 false */
    private boolean grantDrawRewardOnce() {
        if (sTrainMode) return false;
        if (drawRewardGiven) return false;
        drawRewardGiven = true;
        Store.addDrawChance(this, 1);
        return true;
    }

    // ===== Host：真人中途淘汰（多人局还有其他人） =====
    @Override
    public void onPlayerOut(final Player p) {
        runOnUiThread(new Runnable() {
            public void run() {
                if (outDlgShown) return;
                outDlgShown = true;
                // 选择观战/返回主菜单期间先暂停，其他人不再继续打，点了观战才恢复
                game.paused = true;
                render();   // 弹窗背后留的是当前战场这一帧，不是模式背景图
                snapshotBgmPos();
                if (bgm != null) { try { bgm.pause(); } catch (Exception ignored) {} }
                final String cause = deathCause();
                // 先在战场中央亮出死因横幅，留场看清是怎么没的，停顿后再弹选择框
                showDeathBanner(cause);
                handler.postDelayed(new Runnable() {
                    public void run() {
                        if (isFinishing()) return;
                        hideDeathBanner();
                        boolean rewardNow = grantDrawRewardOnce();
                        UiKit.message(GameActivity.this, "你被淘汰了",
                                (cause.length() > 0 ? "死因：" + cause + "。\n\n" : "")
                                        + (rewardNow
                                            ? "对局奖励已到账：+1 次抽卡（现有 " + Store.drawChances(GameActivity.this)
                                              + " 次），现在就能直接回主菜单去抽，不用看完这一局。\n\n"
                                            : "")
                                        + "场上还有其他玩家，要留下观战看完，还是回主菜单？",
                                "返回主菜单", new Runnable() { public void run() { finish(); } },
                                "观战", new Runnable() {
                                    public void run() {
                                        spectating = true;
                                        game.paused = false;
                                        render();
                                        ensureBgmPlaying();
                                    }
                                }, false);
                    }
                }, 1600);
            }
        });
    }

    private View deathBanner;   // 出局停场期间显示的死因横幅

    /** 死亡停场横幅：压暗战场但不盖住战场帧，中央亮出死因，供延迟弹选择框前看清 */
    private void showDeathBanner(String cause) {
        hideDeathBanner();
        if (rootFrame == null) return;
        android.widget.FrameLayout layer = new android.widget.FrameLayout(this);
        layer.setClickable(false);
        layer.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        View scrim = new View(this);
        scrim.setBackgroundColor(0x99060E18);
        scrim.setClickable(false);
        layer.addView(scrim, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF2A1418, 0xFF160A0E});
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), 0xFFD94A4A);
        box.setBackground(bg);
        box.setPadding(dp(22), dp(16), dp(22), dp(18));

        TextView title = new TextView(this);
        title.setText("你被淘汰了");
        title.setTextColor(0xFFFF6B6B);
        title.setTextSize(19f);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        box.addView(title);

        if (cause != null && cause.length() > 0) {
            TextView c = new TextView(this);
            c.setText("死因：" + cause);
            c.setTextColor(0xFFFFC4C4);
            c.setTextSize(14f);
            c.setGravity(Gravity.CENTER);
            c.setLineSpacing(dp(4), 1f);
            c.setPadding(0, dp(10), 0, 0);
            box.addView(c);
        }
        TextView tip = new TextView(this);
        tip.setText("看清怎么没的，稍后可选观战或回主菜单");
        tip.setTextColor(0xFF9FA9BC);
        tip.setTextSize(11f);
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(0, dp(10), 0, 0);
        box.addView(tip);

        layer.addView(box, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        rootFrame.addView(layer);
        deathBanner = layer;
    }

    private void hideDeathBanner() {
        if (deathBanner != null) {
            try {
                if (deathBanner.getParent() instanceof android.view.ViewGroup)
                    ((android.view.ViewGroup) deathBanner.getParent()).removeView(deathBanner);
            } catch (Throwable ignored) {}
            deathBanner = null;
        }
    }

    // ===== 暂停菜单 =====
    private void showPauseMenu() {
        game.paused = true;
        snapshotBgmPos();
        if (bgm != null) { try { bgm.pause(); } catch (Exception ignored) {} }
        UiKit.choice(this, "暂停", "PAUSED · 对局已暂停",
                new String[]{"继续对局", "设置", "回主菜单"},
                false, false,   // 不带队号、不挂取消：暂停菜单本身就是取消
                new UiKit.OnChoice() {
                    public void onChoice(int which) {
                        if (which == 1) { showGameSettings(); return; }
                        if (which == 2) { finish(); return; }
                        resumeFromPause();
                    }
                },
                new Runnable() { public void run() { resumeFromPause(); } });
    }

    private void resumeFromPause() {
        game.paused = false;
        if (marchOn) {
            // 被控进行曲在播：接着上次位置续播，普通 BGM 保持暂停，避免两路叠加
            resumeMarchBgm();
        } else {
            ensureBgmPlaying();
        }
    }

    /** 暂停里的「设置」：真正的开关面板，关掉立刻生效、重开对局也记得 */
    private void showGameSettings() {
        final SharedPreferences sp0 = AccountManager.prefs(GameActivity.this, "wz_prefs");
        final Dialog[] dref = new Dialog[1];
        Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dref[0] = dlg;

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackground(UiKit.round(0xFF0F1622, 18, 0x33A9C6E8, 1, this));
        page.addView(UiKit.dialogHeader(this, "设置", "对局内设置 · 拨一下就生效", new Runnable() {
            public void run() { if (dref[0] != null) dref[0].dismiss(); }
        }));
        page.addView(UiKit.divider(this));

        final ScrollView sv = new ScrollView(this);
        sv.setFillViewport(false);
        sv.setClipToPadding(false);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(12), dp(16), dp(14));

        col.addView(UiKit.switchRow(this, "背景音乐", "关掉后对局里不放 BGM，主菜单也一起关", musicOn,
                new UiKit.OnToggle() {
                    public void onChanged(boolean now) {
                        musicOn = now;
                        AccountManager.prefs(GameActivity.this, "wz_prefs").edit()
                                .putString("wz_music", now ? "on" : "off").apply();
                        try {
                            if (bgm != null) {
                                if (now && !game.paused) bgm.start(); else bgm.pause();
                            }
                        } catch (Exception ignored) {}
                    }
                }), rowLp());

        col.addView(UiKit.switchRow(this, "音效", "出牌、命中、铲车、冻坏这些声音", soundOn,
                new UiKit.OnToggle() {
                    public void onChanged(boolean now) {
                        soundOn = now;
                        AccountManager.prefs(GameActivity.this, "wz_prefs").edit()
                                .putString("wz_sound", now ? "on" : "off").apply();
                    }
                }), rowLp());

        col.addView(UiKit.switchRow(this, "新版音效", "开着是这版新做的打击/防御和牌专属音；关掉就退回原来那几声响（下一局生效）",
                sfxNewOn, new UiKit.OnToggle() {
                    public void onChanged(boolean now) {
                        sfxNewOn = now;
                        AccountManager.prefs(GameActivity.this, "wz_prefs").edit()
                                .putBoolean("wz_sfx_new", now).apply();
                    }
                }), rowLp());

        col.addView(UiKit.switchRow(this, "战斗特效", "出牌飞行动画、命中冲击、伤害/回血飘字、防御护罩，全跟着这一个开关",
                fxOn(), new UiKit.OnToggle() {
                    public void onChanged(boolean now) {
                        AccountManager.prefs(GameActivity.this, "wz_prefs").edit()
                                .putBoolean("wz_fx", now).apply();
                    }
                }), rowLp());

        // 牌大小：点一下 +10%，130% 之后回到 70%
        final int curScale = sp0.getInt("wz_card_scale", 100);
        final TextView[] scaleSub = new TextView[1];
        final int[] scaleVal = {curScale};
        // switchRow 自带开关，牌大小不要开关：换成纯文字行
        LinearLayout plain = new LinearLayout(this);
        plain.setOrientation(LinearLayout.VERTICAL);
        plain.setPadding(dp(16), dp(14), dp(16), dp(14));
        plain.setBackground(UiKit.round(0xFF141C28, 14, 0x22A9C6E8, 1, this));
        TextView st = UiKit.text(this, "局内牌大小", 14.5f, UiKit.TEXT, false);
        scaleSub[0] = UiKit.text(this, "当前 " + curScale + "% · 点一下 +10%（130% 之后回 70%）", 11f, UiKit.DIM, false);
        scaleSub[0].setPadding(0, dp(4), 0, 0);
        plain.addView(st);
        plain.addView(scaleSub[0]);
        plain.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                scaleVal[0] = scaleVal[0] >= 130 ? 70 : scaleVal[0] + 10;
                AccountManager.prefs(GameActivity.this, "wz_prefs").edit()
                        .putInt("wz_card_scale", scaleVal[0]).apply();
                scaleSub[0].setText("当前 " + scaleVal[0] + "% · 退出对局重进生效");
            }
        });
        col.addView(plain, rowLp());

        col.addView(UiKit.switchRow(this, "竖屏模式", "手机竖着玩，进对局前拨；拨完整局一直竖屏", portraitOn(),
                new UiKit.OnToggle() {
                    public void onChanged(boolean now) {
                        AccountManager.prefs(GameActivity.this, "wz_prefs").edit()
                                .putString("wz_orientation", now ? "portrait" : "landscape").apply();
                        Toast.makeText(GameActivity.this, now ? "已改成竖屏，重新进对局生效" : "已改回横屏，重新进对局生效",
                                Toast.LENGTH_SHORT).show();
                    }
                }), rowLp());

        sv.addView(col);
        page.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        dlg.setContentView(page);
        dlg.setCanceledOnTouchOutside(true);
        Fullscreen.applyDialog(this, dlg);
        android.view.Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.62f),
                    (int) (getResources().getDisplayMetrics().heightPixels * 0.82f));
        }
        dlg.show();
    }

    private boolean portraitOn() {
        return "portrait".equals(AccountManager.prefs(GameActivity.this, "wz_prefs")
                .getString("wz_orientation", "landscape"));
    }

    private LinearLayout.LayoutParams rowLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        return lp;
    }

    // ===== 训练场（调试面板，与原版功能对齐） =====

    private Dialog trainingDialog;
    /** 训练场面板的滚动位置：改完血量/加完标签重建面板时接着看，不弹回最顶 */
    private ScrollView tzSv;
    private int tzScrollY = 0;
    /** 训练场换头像：相册选图回来要落到这个人身上 */
    private static final int REQ_TZ_AVATAR = 301;
    private Player pendingTzAvatar;

    private void openTraining() {
        // 重建前先把当前滚到哪记住，新面板起来再放回去
        if (tzSv != null) tzScrollY = tzSv.getScrollY();
        // 旧面板先收掉，避免连续点按钮时叠出好几层；先摘监听，防止旧面板把新面板后的对局恢复
        if (trainingDialog != null) {
            try {
                trainingDialog.setOnDismissListener(null);
                trainingDialog.dismiss();
            } catch (Throwable ignored) {}
            trainingDialog = null;
        }
        game.paused = true;
        final Dialog[] dref = new Dialog[1];

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);

        // 顶栏：橙色竖条 + 标题 + 关闭
        page.addView(UiKit.dialogHeader(this, "训练场", "调试模式 · 只改本局，不动仓库", new Runnable() {
            public void run() { if (dref[0] != null) dref[0].dismiss(); }
        }));

        TextView tip = UiKit.text(this, "血量、上限输入即改；关闭后回到对局，AI 仍按普通逻辑行动。", 10.5f, UiKit.DIM, false);
        tip.setPadding(dp(20), 0, dp(20), dp(8));
        page.addView(tip);
        page.addView(UiKit.divider(this));

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(false);
        sv.setClipToPadding(false);
        sv.setVerticalScrollBarEnabled(false);
        final android.content.res.Configuration cfg = getResources().getConfiguration();
        // 窄屏横屏（小屏手机）退回单列：两列再分三按钮会被挤窄、按钮文字放不下
        final boolean twoCol = game.players.size() == 2
                && cfg.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                && cfg.screenWidthDp >= 520;
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(twoCol ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(10), dp(16), dp(8));
        sv.addView(body, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        page.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        // 位置还原：重建面板前滚到哪，新面板就还在哪（改完血量、加完标签不用重新往下翻）
        tzSv = sv;
        final int keepTzY = tzScrollY;
        sv.post(new Runnable() {
            public void run() {
                if (keepTzY > 0) sv.scrollTo(0, keepTzY);
            }
        });

        for (int idx = 0; idx < game.players.size(); idx++) {
            final Player p = game.players.get(idx);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(13), dp(11), dp(13), dp(12));
            card.setBackground(UiKit.grad(0xFF121C29, 0xFF0C131D, 13, 0x33A9C6E8, 1, this));
            LinearLayout.LayoutParams clp;
            if (twoCol) {
                clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                clp.leftMargin = dp(4);
                clp.rightMargin = dp(4);
            } else {
                clp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                clp.bottomMargin = dp(9);
            }
            card.setLayoutParams(clp);

            // 标题行：色条 + 名字 + 血量/手牌
            LinearLayout titleRow = new LinearLayout(this);
            titleRow.setOrientation(LinearLayout.HORIZONTAL);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);
            View dot = new View(this);
            dot.setBackground(UiKit.round(p.isAI ? UiKit.RED : UiKit.BLUE, 2, 0, 0, this));
            titleRow.addView(dot, new LinearLayout.LayoutParams(dp(4), dp(24)));

            // 头像预览：换完头像在这直接能看到，不用回战场找
            FrameLayout tzAvBox = new FrameLayout(this);
            ImageView tzAv = new ImageView(this);
            tzAv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            android.graphics.Bitmap tzBmp = p.avatarPhoto == null ? null : AvatarImg.loadAiPhoto(this, p.avatarPhoto);
            if (tzBmp != null) tzAv.setImageBitmap(tzBmp);
            else tzAv.setImageDrawable(getAvatar(p));
            tzAvBox.addView(tzAv, new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER));
            LinearLayout.LayoutParams alpTz = new LinearLayout.LayoutParams(dp(34), dp(34));
            alpTz.leftMargin = dp(9);
            titleRow.addView(tzAvBox, alpTz);

            LinearLayout nameCol = new LinearLayout(this);
            nameCol.setOrientation(LinearLayout.VERTICAL);
            nameCol.setPadding(dp(9), 0, 0, 0);
            TextView name = UiKit.text(this, (p.isAI ? "[AI] " : "[你] ") + p.name,
                    14, UiKit.TEXT, true);
            nameCol.addView(name);
            TextView stats = UiKit.text(this, "HP " + p.hp + "/" + p.maxHp + "   手牌 " + p.hand.size(),
                    10, UiKit.DIM, false);
            stats.setPadding(0, dp(1), 0, 0);
            nameCol.addView(stats);
            titleRow.addView(nameCol, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            if (p.dead) {
                TextView dead = UiKit.chip(this, "已死亡", UiKit.RED);
                titleRow.addView(dead);
            } else if (p.controlled) {
                TextView ctrl = UiKit.chip(this, "被控" + (p.ctrlStacks > 0 ? p.ctrlStacks + "回合" : ""), UiKit.PURPLE);
                titleRow.addView(ctrl);
            }
            card.addView(titleRow);

            // 状态行
            StringBuilder tags = new StringBuilder();
            if (p.virus > 0) tags.append("新冠  ");
            if (p.dot > 0) tags.append("红笔").append(p.dotVal).append("  ");
            if (p.sleep) tags.append("睡眠  ");
            if (p.immunoMagic > 0) tags.append("魔免").append(p.immunoMagic).append("  ");
            if (p.headphoneMagic > 0) tags.append("免魔").append(p.headphoneMagic).append("  ");
            if (p.maskMagic > 0) tags.append("口罩防魔  ");
            if (p.roundInvincible) tags.append("无敌  ");
            if (p.dodgeCount > 0) tags.append("闪避").append(p.dodgeCount).append("  ");
            if (p.controlled) tags.append("被控").append(p.ctrlStacks > 0 ? p.ctrlStacks + "回合" : "").append("  ");
            if (p.curseSlideLeft > 0) tags.append("滑飞").append(p.curseSlideLeft).append("  ");
            if (engine != null && engine.isHated(p)) tags.append("集火").append(engine.hateTurnsLeft());
            TextView state = UiKit.text(this, tags.length() == 0 ? "状态 · 正常" : "状态 · " + tags.toString().trim(),
                    10, tags.length() == 0 ? UiKit.FAINT : 0xFFB8C8DC, false);
            state.setPadding(dp(7), dp(4), dp(7), dp(4));
            state.setBackground(UiKit.round(0x1AFFFFFF, 6, 0x22FFFFFF, 1, this));
            LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            stLp.topMargin = dp(8);
            card.addView(state, stLp);

            // 血量 / 上限
            LinearLayout hpRow = new LinearLayout(this);
            hpRow.setOrientation(LinearLayout.HORIZONTAL);
            hpRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams hpLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            hpLp.topMargin = dp(9);
            hpRow.setLayoutParams(hpLp);

            TextView hpLab = UiKit.label(this, "血量");
            hpRow.addView(hpLab, new LinearLayout.LayoutParams(dp(26), dp(38)));
            final EditText hpIn = UiKit.edit(this, String.valueOf(p.hp), 52);
            hpRow.addView(hpIn);

            View gap = new View(this);
            hpRow.addView(gap, new LinearLayout.LayoutParams(dp(12), dp(1)));

            TextView mxLab = UiKit.label(this, "上限");
            hpRow.addView(mxLab, new LinearLayout.LayoutParams(dp(26), dp(38)));
            final EditText mxIn = UiKit.edit(this, String.valueOf(p.maxHp), 52);
            hpRow.addView(mxIn);

            // 输入即生效：边打边设，不弹提示、不靠回车或点外框
            hpIn.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                public void onTextChanged(CharSequence s, int a, int b, int c) {}
                public void afterTextChanged(android.text.Editable e) {
                    try { p.hp = Math.max(0, Math.min(p.maxHp, Integer.parseInt(e.toString()))); } catch (Exception ex) {}
                    // 血量与生死必须同步：从 0 改上来的人当场复活，改成 0 的人当场判死
                    p.dead = p.hp <= 0;
                    render();
                }
            });

            mxIn.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                public void onTextChanged(CharSequence s, int a, int b, int c) {}
                public void afterTextChanged(android.text.Editable e) {
                    try {
                        int v2 = Integer.parseInt(e.toString());
                        if (v2 >= 1) { p.maxHp = v2; if (p.hp > p.maxHp) p.hp = p.maxHp; }
                    } catch (Exception ex) {}
                    render();
                }
            });
            card.addView(hpRow);

            // 动作按钮：3 列铺满，每个按钮都占满自己的格子
            java.util.List<TextView> acts = new java.util.ArrayList<TextView>();
            TextView bTags = UiKit.action(this, "标签", 0xFF6A4FA8);
            bTags.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openTzTags(p); } });
            acts.add(bTags);
            TextView bRename = UiKit.action(this, "改名", 0xFF4A5A8A);
            bRename.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { tzRename(p); } });
            acts.add(bRename);
            // 换头像：AI 从相册选；自己那张在设置里换，这里给个直达入口
            if (p.isAI) {
                TextView bAv = UiKit.action(this, "换头像", 0xFF2F7A6A);
                bAv.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { tzPickAvatar(p); } });
                acts.add(bAv);
            }
            TextView bAdd = UiKit.action(this, "加牌", 0xFF2C6FA8);
            bAdd.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openTzPick(p); } });
            acts.add(bAdd);
            // 杀死：铲车就是直接铲死，这里直接一刀，不给牌
            TextView bKillIt = UiKit.action(this, "杀死", 0xFF9E3030);
            bKillIt.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                p.dead = true;
                p.hp = 0;
                toast(p.name + "被杀死");
                render(); openTraining();
            }});
            acts.add(bKillIt);
            TextView bDel = UiKit.action(this, "删牌", 0xFF394456);
            bDel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                if (!p.hand.isEmpty()) game.addDiscard(p.hand.remove(p.hand.size()-1));
                render(); openTraining();
            }});
            acts.add(bDel);
            // 新冠 / 红笔 / 睡眠 / 魔免 都收进「标签」面板，卡片按钮压到 3 行，一屏全见不用滚
            // 「清状态」由标签面板底部的「全清」负责，卡片只留 5 个按钮，两行铺满一屏
            // 「杀死 / 复活」也并进标签面板里的「死亡」项：点一下当场死，再点一下满血复活

            LinearLayout grid = new LinearLayout(this);
            grid.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            glp.topMargin = dp(8);
            grid.setLayoutParams(glp);
            for (int i = 0; i < acts.size(); i += 3) {
                LinearLayout line = new LinearLayout(this);
                line.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
                llp.topMargin = i == 0 ? 0 : dp(4);
                line.setLayoutParams(llp);
                int count = Math.min(3, acts.size() - i);
                if (count == 1) {
                    View left = new View(this);
                    line.addView(left, new LinearLayout.LayoutParams(0, dp(1), 1f));
                }
                for (int j = 0; j < count; j++) {
                    TextView b = acts.get(i + j);
                    LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, dp(40), 1f);
                    blp.setMargins(dp(3), 0, dp(3), 0);
                    line.addView(b, blp);
                }
                if (count == 1) {
                    View right = new View(this);
                    line.addView(right, new LinearLayout.LayoutParams(0, dp(1), 1f));
                } else {
                    for (int j = count; j < 3; j++) {
                        View empty = new View(this);
                        line.addView(empty, new LinearLayout.LayoutParams(0, dp(1), 1f));
                    }
                }
                grid.addView(line);
            }
            card.addView(grid);
            body.addView(card);
        }

        // 底部关闭
        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setPadding(dp(18), dp(8), dp(18), dp(14));
        TextView done = UiKit.primary(this, "关闭并回到对局");
        done.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (dref[0] != null) dref[0].dismiss();
        }});
        foot.addView(done, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(46)));
        page.addView(foot);

        float panelH = 0.96f;
        if (twoCol && getResources().getConfiguration().screenHeightDp >= 640) panelH = 0.68f;
        Dialog d = UiKit.dialog(this, page, 0.96f, panelH);
        dref[0] = d;
        trainingDialog = d;
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface x) {
                tzScrollY = sv.getScrollY();
                tzSv = null;
                trainingDialog = null;
                game.paused = false;
                render();
            }
        });
    }

    // 自选加牌：弹出卡牌贴图网格
    /** 训练场：给 AI 从相册换头像 */
    private void tzPickAvatar(final Player p) {
        pendingTzAvatar = p;
        try {
            Intent i = new Intent(Intent.ACTION_PICK);
            i.setType("image/*");
            startActivityForResult(i, REQ_TZ_AVATAR);
        } catch (Exception e) {
            pendingTzAvatar = null;
            toast("打不开相册");
        }
    }

    /** 训练场换头像：选完图只挂本局，不写盘；下次进训练场恢复默认（和改 AI 名称一样） */
    private void onTzAvatarPicked(Intent data) {
        final Player p = pendingTzAvatar;
        pendingTzAvatar = null;
        if (p == null) return;
        if (data == null || data.getData() == null) return;
        InputStream is = null;
        try {
            is = getContentResolver().openInputStream(data.getData());
            String fileName = AvatarImg.saveAiPhoto(this, p.name, is);
            if (fileName == null) { toast("图片读取失败"); return; }
            p.avatarPhoto = fileName;
            toast(p.name + "的头像换好了（仅本局有效）");
            render();
            openTraining();
        } catch (Exception e) {
            toast("图片读取失败");
        } finally {
            try { if (is != null) is.close(); } catch (Exception ignored) {}
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_TZ_AVATAR) {
            if (res == RESULT_OK) onTzAvatarPicked(data);
            else pendingTzAvatar = null;
        }
    }

    /** 训练场：给指定玩家改名字 */
    private void tzRename(final Player p) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(8), dp(18), 0);
        final EditText in = new EditText(this);
        in.setText(p.name);
        in.setSingleLine(true);
        in.setSelectAllOnFocus(true);
        in.setTextColor(0xFFE6EDF6);
        in.setHintTextColor(0xFF5F6B7E);
        box.addView(in, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42)));
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("改名字（当前：" + p.name + "）")
                .setView(box)
                .setPositiveButton("改", null)
                .setNegativeButton("取消", null)
                .create();
        Fullscreen.applyDialog(this, d);
        d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String n = in.getText().toString().trim();
                if (n.length() == 0) { toast("名字不能空着"); return; }
                if (n.length() > 12) n = n.substring(0, 12);
                p.name = n;
                d.dismiss();
                toast("改好了：" + n);
                render();
                openTraining();
            }
        });
    }

    /** 训练场：给指定玩家加/清标签，带回合数的按面板上的回合数算 */
    private void openTzTags(final Player p) {
        final Dialog[] dref = new Dialog[1];
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(UiKit.dialogHeader(this, "给 " + p.name + " 加/清标签",
                "点格子加上去（用上面的回合数）· 下面「已激活」点名字改剩余回合，点 × 删掉", new Runnable() {
                    public void run() { if (dref[0] != null) dref[0].dismiss(); }
                }));

        LinearLayout turnRow = new LinearLayout(this);
        turnRow.setOrientation(LinearLayout.HORIZONTAL);
        turnRow.setGravity(Gravity.CENTER_VERTICAL);
        turnRow.setPadding(dp(18), dp(2), dp(18), dp(9));
        TextView lab = UiKit.label(this, "回合");
        turnRow.addView(lab, new LinearLayout.LayoutParams(dp(34), dp(38)));
        final EditText turns = UiKit.edit(this, "3", 56);
        turnRow.addView(turns);
        TextView hint = UiKit.text(this, "被控 / 红笔 / 滑飞 / 免魔 / 伪装 / 雪人 / 保暖 / 集火 / 防御 / 伤害+ 都按这个数",
                9.5f, UiKit.DIM, false);
        hint.setPadding(dp(10), 0, 0, 0);
        turnRow.addView(hint, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        page.addView(turnRow);
        page.addView(UiKit.divider(this));

        final String[] tags = {
                "新冠", "红笔", "睡觉", "被控", "滑飞", "免魔",
                "口罩防魔", "无敌", "闪避", "免控", "复活", "伪装",
                "雪人", "保暖", "集火", "滑倒", "屁", "防御+",
                "永久防御+", "伤害+", "伤害×2", "死亡"
        };

        final ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(14), dp(8), dp(14), dp(8));
        sv.addView(grid, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        page.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // 已激活标签：点哪个删哪个（自选删除）
        TextView activeLab = UiKit.text(this, "已激活 · 点一下就删掉这一个", 10f, UiKit.FAINT, false);
        activeLab.setPadding(dp(18), dp(2), dp(18), 2);
        page.addView(activeLab);
        HorizontalScrollView activeWrap = new HorizontalScrollView(this);
        activeWrap.setHorizontalScrollBarEnabled(false);
        final LinearLayout activeRow = new LinearLayout(this);
        activeRow.setOrientation(LinearLayout.HORIZONTAL);
        activeRow.setPadding(dp(16), dp(3), dp(16), dp(3));
        activeWrap.addView(activeRow, new HorizontalScrollView.LayoutParams(
                HorizontalScrollView.LayoutParams.WRAP_CONTENT, dp(32)));
        page.addView(activeWrap, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38)));

        final TextView note = UiKit.text(this, tzStateLine(p), 11, 0xFFB8C8DC, false);
        note.setPadding(dp(18), dp(4), dp(18), dp(2));
        final Runnable redraw = new Runnable() {
            public void run() {
                note.setText(tzStateLine(p));
                render();
            }
        };
        final Runnable[] rebuildRef = new Runnable[1];
        rebuildRef[0] = new Runnable() {
            public void run() {
                // 整块重建前先记下滚到哪，重建完放回去，加完一个标签别弹回最顶
                final int keepY = sv.getScrollY();
                // 简单粗暴：整块重建，保证每个格子的开/关文案都是最新
                grid.removeAllViews();
                activeRow.removeAllViews();
                boolean anyOn = false;
                for (int k = 0; k < tags.length; k++) {
                    final String at = tags[k];
                    if (!tzTagOn(p, at)) continue;
                    anyOn = true;
                    LinearLayout chip = new LinearLayout(GameActivity.this);
                    chip.setOrientation(LinearLayout.HORIZONTAL);
                    chip.setGravity(Gravity.CENTER_VERTICAL);
                    chip.setBackground(UiKit.round(0xFF2E7BC4, 7, 0xFF64B4F0, 1, GameActivity.this));
                    boolean hasTurns = tzTagHasTurns(at);
                    TextView nm = UiKit.text(GameActivity.this, tzTagLabel(p, at), 11.5f, 0xFFFFFFFF, true);
                    nm.setPadding(dp(9), 0, dp(2), 0);
                    nm.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            tzEditTurns(p, at, new Runnable() {
                                public void run() { rebuildRef[0].run(); redraw.run(); }
                            });
                        }
                    });
                    chip.addView(nm, new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT, dp(30)));
                    TextView del = UiKit.text(GameActivity.this, "×", 13, 0xFFFFFFFF, true);
                    del.setGravity(Gravity.CENTER);
                    del.setPadding(dp(2), 0, dp(7), 0);
                    del.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            tzToggle(p, at, 1);   // 当前是开，toggle 一次就是清掉这一个
                            rebuildRef[0].run();
                            redraw.run();
                        }
                    });
                    chip.addView(del, new LinearLayout.LayoutParams(dp(24), dp(30)));
                    if (!hasTurns) nm.setAlpha(0.72f);
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT, dp(30));
                    clp.setMargins(dp(3), 0, dp(3), 0);
                    activeRow.addView(chip, clp);
                }
                if (!anyOn) {
                    TextView none = UiKit.text(GameActivity.this, "（现在没有任何标签，点上面的格子加）", 10f, UiKit.FAINT, false);
                    activeRow.addView(none);
                }
                for (int i = 0; i < tags.length; i += 6) {
                    LinearLayout line = new LinearLayout(GameActivity.this);
                    line.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, dp(36));
                    llp.topMargin = i == 0 ? 0 : dp(5);
                    line.setLayoutParams(llp);
                    int count = Math.min(6, tags.length - i);
                    for (int j = 0; j < count; j++) {
                        final String tag = tags[i + j];
                        boolean on = tzTagOn(p, tag);
                        TextView b = UiKit.action(GameActivity.this, tzTagLabel(p, tag), on ? 0xFF2E7BC4 : 0xFF394456);
                        if (on) b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                        b.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) {
                                int t = 3;
                                try { t = Math.max(1, Integer.parseInt(turns.getText().toString().trim())); }
                                catch (Exception e) { t = 3; }
                                tzToggle(p, tag, t);
                                rebuildRef[0].run();
                                redraw.run();
                            }
                        });
                        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, dp(32), 1f);
                        blp.setMargins(dp(3), 0, dp(3), 0);
                        line.addView(b, blp);
                    }
                    for (int j = count; j < 6; j++) {
                        line.addView(new View(GameActivity.this), new LinearLayout.LayoutParams(0, dp(1), 1f));
                    }
                    grid.addView(line);
                }
                sv.post(new Runnable() {
                    public void run() {
                        if (keepY > 0) sv.scrollTo(0, keepY);
                    }
                });
            }
        };
        rebuildRef[0].run();
        page.addView(note);

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        foot.setPadding(dp(18), dp(6), dp(18), dp(12));
        TextView allClear = UiKit.action(this, "全清", 0xFF4A5568);
        allClear.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                tzClearAll(p);
                rebuildRef[0].run();
                redraw.run();
            }
        });
        foot.addView(allClear, new LinearLayout.LayoutParams(dp(88), dp(40)));
        View sp = new View(this);
        foot.addView(sp, new LinearLayout.LayoutParams(0, dp(1), 1f));
        TextView done = UiKit.primary(this, "完成");
        done.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (dref[0] != null) dref[0].dismiss(); }
        });
        foot.addView(done, new LinearLayout.LayoutParams(dp(96), dp(40)));
        page.addView(foot);

        Dialog d = UiKit.dialog(this, page, 0.94f, 0.90f);
        dref[0] = d;
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface x) { openTraining(); }
        });
    }

    /** 这些标签有「剩余回合 / 次数」可调；布尔型只能开或关 */
    private boolean tzTagHasTurns(String tag) {
        return tag.equals("红笔") || tag.equals("被控") || tag.equals("滑飞")
                || tag.equals("免魔") || tag.equals("口罩防魔") || tag.equals("伪装")
                || tag.equals("雪人") || tag.equals("保暖") || tag.equals("集火")
                || tag.equals("屁") || tag.equals("防御+") || tag.equals("永久防御+")
                || tag.equals("伤害+");
    }

    private int tzTagTurns(Player p, String tag) {
        if (tag.equals("红笔")) return Math.max(1, p.dot);
        if (tag.equals("被控")) return Math.max(1, p.ctrlStacks);
        if (tag.equals("滑飞")) return Math.max(1, p.curseSlideLeft);
        if (tag.equals("免魔")) return Math.max(1, p.immunoMagic);
        if (tag.equals("口罩防魔")) return p.maskMagic > 0 ? 1 : 0;
        if (tag.equals("伪装")) return Math.max(1, p.spyLeft);
        if (tag.equals("雪人")) return Math.max(1, p.snowmanLeft);
        if (tag.equals("保暖")) return Math.max(1, p.coldGuardLeft);
        if (tag.equals("集火")) return Math.max(1, p.hateTurnsLeft);
        if (tag.equals("屁")) return Math.max(1, p.reflectAllMagic);
        if (tag.equals("防御+")) return Math.max(1, p.physBlock);
        if (tag.equals("永久防御+")) return Math.max(1, p.permPhysBlock);
        if (tag.equals("伤害+")) return Math.max(1, p.bonusDmg + p.flatDmg);
        return 1;
    }

    private void tzSetTurns(Player p, String tag, int v) {
        if (tag.equals("红笔")) {
            if (v <= 0) { p.dot = 0; p.dotVal = 0; } else { p.dot = v; p.dotVal = 1; }
            return;
        }
        if (tag.equals("被控")) {
            if (v <= 0) { p.controlled = false; p.ctrlStacks = 0; }
            else { p.controlled = true; p.ctrlStacks = v; p.controlSkipped = false; }
            return;
        }
        if (tag.equals("滑飞")) { p.curseSlideLeft = v; return; }
        if (tag.equals("免魔")) { p.immunoMagic = v; return; }
        if (tag.equals("口罩防魔")) { p.maskMagic = v > 0 ? 1 : 0; return; }
        if (tag.equals("伪装")) { p.spyLeft = v; return; }
        if (tag.equals("雪人")) { p.snowmanLeft = v; return; }
        if (tag.equals("保暖")) { p.coldGuardLeft = v; return; }
        if (tag.equals("集火")) {
            if (p.hateTarget == null) {
                for (Player o : game.players) if (o != p && !o.dead) { p.hateTarget = o; break; }
            }
            p.hateTurnsLeft = v;
            return;
        }
        if (tag.equals("屁")) { p.reflectAllMagic = v; return; }
        if (tag.equals("防御+")) { p.physBlock = v; return; }
        if (tag.equals("永久防御+")) { p.permPhysBlock = v; return; }
        if (tag.equals("伤害+")) { p.bonusDmg = v; p.flatDmg = 0; return; }
    }

    /** 每个可调标签填的是什么：回合 / 防御值 / 伤害值 / 次数 */
    private String tzTagUnit(String tag) {
        if (tag.equals("防御+") || tag.equals("永久防御+")) return "防御值";
        if (tag.equals("伤害+")) return "伤害值";
        if (tag.equals("口罩防魔")) return "是否生效";
        return "剩余回合";
    }

    /** 点已激活标签的名字：改它的剩余回合 / 次数 */
    private void tzEditTurns(final Player p, final String tag, final Runnable after) {
        if (!tzTagHasTurns(tag)) {
            toast(tag + " 只有开/关，没有回合数；要清就点 ×");
            return;
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(6), dp(18), 0);
        String unit = tzTagUnit(tag);
        String nowWord = tag.equals("防御+") ? "现在防御 +" + tzTagTurns(p, tag)
                : tag.equals("永久防御+") ? "现在永久防御 +" + tzTagTurns(p, tag)
                : tag.equals("伤害+") ? "现在伤害 +" + tzTagTurns(p, tag)
                : "现在剩 " + tzTagTurns(p, tag);
        TextView tip = UiKit.text(this, "「" + tag + "」" + nowWord + "，填新" + unit
                + "（0 ~ 99，填 0 就是直接去掉）", 11, UiKit.DIM, false);
        tip.setPadding(0, 0, 0, dp(6));
        box.addView(tip);
        final EditText in = UiKit.edit(this, String.valueOf(tzTagTurns(p, tag)), 60);
        in.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        box.addView(in, new LinearLayout.LayoutParams(dp(90), dp(40)));
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("改「" + tag + "」的" + unit)
                .setView(box)
                .setPositiveButton("改成这个数", null)
                .setNegativeButton("不改", null)
                .create();
        Fullscreen.applyDialog(this, d);
        d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int val;
                try { val = Integer.parseInt(in.getText().toString().trim()); }
                catch (Exception e) { toast("要填数字"); return; }
                if (val < 0 || val > 99) { toast("填 0 到 99"); return; }
                tzSetTurns(p, tag, val);
                d.dismiss();
                if (after != null) after.run();
            }
        });
    }

    private boolean tzTagOn(Player p, String tag) {
        if (tag.equals("新冠")) return p.virus > 0;
        if (tag.equals("红笔")) return p.dot > 0;
        if (tag.equals("睡觉")) return p.sleep;
        if (tag.equals("被控")) return p.controlled;
        if (tag.equals("滑飞")) return p.curseSlideLeft > 0;
        if (tag.equals("免魔")) return p.immunoMagic > 0;
        if (tag.equals("口罩防魔")) return p.maskMagic > 0;
        if (tag.equals("无敌")) return p.roundInvincible;
        if (tag.equals("闪避")) return p.dodgeCount > 0;
        if (tag.equals("免控")) return p.immuneControl;
        if (tag.equals("复活")) return p.deathsave;
        if (tag.equals("伪装")) return p.spyLeft > 0;
        if (tag.equals("雪人")) return p.snowmanLeft > 0;
        if (tag.equals("保暖")) return p.coldGuardLeft > 0;
        if (tag.equals("集火")) return p.hateTurnsLeft > 0;
        if (tag.equals("滑倒")) return p.slipLeft > 0;
        if (tag.equals("屁")) return p.reflectAllMagic > 0;
        if (tag.equals("防御+")) return p.physBlock > 0;
        if (tag.equals("永久防御+")) return p.permPhysBlock > 0;
        if (tag.equals("伤害+")) return p.bonusDmg > 0 || p.flatDmg > 0;
        if (tag.equals("伤害×2")) return p.dmgX2;
        if (tag.equals("恶心")) return p.tauntBy != null;
        if (tag.equals("死亡")) return p.dead;
        return false;
    }

    private String tzTagLabel(Player p, String tag) {
        if (tag.equals("被控") && p.controlled) return "被控" + Math.max(1, p.ctrlStacks);
        if (tag.equals("红笔") && p.dot > 0) return "红笔" + p.dot;
        if (tag.equals("滑飞") && p.curseSlideLeft > 0) return "滑飞" + p.curseSlideLeft;
        if (tag.equals("免魔") && p.immunoMagic > 0) return "免魔" + p.immunoMagic;
        if (tag.equals("口罩防魔") && p.maskMagic > 0) return "口罩";
        if (tag.equals("伪装") && p.spyLeft > 0) return "伪装" + p.spyLeft;
        if (tag.equals("雪人") && p.snowmanLeft > 0) return "雪人" + p.snowmanLeft;
        if (tag.equals("保暖") && p.coldGuardLeft > 0) return "保暖" + p.coldGuardLeft;
        if (tag.equals("集火") && p.hateTurnsLeft > 0) return "集火" + p.hateTurnsLeft;
        if (tag.equals("防御+") && p.physBlock > 0) return "防御+" + p.physBlock;
        if (tag.equals("永久防御+") && p.permPhysBlock > 0) return "永久防御+" + p.permPhysBlock;
        if (tag.equals("伤害+")) {
            int v = p.bonusDmg + p.flatDmg;
            if (v > 0) return "伤害+" + v;
        }
        return tag;
    }

    private void tzToggle(Player p, String tag, int turns) {
        if (tag.equals("新冠")) { p.virus = p.virus > 0 ? 0 : 1; return; }
        if (tag.equals("红笔")) {
            if (p.dot > 0) { p.dot = 0; p.dotVal = 0; } else { p.dot = turns; p.dotVal = 1; }
            return;
        }
        if (tag.equals("睡觉")) { p.sleep = !p.sleep; return; }
        if (tag.equals("被控")) {
            if (p.controlled) { p.controlled = false; p.ctrlStacks = 0; p.ctrlChain = 0; p.controlSkipped = false; }
            else { p.controlled = true; p.ctrlStacks = turns; p.ctrlChain = 0; p.controlSkipped = false; p.coldControl = false; }
            return;
        }
        if (tag.equals("滑飞")) { p.curseSlideLeft = p.curseSlideLeft > 0 ? 0 : turns; return; }
        if (tag.equals("免魔")) { p.immunoMagic = p.immunoMagic > 0 ? 0 : turns; return; }
        if (tag.equals("口罩防魔")) { p.maskMagic = p.maskMagic > 0 ? 0 : 1; return; }
        if (tag.equals("无敌")) { p.roundInvincible = !p.roundInvincible; return; }
        if (tag.equals("闪避")) { p.dodgeCount = p.dodgeCount > 0 ? 0 : 1; return; }
        if (tag.equals("免控")) { p.immuneControl = !p.immuneControl; return; }
        if (tag.equals("复活")) { p.deathsave = !p.deathsave; return; }
        if (tag.equals("伪装")) { p.spyLeft = p.spyLeft > 0 ? 0 : turns; return; }
        if (tag.equals("雪人")) { p.snowmanLeft = p.snowmanLeft > 0 ? 0 : turns; return; }
        if (tag.equals("保暖")) { p.coldGuardLeft = p.coldGuardLeft > 0 ? 0 : turns; return; }
        if (tag.equals("集火")) {
            if (p.hateTurnsLeft > 0) { p.hateTurnsLeft = 0; p.hateTarget = null; }
            else {
                Player enemy = null;
                for (Player o : game.players) if (o != p && !o.dead) { enemy = o; break; }
                p.hateTarget = enemy;
                p.hateTurnsLeft = turns;
            }
            return;
        }
        if (tag.equals("滑倒")) { p.slipLeft = p.slipLeft > 0 ? 0 : 1; return; }
        if (tag.equals("屁")) { p.reflectAllMagic = p.reflectAllMagic > 0 ? 0 : turns; return; }
        if (tag.equals("防御+")) { p.physBlock = p.physBlock > 0 ? 0 : turns; return; }
        if (tag.equals("永久防御+")) { p.permPhysBlock = p.permPhysBlock > 0 ? 0 : turns; return; }
        if (tag.equals("伤害+")) {
            if (p.bonusDmg > 0 || p.flatDmg > 0) { p.bonusDmg = 0; p.flatDmg = 0; }
            else { p.bonusDmg = turns; }
            return;
        }
        if (tag.equals("伤害×2")) { p.dmgX2 = !p.dmgX2; return; }
        if (tag.equals("恶心")) {
            if (p.tauntBy != null) { p.tauntBy = null; }
            else {
                Player enemy = null;
                for (Player o : game.players) if (o != p && !o.dead) { enemy = o; break; }
                p.tauntBy = enemy;
            }
            return;
        }
        if (tag.equals("死亡")) {
            if (p.dead) { p.dead = false; p.hp = Math.max(1, p.maxHp); }
            else { p.dead = true; p.hp = 0; }
            return;
        }
    }

    private void tzClearAll(Player p) {
        p.virus = 0; p.dot = 0; p.dotVal = 0; p.sleep = false;
        p.immunoMagic = 0; p.headphoneMagic = 0; p.maskMagic = 0; p.reflectAllMagic = 0;
        p.roundInvincible = false; p.dodgeCount = 0; p.immuneControl = false; p.deathsave = false;
        p.controlled = false; p.ctrlStacks = 0; p.ctrlChain = 0; p.controlSkipped = false;
        p.curseSlideLeft = 0; p.slipLeft = 0; p.spyLeft = 0; p.snowmanLeft = 0; p.coldGuardLeft = 0;
        p.physBlock = 0; p.permPhysBlock = 0; p.bonusDmg = 0; p.flatDmg = 0; p.dmgX2 = false;
        p.hateTurnsLeft = 0; p.hateTarget = null; p.tauntBy = null;
    }

    /** 标签面板底部那行当前状态 */
    private String tzStateLine(Player p) {
        StringBuilder b = new StringBuilder("当前 · ");
        if (p.dead) b.append("死亡  ");
        if (p.controlled) b.append("被控").append(Math.max(1, p.ctrlStacks)).append("回合  ");
        if (p.virus > 0) b.append("新冠  ");
        if (p.dot > 0) b.append("红笔").append(p.dot).append("  ");
        if (p.sleep) b.append("睡觉  ");
        if (p.immunoMagic > 0) b.append("免魔").append(p.immunoMagic).append("  ");
        if (p.maskMagic > 0) b.append("口罩  ");
        if (p.spyLeft > 0) b.append("伪装").append(p.spyLeft).append("  ");
        if (p.snowmanLeft > 0) b.append("雪人").append(p.snowmanLeft).append("  ");
        if (p.snowmanLeft <= 0 && p.coldGuardLeft > 0) b.append("保暖").append(p.coldGuardLeft).append("  ");
        if (p.physBlock > 0) b.append("防御+").append(p.physBlock).append("  ");
        if (p.permPhysBlock > 0) b.append("永久防御+").append(p.permPhysBlock).append("  ");
        if (p.bonusDmg > 0 || p.flatDmg > 0) b.append("伤害+").append(p.bonusDmg + p.flatDmg).append("  ");
        if (p.dmgX2) b.append("伤害×2  ");
        if (p.hateTurnsLeft > 0) b.append("集火").append(p.hateTurnsLeft).append("  ");
        if (b.toString().equals("当前 · ")) b.append("没有任何标签");
        return b.toString().trim();
    }

    /** 手机点外卖：牌库整副摊出来（卡面贴图 + 搜索），玩家自己点一张当外卖 */
    @Override
    public void pickPhoneOrder(java.util.List<CardDef> pool, final GameEngine.PhoneOrderCallback cb) {
        final java.util.List<CardDef> all = new ArrayList<CardDef>(pool);
        final java.util.List<CardDef> shown = new ArrayList<CardDef>(all);
        final Dialog[] dref = new Dialog[1];
        final boolean[] answered = { false };

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(UiKit.dialogHeader(this, "手机 · 点外卖",
                "点卡面下单 · 3 回合后送到 · 可搜索", new Runnable() {
                    public void run() { if (dref[0] != null) dref[0].dismiss(); }
                }));

        final EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setTextSize(14);
        search.setTextColor(UiKit.TEXT);
        search.setHintTextColor(UiKit.DIM);
        search.setHint("搜外卖，比如 校服 / 铲车 / 奶茶");
        search.setIncludeFontPadding(false);
        search.setPadding(dp(16), 0, dp(16), 0);
        search.setBackground(UiKit.round(0xFF09111A, 8, 0x3DA9C6E8, 1, this));
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        if (android.os.Build.VERSION.SDK_INT >= 21) search.setBackgroundTintList(null);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        slp.setMargins(dp(18), dp(2), dp(18), dp(8));
        page.addView(search, slp);

        final TextView count = UiKit.text(this, "整副 " + all.size() + " 张，随便挑一张", 10, UiKit.DIM, false);
        count.setPadding(dp(20), 0, dp(20), dp(8));
        page.addView(count);
        page.addView(UiKit.divider(this));

        GridView gv = new GridView(this);
        gv.setNumColumns(4);
        gv.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        gv.setPadding(dp(12), dp(10), dp(12), dp(8));
        gv.setHorizontalSpacing(dp(6));
        gv.setVerticalSpacing(dp(8));
        gv.setClipToPadding(false);
        gv.setVerticalScrollBarEnabled(false);
        final android.widget.BaseAdapter adapter = new android.widget.BaseAdapter() {
            public int getCount() { return shown.size(); }
            public Object getItem(int pos) { return shown.get(pos); }
            public long getItemId(int pos) { return pos; }
            public View getView(int pos, View convertView, android.view.ViewGroup parent) {
                CardDef d = shown.get(pos);
                LinearLayout box = new LinearLayout(GameActivity.this);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setGravity(Gravity.CENTER_HORIZONTAL);
                box.setPadding(dp(3), dp(3), dp(3), dp(3));
                box.setBackground(UiKit.round(0x14FFFFFF, 8, 0x22FFFFFF, 1, GameActivity.this));
                box.setLayoutParams(new android.widget.AbsListView.LayoutParams(
                        android.widget.AbsListView.LayoutParams.MATCH_PARENT, dp(100)));

                ImageView iv = new ImageView(GameActivity.this);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                loadCard(iv, d.id);
                box.addView(iv, new LinearLayout.LayoutParams(dp(58), dp(78)));

                TextView nm = UiKit.text(GameActivity.this, d.name, 9, UiKit.TEXT, false);
                nm.setGravity(Gravity.CENTER);
                nm.setSingleLine(true);
                nm.setEllipsize(TextUtils.TruncateAt.END);
                box.addView(nm, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
                return box;
            }
        };
        gv.setAdapter(adapter);

        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence c, int a, int b, int d) { }
            public void onTextChanged(CharSequence c, int a, int b, int d) { }
            public void afterTextChanged(android.text.Editable e) {
                String q = e == null ? "" : e.toString().trim().toLowerCase();
                shown.clear();
                for (CardDef d : all) {
                    if (q.length() == 0 || d.name.toLowerCase().contains(q)
                            || d.id.toLowerCase().contains(q)) shown.add(d);
                }
                adapter.notifyDataSetChanged();
                count.setText(q.length() == 0
                        ? ("整副 " + all.size() + " 张，随便挑一张")
                        : ("搜到 " + shown.size() + " 张"));
            }
        });

        gv.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            public void onItemClick(android.widget.AdapterView<?> parent, View v, int pos, long id) {
                if (answered[0]) return;
                if (pos < 0 || pos >= shown.size()) return;
                CardDef pick = shown.get(pos);
                answered[0] = true;
                if (dref[0] != null) dref[0].dismiss();
                cb.picked(pick);
            }
        });
        page.addView(gv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        foot.setPadding(dp(18), dp(8), dp(18), dp(14));
        TextView cancel = UiKit.action(this, "不点了", 0xFF394456);
        cancel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (dref[0] != null) dref[0].dismiss();
        }});
        foot.addView(cancel, new LinearLayout.LayoutParams(dp(96), dp(38)));
        page.addView(foot);

        Dialog d = UiKit.dialog(this, page, 0.90f, 0.88f);
        dref[0] = d;
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface x) {
                if (!answered[0]) {
                    answered[0] = true;
                    cb.canceled();
                }
            }
        });
    }

    /** 多选摸牌：把牌堆摊开，玩家自己挑 n 张（点卡面切换选中，选满确认） */
    public void pickNFromDeck(java.util.List<CardDef> pool, final int n, final GameEngine.MultiPickCallback cb) {
        final java.util.List<CardDef> all = new ArrayList<CardDef>(pool);
        final java.util.List<CardDef> shown = new ArrayList<CardDef>(all);
        final java.util.LinkedHashSet<CardDef> picked = new java.util.LinkedHashSet<CardDef>();
        final Dialog[] dref = new Dialog[1];
        final boolean[] answered = { false };

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(UiKit.dialogHeader(this, "自选摸牌",
                "点卡面选中 · 挑满 " + n + " 张 · 可搜索", new Runnable() {
                    public void run() { if (dref[0] != null) dref[0].dismiss(); }
                }));

        final EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setTextSize(14);
        search.setTextColor(UiKit.TEXT);
        search.setHintTextColor(UiKit.DIM);
        search.setHint("搜牌名，比如 校服 / 铲车 / 奶茶");
        search.setIncludeFontPadding(false);
        search.setPadding(dp(16), 0, dp(16), 0);
        search.setBackground(UiKit.round(0xFF09111A, 8, 0x3DA9C6E8, 1, this));
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        if (android.os.Build.VERSION.SDK_INT >= 21) search.setBackgroundTintList(null);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        slp.setMargins(dp(18), dp(2), dp(18), dp(8));
        page.addView(search, slp);

        final TextView count = UiKit.text(this, "牌堆 " + all.size() + " 张，已选 0/" + n, 10, UiKit.DIM, false);
        count.setPadding(dp(20), 0, dp(20), dp(8));
        page.addView(count);
        page.addView(UiKit.divider(this));

        GridView gv = new GridView(this);
        gv.setNumColumns(4);
        gv.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        gv.setPadding(dp(12), dp(10), dp(12), dp(8));
        gv.setHorizontalSpacing(dp(6));
        gv.setVerticalSpacing(dp(8));
        gv.setClipToPadding(false);
        gv.setVerticalScrollBarEnabled(false);
        final android.widget.BaseAdapter adapter = new android.widget.BaseAdapter() {
            public int getCount() { return shown.size(); }
            public Object getItem(int pos) { return shown.get(pos); }
            public long getItemId(int pos) { return pos; }
            public View getView(int pos, View convertView, android.view.ViewGroup parent) {
                CardDef d = shown.get(pos);
                boolean sel = picked.contains(d);
                LinearLayout box = new LinearLayout(GameActivity.this);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setGravity(Gravity.CENTER_HORIZONTAL);
                box.setPadding(dp(3), dp(3), dp(3), dp(3));
                box.setBackground(UiKit.round(sel ? 0x33F2B84B : 0x14FFFFFF, 8,
                        sel ? 0xFFF2B84B : 0x22FFFFFF, 1, GameActivity.this));
                box.setLayoutParams(new android.widget.AbsListView.LayoutParams(
                        android.widget.AbsListView.LayoutParams.MATCH_PARENT, dp(100)));

                ImageView iv = new ImageView(GameActivity.this);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                loadCard(iv, d.id);
                box.addView(iv, new LinearLayout.LayoutParams(dp(58), dp(78)));

                TextView nm = UiKit.text(GameActivity.this, (sel ? "✓ " : "") + d.name, 9,
                        sel ? 0xFFF2B84B : UiKit.TEXT, false);
                nm.setGravity(Gravity.CENTER);
                nm.setSingleLine(true);
                nm.setEllipsize(TextUtils.TruncateAt.END);
                box.addView(nm, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
                return box;
            }
        };
        gv.setAdapter(adapter);

        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence c, int a, int b, int d) { }
            public void onTextChanged(CharSequence c, int a, int b, int d) { }
            public void afterTextChanged(android.text.Editable e) {
                String q = e == null ? "" : e.toString().trim().toLowerCase();
                shown.clear();
                for (CardDef d : all) {
                    if (q.length() == 0 || d.name.toLowerCase().contains(q)
                            || d.id.toLowerCase().contains(q)) shown.add(d);
                }
                adapter.notifyDataSetChanged();
                count.setText("已选 " + picked.size() + "/" + n
                        + (q.length() == 0 ? " · 牌堆 " + all.size() : " · 搜到 " + shown.size()) + " 张");
            }
        });

        gv.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            public void onItemClick(android.widget.AdapterView<?> parent, View v, int pos, long id) {
                if (answered[0] || pos < 0 || pos >= shown.size()) return;
                CardDef pick = shown.get(pos);
                if (picked.contains(pick)) picked.remove(pick);
                else { if (picked.size() >= n) { toast("已经选满 " + n + " 张，先取消一张"); return; } picked.add(pick); }
                adapter.notifyDataSetChanged();
                count.setText("已选 " + picked.size() + "/" + n);
            }
        });
        page.addView(gv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        foot.setPadding(dp(18), dp(8), dp(18), dp(14));
        TextView cancel = UiKit.action(this, "取消", 0xFF394456);
        cancel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (dref[0] != null) dref[0].dismiss();
        }});
        final TextView ok = UiKit.action(this, "确认", 0xFFF2B84B);
        ok.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (answered[0]) return;
            if (picked.isEmpty()) { toast("还没选牌"); return; }
            answered[0] = true;
            if (dref[0] != null) dref[0].dismiss();
            cb.picked(new ArrayList<CardDef>(picked));
        }});
        foot.addView(cancel, new LinearLayout.LayoutParams(dp(96), dp(38)));
        foot.addView(ok, new LinearLayout.LayoutParams(dp(120), dp(38)));
        page.addView(foot);

        Dialog d = UiKit.dialog(this, page, 0.90f, 0.88f);
        dref[0] = d;
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface x) {
                if (!answered[0]) { answered[0] = true; cb.canceled(); }
            }
        });
    }

    private void openTzPick(final Player target) {
        final List<CardDef> all = new ArrayList<CardDef>(java.util.Arrays.asList(CardLibrary.ALL));
        all.addAll(Mods.activeDefs(this)); // 实验室里自己画的牌也能加进手牌试效果
        // 红星超稀有（铲车）排到最前面，训练场里一眼就能点到，不用翻到最后一页找
        java.util.List<CardDef> rareFirst = new ArrayList<CardDef>();
        for (CardDef d : all) if (d.redStar) rareFirst.add(d);
        all.removeAll(rareFirst);
        all.addAll(0, rareFirst);
        final Dialog[] dref = new Dialog[1];

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(UiKit.dialogHeader(this, "给 " + target.name + " 加牌",
                "点卡面加入手牌 · 可连续加", new Runnable() {
                    public void run() { if (dref[0] != null) dref[0].dismiss(); }
                }));

        final java.util.List<CardDef> shown = new ArrayList<CardDef>(all);

        final EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setTextSize(14);
        search.setTextColor(UiKit.TEXT);
        search.setHintTextColor(UiKit.DIM);
        search.setHint("搜牌名，比如 校服 / 铲车 / 面包");
        search.setIncludeFontPadding(false);
        search.setPadding(dp(16), 0, dp(16), 0);
        search.setBackground(UiKit.round(0xFF09111A, 8, 0x3DA9C6E8, 1, this));
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        if (android.os.Build.VERSION.SDK_INT >= 21) search.setBackgroundTintList(null);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        slp.setMargins(dp(18), dp(2), dp(18), dp(8));
        page.addView(search, slp);

        final TextView count = UiKit.text(this, "当前手牌 " + target.hand.size() + " / " + Game.HAND_LIMIT,
                10, UiKit.DIM, false);
        count.setPadding(dp(20), 0, dp(20), dp(8));
        page.addView(count);
        page.addView(UiKit.divider(this));

        GridView gv = new GridView(this);
        gv.setNumColumns(4);
        gv.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        gv.setPadding(dp(12), dp(10), dp(12), dp(8));
        gv.setHorizontalSpacing(dp(6));
        gv.setVerticalSpacing(dp(8));
        gv.setClipToPadding(false);
        gv.setVerticalScrollBarEnabled(false);
        final android.widget.BaseAdapter adapter = new android.widget.BaseAdapter() {
            public int getCount() { return shown.size(); }
            public Object getItem(int pos) { return shown.get(pos); }
            public long getItemId(int pos) { return pos; }
            public View getView(int pos, View convertView, android.view.ViewGroup parent) {
                CardDef d = shown.get(pos);
                LinearLayout box = new LinearLayout(GameActivity.this);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setGravity(Gravity.CENTER_HORIZONTAL);
                box.setPadding(dp(3), dp(3), dp(3), dp(3));
                box.setBackground(UiKit.round(0x14FFFFFF, 8, 0x22FFFFFF, 1, GameActivity.this));
                box.setLayoutParams(new android.widget.AbsListView.LayoutParams(
                        android.widget.AbsListView.LayoutParams.MATCH_PARENT, dp(100)));

                ImageView iv = new ImageView(GameActivity.this);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                loadCard(iv, d.id);
                box.addView(iv, new LinearLayout.LayoutParams(dp(58), dp(78)));

                TextView nm = UiKit.text(GameActivity.this, d.name, 9, UiKit.TEXT, false);
                nm.setGravity(Gravity.CENTER);
                nm.setSingleLine(true);
                nm.setEllipsize(TextUtils.TruncateAt.END);
                box.addView(nm, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
                return box;
            }
        };
        gv.setAdapter(adapter);

        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence c, int a, int b, int d) { }
            public void onTextChanged(CharSequence c, int a, int b, int d) { }
            public void afterTextChanged(android.text.Editable e) {
                String q = e == null ? "" : e.toString().trim().toLowerCase();
                shown.clear();
                for (CardDef d : all) {
                    if (q.length() == 0 || d.name.toLowerCase().contains(q)
                            || d.id.toLowerCase().contains(q)) shown.add(d);
                }
                adapter.notifyDataSetChanged();
                count.setText(q.length() == 0
                        ? ("当前手牌 " + target.hand.size() + " / " + Game.HAND_LIMIT)
                        : ("搜到 " + shown.size() + " 张 · 当前手牌 " + target.hand.size() + " / " + Game.HAND_LIMIT));
            }
        });

        gv.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            public void onItemClick(android.widget.AdapterView<?> parent, View v, int pos, long id) {
                if (target.hand.size() >= Game.HAND_LIMIT) { toast("手牌已满"); return; }
                if (pos < 0 || pos >= shown.size()) return;
                CardDef pick = shown.get(pos);
                target.hand.add(pick);
                count.setText("当前手牌 " + target.hand.size() + " / " + Game.HAND_LIMIT);
                toast(target.name + "加了【" + pick.name + "】");
            }
        });
        page.addView(gv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        foot.setPadding(dp(18), dp(8), dp(18), dp(14));
        TextView done = UiKit.primary(this, "完成");
        done.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (dref[0] != null) dref[0].dismiss();
        }});
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(96), dp(38));
        foot.addView(done, dlp);
        page.addView(foot);

        Dialog d = UiKit.dialog(this, page, 0.90f, 0.88f);
        dref[0] = d;
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface x) { openTraining(); }
        });
    }

    // ===== 仓库：从仓库提取一张牌到手牌 =====
    /** 本局从仓库取出过的牌 id 与张数（取出后永不归还仓库） */
    private static final List<String> fromWarehouse = new ArrayList<String>();
    /** 仓库弹窗上次滚到哪（取完牌再开接着看，不弹回最顶） */
    private int whFirst = 0, whTop = 0;

    private void openWarehouse() {
        if (sTrainMode) { toast("训练场不能提取仓库牌"); return; }
        if (noWare) { toast("本局房主已禁用仓库"); return; }
        final Player me = game.players.get(0);
        final boolean qin = game.mode == 5;   // 大秦局只开大秦专属仓库
        final Map<String, Integer> wh = Store.warehouse(this, qin);
        if (wh.isEmpty()) { toast(qin ? "大秦仓库是空的，大秦胜利带回的牌会存在这里" : "仓库是空的，回主菜单去市场买牌"); return; }
        final boolean defenseMode = defenseCb != null;
        boolean meAlive = me != null && !me.dead && me.hp > 0;
        // 任意时候都能取牌：不限自己回合/被攻击时，也不受引擎忙碌（AI/联机回合）限制；
        // 只要活着、对局没结束即可。弹窗期间挂起回合切换，关掉弹窗再恢复。
        boolean allow = meAlive && !game.gameOver;
        if (!allow) { toast("现在还不能取牌"); return; }
        if (me.hand.size() >= Game.HAND_LIMIT) { toast("手牌已满"); return; }

        final boolean wasPaused = game.paused;
        game.paused = true;
        android.widget.GridView gv = new android.widget.GridView(this);
        gv.setNumColumns(4);
        gv.setPadding(dp(4), dp(4), dp(4), dp(4));
        gv.setHorizontalSpacing(dp(4));
        gv.setVerticalSpacing(dp(4));
        gv.setAdapter(new android.widget.BaseAdapter() {
            public int getCount() { return wh.size(); }
            public Object getItem(int pos) { return new ArrayList<String>(wh.keySet()).get(pos); }
            public long getItemId(int pos) { return pos; }
            public View getView(int pos, View convertView, android.view.ViewGroup parent) {
                String sid = new ArrayList<String>(wh.keySet()).get(pos);
                CardDef d = Store.byId(sid);
                Integer cnt = wh.get(sid);
                android.widget.FrameLayout fl = new android.widget.FrameLayout(GameActivity.this);
                fl.setLayoutParams(new android.widget.AbsListView.LayoutParams(dp(60), dp(84)));
                ImageView iv = new ImageView(GameActivity.this);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                loadCard(iv, sid);
                fl.addView(iv, new android.widget.FrameLayout.LayoutParams(dp(60), dp(84)));
                if (cnt != null) {
                    android.widget.TextView badge = new android.widget.TextView(GameActivity.this);
                    badge.setText("×" + cnt);
                    badge.setTextColor(0xFFFFFFFF);
                    badge.setTextSize(10);
                    badge.setGravity(Gravity.CENTER);
                    badge.setBackgroundColor(0xCC000000);
                    android.widget.FrameLayout.LayoutParams blp = new android.widget.FrameLayout.LayoutParams(
                            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, dp(15));
                    blp.gravity = Gravity.RIGHT | Gravity.TOP;
                    fl.addView(badge, blp);
                }
                return fl;
            }
        });
        final Dialog[] dref = new Dialog[1];
        // 记着上次滚到哪，重新打开接着看
        gv.post(new Runnable() {
            public void run() {
                if (whFirst > 0 || whTop != 0) gv.setSelectionFromTop(whFirst, whTop);
            }
        });
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(UiKit.dialogHeader(this, qin ? "大秦仓库" : "我的仓库",
                defenseMode ? "被攻击中 · 可以取一张防御牌抵挡" : "点卡面取出一张 · 取出后不再回仓库",
                new Runnable() { public void run() { if (dref[0] != null) dref[0].dismiss(); } }));
        page.addView(UiKit.divider(this));
        page.addView(gv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setPadding(dp(18), dp(8), dp(18), dp(14));
        TextView close = UiKit.button(this, "关闭");
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (dref[0] != null) dref[0].dismiss();
        }});
        foot.addView(close, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44)));
        page.addView(foot);

        Dialog d = UiKit.dialog(this, page, 0.82f, 0.84f);
        dref[0] = d;
        gv.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            public void onItemClick(android.widget.AdapterView<?> parent, View v, int pos, long id) {
                String sid = new ArrayList<String>(wh.keySet()).get(pos);
                CardDef card = Store.byId(sid);
                if (card == null) return;
                if (!Store.removeOne(GameActivity.this, card.id, qin)) { toast("仓库里没有这张了"); return; }
                me.hand.add(card);
                fromWarehouse.add(card.id);
                toast("取出【" + card.name + "】，这张出库后不再回仓库");
                if (dref[0] != null) dref[0].dismiss();
                if (defenseMode) log("从仓库取出【" + card.name + "】，可以拿来防御");
            }
        });
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface x) {
                // 关掉前把滚动位置存下来，取完牌再开不用从最顶上重新翻
                whFirst = gv.getFirstVisiblePosition();
                View c0 = gv.getChildAt(0);
                whTop = c0 == null ? 0 : c0.getTop() - gv.getPaddingTop();
                game.paused = wasPaused;
                render();
            }
        });
    }

    // ===== 工具 =====
    private android.graphics.drawable.Drawable getAvatar(Player p) {
        // 统一走完整解析：本人相册头像 → 联机对方头像 → 训练场 AI 换图 → 默认头像
        android.graphics.Bitmap bmp = avatarBitmapOf(p);
        if (bmp != null) return new android.graphics.drawable.BitmapDrawable(getResources(), bmp);
        int id = drawableId(aiAvatarRes(p));
        return getResources().getDrawable(id);
    }

    /** 指定 AI 用自己那张头像图：烈焰鸟、铁管生各自一张，其余 AI 仍用默认小人 */
    private static String aiAvatarRes(Player p) {
        if (p != null && p.isAI) {
            if (p.beast) return "av_dongbeidalinzi";
            if ("烈焰鸟".equals(p.name)) return "av_lieyanniao";
            if ("铁管生".equals(p.name)) return "av_tieguansheng";
            if ("蓝精灵".equals(p.name)) return "av_lanjingling";
        }
        return "enemy_avatar";
    }

    /** 远程对手的相册头像位图（按座位缓存）；没有则返回 null 走表情/默认头像兜底 */
    private android.graphics.Bitmap remoteAvatarBmp(Player p) {
        if (!p.isRemote) return null;
        android.graphics.Bitmap cached = remoteAvatarBmps.get(p.netSlot);
        if (cached != null) return cached;
        if (net != null) {
            String b64 = net.getAvatarImg(p.netSlot);
            if (b64 != null && !b64.isEmpty()) {
                android.graphics.Bitmap b = AvatarImg.decode(b64);
                if (b != null) {
                    remoteAvatarBmps.put(p.netSlot, b);
                    return b;
                }
            }
        }
        return null;
    }

    private int drawableId(String name) {
        // 资源名不能以数字开头，502胶水的 drawable 文件加了 n 前缀
        String resName = "502jiaoshui".equals(name) ? "n502jiaoshui" : ("naichabing".equals(name) ? "mixuebingbingnaicha" : name);
        int id = getResources().getIdentifier(resName, "drawable", getPackageName());
        return id == 0 ? R.drawable.placeholder_card : id;
    }

    /** 卡面：内置牌走 drawable，实验室自定义牌走玩家从相册传的图 */
    private void loadCard(android.widget.ImageView iv, String id) {
        String resName = "502jiaoshui".equals(id) ? "n502jiaoshui" : ("naichabing".equals(id) ? "mixuebingbingnaicha" : id);
        int res = getResources().getIdentifier(resName, "drawable", getPackageName());
        if (res != 0) {
            iv.setImageResource(res);
            return;
        }
        android.graphics.Bitmap mb = Mods.bitmap(this, id);
        if (mb != null) {
            iv.setImageBitmap(mb);
            return;
        }
        iv.setImageResource(R.drawable.placeholder_card);
    }

    private Button smallBtn(String text) {
        return smallBtn(text, 0xFF39404F);
    }

    /** 训练场小按钮：内边距收紧，一行3个，避免字被挤窄 */
    private Button tzBtn(String text) {
        Button b = smallBtn(text, 0xFF39404F);
        b.setTextSize(12.5f);
        b.setPadding(dp(4), 0, dp(4), 0);
        return b;
    }

    /** 局内底部功能键：够大好点，带圆角深底 + 按下变淡 */
    private Button smallBtn(String text, int base) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(13.5f);
        b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        b.setAllCaps(false);
        b.setPadding(dp(16), 0, dp(16), 0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setBackground(btnBg(base));
        b.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, android.view.MotionEvent e) {
                v.setAlpha(e.getAction() == android.view.MotionEvent.ACTION_DOWN ? 0.7f : 1f);
                return false;
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(38));
        lp.leftMargin = dp(8);
        b.setLayoutParams(lp);
        return b;
    }

    private android.graphics.drawable.GradientDrawable btnBg(int base) {
        int top = lighter(base, 0.18f);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, base});
        g.setCornerRadius(dp(10));
        g.setStroke(dp(1), 0x55FFFFFF);
        return g;
    }

    private static int lighter(int c, float f) {
        int r = Math.min(255, (int) (android.graphics.Color.red(c) + (255 - android.graphics.Color.red(c)) * f));
        int g = Math.min(255, (int) (android.graphics.Color.green(c) + (255 - android.graphics.Color.green(c)) * f));
        int b = Math.min(255, (int) (android.graphics.Color.blue(c) + (255 - android.graphics.Color.blue(c)) * f));
        return android.graphics.Color.rgb(r, g, b);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    // ===== 外接键盘模式 =====
    private int kbSelectedHand = -1; // 当前选中的手牌下标

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        boolean kbOn = AccountManager.prefs(GameActivity.this, "wz_prefs").getBoolean("wz_keyboard", false);
        if (!kbOn) return super.onKeyDown(keyCode, event);

        Player me = game.players.get(0);

        // 数字键 1-9：直接选手牌并出牌
        if (keyCode >= KeyEvent.KEYCODE_1 && keyCode <= KeyEvent.KEYCODE_9) {
            int idx = keyCode - KeyEvent.KEYCODE_1;
            if (idx >= 0 && idx < me.hand.size()) {
                kbSelectedHand = idx;
                if (defenseCb != null) onDefenseClick(idx);
                else onHandClick(idx);
            }
            return true;
        }

        // 空格/Enter：出当前选中的手牌（防御模式无选中则提示选牌；普通回合无选中结束回合）
        if (keyCode == KeyEvent.KEYCODE_SPACE || keyCode == KeyEvent.KEYCODE_ENTER) {
            if (defenseCb != null) {
                if (kbSelectedHand >= 0 && kbSelectedHand < me.hand.size()) onDefenseClick(kbSelectedHand);
                else toast("先用方向键或数字键选防御牌，按ESC不防");
            } else {
                if (kbSelectedHand >= 0 && kbSelectedHand < me.hand.size()) onHandClick(kbSelectedHand);
                else engine.endTurnManual();
            }
            return true;
        }

        // ESC：防御时不防；自己回合不出（结束回合）
        if (keyCode == KeyEvent.KEYCODE_ESCAPE) {
            if (defenseCb != null) { chooseNoDefense(); }
            else { engine.endTurnManual(); }
            return true;
        }

        // 左右方向键 / A D：仅移动手牌选中高亮，不出牌
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                || keyCode == KeyEvent.KEYCODE_A || keyCode == KeyEvent.KEYCODE_D) {
            if (me.hand.isEmpty()) return true;
            int dir = (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || keyCode == KeyEvent.KEYCODE_D) ? 1 : -1;
            kbSelectedHand += dir;
            if (kbSelectedHand < 0) kbSelectedHand = me.hand.size() - 1;
            if (kbSelectedHand >= me.hand.size()) kbSelectedHand = 0;
            renderHand();
            return true;
        }

        // 上下方向键 / W S：切换手牌选中（循环）
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                || keyCode == KeyEvent.KEYCODE_W || keyCode == KeyEvent.KEYCODE_S) {
            if (me.hand.isEmpty()) return true;
            int dir = (keyCode == KeyEvent.KEYCODE_DPAD_DOWN || keyCode == KeyEvent.KEYCODE_S) ? 1 : -1;
            kbSelectedHand += dir;
            if (kbSelectedHand < 0) kbSelectedHand = me.hand.size() - 1;
            if (kbSelectedHand >= me.hand.size()) kbSelectedHand = 0;
            renderHand();
            return true;
        }

        // R：重新开始
        if (keyCode == KeyEvent.KEYCODE_R) {
            finish(); startActivity(new android.content.Intent(this, MainActivity.class));
            return true;
        }
        // T：训练场（仅训练场入口开放，普通对局按不出）
        if (keyCode == KeyEvent.KEYCODE_T) { if (sTrainMode) openTraining(); return true; }
        // Q：仓库（W 已用作上下方向键）
        if (keyCode == KeyEvent.KEYCODE_Q) { openWarehouse(); return true; }
        // P：暂停
        if (keyCode == KeyEvent.KEYCODE_P) { showPauseMenu(); return true; }

        return super.onKeyDown(keyCode, event);
    }

    /** 动态飘雪层：雪花从顶部随机飘落、左右轻摆，落出屏幕后回到顶部 */
    private static class SnowView extends View {
        private final List<float[]> flakes = new ArrayList<float[]>();
        private final java.util.Random r = new java.util.Random(20251106L);
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private int W, H;
        public boolean paused = false;

        public SnowView(android.content.Context c) { super(c); }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            W = w; H = h;
            flakes.clear();
            int n = Math.max(18, W / 16);
            for (int i = 0; i < n; i++) flakes.add(newFlake(true));
        }

        private float[] newFlake(boolean anywhere) {
            return new float[]{
                r.nextFloat() * Math.max(1, W),                                  // 0 x
                anywhere ? r.nextFloat() * Math.max(1, H) : -12f,                // 1 y
                1.2f + r.nextFloat() * 2.2f,                                     // 2 大小
                0.8f + r.nextFloat() * 1.4f,                                     // 3 下落速度
                r.nextFloat() * (float) Math.PI * 2,                              // 4 摆动相位
                0.45f + r.nextFloat() * 0.5f                                      // 5 透明度
            };
        }

        @Override
        protected void onDraw(android.graphics.Canvas canvas) {
            if (W <= 0 || H <= 0) return;
            p.setColor(0xFFFFFFFF);
            for (float[] f : flakes) {
                p.setAlpha((int) (f[5] * 255));
                canvas.drawCircle(f[0], f[1], f[2], p);
                f[1] += f[3];
                f[0] += (float) Math.sin(f[4]) * 0.7f;
                f[4] += 0.045f;
                if (f[1] > H + 12f) {
                    float[] nf = newFlake(false);
                    f[0] = nf[0]; f[1] = nf[1]; f[2] = nf[2];
                    f[3] = nf[3]; f[4] = nf[4]; f[5] = nf[5];
                }
            }
            if (!paused) postInvalidateDelayed(50);
        }
    }

    /** 极寒战场背景：雪地——冷蓝天空、地平线、厚厚雪层、雪堆起伏 */
    private static class SnowBg extends android.graphics.drawable.Drawable {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        public void draw(android.graphics.Canvas c) {
            android.graphics.Rect b = getBounds();
            int w = Math.max(1, b.width());
            int h = Math.max(1, b.height());

            // 天空：上淡青、下偏白
            android.graphics.LinearGradient sky = new android.graphics.LinearGradient(
                    0, b.top, 0, b.top + h * 0.55f,
                    new int[]{0xFF6FA8CE, 0xFFA7CBE4, 0xFFD6E8F5}, null,
                    android.graphics.Shader.TileMode.CLAMP);
            p.setShader(sky);
            c.drawRect(b.left, b.top, b.right, b.top + h * 0.58f, p);

            // 地面：雪层，上白下浅蓝
            android.graphics.LinearGradient ground = new android.graphics.LinearGradient(
                    0, b.top + h * 0.5f, 0, b.bottom,
                    new int[]{0xFFF4FAFF, 0xFFE3EFF9, 0xFFC9DEEE}, null,
                    android.graphics.Shader.TileMode.CLAMP);
            p.setShader(ground);
            c.drawRect(b.left, b.top + h * 0.5f, b.right, b.bottom, p);
            p.setShader(null);

            // 雪堆起伏（两排半透明白色弧）
            p.setColor(0xCCFFFFFF);
            c.drawOval(new android.graphics.RectF(
                    b.left - w * 0.15f, b.top + h * 0.47f, b.left + w * 0.55f, b.top + h * 0.62f), p);
            c.drawOval(new android.graphics.RectF(
                    b.left + w * 0.40f, b.top + h * 0.49f, b.left + w * 1.15f, b.top + h * 0.63f), p);
            p.setColor(0x99DCEBF7);
            c.drawOval(new android.graphics.RectF(
                    b.left - w * 0.1f, b.top + h * 0.56f, b.left + w * 0.7f, b.top + h * 0.72f), p);
        }

        public void setAlpha(int alpha) { }
        public void setColorFilter(android.graphics.ColorFilter cf) { }
        public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** 战场背景：照片按「铺满」缩放裁切，不再镜像平铺（旧做法会在下方映出倒影） */
    private static class FieldBg extends android.graphics.drawable.Drawable {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.BitmapShader shader;
        private final android.graphics.Matrix mtx = new android.graphics.Matrix();
        private final int bw, bh;
        private int lastW = -1, lastH = -1;

        FieldBg(android.graphics.Bitmap bmp) {
            bw = Math.max(1, bmp.getWidth());
            bh = Math.max(1, bmp.getHeight());
            shader = new android.graphics.BitmapShader(bmp,
                    android.graphics.Shader.TileMode.CLAMP,
                    android.graphics.Shader.TileMode.CLAMP);
        }

        private void fit(int w, int h) {
            if (w <= 0 || h <= 0 || (w == lastW && h == lastH)) return;
            lastW = w;
            lastH = h;
            float scale = Math.max(w / (float) bw, h / (float) bh);
            mtx.reset();
            mtx.setScale(scale, scale);
            // 居中裁切
            mtx.postTranslate((w - bw * scale) / 2f, (h - bh * scale) / 2f);
            shader.setLocalMatrix(mtx);
        }

        public void draw(android.graphics.Canvas c) {
            android.graphics.Rect b = getBounds();
            fit(b.width(), b.height());
            // 照片铺满（等比放大裁切，无接缝也无倒影）
            p.setAlpha(255);
            p.setShader(shader);
            c.drawRect(b.left, b.top, b.right, b.bottom, p);
            p.setShader(null);

            // 压暗：照片偏亮，上面的白字白牌需要背景更沉一点
            android.graphics.LinearGradient dim = new android.graphics.LinearGradient(
                    0, b.top, 0, b.bottom,
                    new int[]{0x2E000000, 0x40000000, 0x5A000000}, null,
                    android.graphics.Shader.TileMode.CLAMP);
            p.setShader(dim);
            c.drawRect(b.left, b.top, b.right, b.bottom, p);
            p.setShader(null);
        }

        public void setAlpha(int alpha) { }
        public void setColorFilter(android.graphics.ColorFilter cf) { }
        public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
    }
}
