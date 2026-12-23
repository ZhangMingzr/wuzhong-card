package wz.card.com;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class GameActivity extends Activity implements GameEngine.EngineHost {

    private Game game;
    private GameEngine engine;
    // 防御模式：被打时在手牌区点def牌
    private GameEngine.DefenseCallback defenseCb;
    private Skill defenseAtkSkill;    private String defenseAtkEle;
    private boolean defenseIsControl;
    private Button passBtn;
    private Button trainBtn;
    private Handler handler = new Handler();
    private SnowView snowView;

    private SoundPool soundPool;
    private Map<String, Integer> sfxIds = new HashMap<String, Integer>();
    private MediaPlayer bgm;
    private boolean soundOn = true;
    private boolean musicOn = true;
    private static boolean startSfxPlayed = false;
    // 切屏/重建时保留对局，避免重置
    private static Game sGame = null;
    private static GameEngine sEngine = null;
    private static boolean sTrainMode = false;
    private boolean restoredGame = false;
    private boolean pausedByBackground = false;

    private LinearLayout playersBox;
    private LinearLayout battleBox;
    private LinearLayout handBox;
    private TextView logView;
    private ScrollView logScroll;

    private final List<View> playerPanels = new ArrayList<View>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        MainActivity.applyOrientation(this);

        SharedPreferences sp = getSharedPreferences(MainActivity.PREFS, MODE_PRIVATE);
        soundOn = !"off".equals(sp.getString("wz_sound", "on"));
        musicOn = !"off".equals(sp.getString("wz_music", "on"));
        initAudio();

        int num = getIntent().getIntExtra("num", 4);
        String myName = sp.getString(MainActivity.KEY_NAME, "");
        if (myName == null || myName.trim().isEmpty()) myName = "我";

        boolean fresh = getIntent().getBooleanExtra("fresh", false);
        // 训练场标记：每次进入都按本次启动参数重读，避免上一次训练场的标记残留到普通对局
        sTrainMode = getIntent().getBooleanExtra("open_train", false);
        // Activity被销毁重建（savedInstanceState非空）时忽略fresh，继续原对局
        boolean rebuilding = savedInstanceState != null;
        boolean canRestore = (rebuilding || !fresh) && sGame != null && !sGame.gameOver;

        if (canRestore) {
            // 恢复已有对局（切屏/重建）
            restoredGame = true;
            game = sGame;
            engine = sEngine != null ? sEngine : new GameEngine(game, this);
            engine.host = this;
            engine.game = game;
            game.paused = false;
            if (game.busy) {
                game.busy = false;
                Player cur = game.current();
                if (cur != null && cur.isAI && !cur.dead) {
                    final Player fcur = cur;
                    handler.postDelayed(new Runnable() { public void run() { engine.aiTurn(fcur); } }, 600);
                }
            }
        } else {
            game = new Game();
            game.mode = MainActivity.modeOf(this);
            game.buildDeck();
            Player me = new Player(myName, false, 0xFFE94560);
            me.avatarEmoji = sp.getString("wz_avatar", "😀");
            game.players.add(me);
            String[] aiNames = {"钢筋甲", "蓝精灵", "小红"};
            int[] aiColors = {0xFF16A085, 0xFF2980B9, 0xFF8E44AD};
            for (int i = 0; i < num - 1; i++) {
                game.players.add(new Player(aiNames[i], true, aiColors[i]));
            }
            for (Player p : game.players) game.drawCards(p, 10);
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
            game.turnIdx = game.rng.nextInt(game.players.size());

            engine = new GameEngine(game, this);
            sGame = game;
            sEngine = engine;
            fromWarehouse.clear();
        }

        buildUi();
        // 训练场按钮只在训练场显示
        if (trainBtn != null) trainBtn.setVisibility(sTrainMode ? View.VISIBLE : View.GONE);
        if (canRestore) {
            if (sTrainMode && trainBtn != null) trainBtn.setVisibility(View.VISIBLE);
            render();
            return;
        }
        engine.startTurn();
        if (game.mode == 1) log("【极寒模式】手牌会被冻住，任意牌可捏成雪球，连续3回合出牌会被冻僵");
        // 主菜单训练场入口：进入后直接打开调试面板，并显示对局内训练场按钮
        if (getIntent().getBooleanExtra("open_train", false)) {
            if (trainBtn != null) trainBtn.setVisibility(View.VISIBLE);
            openTraining();
        }
        // 开局音效：只播一次，用MediaPlayer
        if (soundOn && !startSfxPlayed) {
            startSfxPlayed = true;
            try {
                MediaPlayer startMp = MediaPlayer.create(this, R.raw.start_sfx);
                if (startMp != null) { startMp.setVolume(0.8f, 0.8f); startMp.start(); startMp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() { public void onCompletion(MediaPlayer mp) { mp.release(); } }); }
            } catch (Exception ignored) {}
        }
    }

    private void initAudio() {
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        soundPool = new SoundPool(6, AudioManager.STREAM_MUSIC, 0);
        sfxIds.put("hit1", soundPool.load(this, R.raw.hit1, 1));
        sfxIds.put("hit2", soundPool.load(this, R.raw.hit2, 1));
        sfxIds.put("defend", soundPool.load(this, R.raw.defend_sfx, 1));
        sfxIds.put("kill1", soundPool.load(this, R.raw.kill1, 1));
        sfxIds.put("kill2", soundPool.load(this, R.raw.kill2, 1));
        sfxIds.put("kill3", soundPool.load(this, R.raw.kill3, 1));
        sfxIds.put("kill4", soundPool.load(this, R.raw.kill4, 1));
        sfxIds.put("kill5", soundPool.load(this, R.raw.kill5, 1));
        sfxIds.put("win", soundPool.load(this, R.raw.win, 1));
        sfxIds.put("start", soundPool.load(this, R.raw.start_sfx, 1));
        if (musicOn) {
            bgm = MediaPlayer.create(this, R.raw.bgm);
            if (bgm != null) { bgm.setLooping(true); bgm.setVolume(0.7f, 0.7f); }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (snowView != null) { snowView.paused = false; snowView.invalidate(); }
        boolean autoPaused = pausedByBackground;
        pausedByBackground = false;
        if (bgm != null && musicOn && !autoPaused) {
            // 恢复的对局不用等开局音效，立刻起BGM；新开对局等2秒
            int delay = restoredGame ? 0 : 2000;
            try {
                handler.postDelayed(new Runnable() { public void run() { try { bgm.start(); } catch (Exception ignored) {} } }, delay);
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
        if (!game.gameOver) {
            pausedByBackground = !game.paused;
            game.paused = true;
        }
        if (bgm != null) {
            try { bgm.pause(); } catch (Exception ignored) {}
        }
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

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (bgm != null) { try { bgm.release(); } catch (Exception ignored) {} }
        if (soundPool != null) soundPool.release();
    }

    // ===== UI 搭建 =====
    private void buildUi() {
        android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        if (game.mode == 1) {
            // 极寒：雪原冬天底色（上浅蓝雾、下深蓝雪原 + 飘雪白点）
            root.setBackgroundDrawable(new SnowBg());
        } else {
            root.setBackgroundColor(0xFF0F0F1A);
        }

        // 顶部玩家区
        playersBox = new LinearLayout(this);
        playersBox.setOrientation(LinearLayout.HORIZONTAL);
        playersBox.setPadding(dp(8), dp(8), dp(8), dp(4));
        root.addView(playersBox, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // 中部：战场 + 日志
        LinearLayout middle = new LinearLayout(this);
        middle.setOrientation(LinearLayout.VERTICAL);
        middle.setWeightSum(1);

        HorizontalScrollView battleScroll = new HorizontalScrollView(this);
        battleBox = new LinearLayout(this);
        battleBox.setGravity(Gravity.CENTER);
        battleBox.setMinimumHeight(dp(88));
        battleScroll.addView(battleBox);
        middle.addView(battleScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 0.62f));

        logScroll = new ScrollView(this);
        logView = new TextView(this);
        logView.setTextColor(0xFFB8B8CC);
        logView.setTextSize(10);
        logView.setPadding(dp(10), dp(4), dp(10), dp(4));
        if (game.mode == 1) {
            // 雪地背景上给日志垫一层深色，保证看得清
            android.graphics.drawable.GradientDrawable lg =
                    new android.graphics.drawable.GradientDrawable();
            lg.setColor(0xCC10202F);
            lg.setCornerRadius(dp(6));
            logScroll.setBackground(lg);
            logView.setTextColor(0xFFEAF4FF);
            logView.setPadding(dp(10), dp(6), dp(10), dp(6));
        }
        logScroll.addView(logView);
        middle.addView(logScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 0.38f));

        root.addView(middle, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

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
        Button whBtn = smallBtn("仓库(W)");
        whBtn.setBackgroundColor(0xFFD4A017);
        whBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openWarehouse(); }
        });
        if (sTrainMode) whBtn.setVisibility(View.GONE); // 训练场不能提取仓库牌
        btnRow.addView(whBtn);
        Button pause = smallBtn("暂停(P)");
        pause.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showPauseMenu(); }
        });
        btnRow.addView(pause);
        Button train = smallBtn("训练场(T)");
        trainBtn = train;
        train.setVisibility(View.GONE); // 普通对局隐藏调试按钮，仅T键可调出
        train.setBackgroundColor(0xFFE67E22);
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
        handScroll.addView(handBox);
        root.addView(handScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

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
        setContentView(frame);
    }

    // ===== 渲染 =====
    @Override
    public void render() {
        renderPlayers();
        renderHand();
    }

    private void renderPlayers() {
        playersBox.removeAllViews();
        for (Player p : game.players) {
            LinearLayout panel = new LinearLayout(this);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setPadding(dp(6), dp(4), dp(6), dp(4));
            panel.setGravity(Gravity.CENTER_HORIZONTAL);

            if (p == game.players.get(0) && getFileStreamPath("wz_avatar.png").exists()) {
                ImageView av = new ImageView(this);
                android.graphics.Bitmap bmp = null;
                try {
                    bmp = android.graphics.BitmapFactory.decodeFile(getFileStreamPath("wz_avatar.png").getAbsolutePath());
                } catch (Exception ignored) {}
                if (bmp != null) av.setImageBitmap(bmp);
                LinearLayout.LayoutParams avlp = new LinearLayout.LayoutParams(dp(34), dp(34));
                panel.addView(av, avlp);
            } else if (p.avatarEmoji != null && !p.avatarEmoji.isEmpty()) {
                TextView av = new TextView(this);
                av.setText(p.avatarEmoji);
                av.setTextSize(18);
                av.setGravity(Gravity.CENTER);
                av.setBackgroundColor(p.avatarColor);
                LinearLayout.LayoutParams avlp = new LinearLayout.LayoutParams(dp(34), dp(34));
                panel.addView(av, avlp);
            } else {
                ImageView av = new ImageView(this);
                av.setImageDrawable(getAvatar(p));
                LinearLayout.LayoutParams avlp = new LinearLayout.LayoutParams(dp(32), dp(32));
                panel.addView(av, avlp);
            }

            TextView nm = new TextView(this);
            nm.setText(p.name);
            nm.setTextColor(0xFFFFFFFF);
            nm.setTextSize(10);
            panel.addView(nm);

            ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(p.maxHp);
            bar.setProgress(Math.max(0, p.hp));
            panel.addView(bar, new LinearLayout.LayoutParams(dp(56), dp(10)));

            TextView hp = new TextView(this);
            hp.setText(Math.max(0, p.hp) + "/" + p.maxHp);
            hp.setTextColor(0xFFE94560);
            hp.setTextSize(10);
            hp.setGravity(Gravity.CENTER);
            panel.addView(hp);

            if (p.controlled && p.ctrlStacks > 0) addTag(panel, p.coldControl ? "冻手" : "被控", 0xFFE94560);
            if (p.deathsave) addTag(panel, "复活", 0xFF27AE60);
            if (p.virus > 0) addTag(panel, "病毒", 0xFF8E44AD);
            if (p.dot > 0) addTag(panel, "红笔" + p.dot, 0xFFE67E22);
            if (p.reflectAllMagic > 0) addTag(panel, "屁" + p.reflectAllMagic, 0xFF9B59B6);
            if (p.dodgeCount > 0) addTag(panel, "闪避", 0xFF3498DB);
            // 极寒模式标签：被冻的手牌有冰块视觉，不再额外挂"冻手"标签
            if (game.mode == 1) {
                if (p.snowmanLeft > 0) addTag(panel, "雪人" + p.snowmanLeft, 0xFF5DADE2);
                if (p.coldGuardLeft > 0) addTag(panel, "保暖" + p.coldGuardLeft, 0xFFF39C12);
            }
            // 装备标签
            for (CardDef eq : p.equips) {
                addTag(panel, eq.name, 0xFF2ECC71);
            }

            playersBox.addView(panel);
        }
    }

    private void addTag(LinearLayout panel, String text, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(9);
        t.setBackgroundColor(color);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(4), 0, dp(4), 0);
        panel.addView(t);
    }

    private void renderHand() {
        handBox.removeAllViews();
        final Player me = game.players.get(0);
        if (kbSelectedHand >= me.hand.size()) kbSelectedHand = me.hand.size() - 1;
        if (kbSelectedHand < 0) kbSelectedHand = -1;
        boolean defenseMode = defenseCb != null;
        boolean myTurn = !defenseMode && game.turnIdx == 0 && !game.busy && !game.gameOver;
        for (int i = 0; i < me.hand.size(); i++) {
            final CardDef card = me.hand.get(i);
            final int idx = i;
            android.widget.FrameLayout fl = new android.widget.FrameLayout(this);
            ImageView iv = new ImageView(this);
            iv.setImageResource(drawableId(card.id));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(58), dp(84));
            lp.setMargins(dp(3), 0, dp(3), 0);
            fl.setLayoutParams(lp);
            // 防御模式：可防御的牌高亮，其他灰
            boolean canDef = false;
            if (defenseMode && !engine.isFrozenCard(me, card) && !me.fresh.contains(card)) {
                for (Skill s : card.skills) if (canPlayerUse(s, defenseAtkSkill, defenseAtkEle, defenseIsControl)) { canDef = true; break; }
            }
            iv.setAlpha((myTurn || canDef) ? 1f : 0.35f);
            iv.setLayoutParams(new android.widget.FrameLayout.LayoutParams(dp(58), dp(84)));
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
                ice.setLayoutParams(new android.widget.FrameLayout.LayoutParams(dp(58), dp(84)));
                fl.addView(ice);

                // 冰晶边角：右上角小雪花，标明这牌冻住了
                android.widget.TextView snow = new android.widget.TextView(this);
                snow.setText("❄");
                snow.setTextColor(0xFFFFFFFF);
                snow.setTextSize(13);
                snow.setGravity(Gravity.TOP | Gravity.END);
                snow.setShadowLayer(2f, 0f, 0f, 0xFF1E6FA8);
                android.widget.FrameLayout.LayoutParams slp =
                        new android.widget.FrameLayout.LayoutParams(dp(58), dp(84));
                snow.setLayoutParams(slp);
                fl.addView(snow);
            }
            // 键盘模式：牌角标数字
            boolean kbOn = getSharedPreferences("wz_prefs", MODE_PRIVATE).getBoolean("wz_keyboard", false);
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
        final CardDef card = me.hand.get(idx);
        // 极寒：铲车直接滑飞，不用选目标，对方也不用防御
        if (game.mode == 1 && "chanche".equals(card.id)) {
            engine.slidePlay(me, idx);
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
        // 收集非def技能
        List<Skill> skills = new ArrayList<Skill>();
        for (Skill s : card.skills) if (!"def".equals(s.type)) skills.add(s);
        // 纯防御牌：主动点不动
        if (skills.isEmpty()) {
            toast("防御牌只能在被打时出");
            return;
        }
        // 极寒：扫帚/铁锹 可以装备在战场，也可以当攻击牌打
        if (game.mode == 1 && ("saoba".equals(card.id) || "chaojisaozhou".equals(card.id)
                || "shisaozhou".equals(card.id) || "tieqiao".equals(card.id))) {
            new AlertDialog.Builder(this)
                .setTitle(card.name)
                .setItems(new String[]{ "装备在战场（挡风保暖）", "当攻击牌打出", "捏成雪球（1 物理伤害）" },
                    new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int which) {
                            if (which == 0) { engine.equipOnField(me, idx); return; }
                            if (which == 2) { engine.throwSnowball(idx); return; }
                            playSelected(idx);
                        }
                    }).show();
            return;
        }
        // 极寒：任何牌都能捏成雪球砸 1 物理伤害
        if (game.mode == 1) {
            new AlertDialog.Builder(this)
                .setTitle(card.name)
                .setItems(new String[]{ "出牌", "捏成雪球（1 物理伤害）" },
                    new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int which) {
                            if (which == 1) { engine.throwSnowball(idx); return; }
                            playSelected(idx);
                        }
                    }).show();
            return;
        }
        playSelected(idx);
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
        List<Skill> skills = new ArrayList<Skill>();
        for (Skill s : card.skills) if (!"def".equals(s.type)) skills.add(s);
        if (skills.isEmpty()) { toast("防御牌只能在被打时出"); return; }
        if (skills.size() <= 1) {
            int si = java.util.Arrays.asList(card.skills).indexOf(skills.get(0));
            engine.doPlayerPlay(idx, si);
            return;
        }
        String[] names = new String[skills.size()];
        for (int i = 0; i < skills.size(); i++) names[i] = skills.get(i).text;
        new AlertDialog.Builder(this)
            .setTitle("选择技能")
            .setItems(names, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    Skill sk = null;
                    for (Skill s : card.skills) if (!"def".equals(s.type)) {
                        if (which == 0) { sk = s; break; }
                        which--;
                    }
                    int si = java.util.Arrays.asList(card.skills).indexOf(sk);
                    engine.doPlayerPlay(idx, si);
                }
            }).show();
    }

    // ===== Host：日志 =====
    @Override
    public void log(final String msg) {
        runOnUiThread(new Runnable() {
            public void run() {
                logView.append(msg + "\n");
                logScroll.post(new Runnable() {
                    public void run() { logScroll.fullScroll(View.FOCUS_DOWN); }
                });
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

    // ===== Host：战场 =====
    @Override
    public void showPlay(Player owner, CardDef card, boolean isDef) {
        ImageView iv = new ImageView(this);
        iv.setImageResource(drawableId(card.id));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(56), dp(80));
        lp.setMargins(dp(6), dp(2), dp(6), dp(2));
        iv.setLayoutParams(lp);
        battleBox.addView(iv);
    }

    @Override
    public void clearBattle() { battleBox.removeAllViews(); }

    @Override
    public void floatDamage(Player target, int amount) {
        // 简化：飘字用短Toast
    }

    private int killIdx = 0;
    @Override
    public void sfx(String type) {
        if (!soundOn || soundPool == null) return;
        Integer id = null; float vol = 1f;
        if ("hit".equals(type)) {
            id = sfxIds.get(Math.random() < 0.5 ? "hit1" : "hit2");
            vol = 0.8f;
        } else if ("defend".equals(type)) {
            id = sfxIds.get("defend");
            vol = 0.45f;  // 防御音效调小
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
        }
        if (id != null) soundPool.play(id, vol, vol, 1, 0, 1f);
    }

    // ===== Host：目标选择 =====
    @Override
    public void pickTarget(final GameEngine.TargetCallback cb) {
        final List<Player> others = game.aliveOthers(game.players.get(0));
        String[] names = new String[others.size()];
        for (int i = 0; i < others.size(); i++)
            names[i] = others.get(i).name + " " + others.get(i).hp + "/" + others.get(i).maxHp;
        AlertDialog.Builder b = new AlertDialog.Builder(this)
            .setTitle("选择目标")
            .setItems(names, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) { cb.picked(others.get(which)); }
            })
            .setNegativeButton("取消", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) { cb.canceled(); }
            })
            .setOnCancelListener(new DialogInterface.OnCancelListener() {
                public void onCancel(DialogInterface d) { cb.canceled(); }
            });
        b.show();
    }

    // ===== Host：防御选择 =====
    @Override
    public void askDefense(final Player attacker, final CardDef atkCard, final Skill atkSkill,
                          int dmg, final GameEngine.DefenseCallback cb) {
        final Player me = game.players.get(0);
        String atkEle = atkSkill.ele == null ? "phys" : atkSkill.ele;
        final boolean isControl = "control".equals(atkSkill.type);
        // 进入防御模式：手牌区def牌可点
        defenseCb = cb;
        defenseAtkSkill = atkSkill;
        defenseAtkEle = atkEle;
        defenseIsControl = isControl;
        String title = isControl
                ? (attacker.name + "控你！点高亮打飞/炸飞/扇飞闪避，或点右下角\"不防\"")
                : (attacker.name + "打你！伤害" + dmg + "（" + ("magic".equals(atkEle) ? "魔法" : "物理") + "）点高亮防御牌，或点右下角\"不防\"");
        log(title);
        if (passBtn != null) passBtn.setText("不防(ESC)");
        render();
    }

    private void onDefenseClick(int idx) {
        if (defenseCb == null) return;
        final Player me = game.players.get(0);
        CardDef card = me.hand.get(idx);
        if (game.mode == 1 && engine.isFrozenCard(me, card)) { toast("这张牌被冻住了，不能拿来防御"); return; }
        if (game.mode == 1 && me.snowmanLeft > 0) { toast("你是雪人，不能防御"); return; }
        Skill chosen = null;
        for (Skill s : card.skills) if (canPlayerUse(s, defenseAtkSkill, defenseAtkEle, defenseIsControl)) { chosen = s; break; }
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
        if (!"def".equals(s.type)) return false;
        if ("special_vaccine".equals(s.defMode)) return "magic".equals(atkEle); // 疫苗应急只防魔法/新冠
        if ("dodge".equals(s.defMode)) return true; // 打飞/扇飞/炸飞无条件
        if (isControl) return false;               // 控制只能dodge
        if (atk.trueDmg) return false;             // 真伤只能dodge
        if (s.reflectPhys) return true;
        if (s.eleBlock != null) return s.eleBlock.equals(atkEle);
        if (s.defOnly != null) return s.defOnly.equals(atkEle);
        if (s.dismantle || s.transferAll || s.shieldBy) return true;
        return true;
    }

    // ===== Host：复制选择 =====
    @Override
    public void askCopy(final List<GameEngine.CopyChoice> choices, int remaining,
                        final GameEngine.CopyCallback cb) {
        String[] names = new String[choices.size()];
        for (int i = 0; i < choices.size(); i++) {
            GameEngine.CopyChoice ch = choices.get(i);
            names[i] = ch.owner.name + "·" + ch.card.name + "：" + ch.skill.text;
        }
        new AlertDialog.Builder(this)
            .setTitle("复制（剩" + remaining + "次）")
            .setItems(names, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) { cb.chosen(choices.get(which)); }
            })
            .setNegativeButton("取消", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) { cb.canceled(); }
            })
            .setOnCancelListener(new DialogInterface.OnCancelListener() {
                public void onCancel(DialogInterface d) { cb.canceled(); }
            })
            .show();
    }

    // ===== Host：游戏结束 =====
    @Override
    public void onGameOver(final boolean win, Player winner) {
        runOnUiThread(new Runnable() {
            public void run() {
                if (win) { sfx("win"); }
                if (bgm != null) { try { bgm.stop(); } catch (Exception ignored) {} }

                // 结算：训练场不发币、不带牌
                String extra = "";
                if (!sTrainMode) {
                    if (win) {
                        int reward = Store.winReward(game.players.size());
                        if (game.mode == 1) reward = reward * 2;   // 极寒模式胜利奖励翻倍
                        Store.addCoins(GameActivity.this, reward);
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
                        extra = "\n+" + reward + " 五中币\n带回仓库 " + brought + " 张牌"
                            + (fromWarehouse.size() > 0 ? "（取出的 " + fromWarehouse.size() + " 张不回仓库）" : "");
                    } else {
                        extra = "\n本局没有获得五中币，手牌丢失";
                    }
                } else {
                    extra = "\n（训练场：不发五中币，不带牌）";
                }

                new AlertDialog.Builder(GameActivity.this)
                    .setTitle(win ? "胜利！" : "失败...")
                    .setMessage((win ? "你是最后的赢家！" : "你被淘汰了") + extra
                        + "\n当前五中币 " + Store.coins(GameActivity.this))
                    .setPositiveButton("回主菜单", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int which) { finish(); }
                    })
                    .setCancelable(false)
                    .show();
            }
        });
    }

    // ===== 暂停菜单 =====
    private void showPauseMenu() {
        game.paused = true;
        if (bgm != null) { try { bgm.pause(); } catch (Exception ignored) {} }
        new AlertDialog.Builder(this)
            .setTitle("暂停")
            .setItems(new String[]{"继续", "回主菜单"}, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    if (which == 1) { finish(); return; }
                    game.paused = false;
                    if (bgm != null && musicOn) { try { bgm.start(); } catch (Exception ignored) {} }
                }
            })
            .setOnCancelListener(new DialogInterface.OnCancelListener() {
                public void onCancel(DialogInterface d) {
                    game.paused = false;
                    if (bgm != null && musicOn) { try { bgm.start(); } catch (Exception ignored) {} }
                }
            }).show();
    }

    // ===== 训练场（调试面板，与原版功能对齐） =====

    private void openTraining() {
        game.paused = true;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(10), dp(10), dp(10), dp(10));

        for (int idx = 0; idx < game.players.size(); idx++) {
            final Player p = game.players.get(idx);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackgroundColor(0xFF25254A);
            row.setPadding(dp(8), dp(8), dp(8), dp(8));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.setMargins(0, 0, 0, dp(8));
            row.setLayoutParams(rlp);

            StringBuilder tags = new StringBuilder();
            if (p.virus > 0) tags.append(" 新冠");
            if (p.dot > 0) tags.append(" 红笔" + p.dotVal);
            if (p.sleep) tags.append(" 睡眠");
            if (p.immunoMagic > 0) tags.append(" 魔免" + p.immunoMagic);
            if (p.dodgeCount > 0) tags.append(" 闪避" + p.dodgeCount);
            if (p.controlled) tags.append(" 被控");

            android.widget.TextView title = new android.widget.TextView(this);
            title.setTextColor(0xFFFFFFFF);
            title.setTextSize(14);
            title.setText((p.isAI ? "[AI] " : "[你] ") + p.name + (p.dead ? "（已死）" : "")
                + "  HP" + p.hp + "/" + p.maxHp + "  手牌" + p.hand.size()
                + (tags.length() > 0 ? "  [" + tags.toString().trim().replace(" ", "] [") + "]" : ""));
            row.addView(title);

            // 血和上限
            LinearLayout hpRow = new LinearLayout(this);
            hpRow.setOrientation(LinearLayout.HORIZONTAL);
            hpRow.setGravity(Gravity.CENTER_VERTICAL);
            final android.widget.EditText hpIn = new android.widget.EditText(this);
            hpIn.setText(String.valueOf(p.hp));
            hpIn.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            hpIn.setLayoutParams(new LinearLayout.LayoutParams(dp(50), dp(36)));
            hpIn.setTextColor(0xFFFFFFFF);
            hpIn.setBackgroundColor(0xFF2A2A4A);
            hpRow.addView(hpIn);
            Button setHp = smallBtn("设血");
            setHp.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                try { p.hp = Math.max(-99, Math.min(p.maxHp, Integer.parseInt(hpIn.getText().toString()))); } catch (Exception e) {}
                render(); openTraining();
            }});
            hpRow.addView(setHp);

            final android.widget.EditText mxIn = new android.widget.EditText(this);
            mxIn.setText(String.valueOf(p.maxHp));
            mxIn.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            mxIn.setLayoutParams(new LinearLayout.LayoutParams(dp(50), dp(36)));
            mxIn.setTextColor(0xFFFFFFFF);
            mxIn.setBackgroundColor(0xFF2A2A4A);
            android.widget.TextView mxLab = new android.widget.TextView(this);
            mxLab.setText("上限");
            mxLab.setTextColor(0xFFFFFFFF);
            hpRow.addView(mxLab);
            hpRow.addView(mxIn);
            Button setMx = smallBtn("设上限");
            setMx.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                try { int v2 = Integer.parseInt(mxIn.getText().toString()); if (v2 >= 1) { p.maxHp = v2; if (p.hp > p.maxHp) p.hp = p.maxHp; } } catch (Exception e) {}
                render(); openTraining();
            }});
            hpRow.addView(setMx);
            row.addView(hpRow);

            // 按钮组
            LinearLayout btnWrap = new LinearLayout(this);
            btnWrap.setOrientation(LinearLayout.HORIZONTAL);
            btnWrap.setWeightSum(1);
            Button bAdd = smallBtn("加牌");
            bAdd.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openTzPick(p); } });
            btnWrap.addView(bAdd);
            Button bDel = smallBtn("删牌");
            bDel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                if (!p.hand.isEmpty()) game.addDiscard(p.hand.remove(p.hand.size()-1));
                render(); openTraining();
            }});
            btnWrap.addView(bDel);
            Button bVirus = smallBtn("新冠");
            bVirus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { p.virus = 1; render(); openTraining(); } });
            btnWrap.addView(bVirus);
            Button bDot = smallBtn("红笔");
            bDot.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { p.dot = 3; p.dotVal = 1; render(); openTraining(); } });
            btnWrap.addView(bDot);
            Button bSleep = smallBtn("睡眠");
            bSleep.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { p.sleep = true; render(); openTraining(); } });
            btnWrap.addView(bSleep);
            Button bImm = smallBtn("魔免3");
            bImm.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { p.immunoMagic = 3; render(); openTraining(); } });
            btnWrap.addView(bImm);
            Button bClear = smallBtn("清状态");
            bClear.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                p.virus=0; p.dot=0; p.dotVal=0; p.sleep=false; p.immunoMagic=0; p.dodgeCount=0; p.controlled=false;
                render(); openTraining();
            }});
            btnWrap.addView(bClear);
            if (p.isAI) {
                Button bKill = smallBtn("杀死");
                bKill.setBackgroundColor(0xFFC0392B);
                bKill.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                    p.dead = true; p.hp = 0; toast(p.name + "被击杀"); render(); openTraining();
                }});
                btnWrap.addView(bKill);
                Button bRev = smallBtn("复活");
                bRev.setBackgroundColor(0xFF27AE60);
                bRev.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                    p.dead = false; p.hp = p.maxHp; p.virus=0; p.dot=0; p.sleep=false; p.immunoMagic=0;
                    render(); openTraining();
                }});
                btnWrap.addView(bRev);
            }
            row.addView(btnWrap);
            root.addView(row);
        }

        android.widget.TextView tip = new android.widget.TextView(this);
        tip.setText("AI 仍按普通逻辑行动；改完点关闭回对局");
        tip.setTextColor(0xFF888888);
        tip.setTextSize(12);
        tip.setGravity(Gravity.CENTER);
        root.addView(tip);

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(root);
        new AlertDialog.Builder(this)
            .setTitle("训练场（调试模式）")
            .setView(sv)
            .setPositiveButton("关闭", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { game.paused = false; render(); }
            })
            .setOnCancelListener(new DialogInterface.OnCancelListener() {
                public void onCancel(DialogInterface d) { game.paused = false; render(); }
            }).show();
    }

    // 自选加牌：弹出卡牌贴图网格
    private void openTzPick(final Player target) {
        final List<CardDef> all = new ArrayList<CardDef>(java.util.Arrays.asList(CardLibrary.ALL));
        android.widget.GridView gv = new android.widget.GridView(this);
        gv.setNumColumns(4);
        gv.setPadding(dp(4), dp(4), dp(4), dp(4));
        gv.setHorizontalSpacing(dp(4));
        gv.setVerticalSpacing(dp(4));
        gv.setAdapter(new android.widget.BaseAdapter() {
            public int getCount() { return all.size(); }
            public Object getItem(int pos) { return all.get(pos); }
            public long getItemId(int pos) { return pos; }
            public View getView(int pos, View convertView, android.view.ViewGroup parent) {
                ImageView iv;
                if (convertView instanceof ImageView) iv = (ImageView) convertView;
                else iv = new ImageView(GameActivity.this);
                iv.setLayoutParams(new android.widget.AbsListView.LayoutParams(dp(60), dp(84)));
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setImageResource(drawableId(all.get(pos).id));
                return iv;
            }
        });
        gv.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            public void onItemClick(android.widget.AdapterView<?> parent, View v, int pos, long id) {
                if (target.hand.size() >= Game.HAND_LIMIT) { toast("手牌已满"); return; }
                target.hand.add(all.get(pos));
                toast(target.name + "加了【" + all.get(pos).name + "】");
                render();
                // 不关闭，可连续加
            }
        });
        new AlertDialog.Builder(this)
            .setTitle("选牌加给 " + target.name + "（点贴图加牌）")
            .setView(gv)
            .setNegativeButton("完成", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { openTraining(); }
            }).show();
    }

    // ===== 仓库：从仓库提取一张牌到手牌 =====
    /** 本局从仓库取出过的牌 id 与张数（取出后永不归还仓库） */
    private static final List<String> fromWarehouse = new ArrayList<String>();

    private void openWarehouse() {
        if (sTrainMode) { toast("训练场不能提取仓库牌"); return; }
        final Player me = game.players.get(0);
        final Map<String, Integer> wh = Store.warehouse(this);
        if (wh.isEmpty()) { toast("仓库是空的，回主菜单去市场买牌"); return; }
        final boolean defenseMode = defenseCb != null;
        boolean allow = defenseMode || (game.turnIdx == 0 && !game.busy && !game.gameOver);
        if (!allow) { toast("等你的回合或被攻击时再取牌"); return; }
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
                iv.setImageResource(drawableId(sid));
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
        final AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setTitle(defenseMode ? "我的仓库（被攻击中，可取出防御牌抵挡）" : "我的仓库（点牌取出，手牌不设上限）")
            .setView(gv)
            .setNegativeButton("关闭", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { game.paused = wasPaused; render(); }
            })
            .setOnCancelListener(new DialogInterface.OnCancelListener() {
                public void onCancel(DialogInterface d) { game.paused = wasPaused; render(); }
            });
        final AlertDialog dlg = b.create();
        gv.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            public void onItemClick(android.widget.AdapterView<?> parent, View v, int pos, long id) {
                String sid = new ArrayList<String>(wh.keySet()).get(pos);
                CardDef card = Store.byId(sid);
                if (card == null) return;
                if (!Store.removeOne(GameActivity.this, card.id)) { toast("仓库里没有这张了"); return; }
                me.hand.add(card);
                fromWarehouse.add(card.id);
                toast("取出【" + card.name + "】，这张出库后不再回仓库");
                game.paused = wasPaused;
                dlg.dismiss();
                if (defenseMode) log("从仓库取出【" + card.name + "】，可以拿来防御");
                render();
            }
        });
        dlg.show();
    }

    // ===== 工具 =====
    private android.graphics.drawable.Drawable getAvatar(Player p) {
        int id = drawableId(p.isAI ? "enemy_avatar" : "enemy_avatar");
        return getResources().getDrawable(id);
    }

    private int drawableId(String name) {
        int id = getResources().getIdentifier(name, "drawable", getPackageName());
        return id == 0 ? R.mipmap.ic_launcher : id;
    }

    private Button smallBtn(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(12);
        b.setBackgroundColor(0xFF555577);
        b.setPadding(dp(10), dp(4), dp(10), dp(4));
        return b;
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    // ===== 外接键盘模式 =====
    private int kbSelectedHand = -1; // 当前选中的手牌下标

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        boolean kbOn = getSharedPreferences("wz_prefs", MODE_PRIVATE).getBoolean("wz_keyboard", false);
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

        // 左右方向键：仅移动手牌选中高亮，不出牌
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (me.hand.isEmpty()) return true;
            int dir = (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) ? 1 : -1;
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
        // T：训练场
        if (keyCode == KeyEvent.KEYCODE_T) { openTraining(); return true; }
        // W：仓库
        if (keyCode == KeyEvent.KEYCODE_W) { openWarehouse(); return true; }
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
}
