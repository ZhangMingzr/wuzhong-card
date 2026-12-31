package wz.card.com;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * 联机大厅：联机对战二级入口。
 * 局域网联机（创建/加入房间，可自定义房间名）、服务器联机（IP+端口直连）。
 */
public class LobbyActivity extends Activity implements NetManager.Listener, PeerBus.Listener {

    /** 好友页「加入房间 / 进他的房」带过来的房间号 */
    public static final String EXTRA_JOIN_CODE = "joinCode";
    private PeerBus peer;

    private NetManager net;
    private Handler handler = new Handler();

    private LinearLayout content;
    private TextView statusView;
    private TextView countView;
    private Button startBtn;
    private LinearLayout roomList;
    private LinearLayout memberBox;
    private TextView diagView;

    private String myName, myAvatar;
    private String role = "host";
    private String oppName = "对手", oppAvatar = "", oppRoom = "";
    private int roomCount = 1;
    private boolean cloudMode = false;

    private int view = VIEW_MAIN;
    private static final int VIEW_MAIN = 0;
    private static final int VIEW_LAN = 1;
    private static final int VIEW_HOST_CREATE = 2;
    private static final int VIEW_HOST_WAIT = 3;
    private static final int VIEW_JOIN = 4;
    private static final int VIEW_SERVER = 5;

    private boolean enteredGame = false;
    private boolean startRetried = false;
    private int startAttempts = 0;
    private int resyncTick = 0;
    private final List<String> foundIps = new ArrayList<String>();
    private int roomMax = 2;
    private int roomMode = 0;
    private boolean roomNoWare = false;

    /** 进局时用的成员表快照（Intent 传参之外再留一份静态兜底，防止传参丢失） */
    public static String sRoster = "[]";
    private Runnable ticker;

    @Override
    protected void onResume() {
        super.onResume();
        MenuMusic.ensure(this);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Fullscreen.apply(this);
        try {
            initLobby();
        } catch (Throwable t) {
            showCrash("联机大厅启动失败", t);
        }
    }

    /** 崩溃不闪退：把堆栈画在屏幕上，用户截图即可定位 */
    private void showCrash(String title, Throwable t) {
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

    private void initLobby() {
        MainActivity.applyOrientation(this);

        SharedPreferences sp = AccountManager.prefs(LobbyActivity.this, MainActivity.PREFS);
        myName = sp.getString(MainActivity.KEY_NAME, "");
        if (myName == null || myName.trim().isEmpty()) myName = "我";
        myAvatar = sp.getString("wz_avatar", "😀");
        roomMode = MainActivity.modeOf(this);
        if (!modeOnlineOk(roomMode)) roomMode = 0; // 大秦/三国/自定义仅本地对局，进联机房间先落到经典

        net = NetManager.get(handler, this);
        NetManager.appCtx = getApplicationContext();
        peer = PeerBus.get();
        peer.addListener(this);
        peer.start(this, AccountManager.currentId(this), myName);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0F0F1A);

        // 顶部返回栏
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(10), dp(10), dp(14), dp(6));
        TextView back = new TextView(this);
        back.setText("‹");
        back.setTextSize(24);
        back.setTextColor(0xFFEAF0FA);
        back.setGravity(Gravity.CENTER);
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { onBackPressed(); }
        });
        top.addView(back, new LinearLayout.LayoutParams(dp(30), dp(34)));

        LinearLayout tcol = new LinearLayout(this);
        tcol.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("联机对战");
        title.setTextColor(0xFFEAF0FA);
        title.setTextSize(18);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        tcol.addView(title);
        TextView tsub = new TextView(this);
        tsub.setText("局域网 / 公网 · 最多 6 人");
        tsub.setTextColor(0xFF8A94A6);
        tsub.setTextSize(9);
        tcol.addView(tsub);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(6);
        top.addView(tcol, tlp);

        View spacer = new View(this);
        top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1));

        TextView friendsBtn = new TextView(this);
        friendsBtn.setText("好友");
        friendsBtn.setTextColor(0xFFEAF0FA);
        friendsBtn.setTextSize(13);
        friendsBtn.setGravity(Gravity.CENTER);
        friendsBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
        friendsBtn.setBackground(UiKit.round(0x22A9C6E8, 9, 0x33A9C6E8, 1, this));
        friendsBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(LobbyActivity.this, FriendsActivity.class));
            }
        });
        top.addView(friendsBtn);
        root.addView(top);

        ScrollView sv = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(10), dp(14), dp(20));
        sv.addView(content);
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);

        showMain();
        final String joinCode = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_JOIN_CODE);
        if (joinCode != null && joinCode.trim().length() == 6) {
            cloudMode = true;
            content.removeAllViews();
            view = VIEW_JOIN;
            safe(new Runnable() {
                public void run() {
                    net.setMyInfo(myName, myAvatar, "", 6, roomMode, false);
                    net.setMyAvatarImg(AvatarImg.encodeLocal(LobbyActivity.this));
                    net.connectCloud(joinCode.trim());
                }
            });
            showGuestWait();
        }
    }

    // ===== 视图切换 =====
    private void showMain() {
        view = VIEW_MAIN;
        stopTicker();
        content.removeAllViews();
        statusView = null; countView = null; startBtn = null; roomList = null;
        diagView = null; memberBox = null;

        TextView tip = new TextView(this);
        tip.setText("局域网：要连同一个 WiFi；公网：不用同一 WiFi，建房后把 6 位房间号发给同学");
        tip.setTextColor(0xFF8A94A6);
        tip.setTextSize(11);
        tip.setPadding(dp(2), 0, dp(2), dp(12));
        content.addView(tip);

        content.addView(entryRow("people", "局域网建房", "同一个 WiFi，自动广播房间", 0xFF2FA35A,
                new View.OnClickListener() {
            public void onClick(View v) {
                safe(new Runnable() { public void run() {
                    cloudMode = false;
                    showHostCreate();
                }});
            }
        }));

        content.addView(entryRow("target", "局域网加入", "搜索附近房间直接进", 0xFF2F7FBF,
                new View.OnClickListener() {
            public void onClick(View v) {
                safe(new Runnable() { public void run() {
                    cloudMode = false;
                    showJoin();
                }});
            }
        }));

        content.addView(entryRow("wall", "公网建房", "最多 6 人，生成 6 位房间号", 0xFFE07A1F,
                new View.OnClickListener() {
            public void onClick(View v) {
                safe(new Runnable() { public void run() {
                    cloudMode = true;
                    showHostCreate();
                }});
            }
        }));

        content.addView(entryRow("cards", "公网加入", "输入房间号，跨网络也能进", 0xFF7E5BC4,
                new View.OnClickListener() {
            public void onClick(View v) {
                safe(new Runnable() { public void run() {
                    cloudMode = true;
                    showCloudJoin();
                }});
            }
        }));
    }

    /** 兼容旧调用：大厅首页就是创建/加入房间 */
    private void showLan() {
        showMain();
    }

    private void showHostCreate() {
        view = VIEW_HOST_CREATE;
        content.removeAllViews();
        statusView = null; countView = null; startBtn = null; roomList = null;
        diagView = null; memberBox = null;

        TextView lab = new TextView(this);
        lab.setText("房间名：");
        lab.setTextColor(0xFFCCCCDD);
        content.addView(lab);

        final EditText input = new EditText(this);
        input.setText(myName + "的房间");
        input.setTextColor(0xFFFFFFFF);
        content.addView(input);

        final Button numBtn = makeButton("房间人数：" + roomMax + " 人");
        tint(numBtn, 0xFF2980B9);
        numBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String[] items = {"2 人", "3 人", "4 人", "5 人", "6 人"};
                final int[] vals = {2, 3, 4, 5, 6};
                UiKit.choice(LobbyActivity.this, "选择房间人数", "2~6 人", items,
                        new UiKit.OnChoice() {
                            public void onChoice(int which) {
                                roomMax = vals[which];
                                numBtn.setText("房间人数：" + roomMax + " 人");
                            }
                        }, null);
            }
        });
        content.addView(numBtn, btnParams());

        final Button modeBtn = makeButton("地图：" + modeLabel(roomMode));
        tint(modeBtn, 0xFF2980B9);
        modeBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                // 下标就是模式号，不能联机的模式灰着摆出来，点了给一句原因
                final String[] items = {"经典模式", "极寒模式", "操场草坪", "排球场", "狂轰乱炸",
                        "大秦（停止维护）", "河流战争", "三国", "大会议室", "自定义"};
                final boolean[] disabled = new boolean[items.length];
                for (int i = 0; i < items.length; i++) disabled[i] = !modeOnlineOk(i);
                UiKit.choiceEx(LobbyActivity.this, "选择房间地图", "房主选本局规则", items,
                        disabled, "仅本地对局", true, true,
                        new UiKit.OnChoice() {
                            public void onChoice(int which) {
                                if (!modeOnlineOk(which)) return;
                                roomMode = which;
                                modeBtn.setText("地图：" + modeLabel(roomMode));
                            }
                        }, null);
            }
        });
        content.addView(modeBtn, btnParams());

        final Button wareBtn = makeButton("仓库：" + (roomNoWare ? "禁用" : "开启"));
        tint(wareBtn, 0xFF2980B9);
        wareBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                roomNoWare = !roomNoWare;
                wareBtn.setText("仓库：" + (roomNoWare ? "禁用" : "开启"));
            }
        });
        content.addView(wareBtn, btnParams());

        Button confirm = makeButton("确认创建");
        tint(confirm, 0xFF27AE60);
        confirm.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (roomMode == 5) {
                    Toast.makeText(LobbyActivity.this, "大秦模式为本地六人对局，不支持联机", Toast.LENGTH_SHORT).show();
                    return;
                }
                safe(new Runnable() { public void run() {
                    String room = input.getText().toString().trim();
                    if (room.isEmpty()) room = myName + "的房间";
                    oppRoom = room;
                    net.setMyInfo(myName, myAvatar, room, roomMax, roomMode, roomNoWare);
                    net.setMyAvatarImg(AvatarImg.encodeLocal(LobbyActivity.this));
                    if (cloudMode) net.startCloudHost(); else net.startHost();
                    showHostWait(room);
                }});
            }
        });
        content.addView(confirm, btnParams());
    }

    private void showHostWait(final String roomName) {
        view = VIEW_HOST_WAIT;
        content.removeAllViews();
        foundIps.clear();
        // 万一创建那一步没把网络层起来，这里再补一次，保证成员表里至少有房主自己
        if (!net.isHost() || !net.isRunning()) {
            try {
                net.setMyInfo(myName, myAvatar, roomName, roomMax, roomMode, roomNoWare);
                net.setMyAvatarImg(AvatarImg.encodeLocal(this));
                if (cloudMode) net.startCloudHost(); else net.startHost();
            } catch (Throwable t) {
                net.lastError = "开房失败：" + t;
            }
        }

        TextView nameLab = new TextView(this);
        nameLab.setText("房间：" + roomName);
        nameLab.setTextColor(0xFFFFFFFF);
        nameLab.setTextSize(16);
        content.addView(nameLab);

        countView = new TextView(this);
        countView.setText("房间人数：1/" + roomMax + " · " + modeLabel(roomMode));
        countView.setTextColor(0xFFCCCCDD);
        countView.setTextSize(15);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(10);
        content.addView(countView, clp);

        // IP 放到后台线程取：部分机型遍历网卡很慢，主线程做会卡住像闪退
        final TextView ipLab = new TextView(this);
        ipLab.setTextColor(0xFF88CC88);
        ipLab.setTextSize(13);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = dp(6);
        content.addView(ipLab, ilp);
        if (cloudMode) {
            ipLab.setText("公网房间号：" + net.getRoomCode() + "（把这 6 位数字发给同学）");
        } else {
            ipLab.setText("局域网 IP：获取中...");
            new Thread(new Runnable() {
                public void run() {
                    final String ip = NetManager.computeLocalIp();
                    handler.post(new Runnable() {
                        public void run() {
                            try {
                                if (isFinishing()) return;
                                ipLab.setText(ip.isEmpty()
                                        ? "没取到局域网 IP：确认手机已连 WiFi"
                                        : "你的局域网 IP：" + ip + "（对方搜不到时可手动填这个）");
                            } catch (Throwable ignored) {}
                        }
                    });
                }
            }).start();
        }

        memberBox = new LinearLayout(this);
        memberBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(12);
        content.addView(memberBox, mlp);

        startBtn = makeButton("开始游戏");
        tint(startBtn, 0xFF555577);
        startBtn.setEnabled(false);
        startBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                // 房主宣布开局，广播给所有成员后自己进局
                safe(new Runnable() { public void run() { net.startGameAll(); }});
            }
        });
        content.addView(startBtn, btnParams());

        Button leave = makeButton("退出房间");
        tint(leave, 0xFFC0392B);
        leave.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                net.stop();
                showLan();
            }
        });
        content.addView(leave, btnParams());

        statusView = new TextView(this);
        statusView.setTextColor(0xFFAAAAAA);
        statusView.setTextSize(13);
        content.addView(statusView);

        diagView = new TextView(this);
        diagView.setTextColor(0xFF777799);
        diagView.setTextSize(11);
        content.addView(diagView);

        fillMembers(net.getRoster());
        startTicker();
        updateDiag();
    }

    /** 状态行：开房是否成功、连了几人、出错原因（每秒刷新） */
    private void updateDiag() {
        if (diagView == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append("座位 ").append(net.getMySlot());
        sb.append(" · ").append(net.isHost() ? "房主" : "访客");
        sb.append(" · 网络 ").append(net.isRunning() ? "运行中" : "未启动");
        sb.append(" · 人数 ").append(net.getMemberCount());
        if (net.lastCloudEvent != null && net.lastCloudEvent.length() > 0) {
            long ago = net.lastCloudEventAt > 0 ? (System.currentTimeMillis() - net.lastCloudEventAt) / 1000 : -1;
            sb.append(" · 最近报文 ").append(net.lastCloudEvent);
            if (ago >= 0) sb.append("（").append(ago).append("秒前）");
        }
        if (net.lastError != null && net.lastError.length() > 0) {
            sb.append("\n错误：").append(net.lastError);
        }
        sb.append("\n成员表 ").append(net.getRoster());
        diagView.setText(sb.toString());
        diagView.setTextColor(net.lastError != null && net.lastError.length() > 0 ? 0xFFFF8080 : 0xFF777799);
    }

    /** 访客连上后等待房主开局 */
    private void showGuestWait() {
        view = VIEW_HOST_WAIT;
        content.removeAllViews();
        foundIps.clear();

        TextView nameLab = new TextView(this);
        nameLab.setText("房间：" + (oppRoom == null || oppRoom.isEmpty()
                ? (cloudMode ? "公网房间" : "局域网房间") : oppRoom)
                + (cloudMode && net.getRoomCode() != null && !net.getRoomCode().isEmpty()
                    ? "（房间号 " + net.getRoomCode() + "）" : ""));
        nameLab.setTextColor(0xFFFFFFFF);
        nameLab.setTextSize(16);
        content.addView(nameLab);

        countView = new TextView(this);
        countView.setTextColor(0xFFCCCCDD);
        countView.setTextSize(15);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(10);
        content.addView(countView, clp);

        TextView wait = new TextView(this);
        wait.setText("已连上房主，等房主点开始游戏...");
        wait.setTextColor(0xFF88CC88);
        wait.setTextSize(14);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = dp(8);
        content.addView(wait, wlp);

        memberBox = new LinearLayout(this);
        memberBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(12);
        content.addView(memberBox, mlp);

        Button leave = makeButton("退出房间");
        tint(leave, 0xFFC0392B);
        leave.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                net.stop();
                showLan();
            }
        });
        content.addView(leave, btnParams());

        statusView = new TextView(this);
        statusView.setTextColor(0xFFAAAAAA);
        statusView.setTextSize(13);
        content.addView(statusView);

        diagView = new TextView(this);
        diagView.setTextColor(0xFF777799);
        diagView.setTextSize(11);
        content.addView(diagView);

        fillMembers(net.getRoster());
        startTicker();
        updateDiag();
    }

    /** 每秒刷新一次等待页，防止回调漏了导致界面停在 1 人 */
    private void startTicker() {
        stopTicker();
        ticker = new Runnable() {
            public void run() {
                try {
                    if (enteredGame || isFinishing()) return;
                    fillMembers(net.getRoster());
                    updateDiag();
                    if (cloudMode && !net.isHost()) {
                        resyncTick++;
                        // 访客在大厅等待期间每 3 秒主动补索一次：成员表没齐补成员表；
                        // 若房主已开局（开局包曾丢包），房主收到报名后会补发开局包，把访客拉进对局
                        if (resyncTick >= 3) { resyncTick = 0; net.requestResync(); }
                    }
                    handler.postDelayed(this, 1000);
                } catch (Throwable ignored) {}
            }
        };
        handler.postDelayed(ticker, 1000);
    }

    /** 网络动作统一兜底：出错只提示，不让界面闪退 */
    private void safe(final Runnable r) {
        try {
            r.run();
        } catch (Throwable t) {
            showCrash("大厅操作出错", t);
        }
    }

    private void stopTicker() {
        if (ticker != null) {
            handler.removeCallbacks(ticker);
            ticker = null;
        }
    }

    /** 把成员表渲染成一行一行，座位0标房主 */
    private void fillMembers(String rosterJson) {
        if (memberBox == null) return;
        memberBox.removeAllViews();
        int count = 0, max = roomMax;
        try {
            org.json.JSONArray arr = new org.json.JSONArray(rosterJson == null ? "[]" : rosterJson);
            count = arr.length();
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o = arr.getJSONObject(i);
                int slot = o.optInt("s", i);
                String nm = o.optString("name", "玩家");
                TextView tv = new TextView(this);
                tv.setText((slot == 0 ? "房主　" : "玩家　") + nm
                        + (slot == net.getMySlot() ? "（我）" : ""));
                tv.setTextColor(slot == 0 ? 0xFFFFD166 : 0xFFFFFFFF);
                tv.setTextSize(14);
                tv.setPadding(dp(8), dp(6), dp(8), dp(6));
                memberBox.addView(tv);
            }
        } catch (Exception e) {}
        if (countView != null) {
            countView.setText("房间人数：" + count + "/" + max + " · " + modeLabel(roomMode));
        }
        if (statusView != null) {
            if (count == 0) {
                statusView.setTextColor(0xFFFF6B6B);
                statusView.setText("房间没开成功（成员表为空），请返回重新创建房间");
            } else if (count < 2) {
                statusView.setTextColor(0xFFAAAAAA);
                statusView.setText("等待同学连接... 让对方在大厅点「加入房间」，或手动输入本机 IP");
            } else {
                statusView.setTextColor(0xFF88CC88);
                statusView.setText("已连上 " + count + " 人，可以开局");
            }
        }
        if (startBtn != null) {
            // 允许不等满员就开（凑不齐也能先打），满员时高亮提醒
            boolean full = count >= max;
            startBtn.setEnabled(count >= 2);
            startBtn.setBackgroundColor(full ? 0xFF27AE60 : 0xFF2980B9);
            startBtn.setText(full ? "开始游戏（人满了）" : "开始游戏（当前 " + count + " 人）");
        }
    }

    private void showJoin() {
        view = VIEW_JOIN;
        content.removeAllViews();
        foundIps.clear();

        Button refresh = makeButton("搜索附近房间");
        tint(refresh, 0xFF2980B9);
        refresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                safe(new Runnable() { public void run() {
                    foundIps.clear();
                    if (roomList != null) roomList.removeAllViews();
                    net.setMyInfo(myName, myAvatar, "", 2, roomMode, false);
                    net.searchLobby();
                }});
            }
        });
        content.addView(refresh, btnParams());

        roomList = new LinearLayout(this);
        roomList.setOrientation(LinearLayout.VERTICAL);
        content.addView(roomList);

        final EditText ipInput = new EditText(this);
        ipInput.setHint("手动输入房主 IP，例如 192.168.1.35");
        ipInput.setTextColor(0xFFFFFFFF);
        ipInput.setTextSize(13);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = dp(10);
        content.addView(ipInput, ilp);

        Button manual = makeButton("直连这个 IP");
        tint(manual, 0xFF8E44AD);
        manual.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String ip = ipInput.getText().toString().trim();
                if (ip.isEmpty()) {
                    Toast.makeText(LobbyActivity.this, "先填房主手机显示的 IP", Toast.LENGTH_SHORT).show();
                    return;
                }
                final String fip = ip;
                safe(new Runnable() { public void run() {
                    net.setMyInfo(myName, myAvatar, "", 2, roomMode, false);
                    net.connectTo(fip, NetManager.PORT);
                }});
            }
        });
        content.addView(manual, btnParams());

        statusView = new TextView(this);
        statusView.setTextColor(0xFFAAAAAA);
        statusView.setTextSize(13);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(10);
        content.addView(statusView, slp);

        net.setMyInfo(myName, myAvatar, "", 2, roomMode, false);
        net.searchLobby();
    }

    private void showCloudJoin() {
        view = VIEW_JOIN;
        content.removeAllViews();
        foundIps.clear();

        TextView lab = new TextView(this);
        lab.setText("输入房主给的 6 位房间号：");
        lab.setTextColor(0xFFCCCCDD);
        content.addView(lab);

        final EditText codeInput = new EditText(this);
        codeInput.setHint("例如 384921");
        codeInput.setTextColor(0xFFFFFFFF);
        codeInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        content.addView(codeInput);

        Button joinBtn = makeButton("加入公网房间");
        tint(joinBtn, 0xFF8E44AD);
        joinBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String code = codeInput.getText().toString().trim();
                if (code.length() != 6) {
                    Toast.makeText(LobbyActivity.this, "房间号是 6 位数字", Toast.LENGTH_SHORT).show();
                    return;
                }
                safe(new Runnable() { public void run() {
                    net.setMyInfo(myName, myAvatar, "", 6, roomMode, false);
                    net.setMyAvatarImg(AvatarImg.encodeLocal(LobbyActivity.this));
                    net.connectCloud(codeInput.getText().toString().trim());
                }});
            }
        });
        content.addView(joinBtn, btnParams());

        statusView = new TextView(this);
        statusView.setTextColor(0xFFAAAAAA);
        statusView.setTextSize(13);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(10);
        content.addView(statusView, slp);
    }

    private void showServer() {
        view = VIEW_SERVER;
        content.removeAllViews();
        statusView = null; countView = null; startBtn = null; roomList = null;
        diagView = null; memberBox = null;

        TextView ipLab = new TextView(this);
        ipLab.setText("服务器 IP：");
        ipLab.setTextColor(0xFFCCCCDD);
        content.addView(ipLab);
        final EditText ipInput = new EditText(this);
        ipInput.setHint("例如 1.2.3.4");
        ipInput.setTextColor(0xFFFFFFFF);
        content.addView(ipInput);

        TextView portLab = new TextView(this);
        portLab.setText("端口：");
        portLab.setTextColor(0xFFCCCCDD);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        plp.topMargin = dp(10);
        content.addView(portLab, plp);
        final EditText portInput = new EditText(this);
        portInput.setText(String.valueOf(NetManager.PORT));
        portInput.setTextColor(0xFFFFFFFF);
        content.addView(portInput);

        Button connect = makeButton("连接服务器");
        tint(connect, 0xFF2980B9);
        connect.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String ip = ipInput.getText().toString().trim();
                String ps = portInput.getText().toString().trim();
                int port = NetManager.PORT;
                try { port = Integer.parseInt(ps); } catch (Exception ignored) {}
                if (ip.isEmpty()) {
                    Toast.makeText(LobbyActivity.this, "请输入服务器 IP", Toast.LENGTH_SHORT).show();
                    return;
                }
                net.setMyInfo(myName, myAvatar, "", 2, roomMode, false);
                net.connectTo(ip, port);
            }
        });
        content.addView(connect, btnParams());

        statusView = new TextView(this);
        statusView.setTextColor(0xFFAAAAAA);
        statusView.setTextSize(13);
        content.addView(statusView);
    }

    // ===== NetManager.Listener =====
    @Override
    public void onStatus(String msg) {
        if (statusView != null) statusView.setText(msg);
    }

    @Override
    public void onHostFound(String name, String avatar, String roomName, int max, int mode, int count, String ip) {
        if (foundIps.contains(ip)) return;
        foundIps.add(ip);
        if (roomList == null) return;
        String label = (roomName == null || roomName.isEmpty()) ? name + "的房间" : roomName;
        String modeTag = modeLabel(mode);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(10), dp(10), dp(10));
        row.setBackground(UiKit.round(0x12FFFFFF, 10, 0x22A9C6E8, 1, this));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(8);

        TextView info = new TextView(this);
        info.setText(label + "  " + count + "/" + max + " · " + modeTag + " · 房主 " + name);
        info.setTextColor(0xFFFFFFFF);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        row.addView(info, ilp);

        TextView joinBtn = count >= max ? UiKit.button(this, "满员") : UiKit.success(this, "加入");
        joinBtn.setEnabled(count < max);
        final String fip = ip;
        joinBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                net.connectTo(fip, NetManager.PORT);
            }
        });
        LinearLayout.LayoutParams jlp = new LinearLayout.LayoutParams(dp(74), dp(36));
        jlp.leftMargin = dp(8);
        row.addView(joinBtn, jlp);
        roomList.addView(row, rlp);
    }

    private static String modeLabel(int m) {
        return m == 1 ? "极寒" : m == 2 ? "操场草坪" : m == 3 ? "排球场" : m == 4 ? "狂轰乱炸"
                : m == 5 ? "大秦" : m == 6 ? "河流战争" : m == 7 ? "三国" : m == 8 ? "大会议室"
                : m == 9 ? "自定义" : "经典";
    }

    /** 这个模式能不能联机：大秦（5）、三国（7）、自定义（9）都是本地对局 */
    private static boolean modeOnlineOk(int m) {
        return m != 5 && m != 7 && m != 9;
    }

    @Override
    public void onConnected(boolean isHost, int mySlot, String room, int max, int mode, String rosterJson) {
        role = isHost ? "host" : "guest";
        oppRoom = room == null ? "" : room;
        if (!isHost) {
            if (mode == 5) {
                Toast.makeText(this, "大秦模式仅本地对局，不能联机", Toast.LENGTH_LONG).show();
                net.stop();
                return;
            }
            roomMax = max; roomMode = mode; roomNoWare = net.getNoWare(); startAttempts = 0;
        }
        if (peer != null) {
            String code = net.getRoomCode();
            peer.setState(2, code == null ? "" : code, roomMode);
        }
        Friends.rememberRoster(this, rosterJson);
        if (isHost) {
            // 房主：留在等待页，成员列表实时刷新，人满可开局
            if (view != VIEW_HOST_WAIT) showHostWait(oppRoom.isEmpty() ? myName + "的房间" : oppRoom);
            fillMembers(rosterJson);
        } else {
            showGuestWait();
            fillMembers(rosterJson);
        }
    }

    @Override
    public void onRoster(String rosterJson) {
        if (enteredGame) return;
        Friends.rememberRoster(this, rosterJson);
        fillMembers(rosterJson);
    }

    @Override
    public void onStartGame() {
        if (enteredGame) return;
        // 房主自己点开始也会回调这里；访客收到房主开局的广播
        startGame(net.isHost() ? "host" : "guest");
    }

    @Override
    public void onMsg(int fromSlot, String json) { /* 大厅阶段不处理对局消息 */ }

    @Override
    public void onMemberLeft(int slot) {
        if (enteredGame) return;
        if (statusView != null) statusView.setText("有玩家退出了房间");
    }

    @Override
    public void onDisconnected() {
        if (enteredGame) return;
        Toast.makeText(this, "与公网房间断开了（房主退出或网络掉线）", Toast.LENGTH_LONG).show();
        showMain();
    }

    private void startGame(String role) {
        if (enteredGame) return;
        String roster = net.getRoster();
        int n = 0;
        try { n = new org.json.JSONArray(roster == null ? "[]" : roster).length(); } catch (Exception ignored) {}
        if (n < 2) {
            // 房间还没连上第二个真人：不进局，避免一个人开局。
            // 公网 QoS0 弱投递下成员表/开局包可能丢：访客连续重索成员表并重试最多 8 次（约 8 秒）
            if ("guest".equals(role) && startAttempts < 8) {
                startAttempts++;
                net.requestResync();
                final int att = startAttempts;
                handler.postDelayed(new Runnable() {
                    public void run() { if (!enteredGame) startGame(role); }
                }, 1000);
                if (statusView != null) statusView.setText("正在同步房间成员…（重试 " + att + "/8）");
                return;
            }
            Toast.makeText(this, "还没有其他玩家连上（当前 " + n + " 人），等同学进来再开始",
                    Toast.LENGTH_LONG).show();
            if (statusView != null) statusView.setText("当前 " + n + " 人，等对方连上后再开始");
            return;
        }
        enteredGame = true;
        sRoster = roster;
        int actual = n <= 6 ? n : 6;
        Intent it = new Intent(this, GameActivity.class);
        it.putExtra("online", true);
        it.putExtra("role", role);
        it.putExtra("roster", roster);
        it.putExtra("my_slot", net.getMySlot());
        it.putExtra("room_name", oppRoom);
        it.putExtra("num", actual);
        it.putExtra("mode", roomMode);
        it.putExtra("no_ware", roomNoWare);
        it.putExtra("fresh", true);
        startActivity(it);
        finish();
    }

    @Override
    public void onBackPressed() {
        if (view != VIEW_MAIN) {
            if (net != null && (view == VIEW_HOST_WAIT || view == VIEW_HOST_CREATE)) net.stop();
            showMain();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        stopTicker();
        super.onDestroy();
        if (net != null && !enteredGame) net.stop();
        if (peer != null) {
            peer.removeListener(this);
            if (!enteredGame) peer.setState(1, "", 0);
        }
    }

    private Button makeButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(13);
        b.setBackground(buttonBg(0xFF2E3546));
        return b;
    }

    /** 统一按钮底色：圆角切角渐变 + 细亮边，替换掉系统的方块按钮 */
    private void tint(Button b, int color) {
        if (b == null) return;
        b.setBackground(buttonBg(color));
    }

    private android.graphics.drawable.GradientDrawable buttonBg(int color) {
        int top = blend(color, 0x22FFFFFF);
        int bot = blend(color, 0x22000000);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bot});
        g.setCornerRadius(dp(9));
        g.setStroke(dp(1), 0x3DFFFFFF);
        return g;
    }

    /** 简单提亮/压暗：add 里亮的是提亮，暗的是压暗 */
    private int blend(int c, int add) {
        int a = (c >>> 24) & 0xFF, r = (c >> 16) & 0xFF, g2 = (c >> 8) & 0xFF, b = c & 0xFF;
        int d = ((add >> 16) & 0xFF) > 0x80 ? 24 : -28;
        return (a << 24) | (clamp(r + d) << 16) | (clamp(g2 + d) << 8) | clamp(b + d);
    }

    private int clamp(int v) { return v < 0 ? 0 : (v > 255 ? 255 : v); }

    /** 联机首页入口卡：图标底座 + 标题 + 说明 + 箭头 */
    private View entryRow(String icon, String name, String desc, int accent, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(9), dp(7), dp(14), dp(7));
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF2E3546, 0xFF0D0F15});
        g.setCornerRadius(dp(10));
        g.setStroke(dp(1), 0x3DFFFFFF);
        row.setBackground(g);
        UiKit.elevation(row, dp(3));
        row.setOnClickListener(click);

        FrameLayout plate = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable pg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{blend(accent, 0x30FFFFFF), blend(accent, 0x30000000)});
        pg.setCornerRadius(dp(8));
        plate.setBackground(pg);
        IconView ic = new IconView(this).icon(icon);
        FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(dp(19), dp(19));
        ip.gravity = Gravity.CENTER;
        plate.addView(ic, ip);
        row.addView(plate, new LinearLayout.LayoutParams(dp(34), dp(34)));

        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(name);
        t.setTextColor(0xFFF3F6FB);
        t.setTextSize(15);
        txt.addView(t);
        TextView s2 = new TextView(this);
        s2.setText(desc);
        s2.setTextColor(0xFF8A92A4);
        s2.setTextSize(9);
        txt.addView(s2);
        LinearLayout.LayoutParams tp2 = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tp2.leftMargin = dp(11);
        row.addView(txt, tp2);

        TextView chev = new TextView(this);
        chev.setText("›");
        chev.setTextSize(16);
        chev.setTextColor(0x99FFFFFF);
        row.addView(chev);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        lp.bottomMargin = dp(9);
        row.setLayoutParams(lp);
        return row;
    }

    private LinearLayout.LayoutParams btnParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
        lp.bottomMargin = dp(16);
        return lp;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    // ===== PeerBus.Listener（在大厅里也能收到好友邀请） =====
    public void onPresence(String id, String name, int state, String room, int mode) { }

    public void onRequest(final String id, final String name) {
        if (isFinishing()) return;
        Toast.makeText(this, name + " 申请加你好友，去「好友」页同意", Toast.LENGTH_LONG).show();
    }

    public void onAccepted(String id, String name) { }

    public void onInvite(String id, String name, final String code, int mode) {
        InviteDialog.show(this, name, code, mode, new Runnable() {
            public void run() {
                cloudMode = true;
                content.removeAllViews();
                view = VIEW_JOIN;
                try {
                    net.setMyInfo(myName, myAvatar, "", 6, roomMode, false);
                    net.setMyAvatarImg(AvatarImg.encodeLocal(LobbyActivity.this));
                    net.connectCloud(code);
                } catch (Throwable ignored) { }
                showGuestWait();
            }
        });
    }

    public void onConn(boolean ok) { }
}
